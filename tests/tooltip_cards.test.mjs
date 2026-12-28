// Finished tooltip cards of a resource pack become tooltips of the app: the same picture, live lines as blocks.
//   node tests/tooltip_cards.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

for (const f of ['tooltip_model.js', 'tooltip_ops.js', 'tooltip_cards.js']) {
  const p = fileURLToPath(new URL(`../ui/js/${f}`, import.meta.url));
  vm.runInThisContext(fs.readFileSync(p, 'utf8'), { filename: p });
}
const { KzTooltipCards: Cards, KzTooltipModel: Model, KzTooltipOps: Ops } = globalThis;

const paint = (width, height, at) => {
  const data = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y++) for (let x = 0; x < width; x++) data.set(at(x, y), (y * width + x) * 4);
  return { width, height, data };
};
const file = (name, v) => ({ name, text: async () => (typeof v === 'string' ? v : JSON.stringify(v)), picture: async () => { if (!v.data) throw new Error('not a picture'); return v; } });
const px = (c, x, y) => [...c.data.slice((y * c.width * c.scale + x) * 4, (y * c.width * c.scale + x) * 4 + 4)];
const letters = Array.from({ length: 6 }, (_, r) => Array.from({ length: 16 }, (_, c) => String.fromCharCode(32 + r * 16 + c)).join(''));
const G = '\uE000', G2 = '\uE001', BACK = '\uF000', END = '\uF001', IN = '\uE100', OUT = '\uE101', COL = '\uE102', UNCOL = '\uE103';

const top = paint(200, 256, (x, y) => [x, y, 1, x < 4 && y < 4 ? 254 : 255]), bottom = paint(200, 40, (x, y) => [x, y, 2, 255]);
const A = 'plug/output/studio.zip/assets/';
const pack = [
  file(`${A}rpai/font/tooltip/p1/dragon_axe.json`, { providers: [
    { type: 'bitmap', file: 'rpai:font/tooltip/p1/dragon_axe_0.png', ascent: 19, height: 256, chars: [G] },
    { type: 'bitmap', file: 'rpai:font/tooltip/p1/dragon_axe_1.png', ascent: -237, height: 40, chars: [G2] },
    { type: 'space', advances: { [BACK]: -201, [END]: -1, [IN]: 7, [OUT]: -7, [COL]: 75, [UNCOL]: -75 } }] }),
  file(`${A}rpai/textures/font/tooltip/p1/dragon_axe_0.png`, top),
  file(`${A}rpai/textures/font/tooltip/p1/dragon_axe_1.png`, bottom),
  // the letters of live values, and the font that walks back over them
  file(`${A}rpai/font/tooltip_live/w2_d1.json`, { providers: [{ type: 'bitmap', file: 'rpai:font/tooltip_live/ascii.png', ascent: 6, height: 40, chars: letters }] }),
  file(`${A}rpai/textures/font/tooltip_live/ascii.png`, paint(128, 128, () => [255, 255, 255, 255])),
  file(`${A}rpai/font/tooltip_live/back2.json`, { providers: [{ type: 'space', advances: { 0: -11, 1: -11 } }] }),
  // not cards
  file(`${A}rpai/font/dialog_1.json`, { providers: [{ type: 'bitmap', file: 'rpai:font/dialog/bg.png', ascent: 9, height: 200, chars: [G] }] }),
  file(`${A}rpai/textures/font/dialog/bg.png`, paint(300, 200, () => [9, 9, 9, 255])),
  file(`${A}x/font/tooltip_rows.json`, { providers: [{ type: 'bitmap', file: 'x:row.png', ascent: 9, height: 12, chars: [G] }] }),
  file(`${A}x/textures/row.png`, paint(160, 12, () => [9, 9, 9, 255])),
  file(`${A}x/font/tooltip/lost.json`, { providers: [{ type: 'bitmap', file: 'x:gone.png', ascent: 9, height: 100, chars: [G] }] }),
  // an unpacked copy with another picture
  file('plug/output/studio - Copy/assets/rpai/font/tooltip/p1/dragon_axe.json', { providers: [{ type: 'bitmap', file: 'rpai:font/tooltip/p1/dragon_axe_0.png', ascent: 19, height: 256, chars: [G] }] }),
  file('plug/output/studio - Copy/assets/rpai/textures/font/tooltip/p1/dragon_axe_0.png', paint(200, 256, () => [0, 0, 0, 255])),
  file('plug/broken.json', '{ nope'),
  file('plug/studio-content.json', { dialogs: [], tooltips: [{
    id: 'dragon_axe', name: "Dragon's Axe", font: 'rpai:tooltip/p1/dragon_axe', text: G + BACK + G2 + END, emptyLines: 29, glint: true,
    live: [
      { line: 4, parts: [
        { text: IN, font: 'rpai:tooltip/p1/dragon_axe' },
        { text: '{damage}', font: 'rpai:tooltip_live/w2_d1', color: '#fff0df', room: 186, scale: 2 }, { text: '{damage}', font: 'rpai:tooltip_live/back2', room: 186, scale: 2 },
        { text: OUT + COL, font: 'rpai:tooltip/p1/dragon_axe' },
        { text: 'Lv ', font: 'rpai:tooltip_live/w1_d0', color: '#aaaaaa', room: 400 }, { text: '{level}', font: 'rpai:tooltip_live/w1_d0', color: '#ffc16b' }, { text: 'Lv {level}', font: 'rpai:tooltip_live/back1' },
        { text: UNCOL, font: 'rpai:tooltip/p1/dragon_axe' }] }],
    values: { damage: '%player_ping%', unused: '1' } }] }),
];

