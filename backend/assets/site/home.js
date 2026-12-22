const audio = document.querySelector('#audio');
if (audio) {
  const play = document.querySelector('.play');
  const wave = document.querySelector('.wave');
  const seek = wave.querySelector('input');
  const time = document.querySelector('.time');
  const stage = document.querySelector('.stage');

  const levels = [19, 36, 20, 20, 34, 28, 31, 33, 24, 25, 25, 11, 32, 47, 70, 49, 45, 30, 87, 86, 94, 90, 94, 74, 86, 95, 86, 89, 80, 66, 92, 86, 90, 87, 88, 68, 89, 90, 87, 84, 83, 68, 90, 85, 74, 52, 30, 16];
  const bars = levels.map(level => {
    const bar = document.createElement('i');
    bar.style.height = level + '%';
    wave.firstElementChild.append(bar);
    return bar;
  });
  function renderTime() {
    const total = Number.isFinite(audio.duration) ? audio.duration : 0;
    const position = audio.currentTime;
    const remaining = Math.max(0, Math.round(total - position));
    seek.value = position;
    time.textContent = Math.floor(remaining / 60) + ':' + String(remaining % 60).padStart(2, '0');
    seek.setAttribute('aria-valuetext', Math.floor(position) + ' of ' + Math.round(total) + ' seconds');
    bars.forEach((bar, i) => bar.classList.toggle('played', total > 0 && i / bars.length < position / total));
  }
  function renderState() {
    stage.classList.toggle('playing', !audio.paused);
    play.setAttribute('aria-label', audio.paused ? 'Play Stan' : 'Pause Stan');
  }
  function fallbackToNative() {
    play.hidden = wave.hidden = time.hidden = true;
    const lyricPlay = document.querySelector('.lyric-play');
    if (lyricPlay) lyricPlay.hidden = true;
    audio.controls = true;
  }
  audio.controls = false;
  play.hidden = wave.hidden = time.hidden = false;
  play.addEventListener('click', async () => {
    if (!audio.paused) return audio.pause();
    try {
      await audio.play();
    } catch (error) {
      if (error.name === 'AbortError') return;
      fallbackToNative();
    }
  });
  audio.addEventListener('play', renderState);
  audio.addEventListener('pause', renderState);
  audio.addEventListener('timeupdate', renderTime);
  audio.addEventListener('loadedmetadata', () => { seek.max = Number.isFinite(audio.duration) ? audio.duration : 0; renderTime(); });
  audio.addEventListener('error', fallbackToNative);
  seek.addEventListener('input', () => { audio.currentTime = Number(seek.value); renderTime(); });
}

const join = document.querySelector('#listen form');
const code = join?.elements.code;
const error = document.querySelector('#error');
code?.addEventListener('input', () => {
  error.textContent = '';
  code.removeAttribute('aria-invalid');
});

// TTML boundaries in song milliseconds. Each final boundary ends its last word.
const stanLines = [
  ["And even if I could it'll all be gray", [13311,13601,14081,14541,14861,15221,15531,16031,16441,16861]],
  ["But your picture on my wall", [16861,17121,17371,17851,18221,18681,19471]],
  ["It reminds me", [19471,19891,21111,21441]],
  ["That it's not so bad it's not so bad", [21441,21661,21871,22201,22451,23081,23361,23661,24071,24770]],
  ["My tea's gone cold", [25360,25590,25830,26210,26560]],
  ["I'm wondering why I got out of bed at all", [26560,26830,27530,28960,29190,29450,29670,29980,30270,30520,31370]],
  ["The morning rain clouds up my window", [31370,31580,31980,32300,32700,33150,33530,34940]],
  ["And I can't see at all", [34940,35220,35520,35920,36280,36520,37210]],
  ["And even if I could it'll all be gray", [37210,37450,37750,38200,38600,39070,39420,39940,40300,40790]],
];

