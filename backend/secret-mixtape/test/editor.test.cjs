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
  const context = {
    document: { getElementById: id => elements[id], querySelectorAll: () => labels, createElement: control },
    window: { addEventListener() {}, confirm: () => true },
    AbortSignal, URL,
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
  await vm.runInNewContext(read('editor.js'), context);
  assert.equal(elements.tracks.children.length, 5);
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
  assert.equal(elements.save.disabled, false);
  await elements.save.click();
  assert.equal(elements.status.textContent, 'Published.');
  assert.equal(elements.secret.value, '');
  assert.equal(JSON.parse(stored).tracks[0].note, 'First note');
  for (const el of labels) el.value = '';
  await elements.reload.click();
  for (const el of labels) assert.equal(el.value, edited(el.dataset.label));
  for (const name of fields) assert.equal(elements[name].value, 'Edited ' + name);
  assert.equal(Number(elements.shuffleAfter.value), 2);
});
