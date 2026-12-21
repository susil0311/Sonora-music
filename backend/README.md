# Sonora — Listen Together

The party server behind **Listen together**: create a six-character code, share
it, and up to five signed-in devices listen to the same thing at the same time.
Anyone in the party can control the music.

Go with independent playback/chat WebSockets, temporary in-memory rooms and optional PostgreSQL-backed Whispers. Deploy as a single web service (Railway, Render or your own HTTPS host).

```bash
go run .
go test -v ./...
```

---

## How devices stay in time

This is the part worth reading before changing anything. Nothing here is
synchronised by broadcasting "play now" — a frame that arrives 40 ms late on one
phone and 300 ms late on another would start them a quarter of a second apart,
and re-sending it more often would not fix that, only re-spread it.

Instead the server holds **a position and the server time that position was true
at**:

```jsonc
{
  "positionMs": 42000,          // where the party was...
  "anchorMs": 1757630001234,    // ...at this instant on the server's clock
  "isPlaying": true
}
```

Each device knows its own offset from that clock, so it can answer "where should
I be *right now*" locally, whenever it likes, without another round trip:

```
serverNow   = deviceNow + clockOffset
playhead    = positionMs + max(0, serverNow - anchorMs)      // while playing
playhead    = positionMs                                      // while paused
```

A delayed frame carries an anchor that is correspondingly further in the past,
so it still lands the device in exactly the right place. That is the whole
trick, and four things protect it:

1. **The clock offset is measured, not assumed.** Each device sends
   `{"type":"ping","clientMs":…}`; the server replies with that stamp untouched
   plus its own. Offset is `serverMs - (t0 + t1) / 2`, error is bounded by half
   the round trip, and keeping the sample with the *smallest* round trip is what
   makes this accurate over mobile data. Same idea as NTP. `GET /api/time` gives
   a client a first estimate before it has a socket.
2. **The server clock never jumps.** `clock/clock.go` reads the wall clock once
   and advances it monotonically after that, so an NTP step on the host cannot
   rewrite the anchor under a room full of phones at once.
3. **Resuming is scheduled slightly ahead.** Play and seek anchor
   `JAM_PLAY_LEAD_MS` (default 350 ms) into the future, so every device aims at
   one common instant and has time to buffer, instead of each starting whenever
   its own packet landed. Before that instant, `PositionAt` holds at the
   position rather than running backwards.
4. **The truth is re-stated on a timer.** Every `JAM_STATE_HEARTBEAT_MS`
   (default 5 s) each party is told again where it is, unprompted. Lost frames,
   a phone coming back from doze, an offset that has wandered — none of those
   announce themselves, so correctness must not depend on anyone asking.

The server's state is the truth. Devices *report* their real playhead
(`{"type":"report"}`), but that is only logged — a party is never averaged
towards a straggler on a bad connection.

## Identity, and what it is worth

Creating or joining requires `userId`, `deviceId` and `displayName`, which the
app takes from the signed-in Google/YouTube profile. That is what puts real
names and avatars in the member list on every device.

**The server cannot verify that claim**, and is written on the assumption it
never will: it holds no Google credential, and an Innertube round trip per join
would be both slow and another way to get rate-limited. What *is* server-held is
the **token** minted on join — unguessable, returned exactly once, and required
on every call afterwards. So a member can lie about who they are; they cannot
act as a member they are not, or join a party whose code they were not given.

If that trade ever stops being acceptable, the place to change it is
`Party.Join`: have the client send a short-lived proof from the account layer and
verify it there. Nothing above that function would need to move.

## Capacity and lifecycle

- **Five devices** (`JAM_MAX_MEMBERS`), counted per device rather than per
  account — the same person on a phone and a tablet is two streams.
- **Rejoining reclaims a slot.** Reinstall, force-stop, a socket the grace
  period outlived: all come back through the same path, so a party of five does
  not fill with ghosts of the same five devices.
- **A dropped socket is not a departure.** The membership survives
  `JAM_DISCONNECT_GRACE_MS` (default 45 s), which is what makes a tunnel or a
  screen-off invisible to everyone else.
