(() => {
  'use strict';
  const $ = selector => document.querySelector(selector);
  const root = document.documentElement;
  const motionOK = () => !root.classList.contains('quiet') && !matchMedia('(prefers-reduced-motion: reduce)').matches;
  if ('IntersectionObserver' in window && motionOK()) {
    const reveal = new IntersectionObserver(entries => {
      for (const entry of entries) if (entry.isIntersecting) {
        reveal.unobserve(entry.target);
        if (motionOK()) entry.target.animate?.(
          [{opacity:.85, transform:'translateY(12px)'},{opacity:1, transform:'none'}],
          {duration:420, easing:'cubic-bezier(.2,.8,.25,1)'});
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
    const tools = $('.demo-tools');
    composer.hidden = tabs.hidden = false;
    if (tools) tools.hidden = false;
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
      if (tools) tools.hidden = !!i;
      render();
    });
    function send() {
      if (!input.value.trim()) return;
      const stamp = current ? '' : $('.demo-timeline time').textContent + ' · ';
      threads[current].push(stamp + input.value.trim());
      if (threads[current].length > 8) threads[current].shift();
      input.value = '';
      drafts[current] = '';
      render();
      if (motionOK()) log.lastChild.animate?.([{opacity:0,transform:'translateY(6px)'},{opacity:1,transform:'none'}],220);
    }
    if (tools) tools.querySelectorAll('button').forEach(button => button.onclick = () => {
      if (current) return;
      const stamp = $('.demo-timeline time').textContent;
      threads[0].push(button.dataset.demoAction === 'moment' ? '♫ Munbe Vaa · ' + stamp : '♪ Requested next: Afterglow (sample)');
      if (threads[0].length > 8) threads[0].shift();
      render();
    });
    composer.querySelector('button').onclick = send;
    input.onkeydown = e => { if (e.key === 'Enter' && !e.isComposing) send(); };
  }

  const form = $('#listen form');
  if (!form) return;
  const field = $('#room-code'), cells = $('.cells'), alert = $('#error'), state = $('#join-state');
  const inviteOrigin = new URL(document.querySelector('link[rel=canonical]')?.href || location.href).origin;
  const parse = value => {
    const trimmed = value.trim();
    if (/[:/]/.test(trimmed)) {
      try {
        const link = new URL(trimmed);
        if (link.username || link.password) return '';
        if (link.protocol === 'sonora:' && link.hostname === 'party') {
          const server = link.searchParams.get('server');
          if (server && new URL(server).origin !== inviteOrigin) return '';
          if (!/^\/[A-Za-z0-9]{6}\/?$/.test(link.pathname)) return '';
          return link.pathname.replace(/\//g,'').toUpperCase().replace(/[IL]/g,'1').replace(/O/g,'0');
        }
        if (link.origin !== inviteOrigin || !/^\/invite\/[A-Za-z0-9]{6}\/?$/.test(link.pathname)) return '';
        return link.pathname.split('/')[2].toUpperCase().replace(/[IL]/g,'1').replace(/O/g,'0');
      } catch { return ''; }
    }
    return trimmed.toUpperCase().replace(/[^A-Z0-9]/g,'').replace(/[IL]/g,'1').replace(/O/g,'0');
  };
  function problem(message) {
    alert.textContent = message;
    field.setAttribute('aria-invalid','true');
    field.focus();
  }
  function update() {
    const clean = parse(field.value);
    if (clean.length === 6 && clean !== field.value) {
      const atEnd = field.selectionStart === field.value.length && field.selectionEnd === field.value.length;
      const start = field.selectionStart;
      field.value = clean;
      if (!atEnd && typeof start === 'number') {
        const pos = Math.min(start, clean.length);
        field.setSelectionRange?.(pos, pos);
      }
    }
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
      const response = await fetch('/api/site/status',{cache:'no-store',signal:AbortSignal.timeout(8000)});
      if (!response.ok) throw Error('Service unavailable');
      const {parties,members,rooms} = await response.json();
      const service = $('.room-service-link');
      if (service) {
        const labels = {
          available: 'Online rooms available',
          maintenance: 'New rooms paused',
          restarting: 'Server restarting',
        };
        const known = Object.hasOwn(labels, rooms);
        service.dataset.state = known ? rooms : 'unknown';
        service.querySelector('strong').textContent = known ? labels[rooms] : 'Check server status';
      }
      document.querySelector('.stats').dataset.status = 'current';
      if (Number.isInteger(parties) && Number.isInteger(members)) {
        const values = document.querySelectorAll('.stats b');
        values[0].textContent = parties;
        values[1].textContent = members;
      }
    } catch {
      document.querySelector('.stats').dataset.status = 'stale';
      const service = $('.room-service-link');
      if (service) { service.dataset.state='unknown'; service.querySelector('strong').textContent='Check server status'; }
    }
    finally { busy = false; }
  }
  document.addEventListener('visibilitychange',refreshStats);
  setInterval(refreshStats,30000);
  refreshStats();
})();

(() => {
  const demo = document.querySelector('.match-demo');
  if (!demo) return;
  const play = demo.querySelector('button');
  const result = demo.querySelector('output');
  play.hidden = false;
  result.textContent = 'Sample only · No microphone';
  play.onclick = () => {
    play.disabled = true;
    demo.classList.add('matching');
    result.textContent = 'Matching sample…';
    setTimeout(() => {
      demo.classList.remove('matching');
      result.textContent = 'Mun Andhi · Harris Jayaraj';
      play.textContent = 'Replay demo';
      play.disabled = false;
    }, 1600);
  };
  const pass = document.querySelector('.sample-pass');
  const toggle = pass?.querySelector('button');
  if (!toggle) return;
  toggle.hidden = false;
  toggle.onclick = () => {
    const month = pass.classList.toggle('month');
    pass.querySelector('output').textContent = month ? 'Sample month · 1,824 minutes' : 'Sample week · 426 minutes';
    toggle.textContent = month ? 'Show week' : 'Show month';
  };
})();
