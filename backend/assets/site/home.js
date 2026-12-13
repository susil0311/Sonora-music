const audio = document.querySelector('#audio');
const play = document.querySelector('.play');
const wave = document.querySelector('.wave');
const seek = wave.querySelector('input');
const time = document.querySelector('.time');
const stage = document.querySelector('.stage');

// Peak amplitudes of the bundled 24-second instrumental.
const levels = [80, 43, 28, 25, 18, 9, 87, 47, 29, 26, 17, 5, 82, 47, 30, 27, 18, 9, 81, 47, 29, 25, 17, 5, 82, 41, 27, 24, 17, 8, 88, 46, 29, 24, 16, 3, 82, 46, 30, 25, 17, 4, 81, 46, 29, 25, 17, 4];
const bars = levels.map(level => {
  const bar = document.createElement('i');
  bar.style.height = level + '%';
  wave.firstElementChild.append(bar);
  return bar;
});
function renderTime() {
  const total = audio.duration || 24;
  const position = audio.currentTime;
  seek.value = position;
  time.textContent = '0:' + String(Math.round(total - position)).padStart(2, '0');
  seek.setAttribute('aria-valuetext', Math.floor(position) + ' of 24 seconds');
  bars.forEach((bar, i) => bar.classList.toggle('played', i / bars.length < position / total));
}
function renderState() {
  stage.classList.toggle('playing', !audio.paused);
  play.setAttribute('aria-label', audio.paused ? 'Play Afterglow' : 'Pause Afterglow');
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

const join = document.querySelector('#listen form');
const code = join.elements.code;
const error = document.querySelector('#error');
code.addEventListener('input', () => {
  error.textContent = '';
  code.removeAttribute('aria-invalid');
});
join.addEventListener('submit', event => {
  const clean = code.value.trim().replace(/[\s-]/g, '');
  if (!/^[a-tv-z0-9]{6}$/i.test(clean)) {
    event.preventDefault();
    error.textContent = 'Enter the six letters or numbers from your invite.';
    code.setAttribute('aria-invalid', 'true');
    code.focus();
  }
});
