# Nearby Listen Together (Android)

The Online mode continues to use the configured Sonora room server. Nearby mode
hosts an in-memory room on one Android device. Devices must be on the same
directly connected private/link-local network with peer traffic allowed. Android
NSD advertises the room's public code and listener name; it never advertises
account credentials or encryption keys. The host’s share invitation lists local
IPv4 addresses and port for manual joining when multicast discovery is blocked;
manual addresses are restricted to directly attached private/link-local subnets. A six-digit comparison on both devices
authenticates the ephemeral P-256 key exchange before admission. Fresh directional
AES-GCM session keys protect frames, with authenticated replay counters. Reconnect
keys are in memory only and expire with the membership. Room chat is protected
on each connection, not end-to-end against the host; private messages and other
online social features are intentionally not offered in Nearby mode.

The room sends the same playback/queue/member frames consumed by PartySync.
It does not send audio bytes, local file paths, or YouTube credentials. Devices
resolve catalog tracks independently; offline listening requires an existing
download. Access point client isolation, multicast filtering, and Android
background restrictions may prevent discovery or hosting. The host is the server;
leaving or closing the host ends the session. If the host is temporarily lost,
guests attempt to reconnect for about 40 seconds.

## Verification checklist
- Host and join without a Google account, on Wi-Fi and a phone hotspot.
- Compare matching six-digit codes; reject a mismatch/cancel/full room.
- Play, pause, seek, queue add/move/remove, next/previous and host-only control.
- Confirm chat sender identity, reactions, kicking, and no direct messages.
- Disconnect a guest briefly and reconnect without repairing; expire after grace.
- End the host session and confirm guests leave, and online rooms still work.
- Play a local content URI on one phone; room playback remains private.
- Check discovery and network-change behavior on Android 13–16 devices.
