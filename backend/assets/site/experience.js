(() => {
  'use strict';
  const $ = selector => document.querySelector(selector);
  const root = document.documentElement;
  const theme = $('#theme');
  const preferred = matchMedia('(prefers-color-scheme: light)');
  let saved;
  try { saved = localStorage.getItem('sonora-theme'); } catch {}
  function paint() {
    const light = saved ? saved === 'light' : preferred.matches;
    root.dataset.theme = light ? 'light' : 'dark';
    theme.textContent = light ? '☾' : '☼';
    theme.setAttribute('aria-label', light ? 'Use dark theme' : 'Use light theme');
    $('meta[name="theme-color"]').content = light ? '#fff8f3' : '#100e10';
  }
  theme.hidden = false;
  theme.onclick = () => {
    saved = root.dataset.theme === 'dark' ? 'light' : 'dark';
    try { localStorage.setItem('sonora-theme', saved); } catch {}
    paint();
  };
  preferred.addEventListener?.('change', paint);
  paint();

  const motionOK = () => !root.classList.contains('quiet') && !matchMedia('(prefers-reduced-motion: reduce)').matches;
  if ('IntersectionObserver' in window && motionOK()) {
    const reveal = new IntersectionObserver(entries => {
      for (const entry of entries) if (entry.isIntersecting) {
        reveal.unobserve(entry.target);
        if (motionOK()) entry.target.animate?.(
          [{opacity:.35, transform:'translateY(18px)'},{opacity:1, transform:'none'}],
          {duration:550, easing:'cubic-bezier(.2,.8,.25,1)'});
      }
    });
    document.querySelectorAll('main > section:not(.hero,.dedicated)').forEach(el => reveal.observe(el));
  }

  const picker = $('.screen-switch');
  if (picker) {
    picker.hidden = false;
    const front = $('.front img');
    const rear = $('.rear img');
    const screens = [...picker.children];
    function show(button) {
      const view = button.dataset.view;
      screens.forEach(el => el.setAttribute('aria-pressed', el === button));
      const second = view === 'home' ? 'player' : 'home';
      for (const [img,key] of [[front, view],[rear,second]]) {
        img.src = '/assets/site/screen-' + key + '.webp';
        img.alt = 'Sonora ' + key;
      }
      $('.devices').style.setProperty('--art', 'url("' + front.src + '")');
      if (motionOK()) front.animate?.([{opacity:.35},{opacity:1}], 320);
    }
    screens.forEach(button => button.onclick = () => show(button));
    front.closest('.phone').onclick = () => show(screens[(screens.findIndex(b => b.ariaPressed === 'true') + 1) % screens.length]);
  }

  const tabs = $('.chat-tabs');
  if (tabs) {
    const composer = $('.demo-message');
    const input = composer.querySelector('input');
    const log = document.createElement('div');
    log.className = 'sent-list';
    log.setAttribute('role','log');
    composer.before(log);
    composer.hidden = tabs.hidden = false;
    const threads = [[],[]], drafts = ['',''];
    let current = 0;
    function render() {
      log.replaceChildren(...threads[current].map(text => {
        const line = document.createElement('p');
        line.className = 'mine';
        line.textContent = text;
        return line;
      }));
      log.scrollTop = log.scrollHeight;
    }
    [...tabs.children].forEach((button, i) => button.onclick = () => {
      drafts[current] = input.value;
      current = i;
      input.value = drafts[i];
      [...tabs.children].forEach(el => el.setAttribute('aria-pressed', el === button));
      $('.direct-demo').hidden = !i;
      $('.chat-line').hidden = !!i;
      render();
    });
    function send() {
      if (!input.value.trim()) return;
      const stamp = current ? '' : $('.demo-timeline time').textContent + ' · ';
      threads[current].push(stamp + input.value.trim());
      if (threads[current].length > 8) threads[current].shift();
      input.value = '';
      render();
      if (motionOK()) log.lastChild.animate?.([{opacity:0,transform:'translateY(6px)'},{opacity:1,transform:'none'}],220);
    }
    composer.querySelector('button').onclick = send;
    input.onkeydown = e => { if (e.key === 'Enter' && !e.isComposing) send(); };
  }

  const form = $('#listen form');
  if (!form) return;
  const field = $('#room-code'), cells = $('.cells'), alert = $('#error'), state = $('#join-state');
  const parse = value => {
    const invite = value.match(/(?:\/invite\/|sonora:\/\/party\/)([a-z0-9]{6})(?:[/?#\s]|$)/i);
    if (!invite && /[:/]/.test(value)) return '';
    return (invite?.[1] || value).toUpperCase().replace(/[^A-Z0-9]/g,'').replace(/[IL]/g,'1').replace(/O/g,'0');
  };
  function problem(message) {
    alert.textContent = message;
    field.setAttribute('aria-invalid','true');
    field.focus();
  }
  function update() {
    const clean = parse(field.value);
    if (clean.length === 6 && clean !== field.value) field.value = clean;
    cells.hidden = false;
    [...cells.children].forEach((cell,i) => {
      cell.textContent = clean[i] || '';
      cell.classList.toggle('next',i === clean.length);
    });
    const invalid = clean.length > 6 || (field.value && !clean);
    if (invalid) alert.textContent = 'Paste a Sonora invite or enter just six characters.';
    else alert.textContent = '';
    field.setAttribute('aria-invalid', String(!!invalid));
    state.textContent = clean.length === 6 ? 'Ready to open your invite' : '';
  }
  const initialError = alert.textContent;
  update();
  if (initialError) problem(initialError);
  field.addEventListener('input',update);
  field.addEventListener('paste', e => {
    const text = e.clipboardData?.getData('text');
    if (text && parse(text).length === 6) {
      e.preventDefault();
      field.value = parse(text);
      update();
    }
  });
  form.noValidate = true;
  form.onsubmit = e => {
    const clean = parse(field.value);
    if (clean.length !== 6) {
      e.preventDefault();
      problem('Enter a six-character room code or paste a valid invite.');
      return;
    }
    field.value = clean;
    form.setAttribute('aria-busy','true');
    state.textContent = 'Opening your invite…';
  };
  addEventListener('pageshow', () => {
    if (form.hasAttribute('aria-busy')) { form.removeAttribute('aria-busy'); update(); }
  });

  if ('BarcodeDetector' in window && 'createImageBitmap' in window) {
    BarcodeDetector.getSupportedFormats().then(formats => {
      if (!formats.includes('qr_code')) return;
      $('.qr-row').hidden = false;
      const upload = $('#qr-photo');
      $('#scan').onclick = () => upload.click();
      upload.onchange = async () => {
        const file = upload.files[0];
        if (!file) return;
        let image;
        try {
          image = await createImageBitmap(file);
          const codes = await new BarcodeDetector({formats:['qr_code']}).detect(image);
          const room = codes.map(x => parse(x.rawValue)).find(x => x.length === 6);
          if (!room) throw Error();
          field.value = room;
          update();
          field.focus();
        } catch {
          problem('Couldn’t read a room QR code. Try a clearer image or paste the invite.');
        } finally { image?.close(); upload.value = ''; }
      };
    }).catch(() => {});
  }

  let busy = false;
  async function refreshStats() {
    if (document.hidden || busy) return;
    busy = true;
    try {
      const response = await fetch('/',{headers:{Accept:'application/json'},cache:'no-store',signal:AbortSignal.timeout(8000)});
      if (!response.ok) return;
      const {parties,members} = await response.json();
      if (Number.isInteger(parties) && Number.isInteger(members)) {
        const values = document.querySelectorAll('.stats b');
        values[0].textContent = parties;
        values[1].textContent = members;
      }
    } catch { /* Retain the most recent server snapshot. */ }
    finally { busy = false; }
  }
  document.addEventListener('visibilitychange',refreshStats);
  setInterval(refreshStats,30000);
})();
