// Imported dialogs (data pack + resource pack) become Real mouse pages that export like any other page.
//   node tests/dialog_import.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';
import { loadStudio } from '../mcp-server/studio_export.mjs';

const { GS } = loadStudio();
const file = fileURLToPath(new URL('../ui/js/guistudio/gs_dialog_import.js', import.meta.url));
vm.runInNewContext(fs.readFileSync(file, 'utf8'), { window: { GS } }, { filename: file });

// values made inside the VM have other prototypes: compare them as plain data
const plain = (v) => JSON.parse(JSON.stringify(v));
const PNG = (n) => 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42m' + n;
const pic = (n, w, h) => ({ data: PNG(n), w, h });

// the shape gui_import_dialogs returns (src-tauri/src/j2b/dialog.rs)
const page = (id, height) => ({
  id, source: 'studio:' + id, title: 'Settings', closeLabel: 'Done', width: 400, height, background: pic('bg', 400, height),
  texts: [{ x: 10, y: 9, w: 40, h: 9, text: 'Hello', color: '#ffd56a', shadow: true }],
  controls: [
    { name: 'music', values: ['off', 'on'], x: 320, y: 18, w: 51, h: 16, images: { off: pic('m0', 51, 16), on: pic('m1', 51, 16) }, zones: [{ x: 20, y: 0, w: 31, h: 18, op: 'toggle', val: '' }], tooltip: '&#ffd56aMusic' },
    { name: 'volume', values: ['0', '10', '20'], x: 280, y: 45, w: 100, h: 16, images: { 0: pic('v0', 100, 16), 10: pic('v1', 100, 16), 20: pic('v2', 100, 16) }, zones: [{ x: 0, y: 0, w: 16, h: 18, op: 'prev', val: '' }, { x: 20, y: 0, w: 20, h: 18, op: 'set', val: '10' }, { x: 84, y: 0, w: 16, h: 18, op: 'next', val: '' }], tooltip: '' },
    { name: 'timeout', values: ['15_min', '1_hour'], x: 300, y: 72, w: 70, h: 16, images: { '15_min': pic('t0', 70, 16), '1_hour': pic('t1', 70, 16) }, zones: [], tooltip: '' }
  ],
  areas: [{ x: 300, y: 72, w: 70, h: 18, actions: ['open:settings_list'], tooltip: 'Choose' }],
  buttons: [{ x: 10, y: 200, w: 100, h: 20, label: 'Go', tooltip: '', actions: ['player:spawn'], image: PNG('btn') }]
});
const res = { pages: [page('settings', 729), page('settings_list', 250)], live: 0, warnings: [] };

const p = GS.DialogImport.toProject(res);
assert.equal(p.menus.length, 2);
assert.deepEqual(plain(GS.Model.validate(p).filter(x => x.level === 'error')), []);
const [m, list] = p.menus;
assert.equal(m.javaMode, 'mouse');
assert.deepEqual([m.width, m.height, list.height], [400, 729, 252], 'heights are whole click rows');
assert.equal(m.mouseClose, 'Done');

const ctl = (n) => m.elements.find(e => e.type === 'control' && e.varName === n);
assert.equal(ctl('music').controlKind, 'sprites');
assert.deepEqual([...GS.Controls.valuesOf(ctl('volume'))], ['0', '10', '20']);
assert.deepEqual(plain(GS.Controls.zonesOf(ctl('volume')).map(z => [z.x, z.y, z.w, z.op, z.val])), [[280, 45, 16, 'prev', ''], [300, 45, 20, 'set', '10'], [364, 45, 16, 'next', '']]);
assert.deepEqual(plain(GS.Controls.zonesOf(ctl('timeout')).map(z => [z.w, z.h, z.op])), [[1, 1, 'none']], 'a control that only shows its value covers nothing');

// pictures belong to the project and survive a clean-up
const used = Object.keys(p.images).length;
GS.Model.pruneImages(p);
assert.equal(Object.keys(p.images).length, used);
assert.equal(used, 2 + 7 * 1 + 1 - 1, 'same picture on both pages is stored once');

const out = GS.Export.pluginFiles(p);
const yml = out.menus[0].yml;
for (const need of ['java-mode: mouse', 'control-kind: "sprites"', 'var-name: "volume"', 'remember: true', 'op: "prev"', 'op: "set", val: "10"', '- "open:settings_list"', '- "player:spawn"', 'bedrock-scroll: 36', 'tooltip: "Choose"']) {
  assert.ok(yml.includes(need), `menu YAML has ${need}`);
}
assert.ok(!out.menus[1].yml.includes('bedrock-scroll'), 'a page that fits does not scroll');

// another picture for one value needs a new Java pack: the signature must change
const before = out.signature;
p.images[ctl('music').stateImages.on].data = PNG('zz');
assert.notEqual(GS.Export.pluginFiles(p).signature, before);
assert.equal(GS.DialogImport.toProject({ pages: [] }), null);

// long ids are shortened by the Studio: they stay different and links still reach their page
const long = 'server_settings_dialog_main_';
const lp = GS.DialogImport.toProject({ pages: ['', 'teleport_requests_a', 'teleport_requests_b'].map((s, i) => Object.assign(page(i ? long + s : 'server_settings_dialog', 252), { areas: [{ x: 0, y: 0, w: 9, h: 9, actions: ['open:' + long + 'teleport_requests_b'], tooltip: '' }] })) });
assert.equal(new Set(lp.menus.map(x => x.id)).size, 3);
assert.ok(lp.menus.every(x => `textures/${lp.namespace}_gui/ctrl_${x.id}_c123456789_s10.png`.length < 80), 'Bedrock paths under 80 characters');
assert.ok(lp.menus[0].elements.some(e => (e.actions || []).includes('open:' + lp.menus[2].id)));
assert.deepEqual(plain(GS.Model.validate(lp).filter(x => /does not exist/.test(x.msg))), []);

console.log('dialog_import OK');
