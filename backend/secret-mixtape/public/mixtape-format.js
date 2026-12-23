// Shared content validation for the browser, portable backups and the publish API.
// No server configuration or credentials belong in this module.
(function (root, factory) {
  const format = factory();
  if (typeof module === 'object' && module.exports) module.exports = format;
  else root.MixtapeFormat = format;
})(globalThis, function () {
  'use strict';
  const BACKUP_FORMAT = 'sonora-secret-mixtape';
  const BACKUP_VERSION = 1;
  const MAX_BACKUP_BYTES = 256 * 1024;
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
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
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
    const message = textField(t?.message, `Track ${index + 1} message`, 500);
    const item = {
      videoId,
      title,
      artist,
    };
    if (note) item.note = note;
    if (message) item.message = message;
    return item;
  });

  if (raw.labels != null && (typeof raw.labels !== 'object' || Array.isArray(raw.labels))) {
    throw new Error('Labels must be a JSON object.');
  }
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
    tracks,
  };
}


  function createBackup(raw) {
    return {
      format: BACKUP_FORMAT,
      version: BACKUP_VERSION,
      mixtape: sanitizeMixtape(raw),
    };
  }

  function parseBackup(text) {
    if (typeof text !== 'string') throw new Error('Choose a Secret Mixtape JSON file.');
    if (new TextEncoder().encode(text).byteLength > MAX_BACKUP_BYTES) {
      throw new Error('Backup is too large (maximum 256 KB).');
    }
    let data;
    try { data = JSON.parse(text.replace(/^\uFEFF/, '')); }
    catch { throw new Error('This is not a valid JSON backup.'); }
    if (!data || typeof data !== 'object' || Array.isArray(data)) {
      throw new Error('This is not a Secret Mixtape backup.');
    }
    if (Object.hasOwn(data, 'format') || Object.hasOwn(data, 'version') || Object.hasOwn(data, 'mixtape')) {
      if (data.format !== BACKUP_FORMAT || data.version !== BACKUP_VERSION) {
        throw new Error('Unsupported Secret Mixtape backup format or version.');
      }
      return sanitizeMixtape(data.mixtape);
    }
    // Also accept the original public API JSON for migration from older deployments.
    return sanitizeMixtape(data);
  }

  return Object.freeze({ sanitizeMixtape, extractVideoId, createBackup, parseBackup, MAX_BACKUP_BYTES });
});
