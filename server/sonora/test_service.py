import unittest
from aiohttp.test_utils import TestClient, TestServer
from service import create


async def identity(token, client):
    return {"id": token, "username": token}


class CommunityTest(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.client = TestClient(TestServer(create("https://example.org", ":memory:", "test", "example", identity)))
        await self.client.start_server()
        self.a = await self.login("alice")
        self.b = await self.login("bob")

    async def asyncTearDown(self):
        await self.client.close()

    async def call(self, verb, path, user=None, status=200, **body):
        headers = {"Authorization": "Bearer " + user} if user else {}
        async with self.client.request(verb, "/l2g/" + path, headers=headers, json=body) as response:
            self.assertEqual(response.status, status, await response.text())
            return await response.json()

    async def login(self, name):
        return (await self.call("POST", "auth/discord", accessToken=name))["session"]

    async def test_profile(self):
        await self.call("PUT", "me/time", self.a, 403, allMs=500)
        self.assertTrue((await self.call("GET", "users/alice"))["hidden"])
        await self.call("PATCH", "me", self.a, **{"private": False, "showTime": True})
        await self.call("PUT", "me/time", self.a, allMs=500)
        await self.call("POST", "users/alice/follow", self.b)
        p = await self.call("GET", "users/alice", self.b)
        self.assertEqual(p["followers"], 1)
        self.assertEqual(p["time"]["allMs"], 500)
        self.assertNotIn("settings", p)
        await self.call("POST", "auth/logout", self.b)
        await self.call("GET", "me", self.b, 401)

    async def test_playlist(self):
        p = await self.call("POST", "playlists", self.a, name="Test", visibility="private", tracks=[])
        base = "playlists/" + p["id"]
        await self.call("GET", base, self.b, 403)
        await self.call("POST", base+"/changes", self.b, 403, ops=[])
        invite = await self.call("POST", base+"/invites", self.a)
        joined = await self.call("POST", base+"/join", self.b, invite=invite["code"])
        self.assertEqual(joined["role"], "editor")
        await self.call("POST", base+"/join", self.b, 403, invite=invite["code"])
        await self.call("DELETE", base, self.b, 403)
        ops = [dict(op="add", entryId=k, track=dict(title=k)) for k in ("a", "b")]
        ops.append(dict(op="move", entryId="b", after=None))
        await self.call("POST", base+"/changes", self.b, ops=ops)
        result = await self.call("GET", base+"/changes?since=1", self.a)
        self.assertEqual([x["entryId"] for x in result["playlist"]["tracks"]], ["b","a"])
        await self.call("POST", base+"/leave", self.b)
        await self.call("POST", base+"/changes", self.b, 403, ops=ops)

    async def test_rooms(self):
        headers = {"X-Room-Password": "example"}
        await self.call("POST", "rooms", status=403)
        async with self.client.post("/l2g/rooms", headers=headers, json=dict(size=2,roomBased=True)) as r:
            made = await r.json()
        path = "/l2g/rooms/"+made["code"]+"/ws"
        host = await self.client.ws_connect(path)
        guest = await self.client.ws_connect(path)
        async def receive(ws, kind):
            for _ in range(8):
                item = await ws.receive_json(timeout=2)
                if item["t"] == kind:
                    return item
            self.fail(kind)
        try:
            hello = dict(t="hello",v=1,password="example")
            await host.send_json(dict(hello, hostKey=made["hostKey"]))
            self.assertTrue((await receive(host, "welcome"))["you"]["host"])
            await guest.send_json(hello)
            who = await receive(guest, "welcome")
            self.assertFalse(who["you"]["host"])
            await guest.send_json(dict(t="play",track=dict(title="Sample")))
            self.assertEqual((await receive(guest,"error"))["code"],"host_only")
            await host.send_json(dict(t="play",track=dict(title="Sample")))
            await receive(guest,"load")
            for ws in (host,guest):
                await ws.send_json(dict(t="ready",rev=1))
            self.assertEqual(await receive(guest,"start"), await receive(host,"start"))
            await guest.send_json(dict(t="pos",x=0.5,z=0))
            self.assertEqual((await receive(host,"pos"))["pos"]["x"],0.5)
            await host.send_json(dict(t="transfer",memberId=who["you"]["memberId"]))
            self.assertIn("hostKey",await receive(guest,"host"))
        finally:
            await guest.close()
            await host.close()

    async def test_large_edit_and_rollback(self):
        p = await self.call("POST", "playlists", self.a, name="Long", tracks=[])
        path = "playlists/" + p["id"]
        edits = [dict(op="add", entryId=str(i), track=dict(title=str(i))) for i in range(250)]
        await self.call("POST", path+"/changes", self.a, ops=edits)
        await self.call("POST", path+"/changes", self.a, 400,
                        ops=[dict(op="remove", entryId="1"), dict(op="invalid", entryId="2")])
        after = await self.call("GET", path)
        self.assertEqual(len(after["tracks"]), 250)
        self.assertEqual(after["tracks"][1]["entryId"], "1")
        await self.call("DELETE", "me", self.a)
        await self.call("GET", path, self.b, 404)

    async def test_disable_time_clears_previous_totals(self):
        await self.call("PATCH", "me", self.a, showTime=True)
        await self.call("PUT", "me/time", self.a, allMs=700)
        await self.call("PATCH", "me", self.a, showTime=False)
        await self.call("PUT", "me/time", self.a, 403, allMs=800)
        self.assertIsNone((await self.call("GET", "me", self.a)).get("time"))
        await self.call("PATCH", "me", self.a, showTime=True)
        self.assertIsNone((await self.call("GET", "me", self.a)).get("time"))

    async def test_rooms_without_discord(self):
        app = create("https://example.org", ":memory:", password="example")
        async with TestClient(TestServer(app)) as client:
            async with client.get("/l2g/health") as response:
                self.assertFalse((await response.json())["socialsConfigured"])
            async with client.post("/l2g/auth/discord", json={"accessToken": "dummy"}) as response:
                self.assertEqual(response.status, 401)
            async with client.post("/l2g/rooms", headers={"X-Room-Password":"example"},
                                   json={"size":2}) as response:
                self.assertEqual(response.status, 200)

    async def test_oauth_application_binding(self):
        from unittest.mock import AsyncMock, MagicMock, patch
        from service import discord, Failure
        response = MagicMock(status=200)
        response.json = AsyncMock(return_value={"application":{"id":"123"}, "scopes":["identify"],
                                                "user":{"id":"456","username":"listener"}})
        with patch("service.aiohttp.ClientSession") as factory:
            client = factory.return_value.__aenter__.return_value
            client.get = MagicMock()
            client.get.return_value.__aenter__.return_value = response
            self.assertEqual((await discord("dummy", "123"))["id"], "456")
            with self.assertRaises(Failure):
                await discord("dummy", "999")
            response.json.return_value["scopes"] = []
            with self.assertRaises(Failure):
                await discord("dummy", "123")