- **The host is privileged only if it says so.** By default anyone may control
  the music and the role just decides who inherits it, passing on when the host
  leaves rather than ending the party. A host may also set `hostOnlyControl`,
  after which the server refuses every playback and queue action from anybody
  else — see the control actions below. The setting belongs to the party, so a
  new host inherits it rather than being locked out of a party they now own.
- Parties are swept when nobody has been connected for
  `JAM_EMPTY_PARTY_TTL_MS`, and unconditionally after `JAM_PARTY_MAX_AGE_MS`.

## API

All bodies and frames are camelCase — the only client is the Android app, and
matching Kotlin's naming keeps `@SerialName` off every field.

### REST

| | |
|---|---|
| `GET /` | Sonora landing page for browsers requesting HTML. Other clients receive JSON server status. |
| `GET /listen-together` | Join a room with a code or invite link and view room activity. |
| `GET /join?code=ABC123` | Redirects to the normalized invite or back to the room form for invalid codes. |
| `GET /healthz` | Liveness check from the Go process. |
| `GET /readyz` | Readiness check, active room/member counts; returns 503 while draining. |
| `GET /status` | Theme-aware public service status page. |
| `GET /api/time` | `{"serverMs":…}` — a clock sample before the socket exists. |
| `POST /api/parties` | Create a party and join it as host. Body: `userId`, `deviceId`, `displayName`, `avatarUrl?`. → `201` with `code`, `token`, `you`, `party`. Creation is capped per IP and by the service-wide party limit. |
| `POST /api/parties/{code}/join` | Same body. `404` unknown code, `409` full, `422` no identity. The code is normalised first, so lower case, spaces, and `O`/`I`/`L` typed for `0`/`1` all work. |
| `GET /api/parties/{code}` | Full snapshot. Needs `Authorization: Bearer <token>`. |
| `POST /api/parties/{code}/leave` | Give up the slot. Needs the bearer token. |

### WebSocket — `/ws/parties/{code}`

Pass the party token in `Authorization: Bearer <token>` during the WebSocket
handshake. Tokens are intentionally not accepted in the URL, which prevents
them from being recorded in common HTTP access logs.

A browser cannot set that header on a WebSocket, so the web player offers the
token as a subprotocol instead: `Sec-WebSocket-Protocol: sonora.v1,
sonora.token.<token>`. The server answers `sonora.v1` and never echoes the
token. The browser's `Origin` must be in `JAM_ALLOWED_ORIGINS`.

Client → server:

```jsonc
{"type": "ping",    "clientMs": 1757630000000}
{"type": "sync"}                                   // re-send me the state
{"type": "syncQueue"}                              // my queue copy is stale
{"type": "report",  "positionMs": 42210, "isPlaying": true}
{"type": "control", "action": "play",        "positionMs": 42000}
{"type": "control", "action": "pause",       "positionMs": 42000}   // positionMs optional
{"type": "control", "action": "seek",        "positionMs": 90000}   // required
{"type": "control", "action": "setTrack",    "track": {…}, "positionMs": 0, "isPlaying": true}
{"type": "control", "action": "setQueue",    "queue": [{…}], "queueIndex": 0}
{"type": "control", "action": "queueAdd",    "tracks": [{…}], "playNext": false}
{"type": "control", "action": "queueRemove", "videoId": "…"}
{"type": "control", "action": "queueClear"}
{"type": "control", "action": "queueMove",   "fromIndex": 2, "toIndex": 5, "videoId": "…"}
{"type": "control", "action": "next"}
{"type": "control", "action": "previous"}
{"type": "control", "action": "setHostOnlyControl", "enabled": true}   // host only
```

`setMaxMembers`, `kick` and `setHostOnlyControl` are host-only and answer
`403 host_only` to anybody else. While `hostOnlyControl` is on, so is every
action above them in that list — `play`, `pause`, `seek`, `setTrack`,
`setQueue`, `queueAdd`, `queueRemove`, `queueClear`, `queueMove`, `next`,
`previous` and `setAutoplay` — which is what makes the restriction real rather
than a matter of the app hiding its own buttons.

