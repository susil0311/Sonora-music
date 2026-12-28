(() => {
  'use strict';
  const root = document.documentElement;
  const preferred = matchMedia('(prefers-color-scheme: light)');
  let saved;
  try { saved = localStorage.getItem('sonora-theme'); } catch {}
  function paint() {
    const light = saved === 'light' || (!['dark','amoled'].includes(saved) && preferred.matches);
    root.dataset.theme = light ? 'light' : saved === 'amoled' ? 'amoled' : 'dark';
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.content = light ? '#F6F4F0' : saved === 'amoled' ? '#000000' : '#0D0D0F';
    const toggle = document.querySelector('#theme');
    if (!toggle) return;
    toggle.textContent = light ? '☾' : saved === 'amoled' ? '☼' : '◐';
    toggle.setAttribute('aria-label', light ? 'Use dark theme' : saved === 'amoled' ? 'Use light theme' : 'Use AMOLED theme');
  }
  function bindToggle() {
    const toggle = document.querySelector('#theme');
    if (!toggle) return;
    toggle.hidden = false;
    toggle.onclick = () => {
      saved = {light:'dark', dark:'amoled', amoled:'light'}[root.dataset.theme];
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
