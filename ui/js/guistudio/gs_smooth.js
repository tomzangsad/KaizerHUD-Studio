/**
 * "Smooth pages" on Bedrock (project.settings.bedrockSmooth): pages of one set follow each other without a flash.
 *
 * - Only the page that is open is built. (Otherwise every page of every set is built, hidden, each time a form opens.)
 * - The game's own slide-in of a form is off, and a page opened from another page of the set does not play its opening
 *   again: KaizerCore says so in the form's text ("kz1|" instead of "kz0|").
 * - A control reads its own form button by its number, instead of every button carrying a copy of all controls.
 * - Lists and free areas move on the player's own device, by a bar or by pulling them (see slide). Where they start
 *   comes from the form's text, so a page can open again at the place it was left.
 * - A dropdown opens and closes on the player's own device; only the choice goes to the server.
 * - A page with a field to type in (input.bedrockInline) is sent as a fill-in form (CustomForm) instead of a list of
 *   buttons and drawn the same way (see toFill): a pressed button brings along what was typed.
 */
(function () {
    'use strict';
    const GS = window.GS = window.GS || {};

    const on = (p) => !!(p && p.settings && (p.settings.bedrockSmooth || p.settings.bedrockSteadyAll));   // pages that stay are built on it
    const WHITE = { type: 'image', texture: 'textures/ui/white_background', keep_ratio: false };
    const TL = { anchor_from: 'top_left', anchor_to: 'top_left' };

    /** Text of the form: "kz1|1250|1000|": opened from another page?, then where each slider starts (1000 to 2000) */
    const HEAD = 4, STEP = 5;
    const again = (yes) => `(('%.3s' * #kz_form) = 'kz${yes ? 1 : 0}')`;

    /**
     * Builds `target` only while the open form is this page: the panel makes as many children as its list has names,
     * and the list is the full one or the empty one.
     * fill: a fill-in form has no text of its own, its words stand in the title behind the marker
     */
    function lazyPage(target, marker, state, fill) {
        const mine = `(not ((#kz_title - '${marker}') = #kz_title))`;
        return {
            type: 'collection_panel', size: ['100%', '100%'], anchor_from: 'center', anchor_to: 'center',
            factory: { name: 'factory', control_ids: { page: `@${target}` } },
            property_bag: { '#true': ['page'], '#false': [] },
            bindings: [
                { binding_name: '#false' }, { binding_name: '#true' },
                // read once: the page before this one clears the title when it goes, and that emptied the new page
                { binding_name: '#title_text', binding_name_override: '#kz_title', binding_type: 'global', binding_condition: 'once' },
                fill ? { binding_type: 'view', source_property_name: `(#kz_title - '${marker}')`, target_property_name: '#kz_form' }
                    : { binding_name: '#form_text', binding_name_override: '#kz_form', binding_type: 'global', binding_condition: 'once' },
                { binding_type: 'view', source_property_name: `('#' + ${state == null ? mine : `(${mine} and ${again(state)})`})`, target_property_name: '#collection_length' }
            ]
        };
    }

    /** The form button a control belongs to, from the marker in its bindings */
    function slotOf(def) {
        const m = JSON.stringify(def).match(/kz[sh](\d+)[|:]/);
        return m ? parseInt(m[1], 10) : -1;
    }

    /** One control that reads form button number `slot` */
    function numbered(entry) {
        const key = Object.keys(entry)[0], def = entry[key], slot = slotOf(def);
        if (slot < 0) return entry;
        const { offset, size, layer, anchor_from, anchor_to, ...rest } = def;
        return {
            [`n_${key.split('@')[0]}`]: {
                type: 'stack_panel', collection_name: 'form_buttons', ...TL,
                offset: offset || [0, 0], size: size || ['100%', '100%'], ...(layer != null ? { layer } : {}),
                controls: [{ [key]: { ...rest, size: ['100%', '100%'], collection_index: slot } }]
            }
        };
    }

    /** The number of a list's start in the form's text, as `target` */
    const startOf = (index, target) => {
        const at = HEAD + index * STEP;
        return { binding_type: 'view', source_property_name: `(('%.${at + 4}s' * #form_text) - ('%.${at}s' * #form_text))`, target_property_name: target, binding_condition: 'once' };
    };

    /* ───────────── slider ───────────── */

    const rgb = (hex) => { const h = String(hex || '#888888').replace('#', ''); return [0, 2, 4].map(i => Math.round(parseInt(h.slice(i, i + 2), 16) / 255 * 1000) / 1000 || 0); };
    const mix = (c, to, k) => c.map(v => Math.round((v + (to - v) * k) * 1000) / 1000);

    /** A plate with a dark edge and a light upper side, or the user's own picture */
    function plate(color, texture, lit) {
        if (texture) return { ...WHITE, texture, size: ['100%', '100%'], ...(lit ? { color: [1, 1, 1] } : {}) };
        const c = lit ? mix(rgb(color), 1, 0.18) : rgb(color);
        return {
            ...WHITE, size: ['100%', '100%'], color: mix(c, 0, 0.78),
            controls: [
                { face: { ...WHITE, size: ['100% - 2px', '100% - 2px'], anchor_from: 'center', anchor_to: 'center', color: c, layer: 1 } },
                { light: { ...WHITE, size: ['100% - 2px', '1px'], anchor_from: 'top_middle', anchor_to: 'top_middle', offset: ['0px', '1px'], color: mix(c, 1, 0.35), layer: 2 } },
                { shade: { ...WHITE, size: ['100% - 2px', '1px'], anchor_from: 'bottom_middle', anchor_to: 'bottom_middle', offset: ['0px', '-1px'], color: mix(c, 0, 0.35), layer: 2 } }
            ]
        };
    }

    /**
     * The bar. name: unique on the page, wide: sideways, len / thick: size, knob: length of the handle,
     * index: which number of the form's text says where it starts.
     */
    function slider(name, o) {
        const btn = `button.${name}`, wide = o.wide;
        const len = Math.max(1, Number(o.len) || 1);
        const knob = Math.min(Math.max(1, Number(o.knob) || 1), Math.max(1, Math.floor(len * 0.85)));
        const q = Math.min(0.98, knob / len);
        const pct = (v) => Math.round(v * 100000) / 1000 + '%';
        const knobSize = wide ? [pct(q / (1 - q)), '100%'] : ['100%', pct(q / (1 - q))];
        const rail = (lit) => ({
            type: 'panel', size: wide ? [pct(1 / (1 - q)), '100%'] : ['100%', pct(1 / (1 - q))],
            controls: [{ rail: { type: 'panel', size: wide ? ['100%', '40%'] : ['40%', '100%'], controls: [{ plate: plate(o.track, o.trackTexture, lit) }] } }]
        });
        const less = wide ? 'button.menu_left' : 'button.menu_up', more = wide ? 'button.menu_right' : 'button.menu_down';
        return {
            // the handle stays inside the bar: the slider itself is one handle shorter
            type: 'slider', size: wide ? [pct(1 - q), '100%'] : ['100%', pct(1 - q)], anchor_from: 'center', anchor_to: 'center',
            focus_enabled: true, always_handle_pointer: true, always_listen_to_input: false,
            slider_name: btn, slider_track_button: btn, slider_direction: wide ? 'horizontal' : 'vertical', slider_steps: 0, slider_select_on_hover: false,
            slider_small_decrease_button: 'slider.small_decrease', slider_small_increase_button: 'slider.small_increase',
            slider_selected_button: 'slider.selected', slider_deselected_button: 'slider.deselected',
            slider_box_control: 'box', default_control: 'rail', hover_control: 'rail_over',
            property_bag: { '#slider_value': 0, '#part': 0.001 },
            bindings: [
                { binding_name: '#part' },
                { binding_name: '#form_text', binding_condition: 'once' },
                startOf(o.index, '#start'),
                { binding_type: 'view', source_property_name: '((#start - 1000) * #part)', target_property_name: '#slider_value', binding_condition: 'once' }
            ],
            button_mappings: [
                { from_button_id: 'button.menu_select', to_button_id: btn, mapping_type: 'pressed', button_up_right_of_first_refusal: true },
                { from_button_id: 'button.menu_ok', to_button_id: 'slider.selected', mapping_type: 'focused' },
                { from_button_id: 'button.menu_cancel', to_button_id: 'slider.deselected', mapping_type: 'focused' },
                { from_button_id: more, to_button_id: 'slider.small_increase', mapping_type: 'pressed', ignore_input_scope: true },
                { from_button_id: less, to_button_id: 'slider.small_decrease', mapping_type: 'pressed', ignore_input_scope: true }
            ],
            controls: [
                {
                    box: {
                        type: 'slider_box', layer: 4, size: knobSize, anchor_from: 'center', anchor_to: 'center',
                        default_control: 'default', hover_control: 'hover', indent_control: 'indent', locked_control: 'locked',
                        controls: [
                            { default: plate(o.handle, o.handleTexture, false) }, { hover: plate(o.handle, o.handleTexture, true) },
                            { indent: plate(o.handle, o.handleTexture, true) }, { locked: plate(o.handle, o.handleTexture, false) }
                        ]
                    }
                },
                { rail: rail(false) }, { rail_over: { ...rail(true), visible: false } }
            ]
        };
    }

    /** The player pulls what is in it with a finger or the mouse. It starts on free ground, not on a button. */
    const pulled = (way, o) => ({
        type: 'input_panel', draggable: way, ...TL, layer: 1, ...o,
        button_mappings: [{ from_button_id: 'button.menu_select', to_button_id: 'button.menu_select', mapping_type: 'pressed', button_up_right_of_first_refusal: true }]
    });

    /**
     * A window onto a larger content. All of it is worked out on the player's device, nothing is sent:
     * - a free area (skill tree, map) has no bar, the content is pulled around;
     * - a list on its side has a slider, the content follows its value, and it can be pulled as well (the bar stays);
     *   the game's own limit (contained) lets a control move only right and down from where it starts, so there is none;
     * - an upright list on a touch screen is the game's own scrolling (it can be pulled by its buttons too) with a bar
     *   that looks like ours. With a mouse it has the slider, which can open at the place it was left.
     * a: { x, y, w, h, layer }, content: controls (put into doc, namespace ns), cw / ch: its size, bar: see barOf,
     * index: see slider (sideways first)
     */
    function slide(doc, ns, slug, a, content, cw, ch, bar, index) {
        const [vw, vh] = windowOf(a, bar), view = `view_${slug}`, list = `list_${slug}`, FULL = ['100%', '100%'];
        // one entry for each way it moves; moves are measured in sizes of the window
        const ways = [true, false].filter(wide => bar.both || wide === bar.wide).map((wide, i) => {
            const len = Math.max(1, wide ? vw : vh), all = Math.max(len, wide ? cw : ch), end = i ? '_y' : '';
            const rawKnob = Math.max(12, Math.min(Math.round(len * 0.5), Math.round(len * len / all)));
            const knob = Math.min(rawKnob, Math.max(1, Math.floor(len * 0.85)));
            return {
                wide, len, index: index + i, rail: `rail_${slug}${end}`, name: `kz_${slug}${end}`, value: `#slider_value${end}`, part: `#travel${end}`,
                travel: Math.max(0, (all - len) / len), knob,
                target: wide ? '#anchored_offset_value_x' : '#anchored_offset_value_y'
            };
        });
        const inner = (o) => ({ [`list@${ns}.${list}`]: o }), m = ways[0], out = [];
        doc[list] = { type: 'panel', size: FULL, controls: content };
        // the window reads the values from the panels that hold the sliders, the content reads them from the window
        const port = (o, kid) => ({
            type: 'panel', ...TL, offset: [0, 0], size: [vw, vh], layer: 1, clips_children: true, ...o,
            bindings: ways.map(w => ({ binding_type: 'view', source_control_name: w.rail, resolve_sibling_scope: true, source_property_name: '#slider_value', target_property_name: w.value })),
            controls: [{
                content: {
                    type: 'panel', ...TL, size: [cw, ch], use_anchored_offset: true,
                    property_bag: Object.assign({}, ...ways.map(w => ({ [w.part]: Math.round(w.travel * 10000) / 10000, [w.target]: 0 }))),
                    bindings: ways.flatMap(w => [
                        { binding_name: w.part },
                        { binding_type: 'view', source_control_name: view, source_property_name: w.value, target_property_name: w.value },
                        { binding_type: 'view', source_property_name: `(0 - (${w.value} * ${w.part}))`, target_property_name: w.target }
                    ]),
                    controls: [kid]
                }
            }]
        });
        // names are looked up on the whole page: every slider needs its own
        const railOf = (w, o, look) => ({
            [w.rail]: {
                type: 'panel', ...o,
                bindings: [{ binding_type: 'view', source_control_name: `slider_${w.name}`, source_property_name: '#slider_value', target_property_name: '#slider_value' }],
                controls: [{ [`slider_${w.name}`]: look(slider(w.name, { ...bar, wide: w.wide, knob: w.knob, len: w.len, index: w.index })) }]
            }
        });

        const pull = (way) => ({ pull: pulled(way, { size: FULL, controls: [inner({ size: FULL })] }) });
        if (bar.free) {
            const moves = ways.filter(w => w.travel > 0), way = moves.length > 1 ? 'both' : moves.length && !moves[0].wide ? 'vertical' : 'horizontal';
            out.push({ [view]: port({}, moves.length ? pull(way) : inner({ size: FULL })) });
            // nothing of these sliders is seen or can be touched: they only know where the page was left
            const hidden = (bar1) => {
                const none = () => ({ type: 'panel', size: FULL });
                return Object.assign(bar1, {
                    always_handle_pointer: false, focus_enabled: false, button_mappings: [],
                    controls: [{ box: { type: 'slider_box', size: ['1px', '1px'], default_control: 'default', hover_control: 'default', indent_control: 'default', locked_control: 'default', controls: [{ default: none() }] } }, { rail: none() }, { rail_over: none() }]
                });
            };
            ways.forEach(w => out.push(railOf(w, { ...TL, size: ['1px', '1px'], layer: 0 }, hidden)));
        } else {
            const mouse = m.wide ? {} : { ignored: '$touch' };
            out.push({ [view]: port(mouse, m.wide && m.travel > 0 ? pull('horizontal') : inner({ size: FULL })) });
            const along = m.wide ? { anchor_from: 'bottom_left', anchor_to: 'bottom_left', size: ['100%', bar.thick] } : { anchor_from: 'top_right', anchor_to: 'top_right', size: [bar.thick, '100%'] };
            if (m.travel > 0) out.push(railOf(m, { layer: 3, ...along, ...mouse }, (x) => x));
            if (!m.wide) {
                const touch = { ignored: '(not $touch)' }, pct = (v) => Math.round(v * 100000) / 1000 + '%';
                doc[`${list}_touch`] = { type: 'panel', ...TL, size: ['100%', pct(ch / a.w) + 'x'], controls: [inner({ ...TL, size: [pct(vw / a.w), '100%'] })] };
                doc[`${list}_knob`] = { type: 'panel', size: FULL, layer: 4, controls: [{ face: plate(bar.handle, bar.handleTexture, false) }] };
                if (m.travel > 0) out.push({ track: { type: 'panel', layer: 0, ...along, ...touch, controls: [{ line: { type: 'panel', size: ['40%', '100%'], controls: [{ plate: plate(bar.track, bar.trackTexture, false) }] } }] } });
                out.push({
                    'touch@common.scrolling_panel': {
                        ...TL, ...touch, size: FULL, layer: 1,
                        $show_background: false, $scrolling_pane_size: FULL, $scrolling_pane_size_touch: FULL, $scrolling_content: `${ns}.${list}_touch`,
                        $scroll_size: [bar.thick, '100%'], $scroll_size_touch: [bar.thick, '100%'], $scroll_box_visible_touch: m.travel > 0,
                        $scroll_box_mouse_image_control: `${ns}.${list}_knob`, $scroll_box_touch_image_control: `${ns}.${list}_knob`
                    }
                });
            }
        }
        return { type: 'panel', ...TL, offset: [a.x, a.y], size: [a.w, a.h], layer: a.layer, controls: out };
    }

    /**
     * A list that is only there under a condition: its bar and its plate go with it (what lies in it has its own).
     * at: from slide(), shown: the bindings that say whether form button `slot` is on the page, the last one as '#on'.
     * Read the way the list reads its slider: a panel beside it knows, the list asks that panel.
     */
    function onlyWhen(at, slug, slot, shown) {
        const box = `when_${slug}`, gate = `gate_${slug}`, FULL = ['100%', '100%'];
        return Object.assign({}, at, { controls: [
            { [box]: {
                type: 'stack_panel', collection_name: 'form_buttons', ...TL, size: ['1px', '1px'],
                bindings: [{ binding_type: 'view', source_control_name: gate, source_property_name: '#on', target_property_name: '#on' }],
                controls: [{ [gate]: { type: 'panel', size: FULL, collection_index: slot, property_bag: { '#on': false }, bindings: shown } }]
            } },
            { [`all_${slug}`]: {
                type: 'panel', ...TL, size: FULL, visible: false,
                bindings: [{ binding_type: 'view', source_control_name: box, resolve_sibling_scope: true, source_property_name: '#on', target_property_name: '#visible' }],
                controls: at.controls
            } }
        ] });
    }

    /** What is seen of the content: the area without its bar */
    function windowOf(a, bar) {
        const room = bar.free ? 0 : bar.thick + 2;
        return bar.wide ? [Math.max(1, a.w), Math.max(1, a.h - room)] : [Math.max(1, a.w - room), Math.max(1, a.h)];
    }

    /**
     * The slider's places (0 to 1000) between which this control is seen whole: [first, last]. A click does not say
     * where the list stood, but it stood somewhere between the two. wide: which way, for an area that moves both ways
     */
    function placesOf(area, e, bar, wide = bar.wide) {
        const v = wide ? area.w : area.h, c = wide ? area.contentW : area.contentH;
        const from = wide ? e.x - area.x : e.y - area.y, to = from + (wide ? e.w : e.h);
        const part = (n) => c <= v ? 0 : Math.round(Math.max(0, Math.min(1, n / (c - v))) * 1000);
        const a = part(to - v), b = part(from);
        return a <= b ? [a, b] : [b, a];
    }

    /** How a scroll area moves (free: no bar, both: both ways), or null when it stays as it is without smooth pages */
    function barOf(p, a) {
        if (!on(p) || (a.showScrollbar === false && a.scrollMode !== 'pan2d')) return null;
        const free = a.scrollMode === 'pan2d', wider = a.contentW > a.w, taller = a.contentH > a.h;
        const both = free && wider && taller, wide = both || a.scrollMode === 'horizontal' || (free && wider);
        return { free, wide, both, thick: Math.max(6, Math.min(40, parseInt(a.barSize, 10) || 12)), track: a.barTrack || '#5b5b63', handle: a.barHandle || '#3fae5a' };
    }

    /* ───────────── dropdown ───────────── */

    /** A switch over the closed box, and the list that is there while it is on */
    function dropdown(slug, head, list, layer) {
        const name = `dd_${slug}`, shade = (a) => ({ type: 'panel', size: ['100%', '100%'], controls: a ? [{ s: { ...WHITE, size: ['100%', '100%'], alpha: a } }] : [] });
        return [
            {
                [name]: {
                    type: 'toggle', ...TL, offset: [head.x, head.y], size: [head.w, head.h], layer: layer + 3,
                    toggle_name: `kz_${slug}_open`, toggle_default_state: false, enable_directional_toggling: false,
                    checked_control: 'on', unchecked_control: 'off', checked_hover_control: 'on_over', unchecked_hover_control: 'off_over',
                    checked_locked_control: 'on', unchecked_locked_control: 'off', checked_locked_hover_control: 'on', unchecked_locked_hover_control: 'off',
                    sound_name: 'random.click', sound_volume: 1.0, focus_enabled: true,
                    button_mappings: [
                        { from_button_id: 'button.menu_select', to_button_id: 'button.menu_select', mapping_type: 'pressed' },
                        { from_button_id: 'button.menu_ok', to_button_id: 'button.menu_select', mapping_type: 'focused' }
                    ],
                    controls: [{ on: shade(0.1) }, { off: shade(0) }, { on_over: shade(0.16) }, { off_over: shade(0.08) }]
                }
            },
            {
                [`list_${slug}`]: {
                    type: 'panel', ...TL, offset: [0, 0], size: ['100%', '100%'], layer: 120, visible: false,
                    bindings: [{ binding_type: 'view', source_control_name: name, resolve_sibling_scope: true, source_property_name: '#toggle_state', target_property_name: '#visible' }],
                    controls: list
                }
            }
        ];
    }

    /* ───────────── typing in the page ───────────── */

    /** A field the player types in without leaving the page (a number on a slider keeps its own form) */
    const typed = (e) => !!(e && e.type === 'input' && e.bedrockInline && e.inputType !== 'slider' && !e.hidden && String(e.varName || '').trim());
    /** A page that is sent as a fill-in form */
    const fills = (p, menu) => on(p) && menu.elements.some(typed) && !menu.elements.some(e => !e.hidden && e.type === 'roulette');

    /** The field itself; its two faces and the hint are added to doc (namespace ns) */
    function field(doc, ns, slug, e) {
        const name = `field_${slug}`, line = rgb(e.borderColor || '#52a0f0');
        const face = (color, alpha) => ({
            type: 'panel', size: ['100%', '100%'],
            controls: [
                { bg: { ...WHITE, size: ['100%', '100%'], color, alpha: 0.88 } },
                { border_t: { ...WHITE, ...TL, size: ['100%', 1], color: line, alpha, layer: 1 } },
                { border_b: { ...WHITE, anchor_from: 'bottom_left', anchor_to: 'bottom_left', size: ['100%', 1], color: line, alpha, layer: 1 } }
            ]
        });
        const bg = rgb(e.bgColor || '#161b26'), ink = rgb(e.textColor || '#ffffff');
        doc[name] = face(bg, 0.9);
        doc[`${name}_over`] = face(mix(bg, 1, 0.12), 1);
        doc[`${name}_hint`] = {
            type: 'label', text: String(e.placeholder || ''), localize: false, color: mix(ink, 0, 0.4), layer: 3,
            size: ['default', 'default'], anchor_from: 'left_middle', anchor_to: 'left_middle', offset: [6, 0]
        };
        return {
            'box@common.text_edit_box': {
                size: ['100%', '100%'], layer: 1, max_length: e.inputType === 'text' ? 100 : e.inputType === 'password' ? 64 : 16, enabled: true,
                $text_box_name: 'custom_input', $text_edit_box_grid_collection_name: 'custom_form',
                $text_edit_box_content_binding_name: '#custom_input_text', $text_edit_box_content_binding_type: 'collection',
                $text_box_enabled_binding_name: '#not_data_bound', $text_edit_box_enabled_binding_type: 'none',
                $text_background_default: `${ns}.${name}`, $text_background_hover: `${ns}.${name}_over`, $place_holder_control: `${ns}.${name}_hint`,
                $text_box_text_color: ink, $text_edit_box_label_offset: [6, 0]
            }
        };
    }

    /**
     * The one button of a fill-in form that can be a real one: the form's own "submit". It goes to the largest button that
     * uses what is typed (or signs in), the others stay switches. The plugin takes a form without a switch as this button.
     */
    function mainButton(menu) {
        const names = menu.elements.filter(typed).map(e => String(e.varName).trim());
        return menu.elements.filter(e => e.type === 'button' && !e.hidden && (e.actions || []).some(a => /^\s*auth:/i.test(a) || names.some(n => String(a).includes('{' + n + '}') || new RegExp('\\{[^{}]*\\b' + n.replace(/\W/g, '\\$&') + '\\b').test(a)))) .sort((x, y) => y.w * y.h - x.w * x.h)[0] || null;
    }

    const BOX = ['anchor_from', 'anchor_to', 'offset', 'size', 'layer', 'alpha', 'propagate_alpha', 'visible', 'collection_index'];

    /**
     * A button of a fill-in form. Such a form only knows switches, fields and one "submit", so the button is a switch:
     * pressing it down turns it on, letting go sends the form. The server sees which switch is on.
     * Tried in game: a "submit" that always lies over the switch keeps the press from it, and the form comes without a
     * button. So it is only there while the switch is on: once in the switch's own "on" look, which is there at once,
     * and once over the switch, bound to its state, which is there a little later and also takes a second press. The
     * first one to answer closes the form.
     */
    function press(def, slot, main) {
        if (main) {
            // the form's own button: nothing to wait for
            const { type, bindings, button_mappings, ...look } = def, names = (def.controls || []).map(c => Object.keys(c)[0].split('@')[0]), pick = (...n) => n.find(x => x && names.includes(x)) || '';
            const calm = pick(def.default_control, 'default'), lit = pick(def.hover_control, 'hover', calm);
            return {
                ...look, type: 'button', default_control: calm, hover_control: lit, pressed_control: pick(def.pressed_control, 'pressed', lit),
                sound_name: 'random.click', sound_volume: 1,
                bindings: (bindings || []).filter(b => b.binding_type !== 'collection_details'),
                button_mappings: [
                    { from_button_id: 'button.menu_select', to_button_id: 'button.submit_custom_form', mapping_type: 'pressed' },
                    { from_button_id: 'button.menu_ok', to_button_id: 'button.submit_custom_form', mapping_type: 'focused' }
                ]
            };
        }
        const name = `press_${slot}`;
        const frame = { type: 'panel' }, rest = {}, kids = def.controls || [];
        Object.entries(def).forEach(([k, v]) => { if (BOX.includes(k)) frame[k] = v; else if (!['type', 'bindings', 'button_mappings', 'default_control', 'hover_control', 'pressed_control'].includes(k)) rest[k] = v; });
        const have = (...names) => names.find(n => n && kids.some(c => Object.keys(c)[0].split('@')[0] === n)) || '';
        const up = have(def.default_control, 'default'), over = have(def.hover_control, 'hover', up), down = have(def.pressed_control, 'pressed', over);
        frame.bindings = (def.bindings || []).filter(b => b.binding_type !== 'collection_details');
        const letGo = (from) => ({ from_button_id: from, to_button_id: 'button.submit_custom_form', mapping_type: 'global', handle_select: false, handle_deselect: true, consume_event: false });
        if (down !== up && down !== over) rest.controls = kids.map(c => {
            const [k, v] = Object.entries(c)[0];
            return k.split('@')[0] !== down ? c : { [k]: Object.assign({}, v, { controls: (v.controls || []).concat({ go: { type: 'input_panel', size: ['100%', '100%'], layer: 1, button_mappings: [letGo('button.menu_select'), letGo('button.menu_ok')] } }) }) };
        });
        frame.controls = [{
            [`${name}@common.toggle`]: {
                ...rest, size: ['100%', '100%'],
                $toggle_name: 'custom_toggle', $toggle_grid_collection_name: 'custom_form',
                $toggle_binding_type: 'collection', $toggle_state_binding_name: '#custom_toggle_state',
                $toggle_enabled_binding_type: 'collection', $toggle_enabled_binding_name: '#custom_toggle_enabled',
                unchecked_control: up, unchecked_hover_control: over, unchecked_locked_control: up, unchecked_locked_hover_control: up,
                checked_control: down, checked_hover_control: down, checked_locked_control: down, checked_locked_hover_control: down,
                button_mappings: [
                    { from_button_id: 'button.menu_select', to_button_id: 'button.menu_select', mapping_type: 'pressed' },
                    { from_button_id: 'button.menu_ok', to_button_id: 'button.menu_ok', mapping_type: 'focused' },
                    { from_button_id: 'button.menu_select', to_button_id: 'button.submit_custom_form', mapping_type: 'pressed', handle_select: false, handle_deselect: true, button_up_right_of_first_refusal: true }
                ]
            }
        }, {
            send: {
                type: 'panel', size: ['100%', '100%'], layer: 20, visible: false,
                bindings: [{ binding_type: 'view', source_control_name: name, resolve_sibling_scope: true, source_property_name: '#toggle_state', target_property_name: '#visible' }],
                controls: [{
                    go: {
                        type: 'button', size: ['100%', '100%'], consume_hover_events: false,
                        button_mappings: [
                            letGo('button.menu_select'), letGo('button.menu_ok'),
                            { from_button_id: 'button.menu_select', to_button_id: 'button.submit_custom_form', mapping_type: 'pressed' }
                        ]
                    }
                }]
            }
        }];
        return frame;
    }

    /** Turns a finished page (its whole file) from a list of buttons into a fill-in form; entry n is still control n */
    function toFill(doc, marker, main) {
        const words = (s) => s.replace(/form_buttons/g, 'custom_form').replace(/#form_button_text(?!ure)/g, '#custom_text');
        const swap = (b) => {
            const o = {};
            Object.entries(b).forEach(([k, v]) => { o[k] = typeof v === 'string' ? words(v) : v; });
            return o;
        };
        const bind = (b, slot) => {
            // the form's text stands in the title
            if (b.binding_name === '#form_text') return [
                { binding_name: '#title_text', binding_condition: 'once' },
                { binding_type: 'view', source_property_name: `(#title_text - '${marker}')`, target_property_name: '#form_text', binding_condition: 'once' }
            ];
            // an entry has no picture of its own: the path stands in its text
            if (b.binding_name === '#form_button_texture_file_system') return [];
            if (b.binding_name === '#form_button_texture') return [
                { binding_type: 'collection', binding_collection_name: 'custom_form', binding_name: '#custom_text', binding_condition: 'once' },
                { binding_type: 'view', source_property_name: `(#custom_text - 'kzs${String(slot).padStart(2, '0')}|')`, target_property_name: b.binding_name_override || b.binding_name, binding_condition: 'once' }
            ];
            return [swap(b)];
        };
        const walk = (key, def, slot) => {
            if (!def || typeof def !== 'object' || Array.isArray(def) || def.anim_type) return { [key]: def };
            if (def.collection_index != null) slot = def.collection_index;
            const button = /\.form_btn_base$/.test(key) || (def.type === 'button' && JSON.stringify(def.button_mappings || '').includes('button.form_button_click'));
            let d = Object.assign({}, def);
            if (d.collection_name) d.collection_name = words(d.collection_name);
            if (Array.isArray(d.bindings)) d.bindings = d.bindings.flatMap(b => bind(b, slot));
            if (Array.isArray(d.controls)) d.controls = d.controls.map(c => Object.assign({}, ...Object.entries(c).map(([k, v]) => walk(k, v, slot))));
            if (button) d = press(d, slot, main != null && slot === main);
            return { [button ? key.split('@')[0] : key]: d };
        };
        Object.keys(doc).forEach(k => { if (k !== 'namespace') doc[k] = walk(k, doc[k], -1)[k]; });
    }

    /**
     * What the form brings (texts, pictures, what is hidden) is read again when it changes, not once: on a phone the
     * page can stand before its texts are there, and then it stayed without words. What is worked out from them (view) is
     * read always too: without that a text that came while its button was still hidden was never worked out again.
     */
    function keepReading(doc) {
        const form = /#(form_button_(text|texture|texture_file_system)|custom_text|kz_text)\b/;
        const walk = (v) => {
            if (!v || typeof v !== 'object') return;
            if (Array.isArray(v)) { v.forEach(walk); return; }
            if (Array.isArray(v.bindings)) v.bindings = v.bindings.map(b => {
                if (b.binding_condition !== 'once' || !form.test(String(b.binding_name || '') + ' ' + String(b.source_property_name || ''))) return b;
                const { binding_condition, ...rest } = b;
                return { ...rest, binding_condition: 'always' };
            });
            Object.values(v).forEach(walk);
        };
        walk(doc);
    }

    /**
     * The way in for fill-in forms. The shared router (sharedFormRouter) knows only lists of buttons and must stay the
     * same in every pack, so packs with such a page put one more screen in front of it; its branches work the same way.
     */
    function fillRouter(slot, slots, pages) {
        // a form without a title shows nothing of ours: a touch anywhere closes it, so nobody is stuck in an empty screen
        const WAY_OUT = {
            type: 'button', size: ['100%', '100%'], layer: 0, visible: false,
            bindings: [
                { binding_name: '#title_text', binding_condition: 'always' },
                { binding_type: 'view', source_property_name: "(#title_text = '')", target_property_name: '#visible' }
            ],
            button_mappings: [
                { from_button_id: 'button.menu_select', to_button_id: 'button.menu_exit', mapping_type: 'pressed' },
                { from_button_id: 'button.menu_ok', to_button_id: 'button.menu_exit', mapping_type: 'global' }
            ]
        };
        const FULL = { type: 'panel', size: ['100%', '100%'] }, branch = (i) => `kz_fill_${i}`, all = Array.from({ length: slots }, (_, i) => i);
        const out = {
            kz_screen: { ...FULL, controls: [{ server_form_factory: { type: 'factory', control_ids: { long_form: '@server_form.kz_form_router', custom_form: '@server_form.kz_fill_router' } } }, { kz_way_out: WAY_OUT }] },
            kz_fill_router: {
                ...FULL,
                controls: [
                    {
                        kz_fill_vanilla: {
                            ...FULL, visible: false,
                            bindings: [
                                { binding_name: '#title_text', binding_condition: 'once' },
                                { binding_type: 'view', source_property_name: "((#title_text - 'kz:') = #title_text)", target_property_name: '#visible', binding_condition: 'once' }
                            ],
                            controls: [{ 'custom_form@server_form.custom_form': {} }]
                        }
                    },
                    ...all.map(i => ({ [`${branch(i)}@server_form.${branch(i)}`]: {} }))
                ]
            }
        };
        all.forEach(i => { out[branch(i)] = i === slot && pages.length ? { ...FULL, controls: pages } : { ...FULL }; });
        return out;
    }

    GS.Smooth = { onlyWhen, on, typed, fills, field, mainButton, toFill, keepReading, fillRouter, lazyPage, numbered, slide, windowOf, placesOf, barOf, dropdown, slotOf, HEAD, STEP };
})();
