/**
 * "Fill the screen on Bedrock": a page that grows and shrinks with the player's screen.
 *
 * Bedrock measures its UI in units whose number depends on the screen, so a page of a fixed size leaves a wide
 * edge on some screens. Here every place and size becomes a percentage of a panel that is as large as the screen
 * allows (the page keeps its shape). Text cannot be stretched: each text is there in a few sizes, and only the one
 * that suits the height of the page is shown (see onlyBetween).
 */
(function () {
    'use strict';
    const GS = window.GS = window.GS || {};

    const TYPES = ['image', 'button', 'text', 'player_head', 'player_model', 'item', 'custom_model', 'chart', 'tiles'];
    /** Text sizes, as parts of the page's usual height */
    const STEPS = [0.7, 0.85, 1, 1.12, 1.25, 1.4, 1.6, 1.9], TOUCH_TOP = 4;

    const r3 = (v) => Math.round(v * 1000) / 1000;
    const pct = (v, of) => r3(v / (of || 1) * 100) + '%';
    const num = (v) => typeof v === 'number';

    /** Why this page cannot fill the screen, or '' */
    function why(menu, p) {
        // smooth pages: a list with its own slider and a dropdown grow with the page too
        const S = GS.Smooth && GS.Smooth.on(p) ? GS.Smooth : null;
        const land = landOf(menu, p);
        const list = (id) => { const a = menu.elements.find(x => x.id === id); return !!(S && a && S.barOf(p, a)); };
        const bad = menu.elements.find(e => !e.hidden && e !== land && (e.type === 'scroll_area' ? !list(e.id) : e.scrollGroup ? !list(e.scrollGroup) || !TYPES.includes(e.type)
            : !TYPES.includes(e.type) && !(S && (e.type === 'control' || S.typed(e)))));
        if (!bad) return '';
        return bad.scrollGroup || bad.type === 'scroll_area' ? 'scroll areas keep a fixed size' : `"${bad.name || bad.type}" keeps a fixed size`;
    }
    const on = (menu, p) => !!menu.bedrockFit && !why(menu, p);

    /** The big map a page lies on: the lowest element, as large as the page. It shows more land on a larger screen. */
    function landOf(menu, p) {
        const e = menu.elements.find(x => !x.hidden);
        return e && GS.WorldMap && GS.WorldMap.on(p, menu, e) && e.x <= 0 && e.y <= 0 && e.x + e.w >= menu.width && e.y + e.h >= menu.height && !(e.visibility || []).length ? e : null;
    }

    /** The control with px places and sizes as parts of its parent (w x h) */
    function toParts(def, w, h) {
        if (!def || typeof def !== 'object') return def;
        const d = Object.assign({}, def);
        let cw = w, ch = h;
        if (Array.isArray(d.offset)) d.offset = [num(d.offset[0]) ? pct(d.offset[0], w) : d.offset[0], num(d.offset[1]) ? pct(d.offset[1], h) : d.offset[1]];
        if (d._box) { [cw, ch] = d._box; delete d._box; }
        if (Array.isArray(d.size)) {
            if (num(d.size[0])) cw = d.size[0];
            if (num(d.size[1])) ch = d.size[1];
            // "50%" of the parent: what is inside is measured from that
            const share = (v) => { const m = typeof v === 'string' && v.match(/^([\d.]+)%$/); return m ? parseFloat(m[1]) / 100 : 0; };
            if (share(d.size[0])) cw = w * share(d.size[0]);
            if (share(d.size[1])) ch = h * share(d.size[1]);
            d.size = [num(d.size[0]) ? pct(d.size[0], w) : d.size[0], num(d.size[1]) ? pct(d.size[1], h) : d.size[1]];
        }
        if (Array.isArray(d.controls)) d.controls = d.controls.map(c => Object.fromEntries(Object.entries(c).map(([k, v]) => [k, toParts(v, cw, ch)])));
        return d;
    }

    /** Moves and size changes of an animation as parts of the page */
    function animToParts(a, w, h) {
        if (a.anim_type !== 'offset' && a.anim_type !== 'size') return a;
        const f = (v) => Array.isArray(v) ? [num(v[0]) ? pct(v[0], w) : v[0], num(v[1]) ? pct(v[1], h) : v[1]] : v;
        return Object.assign({}, a, { from: f(a.from), to: f(a.to) });
    }

    /** A text on its own: a box, and in it one line in the middle of its height */
    function textIn(label, box) {
        const { offset, size, layer, anchor_from, anchor_to, ...rest } = label;
        const side = label.text_alignment === 'left' ? 'left_middle' : label.text_alignment === 'right' ? 'right_middle' : 'center';
        // as long as its words: a box that is a little too short would break the text into lines (Java never does)
        const line = Object.assign({}, rest, { size: ['default', 'default'], anchor_from: side, anchor_to: side });
        return box
            ? { type: 'panel', anchor_from: 'top_left', anchor_to: 'top_left', offset, size, layer, controls: [{ line }] }
            : Object.assign(line, { layer: layer || 1 });
    }

    /** Takes the texts out of a control: { art, words } (either may be null) */
    function split(def) {
        if (def.type === 'label') return { art: null, words: textIn(def, true) };
        if (!Array.isArray(def.controls)) return { art: def, words: null };
        const art = [], words = [];
        def.controls.forEach(c => Object.entries(c).forEach(([k, v]) => {
            const s = v && v.type === 'label' && !Array.isArray(v.offset) ? { art: null, words: textIn(v, false) } : split(v || {});
            if (s.art) art.push({ [k]: s.art });
            if (s.words) words.push({ [k.split('@')[0]]: s.words });
        }));
        if (!words.length) return { art: def, words: null };
        const frame = { type: 'panel' };
        ['anchor_from', 'anchor_to', 'offset', 'size', 'layer', 'alpha', 'propagate_alpha', '_box'].forEach(k => { if (def[k] !== undefined) frame[k] = def[k]; });
        const binds = (def.bindings || []).filter(b => b.binding_type !== 'collection_details');
        if (binds.length) frame.bindings = binds;
        frame.controls = words;
        return { art: art.length ? Object.assign({}, def, { controls: art }) : null, words: frame };
    }

    /** Text sizes x k */
    function sized(def, k) {
        if (Array.isArray(def)) return def.map(v => sized(v, k));
        if (!def || typeof def !== 'object') return def;
        const o = {};
        Object.entries(def).forEach(([n, v]) => { o[n] = n === 'font_scale_factor' ? r3(v * k) : sized(v, k); });
        return o;
    }

    /**
     * The same texts with a variable in place of every letter size: { def, sizes }, sizes[n] is the value of $kz_fn.
     * One text block then serves all sizes; written out once per size, a page of a large set grew past 1 MB.
     */
    function sizeVars(def) {
        const sizes = [];
        const walk = (d) => {
            if (Array.isArray(d)) return d.map(walk);
            if (!d || typeof d !== 'object') return d;
            const o = {};
            Object.entries(d).forEach(([n, v]) => {
                if (n !== 'font_scale_factor' || !num(v)) { o[n] = walk(v); return; }
                let i = sizes.indexOf(v);
                if (i < 0) i = sizes.push(v) - 1;
                o[n] = '$kz_f' + i;
            });
            return o;
        };
        return { def: walk(def), sizes };
    }

    /**
     * Shows `inner` only while the panel is higher than `from` and at most `to` units.
     * A stack first takes `from` units; what is left has a width many times its height, so it is as wide as the
     * panel, or nothing at all when nothing is left, and nothing means its content is cut away. The upper limit works
     * the other way round: past `to` units the same kind of strip pushes the content out at the side.
     */
    function onlyBetween(from, to, inner, name, vars) {
        const strip = (max) => ({ type: 'panel', size: ['100000%y', 'fill'], max_size: max });
        let c = { [(name || inner.split('.').pop()) + '@' + inner]: { size: ['100%', '100%'], ...(vars || {}) } };
        if (to) {
            c = {
                below: {
                    type: 'panel', size: ['100%', '100%'], clips_children: true,
                    controls: [{
                        row: {
                            type: 'stack_panel', orientation: 'horizontal', size: ['100%', '100%'],
                            controls: [
                                {
                                    push: {
                                        type: 'panel', size: ['100%cm', '100%'],
                                        controls: [{
                                            gate: {
                                                type: 'stack_panel', orientation: 'vertical', size: ['100%cm', '100%'],
                                                controls: [{ least: { type: 'panel', size: ['0px', to + 'px'] } }, { past: strip(['20000px', '100%']) }]
                                            }
                                        }]
                                    }
                                },
                                { room: { type: 'panel', size: ['100%', '100%'], controls: [c] } }
                            ]
                        }
                    }]
                }
            };
        }
        if (!from) return c;
        return {
            [`above_${from}`]: {
                type: 'stack_panel', orientation: 'vertical', size: ['100%', '100%'],
                controls: [
                    { least: { type: 'panel', size: ['0px', from + 'px'] } },
                    {
                        past: Object.assign(strip(['100%', '100%']), {
                            controls: [{
                                room: {
                                    type: 'panel', anchor_from: 'bottom_left', anchor_to: 'bottom_left',
                                    size: ['100%', `100% + ${from}px`], clips_children: true, controls: [c]
                                }
                            }]
                        })
                    }
                ]
            }
        };
    }

    const FACTORY = (name) => ({
        type: 'stack_panel', orientation: 'vertical', size: ['100%', '100%'], anchor_from: 'top_left', anchor_to: 'top_left',
        factory: { name: 'buttons', control_name: name }, collection_name: 'form_buttons',
        bindings: [{ binding_name: '#form_button_length', binding_name_override: '#collection_length', binding_condition: 'always_when_visible' }]
    });

    /**
     * Turns the finished lists of a page into one that fills the screen.
     * doc: the page's file (namespace ns), base: the height the page has at the fixed size.
     * Returns the controls of the page panel; `slot` and the text sizes are added to doc.
     * numbered: makes a control read its own form button (GS.Smooth); without it the game's button list builds them.
     */
    function build(doc, ns, menu, base, controls, slotControls, numbered) {
        const w = menu.width, h = menu.height;
        Object.keys(doc).forEach(k => { if (doc[k] && doc[k].anim_type) doc[k] = animToParts(doc[k], w, h); });
        const take = (list) => {
            const art = [], words = [];
            list.forEach(c => Object.entries(c).forEach(([k, v]) => {
                const s = split(v);
                if (s.art) art.push({ [k]: toParts(s.art, w, h) });
                if (s.words) words.push({ [k.split('@')[0]]: toParts(s.words, w, h) });
            }));
            return { art, words };
        };
        // every form button gets the whole list; the item has no height, so they all start at the top
        const item = (list) => ({
            type: 'panel', size: ['100%', 0], anchor_from: 'top_left', anchor_to: 'top_left',
            controls: [{ page: { type: 'panel', anchor_from: 'top_left', anchor_to: 'top_left', size: ['100%', r3(h / w * 100) + '%x'], controls: list } }]
        });
        const plain = take(controls), slots = take(slotControls), out = plain.art.slice();
        const words = () => sizes(doc, ns, 'words', base, base / h, plain.words, slots.words, numbered, item);
        if (numbered) out.push(...slots.art.map(numbered));
        else {
            doc.slot = item(slots.art);
            out.push({ slots: FACTORY(`${ns}.slot`) });
        }
        return out.concat(words());
    }

    /**
     * The texts in every size, one of them shown. tall: the height at which the panel they lie in has its usual size,
     * scale: size of the letters there.
     */
    function sizes(doc, ns, prefix, tall, scale, plain, slots, numbered, item) {
        const out = [];
        if (!plain.length && !slots.length) return out;
        const from = STEPS.map(s => Math.floor(tall * s) - 1);
        const place = (i, inner, name, vars, more = {}, last = i === STEPS.length - 1, tag = '') => out.push({ [`${prefix === 'words' ? '' : prefix + '_'}size_${i}${tag}`]: { type: 'panel', size: ['100%', '100%'], ...more, controls: [onlyBetween(i ? from[i] : 0, last ? 0 : from[i + 1], inner, name, vars)] } });
        if (numbered || !slots.length) {
            // one block for all sizes, each use brings its letter sizes
            const one = sizeVars(plain.concat(numbered ? slots.map(numbered) : []));
            doc[prefix] = { type: 'panel', size: ['100%', '100%'], controls: one.def };
            // a phone never gets the largest sizes: it does not build them (each is a full copy of the page's texts)
            STEPS.forEach((s, i) => {
                const use = (more, last, tag) => place(i, `${ns}.${prefix}`, `${prefix}_${i}`, Object.fromEntries(one.sizes.map((v, n) => ['$kz_f' + n, r3(v * scale * s)])), more, last, tag);
                if (i < TOUCH_TOP) use();
                else use({ ignored: '$touch' });
                if (i === TOUCH_TOP) use({ ignored: '(not $touch)' }, true, '_touch');
            });
            return out;
        }
        // the game's own button list builds these: it does not hand variables on, so every size is written out
        STEPS.forEach((s, i) => {
            const k = scale * s, name = `${prefix}_${i}`;
            const list = sized(plain, k);
            doc[`${name}_slot`] = item(sized(slots, k));
            list.push({ slots: FACTORY(`${ns}.${name}_slot`) });
            doc[name] = { type: 'panel', size: ['100%', '100%'], controls: list };
            place(i, `${ns}.${name}`);
        });
        return out;
    }

    /**
     * What lies in a list with a slider: places are parts of the list (w x h), and its texts change size with the page.
     * page: height of the page, base: the height the page has at the fixed size.
     */
    function inside(doc, ns, prefix, w, h, page, base, controls, slotControls, numbered) {
        const take = (list) => {
            const art = [], words = [];
            list.forEach(c => Object.entries(c).forEach(([k, v]) => {
                const s = split(v);
                if (s.art) art.push({ [k]: toParts(s.art, w, h) });
                if (s.words) words.push({ [k.split('@')[0]]: toParts(s.words, w, h) });
            }));
            return { art, words };
        };
        const plain = take(controls), slots = take(slotControls);
        return plain.art.concat(numbered ? slots.art.map(numbered) : [], sizes(doc, ns, prefix, base * h / page, base / page, plain.words, slots.words, numbered));
    }

    /** The page panel: as large as fits, in the middle, always w : h */
    function frame(menu, controls) {
        return {
            type: 'panel', anchor_from: 'center', anchor_to: 'center',
            size: ['100%', r3(menu.height / menu.width * 100) + '%x'], max_size: ['100%', '100%'],
            controls: [{ stage: { type: 'panel', anchor_from: 'center', anchor_to: 'center', size: [r3(menu.width / menu.height * 100) + '%y', '100%'], controls } }]
        };
    }

    /** Pictures at the bottom that cover the whole page: they cover the whole screen, and a phone's edges too */
    function coverElements(menu) {
        const out = [], clips = GS.Motion.resolve(menu).elements;
        const moving = (id) => !!clips[id] && !!(clips[id].intro || clips[id].loop);
        for (const e of menu.elements) {
            if (e.hidden) continue;
            const whole = e.type === 'image' && e.image && e.x <= 0 && e.y <= 0 && e.x + e.w >= menu.width && e.y + e.h >= menu.height;
            const still = !(e.visibility || []).length && !(e.frames || []).length && !e.parent && !moving(e.id);
            if (!whole || !still) break;
            out.push(e);
        }
        return out;
    }
    function cover(menu, textures) {
        const across = menu.width / menu.height * 100;
        const pic = (texture, k, layer) => ({ type: 'image', texture, keep_ratio: false, anchor_from: 'center', anchor_to: 'center', size: [r3(across * k) + '%y', r3(100 * k) + '%'], layer });
        return {
            type: 'panel', anchor_from: 'center', anchor_to: 'center', layer: 1,
            size: ['100%', r3(100 / across * 100) + '%x'], min_size: ['100%', '100%'],
            controls: textures.flatMap((t, i) => [{ [`edge_${i}`]: pic(t, 1.25, 0) }, { [`cover_${i}`]: pic(t, 1, 1) }])
        };
    }

    GS.Fit = { TYPES, why, on, landOf, build, inside, frame, cover, coverElements, onlyBetween, STEPS };
})();
