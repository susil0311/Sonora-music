const els = {
  secret: document.getElementById('secret'),
  title: document.getElementById('title'),
  subtitle: document.getElementById('subtitle'),
  intro: document.getElementById('intro'),
  caption: document.getElementById('caption'),
  tracks: document.getElementById('tracks'),
  status: document.getElementById('status'),
};
const editor = document.getElementById('editor');
const publish = document.getElementById('save');
const reload = document.getElementById('reload');
const addTrack = document.getElementById('addTrack');
const exportBackup = document.getElementById('export-backup');
const importBackup = document.getElementById('import-backup');
const backupFile = document.getElementById('backup-file');
const backupStatus = document.getElementById('backup-status');
const publication = document.getElementById('publication');
const count = document.getElementById('count');
let state = { tracks: [] };
const labels = [...document.querySelectorAll('[data-label]')];
const order = document.getElementById('shuffleAfter');
let canPublish = false;
let loaded = false;
let busy = false;
let dirty = false;
let revision = 'empty';
let publishedSnapshot = null;
let onEditorChange = () => {};
let onEditorPublished = () => {};
let onEditorLoaded = () => {};
const hasDOM = typeof document.querySelector === 'function';

function updateControls() {
  editor.disabled = busy || !loaded;
  publish.disabled = busy || !loaded || !dirty || !canPublish;
  els.secret.disabled = busy || !loaded || !canPublish;
  reload.disabled = busy;
  exportBackup.disabled = busy || !loaded;
  importBackup.disabled = busy || !loaded;
  backupFile.disabled = busy || !loaded;
  addTrack.disabled = state.tracks.length >= 12;
  count.textContent = `(${state.tracks.length}/12)`;
}

function markDirty() {
  dirty = true;
  setStatus('Unpublished changes.');
  updateControls();
  onEditorChange();
}

function snapshot() {
  return {
    title: els.title.value, subtitle: els.subtitle.value, intro: els.intro.value, caption: els.caption.value,
    labels: Object.fromEntries(labels.map(input => [input.dataset.label, input.value.trim()])),
    shuffleAfter: Number(order.value), tracks: JSON.parse(JSON.stringify(state.tracks)),
  };
}
function applyDraft(data) {
  if (!Array.isArray(data?.tracks) || !data.tracks.length || data.tracks.length > 12) return false;
  for (const field of ['title','subtitle','intro','caption']) els[field].value = data[field] || '';
  for (const input of labels) input.value = data.labels?.[input.dataset.label] ?? '';
  order.value = String(data.shuffleAfter ?? -1);
  state.tracks = JSON.parse(JSON.stringify(data.tracks));
  renderTracks();
  markDirty();
  return true;
}

function showMixtape(data, source, currentRevision) {
  if (!Array.isArray(data?.tracks) || !data.tracks.length) throw new Error('Invalid mixtape response.');
  state = JSON.parse(JSON.stringify(data));
  revision = currentRevision || data.revision || (source === 'stored' || source === 'stored-stale' ? data.updatedAt || 'legacy' : 'empty');
  for (const field of ['title', 'subtitle', 'intro', 'caption']) {
    els[field].value = data[field] || '';
  }
  for (const input of labels) input.value = data.labels?.[input.dataset.label] ?? '';
  order.value = String(data.shuffleAfter ?? -1);
  publication.textContent = ({
    stored: 'Redis connected · Published mix',
    default: 'Redis connected · No published mix',
    unconfigured: 'Redis not configured · Preview only',
    'stored-stale': 'Redis unavailable · Saved preview only',
  })[source] || 'Unknown source · Preview only';
  loaded = true;
  dirty = false;
  renderTracks();
  publishedSnapshot = snapshot();
  onEditorLoaded();
}

