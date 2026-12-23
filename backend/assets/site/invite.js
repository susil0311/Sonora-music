(() => {
  const code = document.getElementById('inviteCode');
  const status = document.getElementById('invite-status');
  if (!code || !status) return;
  const link = code.dataset.inviteUrl || location.origin + '/invite/' + encodeURIComponent(code.textContent.trim());
  async function copyText(value) {
    try { await navigator.clipboard.writeText(value); return true; }
    catch {
      const field = document.createElement('textarea');
      field.value = value; field.style.position = 'fixed'; field.style.opacity = '0';
      document.body.append(field); field.select();
      let copied = false;
      try { copied = document.execCommand('copy'); } catch {}
      field.remove(); return copied;
    }
  }
  const copyCode = document.getElementById('copyBtn');
  copyCode.onclick = async () => {
    const copied = await copyText(code.textContent.trim());
    status.textContent = copied ? 'Room code copied.' : 'Select the room code to copy it.';
    copyCode.focus();
  };
  const copyLink = document.getElementById('copy-link');
  copyLink.onclick = async () => {
    if (await copyText(link)) status.textContent = 'Invite link copied.';
    else status.textContent = 'Could not copy the invite. Share the address shown in your browser.';
    copyLink.focus();
  };
  const share = document.getElementById('share-link');
  if (navigator.share) {
    share.hidden = false;
    share.onclick = async () => {
      try { await navigator.share({title:'Listen Together · Sonora', text:'Join my Sonora listening room', url:link}); }
      catch (error) { if (error.name !== 'AbortError') status.textContent = 'Could not share. Copy the link instead.'; }
    };
  }
})();
