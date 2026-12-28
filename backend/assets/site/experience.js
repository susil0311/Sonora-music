(() => {
  'use strict';
  const $ = selector => document.querySelector(selector);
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
    cells.hidden = clean.length > 6 || (!!field.value && !clean);
    [...cells.children].forEach((cell,i) => {
      cell.textContent = clean[i] || '';
      cell.classList.toggle('filled', i < clean.length);
      cell.classList.toggle('next',i === clean.length);
    });
    const invalid = clean.length > 6 || (field.value && !clean);
    if (invalid) alert.textContent = 'That code sounds a little off. Paste a Sonora invite or enter six characters.';
    else alert.textContent = '';
    field.setAttribute('aria-invalid', String(!!invalid));
    state.textContent = clean.length === 6 ? 'Six characters. Ready to check the room.' : '';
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