async function requestMixtape(options, query = '') {
  const response = await fetch('/api/mixtape' + query, { cache: 'no-store', signal: AbortSignal.timeout(12000), ...options });
  const data = await response.json().catch(() => null);
  if (!response.ok || !data) {
    const error = new Error(data?.error || `Request failed (${response.status}).`);
    error.status = response.status; throw error;
  }
  return { data, ready: response.headers.get('X-Mixtape-Editor') === 'ready', source: response.headers.get('X-Mixtape-Source'),
    revision: response.headers.get('X-Mixtape-Revision') };
}

for (const field of ['title', 'subtitle', 'intro', 'caption']) {
  els[field].addEventListener('input', markDirty);
}
for (const input of [...labels, order]) input.addEventListener('input', markDirty);
window.addEventListener('beforeunload', (event) => {
  if (!dirty) return;
  event.preventDefault();
  event.returnValue = '';
});

function setStatus(msg, isError = false) {
  els.status.textContent = msg;
  els.status.className = isError ? 'status err' : 'status';
}

const DEFAULT_TRACK_MESSAGES = Object.freeze({
  "_Z6wxp-WPjw": "My developer told me to keep his favourites a secret. But your taste is immaculate, so I’ll make an exception.",
  "CTQvEx3ajJA": "This is the song he plays when someone is on his mind. I won’t tell you who. But if you’re smiling right now, I think you understand. 😉",
  "VuhgLQUE0aQ": "He says he just likes the music. I say he’s a hopeless romantic. Listen to this and tell me I’m wrong. ♡",
  "dEppEN9N11E": "My developer picked this song to welcome you to Sonora. And now you found it here too. Coincidence? I don’t think so, cutie. ♡",
  "lkMHudxfO0M": "My developer gets unusually quiet when this song plays. Maybe some feelings are easier to sing about than say out loud.",
  "-nBQFsq9UjQ": "If it starts raining while this plays, don’t blame me if you start missing someone. My developer knows exactly what that feels like. 🤭",
});
function defaultTrackMessage(track, index) {
  if (index === 0 && els.intro.value.trim()) return els.intro.value.trim();
  const id = videoIdOf(track?.videoId);
  return Object.hasOwn(DEFAULT_TRACK_MESSAGES, id) ? DEFAULT_TRACK_MESSAGES[id] :
    "I didn’t put this song here by accident. Give it a listen and you’ll see why it made his little secret collection. ♡";
}

const DEFAULT_TRACK_NOTES = Object.freeze({
  '_Z6wxp-WPjw': 'He has a soft spot. I have the musical receipts.',
  'CTQvEx3ajJA': 'The kind of song that makes you smile for no reason. Cute, right?',
  'VuhgLQUE0aQ': 'He calls it a classic. I call it falling in love again.',
  'dEppEN9N11E': 'Some looks stay with you longer than they should.',
  'lkMHudxfO0M': 'Some melodies say more than words ever could.',
  '-nBQFsq9UjQ': 'For the moments you wish would last a little longer.',
});
function defaultTrackNote(track) {
  const fallback = labels.find(input => input.dataset.label === 'sessions_note_fallback');
  const id = videoIdOf(track?.videoId);
  const specific = Object.hasOwn(DEFAULT_TRACK_NOTES, id) ? DEFAULT_TRACK_NOTES[id] : '';
  return fallback?.value.trim() || specific || fallback?.placeholder || 'The kind of song you never quite get over.';
}

