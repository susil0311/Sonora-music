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
      const second = view === 'daylight' ? 'player' : 'daylight';
      for (const [img,key] of [[front, view],[rear,second]]) {
        img.src = '/assets/site/screen-' + key + '.webp';
        img.alt = 'Sonora ' + (key === 'daylight' ? 'Home' : key);
      }
      $('.devices').style.setProperty('--art', 'url("' + front.src + '")');
      if (motionOK()) front.animate?.([{opacity:.35},{opacity:1}], 320);
    }
    screens.forEach(button => button.onclick = () => show(button));
    const phone = front.closest('.phone');
    front.draggable = false;
    let origin;
    phone.onpointerdown = e => { if (e.isPrimary) origin = [e.clientX,e.clientY]; };
    phone.onpointercancel = () => { origin = null; };
    phone.onpointerup = e => {
      if (!origin || !e.isPrimary) return;
      const dx = e.clientX - origin[0], dy = e.clientY - origin[1];
      origin = null;
      if (Math.abs(dy) > 32) return;
      const current = screens.findIndex(b => b.getAttribute('aria-pressed') === 'true');
      show(screens[(current + (dx > 34 ? -1 : 1) + screens.length) % screens.length]);
    };
  }

  const studio = $('#personalise');
  if (studio) {
    const home = $('.sample-home'), card = $('.aura-pass'), field = $('#listener');
    const bars = Array.from({length: 58}, () => $('.waveform').appendChild(document.createElement('i')));
    const gold = $('[data-option="gold"]');
    function personalise() {
      const name = field.value.trim() || 'Listener';
      if (gold.hidden && name.toLowerCase() === 'susil') {
        gold.hidden = false;
        gold.click();
        $('#gold-note').textContent = 'Founder edition unlocked. Gold is yours to keep until you reload.';
      }
      const crush = home.dataset.voice === 'crush';
      $('#hello').textContent = (crush ? 'Hey, ' : 'Welcome, ') + name + (crush ? ' ♡' : '');
      $('#aside-line').textContent = crush ? 'Which song made you think of them?' : 'Your usual three songs or something new?';
      $('#pass-name').textContent = name;
      let hash = 17;
      for (const ch of name) hash = (Math.imul(hash,31) + ch.codePointAt(0)) >>> 0;
      $('#serial').textContent = 'AU / ' + hash.toString(16).padStart(6,'0').slice(-6).toUpperCase();
      bars.forEach(bar => {
        hash = (Math.imul(hash,1664525) + 1013904223) >>> 0;
        bar.style.height = 12 + hash % 89 + '%';
      });
    }
    studio.querySelectorAll('[data-control]').forEach(group => {
      const key = group.dataset.control;
      const options = [...group.querySelectorAll('button')];
      options.forEach(button => button.onclick = () => {
        options.forEach(el => el.setAttribute('aria-pressed',el === button));
        (key === 'metal' ? card : home).dataset[key] = button.dataset.option;
        if (key === 'voice') personalise();
      });
    });
    field.oninput = personalise;
    const avatar = $('#tape-key'), tape = $('#secret-tape'), hint = $('#tape-hint');
    const pizza = $('.pizza-egg'), pizzaNote = $('#pizza-note');
    let lastTap = -Infinity, hintTimer, slices = 0, spins = 0;
    avatar.disabled = pizza.disabled = false;
    avatar.onclick = () => {
      const now = performance.now();
      clearTimeout(hintTimer);
      if (now - lastTap > 5000) {
        lastTap = now;
        hint.textContent = 'Psst. Tap once more for the mixtape.';
        hintTimer = setTimeout(() => { hint.textContent = ''; }, 5000);
        return;
      }
      lastTap = -Infinity;
      hint.textContent = '';
      tape.showModal();
    };
    tape.onclose = () => avatar.focus({preventScroll:true});
    pizza.onclick = () => {
      slices = (slices + 1) % 5;
      pizzaNote.textContent = ['Pizza thief! The last slice was for the dev.', 'One slice?', 'Two already?', 'Save some for the dev.', 'One left…'][slices];
      if (!slices && motionOK()) {
        pizza.animate([{transform:'rotate(0)'},{transform:'rotate(-12deg) scale(1.08)'},{transform:'rotate(9deg)'},{transform:'none'}], 480);
        for (let i = -3; i <= 3; i++) {
          const slice = document.createElement('span');
          slice.textContent = '🍕';
          slice.setAttribute('aria-hidden','true');
          pizza.appendChild(slice);
          slice.animate([{opacity:1},{transform:'translate('+i*22+'px, -'+(95-Math.abs(i)*12)+'px) rotate('+i*65+'deg)',opacity:0}], 750).finished.then(() => slice.remove(), () => slice.remove());
        }
      }
    };
    const brand = $('.site-header .brand');
    brand.addEventListener('click', () => {
      if (++spins % 3 === 0 && motionOK()) brand.querySelector('img').animate(
        [{transform:'rotate(0)'},{transform:'rotate(720deg)'}], {duration:1250,easing:'ease-out'});
    });
    if (new Date().getHours() < 5) {
      $('.hero .eyebrow').textContent = 'Midnight club · One more song?';
    }
    personalise();
    studio.hidden = false;
    const stage = $('.pass-stage');
    let frame;
    function reset() {
      cancelAnimationFrame(frame);
      card.style.transform = '';
      card.style.removeProperty('--shine');
    }
    stage.onpointermove = e => {
      if (!motionOK()) return reset();
      cancelAnimationFrame(frame);
      frame = requestAnimationFrame(() => {
        const box = stage.getBoundingClientRect();
        const x = (e.clientX-box.left)/box.width, y = (e.clientY-box.top)/box.height;
        card.style.transform = 'rotateX('+(0.5-y)*14+'deg) rotateY('+(x-0.5)*18+'deg)';
        card.style.setProperty('--shine', Math.round(x*100)+'%');
      });
    };
    stage.onpointerleave = stage.onpointercancel = reset;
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
