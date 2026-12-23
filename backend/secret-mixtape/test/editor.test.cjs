const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

test('editor publishes all controls and reloads through the API', async t => {
  const read = name => fs.readFileSync(path.join(__dirname, '..', 'public', name), 'utf8');
  const html = read('index.html');
  const control = () => ({
    value: '', children: [],
    addEventListener(event, listener) { this[event] = listener; },
    appendChild(child) { this.children.push(child); },
    click() {}, remove() {},
  });
  const elements = Object.fromEntries([...html.matchAll(/ id="([^"]+)"/g)].map(m => [m[1], control()]));
  const labels = [...html.matchAll(/data-label="([^"]+)"/g)].map(m => ({ ...control(), dataset: { label: m[1] } }));
  assert.equal(labels.length, 35);
  const old = process.env;
  process.env = { ...old, KV_REST_API_URL: 'https://storage.example', KV_REST_API_TOKEN: 'mock', ADMIN_SECRET: 'test' };
  t.after(() => { process.env = old; });
  let stored;
  t.mock.method(global, 'fetch', async (_, options) => {
    if (options.method === 'POST') {
      const command = JSON.parse(options.body);
      assert.equal(command[0], 'EVAL');
      const current = stored ? JSON.parse(stored).revision || 'legacy' : 'empty';
      if (command[5] !== current) return {ok:true,json:async()=>({result:'CONFLICT'})};
      stored = command[6];
      return {ok:true,json:async()=>({result:'OK'})};
    }
    return {ok:true,json:async()=>({result:stored ?? null})};
  });
  const handler = require('../api/mixtape.js');
  let exportedBlob;
  let confirm = true;
  class BackupURL extends URL {
    static createObjectURL(blob) { exportedBlob = blob; return 'blob:backup'; }
    static revokeObjectURL() {}
  }
  const context = {
    document: { getElementById: id => elements[id], querySelectorAll: () => labels, createElement: control, body: control() },
    window: { addEventListener() {}, confirm: () => confirm },
    AbortSignal, URL: BackupURL, TextEncoder, Blob, setTimeout: fn => fn(),
    async fetch(url, options) {
      assert.equal(url, '/api/mixtape');
      const headers = new Map();
      let status, body;
      await handler({ method: options.method || 'GET', body: options.body,
        headers: { authorization: options.headers?.Authorization } }, {
        setHeader(key, value) { headers.set(key, value); },
        status(code) { status = code; return this; },
        json(value) { body = value; },
      });
      return { ok: status === 200, headers, json: async () => body };
    },
  };
  const sandbox = vm.createContext(context);
  vm.runInContext(read('mixtape-format.js'), sandbox);
  await vm.runInContext(read('editor.js'), sandbox);
  assert.equal(elements.tracks.children.length, 6);
  assert.equal(elements.subtitle.value, 'You weren’t supposed to find this, cutie.');
  assert.equal(elements.intro.value, 'My developer told me to keep his favourites a secret. But your taste is immaculate, so I’ll make an exception.');
  assert.match(html, /placeholder="Oh, you really want the tea\?"/);
  assert.match(html, /placeholder="Deal\. You’re my favourite partner in musical crime\. 🤫"/);
  assert.match(elements.tracks.children[0].innerHTML, /He has a soft spot\. I have the musical receipts\./);
  assert.match(elements.tracks.children[1].innerHTML, /The kind of song that makes you smile for no reason/);
  assert.match(elements.tracks.children[2].innerHTML, /I call it falling in love again/);
  assert.match(elements.tracks.children[1].innerHTML, /This is the song he plays when someone is on his mind/);
  assert.match(elements.tracks.children[3].innerHTML, /dEppEN9N11E/);
  assert.match(elements.tracks.children[3].innerHTML, /My developer picked this song to welcome you to Sonora/);
  assert.match(elements.tracks.children[3].innerHTML, /Some looks stay with you longer than they should/);
  assert.match(elements.tracks.children[4].innerHTML, /Naan Un/);
  assert.match(elements.tracks.children[5].innerHTML, /If it starts raining while this plays/);
  const links = {
    sessions_creator_telegram: 'https://t.me/sonora',
    sessions_creator_instagram: 'https://instagram.com/sonora.music/',
    sessions_creator_avatar: 'https://example.com/portrait.jpg',
  };
  const edited = key => links[key] ?? 'Edited ' + key;
  for (const el of labels) el.value = edited(el.dataset.label);
  const fields = ['title', 'subtitle', 'intro', 'caption'];
  for (const name of fields) elements[name].value = 'Edited ' + name;
  elements.shuffleAfter.value = '2';
  elements.secret.value = 'test';
  elements.tracks.input({ target: { dataset: { i: '0', field: 'note' }, value: 'First note' } });
  elements.tracks.input({ target: { dataset: { i: '1', field: 'message' }, value: 'Custom message for the second song' } });
  assert.equal(elements.save.disabled, false);
  await elements.save.click();
  assert.equal(elements.status.textContent, 'Published.');
  assert.equal(elements.secret.value, '');
  assert.equal(JSON.parse(stored).tracks[0].note, 'First note');
  assert.equal(JSON.parse(stored).tracks[1].message, 'Custom message for the second song');
  for (const el of labels) el.value = '';
  await elements.reload.click();
  for (const el of labels) assert.equal(el.value, edited(el.dataset.label));
  for (const name of fields) assert.equal(elements[name].value, 'Edited ' + name);
  assert.equal(Number(elements.shuffleAfter.value), 2);
  // Download edited content, not source credentials or a source revision.
  elements.title.value = 'Unsaved Tamil title · இசை';
  elements.title.input();
  elements.secret.value = 'test';
  elements['export-backup'].click();
  const backupText = await exportedBlob.text();
  const backup = JSON.parse(backupText);
  assert.equal(backup.format, 'sonora-secret-mixtape');
  assert.equal(backup.version, 1);
  assert.equal(backup.mixtape.title, 'Unsaved Tamil title · இசை');
  assert.equal(backup.mixtape.labels.sessions_creator_name, edited('sessions_creator_name'));
  assert.equal(backup.mixtape.tracks[0].note, 'First note');
  assert.equal(backup.mixtape.tracks[1].message, 'Custom message for the second song');
  assert.equal(backup.mixtape.shuffleAfter, 2);
  assert.equal(backup.mixtape.revision, undefined);
  assert.equal(backup.mixtape.secret, undefined);
  assert.ok(!backupText.includes('expectedRevision'));
  // Invalid file/cancel leave all existing inputs unchanged.
  const openFile = async text => {
    elements['backup-file'].files = [{size:Buffer.byteLength(text),text:async()=>text}];
    await elements['backup-file'].change();
  };
  await openFile('{"broken":');
  assert.equal(elements.title.value, backup.mixtape.title);
  assert.match(elements['backup-status'].textContent, /not a valid JSON/);
  confirm = false;
  await openFile(JSON.stringify({...backup, mixtape:{...backup.mixtape,title:'Replaced'}}));
  assert.equal(elements.title.value, backup.mixtape.title);
  confirm = true;
  // A legacy API payload with an unrelated source revision is loaded as a draft.
  const before = JSON.parse(stored);
  await openFile(JSON.stringify({...backup.mixtape,title:'Restored on new platform',revision:'foreign-revision',adminSecret:'not imported'}));
  assert.equal(elements.secret.value, 'test');
  assert.equal(elements.title.value, 'Restored on new platform');
  assert.equal(JSON.parse(stored).title, before.title);
  assert.equal(elements.save.disabled, false);
  await elements.save.click();
  assert.equal(elements.status.textContent, 'Published.');
  assert.equal(JSON.parse(stored).title, 'Restored on new platform');
  assert.notEqual(JSON.parse(stored).revision, 'foreign-revision');
  assert.equal(JSON.parse(stored).adminSecret, undefined);

});
