"""Read-only checks for a running Sonora instance. No login or secrets needed."""
import argparse
import asyncio
import re
from urllib.parse import urlsplit

from aiohttp import ClientSession, ClientTimeout


async def check(origin, socials=False, app_id=None):
    url = urlsplit(origin)
    if url.scheme != "https" or not url.hostname or url.netloc != url.hostname or url.path or url.query or url.fragment:
        raise ValueError("Use a bare HTTPS origin such as https://community.example.org")
    async with ClientSession(timeout=ClientTimeout(total=10)) as client:
        async def read(path):
            async with client.get(origin + path, allow_redirects=False) as response:
                if response.status != 200:
                    raise ValueError(f"{path} returned HTTP {response.status}")
                return await response.json()

        health = await read("/l2g/health")
        if health.get("protocol") != 1 or health.get("needsPassword") is not True:
            raise ValueError("Expected protocol 1 with password-protected rooms")
        print("Room service reachable")
        if socials and not health.get("socialsConfigured"):
            raise ValueError("Social sign-in is unconfigured")
        if socials:
            print("Discord client ID configured. Live login remains untested.")
        if app_id:
            links = await read("/.well-known/assetlinks.json")
            if not any(item.get("target", {}).get("package_name") == app_id and
                       "delegate_permission/common.handle_all_urls" in item.get("relation", []) and
                       any(re.fullmatch(r"(?:[0-9a-fA-F]{2}:){31}[0-9a-fA-F]{2}", cert)
                           for cert in item["target"].get("sha256_cert_fingerprints", []))
                       for item in links):
                raise ValueError("Missing package association or malformed certificate fingerprint")
            print("App Links association present. Compare the fingerprint with your signed APK.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("origin")
    parser.add_argument("--socials", action="store_true")
    parser.add_argument("--app-id")
    args = parser.parse_args()
    asyncio.run(check(args.origin, args.socials, args.app_id))