The flag travels on the `members` frame, alongside `maxMembers`, and in the
snapshot; it is deliberately not on the state frame, which rides the heartbeat.
Absent from either — an older server — it reads as `false`, which is the
behaviour the feature shipped with.

A `bye` frame carries a `reason`: `left` when a member gives up their own slot,
`kicked` when the host removes them. The server holds no grudge — a removed
device may rejoin immediately as far as it is concerned — but the reason lets a
client shut its own door, which is what the Android app does for 24 hours.

A `track` is `{videoId, title, artist, thumbnailUrl, durationMs, fromAutoplay}` — enough to
identify and to *show* a song, and nothing more. Stream URLs, sources, quality
and download state stay each device's own business, so two people in a party can
be on different sources at different bitrates and still be in the same place.

Playback state also carries `startedBy` and `startedByName`, identifying the
member who selected the current track. They change only with the track;
`updatedBy` continues to identify the most recent play, pause, seek, or track
control. Keeping the name in the state preserves the attribution if that member
leaves before the song ends.

Server → client:

```jsonc
{"type": "welcome", "you": {…}, "party": {…}, "serverMs": …}
{"type": "pong",    "clientMs": …, "serverMs": …}
{"type": "state",   "playback": {…}, "serverMs": …}
{"type": "queue",   "queue": {"seq": 3, "index": 1, "items": [{…}]}, "serverMs": …}
{"type": "members", "members": [{…}], "maxMembers": 5, "serverMs": …}
{"type": "error",   "error": "rate_limited", "message": "…"}
{"type": "bye",     "reason": "left"}
```

Every mutation bumps `playback.seq`. **Clients must ignore any state whose `seq`
is not greater than the last one they applied** — that is what makes two people
hitting pause at the same moment settle instead of oscillate. A control is
broadcast to the sender too, so the controlling device re-anchors off the same
frame as everyone else rather than running on a state it predicted locally.

### The queue travels separately

**`state` does not contain the queue.** It carries `queueSeq`, `queueIndex` and
`queueLength`, and that is all. The list itself arrives:

- **whole, in a snapshot** — `welcome` and `GET /api/parties/{code}` both carry
  `party.queue`, because a device that has just arrived has no other way to
  learn it;
- **on change** — a queue control broadcasts a `queue` frame *before* the
  `state` frame, so nobody ever holds a state pointing at an index in a list
  they have not been given;
- **on request** — a client whose `queue.seq` disagrees with the `queueSeq` in a
  state frame sends `syncQueue`. That is the self-healing half: a missed queue
  broadcast is noticed on the very next heartbeat rather than lived with.

This split is the single biggest thing keeping the service cheap. The state
frame goes to every device every few seconds forever, and the queue is the one
field in it that is both large and almost never different — a 50-track queue on
the heartbeat was roughly twenty times the bytes of everything else combined,
paid continuously, on other people's mobile data. Adding a field to `ToWire`
that grows with the queue puts all of that straight back; put it in
`QueueToWire` instead.

### Shared queue limits and delta moves

To keep memory, bandwidth, and latency strictly bounded:

- **Upcoming limit** (`JAM_MAX_UPCOMING_QUEUE`, default 25): A party holds at
  most 25 upcoming songs (excluding the active track). Additions past 25 are
  clamped or rejected with `queue_full`.
- **Delta actions**: Rather than replacing the whole array on every gesture,
  clients send lightweight deltas (`queueAdd`, `queueRemove`, `queueClear`,
  `queueMove`).
- **Race condition resilience**: `queueMove` carries an optional `videoId`
  alongside indices. If concurrent network lag (e.g. 800 ms mobile latency) or
  a track completion shifts indices, the server resolves `fromIndex` from the
  track's `videoId` under the party lock, preventing misplaced drops.
