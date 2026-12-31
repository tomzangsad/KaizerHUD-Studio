// Regression tests for the GUI element-type drift between
// ui/js/guistudio/gs_model.js and mcp-server/studio_bridge.mjs.
// Bug fixed: 'control' and 'map' were missing from the bridge TYPES list, so
// normalizeProject() silently dropped them and newElement() coerced them to 'image'.
// Run: node mcp-server/test_gui_types.mjs   (no external dependencies)

import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { TYPES, newElement, newProject, newMenu, normalizeProject, validateProject } from './studio_bridge.mjs';
import { ProjectStorage } from './storage.mjs';
import { runGuiBatch } from './studio_bridge.mjs';
import { auditGuiMenu, neverTogether } from './design_critic.mjs';
import { answersFromRequest } from './design_brief.mjs';
import { encodeRgbaPng } from './png_gen.mjs';
import { loadStudio } from './studio_export.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));

// 1. 'control' and 'map' are valid element types in the bridge ----------------
assert.ok(TYPES.includes('control'), 'TYPES must include control');
assert.ok(TYPES.includes('map'), 'TYPES must include map');

// Drift guard: the bridge list must stay identical (same order) to gs_model.js
const uiModelPath = path.join(HERE, '..', 'ui', 'js', 'guistudio', 'gs_model.js');
if (fs.existsSync(uiModelPath)) {
  const src = fs.readFileSync(uiModelPath, 'utf8');
  const m = /const TYPES = \[([^\]]+)\]/.exec(src);
  assert.ok(m, 'could not find TYPES in gs_model.js');
  const uiTypes = m[1].split(',').map((s) => s.trim().replace(/^['"]|['"]$/g, ''));
  assert.deepEqual(TYPES, uiTypes, 'studio_bridge.mjs TYPES drifted from gs_model.js TYPES');
} else {
  console.warn('note: ui/js/guistudio/gs_model.js not found, skipping TYPES drift check');
}

// 2. newElement keeps the requested type -------------------------------------
const control = newElement('control');
assert.equal(control.type, 'control', 'newElement("control") must not coerce to image');
assert.equal(control.controlKind, 'slider');
assert.equal(control.varName, 'density');
assert.ok(Array.isArray(control.choices) && control.choices.length > 0);

const map = newElement('map');
assert.equal(map.type, 'map', 'newElement("map") must not coerce to image');
assert.equal(map.mapMode, 'area');
assert.equal(map.mapViewCells, 24);

// unknown types still fall back to 'image' (existing behaviour preserved)
assert.equal(newElement('bogus').type, 'image');
assert.equal(newElement('image').type, 'image');

// 3. normalizeProject keeps control/map elements and fixes their fields ------
const project = newProject('typetest');
project.menus[0].elements = [
  { id: 'c1', type: 'control', x: 10, y: 10, w: 136, h: 18, controlKind: 'dropdown', varName: 'range', defaultValue: '32 Blocks', choices: '16 Blocks\n32 Blocks\n64 Blocks', min: 0, max: 100, step: 1 },
  { id: 'm1', type: 'map', x: 200, y: 20, w: 128, h: 128, mapMode: 'world', mapCenter: 'point', mapWorld: 'world', mapX: 100, mapZ: -50, mapBlocksPerCell: 4, mapShape: 'circle' },
  { id: 'x1', type: 'not_a_real_type', x: 0, y: 0 },
];

const norm = normalizeProject(project);
const els = norm.menus[0].elements;
assert.equal(els.length, 2, `control/map must survive normalize, got ${els.map((e) => e.type)}`);
assert.equal(els[0].type, 'control');
assert.equal(els[1].type, 'map');

// control fields normalized like the app does
const nc = els[0];
assert.equal(nc.controlKind, 'dropdown');
assert.deepEqual(nc.choices, ['16 Blocks', '32 Blocks', '64 Blocks'], 'choices string must split into an array');
assert.equal(nc.unit, '', 'unit only applies to slider/stepper');
assert.equal(nc.skin, 'smooth');
assert.equal(nc.remember, false);
assert.ok(Array.isArray(nc.onActions) && Array.isArray(nc.offActions) && Array.isArray(nc.actions));

// map fields normalized like the app does
const nm = els[1];
assert.equal(nm.mapMode, 'world');
assert.equal(nm.mapCenter, 'point');
assert.equal(nm.mapWorld, 'world');
assert.equal(nm.mapBlocksPerCell, 4);
assert.equal(nm.mapShape, 'circle');
assert.equal(nm.mapViewCells, 24, 'mapViewCells is fixed at 24 (Bedrock big map)');

// a control with a bad kind falls back to slider
const badKind = normalizeProject(Object.assign(newProject('t2'), {
  menus: [Object.assign(newMenu('m', 'M'), { elements: [{ id: 'c2', type: 'control', controlKind: 'weird' }] })],
})).menus[0].elements[0];
assert.equal(badKind.controlKind, 'slider');
assert.equal(badKind.unit, '%', 'slider keeps its default unit');

// roulette spin time keeps the app's 1..60 s range (the bridge used to cut it to 15 s)
const roul = normalizeProject(Object.assign(newProject('t3'), {
  menus: [Object.assign(newMenu('m', 'M'), { elements: [{ id: 'r1', type: 'roulette', durationSec: 30 }, { id: 'r2', type: 'roulette', durationSec: 90 }] })],
})).menus[0].elements;
assert.equal(roul[0].durationSec, 30, 'a 30 s roulette must stay 30 s');
assert.equal(roul[1].durationSec, 60, 'roulette durationSec is capped at 60 like the app');

// validation does not reject elements for their type
const problems = validateProject(norm).filter((v) => /type/i.test(v.msg));
assert.equal(problems.length, 0, `validateProject must not flag control/map by type: ${JSON.stringify(problems)}`);

// 4. Offline path: raw project file -> load -> normalize -> save -------------
// This is the exact sequence index.mjs runs for offline ops (loadGuiNormalized
// + guiStorage.updateProject) that used to delete control/map elements.
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'kaizer-gui-types-test-'));
try {
  const storage = new ProjectStorage(tmp);
  const raw = newProject('roundtrip');
  raw.menus[0].elements = [
    { id: 'c1', type: 'control', x: 10, y: 10, w: 136, h: 18, controlKind: 'switch', varName: 'enabled', defaultValue: 'on', remember: true, applyOnJoin: true },
    { id: 'm1', type: 'map', x: 200, y: 20, w: 128, h: 128 },
  ];
  const rec = storage.createProject('Type RT', raw);

  const loaded = storage.getProject(rec._id);
  const data = normalizeProject(loaded.data);          // loadGuiNormalized equivalent
  storage.updateProject(rec._id, rec.name, data);      // save back

  const saved = storage.readRaw(rec._id);
  const savedTypes = saved.data.menus[0].elements.map((e) => e.type);
  assert.deepEqual(savedTypes, ['control', 'map'], `offline load+save must keep control/map, got ${savedTypes}`);
  const sc = saved.data.menus[0].elements[0];
  assert.equal(sc.controlKind, 'switch');
  assert.equal(sc.remember, true);
  assert.equal(sc.applyOnJoin, true);
} finally {
  fs.rmSync(tmp, { recursive: true, force: true });
}

