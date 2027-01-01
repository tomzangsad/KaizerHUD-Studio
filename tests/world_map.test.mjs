// The big map on Bedrock: rows of coloured strips that are dragged on the player's device (gs_worldmap.js).
//   node tests/world_map.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { loadStudio } from '../mcp-server/studio_export.mjs';

const { GS } = loadStudio();
const W = GS.WorldMap;
const make = (smooth, map = {}, more) => {
    const p = GS.Model.newProject(), m = p.menus[0];
    p.namespace = 'mapset';
    p.settings.bedrockSmooth = smooth;
    Object.assign(m, { width: 640, height: 360, javaMode: 'hologram' });
    m.motion.open = 'rise';
    const add = (type, o) => { const e = Object.assign(GS.Model.newElement(type, m), o); m.elements.push(e); return e; };
    add('button', { x: 4, y: 4, w: 40, h: 16, label: 'Out', actions: ['map:out'] });
    add('map', { x: 132, y: 28, w: 376, h: 324, mapMode: 'world', mapWorld: '{world}', mapBlocksPerCell: 4, ...map });
    if (more) more(add);
    return GS.Model.normalize(p);
};
const ui = (p) => { const r = GS.Export.inspectBedrockUi(p); assert.ok(r.valid, r.errors.map(e => e.msg).join('; ')); return Object.fromEntries(r.files.map(f => [f.path.split('/').pop(), f.text])); };
const yaml = (p) => GS.Export.menuYaml(p, p.menus[0], () => [{ cp: 0xE000, ascent: 0, x: 0, y: 0, w: 1, h: 1 }], null);
const num = (y, key) => { const m = new RegExp(`${key}: (\\d+)`).exec(y); return m ? +m[1] : null; };

// without Smooth pages, and with the older map chosen, nothing is new
for (const p of [make(false), make(true, { mapBedrock: 0 })]) {
    const y = yaml(p), t = ui(p)['main.json'];
    assert.ok(!/map-cols|bedrock-parts/.test(y) && num(y, 'bedrock-slots') === 2);
    assert.ok(t.includes('map_cell') && !t.includes('pull_'));
    assert.equal(W.maps(p).length, 0);
}

