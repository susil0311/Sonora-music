(() => {
  const $ = id => document.getElementById(id);
  const refresh = $('refresh-status');
  const labels = {available:'Available', maintenance:'New rooms paused', restarting:'Restarting', configured:'Configured', checking:'Checking', unavailable:'Unavailable', disabled:'Not enabled', unknown:'Unverified'};
  function state(id, value) {
    const el = $(id);
    el.dataset.state = Object.hasOwn(labels, value) ? value : 'unknown';
    el.textContent = labels[el.dataset.state];
  }
  let busy = false;
  let lastCheck = '';
  const descriptions = {
    available: 'The queue is open. Bring a song.',
    maintenance: 'Existing rooms can keep listening.',
    restarting: 'Quick soundcheck. Try again in a moment.',
  };
  async function update() {
    if (busy || document.hidden) return;
    busy = true; refresh.disabled = true;
    try {
      const response = await fetch('/api/site/status', {cache:'no-store',signal:AbortSignal.timeout(8000)});
      if (!response.ok) throw Error();
      const data = await response.json();
      if (!Number.isInteger(data.parties) || !Number.isInteger(data.members)) throw Error();
      const healthy = data.rooms === 'available';
      $('status-card').dataset.healthy = String(healthy);
      const titles = {
        available: 'Listen Together is available',
        maintenance: 'New rooms are paused',
        restarting: 'Sonora is restarting',
      };
      $('status-title').textContent = Object.hasOwn(titles, data.rooms) ? titles[data.rooms] : 'Status could not be verified';
      $('status-description').textContent = Object.hasOwn(descriptions, data.rooms)
        ? descriptions[data.rooms] : 'Room availability hasn’t been confirmed.';
      state('site-state',data.website); state('room-state',data.rooms);
      $('room-count').textContent = data.parties;
      $('member-count').textContent = data.members;
      lastCheck = new Date().toLocaleTimeString();
      $('status-updated').textContent = 'Checked ' + lastCheck + ' · refreshes every 30 seconds while visible';
    } catch {
      $('status-card').dataset.healthy = 'false';
      $('status-title').textContent = 'Status could not be verified';
      $('status-description').textContent = 'Could not contact the service. Counts show the last known snapshot.';
      ['site-state','room-state'].forEach(id => state(id,'unknown'));
      $('status-updated').textContent = lastCheck ? 'Last successful check at ' + lastCheck : 'Showing the initial server snapshot';
    } finally { busy = false; refresh.disabled = false; }
  }
  refresh.hidden = false;
  refresh.onclick = update;
  document.addEventListener('visibilitychange', update);
  setInterval(update,30000);
  update();
})();
