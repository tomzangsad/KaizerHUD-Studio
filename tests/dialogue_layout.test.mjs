// Dialogues arranged freely: places, sizes and text (ui/js/dlg_layout.js), and what the app and KaizerCore have to agree on.
//   node tests/dialogue_layout.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const read = (p) => fs.readFileSync(new URL('../' + p, import.meta.url), 'utf8');
const ctx = vm.createContext({ console, Intl });
ctx.window = ctx;
for (const f of ['ui/js/tooltip_model.js', 'ui/js/dlg_layout.js']) vm.runInContext(read(f), ctx, { filename: f });
const L = ctx.KzDlgLayout;
const plain = (v) => JSON.parse(JSON.stringify(v));
const glyphs = (s) => [...s].map(ch => ({ ch, rgb: null, deco: 0 }));
const project = (layout) => ({ settings: {}, customTextures: {}, colors: {}, speaker: 'NPC', pages: [{ lines: ['Hi'], answers: [] }], layout });

// every ready-made layout is complete, stays on the screen and above the hearts, and reaches no height Java cannot draw
for (const d of L.PRESETS) {
  const m = d.make(), l = L.normalize({ ...m.layout, extras: [] });
  assert.deepEqual(plain(L.normalize(l)), plain(l), d.id + ': normalizing twice changes nothing');
  const p = L.places(project(l));
  assert.equal(p.choices.slots.length, l.choices.max);
  const boxes = [l.box, l.avatar, l.plate, l.choices.panel].filter(r => r.on);
  for (const s of p.choices.slots) boxes.push({ x: s.x, y: s.y, w: l.choices.w, h: l.choices.h });
  for (const r of boxes) {
    assert.ok(r.x >= -213 && r.x + r.w <= 213, `${d.id}: ${JSON.stringify(r)} leaves a 427 px wide screen`);
    assert.ok(r.y >= -240 && r.y + r.h <= -49, `${d.id}: ${JSON.stringify(r)} covers the hearts or leaves the screen`);
  }
  for (const r of p.choices.slots) assert.ok(r.text.w > 40);
}

// a layout from a file or a tool: nonsense becomes something that works
const odd = L.normalize({ box: { x: 'a', w: 99999 }, text: { rows: 0, align: 'middle' }, choices: { max: 50, dir: 'x' }, extras: [{ img: 'http://example.com/a.png' }], avatar: { skin: 'x' } });
assert.deepEqual([odd.box.x, odd.box.w, odd.text.rows, odd.text.align, odd.choices.max, odd.choices.dir, odd.extras.length, odd.avatar.skin], [0, 512, 1, 'left', L.MAX_CHOICES, 'v', 0, '']);

// the backdrop goes with the "Background fog" setting
assert.deepEqual(plain(L.places(project({})).shade), { pic: 'shade', h: 170 });
assert.equal(L.places({ ...project({}), settings: { backgroundFog: false } }).shade, null);

// hidden name and portrait take their backgrounds along
const quiet = project({ ...L.CLASSIC });
quiet.settings = { showName: false, showPortrait: false };
assert.deepEqual(plain(L.places(quiet)).back.map(b => b.pic), ['box']);
assert.equal(L.places(quiet).name, null);

// choices side by side
const across = L.places(project({ choices: { dir: 'h', step: 50, x: -70, y: -60, max: 3 } })).choices.slots;
assert.deepEqual(plain(across.map(s => [s.x, s.y])), [[-70, -60], [-20, -60], [30, -60]]);

// more choices than places: the selected one stays in view (KaizerCore: DialogueLayout.firstChoice)
assert.deepEqual([0, 2, 3, 5].map(sel => L.firstChoice(6, sel, 3)), [0, 0, 1, 3]);
assert.equal(L.firstChoice(2, 1, 3), 0);

// the skin of the preview is no skin of the NPC
assert.equal(L.onlyPreview(L.normalize({ avatar: { d3: true } })), true);
assert.equal(L.onlyPreview(L.normalize({ avatar: { d3: true, skin: 'data:image/png;base64,AA' } })), false);
assert.equal(L.onlyPreview(L.normalize({})), false);

// pictures: corners keep their size, the middle stretches, the crown of a frame is not stretched
assert.deepEqual(plain(L.spread(6, 10, 2, 0)), [0, 1, 2, 2, 2, 3, 3, 3, 4, 5]);
assert.deepEqual(plain(L.spread(4, 4, 1, 0)), [0, 1, 2, 3]);
assert.deepEqual(plain(L.spread(4, 2, 0, 0)), [1, 3]);
const kept = plain(L.spread(224, 300, 8, 17));
assert.deepEqual(kept.slice(141, 158), Array.from({ length: 17 }, (_, i) => 103 + i));

// sharpness: at most 256 px for a glyph that reaches down to the ActionBar's line
assert.deepEqual([[-128, 78], [-192, 86], [-300, 40]].map(([y, h]) => L.detail(y, h)), [4, 2, 1]);

// text is wrapped like in game: at spaces, between Thai words, long words between letters
const text = (lines) => plain(lines).map(l => l.map(g => g.ch).join(''));
assert.deepEqual(text(L.wrap([glyphs('one two three')], 40)), ['one two', 'three']);
assert.equal(L.width(glyphs('one two')), 37);
assert.equal(L.width(glyphs('(a)')), 13);
const thai = '\u0E27\u0E31\u0E19\u0E19\u0E35\u0E49\u0E2D\u0E32\u0E01\u0E32\u0E28\u0E14\u0E35\u0E21\u0E32\u0E01';
const parts = text(L.wrap([glyphs(thai)], 40));
assert.ok(parts.length > 1 && parts.join('') === thai);
assert.ok(parts.every(p => !/^[\u0E31\u0E34-\u0E3A\u0E47-\u0E4E]/.test(p)), 'no line starts with a mark');
assert.equal(text([L.trim(glyphs('a very long choice'), 40)])[0].slice(-2), '..');

// the ActionBar fields are cut out by position: the plugin and the pack need the same lengths
const java = read('plugins/KaizerCore/src/kz/kaizercore/DialogueLayout.java'), rust = read('src-tauri/src/dialogue_layout.rs');
for (const n of ['NAME_BYTES', 'TOKEN_BYTES', 'CHOICE_BYTES']) {
  const a = java.match(new RegExp(`${n} = (\\d+)`)), b = rust.match(new RegExp(`${n}: usize = (\\d+)`));
  assert.ok(a && b && a[1] === b[1], n);
}
// the filler of short fields, and the start Geyser leaves as it is
const fill = java.match(/FILL = '(.)'/)[1];
assert.ok(rust.includes(` - '${fill}')`) && java.includes('"\u00A7rkzdlg|'));
assert.equal(+rust.match(/MAX_CHOICES: usize = (\d+)/)[1], L.MAX_CHOICES);

console.log('dialogue layout: ok');