// with them: one sheet of land. A form button for the arrow, one per row of the sheet, one per row of the coarse land around
const p = make(true), y = yaml(p), files = ui(p), grid = p.menus[0].elements[1].mapGrid;
assert.ok(grid.rows === 256 && grid.cols % 2 === 0 && grid.farRows % 2 === 0 && grid.farCols % 2 === 0);
const spots = W.spots(grid), labels = W.LABELS || 0, all1 = 1 + grid.rows + grid.farRows + spots.length + labels;
// the spots lie on the coarse land outside the sheet, the server knows where
assert.ok(spots.length > 12 && spots.every(([x, z]) => (Math.abs(x) > grid.cols / 2 || Math.abs(z) > grid.rows / 2) && Math.abs(x) < grid.farCols * 2 && Math.abs(z) < grid.farRows * 2));
assert.deepEqual(/map-spots: \[([^\]]+)\]/.exec(y)[1].split(', ').map(Number), [...spots].flatMap(s => [...s]));
assert.equal(num(y, 'bedrock-parts'), all1);
assert.equal(num(y, 'bedrock-slots'), all1 + 1);
for (const [k, v] of [['map-cols', grid.cols], ['map-far-cols', grid.farCols], ['map-far-rows', grid.farRows], ['map-page', W.PAGE], ['map-zooms', 2], ['map-short', grid.short]]) assert.equal(num(y, k), v, k);
const find = (o, key) => { if (!o || typeof o !== 'object') return null; for (const [k, v] of Object.entries(o)) { if (k.startsWith(key)) return v; const x = find(v, key); if (x) return x; } return null; };
const doc = JSON.parse(files['main.json']), box = find(doc.menu, 'map_'), lands = Object.fromEntries(['a', 'b'].map(z => [z, Object.entries(doc).find(([k]) => k.startsWith('land_') && k.endsWith('_' + z))[1]]));
// a sheet as its rows say it: where it lies, how large it is, its cells
const rowOf = (pull, name) => { const b = pull.controls.find(c => c[name])[name], [k, l] = Object.entries(b.controls[0])[0]; return { x: b.offset[0], y: b.offset[1], k, i: l.collection_index, row: l.$row, scale: l.$scale }; };
const sheetOf = (pull, name, rows, cols) => { const a = rowOf(pull, name + 0), c = a.scale * W.UNIT, z = rowOf(pull, name + (rows - 1)); assert.ok(Math.abs(z.y - a.y - (rows - 1) * c) < c * 0.3, 'rows lie under each other'); return { cell: c, offset: [a.x, a.y + 4 * a.scale - c / 2], size: [cols * c, (z.y - a.y) * rows / (rows - 1)], first: a.i, scale: a.scale }; };
for (const [z, land] of Object.entries(lands)) {
    const t = JSON.stringify(land), pull = find(land, 'pull_') || find(land, 'still_'), sheet = sheetOf(pull, 'n_r', grid.rows, grid.cols), far = sheetOf(pull, 'n_rf', grid.farRows, grid.farCols), cell = sheet.cell;
    // the whole sheet does not move, larger it is pulled; the game's own limit only allows right and down
    assert.equal(t.includes('"draggable":"both"'), z !== 'a');
    assert.ok(!t.includes('contained') && !t.includes('map_cell'));
    // the same rows in every size, each its own form button
    for (const r of [0, 1, 99, 100, grid.rows - 1]) for (const t of ['r', 'u']) { const row = rowOf(pull, 'n_' + t + r); assert.equal(row.i, r + 2); assert.equal(row.row, `(#form_button_text - 'kzs${String(r + 2).padStart(2, '0')}|')`); assert.equal(row.k, `${t}@kz_mapset_common.map_row`); }
    assert.equal(pull.controls.length, (grid.rows + grid.farRows) * 2 + 1 + (z === 'a' ? 0 : spots.length) + labels);
    if (z !== 'a') { const b = find(pull, 'n_s3'), at = [0, 1].map(i => (b.offset[i] + b.size[i] / 2 - find(pull, 'n_player').offset[i] - find(pull, 'n_player').size[i] / 2) / cell); assert.equal(b.controls[0].s3.collection_index, 2 + grid.rows + grid.farRows + 3); [0, 1].forEach(i => assert.ok(Math.abs(at[i] - spots[3][i]) < 1, 'spot at ' + at)); }
    assert.ok(Math.abs(rowOf(pull, 'n_u5').x - rowOf(pull, 'n_r5').x - cell / 2) < 0.02, 'the lower row lies two pixels of the letters further right');
    assert.equal(far.first, 2 + grid.rows);
    // zoomed out the sheet fills the window and little more; every size is twice the one before
    if (z === 'a') assert.ok(sheet.size[0] >= box.size[0] && sheet.size[1] >= box.size[1] * 0.999 && sheet.size[1] < box.size[1] * 1.1, sheet.size + ' in ' + box.size);
    assert.ok(Math.abs(cell / sheetOf(find(lands.a, 'still_'), 'n_r', grid.rows, grid.cols).cell - W.ZOOMS[z]) < 0.02);
    // coarse and sharp land lie on each other: the middle of both is the same point, and the player's cell begins there
    const mid = (o) => [0, 1].map(i => o.offset[i] + o.size[i] / 2), player = find(pull, 'n_player'), m = mid(sheet);
    mid(far).forEach((v, i) => assert.ok(Math.abs(v - m[i]) < 0.6, 'one land: ' + mid(far) + ' / ' + m));
    [0, 1].forEach(i => { assert.ok(Math.abs(player.offset[i] + player.size[i] / 2 - m[i] - cell / 2) < 0.6); assert.ok(Math.abs(pull.offset[i] + player.offset[i] + player.size[i] / 2 - 1) < 0.05, 'the player stands in the middle of the window'); });
    assert.ok(Math.abs(far.scale / sheet.scale - W.FAR) < 0.02 && far.size[0] > sheet.size[0] * 1.5);
}
// which size is built: the form's title says it ("main~a|"); a title without one shows the medium size
const form = JSON.stringify(JSON.parse(GS.Export.inspectBedrockUi(p).serverForm)), slug = /land@\$kz_land_(\w+)"/.exec(files['main.json'])[1];
assert.ok(!doc.screen && !files['main.json'].includes('"factory"'));
const pages = [...form.matchAll(/\(#kz_title - '(kz:mapset:main[^']*)'\) = #kz_title\)\)[^"]*"[^}]*\}/g)].map(m => m[1]);
assert.deepEqual([...new Set(pages)].sort(), ['kz:mapset:main|', 'kz:mapset:main~a|', 'kz:mapset:main~b|']);
for (const z of ['a', 'b']) {
    assert.equal(doc['screen_' + z]['$kz_land_' + slug], `${doc.namespace}.land_${slug}_${z}`);
    assert.ok(form.includes(`"@${doc.namespace}.screen_${z}"`));
}
// what the rows share
const common = JSON.parse(files['common.json']);
assert.ok(JSON.stringify(common.map_row).includes('"source_property_name":"$row"') && common.map_row.type === 'label');

// a map under a page that fills the screen fills all of it, whatever its shape; its cells keep their size
const full = make(true, { x: 0, y: 0, w: 480, h: 270 });
Object.assign(full.menus[0], { width: 480, height: 270, bedrockFit: true, fullscreen: true });
full.menus[0].elements.reverse();
assert.equal(GS.Fit.why(full.menus[0], full), '');
const fd = JSON.parse(ui(full)['main.json']), land = fd.screen_a.controls.find(c => c.land).land;
assert.ok(!JSON.stringify(fd).includes('kz_land') && !Object.keys(fd).some(k => k.startsWith('land_')), 'the land is part of the screen itself');
assert.equal(land.size.join(), '140%,140%');
assert.ok(land.anchor_from === 'center' && !JSON.stringify(fd.menu).includes('kz_land'));
const fg = W.grid(full.menus[0].elements[0], true), whole = sheetOf(find(land, 'still_'), 'n_r', fg.rows, fg.cols);
assert.ok(whole.size[1] > 360 && whole.size[1] < 380 && whole.size[0] > 640, 'the whole sheet fits a screen of 640 x 360 units: ' + whole.size);
assert.ok(fd.screen_a.controls.at(-1)[Object.keys(fd.screen_a.controls.at(-1))[0]].layer > land.layer);
full.menus[0].elements.reverse();   // a map over other things is no ground
assert.notEqual(GS.Fit.why(full.menus[0], full), '');

// strips: one text of strips covers the row without a gap, together with the copy two pixels to the right, even when a bit is lost to the screen's pixels
const cells = [3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 0, 5, 5, 639, 639, 639, 7];
const letters = [];
for (let c = 0; c < cells.length;) {
    let end = c + 1;
    while (end < cells.length && cells[end] === cells[c]) end++;
    let len = end - c;
    for (; len >= 4; len -= 4) letters.push(cells[c] * 2 + 1);
    for (; len > 0; len--) letters.push(cells[c] * 2);
    c = end;
}
const line = new Array(cells.length * W.UNIT).fill(null);
let x = 0;
for (const n of letters) {
    const s = W.strip(n);
    assert.ok(s.x + s.w <= W.SQUARE * 16 && (s.x % W.SQUARE) + s.w <= W.SQUARE && s.page < W.PAGE + W.PAGES);
    for (let i = 0; i < s.w; i++) line[x + i] = n >> 1;
    x += s.w + 1;   // the game starts the next letter one pixel after this one
}
assert.equal(x, line.length);
const want = cells.flatMap(c => new Array(W.UNIT).fill(c)), under = new Array(line.length + 2).fill(null);
line.forEach((v, i) => { under[i + 2] = v; });
want.forEach((c, i) => { if (line[i] === null) assert.ok(under[i] === c && under[i + 1] !== null || i === want.length - 1, 'gap at ' + i); else assert.equal(line[i], c); });

// colours: as many as fit on the pages, and the same numbers in KaizerCore
const java = fs.readFileSync(new URL('../plugins/KaizerCore/src/kz/kaizercore/BedrockMapText.java', import.meta.url), 'utf8');
assert.deepEqual([.../PINS = \{([^}]*)\}/.exec(java)[1].matchAll(/0x([0-9A-F]{6})/g)].map(m => '#' + m[1].toLowerCase()), [...W.PINS]);
assert.equal(+/int PIN = (\d+)/.exec(java)[1], W.PIN);
// moved by buttons: the same sheet, but nothing on it is dragged, and KaizerCore hears about it
{
    const q = make(true, { mapMove: 'buttons' }), menu = yaml(q), t = ui(q)['main.json'];
    assert.ok(!t.includes('pull_') && t.includes('still_') && /^ {4}map-drag: false$/m.test(menu), 'moved by buttons');
    assert.ok(!y.includes('map-drag'), 'dragged is what KaizerCore does anyway');
}
// a list that is only there under a condition takes its bar along: everything of it hangs on the area's own form button
{
    const q = make(true, {}, (add) => {
        const a = add('scroll_area', { x: 5, y: 42, w: 116, h: 110, scrollMode: 'vertical', contentW: 116, contentH: 220, visibility: [{ papi: '{toggle:open}', op: '==', value: 'true', invert: false }] });
        add('scroll_area', { x: 5, y: 200, w: 116, h: 110, scrollMode: 'vertical', contentW: 116, contentH: 220 });
        add('button', { x: 5, y: 42, w: 80, h: 20, label: 'In it', scrollGroup: a.id, actions: ['close'] });
    });
    const d = JSON.parse(ui(q)['main.json']), some = [];
    const walk = (o) => { if (o && typeof o === 'object') for (const [k, v] of Object.entries(o)) { if (k.startsWith('scroll_')) some.push(v); walk(v); } };
    walk(d.menu);
    assert.equal(some.length, 2);
    const [tied, free] = some, keys = (c) => c.controls.map(x => Object.keys(x)[0]), slot = /type: scroll_area[\s\S]*?bedrock-slot: (\d+)/.exec(yaml(q))[1];
    assert.ok(/^when_/.test(keys(tied)[0]) && /^all_/.test(keys(tied)[1]) && keys(tied).length === 2 && !JSON.stringify(free).includes('gate_'));
    const all2 = Object.values(tied.controls[1])[0], gate = Object.values(Object.values(tied.controls[0])[0].controls[0])[0];
    assert.ok(all2.visible === false && all2.controls.some(c => Object.keys(c)[0].startsWith('rail_')) && gate.collection_index === +slot && JSON.stringify(gate).includes(`kzs${slot.padStart(2, '0')}|`));
}
const all = W.colours(new Array(62).fill(0x808080), '#101010');
const renderer = fs.readFileSync(new URL('../plugins/KaizerCore/src/kz/kaizercore/MapRenderer.java', import.meta.url), 'utf8');
assert.deepEqual([.../SOFT = (\{\{.*?\}\});/.exec(renderer)[1].matchAll(/\{(\d+), 0x([0-9A-F]{6})\}/g)].map(m => [m[1], parseInt(m[2], 16)]), Object.entries(W.SOFT).map(e => [...e]));
assert.deepEqual(/ LIGHT = \{([^}]*)\}/.exec(renderer)[1].split(', ').map(Number), [...W.LIGHT]);
assert.deepEqual([.../ WATER = \{([^}]*)\}/.exec(renderer)[1].matchAll(/0x([0-9A-F]{6})/g)].map(m => parseInt(m[1], 16)), [...W.WATER]);
assert.equal(all.length, W.PIN + W.PINS.length);
assert.ok(all.length * 2 <= W.PAGES * 256);

console.log('world map: ok');
