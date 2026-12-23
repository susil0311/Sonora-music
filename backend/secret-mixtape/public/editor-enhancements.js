(() => {
  'use strict';
  const tabs = document.querySelector('#studio-tabs');
  const preview = document.querySelector('#live-preview');
  const previewTrack = document.querySelector('#preview-track');
  const previewTrackLabel = document.querySelector('#preview-track-label');
  let previewIndex = 0;
  let previewOptionsKey = '';
  let suppressDraft = false;
  const restoreDraft = document.querySelector('#restore-draft');
  const discardDraft = document.querySelector('#discard-draft');
  const historyButton = document.querySelector('#history-button');
  const historyList = document.querySelector('#history-list');
  const draftKey = 'sonora-hidden-sessions-draft-v1';
  let selected = 'mixtape';
  let draftTimer;
  const create = (tag, value, className) => {
    const el = document.createElement(tag);
    if (value != null) el.textContent = value;
    if (className) el.className = className;
    return el;
  };
  const label = key => {
    const input = labels.find(item => item.dataset.label === key);
    return input?.value.trim() || input?.placeholder || '';
  };
  function image(url, className) {
    try {
      const link = new URL(url);
      if (link.protocol !== 'https:' || link.port || link.username || link.password) return null;
      // Changing a text field needn't construct a new copy of the same cover.
      const existing = preview.querySelector('img.' + className);
      if (existing?.src === link.href) return existing;
      const img = create('img','',className);
      img.src = link.href; img.alt = ''; img.referrerPolicy = 'no-referrer'; img.loading = 'lazy';
      img.onerror = () => img.remove();
      return img;
    } catch { return null; }
  }
  function line(parent, tag, value, className) {
    if (value) parent.append(create(tag,value,className));
  }
  function showPreview() {
    if (!loaded) return;
    const body = create('div',null,'preview-screen');
    previewTrackLabel.hidden = !['mixtape','playback'].includes(selected);
    previewIndex = Math.max(0, Math.min(previewIndex, state.tracks.length - 1));
    const optionLabels = state.tracks.map((track,i)=>
      (i+1)+'. '+(track.title||videoIdOf(track.videoId)||'Untitled track'));
    const optionKey = JSON.stringify(optionLabels);
    if (previewOptionsKey !== optionKey) {
      previewOptionsKey = optionKey;
      const options = optionLabels.map((label,i)=>{
        const option = create('option',label);
        option.value=String(i); return option;
      });
      previewTrack.replaceChildren(...options);
    }
    previewTrack.value=String(previewIndex);
    const brand = create('div','Sonora','preview-brand');
    body.append(brand);
    if (selected === 'profile') {
      line(body,'small',label('sessions_behind_music'));
      const avatar = image(labels.find(x=>x.dataset.label==='sessions_creator_avatar')?.value.trim(),'preview-avatar');
      if (avatar) body.append(avatar);
      else body.append(create('div','S','preview-avatar preview-monogram'));
      line(body,'h3',label('sessions_creator_name'));
      line(body,'p',label('sessions_creator_role'),'preview-muted');
      line(body,'p',label('sessions_creator_note'));
      line(body,'p',label('sessions_creator_signature'));
      const socials = [];
      if (labels.find(x=>x.dataset.label==='sessions_creator_telegram')?.value.trim()) socials.push('Telegram');
      if (labels.find(x=>x.dataset.label==='sessions_creator_instagram')?.value.trim()) socials.push('Instagram');
      if (socials.length) line(body,'small',socials.join(' · '));
    } else if (selected === 'unlock') {
      body.append(create('div','✦','preview-seal'));
      line(body,'h3',label('sessions_unlock_found'));
      for (const key of ['sessions_unlock_hint','sessions_unlock_curious','sessions_unlock_intermediate','sessions_unlock_private'])
        line(body,'p',label(key));
      line(body,'div',label('sessions_open_envelope'),'preview-action');
    } else if (selected === 'confirmation') {
      body.append(create('div','♥','preview-seal'));
      line(body,'h3',label('sessions_confirmation_heading'));
      line(body,'p',label('sessions_confirmation_message'));
      line(body,'p',label('sessions_confirmation_closing'));
      line(body,'small',label('sessions_confirmation_signature'));
      line(body,'div',label('sessions_dismiss_confirmation'),'preview-action');
    } else {
      line(body,'small',label('sessions_private_collection'));
      line(body,'h3',label('sessions_heading_first')+' '+label('sessions_heading_second'));
      line(body,'p',els.subtitle.value.trim() || els.subtitle.placeholder);
      const track = state.tracks[previewIndex];
      const id = videoIdOf(track?.videoId);
      const art = id ? image('https://i.ytimg.com/vi/'+id+'/mqdefault.jpg','preview-art') : null;
      if (art) body.append(art);
      else body.append(create('div','♫','preview-art preview-monogram'));
      line(body,'small',label('sessions_track_index')+' '+String(previewIndex+1).padStart(2,'0')+' / '+String(state.tracks.length).padStart(2,'0'));
      line(body,'strong',track?.title||'Song title from music metadata');
      line(body,'p',track?.artist||'Artist credits','preview-muted');
      if (selected === 'playback') {
        const orderText = order.options[order.selectedIndex]?.textContent;
        line(body,'p',orderText);
        line(body,'div',label('sessions_play_track'),'preview-action');
        line(body,'small',label('secret_mixtape_previous_track')+' · '+label('secret_mixtape_next_track'));
      } else {
        if (previewIndex === 0) line(body,'p',els.title.value);
        line(body,'p',track?.message?.trim() || defaultTrackMessage(track, previewIndex));
        if (previewIndex === 0) line(body,'small',els.caption.value);
        line(body,'p',track?.note?.trim() || defaultTrackNote(track));
        line(body,'div',label('secret_mixtape_keep'),'preview-action');
      }
    }
    preview.replaceChildren(body);
  }
  const buttons = [...tabs.querySelectorAll('[data-editor-tab]')];
  const panels = [...document.querySelectorAll('[data-panel]')];
  function selectTab(key) {
    selected = key;
    buttons.forEach(button=>button.setAttribute('aria-pressed',String(button.dataset.editorTab===key)));
    panels.forEach(panel=>panel.hidden=panel.dataset.panel!==key);
    showPreview();
  }
  buttons.forEach((button,index)=>{
    button.onclick=()=>selectTab(button.dataset.editorTab);
    button.onkeydown=e=>{
      if (!['ArrowLeft','ArrowRight'].includes(e.key)) return;
      e.preventDefault();
      const next=buttons[(index+(e.key==='ArrowRight'?1:-1)+buttons.length)%buttons.length];
      selectTab(next.dataset.editorTab); next.focus();
    };
  });
  tabs.hidden=false;
  previewTrack.onchange=()=>{ previewIndex=Number(previewTrack.value); showPreview(); };
  selectTab('mixtape');

  function readDraft() {
    try { const raw=localStorage.getItem(draftKey); return raw ? JSON.parse(raw) : null; }
    catch { return null; }
  }
  function refreshDraftControls() {
    const available=Boolean(readDraft()?.data);
    restoreDraft.hidden=discardDraft.hidden=!available;
  }
  function persistDraft() {
    if (!loaded || !dirty || suppressDraft) return;
    try {
      localStorage.setItem(draftKey,JSON.stringify({baseRevision:revision,savedAt:Date.now(),data:snapshot()}));
      refreshDraftControls();
    } catch { /* Storage may be unavailable; leave the current editor intact. */ }
  }
  function removeDraft() {
    clearTimeout(draftTimer);
    try { localStorage.removeItem(draftKey); } catch {}
    refreshDraftControls();
  }
  const originalChange = onEditorChange;
  onEditorChange=()=>{
    originalChange();
    suppressDraft=false;
    showPreview();
    clearTimeout(draftTimer);
    draftTimer=setTimeout(persistDraft,250);
  };
  onEditorLoaded=()=>{ showPreview(); refreshDraftControls(); };
  onEditorPublished=()=>{ removeDraft(); historyList.replaceChildren(); };
  window.addEventListener('pagehide',persistDraft);
  restoreDraft.onclick=()=>{
    if (busy || !loaded) return;
    const draft=readDraft();
    if (!draft?.data) return;
    const warning=draft.baseRevision!==revision ?
      'This draft was based on an older published revision. Restoring it replaces the visible editor fields; review the changes before publishing.' :
      'Restore the saved local draft? This replaces the editor fields.';
    if (window.confirm(warning)) {
      if (applyDraft(draft.data)) setStatus('Local draft restored. Review before publishing.');
      else setStatus('The local draft could not be restored.',true);
    }
  };
  discardDraft.onclick=()=>{
    if (window.confirm('Discard this browser’s saved draft? The visible editor fields will not be changed until you edit or reload.')) { suppressDraft=true; removeDraft(); }
  };
  historyButton.onclick=async()=>{
    if (busy) return;
    const secret=els.secret.value.trim();
    if (!secret) { setStatus('Enter the admin secret to view publication history.',true); els.secret.focus(); return; }
    historyButton.disabled=true;
    historyList.replaceChildren(create('p','Loading history…'));
    try {
      const {data}=await requestMixtape({headers:{Authorization:'Bearer '+secret}},'?history=1');
      historyList.replaceChildren();
      if (!data.history?.length) historyList.append(create('p','No earlier published versions.'));
      for (const version of data.history||[]) {
        const row=create('div',null,'history-row');
        const date=version.updatedAt ? new Date(version.updatedAt).toLocaleString() : 'Previous version';
        row.append(create('strong',version.title||version.subtitle||'Hidden Sessions'),create('small',date+' · '+version.tracks.length+' tracks'));
        const button=create('button','Restore as draft','ghost');
        button.type='button';
        button.onclick=()=>{
          if (!loaded||busy) return;
          if (window.confirm('Restore this version into the editor? It will not publish until you confirm.')) {
            if (applyDraft(version)) setStatus('Earlier version restored as a draft.');
          }
        };
        row.append(button); historyList.append(row);
      }
    } catch (error) {
      historyList.replaceChildren(create('p',error.message||'History unavailable.'));
    } finally { historyButton.disabled=false; }
  };

  // Native drag-and-drop for pointer users; explicit up/down buttons remain
  // available for touch screens, screen readers and keyboards.
  let dragged=-1;
  els.tracks.addEventListener('dragstart',event=>{
    const handle=event.target.closest('[data-drag]');
    if (!handle||busy) { event.preventDefault(); return; }
    dragged=Number(handle.dataset.drag);
    event.dataTransfer.setData('text/plain',String(dragged));
    event.dataTransfer.effectAllowed='move';
  });
  els.tracks.addEventListener('dragover',event=>{
    if (dragged>=0&&event.target.closest('.track')) {
      event.preventDefault();
      event.dataTransfer.dropEffect='move';
    }
  });
  els.tracks.addEventListener('drop',event=>{
    const row=event.target.closest('.track');
    if (dragged<0||!row||busy) return;
    event.preventDefault();
    const to=[...els.tracks.children].indexOf(row);
    if (to>=0&&to!==dragged&&state.tracks[dragged]) {
      const [track]=state.tracks.splice(dragged,1);
      state.tracks.splice(to,0,track);
      renderTracks(); focusTrack(to); markDirty();
    }
    dragged=-1;
  });
  els.tracks.addEventListener('dragend',()=>{dragged=-1;});
  // The old editor script may have received its response before this enhancement ran.
  if (loaded) onEditorLoaded();
  else refreshDraftControls();
})();