function syncLyrics(media) {
  // The preview starts at 15s. Advance the lyric clock by 550ms for both playback and seeking.
  const lyricOrigin = 15000 + 550;
  const rail = document.querySelector('.verses');
  const toggle = document.querySelector('.lyric-play');
  const lyricsPanel = rail.closest('.lyrics');
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const rows = stanLines.map(([text, times]) => {
    const row = document.createElement('button');
    row.tabIndex = -1;
    row.setAttribute('aria-label', text);
    text.split(' ').forEach((word, i) => {
      const span = document.createElement('span');
      span.textContent = word;
      if (i) row.append(' ');
      row.append(span);
    });
    row.onkeydown = event => {
      const direction = { ArrowDown: 1, ArrowUp: -1 }[event.key];
      if (!direction) return;
      event.preventDefault();
      const next = rows[current + direction];
      if (next) {
        media.currentTime = Math.max(0, stanLines[current + direction][1][0] - lyricOrigin) / 1000;
        paint();
        next.focus({ preventScroll: true });
      }
    };
    row.onclick = () => {
      media.currentTime = Math.max(0, times[0] - lyricOrigin) / 1000;
      if (media.paused) toggle.click();
    };
    rail.append(row);
    return row;
  });
  let current = -1;
  let frame;
  function center() {
    const row = rows[current];
    const y = (rail.parentElement.clientHeight - row.offsetHeight) / 2 - row.offsetTop;
    rail.style.transform = 'translateY(' + y + 'px)';
  }
  function paint() {
    const ms = lyricOrigin + Math.round(media.currentTime * 1000);
    let index = 0;
    while (index + 1 < rows.length && stanLines[index + 1][1][0] <= ms) index++;
    if (index !== current) {
      if (current >= 0) rows[current].tabIndex = -1;
      rows[current]?.classList.remove('current');
      current = index;
      rows[current].classList.add('current');
      rows[current].tabIndex = 0;
      center();
    }
    const times = stanLines[current][1];
    Array.from(rows[current].children).forEach((word, i) => {
      const duration = times[i + 1] - times[i];
      const progress = duration > 0 ? Math.min(1, Math.max(0, (ms - times[i]) / duration)) : Number(ms >= times[i]);
      const fill = reduced.matches ? Number(ms >= times[i]) : progress;
      if (word.fill === fill) return;
      word.fill = fill;
      const bloom = Math.sin(progress * Math.PI) * Math.min(1, duration / 850);
      word.style.setProperty('--fill', fill * 100 + '%');
      word.style.setProperty('--lift', -3 * bloom + 'px');
      word.style.setProperty('--glow', bloom * .7);
    });
  }
  function update() {
    cancelAnimationFrame(frame);
    paint();
    if (toggle.dataset.paused !== String(media.paused)) {
      toggle.dataset.paused = String(media.paused);
      toggle.textContent = media.paused ? '▶  Play Stan' : 'Ⅱ  Pause Stan';
    }
    if (!media.paused && !media.ended && !document.hidden && lyricsPanel.classList.contains('onscreen')) {
      frame = requestAnimationFrame(update);
    }
  }
  toggle.hidden = false;
  toggle.onclick = () => document.querySelector('.play').click();
  for (const event of ['play','pause','seeked','ended']) media.addEventListener(event, update);
  reduced.addEventListener('change', paint);
  document.addEventListener('visibilitychange', update);
  lyricsPanel.addEventListener('visibilityrefresh', update);
  update();
  const observer = new ResizeObserver(center);
  observer.observe(rail);
  observer.observe(rail.parentElement);
}
if (audio) syncLyrics(audio);

const copyUpi = document.querySelector('#copy-upi');
if (copyUpi && navigator.clipboard?.writeText) {
  copyUpi.hidden = false;
  copyUpi.addEventListener('click', async () => {
    const status = document.querySelector('#copy-status');
    try {
      await navigator.clipboard.writeText(document.querySelector('#upi-id').textContent);
      status.textContent = 'UPI ID copied';
    } catch {
      status.textContent = 'Select the UPI ID above to copy it manually.';
    }
  });
}

const motion = matchMedia('(prefers-reduced-motion: reduce)');
const connection = navigator.connection;
let battery;
const conserve = () => motion.matches || connection?.saveData || (battery?.charging === false && battery.level <= .2);
const demos = [...document.querySelectorAll('video')];
const roomDemo = document.querySelector('.room-demo');
const visible = new Set();
const manual = new WeakSet();
const startButtons = new WeakMap();
const stills = new WeakMap();

