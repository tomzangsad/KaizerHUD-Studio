/* ========================================
   KaizerHUD Studio - Tooltip Studio: edits and review for AI (MCP)
   Every function takes a tooltip and changes it in place, or throws without a word lost: the callers work on a copy.
   The open app (tt_mcp_live.js) and the MCP server without the app (mcp-server/tt_bridge.mjs) run this same file.
   ======================================== */
(function (root) {
    'use strict';

    const M = root.KzTooltipModel;
    const clone = (v) => JSON.parse(JSON.stringify(v));
    const isObj = (v) => !!v && typeof v === 'object' && !Array.isArray(v);
    const isImg = (v) => typeof v === 'string' && v.startsWith('data:image/');

    /* ---------- What can be set ---------- */
    const S = (d) => ({ t: 'text', d });
    const C = (d) => ({ t: 'color', d });
    const B = (d) => ({ t: 'bool', d });
    const N = (min, max, d) => ({ t: 'num', min, max, d });
    const E = (values, d) => ({ t: 'enum', values, d });
    const FX = E(M.FX_OPTIONS.map(f => f.id), 'animation');
    const PANEL = E(M.PANEL_PRESETS.map(p => p.id), 'frame style (none = flat colours)');
    const ICON = E(M.ICON_PRESETS, 'built-in sprite; without it the picture of the item itself is shown');

    const PLACE = {
        free: B('true = at fx, fy instead of below the block before it'),
        fx: N(0, 276, 'x of a free block'), fy: N(0, 600, 'y of a free block'),
    };
    const WIDTH = { fw: N(0, 280, 'width of a free block, 0 = as wide as the card inside') };
    const FRAME = { panelPreset: PANEL, frameSlice: N(2, 24, '9-slice border of the frame') };
    const BLOCK_FIELDS = {
        header: { title: S('name'), titleColor: C(), titleLarge: B('2x size, falls back to 1x when too long'), titleBold: B(), titleFx: FX, subtitle: S('line below, "" = none'), subColor: C(), stars: N(0, 5, 'rating'), icon: ICON, iconUseSprite: B('false = picture of the item'), iconPos: E(['left', 'right', 'top', 'none']), iconSize: E([16, 32, 40, 48]), iconFrame: B(), iconFx: FX, ...WIDTH },
        big_stats: { cols: { t: 'cols', d: '1 to 4 of { val, label, color }' }, align: E(['left', 'center']), valScale: E([1, 2], '2 = big numbers'), ...WIDTH },
        text: { text: S('\\n = new line; & colours: &f &l(bold) &r &#rrggbb'), color: C(), align: E(['left', 'center', 'right']), scale: E([1, 2]), bold: B(), textFx: FX, ...WIDTH },
        image: { icon: ICON, iconUseSprite: B('false = picture of the item'), iconSize: N(8, 96, 'px'), iconFrame: B(), iconFx: FX },
        box: { w: N(8, 280), h: N(6, 240), bgColor: C(), bgAlpha: N(0, 1), borderColor: C(), borderWidth: N(0, 4), ...FRAME },
        bar: { label: S(), value: N(-1e9, 1e9), max: N(1, 1e9), segments: N(4, 30), fillColor: C(), showNumbers: B() , ...WIDTH },
        card: { title: S(), titleColor: C(), titleFx: FX, rightTag: S('top right, e.g. CD 16s'), subtitle: S(), body: S('wrapped description'), edgeColor: C(), bgColor: C(), icon: E(['none'].concat(M.ICON_PRESETS)), iconPos: E(['left', 'right', 'none']), ...FRAME, ...WIDTH },
        banner: { left: S(), right: S(), textColor: C(), textFx: FX, bgColor: C(), bgAlpha: N(0, 1), height: N(12, 36), bordered: B(), ...FRAME, ...WIDTH },
        stats: { left: S(), right: S(), leftColor: C(), rightColor: C(), ...WIDTH },
        gems: { items: { t: 'gems', d: '"#ff4d63:Ruby, #5e5970:Empty" or [{ color, label }]' }, ...WIDTH },
        divider: { color: C(), ...WIDTH },
        spacer: { height: N(2, 48) },
    };
    for (const k of Object.keys(BLOCK_FIELDS)) Object.assign(BLOCK_FIELDS[k], PLACE);

    const STYLE_FIELDS = {
        width: N(150, 280, 'card width in px'), minHeight: N(0, 240, '0 = as tall as the blocks'), pad: N(4, 24, 'space inside the edge'), gap: N(2, 14, 'space between blocks'),
        frame: E(['band', 'rim', 'minecraft'], 'edge when panelPreset is none'), resScale: E([1, 2], '2 = sharp pictures and icons'), panelPreset: PANEL, sliceBorder: N(2, 48),
        thaiFont: E(Object.keys(M.THAI_FONTS), 'letters of Thai text'),
        bg: C('background'), rim: C('edge'), accent: C('main colour'), text: C(), label: C('small grey text'), card: C('inner cards'), shadow: B('text shadow'),
    };
    const ITEM_FIELDS = {
        id: S('tooltip and project id: letters, digits, _'), name: S('item name'), material: S('vanilla item, e.g. netherite_sword'), itemModel: S('item_model of the item, "" = none'),
        mmoRule: S('which items of the RPG plugin show this card: tier or TYPE:ID for MMOItems, the item id for others'), glint: B(), export9Slice: B('also export the frame as a tooltip_style'),
    };
    const RPG_FIELDS = {
        itemType: S('MMOItems type, e.g. SWORD'), itemId: S(), tier: S('MMOItems tier, e.g. LEGENDARY'), requiredLevel: N(0, 100000), attackDamage: N(-1e6, 1e6), critChance: N(-1e6, 1e6), attackSpeed: N(-1e6, 1e6), maxHealth: N(-1e6, 1e6),
    };

    const camel = (k) => String(k).replace(/_([a-z0-9])/g, (_, c) => c.toUpperCase());
    const fieldNames = (fields) => Object.keys(fields).join(', ');

    function hex(v, path) {
        let s = String(v == null ? '' : v).trim();
        if (/^#?[0-9a-f]{3}$/i.test(s)) s = s.replace('#', '').split('').map(c => c + c).join('');
        if (!/^#?[0-9a-f]{6}$/i.test(s)) throw new Error(`${path}: "${v}" is not a colour like #ffaa22`);
        return '#' + s.replace('#', '').toLowerCase();
    }

    function gemText(v, path) {
        if (!Array.isArray(v)) return String(v);
        return v.map((g) => (isObj(g) ? `${hex(g.color || '#5e5970', path)}:${String(g.label || '').replace(/[,:]/g, ' ')}` : String(g))).join(', ');
    }

    function columns(v, old, path) {
        const one = (c, base, p) => {
            if (!isObj(c)) throw new Error(`${p}: expected { val, label, color }`);
            const bad = Object.keys(c).filter(k => !['val', 'label', 'color'].includes(k));
            if (bad.length) throw new Error(`${p}: unknown ${bad.join(', ')} (val, label, color)`);
            const out = { val: '0', label: '', color: '#ffffff', ...base };
            if (c.val !== undefined) out.val = String(c.val);
            if (c.label !== undefined) out.label = String(c.label);
            if (c.color !== undefined) out.color = hex(c.color, `${p}.color`);
            return out;
        };
        // { "1": { val } } changes single columns, a list replaces all of them
        if (isObj(v)) {
            const cols = clone(old || []);
            for (const [k, c] of Object.entries(v)) {
                const i = Number(k);
                if (!Number.isInteger(i) || i < 0 || i > cols.length) throw new Error(`${path}: there is no column ${k} (0 to ${cols.length - 1})`);
                cols[i] = one(c, cols[i], `${path}.${k}`);
            }
            v = cols;
        } else if (Array.isArray(v)) v = v.map((c, i) => one(c, null, `${path}[${i}]`));
        else throw new Error(`${path}: expected a list of { val, label, color }`);
        if (v.length < 1 || v.length > 4) throw new Error(`${path}: 1 to 4 columns, got ${v.length}`);
        return v;
    }

    function coerce(f, v, path, old) {
        switch (f.t) {
            case 'text': return String(v == null ? '' : v).replace(/\r\n?/g, '\n');
            case 'color': return hex(v, path);
            case 'bool':
                if (v === true || v === 'true') return true;
                if (v === false || v === 'false') return false;
                throw new Error(`${path}: true or false`);
            case 'num': {
                const n = v === '' || v === null || typeof v === 'boolean' ? NaN : Number(v);
                if (!Number.isFinite(n) || n < f.min || n > f.max) throw new Error(`${path}: a number from ${f.min} to ${f.max}, got ${JSON.stringify(v)}`);
                return n;
            }
            case 'enum': {
                const hit = f.values.find(x => String(x) === String(v));
                if (hit === undefined) throw new Error(`${path}: "${v}" is not one of ${f.values.join(', ')}`);
                return hit;
            }
            case 'cols': return columns(v, old, path);
            case 'gems': return gemText(v, path);
            default: throw new Error(path);
        }
    }

    /** Checks { key: value } against a list of fields; null = back to the default (left out of the result as undefined) */
    function readFields(src, fields, path, old) {
        if (!isObj(src)) throw new Error(`${path}: expected an object`);
        const out = {};
        for (const [raw, v] of Object.entries(src)) {
            const k = fields[raw] ? raw : camel(raw);
            if (!fields[k]) throw new Error(`${path}: unknown field "${raw}". Fields: ${fieldNames(fields)}`);
            out[k] = v === null ? undefined : coerce(fields[k], v, `${path}.${k}`, old && old[k]);
        }
        return out;
    }

    /* ---------- Style, item, RPG ---------- */
    function clearCardPicture(box) {
        Object.assign(box, { bgDataUrl: '', bgMeta: null, frameDataUrl: '', frameMeta: null, importedStyleId: '', bgPixelDoc: null });
    }

    function setStyle(d, args) {
        const { theme, recolor_blocks: recolor, ...rest } = args || {};
        const changed = [];
        if (theme !== undefined) {
            const t = M.THEMES.find(x => x.id === theme);
            if (!t) throw new Error(`theme: "${theme}" is not one of ${M.THEMES.map(x => x.id).join(', ')}`);
            Object.assign(d.box, { bg: t.bg, rim: t.rim, accent: t.accent, text: t.text, label: t.label, card: t.card, frame: t.frame });
            changed.push(`theme=${t.id}`);
        }
        const set = readFields(rest, STYLE_FIELDS, 'style');
        if (M.cardPicture(d.box) && !('panelPreset' in set)) {
            const fixed = ['width', 'minHeight', 'sliceBorder', 'frame'].filter(k => k in set);
            if (fixed.length) throw new Error(`style: ${fixed.join(', ')} cannot change, this card is one finished picture. Put blocks on top of it, or set panelPreset to replace the picture.`);
        }
        const base = M.makeTemplate('blank').box;
        for (const [k, v] of Object.entries(set)) {
            d.box[k] = v === undefined ? base[k] : v;
            if (k === 'panelPreset') {
                clearCardPicture(d.box);
                const def = M.PANEL_PRESETS.find(p => p.id === d.box.panelPreset);
                if (def && set.sliceBorder === undefined) d.box.sliceBorder = def.border;
            }
            changed.push(k);
        }
        if (!changed.length) throw new Error(`Nothing to change. Fields: theme, ${fieldNames(STYLE_FIELDS)}`);
        // the same recolouring as a click on a theme in the app
        if (recolor === true || (recolor === undefined && theme !== undefined)) {
            for (const b of d.blocks) {
                if (b.type === 'header') { b.titleColor = d.box.accent; b.subColor = d.box.label; }
                else if (b.type === 'card') { b.titleColor = d.box.accent; b.edgeColor = d.box.accent; }
                else if (b.type === 'banner') { b.textColor = d.box.accent; b.bgColor = d.box.accent; }
                else if (b.type === 'bar') b.fillColor = d.box.accent;
                else if (b.type === 'divider') b.color = d.box.rim;
            }
            changed.push('block colours');
        }
        return { changed };
    }

    const TEXT_KEYS = ['title', 'subtitle', 'text', 'label', 'left', 'right', 'rightTag', 'body'];
    function eachText(b, fn) {
        for (const k of TEXT_KEYS) if (typeof b[k] === 'string') b[k] = fn(b[k]);
        if (Array.isArray(b.cols)) for (const c of b.cols) { c.val = fn(String(c.val == null ? '' : c.val)); c.label = fn(String(c.label == null ? '' : c.label)); }
    }

    function setPlaceholders(d, src) {
        if (!isObj(src)) throw new Error('placeholders: expected { key: { source, preview } }');
        const ph = M.ensurePlaceholders(d);
        const changed = [];
        for (const [raw, v] of Object.entries(src)) {
            const k = String(raw).trim().replace(/^[{%]+|[}%]+$/g, '');
            if (!/^[a-zA-Z0-9_]+$/.test(k)) throw new Error(`placeholders: "${raw}" may only have letters, digits and _`);
            if (v === null) {
                delete ph[k];
                for (const b of d.blocks) eachText(b, s => s.split(`{${k}}`).join(''));
                changed.push(`-{${k}}`);
                continue;
            }
            const old = isObj(ph[k]) ? ph[k] : { source: typeof ph[k] === 'string' ? ph[k] : '', preview: '' };
            const next = isObj(v) ? v : { source: v };
            const bad = Object.keys(next).filter(x => !['source', 'preview'].includes(x));
            if (bad.length) throw new Error(`placeholders.${k}: unknown ${bad.join(', ')} (source, preview)`);
            ph[k] = { source: next.source === undefined ? old.source || '' : String(next.source), preview: next.preview === undefined ? old.preview || '' : String(next.preview) };
            changed.push(`{${k}}`);
        }
        return changed;
    }

    function setItem(d, args) {
        const { placeholders, ...rest } = args || {};
        const set = readFields(rest, ITEM_FIELDS, 'item');
        const changed = [];
        for (const [k, v] of Object.entries(set)) {
            if (k === 'id') {
                const id = String(v || '').trim().replace(/\s+/g, '_');
                if (!id) throw new Error('item.id: must not be empty');
                d.id = id;
            } else if (k === 'material') d.material = String(v || '').trim().toLowerCase().replace(/^minecraft:/, '') || 'paper';
            else d[k] = v === undefined ? (ITEM_FIELDS[k].t === 'bool' ? false : '') : (typeof v === 'string' ? v.trim() : v);
            changed.push(k);
        }
        if (placeholders !== undefined) changed.push(...setPlaceholders(d, placeholders));
        if (!changed.length) throw new Error(`Nothing to change. Fields: ${fieldNames(ITEM_FIELDS)}, placeholders`);
        return { changed };
    }

    function setRpg(d, args) {
        const { enabled, plugin, lore, abilities, ability_cards: cards, ...rest } = args || {};
        const set = readFields(rest, RPG_FIELDS, 'rpg');
        if (enabled === undefined && plugin === undefined && lore === undefined && abilities === undefined && !Object.keys(set).length) throw new Error(`Nothing to change. Fields: enabled, plugin, ${fieldNames(RPG_FIELDS)}, lore, abilities`);
        const mi = M.ensureMmoItem(d);
        const changed = [];
        const put = (k, v) => { mi[k] = v; M.syncMmoPlaceholdersAndBlocks(d, k); changed.push(k); };
        if (plugin !== undefined) {
            if (!M.RPG_PLUGINS[plugin]) throw new Error(`rpg.plugin: "${plugin}" is not one of ${Object.keys(M.RPG_PLUGINS).join(', ')}`);
            mi.plugin = plugin;
            const triggers = M.getRpgPluginMeta(mi).triggers, used = new Set();
            for (const a of mi.abilities) {
                if (!triggers.includes(a.mode) || used.has(a.mode)) a.mode = triggers.find(t => !used.has(t)) || triggers[0];
                used.add(a.mode);
            }
        }
        // giving values means the item file is wanted
        mi.enabled = enabled === undefined ? true : coerce(B(), enabled, 'rpg.enabled');
        changed.push(`enabled=${mi.enabled}`);
        if (plugin !== undefined) { M.syncMmoPlaceholdersAndBlocks(d, 'plugin'); changed.push(`plugin=${plugin}`); }
        M.syncMmoPlaceholdersAndBlocks(d, 'enabled');
        for (const [k, v] of Object.entries(set)) put(k, v === undefined ? '' : (typeof v === 'number' ? String(v) : (k === 'itemType' || k === 'tier' ? v.trim().toUpperCase() : v.trim())));
        if (lore !== undefined) put('loreText', Array.isArray(lore) ? lore.map(String).join('\n') : String(lore == null ? '' : lore));
        if (abilities !== undefined) {
            if (!Array.isArray(abilities)) throw new Error('rpg.abilities: expected a list of { type, mode, cooldown, mana, damage }');
            const meta = M.getRpgPluginMeta(mi), used = new Set(), list = [];
            if (abilities.length > meta.triggers.length) throw new Error(`rpg.abilities: ${meta.label} has ${meta.triggers.length} triggers, one ability each`);
            for (const a of abilities) if (isObj(a) && a.mode !== undefined) used.add(String(a.mode));
            abilities.forEach((a, i) => {
                const p = `rpg.abilities[${i}]`;
                if (!isObj(a) || !String(a.type || '').trim()) throw new Error(`${p}: type is required`);
                const bad = Object.keys(a).filter(k => !['type', 'mode', 'cooldown', 'mana', 'damage'].includes(k));
                if (bad.length) throw new Error(`${p}: unknown ${bad.join(', ')} (type, mode, cooldown, mana, damage)`);
                let mode = a.mode;
                if (mode === undefined) { mode = meta.triggers.find(t => !used.has(t)); used.add(mode); }
                if (!meta.triggers.includes(mode)) throw new Error(`${p}.mode: "${mode}" is not one of ${meta.triggers.join(', ')}`);
                if (list.some(x => x.mode === mode)) throw new Error(`${p}.mode: ${mode} is already used by another ability of this item`);
                const num = (k) => (a[k] === undefined || a[k] === null || a[k] === '' ? '' : String(coerce(N(0, 1e9), a[k], `${p}.${k}`)));
                list.push({ type: String(a.type).trim(), mode, cooldown: num('cooldown'), mana: num('mana'), damage: num('damage') });
            });
            mi.abilities = list;
            d.blocks = d.blocks.filter(b => !(b.mmoAbilityIdx > list.length));
            list.forEach((a, i) => {
                const card = d.blocks.find(b => b.type === 'card' && b.mmoAbilityIdx === i + 1);
                if (card) { if (!isImg(card.iconDataUrl)) card.icon = M.guessAbilityIcon(a.type, i + 1); } else if (cards !== false) M.insertAbilityCard(d, i + 1);
            });
            changed.push(`${list.length} abilities`);
        }
        return { changed, rule: d.mmoRule, file: `plugins/${M.getRpgPluginMeta(mi).yamlPath}`, blocks: d.blocks.length };
    }

    /* ---------- Blocks ---------- */
    const FRAME_PICTURE = { frameDataUrl: '', frameBgMeta: null, frameOverlayDataUrl: '', frameOverlayMeta: null, framePixelDoc: null, importedFrameStyleId: '' };

    function applyBlock(d, b, src, path) {
        const fields = BLOCK_FIELDS[b.type];
        const set = readFields(src, fields, path, b);
        const base = M.defaultBlock(b.type, d.box.accent, d);
        if ((set.fx !== undefined || set.fy !== undefined || set.fw > 0) && !('free' in set)) set.free = true;
        if (set.free && !b.free && (set.fx === undefined || set.fy === undefined)) {
            // starts where it was drawn, like the switch in the app
            const at = d.blocks.includes(b) ? M.layoutCard(d).layouts[d.blocks.indexOf(b)] : null;
            if (set.fx === undefined) b.fx = Math.round(at ? at.x : d.box.pad || 8);
            if (set.fy === undefined) b.fy = Math.round(at ? at.y : d.box.pad || 8);
        }
        for (const [k, v] of Object.entries(set)) {
            if (v === undefined) { if (base[k] === undefined || fields[k].t === 'color') delete b[k]; else b[k] = base[k]; } else b[k] = v;
            if (k === 'icon' && v !== undefined) Object.assign(b, { iconDataUrl: '', iconMeta: null, iconPixelDoc: null, ...(b.type === 'card' ? {} : { iconUseSprite: true }) });
            if (k === 'iconUseSprite' && v === false) Object.assign(b, { iconDataUrl: '', iconMeta: null, iconPixelDoc: null });
            if (k === 'panelPreset') {
                Object.assign(b, FRAME_PICTURE);
                if (b.type === 'box') Object.assign(b, { iconDataUrl: '', iconPixelDoc: null });
                const def = M.PANEL_PRESETS.find(p => p.id === b.panelPreset);
                if (def && set.frameSlice === undefined) b.frameSlice = def.border;
            }
        }
    }

    /**
     * ops, all or none: { op: "add", type, at?, set? } { op: "update", index, type?, set } { op: "delete", index }
     * { op: "move" | "duplicate", index, to? } { op: "clear" }
     * index is the place before this call, so deleting block 1 does not shift the 2 of the next op; at / to are places in the list as it is then.
     */
    function editBlocks(d, args) {
        const ops = args && args.ops;
        if (!Array.isArray(ops) || !ops.length) throw new Error('ops: expected a list like [{ "op": "add", "type": "text", "set": { "text": "Hi" } }]');
        const before = d.blocks.slice();
        const done = [];
        ops.forEach((o, n) => {
            const p = `ops[${n}]`;
            if (!isObj(o)) throw new Error(`${p}: expected an object`);
            const known = ['op', 'type', 'index', 'at', 'to', 'set'];
            const bad = Object.keys(o).filter(k => !known.includes(k));
            if (bad.length) throw new Error(`${p}: unknown ${bad.join(', ')}. Values of the block go into "set"`);
            const place = (v, max) => {
                if (v === undefined || v === null) return max;
                if (!Number.isInteger(v) || v < 0 || v > max) throw new Error(`${p}: place ${v} is not 0 to ${max}`);
                return v;
            };
            const find = () => {
                if (!Number.isInteger(o.index) || o.index < 0 || o.index >= before.length) throw new Error(`${p}: there is no block ${o.index}${before.length ? ` (0 to ${before.length - 1})` : ', the tooltip is empty'}`);
                const b = before[o.index], i = d.blocks.indexOf(b);
                if (i < 0) throw new Error(`${p}: block ${o.index} was deleted earlier in this call`);
                if (o.type !== undefined && o.type !== b.type) throw new Error(`${p}: block ${o.index} is a ${b.type}, not a ${o.type}`);
                return [b, i];
            };
            if (o.op === 'add') {
                if (!BLOCK_FIELDS[o.type]) throw new Error(`${p}: type "${o.type}" is not one of ${fieldNames(BLOCK_FIELDS)}`);
                const b = M.defaultBlock(o.type, d.box.accent, d);
                const at = place(o.at, d.blocks.length);
                if (o.set !== undefined) applyBlock(d, b, o.set, `${p} (${o.type})`);
                d.blocks.splice(at, 0, b);
                done.push({ b, op: 'added' });
            } else if (o.op === 'update') {
                const [b] = find();
                applyBlock(d, b, o.set, `${p} (${b.type})`);
                done.push({ b, op: 'updated' });
            } else if (o.op === 'delete') {
                const [b, i] = find();
                d.blocks.splice(i, 1);
                done.push({ b, op: 'deleted', was: o.index });
            } else if (o.op === 'move') {
                const [b, i] = find();
                d.blocks.splice(i, 1);
                d.blocks.splice(place(o.to, d.blocks.length), 0, b);
                done.push({ b, op: 'moved' });
            } else if (o.op === 'duplicate') {
                const [b, i] = find();
                const c = clone(b);
                delete c.mmoAbilityIdx;
                if (c.free) { c.fx = Math.min(276, (Number(c.fx) || 0) + 6); c.fy = (Number(c.fy) || 0) + 6; }
                d.blocks.splice(o.to === undefined ? i + 1 : place(o.to, d.blocks.length), 0, c);
                done.push({ b: c, op: 'duplicated' });
            } else if (o.op === 'clear') {
                d.blocks.length = 0;
                done.push({ op: 'cleared' });
            } else throw new Error(`${p}: op "${o.op}" is not one of add, update, delete, move, duplicate, clear`);
        });
        const last = done.map(x => x.b).filter(b => b && d.blocks.includes(b)).pop();
        return {
            done: done.map(({ b, op, was }) => (b ? { op, type: b.type, ...(op === 'deleted' ? { was } : { index: d.blocks.indexOf(b) }) } : { op })),
            select: last ? d.blocks.indexOf(last) : (d.blocks.length ? 0 : -1),
        };
    }

    /* ---------- Pictures ---------- */
    /** { target: "icon" | "frame" (of block index) | "background", data, meta?, doc? } - meta: { frameW, frameH, frames, fps } of a strip with the frames below each other */
    function setPicture(d, args) {
        const { target, index, data, meta, doc } = args || {};
        if (!isImg(data)) throw new Error('picture: expected a data:image/png;base64 picture');
        const strip = isObj(meta) && Number(meta.frames) > 1
            ? { frameW: meta.frameW, frameH: meta.frameH, frames: meta.frames, fps: meta.fps || 8, frameTime: Math.max(1, Math.round(20 / (meta.fps || 8))), fromPixelStudio: true } : null;
        if (target === 'background') {
            clearCardPicture(d.box);
            Object.assign(d.box, { panelPreset: 'none', bgDataUrl: data, bgMeta: strip && { ...strip, border: d.box.sliceBorder || 6 }, bgPixelDoc: doc || null });
            return { target };
        }
        const can = target === 'icon' ? ['header', 'image', 'card'] : target === 'frame' ? ['card', 'banner', 'box'] : null;
        if (!can) throw new Error('picture: target is icon, frame or background');
        const at = index === undefined || index === null ? d.blocks.findIndex(b => can.includes(b.type)) : Number(index);
        const b = d.blocks[at];
        if (!b) throw new Error(index === undefined || index === null ? `picture: no block can have a ${target} (${can.join(', ')})` : `picture: there is no block ${index}`);
        if (!can.includes(b.type)) throw new Error(`picture: block ${at} is a ${b.type}; ${target} works on ${can.join(', ')}`);
        if (target === 'icon') Object.assign(b, { iconDataUrl: data, iconMeta: strip && { ...strip, border: 2 }, iconPixelDoc: doc || null, iconUseSprite: false });
        else Object.assign(b, FRAME_PICTURE, { panelPreset: 'none', frameDataUrl: data, frameBgMeta: strip && { ...strip, border: b.frameSlice || 5 }, framePixelDoc: doc || null });
        return { target, index: at, type: b.type };
    }

    /* ---------- Reading ---------- */
    const PICTURE_KEYS = ['iconDataUrl', 'frameDataUrl', 'frameOverlayDataUrl', 'bgDataUrl'];
    const DOC_KEYS = ['iconPixelDoc', 'framePixelDoc', 'bgPixelDoc'];
    function withoutPictures(o) {
        const out = {};
        for (const [k, v] of Object.entries(o)) {
            if (PICTURE_KEYS.includes(k)) { if (v) out[k] = `[picture, ${Math.round(String(v).length * 0.75 / 1024 * 10) / 10} KB]`; } else if (DOC_KEYS.includes(k)) { if (v) out[k] = '[layers]'; } else if (v !== null && v !== undefined && !/^_/.test(k)) out[k] = v;
        }
        return out;
    }

    function describe(d, withPictures) {
        const lay = M.layoutCard(d);
        const keep = withPictures ? (o) => clone(o) : withoutPictures;
        const { box, blocks, placeholders, mmoItem, _uid, kind, mode, ...item } = d;
        return {
            ...clone(item),
            size: { width: lay.W, height: lay.H },
            box: keep(box),
            blocks: blocks.map((b, i) => { const l = lay.layouts[i]; return { index: i, ...keep(b), at: { x: l.x, y: l.y, w: l.w, h: l.h } }; }),
            placeholders: clone(placeholders || {}),
            ...(mmoItem && (mmoItem.enabled || (mmoItem.abilities || []).length) ? { rpg: keep(clone(mmoItem)) } : {}),
        };
    }

    const fieldText = (f) => (f.t === 'num' ? `number ${f.min}..${f.max}` : f.t === 'enum' ? f.values.join(' | ') : f.t === 'cols' ? 'columns' : f.t === 'gems' ? 'sockets' : f.t === 'bool' ? 'true | false' : f.t) + (f.d ? ` - ${f.d}` : '');
    const fieldList = (fields) => Object.fromEntries(Object.entries(fields).map(([k, f]) => [k, fieldText(f)]));

    function reference(args) {
        const topics = {
            templates: () => ({ templates: M.TEMPLATES.map(({ key, cat, name, desc }) => ({ key, category: cat, name, desc })) }),
            blocks: () => ({ blocks: M.BLOCK_CATALOG.map(({ type, name, desc }) => ({ type, name, desc, set: fieldList(BLOCK_FIELDS[type]) })) }),
            style: () => ({
                style: { theme: M.THEMES.map(t => t.id).join(' | '), ...fieldList(STYLE_FIELDS) },
                themes: M.THEMES.map(({ id, name, accent, bg }) => ({ id, name, accent, bg })),
                frames: M.PANEL_PRESETS.map(({ id, name }) => ({ id, name })),
                icons: M.ICON_PRESETS, animations: M.FX_OPTIONS.map(f => f.id),
            }),
            item: () => ({
                item: fieldList(ITEM_FIELDS),
                placeholders: { how: '{key} in any text; source: %papi_placeholder%, MMO:STAT or a fixed value; preview: sample for the editor. %papi% also works directly in a text.', sources: M.QUICK_PRESET_GROUPS.map(g => ({ group: g.group, sources: g.items.map(i => i.source) })) },
            }),
            rpg: () => {
                const only = args && args.plugin;
                if (only && !M.RPG_PLUGINS[only]) throw new Error(`plugin: "${only}" is not one of ${Object.keys(M.RPG_PLUGINS).join(', ')}`);
                return { rpg: { ...fieldList(RPG_FIELDS), lore: 'text or list of lines', abilities: '[{ type, mode, cooldown, mana, damage }] - replaces all' }, plugins: Object.entries(M.RPG_PLUGINS).filter(([k]) => !only || k === only).map(([k, p]) => ({ plugin: k, name: p.label, file: p.yamlPath, rule: p.rulePlaceholder, modes: p.triggers, ...(only || k !== 'mmoitems' ? { skills: p.skills } : { skills: `${p.skills.length} (ask with plugin: "mmoitems")` }) })) };
            },
        };
        const topic = (args && args.topic) || 'all';
        if (topic === 'all') return Object.assign({}, ...Object.values(topics).map(f => f()));
        if (!topics[topic]) throw new Error(`topic: "${topic}" is not one of all, ${Object.keys(topics).join(', ')}`);
        return topics[topic]();
    }

    /* ---------- Review ---------- */
    const PANEL_FILL = { ore_dark: '#1c1d21', parchment: '#23160d', cyber_neon: '#0c1824', frost_crystal: '#0f1f30', crimson_rivet: '#1a0b10', emerald_vine: '#0e1f17', obsidian_rune: '#140c21', tavern_wood: '#1f130a' };
    const PHONE_HEIGHT = 200;   // the Bedrock Mobile view of the app shrinks taller cards to this
    const lum = (h) => { const [r, g, b] = M.hexToRgb(h).map(v => { const c = v / 255; return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4; }); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
    const contrast = (a, b) => { const x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };
    const mix = (top, under, a) => { const x = M.hexToRgb(top), y = M.hexToRgb(under); return M.rgbToHex(x.map((v, i) => v * a + y[i] * (1 - a))); };

    /** Every text of the card as the renderer places it: { index, field, raw, x, y, w (room), scale, color, align, wrap? } */
    function textFields(d, layouts) {
        const out = [], box = d.box;
        for (const { idx: index, x, y, w: bw, h, b } of layouts) {
            const add = (field, raw, o) => { if (raw !== undefined && raw !== null && String(raw) !== '') out.push({ index, field, raw: String(raw), align: 'left', scale: 1, ...o }); };
            if (b.type === 'header') {
                const pos = b.iconPos || 'left', sz = [16, 32, 40, 48].includes(Number(b.iconSize)) ? Number(b.iconSize) : 32;
                const ic = pos === 'none' ? 0 : (b.iconFrame ? sz + 4 : sz), top = pos === 'top';
                const tx = pos === 'left' ? x + ic + 7 : x, w = top || pos === 'none' ? bw : Math.max(40, bw - ic - 7), ty = top ? y + ic + 4 : y + 2, align = top ? 'center' : 'left';
                add('title', b.title, { x: tx, y: ty, w, scale: b.titleLarge ? 2 : 1, bold: b.titleBold, color: b.titleColor || box.accent, align });
                add('subtitle', b.subtitle, { x: tx, y: ty + M.headerStep(b), w, color: b.subColor || box.label, align });
            } else if (b.type === 'big_stats') {
                const step = Math.floor(bw / Math.max(1, b.cols.length)), w = Math.max(20, step - 4), small = Number(b.valScale) === 1;
                b.cols.forEach((c, i) => {
                    add(`cols[${i}].val`, c.val || '0', { x: x + i * step, y, w, scale: small ? 1 : 2, color: c.color || '#ffffff', align: b.align === 'center' ? 'center' : 'left' });
                    add(`cols[${i}].label`, c.label, { x: x + i * step, y: y + (small ? 10 : 18), w, color: box.label, align: b.align === 'center' ? 'center' : 'left' });
                });
            } else if (b.type === 'text') add('text', b.text, { x, y, w: bw, scale: Number(b.scale) === 2 ? 2 : 1, bold: b.bold, color: b.color || box.text, align: b.align || 'left', wrap: true });
            else if (b.type === 'bar') add('label', b.label, { x, y: y + 2, w: Math.max(24, bw - 26 - (b.showNumbers ? M.measureRuns(M.parseRuns(`${b.value}/${b.max}`), 1) + 6 : 0)), color: box.text });
            else if (b.type === 'card') {
                const pos = b.iconPos || 'left', has = pos !== 'none' && (isImg(b.iconDataUrl) || (b.icon && b.icon !== 'none'));
                const lp = has && pos === 'left' ? 26 : 6, rp = has && pos === 'right' ? 26 : 6, w = Math.max(32, bw - lp - rp);
                add('title', b.title, { x: x + lp, y: y + 6, w, color: b.titleColor || box.accent });
                add('rightTag', b.rightTag, { x: x + lp, y: y + 6, w, color: box.label, align: 'right', beside: 'title' });
                add('subtitle', b.subtitle, { x: x + lp, y: y + 6 + M.cardStep(b), w, color: box.label });
                add('body', b.body, { x: x + lp, y: y + 8 + M.cardStep(b) + (b.subtitle ? 10 : 0), w, color: box.text, wrap: true });
            } else if (b.type === 'banner' || b.type === 'stats') {
                const p = b.type === 'banner' ? 5 : 0, ty = b.type === 'banner' ? y + Math.max(2, Math.floor((h - 7) / 2)) : y + 1;
                add('left', b.left, { x: x + p, y: ty, w: bw - p * 2, color: b.type === 'banner' ? b.textColor || box.accent : b.leftColor || box.text });
                add('right', b.right, { x: x + p, y: ty, w: bw - p * 2, color: b.type === 'banner' ? b.textColor || box.accent : b.rightColor || box.accent, align: 'right', beside: 'left' });
            }
        }
        for (const f of out) {
            f.shown = M.hasDynamicToken(f.raw) ? M.resolvePreviewText(f.raw, d) : f.raw;
            let runs = M.parseRuns(f.shown.replace(/\n/g, ' '), f.color, f.bold);
            if (f.wrap) {
                const lines = M.wrapLines(f.shown, f.w, f.color, f.scale, !!f.bold);
                f.used = Math.max(0, ...lines.map(l => M.measureRuns(l, f.scale)));
                f.h = lines.length * M.lineStep(f.shown, f.scale) - 1;
            } else {
                if (f.scale === 2 && M.measureRuns(runs, 2) > f.w) f.scale = 1;
                f.used = M.measureRuns(runs, f.scale);
                f.h = 7 * f.scale;
            }
            f.colors = [...new Set(M.parseRuns(f.shown, f.color, f.bold).filter(r => r.ch.trim()).map(r => r.color))];
            f.left = f.align === 'right' ? f.x + f.w - f.used : f.align === 'center' ? f.x + Math.max(0, Math.floor((f.w - f.used) / 2)) : f.x;
        }
        return out;
    }

    /** The colour behind a point of block `index`; null when a picture is there */
    function colorBehind(d, layouts, index, px, py) {
        let c = isImg(d.box.bgDataUrl) ? null : (PANEL_FILL[d.box.panelPreset] || d.box.bg);
        for (const l of layouts.slice(0, index + 1)) {
            const b = l.b;
            if (!['box', 'card', 'banner'].includes(b.type) || px < l.x || py < l.y || px >= l.x + l.w || py >= l.y + l.h) continue;
            if (isImg(b.frameDataUrl) || (b.type === 'box' && isImg(b.iconDataUrl))) { c = null; continue; }
            if (b.panelPreset && b.panelPreset !== 'none') { c = PANEL_FILL[b.panelPreset] || b.bgColor || d.box.card; continue; }
            const col = b.bgColor || (b.type === 'banner' ? d.box.accent : d.box.card);
            const a = b.type === 'card' ? 1 : Math.max(0, Math.min(1, b.bgAlpha == null ? (b.type === 'box' ? 0.78 : 0.18) : Number(b.bgAlpha)));
            c = a >= 1 ? col : (c ? mix(col, c, a) : (a > 0.85 ? col : null));
        }
        return c;
    }

    const LIVE_SLOTS = 16;                                                        // BedrockTooltipBridge.rewriteBedrock
    const LIVE_SWAPPED = '\u00B7\u2022\u2013\u2014\u00D7\u2605\u2726\u2018\u2019\u201C\u201D\u26A1\u2764\uFE0F';   // .sanitizeAscii has a stand-in for these
    const LONG_NAME = 'Long_Player_Name';   // 16 characters, the most a player name can have
    const meets = (a, b) => a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;

    /** Findings with a fix each; ids: other tooltip ids that are in use */
    function review(d, ids) {
        const found = [];
        const say = (level, block, issue, fix) => found.push({ level, ...(block == null ? {} : { block, type: d.blocks[block].type }), issue, fix });
        const { W, H, layouts } = M.layoutCard(d);
        const texts = textFields(d, layouts);
        const name = (f) => `${f.field} "${f.shown.replace(/\n/g, ' ').slice(0, 32)}"`;

        if (!d.blocks.length) say('error', null, 'The tooltip is empty.', 'Add blocks with tt_edit_blocks, or start from a template.');

        // text that does not fit
        for (const f of texts) {
            if (!f.wrap && f.used > f.w) say(M.hasDynamicToken(f.raw) ? 'warning' : 'error', f.index, `${name(f)} is ${f.used} px wide, there is room for ${f.w}.`, 'Shorten it, make the card wider (tt_set_style width), or use the smaller size.');
            else if (f.left + f.used > W - 2) say('error', f.index, `${name(f)} runs over the right edge of the card.`, 'Move the block left, set a smaller fw, or make the card wider.');
            const mate = f.beside && texts.find(t => t.index === f.index && t.field === f.beside);
            if (mate && mate.used + f.used + 4 > f.w && f.used <= f.w && mate.used <= f.w) say('error', f.index, `${name(mate)} and ${name(f)} touch: ${mate.used} + ${f.used} px in ${f.w}.`, 'Shorten one of them or make the card wider.');
            const long = f.raw.replace(/\{([a-zA-Z0-9_]+)\}/g, (all, k) => { const e = (d.placeholders || {})[k]; return /player_(name|displayname)/.test((e && e.source) || '') ? LONG_NAME : all; }).replace(/%player_(name|displayname)%/g, LONG_NAME);
            if (long !== f.raw && !f.wrap) {
                const w = M.measureRuns(M.parseRuns(M.resolvePreviewText(long, d), f.color, f.bold), f.scale);
                if (w > f.w && f.used <= f.w) say('warning', f.index, `${f.field}: a 16 character player name needs ${w} px, there is room for ${f.w}. It would be cut.`, 'Give the name its own line or shorten the text around it.');
            }
        }

        // free blocks: outside, or on top of other text
        const boxes = texts.map(f => ({ f, x: f.left, y: f.y, w: f.used, h: f.h }));
        for (const l of layouts) {
            if (!l.free) continue;
            if (!['text', 'spacer'].includes(l.b.type) && l.x + l.w > W) say('error', l.idx, `It is ${l.x + l.w - W} px wider than the card.`, 'Move it left, or set a smaller fw / w.');
        }
        const seen = new Set();
        for (let i = 0; i < boxes.length; i++) for (let j = i + 1; j < boxes.length; j++) {
            const a = boxes[i], b = boxes[j];
            if (a.f.index === b.f.index || !(d.blocks[a.f.index].free || d.blocks[b.f.index].free) || !meets(a, b)) continue;
            const key = `${a.f.index}/${b.f.index}`;
            if (seen.has(key)) continue;
            seen.add(key);
            say('error', b.f.index, `${name(b.f)} is drawn over ${name(a.f)} of block ${a.f.index}.`, 'Move one of the two blocks.');
        }
        for (const l of layouts) {
            if (l.b.type !== 'box' && l.b.type !== 'image') continue;
            const solid = l.b.type === 'image' || l.b.bgAlpha == null || Number(l.b.bgAlpha) > 0.4 || isImg(l.b.frameDataUrl);
            const hit = solid && boxes.find(t => t.f.index < l.idx && t.f.used > 0 && meets(t, { x: l.x, y: l.y, w: l.w, h: l.h }));
            if (hit) say('error', l.idx, `This ${l.b.type} covers ${name(hit.f)} of block ${hit.f.index}.`, l.b.type === 'box' ? 'Move the box before that block in the list (op move): later blocks are drawn on top.' : 'Move the image or the text.');
        }

        // colours
        for (const f of texts) {
            const back = colorBehind(d, layouts, f.index, f.left + Math.min(2, f.used), f.y + 3);
            if (!back) continue;
            const worst = f.colors.map(c => [contrast(c, back), c]).sort((a, b) => a[0] - b[0])[0];
            const need = f.scale === 2 ? 3 : 4.5;
            if (worst && worst[0] < need) say(worst[0] < 3 ? 'warning' : 'info', f.index, `${name(f)}: ${worst[1]} on ${back} has a contrast of ${worst[0].toFixed(1)}, readable is ${need} or more.`, 'Use a lighter text colour or a darker background.');
        }

        // size on a phone
        if (H > PHONE_HEIGHT) say(H > PHONE_HEIGHT * 1.35 ? 'warning' : 'info', null, `The card is ${H} px tall. Bedrock on a phone shrinks it to ${Math.round(PHONE_HEIGHT / H * 100)}%.`, 'Remove or merge blocks, or lower gap and pad.');

        // live values: KaizerCore writes every line with a {key} or %papi% into the card, Bedrock has room for 16 of them
        const live = texts.flatMap(f => (f.wrap ? f.raw.split('\n') : [f.raw]).filter(M.hasDynamicToken).map(line => ({ f, line })));
        if (live.length > LIVE_SLOTS) say('error', live[LIVE_SLOTS].f.index, `${live.length} lines have live values. Bedrock shows only the first ${LIVE_SLOTS}.`, 'Write fixed text where nothing changes, or put two values on one line.');
        for (const { f, line } of live) {
            const fixed = line.replace(/\{[a-zA-Z0-9_]+\}|%[a-zA-Z0-9_.:-]+%/g, '').replace(/[&\u00A7]#?[0-9a-fk-or]{1,6}/gi, '');
            const lost = [...new Set(Array.from(fixed).filter(c => c.codePointAt(0) > 126 && !M.isThai(c) && !LIVE_SWAPPED.includes(c)))];
            if (lost.length) say('warning', f.index, `${f.field}: ${lost.slice(0, 6).join(' ')} will be missing on Java. A line with a live value can only show English, Thai, digits and signs there.`, 'Move the live value to a line of its own.');
        }
        const keys = new Set();
        const every = JSON.stringify(d.blocks.map(b => { const o = {}; for (const k of TEXT_KEYS) o[k] = b[k]; o.cols = b.cols; return o; }));
        for (const m of every.matchAll(/\{([a-zA-Z0-9_]+)\}/g)) keys.add(m[1]);
        for (const k of keys) {
            const e = (d.placeholders || {})[k], src = isObj(e) ? e.source : e;
            if (!src || !String(src).trim()) say('warning', null, `{${k}} has no source: it shows "${M.guessPreviewSample(k, '', d)}" in game until a plugin sets it.`, `tt_set_item placeholders { "${k}": { "source": "%papi%, MMO:STAT or a fixed value" } }, or set it with /kcore tooltip ${k} <value>.`);
        }
        for (const k of Object.keys(d.placeholders || {})) if (!keys.has(k)) say('info', null, `{${k}} is defined but no block uses it.`, `Use it, or remove it with tt_set_item placeholders { "${k}": null }.`);
        const mi = isObj(d.mmoItem) ? d.mmoItem : null, on = !!(mi && mi.enabled);
        const usesMmo = Object.entries(d.placeholders || {}).some(([k, e]) => keys.has(k) && /^MMO:/i.test((isObj(e) ? e.source : e) || ''));
        if (usesMmo && !on && !String(d.mmoRule || '').trim()) say('warning', null, 'It shows MMOItems values, but nothing connects it to an item.', 'Set mmoRule (tt_set_item), or make the item with tt_set_rpg.');

        // which items show it
        if (!on && !String(d.mmoRule || '').trim() && !String(d.itemModel || '').trim()) say('info', null, 'Only items from the /give command will show it.', 'For items of a plugin set mmoRule or itemModel (tt_set_item), or make the item with tt_set_rpg.');
        if (!/^[a-z0-9_]+$/.test(String(d.id || ''))) say('warning', null, `The id "${d.id}" becomes "${String(d.id || 'tooltip').toLowerCase().replace(/[^a-z0-9_]/g, '_') || 'tooltip'}" in the pack.`, 'Use only a-z, 0-9 and _ (tt_set_item id).');
        if (Array.isArray(ids) && ids.includes(d.id)) say('warning', null, `Another tooltip also has the id "${d.id}": exported together, one replaces the other.`, 'Change one id with tt_set_item.');
        if (on) {
            const meta = M.getRpgPluginMeta(mi), used = new Set();
            if (!String(mi.itemId || '').trim()) say('error', null, 'The RPG item has no id.', 'tt_set_rpg itemId.');
            (mi.abilities || []).forEach((a) => {
                if (used.has(a.mode)) say('error', null, `Two abilities use ${a.mode}: ${meta.label} runs only one.`, 'Give each ability its own mode.');
                used.add(a.mode);
                if (a.type && !meta.skills.some(s => s.toUpperCase() === String(a.type).toUpperCase())) say('info', null, `"${a.type}" is not a skill that comes with ${meta.label}.`, 'Fine for a skill of your own; otherwise pick one from tt_reference topic "rpg".');
            });
        }
        if (M.fallbackIsGuess()) {
            const odd = [...new Set(texts.flatMap(f => Array.from(f.shown)).filter(c => c.trim() && c !== '&' && !M.PIXEL_FONT[c] && !M.isThai(c)))];
            if (odd.length) say('info', null, `${odd.slice(0, 8).join(' ')}: the width of these characters is estimated while the app is closed.`, 'Check once with the app open (tt_review or studio_capture_preview).');
        }

        const order = { error: 0, warning: 1, info: 2 };
        found.sort((a, b) => order[a.level] - order[b.level] || (a.block ?? -1) - (b.block ?? -1));
        const count = (l) => found.filter(f => f.level === l).length;
        return {
            score: Math.max(0, 100 - count('error') * 20 - count('warning') * 8 - Math.min(10, count('info') * 2)),
            errors: count('error'), warnings: count('warning'), notes: count('info'),
            size: { width: W, height: H }, phoneScale: Math.min(100, Math.round(PHONE_HEIGHT / H * 100)),
            findings: found,
        };
    }

    root.KzTooltipOps = { BLOCK_FIELDS, STYLE_FIELDS, ITEM_FIELDS, RPG_FIELDS, reference, describe, review, setStyle, setItem, setRpg, editBlocks, setPicture };
})(typeof window !== 'undefined' ? window : globalThis);
