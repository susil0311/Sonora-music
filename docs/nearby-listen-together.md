# Nearby Listen Together (Android)

Online mode still uses the selected Sonora server. Nearby mode uses an on-device
room authority and does not require a Google account or public room backend.
Both devices must be on a directly connected private/link-local network with
peer traffic allowed.

## Discovery and safety

Android NSD discovers rooms on the local network. Optional Android 12+ BLE
discovery advertises only an IPv4 endpoint and public room code. QR invitations
are scanned in Sonora using the system camera or pasted into Nearby; manual
joining accepts only numeric IPv4 endpoints on the current subnet. All of these
are discovery methods, not authentication. Compare the six-digit SAS on both
devices before admitting someone. The connection derives directional AES-GCM
keys from P-256 ECDH and fresh nonces. The host can lock the room against new
members, kick members, or restrict playback controls. Public room chat is
encrypted per connection, not end-to-end against the host. Private messaging
remains an online-only feature.

## Playback

Each device resolves catalog tracks using its own sources. The host adapts the
scheduled start lead to reported RTT (150–450 ms). Existing queue prefetch and
clock reconciliation are reused; nearby playback also gently adjusts speed for
small drift and seeks for larger persistent drift. The host smooths measured RTT samples and excludes disconnected listeners from the scheduled start estimate. Unknown/zero track durations no longer clamp the playhead to zero. Member presence reports
listening, buffering or paused. A connected-device foreground service keeps
hosting alive while the screen is off. Android background restrictions, access
point isolation and multicast filtering can still affect discovery or hosting.

## Local audio

Private local playback remains private unless the host explicitly selects an
audio document through the system picker. An intentionally shared file is
bounded to 24 MiB / one hour, copied to app-private temporary storage, sent in
authenticated encrypted chunks, and checked against a SHA-256 digest. The host
publishes the new track only after connected recipients acknowledge the transfer.
New or rejoining listeners can request the current shared file. Audio is not a
permanent download; room closure removes the temporary copies. Upcoming
catalog tracks are retained; the previous shared file is replaced. File sharing
requires ownership or permission to share the selected audio.

## Hosting handoff

The host can hand off and leave by selecting a connected listener. The listener
explicitly accepts the foreground hosting responsibility. The existing host
freezes mutations, prepares the successor with the queue/playback snapshot,
generates fresh per-member reconnect keys, and sends the authenticated redirects.
The room code is retained. The old host leaves; connected listeners reconnect.
This is a planned handoff, not automatic failover following a crashed host.
Shared local audio cannot be handed off, and listeners disconnected during the
handoff may need to rejoin manually.

## Reconnect and temporary chat history

After a connection loss a paired listener has up to 65 seconds to retry while the host retains disconnected memberships for 75 seconds. Rediscovery can find the same room at a changed private address, but the original host identity and pairing key must authenticate the connection. BLE results expire after 25 seconds without an advertisement. The host refreshes its advertised address on network changes. Network isolation, multicast restrictions, permission denial, or a host crash can still prevent reconnection.

Updated hosts retain the last 40 room messages in memory to recover missed messages, replies, attached reactions and deletions during a reconnect. History is scoped to the listener's existing membership and never replayed from before the listener joined. Send retries reuse the message ID and echo the existing message only to its original sender. LAN chat is not a persistent inbox; it has no offline delivery, no private messages, and history is not transferred to a successor host. Older hosts continue to use the prior unacknowledged chat protocol.

Online connections use a bounded welcome/clock-reply watchdog, sequential connection-scoped playback controls, and a throttled queue resync request. Controls are not replayed after reconnect. The server may extend the configured start lead to at most 900 ms based on fresh smoothed RTT measurements from connected members (higher operator-configured values remain unchanged). The room UI shows transport mode and RTT rather than treating RTT as proof of exact playback alignment.

## Social and local history

Queue voting, advisory polls, reactions, dedications and song requests use the
existing room chat UI. The device keeps up to ten small session summaries
without chat bodies, private files or member names; history can be cleared.
The existing session recap remains available.

## Verification checklist
- Host and join without signing in over Wi-Fi and a phone hotspot.
- Try NSD, optional BLE, QR photo, pasted link and manual address.
- Reject incorrect pairing codes; verify capacity and lock enforcement.
- Play, pause, seek, reorder, queue upvote, and monitor buffering and RTT.
- Share a permitted local audio file; verify transfer, synchronized playback,
  late join, network failure and temporary file cleanup.
- Accept and reject a planned hosting handoff; confirm queue preservation.
- Lock/unlock the phone; inspect the hosting notification and reconnect.
- Verify private local playback never publishes file URIs.
- Run online-room regression and Android API 26–36 two-device tests.