- **Repeated tracks**: the queue keeps its history, so it can hold the playing
  track twice. `setQueue` keeps the sender's `queueIndex` when it names the
  playing track, and `setTrack` without one takes the copy nearest the current
  index (the next slot first) rather than the first copy from the top.
- **AutoPlay de-duplication**: `queueAdd` drops `fromAutoplay` tracks already
  waiting after the current one (or repeated in the batch). A batch that is
  entirely such tracks succeeds without changing the queue. Hand-queued tracks
  are never filtered.

## Deploying to Oracle Cloud (Always Free)

An alternative to Render is one Always Free
`VM.Standard.E2.1.Micro` (1 OCPU, 1 GB) on Ubuntu 24.04 in ap-mumbai-1, with
Caddy in front for HTTPS and WebSockets. Files are in `deploy/`.

1. **Create the VM**: Compute -> Instances -> Create. Image *Canonical Ubuntu
   24.04*, shape *VM.Standard.E2.1.Micro* (tagged Always Free), public subnet,
   public IPv4 on, paste your SSH public key.
2. **Open 80/443 in the VCN**: Networking -> VCN -> Security -> *Default
   Security List* -> Add Ingress Rule: source `0.0.0.0/0`, TCP, destination
   ports `80,443`.
3. **DNS**: an `A` record for the host name pointing at the VM's public IP.
   It has to resolve before step 4 can get a certificate.
4. **Install** (from a copy of `backend/` on the VM):

   ```sh
   sudo DOMAIN=jam.example.com bash deploy/setup.sh
   ```

   It installs Go, builds the server into `/opt/sonora-jam`, runs it as the
   `sonora-jam` systemd service on `:8000`, installs Caddy for the domain, and
   opens 80/443 in the VM's own iptables. Oracle's Ubuntu images carry a REJECT
   rule besides the security list, so both have to be opened. Re-run the same
   command to deploy a new build.

Check readiness with `curl https://<domain>/readyz`. The Oracle deployment
workflow requires the repository variable `ORACLE_PUBLIC_ORIGIN` to contain
the Oracle VM's actual public HTTPS origin (for example,
`https://jam.example.com`, no API path). It validates this setting before
connecting to the VM, then checks that same origin's `/readyz` response after
deployment. This is separate from the Render instance and avoids reporting a
different server as healthy. Configure the variable before the next Oracle
workflow run. Logs are in
`journalctl -u sonora-jam` and `journalctl -u caddy`.

## Deploying to Render

The blueprint is `render.yaml`, but Render reads blueprints from the repository
root and this one lives in `backend/`. Either copy it up a level, or create the
service by hand — which is one screen:

- **New → Web Service**, connect this repo
- **Root Directory** `backend`
- **Runtime** Go
- **Build Command** `go build -o server .`
- **Start Command** `./server`
- **Health check path** `/readyz`
- **Instances** 1

Then point the app at `https://<service>.onrender.com`, by adding this to
`local.properties` at the repository root:

```properties
LISTEN_TOGETHER_SERVER=https://<service>.onrender.com
```

That becomes `BuildConfig.LISTEN_TOGETHER_SERVER` and seeds the address box on
the Listen Together screen. It is only a default — anything typed into that box
wins and persists, so running your own copy of this server never means editing
the build. `local.properties` is gitignored, so a fresh checkout builds with an
empty default and simply asks for an address the first time the screen is
opened.

Two things about Render specifically:

- **Keep it to one instance.** A party lives in the memory of the instance
  holding its WebSockets, so a second instance is a second, disjoint set of
  parties, and a join lands in whichever one the load balancer picked. Outgrowing
  that is a Redis pub/sub swap behind `PartyStore` — nothing above it moves.
- **The free plan spins down after ~15 minutes idle**, which closes every
  WebSocket and drops every party, and the next request then waits ~30 s for a
  cold start. Fine for development; for real use this wants the paid instance
  type, where the process stays up (or a free uptime monitor pinging `/healthz`
  every 12 minutes).

### Environment

Every one of these is optional — `config/config.go` carries the same defaults.

