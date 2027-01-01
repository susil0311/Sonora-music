"""In-memory protocol v1 rooms. Audio stays on each device."""
import asyncio
import math
import secrets
import time

from aiohttp import web


def now():
    return int(time.time()*1000)


def require(ok, code="bad_request"):
    if not ok:
        raise ValueError(code)


class Room:
    def __init__(self, code, size, spatial, clean):
        self.code, self.size, self.spatial = code, size, spatial
        self.clean = clean
        self.secret = secrets.token_urlsafe(32)
        self.clients, self.people, self.suggestions = {}, {}, []
        self.state = dict(rev=0)
        self.ready = set()
        self.next = None
        self.until = now()+120000
        self.barrier = None
        self.lock = asyncio.Lock()

    def roster(self):
        seats = [None]*self.size if self.spatial else []
        for mid, m in self.people.items():
            if self.spatial and m.get("seat") is not None:
                seats[m["seat"]] = mid
        return dict(members=list(self.people.values()), seats=seats, size=self.size, roomBased=self.spatial)

    async def broadcast(self, event, **data):
        for ws in list(self.clients.values()):
            try:
                await asyncio.wait_for(ws.send_json(dict(t=event, **data)), 2)
            except (ConnectionError, TimeoutError):
                await ws.close()

    async def hello(self, ws, msg):
        require(msg.get("t") == "hello" and msg.get("v") == 1)
        host = msg.get("hostKey") == self.secret
        require(not host or not any(m["host"] for m in self.people.values()), "host_taken")
        require(len(self.clients) < self.size - int(not host and not any(m["host"] for m in self.people.values())), "full")
        mid = secrets.token_hex(10)
        name = str(msg.get("name", "Guest"))[:32]
        self.people[mid] = dict(id=mid, name=name, host=host)
        self.clients[mid] = ws
        return mid

    async def welcome(self, mid):
        room = dict(code=self.code, state=self.state, next=self.next, suggestions=self.suggestions, **self.roster())
        await self.clients[mid].send_json(dict(t="welcome", v=1, serverNow=now(), room=room,
                                              you=dict(memberId=mid, host=self.people[mid]["host"])))
        await self.broadcast("members", **self.roster())

    async def transfer(self, target):
        require(target in self.clients)
        for mid, m in self.people.items():
            m["host"] = mid == target
        self.secret = secrets.token_urlsafe(32)
        await self.clients[target].send_json(dict(t="host", hostKey=self.secret))
        await self.broadcast("members", **self.roster())

    async def remove(self, mid):
        if mid not in self.clients:
            return
        del self.clients[mid]
        host = self.people.pop(mid)["host"]
        if not self.clients:
            if self.until:
                self.until = now()+45000
        elif host:
            await self.transfer(next(iter(self.clients)))
        else:
            await self.broadcast("members", **self.roster())

    async def start(self):
        if not self.state.get("waiting"):
            return
        self.state.update(waiting=False, playing=True, at=now()+550)
        await self.broadcast("start", rev=self.state["rev"], atServerMs=self.state["at"],
                             positionMs=self.state["positionMs"])

    async def timeout(self, rev):
        await asyncio.sleep(8)
        async with self.lock:
            if self.state["rev"] == rev:
                await self.start()

    async def message(self, mid, msg):
        t = msg["t"]
        member = self.people[mid]
        ws = self.clients[mid]
        if t == "ping":
            return await ws.send_json(dict(t="pong", t0=int(msg["t0"]), ts=now()))
        if t == "leave":
            return await ws.close()
        if t == "ready":
            if msg.get("rev") == self.state["rev"]:
                self.ready.add(mid)
                if self.ready.issuperset(self.clients):
                    await self.start()
            return
        if t == "seat":
            i = msg.get("index")
            require(self.spatial and (i is None or type(i) is int and 0 <= i < self.size and
                    self.roster()["seats"][i] in (None, mid)), "seat_taken")
            member.update(seat=i, pos=None)
            return await self.broadcast("members", **self.roster())
        if t == "pos":
            require(self.spatial)
            pos = {}
            for k, limit in (("x", 1), ("z", 1), ("yaw", 180)):
                v = float(msg.get(k, 0))
                require(math.isfinite(v))
                pos[k] = min(limit, max(-limit, v))
            member["pos"] = pos
            return await self.broadcast("pos", memberId=mid, pos=pos)
        if t == "suggest":
            require(len(self.suggestions) < 50)
            self.suggestions.append(dict(id=secrets.token_hex(8), by=mid, byName=member["name"],
                                         track=self.clean(msg["track"])))
            return await self.broadcast("suggestions", items=self.suggestions)
        require(member["host"], "host_only")
        if t == "play":
            item = self.clean(msg["track"])
            rev = self.state["rev"]+1
            position = max(0, min(int(msg.get("positionMs", 0)), 86400000))
            self.state = dict(rev=rev, track=item, at=now(), positionMs=position, waiting=True)
            self.ready.clear()
            if self.barrier:
                self.barrier.cancel()
            self.barrier = asyncio.create_task(self.timeout(rev))
            await self.broadcast("load", rev=rev, track=item, positionMs=position)
        elif t == "state":
            require(msg.get("rev") == self.state["rev"], "old_rev")
            if not self.state.get("waiting"):
                self.state.update(positionMs=max(0, min(86400000, int(msg.get("positionMs", 0)))),
                                  speed=min(4, max(.25, float(msg.get("speed", 1)))),
                                  playing=msg.get("playing") is True, at=now())
                await self.broadcast("state", state=self.state)
        elif t == "settings":
            size = int(msg.get("size", self.size))
            require(max(2, len(self.clients)) <= size <= 6)
            self.size, self.spatial = size, bool(msg.get("roomBased", self.spatial))
            for m in self.people.values():
                if not self.spatial or (m.get("seat") or 0) >= size:
                    m.update(seat=None, pos=None)
            await self.broadcast("settings", **self.roster())
        elif t == "next":
            self.next = self.clean(msg["track"]) if msg.get("track") else None
            await self.broadcast("next", track=self.next)
        elif t == "unsuggest":
            self.suggestions = [s for s in self.suggestions if s["id"] != msg["id"]]
            await self.broadcast("suggestions", items=self.suggestions)
        elif t == "transfer":
            await self.transfer(msg["memberId"])
        elif t == "kick":
            target = msg["memberId"]
            require(target != mid and target in self.clients)
            victim = self.clients[target]
            await self.remove(target)
            await victim.send_json(dict(t="bye", reason="kicked"))
            await victim.close()
        elif t == "end":
            self.until = 0
            self.secret = secrets.token_urlsafe(32)
            await self.broadcast("bye", reason="ended")
            peers = list(self.clients.values())
            self.clients.clear()
            self.people.clear()
            for peer in peers:
                await peer.close()
        else:
            raise ValueError("unknown")


