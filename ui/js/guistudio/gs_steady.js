/* ========================================
   GUI Studio: pages that stay on the Bedrock screen

   Bedrock closes a form with every press, so a page that is a form goes and comes back each time. Here the page
   lies on the HUD, where nothing closes it, and an empty form with only its buttons takes the presses.
   Both are made from the finished form page (bedrockUiFiles), so places, sizes, letters and "Fill the screen" are
   the same. KaizerCore (BedrockHudMenus.renderPage) writes the page into boss bar names:
     bar 0      KZHP + four letters of the page
     bar n + 1  KZHS + what the form has for button n: "kzs05|Text", for a picture its path behind the marker
   The client puts 3 bytes in front of a name, which is why the counts below start at 3.
   ======================================== */
(function () {
    'use strict';
    const GS = window.GS = window.GS || {};

    const FRONT = 3, TAG = 'KZHS'.length;
    const full = { type: 'panel', size: ['100%', '100%'] };
    const name = (when) => ({ binding_type: 'collection', binding_collection_name: 'boss_bars', binding_name: '#bossName', binding_condition: when });
    const view = (from, to, when) => ({ binding_type: 'view', source_property_name: from, target_property_name: to, binding_condition: when });
    const isButton = (key, def) => /\.form_btn_base$/.test(key) || def.type === 'button';

    /** What stands behind the marker of a bar, as `target` */
    const behind = (marker, target, when) => [name(when), view(`('%.${FRONT + TAG + marker}s' * #bossName)`, '#hd', when), view('(#bossName - #hd)', target, when)];

    function hudBindings(list, slot) {
        // what decides whether a control is seen has to be read while it is hidden too
        const when = list.some(b => b.target_property_name === '#visible') ? 'always' : 'always_when_visible';
        const picture = list.some(b => b.binding_name === '#form_button_texture');
        if (picture) return behind(`kzs${String(slot).padStart(2, '0')}|`.length, '#texture', 'always_when_visible');
        const out = [];
        list.forEach(b => {
            if (b.binding_type === 'collection_details') return;
            if (b.binding_name === '#form_button_text') { out.push(name(when)); return; }
            const src = String(b.source_property_name || '');
            const cut = src.match(/^\(#form_button_text - '(kzs\d+\|)'\)$/) || src.match(/^\(\(#form_button_text - '(kzs\d+:1\|)'\) - 'kzs\d+:0\|'\)$/);
            if (cut) out.push(...behind(cut[1].length, b.target_property_name, when).slice(1));
            else out.push(Object.assign({}, b, src ? { source_property_name: src.replace(/#form_button_text/g, '#bossName') } : {}, /form_button|kz_text/.test(src) ? { binding_condition: when } : {}));
        });
        return out;
    }

    const each = (list, f) => list.map(c => Object.assign({}, ...Object.entries(c).map(([k, v]) => f(k, v)).filter(Boolean))).filter(c => Object.keys(c).length);

    /** The page's file with boss bars in place of form buttons; id: its four letters */
    function toHud(doc, id) {
        const walk = (key, def, slot) => {
            if (!def || typeof def !== 'object' || Array.isArray(def) || def.anim_type) return { [key]: def };
            const d = Object.assign({}, def);
            if (d.collection_index != null) { slot = d.collection_index; d.collection_index = slot + 1; }
            if (d.collection_name === 'form_buttons') d.collection_name = 'boss_bars';
            if (Array.isArray(d.bindings)) d.bindings = hudBindings(d.bindings, slot);
            if (d.bindings && !d.bindings.length) delete d.bindings;
            const button = isButton(key, def);
            if (Array.isArray(d.controls)) d.controls = each(button ? d.controls.filter(c => /^(default|label)(@|$)/.test(Object.keys(c)[0])) : d.controls, (k, v) => walk(k, v, slot));
            if (button) {
                ['default_control', 'hover_control', 'pressed_control', 'sound_name', 'sound_volume', 'button_mappings'].forEach(k => { delete d[k]; });
                d.type = 'panel';
            }
            return { [button ? key.split('@')[0] : key]: d };
        };
        const out = {};
        Object.keys(doc).forEach(k => { out[k] = k === 'namespace' ? doc[k] : walk(k, doc[k], -1)[k]; });
        out.shown = Object.assign({}, full, {
            visible: false,
            bindings: [name('always'), view(`('%.${FRONT}s' * #bossName)`, '#p0', 'always'), view(`('%.${FRONT + 8}s' * #bossName)`, '#p1', 'always'), view('(#p1 - #p0)', '#sig', 'always'), view(`(#sig = 'KZHP${id}')`, '#visible', 'always')],
            controls: [{ [`page@${doc.namespace}.screen`]: {} }]
        });
        return out;
    }

    /** The page's file with nothing left but its buttons, and those only light up under the pointer */
    function toTouch(doc, solid) {
        const light = (alpha) => ({ color: [1, 1, 1], alpha });
        const walk = (key, def) => {
            if (!def || typeof def !== 'object' || Array.isArray(def)) return null;
            if (isButton(key, def)) return { [key]: Object.assign({}, def, { controls: [{ default: full }, { [`hover@${solid}`]: light(0.12) }, { [`pressed@${solid}`]: light(0.22) }] }) };
            if (!Array.isArray(def.controls)) return null;
            const controls = each(def.controls, walk);
            return controls.length ? { [key]: Object.assign({}, def, { controls }) } : null;
        };
        const out = { namespace: doc.namespace, menu: (walk('menu', doc.menu) || { menu: full }).menu };
        out.screen = Object.assign({}, full, { controls: [{ [`menu@${doc.namespace}.menu`]: { layer: 1 } }] });
        GS.Smooth.keepReading(out);
        return out;
    }

    GS.Steady = { toHud, toTouch };
})();
