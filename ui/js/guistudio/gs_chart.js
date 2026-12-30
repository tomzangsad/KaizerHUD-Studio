/* ========================================
   GUI Studio: the Chart element

   A live line of values (prices, players online, kills per hour...) drawn as columns.
   Its source is any text that becomes a list of numbers, oldest first: "12;12.5;13".
   KaizerCore (ChartData.java) turns that into one code per column: a = rising, b = falling,
   then the height 00..48. Every code is one small picture:
     Bedrock  the form puts the code behind a texture path (as the Map element does)
     Java     font <ns>:kz_chart, one white picture per height, tinted with the colour
   ======================================== */
(function () {
    'use strict';

    const GS = window.GS = window.GS || {};

    const LEVELS = 48;            // heights of a column
    const HEAD = 'kzc1|';         // in front of the codes: cutting a text needs a start that comes only once
    const FONT = 'kz_chart';
    const FIRST = 0xE000;         // U+E000 + height
    const BACK = 0xE100;          // 1 px back: columns touch
    const PIC_W = 8, PIC_H = LEVELS * 2;
    const MAX_COLUMNS = 48;       // 4 px each on Java, a text line breaks after 200

    const DEFAULTS = { w: 288, h: 96, chartSource: '{market_chart}', chartColumns: 32, chartUp: '#3fae5a', chartDown: '#d84a4a', chartStyle: 'area', tooltip: '' };

    const hex = (v, d) => (/^#[0-9a-f]{6}$/i.test(String(v || '')) ? String(v).toLowerCase() : d);
    const rgb = (h) => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
    const darker = (h, k) => '#' + rgb(h).map(v => Math.round(v * k).toString(16).padStart(2, '0')).join('');

    function normalize(e) {
        e.chartSource = String(e.chartSource == null ? DEFAULTS.chartSource : e.chartSource);
        e.chartColumns = Math.max(4, Math.min(MAX_COLUMNS, parseInt(e.chartColumns, 10) || DEFAULTS.chartColumns));
        e.chartUp = hex(e.chartUp, DEFAULTS.chartUp);
        e.chartDown = hex(e.chartDown, DEFAULTS.chartDown);
        e.chartStyle = e.chartStyle === 'bars' ? 'bars' : 'area';
        return e;
    }

    const charts = (p) => (p.menus || []).flatMap(m => m.elements.filter(e => e.type === 'chart' && !e.hidden));

    /** "12;13.5" -> numbers; the same rules as ChartData.java */
    const numbers = (text) => String(text || '').split(/[;|\s]+/).map(s => parseFloat(s.replace(/,/g, ''))).filter(Number.isFinite);

    /** values -> n columns [{ up, level }] */
    function columns(values, n) {
        if (!values.length) return [];
        const at = (i) => values[values.length === 1 ? 0 : Math.round(i * (values.length - 1) / Math.max(1, n - 1))];
        const v = Array.from({ length: n }, (_, i) => at(i)), lo = Math.min(...v), hi = Math.max(...v), span = hi - lo;
        let up = v[v.length - 1] >= v[0];
        return v.map((x, i) => {
            if (i > 0 && x !== v[i - 1]) up = x > v[i - 1]; else if (i === 0) { const j = v.findIndex(q => q !== v[0]); up = j < 0 || v[j] > v[0]; }
            // the lowest value still shows a little column, the highest leaves some air
            return { up, level: span <= 0 ? LEVELS / 2 : Math.max(1, Math.round((0.08 + 0.86 * (x - lo) / span) * LEVELS)) };
        });
    }

    /** an example for the canvas: the same one every time */
    function sample(n) {
        let s = 7, v = 100;
        const rnd = () => ((s = (s * 16807) % 2147483647) / 2147483647);
        return Array.from({ length: Math.max(n, 24) }, (_, i) => (v = Math.max(20, v + (rnd() - 0.46) * 14 + Math.sin(i / 5) * 3)));
    }

    /** draws the chart into a 2D context */
    function draw(g, e, x, y, w, h, values) {
        const cols = columns(values || sample(e.chartColumns), e.chartColumns), cw = w / cols.length;
        cols.forEach((c, i) => {
            const col = c.up ? e.chartUp : e.chartDown, hh = h * c.level / LEVELS, top = y + h - hh, gap = e.chartStyle === 'bars' ? cw * 0.25 : 0, line = Math.max(1, h / LEVELS * 1.5);
            const x0 = x + i * cw, x1 = x + (i + 1) * cw - gap;
            g.fillStyle = darker(col, 0.45); g.fillRect(x0, top, x1 - x0 + (gap ? 0 : 0.5), hh);
            g.fillStyle = col; g.fillRect(x0, top, x1 - x0 + (gap ? 0 : 0.5), Math.min(hh, line));
        });
    }

    function pic(level, face, body, bars) {
        const c = document.createElement('canvas');
        c.width = PIC_W; c.height = PIC_H;
        const g = c.getContext('2d'), hh = level * 2, w = bars ? PIC_W - 2 : PIC_W;
        if (hh > 0) {
            g.fillStyle = body; g.fillRect(0, PIC_H - hh, w, hh);
            g.fillStyle = face; g.fillRect(0, PIC_H - hh, w, Math.min(hh, 3));
        }
        return c.toDataURL('image/png').split(',')[1];
    }

    /* ───────────── Bedrock ───────────── */

    const look = (e) => `${e.chartUp.slice(1)}_${e.chartDown.slice(1)}${e.chartStyle === 'bars' ? '_b' : ''}`;
    const folder = (ns, e) => `textures/${ns}_gui/chart_${look(e)}`;
    const code = (level) => String(level).padStart(2, '0');

    /** the form control: one panel reads the text of the slot, each column cuts its own three letters out of it */
    function bedrock(e, slot, pos, ns, collectionText, slotMarker) {
        const n = e.chartColumns, dir = folder(ns, e), w = 100 / n;
        const cols = Array.from({ length: n }, (_, i) => {
            const s = HEAD.length + 3 * i;
            return { [`k${i}`]: {
                type: 'image', texture: `${dir}/a00`, keep_ratio: false, anchor_from: 'top_left', anchor_to: 'top_left',
                offset: [`${(i * w).toFixed(4)}%`, 0], size: [e.chartStyle === 'bars' ? `${w.toFixed(4)}%` : `${w.toFixed(4)}%+0.5px`, '100%'],
                bindings: [{ binding_type: 'view', binding_condition: 'always_when_visible', source_control_name: 'kzcp', resolve_ancestor_scope: true,
                    source_property_name: `('${dir}/' + (('%.${s + 3}s' * #s) - ('%.${s}s' * #s)))`, target_property_name: '#texture' }]
            } };
        });
        return { type: 'panel', ...pos, controls: [{ kzcp: {
            type: 'panel', size: ['100%', '100%'], anchor_from: 'top_left', anchor_to: 'top_left',
            bindings: [collectionText, { binding_type: 'view', binding_condition: 'always_when_visible', source_property_name: `(#form_button_text - '${slotMarker}')`, target_property_name: '#s' }],
            controls: cols
        } }] };
    }

    /** the pictures of the Bedrock pack, once per pair of colours */
    function bedrockFiles(p) {
        const done = new Set(), out = [];
        charts(p).forEach(e => {
            if (done.has(look(e))) return;
            done.add(look(e));
            [['a', e.chartUp], ['b', e.chartDown]].forEach(([k, col]) => {
                for (let l = 0; l <= LEVELS; l++) out.push({ path: `${folder(p.namespace, e)}/${k}${code(l)}.png`, base64: pic(l, col, darker(col, 0.45), e.chartStyle === 'bars') });
            });
        });
        return out;
    }

    /* ───────────── Java ───────────── */

    /** the font of the Java pack: white = the line, grey = the body, both take the colour of the text */
    function javaFiles(p) {
        const list = charts(p), out = [], prov = [];
        if (!list.length) return out;
        [['area', 0], ['bars', 0x80]].forEach(([style, add]) => {
            if (!list.some(e => e.chartStyle === style)) return;
            for (let l = 1; l <= LEVELS; l++) {
                const name = `kz_chart_${style}_${code(l)}`;
                out.push({ path: `assets/${p.namespace}/textures/gui/${name}.png`, base64: pic(l, '#ffffff', '#737373', style === 'bars') });
                prov.push({ type: 'bitmap', file: `${p.namespace}:gui/${name}.png`, ascent: LEVELS, height: LEVELS, chars: [String.fromCodePoint(FIRST + add + l)] });
            }
        });
        // a bar's picture is narrower: its own step back keeps every column 4 px wide
        prov.push({ type: 'space', advances: { [String.fromCodePoint(BACK)]: -1, [String.fromCodePoint(BACK + 1)]: 4 } });
        out.push({ path: `assets/${p.namespace}/font/${FONT}.json`, text: JSON.stringify({ providers: prov }, null, 2) + '\n' });
        return out;
    }

    GS.Chart = { LEVELS, HEAD, FONT, MAX_COLUMNS, DEFAULTS, normalize, charts, numbers, columns, sample, draw, bedrock, bedrockFiles, javaFiles };
})();
