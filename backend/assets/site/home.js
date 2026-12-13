const audio = document.querySelector('#audio');
if (audio) {
  const play = document.querySelector('.play');
  const wave = document.querySelector('.wave');
  const seek = wave.querySelector('input');
  const time = document.querySelector('.time');
  const stage = document.querySelector('.stage');

  const levels = Array.from({ length: 48 }, (_, i) => 20 + 67 * Math.sin(i * 2.1) ** 2);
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
