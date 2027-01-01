# Sonora community service

Run one instance for a small private community. SQLite holds profiles, sessions, follows and playlists. Listen Together uses in-memory WebSocket rooms. A restart closes rooms. Each device plays its own audio. The server handles track metadata, position, timing and room membership.

## Set up a private instance

1. Choose a dedicated DNS hostname under your control. Serve HTTPS with a trusted certificate. Put a reverse proxy on the same machine in front of the loopback port. Forward WebSocket upgrades, allow requests up to 4 MiB, rate-limit requests and connections, and disable logging of request bodies, query strings and authorization headers. Keep one replica with persistent storage. Use this behind a private network until you have reviewed access controls, abuse handling and privacy for your deployment.
2. Configure a trusted HTTPS host. Sign-in uses a private 48-character random recovery code generated on the device. The server stores a hash. Users must save the code before creating a profile. Losing it means losing access after sign-out or expiry.
3. In this directory, create an untracked `.env` file readable only by the operator. Example values follow. Replace the password with a long random value. Share it privately with room participants. It is independent of social sign-in.

```dotenv
SONORA_SERVER_HOST=community.example.org
ROOM_PASSWORD=replace-with-a-long-random-password
APP_CERT_SHA256=
APP_ID=moe.susil.sonora
```

4. Run `docker compose up -d --build` from this directory. Keep the SQLite volume when updating. Back it up with the SQLite backup API. A minimal Caddy site for a proxy on the host is shown below.

```caddy
community.example.org {
    reverse_proxy 127.0.0.1:8080
}
```

5. Check `https://community.example.org/l2g/health` for protocol 1. Rooms can also be used without a profile by entering the host in the Android server picker. The room password is required for both HTTP and WebSocket access. Do not embed it in an APK.
6. Set the same SONORA_SERVER_HOST in the Android build environment or root local.properties. The server .env file is separate. Without the host, the app offers LAN rooms and manual server entry. Without a host, profile sign-in and collaborative playlist creation stay hidden. Use APP_CERT_SHA256 for the colon-separated SHA-256 fingerprint of the installed APK signing certificate and APP_ID for its application ID. Check the generated /.well-known/assetlinks.json for Android App Links. Links open in Sonora, with a text fallback in browsers.
7. Optional Android integrations read LASTFM_API_KEY and LASTFM_SECRET, DROPBOX_APP_KEY and ONEDRIVE_CLIENT_ID. Register your own applications and configure the redirect handlers for your build. Values placed in BuildConfig are extractable from an APK. Keep confidential credentials on infrastructure you control.

## Data and limits

Sign-in creates a searchable handle and display name. Profiles begin private with listening time hidden. The service stores submitted listening totals, profile settings, share metadata and playlist entries. Unlisted playlists are readable by anyone with their link. Private playlists require membership. Invitations are single use and expire after one hour. Removing an account deletes owned remote playlists, follows and sessions. Contributions to other playlists remain. Sessions last 30 days. Publish a privacy notice matching your retention, backups, proxy and operator contact before inviting users. The included privacy page describes application defaults only.

Rooms accept two to six participants. Host controls cover playback, queue previews, suggestions, seats and spatial positions. The room password protects room access only. Anyone who can reach this server can register a profile. There is no public-service moderation console, multi-worker room coordination or automatic database backup.

## Run tests

With Python 3.12 in a virtual environment, install with `python -m pip install -r requirements.txt` and run `python -m unittest -v`. Tests use loopback and an in-memory database. Verify recovery, App Links, background playback, invite links, two-device room timing and account deletion on a staging host before release.

## Choose what to enable

Rooms use a password and room code independently of profile sign-in. LAN rooms also work without deploying this service.

Back up the database before upgrading. Older third-party sessions are invalidated. Existing profiles and playlists remain reserved. Matching display names never grants ownership. There is no automatic account migration. Listening totals stay on device until sharing is enabled.

From the Python environment used for tests, check a deployed host with:

```sh
python check_deployment.py https://community.example.org
python check_deployment.py https://community.example.org --socials --app-id moe.susil.sonora
```

The second command also checks for social configuration and a syntactically valid Android association. Neither command sends a token, creates a room or proves profile recovery succeeds.