function renderTracks() {
  els.tracks.innerHTML = '';
  state.tracks.forEach((track, i) => {
    const row = document.createElement('li');
    row.className = 'track';
    row.innerHTML = `
      <div class="track-head">
        <div class="track-identity">
          <img class="track-art" ${videoIdOf(track.videoId) ? 'src="https://i.ytimg.com/vi/' + videoIdOf(track.videoId) + '/mqdefault.jpg"' : 'hidden'} alt="" loading="lazy" referrerpolicy="no-referrer">
          <button type="button" class="ghost drag-handle" data-drag="${i}" draggable="true" aria-label="Drag to reorder track ${i + 1}">⠿</button>
          <span class="track-index">Track ${String(i + 1).padStart(2, '0')}</span>
        </div>
        <div class="track-actions">
          <button type="button" class="ghost" data-up="${i}" aria-label="Move track ${i + 1} up" ${i === 0 ? 'disabled' : ''}>Move up</button>
          <button type="button" class="ghost" data-down="${i}" aria-label="Move track ${i + 1} down" ${i === state.tracks.length - 1 ? 'disabled' : ''}>Move down</button>
          <button type="button" class="ghost" data-del="${i}" aria-label="Remove track ${i + 1}" ${state.tracks.length === 1 ? 'disabled' : ''}>Remove</button>
        </div>
      </div>
      <div class="track-grid">
        <label class="full-width">YouTube or YouTube Music link or video ID
          <input data-field="videoId" data-i="${i}" value="${escapeAttr(track.videoId || '')}" maxlength="2048" placeholder="https://music.youtube.com/watch?v=..." />
        </label>
        <label>Song title
          <input data-field="title" data-i="${i}" value="${escapeAttr(track.title || '')}" maxlength="200" />
        </label>
        <label>Artist credits
          <input data-field="artist" data-i="${i}" value="${escapeAttr(track.artist || '')}" maxlength="250" />
        </label>
        <label class="full-width">Between us message (optional)
          <textarea data-field="message" data-i="${i}" maxlength="500" rows="3" placeholder="${escapeAttr(defaultTrackMessage(track,i))}">${escapeAttr(track.message || '')}</textarea>
        </label>
        <label class="full-width">Track liner note (optional)
          <input data-field="note" data-i="${i}" value="${escapeAttr(track.note || '')}" maxlength="500" placeholder="${escapeAttr(defaultTrackNote(track))}" />
        </label>
      </div>
      <div class="metadata-row"><button type="button" class="ghost" data-meta="${i}">Fetch title</button><small class="metadata-status"></small></div>
    `;
    els.tracks.appendChild(row);
  });
}

function videoIdOf(raw) {
  return MixtapeFormat.extractVideoId(raw);
}
function validateDraft(draft) {
  try { MixtapeFormat.sanitizeMixtape(draft); return ''; }
  catch (error) { return error.message; }
}
function changeSummary(draft) {
  const old = publishedSnapshot || {};
  const changes = [];
  for (const field of ['title','subtitle','intro','caption','shuffleAfter']) {
    if (old[field] !== draft[field]) changes.push(field + ': ' + String(old[field] ?? '(empty)') + ' → ' + String(draft[field] ?? '(empty)'));
  }
  for (const [key,value] of Object.entries(draft.labels)) {
    if ((old.labels?.[key] || '') !== value) changes.push(key.replace(/^sessions_|^secret_mixtape_/,'').replace(/_/g,' ') + ': ' + (old.labels?.[key] || '(default)') + ' → ' + (value || '(default)'));
  }
  if (JSON.stringify(old.tracks) !== JSON.stringify(draft.tracks)) {
    changes.push('Track list: ' + ((old.tracks||[]).map(t=>t.title||t.videoId).join(' → ') || '(empty)') +
      '\nNew order: ' + draft.tracks.map(t=>t.title||t.videoId).join(' → '));
    for (const track of draft.tracks) {
      const previous = old.tracks?.find(t=>videoIdOf(t.videoId) === videoIdOf(track.videoId));
      if (previous && ['title','artist','message','note'].some(key=>(previous[key]||'') !== (track[key]||'')))
        for (const key of ['title','artist','message','note']) {
          if ((previous[key]||'') !== (track[key]||'')) {
            changes.push((track.title||track.videoId) + ' · ' + key + ': ' + (previous[key]||'(empty)') + ' → ' + (track[key]||'(empty)'));
          }
        }
    }
  }
  return changes.join('\n');
}

