/* ========================================
   GUI Studio: the big map on Bedrock

   Map element in "world" mode on a set with Smooth pages. The map is one sheet of land around the player, always the
   same piece of it: zoomed out the whole sheet is on the screen and does not move, zoomed in it is the same sheet
   drawn larger and the player pulls it with a finger or the mouse. Around it lies coarser land (cells four times as
   large), so nothing ends in the dark. All of it is there when the form opens; pulling it sends nothing.

   A row of the map is one text: its letters are strips of one colour, 1, 2, 4 or 8 cells long, from five glyph pages
   in the pack. So a sheet of 456 x 256 cells is 256 texts instead of 116 736 pictures.

   letter = page * 256 + colour * 4 + length (0 = 1 cell, 1 = 2, 2 = 4, 3 = 8)
   colours: 0 not explored, 1..305 = (map colour - 1) * 5 + shade + 1, 306..313 pins
   KaizerCore's side is BedrockMapText.java (same numbers) and HudMap.rows: form button 0 of the map is the way the
   player faces (a..p, z = no arrow), then one button per row.

   What the game does with a glyph page (measured in game): one pixel of the page is one GUI pixel at font scale 1,
   whatever the size of the page; clear columns at the sides of a letter are cut off; the next letter starts one pixel
   after it. That pixel would be a gap between two strips, so every row is there twice, the lower one two pixels to
   the right (with one, a thin line was left wherever the screen's own pixels fell badly).
   ======================================== */
