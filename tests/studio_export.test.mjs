// GUI Studio exporter regression test.
// Exports every template set (ui/templates/sets/*.json) to plugin YAML with the app's own code and compares it
// with the snapshots in tests/snapshots/. A change in the YAML fails the test until the snapshots are updated:
//   node tests/studio_export.test.mjs            check
//   node tests/studio_export.test.mjs --update   write new snapshots (after checking the change is intended)
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';
import { loadStudio } from '../mcp-server/studio_export.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(HERE, '..');
const SETS = path.join(ROOT, 'ui', 'templates', 'sets');
const SNAP = path.join(HERE, 'snapshots');
const UPDATE = process.argv.includes('--update');

const studio = loadStudio();
assert.ok(studio, 'GUI Studio scripts could not be loaded');
const { GS } = studio;
const M = GS.Model;

let failures = 0, checked = 0, written = 0;
const fail = (msg) => { failures++; console.error('  FAIL ' + msg); };

function exportSet(file) {
  const raw = JSON.parse(fs.readFileSync(path.join(SETS, file), 'utf8'));
  const p = M.normalize(raw);
  const errors = M.validate(p).filter((x) => x.level === 'error');
  assert.equal(errors.length, 0, `${file}: validation errors\n${errors.map((e) => e.msg).join('\n')}`);
  return { p, out: GS.Export.buildLive(p) };
}

function firstDiff(a, b) {
  const la = a.split('\n'), lb = b.split('\n');
  for (let i = 0; i < Math.max(la.length, lb.length); i++) {
    if (la[i] !== lb[i]) return `line ${i + 1}\n      snapshot: ${lb[i] === undefined ? '(none)' : lb[i].slice(0, 160)}\n      now:      ${la[i] === undefined ? '(none)' : la[i].slice(0, 160)}`;
  }
  return '';
}

for (const file of fs.readdirSync(SETS).filter((f) => f.endsWith('.json')).sort()) {
  const set = file.replace(/\.json$/, '');
  console.log(set);
  const { p, out } = exportSet(file);

  // the same project exports the same way twice (glyph numbers, signature)
  const again = exportSet(file).out;
  if (again.signature !== out.signature) fail(`${set}: pack signature differs between two exports`);

  // Bedrock server_form.json + _ui_defs.json + menu UI schema & control budget check
  checked++;
  const br = GS.Export.inspectBedrockUi(p);
  if (!br.valid) fail(`${set}: Bedrock server_form validation errors: ${br.errors.map((e) => e.msg).join('; ')}`);
  if (br.totalControls <= 0) fail(`${set}: Bedrock server_form produced 0 controls`);

  const files = { 'studio.yml': out.studio };
  out.menus.forEach((m) => { files[`menus/${m.id}.yml`] = m.yml; });
  if (out.menus.length !== p.menus.length) fail(`${set}: ${p.menus.length} pages but ${out.menus.length} menu files`);

  for (const [name, text] of Object.entries(files)) {
    checked++;
    // nothing half-made in the output
    const bad = text.split('\n').find((l) => /\bundefined\b|\bNaN\b|\[object Object\]/.test(l));
    if (bad) fail(`${set}/${name}: suspicious value: ${bad.trim().slice(0, 140)}`);
    const snapFile = path.join(SNAP, set, name);
    if (UPDATE) {
      fs.mkdirSync(path.dirname(snapFile), { recursive: true });
      fs.writeFileSync(snapFile, text, 'utf8');
      written++;
      continue;
    }
    if (!fs.existsSync(snapFile)) { fail(`${set}/${name}: no snapshot (run with --update)`); continue; }
    const want = fs.readFileSync(snapFile, 'utf8').replace(/\r\n/g, '\n');
    if (want !== text) fail(`${set}/${name}: differs from snapshot at ${firstDiff(text, want)}`);
  }
  // snapshot files of pages that are gone
  const dir = path.join(SNAP, set, 'menus');
  if (!UPDATE && fs.existsSync(dir)) {
    for (const f of fs.readdirSync(dir)) if (!files[`menus/${f}`]) fail(`${set}/menus/${f}: snapshot of a page that is no longer exported`);
  }
}

/* groups: the group's conditions reach every member, the project itself is untouched */
{
  const p = M.newProject();
  const m = p.menus[0];
  const a = M.newElement('button', m); a.visibility = [{ papi: '%own%', op: '==', value: '1', invert: false }];
  const b = M.newElement('text', m);
  m.elements.push(a, b);
  M.groupOp(m, { action: 'create', element_ids: [a.id, b.id], visibility: [{ papi: '%vault_rank%', op: '==', value: 'VIP' }] });
  const yml = GS.Export.buildLive(M.normalize(p)).menus[0].yml;
  const vis = yml.split('\n').filter((l) => l.includes('visibility:'));
  checked++;
  if (vis.length !== 2 || !vis.every((l) => l.includes('%vault_rank%'))) fail('groups: both members should carry the group condition');
  if (!vis.some((l) => l.indexOf('%vault_rank%') < l.indexOf('%own%'))) fail('groups: the group condition should come before the element one');
  if (a.visibility.length !== 1) fail('groups: export changed the project');
}

