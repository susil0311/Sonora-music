(() => {
  'use strict';
  const root = document.documentElement;
  const toggle = document.querySelector('#theme');
  const meta = document.querySelector('meta[name="theme-color"]');
  const preferred = matchMedia('(prefers-color-scheme: light)');
  let saved;
  try { saved = localStorage.getItem('sonora-theme'); } catch {}
  function paint() {
    const light = saved === 'light' || (saved !== 'dark' && preferred.matches);
    root.dataset.theme = light ? 'light' : 'dark';
    if (meta) meta.content = light ? '#fff8f3' : '#100e10';
    if (!toggle) return;
    toggle.textContent = light ? '☾' : '☼';
    toggle.setAttribute('aria-label', light ? 'Use dark theme' : 'Use light theme');
  }
  if (toggle) {
    toggle.hidden = false;
    toggle.onclick = () => {
      saved = root.dataset.theme === 'dark' ? 'light' : 'dark';
      try { localStorage.setItem('sonora-theme', saved); } catch {}
      paint();
    };
  }
  preferred.addEventListener?.('change', paint);
  paint();
})();
