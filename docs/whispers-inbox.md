# Whispers preview

Open the chat bubble on Home or Settings → Whispers. Choose a username, send a request by exact username, then open Chat after acceptance. Whispers uses its own device credential. Neither a listening room nor YouTube sign-in is required.

## Conversations

- Swipe right to quote or tap a bubble for reactions and replies. Reactions are attached to the selected message. Replies link back to the original. Long press for edit, delete, copy, forward and pin. Search and media views can load the retained history. Read times and typing signals are shared with the selected friend.
- Music lets you send the current online track with cover art and playback controls, preview a room invitation, or turn selected text into a lyric card. Use Android Share for plain text and music or playlist links. Confirm the draft before sending. Playback from a music card adds the song to the queue and is disabled during a listening session.
- Record up to 60 seconds, preview or discard the note before sending, and seek during playback. Timers apply to new outgoing messages. Expired entries disappear from view and are pruned on thread access. Server snapshots, recipient copies and quoted text can outlive a timer.
- Profile allows an avatar, display name and favourite artists and songs. Review queue suggestions before saving. Taste divides the number of shared entries by the number of distinct combined entries. Status sharing defaults off, covers online playback while the inbox is active and expires within 90 seconds.
- Verify compares a shared fingerprint. Check it over a trusted channel before sending sensitive data or accepting a changed key. Block removes the shared server history for both people. Report records the reporter, subject and time for the operator in the reporter's Reports map. Review reports manually. Rate limits apply to signups, requests and messages.

## Deployment

Run one backend process behind HTTPS. Set LISTEN_TOGETHER_SERVER to that origin for Android. Forward WebSocket upgrades on /api/inbox/live. Redact X-Sonora-Inbox and X-Sonora-User from logs. Live events only signal that a sync is needed. The client retries over HTTPS when live updates are unavailable.

Choose a storage option. With neither configured the API stays disabled.

- Set SONORA_INBOX_DATABASE_URL to a private PostgreSQL URL with TLS and a connect timeout. The role needs permission to create the sonora_inbox and sonora_inbox_attachments tables on first use and read and write them. The first table has one JSONB row per account and thread. Larger encrypted envelopes are stored separately. PostgreSQL removes the file mode account cap. Writes are serialized and sockets are local to one process. Load-test before expanding access.
- For small installations use SONORA_INBOX_FILE with a path in an existing private persistent directory outside the web root. This mode retains the 100-account cap and rewrites the entire file.
- SONORA_INBOX_HISTORY sets the thread limit from 1 to 500. The default is 100. Lower values trim old entries when a conversation is accessed.

To migrate, stop old writers and back up the JSON file. Set SONORA_INBOX_DATABASE_URL and SONORA_INBOX_IMPORT pointing to the old file on the backend host. On first access an empty table imports the file transactionally. A populated table is left alone. Verify two accounts and their messages before removing SONORA_INBOX_IMPORT and the old file setting. Preserve the offline backup securely.

## Optional notifications

Register the Android application in Firebase. Supply the four client values as GitHub Actions secrets or local.properties values. WHISPERS_GOOGLE_APP_ID maps to mobilesdk_app_id, WHISPERS_GOOGLE_API_KEY to current_key, WHISPERS_GCM_DEFAULTSENDERID to project_number and WHISPERS_PROJECT_ID to project_id. These client identifiers ship with the APK. Restrict the Android API key to the application and signing certificate.

On the server set SONORA_FCM_CREDENTIALS to the path of a mounted service account JSON file authorized to send Firebase Cloud Messaging messages. Keep this file out of source control and the APK. Enable notifications in Profile and grant Android permission. Google sees device and delivery metadata. The notification carries no message content. Disable previous ntfy alerts separately and unsubscribe from the topic.

## Recovery and privacy

Make a password-protected backup in Profile. It includes a bearer credential and a separate archive of recent verified permanent text entries up to 5,000 characters each. Voice and expiring messages are excluded. The archive is limited to 16 MB. Keep the password and file separate. Anyone with both can take over the account. The server does not store your password.

Restore from the registration screen on a new device. Successful restore rotates the token and public keys. Old backups stop working for login. Make a new backup immediately. Non-exportable device keys stay on the original device, so old encrypted messages cannot be reopened in the live conversation. Open the restored text archive with the original password. Keep the old archive separately because subsequent backups only include the current live history. Ask contacts to verify the new code.

Message bodies use AES-GCM, RSA-OAEP key wrapping and RSA signatures. Profile and relationship data, timestamps, read receipts, reports, status, device tokens and typing metadata are visible to the server. First contact relies on the server's key directory. Biometric lock protects the screen. This experimental protocol lacks forward secrecy and replay protection. Independent security review remains outstanding.

## Validation

Run go test -race ./... from backend. Set WHISPERS_TEST_DATABASE only to a fresh disposable test database for the migration test. Before rollout test two phones, live delivery after reconnect, offline notifications, a changed fingerprint, expiry, biometric relocking, backup restoration, voice playback, music queue insertion and both online and LAN rooms.

## Conversation redesign and server updates

The chat list displays friends ordered by latest activity. Search matches usernames and display names. Message previews are decrypted on the phone only for contacts with pinned keys. For new contacts, timed messages and large attachments, the list uses a generic preview. Requests and blocked accounts have their own tab. The conversation has a date-grouped timeline, attachment controls, reply preview and jump-to-latest action.

No new required Railway variables or account reset are required. The attachment table is created automatically. Existing encrypted messages remain readable, and larger envelopes are moved into attachment storage on thread writes. The server uses exact primary-key lookups for friend summaries, does not resend unchanged message history to updated clients, and avoids loading history for typing signals. Send retries in the same app session reuse a request identifier, deduplicated against retained history. Existing clients continue to receive full history, but need the updated client to display structured replies, edits and reactions correctly. WebSockets close stale connections and the app coalesces overlapping syncs. The backend remains a single-process deployment; load testing and a security audit are still needed.

## Premium conversation controls

The updated client supports message editing and deletion by the original sender, encrypted per-message reactions, previews, quoted-message navigation, local pins, per-contact mute, delivered/read state, retry, shared media and searchable retained history (up to the configured 500-message maximum). History is loaded in expandable windows, with delta sync where possible. Retry is limited to the running app session. Contact QR invitations use the Sonora deep link. Presence and last-seen sharing are opt-in. Per-chat biometric lock and tint settings are local to the device. The account settings offer a text export and confirmed account deletion. Existing backups and recipient copies cannot be remotely erased.

Set optional SONORA_INBOX_MONITOR_TOKEN to a strong random secret to enable GET /api/inbox/monitor, with Authorization: Bearer <token>. This endpoint reports aggregate request/error counts, latency, storage readiness and active connections. Keep the token private. No message plaintext is logged by this endpoint. PostgreSQL still requires a single writer process and independent load/security testing.