def install(app, origin, password, clean, socials):
    rooms = {}

    def allowed(value):
        return not password or isinstance(value, str) and secrets.compare_digest(password.encode(), value.encode())

    def reap():
        for code, r in list(rooms.items()):
            if not r.until or (not r.clients and r.until <= now()):
                if r.barrier:
                    r.barrier.cancel()
                del rooms[code]

    async def health(req):
        reap()
        return web.json_response(dict(name="Sonora", protocol=1, socialsConfigured=socials, maxRoomSize=6, needsPassword=bool(password)))

    async def room(req):
        reap()
        if not allowed(req.headers.get("X-Room-Password")):
            return web.json_response(dict(error="bad_password"), status=403)
        create = req.method == "POST"
        if create:
            if len(rooms) >= 100:
                raise web.HTTPServiceUnavailable()
            data = await req.json()
            size = int(data["size"])
            require(2 <= size <= 6)
            code = str(100000+secrets.randbelow(900000))
            while code in rooms:
                code = str(100000+secrets.randbelow(900000))
            r = rooms[code] = Room(code, size, data.get("roomBased") is True, clean)
        else:
            r = rooms.get(req.match_info["code"])
            if not r:
                return web.json_response(dict(error="not_found"), status=404)
        result = dict(code=r.code, size=r.size, roomBased=r.spatial,
                      socket=origin.replace("https:", "wss:") + "/l2g/rooms/" + r.code + "/ws")
        if create:
            result["hostKey"] = r.secret
        return web.json_response(result, headers={"Cache-Control": "no-store"})

    async def socket(req):
        reap()
        r = rooms.get(req.match_info["code"])
        if not r or req.headers.get("Origin"):
            raise web.HTTPForbidden()
        ws = web.WebSocketResponse(heartbeat=20, max_msg_size=16384)
        await ws.prepare(req)
        mid = None
        try:
            hello = await asyncio.wait_for(ws.receive_json(), 8)
            require(allowed(hello.get("password")), "bad_password")
            async with r.lock:
                mid = await r.hello(ws, hello)
                await r.welcome(mid)
            second, count = 0, 0
            async for msg in ws:
                if msg.type != web.WSMsgType.TEXT:
                    break
                if now()//1000 != second:
                    second, count = now()//1000, 0
                count += 1
                require(count <= 80, "rate_limit")
                async with r.lock:
                    if mid not in r.clients:
                        break
                    try:
                        await r.message(mid, msg.json())
                    except ValueError as e:
                        await ws.send_json(dict(t="error", code=str(e) if str(e) in
                            {"host_only","seat_taken","old_rev","unknown"} else "bad_request"))
        except (TimeoutError, ConnectionError, ValueError, TypeError, KeyError, AttributeError, OverflowError):
            await ws.close(code=4001)
        finally:
            async with r.lock:
                if r.until:
                    await r.remove(mid)
                if not r.clients and r.code in rooms and r.barrier:
                    r.barrier.cancel()
        return ws

    app.router.add_get("/l2g/health", health)
    app.router.add_post("/l2g/rooms", room)
    app.router.add_get("/l2g/rooms/{code}", room)
    app.router.add_get("/l2g/rooms/{code}/ws", socket)
