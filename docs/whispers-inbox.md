# Whispers inbox preview

Open Settings → Whispers and register a username on each of two devices. Request the other username, accept on the second phone and tap Chat. Send text or use Android Share → Sonora Whispers for plain text lyrics, track URLs and playlist URLs. Review the draft before sending. Drafts are limited to 1,800 characters. The inbox refreshes every six seconds while visible. Room chat and LAN sessions remain separate.

## Server setup

Use one Go process behind HTTPS at the app's LISTEN_TOGETHER_SERVER origin. Set SONORA_INBOX_FILE to a new file path such as /data/private/inbox.json inside an existing private, writable persistent directory outside the web root. Leave the variable unset to disable the API. Do not log X-Sonora-Inbox. Run go test ./... from backend before deployment.

Use only with a small trusted group. Registration is open to anyone who can reach the endpoint, up to 100 accounts. Restrict deployment access accordingly. Every sync reads the entire file and each mutation rewrites it. The service retains the latest 100 messages per friendship. Blocking deletes both participants' shared history from the live store. Backups may retain older data.

## Privacy and limitations

The username and bearer credential stay in app-private storage on one device. There is no recovery after clearing data or uninstalling. The server stores usernames, token hashes, public keys, relationships, message participants, encrypted envelopes and optional notification topics. Android Keystore holds private keys. The app signs envelopes and encrypts each message using AES-GCM with RSA-OAEP key wrapping for both devices. First contact trusts the server's key directory. Later key changes pause sending. This experimental protocol has no independent audit, forward secrecy or replay protection. Avoid sensitive conversations.

Optional generic alerts require manually subscribing in ntfy to the displayed random topic on ntfy.sh. Anyone with the topic can monitor or publish alerts. The provider sees timing and subscription metadata. Disable alerts in Whispers and unsubscribe in ntfy to stop using the service. Delivery is best effort.

Before wider use, verify two-device delivery after a server restart, refusal of changed keys, alerts with the app closed, share cancellation, and blocking. Check existing online and LAN rooms separately.
