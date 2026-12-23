const crypto = require('node:crypto');
const { sanitizeMixtape, extractVideoId } = require('../public/mixtape-format.js');

const STORAGE_TIMEOUT_MS = 5000;
const READ_TIMEOUT_MS = 2500;
const FRESH_MS = 15000;
const STALE_MS = 5 * 60000;
const STORAGE_KEY = 'sonora:secret_mixtape:v1';
const HISTORY_KEY = '{' + STORAGE_KEY + '}:history';
const HISTORY_LIMIT = 10;
const metadataCache = new Map();
const metadataInFlight = new Map();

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
  subtitle: 'You weren’t supposed to find this, cutie.',
  intro: 'My developer told me to keep his favourites a secret. But your taste is immaculate, so I’ll make an exception.',
  caption: '',
  labels: {},
  shuffleAfter: -1,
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
      message: "This is the song he plays when someone is on his mind. I won’t tell you who. But if you’re smiling right now, I think you understand. 😉",
    },
    {
      videoId: 'VuhgLQUE0aQ',
      title: 'Hosanna',
      artist: 'A.R. Rahman, Vijay Prakash, Suzanne D’Mello, Blaaze',
      message: "He says he just likes the music. I say he’s a hopeless romantic. Listen to this and tell me I’m wrong. ♡",
    },
    {
      videoId: 'dEppEN9N11E',
      title: 'Oru Paarvaiyil',
      artist: 'Yuvan Shankar Raja, Ranjith, Na. Muthukumar',
      message: "My developer picked this song to welcome you to Sonora. And now you found it here too. Coincidence? I don’t think so, cutie. ♡",
      note: 'Some looks stay with you longer than they should.',
    },
    {
      videoId: 'lkMHudxfO0M',
      title: 'Naan Un',
      artist: 'A.R. Rahman, Arijit Singh, Chinmayi',
      message: "My developer gets unusually quiet when this song plays. Maybe some feelings are easier to sing about than say out loud.",
    },
    {
      videoId: '-nBQFsq9UjQ',
      title: 'Mudhal Mazhai',
      artist: 'Harris Jayaraj, R. Prasanna, Hariharan, Mahathi',
      message: "If it starts raining while this plays, don’t blame me if you start missing someone. My developer knows exactly what that feels like. 🤭",
    },
  ],
};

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

function authorized(req) {
  const secret = (process.env.ADMIN_SECRET || '').trim();
  if (!secret) return false;
  const header = req.headers.authorization || '';
  const token = header.startsWith('Bearer ') ? header.slice(7).trim() : '';
  if (!token) return false;
  const tokenDigest = crypto.createHash('sha256').update(token).digest();
  const secretDigest = crypto.createHash('sha256').update(secret).digest();
  return crypto.timingSafeEqual(tokenDigest, secretDigest);
}

function sameOrigin(req) {
  const origin = req.headers.origin;
  if (!origin) return true;
  try { return new URL(origin).host === req.headers.host; } catch { return false; }
}

async function fetchMetadata(id) {
  const cached = metadataCache.get(id);
  if (cached && Date.now() - cached.at < 300000) return cached.data;
  if (metadataInFlight.has(id)) return metadataInFlight.get(id);
  // Simultaneous requests for the same pasted track share one oEmbed lookup.
  const pending = (async () => {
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
  })();
  metadataInFlight.set(id, pending);
  try { return await pending; }
  finally {
    if (metadataInFlight.get(id) === pending) metadataInFlight.delete(id);
  }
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
      cleaned = { ...sanitizeMixtape(body), updatedAt: new Date().toISOString(), revision: crypto.randomUUID() };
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