| Variable | Default | |
|---|---|---|
| `JAM_MAX_MEMBERS` | `5` | Devices per party. |
| `JAM_STATE_HEARTBEAT_MS` | `5000` | How often the truth is re-stated. |
| `JAM_PLAY_LEAD_MS` | `350` | How far ahead a resume is scheduled. |
| `JAM_MAX_UPCOMING_QUEUE` | `25` | Maximum upcoming tracks in shared queue. |
| `JAM_MAX_QUEUE_LENGTH` | `26` | Initial queue limit when no current track is identified. |
| `JAM_MAX_QUEUE_HISTORY` | `100` | Maximum already-played tracks retained during queue mutations. |
| `JAM_DISCONNECT_GRACE_MS` | `45000` | How long a lost socket keeps its slot. |
| `JAM_EMPTY_PARTY_TTL_MS` | `120000` | How long an empty party survives. |
| `JAM_PARTY_MAX_AGE_MS` | `43200000` | Hard ceiling on a party's life. |
| `JAM_CONTROL_RATE_PER_SECOND` | `25` | Per-member control ceiling. |
| `JAM_FRAME_RATE_PER_SECOND` | `30` | Per-member transport limit including ping and sync. Social events have a separate 8/s budget with a burst of 12. |
| `JAM_MAX_PARTIES` | `50` | Maximum concurrent parties. Conservative default for Render Free (250 sockets at five devices each). |
| `JAM_CREATE_RATE_PER_MINUTE` | `2` | Maximum new parties per client IP per minute. |
| `JAM_JOIN_RATE_PER_MINUTE` | `30` | Maximum join attempts per IP per minute. |
| `JAM_PREVIEW_RATE_PER_MINUTE` | `120` | Maximum public room and invite previews per IP per minute. |
| `JAM_RATE_LIMIT_MAX_ENTRIES` | `10000` | Maximum tracked client IPs before new creations are rejected, preventing the limiter itself from growing without bound. |
| `JAM_REQUEST_MAX_BYTES` | `16384` | Maximum REST request size. |
| `JAM_WEBSOCKET_MAX_BYTES` | `16384` | Maximum incoming WebSocket message size. |
| `JAM_CONNECTION_IDLE_MS` | `900000` | Close a WebSocket that sends no message for 15 minutes. |
| `JAM_ALLOWED_ORIGINS` | *(none)* | Comma-separated browser Origin allowlist. Native clients send no Origin and remain supported. |
| `JAM_TRUST_PROXY` | `false` | Read `X-Forwarded-For` for rate limiting only when a trusted proxy terminates requests. |
| `JAM_PUBLIC_ORIGIN` | *(none)* | Public origin emitted verbatim in invite deep links, e.g. `https://party.example.com`. Set it when TLS terminates upstream and `X-Forwarded-Proto` may be rewritten or dropped along the way. |
| `JAM_ANDROID_CERT_SHA256` | Sonora release signing certificate | Override with comma-separated SHA-256 fingerprints if distributing an APK signed with a different certificate. Use 32 colon-separated hex bytes per certificate. The server serves them at `/.well-known/assetlinks.json` for `moe.susil.sonora`. |
| `PORT` | `8000` | Port the server listens on. |

## Layout

```
clock/clock.go        The one clock, monotonic so anchors never jump
codes/codes.go        Six-character codes, and reading a mistyped one charitably
config/config.go      Environment knobs
hub/hub.go            Who holds a socket, and how a frame reaches everyone
party/party.go        Party, Member, PlaybackState — the sync rule, in-memory state
protocol/protocol.go  Action and frame-type names
main.go               REST routes, the socket loop, the heartbeat ticker
main_test.go          REST endpoints and WebSocket integration tests
party/party_test.go   Capacity limits, queue limits, delta moves, step
```

### Website development mode

Set `DEVELOPMENT=true` in the backend service environment and restart the service to show “Coming soon” only when visitors activate GitHub or download links on the public pages. Unset it or set `DEVELOPMENT=false` to restore the links. Online room invites and app deep links remain available. The website labels the Sonora 2.0 development highlights separately from published stable releases; nearby rooms are discovered and joined in the Android app and do not appear in public server counts. In normal mode, the download section only links published stable APKs and clearly distinguishes development builds.

