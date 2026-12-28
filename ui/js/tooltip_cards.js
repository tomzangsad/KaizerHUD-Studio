/* ========================================
   KaizerHUD Studio - Tooltip Studio: finished cards out of a resource pack
   A card in a pack is a picture drawn by a font (assets/<ns>/font/...tooltip....json), cut into bitmap glyphs.
   This puts the picture together again and turns the live lines a pack may carry beside it into text blocks.
   Nothing here touches the page: the caller gives the files and a way to read a picture, tests run it in Node.
   ======================================== */
(function (root) {
    'use strict';

    const MAX_SIDE = 1024;      // GUI pixels
    const MIN_W = 64, MIN_H = 40;
    const isObj = (v) => !!v && typeof v === 'object' && !Array.isArray(v);
    const cleanPath = (p) => String(p || '').replace(/\\/g, '/').replace(/^(\.?\/)+/, '');
    const splitId = (id) => { const s = String(id || ''), i = s.indexOf(':'); return i < 0 ? ['minecraft', s] : [s.slice(0, i), s.slice(i + 1)]; };
    const slugOf = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9_]+/g, '_').replace(/^_+|_+$/g, '');
    const titleOf = (s) => String(s || '').replace(/[_-]+/g, ' ').trim().replace(/\b\w/g, (c) => c.toUpperCase());

    /** What a font draws: advances of its spaces, and the place of every glyph in its pictures */
    function readFont(json) {
        const spaces = new Map(), glyphs = new Map();
        for (const p of (isObj(json) && Array.isArray(json.providers) ? json.providers : [])) {
            if (!isObj(p)) continue;
            if (p.type === 'space' && isObj(p.advances)) {
                for (const [c, n] of Object.entries(p.advances)) if (!spaces.has(c) && Number.isFinite(Number(n))) spaces.set(c, Number(n));
            } else if (p.type === 'bitmap' && typeof p.file === 'string' && Array.isArray(p.chars)) {
                const rows = p.chars.map((r) => Array.from(String(r)));
                const cols = Math.max(0, ...rows.map((r) => r.length));
                const used = rows.flat().filter((c) => c !== '\u0000' && c !== ' ').length;
                const letters = used > 16;          // more than a card is ever cut into
                const height = p.height === undefined ? 8 : Number(p.height), ascent = Number(p.ascent) || 0;
                if (!(height > 0)) continue;
                rows.forEach((r, ry) => r.forEach((c, cx) => {
                    if (c === '\u0000' || c === ' ' || glyphs.has(c)) return;
                    glyphs.set(c, { file: p.file, cols, rows: rows.length, cx, ry, height, ascent, letters });
                }));
            }
        }
        return { spaces, glyphs };
    }

    /** Last column with a pixel in it, + 1: the game moves on by that much and one more */
    function usedWidth(img, x0, y0, w, h) {
        for (let x = w - 1; x >= 0; x--) for (let y = 0; y < h; y++) if (img.data[((y0 + y) * img.width + x0 + x) * 4 + 3]) return x + 1;
        return 0;
    }

    /** The glyphs of `text` as the game puts them, or (no text known) below and beside each other by their ascent */
    async function place(font, text, image) {
        const out = [];
        const one = async (g) => {
            const img = await image(g.file);
            if (!img) return null;
            const w = Math.floor(img.width / g.cols), h = Math.floor(img.height / g.rows);
            if (!w || !h) return null;
            const k = g.height / h;
            return { img, sx: g.cx * w, sy: g.ry * h, sw: w, sh: h, k, w: w * k, h: g.height, y: -g.ascent, adv: Math.floor(0.5 + usedWidth(img, g.cx * w, g.ry * h, w, h) * k) + 1 };
        };
        if (text) {
            let x = 0;
            for (const c of Array.from(text)) {
                if (font.spaces.has(c)) { x += font.spaces.get(c); continue; }
                const g = font.glyphs.get(c);
                if (!g) continue;
                const p = await one(g);
                if (!p) return [];                  // a part is missing: better no card than half a card
                out.push({ ...p, x });
                x += p.adv;
            }
            if (out.length) return out;
        }
        const rows = new Map();
        for (const g of font.glyphs.values()) {
            if (g.letters) continue;
            const p = await one(g);
            if (!p) return [];
            const x = rows.get(g.ascent) || 0;
            rows.set(g.ascent, x + p.w);
            out.push({ ...p, x });
        }
        return out;
    }

    /** One picture of all glyphs: { width, height (GUI px), scale (1 or 2 picture px each), data (RGBA), x, y (of its corner) } */
    function join(parts) {
        const x0 = Math.floor(Math.min(...parts.map((p) => p.x))), y0 = Math.min(...parts.map((p) => p.y));
        const width = Math.ceil(Math.max(...parts.map((p) => p.x + p.w))) - x0, height = Math.ceil(Math.max(...parts.map((p) => p.y + p.h)) - y0);
        if (width > MAX_SIDE || height > MAX_SIDE) return { width, height, tooBig: true };
        const scale = Math.max(...parts.map((p) => 1 / p.k)) > 1.25 ? 2 : 1;
        const W = width * scale, H = height * scale, data = new Uint8ClampedArray(W * H * 4);
        for (const p of parts) {
            const dx = Math.round((p.x - x0) * scale), dy = Math.round((p.y - y0) * scale), dw = Math.round(p.w * scale), dh = Math.round(p.h * scale);
            for (let y = 0; y < dh; y++) {
                const sy = p.sy + Math.min(p.sh - 1, Math.floor((y + 0.5) * p.sh / dh));
                for (let x = 0; x < dw; x++) {
                    const s = (sy * p.img.width + p.sx + Math.min(p.sw - 1, Math.floor((x + 0.5) * p.sw / dw))) * 4;
                    const a = p.img.data[s + 3], d = ((dy + y) * W + dx + x) * 4;
                    // alpha 240 to 254 marks animated pixels, so what is copied keeps its alpha
                    if (!a || dx + x < 0 || dx + x >= W || dy + y >= H) continue;
                    if (a >= 240 || !data[d + 3]) { for (let i = 0; i < 4; i++) data[d + i] = p.img.data[s + i]; continue; }
                    const t = a / 255, u = data[d + 3] / 255 * (1 - t), o = t + u;
                    for (let i = 0; i < 3; i++) data[d + i] = (p.img.data[s + i] * t + data[d + i] * u) / o;
                    data[d + 3] = o * 255;
                }
            }
        }
        return { width, height, scale, data, x: x0, y: y0 };
    }

    const hexColor = (c, def) => (/^#[0-9a-f]{6}$/i.test(String(c || '')) ? String(c).toLowerCase() : def);

    /** Live lines beside the card -> text blocks. `line` counts from the line that draws the card, 10 px each. */
    function liveBlocks(meta, cardFontId, cardFont, pic, fontOf) {
        const blocks = [];
        const isBack = (part, f) => /(^|[/_])back\d*(_|$)/.test(splitId(part.font)[1]) || (!!f && !f.glyphs.size && f.spaces.size > 0 && [...f.spaces.values()].every((n) => n <= 0));
        for (const row of (Array.isArray(meta.live) ? meta.live : [])) {
            if (!isObj(row) || !Array.isArray(row.parts)) continue;
            let x = 0, open = null;
            for (const part of row.parts) {
                if (!isObj(part) || typeof part.text !== 'string') continue;
                const id = String(part.font || '');
                if (id === cardFontId) {
                    let step = 0;
                    for (const c of Array.from(part.text)) step += cardFont.spaces.get(c) || 0;
                    if (step) { x += step; open = null; }
                    continue;
                }
                const f = fontOf(id);
                if (isBack(part, f)) { open = null; continue; }       // walks back over the text: the next one starts at x again
                const scale = Number(part.scale) === 2 ? 2 : 1, color = hexColor(part.color, '#ffffff');
                if (open) { open.text += (open.last === color ? '' : `&${color}`) + part.text; open.last = color; continue; }
                const letter = f && (f.glyphs.get('A') || f.glyphs.get('0'));
                const down = /_d(\d+)/.exec(id);
                const ascent = letter ? letter.ascent : 7 - (down ? Number(down[1]) : 0);
                open = {
                    type: 'text', text: part.text, last: color, color, align: ['center', 'right'].includes(part.align) ? part.align : 'left', scale, bold: !!part.bold, free: true,
                    fx: Math.round(x - pic.x), fy: Math.round((Number(row.line) || 0) * 10 - ascent - pic.y), fw: Math.round(Number(part.room) || 0),
                };
                blocks.push(open);
            }
        }
        // the same as this app writes it into kaizer_tooltips.json
        for (const o of (Array.isArray(meta.overlays) ? meta.overlays : [])) {
            if (!isObj(o) || typeof o.template !== 'string') continue;
            const align = ['center', 'right'].includes(o.align) ? o.align : 'left', w = Math.round(Number(o.width) || 0), x = Math.round(Number(o.x) || 0);
            blocks.push({ type: 'text', text: o.template, color: hexColor(o.color, '#ffffff'), align, scale: Number(o.scale) === 2 ? 2 : 1, bold: !!o.bold, free: true, fx: align === 'right' ? x - w : x, fy: Math.round(Number(o.y) || 0), fw: w });
        }
        return blocks.filter((b) => b.text.trim() && b.fy < pic.height && b.fx < pic.width).map(({ last, ...b }) => {
            b.fx = Math.max(0, b.fx); b.fy = Math.max(0, b.fy);
            b.fw = Math.max(16, Math.min(b.fw || pic.width, pic.width - b.fx));
            return b;
        });
    }

    /** { key: source } of the pack -> placeholders of a tooltip. Only keys the blocks use. */
    function placeholdersOf(meta, blocks) {
        const values = {}, out = {};
        if (isObj(meta.values)) Object.assign(values, meta.values);
        for (const o of (Array.isArray(meta.overlays) ? meta.overlays : [])) if (isObj(o) && isObj(o.defaults)) for (const [k, v] of Object.entries(o.defaults)) if (!(k in values)) values[k] = v;
        for (const b of blocks) for (const m of b.text.matchAll(/\{([a-zA-Z0-9_]+)\}/g)) {
            const v = values[m[1]];
            out[m[1]] = { source: v === undefined || v === null || typeof v === 'object' ? '' : String(v), preview: '' };
        }
        return out;
    }

    /**
     * files: [{ name, text(): Promise<string>, picture(): Promise<{ width, height, data }> }] (paths of the whole pack)
     * Returns { cards: [{ id, name, font, from, width, height, scale, data, glint, blocks, placeholders }], notes }
     */
    async function read(files) {
        const byPath = new Map(), notes = [];
        for (const f of files) { const p = cleanPath(f.name); if (p && !p.startsWith('__MACOSX/') && !byPath.has(p)) byPath.set(p, f); }
        const json = async (f) => { try { return JSON.parse((await f.text()).replace(/^\uFEFF/, '')); } catch (e) { return null; } };

        // pictures and fonts by id; a pack may be anywhere in the folder, and there may be copies of it
        const packs = new Map();        // "ns:path" -> [{ base, file }]
        const pictures = new Map();
        const add = (map, key, v) => { if (map.has(key)) map.get(key).push(v); else map.set(key, [v]); };
        for (const [p, file] of byPath) {
            const m = /^(.*?)assets\/([^/]+)\/(font|textures)\/(.+)$/.exec(p);
            if (!m) continue;
            if (m[3] === 'font' && m[4].endsWith('.json')) add(packs, `${m[2]}:${m[4].slice(0, -5)}`, { base: m[1], file });
            else if (m[3] === 'textures' && m[4].endsWith('.png')) add(pictures, `${m[2]}:${m[4]}`, { base: m[1], file });
        }
        const pick = (list, base) => list && (list.find((e) => e.base === base) || list[0]);

        // what is written about the cards outside of the pack (names, live lines, what the item shows)
        const about = new Map();
        const walk = (v, depth) => {
            if (!v || typeof v !== 'object' || depth > 14) return;
            if (!Array.isArray(v) && typeof v.font === 'string' && (typeof v.text === 'string' || Array.isArray(v.overlays) || Array.isArray(v.live))) {
                const id = v.font.includes(':') ? v.font : `minecraft:${v.font}`, old = about.get(id);
                const weight = (o) => (Array.isArray(o.live) || Array.isArray(o.overlays) ? 4 : 0) + (o.name || o.id ? 2 : 0) + (o.text ? 1 : 0);
                if (!old || weight(v) > weight(old)) about.set(id, v);
            }
            for (const c of Array.isArray(v) ? v : Object.values(v)) walk(c, depth + 1);
        };
        for (const [p, file] of byPath) if (p.endsWith('.json') && !/(^|\/)assets\//.test(p) && !(file.size > 16e6)) walk(await json(file), 0);

        const fonts = new Map();
        const fontOf = (id) => fonts.get(id) || null;
        const wanted = [];
        for (const [id, list] of packs) {
            const [, sub] = splitId(id), meta = about.get(id);
            if (!/tooltip/i.test(sub) && !(meta && (meta.live || meta.overlays || meta.emptyLines))) continue;
            // the unpacked "studio - Copy" next to studio.zip is not a second set of cards
            const e = list.find((x) => !/copy|backup|cache/i.test(x.base)) || list[0];
            const f = readFont(await json(e.file));
            fonts.set(id, f);
            if ([...f.glyphs.values()].some((g) => !g.letters)) wanted.push({ id, base: e.base, f, meta: meta || {} });
        }

        const cards = [], cache = new Map(), used = new Set();
        for (const w of wanted) {
            const [, sub] = splitId(w.id), last = sub.split('/').pop();
            const image = async (ref) => {
                const [ns, path] = splitId(ref), e = pick(pictures.get(`${ns}:${path.endsWith('.png') ? path : `${path}.png`}`), w.base);
                if (!e) return null;
                if (!cache.has(e.file)) cache.set(e.file, await e.file.picture().catch(() => null));
                return cache.get(e.file);
            };
            const parts = await place(w.f, typeof w.meta.text === 'string' ? w.meta.text : '', image);
            if (!parts.length) { notes.push(`${last}: a picture of this card is missing or damaged`); continue; }
            const pic = join(parts);
            if (pic.tooBig) { notes.push(`${last}: ${pic.width}x${pic.height} px is too large for a card`); continue; }
            if (pic.width < MIN_W || pic.height < MIN_H) continue;      // a row or an icon
            const blocks = liveBlocks(w.meta, w.id, w.f, pic, fontOf);
            let id = slugOf(w.meta.id || last) || 'card';
            for (let n = 2, base = id; used.has(id); n++) id = `${base}_${n}`;
            used.add(id);
            cards.push({ id, name: String(w.meta.name || titleOf(w.meta.id || last)), font: w.id, from: w.base, width: pic.width, height: pic.height, scale: pic.scale, data: pic.data, glint: !!w.meta.glint, blocks, placeholders: placeholdersOf(w.meta, blocks) });
        }
        cards.sort((a, b) => a.name.localeCompare(b.name));
        return { cards, notes };
    }

    /** A card as a tooltip of this app; picture = its data:image/png */
    function toTooltip(card, picture) {
        const d = root.KzTooltipModel.makeTemplate('blank');
        Object.assign(d, { id: card.id, name: card.name, glint: card.glint, placeholders: JSON.parse(JSON.stringify(card.placeholders)), blocks: JSON.parse(JSON.stringify(card.blocks)) });
        Object.assign(d.box, {
            width: card.width, minHeight: 0, frame: 'none', panelPreset: 'none', resScale: card.scale, bgDataUrl: picture,
            bgMeta: { picture: true, w: card.width, h: card.height, frameW: card.width * card.scale, frameH: card.height * card.scale, frameCount: 1 },
        });
        return d;
    }

    root.KzTooltipCards = { read, toTooltip };
})(typeof window !== 'undefined' ? window : globalThis);
