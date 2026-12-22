(() => {
  'use strict';
  const root = document.documentElement;
  const preferred = matchMedia('(prefers-color-scheme: light)');
  let saved;
  try { saved = localStorage.getItem('sonora-theme'); } catch {}
  function isLight() {
    return saved === 'light' || (saved !== 'dark' && preferred.matches);
  }
  function paint() {
    const light = isLight();
    root.dataset.theme = light ? 'light' : 'dark';
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.content = light ? '#faf7f3' : '#141316';
    const toggle = document.querySelector('#theme');
    if (!toggle) return;
    toggle.textContent = light ? '☾' : '☼';
    toggle.setAttribute('aria-label', light ? 'Use dark theme' : 'Use light theme');
  }
  function bindToggle() {
    const toggle = document.querySelector('#theme');
    if (!toggle) return;
    toggle.hidden = false;
    toggle.onclick = () => {
      saved = root.dataset.theme === 'dark' ? 'light' : 'dark';
      try { localStorage.setItem('sonora-theme', saved); } catch {}
      paint();
    };
    paint();
  }
  preferred.addEventListener?.('change', paint);
  paint();
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', bindToggle, { once: true });
  } else {
    bindToggle();
  }
})();