function ensureVideoSource(video) {
  if (!video.getAttribute('src') && video.dataset.src) video.src = video.dataset.src;
}
function refreshVideo(video) {
  const shown = visible.has(video) && !document.hidden && !video.hidden;
  const suspended = conserve() && !manual.has(video);
  const start = startButtons.get(video);
  const still = stills.get(video);
  if (still) {
    still.img.hidden = still.note.hidden = video.hidden;
    still.sound.hidden = true;
    if (start) start.hidden = true;
    return;
  }
  if (start) start.hidden = video.hidden || !suspended;
  if (!shown || suspended) {
    video.pause();
    video.muted = true;
    if (!shown) manual.delete(video);
  } else if (video.paused) {
    ensureVideoSource(video);
    video.play().catch(() => {
      if (start && video.paused) start.hidden = video.hidden;
    });
  }
}

function refreshPage() {
  document.documentElement.classList.toggle('quiet', Boolean(conserve()) || document.hidden);
  demos.forEach(refreshVideo);
  refreshRoom();
}

const menu = document.querySelector('.menu-toggle');
if (menu) {
  const links = document.querySelector('#nav-links');
  function openMenu(open) {
    links.classList.toggle('open', open);
    menu.setAttribute('aria-expanded', open);
  }
  menu.hidden = false;
  menu.onclick = () => openMenu(!links.classList.contains('open'));
  document.addEventListener('click', e => { if (!menu.contains(e.target) && !e.target.closest('[data-coming-soon]')) openMenu(false); });
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && links.classList.contains('open')) {
      openMenu(false);
      menu.focus();
    }
  });
}

const tourScreen = document.querySelector('#tour-screen');
if (tourScreen) {
  const phone = document.querySelector('.tour-phone');
  const previews = phone.querySelectorAll('video');
  const screens = [...document.querySelectorAll('[data-screen]')];
  const strip = screens[0].parentElement;
  const tones = ['#265f76','#9b3a33','#235b74','#b95821','#676153','#4f5060','#735677','#405177','#91334f'];
  const dots = document.querySelector('.page-dots');
  let selected = 0;
  function select(index) {
    selected = (index + screens.length) % screens.length;
    const button = screens[selected];
    const screen = button.dataset.screen;
    screens.forEach((item, i) => {
      item.setAttribute('aria-pressed', item === button);
      document.getElementById(item.dataset.screen + '-info').hidden = item !== button;
      dots.children[i].classList.toggle('active', item === button);
    });
    const left = button.getBoundingClientRect().left - strip.getBoundingClientRect().left;
    strip.scrollBy({left: left + (button.offsetWidth - strip.clientWidth) / 2, behavior: conserve() ? 'auto' : 'smooth'});
    phone.closest('.tour').style.setProperty('--tone', tones[selected]);
    tourScreen.hidden = false;
    previews.forEach(video => {
      video.hidden = video.dataset.demo !== screen;
      if (!video.hidden) tourScreen.hidden = true;
      refreshVideo(video);
    });
    phone.querySelectorAll('[data-preview]').forEach(preview => {
      preview.hidden = preview.dataset.preview !== screen;
      if (!preview.hidden) tourScreen.hidden = true;
    });
    if (!tourScreen.hidden) {
      tourScreen.src = '/assets/site/screen-' + screen + '.webp';
      tourScreen.alt = 'Sonora ' + button.textContent.trim();
    }
    if (!conserve()) phone.animate?.([{opacity:.55,transform:'translateY(5px)'},{opacity:1,transform:'none'}],{duration:260});
  }
  screens.forEach((button,i) => {
    dots.append(document.createElement('i'));
    button.onclick = () => select(i);
    button.onkeydown = e => {
      if (!['ArrowLeft','ArrowRight'].includes(e.key)) return;
      e.preventDefault();
      select(i + (e.key === 'ArrowLeft' ? -1 : 1));
      screens[selected].focus({preventScroll:true});
    };
  });
  dots.firstElementChild.classList.add('active');
  let start;
  phone.addEventListener('pointerdown', e => {
    if (e.isPrimary && !e.target.closest('.sound')) start = [e.clientX,e.clientY];
  });
  phone.addEventListener('pointercancel', () => { start = null; });
  phone.addEventListener('pointerup', e => {
    if (!start || !e.isPrimary) return;
    const dx = e.clientX - start[0], dy = e.clientY - start[1];
    start = null;
    if (Math.abs(dx) > Math.max(36, Math.abs(dy)*1.4)) {
      select(selected + (dx < 0 ? 1 : -1));
    }
  });
  // Keep native menus on interactive controls and suppress image actions only on screenshots.
  for (const event of ['contextmenu', 'dragstart']) {
    phone.addEventListener(event, e => {
      if (!tourScreen.hidden) e.preventDefault();
    });
  }
}

