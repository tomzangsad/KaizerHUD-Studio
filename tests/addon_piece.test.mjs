// Add-on pieces: a grid of pictures from an addon, exported without Studio or KaizerCore knowing what it shows.
//   node tests/addon_piece.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { loadStudio } from '../mcp-server/studio_export.mjs';

const { GS } = loadStudio();
const T = GS.Tiles, raw = JSON.parse(fs.readFileSync(new URL('../plugins/KaizerMarket/src/main/resources/kzpieces/candles.json', import.meta.url), 'utf8'));
const piece = T.check(raw);
assert.equal(piece.id, 'market_candles');

// what is not a piece is refused, with a reason
const bad = (change) => assert.throws(() => T.check(Object.assign(JSON.parse(JSON.stringify(raw)), change)));
bad({ kzpiece: undefined }); bad({ id: '../x' }); bad({ columns: 0 }); bad({ columns: 96, rows: 48 }); bad({ columns: 97 }); bad({ empty: 'zz' });
bad({ pictures: { '1a': raw.pictures.u0 }, empty: '1a' }); bad({ pictures: { u0: 'PHN2Zz4=' } }); bad({ pictures: { u0: raw.pictures.u0, a: raw.pictures.u0 } }); bad({ pictures: { 'u"': raw.pictures.u0 }, empty: 'u"' });

const make = (steady) => {
    const p = GS.Model.newProject();
    p.namespace = 'pieces';
    p.settings.bedrockSmooth = true;
    p.pieces[piece.id] = piece;
    const m = p.menus[0];
    Object.assign(m, { javaMode: 'hologram', width: 480, height: 270, bedrockFit: true, bedrockSteady: steady });
    m.elements.push(Object.assign(GS.Model.newElement('tiles', m), { piece: piece.id, tilesSource: '{market_candles}', x: 10, y: 10, w: 270, h: 90 }));
    m.elements.push(Object.assign(GS.Model.newElement('tiles', m), { piece: 'gone', x: 10, y: 120 }));
    return GS.Model.normalize(JSON.parse(JSON.stringify(p)));
};
const p = make(true), menu = p.menus[0];
assert.deepEqual(Object.keys(p.pieces), ['market_candles'], 'kept in the project');
assert.equal(GS.Fit.on(menu, p), true);
assert.equal(GS.Export.steadyWhy(menu, p), '');

// text -> cells, the rules of TilesData.java
const n = piece.columns * piece.rows;
assert.equal(T.cells(piece, '').join(''), 'u0'.repeat(n));
assert.equal(T.cells(piece, 'U1, d2\nzz').slice(0, 4).join(' '), 'u1 d2 u0 u0');
assert.equal(T.cells(piece, raw.sample).join(''), raw.sample);

// yaml: every code has its own character
const y = GS.Export.menuYaml(p, menu, () => [], null);
assert.ok(y.includes('tiles-source: "{market_candles}"') && y.includes('tiles-columns: 40') && y.includes('tiles-rows: 12') && y.includes('bedrock-parts: 6') && y.includes('tiles-empty: "u0"'));
const chars = [...y.matchAll(/"([a-z0-9]{2})": "\\u([0-9A-F]{4})"/g)];
assert.equal(chars.length, Object.keys(piece.pictures).length);
assert.equal(new Set(chars.map(c => c[2])).size, chars.length);
assert.equal(y.split('type: tiles').length - 1, 1, 'an element without its piece is left out');