/* repeated group: each copy is its own element, {i} filled in, laid out by step */
{
  const p = M.newProject();
  const m = p.menus[0];
  const t = M.newElement('text', m); Object.assign(t, { id: 'row', x: 10, y: 20, w: 100, h: 12, text: 'Top {i}: %lb_{i}_name%' });
  const b = M.newElement('button', m); Object.assign(b, { id: 'rowbtn', x: 120, y: 20, w: 40, h: 12, label: '#{i}', actions: ['open:profile?rank={i}'] });
  m.elements.push(t, b);
  const g = M.groupOp(m, { action: 'create', element_ids: ['row', 'rowbtn'], visibility: [{ papi: '%lb_{i}_name%', op: '!empty', value: '' }] });
  M.groupOp(m, { action: 'update', group_id: g.group_id, repeat: { count: 3, cols: 1, dy: 16, start: 1 } });
  const yml = GS.Export.buildLive(M.normalize(p)).menus[0].yml;
  checked++;
  const ids = [...yml.matchAll(/^  - id: "?([^"\n]+)"?$/gm)].map((x) => x[1]);
  const want = ['row', 'rowbtn', 'row_r2', 'rowbtn_r2', 'row_r3', 'rowbtn_r3'];
  if (JSON.stringify(ids) !== JSON.stringify(want)) fail(`repeat: element ids ${JSON.stringify(ids)}`);
  for (const k of [1, 2, 3]) {
    if (!yml.includes(`Top ${k}: %lb_${k}_name%`)) fail(`repeat: no text for copy ${k}`);
    if (!yml.includes(`open:profile?rank=${k}`)) fail(`repeat: no action for copy ${k}`);
    if (!yml.includes(`"papi":"%lb_${k}_name%"`)) fail(`repeat: group condition not filled for copy ${k}`);
  }
  if (/\{i\}/.test(yml)) fail('repeat: an unfilled {i} is left');
  if (!/y: 52\b/.test(yml)) fail('repeat: third copy should sit at y 52');
  if (m.elements.length !== 2) fail('repeat: export changed the project');
}

/* components: edit one use, the others follow (keeping their own place) */
{
  const p = M.newProject();
  const a = p.menus[0];
  const b = M.newMenu('shop', 'Shop'); p.menus.push(b);
  const t = M.newElement('text', a); Object.assign(t, { x: 10, y: 10, w: 80, h: 12, text: 'Header' });
  const k = M.newElement('button', a); Object.assign(k, { x: 100, y: 10, w: 30, h: 12, label: 'X', actions: ['close'] });
  a.elements.push(t, k);
  const g = M.groupOp(a, { action: 'create', element_ids: [t.id, k.id] });
  const comp = M.makeComponent(p, a, a.groups.find((x) => x.id === g.group_id));
  const use = M.insertComponent(p, b, comp.id);
  use.elements.forEach((e) => { e.y += 100; });          // the second use sits lower
  M.syncComponents(p, b);                                 // moving a whole use is not an edit
  checked++;
  if (t.text !== 'Header' || use.elements[0].y !== 110) fail('components: moving a use changed something');
  t.text = 'New header'; t.color = '#ff0000';            // edit the first use
  M.syncComponents(p, a);
  const t2 = b.elements.find((e) => e.cid === t.cid);
  if (!t2 || t2.text !== 'New header' || t2.color !== '#ff0000') fail('components: the edit did not reach the other use');
  if (t2 && t2.y !== 110) fail('components: the other use lost its place');
  const extra = M.newElement('text', a); Object.assign(extra, { x: 10, y: 24, w: 60, h: 10, text: 'Sub', group: g.group_id });
  a.elements.push(extra);
  M.syncComponents(p, a);
  if (b.elements.filter((e) => e.group === use.group.id).length !== 3) fail('components: a member added to one use is missing in the other');
  a.elements = a.elements.filter((e) => e !== k);
  M.syncComponents(p, a);
  if (b.elements.some((e) => e.cid === k.cid)) fail('components: a member removed from one use is still in the other');
}

/* Studio preview conditions answer like the plugin's ConditionEval */
{
  const vals = { '%rank%': 'VIP', '%lvl%': '12', '%bal%': '$1,250', '%empty%': '' };
  const resolve = (t) => String(t).replace(/%[^%\s]+%/g, (k) => (k in vals ? vals[k] : k));
  const perm = (n) => n === 'kz.vip';
  const cases = [
    [{ papi: '%rank%', op: '==', value: 'vip' }, true],
    [{ papi: '%rank%', op: '!=', value: 'VIP' }, false],
    [{ papi: '%lvl%', op: '>=', value: '12' }, true],
    [{ papi: '%lvl%', op: '>', value: '12' }, false],
    [{ papi: '%bal%', op: '>=', value: '1000' }, true],
    [{ papi: '%lvl%', op: '==', value: '12.0' }, true],
    [{ papi: '%rank%', op: '<', value: '5' }, false],
    [{ papi: '%rank%', op: 'contains', value: 'ip' }, true],
    [{ papi: '%rank%', op: '!contains', value: 'ip' }, false],
    [{ papi: '%empty%', op: 'empty', value: '' }, true],
    [{ papi: '%rank%', op: '!empty', value: '' }, true],
    [{ papi: 'kz.vip', op: 'perm', value: '' }, true],
    [{ papi: 'kz.mvp', op: 'perm', value: '' }, false],
    [{ papi: '%lvl%', op: '>=', value: '20', invert: true }, true],
    [{ papi: '', op: '==', value: 'x' }, true],
  ];
  cases.forEach(([c, want], i) => {
    checked++;
    if (M.evalCondition(c, resolve, perm) !== want) fail(`condition #${i + 1} ${JSON.stringify(c)} should be ${want}`);
  });
}