### Whispers

Deploy the Go server first. Require TLS and forward the X-Sonora-Key header on chat upgrades. Updated clients and servers disable legacy chat. Playback remains available. No server decryption key is needed.

Each membership generates an in-memory X25519 key pair. Registration changes and member removals rotate the roster epoch. Clients encrypt each payload with a fresh AES-256-GCM key and wrap it separately for each recipient using authenticated HPKE (X25519, HKDF-SHA256, AES-128-GCM). The wraps bind the encrypted body digest and routing header. Verify the device count and safety code out of band after changes. The relay distributes identities and can substitute keys if listeners skip verification. Compromise of a membership key can expose recorded messages for that membership.

The relay validates audience, epoch and rate limits. It keeps up to 40 encrypted group messages for reconnects, indexed by recipient and deduplicated by sender and clientId. Reactions are transient. Text validation happens on receiving devices. Metadata, playback, presence, polls and votes remain visible. Test on multiple devices and review the protocol before a production rollout.

### Party interactions

The chat welcome includes a `social` snapshot. Deploy the Go service before
the updated Android client. Hosts can enable private chat for the current
room, pin a public message, start or close an advisory poll, and opt into
ranking upcoming tracks by votes. The server checks host permissions.
Votes and poll choices are visible to room members. Voting never skips a song.

Private chat defaults to off. A `direct` frame carries the recipient member ID
and the current chat generation. The service routes ciphertext to the recipient and sender.
They are absent from room history and recaps, with no offline delivery.
Turning private chat off invalidates the generation and clears client threads
when clients receive the new snapshot. Public lyric dedications are visible
to everyone. Recaps are computed locally from the part of the session observed
by the device and show up after leaving a room with recorded playback.

### Listen Together performance

The WebSocket query parameter `compact=1` opts into absolute presence, vote and ballot patches and batches of up to 12 untargeted reactions over 45 ms. Each welcome restores full state. Older clients keep individual events and full snapshots. Playback and queue updates take priority over chat between writes. A full durable queue disconnects that client. Ephemeral typing and emoji can expire or be discarded.

Active minute logs count transport frames waiting over 100 ms, expired or dropped effects, frames saved by batching and social throttling. RTT above 250 ms and absolute player drift above 1500 ms are counts over client samples. These measurements use existing reports and do not adjust playback. Compare similar room sizes and message rates before drawing conclusions about latency.

### Independent chat transport

Deploy the Go backend first, then update Android. Keep both routes on the same instance because membership lives in memory. Forward WebSocket upgrades and Authorization on both paths. No new service or environment variables are required.

- Android requests `/ws/parties/{code}?compact=1&split=1&cipher=hpke1`. Without a negotiated cipher and chatKey, only playback is available.
- With a key, the app opens `/ws/parties/{code}/chat?generation={chatKey}` using the same bearer token. The key binds chat to one playback connection. The separate chat welcome restores public history and settings. Direct messages remain live only.
- Chat retries use jittered backoff. Disconnecting chat leaves playback, clock sync and membership intact. Replacing playback invalidates its chat socket.
- Each chat reader feeds an ordered 16-entry queue. Concurrent workers are limited across rooms. Busy workers shed typing and untargeted reactions, while messages wait for capacity and remain subject to existing per-member rate limits.
- Compare minute counters `chat_opens`, `chat_shed` and `chat_backlogs` with playback queue delay and drift. A chat open includes both initial connections and retries. Each updated party member uses two sockets.


The status page and Caddy probes now reach the real Go process. On SIGTERM the service rejects new room connections, shuts down HTTP and closes sockets. Room state remains ephemeral; a restart is not a room migration. Numeric config values are validated at startup. The website accepts invite links for the configured public origin (or raw codes), so set `JAM_PUBLIC_ORIGIN` to your actual canonical HTTPS origin.



## Website and Control Center

