const crypto = require('node:crypto');

const STORAGE_TIMEOUT_MS = 5000;
const READ_TIMEOUT_MS = 2500;
const FRESH_MS = 15000;
const STALE_MS = 5 * 60000;
const STORAGE_KEY = 'sonora:secret_mixtape:v1';
const HISTORY_KEY = '{' + STORAGE_KEY + '}:history';
const HISTORY_LIMIT = 10;
const metadataCache = new Map();

// Atomically compare and publish instead of letting a stale editor overwrite
// another administrator. Keep a bounded history in the same Redis operation.
const PUBLISH_SCRIPT = `
local previous = redis.call('GET', KEYS[1])
local revision = 'empty'
if previous then
  local ok, decoded = pcall(cjson.decode, previous)
  if ok and type(decoded) == 'string' then ok, decoded = pcall(cjson.decode, decoded) end
  if not ok or type(decoded) ~= 'table' then return 'CORRUPT' end
  revision = decoded.revision or decoded.updatedAt or 'legacy'
end
if revision ~= ARGV[1] then return 'CONFLICT' end
if previous then
  redis.call('LPUSH', KEYS[2], previous)
  redis.call('LTRIM', KEYS[2], 0, tonumber(ARGV[3])-1)
end
redis.call('SET', KEYS[1], ARGV[2])
return 'OK'
`;

function revisionOf(payload) {
  return payload ? String(payload.revision || payload.updatedAt || 'legacy') : 'empty';
}

function queryValue(req, key) {
  if (typeof req.query?.[key] === 'string') return req.query[key];
  try { return new URL(req.url || '/', 'https://editor.invalid').searchParams.get(key); }
  catch { return null; }
}

let lastGood = null;
let readInFlight = null;

const DEFAULT_MIXTAPE = {
  title: '',
  subtitle: 'A little piece of my playlist.',
  intro: 'I was supposed to keep these songs a secret. But I think I can trust you.',
  caption: '',
  labels: {},
  shuffleAfter: 3,
  tracks: [
    {
      videoId: '_Z6wxp-WPjw',
      title: 'Munbe Vaa',
      artist: 'A.R. Rahman, Shreya Ghoshal, Naresh Iyer',
    },
    {
      videoId: 'CTQvEx3ajJA',
      title: 'Ennamo Edho',
      artist: 'Harris Jayaraj, Aalap Raju, Prashanthini, Emcee Jesz, Sricharan',
    },
    {
      videoId: 'VuhgLQUE0aQ',
      title: 'Hosanna',
      artist: 'A.R. Rahman, Vijay Prakash, Suzanne D’Mello, Blaaze',
    },
    {
      videoId: 'lkMHudxfO0M',
      title: 'Naan Un',
      artist: 'A.R. Rahman, Arijit Singh, Chinmayi',
    },
    {
      videoId: '-nBQFsq9UjQ',
      title: 'Mudhal Mazhai',
      artist: 'Harris Jayaraj, R. Prasanna, Hariharan, Mahathi',
    },
  ],
};

const labelKeys = new Set([
  "sessions_behind_music",
  "sessions_creator_name",
  "sessions_creator_role",
  "sessions_creator_avatar",
  "sessions_creator_telegram",
  "sessions_creator_instagram",
  "sessions_creator_note",
  "sessions_creator_signature",
  "sessions_unlock_hint",
  "sessions_unlock_curious",
  "sessions_unlock_intermediate",
  "sessions_unlock_found",
  "sessions_unlock_private",
  "sessions_open_envelope",
  "sessions_private_collection",
  "sessions_heading_first",
  "sessions_heading_second",
  "sessions_track_index",
  "sessions_between_us",
  "sessions_note_fallback",
  "sessions_play_track",
  "sessions_pause_track",
  "sessions_resume_track",
  "sessions_loading_track",
  "sessions_confirmation_heading",
  "sessions_confirmation_message",
  "sessions_confirmation_closing",
  "sessions_confirmation_signature",
  "sessions_dismiss_confirmation",
  "secret_mixtape_keep",
  "secret_mixtape_unavailable",
  "secret_mixtape_previous_track",
  "secret_mixtape_next_track",
  "secret_mixtape_host_locked",
  "secret_mixtape_retry"
]);