/* {bar:} / {countdown:} — the plugin's TextTokens answers the same (checked against the Java code) */
{
  const now = Date.UTC(2026, 10, 29, 7, 7, 33);
  const cases = [
    ['{bar:75/100}', '&a■■■■■■■■&8■■'],
    ['{bar:1,250/2,000:20}', '&a■■■■■■■■■■■■■&8■■■■■■■'],
    ['{bar:5/0:8}', '&8■■■■■■■■'],
    ['{bar:12/10:5:&b|:&7|}', '&b|||||'],
    ['{bar:3/12:12:&#ff8800▮:&8▯}', '&#ff8800▮▮▮&8▯▯▯▯▯▯▯▯▯'],
    ['HP {bar:x/10:4}', 'HP &8■■■■'],
    [`{countdown:${Math.floor(now / 1000) + 3 * 86400 + 5 * 3600}|done}`, '3d 5h'],
    [`{countdown:${Math.floor(now / 1000) + 125}}`, '2m 5s'],
    [`{countdown:${Math.floor(now / 1000) - 5}|Started!}`, 'Started!'],
    ['{countdown:nonsense}', '{countdown:nonsense}'],
  ];
  cases.forEach(([inp, want]) => {
    checked++;
    const got = M.applyTextTokens(inp, now);
    if (got !== want) fail(`text token ${inp}: got "${got}", want "${want}"`);
  });
}

/* Bedrock item pictures: beds use the item icon, and a slot item (shown by a condition) tells the plugin
   which picture was packed for it (the plugin used to guess textures/blocks/red_bed: missing texture) */
{
  // the item picture code only runs in the app (it is not part of the MCP exporter): load it next to it here
  const itemsSrc = fs.readFileSync(path.join(ROOT, 'ui', 'js', 'guistudio', 'gs_items.js'), 'utf8');
  vm.runInNewContext(itemsSrc, { window: { GS }, console, localStorage: { getItem: () => null, setItem: () => {} },
    document: { createElement: () => ({ getContext: () => null, style: {} }), querySelector: () => null, addEventListener: () => {} } });
  assert.ok(GS.Items, 'gs_items.js did not load');
  const tex = (item) => GS.Items.bedrockTexture({ item });
  [['minecraft:red_bed', 'textures/items/bed_red'], ['light_gray_bed', 'textures/items/bed_silver'],
   ['minecraft:golden_apple', 'textures/items/apple_golden']].forEach(([item, want]) => {
    checked++;
    if (tex(item) !== want) fail(`Bedrock texture of ${item}: got ${tex(item)}, want ${want}`);
  });
  const vis = (n) => [{ papi: '%essentials_homes_set%', op: '>=', value: String(n) }];
  const p = M.normalize({ name: 't', namespace: 'kzt', menus: [{ id: 'homes', title: 'Homes', elements: [
    { type: 'item', id: 'icon_a', x: 10, y: 10, w: 24, h: 24, item: 'minecraft:red_bed', bedrockTexture: 'textures/kaizerui/vanilla/red_bed', visibility: vis(1) },
    { type: 'item', id: 'icon_b', x: 40, y: 10, w: 24, h: 24, item: 'minecraft:blue_bed', visibility: vis(2) }] }] });
  const yml = GS.Export.buildLive(p).menus[0].yml;
  const block = (id) => { const i = yml.indexOf(id); if (i < 0) return ''; const j = yml.indexOf('\n  - ', i); return yml.slice(i, j < 0 ? undefined : j); };
  checked++;
  if (!/bedrock-slot: \d+\n\s*bedrock-texture: "?textures\/kaizerui\/vanilla\/red_bed"?/.test(block('icon_a'))) fail('slot item with a packed picture has no bedrock-texture in its menu file:\n' + block('icon_a'));
  checked++;
  if (!/bedrock-slot:/.test(block('icon_b')) || /bedrock-texture/.test(block('icon_b'))) fail('slot item without a packed picture should have a slot and leave the picture to the plugin:\n' + block('icon_b'));
}