if (audio) {
  const dialog = document.querySelector('#immersive');
  const lyrics = document.querySelector('.lyrics');
  const parent = lyrics.parentElement;
  const expand = document.querySelector('#expand-lyrics');
  const label = expand.querySelector('span');
  expand.hidden = false;
  expand.onclick = () => {
    if (dialog.open) return dialog.close();
    dialog.append(lyrics);
    label.textContent = 'Exit full screen';
    dialog.showModal();
    expand.focus();
  };
  dialog.onclose = () => {
    parent.append(lyrics);
    label.textContent = 'Full screen';
    expand.focus({preventScroll:true});
  };
}

const listener = document.querySelector('.listener');
if (listener) {
  const controls = document.querySelector('.recap-controls');
  const value = listener.querySelector('strong');
  const category = listener.querySelector('strong + span');
  const detail = listener.querySelector('small');
  const cards = [
    [value.textContent, category.textContent, detail.textContent, '#63206d'],
    ['Munbe Vaa', 'Top song', 'A.R. Rahman · 186 plays', '#952257'],
    ['A.R. Rahman', 'Top artist', '3,142 min · 812 plays', '#756536'],
    ['Vaaranam Aayiram', 'Top album', 'Harris Jayaraj · 1,320 min', '#555963'],
  ];
  let index = 0;
  function advance(step) {
    index = (index + step + cards.length) % cards.length;
    const [title, label, stats, tone] = cards[index];
    value.textContent = title;
    category.textContent = label;
    detail.textContent = stats;
    listener.style.setProperty('--tone', tone);
  }
  controls.firstElementChild.onclick = () => advance(-1);
  controls.lastElementChild.onclick = () => advance(1);
  controls.hidden = false;
}

const cardsSection = document.querySelector('.lyric-cards');
if (cardsSection) {
  const choices = cardsSection.querySelector('.choices');
  const still = cardsSection.querySelector('a');
  const video = cardsSection.querySelector('video');
  function showCard(animated) {
    choices.firstElementChild.setAttribute('aria-pressed', animated);
    choices.lastElementChild.setAttribute('aria-pressed', !animated);
    still.hidden = animated;
    video.hidden = !animated;
    if (animated) manual.add(video);
    refreshVideo(video);
    const shown = animated ? video : still;
    if (!conserve()) shown.animate?.([{opacity:.25},{opacity:1}],300);
  }
  choices.firstElementChild.onclick = () => showCard(true);
  choices.lastElementChild.onclick = () => showCard(false);
  choices.hidden = false;
}


function muteDemos(except) {
  for (const video of demos) {
    if (video !== except) video.muted = true;
  }
}
audio?.addEventListener('play', () => muteDemos());
for (const video of demos) {
  const button = video.nextElementSibling;
  if (!button?.matches('.sound')) continue;
  video.addEventListener('error', () => {
    if (stills.has(video)) return;
    const img = document.createElement('img');
    img.className = 'media-still';
    img.src = video.poster;
    img.alt = video.getAttribute('aria-label') + ' · still preview';
    img.draggable = false;
    const note = document.createElement('span');
    note.className = 'media-note';
    note.textContent = 'Still preview · video unavailable';
    button.after(img,note);
    stills.set(video,{img,note,sound:button});
    video.classList.add('media-failed');
    refreshVideo(video);
  });
  // The app tour uses a single sound control. Keep the separate card preview unchanged.
  if (!video.closest('.tour-phone')) {
    const start = document.createElement('button');
    start.className = 'start-demo';
    start.textContent = '▶';
    start.setAttribute('aria-label', 'Play ' + video.getAttribute('aria-label'));
    start.hidden = true;
    button.after(start);
    startButtons.set(video, start);
    start.onclick = () => {
      manual.add(video);
      ensureVideoSource(video);
      video.play().catch(() => { start.hidden = false; });
    };
    video.addEventListener('playing', () => { start.hidden = true; });
  }
  const updateSound = () => button.setAttribute('aria-pressed', !video.muted);
  video.addEventListener('volumechange', updateSound);
  button.addEventListener('click', async () => {
    if (!video.muted) {
      video.muted = true;
      return;
    }
    manual.add(video);
    muteDemos(video);
    audio?.pause();
    video.muted = false;
    ensureVideoSource(video);
    try {
      await video.play();
    } catch {
      video.muted = true;
    }
  });
  updateSound();
  button.hidden = false;
}

