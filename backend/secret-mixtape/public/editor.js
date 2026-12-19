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
        <label class="full-width">Track liner note (optional)
          <input data-field="note" data-i="${i}" value="${escapeAttr(track.note || '')}" maxlength="500" placeholder="Leave blank to use the default track note" />
        </label>
      </div>
      <div class="metadata-row"><button type="button" class="ghost" data-meta="${i}">Fetch title</button><small class="metadata-status"></small></div>
    `;
    els.tracks.appendChild(row);
  });
}

function videoIdOf(raw) {
  const value = String(raw || '').trim();
  if (/^[A-Za-z0-9_-]{11}$/.test(value)) return value;
  try {
    const url = new URL(value);
    if (!['https:','http:'].includes(url.protocol)) return '';
    if (url.hostname === 'youtu.be') return /^[A-Za-z0-9_-]{11}$/.test(url.pathname.split('/')[1]) ? url.pathname.split('/')[1] : '';
    if (url.hostname !== 'youtube.com' && !url.hostname.endsWith('.youtube.com')) return '';
    const id = url.pathname === '/watch' ? url.searchParams.get('v') :
      /^\/(shorts|embed|live)\//.test(url.pathname) ? url.pathname.split('/')[2] : '';
    return /^[A-Za-z0-9_-]{11}$/.test(id || '') ? id : '';
  } catch { return ''; }
}
function validateDraft(draft) {
  if (draft.tracks.length < 1 || draft.tracks.length > 12) return 'Choose 1–12 tracks.';
  const ids = new Set();
  for (const [i,track] of draft.tracks.entries()) {
    const id = videoIdOf(track.videoId);
    if (!id) return 'Track ' + (i+1) + ': enter a valid YouTube link or video ID.';
    if (ids.has(id)) return 'Track ' + (i+1) + ' duplicates an earlier track.';
    ids.add(id);
  }
  return '';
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
      if (previous && ['title','artist','note'].some(key=>(previous[key]||'') !== (track[key]||'')))
        for (const key of ['title','artist','note']) {
          if ((previous[key]||'') !== (track[key]||'')) {
            changes.push((track.title||track.videoId) + ' · ' + key + ': ' + (previous[key]||'(empty)') + ' → ' + (track[key]||'(empty)'));
          }
        }
    }
  }
  return changes.join('\n');
}

let metaTimer;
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
      clearTimeout(metaTimer);
      metaTimer = setTimeout(() => metadataFor(track,false),650);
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
  state.tracks.push({ videoId: '', title: '', artist: '', note: '' });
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