/* Bedrock server_form validator catches schema bugs, broken refs, unbalanced bindings, and budget limits */
{
  const badUi = {
    defsJson: JSON.stringify({ ui_defs: ['ui/t/common.json', 'ui/t/missing.json'] }),
    serverFormJson: JSON.stringify({
      namespace: 'server_form',
      main_screen_content: {
        type: 'panel',
        controls: [{ server_form_factory: { type: 'factory', control_ids: { long_form: '@server_form.t_long_form', custom_form: '@server_form.broken_custom' } } }]
      },
      t_long_form: {
        type: 'panel',
        controls: [{ 'bad@kz_t_common.does_not_exist': { type: 'not_a_type', anchor_from: 'nowhere', bindings: [{ binding_type: 'view', source_property_name: '((#title_text = 1)', target_property_name: '#visible' }] } }]
      }
    }),
    files: [{ path: 'ui/t/common.json', text: JSON.stringify({ namespace: 'kz_t_common', solid: { type: 'image' } }) }]
  };
  const r = GS.Export.validateBedrockUi(badUi, { ns: 't' });
  const msgs = r.errors.map((e) => e.msg).join('\n');
  checked++;
  if (r.valid) fail('validateBedrockUi should fail on broken server_form');
  if (!msgs.includes('missing.json')) fail('validateBedrockUi should catch missing _ui_defs entry');
  if (!msgs.includes('custom_form')) fail('validateBedrockUi should catch overwritten custom_form');
  if (!msgs.includes('does_not_exist')) fail('validateBedrockUi should catch undefined @ns.control reference');
  if (!msgs.includes('not_a_type')) fail('validateBedrockUi should catch invalid control type');
  if (!msgs.includes('nowhere')) fail('validateBedrockUi should catch invalid anchor_from');
  if (!msgs.includes('unbalanced parentheses')) fail('validateBedrockUi should catch unbalanced binding parens');
}

/* Shared Bedrock form router: the GUI pack must write exactly what the Dialogue Studio pack writes
   (src-tauri/src/kz_form_router.json, used by dialogue.rs), so GUI + DLG packs work on one server */
{
  const want = JSON.parse(fs.readFileSync(path.join(ROOT, 'src-tauri', 'src', 'kz_form_router.json'), 'utf8'));
  checked++;
  if (JSON.stringify(GS.Export.sharedFormRouter()) !== JSON.stringify(want)) {
    fail('GS.Export.sharedFormRouter() differs from src-tauri/src/kz_form_router.json (Dialogue Studio pack) — GUI + DLG packs would conflict');
  }
  // an old-style pack router (its own long_form) is reported
  const oldUi = {
    defsJson: JSON.stringify({ ui_defs: [] }),
    serverFormJson: JSON.stringify({
      namespace: 'server_form',
      main_screen_content: { type: 'panel', size: ['100%', '100%'], controls: [{ server_form_factory: { type: 'factory', control_ids: { long_form: '@server_form.t_long_form', custom_form: '@server_form.custom_form' } } }] },
      t_long_form: { type: 'panel', size: ['100%', '100%'], controls: [{ v: { type: 'panel', controls: [{ 'long_form@server_form.long_form': {} }] } }] }
    }),
    files: []
  };
  checked++;
  if (!GS.Export.validateBedrockUi(oldUi, { ns: 't' }).errors.some((e) => e.msg.includes('shared KaizerHUD form router'))) {
    fail('validateBedrockUi should report a server_form.json that does not use the shared form router');
  }
}

/* Several GUI sets: each fills only its own router slot (kz_gui_forms, kz_gui_forms_1 …) and stubs the rest,
   so separately installed GUI packs never hide each other; the bundle check catches shared namespace / slot */
{
  const X = GS.Export;
  const mk = (ns, slot) => { const p = M.normalize(M.newProject()); p.namespace = ns; p.settings.bedrockFormSlot = slot; return p; };
  const a = mk('set_a', 0), b = mk('set_b', 5);
  const sf = (p) => JSON.parse(X.bedrockUiFiles(p, (id) => `textures/${p.namespace}_gui/${id}`, () => null, {}).serverFormJson);
  const sa = sf(a), sb = sf(b);
  const branches = Array.from({ length: X.GUI_FORM_SLOTS }, (_, i) => X.guiFormBranch(i));
  checked++;
  if (branches.some((k) => !sa[k] || !sb[k])) fail('every GUI pack must define all 16 router slots');
  checked++;
  if (!Array.isArray(sa.kz_gui_forms.controls) || sa.kz_gui_forms_5.controls) fail('set_a (slot 0) must fill only kz_gui_forms');
  checked++;
  if (!Array.isArray(sb.kz_gui_forms_5.controls) || sb.kz_gui_forms.controls) fail('set_b (slot 5) must fill only kz_gui_forms_5');
  checked++;
  if (JSON.stringify(sa.kz_form_router) !== JSON.stringify(sb.kz_form_router)) fail('the router must be identical in every GUI pack');
  checked++;
  if (X.bundleProblems([a, b]).length) fail('two sets with their own namespace + slot must bundle without problems');
  checked++;
  if (!X.bundleProblems([a, mk('set_a', 3)]).some((e) => e.msg.includes('namespace'))) fail('bundleProblems must catch a shared namespace');
  checked++;
  if (!X.bundleProblems([a, mk('set_c', 0)]).some((e) => e.msg.includes('number'))) fail('bundleProblems must catch a shared form slot');
  checked++;
  const auto = M.normalize(M.newProject());
  delete auto.settings.bedrockFormSlot;
  const s = X.formSlotOf(auto);
  if (!(Number.isInteger(s) && s >= 0 && s < X.GUI_FORM_SLOTS) || s !== X.formSlotOf(auto)) fail('formSlotOf must pick a stable slot from the namespace');
}

