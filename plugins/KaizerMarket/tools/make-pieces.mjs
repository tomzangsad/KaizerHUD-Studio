// Draws the pictures of the market's two charts and writes the pieces GUI Studio reads.
// The codes are those of Candles.java and Curve.java.
//   node tools/make-pieces.mjs
import fs from 'node:fs';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const UP = ['#3fae5a', '#7ddc93', '#1d4f2a'], DOWN = ['#d84a4a', '#f08a8a', '#602222'];   // body, lit edge, dark ground

const crcTable = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = (b) => { let c = 0xFFFFFFFF; for (const x of b) c = crcTable[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xFFFFFFFF) >>> 0; };
const chunk = (type, data) => { const b = Buffer.concat([Buffer.from(type), data]), len = Buffer.alloc(4), sum = Buffer.alloc(4); len.writeUInt32BE(data.length); sum.writeUInt32BE(crc(b)); return Buffer.concat([len, b, sum]); };
/** A picture w x h; draw(rect) fills whole pixels */
function picture(w, h, draw) {
    const px = Buffer.alloc(w * h * 4);
    draw((x, y, ww, hh, col) => { const c = [1, 3, 5].map(i => parseInt(col.slice(i, i + 2), 16)); for (let yy = y; yy < y + hh; yy++) for (let xx = x; xx < x + ww; xx++) px.set([...c, 255], (yy * w + xx) * 4); });
    const head = Buffer.alloc(13), raw = Buffer.alloc((w * 4 + 1) * h);
    head.writeUInt32BE(w, 0); head.writeUInt32BE(h, 4); head[8] = 8; head[9] = 6;
    for (let y = 0; y < h; y++) px.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
    return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]).toString('base64');
}
const dir = fileURLToPath(new URL('../src/main/resources/kzpieces/', import.meta.url));
fs.mkdirSync(dir, { recursive: true });
const write = (file, piece) => { fs.writeFileSync(dir + file, JSON.stringify({ kzpiece: 1, ...piece }, null, 1) + '\n'); console.log(file, piece.columns + 'x' + piece.rows, Object.keys(piece.pictures).length, 'pictures,', Math.round(fs.statSync(dir + file).size / 1024), 'KB'); };

/** example prices for the canvas */
let seed = 11, v = 100;
const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647), walk = (n) => Array.from({ length: n }, (_, i) => (v = Math.max(20, v + (rnd() - 0.48) * 6 + Math.sin(i / 40) * 0.6)));

/* ───────────── candles ───────────── */
{
    const COLUMNS = 40, ROWS = 12, STEPS = 4, W = 12, STEP_H = 4;
    const SHAPES = [];
    for (let i = 0; i < 3 ** STEPS; i++) {
        let s = '';
        for (let k = i, n = 0; n < STEPS; n++, k = Math.floor(k / 3)) s += '.|#'[k % 3];
        if (/^\.*\|*#*\|*\.*$/.test(s)) SHAPES.push(s);
    }
    const code = (side, n) => String.fromCharCode(side.charCodeAt(0) + Math.floor(n / 36)) + (n % 36).toString(36), pictures = {};
    for (const [side, [body, lit]] of [['u', UP], ['d', DOWN]]) SHAPES.forEach((shape, n) => {
        if (n === 0 && side === 'd') return;   // an empty cell is "u0"
        pictures[code(side, n)] = picture(W, STEPS * STEP_H, rect => [...shape].forEach((s, i) => {
            if (s === '|') rect(W / 2 - 1, i * STEP_H, 2, STEP_H, body);
            if (s === '#') { rect(1, i * STEP_H, W - 2, STEP_H, body); rect(1, i * STEP_H, 1, STEP_H, lit); }
        }));
    });
    const prices = walk(COLUMNS * 8 + 1), list = Array.from({ length: COLUMNS }, (_, c) => { const p = prices.slice(c * 8, c * 8 + 9); return { o: p[0], c: p[8], h: Math.max(...p), l: Math.min(...p) }; });
    const hi = Math.max(...list.map(k => k.h)), lo = Math.min(...list.map(k => k.l)), at = (p) => Math.round((hi - p) / (hi - lo) * (ROWS * STEPS - 1));
    const lines = list.map(k => { const l = Array(ROWS * STEPS).fill('.'); l.fill('|', at(k.h), at(k.l) + 1); l.fill('#', at(Math.max(k.o, k.c)), at(Math.min(k.o, k.c)) + 1); return l.join(''); });
    let sample = '';
    for (let r = 0; r < ROWS; r++) lines.forEach((l, c) => { const n = SHAPES.indexOf(l.slice(r * STEPS, r * STEPS + STEPS)); sample += n ? code(list[c].c < list[c].o ? 'd' : 'u', n) : 'u0'; });
    write('candles.json', { id: 'market_candles', name: 'Candle chart', columns: COLUMNS, rows: ROWS, size: [280, 90], source: '{market_candles}', empty: 'u0', sample, pictures });
}

/* ───────────── fine line ───────────── */
{
    const COLUMNS = 92, LEVELS = 90, W = 4, pictures = {};
    const code = (rose, n) => String.fromCharCode((rose ? 97 : 107) + Math.floor(n / 36)) + (n % 36).toString(36);
    for (const [rose, [body, , ground]] of [[true, UP], [false, DOWN]]) for (let n = 0; n <= LEVELS; n++) pictures[code(rose, n)] = picture(W, LEVELS, rect => { if (n) { rect(0, LEVELS - n, W, n, ground); rect(0, LEVELS - n, W, Math.min(n, 2), body); } });
    const p = walk(COLUMNS), lo = Math.min(...p), hi = Math.max(...p);
    let rose = p[1] > p[0];
    const sample = p.map((x, i) => { if (i && x !== p[i - 1]) rose = x > p[i - 1]; return code(rose, Math.round((0.06 + 0.88 * (x - lo) / (hi - lo)) * LEVELS)); }).join('');
    write('curve.json', { id: 'market_curve', name: 'Fine line chart', columns: COLUMNS, rows: 1, size: [276, 90], source: '{market_curve}', empty: 'a0', sample, pictures });
}