// Local animation only. A demo never connects to the room server.
let roomTimer, roomPaused = false, roomStarted = false, elapsed = 0;
const conversation = [
  ['Mira','This part gets me every time'],
  ['Arjun','Turn it up 🎧'],
  ['You','Straight back to college 🥹'],
  ['Mira','Hosanna next?'],
  ['You','Added it to the queue ❤️']
];
function heart() {
  if (conserve()) return;
  const note = document.createElement('span');
  note.className = 'heart';
  note.textContent = '❤️';
  note.setAttribute('aria-hidden','true');
  roomDemo.append(note);
  setTimeout(() => note.remove(), 1500);
}
function tickRoom() {
  elapsed++;
  const seconds = (84 + elapsed) % 355;
  roomDemo.querySelector('time').textContent = Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2,'0');
  roomDemo.style.setProperty('--progress', seconds / 355 * 100 + '%');
  if (elapsed % 4 === 0) {
    const [name, message] = conversation[elapsed / 4 % conversation.length];
    const bubble = roomDemo.querySelector('.chat-line span');
    const sender = document.createElement('b');
    sender.textContent = name;
    bubble.replaceChildren(sender, ' ' + message);
    if (!conserve()) bubble.animate?.([{opacity:0,transform:'translateY(6px)'},{opacity:1,transform:'none'}],250);
  }
  if (elapsed % 12 === 3) heart();
}
function refreshRoom() {
  if (!roomDemo) return;
  const paused = roomPaused || (conserve() && !roomStarted);
  const control = roomDemo.querySelector('.demo-toggle');
  control.textContent = paused ? '▶' : 'Ⅱ';
  control.setAttribute('aria-label', paused ? 'Play room preview' : 'Pause room preview');
  clearInterval(roomTimer);
  if (!paused && visible.has(roomDemo) && !document.hidden) roomTimer = setInterval(tickRoom,1000);
}
if (roomDemo) {
  const toggle = roomDemo.querySelector('.demo-toggle');
  const react = roomDemo.querySelector('.chat-line button');
  toggle.hidden = react.hidden = false;
  toggle.onclick = () => {
    roomPaused = !(roomPaused || (conserve() && !roomStarted));
    roomStarted = true;
    refreshRoom();
  };
  react.onclick = () => {
    heart();
    react.textContent = '💖';
    clearTimeout(react.reset);
    react.reset = setTimeout(() => { react.textContent = '❤️'; }, 1400);
  };
}
const observed = [...demos, roomDemo, document.querySelector('.devices'), document.querySelector('.lyrics')].filter(Boolean);
if ('IntersectionObserver' in window) {
  const observer = new IntersectionObserver(entries => {
    for (const entry of entries) {
      const shown = entry.isIntersecting && entry.intersectionRatio >= .15;
      if (shown) visible.add(entry.target);
      else visible.delete(entry.target);
      entry.target.classList.toggle('onscreen', shown);
      if (shown && entry.target.classList.contains('lyrics')) entry.target.dispatchEvent(new Event('visibilityrefresh'));
    }
    refreshPage();
  }, {threshold:[0,.15]});
  observed.forEach(item => observer.observe(item));
} else {
  observed.forEach(item => { visible.add(item); item.classList.add('onscreen'); });
}
document.addEventListener('visibilitychange',refreshPage);
motion.addEventListener('change',refreshPage);
connection?.addEventListener?.('change',refreshPage);
if (demos.length && navigator.getBattery) navigator.getBattery().then(status => {
  battery = status;
  status.addEventListener('levelchange',refreshPage);
  status.addEventListener('chargingchange',refreshPage);
  refreshPage();
}).catch(() => {});
refreshPage();

