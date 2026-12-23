// Byte mode, level L, mask 0. Version 4 through 6; never lose the canonical server URL.
// Keep invites on-device and never send the room URL to a QR rendering service.
function inviteMatrix(text) {
  const bytes = new TextEncoder().encode(text);
  const spec = bytes.length <= 78 ? {size:33,data:80,blocks:1,parity:20}
    : bytes.length <= 106 ? {size:37,data:108,blocks:1,parity:26}
    : bytes.length <= 134 ? {size:41,data:136,blocks:2,parity:18}
    : null;
  if (!spec) throw new RangeError('Invite too long');
  const {size,data,blocks,parity:parityCount} = spec;
  const words = [64 | bytes.length >> 4, (bytes.length & 15) << 4];
  for (const byte of bytes) {
    words[words.length - 1] |= byte >> 4;
    words.push((byte & 15) << 4);
  }
  for (let i = 0; words.length < data; i++) words.push(i % 2 ? 17 : 236);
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
  for (let n = 0; n < parityCount; n++) {
    const next = [...poly,0];
    poly.forEach((v,i) => next[i+1] ^= multiply(v,root));
    poly = next;
    root = multiply(root,2);
  }
  const dataBlocks = [];
  const parityBlocks = [];
  for (let block = 0; block < blocks; block++) {
    const slice = words.slice(block * data / blocks, (block + 1) * data / blocks);
    const parity = Array(parityCount).fill(0);
    for (const byte of slice) {
      const lead = byte ^ parity.shift();
      parity.push(0);
      for (let i = 0; i < parityCount; i++) parity[i] ^= multiply(lead,poly[i+1]);
    }
    dataBlocks.push(slice);
    parityBlocks.push(parity);
  }
  words.length = 0;
  for (let i=0;i<data/blocks;i++) for (const block of dataBlocks) words.push(block[i]);
  for (let i=0;i<parityCount;i++) for (const block of parityBlocks) words.push(block[i]);
  const grid = Array.from({length:size},() => Array(size).fill(null));
  for (const [x,y] of [[3,3],[size-4,3],[3,size-4],[size-7,size-7]]) {
    const radius = x === size-7 && y === size-7 ? 2 : 4;
    for (let i=-radius;i<=radius;i++) for (let j=-radius;j<=radius;j++) {
      const d = Math.max(Math.abs(i),Math.abs(j));
      if (grid[y+i]?.[x+j] === null) grid[y+i][x+j] = radius === 2 ? d !== 1 : d !== 2 && d !== 4;
    }
  }
  for (let i=8;i<size-8;i++) grid[6][i] = grid[i][6] = i % 2 === 0;
  for (let i=0;i<15;i++) {
    const bit = Boolean(0x77c4 & (1 << i));
    grid[i < 6 ? i : i < 8 ? i+1 : size-15+i][8] = bit;
    grid[8][i < 8 ? size-1-i : i === 8 ? 7 : 14-i] = bit;
  }
  grid[size-8][8] = true;
  let index = 0, up = true;
  for (let col=size-1;col>0;col-=2) {
    if (col === 6) col--;
    for (let row=0;row<size;row++) {
      const y = up ? size-1-row : row;
      for (const x of [col,col-1]) if (grid[y][x] === null) {
        if (index < words.length * 8) {
          const bit = (words[index >> 3] >> (7-index%8)) & 1;
          grid[y][x] = Boolean(bit ^ ((x+y)%2 === 0));
        } else {
          grid[y][x] = false;
        }
        index++;
      }
    }
    up = !up;
  }
  return grid;
}

if (typeof document !== 'undefined') {
  const panel = document.querySelector('#invite-qr');
  const code = document.querySelector('#inviteCode');
  if (panel && code) {
    const url = code.dataset.inviteUrl || location.origin + '/invite/' + encodeURIComponent(code.textContent.trim());
    const canvas = panel.querySelector('canvas');
    try {
      const matrix = inviteMatrix(url);
      const scale = 6;
      canvas.width = canvas.height = (matrix.length + 8) * scale;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#fff'; ctx.fillRect(0,0,canvas.width,canvas.height);
      ctx.fillStyle = '#130e11';
      matrix.forEach((row,y) => row.forEach((dark,x) => {
        if (dark) ctx.fillRect((x+4)*scale,(y+4)*scale,scale,scale);
      }));
    } catch {
      canvas.hidden = true;
      panel.querySelector('.qr-error').hidden = false;
    }
    panel.hidden = false;
  }
}
if (typeof module !== 'undefined') module.exports = {inviteMatrix};