function storageConfig() {
  const url = (process.env.KV_REST_API_URL || process.env.UPSTASH_REDIS_REST_URL || '').trim().replace(/\/+$/, '');
  const token = (process.env.KV_REST_API_TOKEN || process.env.UPSTASH_REDIS_REST_TOKEN || '').trim();
  return url && token ? { url, token } : null;
}

async function readStoredMixtape() {
  const cfg = storageConfig();
  if (!cfg) return null;

  const res = await fetch(`${cfg.url}/get/${encodeURIComponent(STORAGE_KEY)}`, {
    headers: { Authorization: `Bearer ${cfg.token}` },
    signal: AbortSignal.timeout(READ_TIMEOUT_MS),
  });
  if (!res.ok) {
    throw new Error(`Storage read failed (${res.status})`);
  }
  const body = await res.json();
  if (!body || body.error || !Object.hasOwn(body, 'result')) throw new Error('Invalid storage response');
  if (body.result == null) return null;
  let parsed = body.result;
  for (let i = 0; i < 2 && typeof parsed === 'string'; i += 1) {
    parsed = JSON.parse(parsed);
  }
  if (!Array.isArray(parsed?.tracks) || !parsed.tracks.length) throw new Error('Invalid saved mix');
  return parsed;
}

async function publicMixtape() {
  if (lastGood && Date.now() - lastGood.loadedAt < FRESH_MS) return lastGood;
  if (readInFlight) return readInFlight;

  const read = (async () => {
    try {
      const stored = await readStoredMixtape();
      const hasStored = Array.isArray(stored?.tracks) && stored.tracks.length > 0;
      const result = {
        payload: hasStored ? stored : DEFAULT_MIXTAPE,
        source: hasStored ? 'stored' : storageConfig() ? 'default' : 'unconfigured',
        loadedAt: Date.now(),
      };
      if (readInFlight === read) lastGood = result;
      return lastGood || result;
    } catch {
      if (lastGood?.source === 'stored' && Date.now() - lastGood.loadedAt < STALE_MS) {
        return { ...lastGood, source: 'stored-stale' };
      }
      return { payload: DEFAULT_MIXTAPE, source: 'fallback-error' };
    } finally {
      if (readInFlight === read) readInFlight = null;
    }
  })();
  readInFlight = read;
  return read;
}

