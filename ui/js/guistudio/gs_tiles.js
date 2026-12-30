/* ========================================
   GUI Studio: add-on pieces

   A piece is a grid of pictures that an addon brings along: a candle chart, a calendar, a board, a gauge (a grid of
   one cell). The addon also gives a placeholder whose text says which picture is in which cell. Neither KaizerCore nor
   Studio knows what the piece shows, so a new kind of piece needs no update of either.

   The file (.json, or kzpieces/*.json inside the addon's .jar):
     { "kzpiece": 1, "id": "market_candles", "name": "Candle chart", "columns": 18, "rows": 6, "size": [270, 90],
       "source": "{market_candles}", "empty": "u0", "sample": "u0u4…", "pictures": { "u0": "<png, base64>", … } }
   A code is 1-3 small letters or digits, starts with a letter, and all codes of a piece are equally long.
   The text is one code per cell, row by row from the top left. KaizerCore's side is TilesData.java.
   ======================================== */
(function () {
    'use strict';
    const GS = window.GS = window.GS || {};

    const HEAD = 'kzt1|', FONT = 'kz_tiles', FIRST = 0xE000, BACK = 0xF8FF, ROW_PX = 10;
    const MAX = { columns: 96, rows: 48, cells: 1200, pictures: 512, bytes: 3 * 1024 * 1024 };
    const PNG = 'iVBORw0KGgo';
    /** Codes that fit into one form button: on a page that stays on the screen that is a boss bar's name (gs_steady.js) */
    const PART_CHARS = 230;

    const int = (v) => (Number.isInteger(+v) ? +v : NaN);
    const need = (ok, msg) => { if (!ok) throw new Error(msg); };

    /** Checks a piece and keeps only what belongs to it */
    function check(o) {
        need(o && typeof o === 'object' && o.kzpiece === 1, 'this is not an add-on piece ("kzpiece": 1 is missing)');
        const id = String(o.id || '').toLowerCase();
        need(/^[a-z0-9_]{1,40}$/.test(id), 'the piece needs an id of small letters, digits and _');
        const columns = int(o.columns), rows = int(o.rows);
        need(columns >= 1 && columns <= MAX.columns && rows >= 1 && rows <= MAX.rows && columns * rows <= MAX.cells, `"${id}": at most ${MAX.columns} columns, ${MAX.rows} rows and ${MAX.cells} cells`);
        const codes = Object.keys(o.pictures || {}), empty = String(o.empty || '');
        need(codes.length >= 1 && codes.length <= MAX.pictures, `"${id}": 1 to ${MAX.pictures} pictures`);
        need(codes.includes(empty), `"${id}": "empty" must be the code of one of its pictures`);
        need(codes.every(c => /^[a-z][a-z0-9]{0,2}$/.test(c) && c.length === empty.length), `"${id}": codes are 1-3 small letters or digits, start with a letter, and are equally long`);
        need(columns * empty.length <= PART_CHARS, `"${id}": a row is too long (columns x code length: at most ${PART_CHARS})`);
        let bytes = 0;
        const pictures = {};
        codes.forEach(c => {
            const b = String(o.pictures[c]).replace(/^data:image\/png;base64,/, '');
            need(b.startsWith(PNG) && /^[A-Za-z0-9+/]+=*$/.test(b), `"${id}": picture "${c}" is not a PNG`);
            bytes += b.length;
            pictures[c] = b;
        });
        need(bytes <= MAX.bytes, `"${id}": the pictures are too big (at most 3 MB together)`);
        const side = (v, d) => Math.max(8, Math.min(960, int(v) || d));
        return {
            id, name: String(o.name || id).slice(0, 60), columns, rows, empty,
            size: [side((o.size || [])[0], columns * 12), side((o.size || [])[1], rows * 12)],
            source: String(o.source || '').slice(0, 200), sample: String(o.sample || '').slice(0, 4000), pictures
        };
    }

    /** The pieces in a file: a .json, or an addon's .jar */
    async function readFile(file) {
        if (!/\.(jar|zip)$/i.test(file.name)) return [check(JSON.parse(await file.text()))];
        const list = (await GS.Items.zipEntries(file)).filter(e => /^kzpieces\/[^/]+\.json$/.test(e.name)), out = [];
        for (const e of list) out.push(check(JSON.parse(await (await e.read()).text())));
        need(out.length, 'this addon brings no pieces (kzpieces/*.json)');
        return out;
    }

    const pieceOf = (p, e) => ((p && p.pieces) || {})[e.piece] || null;
    const shown = (p) => (p.menus || []).flatMap(m => m.elements.filter(e => e.type === 'tiles' && !e.hidden && pieceOf(p, e)));
    const used = (p) => [...new Set(shown(p).map(e => e.piece))].sort().map(id => p.pieces[id]);

    /** Rows of the piece in each of its form buttons */
    const partRows = (piece) => { const n = Math.ceil(piece.rows / Math.floor(PART_CHARS / (piece.columns * piece.empty.length))); return Math.ceil(piece.rows / n); };
    const parts = (piece) => Math.ceil(piece.rows / partRows(piece));
    /** Tells every element how many form buttons it fills, before slots are given out */
    function prepare(p) { (p.menus || []).forEach(m => m.elements.forEach(e => { if (e.type === 'tiles') { const x = pieceOf(p, e); e.tilesParts = x ? parts(x) : 1; } })); }
    const partId = (id, i) => (i ? `${id}#${i}` : id);
    /** The element as one element per form button: strips below each other */
    function split(p, e) {
        const x = pieceOf(p, e), n = x ? parts(x) : 1, r = x ? partRows(x) : 1;
        if (n < 2) return [e];
        return Array.from({ length: n }, (_, i) => { const from = i * r, to = Math.min(x.rows, from + r); return Object.assign({}, e, { id: partId(e.id, i), partOf: e.id, partRows: [from, to], y: e.y + e.h * from / x.rows, h: e.h * (to - from) / x.rows }); });
    }

    /** Pieces of a loaded project: broken ones are left out */
    function normalizeProject(p) {
        const out = {};
        Object.values(p.pieces && typeof p.pieces === 'object' ? p.pieces : {}).forEach(o => { try { const c = check(Object.assign({ kzpiece: 1 }, o)); out[c.id] = c; } catch (e) { /* not one */ } });
        p.pieces = out;
    }
    function normalize(e) {
        e.piece = String(e.piece || '');
        e.tilesSource = String(e.tilesSource == null ? '' : e.tilesSource);
        return e;
    }

    /** text -> one code per cell; the same rules as TilesData.java */
    function cells(piece, text) {
        const s = String(text || '').toLowerCase().replace(/[^a-z0-9]/g, ''), n = piece.empty.length, out = [];
        for (let i = 0; i < piece.columns * piece.rows; i++) {
            const c = s.slice(i * n, i * n + n);
            out.push(piece.pictures[c] ? c : piece.empty);
        }
        return out;
    }

    /* ───────────── canvas ───────────── */

    const loaded = new Map();
    /** A picture as soon as it is there; `later` runs when it has come */
    function image(b64, later) {
        let im = loaded.get(b64);
        if (!im) {
            im = new Image();
            im.src = 'data:image/png;base64,' + b64;
            loaded.set(b64, im);
        }
        if (im.complete && im.naturalWidth) return im;
        if (later) im.addEventListener('load', later, { once: true });
        return null;
    }

    /** Draws the piece; false = pictures are still on their way (`later` is called) */
    function draw(g, piece, text, x, y, w, h, later) {
        let all = true;
        const cw = w / piece.columns, ch = h / piece.rows;
        g.imageSmoothingEnabled = false;
        cells(piece, /[{%]/.test(String(text || '')) || !text ? piece.sample : text).forEach((c, i) => {
            const im = image(piece.pictures[c], later);
            if (!im) { all = false; return; }
            const x0 = Math.round(x + (i % piece.columns) * cw), y0 = Math.round(y + Math.floor(i / piece.columns) * ch);
            g.drawImage(im, x0, y0, Math.round(x + (i % piece.columns + 1) * cw) - x0, Math.round(y + (Math.floor(i / piece.columns) + 1) * ch) - y0);
        });
        return all;
    }

    /* ───────────── Bedrock ───────────── */

    const folder = (ns, piece) => `textures/${ns}_gui/piece_${piece.id}`;

    /** The form control: one panel reads the text of the slot, every cell cuts its own code out of it. strip: its rows [from, to) */
    function bedrock(piece, slot, pos, ns, collectionText, slotMarker, strip) {
        const rows = strip ? strip[1] - strip[0] : piece.rows, n = piece.empty.length, dir = folder(ns, piece), w = 100 / piece.columns, h = 100 / rows, r = (v) => +v.toFixed(4);
        const list = Array.from({ length: piece.columns * rows }, (_, i) => {
            const s = HEAD.length + n * i;
            return { [`c${i}`]: {
                type: 'image', texture: `${dir}/${piece.empty}`, keep_ratio: false, bilinear: false, anchor_from: 'top_left', anchor_to: 'top_left',
                offset: [`${r((i % piece.columns) * w)}%`, `${r(Math.floor(i / piece.columns) * h)}%`], size: [`${r(w)}%`, `${r(h)}%`],
                bindings: [{ binding_type: 'view', binding_condition: 'always_when_visible', source_control_name: 'kztp', resolve_ancestor_scope: true,
                    source_property_name: `('${dir}/' + (('%.${s + n}s' * #s) - ('%.${s}s' * #s)))`, target_property_name: '#texture' }]
            } };
        });
        return { type: 'panel', ...pos, controls: [{ kztp: {
            type: 'panel', size: ['100%', '100%'], anchor_from: 'top_left', anchor_to: 'top_left',
            bindings: [collectionText, { binding_type: 'view', binding_condition: 'always_when_visible', source_property_name: `(#form_button_text - '${slotMarker}')`, target_property_name: '#s' }],
            controls: list
        } }] };
    }

    const bedrockFiles = (p) => used(p).flatMap(piece => Object.entries(piece.pictures).map(([c, b]) => ({ path: `${folder(p.namespace, piece)}/${c}.png`, base64: b })));

    /* ───────────── Java ───────────── */

    /** Width of a cell in the font; small when there are many, so the pictures stay small too */
    const cellPx = (piece) => Math.max(4, Math.min(10, Math.floor(400 / piece.columns)));

    /** Which character is which picture: { piece id: { code: character } } */
    function glyphs(p) {
        const out = {};
        let next = FIRST;
        used(p).forEach(piece => {
            out[piece.id] = {};
            Object.keys(piece.pictures).sort().forEach(c => { out[piece.id][c] = String.fromCodePoint(next++); });
        });
        need(next <= BACK, 'too many pictures in the add-on pieces of this project');
        return out;
    }

    /** One picture for the font: its shape is cell width x row height, its last column is never quite clear */
    async function glyphPng(b64, cw) {
        const im = new Image();
        await new Promise((ok, no) => { im.onload = ok; im.onerror = no; im.src = 'data:image/png;base64,' + b64; });
        const k = Math.max(1, Math.min(12, Math.ceil(Math.max(im.naturalWidth / cw, im.naturalHeight / ROW_PX))));
        const c = document.createElement('canvas');
        c.width = cw * k; c.height = ROW_PX * k;
        const g = c.getContext('2d');
        g.imageSmoothingEnabled = false;
        g.drawImage(im, 0, 0, c.width, c.height);
        // the game measures a character by its last pixel that is not clear
        const last = g.getImageData(c.width - 1, 0, 1, c.height);
        if (![...last.data].some((v, i) => i % 4 === 3 && v)) { g.fillStyle = 'rgba(255,255,255,0.008)'; g.fillRect(c.width - 1, c.height - 1, 1, 1); }
        return c.toDataURL('image/png').split(',')[1];
    }

    async function javaFiles(p) {
        const list = used(p), out = [], prov = [];
        if (!list.length) return out;
        const map = glyphs(p);
        for (const piece of list) {
            for (const [c, ch] of Object.entries(map[piece.id])) {
                const name = `piece_${piece.id}_${c}`;
                out.push({ path: `assets/${p.namespace}/textures/gui/${name}.png`, base64: await glyphPng(piece.pictures[c], cellPx(piece)) });
                prov.push({ type: 'bitmap', file: `${p.namespace}:gui/${name}.png`, ascent: 7, height: ROW_PX, chars: [ch] });
            }
        }
        prov.push({ type: 'space', advances: { [String.fromCodePoint(BACK)]: -1 } });
        out.push({ path: `assets/${p.namespace}/font/${FONT}.json`, text: JSON.stringify({ providers: prov }, null, 2) + '\n' });
        return out;
    }

    /** What KaizerCore needs to know: lines of the element's yaml */
    function yaml(p, e, q) {
        const piece = pieceOf(p, e), map = glyphs(p)[piece.id];
        const esc = (ch) => '\\u' + ch.codePointAt(0).toString(16).toUpperCase().padStart(4, '0');
        return [
            `    tiles-source: ${q(e.tilesSource)}`, `    tiles-columns: ${piece.columns}`, `    tiles-rows: ${piece.rows}`, `    tiles-cell: ${cellPx(piece)}`, `    tiles-empty: ${q(piece.empty)}`, `    bedrock-parts: ${parts(piece)}`,
            `    tiles-pictures: { ${Object.entries(map).map(([c, ch]) => `"${c}": "${esc(ch)}"`).join(', ')} }`
        ];
    }

    /** Part of the pack's signature: new pictures mean a new pack */
    const signature = (p) => used(p).map(piece => 'piece:' + piece.id + ':' + piece.columns + 'x' + piece.rows + ':' + Object.entries(piece.pictures).map(([c, b]) => c + b.length + b.slice(-24)).join(','));

    GS.Tiles = { HEAD, FONT, PART_CHARS, parts, partRows, partId, prepare, split, check, readFile, pieceOf, shown, used, normalize, normalizeProject, cells, draw, bedrock, bedrockFiles, cellPx, glyphs, javaFiles, yaml, signature };
})();
