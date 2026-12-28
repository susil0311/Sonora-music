// One response provides device builds and real release notes. Never invent an APK URL.
function stableRelease(release) {
  return release && !release.draft && !release.prerelease && release.tag_name && Array.isArray(release.assets);
}
function deviceAsset(release, device) {
  const patterns = {phone: /^Sonora[-_]/i, tv: /^Sonora[-_]?TV[-_]/i, watch: /^Sonora[-_]?Wear(?:OS)?[-_.]/i};
  return release.assets.find(asset => patterns[device]?.test(asset.name) &&
    /\.apk$/i.test(asset.name) && !/(?:debug|unsigned|arm64|armeabi|x86|beta)/i.test(asset.name) &&
    !(device === 'phone' && /^Sonora[-_](?:TV|Wear)/i.test(asset.name)) &&
    asset.browser_download_url?.startsWith('https://github.com/susil0311/Sonora-music/releases/download/'));
}
function applyReleases(releases, links) {
  const version = document.querySelector('#version');
  const hero = document.querySelector('#hero-version');
  const available = releases.filter(stableRelease);
  let count = 0;
  for (const link of links) {
    const pkg = link.closest('.package');
    const match = available.map(release => ({release, asset:deviceAsset(release,pkg.dataset.device)})).find(item => item.asset);
    const detail = document.createElement('small');
    detail.className = 'package-release';
    if (match) {
      count++;
      link.href = match.asset.browser_download_url;
      link.textContent = 'Download APK';
      detail.textContent = match.release.tag_name + published(match.release) + (match.asset.size > 0 ? ' · ' + (match.asset.size / 1048576).toFixed(1) + ' MB' : '');
    } else {
      link.textContent = 'View releases';
      detail.textContent = available.length ? 'Check releases for architecture-specific APKs' : 'No public APK found for this device';
    }
    pkg.querySelector('[data-platform]').after(detail);
  }
  version.textContent = count ? 'Choose your device · latest published APKs' :
    available.length ? 'Stable releases · no matching public APKs' : 'Public APK downloads coming soon';
  hero.textContent = available.length ? 'Stable · ' + available[0].tag_name + published(available[0]) : 'Android · TV · Wear OS';
  const history = document.querySelector('#release-history');
  for (const release of available.slice(0, 4)) {
    const details = document.createElement('details');
    const summary = document.createElement('summary');
    summary.textContent = release.tag_name + ' · ' + (release.published_at || '').slice(0,10);
    const note = document.createElement('p');
    note.textContent = (release.body || 'See GitHub for this release.')
      .replace(/^#+ +/gm, '')
      .replace(/^\s*[-*] +/gm, '• ')
      .replace(/\[([^\]]+)\]\([^)]+\)/g, '$1')
      .replace(/(\*\*|\*|`)(.+?)\1/g, '$2')
      .slice(0, 900);
    details.append(summary,note);
    history.append(details);
  }
  if (!available.length) {
    const note = document.createElement('p');
    note.textContent = 'Release notes will appear here when the first stable version is published.';
    history.append(note);
  }
}
const downloadLinks = document.querySelectorAll('.package a');
if (downloadLinks.length) {
  (async () => {
    // Reuse only fresh public release metadata within this browser tab. A failed
    // fetch deliberately falls back to the releases page, not stale APK URLs.
    const key = 'sonora-public-releases-v1';
    try {
      const cached = JSON.parse(sessionStorage.getItem(key) || 'null');
      if (cached && Date.now() - cached.at >= 0 && Date.now() - cached.at < 300000 && Array.isArray(cached.releases)) {
        applyReleases(cached.releases,downloadLinks);
        return;
      }
    } catch {}
    try {
      const response = await fetch('https://api.github.com/repos/susil0311/Sonora-music/releases?per_page=20',
        {credentials:'omit',referrerPolicy:'no-referrer',signal:AbortSignal.timeout(8000)});
      if (!response.ok) throw Error('Release lookup failed');
      const releases = await response.json();
      if (!Array.isArray(releases)) throw Error('Invalid release data');
      applyReleases(releases,downloadLinks);
      try {
        const compact = releases.filter(stableRelease).slice(0,20).map(r=>({
          tag_name:r.tag_name,published_at:r.published_at,body:(r.body||'').slice(0,900),
          draft:false,prerelease:false,assets:r.assets.map(a=>({name:a.name,size:a.size,browser_download_url:a.browser_download_url}))
        }));
        sessionStorage.setItem(key,JSON.stringify({at:Date.now(),releases:compact}));
      } catch {}
    } catch {
      document.querySelector('#version').textContent = 'Could not check downloads · visit GitHub Releases';
    }
  })();
}


function published(release) {
  return release.published_at ? ' · ' + release.published_at.slice(0,10) : '';
}

function deviceHint(agent) {
  if (/Wear OS|Android Wear/i.test(agent)) return 'watch';
  if (/Android TV|GoogleTV|Google TV|SMART-TV|AFT\w+/i.test(agent)) return 'tv';
  if (/Android.*Mobile/i.test(agent)) return 'phone';
}
const device = deviceHint(navigator.userAgent);
if (device) {
  const label = document.createElement('small');
  label.className = 'device-match';
  label.textContent = 'Suggested for this device';
  document.querySelector('[data-device="' + device + '"] [data-platform]')?.after(label);
}

const project = document.querySelector('#project-info');
if (project) {
  async function metadata(path, render) {
    const key = 'sonora-site-v1:' + path;
    try {
      const cached = JSON.parse(sessionStorage.getItem(key));
      if (cached && Date.now() - cached.at < 900000) return render(cached.data);
    } catch {}
    try {
      const response = await fetch('https://api.github.com/repos/susil0311/Sonora-music' + path,
        {credentials:'omit',referrerPolicy:'no-referrer',signal:AbortSignal.timeout(6000)});
      if (!response.ok) return;
      const data = await response.json();
      render(data);
      sessionStorage.setItem(key, JSON.stringify({at:Date.now(),data}));
    } catch { /* Optional project details stay hidden offline. */ }
  }
  metadata('', data => {
    if (!Number.isInteger(data.stargazers_count)) return;
    const stars = document.querySelector('#stars');
    stars.textContent = '★ ' + data.stargazers_count.toLocaleString() + ' on GitHub';
    stars.hidden = project.hidden = false;
  });
  metadata('/contributors?per_page=6', people => {
    const authors = document.querySelector('#authors');
    for (const person of people) {
      if (!/^[a-z\d-]+$/i.test(person.login) || !person.avatar_url?.startsWith('https://avatars.githubusercontent.com/')) continue;
      const link = document.createElement('a');
      link.href = 'https://github.com/' + person.login;
      const photo = new Image(32,32);
      photo.alt = person.login;
      photo.referrerPolicy = 'no-referrer';
      photo.src = person.avatar_url;
      link.append(photo);
      authors.append(link);
      authors.hidden = project.hidden = false;
    }
  });
}

const zoom = document.querySelector('#zoom');
if (zoom?.showModal) {
  const gallery = [...document.querySelectorAll('.filmstrip .shot')];
  const image = zoom.querySelector('img');
  let index = 0;
  function show(position) {
    index = (position + gallery.length) % gallery.length;
    image.src = gallery[index].href;
    image.alt = gallery[index].querySelector('img').alt;
    zoom.querySelector('output').textContent = image.alt + ' · ' + (index + 1) + '/' + gallery.length;
  }
  for (const link of document.querySelectorAll('.shot')) {
    link.addEventListener('click', event => {
      const start = gallery.findIndex(item => item.href === link.href);
      if (start < 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
      event.preventDefault();
      show(start);
      zoom.showModal();
    });
  }
  const [prev,next] = zoom.querySelectorAll('.viewer-controls button');
  prev.onclick = () => show(index - 1);
  next.onclick = () => show(index + 1);
  zoom.onkeydown = event => {
    if (event.key === 'ArrowLeft') prev.click();
    if (event.key === 'ArrowRight') next.click();
  };
  let touch;
  image.ontouchstart = e => { touch = e.touches.length === 1 ? e.touches[0] : null; };
  image.ontouchend = e => {
    if (!touch) return;
    const dx = e.changedTouches[0].clientX - touch.clientX;
    const dy = e.changedTouches[0].clientY - touch.clientY;
    touch = null;
    if (Math.abs(dx) > Math.max(48, Math.abs(dy)*1.5)) show(index + (dx < 0 ? 1 : -1));
  };
  zoom.onclick = e => { if (e.target === zoom) zoom.close(); };
  zoom.onclose = () => image.removeAttribute('src');
}

const pizza = document.querySelector('#pizza');
if (pizza) {
  pizza.disabled = false;
  let slices = 0;
  pizza.onclick = () => {
    const notes = ['One slice for the bug hunter.', 'Two slices for whoever fixed it.', 'Secret track unlocked. Extra cheese.'];
    document.querySelector('#slice').textContent = notes[slices++ % notes.length];
  };
  if (new Date().getMonth() === 11) pizza.classList.add('winter');
}
