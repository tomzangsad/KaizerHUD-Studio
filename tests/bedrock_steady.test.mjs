// A hologram page with "Stay on the screen while buttons are pressed": the form page once more on the Bedrock HUD.
//   node tests/bedrock_steady.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { loadStudio } from '../mcp-server/studio_export.mjs';

const { GS } = loadStudio();
GS.Items = GS.Items || { isDynamic: (id) => /^market:/.test(id), bedrockTexture: () => null };
const make = (steady, more, smooth = true) => {
    const p = GS.Model.newProject();
    p.namespace = 'steady';
    p.settings.bedrockSmooth = smooth;
    const m = p.menus[0];
    Object.assign(m, { javaMode: 'hologram', width: 480, height: 270, fullscreen: true, bedrockFit: true, bedrockBackdrop: true, backdropAlpha: 1, bedrockSteady: steady });
    const add = (type, o) => { const e = Object.assign(GS.Model.newElement(type, m), o); m.elements.push(e); return e; };
    add('button', { x: 10, y: 10, w: 60, h: 20, label: 'Buy', actions: ['market:buy'] });
    add('text', { x: 90, y: 10, w: 80, h: 10, text: 'Price {market_price}' });
    add('text', { x: 90, y: 30, w: 80, h: 10, text: 'Market', font: 'big' });
    add('item', { x: 10, y: 60, w: 16, h: 16, item: 'market:selected' });
    add('chart', { x: 184, y: 72, w: 278, h: 90, chartColumns: 46 });
    if (more) more(add);
    return p;
};
const ui = (p) => GS.Export.bedrockUiFiles(p, () => 'textures/x', null, {});
const yaml = (p) => GS.Export.menuYaml(p, p.menus[0], () => [{ cp: 0xE000, ascent: 0, x: 0, y: 0, w: 1, h: 1 }], null);

// off: a form as before
const on = make(true), off = JSON.parse(JSON.stringify(on));
off.menus[0].bedrockSteady = false;
const offUi = ui(off);
assert.equal(offUi.hudScreenJson, null);
assert.ok(!/bedrock-(steady|touch|dynamic)/.test(yaml(off)));

const out = ui(on), y = yaml(on), menu = on.menus[0], id = GS.Export.steadyId('steady', menu.id), touch = GS.Export.touchMarker('steady', menu.id);
const file = (path) => { const f = out.files.find(x => x.path === path); assert.ok(f, path); assert.ok(JSON.parse(out.defsJson).ui_defs.includes(path), path + ' in _ui_defs'); return f.text; };
assert.match(id, /^[0-9A-Z]{4}$/);
assert.ok(y.includes(`bedrock-steady: "${id}"`) && y.includes(`bedrock-touch-title: "${touch}"`));
assert.ok(!y.includes('bedrock-dynamic'));
assert.ok(out.hudScreenJson.includes('kz_bhud_steady_root@kz_bhud_steady.root') && !out.hudScreenJson.includes('kz_bhud.root'));

// the form page itself is the same with and without
assert.equal(file(`ui/steady/menus/${menu.id}.json`), offUi.files.find(x => x.path === `ui/steady/menus/${menu.id}.json`).text);

// the HUD page: no word of a form is left, every bar is one further than its slot
const hud = file(`ui/steady/menus/${menu.id}_hud.json`), slots = GS.Export.bedrockSlots(menu, 'steady');
assert.ok(!/form_button|form_buttons|form_btn_base|hover_control|"once"/.test(hud), 'form words in the HUD page');
assert.deepEqual([...new Set([...hud.matchAll(/"collection_index": ?(\d+)/g)].map(m => +m[1]))].sort((a, b) => a - b), [...slots.values()].map(n => n + 1).sort((a, b) => a - b));
assert.ok(hud.includes(`KZHP${id}`) && hud.includes('MinecraftTen'));

// the client's sums on the names KaizerCore writes
const calc = (expr, vars) => {
    let m;
    if ((m = expr.match(/^\('%\.(\d+)s' \* (#\w+)\)$/))) return vars[m[2]].slice(0, +m[1]);
    if ((m = expr.match(/^\((#\w+) - (#\w+)\)$/))) return vars[m[1]].split(vars[m[2]]).join('');
    if ((m = expr.match(/^\(not \(\((#\w+) - '([^']+)'\) = #\w+\)\)$/))) return vars[m[1]].includes(m[2]);
    if ((m = expr.match(/^\((#\w+) = '([^']+)'\)$/))) return vars[m[1]] === m[2];
    return undefined;
};
const run = (bindings, bar) => { const v = { '#bossName': '???' + bar }; bindings.forEach(b => { if (b.source_property_name) v[b.target_property_name] = calc(b.source_property_name, v); }); return v; };
const controls = [];
(function walk(v) { if (!v || typeof v !== 'object') return; if (Array.isArray(v)) return v.forEach(walk); if (v.bindings) controls.push(v); Object.values(v).forEach(walk); })(JSON.parse(hud));
const shown = controls.find(c => c.visible === false);
assert.equal(run(shown.bindings, 'KZHP' + id)['#visible'], true);
assert.equal(run(shown.bindings, 'KZHPZZZZ')['#visible'], false);
const mark = (i) => 'KZHSkzs' + String(i).padStart(2, '0') + '|', of = (type) => slots.get(menu.elements.find(e => e.type === type && slots.has(e.id)).id);
const label = controls.find(c => c.text === '#kz_text' && JSON.stringify(c).length && run(c.bindings, mark(of('text')) + 'Price 5')['#kz_text'] === 'Price 5');
assert.ok(label, 'a text');
const pic = controls.find(c => c.bindings.some(b => b.target_property_name === '#texture') && c.bindings.some(b => b.target_property_name === '#hd'));
assert.equal(run(pic.bindings, mark(of('item')) + 'textures/items/diamond')['#texture'], 'textures/items/diamond');
const chart = controls.find(c => c.bindings.some(b => b.target_property_name === '#s'));
assert.equal(run(chart.bindings, mark(of('chart')) + 'kzc1|a07b12')['#s'], 'kzc1|a07b12');
assert.equal(chart.controls.length, 46);
// what shows or hides a control is read while it is hidden
controls.forEach(c => { if (c.bindings.some(b => b.target_property_name === '#visible')) c.bindings.forEach(b => assert.equal(b.binding_condition, 'always')); });

// the form that takes the clicks: buttons, and nothing to look at
const click = file(`ui/steady/menus/${menu.id}_touch.json`);
assert.equal(click.split('.form_btn_base').length - 1, 1);
assert.ok(!/"label"|texture|chart|backdrop|MinecraftTen/.test(click));
assert.ok(out.serverFormJson.includes(touch));
assert.ok(!touch.includes(`kz:steady:${menu.id}|`), 'the form page does not answer to it');

// the same words on both sides
const java = fs.readFileSync(new URL('../plugins/KaizerCore/src/kz/kaizercore/BedrockHudMenus.java', import.meta.url), 'utf8');
assert.ok(java.includes('WIRE_PAGE = "KZHP", WIRE_SLOT = "KZHS"'));

// a page that cannot stay is a form, and says why
for (const p of [make(true, add => add('map', { x: 0, y: 100 })), make(true, null, false)]) {
    assert.ok(GS.Export.steadyWhy(p.menus[0], p));
    assert.equal(ui(p).hudScreenJson, null);
    assert.ok(!yaml(p).includes('bedrock-steady'));
}
console.log('bedrock_steady OK');
