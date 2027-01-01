# Sonora community service

Run one instance for a small private community. SQLite holds profiles, sessions, follows and playlists. Listen Together uses in-memory WebSocket rooms. A restart closes rooms. Each device plays its own audio. The server handles track metadata, position, timing and room membership.

## Set up a private instance

1. Choose a dedicated DNS hostname under your control. Serve HTTPS with a trusted certificate. Put a reverse proxy on the same machine in front of the loopback port. Forward WebSocket upgrades, allow requests up to 4 MiB, rate-limit requests and connections, and disable logging of request bodies, query strings and authorization headers. Keep one replica with persistent storage. Use this behind a private network until you have reviewed access controls, abuse handling and privacy for your deployment.
2. For social features, register your own Discord application with public-client authorization and the mobile redirect `discord-YOUR_APP_ID:/authorize/callback`, replacing YOUR_APP_ID with the numeric client ID. The app uses PKCE. The server receives a Discord access token at sign-in, checks the application ID and identity with Discord, and discards that token. Only operate a host you trust. A client secret is unnecessary.
3. In this directory, create an untracked `.env` file readable only by the operator. Example values follow. Replace the password with a long random value. Share it privately with room participants. It is independent of social sign-in.

```dotenv
SONORA_SERVER_HOST=community.example.org
ROOM_PASSWORD=replace-with-a-long-random-password
DISCORD_CLIENT_ID=
APP_CERT_SHA256=
APP_ID=moe.susil.sonora
```

4. Run `docker compose up -d --build` from this directory. Keep the SQLite volume when updating. Back it up with the SQLite backup API. A minimal Caddy site for a proxy on the host is shown below.

```caddy
community.example.org {
    reverse_proxy 127.0.0.1:8080
}
```

5. Check `https://community.example.org/l2g/health` for protocol 1. Rooms can also be used without Discord by entering the host in the Android server picker. The room password is required for both HTTP and WebSocket access. Do not embed it in an APK.
6. Set the same SONORA_SERVER_HOST and DISCORD_CLIENT_ID in the Android build environment or root local.properties. The server .env file is separate. Without the host, the app offers LAN rooms and manual server entry. Without both values, profile sign-in and collaborative playlist creation stay hidden. Use APP_CERT_SHA256 for the colon-separated SHA-256 fingerprint of the installed APK signing certificate and APP_ID for its application ID. Check the generated /.well-known/assetlinks.json for Android App Links. Links open in Sonora, with a text fallback in browsers.
7. Optional Android integrations read LASTFM_API_KEY and LASTFM_SECRET, DROPBOX_APP_KEY and ONEDRIVE_CLIENT_ID. Register your own applications and configure the redirect handlers for your build. Values placed in BuildConfig are extractable from an APK. Keep confidential credentials on infrastructure you control.

## Data and limits

Sign-in creates a searchable handle and display name. Profiles begin private with listening time hidden. The service stores submitted listening totals, profile settings, share metadata and playlist entries. Unlisted playlists are readable by anyone with their link. Private playlists require membership. Invitations are single use and expire after one hour. Removing an account deletes owned remote playlists, follows and sessions. Contributions to other playlists remain. Sessions last 30 days. Publish a privacy notice matching your retention, backups, proxy and operator contact before inviting users. The included privacy page describes application defaults only.

Rooms accept two to six participants. Host controls cover playback, queue previews, suggestions, seats and spatial positions. The room password protects room access only. Any user authenticated with the configured Discord application can register a profile. There is no public-service moderation console, multi-worker room coordination or automatic database backup.

## Run tests

With Python 3.12 in a virtual environment, install with `python -m pip install -r requirements.txt` and run `python -m unittest -v`. Tests use loopback, an in-memory database and a fake identity verifier. They do not contact Discord or run an Android build. Verify real OAuth, App Links, background playback, invite links, two-device room timing and account deletion on a staging host before release.

## Choose what to enable

For room hosting alone, leave DISCORD_CLIENT_ID blank on both sides. Participants need the room password and code. They can also use LAN rooms without deploying the service. YouTube login, the local player and lyrics work independently of Discord.

With Discord configured, signing in creates an identity for profiles, following, playlist ownership and invitations. The client requests the identify scope. Listening totals stay on device until sharing is enabled. Turning the setting off removes totals from the active database. Existing backups follow the operator's retention policy.

From the Python environment used for tests, check a deployed host with:

```sh
python check_deployment.py https://community.example.org
python check_deployment.py https://community.example.org --socials --app-id moe.susil.sonora
```

The second command also checks for social configuration and a syntactically valid Android association. Neither command sends a token, creates a room or proves a real Discord login succeeds.
