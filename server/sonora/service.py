"""Sonora private community service. Run one worker per SQLite database."""
import hashlib
import json
import os
import re
import secrets
import sqlite3
import time
from urllib.parse import urlparse

import aiohttp
from aiohttp import web

import rooms


def now():
    return int(time.time() * 1000)


def key(size=18):
    return secrets.token_urlsafe(size)


def digest(value):
    return hashlib.sha256(value.encode()).hexdigest()


def check(ok, status=400, reason="bad_request"):
    if not ok:
        raise Failure(status, reason)


class Failure(Exception):
    pass


def string(value, limit=200):
    check(isinstance(value, str) and len(value) <= limit)
    return value.strip()


def image(value):
    url = string(value or "", 1024)
    check(not url or (url.startswith("https://") and urlparse(url).hostname))
    return url or None


def track(data):
    check(isinstance(data, dict))
    title = string(data["title"], 500)
    check(title and isinstance(data.get("artists", []), list))
    item = dict(title=title, artists=[string(a) for a in data.get("artists", [])[:20]])
    for k in ("yt", "album", "isrc"):
        if data.get(k):
            item[k] = string(data[k], 500)
    if "yt" in item:
        check(re.fullmatch(r"[\w-]{1,128}", item["yt"], re.ASCII))
    if data.get("thumb"):
        item["thumb"] = image(data["thumb"])
    if data.get("durationMs") is not None:
        item["durationMs"] = max(0, min(int(data["durationMs"]), 86400000))
    return item


def share(item):
    kind = item["kind"].rstrip("s")
    check(kind in ("artist", "album", "playlist"))
    return dict(kind=kind, ref=string(item["ref"], 512), title=string(item["title"], 500),
                subtitle=string(item.get("subtitle") or "", 500), cover=image(item.get("cover")))


async def discord(token, client):
    check(client and token and token.isascii() and not any(c.isspace() for c in token), 401, "discord_signed_out")
    async with aiohttp.ClientSession(timeout=aiohttp.ClientTimeout(total=10)) as session:
        async with session.get("https://discord.com/api/v10/oauth2/@me",
                               headers={"Authorization": "Bearer " + token}, allow_redirects=False) as response:
            check(response.status == 200, 401, "discord_signed_out")
            auth = await response.json()
            check(auth["application"]["id"] == client and "identify" in auth["scopes"], 403, "wrong_client")
            user = auth["user"]
            return user


