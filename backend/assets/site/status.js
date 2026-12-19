(() => {
  const card = document.querySelector('#status-card');
  const title = document.querySelector('#status-title');
  const description = document.querySelector('#status-description');
  const stamp = document.querySelector('#status-updated');
  const refresh = document.querySelector('#refresh-status');
  let busy = false;
  async function update() {
    if (busy || document.hidden) return;
    busy = true; refresh.disabled = true;
    try {
      const response = await fetch('/readyz', {cache:'no-store',signal:AbortSignal.timeout(8000)});
      const data = await response.json();
      if (!Number.isInteger(data.parties) || !Number.isInteger(data.members)) throw Error('Invalid status');
      const healthy = response.ok && data.ok === true;
      card.dataset.healthy = String(healthy);
      title.textContent = healthy ? 'Listen Together is available' : 'Sonora is restarting';
      description.textContent = healthy ? 'The room service responded.' : 'New rooms may be temporarily unavailable.';
      document.querySelector('#room-count').textContent = data.parties;
      document.querySelector('#member-count').textContent = data.members;
      stamp.textContent = 'Checked ' + new Date().toLocaleTimeString();
    } catch {
      card.dataset.healthy = 'false';
      title.textContent = 'Status could not be verified';
      description.textContent = 'Could not contact the room service. Counts show the last known snapshot.';
    } finally { busy = false; refresh.disabled = false; }
  }
  refresh.hidden = false;
  refresh.onclick = update;
  document.addEventListener('visibilitychange', update);
  setInterval(update,30000);
  update();
})();
