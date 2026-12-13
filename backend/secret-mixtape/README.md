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
- Labels are plain text overrides. Blank labels use Android resources. A track note takes precedence over a custom default note.
- shuffleAfter is -1 for ordered playback or 0–12 for the number of opening songs held in order.
  The selected song always leads. Party playback follows the host queue.
- Open the developer profile to refresh. A warm server may reuse reads for 15 seconds.
  The app accepts stored and stored-stale responses, then uses the last saved published feed or bundled playlist on failure.
  Debug builds log only the source and count under HiddenSessions.

Run `npm test` in this folder. Tests use simulated Redis and editor controls and never publish to production.