(function () {
    'use strict';
    const GS = window.GS = window.GS || {};
    const M = () => GS.Model;

    /** pixels of the page per map cell, size of a letter's square, first glyph page (three are used) */
    const UNIT = 4, SQUARE = 32, PAGE = 0xF4, PAGES = 5;
    const PINS = ['#1c1c1c', '#ffffff', '#ff961e', '#ff3c3c', '#ffd83c', '#46d25a', '#3ca0ff', '#be6eff'], PIN = 306;
    /** as MapRenderer.java: softer colours for what there is most of, light from dark to bright, water from deep to shallow */
    const SOFT = { 1: 0x7DB04A, 2: 0xEBDDA0, 4: 0xF0641E, 5: 0xA5C4F5, 7: 0x3F7F35, 8: 0xF4F8FB, 9: 0xA9AFBC, 10: 0x9A7450, 11: 0x85878B, 13: 0x9C7F4E, 27: 0x6E8A3C };
    const LIGHT = [0.72, 0.84, 0.94, 1.03, 1.13], WATER_COLOUR = 12, WATER = [0x2B4F9E, 0x3159AE, 0x3A66BF, 0x4877CF, 0x5C8FDD];
    /** rows of the sheet for each setting of mapBedrock */
    const DETAIL = { 64: 176, 96: 256, 128: 320 };
    /** The whole sheet in the window, and twice as large (the page opens with it). Closer than that KaizerCore sends finer land for the same size */
    const ZOOMS = { a: 1, b: 2 };
    /** the coarse land: cells FAR times as large, the sheet times ROUND */
    const FAR = 4, ROUND = 1.7;
    /** a map under a page that fills the screen: Bedrock's screens are mostly 360 to 400 units high, pages 270 */
    const TALL = 4 / 3 * 1.025;
    const r3 = (v) => Math.round(v * 1000) / 1000;
    const even = (v) => Math.max(2, 2 * Math.round(v / 2));
    const TL = { anchor_from: 'top_left', anchor_to: 'top_left' }, MID = { anchor_from: 'center', anchor_to: 'center' };

    const isWorld = (e) => e.type === 'map' && e.mapMode === 'world';
    const detail = (e) => { const v = M().int(e.mapBedrock, 96); return v === 0 || DETAIL[v] ? v : 96; };

    /** Can this page show it? Only a page built by itself (Smooth pages) reads its form buttons by number */
    const pageOk = (p, menu) => !!GS.Smooth && GS.Smooth.on(p) && !GS.Smooth.fills(p, menu) && menu.javaMode !== 'mouse'
        && !menu.elements.some(e => !e.hidden && e.type === 'roulette');
    const on = (p, menu, e) => isWorld(e) && detail(e) > 0 && pageOk(p, menu);

    /** The sheet: { rows, cols, farRows, farCols, per: height of a cell zoomed out as a part of the element's, short: cells along the window's short side } */
    function grid(e, full) {
        const rows = full ? DETAIL[detail(e)] : Math.min(DETAIL[detail(e)], even(e.h / 1.2)), per = (full ? TALL : 1) / rows;
        const cols = full ? even(rows * 16 / 9) : Math.min(560, even(Math.ceil(e.w / (per * e.h) + 1)));
        return Object.assign({ rows, cols, farRows: even(rows * ROUND / FAR), farCols: even(cols * ROUND / FAR), per, short: Math.round((full ? e.h * 4 / 3 : Math.min(e.w, e.h)) / (per * e.h)) }, full ? { full: true } : {});
    }

    /**
     * Gives every map that is drawn this way its sheet, before form buttons are given out (none = the older map of
     * squares). It stays the same when the page is drawn smaller for Bedrock.
     */
    function prepare(p) {
        (p.menus || []).forEach(m => m.elements.forEach(e => {
            if (e.type !== 'map') return;
            if (!e.hidden && on(p, m, e)) e.mapGrid = grid(e, GS.Fit.on(m, p) && GS.Fit.landOf(m, p) === e); else delete e.mapGrid;
        }));
    }
    /**
     * Buttons on the coarse land, all around the sheet: pressed, that place becomes the middle of the sheet, so there is
     * no end to it. [cells from the middle sideways, down]; close enough together that one is always in sight there
     */
    function spots(g) {
        const x = Math.round((g.cols / 2 + g.farCols * FAR / 2) / 2), y = Math.round((g.rows / 2 + g.farRows * FAR / 2) / 2), out = [];
        const line = (half, n, put) => { for (let i = 0; i < n; i++) put(Math.round(-half + 2 * half * i / (n - 1))); };
        line(x, 7, (at) => out.push([at, -y], [at, y]));
        line(y * 0.6, 4, (at) => out.push([-x, at], [x, at]));
        return out;
    }
    /** form buttons of a map: the arrow, the rows of the sheet, the rows of the coarse land, the spots */
    const parts = (e) => (e.mapGrid ? 1 + e.mapGrid.rows + e.mapGrid.farRows + spots(e.mapGrid).length : 1);

    /* ───────────── the form ───────────── */

    /**
     * The page is there once for every zoom, and the form's title says which one is built: "menu~a|" instead of "menu|"
     * (GS.Smooth.lazyPage). Tried in game and empty: a list inside the page that picks the size, and a letter in the
     * form's text. A title without a size (an older KaizerCore) shows the medium one.
     */
    const pageOf = (id, zoom) => `${id}~${zoom}`;
    /** the land of every map on the page in this size: what the screen of that size hands down */
    const lands = (menu, ns, zoom) => Object.fromEntries(menu.elements.filter(e => e.mapGrid).map(e => { const slug = M().slug(e.id, 'm'); return ['$kz_land_' + slug, `${ns}.land_${slug}_${zoom}`]; }));
    /** A screen for one size. Where the map is part of the screen itself (it fills the screen) the land is written into it */
    function screenOf(doc, menu, ns, zoom) {
        const use = lands(menu, ns, zoom);
        const walk = (v) => {
            if (Array.isArray(v)) return v.map(walk);
            if (!v || typeof v !== 'object') return v;
            return Object.fromEntries(Object.entries(v).map(([k, x]) => { const m = /^land@(\$kz_land_\w+)$/.exec(k); return m && use[m[1]] ? ['land', doc[use[m[1]].slice(ns.length + 1)]] : [k, walk(x)]; }));
        };
        const text = JSON.stringify(doc.screen), out = walk(doc.screen);
        return { screen: Object.keys(use).every(v => text.includes('@' + v + '"')) ? out : Object.assign(out, use), inlined: Object.keys(use).filter(v => text.includes('@' + v + '"')).map(v => use[v].slice(ns.length + 1)) };
    }

    /**
     * slot: the first form button; tools: { text, show, slotText } bindings of gs_export.js, tex: folder of the map
     * pictures, rgb: hex → [r, g, b], doc / ns: the page's file, common: namespace of common.json
     */
    function bedrock(el, slot, pos, tools) {
        const s = el.mapGrid, slug = M().slug(el.id, 'm');
        // a control that reads form button number i
        const own = (name, i, box, def) => ({ [`n_${name}`]: {
            type: 'stack_panel', collection_name: 'form_buttons', ...TL, ...box,
            controls: [{ [name]: Object.assign({ size: ['100%', '100%'], collection_index: i }, def) }]
        } });
        const land = (zoom) => {
            const k = s.per * el.h * ZOOMS[zoom], out = [];
            /** cols x rows of text from form button `first` on, cells of size c, from (x0, y0) on. What all rows share is in common.json (map_row) */
            const sheet = (tag, first, cols, rows, x0, y0, c, layer) => {
                const g = c / UNIT, box = [r3((cols + 4) * c), r3(12 * g)];
                for (let r = 0; r < rows; r++) {
                    // the middle of a line of text is 4 px below its upper edge at scale 1
                    const i = first + r, y = r3(y0 + (r + 0.5) * c - 4 * g);
                    [['u', 2 * g, layer], ['r', 0, layer + 1]].forEach(([t, dx, l]) => out.push({ [`n_${t}${tag}${r}`]: {
                        type: 'stack_panel', collection_name: 'form_buttons', ...TL, offset: [r3(x0 + dx), y], size: box, layer: l,
                        controls: [{ [`${t}@${tools.common}.map_row`]: { collection_index: i, $scale: Math.round(g * 1e5) / 1e5, $row: `(#form_button_text - '${tools.marker(i)}')` } }]
                    } }));
                }
            };
            const W = s.farCols * FAR * k, H = s.farRows * FAR * k;
            sheet('f', slot + 1 + s.rows, s.farCols, s.farRows, 0, 0, FAR * k, 1);
            sheet('', slot + 1, s.cols, s.rows, (W - s.cols * k) / 2, (H - s.rows * k) / 2, k, 3);
            // the cell of the player begins in the middle of both
            const cx = W / 2 + k / 2, cy = H / 2 + k / 2, a = r3(Math.max(11, 3.2 * k));
            out.push(own('player', slot, { offset: [r3(cx - a / 2), r3(cy - a / 2)], size: [a, a], layer: 9 }, {
                type: 'image', texture: `${tools.tex}/arrow_z`, keep_ratio: false,
                bindings: [tools.text, tools.show(slot), { binding_type: 'view', source_property_name: `('${tools.tex}/arrow_' + (#form_button_text - '${tools.marker(slot)}'))`, target_property_name: '#texture', binding_condition: 'once' }]
            }));
            if (ZOOMS[zoom] > 1) spots(s).forEach(([sx, sy], n) => { const i = slot + 1 + s.rows + s.farRows + n; out.push(own(`s${n}`, i, { offset: [r3(cx + sx * k - 13), r3(cy + sy * k - 12)], size: [26, 24], layer: 8 }, {
                type: 'button', default_control: 'default', hover_control: 'hover', pressed_control: 'pressed', sound_name: 'random.click', sound_volume: 1,
                button_mappings: [{ from_button_id: 'button.menu_select', to_button_id: 'button.form_button_click', mapping_type: 'pressed' }],
                bindings: [{ binding_type: 'collection_details', binding_collection_name: 'form_buttons' }, tools.text, tools.show(i)],
                controls: ['default', 'hover', 'pressed'].map((state, q) => ({ [state]: { type: 'image', texture: `${tools.tex}/sharpen${q ? '_over' : ''}`, keep_ratio: false, size: ['100%', '100%'] } }))
            })); });
            const box = { ...TL, layer: 1, offset: [r3(1 - cx), r3(1 - cy)], size: [r3(W), r3(H)], controls: out };
            // measured from the middle, so a larger window shows more around the same spot. The whole sheet does not move, nor does one moved by buttons (map:left …)
            return { type: 'panel', size: ['100%', '100%'], controls: [{ mid: { type: 'panel', size: [2, 2], ...MID, controls: [ZOOMS[zoom] === 1 || el.mapMove === 'buttons' ? { [`still_${slug}`]: { type: 'panel', ...box } } : { [`pull_${slug}`]: {
                type: 'input_panel', draggable: 'both', ...box,
                button_mappings: [{ from_button_id: 'button.menu_select', to_button_id: 'button.menu_select', mapping_type: 'pressed', button_up_right_of_first_refusal: true }]
            } }] } }] };
        };
        Object.keys(ZOOMS).forEach(z => { tools.doc[`land_${slug}_${z}`] = land(z); });
        const plate = (name, box, def) => own(name, slot, box, Object.assign({ type: 'image', keep_ratio: false, bindings: [tools.text, tools.show(slot)] }, def));
        const controls = [
            plate('back', { size: ['100%', '100%'], offset: [0, 0], layer: 0 }, { texture: 'textures/ui/white_background', color: tools.rgb(fog(el)) }),
            { window: {
                type: 'panel', ...TL, offset: [0, 0], size: ['100%', '100%'], layer: 1, clips_children: true,
                controls: [{ [`land@$kz_land_${slug}`]: {} }]
            } }
        ];
        if (el.mapBorder !== false) {
            const col = tools.rgb(el.mapBorderColor || '#d9d9d9'), edge = (name, box) => plate(name, Object.assign({ layer: 8 }, box), { texture: 'textures/ui/white_background', color: col });
            const w = el.w, h = el.h;
            controls.push(edge('top', { offset: [-1, -1], size: [w + 2, 1] }), edge('low', { offset: [-1, h], size: [w + 2, 1] }), edge('left', { offset: [-1, 0], size: [1, h] }), edge('right', { offset: [w, 0], size: [1, h] }));
        }
        return { type: 'panel', ...pos, controls };
    }

    /* ───────────── the glyph pages ───────────── */

    const hex = (v) => { const m = /^#?([0-9a-f]{6})$/i.exec(String(v || '').trim()); return m ? parseInt(m[1], 16) : 0; };
    const css = (r, g, b) => '#' + [r, g, b].map(v => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join('');

    /** Land nobody has seen: letters are never see-through, so it is the "unexplored" colour laid over a dark grey */
    function fog(e) {
        const c = hex(e.mapBgColor || '#000000'), a = M().clamp(M().num(e.mapBgAlpha, 0.45), 0, 1), on = [0x2a, 0x2d, 0x33];
        return css(...[16, 8, 0].map((sh, i) => ((c >> sh) & 255) * a + on[i] * (1 - a)));
    }

    const maps = (p) => (p.menus || []).flatMap(m => m.elements.filter(e => !e.hidden && on(p, m, e)));

    /** a map colour in one of its five lights */
    const lit = (base, b, s) => { const c = b === WATER_COLOUR ? WATER[s] : SOFT[b] || base[b], k = b === WATER_COLOUR ? 1 : LIGHT[s]; return css(...[16, 8, 0].map(sh => ((c >> sh) & 255) * k)); };
    /** [colour number] → css colour; base: the map palette of gs_export.js */
    function colours(base, unseen) {
        const out = [unseen];
        for (let b = 1; b <= 61; b++) for (let s = 0; s < 5; s++) out.push(lit(base, b, s));
        return out.concat(PINS);
    }

    /** Where letter number n is drawn: { page, x, y, w, h } */
    function strip(n) {
        const at = n & 255, w = UNIT * (1 << (n & 3)) - 1;
        return { page: PAGE + (n >> 8), x: (at % 16) * SQUARE, y: (at >> 4) * SQUARE + SQUARE / 2 - UNIT / 2, w, h: UNIT + 1 };
    }

    /** The pages as files of the Bedrock pack */
    function bedrockFiles(p, base) {
        const list = maps(p);
        if (!list.length) return [];
        const cols = colours(base, fog(list[0])), out = [false, true].map(o => ({ path: `textures/kaizercore_map/sharpen${o ? '_over' : ''}.png`, base64: sharpenPng(o) }));
        for (let i = 0; i < PAGES; i++) {
            const c = document.createElement('canvas');
            c.width = c.height = SQUARE * 16;
            const g = c.getContext('2d');
            for (let n = i * 256; n < Math.min((i + 1) * 256, cols.length * 4); n++) {
                const b = strip(n);
                g.fillStyle = cols[n >> 2];
                g.fillRect(b.x, b.y, b.w, b.h);
            }
            out.push({ path: `font/glyph_${(PAGE + i).toString(16).toUpperCase()}.png`, base64: c.toDataURL('image/png').split(',')[1] });
        }
        return out;
    }

    /** What KaizerCore needs to know: lines of the element's yaml */
    const yaml = (e) => { const g = e.mapGrid; return g ? [`    bedrock-parts: ${parts(e)}`, `    map-cols: ${g.cols}`, `    map-page: ${PAGE}`, `    map-short: ${g.short}`,
        `    map-far-cols: ${g.farCols}`, `    map-far-rows: ${g.farRows}`, `    map-zooms: ${Object.keys(ZOOMS).length}`,
        `    map-spots: [${spots(g).flat().join(', ')}]`] : []; };

    /** the button of a spot: a lens over a dark slab */
    function sharpenPng(over) {
        const art = ['...www....', '..w...w...', '.w..w..w..', '.w.www.w..', '.w..w..w..', '..w...w...', '...wwww...', '......ww..', '.......ww.', '........w.'];
        const c = document.createElement('canvas');
        c.width = 26; c.height = 24;
        const g = c.getContext('2d'), box = (x, y, w, h, f) => { g.fillStyle = f; g.fillRect(x, y, w, h); };
        box(0, 0, 26, 24, over ? '#ffffff' : '#0c0f13'); box(1, 1, 24, 22, over ? '#566578' : '#3b4655'); box(1, 1, 24, 1, over ? '#8b99aa' : '#66748a'); box(1, 20, 24, 3, '#222a35');
        art.forEach((l, y) => [...l].forEach((ch, x) => { if (ch === 'w') box(8 + x, 5 + y, 1, 1, '#f3f6f9'); }));
        return c.toDataURL('image/png').split(',')[1];
    }

    /* ───────────── a landscape for the editor ───────────── */

    const cache = new Map();

    /** Example land, w x h cells, as a canvas: lakes, a river, a village and hills (always the same) */
    function example(w, h) {
        const key = w + 'x' + h;
        if (cache.has(key)) return cache.get(key);
        const rnd = (x, y, s) => { const v = Math.sin(x * 127.1 + y * 311.7 + s * 74.7) * 43758.5453; return v - Math.floor(v); };
        const soft = (t) => t * t * (3 - 2 * t);
        const noise = (x, y, s) => {
            const x0 = Math.floor(x), y0 = Math.floor(y), u = soft(x - x0), v = soft(y - y0);
            return (rnd(x0, y0, s) * (1 - u) + rnd(x0 + 1, y0, s) * u) * (1 - v) + (rnd(x0, y0 + 1, s) * (1 - u) + rnd(x0 + 1, y0 + 1, s) * u) * v;
        };
        const high = (x, y) => noise(x / 34, y / 34, 1) * 0.6 + noise(x / 15, y / 15, 2) * 0.28 + noise(x / 6, y / 6, 3) * 0.12;
        const c = document.createElement('canvas');
        c.width = w; c.height = h;
        const g = c.getContext('2d');
        for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
            const v = high(x + 40, y + 12), up = v - high(x + 40, y + 11), river = Math.abs(x - w * 0.3 - Math.sin(y / 17) * 9 - noise(x / 12, y / 12, 7) * 8) * (y > h * 0.35 ? 1 : 9);
            const wood = noise(x / 9, y / 9, 5) > 0.58 && rnd(x, y, 6) > 0.25;
            const path = Math.abs(y - h * 0.56 - Math.sin(x / 11) * 5) < 0.9;
            const house = Math.abs(x - w * 0.62) < 12 && Math.abs(y - h * 0.52) < 9 && x % 6 < 3 && y % 5 < 3;
            const b = v < 0.4 || river < 1.3 ? WATER_COLOUR : v < 0.425 ? 2 : v > 0.68 ? 8 : v > 0.6 ? 11 : house ? 13 : path ? 10 : wood ? 7 : 1;
            const rise = (up + (v - high(x + 39, y + 12)) * 0.5) * 210 + (wood ? rnd(x, y, 8) * 1.4 - 0.7 : 0);
            const s = b === WATER_COLOUR ? (river < 1.3 && v >= 0.4 ? 3 : v > 0.385 ? 4 : v > 0.36 ? 3 : v > 0.33 ? 2 : v > 0.29 ? 1 : 0) : rise < -1.4 ? 0 : rise < -0.4 ? 1 : rise <= 0.4 ? 2 : rise <= 1.4 ? 3 : 4;
            g.fillStyle = lit([], b, s);
            g.fillRect(x, y, 1, 1);
        }
        cache.set(key, c);
        return c;
    }

    GS.WorldMap = { FAR, ZOOMS, SOFT, LIGHT, WATER, spots, pageOf, screenOf, UNIT, SQUARE, PAGE, PAGES, PINS, PIN, DETAIL, detail, on, pageOk, maps, grid, parts, prepare, bedrock, colours, strip, bedrockFiles, fog, yaml, example };
})();