async function storageCommand(command, timeout = STORAGE_TIMEOUT_MS) {
  const cfg = storageConfig();
  if (!cfg) {
    throw new Error(
      'No Redis/KV storage configured. Connect Upstash Redis (KV_REST_API_URL / KV_REST_API_TOKEN or UPSTASH_REDIS_REST_URL / UPSTASH_REDIS_REST_TOKEN) in Vercel.',
    );
  }

  const res = await fetch(cfg.url, {
    method: 'POST',
    signal: AbortSignal.timeout(timeout),
    headers: {
      Authorization: `Bearer ${cfg.token}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(command),
  });
  const body = await res.json().catch(() => null);
  if (!res.ok || !body || body.error || !Object.hasOwn(body, 'result')) {
    throw new Error('Storage request failed.');
  }
  return body.result;
}

async function writeStoredMixtape(payload, expectedRevision) {
  const result = await storageCommand(['EVAL', PUBLISH_SCRIPT, '2',
    STORAGE_KEY, HISTORY_KEY, expectedRevision, JSON.stringify(payload), String(HISTORY_LIMIT)]);
  if (result === 'CONFLICT') return false;
  if (result !== 'OK') throw new Error('Storage could not publish.');
  return true;
}

async function historyMixtape() {
  const rows = await storageCommand(['LRANGE', HISTORY_KEY, '0', String(HISTORY_LIMIT - 1)]);
  if (!Array.isArray(rows)) throw new Error('History unavailable.');
  return rows.flatMap(raw => {
    try {
      let item = raw;
      for (let i = 0; i < 2 && typeof item === 'string'; i++) item = JSON.parse(item);
      return Array.isArray(item?.tracks) && item.tracks.length ? [item] : [];
    } catch { return []; }
  });
}

function textField(value, name, limit) {
  if (value == null) return '';
  if (typeof value !== 'string') throw new Error(name + ' must be plain text.');
  const cleaned = value.trim();
  if (cleaned.length > limit) throw new Error(name + ' must not exceed ' + limit + ' characters.');
  return cleaned;
}


function extractVideoId(input) {
  if (typeof input !== 'string') return '';
  const trimmed = input.trim();
  if (!trimmed) return '';
  if (/^[A-Za-z0-9_-]{11}$/.test(trimmed)) return trimmed;
  try {
    const u = new URL(trimmed);
    if (u.protocol !== 'https:' && u.protocol !== 'http:') return '';
    if (u.hostname === 'youtu.be') {
      const seg = u.pathname.replace(/^\/+/, '').split('/')[0];
      if (/^[A-Za-z0-9_-]{11}$/.test(seg)) return seg;
    }
    if (u.hostname !== 'youtube.com' && !u.hostname.endsWith('.youtube.com')) return '';
    const v = u.pathname === '/watch' ? u.searchParams.get('v') : null;
    if (v && /^[A-Za-z0-9_-]{11}$/.test(v)) return v;
    const parts = u.pathname.replace(/^\/+/, '').split('/');
    if (parts.length >= 2 && ['shorts', 'embed', 'live'].includes(parts[0])) {
      if (/^[A-Za-z0-9_-]{11}$/.test(parts[1])) return parts[1];
    }
  } catch {
    // Fall through cleanly if input wasn't a URL.
  }
  return '';
}

function validateProfileLink(key, value) {
  const hosts = {
    sessions_creator_telegram: ['t.me'],
    sessions_creator_instagram: ['instagram.com', 'www.instagram.com'],
    sessions_creator_avatar: [],
  };
  const allowed = hosts[key];
  if (!allowed) return;
  let url;
  try { url = new URL(value); } catch { throw new Error('Enter a valid HTTPS profile or portrait URL.'); }
  if (url.protocol !== 'https:' || url.username || url.password || url.port) {
    throw new Error('Use HTTPS without credentials or a custom port.');
  }
  if (allowed.length && (!allowed.includes(url.hostname) || !/^\/[A-Za-z0-9_.]+\/?$/.test(url.pathname) || url.search || url.hash)) {
    throw new Error('Use a direct profile URL on ' + allowed[0] + ' without query parameters.');
  }
}

function sanitizeMixtape(raw) {
  if (!raw || typeof raw !== 'object') {
    throw new Error('Request body must be a JSON object.');
  }
  if (!Array.isArray(raw.tracks) || raw.tracks.length === 0) {
    throw new Error('At least one track is required.');
  }
  if (raw.tracks.length > 12) {
    throw new Error('A mixtape can have up to 12 tracks.');
  }
  const seen = new Set();
  const tracks = raw.tracks.map((t, index) => {
    const videoId = extractVideoId(t && (t.videoId || t.url || t.id));
    if (!videoId) {
      throw new Error(`Track ${index + 1} has an invalid YouTube videoId or URL.`);
    }
    if (seen.has(videoId)) throw new Error(`Track ${index + 1} duplicates an earlier track.`);
    seen.add(videoId);
    const title = textField(t?.title, `Track ${index + 1} title`, 200);
    const artist = textField(t?.artist, `Track ${index + 1} artist`, 250);
    const note = textField(t?.note, `Track ${index + 1} note`, 500);
    const item = {
      videoId,
      title,
      artist,
    };
    if (note) item.note = note;
    return item;
  });

  const labels = {};
  for (const [key, value] of Object.entries(raw.labels ?? {})) {
    if (!labelKeys.has(key) || typeof value !== 'string' || value.length > 500) {
      throw new Error('Invalid label or label longer than 500 characters.');
    }
    if (value.trim()) {
      validateProfileLink(key, value.trim());
      labels[key] = value.trim();
    }
  }
  const shuffleAfter = raw.shuffleAfter ?? -1;
  if (!Number.isInteger(shuffleAfter) || shuffleAfter < -1 || shuffleAfter > 12) {
    throw new Error('Choose an ordered opening between 0 and 12 songs, or disable shuffle.');
  }
  return {
    title: textField(raw.title, 'Intro heading', 120),
    subtitle: textField(raw.subtitle, 'Subtitle', 180),
    intro: textField(raw.intro, 'Intro note', 1500),
    caption: textField(raw.caption, 'Caption', 300),
    labels,
    shuffleAfter,
    updatedAt: new Date().toISOString(),
    revision: crypto.randomUUID(),
    tracks,
  };
}

function authorized(req) {
  const secret = (process.env.ADMIN_SECRET || '').trim();
  if (!secret) return false;
  const header = req.headers.authorization || '';
  const token = header.startsWith('Bearer ') ? header.slice(7).trim() : '';
  const tokenBuf = Buffer.from(token);
  const secretBuf = Buffer.from(secret);
  if (!token || tokenBuf.length !== secretBuf.length) return false;
  return crypto.timingSafeEqual(tokenBuf, secretBuf);
}

function sameOrigin(req) {
  const origin = req.headers.origin;
  if (!origin) return true;
  try { return new URL(origin).host === req.headers.host; } catch { return false; }
}

async function fetchMetadata(id) {
  const cached = metadataCache.get(id);
  if (cached && Date.now() - cached.at < 300000) return cached.data;
  const url = new URL('https://www.youtube.com/oembed');
  url.searchParams.set('url', 'https://www.youtube.com/watch?v=' + id);
  url.searchParams.set('format', 'json');
  const response = await fetch(url, {signal: AbortSignal.timeout(4000), redirect: 'error'});
  if (!response.ok) throw new Error('Metadata unavailable.');
  const metadata = await response.json();
  const data = { videoId: id, title: String(metadata.title || '').slice(0,200),
    channel: String(metadata.author_name || '').slice(0,250) };
  if (metadataCache.size >= 128) metadataCache.delete(metadataCache.keys().next().value);
  metadataCache.set(id, {data, at:Date.now()});
  return data;
}

module.exports = async function handler(req, res) {
  if (req.method === 'OPTIONS') {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, OPTIONS');
    res.status(204).end();
    return;
  }

  if (req.method === 'GET') {
    res.setHeader('Cache-Control', 'no-store, max-age=0');
    const history = queryValue(req,'history') === '1';
    const metadata = queryValue(req,'metadata');
    if (history || metadata !== null) {
      if (!authorized(req) || !sameOrigin(req)) {
        res.status(401).json({error:'Enter the admin secret to access editor tools.'});
        return;
      }
      try {
        if (history) {
          res.status(200).json({history:await historyMixtape()});
        } else {
          const id = extractVideoId(metadata);
          if (!id) { res.status(400).json({error:'Enter a valid YouTube video ID or link.'}); return; }
          res.status(200).json(await fetchMetadata(id));
        }
      } catch {
        res.status(503).json({error:history ? 'History is unavailable.' : 'YouTube metadata is unavailable. Enter the title manually.'});
      }
      return;
    }
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Expose-Headers', 'X-Mixtape-Source, X-Mixtape-Revision');
    const { payload, source } = await publicMixtape();
    res.setHeader('X-Mixtape-Source', source);
    res.setHeader('X-Mixtape-Editor', process.env.ADMIN_SECRET?.trim() ? 'ready' : 'unconfigured');
    res.setHeader('X-Mixtape-Revision', ['stored','stored-stale'].includes(source) ? revisionOf(payload) : 'empty');
    res.status(200).json(payload);
    return;
  }

  if (req.method === 'POST' || req.method === 'PUT') {
    res.setHeader('Cache-Control', 'no-store');
    if (!authorized(req) || !sameOrigin(req)) {
      res.status(401).json({ error: 'Unauthorized. Check ADMIN_SECRET in Vercel.' });
      return;
    }
    let cleaned, expected;
    try {
      const body = typeof req.body === 'string' ? JSON.parse(req.body) : req.body;
      expected = body?.expectedRevision;
      if (typeof expected !== 'string' || !expected || expected.length > 100) {
        res.status(428).json({error:'Reload the published mix before saving. The editor needs a current revision.'});
        return;
      }
      cleaned = sanitizeMixtape(body);
      if (Buffer.byteLength(JSON.stringify(cleaned)) > 256 * 1024) throw new Error('Shorten the notes or track details before publishing.');
    } catch (err) {
      res.status(400).json({ error: err.message || 'Invalid mixtape payload.' });
      return;
    }
    try {
      if (!(await writeStoredMixtape(cleaned, expected))) {
        lastGood = null; readInFlight = null;
        res.status(409).json({error:'The published mixtape changed. Save your draft, reload the latest version, then review and publish again.'});
        return;
      }
      lastGood = null;
      readInFlight = null;
      res.status(200).json({ ok: true, mixtape: cleaned });
    } catch {
      res.status(503).json({ error: 'Storage could not save the mixtape. Check the Redis configuration and retry.' });
    }
    return;
  }

  res.setHeader('Allow', 'GET, POST, PUT, OPTIONS');
  res.status(405).json({ error: 'Method not allowed' });
};
