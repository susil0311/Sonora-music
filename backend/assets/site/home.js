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
      detail.textContent = match.release.tag_name + (match.asset.size > 0 ? ' · ' + (match.asset.size / 1048576).toFixed(1) + ' MB' : '');
    } else {
      link.textContent = 'View releases';
      detail.textContent = available.length ? 'Check releases for architecture-specific APKs' : 'No public APK found for this device';
    }
    pkg.querySelector('[data-platform]').after(detail);
  }
  version.textContent = count ? 'Choose your device · latest published APKs' :
    available.length ? 'Stable releases · no matching public APKs' : 'Public APK downloads coming soon';
  hero.textContent = available.length ? 'Stable · ' + available[0].tag_name : 'Android · TV · Wear OS';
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

const zoom = document.querySelector('#zoom');
if (zoom?.showModal) {
  const image = zoom.querySelector('img');
  for (const link of document.querySelectorAll('.shot')) {
    link.addEventListener('click', event => {
      if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
      event.preventDefault();
      image.src = link.href;
      image.alt = link.querySelector('img').alt;
      zoom.showModal();
    });
  }
  zoom.addEventListener('click', event => {
    if (event.target === zoom) zoom.close();
  });
  zoom.addEventListener('close', () => image.removeAttribute('src'));
}