class Community:
    def __init__(self, origin, filename, client, verify):
        self.origin, self.client, self.verify = origin, client, verify
        self.db = sqlite3.connect(filename)
        self.db.executescript("""
          PRAGMA journal_mode=WAL;
          CREATE TABLE IF NOT EXISTS profiles(id TEXT PRIMARY KEY, handle TEXT UNIQUE, data TEXT);
          CREATE TABLE IF NOT EXISTS sessions(token TEXT PRIMARY KEY, uid TEXT, expires INTEGER);
          CREATE TABLE IF NOT EXISTS follows(src TEXT, dst TEXT, PRIMARY KEY(src,dst));
          CREATE TABLE IF NOT EXISTS lists(id TEXT PRIMARY KEY, data TEXT);
          CREATE TABLE IF NOT EXISTS invites(token TEXT PRIMARY KEY, list_id TEXT, expires INTEGER);
        """)

    def one(self, sql, *args):
        row = self.db.execute(sql, args).fetchone()
        return row[0] if row else None

    def get(self, uid):
        raw = self.one("SELECT data FROM profiles WHERE id=?", uid)
        check(raw, 404, "not_found")
        return json.loads(raw)

    def save(self, p):
        self.db.execute("INSERT OR REPLACE INTO profiles VALUES(?,?,?)", (p["id"], p["handle"], json.dumps(p)))

    def profile(self, uid, viewer):
        p = self.get(uid)
        follows = lambda a, b: bool(self.one("SELECT 1 FROM follows WHERE src=? AND dst=?", a, b))
        own = uid == viewer
        hidden = p["settings"]["private"] and not own
        result = dict(id=uid, handle=p["handle"], name=p["name"], self=own,
                      following=follows(viewer, uid), followsYou=follows(uid, viewer),
                      followers=self.one("SELECT count(*) FROM follows WHERE dst=?", uid),
                      followingCount=self.one("SELECT count(*) FROM follows WHERE src=?", uid),
                      mutuals=self.one("SELECT count(*) FROM follows a JOIN follows b ON a.dst=b.src AND a.src=b.dst WHERE a.src=?", uid),
                      hidden=hidden, private=p["settings"]["private"])
        if not hidden:
            result["avatar"] = None if p["settings"]["hideAvatar"] else p.get("avatar")
            result["banner"] = p.get("banner")
            result["shares"] = {k+"s": [x for x in p["items"] if x["kind"] == k]
                                for k in ("playlist", "artist", "album")}
            if own or p["settings"]["showTime"]:
                result["time"] = p.get("time")
        if own:
            result["settings"] = p["settings"]
        return result

    async def signin(self, body):
        user = await self.verify(string(body["accessToken"], 4096), self.client)
        uid = digest("discord:" + str(user["id"]))[:24]
        with self.db:
            if not self.one("SELECT 1 FROM profiles WHERE id=?", uid):
                handle = re.sub("[^a-z0-9_]", "", user["username"].lower())[:18] or "listener"
                if self.one("SELECT 1 FROM profiles WHERE handle=?", handle):
                    handle += "_" + uid[:8]
                check(not self.one("SELECT 1 FROM profiles WHERE handle=?", handle), 409)
                avatar = None
                if user.get("avatar"):
                    avatar = f"https://cdn.discordapp.com/avatars/{user['id']}/{user['avatar']}.png"
                self.save(dict(id=uid, handle=handle, name=user.get("global_name") or user["username"],
                               avatar=avatar, settings=dict(private=True, showTime=False, hideAvatar=False), items=[]))
            session = key(32)
            self.db.execute("DELETE FROM sessions WHERE expires<=?", (now(),))
            self.db.execute("INSERT INTO sessions VALUES(?,?,?)", (digest(session), uid, now()+2592000000))
            return dict(session=session, me=self.profile(uid, uid))

    async def api(self, request):
        method = request.method
        route = request.match_info["route"].strip("/")
        body = json.loads(await request.read() or b"{}")
        check(isinstance(body, dict))
        if route == "auth/discord" and method == "POST":
            return web.json_response(await self.signin(body))
        auth = request.headers.get("Authorization", "")
        token = digest(auth.removeprefix("Bearer "))
        uid = self.one("SELECT uid FROM sessions WHERE token=? AND expires>?", token, now()) if auth.startswith("Bearer ") else None
        check(uid or not auth, 401, "unauthorized")
        check(uid or (method == "GET" and route.startswith(("users/", "playlists/"))), 401, "unauthorized")
        with self.db:
            result = self.route(route, method, request.query, body, uid, token)
            return web.json_response(result, headers={"Cache-Control": "no-store"})

    def route(self, path, method, q, data, uid, token):
        sql = self.db.execute
        if path == "auth/logout" and method == "POST":
            sql("DELETE FROM sessions WHERE token=?", (token,))
            return {}
        if path == "me/playlists" and method == "GET":
            lists = (json.loads(row[0]) for row in sql("SELECT data FROM lists"))
            return dict(playlists=[dict(id=p["id"], name=p["name"], role=p["roles"][uid],
                        version=p["version"], updated=p["updated"], visibility=p["visibility"])
                        for p in lists if uid in p["roles"]])
        if path.startswith("playlists"):
            return self.playlists(path, method, q, data, uid)
        if path == "me" and method == "DELETE":
            for lid, raw in sql("SELECT id,data FROM lists").fetchall():
                p = json.loads(raw)
                role = p["roles"].pop(uid, None)
                if role == "owner":
                    sql("DELETE FROM lists WHERE id=?", (lid,))
                    sql("DELETE FROM invites WHERE list_id=?", (lid,))
                elif role:
                    self.store(p)
            sql("DELETE FROM follows WHERE src=? OR dst=?", (uid, uid))
            sql("DELETE FROM sessions WHERE uid=?", (uid,))
            sql("DELETE FROM profiles WHERE id=?", (uid,))
            return {}
        if path == "me" or path.startswith("me/"):
            p = self.get(uid)
            if path == "me" and method == "GET":
                return self.profile(uid, uid)
            if path == "me" and method == "PATCH":
                if "name" in data:
                    p["name"] = string(data["name"], 80)
                    check(p["name"])
                if "bannerUrl" in data:
                    p["banner"] = image(data["bannerUrl"])
                for k in p["settings"]:
                    if k in data:
                        check(type(data[k]) is bool)
                        p["settings"][k] = data[k]
                if not p["settings"]["showTime"]:
                    p.pop("time", None)
            elif path == "me/time" and method == "PUT":
                check(p["settings"]["showTime"], 403, "time_disabled")
                p["time"] = {k: max(0, min(int(data[k]), 10**15)) for k in
                             ("allMs", "yearMs", "monthMs", "weekMs", "year") if k in data}
                p["time"]["years"] = {k: min(10**15, max(0, int(v))) for k, v in data.get("years", {}).items() if re.fullmatch("[0-9]{4}", k)}
                if type(data.get("hideAvatar")) is bool:
                    p["settings"]["hideAvatar"] = data["hideAvatar"]
            elif path == "me/shares" and method == "PUT":
                p["items"] = [share(i) for i in data["items"]]
            elif path == "me/shares/item" and method in ("DELETE", "POST"):
                item = q if method == "DELETE" else share(data)
                p["items"] = [i for i in p["items"] if (i["kind"], i["ref"]) != (item["kind"].rstrip("s"), item["ref"])]
                if method == "POST":
                    p["items"].insert(0, item)
            else:
                raise Failure(404, "not_found")
            check(len(p["items"]) <= 500)
            self.save(p)
            return self.profile(uid, uid)
        if path == "users" and method == "GET":
            term = q.get("q", "").lower().lstrip("@")
            ids = [r[0] for r in sql("SELECT id FROM profiles WHERE instr(handle,?) OR instr(lower(json_extract(data,'$.name')),?) LIMIT 40", (term, term))]
            return dict(people=[self.profile(i, uid) for i in ids])
        parts = path.split("/")
        check(parts[0] == "users" and len(parts) in (2, 3), 404)
        other = self.one("SELECT id FROM profiles WHERE handle=?", parts[1].lstrip("@").lower())
        check(other, 404, "not_found")
        if len(parts) == 2 and method == "GET":
            return self.profile(other, uid)
        action = parts[2]
        if action == "follow" and method in ("POST", "DELETE"):
            check(uid != other)
            sql("INSERT OR IGNORE INTO follows VALUES(?,?)" if method == "POST" else
                "DELETE FROM follows WHERE src=? AND dst=?", (uid, other))
            return {}
        check(method == "GET" and action in ("followers", "following", "mutuals"))
        check(not self.profile(other, uid)["hidden"], 403, "private")
        src = {r[0] for r in sql("SELECT src FROM follows WHERE dst=?", (other,))}
        dst = {r[0] for r in sql("SELECT dst FROM follows WHERE src=?", (other,))}
        ids = sorted({"followers": src, "following": dst, "mutuals": src & dst}[action])
        offset = max(0, int(q.get("before", 0)))
        return dict(people=[self.profile(i, uid) for i in ids[offset:offset+40]],
                    next=offset+40 if len(ids) > offset+40 else None)

    def store(self, p):
        check(len(p["tracks"]) <= 5000)
        for index, row in enumerate(p["tracks"]):
            row["pos"] = f"{index:08d}"
        p["version"] += 1
        p["updated"] = now()
        self.db.execute("INSERT OR REPLACE INTO lists VALUES(?,?)", (p["id"], json.dumps(p)))

    def view(self, p, uid):
        members = []
        for member, role in p["roles"].items():
            person = self.profile(member, uid)
            members.append(dict(id=member, name=person["name"], handle=person["handle"],
                                avatar=person.get("avatar"), role=role))
        return {k: v for k, v in p.items() if k != "roles"} | dict(
            role=p["roles"].get(uid), members=members, url=self.origin + "/playlist/" + p["id"])

    def playlists(self, path, method, q, data, uid):
        sql = self.db.execute
        def entry(op):
            eid = string(op["entryId"], 100)
            check(eid)
            return dict(entryId=eid, track=track(op["track"]), addedBy=uid, addedAt=now())

        if path == "playlists" and method == "POST":
            rows = [entry(item) for item in data["tracks"]]
            check(len({r["entryId"] for r in rows}) == len(rows))
            p = dict(id=key(), roles={uid: "owner"}, version=0, tracks=rows, visibility="unlisted")
            action = "edit"
        else:
            parts = path.split("/")
            check(len(parts) in (2, 3) and parts[0] == "playlists", 404)
            lid = parts[1]
            raw = self.one("SELECT data FROM lists WHERE id=?", lid)
            check(raw, 404, "not_found")
            p = json.loads(raw)
            role = p["roles"].get(uid)
            action = parts[2] if len(parts) == 3 else ""
            if action == "join" and method == "POST":
                invite = digest(string(data["invite"]))
                check(sql("DELETE FROM invites WHERE token=? AND list_id=? AND expires>?",
                          (invite, lid, now())).rowcount == 1, 403, "bad_invite")
                p["roles"].setdefault(uid, "editor")
                self.store(p)
                return self.view(p, uid)
            check(role or p["visibility"] != "private", 403, "private")
            if method == "GET":
                if not action:
                    return self.view(p, uid)
                check(action == "changes", 404)
                if int(q.get("since", -1)) == p["version"]:
                    return dict(version=p["version"], changes=[])
                return dict(version=p["version"], reset=True, playlist=self.view(p, uid))
            check(role in ("owner", "editor"), 403, "forbidden")
            if action == "leave" and method == "POST":
                check(role == "editor", 403)
                del p["roles"][uid]
                self.store(p)
                return {}
            if action == "changes" and method == "POST":
                ops = data["ops"]
                check(1 <= len(ops) <= 10000)
                rows = p["tracks"]
                for op in ops:
                    kind, eid = op["op"], op["entryId"]
                    check(kind in ("add", "move", "remove"))
                    row = next((x for x in rows if x["entryId"] == eid), None)
                    if kind == "add":
                        if row:
                            continue
                        row = entry(op)
                    else:
                        if not row:
                            continue
                        rows.remove(row)
                        if kind == "remove":
                            continue
                    at = next((i+1 for i, x in enumerate(rows) if x["entryId"] == op.get("after")), len(rows))
                    rows.insert(0 if "after" in op and op["after"] is None else at, row)
                self.store(p)
                return dict(version=p["version"], reset=True, playlist=self.view(p, uid))
            check(role == "owner", 403, "forbidden")
            if action == "invites" and method == "POST":
                code, until = key(), now()+3600000
                sql("DELETE FROM invites WHERE expires<=?", (now(),))
                sql("INSERT INTO invites VALUES(?,?,?)", (digest(code), lid, until))
                return dict(code=code, expiresAt=until, url=f"{self.origin}/playlist/{lid}?invite={code}")
            if not action and method == "DELETE":
                sql("DELETE FROM lists WHERE id=?", (lid,))
                sql("DELETE FROM invites WHERE list_id=?", (lid,))
                return {}
            check(not action and method == "PATCH", 404)
        p["name"] = string(data.get("name", p.get("name", "")))
        p["visibility"] = data.get("visibility", p["visibility"])
        check(p["name"] and p["visibility"] in ("public", "private", "unlisted"))
        if "description" in data:
            p["description"] = string(data["description"] or "", 2000)
        if "cover" in data:
            p["cover"] = image(data["cover"])
        self.store(p)
        return self.view(p, uid)


