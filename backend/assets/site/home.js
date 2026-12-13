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
    const total = audio.duration || 0;
    const position = audio.currentTime;
    const remaining = Math.round(total - position);
    seek.value = position;
    time.textContent = Math.floor(remaining / 60) + ':' + String(remaining % 60).padStart(2, '0');
    seek.setAttribute('aria-valuetext', Math.floor(position) + ' of ' + Math.round(total) + ' seconds');
    bars.forEach((bar, i) => bar.classList.toggle('played', i / bars.length < position / total));
  }
  function renderState() {
    stage.classList.toggle('playing', !audio.paused);
    play.setAttribute('aria-label', audio.paused ? 'Play Stan' : 'Pause Stan');
  }
  audio.controls = false;
  play.hidden = wave.hidden = time.hidden = false;
  play.addEventListener('click', async () => {
    if (!audio.paused) return audio.pause();
    try {
      await audio.play();
    } catch (error) {
      if (error.name === 'AbortError') return;
      play.hidden = wave.hidden = time.hidden = true;
      audio.controls = true;
    }
  });
  audio.addEventListener('play', renderState);
  audio.addEventListener('pause', renderState);
  audio.addEventListener('timeupdate', renderTime);
  audio.addEventListener('loadedmetadata', () => { seek.max = audio.duration; renderTime(); });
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
      const progress = Math.min(1, Math.max(0, (ms - times[i]) / duration));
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
    if (!media.paused && !media.ended) frame = requestAnimationFrame(update);
  }
  toggle.hidden = false;
  toggle.onclick = () => document.querySelector('.play').click();
  for (const event of ['play','pause','seeked','ended']) media.addEventListener(event, update);
  reduced.addEventListener('change', paint);
  update();
  new ResizeObserver(center).observe(rail);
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

const tourScreen = document.querySelector('#tour-screen');
if (tourScreen) {
  const previews = document.querySelectorAll('.tour-phone video');
  const screens = document.querySelectorAll('[data-screen]');
  screens.forEach(button => button.addEventListener('click', () => {
    screens.forEach(item => {
      item.setAttribute('aria-pressed', item === button);
      document.getElementById(item.dataset.screen + '-info').hidden = item !== button;
    });
    const screen = button.dataset.screen;
    tourScreen.hidden = false;
    previews.forEach(video => {
      video.hidden = video.dataset.demo !== screen;
      if (video.hidden) {
        video.muted = true;
        video.pause();
      } else {
        tourScreen.hidden = true;
        video.play().catch(() => {});
      }
    });
    if (tourScreen.hidden) return;
    tourScreen.src = '/assets/site/screen-' + button.dataset.screen + '.jpg';
    tourScreen.alt = 'Sonora ' + button.textContent;
  }));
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
    if (animated) video.play().catch(() => {
      if (!video.hidden) showCard(false);
    });
    else {
      video.muted = true;
      video.pause();
    }
  }
  choices.firstElementChild.onclick = () => showCard(true);
  choices.lastElementChild.onclick = () => showCard(false);
  choices.hidden = false;
}

const demos = document.querySelectorAll('video');
function muteDemos(except) {
  for (const video of demos) {
    if (video !== except) video.muted = true;
  }
}
audio?.addEventListener('play', () => muteDemos());
for (const video of demos) {
  const button = video.nextElementSibling;
  if (!button?.matches('.sound')) continue;
  const updateSound = () => button.setAttribute('aria-pressed', !video.muted);
  video.addEventListener('volumechange', updateSound);
  button.addEventListener('click', async () => {
    if (!video.muted) {
      video.muted = true;
      return;
    }
    muteDemos(video);
    audio?.pause();
    video.muted = false;
    try {
      await video.play();
    } catch {
      video.muted = true;
    }
  });
  updateSound();
  button.hidden = false;
}
