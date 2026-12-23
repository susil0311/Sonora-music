# Sonora Secret Mixtape (Vercel Backend)

Minimal zero-dependency Vercel backend + web editor for remotely updating Sonora's Secret Mixtape tracks without releasing an app update.

## Setup on Vercel

1. Deploy the `backend/secret-mixtape` folder to Vercel (`vercel --cwd backend/secret-mixtape`, or set **Root Directory** to `backend/secret-mixtape` in Vercel dashboard).
2. In your Vercel project, connect a **Redis / Upstash KV** database from the Marketplace (adds `KV_REST_API_URL` & `KV_REST_API_TOKEN`, or `UPSTASH_REDIS_REST_URL` & `UPSTASH_REDIS_REST_TOKEN`).
3. Add environment variable `ADMIN_SECRET` in **Vercel -> Settings -> Environment Variables** and redeploy.
4. Open `https://<your-project>.vercel.app/` in any browser, paste `ADMIN_SECRET`, add/reorder songs (YouTube Music URLs or 11-character video IDs), and click **Publish mixtape**.

## Wire into Sonora Android

Add your Vercel endpoint to `local.properties` (or pass `SECRET_MIXTAPE_URL` in your environment):

```properties
SECRET_MIXTAPE_URL=https://<your-project>.vercel.app/api/mixtape
```

When `SECRET_MIXTAPE_URL` is blank or unreachable offline, Sonora automatically falls back to its built-in mixtape tracks.

## Hidden Sessions editor

Deploy the API and public directory together. Build the Android app from the same revision.
Only the public URL belongs in Android. Keep the admin secret and the Redis token in Vercel.
The editor distinguishes unconfigured storage, connected empty storage, a published mix,
and stale data. Publishing requires configured storage and an admin secret.

- A published mix includes 1–12 tracks. Nonempty titles and artists take precedence over music metadata.
- The two heading lines are under App text. The title field above the intro is optional.
- Profile and unlock controls include the name, role, portrait, social profiles, note, signature and hints. Use a public HTTPS image and direct t.me or instagram.com profile URLs. These values are public. Clear a field to restore its local default.
- Labels are plain text overrides. Blank labels use Android resources. A track note takes precedence over a custom default note. Each track may also have a longer Between us message; blank messages use the localized song-specific text, or the collection intro on the opening track. Messages travel with tracks when reordered and are preserved in backups.
- shuffleAfter is -1 for ordered playback or 0–12 for the number of opening songs held in order.
  The selected song always leads. Party playback follows the host queue.
- Open the developer profile to refresh. A warm server may reuse reads for 15 seconds.
  The app accepts stored and stored-stale responses, then uses the last saved published feed or bundled playlist on failure.
  Debug builds log only the source and count under HiddenSessions.

Run `npm test` in this folder. Tests use simulated Redis and editor controls and never publish to production.

## Studio publishing and history

The editor has an illustrative app preview, five editing tabs, track thumbnails, keyboard/touch reorder buttons and desktop drag-and-drop. Local drafts store collection fields only, never the admin secret. Restore a draft explicitly and review the change summary before publishing. Metadata lookup uses YouTube oEmbed only after an administrator enters the secret; the returned channel is a hint, not guaranteed artist credits.

Deploy the public directory and API together. The GET response includes `X-Mixtape-Revision`. Editor writes must supply `expectedRevision` in the JSON body; concurrent writes fail with HTTP 409 rather than replacing a newer revision. Redis uses an atomic EVAL to compare the revision, write the new mix and keep up to ten historical versions. Authenticated GET `?history=1` retrieves prior versions, which can be restored as an unpublished draft. Existing stored mixes without a revision are migrated on their next publish. No changes to the Android public GET contract are needed. Public GET remains cross-origin; admin requests stay same-origin and require the secret.

## Move a mixtape to a new platform or database

1. Open the existing Hidden Sessions editor and load the published version (or finish your edits).
2. Under **Backup & restore**, select **Download backup**. The UTF-8 JSON file includes the complete current collection: every text override, profile links, song list, per-track notes and shuffle order. It can include edits that have not been published yet. The format is versioned (version 1); old public API JSON responses can also be uploaded. If the old host cannot be redeployed with this editor, save its current published `/api/mixtape` JSON response as a .json file (check that it contains the intended collection, not fallback tracks), then upload that instead.
3. Deploy the complete editor and API to the new host and configure its own Redis and admin secret. Open the new editor and wait for it to load the destination collection (a new database loads the defaults).
4. Select **Upload backup** and choose the file. The editor validates and loads the file as an unpublished draft; inspect the preview and change summary.
5. Enter the destination admin secret and select **Publish mixtape**. Confirm the changes. Reload to verify the restored content.

The backup contains public collection content only. It never carries the admin secret, Redis credentials, source revision, historical versions, or other deployment configuration. The destination's revision is retained for safe concurrent publishing. A malformed, oversized or unsupported file is rejected before changing the draft. Keep a backup before changing storage providers. This workflow transfers the current mixtape configuration, not the audio files themselves.