// Big font and pages that fill the screen on Bedrock
{
  const page = (fit) => {
    const p = M.newProject(), m = p.menus[0], add = (type, o) => { const e = Object.assign(M.newElement(type, m), o); m.elements.push(e); return e; };
    p.namespace = 'fitset';
    p.images = { bg: { name: 'bg', data: 'data:image/png;base64,AA==', w: 4, h: 4 }, b: { name: 'b', data: 'data:image/png;base64,AA==', w: 4, h: 4 } };
    Object.assign(m, { width: 480, height: 264, bedrockFit: fit });
    add('image', { image: 'bg', x: 0, y: 0, w: 480, h: 264 });
    add('button', { image: 'b', x: 120, y: 66, w: 240, h: 132, label: 'GO %player_name%', labelFont: 'big' });
    add('text', { text: 'Title', x: 0, y: 0, w: 480, h: 20, scale: 2, font: 'big' });
    add('text', { text: '%player_level%', x: 0, y: 30, w: 480, h: 20 });
    return M.normalize(p);
  };
  const of = (p) => { const r = GS.Export.inspectBedrockUi(p); return { r, doc: JSON.parse(r.files.find((f) => f.path.endsWith('menus/main.json')).text) }; };
  const fixed = of(page(false)), full = of(page(true));
  checked++;
  for (const x of [fixed, full]) if (!x.r.valid) fail('big font page: ' + x.r.errors.map((e) => e.msg).join('; '));
  checked++;
  if (JSON.stringify(fixed.doc.menu.size) !== '[480,264]' || fixed.doc.words_0) fail('a page without bedrockFit must keep its size');
  if (!JSON.stringify(fixed.doc).includes('"font_type":"MinecraftTen"')) fail('big font: Bedrock must use MinecraftTen');
  checked++;
  // places and sizes are parts of the page, except the limits of the text sizes
  if (JSON.stringify(full.doc.menu.size) !== '["100%","55%x"]' || JSON.stringify(full.doc.menu.max_size) !== '["100%","100%"]') fail('fit: page panel ' + JSON.stringify(full.doc.menu.size));
  const slot = JSON.stringify(full.doc.slot);
  if (!slot.includes('"offset":["25%","25%"],"size":["50%","50%"]')) fail('fit: the button is not placed in parts of the page: ' + slot.slice(0, 400));
  if (slot.includes('"type":"label"') || JSON.stringify(full.doc.menu).includes('"type":"label"')) fail('fit: a text outside the text sizes');
  checked++;
  // every text once in every size, each size x its step
  GS.Fit.STEPS.forEach((step, i) => {
    const t = JSON.stringify(full.doc['words_' + i]), d = JSON.stringify(full.doc['words_' + i + '_slot']);
    if (!t.includes('"font_scale_factor":' + Math.round(2 * step * 1000) / 1000)) fail('fit: size ' + i + ' of the title');
    if ((d.match(/"type":"label"/g) || []).length !== 2) fail('fit: size ' + i + ' of the live texts');
  });
  if (!full.doc.screen.controls.some((c) => c.cover) || JSON.stringify(full.doc.menu).includes('"bg"')) fail('fit: the background must cover the screen');
  checked++;
  // each screen height shows one size: limits follow each other without a gap
  const text = JSON.stringify(full.doc.menu), limits = [...text.matchAll(/"least":\{"type":"panel","size":\["0px","(\d+)px"\]/g)].map((m) => +m[1]);
  const want = GS.Fit.STEPS.map((s) => Math.floor(264 * s) - 1).slice(1).flatMap((v) => [v, v]);
  if (JSON.stringify(limits) !== JSON.stringify(want)) fail('fit: limits ' + limits + ' instead of ' + want);
  checked++;
  // a page with a scroll area or a map keeps its size
  const p2 = page(true); p2.menus[0].elements.push(Object.assign(M.newElement('scroll_area', p2.menus[0]), {}));
  if (GS.Fit.on(M.normalize(p2).menus[0]) || !GS.Fit.why(p2.menus[0])) fail('fit: a scroll area keeps a fixed size');
  checked++;
  const live = GS.Export.buildLive(page(true));
  if (!/font: big/.test(live.menus[0].yml) || !/label-font: big/.test(live.menus[0].yml)) fail('big font: missing in the menu file');
  const widths = (live.studio.match(/big-font-widths: "([\d ]+)"/) || [])[1];
  if (!/big-font: "fitset:big"/.test(live.studio) || !widths || widths.split(' ').length !== 95) fail('big font: missing in studio.yml');
  const files = GS.BigFont.javaFiles('fitset'), font = JSON.parse(files.find((f) => f.path.endsWith('.json')).text), bmp = font.providers.find((x) => x.type === 'bitmap');
  const png = Buffer.from(files.find((f) => f.path.endsWith('.png')).base64, 'base64');
  if (png.readUInt32BE(16) !== 160 || png.readUInt32BE(20) !== bmp.chars.length * bmp.height || bmp.ascent > bmp.height || bmp.chars.some((c) => c.length !== 16)) fail('big font: sheet and rows do not match');
}

// Smooth pages on Bedrock: only the open page is built, lists with a slider, dropdowns that open by themselves
{
  const make = (smooth, fit) => {
    const p = M.newProject(), m = p.menus[0], add = (type, o) => { const e = Object.assign(M.newElement(type, m), o); m.elements.push(e); return e; };
    p.namespace = 'smoothset'; p.settings.bedrockSmooth = smooth;
    p.images = { b: { name: 'b', data: 'data:image/png;base64,AA==', w: 4, h: 4 } };
    Object.assign(m, { width: 400, height: 200, bedrockFit: fit }); m.motion.open = 'rise';
    const list = add('scroll_area', { name: 'List', x: 100, y: 50, w: 200, h: 100, scrollMode: 'vertical', contentW: 200, contentH: 300, barSize: 10 });
    [0, 1, 2].forEach((i) => add('button', { image: 'b', x: 100, y: 50 + i * 100, w: 180, h: 100, label: 'Row ' + i, scrollGroup: list.id }));
    add('control', Object.assign(M.newElement('control', m), { controlKind: 'dropdown', varName: 'kind', choices: ['A', 'B'], x: 10, y: 10, w: 80, h: 16 }));
    return M.normalize(p);
  };
  const read = (p) => { const r = GS.Export.inspectBedrockUi(p), files = Object.fromEntries(r.files.map((f) => [f.path.split('/').pop(), JSON.parse(f.text)])); return { r, files, form: JSON.parse(r.serverForm) }; };
  const old = read(make(false, false)), px = read(make(true, false)), full = read(make(true, true));
  checked++;
  for (const x of [old, px, full]) if (!x.r.valid) fail('smooth: ' + x.r.errors.map((e) => e.msg).join('; '));
  checked++;
  // without the setting nothing changes
  if (old.files['main_still.json'] || JSON.stringify(old.files['main.json']).includes('"slider"') || JSON.stringify(old.form).includes('collection_panel')) fail('smooth: a set without it must stay as it was');
  checked++;
  // the page is there twice (its opening is played once), each built only for its own form text
  const pages = JSON.stringify(px.form);
  if (!px.files['main_still.json'] || !pages.includes("= 'kz0')") || !pages.includes("= 'kz1')") || !pages.includes('"@kz_smoothset_m_main_still.screen"')) fail('smooth: opening page and standing page');
  if (JSON.stringify(px.files['main_still.json'].menu).includes('@kz_smoothset_m_main_still.open')) fail('smooth: the standing page must not move');
  checked++;
  for (const [name, x] of [['fixed', px], ['full screen', full]]) {
    const t = JSON.stringify(x.files['main.json']);
    if (t.includes('"factory"')) fail(`smooth ${name}: a control is still built by the button list`);
    if (!t.includes('"collection_index":2') || !t.includes('"type":"slider"') || !t.includes('"type":"slider_box"')) fail(`smooth ${name}: numbered buttons or slider missing`);
    // the list is 300 high in a window of 100: it moves two windows
    if (!t.includes('"#travel":2,')) fail(`smooth ${name}: how far the list moves`);
    // a touch screen gets the game's own scrolling (it can be pulled by the buttons), a mouse the slider
    if (!t.includes('"ignored":"$touch"') || !/"touch@common\.scrolling_panel":\{[^{]*"ignored":"\(not \$touch\)"/.test(t) || !t.includes('_touch"')) fail(`smooth ${name}: list on a touch screen`);
    if (!t.includes('"source_property_name":"#toggle_state"') || !t.includes('"type":"toggle"')) fail(`smooth ${name}: dropdown`);
  }
  checked++;
  // the texts stand in the file once, each size only brings its letter sizes (eight copies made pages of 1.6 MB that a phone left empty)
  const fd = full.files['main.json'], ft = JSON.stringify(fd);
  const blocks = Object.keys(fd).filter((k) => /^words/.test(k)), one = blocks[0];
  if (blocks.length !== 1 || !JSON.stringify(fd[one]).includes('"font_scale_factor":"$kz_f0"')) fail('smooth: the texts are written out for every size: ' + blocks);
  GS.Fit.STEPS.forEach((step, i) => { if (!ft.includes(`"${one}_${i}@kz_smoothset_m_main.${one}":{"size":["100%","100%"],"$kz_f0":`)) fail('smooth: text size ' + i); });
  checked++;
  // a phone leaves out the largest sizes; its largest one has no upper limit
  if ((ft.match(/size_\d":\{"type":"panel","size":\["100%","100%"\],"ignored":"\$touch"/g) || []).length !== 4 || !/size_4_touch":\{"type":"panel","size":\["100%","100%"\],"ignored":"\(not \$touch\)"/.test(ft)) fail('smooth: text sizes on a phone');
  checked++;
  // nobody is stuck: the open page reads its title once, and a form without a title closes at a touch
  const way = full.form.kz_screen.controls[1].kz_way_out;
  if (!pages.includes('"binding_name_override":"#kz_title","binding_type":"global","binding_condition":"once"') || !JSON.stringify(way).includes('"to_button_id":"button.menu_exit"') || !JSON.stringify(way).includes("(#title_text = '')")) fail('smooth: a way out of an empty screen');
  checked++;
  // a clicked row was seen somewhere between these two places
  const S = GS.Smooth, area = { x: 100, y: 50, w: 200, h: 100, contentW: 200, contentH: 300 }, bar = { wide: false };
  const at = (y, h) => JSON.stringify(S.placesOf(area, { x: 100, y: 50 + y, w: 10, h }, bar));
  if (at(0, 20) !== '[0,0]' || at(100, 20) !== '[100,500]' || at(280, 20) !== '[1000,1000]') fail('smooth: places ' + [at(0, 20), at(100, 20), at(280, 20)]);
  // a list on its side: the bar, and it can be pulled (without "contained": the game then lets it go right only)
  {
    const p = make(true, true), a = p.menus[0].elements.find((e) => e.type === 'scroll_area'); Object.assign(a, { scrollMode: 'horizontal', contentW: 500, contentH: 100 });
    const t = JSON.stringify(read(M.normalize(p)).files['main.json']);
    checked++;
    if (!t.includes('"draggable":"horizontal"') || t.includes('"contained"') || !t.includes('"type":"slider"') || t.replace(/size_\d(_touch)?":\{"type":"panel","size":\["100%","100%"\],"ignored":"[^"]*"/g, '').includes('$touch')) fail('smooth: a list on its side');
  }
  const yml = GS.Export.buildLive(make(true, true)).menus[0].yml, before = GS.Export.buildLive(make(false, false)).menus[0].yml;
  if (!/bedrock-smooth: true\nbedrock-bars: 1/.test(yml) || !/bedrock-bar: \[0, 500, 500\]/.test(yml) || !/bedrock-own-list: true/.test(yml)) fail('smooth: menu file');
  if (/bedrock-(smooth|bars|bar|own-list):/.test(before)) fail('smooth: menu file of a set without it');
}

// Smooth pages: a free area is pulled with the finger; a field to type in makes the page a fill-in form
{
  const make = (inline, fit) => {
    const p = M.newProject(), m = p.menus[0], add = (type, o) => { const e = Object.assign(M.newElement(type, m), o); m.elements.push(e); return e; };
    p.namespace = 'typeset'; p.settings.bedrockSmooth = true; p.settings.bedrockFormSlot = 3;
    p.images = { b: { name: 'b', data: 'data:image/png;base64,AA==', w: 4, h: 4 } };
    Object.assign(m, { width: 400, height: 200, bedrockFit: fit });
    const tree = add('scroll_area', { name: 'Tree', x: 0, y: 0, w: 200, h: 100, scrollMode: 'pan2d', contentW: 600, contentH: 400, barSize: 10 });
    add('button', { image: 'b', x: 200, y: 50, w: 50, h: 50, label: 'Skill', scrollGroup: tree.id });
    add('button', { image: 'b', x: 220, y: 40, w: 80, h: 20, label: 'Send', actions: ['message:{word}'] });
    add('input', { x: 220, y: 10, w: 160, h: 20, varName: 'word', inputType: 'text', defaultValue: '', placeholder: 'Write here', bedrockInline: inline });
    add('input', { x: 220, y: 70, w: 160, h: 20, varName: 'many', inputType: 'slider', bedrockInline: inline });
    add('control', Object.assign(M.newElement('control', m), { controlKind: 'dropdown', varName: 'kind', choices: ['A', 'B'], x: 220, y: 100, w: 80, h: 16 }));
    return M.normalize(p);
  };
  const read = (p) => { const r = GS.Export.inspectBedrockUi(p); const of = (re) => { const f = r.files.find((x) => re.test(x.path)); return f ? JSON.parse(f.text) : null; }, list = of(/menus\/main\.json$/); return { r, list, page: of(/menus\/main_type\.json$/) || list, form: JSON.parse(r.serverForm), yml: GS.Export.buildLive(p).menus[0].yml }; };
  for (const fit of [false, true]) {
    const plain = read(make(false, fit)), fill = read(make(true, fit)), t = JSON.stringify(fill.page), was = JSON.stringify(plain.page), way = fit ? 'full screen' : 'fixed';
    checked++;
    for (const x of [plain, fill]) if (!x.r.valid) fail(`typing ${way}: ` + x.r.errors.map((e) => e.msg).join('; '));
    checked++;
    // seen: 200 x 100 of 600 x 400, pulled both ways, no bar, and it starts where the form's text says
    if (!was.includes('"#travel":2,') || !was.includes('"#travel_y":3,') || !was.includes('"draggable":"both"') || was.includes('"contained"')) fail(`typing ${way}: the area must be pulled both ways`);
    // its two sliders only remember the place: nothing to see, nothing to touch, each with its own name
    const bars = [...was.matchAll(/"(slider_kz_\w+)":(\{"type":"slider".*?"rail_over":\{[^}]*\}\}\]\})/g)];
    if (new Set(bars.map((b) => b[1])).size !== 2 || bars.some((b) => !was.includes(`"source_control_name":"${b[1]}"`) || b[2].includes('texture') || !b[2].includes('"button_mappings":[]'))) fail(`typing ${way}: hidden sliders ` + bars.map((b) => b[1]));
    if (!was.includes("(('%.8s' * #form_text) - ('%.4s' * #form_text))") || !was.includes("(('%.13s' * #form_text) - ('%.9s' * #form_text))")) fail(`typing ${way}: where the area starts`);
    if (!/bedrock-bars: 2\n/.test(plain.yml) || !/bedrock-bar: \[0, 125, 500, 1, 0, 167\]/.test(plain.yml)) fail(`typing ${way}: places in the menu file ` + (plain.yml.match(/bedrock-bar.*/g) || []).join(' '));
    checked++;
    if (was.includes('custom_form') || plain.form.kz_fill_3.controls || /bedrock-(fill|inline)/.test(plain.yml)) fail(`typing ${way}: a page without it must stay a list of buttons`);
    checked++;
    if (/form_button|"#form_text","binding_name|form_btn_base/.test(t)) fail(`typing ${way}: something still reads the list of buttons`);
    if (t.split('box@common.text_edit_box').length !== 2 || !t.includes('"press_0@common.toggle"') || !/"type":"button","default_control":"default"[^\n]*?"to_button_id":"button\.submit_custom_form","mapping_type":"pressed"\}/.test(t) || !/bedrock-submit: 1\n/.test(fill.yml) || /bedrock-submit/.test(plain.yml) || (t.split('@common.toggle').length - 1) * 4 !== t.split('"mapping_type":"global","handle_select":false,"handle_deselect":true,"consume_event":false').length - 1) fail(`typing ${way}: field and buttons`);
    if (!/bedrock-fill: true/.test(fill.yml) || (fill.yml.match(/bedrock-inline: true/g) || []).length !== 1) fail(`typing ${way}: menu file`);
    checked++;
    const s = fill.form, ways = s.kz_screen.controls[0].server_form_factory.control_ids;
    if (s.third_party_server_screen.$screen_content !== 'server_form.kz_screen' || ways.long_form !== '@server_form.kz_form_router' || ways.custom_form !== '@server_form.kz_fill_router') fail(`typing ${way}: way in`);
    if (!s.kz_fill_3.controls.length || s.kz_fill_4.controls || !s.kz_fill_15 || s.kz_gui_forms_3.controls.length !== 1) fail(`typing ${way}: branches`);
    // until the field is touched the page is a list of buttons, with the field as one of them
    const l = JSON.stringify(fill.list);
    checked++;
    if (l.includes('custom_form') || l.includes('text_edit_box') || !l.includes('form_btn_base') || !l.includes('#kz_text')) fail(`typing ${way}: the page before typing`);
    // texts are read again when they come late; where a list stands is still read once
    checked++;
    for (const x of [l, t]) if (/"binding_name":"#(form_button_text|custom_text)","binding_condition":"once"/.test(x) || !x.includes('"#form_text"')) fail(`typing ${way}: texts read only once`);
    // and worked out again even while the button is still hidden
    for (const x of [l, t]) if (/"target_property_name":"#kz_text"\}/.test(x) || !/"target_property_name":"#kz_text","binding_condition":"always"/.test(x)) fail(`typing ${way}: a late text stays empty`);
    if (JSON.stringify(s.main_screen_content) !== JSON.stringify(plain.form.main_screen_content)) fail(`typing ${way}: the shared router must not change`);
  }
}

// Smooth pages: a vanilla item without a picture of ours is asked from the plugin (a block has none under textures/items)
{
  const make = (smooth) => { const p = M.newProject(), m = p.menus[0]; p.namespace = 'iconset'; p.settings.bedrockSmooth = smooth; m.elements.push(Object.assign(M.newElement('item', m), { item: 'minecraft:stone', x: 10, y: 10, w: 16, h: 16 })); return M.normalize(p); };
  const yml = (s) => GS.Export.buildLive(make(s)).menus[0].yml;
  checked++;
  if (!/item: "minecraft:stone"[\s\S]*?bedrock-slot: 0/.test(yml(true)) || /bedrock-slot:/.test(yml(false))) fail('smooth: item pictures come from the plugin');
}

if (UPDATE) console.log(`\nwrote ${written} snapshot file(s)`);
console.log(`\n${checked} checks, ${failures} failure(s)`);
process.exit(failures ? 1 : 0);