const { cards, notes } = await Cards.read(pack);
assert.deepEqual(cards.map((c) => c.id), ['dragon_axe'], 'letters, dialogs, rows and copies are not cards');
assert.deepEqual(notes, ['lost: a picture of this card is missing or damaged']);
const [card] = cards;
assert.deepEqual([card.name, card.width, card.height, card.scale, card.glint], ["Dragon's Axe", 200, 296, 1, true]);
assert.deepEqual(px(card, 0, 0), [0, 0, 1, 254], 'animated pixels keep their mark');
assert.deepEqual([px(card, 199, 255), px(card, 0, 256), px(card, 199, 295)], [[199, 255, 1, 255], [0, 0, 2, 255], [199, 39, 2, 255]], 'the parts are below each other');
assert.deepEqual(card.blocks.map((b) => [b.text, b.fx, b.fy, b.fw, b.scale, b.color]), [
  ['{damage}', 7, 53, 186, 2, '#fff0df'],
  ['Lv &#ffc16b{level}', 75, 52, 125, 1, '#aaaaaa'],
]);
assert.deepEqual(card.placeholders, { damage: { source: '%player_ping%', preview: '' }, level: { source: '', preview: '' } });

// as a tooltip: the size of the picture, also when a project file goes through save and open
const PNG = 'data:image/png;base64,AA==';
let d = Cards.toTooltip(card, PNG);
[d] = Model.readTooltips(JSON.parse(JSON.stringify({ name: d.id, data: d })), 'x');
assert.deepEqual([Model.layoutCard(d).W, Model.layoutCard(d).H], [200, 296]);
assert.deepEqual(Ops.describe(d).blocks.map((b) => b.at.y), [53, 52]);
assert.equal(Ops.review(d).errors, 0);
assert.throws(() => Ops.setStyle(d, { width: 250 }), /finished picture/);
assert.throws(() => Ops.setStyle(d, { min_height: 100 }), /finished picture/);
Ops.setStyle(d, { accent: '#ff0000' });
Ops.setStyle(d, { panelPreset: 'gold_ornate' });
assert.equal(Model.cardPicture(d.box), null, 'a frame replaces the picture');

// only the pack: parts by their ascent, side by side when they have the same one
const loose = (name, providers, pics) => [file(`assets/a/font/${name}.json`, { providers }), ...Object.entries(pics).map(([n, p]) => file(`assets/a/textures/${n}.png`, p))];
const two = await Cards.read(loose('my_tooltip', [
  { type: 'bitmap', file: 'a:l.png', ascent: 10, height: 100, chars: [G] }, { type: 'bitmap', file: 'a:r.png', ascent: 10, height: 100, chars: [G2] }, { type: 'bitmap', file: 'a:b.png', ascent: -90, height: 50, chars: ['\uE002'] },
], { l: paint(256, 100, () => [1, 0, 0, 255]), r: paint(44, 100, () => [2, 0, 0, 255]), b: paint(300, 50, () => [3, 0, 0, 255]) }));
assert.deepEqual([two.cards[0].name, two.cards[0].width, two.cards[0].height], ['My Tooltip', 300, 150]);
assert.deepEqual([px(two.cards[0], 255, 0)[0], px(two.cards[0], 256, 99)[0], px(two.cards[0], 0, 100)[0]], [1, 2, 3]);

// a picture with twice the pixels stays sharp, and what this app exported comes back with its live lines
const hd = await Cards.read([...loose('tooltip/hd', [{ type: 'bitmap', file: 'a:hd.png', ascent: 19, height: 100, chars: [G] }], { hd: paint(400, 200, (x) => [x % 2 ? 9 : 5, 0, 0, 255]) }),
  file('plugins/KaizerCore/kaizer_tooltips.json', { cards: [{ id: 'hd', font: 'a:tooltip/hd', overlays: [{ template: 'HP {hp}', defaults: { hp: '%player_health%' }, x: 190, y: 20, width: 60, scale: 1, color: '#FFFFFF', bold: true, align: 'right' }] }] })]);
assert.deepEqual([hd.cards[0].width, hd.cards[0].height, hd.cards[0].scale], [200, 100, 2]);
assert.deepEqual([px(hd.cards[0], 0, 0)[0], px(hd.cards[0], 1, 0)[0]], [5, 9]);
assert.deepEqual(hd.cards[0].blocks.map((b) => [b.text, b.align, b.fx, b.fy, b.fw, b.bold]), [['HP {hp}', 'right', 130, 20, 60, true]]);
assert.equal(hd.cards[0].placeholders.hp.source, '%player_health%');

assert.deepEqual((await Cards.read([])).cards, []);
console.log('tooltip_cards.test: all passed');