console.log('GUI element-type regression tests passed: control/map survive newElement + normalize + offline save.');

// What an AI relies on -------------------------------------------------------
{
  // a batch is done as a whole or not at all, and says which entry is wrong
  const menu = newMenu('batch', 'Batch');
  runGuiBatch(menu, [{ op: 'add', type: 'button', id: 'buy', x: 1, y: 2, w: 30, h: 20, props: { label: 'Buy' } }, { type: 'text', id: 't', text: 'flat fields', x: 5 }]);
  assert.deepEqual(menu.elements.map((e) => [e.id, e.label || e.text]), [['buy', 'Buy'], ['t', 'flat fields']]);
  runGuiBatch(menu, [{ op: 'update', id: 'buy', props: { label: 'Sell' } }, { op: 'update', element_id: 't', patch: { text: 'patched' } }, { op: 'update', id: 'buy', x: '7' }]);
  assert.deepEqual([menu.elements[0].label, menu.elements[0].x, menu.elements[1].text], ['Sell', 7, 'patched']);
  const before = JSON.stringify(menu.elements);
  for (const [ops, says] of [
    [[{ op: 'update', id: 'buy', props: { label: 'x' } }, { op: 'update', id: 'nope', props: { x: 1 } }], /operations\[1\].*no element "nope"/],
    [[{ op: 'delete', id: 'nope' }], /no element "nope"/], [[{ op: 'add', type: 'text', id: 'buy' }], /already/], [[{ op: 'update', id: 'buy' }], /nothing to change/],
    [[{ op: 'add', type: 'bogus' }], /unknown type/], [[{ op: 'move', id: 'buy' }], /add, update or delete/], [[], /at least one/],
  ]) { assert.throws(() => runGuiBatch(menu, ops), says); assert.equal(JSON.stringify(menu.elements), before, 'a refused batch changes nothing'); }
  runGuiBatch(menu, [{ op: 'delete', id: 'buy' }]);
  assert.deepEqual(menu.elements.map((e) => e.id), ['t']);
}
{
  // the review: a nearly empty page is not good, contrast is measured on the picture behind a text, states may share a place
  const png = (r, g, b) => 'data:image/png;base64,' + encodeRgbaPng(Buffer.from(Array.from({ length: 16 }, () => [r, g, b, 255]).flat()), 4, 4).toString('base64');
  const page = (elements, groups = []) => ({ id: 'p', width: 320, height: 200, fullscreen: true, backdrop: '#101014', elements, groups }), low = (a) => a.issues.filter((i) => i.category === 'contrast').length, clash = (a) => a.issues.filter((i) => i.category === 'overlap').length;
  const bare = auditGuiMenu(page([{ id: 'a', type: 'text', text: 'Hello', x: 20, y: 20, w: 200, h: 12, color: '#ffffff' }, { id: 'b', type: 'item', item: 'diamond', x: 20, y: 50, w: 24, h: 24 }]), {});
  assert.ok(bare.score < 70, `a page with one text and one item got ${bare.score}`);
  const project = { images: { paper: { data: png(243, 228, 192) } } }, ground = { id: 'g', type: 'image', image: 'paper', x: 0, y: 0, w: 320, h: 200 };
  const text = (color) => ({ id: 't', type: 'text', text: 'Quest', x: 20, y: 20, w: 100, h: 10, color, align: 'left' });
  assert.equal(low(auditGuiMenu(page([ground, text('#2a1a10')]), project)), 0, 'dark text on paper is fine');
  assert.equal(low(auditGuiMenu(page([ground, text('#fbf1d8')]), project)), 1, 'pale text on paper is not');
  const row = { id: 'r', type: 'image', image: 'dark', group: 'rows', x: 10, y: 20, w: 200, h: 20 }, rep = [{ id: 'rows', repeat: { count: 3, cols: 1, dx: 0, dy: 30, start: 1 } }];
  assert.equal(low(auditGuiMenu(page([ground, row, { ...text('#fbf1d8'), y: 85 }], rep), { images: { ...project.images, dark: { data: png(60, 30, 10) } } })), 0, 'the copies of a repeated group count too');
  const state = (id, op, more) => ({ id, type: 'button', label: id, x: 20, y: 60, w: 80, h: 24, image: 'paper', labelColor: '#000000', visibility: [{ papi: '%money%', op, value: '100', ...more }] });
  assert.equal(clash(auditGuiMenu(page([ground, state('buy', '>='), state('poor', '<')]), project)), 0);
  assert.equal(clash(auditGuiMenu(page([ground, state('buy', '>='), state('other', '>=')]), project)), 1);
  assert.ok(neverTogether({ visibility: [{ papi: 'group.vip', op: 'perm' }] }, { visibility: [{ papi: 'group.vip', op: 'perm', invert: true }] }, {}));
  assert.deepEqual(answersFromRequest('a rank menu in fantasy gold'), { style: 'dark_fantasy', accent: 'gold' });
}
{
  const studio = loadStudio();
  if (studio) {
    const M = studio.GS.Model, menu = M.newMenu('rep', 'Rep');
    // a member of a repeated group without {i} stays where it is, however often the page is drawn
    const frame = Object.assign(M.newElement('image', menu), { id: 'frame', x: 10, y: 20, group: 'g' });
    menu.elements.push(frame);
    menu.groups = [{ id: 'g', name: 'G', visibility: [], repeat: { count: 3, cols: 1, dx: 0, dy: 25, start: 1 } }];
    for (let i = 0; i < 3; i++) assert.equal(M.expandRepeats(menu).map((e) => e.id + '@' + e.y).join(' '), 'frame@20 frame_r2@45 frame_r3@70');
    assert.deepEqual([frame.id, frame.y], ['frame', 20]);
    // two states at one place are no overlap for the review
    const p = M.newProject('rev'), m = p.menus[0], b = (id, op) => Object.assign(M.newElement('button', m), { id, name: id, x: 20, y: 20, w: 60, h: 20, actions: ['close'], visibility: [{ papi: '%money%', op, value: '5' }] });
    m.elements = [b('one', '>='), b('two', '<')];
    assert.ok(!M.review(p).some((x) => /overlaps/.test(x.msg)));
    m.elements[1].visibility[0].op = '>=';
    assert.ok(M.review(p).some((x) => /overlaps/.test(x.msg)));
  }
}
console.log('AI rules passed: batches, review, repeated groups.');