const slots = GS.Export.bedrockSlots(menu, 'pieces'), tile = menu.elements[0];
// Bedrock: each cell cuts its own code out of the text, on the form and on the HUD
const out = GS.Export.bedrockUiFiles(p, () => 'textures/x', null, {});
for (const f of [`ui/pieces/menus/${menu.id}.json`, `ui/pieces/menus/${menu.id}_hud.json`]) {
    const page = out.files.find(x => x.path === f).text, cuts = [...page.matchAll(/'textures\/pieces_gui\/piece_market_candles\/' \+ \(\('%\.(\d+)s' \* #s\) - \('%\.(\d+)s' \* #s\)\)/g)];
    assert.equal(cuts.length, n);
    // six strips of two rows, each with a form button of its own
    const strip = raw.columns * T.partRows(piece) * 2;
    assert.equal(cuts.map((c, i) => (T.HEAD + raw.sample.slice(Math.floor(i * 2 / strip) * strip)).slice(+c[2], +c[1])).join(''), raw.sample);
    for (let i = 0; i < 6; i++) assert.ok(page.includes('kzs' + String(slots.get(T.partId(tile.id, i))).padStart(2, '0') + '|'));
}
const files = T.bedrockFiles(p);
assert.equal(files.length, Object.keys(piece.pictures).length);
assert.ok(files.every(f => /^textures\/pieces_gui\/piece_market_candles\/[a-z0-9]+\.png$/.test(f.path)));

// a boss bar's name holds 256 characters: "KZHSkzs05|" + the text, and 3 from Geyser
assert.ok(3 + 10 + T.HEAD.length + T.PART_CHARS <= 256 && raw.columns * T.partRows(piece) * 2 <= T.PART_CHARS);
// rows are cut alike on both sides, whatever the piece
for (let rows = 1; rows <= 48; rows++) for (const columns of [1, 7, 40, 77, 96]) { const x = { rows, columns, empty: 'a0' }, k = T.parts(x), r = T.partRows(x); assert.equal(Math.floor((rows + k - 1) / k), r); assert.ok(r * columns * 2 <= T.PART_CHARS); }

const java = fs.readFileSync(new URL('../plugins/KaizerCore/src/kz/kaizercore/TilesData.java', import.meta.url), 'utf8');
assert.ok(java.includes(`HEAD = "${T.HEAD}"`) && java.includes("BACK = '\\uF8FF'") && java.includes('ROW_PX = 10'));
// the addon the app puts into exports (ui/addons) is the one of this source, and the Stock Market set has its pieces
{
    const { default: fsx } = await import('node:fs'), { inflateRawSync } = await import('node:zlib');
    const at = (p) => new URL('../' + p, import.meta.url), jar = fsx.readFileSync(at('ui/addons/KaizerMarket.jar')), files = {};
    for (let i = jar.readUInt32LE(jar.lastIndexOf(Buffer.from('PK\x05\x06', 'latin1')) + 16); jar.readUInt32LE(i) === 0x02014b50;) {
        const how = jar.readUInt16LE(i + 10), size = jar.readUInt32LE(i + 20), n = jar.readUInt16LE(i + 28), skip = jar.readUInt16LE(i + 30) + jar.readUInt16LE(i + 32), from = jar.readUInt32LE(i + 42), name = jar.toString('utf8', i + 46, i + 46 + n);
        const start = from + 30 + jar.readUInt16LE(from + 26) + jar.readUInt16LE(from + 28), raw = jar.subarray(start, start + size);
        files[name] = how ? inflateRawSync(raw) : raw;
        i += 46 + n + skip;
    }
    const text = (p) => fsx.readFileSync(at(p), 'utf8').replace(/\r\n/g, '\n'), version = /<artifactId>KaizerMarket<\/artifactId>\s*<version>([^<]+)/.exec(text('plugins/KaizerMarket/pom.xml'))[1];
    assert.ok(files['addon.yml'].toString().includes(`version: "${version}"`), 'ui/addons/KaizerMarket.jar is version ' + version);
    const set = JSON.parse(text('ui/templates/sets/kaizer_stockmarket.json'));
    for (const n of ['candles', 'curve']) {
        const own = text(`plugins/KaizerMarket/src/main/resources/kzpieces/${n}.json`);
        assert.equal(files[`kzpieces/${n}.json`].toString().replace(/\r\n/g, '\n'), own, n + ' in the jar');
        assert.deepEqual(set.pieces[JSON.parse(own).id].pictures, JSON.parse(own).pictures, n + ' in the set');
    }
}

console.log('addon_piece OK', files.length, 'pictures');
