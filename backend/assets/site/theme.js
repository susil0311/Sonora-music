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
    if (meta) meta.content = light ? '#F6F4F0' : '#0D0D0F';
    const toggle = document.querySelector('#theme');
    if (!toggle) return;
    toggle.textContent = light ? '☾' : '☼';
    toggle.setAttribute('aria-label', light ? 'Use dark theme' : 'Use light theme');
  }
  function bindControls() {
    const toggle = document.querySelector('#theme');
    if (toggle) {
      toggle.hidden = false;
      toggle.onclick = () => {
        saved = root.dataset.theme === 'dark' ? 'light' : 'dark';
        try { localStorage.setItem('sonora-theme', saved); } catch {}
        paint();
      };
    }
    paint();
    const menu = document.querySelector('.menu-toggle');
    const links = document.querySelector('#nav-links');
    if (menu && links) {
      const openMenu = open => {
        links.classList.toggle('open', open);
        menu.setAttribute('aria-expanded', String(open));
      };
      menu.hidden = false;
      menu.onclick = () => openMenu(!links.classList.contains('open'));
      document.addEventListener('click', e => {
        if (!menu.contains(e.target) && !links.contains(e.target) && !e.target.closest('[data-coming-soon]')) {
          openMenu(false);
        }
      });
      document.addEventListener('keydown', e => {
        if (e.key === 'Escape' && links.classList.contains('open')) {
          openMenu(false);
          menu.focus();
        }
      });
      links.addEventListener('click', e => {
        if (e.target.closest('a')) openMenu(false);
      });
    }
  }
  preferred.addEventListener?.('change', paint);
  paint();
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', bindControls, { once: true });
  } else {
    bindControls();
  }
})();
