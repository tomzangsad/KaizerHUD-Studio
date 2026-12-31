/* ========================================
   KaizerHUD Studio - Cross-Platform Custom Tooltip Studio (v3)
   Supports all 4 interoperable tooltip modes inside one unified pipeline:
     1. Mode A - 9-Slice Frames (Java 1.21.2+ tooltip_style <-> Bedrock 9-slice, live MMOItems text)
     2. Mode B - Full Cards + Per-Icon Pixel FX (RPEngine auto-import + built-in RPG Card Designer)
     3. Mode C - Dynamic RPG Rules (KaizerCore/tooltips.yml for MMOItems, MythicMobs, IA, CE, Nexo, Oraxen)
     4. Legacy v2 - Font-Art Row Tooltips (backwards compatible)
   Exports to ItemsAdder, CraftEngine, Nexo, Oraxen, or Vanilla Java RP + Bedrock .mcpack + tooltips.yml.
   ======================================== */
(function () {
    'use strict';

    const $ = (s, r) => (r || document).querySelector(s);
    const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
    const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

    const MC_COLORS = {
        '0': '#000000', '1': '#0000AA', '2': '#00AA00', '3': '#00AAAA', '4': '#AA0000', '5': '#AA00AA',
        '6': '#FFAA00', '7': '#AAAAAA', '8': '#555555', '9': '#5555FF', a: '#55FF55', b: '#55FFFF',
        c: '#FF5555', d: '#FF55FF', e: '#FFFF55', f: '#FFFFFF',
    };
    const STYLE_PRESETS = {
        legendary: { id: 'kaizer:legendary', bgHex: '#14101c', borderHex: '#3e2f54', accentHex: '#ffaa00', borderPx: 4, padX: 8, padY: 8 },
        crimson:   { id: 'kaizer:crimson',   bgHex: '#1a0d12', borderHex: '#632635', accentHex: '#ff4455', borderPx: 4, padX: 8, padY: 8 },
        frost:     { id: 'kaizer:frost',     bgHex: '#0d1722', borderHex: '#2b5575', accentHex: '#55e8ff', borderPx: 4, padX: 8, padY: 8 },
        emerald:   { id: 'kaizer:emerald',   bgHex: '#0d1b15', borderHex: '#266146', accentHex: '#4ef095', borderPx: 4, padX: 8, padY: 8 },
        amethyst:  { id: 'kaizer:amethyst',  bgHex: '#170f24', borderHex: '#5a358a', accentHex: '#c97dff', borderPx: 4, padX: 8, padY: 8 },
    };
    const SLOTS_LARGE = 90;

    let invokeFn = null;
    let toastFn = () => {};
    let getItemsFn = () => [];
    let saveTimer = null;
    let animTimer = null;

    const state = {
        mode: 'styles', // 'styles' | 'cards' | 'rules' | 'v2'
        data: null,
        selectedStyle: -1,
        selectedCard: -1,
        selectedRule: -1,
        selectedPart: -1,
        selectedSample: 0,
        uploadedStylePng: null,
        uploadedIconImg: null,
        boundItemModel: '',
        animFrame: 0,
        zoom: 2,
        userZoom: false,
        images: new Map(),
        dark: new Map(),
    };

    function cfg() {
        if (!state.data) {
            state.data = {
                standalone: true,
                config: {
                    enabled: false, initialized: false, rows: 24, textX: null, textY: 0,
                    lineHeight: 10, firstLineGap: 2, linePadding: 0, spaceWidth: 4,
                    cursorOffset: [12, -12], bakeShadow: true, javaBackground: true,
                    touch: true, touchOffset: [-84, -150], parts: [], debug: false,
                    customStyles: [], customCards: [], rules: [],
                },
                parts: [], samples: [], styles: [], cards: [], tooltipsYml: '',
            };
        }
        const c = state.data.config;
        if (!Array.isArray(c.customStyles)) c.customStyles = [];
        if (!Array.isArray(c.customCards)) c.customCards = [];
        if (!Array.isArray(c.rules)) c.rules = [];
        return c;
    }

    function setSync(text, kind) {
        const el = $('#tt-sync-status');
        if (!el) return;
        el.textContent = text;
        el.className = `j2b-sync-pill ${kind || 'ok'}`;
    }

    /* ---------- images ---------- */
    function img(url) {
        if (!url) return null;
        let im = state.images.get(url);
        if (!im) {
            im = new Image();
            im.onload = () => draw();
            im.src = url;
            state.images.set(url, im);
        }
        return im.complete && im.naturalWidth ? im : null;
    }

    function darkCopy(url) {
        if (state.dark.has(url)) return state.dark.get(url);
        const im = img(url);
        if (!im) return null;
        const c = document.createElement('canvas');
        c.width = im.naturalWidth;
        c.height = im.naturalHeight;
        const x = c.getContext('2d');
        x.drawImage(im, 0, 0);
        const d = x.getImageData(0, 0, c.width, c.height);
        for (let i = 0; i < d.data.length; i += 4) {
            d.data[i] = (d.data[i] & 0xFC) >> 2;
            d.data[i + 1] = (d.data[i + 1] & 0xFC) >> 2;
            d.data[i + 2] = (d.data[i + 2] & 0xFC) >> 2;
        }
        x.putImageData(d, 0, 0);
        state.dark.set(url, c);
        return c;
    }

    /* ---------- color helpers ---------- */
    function hexToRgb(h) {
        const clean = String(h || '#ffffff').replace('#', '');
        const v = parseInt(clean.length === 6 ? clean : 'ffffff', 16);
        return [(v >> 16) & 255, (v >> 8) & 255, v & 255];
    }
    function rgbToHex(c) { return '#' + c.map(v => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join(''); }
    function shadowOf(hex) {
        const [r, g, b] = hexToRgb(hex);
        return rgbToHex([(r & 0xFC) >> 2, (g & 0xFC) >> 2, (b & 0xFC) >> 2]);
    }

    function parseRuns(text) {
        const out = [];
        let color = '#FFFFFF', bold = false, grad = null;
        const chars = Array.from(text || '');
        for (let i = 0; i < chars.length; i++) {
            const c = chars[i], n = chars[i + 1];
            if ((c === '&' || c === '§') && n) {
                if (n === '#' && /^[0-9a-fA-F]{6}$/.test(chars.slice(i + 2, i + 8).join(''))) {
                    color = '#' + chars.slice(i + 2, i + 8).join(''); grad = null; i += 7; continue;
                }
                const k = n.toLowerCase();
                if (MC_COLORS[k]) { color = MC_COLORS[k]; bold = false; grad = null; i++; continue; }
                if (k === 'l') { bold = true; i++; continue; }
                if (k === 'r') { color = '#FFFFFF'; bold = false; grad = null; i++; continue; }
                if (/[k-o]/.test(k) || /[w-z]/.test(k)) { i++; continue; }
            }
            if (c === '<') {
                const end = chars.indexOf('>', i);
                if (end > i && end - i < 64) {
                    const tag = chars.slice(i + 1, end).join('');
                    const low = tag.toLowerCase();
                    const m = /^#([0-9a-f]{6})$/i.exec(tag);
                    if (m) { color = '#' + m[1]; grad = null; i = end; continue; }
                    if (low.startsWith('gradient')) {
                        const cols = (tag.match(/#[0-9a-f]{6}/gi) || []);
                        if (cols.length >= 2) {
                            const close = chars.join('').toLowerCase().indexOf('</gradient', end);
                            let len = 0;
                            for (let j = end + 1; j < chars.length && (close < 0 || j < close); j++) if (chars[j] !== '&' && chars[j] !== '§') len++;
                            grad = { a: hexToRgb(cols[0]), b: hexToRgb(cols[cols.length - 1]), len: Math.max(1, len), i: 0 };
                        }
                        i = end; continue;
                    }
                    if (low.startsWith('/gradient')) { grad = null; i = end; continue; }
                    if (/^\/?(color|c:|bold|b|italic|i|reset|r|rainbow|shadow)/.test(low)) { i = end; continue; }
                }
            }
            let col = color;
            if (grad) {
                const t = grad.len <= 1 ? 0 : grad.i / (grad.len - 1);
                col = rgbToHex(grad.a.map((v, j) => v + (grad.b[j] - v) * t));
                grad.i++;
            }
            out.push({ ch: c, color: col, bold });
        }
        return out;
    }

    function textWidthAt(ctx, runs, scale) {
        ctx.font = `${Math.round(8 * scale)}px KzPixel, monospace`;
        return runs.reduce((w, r) => w + Math.round(ctx.measureText(r.ch).width / scale) + (r.bold ? 1 : 0), 0);
    }

    function drawTextAt(ctx, ox, oy, runs, scale) {
        ctx.font = `${Math.round(8 * scale)}px KzPixel, monospace`;
        // KzPixel has standard baseline metrics (capitals = 7px at 8px font size):
        // alphabetic baseline at oy + 7 places capitals at [oy, oy + 7] across all OSes and matches fallback symbols (★, etc.).
        ctx.textBaseline = 'alphabetic';
        let x = 0;
        for (const r of runs) {
            const w = Math.round(ctx.measureText(r.ch).width / scale) + (r.bold ? 1 : 0);
            ctx.fillStyle = shadowOf(r.color);
            ctx.fillText(r.ch, (ox + x + 1) * scale, (oy + 8) * scale);
            ctx.fillStyle = r.color;
            ctx.fillText(r.ch, (ox + x) * scale, (oy + 7) * scale);
            x += w;
        }
    }

    function drawNineSlice(ctx, im, x, y, w, h, border, scale) {
        const [bl, bt, br, bb] = Array.isArray(border) ? border : [border, border, border, border];
        const iw = im.naturalWidth || im.width, ih = im.naturalHeight || im.height;
        const sl = Math.min(bl, Math.floor(iw / 2)), sr = Math.min(br, Math.floor(iw / 2));
        const st = Math.min(bt, Math.floor(ih / 2)), sb = Math.min(bb, Math.floor(ih / 2));
        const cols = [[0, sl, 0, sl], [sl, Math.max(1, iw - sl - sr), sl, Math.max(0, w - sl - sr)], [iw - sr, sr, w - sr, sr]];
        const rows = [[0, st, 0, st], [st, Math.max(1, ih - st - sb), st, Math.max(0, h - st - sb)], [ih - sb, sb, h - sb, sb]];
        for (const [sx, sw, dx, dw] of cols) {
            for (const [sy, sh, dy, dh] of rows) {
                if (dw > 0 && dh > 0 && sw > 0 && sh > 0) {
                    ctx.drawImage(im, sx, sy, sw, sh, (x + dx) * scale, (y + dy) * scale, dw * scale, dh * scale);
                }
            }
        }
    }

    /* ---------- built-in 9-slice procedural canvas for live preview ---------- */
    function buildStyleCanvas(bgHex, borderHex, accentHex, w, h) {
        const c = document.createElement('canvas');
        c.width = w; c.height = h;
        const x = c.getContext('2d');
        const bg = hexToRgb(bgHex), br = hexToRgb(borderHex), ac = hexToRgb(accentHex);
        const id = x.createImageData(w, h);
        for (let py = 0; py < h; py++) {
            for (let px = 0; px < w; px++) {
                const idx = (py * w + px) * 4;
                const topAc = py <= 1 && px >= 1 && px < w - 1;
                const outer = px === 0 || px === w - 1 || py === 0 || py === h - 1;
                const bevel = px === 1 || px === w - 2 || py === 2 || py === h - 2;
                let r, g, b, a;
                if (topAc) { [r, g, b] = ac; a = 255; }
                else if (outer) { [r, g, b] = br; a = 255; }
                else if (bevel) { r = (bg[0] + br[0]) >> 1; g = (bg[1] + br[1]) >> 1; b = (bg[2] + br[2]) >> 1; a = 245; }
                else { [r, g, b] = bg; a = 245; }
                id.data[idx] = r; id.data[idx + 1] = g; id.data[idx + 2] = b; id.data[idx + 3] = a;
            }
        }
        x.putImageData(id, 0, 0);
        return c;
    }

    /* ---------- built-in pixel icons + Full-Card Renderer ---------- */
    function drawPresetIcon(ctx, preset, ox, oy, size) {
        const p = size / 16;
        const px = (x, y, w, h, col) => { ctx.fillStyle = col; ctx.fillRect(ox + x * p, oy + y * p, w * p, h * p); };
        if (preset === 'helm') {
            px(3, 3, 10, 8, '#6a4c93'); px(4, 2, 8, 2, '#ffaa22'); px(2, 5, 12, 4, '#503775');
            px(4, 6, 3, 2, '#ffee66'); px(9, 6, 3, 2, '#ffee66'); px(3, 11, 10, 2, '#3d285c');
        } else if (preset === 'staff') {
            for (let i = 0; i < 10; i++) px(3 + i, 12 - i, 2, 2, '#7d5336');
            px(10, 2, 4, 4, '#55e8ff'); px(11, 3, 2, 2, '#ffffff');
        } else if (preset === 'orb') {
            px(4, 3, 8, 10, '#8844ff'); px(3, 4, 10, 8, '#aa66ff'); px(5, 5, 6, 6, '#e5b8ff'); px(6, 6, 3, 3, '#ffffff');
        } else {
            // Obsidian sword
            for (let i = 0; i < 9; i++) {
                px(5 + i, 10 - i, 2, 2, i > 6 ? '#c8a8ff' : '#7b6399');
                px(6 + i, 10 - i, 1, 1, '#a98fd1');
            }
            px(3, 9, 4, 2, '#ffaa22'); px(5, 11, 2, 2, '#ffaa22');
            px(2, 12, 2, 2, '#5c3c28'); px(1, 13, 2, 2, '#805336');
        }
    }

    function buildIconSpriteCanvas(preset) {
        const ic = document.createElement('canvas');
        ic.width = 32; ic.height = 32;
        const ix = ic.getContext('2d');
        ix.imageSmoothingEnabled = false;
        if (state.uploadedIconImg) {
            ix.drawImage(state.uploadedIconImg, 0, 0, 32, 32);
        } else {
            drawPresetIcon(ix, preset, 0, 0, 32);
        }
        return ic;
    }

    function fxModeToTagAlpha(fxMode) {
        if (fxMode === 'shimmer') return 254;
        if (fxMode === 'pulse') return 251;
        if (fxMode === 'sparkle') return 248;
        if (fxMode === 'hue') return 245;
        if (fxMode === 'flicker') return 242;
        return 255;
    }

    function renderDesignerCardCanvas(stampFxAlpha) {
        const W = 220, H = 214;
        const c = document.createElement('canvas');
        c.width = W; c.height = H;
        const ctx = c.getContext('2d');
        ctx.imageSmoothingEnabled = false;

        const accent = ($('#ttc-accent') && $('#ttc-accent').value) || '#ffaa22';
        const title = ($('#ttc-title') && $('#ttc-title').value) || 'Starfall Greatsword';
        const sub = ($('#ttc-sub') && $('#ttc-sub').value) || 'Legendary · Obsidian';
        const stars = Math.max(0, Math.min(5, Number($('#ttc-stars') && $('#ttc-stars').value) || 0));
        const parseStat = (sel, defV, defL) => {
            const raw = ($(sel) && $(sel).value) || `${defV}|${defL}`;
            const [v, l] = raw.split('|');
            return [String(v || '').trim(), String(l || '').trim()];
        };
        const stats = [parseStat('#ttc-s1', '148', 'Damage'), parseStat('#ttc-s2', '18%', 'Crit Chance'), parseStat('#ttc-s3', '0.8', 'Atk Speed')];
        const bLeft = ($('#ttc-bleft') && $('#ttc-bleft').value) || '';
        const bRight = ($('#ttc-bright') && $('#ttc-bright').value) || '';
        const skill = ($('#ttc-skill') && $('#ttc-skill').value) || '';
        const sdesc = ($('#ttc-sdesc') && $('#ttc-sdesc').value) || '';
        const lore = ($('#ttc-lore') && $('#ttc-lore').value) || '';
        const preset = ($('#ttc-icon-preset') && $('#ttc-icon-preset').value) || 'sword';
        const fxMode = ($('#ttc-fx') && $('#ttc-fx').value) || 'shimmer';

        // Dark obsidian card base + top accent strip
        ctx.fillStyle = '#14101c';
        ctx.fillRect(0, 0, W, H);
        ctx.strokeStyle = '#3e2f54';
        ctx.lineWidth = 1;
        ctx.strokeRect(0.5, 0.5, W - 1, H - 1);
        ctx.fillStyle = accent;
        ctx.fillRect(0, 0, W, 2);

        // Icon box at (10, 10, 36x36) + separate transparent 32x32 item sprite
        ctx.fillStyle = '#1f182b';
        ctx.fillRect(10, 10, 36, 36);
        ctx.strokeStyle = '#473660';
        ctx.strokeRect(10.5, 10.5, 35, 35);
        const iconCanvas = buildIconSpriteCanvas(preset);
        ctx.drawImage(iconCanvas, 12, 12, 32, 32);

        // Title, subtitle, stars
        drawTextAt(ctx, 52, 13, parseRuns(`<#${accent.replace('#', '')}>${title}`), 1);
        drawTextAt(ctx, 52, 24, parseRuns(`&7${sub}`), 1);
        if (stars > 0) {
            drawTextAt(ctx, 52, 35, parseRuns(`<#${accent.replace('#', '')}>${'★'.repeat(stars)}`), 1);
        }

        // 3 Big Stat Columns (clean clearance below icon box)
        stats.forEach(([val, lbl], i) => {
            const sx = 12 + i * 68;
            ctx.font = 'bold 15px KzPixel, monospace';
            ctx.textBaseline = 'alphabetic';
            const col = i === 1 ? accent : '#ffffff';
            ctx.fillStyle = shadowOf(col);
            ctx.fillText(val, sx + 1, 74);
            ctx.fillStyle = col;
            ctx.fillText(val, sx, 73);
            drawTextAt(ctx, sx, 79, parseRuns(`&7${lbl}`), 1);
        });

        // Badge bar
        ctx.fillStyle = 'rgba(255, 170, 34, 0.14)';
        ctx.fillRect(10, 97, W - 20, 15);
        if (bLeft) drawTextAt(ctx, 14, 101, parseRuns(`<#${accent.replace('#', '')}>${bLeft}`), 1);
        if (bRight) {
            const rw = textWidthAt(ctx, parseRuns(bRight), 1);
            drawTextAt(ctx, W - 14 - rw, 101, parseRuns(`&e${bRight}`), 1);
        }

        // Skill box (generous top padding so text never touches the accent border)
        ctx.fillStyle = '#1b1526';
        ctx.fillRect(10, 119, W - 20, 56);
        ctx.strokeStyle = accent;
        ctx.strokeRect(10.5, 119.5, W - 21, 55);
        if (skill) drawTextAt(ctx, 16, 127, parseRuns(`<#${accent.replace('#', '')}>${skill}`), 1);
        if (sdesc) {
            const words = sdesc.split(' ');
            let line1 = '', line2 = '';
            for (const w of words) {
                if ((line1 + ' ' + w).length <= 30) line1 = (line1 ? line1 + ' ' : '') + w;
                else line2 = (line2 ? line2 + ' ' : '') + w;
            }
            if (line1) drawTextAt(ctx, 16, 142, parseRuns(`&f${line1}`), 1);
            if (line2) drawTextAt(ctx, 16, 154, parseRuns(`&7${line2}`), 1);
        }

        // Flavor lore
        if (lore) drawTextAt(ctx, 12, 186, parseRuns(`&7${lore}`), 1);

        // Stamp alpha 240..254 ONLY on opaque item sprite pixels (never on the dark purple square box!)
        if (stampFxAlpha) {
            const tagA = fxModeToTagAlpha(fxMode);
            if (tagA < 255) {
                const iconData = iconCanvas.getContext('2d').getImageData(0, 0, 32, 32).data;
                const cardImgData = ctx.getImageData(12, 12, 32, 32);
                const cd = cardImgData.data;
                for (let i = 0; i < iconData.length; i += 4) {
                    if (iconData[i + 3] >= 128) {
                        cd[i + 3] = tagA;
                    }
                }
                ctx.putImageData(cardImgData, 12, 12);
            }
        }
        return { canvas: c, iconCanvas, fxRect: [12, 12, 32, 32] };
    }

    function drawLiveIconFxOverlay(ctx, ox, oy, rx, ry, rw, rh, fxMode, scale, iconCanvas) {
        if (!fxMode || fxMode === 'none' || !iconCanvas) return;
        const f = state.animFrame % 20;
        const phase = f / 20;
        // Mask effect strictly to opaque item sprite pixels via source-atop (never bleeds into the square box!)
        const tmp = document.createElement('canvas');
        tmp.width = 32; tmp.height = 32;
        const tx = tmp.getContext('2d');
        tx.imageSmoothingEnabled = false;
        tx.drawImage(iconCanvas, 0, 0, 32, 32);
        tx.globalCompositeOperation = 'source-atop';
        if (fxMode === 'shimmer') {
            if (f < 13) {
                const ctr = -10 + (f / 12) * (32 + 32 * 0.6 + 22);
                tx.fillStyle = 'rgba(255,255,255,0.68)';
                tx.beginPath();
                tx.moveTo(ctr - 4, 0);
                tx.lineTo(ctr + 4, 0);
                tx.lineTo(ctr - 32 * 0.6 + 4, 32);
                tx.lineTo(ctr - 32 * 0.6 - 4, 32);
                tx.closePath();
                tx.fill();
            }
        } else if (fxMode === 'pulse') {
            const a = 0.32 * (0.5 - 0.5 * Math.cos(Math.PI * 2 * phase));
            tx.fillStyle = `rgba(255,255,255,${a.toFixed(3)})`;
            tx.fillRect(0, 0, 32, 32);
        } else if (fxMode === 'sparkle') {
            for (let k = 0; k < 6; k++) {
                const ph = (phase + k * 0.19) % 1;
                if (ph < 0.22) {
                    const sx = (k * 7 + 5) % 28;
                    const sy = (k * 11 + 4) % 28;
                    tx.fillStyle = 'rgba(255,255,235,0.95)';
                    tx.fillRect(sx, sy, 2, 2);
                }
            }
        } else if (fxMode === 'hue') {
            tx.fillStyle = `hsla(${Math.round(phase * 360)}, 90%, 60%, 0.42)`;
            tx.fillRect(0, 0, 32, 32);
        } else if (fxMode === 'flicker') {
            const a = 0.14 + 0.20 * Math.abs(Math.sin(Math.PI * 2 * phase * 3));
            tx.fillStyle = `rgba(255,150,40,${a.toFixed(3)})`;
            tx.fillRect(0, 0, 32, 32);
        }
        ctx.drawImage(tmp, (ox + rx) * scale, (oy + ry) * scale, rw * scale, rh * scale);
    }

    /* ---------- 3-way preview drawing ---------- */
    function activePanels() {
        const v = ($('#tt-view') && $('#tt-view').value) || 'all3';
        if (v === 'java') return ['java'];
        if (v === 'bedrock') return ['pc'];
        if (v === 'mobile') return ['mob'];
        if (v === 'both') return ['java', 'pc'];
        return ['java', 'pc', 'mob'];
    }

    function drawNineSliceMode(ctx, panels, Z, guides) {
        const styles = (state.data && state.data.styles) || [];
        const sel = state.selectedStyle >= 0 && styles[state.selectedStyle] ? styles[state.selectedStyle] : null;
        let frameImg = sel && sel.dataUrl ? img(sel.dataUrl) : null;
        let border = sel ? sel.border : [Number($('#tts-bpx').value) || 4, Number($('#tts-bpx').value) || 4, Number($('#tts-bpx').value) || 4, Number($('#tts-bpx').value) || 4];
        let padX = sel ? sel.padX : (Number($('#tts-padx').value) || 8);
        let padY = sel ? sel.padY : (Number($('#tts-pady').value) || 8);
        if (!frameImg) {
            if (state.uploadedStylePng) frameImg = img(state.uploadedStylePng);
            else frameImg = buildStyleCanvas($('#tts-bg').value, $('#tts-border').value, $('#tts-accent').value, 24, 24);
        }

        const tall = $('#tt-stress') && $('#tt-stress').checked;
        const lines = tall
            ? ['&6Starfall Greatsword &e+9', '&7Legendary · Sword', '&f172 Damage   &622% Crit   &f0.8 Spd', '&8────────────────────', '&eAbility: &fDying Star &7(CD 16s)', '&7Slam foes for &f220% &7damage.', '&b◆ Ruby Gem (+14 Damage)', '&5Sharpness V · Unbreaking III', '&7Forged in a dying star.']
            : ['&6Starfall Greatsword', '&7+148 Attack Damage'];

        const runs = lines.map(parseRuns);
        let textW = 0;
        runs.forEach(r => { textW = Math.max(textW, textWidthAt(ctx, r, 1)); });
        const boxW = textW + padX * 2;
        const boxH = lines.length * 10 + 2 + padY * 2;

        const colW = Math.max(190, boxW + 28);
        const canvas = $('#tt-canvas');
        canvas.width = Math.max(420, (panels.length * colW + 24) * Z);
        canvas.height = Math.max(220, (boxH + 64) * Z);
        ctx.imageSmoothingEnabled = false;
        ctx.fillStyle = '#23252b';
        ctx.fillRect(0, 0, canvas.width, canvas.height);

        panels.forEach((p, idx) => {
            const ox = 16 + idx * colW;
            const oy = 30;
            const title = p === 'java' ? 'Java 1.21.2+ (tooltip_style)' : p === 'pc' ? 'Bedrock PC (Hover)' : 'Bedrock Mobile (Touch)';
            ctx.fillStyle = '#c9ccd1';
            ctx.font = `${Math.max(10, 5 * Z)}px sans-serif`;
            ctx.fillText(title, ox * Z, 10 * Z);

            const s = p === 'mob' ? Math.min(1, 175 / Math.max(1, boxW)) : 1;
            const effZ = Z * s;
            if (p === 'mob') {
                ctx.strokeStyle = 'rgba(255,255,255,0.16)';
                ctx.strokeRect((ox - 4) * Z, (oy - 4) * Z, (boxW * s + 8) * Z, (boxH * s + 16) * Z);
            }
            if (frameImg) drawNineSlice(ctx, frameImg, ox / s, oy / s, boxW, boxH, border, effZ);
            runs.forEach((r, k) => {
                const ly = oy / s + padY + (k === 0 ? 0 : 2 + k * 10);
                drawTextAt(ctx, ox / s + padX, ly, r, effZ);
            });
            if (guides) {
                ctx.strokeStyle = 'rgba(80, 210, 255, 0.75)';
                ctx.strokeRect((ox + padX * s) * Z, (oy + padY * s) * Z, textW * effZ, (lines.length * 10 + 2) * effZ);
            }
        });
    }

    function drawCardsMode(ctx, panels, Z, guides) {
        const cards = (state.data && state.data.cards) || [];
        const sel = state.selectedCard >= 0 && cards[state.selectedCard] ? cards[state.selectedCard] : null;

        let cardDrawable = null, cw = 220, ch = 214;
        let animStrip = null, animBbox = null, animFrames = 20;
        let liveFxMode = 'none', liveIconCanvas = null;

        if (sel && sel.dataUrl) {
            cardDrawable = img(sel.dataUrl);
            cw = sel.width; ch = sel.height;
            if (sel.hasAnim && sel.animDataUrl && sel.animBbox) {
                animStrip = img(sel.animDataUrl);
                animBbox = sel.animBbox;
                animFrames = sel.animFrames || 20;
            }
        } else {
            const built = renderDesignerCardCanvas(false);
            cardDrawable = built.canvas;
            liveIconCanvas = built.iconCanvas;
            cw = built.canvas.width; ch = built.canvas.height;
            animBbox = built.fxRect;
            liveFxMode = ($('#ttc-fx') && $('#ttc-fx').value) || 'shimmer';
        }

        const mobScale = ch > 200 ? (200 / ch) : 1;
        const colW = Math.max(236, cw + 24);
        const canvas = $('#tt-canvas');
        canvas.width = Math.max(460, (panels.length * colW + 24) * Z);
        canvas.height = Math.max(240, (ch + 56) * Z);
        ctx.imageSmoothingEnabled = false;
        ctx.fillStyle = '#23252b';
        ctx.fillRect(0, 0, canvas.width, canvas.height);

        panels.forEach((p, idx) => {
            const ox = 16 + idx * colW;
            const oy = 28;
            const sc = p === 'mob' ? mobScale : 1;
            const title = p === 'java'
                ? `Java (${cw}×${ch})`
                : p === 'pc'
                    ? `Bedrock PC 1:1 (${cw}×${ch})`
                    : `Bedrock Mobile (${Math.round(cw * sc)}×${Math.round(ch * sc)})`;
            ctx.fillStyle = '#c9ccd1';
            ctx.font = `${Math.max(10, 5 * Z)}px sans-serif`;
            ctx.fillText(title, ox * Z, 10 * Z);

            if (cardDrawable) {
                ctx.drawImage(cardDrawable, ox * Z, oy * Z, cw * sc * Z, ch * sc * Z);
            }
            if (animStrip && animBbox) {
                const [bx, by, bw, bh] = animBbox;
                const f = state.animFrame % animFrames;
                ctx.drawImage(animStrip, f * bw, 0, bw, bh, (ox + bx * sc) * Z, (oy + by * sc) * Z, bw * sc * Z, bh * sc * Z);
            } else if (animBbox && liveFxMode !== 'none') {
                const [bx, by, bw, bh] = animBbox;
                drawLiveIconFxOverlay(ctx, ox, oy, bx * sc, by * sc, bw * sc, bh * sc, liveFxMode, Z, liveIconCanvas);
            }
            if (guides && animBbox) {
                const [bx, by, bw, bh] = animBbox;
                ctx.strokeStyle = '#ff6b6b';
                ctx.strokeRect((ox + bx * sc) * Z, (oy + by * sc) * Z, bw * sc * Z, bh * sc * Z);
            }
        });
    }

    function drawRulesMode(ctx, panels, Z, guides) {
        const upg = Number($('#tt-sim-upg') && $('#tt-sim-upg').value) || 0;
        const accent = ($('#ttr-accent') && $('#ttr-accent').value) || '#ffaa00';
        const stars = Math.max(0, Math.min(5, Number($('#ttr-stars') && $('#ttr-stars').value) || 5));
        const tier = (($('#ttr-tier') && $('#ttr-tier').value) || 'LEGENDARY').trim();
        const type = (($('#ttr-type') && $('#ttr-type').value) || 'SWORD').trim();
        const styleId = (($('#ttr-style') && $('#ttr-style').value) || '').trim().toLowerCase();
        const bLeft = (($('#ttr-bleft') && $('#ttr-bleft').value) || 'Level {req_level} {tier}')
            .replace('{req_level}', '60').replace('{tier}', tier).replace('{type}', type);
        const bRight = (($('#ttr-bright') && $('#ttr-bright').value) || '{type}')
            .replace('{req_level}', '60').replace('{tier}', tier).replace('{type}', type);
        const keepLore = $('#ttr-keep-lore') ? $('#ttr-keep-lore').checked : true;

        const dmg = 148 + upg * 12;
        const crit = 18 + Math.floor(upg * 0.8);
        const spd = (0.8 + upg * 0.03).toFixed(2);
        const acTag = `<#${accent.replace('#', '')}>`;

        const lines = [
            `${acTag}Starfall Greatsword${upg > 0 ? ' &e+' + upg : ''}`,
            `&7${tier} · ${type}${upg > 0 ? ' · +' + upg : ''}`,
        ];
        if (stars > 0) lines.push(`${acTag}${'★'.repeat(stars)}${'☆'.repeat(5 - stars)}`);
        lines.push('');
        lines.push(`&f&l${String(dmg).padEnd(7)}   ${acTag}&l${(crit + '%').padEnd(6)}   &f&l${spd}`);
        lines.push(`&7Damage    Crit     Atk Spd`);
        if (bLeft || bRight) {
            lines.push('&8────────────────────────');
            lines.push(`${acTag}${bLeft}   &8·   &e${bRight}`);
        }
        if (keepLore) {
            lines.push('&8────────────────────────');
            lines.push('&eDying Star &7(Right-Click · 40 Mana)');
            lines.push('&7Slam foes for &f220% &7weapon damage.');
        }

        const styles = (state.data && state.data.styles) || [];
        const matchedStyle = styles.find(s => s.id.toLowerCase() === styleId);
        const frameImg = matchedStyle && matchedStyle.dataUrl
            ? img(matchedStyle.dataUrl)
            : (state.data && state.data.rpgBgUrl ? img(state.data.rpgBgUrl) : buildStyleCanvas('#14101c', '#3e2f54', accent, 24, 24));
        const border = matchedStyle ? matchedStyle.border : [4, 5, 4, 4];

        const runs = lines.map(parseRuns);
        let textW = 0;
        runs.forEach(r => { textW = Math.max(textW, textWidthAt(ctx, r, 1)); });
        const padX = 10, padY = 9;
        const boxW = textW + padX * 2;
        const boxH = lines.length * 10 + 2 + padY * 2;
        const colW = Math.max(210, boxW + 24);

        const canvas = $('#tt-canvas');
        canvas.width = Math.max(440, (panels.length * colW + 24) * Z);
        canvas.height = Math.max(230, (boxH + 56) * Z);
        ctx.imageSmoothingEnabled = false;
        ctx.fillStyle = '#23252b';
        ctx.fillRect(0, 0, canvas.width, canvas.height);

        panels.forEach((p, idx) => {
            const ox = 16 + idx * colW;
            const oy = 28;
            const title = p === 'java' ? 'Java (Mode C + tooltip_style)' : p === 'pc' ? 'Bedrock PC (Mode C Live)' : 'Bedrock Mobile (Touch)';
            ctx.fillStyle = '#c9ccd1';
            ctx.font = `${Math.max(10, 5 * Z)}px sans-serif`;
            ctx.fillText(title, ox * Z, 10 * Z);

            const s = p === 'mob' ? Math.min(1, 185 / Math.max(1, boxW)) : 1;
            const effZ = Z * s;
            if (frameImg) drawNineSlice(ctx, frameImg, ox / s, oy / s, boxW, boxH, border, effZ);
            runs.forEach((r, k) => {
                drawTextAt(ctx, ox / s + padX, oy / s + padY + (k === 0 ? 0 : 2 + k * 10), r, effZ);
            });
            if (guides) {
                ctx.strokeStyle = 'rgba(255,190,60,0.75)';
                ctx.strokeRect((ox + padX * s) * Z, (oy + padY * s) * Z, textW * effZ, (lines.length * 10 + 2) * effZ);
            }
        });
    }

    /* ---------- Legacy v2 drawing ---------- */
    function partByCp(cp) { return state.data && (state.data.parts || []).find(p => p.codepoint === cp); }
    function rowTop(k) { const c = cfg(); return k === 0 ? 0 : c.firstLineGap + c.lineHeight * k; }
    function filteredSamples() {
        if (!state.data || !state.data.samples) return [];
        const q = (($('#tt-sample-search') && $('#tt-sample-search').value) || '').trim().toLowerCase();
        return state.data.samples.filter(s => !q || s.id.toLowerCase().includes(q) || s.source.toLowerCase().includes(q));
    }
    function currentSample() {
        const list = filteredSamples();
        if (list.length) return list[Math.min(state.selectedSample, list.length - 1)];
        const parts = ((state.data && state.data.parts) || []).filter(p => p.enabled);
        if (!parts.length) return null;
        const by = (role) => parts.find(p => p.role === role);
        const tx = cfg().textX != null ? cfg().textX : (state.data.autoTextX || 0);
        const mk = (p, text) => ({ part: p ? p.codepoint : null, glyphX: p ? (p.glyphX != null ? p.glyphX : (p.autoGlyphX || 0)) : null, textX: text ? tx : null, text: text || '' });
        const mid = by('middle') || parts[0];
        return { id: 'Example', source: 'synthetic', lines: [mk(by('top') || mid, '&fExample Item'), mk(by('section'), ''), mk(mid, '&7First lore line'), mk(mid, '&c+5% Damage'), mk(by('bottom'), '')] };
    }
    function bedrockTextX(l) {
        const c = cfg();
        const x0 = c.textX != null ? c.textX : (state.data.autoTextX || 0);
        if (l.textX == null) return x0;
        const sw = Math.max(1, c.spaceWidth);
        return x0 + Math.max(0, Math.round((l.textX - x0) / sw)) * sw;
    }

    function drawV2Mode(ctx, Z, guides) {
        const canvas = $('#tt-canvas');
        const sample = state.data && cfg() ? currentSample() : null;
        const view = ($('#tt-view') && $('#tt-view').value) || 'both';
        const showBoth = view === 'both' || view === 'all3';
        const colW = 200;
        const cols = showBoth ? 2 : 1;
        const nLines = sample ? sample.lines.length : 6;
        canvas.width = Math.max(300, (cols * colW + 30) * Z);
        canvas.height = Math.max(200, (nLines * 10 + 70) * Z);
        ctx.imageSmoothingEnabled = false;
        ctx.fillStyle = '#2b2d31';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        if (!sample) {
            ctx.fillStyle = '#9aa0a6';
            ctx.font = '13px sans-serif';
            ctx.fillText('No legacy v2 font-art parts detected. Use 9-Slice Frames, Full Cards, or RPG Rules above.', 16, 32);
            return;
        }
        const c = cfg();
        const oy = 30;
        const bg = img(state.data.backgroundUrl);
        if (view !== 'bedrock' && view !== 'mobile') {
            ctx.fillStyle = '#c9ccd1'; ctx.font = `${Math.max(10, 5 * Z)}px sans-serif`; ctx.fillText('Java', 20 * Z, 9 * Z);
            const runs = sample.lines.map(l => parseRuns(l.text));
            let w = 0;
            sample.lines.forEach((l, k) => { w = Math.max(w, (l.textX != null ? l.textX : (c.textX || 0)) + (l.text ? textWidthAt(ctx, runs[k], 1) : 0)); });
            if (bg) drawNineSlice(ctx, bg, 20, oy - 4, w + 8, (sample.lines.length === 1 ? 8 : 10 * sample.lines.length + 2) + 8, 2, Z);
            sample.lines.forEach((l, k) => {
                const y = oy + (k === 0 ? 0 : 2 + 10 * k);
                const p = l.part != null ? partByCp(l.part) : null;
                if (p && l.glyphX != null) {
                    const im = img(p.dataUrl);
                    const dk = c.bakeShadow ? darkCopy(p.dataUrl) : null;
                    if (dk) ctx.drawImage(dk, (24 + l.glyphX + 1) * Z, (y + p.top + 1) * Z, p.width * Z, p.height * Z);
                    if (im) ctx.drawImage(im, (24 + l.glyphX) * Z, (y + p.top) * Z, p.width * Z, p.height * Z);
                }
                if (l.text) drawTextAt(ctx, 24 + (l.textX != null ? l.textX : 0), y, runs[k], Z);
            });
        }
        if (view !== 'java') {
            const ox = showBoth ? 24 + colW : 24;
            ctx.fillStyle = '#c9ccd1'; ctx.font = `${Math.max(10, 5 * Z)}px sans-serif`; ctx.fillText('Bedrock', (ox - 4) * Z, 9 * Z);
            const cv = state.data.canvas;
            const x0 = c.textX != null ? c.textX : (state.data.autoTextX || 0);
            const runs = sample.lines.map(l => parseRuns(l.text));
            let mw = 0;
            sample.lines.forEach((l, k) => { if (l.text) mw = Math.max(mw, bedrockTextX(l) - x0 + textWidthAt(ctx, runs[k], 1)); });
            if (c.javaBackground && bg) drawNineSlice(ctx, bg, ox - 4, oy - 4, mw + 8 + Math.max(0, x0), c.lineHeight * sample.lines.length + 8 + c.firstLineGap, 2, Z);
            if (cv) {
                for (let k = 0; k < Math.min(sample.lines.length, c.rows); k++) {
                    const p = sample.lines[k].part != null ? partByCp(sample.lines[k].part) : null;
                    const im = p && p.enabled && p.canvasUrl ? img(p.canvasUrl) : null;
                    if (im) ctx.drawImage(im, (ox + cv.left) * Z, (oy + rowTop(k) + cv.top) * Z, cv.width * Z, cv.height * Z);
                    if (guides) {
                        ctx.strokeStyle = k % 2 ? 'rgba(80,200,255,.45)' : 'rgba(255,200,80,.45)';
                        ctx.strokeRect((ox + cv.left) * Z + 0.5, (oy + rowTop(k)) * Z + 0.5, cv.width * Z - 1, c.lineHeight * Z - 1);
                    }
                }
            }
            sample.lines.forEach((l, k) => {
                if (l.text) drawTextAt(ctx, ox + bedrockTextX(l), oy + c.textY + (k === 0 ? 0 : rowTop(k)), runs[k], Z);
            });
        }
    }

    function draw() {
        const canvas = $('#tt-canvas');
        if (!canvas) return;
        const ctx = canvas.getContext('2d');
        const guides = $('#tt-guides') && $('#tt-guides').checked;
        const panels = activePanels();
        const Z = state.zoom;
        if (state.mode === 'styles') drawNineSliceMode(ctx, panels, Z, guides);
        else if (state.mode === 'cards') drawCardsMode(ctx, panels, Z, guides);
        else if (state.mode === 'rules') drawRulesMode(ctx, panels, Z, guides);
        else drawV2Mode(ctx, Z, guides);
        if ($('#tt-zoom-label')) $('#tt-zoom-label').textContent = `${Z * 100}%`;
    }

    /* ---------- animation loop for live 12 FPS Full-Card FX ---------- */
    function syncAnimLoop() {
        const need = state.mode === 'cards' && document.querySelector('.j2b-pane[data-pane="tooltip"].active');
        if (need && !animTimer) {
            animTimer = setInterval(() => {
                state.animFrame = (state.animFrame + 1) % 20;
                draw();
            }, 84); // ~12 FPS matching Bedrock flip_book
        } else if (!need && animTimer) {
            clearInterval(animTimer);
            animTimer = null;
        }
    }

    /* ---------- sidebar rendering ---------- */
    function updateCounts() {
        const styles = (state.data && state.data.styles) || [];
        const cards = (state.data && state.data.cards) || [];
        const rules = cfg().rules || [];
        const parts = ((state.data && state.data.parts) || []).filter(p => p.enabled);
        if ($('#tt-cnt-styles')) $('#tt-cnt-styles').textContent = styles.length;
        if ($('#tt-cnt-cards')) $('#tt-cnt-cards').textContent = cards.length;
        if ($('#tt-cnt-rules')) $('#tt-cnt-rules').textContent = rules.length;
        if ($('#tt-cnt-parts')) $('#tt-cnt-parts').textContent = parts.length;
        if ($('#tab-count-tooltip')) $('#tab-count-tooltip').textContent = styles.length + cards.length + rules.length + parts.length;
    }

    function renderStylesList() {
        const box = $('#tt-styles-list');
        if (!box) return;
        const list = (state.data && state.data.styles) || [];
        if (!list.length) {
            box.innerHTML = '<div class="j2b-muted" style="padding:8px">No 9-slice styles yet. Pick a preset below or click "+ New Frame".</div>';
            return;
        }
        box.innerHTML = list.map((s, i) => `
            <div class="cgui-item ${i === state.selectedStyle ? 'active' : ''}" data-ttstyle="${i}">
                <img class="tt-card-thumb" style="width:28px;height:28px" src="${s.dataUrl}" alt="" />
                <div class="cgui-item-info">
                    <strong>${esc(s.id)} <span class="tt-role">${esc(s.source || 'pack')}</span></strong>
                    <span>code s${esc(s.code)} · ${s.width}×${s.height} · pad ${s.padX}/${s.padY}</span>
                </div>
            </div>`).join('');
    }

    function renderCardsList() {
        const box = $('#tt-cards-list');
        if (!box) return;
        const list = (state.data && state.data.cards) || [];
        if (!list.length) {
            box.innerHTML = '<div class="j2b-muted" style="padding:8px">No full cards yet. Scan a pack (e.g. RPEngine studio.zip) or click "+ New Card".</div>';
            return;
        }
        box.innerHTML = list.map((c, i) => `
            <div class="cgui-item ${i === state.selectedCard ? 'active' : ''}" data-ttcard="${i}">
                <img class="tt-card-thumb" src="${c.dataUrl}" alt="" />
                <div class="cgui-item-info">
                    <strong>${esc(c.id)} ${c.hasAnim ? '<span class="tt-role">FX</span>' : ''}</strong>
                    <span>c${esc(c.code)} · ${c.width}×${c.height} · ${esc(c.source || 'pack')}</span>
                </div>
            </div>`).join('');
    }

    function renderRulesList() {
        const box = $('#tt-rules-list');
        if (!box) return;
        const list = cfg().rules || [];
        if (!list.length) {
            box.innerHTML = '<div class="j2b-muted" style="padding:8px">No rules yet. Click "+ Add Rule" to bind MMOItems / IA / CE / Nexo / Oraxen items.</div>';
            return;
        }
        box.innerHTML = list.map((r, i) => {
            const cond = r.mmoitemsTier ? `tier:${r.mmoitemsTier}` : r.mmoitemsId ? `id:${r.mmoitemsId}` : r.material ? `mat:${r.material}` : r.itemModel ? `model:${r.itemModel}` : (r.loreContains || 'match');
            return `<div class="cgui-item ${i === state.selectedRule ? 'active' : ''}" data-ttrule="${i}">
                <div class="cgui-item-info">
                    <strong>${esc(r.name)} <span class="tt-role">${esc(r.outputMode || 'style')}</span></strong>
                    <span>${esc(cond)} → ${esc(r.outputMode === 'card' ? r.card : (r.style || 'rpg_bg'))}</span>
                </div>
            </div>`;
        }).join('');
    }

    function renderParts() {
        const box = $('#tt-parts');
        if (!box) return;
        const parts = (state.data && state.data.parts) || [];
        if (!parts.length) {
            box.innerHTML = '<div class="j2b-muted" style="padding:8px">No legacy v2 font-art tooltip parts found.</div>';
            return;
        }
        box.innerHTML = parts.map((p, i) => `
            <div class="cgui-item tt-part ${i === state.selectedPart ? 'active' : ''} ${p.enabled ? '' : 'is-off'}" data-tpart="${i}">
                <input type="checkbox" data-tpart-on="${i}" ${p.enabled ? 'checked' : ''} title="Include this part" />
                <img src="${p.dataUrl}" alt="" />
                <div class="cgui-item-info">
                    <strong>${esc(p.name)} <span class="tt-role">${esc(p.role)}</span></strong>
                    <span>${esc(p.hex)} · ${p.width}×${p.height}${p.code ? ` · ${p.code}` : ''}</span>
                </div>
            </div>`).join('');
    }

    function renderSamples() {
        const list = filteredSamples();
        if ($('#tt-sample-count')) $('#tt-sample-count').textContent = (state.data && state.data.samples) ? state.data.samples.length : 0;
        const status = $('#tt-cfg-status');
        if (status) {
            const n = (state.data && state.data.samples) ? state.data.samples.length : 0;
            status.textContent = `${n} sample${n === 1 ? '' : 's'}`;
            status.classList.toggle('has-cfg', n > 0);
        }
        const box = $('#tt-samples');
        if (!box) return;
        if (!list.length) {
            box.innerHTML = '<div class="j2b-muted" style="padding:8px">No v2 item configs scanned.</div>';
            return;
        }
        box.innerHTML = list.slice(0, 200).map((s, i) => `
            <div class="cgui-cand ${i === state.selectedSample ? 'active' : ''}" data-tsample="${i}">
                <div class="cgui-cand-meta"><span>${esc(s.id)}</span><code>${esc(s.source.split(/[\\/]/).slice(-2).join('/'))} · ${s.lines.length} lines</code></div>
            </div>`).join('');
    }

    function setVal(sel, v) { const el = $(sel); if (el && document.activeElement !== el) el.value = v == null ? '' : v; }
    function setChk(sel, v) { const el = $(sel); if (el) el.checked = !!v; }

    function renderForm() {
        const c = cfg();
        setChk('#tt-enabled', c.enabled);
        setVal('#tt-rows', c.rows);
        setVal('#tt-text-x', c.textX != null ? c.textX : (state.data ? state.data.autoTextX : 0));
        setVal('#tt-text-y', c.textY);
        setVal('#tt-line-height', c.lineHeight);
        setVal('#tt-gap', c.firstLineGap);
        setVal('#tt-line-padding', c.linePadding);
        setVal('#tt-space', c.spaceWidth);
        setVal('#tt-cursor-x', c.cursorOffset[0]);
        setVal('#tt-cursor-y', c.cursorOffset[1]);
        setVal('#tt-touch-x', c.touchOffset[0]);
        setVal('#tt-touch-y', c.touchOffset[1]);
        setChk('#tt-shadow', c.bakeShadow);
        setChk('#tt-bg', c.javaBackground);
        setChk('#tt-touch', c.touch);
        setChk('#tt-debug', c.debug);

        const p = state.data && state.data.parts ? state.data.parts[state.selectedPart] : null;
        if ($('#tt-part-x')) { $('#tt-part-x').disabled = !p; setVal('#tt-part-x', p ? (p.glyphX != null ? p.glyphX : p.autoGlyphX) : ''); }
        if ($('#tt-part-role')) { $('#tt-part-role').disabled = !p; if (p) $('#tt-part-role').value = p.role || 'section'; }

        const styles = (state.data && state.data.styles) || [];
        const cards = (state.data && state.data.cards) || [];
        if ($('#tt-cost')) {
            if (state.mode === 'v2') {
                const per = c.rows + 6 + (c.javaBackground ? 2 : 0);
                $('#tt-cost').textContent = c.enabled ? `${per} controls / slot · ${per * SLOTS_LARGE} large chest` : 'v2 Disabled';
            } else {
                $('#tt-cost').textContent = `v3 Unified: ${styles.length} frame(s) · ${cards.length} card(s) · ${c.rules.length} rule(s)`;
            }
        }

        const pre = $('#tt-json-preview');
        if (pre && state.data) {
            const partsTxt = [];
            if (state.data.tooltipsYml) partsTxt.push(`# plugins/KaizerCore/tooltips.yml\n${state.data.tooltipsYml}`);
            if (state.data.manifestPreview) partsTxt.push(`// kaizer_tooltips.json (v3)\n${state.data.manifestPreview}`);
            if (state.data.uiPreview) partsTxt.push(`// ui/ui_common.json (preview)\n${state.data.uiPreview.slice(0, 4000)}${state.data.uiPreview.length > 4000 ? '\n// ...' : ''}`);
            pre.textContent = partsTxt.length ? partsTxt.join('\n\n') : '// Create a frame, card, or rule above to preview the generated files';
        }
    }

    function populatePackItemPicker() {
        const sel = $('#ttc-pack-item');
        if (!sel) return;
        const prev = sel.value;
        const items = (getItemsFn ? getItemsFn() : []).filter(it => !it.isEntityBone);
        const opts = ['<option value="">— Standalone / Custom Item —</option>'];
        for (const it of items.slice(0, 500)) {
            const label = `${it.displayName || it.key} (${(it.baseItem || 'item').replace('minecraft:', '')})`;
            opts.push(`<option value="${esc(it.key)}">${esc(label)}</option>`);
        }
        sel.innerHTML = opts.join('');
        if (prev && items.some(it => it.key === prev)) sel.value = prev;
    }

    function renderAll() {
        populatePackItemPicker();
        updateCounts();
        renderStylesList();
        renderCardsList();
        renderRulesList();
        renderParts();
        renderSamples();
        renderForm();
        draw();
    }

    function applyData(data) {
        state.data = data;
        if (state.selectedPart >= (data.parts || []).length) state.selectedPart = -1;
        if (state.selectedStyle >= (data.styles || []).length) state.selectedStyle = (data.styles || []).length ? 0 : -1;
        if (state.selectedCard >= (data.cards || []).length) state.selectedCard = (data.cards || []).length ? 0 : -1;
        if (state.selectedRule >= cfg().rules.length) state.selectedRule = cfg().rules.length ? 0 : -1;
        renderAll();
    }

    /* ---------- mode switching ---------- */
    function switchMode(mode) {
        state.mode = mode;
        $$('#tt-subtabs button').forEach(b => b.classList.toggle('active', b.dataset.ttmode === mode));
        $$('.tt-side-panel').forEach(p => { p.hidden = p.dataset.ttside !== mode; });
        $$('.tt-mode-form').forEach(f => { f.hidden = f.dataset.ttform !== mode; });
        if ($('#tt-auto')) $('#tt-auto').hidden = mode !== 'v2';
        if ($('#tt-stress-wrap')) $('#tt-stress-wrap').hidden = mode !== 'styles';
        syncAnimLoop();
        renderForm();
        draw();
    }

    /* ---------- persistence ---------- */
    function upsertPartCfg(p) {
        const c = cfg();
        let pc = c.parts.find(x => x.codepoint === p.codepoint);
        if (!pc) {
            pc = { codepoint: p.codepoint, enabled: p.enabled, glyphX: p.glyphX != null ? p.glyphX : (p.autoGlyphX != null ? p.autoGlyphX : null), role: p.role };
            c.parts.push(pc);
        }
        return pc;
    }

    function scheduleSave() {
        setSync('Saving…', 'busy');
        clearTimeout(saveTimer);
        saveTimer = setTimeout(save, 350);
        draw();
    }

    async function save(configOverride) {
        clearTimeout(saveTimer);
        saveTimer = null;
        if (!invokeFn) {
            renderAll();
            setSync('Local preview', 'ok');
            return;
        }
        try {
            const res = await invokeFn('j2b_save_tooltips', { config: configOverride || cfg() });
            applyData(res);
            setSync('Auto-synced', 'ok');
        } catch (err) {
            setSync('Save failed', 'err');
            toastFn(`Tooltip save failed: ${err}`, 'error');
        }
    }

    /* ---------- Designer actions ---------- */
    function saveStyleFromForm() {
        const c = cfg();
        const id = ($('#tts-id').value || 'kaizer:custom_frame').trim().toLowerCase();
        const spec = {
            id,
            bgHex: $('#tts-bg').value || '#14101c',
            borderHex: $('#tts-border').value || '#3e2f54',
            accentHex: $('#tts-accent').value || '#ffaa00',
            borderPx: Math.max(1, Math.min(12, Number($('#tts-bpx').value) || 4)),
            padX: Math.max(4, Math.min(24, Number($('#tts-padx').value) || 8)),
            padY: Math.max(4, Math.min(24, Number($('#tts-pady').value) || 8)),
            width: 24,
            height: 24,
            pngB64: state.uploadedStylePng || null,
        };
        const idx = c.customStyles.findIndex(s => s.id.toLowerCase() === id);
        if (idx >= 0) c.customStyles[idx] = spec;
        else c.customStyles.push(spec);
        save().then(() => {
            const list = (state.data && state.data.styles) || [];
            state.selectedStyle = list.findIndex(s => s.id.toLowerCase() === id);
            renderAll();
            toastFn(`Saved 9-slice frame "${id}"`, 'ok');
        });
    }

    function saveCardFromForm(overridePngB64, overrideFxRect) {
        const c = cfg();
        const id = ($('#ttc-id').value || 'custom_card').trim().toLowerCase().replace(/[^a-z0-9_]/g, '_') || 'custom_card';
        const built = overridePngB64 ? null : renderDesignerCardCanvas(true);
        const pngB64 = overridePngB64 || built.canvas.toDataURL('image/png');
        const fxMode = ($('#ttc-fx') && $('#ttc-fx').value) || 'shimmer';
        const material = (($('#ttc-material') && $('#ttc-material').value) || 'NETHERITE_SWORD').trim().toUpperCase().replace(/^MINECRAFT:/, '');
        const itemModel = state.boundItemModel || '';
        const spec = {
            id,
            font: `kaizer_tt:tooltip/${id}`,
            pngB64,
            fxMode,
            // For Designer cards, exact item pixels already carry alpha 240..254 — leave fxRect null so background box stays static!
            fxRect: overrideFxRect || null,
            material,
            itemModel,
        };
        const idx = c.customCards.findIndex(x => x.id.toLowerCase() === id);
        if (idx >= 0) c.customCards[idx] = spec;
        else c.customCards.push(spec);

        // Auto-bind a KaizerCore tooltips.yml rule for the bound pack item / material if enabled
        if ($('#ttc-auto-rule') && $('#ttc-auto-rule').checked && (itemModel || material)) {
            const rName = `card_${id}`;
            const ruleSpec = {
                name: rName,
                mmoitemsTier: '', mmoitemsType: '', mmoitemsId: '', nbtKey: '', nbtValue: '',
                itemModel: itemModel,
                material: itemModel ? '' : material,
                loreContains: '',
                outputMode: 'card',
                style: '',
                card: id,
                accent: ($('#ttc-accent') && $('#ttc-accent').value) || '#ffaa22',
                stars: 5, stats: [], badgeLeft: '', badgeRight: '', preserveLore: true, applyToJava: false,
            };
            const rIdx = c.rules.findIndex(r => r.name.toLowerCase() === rName);
            if (rIdx >= 0) c.rules[rIdx] = ruleSpec;
            else c.rules.push(ruleSpec);
        }

        save().then(() => {
            const list = (state.data && state.data.cards) || [];
            state.selectedCard = list.findIndex(x => x.id.toLowerCase() === id);
            renderAll();
            toastFn(`Baked card "${id}" (${material}, ${fxMode === 'none' ? 'static' : fxMode + ' on item pixels'})`, 'ok');
        });
    }

    function saveRuleFromForm() {
        const c = cfg();
        const name = ($('#ttr-name').value || `rule_${c.rules.length + 1}`).trim();
        const statsRaw = ($('#ttr-stats').value || '').split(',').map(s => s.trim()).filter(Boolean);
        const spec = {
            name,
            mmoitemsTier: ($('#ttr-tier').value || '').trim(),
            mmoitemsType: ($('#ttr-type').value || '').trim(),
            mmoitemsId: ($('#ttr-id').value || '').trim(),
            nbtKey: '',
            nbtValue: '',
            itemModel: ($('#ttr-model').value || '').trim(),
            material: ($('#ttr-mat').value || '').trim(),
            loreContains: ($('#ttr-lore').value || '').trim(),
            outputMode: ($('#ttr-mode').value || 'rpg-card'),
            style: ($('#ttr-style').value || '').trim(),
            card: ($('#ttr-card').value || '').trim(),
            accent: ($('#ttr-accent').value || '#ffaa00'),
            stars: Math.max(0, Math.min(5, Number($('#ttr-stars').value) || 0)),
            stats: statsRaw,
            badgeLeft: ($('#ttr-bleft').value || '').trim(),
            badgeRight: ($('#ttr-bright').value || '').trim(),
            preserveLore: $('#ttr-keep-lore').checked,
            applyToJava: $('#ttr-java').checked,
        };
        const idx = state.selectedRule >= 0 && state.selectedRule < c.rules.length
            ? state.selectedRule
            : c.rules.findIndex(r => r.name.toLowerCase() === name.toLowerCase());
        if (idx >= 0) { c.rules[idx] = spec; state.selectedRule = idx; }
        else { c.rules.push(spec); state.selectedRule = c.rules.length - 1; }
        save().then(() => toastFn(`Saved rule "${name}" to tooltips.yml`, 'ok'));
    }

    function loadRuleToForm(r) {
        if (!r) return;
        setVal('#ttr-name', r.name);
        setVal('#ttr-tier', r.mmoitemsTier);
        setVal('#ttr-type', r.mmoitemsType);
        setVal('#ttr-id', r.mmoitemsId);
        setVal('#ttr-mat', r.material);
        setVal('#ttr-model', r.itemModel);
        setVal('#ttr-lore', r.loreContains);
        setVal('#ttr-mode', r.outputMode || 'style');
        setVal('#ttr-style', r.style);
        setVal('#ttr-card', r.card);
        setVal('#ttr-accent', r.accent || '#ffaa00');
        setVal('#ttr-stars', r.stars != null ? r.stars : 5);
        setVal('#ttr-stats', (r.stats || []).join(', '));
        setVal('#ttr-bleft', r.badgeLeft);
        setVal('#ttr-bright', r.badgeRight);
        setChk('#ttr-java', r.applyToJava !== false);
        setChk('#ttr-keep-lore', r.preserveLore !== false);
    }

    function num(sel, fallback) { const v = Number($(sel).value); return Number.isFinite(v) ? v : fallback; }

    function onV2FormInput(ev) {
        const c = cfg();
        const id = ev.target.id;
        if (id === 'tt-enabled') c.enabled = ev.target.checked;
        else if (id === 'tt-rows') c.rows = Math.max(1, Math.min(48, Math.round(num('#tt-rows', c.rows))));
        else if (id === 'tt-text-x') c.textX = $('#tt-text-x').value === '' ? null : Math.round(num('#tt-text-x', 0));
        else if (id === 'tt-text-y') c.textY = Math.round(num('#tt-text-y', 0));
        else if (id === 'tt-line-height') c.lineHeight = Math.max(1, Math.round(num('#tt-line-height', 10)));
        else if (id === 'tt-gap') c.firstLineGap = Math.round(num('#tt-gap', 2));
        else if (id === 'tt-line-padding') c.linePadding = num('#tt-line-padding', 0);
        else if (id === 'tt-space') c.spaceWidth = Math.max(1, Math.round(num('#tt-space', 4)));
        else if (id === 'tt-cursor-x') c.cursorOffset[0] = Math.round(num('#tt-cursor-x', 12));
        else if (id === 'tt-cursor-y') c.cursorOffset[1] = Math.round(num('#tt-cursor-y', -12));
        else if (id === 'tt-touch-x') c.touchOffset[0] = Math.round(num('#tt-touch-x', 0));
        else if (id === 'tt-touch-y') c.touchOffset[1] = Math.round(num('#tt-touch-y', 0));
        else if (id === 'tt-shadow') c.bakeShadow = ev.target.checked;
        else if (id === 'tt-bg') c.javaBackground = ev.target.checked;
        else if (id === 'tt-touch') c.touch = ev.target.checked;
        else if (id === 'tt-debug') c.debug = ev.target.checked;
        else if (id === 'tt-part-x' || id === 'tt-part-role') {
            const p = state.data && state.data.parts ? state.data.parts[state.selectedPart] : null;
            if (!p) return;
            const pc = upsertPartCfg(p);
            if (id === 'tt-part-x') { pc.glyphX = $('#tt-part-x').value === '' ? null : Math.round(num('#tt-part-x', 0)); p.glyphX = pc.glyphX; }
            else { pc.role = ev.target.value; p.role = pc.role; }
        } else return;
        scheduleSave();
    }

    function readFileAsDataUrl(file, cb) {
        if (!file) return;
        const r = new FileReader();
        r.onload = () => cb(String(r.result || ''));
        r.readAsDataURL(file);
    }

    /* ---------- lifecycle ---------- */
    async function refresh() {
        if (!invokeFn) { renderAll(); return; }
        try {
            const data = await invokeFn('j2b_get_tooltips');
            if (data) applyData(data);
        } catch (err) {
            renderAll();
        }
    }

    function reset() {
        clearTimeout(saveTimer);
        state.data = null;
        state.selectedStyle = -1;
        state.selectedCard = -1;
        state.selectedRule = -1;
        state.selectedPart = -1;
        state.selectedSample = 0;
        state.uploadedStylePng = null;
        state.uploadedIconImg = null;
        state.images.clear();
        state.dark.clear();
        if ($('#tt-sample-search')) $('#tt-sample-search').value = '';
        renderAll();
    }

    function init(opts) {
        invokeFn = opts.invoke;
        toastFn = opts.toast || (() => {});
        getItemsFn = opts.getItems || (() => []);

        // Mode subtabs
        $('#tt-subtabs').addEventListener('click', (e) => {
            const btn = e.target.closest('button[data-ttmode]');
            if (btn) switchMode(btn.dataset.ttmode);
        });

        // 1-Click Universal Export Bundle (ItemsAdder / CraftEngine / Nexo / Oraxen / Vanilla)
        $('#tt-export-bundle').addEventListener('click', async () => {
            if (!invokeFn) { toastFn('Desktop app required to export files', 'error'); return; }
            const btn = $('#tt-export-bundle');
            const targetPlugin = ($('#tt-export-target') && $('#tt-export-target').value) || 'itemsadder';
            try {
                btn.disabled = true;
                if (saveTimer) await save();
                const res = await invokeFn('j2b_export_tooltip_bundle', { targetPlugin, outDir: null });
                if (res && res.cancelled) return;
                toastFn(`Exported ${res.targetPlugin.toUpperCase()} bundle (${res.stylesCount} frame, ${res.cardsCount} card, ${res.rulesCount} rule) -> ${res.outDir}`, 'ok');
            } catch (err) {
                toastFn(`Bundle export failed: ${err}`, 'error');
            } finally {
                btn.disabled = false;
            }
        });

        // Preview controls
        $('#tt-view').addEventListener('change', draw);
        $('#tt-guides').addEventListener('change', draw);
        if ($('#tt-stress')) $('#tt-stress').addEventListener('change', draw);
        $('#tt-zoom-in').addEventListener('click', () => { state.userZoom = true; state.zoom = Math.min(6, state.zoom + 1); draw(); });
        $('#tt-zoom-out').addEventListener('click', () => { state.userZoom = true; state.zoom = Math.max(1, state.zoom - 1); draw(); });
        if (window.FontFace && document.fonts) new FontFace('KzPixel', 'url(fonts/KzPixel.ttf)').load().then(f => { document.fonts.add(f); draw(); }, () => {});

        // Mode A: 9-Slice Frame Designer
        $('#tt-style-presets').addEventListener('click', (e) => {
            const b = e.target.closest('[data-stpreset]');
            if (!b) return;
            const p = STYLE_PRESETS[b.dataset.stpreset];
            if (!p) return;
            state.selectedStyle = -1;
            state.uploadedStylePng = null;
            $('#tts-id').value = p.id;
            $('#tts-bg').value = p.bgHex;
            $('#tts-border').value = p.borderHex;
            $('#tts-accent').value = p.accentHex;
            $('#tts-bpx').value = p.borderPx;
            $('#tts-padx').value = p.padX;
            $('#tts-pady').value = p.padY;
            draw();
        });
        $('#tt-new-style').addEventListener('click', () => {
            state.selectedStyle = -1;
            state.uploadedStylePng = null;
            $('#tts-id').value = `kaizer:frame_${cfg().customStyles.length + 1}`;
            renderStylesList();
            draw();
        });
        $('#tt-styles-list').addEventListener('click', (e) => {
            const row = e.target.closest('[data-ttstyle]');
            if (!row) return;
            state.selectedStyle = Number(row.dataset.ttstyle);
            const s = (state.data && state.data.styles || [])[state.selectedStyle];
            if (s) {
                const spec = cfg().customStyles.find(x => x.id.toLowerCase() === s.id.toLowerCase());
                $('#tts-id').value = s.id;
                if (spec) {
                    $('#tts-bg').value = spec.bgHex;
                    $('#tts-border').value = spec.borderHex;
                    $('#tts-accent').value = spec.accentHex;
                    $('#tts-bpx').value = spec.borderPx;
                    $('#tts-padx').value = spec.padX;
                    $('#tts-pady').value = spec.padY;
                }
            }
            renderStylesList();
            draw();
        });
        $('#tt-style-form').addEventListener('input', () => { state.selectedStyle = -1; draw(); });
        $('#tts-upload').addEventListener('change', (e) => {
            readFileAsDataUrl(e.target.files && e.target.files[0], (url) => { state.uploadedStylePng = url; state.selectedStyle = -1; draw(); });
        });
        $('#tts-save').addEventListener('click', saveStyleFromForm);
        $('#tts-delete').addEventListener('click', () => {
            const list = (state.data && state.data.styles) || [];
            const sel = list[state.selectedStyle];
            if (!sel) return;
            const c = cfg();
            const before = c.customStyles.length;
            c.customStyles = c.customStyles.filter(x => x.id.toLowerCase() !== sel.id.toLowerCase());
            if (c.customStyles.length === before) { toastFn('Pack-discovered styles come from the scanned pack', 'error'); return; }
            state.selectedStyle = -1;
            save();
        });

        // Mode B: Full Cards + Icon FX Designer
        $('#ttc-pack-item').addEventListener('change', (e) => {
            const key = e.target.value;
            const items = getItemsFn ? getItemsFn() : [];
            const row = items.find(it => it.key === key);
            if (!row) {
                state.boundItemModel = '';
                state.uploadedIconImg = null;
                draw();
                return;
            }
            const cleanMat = (row.baseItem || 'NETHERITE_SWORD').replace(/^minecraft:/i, '').toUpperCase();
            const slug = (row.displayName || row.key || 'card').toLowerCase().replace(/[^a-z0-9_]/g, '_').replace(/^_+|_+$/g, '') || 'card';
            $('#ttc-id').value = slug;
            $('#ttc-title').value = row.displayName || slug;
            $('#ttc-material').value = cleanMat;
            state.boundItemModel = row.modelPath || row.itemModel || '';
            state.selectedCard = -1;
            if (row.iconDataUrl) {
                const im = new Image();
                im.onload = () => { state.uploadedIconImg = im; draw(); };
                im.src = row.iconDataUrl;
            } else {
                state.uploadedIconImg = null;
                draw();
            }
        });
        $('#tt-new-card').addEventListener('click', () => {
            state.selectedCard = -1;
            state.boundItemModel = '';
            if ($('#ttc-pack-item')) $('#ttc-pack-item').value = '';
            $('#ttc-id').value = `card_${cfg().customCards.length + 1}`;
            renderCardsList();
            draw();
        });
        $('#tt-cards-list').addEventListener('click', (e) => {
            const row = e.target.closest('[data-ttcard]');
            if (!row) return;
            state.selectedCard = Number(row.dataset.ttcard);
            const card = (state.data && state.data.cards || [])[state.selectedCard];
            if (card) $('#ttc-id').value = card.id;
            renderCardsList();
            draw();
        });
        $('#tt-card-form').addEventListener('input', () => { state.selectedCard = -1; draw(); });
        $('#tt-card-form').addEventListener('change', () => { state.selectedCard = -1; draw(); });
        $('#ttc-icon-file').addEventListener('change', (e) => {
            readFileAsDataUrl(e.target.files && e.target.files[0], (url) => {
                const im = new Image();
                im.onload = () => { state.uploadedIconImg = im; state.selectedCard = -1; draw(); };
                im.src = url;
            });
        });
        $('#ttc-save').addEventListener('click', () => saveCardFromForm(null, null));
        $('#ttc-import-png').addEventListener('click', () => $('#ttc-import-file').click());
        $('#ttc-import-file').addEventListener('change', (e) => {
            const f = e.target.files && e.target.files[0];
            if (!f) return;
            $('#ttc-id').value = f.name.replace(/\.png$/i, '').toLowerCase().replace(/[^a-z0-9_]/g, '_') || 'imported_card';
            readFileAsDataUrl(f, (url) => saveCardFromForm(url, null));
        });
        $('#ttc-delete').addEventListener('click', () => {
            const list = (state.data && state.data.cards) || [];
            const sel = list[state.selectedCard];
            if (!sel) return;
            const c = cfg();
            const before = c.customCards.length;
            c.customCards = c.customCards.filter(x => x.id.toLowerCase() !== sel.id.toLowerCase());
            if (c.customCards.length === before) { toastFn('Pack-discovered cards come from the scanned pack', 'error'); return; }
            state.selectedCard = -1;
            save();
        });

        // Mode C: RPG Rules (tooltips.yml)
        $('#tt-new-rule').addEventListener('click', () => {
            state.selectedRule = -1;
            $('#ttr-name').value = `rule_${cfg().rules.length + 1}`;
            renderRulesList();
            draw();
        });
        $('#tt-rules-list').addEventListener('click', (e) => {
            const row = e.target.closest('[data-ttrule]');
            if (!row) return;
            state.selectedRule = Number(row.dataset.ttrule);
            loadRuleToForm(cfg().rules[state.selectedRule]);
            renderRulesList();
            draw();
        });
        $('#tt-rule-form').addEventListener('input', draw);
        $('#tt-rule-form').addEventListener('change', draw);
        $('#tt-sim-upg').addEventListener('input', (e) => {
            $('#tt-sim-upg-lbl').textContent = `+${e.target.value}`;
            draw();
        });
        $('#ttr-save').addEventListener('click', saveRuleFromForm);
        $('#ttr-delete').addEventListener('click', () => {
            const c = cfg();
            if (state.selectedRule < 0 || state.selectedRule >= c.rules.length) return;
            c.rules.splice(state.selectedRule, 1);
            state.selectedRule = -1;
            save();
        });
        $('#ttr-copy-yml').addEventListener('click', async () => {
            const txt = (state.data && state.data.tooltipsYml) || '';
            if (!txt) { toastFn('Save a rule first to generate tooltips.yml', 'error'); return; }
            try {
                await navigator.clipboard.writeText(txt);
                toastFn('Copied tooltips.yml to clipboard', 'ok');
            } catch {
                toastFn('Clipboard copy unavailable', 'error');
            }
        });

        // Legacy v2 events
        const form = $('#tt-form');
        form.addEventListener('input', onV2FormInput);
        form.addEventListener('change', onV2FormInput);
        $('#tt-enabled').addEventListener('change', onV2FormInput);
        $('#tt-sample-search').addEventListener('input', () => { state.selectedSample = 0; renderSamples(); draw(); });
        $('#tt-parts').addEventListener('click', (e) => {
            const on = e.target.closest('[data-tpart-on]');
            if (on) {
                const p = state.data.parts[Number(on.dataset.tpartOn)];
                if (!p) return;
                p.enabled = on.checked;
                upsertPartCfg(p).enabled = on.checked;
                scheduleSave();
                return;
            }
            const row = e.target.closest('[data-tpart]');
            if (!row) return;
            state.selectedPart = Number(row.dataset.tpart);
            renderParts();
            renderForm();
        });
        $('#tt-samples').addEventListener('click', (e) => {
            const row = e.target.closest('[data-tsample]');
            if (!row) return;
            state.selectedSample = Number(row.dataset.tsample);
            renderSamples();
            draw();
        });
        $('#tt-auto').addEventListener('click', async () => {
            if (!state.data || state.data.standalone) return;
            const fresh = Object.assign({}, cfg(), { parts: [], initialized: false, textX: null });
            await save(fresh);
            toastFn(`Detected ${(state.data.parts || []).filter(p => p.enabled).length} v2 tooltip part(s)`, 'ok');
        });
        $('#tt-load-configs').addEventListener('click', async () => {
            if (!invokeFn) return;
            const btn = $('#tt-load-configs');
            try {
                const picked = await invokeFn('j2b_pick_source', { kind: 'folder' });
                if (!picked) return;
                btn.disabled = true;
                const res = await invokeFn('j2b_scan_gui_configs', { paths: [picked] });
                await refresh();
                toastFn(`Scanned ${(res && res.yamlFilesScanned) || 0} YAML file(s)`, 'ok');
            } catch (err) {
                toastFn(`Config scan failed: ${err}`, 'error');
            } finally {
                btn.disabled = false;
            }
        });

        const tabBtn = document.querySelector('#j2b-tabs button[data-tab="tooltip"]');
        if (tabBtn) tabBtn.addEventListener('click', () => { refresh().then(() => { syncAnimLoop(); draw(); }); });
        $$('#j2b-tabs button[data-tab]').forEach(b => {
            if (b.dataset.tab !== 'tooltip') b.addEventListener('click', () => setTimeout(syncAnimLoop, 50));
        });
        switchMode('styles');
        refresh();
    }

    window.J2BTooltip = { init, refresh, reset, flushPending: () => (saveTimer ? save() : Promise.resolve()) };
})();