@web.middleware
async def errors(request, handler):
    try:
        return await handler(request)
    except Failure as exc:
        status, code = exc.args
    except (KeyError, IndexError, ValueError, TypeError, AttributeError, OverflowError, RecursionError):
        status, code = 400, "bad_request"
    except (aiohttp.ClientError, TimeoutError):
        status, code = 503, "offline"
    return web.json_response(dict(error=code), status=status)


def create(origin, filename, client="", password="", verify=discord):
    check(re.fullmatch(r"https://[a-zA-Z0-9.-]+", origin))
    app = web.Application(middlewares=[errors], client_max_size=4*1024*1024)
    service = Community(origin, filename, client, verify)
    async def cleanup(app):
        service.db.close()
    app.on_cleanup.append(cleanup)
    def room_track(raw):
        try:
            return track(raw)
        except Failure as exc:
            raise ValueError("bad_track") from exc
    rooms.install(app, origin, password, room_track, bool(client))
    app.router.add_route("*", "/l2g/{route:.*}", service.api)

    async def links(req):
        return web.Response(text="Open this link in Sonora to see the profile or playlist.")
    async def policy(req):
        return web.Response(text="Sonora uses Discord to verify identity. This host stores your profile, follows, "
            "shared playlist metadata and opt-in listening totals. Disabling time sharing removes stored totals. Profiles start private. Room state is temporary. "
            "Deleting your social profile removes owned playlists and follows. Contributions to other playlists remain.")
    async def assets(req):
        cert = os.getenv("APP_CERT_SHA256", "")
        return web.json_response([{"relation": ["delegate_permission/common.handle_all_urls"],
            "target": {"namespace": "android_app", "package_name": os.getenv("APP_ID","moe.susil.sonora"),
                       "sha256_cert_fingerprints": [cert]}}] if cert else [])
    app.router.add_get("/.well-known/assetlinks.json", assets)
    app.router.add_get("/privacy.html", policy)
    app.router.add_get("/user/{handle}", links)
    app.router.add_get("/playlist/{id}", links)
    return app


if __name__ == "__main__":
    os.umask(0o077)
    if os.getenv("DISCORD_CLIENT_ID") and not os.environ["DISCORD_CLIENT_ID"].isascii():
        raise SystemExit("Expected a numeric Discord application ID")
    if os.getenv("DISCORD_CLIENT_ID") and not os.environ["DISCORD_CLIENT_ID"].isdigit():
        raise SystemExit("Expected a numeric Discord application ID")
    if len(os.environ.get("ROOM_PASSWORD", "").strip()) < 12:
        raise SystemExit("Set a private ROOM_PASSWORD of at least 12 characters.")
    web.run_app(create(os.environ["PUBLIC_ORIGIN"], os.getenv("DB_FILE", "sonora.db"),
                       os.getenv("DISCORD_CLIENT_ID", ""), os.environ["ROOM_PASSWORD"]),
                host=os.getenv("BIND", "127.0.0.1"), port=int(os.getenv("PORT", "8080")), access_log=None)
