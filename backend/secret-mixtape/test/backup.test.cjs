const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createBackup, parseBackup, sanitizeMixtape, MAX_BACKUP_BYTES } = require('../public/mixtape-format.js');

const content = {
  title: 'The Hidden Sessions', subtitle: 'தமிழ் · 🎶', intro: 'A note', caption: 'From Sonora',
  labels: {
    sessions_creator_name: 'Susil',
    sessions_creator_avatar: 'https://example.com/art.jpg',
    sessions_creator_telegram: 'https://t.me/sonora',
    sessions_creator_instagram: 'https://instagram.com/sonora/',
    sessions_confirmation_message: 'Our little secret',
  },
  shuffleAfter: 2,
  tracks: [
    {videoId:'CTQvEx3ajJA', title:'First', artist:'Artist', note:'First note', message:'Between us ♡'},
    {videoId:'https://youtu.be/_Z6wxp-WPjw', title:'Second', artist:'Other'},
  ],
};

test('portable backup preserves all editable data and normalizes track ids', () => {
  const backup = createBackup({...content, revision:'source', expectedRevision:'source', updatedAt:'old', secret:'s', adminSecret:'a', redisToken:'r'});
  assert.deepEqual(Object.keys(backup), ['format','version','mixtape']);
  assert.deepEqual(backup.mixtape,sanitizeMixtape(content));
  assert.equal(backup.mixtape.tracks[0].message,'Between us ♡');
  assert.deepEqual(parseBackup(JSON.stringify(backup)), backup.mixtape);
  assert.deepEqual(parseBackup('\uFEFF'+JSON.stringify(backup)), backup.mixtape);
  assert.deepEqual(parseBackup(JSON.stringify({...content,revision:'old',updatedAt:'old'})), backup.mixtape);
  for (const key of ['revision','expectedRevision','updatedAt','secret','adminSecret','redisToken']) {
    assert.equal(backup.mixtape[key],undefined);
  }
});

test('rejects invalid or incompatible backups before changing editor data', () => {
  assert.throws(()=>parseBackup('{bad json'), /not a valid JSON/);
  assert.throws(()=>parseBackup(JSON.stringify({format:'different',version:1,mixtape:content})), /Unsupported/);
  assert.throws(()=>parseBackup(JSON.stringify({...createBackup(content),version:2})), /Unsupported/);
  assert.throws(()=>parseBackup(' '.repeat(MAX_BACKUP_BYTES+1)), /too large/);
  for (const change of [
    {tracks:[]},
    {tracks:[content.tracks[0],content.tracks[0]]},
    {tracks:[{videoId:'invalid'}]},
    {tracks:[{...content.tracks[0],note:'x'.repeat(501)}]},
    {tracks:[{...content.tracks[0],message:'x'.repeat(501)}]},
    {tracks:[{...content.tracks[0],message:42}]},
    {labels:['invalid']},
    {labels:{sessions_creator_avatar:'javascript:alert(1)'}},
    {labels:{unknown:'text'}},
    {shuffleAfter:13},
    {intro:123},
  ]) assert.throws(()=>parseBackup(JSON.stringify({...content,...change})));
});