const metaTimers = new WeakMap();
async function metadataFor(track, explicit) {
  const id = videoIdOf(track?.videoId);
  const secret = els.secret.value.trim();
  if (!id || !secret) {
    if (explicit) setStatus(!id ? 'Enter a valid track link first.' : 'Enter your admin secret to fetch metadata.',true);
    return;
  }
  if (track.title && !explicit) return;
  try {
    const {data} = await requestMixtape({headers:{Authorization:'Bearer '+secret}}, '?metadata='+encodeURIComponent(id));
    if (!state.tracks.includes(track) || videoIdOf(track.videoId) !== id || busy) return;
    const i = state.tracks.indexOf(track);
    const row = els.tracks.children[i];
    if (!track.title && data.title) {
      track.title = data.title;
      if (hasDOM) row.querySelector('[data-field="title"]').value = track.title;
      markDirty();
    }
    if (hasDOM) row.querySelector('.metadata-status').textContent = data.channel ? 'YouTube channel: '+data.channel+' · verify artist credits' : 'Title checked';
  } catch (err) {
    if (explicit) setStatus(err.message || 'Metadata unavailable.',true);
  }
}
function focusTrack(index, action) {
  const row = els.tracks.children[index];
  const button = action && row.querySelector(`[data-${action}]:enabled`);
  (button || row.querySelector('input')).focus();
}

