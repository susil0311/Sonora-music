(() => {
  const $ = id => document.getElementById(id);
  const refresh = $('ops-refresh'), stamp = $('ops-stamp');
  const labels = {available:'Available', maintenance:'New rooms paused', restarting:'Restarting', configured:'Configured', checking:'Checking', unavailable:'Unavailable', disabled:'Not enabled'};
  const value = (key, val) => { const node = document.querySelector('[data-metric="'+key+'"]'); if (node) node.textContent = val ?? '—'; };
  const mb = n => Number.isFinite(n) ? (n/1048576).toFixed(1)+' MB' : '—';
  const ms = n => Number.isFinite(n) ? n+' ms' : '—';
  const number = n => Number.isFinite(n) ? n.toLocaleString() : '—';
  let busy = false, stopped = false;
  async function update() {
    if (busy || document.hidden || stopped) return;
    busy = true; refresh.disabled = true;
    try {
      const res = await fetch('/api/control',{cache:'no-store',credentials:'same-origin',signal:AbortSignal.timeout(8000)});
      if ([401,403,404].includes(res.status)) { stopped=true; throw Error('Sign in again to refresh.'); }
      if (!res.ok) throw Error('Could not verify metrics.');
      const d = await res.json(), s=d.services, p=d.storage, i=d.interval;
      document.querySelectorAll('[data-status-key]').forEach(el => {
        const state=s[el.dataset.statusKey];
        el.dataset.state=Object.hasOwn(labels,state)?state:'checking';
        el.textContent=labels[state]||'Unknown';
      });
      ['parties','members'].forEach(k=>value(k,number(s[k])));
      ['playbackSockets','inboxConnections','inboxRequests','inboxErrors','cpuCapacity'].forEach(k=>value(k,number(d[k])));
      value('inboxMeanMs',ms(d.inboxMeanMs));
      value('version',d.version);value('goVersion',d.goVersion);
      if (Number.isFinite(d.uptimeSeconds) && d.uptimeSeconds >= 0) {
        const mins=Math.floor(d.uptimeSeconds/60);
        value('uptime',Math.floor(mins/60)+'h '+(mins%60)+'m');
      } else {
        value('uptime','—');
      }
      value('storageMode',p.mode);value('storageState',labels[p.state]||'Unknown');
      value('pool',p.mode==='postgres' && p.state==='available' ? [p.open,p.inUse,p.idle].join(' / '):'—');
      value('waitCount',p.mode==='postgres' && p.state==='available'?number(p.waitCount):'—');
      value('probeMs',p.state==='available'||p.state==='configured'?ms(p.probeMs):'—');
      $('maintenance-note').textContent=d.maintenance?'Maintenance enabled · new room creation paused.':'Maintenance off.';
      if (i) {
        value('memory',mb(i.heapBytes)+' / '+mb(i.runtimeBytes));value('goroutines',number(i.goroutines));
        value('rtt',number(i.slowRtt)+' / '+number(i.rttSamples));
        value('drift',number(i.highDrift)+' / '+number(i.driftSamples));
        ['delayed','batched','dropped','chatOpens','chatShed','chatBacklogs','throttled'].forEach(k=>value(k,number(i[k])));
        $('interval-note').textContent='Last complete minute · '+new Date(i.checkedAt).toLocaleTimeString();
      }
      stamp.textContent='Updated '+new Date(s.checkedAt).toLocaleTimeString();
    } catch(e) {
      if (stopped && timer) { clearInterval(timer); timer = null; }
      stamp.textContent=(stopped?'Session ended. Reload to sign in.':'Unable to refresh. Previous metrics may be stale.');
    }
    finally {busy=false;refresh.disabled=stopped;}
  }
  refresh.hidden=false;refresh.onclick=update;
  document.addEventListener('visibilitychange',update);
  let timer = setInterval(update,15000);
  update();
})();