The Railway deployment serves the public site at `/`, online joining at
`/listen-together`, and public per-service status at `/status` and
`GET /api/site/status`. The optional authenticated Control Center at `/control`
and `/api/control` exposes aggregate metrics, never account names, room codes,
private conversations, authentication secrets, storage URLs or file paths.

Set variables on **Sonora-music**, not the PostgreSQL service:

| Variable | Purpose |
|---|---|
| `SONORA_INBOX_DATABASE_URL` | Railway Postgres private connection reference `${{Postgres.DATABASE_URL}}` (same project/environment). A TLS-enabled DSN with a finite connect timeout is recommended for other deployments. |
| `SONORA_ADMIN_PASSWORD` | Unique password of at least 8 characters (a longer random password is strongly recommended); leave unset to disable both admin routes (404). Do not commit or share it. |
| `JAM_PUBLIC_ORIGIN` | Canonical HTTPS website origin (e.g. `https://sonora-music-production.up.railway.app`). |
| `JAM_TRUST_PROXY` | Set true only behind a proxy that replaces trusted forwarding headers; required for TLS-terminated HTTPS admin access. Never expose the Go port directly. |
| `SONORA_ROOM_MAINTENANCE` | Optional true to refuse **new** online rooms while allowing existing membership and playback. Default false. Changing Railway variables normally creates a deployment, which may close current rooms. |
| `DEVELOPMENT` | Keep true until public stable APK downloads are intended. |

To open the dashboard after deploying this branch, visit
`https://sonora-music-production.up.railway.app/control` over HTTPS and use
username `admin` and the value of `SONORA_ADMIN_PASSWORD`. Browser HTTP Basic
credentials are scoped to the origin and may last until the browser session ends;
use a private window on shared devices. The dashboard is read-only, rate-limited
and disabled without a sufficiently long secret. Manage Railway variables,
deployments, backup schedules, CPU utilization and process RSS in Railway itself.
Hidden Sessions keeps its separate authenticated editor; do not expose that editor
or its privileged API through the public server.

The public status page reports online room availability independently from inbox
storage. The background PostgreSQL probe shares the existing connection pool,
checks both inbox tables every 30 seconds, and caches the result; public visitors
never trigger a database query. A file-backed inbox can only be reported
configured, not guaranteed writable. Probe failure is not proof that music
playback or nearby sessions are down. `/readyz` remains the process/room readiness
probe for Railway; a Whispers database outage must not restart otherwise healthy
rooms. Dashboard telemetry includes the last complete minute of client-reported
RTT/drift samples and transport counters, not a guarantee of delay-free playback.
Go memory is runtime-managed memory, not machine RAM utilization.

Inbox requests and socket handshakes have a bounded shared admission queue (64 requests); live inbox sockets are limited to 512 across the process and four per account.
Database work uses request deadlines, statement/lock timeouts and a finite
connection lifetime; temporary failures return retry hints. Existing encrypted
message protocol, retention and authentication are preserved. PostgreSQL still
serializes writes using an advisory lock; one replica is supported.
On a process restart, online playback and inbox sockets receive a service-restart
close code and clients can reconnect to surviving services. Room membership and
encryption epochs are still ephemeral; a full server restart **does not restore
rooms**. Do not add multiple replicas until shared room state, authenticated
recovery, a cross-instance WebSocket relay, and multi-device tests exist.
Nearby/LAN rooms remain independent.

The updated website streams embedded media using seekable readers and conditional
ETags instead of copying entire videos for every request, falls back to still
previews on media errors, uses theme-aware branding and keeps stable APK metadata
cached only briefly in the browser. Older app screenshots remain labeled as
previews until fresh captures are available. No production deployment or database
migration should be inferred from this branch alone.

Before deployment, review `go test -race ./...`, public site smoke tests, and
real phone-to-phone online/LAN/Whispers reconnect tests on a staging service.
Use a disposable database for integration tests. Rotate the admin password if
it is ever exposed. Keep the existing `SONORA_INBOX_MONITOR_TOKEN` for API-based
monitoring if used; dashboard credentials are independent.
