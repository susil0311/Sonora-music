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
small drift and seeks for larger persistent drift. Member presence reports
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