// One response provides device builds and real release notes. Never invent an APK URL.
function stableRelease(release) {
  return release && !release.draft && !release.prerelease && release.tag_name && Array.isArray(release.assets);
}
function deviceAsset(release, device) {
  const patterns = {phone: /^Sonora[-_]/i, tv: /^Sonora[-_]?TV[-_]/i, watch: /^Sonora[-_]?Wear(?:OS)?[-_.]/i};
  return release.assets.find(asset => patterns[device]?.test(asset.name) &&
    /\.apk$/i.test(asset.name) && !/(?:debug|unsigned|arm64|armeabi|x86|beta)/i.test(asset.name) &&
    !(device === 'phone' && /^Sonora[-_](?:TV|Wear)/i.test(asset.name)) &&
    asset.browser_download_url?.startsWith('https://github.com/susil0311/Sonora-music/releases/download/'));
}
function applyReleases(releases, links) {
  const version = document.querySelector('#version');
  const hero = document.querySelector('#hero-version');
  const available = releases.filter(stableRelease);
  let count = 0;
  for (const link of links) {
    const pkg = link.closest('.package');
    const match = available.map(release => ({release, asset:deviceAsset(release,pkg.dataset.device)})).find(item => item.asset);
    const detail = document.createElement('small');
    detail.className = 'package-release';
    if (match) {
      count++;
      link.href = match.asset.browser_download_url;
      link.textContent = 'Download APK';
      detail.textContent = match.release.tag_name + (match.asset.size > 0 ? ' · ' + (match.asset.size / 1048576).toFixed(1) + ' MB' : '');
    } else {
      link.textContent = 'View releases';
      detail.textContent = available.length ? 'Check releases for architecture-specific APKs' : 'No public APK found for this device';
    }
    pkg.querySelector('[data-platform]').after(detail);
  }
  version.textContent = count ? 'Choose your device · latest published APKs' :
    available.length ? 'Stable releases · no matching public APKs' : 'Public APK downloads coming soon';
  hero.textContent = available.length ? 'Stable · ' + available[0].tag_name : 'Android · TV · Wear OS';
  const history = document.querySelector('#release-history');
  for (const release of available.slice(0, 4)) {
    const details = document.createElement('details');
    const summary = document.createElement('summary');
    summary.textContent = release.tag_name + ' · ' + (release.published_at || '').slice(0,10);
    const note = document.createElement('p');
    note.textContent = (release.body || 'See GitHub for this release.').replace(/^#+ +/gm,'').slice(0,900);
    details.append(summary,note);
    history.append(details);
  }
  if (!available.length) {
    const note = document.createElement('p');
    note.textContent = 'Release notes will appear here when the first stable version is published.';
    history.append(note);
  }
}
const downloadLinks = document.querySelectorAll('.package a');
if (downloadLinks.length) {
  (async () => {
    // Reuse only fresh public release metadata within this browser tab. A failed
    // fetch deliberately falls back to the releases page, not stale APK URLs.
    const key = 'sonora-public-releases-v1';
    try {
      const cached = JSON.parse(sessionStorage.getItem(key) || 'null');
      if (cached && Date.now() - cached.at >= 0 && Date.now() - cached.at < 300000 && Array.isArray(cached.releases)) {
        applyReleases(cached.releases,downloadLinks);
        return;
      }
    } catch {}
    try {
      const response = await fetch('https://api.github.com/repos/susil0311/Sonora-music/releases?per_page=20',
        {credentials:'omit',referrerPolicy:'no-referrer',signal:AbortSignal.timeout(8000)});
      if (!response.ok) throw Error('Release lookup failed');
      const releases = await response.json();
      if (!Array.isArray(releases)) throw Error('Invalid release data');
      applyReleases(releases,downloadLinks);
      try {
        const compact = releases.filter(stableRelease).slice(0,20).map(r=>({
          tag_name:r.tag_name,published_at:r.published_at,body:(r.body||'').slice(0,900),
          draft:false,prerelease:false,assets:r.assets.map(a=>({name:a.name,size:a.size,browser_download_url:a.browser_download_url}))
        }));
        sessionStorage.setItem(key,JSON.stringify({at:Date.now(),releases:compact}));
      } catch {}
    } catch {
      document.querySelector('#version').textContent = 'Could not check downloads · visit GitHub Releases';
    }
  })();
}
