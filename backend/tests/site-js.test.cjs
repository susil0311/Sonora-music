const {test}=require('node:test');
const assert=require('node:assert/strict');
const {inviteMatrix}=require('../assets/site/invite-qr.js');
test('QR supports longer canonical URLs while preserving a valid square matrix',()=>{
  for (const [bytes,size] of [[78,33],[79,37],[106,37],[107,41],[134,41]]) {
    const matrix=inviteMatrix('a'.repeat(bytes));
    assert.equal(matrix.length,size);
    assert.ok(matrix.every(row=>row.length===size&&row.every(cell=>typeof cell==='boolean')));
    assert.equal(matrix[size-8][8],true);
  }
  assert.throws(()=>inviteMatrix('a'.repeat(135)),RangeError);
  assert.notDeepEqual(inviteMatrix('https://example.com/invite/ABC123'),inviteMatrix('https://example.com/invite/ABC124'));
});
