// Fixed version 4-L, byte mode, mask 0. One 80-byte block with 20 parity bytes.
// Keep invites on-device and never send the room URL to a QR rendering service.
function inviteMatrix(text) {
  const bytes = new TextEncoder().encode(text);
  if (bytes.length > 78) throw new RangeError('Invite too long');
  const words = [64 | bytes.length >> 4, (bytes.length & 15) << 4];
  for (const byte of bytes) {
    words[words.length - 1] |= byte >> 4;
    words.push((byte & 15) << 4);
  }
  for (let i = 0; words.length < 80; i++) words.push(i % 2 ? 17 : 236);
  const multiply = (a,b) => {
    let result = 0;
    while (b) {
      if (b & 1) result ^= a;
      b >>= 1;
      a = (a << 1) ^ ((a & 128) ? 0x11d : 0);
    }
    return result;
  };
  let poly = [1], root = 1;
  for (let n = 0; n < 20; n++) {
    const next = [...poly,0];
    poly.forEach((v,i) => next[i+1] ^= multiply(v,root));
    poly = next;
    root = multiply(root,2);
  }
  const parity = Array(20).fill(0);
  for (const byte of words) {
    const lead = byte ^ parity.shift();
    parity.push(0);
    for (let i = 0; i < 20; i++) parity[i] ^= multiply(lead,poly[i+1]);
  }
  words.push(...parity);
  const grid = Array.from({length:33},() => Array(33).fill(null));
  for (const [x,y] of [[3,3],[29,3],[3,29],[26,26]]) {
    const radius = x === 26 ? 2 : 4;
    for (let i=-radius;i<=radius;i++) for (let j=-radius;j<=radius;j++) {
      const d = Math.max(Math.abs(i),Math.abs(j));
      if (grid[y+i]?.[x+j] === null) grid[y+i][x+j] = radius === 2 ? d !== 1 : d !== 2 && d !== 4;
    }
  }
  for (let i=8;i<25;i++) grid[6][i] = grid[i][6] = i % 2 === 0;
  for (let i=0;i<15;i++) {
    const bit = Boolean(0x77c4 & (1 << i));
    grid[i < 6 ? i : i < 8 ? i+1 : 18+i][8] = bit;
    grid[8][i < 8 ? 32-i : i === 8 ? 7 : 14-i] = bit;
  }
  grid[25][8] = true;
  let index = 0, up = true;
  for (let col=32;col>0;col-=2) {
    if (col === 6) col--;
    for (let row=0;row<33;row++) {
      const y = up ? 32-row : row;
      for (const x of [col,col-1]) if (grid[y][x] === null) {
        const bit = (words[index >> 3] >> (7-index%8)) & 1;
        grid[y][x] = Boolean(bit ^ ((x+y)%2 === 0));
        index++;
      }
    }
    up = !up;
  }
  return grid;
}

if (typeof document !== 'undefined') {
  const panel = document.querySelector('#invite-qr');
  const code = document.querySelector('#inviteCode').textContent.trim();
  const url = location.origin + '/invite/' + encodeURIComponent(code);
  const matrix = inviteMatrix(url.length <= 78 ? url : 'sonora://party/' + code);
  const ctx = panel.querySelector('canvas').getContext('2d');
  ctx.fillStyle = '#fff';
  ctx.fillRect(0,0,246,246);
  ctx.fillStyle = '#130e11';
  matrix.forEach((row,y) => row.forEach((dark,x) => {
    if (dark) ctx.fillRect((x+4)*6,(y+4)*6,6,6);
  }));
  panel.hidden = false;
}