function escapeAttr(str) {
  return String(str).replace(/&/g, '&amp;').replace(/"/g, '&quot;').replace(/</g, '&lt;');
}

els.tracks.addEventListener('input', (e) => {
  const i = Number(e.target.dataset.i);
  const field = e.target.dataset.field;
  if (!Number.isNaN(i) && field && state.tracks[i]) {
    const track = state.tracks[i];
    track[field] = e.target.value;
    if (field === 'videoId' && hasDOM) {
      const art = els.tracks.children[i].querySelector('.track-art');
      const id = videoIdOf(track.videoId);
      art.hidden = !id;
      if (id) art.src = 'https://i.ytimg.com/vi/' + id + '/mqdefault.jpg';
      else art.removeAttribute('src');
      clearTimeout(metaTimers.get(track));
      metaTimers.set(track, setTimeout(() => metadataFor(track,false),650));
    }
    markDirty();
  }
});

els.tracks.addEventListener('click', (e) => {
  const up = e.target.dataset.up;
  const down = e.target.dataset.down;
  const del = e.target.dataset.del;
  const meta = e.target.dataset.meta;
  if (meta !== undefined) { metadataFor(state.tracks[Number(meta)],true); return; }
  if (up !== undefined) {
    const i = Number(up);
    if (i > 0) {
      [state.tracks[i - 1], state.tracks[i]] = [state.tracks[i], state.tracks[i - 1]];
      renderTracks();
      focusTrack(i - 1, "up");
      markDirty();
    }
  } else if (down !== undefined) {
    const i = Number(down);
    if (i < state.tracks.length - 1) {
      [state.tracks[i + 1], state.tracks[i]] = [state.tracks[i], state.tracks[i + 1]];
      renderTracks();
      focusTrack(i + 1, "down");
      markDirty();
    }
  } else if (del !== undefined && state.tracks.length > 1) {
    state.tracks.splice(Number(del), 1);
    renderTracks();
    focusTrack(Math.min(Number(del), state.tracks.length - 1));
    markDirty();
  }
});

addTrack.addEventListener('click', () => {
  if (state.tracks.length >= 12) return;
  state.tracks.push({ videoId: '', title: '', artist: '', message: '', note: '' });
  renderTracks();
  markDirty();
  els.tracks.lastElementChild.querySelector('input').focus();
});

async function loadMixtape() {
  if (busy || (dirty && !window.confirm('Discard your unpublished changes?'))) return;
  busy = true;
  updateControls();
  setStatus('Loading mixtape…');
  try {
    const { data, source, ready, revision: currentRevision } = await requestMixtape();
    if (source === 'fallback-error') throw new Error('Storage is unavailable. Reload when the connection recovers.');
    showMixtape(data, source, currentRevision);
    canPublish = ready && ['stored', 'default'].includes(source);
    setStatus(!ready ? 'Check ADMIN_SECRET and the deployed API version.' :
      !canPublish ? 'Check Redis settings and reload before publishing.' : '', !canPublish);
  } catch (error) {
    canPublish = false;
    publication.textContent = loaded ? 'Reload failed' : 'Collection unavailable';
    setStatus(error.message || 'Could not load the mixtape.', true);
  } finally {
    busy = false;
    updateControls();
  }
}

function setBackupStatus(message, isError = false) {
  backupStatus.textContent = message;
  backupStatus.className = isError ? 'field-help err' : 'field-help';
}

exportBackup.addEventListener('click', () => {
  if (busy || !loaded) return;
  try {
    const data = MixtapeFormat.createBackup(snapshot());
    const blob = new Blob([JSON.stringify(data, null, 2) + '\n'], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'sonora-secret-mixtape-' + new Date().toISOString().slice(0, 10) + '.json';
    document.body.appendChild(link);
    try { link.click(); }
    finally { link.remove(); setTimeout(() => URL.revokeObjectURL(url), 1000); }
    setBackupStatus('Backup downloaded from the current editor.');
  } catch (error) {
    setBackupStatus(error.message || 'Could not create a backup.', true);
  }
});

importBackup.addEventListener('click', () => {
  if (busy || !loaded) return;
  backupFile.click();
});
backupFile.addEventListener('change', async () => {
  const file = backupFile.files?.[0];
  backupFile.value = '';
  if (!file || busy || !loaded) return;
  busy = true;
  updateControls();
  setBackupStatus('Reading backup…');
  try {
    if (file.size > MixtapeFormat.MAX_BACKUP_BYTES) throw new Error('Backup is too large (maximum 256 KB).');
    const draft = MixtapeFormat.parseBackup(await file.text());
    if (dirty && !window.confirm('Replace the current unpublished changes with this backup?')) {
      setBackupStatus('Upload cancelled. Current edits kept.');
      return;
    }
    // Keep the current deployment revision. Source revisions and credentials
    // are never imported, so publishing still uses the destination's conflict check.
    if (!applyDraft(draft)) throw new Error('Could not load the backup.');
    setBackupStatus('Backup loaded. Review the draft, then publish to save it on this deployment.');
    setStatus('Imported backup · Unpublished changes.');
  } catch (error) {
    setBackupStatus(error.message || 'Could not import the backup.', true);
  } finally {
    busy = false;
    updateControls();
  }
});

reload.addEventListener('click', loadMixtape);
publish.addEventListener('click', async () => {
  if (busy || !loaded || !dirty || !canPublish) return;
  const secret = els.secret.value.trim();
  if (!secret) {
    setStatus('Enter the admin secret to publish.', true);
    els.secret.focus();
    return;
  }
  const draft = snapshot();
  const problem = validateDraft(draft);
  if (problem) { setStatus(problem,true); return; }
  if (!window.confirm('Publish these changes?\n\n' + (changeSummary(draft) || 'Save the current collection.') + '\n\nThis updates the collection in Sonora.')) return;
  busy = true;
  updateControls();
  setStatus('Publishing…');
  try {
    const { data } = await requestMixtape({
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${secret}` },
      body: JSON.stringify({...draft, expectedRevision:revision}),
    });
    els.secret.value = '';
    showMixtape(data.mixtape, 'stored');
    onEditorPublished();
    setStatus('Published.');
  } catch (error) {
    setStatus(error.message || 'Could not publish the mixtape.', true);
  } finally {
    busy = false;
    updateControls();
  }
});

loadMixtape();
