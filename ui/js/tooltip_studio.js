/* ========================================
   KaizerHUD Studio — Tooltip Studio (TT Workspace)
   1-bit Pixel-Crisp Minecraft Bitmap Font Renderer + Composable Block Builder +
   Shared Custom Assets Library (ItemsAdder / CraftEngine / Nexo / Oraxen / Packs) + Pixel Studio.
   ======================================== */
(function () {
    'use strict';

    const $ = (s, r) => (r || document).querySelector(s);
    const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
    const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const deepClone = (v) => JSON.parse(JSON.stringify(v));

    // Templates, defaults and layout are in tooltip_model.js (shared with the MCP server)
    const Model = window.KzTooltipModel;
    const {
        PIXEL_FONT, PANEL_PRESETS, THEMES, TEMPLATES, BLOCK_CATALOG, FX_OPTIONS, ICON_PRESETS, QUICK_PRESET_GROUPS,
        QUICK_PAPI_PRESETS, MYTHICLIB_REAL_SKILLS, RPG_PLUGINS, getRpgPluginMeta, ensureMmoItem, guessPreviewSample,
        ensurePlaceholders, extractPlaceholderKeys, hasDynamicToken, resolvePreviewText, buildOverlayDefaults,
        docHasPlaceholders, syncMmoPlaceholdersAndBlocks, defaultBlock, makeTemplate, readTooltips, shadowOf,
        rgbaStr, parseRuns, glyphWidthPx, measureRuns, wrapLines, guessAbilityIcon, cardPicture, layoutCard, insertAbilityCard,
        THAI_FONTS, useThaiFont, isThai, lineStep, headerStep, cardStep, runParts,
    } = Model;

    const STORAGE_KEY = 'kaizer_tooltip_studio_v1';

    function renderPanelPresetCanvas(presetId, box, sz) {
        const S = sz || 32;
        const c = document.createElement('canvas');
        c.width = S; c.height = S;
        const g = c.getContext('2d');
        g.imageSmoothingEnabled = false;
        const bg = (box && box.bg) || '#14101c';
        const rim = (box && box.rim) || '#3e2f54';
        const ac = (box && box.accent) || '#ffaa22';
        const px = (x, y, w, h, col) => { g.fillStyle = col; g.fillRect(x, y, w, h); };

        if (presetId === 'ore_dark') {
            px(0, 0, S, S, '#0d0e10');
            px(1, 1, S - 2, S - 2, '#2d2f33');
            px(2, 2, S - 4, 1, '#585b62');
            px(2, 2, 1, S - 4, '#47494f');
            px(2, S - 3, S - 4, 1, '#1a1b1e');
            px(S - 3, 2, 1, S - 4, '#1a1b1e');
            px(3, 3, S - 6, S - 6, '#1c1d21');
            px(4, 1, S - 8, 1, ac);
        } else if (presetId === 'gold_ornate') {
            px(0, 0, S, S, '#120d18');
            px(1, 1, S - 2, S - 2, bg);
            px(1, 1, S - 2, 1, '#7a5824'); px(1, S - 2, S - 2, 1, '#523915');
            px(1, 1, 1, S - 2, '#7a5824'); px(S - 2, 1, 1, S - 2, '#523915');
            [[0, 0], [S - 5, 0], [0, S - 5], [S - 5, S - 5]].forEach(([cx, cy]) => {
                px(cx, cy, 5, 5, '#c48622');
                px(cx + 1, cy + 1, 3, 3, '#ffd257');
                px(cx + 2, cy + 2, 1, 1, '#fff6c2');
            });
            px(5, 0, S - 10, 2, ac);
        } else if (presetId === 'parchment') {
            px(0, 0, S, S, '#3b2412');
            px(1, 1, S - 2, S - 2, '#694323');
            px(2, 2, S - 4, S - 4, '#2b1b10');
            px(3, 3, S - 6, S - 6, '#23160d');
            px(2, 2, S - 4, 1, '#a87443');
            px(2, S - 3, S - 4, 1, '#4a2d15');
            [[2, 2], [S - 4, 2], [2, S - 4], [S - 4, S - 4]].forEach(([cx, cy]) => px(cx, cy, 2, 2, '#e6b16a'));
        } else if (presetId === 'cyber_neon') {
            px(2, 0, S - 4, S, '#08121c');
            px(0, 2, S, S - 4, '#08121c');
            px(1, 1, S - 2, S - 2, '#0c1824');
            px(2, 0, S - 4, 1, ac); px(2, S - 1, S - 4, 1, ac);
            px(0, 2, 1, S - 4, ac); px(S - 1, 2, 1, S - 4, ac);
            px(1, 1, 1, 1, ac); px(S - 2, 1, 1, 1, ac); px(1, S - 2, 1, 1, ac); px(S - 2, S - 2, 1, 1, ac);
            px(3, 2, S - 6, 1, rgbaStr(ac, 0.35));
            px(3, S - 3, S - 6, 1, rgbaStr(ac, 0.35));
        } else if (presetId === 'frost_crystal') {
            px(0, 0, S, S, '#0a1624');
            px(1, 1, S - 2, S - 2, '#2d5c80');
            px(2, 2, S - 4, S - 4, '#0f1f30');
            px(2, 1, S - 4, 1, '#8cf2ff');
            [[0, 0], [S - 4, 0], [0, S - 4], [S - 4, S - 4]].forEach(([cx, cy]) => {
                px(cx + 1, cy, 2, 4, '#55e8ff');
                px(cx, cy + 1, 4, 2, '#55e8ff');
                px(cx + 1, cy + 1, 2, 2, '#e0fcff');
            });
        } else if (presetId === 'crimson_rivet') {
            px(0, 0, S, S, '#12080b');
            px(1, 1, S - 2, S - 2, '#591c2b');
            px(2, 2, S - 4, S - 4, '#290e16');
            px(3, 3, S - 6, S - 6, '#1a0b10');
            px(3, 1, S - 6, 1, '#ff4d63');
            [[2, 2], [S - 4, 2], [2, S - 4], [S - 4, S - 4]].forEach(([cx, cy]) => {
                px(cx, cy, 2, 2, '#9e9ea8');
                px(cx, cy, 1, 1, '#ffffff');
            });
        } else if (presetId === 'emerald_vine') {
            px(0, 0, S, S, '#08140e');
            px(1, 1, S - 2, S - 2, '#22593e');
            px(2, 2, S - 4, S - 4, '#0e1f17');
            px(1, 0, S - 2, 2, '#34a867');
            [[1, 1], [S - 4, 1], [1, S - 4], [S - 4, S - 4]].forEach(([cx, cy]) => {
                px(cx, cy, 3, 3, '#4ef095');
                px(cx + 1, cy + 1, 1, 1, '#d8ffea');
            });
        } else if (presetId === 'obsidian_rune') {
            px(0, 0, S, S, '#0b0714');
            px(1, 1, S - 2, S - 2, '#4a2678');
            px(2, 2, S - 4, S - 4, '#211336');
            px(3, 3, S - 6, S - 6, '#140c21');
            px(2, 1, S - 4, 1, '#b66dff');
            for (let i = 5; i < S - 5; i += 4) {
                px(i, 1, 2, 1, '#f0d4ff');
                px(i, S - 2, 2, 1, '#8446c7');
            }
        } else if (presetId === 'tavern_wood') {
            px(0, 0, S, S, '#24140a');
            px(1, 1, S - 2, S - 2, '#694022');
            px(2, 2, S - 4, S - 4, '#472a14');
            px(3, 3, S - 6, S - 6, '#1f130a');
            px(2, 1, S - 4, 1, '#945d34');
            [[1, 1], [S - 3, 1], [1, S - 3], [S - 3, S - 3]].forEach(([cx, cy]) => px(cx, cy, 2, 2, '#c9934c'));
        } else {
            px(0, 0, S, S, bg);
            px(0, 0, S, 1, rim); px(0, S - 1, S, 1, rim);
            px(0, 0, 1, S, rim); px(S - 1, 0, 1, S, rim);
            px(0, 0, S, 2, ac);
        }
        return c;
    }

    function drawNineSliceRect(ctx, src, sx, sy, sw, sh, dx, dy, dw, dh, srcBorder, dstBorder) {
        if (!sw || !sh || dw <= 0 || dh <= 0) return;
        const sb = Math.max(1, Math.min(srcBorder | 0, Math.floor(Math.min(sw, sh) / 2) - 1));
        const db = Math.max(1, Math.min((dstBorder != null ? dstBorder : sb) | 0, Math.floor(Math.min(dw, dh) / 2) - 1));
        const smw = sw - sb * 2, smh = sh - sb * 2;
        const dmw = dw - db * 2, dmh = dh - db * 2;
        ctx.imageSmoothingEnabled = false;
        ctx.drawImage(src, sx, sy, sb, sb, dx, dy, db, db);
        ctx.drawImage(src, sx + sw - sb, sy, sb, sb, dx + dw - db, dy, db, db);
        ctx.drawImage(src, sx, sy + sh - sb, sb, sb, dx, dy + dh - db, db, db);
        ctx.drawImage(src, sx + sw - sb, sy + sh - sb, sb, sb, dx + dw - db, dy + dh - db, db, db);
        if (dmw > 0 && smw > 0) {
            ctx.drawImage(src, sx + sb, sy, smw, sb, dx + db, dy, dmw, db);
            ctx.drawImage(src, sx + sb, sy + sh - sb, smw, sb, dx + db, dy + dh - db, dmw, db);
        }
        if (dmh > 0 && smh > 0) {
            ctx.drawImage(src, sx, sy + sb, sb, smh, dx, dy + db, db, dmh);
            ctx.drawImage(src, sx + sw - sb, sy + sb, sb, smh, dx + dw - db, dy + db, db, dmh);
        }
        if (dmw > 0 && dmh > 0 && smw > 0 && smh > 0) {
            ctx.drawImage(src, sx + sb, sy + sb, smw, smh, dx + db, dy + db, dmw, dmh);
        }
    }

    function drawNineSlice(ctx, src, dx, dy, dw, dh, border) {
        const sw = src.width || src.naturalWidth, sh = src.height || src.naturalHeight;
        drawNineSliceRect(ctx, src, 0, 0, sw, sh, dx, dy, dw, dh, border, border);
    }

    function drawNineSliceSpriteLayer(ctx, img, meta, dx, dy, dw, dh, fallbackBorder, animTick, forExportBake, overrideFrameIdx) {
        const iw = img.naturalWidth || img.width || 0;
        const ih = img.naturalHeight || img.height || 0;
        if (!iw || !ih) return;
        const fw = Math.min(iw, (meta && Number(meta.frameW)) || iw);
        const fh = Math.min(ih, (meta && Number(meta.frameH)) || (ih > iw && ih % iw === 0 ? iw : ih));
        const frames = Math.max(1, Math.floor(ih / Math.max(1, fh)));
        const ft = Math.max(1, (meta && Number(meta.frameTime)) || 3);
        const fIdx = frames <= 1
            ? 0
            : (overrideFrameIdx != null
                ? (overrideFrameIdx % frames)
                : (forExportBake ? 0 : (meta && Number(meta.fps) > 0
                    ? (Math.floor((Date.now() * Number(meta.fps)) / 1000) % frames)
                    : (Math.floor((animTick || 0) / Math.max(1, Math.round(ft / 2))) % frames))));
        const sb = Math.max(1, Math.min(48, ((meta && meta.fromPixelStudio) ? fallbackBorder : ((meta && Number(meta.border)) || fallbackBorder)) || 6));
        // Scale destination border cleanly for miniature thumbnails while keeping 1:1 logical pixels on full cards
        const maxDb = Math.max(2, Math.floor(Math.min(dw, dh) / 2) - 1);
        const db = (dw < 90 || dh < 60) ? Math.min(maxDb, Math.max(2, Math.round(sb * (Math.min(dw, dh) / Math.max(1, Math.min(fw, fh)))))) : Math.min(maxDb, sb);
        drawNineSliceRect(ctx, img, 0, fIdx * fh, fw, fh, dx, dy, dw, dh, sb, db);
    }

    /** The pixels of a finished card that move in game (alpha 240 to 254, see fxModeToTagAlpha), one picture per animation */
    const animatedCache = new WeakMap();
    function animatedParts(img) {
        if (animatedCache.has(img)) return animatedCache.get(img);
        const w = img.naturalWidth, h = img.naturalHeight, names = ['shimmer', 'pulse', 'sparkle', 'hue', 'flicker'], found = {};
        const c = document.createElement('canvas');
        c.width = w; c.height = h;
        const g = c.getContext('2d', { willReadFrequently: true });
        g.drawImage(img, 0, 0);
        const src = g.getImageData(0, 0, w, h);
        for (let i = 3; i < src.data.length; i += 4) {
            const a = src.data[i];
            if (a < 240 || a > 254) continue;
            const x = (i >> 2) % w, y = Math.floor((i >> 2) / w);
            const f = found[names[Math.floor((254 - a) / 3)]] ||= { x0: x, x1: x, y0: y, y1: y, at: [] };
            f.x0 = Math.min(f.x0, x); f.x1 = Math.max(f.x1, x); f.y1 = y;
            f.at.push(i - 3);
        }
        const parts = Object.entries(found).map(([fx, f]) => {
            const only = new ImageData(w, h);
            for (const i of f.at) { for (let k = 0; k < 3; k++) only.data[i + k] = src.data[i + k]; only.data[i + 3] = 255; }
            const p = document.createElement('canvas');
            p.width = f.x1 - f.x0 + 1; p.height = f.y1 - f.y0 + 1;
            p.getContext('2d').putImageData(only, -f.x0, -f.y0);
            return { fx, x: f.x0, y: f.y0, canvas: p };
        });
        animatedCache.set(img, parts);
        return parts;
    }

    function drawCardBackdrop(ctx, box, W, H, forExportBake, overrideFrameIdx) {
        const sliceB = Math.max(2, Math.min(48, Number(box.sliceBorder) || 6));
        const customBg = (typeof box.bgDataUrl === 'string' && box.bgDataUrl.startsWith('data:')) ? getLoadedImage(box.bgDataUrl) : null;
        if (customBg && cardPicture(box)) {
            ctx.imageSmoothingEnabled = false;
            if (W < 64) {       // the small preview in the Style tab
                const k = Math.min(W / customBg.naturalWidth, H / customBg.naturalHeight), w = customBg.naturalWidth * k, h = customBg.naturalHeight * k;
                ctx.drawImage(customBg, (W - w) / 2, (H - h) / 2, w, h);
            } else {
                ctx.drawImage(customBg, 0, 0, W, H);
                if (!forExportBake) for (const p of animatedParts(customBg)) {
                    const kx = W / customBg.naturalWidth, ky = H / customBg.naturalHeight;
                    ctx.drawImage(applyFxToIconCanvas(p.canvas, p.fx, state.animFrame), p.x * kx, p.y * ky, p.canvas.width * kx, p.canvas.height * ky);
                }
            }
            return;
        }
        if (customBg) {
            drawNineSliceSpriteLayer(ctx, customBg, box.bgMeta, 0, 0, W, H, sliceB, state.animTick, forExportBake, overrideFrameIdx);
            return;
        }
        if (box.panelPreset && box.panelPreset !== 'none') {
            const pCanvas = renderPanelPresetCanvas(box.panelPreset, box, 32);
            const pDef = PANEL_PRESETS.find(p => p.id === box.panelPreset);
            drawNineSlice(ctx, pCanvas, 0, 0, W, H, Number(box.sliceBorder) || (pDef ? pDef.border : 6));
            return;
        }
        ctx.fillStyle = box.bg;
        ctx.fillRect(0, 0, W, H);
        if (box.frame === 'band') {
            ctx.fillStyle = box.rim;
            ctx.fillRect(0, 0, W, 1); ctx.fillRect(0, H - 1, W, 1);
            ctx.fillRect(0, 0, 1, H); ctx.fillRect(W - 1, 0, 1, H);
            ctx.fillStyle = box.accent;
            ctx.fillRect(0, 0, W, 2);
        } else if (box.frame === 'rim') {
            ctx.fillStyle = box.accent;
            ctx.fillRect(0, 0, W, 1); ctx.fillRect(0, H - 1, W, 1);
            ctx.fillRect(0, 0, 1, H); ctx.fillRect(W - 1, 0, 1, H);
            ctx.fillStyle = rgbaStr(box.rim, 0.7);
            ctx.fillRect(1, 1, W - 2, 1); ctx.fillRect(1, H - 2, W - 2, 1);
            ctx.fillRect(1, 1, 1, H - 2); ctx.fillRect(W - 2, 1, 1, H - 2);
        } else if (box.frame === 'minecraft') {
            const gr = ctx.createLinearGradient(0, 0, 0, H);
            gr.addColorStop(0, '#5000ff'); gr.addColorStop(1, '#28007f');
            ctx.fillStyle = gr;
            ctx.fillRect(1, 1, W - 2, 1); ctx.fillRect(1, H - 2, W - 2, 1);
            ctx.fillRect(1, 1, 1, H - 2); ctx.fillRect(W - 2, 1, 1, H - 2);
        }
    }

    function drawCardFrameOverlay(ctx, box, W, H, forExportBake, overrideFrameIdx) {
        const customFrame = (typeof box.frameDataUrl === 'string' && box.frameDataUrl.startsWith('data:')) ? getLoadedImage(box.frameDataUrl) : null;
        if (!customFrame) return;
        const sliceB = Math.max(2, Math.min(48, Number(box.sliceBorder) || 10));
        drawNineSliceSpriteLayer(ctx, customFrame, box.frameMeta, 0, 0, W, H, sliceB, state.animTick, forExportBake, overrideFrameIdx);
    }

    /** Draw custom inner frame/panel for Ability Card, Banner, or Custom Box (supports PANEL_PRESETS, Imported .zip styles, Pixel Studio & PNG). */
    function drawInnerBlockFrame(ctx, b, box, x, y, bw, h, fallbackDraw, forExportBake, overrideFrameIdx) {
        const sliceB = Math.max(2, Math.min(24, Number(b.frameSlice || b.sliceBorder) || 5));
        const customBgUrl = (typeof b.frameDataUrl === 'string' && b.frameDataUrl.startsWith('data:'))
            ? b.frameDataUrl
            : (b.type === 'box' && typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:') ? b.iconDataUrl : '');
        const customBg = customBgUrl ? getLoadedImage(customBgUrl) : null;
        const customOv = (typeof b.frameOverlayDataUrl === 'string' && b.frameOverlayDataUrl.startsWith('data:')) ? getLoadedImage(b.frameOverlayDataUrl) : null;
        if (customBg || customOv) {
            if (customBg) {
                drawNineSliceSpriteLayer(ctx, customBg, b.frameBgMeta, x, y, bw, h, sliceB, state.animTick, forExportBake, overrideFrameIdx);
            } else {
                fallbackDraw();
            }
            if (customOv) {
                drawNineSliceSpriteLayer(ctx, customOv, b.frameOverlayMeta, x, y, bw, h, sliceB, state.animTick, forExportBake, overrideFrameIdx);
            }
            return;
        }
        if (b.panelPreset && b.panelPreset !== 'none') {
            const tintBox = {
                bg: b.bgColor || box.card,
                rim: b.borderColor || b.edgeColor || box.rim,
                accent: b.edgeColor || b.borderColor || box.accent,
            };
            const pCanvas = renderPanelPresetCanvas(b.panelPreset, tintBox, 32);
            const pDef = PANEL_PRESETS.find(p => p.id === b.panelPreset);
            drawNineSlice(ctx, pCanvas, x, y, bw, h, Number(b.frameSlice || b.sliceBorder) || (pDef ? pDef.border : 5));
            return;
        }
        fallbackDraw();
    }

    const tauriInvoke = (window.__TAURI__ && window.__TAURI__.core && window.__TAURI__.core.invoke)
        ? (cmd, args) => window.__TAURI__.core.invoke(cmd, args) : null;
    const appWindow = (window.__TAURI__ && window.__TAURI__.window && window.__TAURI__.window.getCurrentWindow)
        ? window.__TAURI__.window.getCurrentWindow() : null;

    const state = {
        docs: [],
        activeDoc: 0,
        selectedBlock: 0,
        hoverBlock: -1,
        view: 'single',
        zoom: 3,
        animFrame: 0,
        animTick: 0,
        blockRects: [],
        importedStyles: [],
        undoStack: [],
        redoStack: [],
        imgCache: new Map(),
        pendingIconTarget: null,
        assetPickMode: 'icon', // 'icon' | 'bind'
        assetTab: 'all',
        dragIdx: -1,
        stageMetrics: null,
        canvasDrag: null,
        lastLayouts: [],
    };

    function doc() { return state.docs[state.activeDoc]; }

    function loadDocs() {
        try {
            const raw = localStorage.getItem(STORAGE_KEY);
            if (raw) {
                const parsed = JSON.parse(raw);
                if (Array.isArray(parsed) && parsed.length) {
                    state.docs = parsed.map((d) => {
                        d.mode = 'card';
                        ensurePlaceholders(d);
                        return d;
                    });
                    let tabs = {};
                    try { tabs = JSON.parse(localStorage.getItem(TABS_KEY) || '{}') || {}; } catch {}
                    for (const d of state.docs) {
                        const t = d._uid && tabs[d._uid];
                        // tooltips kept by a version without project files were never saved to one
                        Object.assign(proj(d), t ? { pid: t.pid || null, dirty: !!t.dirty } : { pid: null, dirty: true });
                    }
                    return;
                }
            }
        } catch {}
        state.docs = [makeTemplate('mythic_sword'), makeTemplate('daily_quest')];
    }

    /* ---------- Projects: one tooltip per tab, saved as one file each (same model as GUI / Dialogue Studio) ----------
       The link to the project file is kept beside the tooltip, not inside it, so Undo never loses or changes it.
       _uid names the tooltip of a tab: undo snapshots keep it, a template or a copy gets a new one. */
    const TABS_KEY = 'kaizer_tt_tabs_v1';
    const projInfo = new Map(); // _uid -> { pid, dirty, rev }
    let uidCounter = 0;
    function proj(d) {
        if (!d._uid) d._uid = `t${Date.now().toString(36)}_${++uidCounter}`;
        let p = projInfo.get(d._uid);
        if (!p) { p = { pid: null, dirty: false, rev: 0 }; projInfo.set(d._uid, p); }
        return p;
    }

    /** Keeps the open tabs on this computer for the next start (not a Save). False when they do not fit. */
    function persistTabs() {
        try {
            const tabs = {};
            state.docs.forEach((d) => { const p = proj(d); tabs[d._uid] = { pid: p.pid, dirty: p.dirty }; });
            localStorage.setItem(TABS_KEY, JSON.stringify(tabs));
            localStorage.setItem(STORAGE_KEY, JSON.stringify(state.docs));
            return true;
        } catch { return false; }
    }

    /** Called after every edit of the active tooltip */
    function persistLocal() {
        const p = proj(doc());
        p.rev++;
        const was = p.dirty;
        p.dirty = true;
        persistTabs();
        if (!was) renderDocTabs();
        refreshSaveState();
    }

    function refreshSaveState() {
        const p = proj(doc());
        document.body.classList.toggle('is-dirty', p.dirty);
        document.title = `${doc().id || 'tooltip'}${p.dirty ? ' •' : ''} — Tooltip Studio`;
        if ($('#tts-save-state')) $('#tts-save-state').textContent = p.dirty ? 'Unsaved changes' : (p.pid ? 'Saved' : 'Not saved yet');
    }

    /* ---------- Project files (Rust tt_* commands; browser fallback for development) ---------- */
    const DEV_KEY = 'kz_tt_projects_dev';
    const devStore = {
        all() { try { return JSON.parse(localStorage.getItem(DEV_KEY) || '{}'); } catch { return {}; } },
        put(all) { localStorage.setItem(DEV_KEY, JSON.stringify(all)); },
    };
    function ttInvoke(cmd, args) {
        return tauriInvoke(cmd, args || {}).catch((err) => { throw new Error(typeof err === 'string' ? err : (err && err.message) || 'Unknown error'); });
    }
    const Backend = {
        async list() {
            if (tauriInvoke) return ttInvoke('tt_list_projects');
            return Object.values(devStore.all()).map(({ data, ...p }) => p).sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)));
        },
        async get(id) {
            if (tauriInvoke) return ttInvoke('tt_get_project', { id });
            const p = devStore.all()[id];
            if (!p) throw new Error('Project not found');
            return p;
        },
        async create(name, data) {
            if (tauriInvoke) return ttInvoke('tt_create_project', { name, data });
            const all = devStore.all(), id = `dev${Date.now().toString(36)}`, now = new Date().toISOString();
            all[id] = { _id: id, name, data, createdAt: now, updatedAt: now };
            devStore.put(all);
            return { projectId: id };
        },
        async update(id, name, data) {
            if (tauriInvoke) return ttInvoke('tt_update_project', { id, name, data });
            const all = devStore.all();
            if (!all[id]) throw new Error('Project not found');
            all[id] = { ...all[id], name, data, updatedAt: new Date().toISOString() };
            devStore.put(all);
            return {};
        },
        async remove(id) {
            if (tauriInvoke) return ttInvoke('tt_delete_project', { id });
            const all = devStore.all();
            delete all[id];
            devStore.put(all);
            return {};
        },
        async openFolder() {
            if (!tauriInvoke) throw new Error('Desktop backend is not available');
            return ttInvoke('tt_open_projects_folder');
        },
    };

    const errText = (e) => (e && e.message) || String(e);
    const projectName = (d) => String(d.id || '').trim() || 'tooltip';
    /** The tooltip as project data (no tab bookkeeping) */
    function projectData(d) {
        const { _uid, ...data } = d;
        return { kind: 'kaizer-tooltip', ...deepClone(data) };
    }

    let saving = false;
    /** File > Save (Ctrl+S). The project is named after the tooltip id; the first save asks for it (quiet: never asks, throws). */
    async function saveProject(asNew, quiet) {
        if (saving) { if (quiet) throw new Error('A save is already running'); return false; }
        saving = true;
        try {
            const d = doc(), p = proj(d);
            if (!quiet && (asNew || !p.pid)) {
                const n = await window.kzPrompt(asNew ? 'Save as - new tooltip ID' : 'Save tooltip - the tooltip ID (also the project name)', asNew ? `${projectName(d)}_copy` : projectName(d));
                const id = String(n == null ? '' : n).trim().replace(/\s+/g, '_');
                if (!id) return false;
                if (id !== d.id) { d.id = id; p.dirty = true; p.rev++; }
            }
            const name = projectName(d), data = projectData(d), rev = p.rev;
            let pid = asNew ? null : p.pid;
            if (pid) {
                try { await Backend.update(pid, name, data); } catch (err) {
                    if (errText(err) !== 'Project not found') throw err;
                    pid = null;   // its file was deleted: save a new one
                }
            }
            if (!pid) pid = (await Backend.create(name, data)).projectId;
            p.pid = pid;
            if (p.rev === rev) p.dirty = false;   // an edit made while saving stays unsaved
            persistTabs();
            renderDocTabs(); syncDocMetaAndBox(); refreshSaveState();
            toast(`Saved "${name}"`, 'ok');
            return true;
        } catch (err) {
            refreshSaveState();
            if (quiet) throw err;
            toast(`Save failed: ${errText(err)}`, 'err');
            return false;
        } finally { saving = false; }
    }

    function showDoc(i) {
        state.activeDoc = Math.max(0, Math.min(i, state.docs.length - 1));
        state.selectedBlock = doc().blocks.length ? 0 : -1;
        state.undoStack.length = 0; state.redoStack.length = 0;
        clearTimeout(undoBurstTimer); undoBurstTimer = null;
        persistTabs(); renderAll();
    }
    /** Opens a tooltip in a new tab (an untouched blank tab is reused) */
    function addDoc(d, pid, dirty) {
        Object.assign(proj(d), { pid: pid || null, dirty: !!dirty });
        const cur = doc();
        if (cur && !cur.blocks.length && !proj(cur).pid && !proj(cur).dirty) state.docs[state.activeDoc] = d;
        else { state.docs.push(d); state.activeDoc = state.docs.length - 1; }
        showDoc(state.activeDoc);
    }
    async function closeDoc(i) {
        const d = state.docs[i];
        if (!d) return;
        if (proj(d).dirty && !(await window.kzConfirm(`"${projectName(d)}" has unsaved changes.\n\nClose this tab anyway?`))) return;
        i = state.docs.indexOf(d);
        if (i < 0) return;
        const active = doc();
        state.docs.splice(i, 1);
        if (!state.docs.length) state.docs.push(makeTemplate('blank'));
        if (active !== d) { state.activeDoc = state.docs.indexOf(active); persistTabs(); renderDocTabs(); }
        else showDoc(Math.min(i, state.docs.length - 1));
    }

    async function openProjectById(pid) {
        const open = state.docs.findIndex(d => proj(d).pid === pid);
        if (open >= 0) { showDoc(open); return; }
        try {
            const p = await Backend.get(pid);
            if (!(await window.kzConfirmOpen(p))) return;
            const list = readTooltips(p, p && p.name);
            // a file with several tooltips opens as copies: each tab saves to its own project
            list.forEach(d => addDoc(d, list.length === 1 ? pid : null, list.length > 1));
            toast(list.length === 1 ? `Opened "${projectName(doc())}"` : `Opened ${list.length} tooltips`, 'ok');
        } catch (err) { toast(`Could not open: ${errText(err)}`, 'err'); }
    }

    async function openProjectDialog() {
        let list;
        try { list = await Backend.list(); } catch (err) { toast(`Could not list projects: ${errText(err)}`, 'err'); return; }
        const cur = proj(doc()).pid;
        $('#tts-open-list').innerHTML = list.length
            ? `<ul class="tts-open-list">${list.map(p => `<li data-id="${esc(p._id)}"${p._id === cur ? ' class="current"' : ''}><span><b>${esc(p.name || 'tooltip')}${p._id === cur ? ' (current)' : ''}</b><em>${esc(p.updatedAt ? new Date(p.updatedAt).toLocaleString() : '')}</em></span><button class="icon-btn small danger" data-del="${esc(p._id)}" title="Delete"><svg><use href="#t-trash"/></svg></button></li>`).join('')}</ul>`
            : '<p class="tts-open-empty">No tooltip projects yet. Use File &rarr; Save or Import .json below.</p>';
        $('#tts-open-modal').hidden = false;
    }

    async function deleteProject(pid) {
        if (!(await window.kzConfirm('Delete this tooltip project? This cannot be undone.'))) return;
        try {
            await Backend.remove(pid);
            // an open tab of it stays open, as unsaved work
            state.docs.forEach((d) => { const p = proj(d); if (p.pid === pid) { p.pid = null; p.dirty = true; } });
            persistTabs(); renderDocTabs(); refreshSaveState();
            await openProjectDialog();
        } catch (err) { toast(`Delete failed: ${errText(err)}`, 'err'); }
    }

    function importJsonProject() {
        const inp = document.createElement('input');
        inp.type = 'file';
        inp.accept = '.json,application/json';
        inp.onchange = async () => {
            const f = inp.files && inp.files[0];
            if (!f) return;
            try {
                const list = readTooltips(window.kzCheckImport(JSON.parse(await f.text())), f.name.replace(/\.json$/i, ''));
                list.forEach(d => addDoc(d, null, true));
                toast(`Imported ${list.length === 1 ? `"${projectName(doc())}"` : `${list.length} tooltips`} - press Ctrl+S to save`, 'ok');
            } catch (err) { toast(`Could not import JSON: ${errText(err)}`, 'err'); }
        };
        inp.click();
    }

    /** File > Download JSON Project: the active tooltip as one .json file to share */
    function downloadJsonProject() {
        try {
            // letters, digits, _ and - only: the projects folder lists no other file names
            const safe = projectName(doc()).replace(/[^a-zA-Z0-9_-]+/g, '_');
            const url = URL.createObjectURL(new Blob([JSON.stringify(projectData(doc()), null, 2)], { type: 'application/json' }));
            const a = document.createElement('a');
            a.href = url;
            a.download = `${safe}.json`;
            a.click();
            setTimeout(() => URL.revokeObjectURL(url), 1000);
            toast(`Downloaded ${safe}.json`, 'ok');
        } catch (err) { toast(`Download failed: ${errText(err)}`, 'err'); }
    }

    const openProjectsFolder = () => Backend.openFolder().catch(err => toast(`Could not open folder: ${errText(err)}`, 'err'));

    /** Leaving the page: unsaved tabs come back by themselves next time, so it only asks when they could not be kept */
    async function confirmLeave() {
        if (persistTabs() || !state.docs.some(d => proj(d).dirty)) return true;
        return window.kzConfirm('Unsaved tooltips are too large to be kept for next time and will be lost.\n\nLeave anyway? (Save them with Ctrl+S first to keep them.)');
    }
    async function toWorkspace(href) { if (await confirmLeave()) window.location.href = href; }

    let undoBurstTimer = null;
    function pushUndo() {
        if (undoBurstTimer) { clearTimeout(undoBurstTimer); undoBurstTimer = null; }
        state.undoStack.push(JSON.stringify(doc()));
        if (state.undoStack.length > 50) state.undoStack.shift();
        state.redoStack.length = 0;
    }
    function pushUndoDebounced() {
        if (!undoBurstTimer) {
            state.undoStack.push(JSON.stringify(doc()));
            if (state.undoStack.length > 50) state.undoStack.shift();
            state.redoStack.length = 0;
        }
        clearTimeout(undoBurstTimer);
        undoBurstTimer = setTimeout(() => { undoBurstTimer = null; }, 550);
    }

    let closingWindow = false;
    async function closeWindow() {
        if (!appWindow || closingWindow || !(await confirmLeave())) return;
        closingWindow = true;
        appWindow.close().catch(() => {});
        setTimeout(() => {
            if (appWindow && typeof appWindow.destroy === 'function') {
                appWindow.destroy().catch(() => {});
            }
        }, 350);
    }

    function anyOverlayOpen() {
        if (document.documentElement.classList.contains('kps-open')) return true;
        if (document.querySelector('.kz-modal')) return true;
        return !$('#tts-add-modal').hidden || !$('#tts-tpl-modal').hidden
            || !$('#tts-assets-modal').hidden || !$('#tts-export-modal').hidden || !$('#tts-open-modal').hidden || !$('#tts-cards-modal').hidden;
    }

    function undo() {
        if (!state.undoStack.length) return;
        state.redoStack.push(JSON.stringify(doc()));
        state.docs[state.activeDoc] = JSON.parse(state.undoStack.pop());
        if (state.selectedBlock >= doc().blocks.length) state.selectedBlock = Math.max(0, doc().blocks.length - 1);
        persistLocal(); renderAll();
    }

    function redo() {
        if (!state.redoStack.length) return;
        state.undoStack.push(JSON.stringify(doc()));
        state.docs[state.activeDoc] = JSON.parse(state.redoStack.pop());
        if (state.selectedBlock >= doc().blocks.length) state.selectedBlock = Math.max(0, doc().blocks.length - 1);
        persistLocal(); renderAll();
    }

    function toast(msg, kind) {
        const wrap = $('#tts-toast-wrap');
        if (!wrap) return;
        const el = document.createElement('div');
        el.className = `tts-toast ${kind || ''}`;
        el.textContent = msg;
        wrap.appendChild(el);
        setTimeout(() => el.remove(), 3200);
    }

    /* ---------- Color & 1-Bit Pixel Bitmap Font Engine ---------- */

    const fbCanvas = document.createElement('canvas');
    const fbCtx = fbCanvas.getContext('2d', { willReadFrequently: true });
    let thaiCss = THAI_FONTS.noto.css;
    Model.setFallbackWidth((ch, s) => {
        fbCtx.font = `${8 * s}px sans-serif`;
        return Math.ceil(fbCtx.measureText(ch).width);
    });

    function drawGlyphBitmap(ctx, g, ox, oy, scale, color, bold) {
        ctx.fillStyle = color;
        for (let ry = 0; ry < g.length; ry++) {
            const row = g[ry];
            for (let rx = 0; rx < row.length; rx++) {
                if (row[rx] === '#') {
                    ctx.fillRect(ox + rx * scale, oy + ry * scale, scale, scale);
                    if (bold) ctx.fillRect(ox + (rx + 1) * scale, oy + ry * scale, scale, scale);
                }
            }
        }
    }

    function drawFallbackCrisp(ctx, ch, ox, oy, scale, color, shadow) {
        const w = Math.max(8, glyphWidthPx(ch, false, 1) + 4);
        const h = 11;
        fbCanvas.width = w; fbCanvas.height = h;
        fbCtx.clearRect(0, 0, w, h);
        fbCtx.font = '8px sans-serif';
        fbCtx.textBaseline = 'alphabetic';
        fbCtx.fillStyle = '#ffffff';
        fbCtx.fillText(ch, 0, 8);
        const data = fbCtx.getImageData(0, 0, w, h).data;
        if (shadow) {
            ctx.fillStyle = shadowOf(color);
            for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
                if (data[(y * w + x) * 4 + 3] >= 115) ctx.fillRect(ox + (x + 1) * scale, oy + (y + 1) * scale, scale, scale);
            }
        }
        ctx.fillStyle = color;
        for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
            if (data[(y * w + x) * 4 + 3] >= 115) ctx.fillRect(ox + x * scale, oy + y * scale, scale, scale);
        }
    }

    /** Thai text, in one piece so that its vowels and tone marks sit where they belong */
    function drawThaiText(ctx, text, ox, oy, scale, color, bold, shadow) {
        ctx.save();
        ctx.font = `${9 * scale}px ${thaiCss}, sans-serif`;
        ctx.textBaseline = 'alphabetic';
        const baseY = oy + 7 * scale;
        const put = (dx, dy, col) => {
            ctx.fillStyle = col;
            ctx.fillText(text, ox + dx, baseY + dy);
            if (bold) ctx.fillText(text, ox + dx + scale / 2, baseY + dy);
        };
        if (shadow) put(scale, scale, shadowOf(color));
        put(0, 0, color);
        ctx.restore();
    }

    /**
     * Draws Minecraft bitmap text at exact top-left (ox, oy), 1-bit sharp. At scale 1 the capitals are 7px high (the
     * shadow is at +1,+1), at scale 2 14px. Thai stands on the same line (drawThaiText).
     */
    function drawRuns(ctx, ox, oy, runs, scale, shadow) {
        const s = scale || 1;
        let x = 0;
        for (const p of runParts(runs, s)) {
            if (p.glyph) {
                if (shadow) drawGlyphBitmap(ctx, p.glyph, ox + x + s, oy + s, s, shadowOf(p.color), p.bold);
                drawGlyphBitmap(ctx, p.glyph, ox + x, oy, s, p.color, p.bold);
            } else if (p.thai) drawThaiText(ctx, p.text, ox + x, oy, s, p.color, p.bold, shadow);
            else drawFallbackCrisp(ctx, p.text, ox + x, oy, s, p.color, shadow);
            x += p.w;
        }
        return x > 0 ? x - s : 0;
    }

    /* ---------- Hand-Crafted 16x16 Shaded RPG Pixel Sprites + Custom Assets Icons ---------- */
    const SPRITE_ART = {
        sword: {
            pal: { o: '#151020', s: '#7f8ca8', b: '#b8c8e8', h: '#eef6ff', g: '#d98a18', y: '#ffd859', r: '#ff3b5c', w: '#6b4226', l: '#9c6239' },
            rows: [
                '............ooo.',
                '...........ooho.',
                '..........oohbo.',
                '.........oohbso.',
                '........oohbso..',
                '.......oohbso...',
                '......oohbso....',
                '..oo.oohbso.....',
                '.ogyoohbso......',
                '..ogyrgso.......',
                '...oogygo.......',
                '..owloogyo......',
                '.owlo..oo.......',
                'ogyo............',
                'ogo.............',
                '.o..............',
            ],
        },
        orb: {
            pal: { o: '#170c2b', d: '#5624a8', m: '#8f4dff', b: '#c88cff', h: '#f4e6ff', w: '#ffffff', c: '#55e8ff' },
            rows: [
                '......oooo......',
                '....oodmmboo....',
                '...odmmbbbhhc...',
                '..odmbbhwwhbhc..',
                '..dmbhwwwwhbbc..',
                '.odmbhwwhhbbmbo.',
                '.odmbbhhhbbmmbo.',
                '.odmmbbbbmmmmdo.',
                '.odmmmbbmmmmddo.',
                '.oodmmmmmmmddoo.',
                '..odmmmmmmdddo..',
                '..ooddmmmdddoo..',
                '...oodddddddo...',
                '....ooodddoo....',
                '......oooo......',
                '................',
            ],
        },
        flame: {
            pal: { o: '#26090b', r: '#b81d24', m: '#f2522e', a: '#ff9924', y: '#ffe055', w: '#fffbe0' },
            rows: [
                '.......oo.......',
                '......ormo......',
                '.....ormao......',
                '....ormayo..o...',
                '...ormaayoo.ro..',
                '..ormayyyorrmo..',
                '..rmaywwyrmmao..',
                '.ormaywwymmayo..',
                '.rmaywwwwyaymo..',
                '.rmaywwwwyyamo..',
                '.rmayywwyyyamo..',
                '.ormayyyyyammo..',
                '..ormaaaaammo...',
                '...orrmmmmro....',
                '....oorrrro.....',
                '......oooo......',
            ],
        },
        bolt: {
            pal: { o: '#1c1408', a: '#c97a0e', m: '#ffbe24', y: '#fff066', w: '#ffffff', c: '#7cf2ff' },
            rows: [
                '........oooo....',
                '.......ooywo....',
                '......ooywyo....',
                '.....ooywyoo....',
                '....ooywyo......',
                '...ooywyyoooo...',
                '..ooywwwwwwyo...',
                '..oommyywwyo....',
                '.....ooywyo.....',
                '....ooywyo......',
                '...ooywyo.......',
                '..ooymyo........',
                '..oamyo.........',
                '.oamo...........',
                '.ooo............',
                '................',
            ],
        },
        frost: {
            pal: { o: '#0a1f33', d: '#1f6fa8', m: '#4ecbff', h: '#b8f4ff', w: '#ffffff' },
            rows: [
                '.......oo.......',
                '......omho......',
                '..oo..ohwo..oo..',
                '.omho.ohwo.ohmo.',
                '..ohmoohwoomho..',
                '...ohmmwwmmho...',
                '.oo.omhwwhmo.oo.',
                'omhhmmwwwwmmhhmo',
                'omhhmmwwwwmmhhmo',
                '.oo.omhwwhmo.oo.',
                '...ohmmwwmmho...',
                '..ohmoohwoomho..',
                '.omho.ohwo.ohmo.',
                '..oo..ohwo..oo..',
                '......odmo......',
                '.......oo.......',
            ],
        },
        shield: {
            pal: { o: '#141722', d: '#3b4a66', m: '#637aa3', h: '#9cb8e3', g: '#d98a18', y: '#ffd859', w: '#fff6c2' },
            rows: [
                '......oooo......',
                '...ooogyygooo...',
                '..ogymhwwhmgyo..',
                '.ogymhhwwhhmgyo.',
                '.ogmmhhyyhhmmgo.',
                '.ogmmdmyymddmgo.',
                '.ogmmyyyyyymmgo.',
                '.ogmmhywwyhmmgo.',
                '.ogmmdmyymddmgo.',
                '..ogmmdyymdmgo..',
                '..ogmmdyymdmgo..',
                '...ogmmddmmgo...',
                '....ogmddmgo....',
                '.....ogddgo.....',
                '......oggo......',
                '.......oo.......',
            ],
        },
        skull: {
            pal: { o: '#16111c', d: '#8e889e', m: '#cfc9de', h: '#f5f2ff', e: '#ff3b5c', w: '#ff99aa' },
            rows: [
                '....oooooooo....',
                '...omhhhhhhmo...',
                '..omhhhhhhhhmo..',
                '.omhhhmmmmhhhmo.',
                '.omhhmmmmmmhhmo.',
                '.ommooommooommo.',
                '.ommoewmmoewmmo.',
                '.ommooommooommo.',
                '.odmmmmoodmmmdo.',
                '..odmmmoommdoo..',
                '...odmmmmmmdo...',
                '...omomomommo...',
                '...omomomommo...',
                '....oooooooo....',
                '................',
                '................',
            ],
        },
        heart: {
            pal: { o: '#260810', d: '#a61430', m: '#e82549', b: '#ff5c7a', h: '#ffb8c6', w: '#ffffff' },
            rows: [
                '................',
                '..oooo....oooo..',
                '.ombbmo..ombmmo.',
                'omhwwbmoombbmmmo',
                'omhwwbbmmbbmmmmo',
                'ombhbbbbbbbmmmmo',
                'ombbbbbbbbmmmmmo',
                'odmbbbbbbmmmmmmo',
                '.odmbbbbmmmmmdo.',
                '..odmbbmmmmmdo..',
                '...odmmmmmmdo...',
                '....odmmmmdo....',
                '.....odmmdo.....',
                '......oddo......',
                '.......oo.......',
                '................',
            ],
        },
        star: {
            pal: { o: '#261808', a: '#cf7d12', m: '#ffbe24', y: '#fff066', w: '#ffffff' },
            rows: [
                '.......oo.......',
                '......omyo......',
                '......oywo......',
                '.....omywyo.....',
                '....oamywyao....',
                '..ooamyywymaoo..',
                '.ommyywwwwyymmo.',
                'omyywwwwwwwwyymo',
                '.ommyywwwwyymmo.',
                '..ooamyywymaoo..',
                '....oamywyao....',
                '.....omywyo.....',
                '......oywo......',
                '......omao......',
                '.......oo.......',
                '................',
            ],
        },
        helm: {
            pal: { o: '#0f1824', d: '#2d5070', m: '#4f82ad', b: '#7ec0eb', h: '#d4f6ff', g: '#ffd257', v: '#101520' },
            rows: [
                '.....oooooo.....',
                '....oggggggo....',
                '...ombbbbbbmo...',
                '..ombhhhhhhbmo..',
                '..ombhbbbbhbmo..',
                '.ombbmmbbmmbbmo.',
                '.omdmvvvvvvmdmo.',
                '.omdmvvhhvvmddo.',
                '.omdmvvvvvvmdmo.',
                '.odmmbmmmmbmddo.',
                '.odmmbmmmmbmddo.',
                '..oddmmoommddo..',
                '..odddo..odddo..',
                '...ooo....ooo...',
                '................',
                '................',
            ],
        },
        staff: {
            pal: { o: '#160e1f', w: '#5e3920', l: '#96613b', g: '#e09e24', y: '#ffe066', c: '#40d6ff', h: '#c4f8ff', k: '#ffffff' },
            rows: [
                '..........oooo..',
                '.........occhko.',
                '........occkhco.',
                '.......ogcchcco.',
                '......ogyoocco..',
                '.......oggyo....',
                '......owlooo....',
                '.....owlo.......',
                '....owlo........',
                '...owlo.........',
                '..owlo..........',
                '.owlo...........',
                '.owo............',
                'ogo.............',
                '.o..............',
                '................',
            ],
        },
        bow: {
            pal: { o: '#1f1208', d: '#663c1d', m: '#9e6234', h: '#cf8c52', g: '#ffd257', s: '#d9e2ec', c: '#55e8ff' },
            rows: [
                '.....oooo.......',
                '....oghmgo......',
                '...oso.ohmo.....',
                '...oso..ohmo....',
                '...oso...omdo...',
                '...oso....omdo..',
                '...oso...oocmo..',
                '...osoooooocmo..',
                '...oso....omdo..',
                '...oso....omdo..',
                '...oso...omdo...',
                '...oso..ohmo....',
                '...oso.ohmo.....',
                '....oghmgo......',
                '.....oooo.......',
                '................',
            ],
        },
        potion: {
            pal: { o: '#1a1220', c: '#b88248', k: '#e0b075', g: '#9cc2de', h: '#e3f5ff', d: '#9c1432', r: '#eb2f55', p: '#ff8da3', w: '#ffffff' },
            rows: [
                '.....oooooo.....',
                '.....ockkco.....',
                '.....ooccoo.....',
                '.....oghhgo.....',
                '......oggo......',
                '....ooghggoo....',
                '...oghrppphgo...',
                '..oghrpwwrppgo..',
                '..ogrrpwwrrrgo..',
                '..ogrrrrrrrrgo..',
                '..ogdrrrrrrdgo..',
                '..ogddrrrrddgo..',
                '...ogddddddgo...',
                '....ooggggoo....',
                '......oooo......',
                '................',
            ],
        },
        coin: {
            pal: { o: '#261606', d: '#b36b0e', m: '#e89b1c', y: '#ffd23d', h: '#fff599', w: '#ffffff' },
            rows: [
                '....oooooooo....',
                '...omyyyyyymo...',
                '..omyyhhhhyymo..',
                '.omyyhwwhhhyymo.',
                '.omyhwhddhhyymo.',
                '.omyhhdyydhymmo.',
                '.omyhhdyydhymmo.',
                '.omyhhdyydhymmo.',
                '.omyhhdyydhymmo.',
                '.omyhhdyydhymmo.',
                '.omyhhddddhymmo.',
                '.omyyhhhhhymmmo.',
                '..omyyyyyymmmo..',
                '...odmmmmmmddo..',
                '....oooooooo....',
                '................',
            ],
        },
        bread: {
            pal: { o: '#291508', d: '#7a441a', m: '#b56e2d', b: '#dea04b', h: '#f7cf86', c: '#945520' },
            rows: [
                '................',
                '................',
                '................',
                '....oooooooo....',
                '..oobhhhhhhboo..',
                '.obhhbbhbbhhbbo.',
                'obhbbcmbbcmbbhbo',
                'obbbcmbbbbcmbbbo',
                'ombbmbbbbbbmbmmo',
                'ommmmmmmmmmmmmmo',
                'odmmmmmmmmmmmddo',
                '.ooddddddddddoo.',
                '...oooooooooo...',
                '................',
                '................',
                '................',
            ],
        },
        scroll: {
            pal: { o: '#24140a', w: '#784824', l: '#b37542', p: '#e8cba0', h: '#fff0d4', d: '#bfa074', r: '#d92b42', y: '#ffd257' },
            rows: [
                '..oooooooooooo..',
                '.olwwwwwwwwwwlo.',
                '..oopphhhhddoo..',
                '...opphhhhhdo...',
                '...ophdddhpdo...',
                '...opphhhhhdo...',
                '...ophddddpdo...',
                '...opphhrrhdo...',
                '...opphryrhdo...',
                '...opphhrrhdo...',
                '...ophddddpdo...',
                '...opphhhhhdo...',
                '..ooppddddppoo..',
                '.olwwwwwwwwwwlo.',
                '..oooooooooooo..',
                '................',
            ],
        },
        hammer: {
            pal: { o: '#16111c', d: '#4f5a70', m: '#8191ad', h: '#c8d8f0', g: '#d98a18', y: '#ffd859', w: '#6b4226', l: '#a3683e' },
            rows: [
                '......oooooo....',
                '.....odmmmhho...',
                '....odmmhhhhyo..',
                '....odmhhhgmyo..',
                '....ooddggmmho..',
                '.....oowlooo....',
                '....oowlo.......',
                '...oowlo........',
                '..oowlo.........',
                '.oowlo..........',
                '.owlo...........',
                'ogyo............',
                'ogo.............',
                '.o..............',
                '................',
                '................',
            ],
        },
        wing: {
            pal: { o: '#0e1d2b', d: '#3ea8d9', m: '#7ce2ff', h: '#d4f8ff', w: '#ffffff', g: '#ffd859' },
            rows: [
                '.........ooooo..',
                '.......oomhwwho.',
                '.....oomhhwwhmo.',
                '....omhhwwhmdo..',
                '...omhwwhmdoo...',
                '..omhwwhmdooo...',
                '.omhwwhmdmhho...',
                '.omhwhmdmhmdo...',
                'omhwhmdmdooo....',
                'omwhmdmhho......',
                'ogwhmdmdo.......',
                '.ogmdooo........',
                '..ogmho.........',
                '...oodo.........',
                '....oo..........',
                '................',
            ],
        },
        pickaxe: {
            pal: { o: '#121824', d: '#1f7aa8', m: '#44c8f5', h: '#b8f4ff', w: '#ffffff', a: '#6b4226', l: '#a3683e', g: '#d98a18', y: '#ffd859' },
            rows: [
                '....ooooooo.....',
                '..oomhhhhmmoo...',
                '.omhhwwwwhhmmo..',
                '.odmddoooohmmo..',
                '..ooo...oohmdo..',
                '........oalooo..',
                '.......oalo.oo..',
                '......oalo......',
                '.....oalo.......',
                '....oalo........',
                '...oalo.........',
                '..oalo..........',
                '.oalo...........',
                'ogyo............',
                'ogo.............',
                '.o..............',
            ],
        },
        hourglass: {
            pal: { o: '#1c1208', g: '#c98218', y: '#ffd859', h: '#fff6b8', c: '#a8e8ff', s: '#ffaa33', w: '#ffffff' },
            rows: [
                '..oooooooooooo..',
                '..ogyyyyyyyygo..',
                '...oooccccooo...',
                '...ocwsssscco...',
                '...ocwsssscco...',
                '....ocwsscco....',
                '.....ocwsco.....',
                '......ooso......',
                '.....ocwsco.....',
                '....ocwsscoo....',
                '...ocwsssscco...',
                '...ocssssssso...',
                '...oooccccooo...',
                '..ogyyyyyyyygo..',
                '..oooooooooooo..',
                '................',
            ],
        },
    };

    function drawPresetSprite(ctx, preset, size) {
        const art = SPRITE_ART[preset] || SPRITE_ART.sword;
        const p = size / 16;
        for (let y = 0; y < art.rows.length; y++) {
            const row = art.rows[y];
            for (let x = 0; x < row.length; x++) {
                const ch = row[x];
                if (ch === '.') continue;
                const col = art.pal[ch];
                if (!col) continue;
                ctx.fillStyle = col;
                ctx.fillRect(Math.floor(x * p), Math.floor(y * p), Math.ceil(p), Math.ceil(p));
            }
        }
    }

    function getLoadedImage(url) {
        if (!url || typeof url !== 'string') return null;
        let im = state.imgCache.get(url);
        if (!im) {
            im = new Image();
            im.onload = () => { drawStage(); refreshHeaderIconPreview(); };
            im.src = url;
            state.imgCache.set(url, im);
        }
        return im.complete && im.naturalWidth ? im : null;
    }

    function refreshHeaderIconPreview() {
        const prev = $('#tts-hdr-icon-prev');
        const d = doc();
        const b = d && d.blocks[state.selectedBlock];
        if (!prev || !b || (b.type !== 'header' && b.type !== 'image')) return;
        const pctx = prev.getContext('2d');
        pctx.imageSmoothingEnabled = false;
        pctx.clearRect(0, 0, prev.width, prev.height);
        pctx.drawImage(buildIconCanvas(b.icon, b.iconDataUrl, 32, b.iconUseSprite ? '' : d.material, b.iconMeta, false, 0), 0, 0, 32, 32);
    }

    const iconTrimCache = new Map();
    function getIconTrimRect(img) {
        const key = img.src || '';
        if (iconTrimCache.has(key)) return iconTrimCache.get(key);
        const w = img.naturalWidth || img.width || 0;
        const h = img.naturalHeight || img.height || 0;
        let rect = { x: 0, y: 0, w, h };
        // Auto-trim empty transparent borders on HD custom items (> 24px) so 3D renders / large textures fill the box sharply
        if (w > 24 && h > 24 && w <= 1024 && h <= 1024) {
            try {
                const tc = document.createElement('canvas');
                tc.width = w; tc.height = h;
                const tx = tc.getContext('2d', { willReadFrequently: true });
                tx.drawImage(img, 0, 0);
                const data = tx.getImageData(0, 0, w, h).data;
                let minX = w, minY = h, maxX = -1, maxY = -1;
                for (let py = 0; py < h; py++) {
                    for (let px = 0; px < w; px++) {
                        if (data[(py * w + px) * 4 + 3] > 16) {
                            if (px < minX) minX = px;
                            if (py < minY) minY = py;
                            if (px > maxX) maxX = px;
                            if (py > maxY) maxY = py;
                        }
                    }
                }
                if (maxX >= minX && maxY >= minY) {
                    const pad = Math.max(1, Math.round(Math.max(w, h) * 0.02));
                    const bw = maxX - minX + 1;
                    const bh = maxY - minY + 1;
                    const side = Math.min(Math.max(w, h), Math.max(bw, bh) + pad * 2);
                    const cx = (minX + maxX + 1) / 2;
                    const cy = (minY + maxY + 1) / 2;
                    rect = {
                        x: Math.max(0, Math.min(w - side, Math.floor(cx - side / 2))),
                        y: Math.max(0, Math.min(h - side, Math.floor(cy - side / 2))),
                        w: Math.min(w, side),
                        h: Math.min(h, side),
                    };
                }
            } catch (_) {}
        }
        iconTrimCache.set(key, rect);
        return rect;
    }

    function buildIconCanvas(preset, dataUrl, size, fallbackMaterial, iconMeta, forExportBake, overrideFrameIdx) {
        const ic = document.createElement('canvas');
        ic.width = size; ic.height = size;
        const ix = ic.getContext('2d');
        ix.imageSmoothingEnabled = false;
        let resolvedUrl = (typeof dataUrl === 'string' && dataUrl.startsWith('data:')) ? dataUrl : '';
        if (!resolvedUrl && fallbackMaterial && window.GS && window.GS.Items && window.GS.Items.url) {
            resolvedUrl = window.GS.Items.url(fallbackMaterial) || '';
        }
        const customImg = getLoadedImage(resolvedUrl);
        if (customImg) {
            const nw = customImg.naturalWidth || customImg.width || size;
            const nh = customImg.naturalHeight || customImg.height || size;
            const metaFh = (iconMeta && Number(iconMeta.frameH)) || 0;
            const frameCount = metaFh > 0 ? Math.max(1, Math.floor(nh / metaFh)) : 1;
            if (frameCount > 1) {
                const fw = Math.min(nw, (iconMeta && Number(iconMeta.frameW)) || nw);
                const fps = Math.max(1, Math.min(20, Number(iconMeta && iconMeta.fps) || 8));
                const fIdx = overrideFrameIdx != null
                    ? (overrideFrameIdx % frameCount)
                    : (forExportBake ? 0 : (Math.floor((Date.now() * fps) / 1000) % frameCount));
                ix.imageSmoothingEnabled = false;
                ix.drawImage(customImg, 0, fIdx * metaFh, fw, metaFh, 0, 0, size, size);
                return ic;
            }
            const r = getIconTrimRect(customImg);
            const srcMax = Math.max(r.w, r.h);
            if (srcMax > size) {
                // High-quality stepped downscale for HD / 3D custom items (avoids jagged nearest-neighbor pixel drops)
                let cur = document.createElement('canvas');
                cur.width = r.w; cur.height = r.h;
                const cx = cur.getContext('2d');
                cx.imageSmoothingEnabled = false;
                cx.drawImage(customImg, r.x, r.y, r.w, r.h, 0, 0, r.w, r.h);
                while (cur.width > size * 2 || cur.height > size * 2) {
                    const nxt = document.createElement('canvas');
                    nxt.width = Math.max(size, Math.round(cur.width / 2));
                    nxt.height = Math.max(size, Math.round(cur.height / 2));
                    const nx = nxt.getContext('2d');
                    nx.imageSmoothingEnabled = true;
                    nx.imageSmoothingQuality = 'high';
                    nx.drawImage(cur, 0, 0, nxt.width, nxt.height);
                    cur = nxt;
                }
                ix.imageSmoothingEnabled = true;
                ix.imageSmoothingQuality = 'high';
                ix.drawImage(cur, 0, 0, size, size);
            } else {
                // Pixel-art 16x16 / 32x32 upscale or 1:1 -> keep razor-sharp nearest-neighbor
                ix.imageSmoothingEnabled = false;
                ix.drawImage(customImg, r.x, r.y, r.w, r.h, 0, 0, size, size);
            }
        } else {
            drawPresetSprite(ix, preset, size);
        }
        return ic;
    }

    function applyFxToIconCanvas(iconCanvas, fxMode, frameIdx) {
        if (!fxMode || fxMode === 'none') return iconCanvas;
        const w = iconCanvas.width, h = iconCanvas.height;
        const tmp = document.createElement('canvas');
        tmp.width = w; tmp.height = h;
        const tx = tmp.getContext('2d');
        tx.imageSmoothingEnabled = false;
        tx.drawImage(iconCanvas, 0, 0);
        tx.globalCompositeOperation = 'source-atop';
        const f = frameIdx % 20, phase = f / 20;
        if (fxMode === 'shimmer') {
            if (f < 13) {
                const ctr = -10 + (f / 12) * (w + h * 0.6 + 22);
                tx.fillStyle = 'rgba(255,255,255,0.68)';
                tx.beginPath();
                tx.moveTo(ctr - 4, 0); tx.lineTo(ctr + 4, 0);
                tx.lineTo(ctr - h * 0.6 + 4, h); tx.lineTo(ctr - h * 0.6 - 4, h);
                tx.closePath(); tx.fill();
            }
        } else if (fxMode === 'pulse') {
            tx.fillStyle = `rgba(255,255,255,${(0.34 * (0.5 - 0.5 * Math.cos(Math.PI * 2 * phase))).toFixed(3)})`;
            tx.fillRect(0, 0, w, h);
        } else if (fxMode === 'sparkle') {
            for (let k = 0; k < 6; k++) {
                if (((phase + k * 0.19) % 1) < 0.22) {
                    tx.fillStyle = 'rgba(255,255,235,0.95)';
                    tx.fillRect((k * 7 + 4) % Math.max(4, w - 2), (k * 11 + 3) % Math.max(4, h - 2), 2, 2);
                }
            }
        } else if (fxMode === 'hue') {
            tx.fillStyle = `hsla(${Math.round(phase * 360)}, 90%, 60%, 0.42)`;
            tx.fillRect(0, 0, w, h);
        } else if (fxMode === 'flicker') {
            tx.fillStyle = `rgba(255,150,40,${(0.14 + 0.20 * Math.abs(Math.sin(Math.PI * 2 * phase * 3))).toFixed(3)})`;
            tx.fillRect(0, 0, w, h);
        }
        return tmp;
    }

    function fxModeToTagAlpha(fxMode) {
        if (fxMode === 'shimmer') return 254;
        if (fxMode === 'pulse') return 251;
        if (fxMode === 'sparkle') return 248;
        if (fxMode === 'hue') return 245;
        if (fxMode === 'flicker') return 242;
        return 255;
    }

    /* ---------- Pixel-Exact Block Layout & Renderer ---------- */
    /** The lowest place a free block can be moved to */
    const freeBottom = (d) => { const pic = cardPicture(d.box); return pic ? pic.h - 7 : 260; };

    function renderTooltipCard(d, forExportBake, overrideFrameIdx) {
        const box = d.box;
        thaiCss = useThaiFont(box).css;
        const { W, H, layouts } = layoutCard(d);

        const RS = Number(box.resScale) === 1 ? 1 : 2;
        const c = document.createElement('canvas');
        c.width = W * RS; c.height = H * RS;
        const ctx = c.getContext('2d');
        ctx.imageSmoothingEnabled = false;
        ctx.save();
        if (RS > 1) ctx.scale(RS, RS);

        // 1. Background & Crisp 9-Slice / Frame
        drawCardBackdrop(ctx, box, W, H, forExportBake, overrideFrameIdx);
        if (!forExportBake && !d.blocks.length) {
            const h1 = parseRuns('Empty Tooltip Canvas', '#6a7285');
            const h2 = parseRuns('Click + to add blocks or M for Templates', '#4e5566');
            const cy = Math.max(12, Math.floor(H / 2) - 9);
            drawRuns(ctx, Math.max(6, Math.floor((W - measureRuns(h1, 1)) / 2)), cy, h1, 1, false);
            drawRuns(ctx, Math.max(6, Math.floor((W - measureRuns(h2, 1)) / 2)), cy + 12, h2, 1, false);
        }

        const fxStamps = [];
        const overlays = [];

        const drawRunsWithFx = (dx, dy, runs, sc, fxMode) => {
            if (!fxMode || fxMode === 'none') {
                return drawRuns(ctx, dx, dy, runs, sc, box.shadow);
            }
            const rawW = measureRuns(runs, sc);
            if (rawW <= 0) return 0;
            const tw = Math.max(2, Math.ceil((rawW + sc + 2) * RS));
            const rise = runs.some(r => isThai(r.ch)) ? 3 * sc : 0;   // marks above and below the letters
            const th = Math.max(2, Math.ceil((9 * sc + 2 + rise * 2) * RS));
            const tc = document.createElement('canvas');
            tc.width = tw; tc.height = th;
            const tctx = tc.getContext('2d');
            tctx.imageSmoothingEnabled = false;
            tctx.save();
            if (RS > 1) tctx.scale(RS, RS);
            drawRuns(tctx, 0, rise, runs, sc, box.shadow);
            tctx.restore();

            ctx.save();
            ctx.setTransform(1, 0, 0, 1, 0, 0);
            ctx.imageSmoothingEnabled = false;
            const pxX = Math.round(dx * RS), pxY = Math.round((dy - rise) * RS);
            if (forExportBake) {
                ctx.drawImage(tc, pxX, pxY);
                const tagA = fxModeToTagAlpha(fxMode);
                if (tagA < 255) fxStamps.push({ x: pxX, y: pxY, iconCanvas: tc, tagA });
            } else {
                ctx.drawImage(applyFxToIconCanvas(tc, fxMode, state.animFrame), pxX, pxY);
            }
            ctx.restore();
            return rawW;
        };

        const drawFieldText = (rawText, ox, oy, maxW, reqScale, color, bold, align, fxMode) => {
            const raw = String(rawText || '');
            if (!raw) return 0;
            const isDyn = hasDynamicToken(raw);
            const shown = isDyn ? resolvePreviewText(raw, d) : raw;
            const runs = parseRuns(shown, color, bold);
            let sc = reqScale || 1;
            if (sc === 2 && maxW > 0 && measureRuns(runs, 2) > maxW) sc = 1;
            const wPx = measureRuns(runs, sc);
            let drawX = ox;
            if (align === 'right') drawX = ox - wPx;
            else if (align === 'center') drawX = ox + Math.max(0, Math.floor((maxW - wPx) / 2));

            if (isDyn && forExportBake) {
                // Leave the PNG slot blank so live Java bitmap-font & Bedrock label overlays render cleanly on top!
                overlays.push({
                    template: raw,
                    defaults: buildOverlayDefaults(raw, d),
                    x: Math.max(0, Math.round(ox)),
                    y: Math.max(0, Math.round(oy)),
                    width: Math.max(16, Math.round(maxW || wPx)),
                    scale: sc,
                    color: color || '#ffffff',
                    bold: !!bold,
                    align: align || 'left',
                });
                return wPx;
            }
            const useFx = !isDyn ? fxMode : 'none';
            let drawnW;
            if (isDyn && !forExportBake && maxW > 0 && wPx > maxW) {
                // Clip overflowing live preview text inside its container so it never bleeds past card borders
                const clipLeft = align === 'right' ? (ox - maxW) : ox;
                ctx.save();
                ctx.beginPath();
                ctx.rect(clipLeft, oy - 2, maxW, 10 * sc + 4);
                ctx.clip();
                drawnW = Math.min(maxW, drawRuns(ctx, drawX, oy, runs, sc, box.shadow));
                ctx.restore();
                ctx.fillStyle = 'rgba(255, 170, 34, 0.75)';
                ctx.fillRect(clipLeft + maxW - 2, oy, 2, 7 * sc);
            } else {
                drawnW = drawRunsWithFx(drawX, oy, runs, sc, useFx);
            }
            if (isDyn && !forExportBake) {
                const ulX = (maxW > 0 && wPx > maxW) ? (align === 'right' ? ox - maxW : ox) : drawX;
                ctx.fillStyle = 'rgba(85, 232, 255, 0.35)';
                ctx.fillRect(ulX, oy + 7 * sc + 1, Math.max(6, Math.min(maxW || drawnW, drawnW)), 1);
            }
            return drawnW;
        };

        const stampIcon = (iconPreset, iconDataUrl, sz, ix, iy, iconFx, fallbackMat, iconMeta) => {
            const iconCanvas = buildIconCanvas(iconPreset, iconDataUrl, sz * RS, fallbackMat, iconMeta, forExportBake, overrideFrameIdx);
            ctx.save();
            ctx.setTransform(1, 0, 0, 1, 0, 0);
            ctx.imageSmoothingEnabled = false;
            if (forExportBake) {
                ctx.drawImage(iconCanvas, ix * RS, iy * RS, sz * RS, sz * RS);
                const tagA = fxModeToTagAlpha(iconFx);
                if (tagA < 255) fxStamps.push({ x: ix * RS, y: iy * RS, iconCanvas, tagA });
            } else {
                ctx.drawImage(applyFxToIconCanvas(iconCanvas, iconFx, state.animFrame), ix * RS, iy * RS, sz * RS, sz * RS);
            }
            ctx.restore();
        };

        // 2. Render every block in layer order (stacked + free blocks coexist seamlessly!)
        for (const lay of layouts) {
            const { x, y, w: bw, h, b } = lay;
            if (b.type === 'header') {
                const pos = b.iconPos || 'left';
                const sz = [16, 32, 40, 48].includes(Number(b.iconSize)) ? Number(b.iconSize) : 32;
                const boxSz = pos === 'none' ? 0 : (b.iconFrame ? sz + 4 : sz);
                const drawHeaderIcon = (bx, by) => {
                    if (b.iconFrame) {
                        ctx.fillStyle = box.card;
                        ctx.fillRect(bx, by, boxSz, boxSz);
                        ctx.fillStyle = box.rim;
                        ctx.fillRect(bx, by, boxSz, 1); ctx.fillRect(bx, by + boxSz - 1, boxSz, 1);
                        ctx.fillRect(bx, by, 1, boxSz); ctx.fillRect(bx + boxSz - 1, by, 1, boxSz);
                    }
                    const ix = bx + (b.iconFrame ? 2 : 0);
                    const iy = by + (b.iconFrame ? 2 : 0);
                    stampIcon(b.icon, b.iconDataUrl, sz, ix, iy, b.iconFx, b.iconUseSprite ? '' : d.material, b.iconMeta);
                };

                if (pos === 'top') {
                    drawHeaderIcon(x + Math.max(0, Math.floor((bw - boxSz) / 2)), y);
                    let ty = y + boxSz + 4;
                    const tScale = b.titleLarge ? 2 : 1;
                    drawFieldText(b.title, x, ty, bw, tScale, b.titleColor || box.accent, b.titleBold, 'center', b.titleFx);
                    ty += headerStep(b);
                    if (b.subtitle) {
                        drawFieldText(b.subtitle, x, ty, bw, 1, b.subColor || box.label, false, 'center');
                        ty += 10;
                    }
                    if (b.stars > 0) {
                        const n = Math.max(0, Math.min(5, Number(b.stars) || 0));
                        const sr = parseRuns('★'.repeat(n), b.titleColor || box.accent);
                        drawRuns(ctx, x + Math.max(0, Math.floor((bw - measureRuns(sr, 1)) / 2)), ty, sr, 1, box.shadow);
                    }
                } else {
                    if (pos === 'left') drawHeaderIcon(x, y);
                    else if (pos === 'right') drawHeaderIcon(x + bw - boxSz, y);
                    const tx = pos === 'left' ? (x + boxSz + 7) : x;
                    const availW = Math.max(40, pos === 'none' ? bw : (bw - boxSz - 7));
                    let ty = y + 2;
                    const tScale = b.titleLarge ? 2 : 1;
                    drawFieldText(b.title, tx, ty, availW, tScale, b.titleColor || box.accent, b.titleBold, 'left', b.titleFx);
                    ty += headerStep(b);
                    if (b.subtitle) {
                        drawFieldText(b.subtitle, tx, ty, availW, 1, b.subColor || box.label, false, 'left');
                        ty += 10;
                    }
                    if (b.stars > 0) {
                        const n = Math.max(0, Math.min(5, Number(b.stars) || 0));
                        drawRuns(ctx, tx, ty, parseRuns('★'.repeat(n), b.titleColor || box.accent), 1, box.shadow);
                    }
                }
            } else if (b.type === 'image') {
                const sz = Math.max(8, Math.min(96, Number(b.iconSize) || 32));
                const boxSz = b.iconFrame ? sz + 4 : sz;
                if (b.iconFrame) {
                    ctx.fillStyle = box.card;
                    ctx.fillRect(x, y, boxSz, boxSz);
                    ctx.fillStyle = box.rim;
                    ctx.fillRect(x, y, boxSz, 1); ctx.fillRect(x, y + boxSz - 1, boxSz, 1);
                    ctx.fillRect(x, y, 1, boxSz); ctx.fillRect(x + boxSz - 1, y, 1, boxSz);
                }
                stampIcon(b.icon, b.iconDataUrl, sz, x + (b.iconFrame ? 2 : 0), y + (b.iconFrame ? 2 : 0), b.iconFx, b.iconUseSprite ? '' : d.material, b.iconMeta);
            } else if (b.type === 'box') {
                drawInnerBlockFrame(ctx, b, box, x, y, bw, h, () => {
                    const alpha = Math.max(0, Math.min(1, b.bgAlpha == null ? 0.78 : Number(b.bgAlpha)));
                    if (alpha > 0) {
                        ctx.fillStyle = rgbaStr(b.bgColor || box.card, alpha);
                        ctx.fillRect(x, y, bw, h);
                    }
                    const bdr = Math.max(0, Math.min(4, Number(b.borderWidth == null ? 1 : b.borderWidth)));
                    if (bdr > 0) {
                        ctx.fillStyle = b.borderColor || box.accent;
                        ctx.fillRect(x, y, bw, bdr);
                        ctx.fillRect(x, y + h - bdr, bw, bdr);
                        ctx.fillRect(x, y, bdr, h);
                        ctx.fillRect(x + bw - bdr, y, bdr, h);
                    }
                }, forExportBake, overrideFrameIdx);
            } else if (b.type === 'big_stats') {
                const cols = Array.isArray(b.cols) ? b.cols : [];
                const step = Math.floor(bw / Math.max(1, cols.length));
                const maxColW = Math.max(20, step - 4);
                const reqSc = Number(b.valScale) === 1 ? 1 : 2;
                const al = b.align === 'center' ? 'center' : 'left';
                cols.forEach((col, ci) => {
                    const cx = x + ci * step;
                    const shownVal = hasDynamicToken(col.val) ? resolvePreviewText(col.val, d) : (col.val || '0');
                    const valScale = (reqSc === 2 && measureRuns(parseRuns(shownVal, col.color || '#ffffff', false), 2) <= maxColW) ? 2 : 1;
                    const valY = reqSc === 1 ? y : (valScale === 2 ? y : y + 5);
                    const lblY = reqSc === 1 ? y + 10 : y + 18;
                    drawFieldText(col.val || '0', cx, valY, maxColW, valScale, col.color || '#ffffff', false, al);
                    drawFieldText(col.label || '', cx, lblY, maxColW, 1, box.label, false, al);
                });
            } else if (b.type === 'text') {
                const sc = Number(b.scale) === 2 ? 2 : 1;
                const lineH = lineStep(hasDynamicToken(b.text) ? resolvePreviewText(b.text, d) : b.text, sc);
                const rawLines = String(b.text || '').split('\n');
                let li = 0;
                for (const rawLine of rawLines) {
                    const isDyn = hasDynamicToken(rawLine);
                    const shown = isDyn ? resolvePreviewText(rawLine, d) : rawLine;
                    const wrapped = wrapLines(shown, bw, b.color || box.text, sc, !!b.bold);
                    if (isDyn && forExportBake) {
                        const tx = b.align === 'right' ? (x + bw) : x;
                        drawFieldText(rawLine, tx, y + li * lineH, bw, sc, b.color || box.text, !!b.bold, b.align || 'left');
                        li += Math.max(1, wrapped.length);
                    } else {
                        wrapped.forEach((runs) => {
                            const lw = measureRuns(runs, sc);
                            let lx = x;
                            if (b.align === 'center') lx = x + Math.max(0, Math.floor((bw - lw) / 2));
                            else if (b.align === 'right') lx = x + Math.max(0, bw - lw);
                            const drawnW = drawRunsWithFx(lx, y + li * lineH, runs, sc, isDyn ? 'none' : b.textFx);
                            if (isDyn && !forExportBake) {
                                ctx.fillStyle = 'rgba(85, 232, 255, 0.35)';
                                ctx.fillRect(lx, y + li * lineH + 7 * sc + 1, Math.max(6, drawnW), 1);
                            }
                            li++;
                        });
                    }
                }
            } else if (b.type === 'bar') {
                const rawLbl = b.label || '';
                const lblPreview = resolvePreviewText(rawLbl, d);
                const lblW = measureRuns(parseRuns(lblPreview, box.text), 1);
                if (rawLbl) drawFieldText(rawLbl, x, y + 2, Math.max(24, lblW + 4), 1, box.text, false, 'left');
                const numStr = b.showNumbers ? `${b.value}/${b.max}` : '';
                const numRuns = parseRuns(numStr, box.text);
                const numW = numStr ? measureRuns(numRuns, 1) + 6 : 0;
                const barX = x + lblW + (lblW ? 6 : 0);
                const barW = Math.max(20, bw - (barX - x) - numW);
                const segs = Math.max(4, Math.min(30, Number(b.segments) || 18));
                const ratio = Math.max(0, Math.min(1, (Number(b.value) || 0) / Math.max(1, Number(b.max) || 1)));
                const filled = Math.round(ratio * segs);
                const segW = Math.max(2, Math.floor((barW - (segs - 1)) / segs));
                for (let s = 0; s < segs; s++) {
                    ctx.fillStyle = s < filled ? (b.fillColor || box.accent) : rgbaStr(box.rim, 0.55);
                    ctx.fillRect(barX + s * (segW + 1), y + 3, segW, 5);
                }
                if (numStr) drawRuns(ctx, x + bw - measureRuns(numRuns, 1), y + 2, numRuns, 1, box.shadow);
            } else if (b.type === 'card') {
                drawInnerBlockFrame(ctx, b, box, x, y, bw, h, () => {
                    ctx.fillStyle = b.bgColor || box.card;
                    ctx.fillRect(x, y, bw, h);
                    ctx.fillStyle = b.edgeColor || box.accent;
                    ctx.fillRect(x, y, bw, 1); ctx.fillRect(x, y + h - 1, bw, 1);
                    ctx.fillRect(x, y, 1, h); ctx.fillRect(x + bw - 1, y, 1, h);
                }, forExportBake, overrideFrameIdx);
                const cPos = b.iconPos || 'left';
                const cardHasImg = typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:');
                const showIc = cPos !== 'none' && (cardHasImg || (b.icon && b.icon !== 'none'));
                let tx = x + 6;
                if (showIc) {
                    const ic = buildIconCanvas(b.icon === 'none' ? 'orb' : b.icon, b.iconDataUrl, 16 * RS, '', b.iconMeta, forExportBake, overrideFrameIdx);
                    const icX = cPos === 'right' ? (x + bw - 22) : (x + 6);
                    ctx.save();
                    ctx.setTransform(1, 0, 0, 1, 0, 0);
                    ctx.imageSmoothingEnabled = false;
                    ctx.drawImage(ic, icX * RS, (y + 6) * RS, 16 * RS, 16 * RS);
                    ctx.restore();
                    if (cPos === 'left') tx = x + 26;
                }
                const rightPad = (showIc && cPos === 'right') ? 26 : 6;
                const cAvailW = Math.max(32, bw - (tx - x) - rightPad);
                let ty = y + 6;
                drawFieldText(b.title || '', tx, ty, cAvailW, 1, b.titleColor || box.accent, false, 'left', b.titleFx);
                if (b.rightTag) {
                    drawFieldText(b.rightTag, x + bw - rightPad, ty, Math.floor(bw / 2), 1, box.label, false, 'right');
                }
                ty += cardStep(b);
                if (b.subtitle) {
                    drawFieldText(b.subtitle, tx, ty, cAvailW, 1, box.label, false, 'left');
                    ty += 10;
                }
                if (b.body) {
                    ty += 2;
                    const bodyRawLines = String(b.body || '').split('\n');
                    const bodyStep = lineStep(hasDynamicToken(b.body) ? resolvePreviewText(b.body, d) : b.body, 1);
                    let bi = 0;
                    for (const bl of bodyRawLines) {
                        const isDyn = hasDynamicToken(bl);
                        const shown = isDyn ? resolvePreviewText(bl, d) : bl;
                        const wrapped = wrapLines(shown, cAvailW, box.text, 1);
                        if (isDyn && forExportBake) {
                            drawFieldText(bl, tx, ty + bi * bodyStep, cAvailW, 1, box.text, false, 'left');
                            bi += Math.max(1, wrapped.length);
                        } else {
                            wrapped.forEach((runs) => {
                                const drawnW = drawRuns(ctx, tx, ty + bi * bodyStep, runs, 1, box.shadow);
                                if (isDyn && !forExportBake) {
                                    ctx.fillStyle = 'rgba(85, 232, 255, 0.35)';
                                    ctx.fillRect(tx, ty + bi * bodyStep + 8, Math.max(6, drawnW), 1);
                                }
                                bi++;
                            });
                        }
                    }
                }
            } else if (b.type === 'banner') {
                drawInnerBlockFrame(ctx, b, box, x, y, bw, h, () => {
                    const alpha = Math.max(0, Math.min(1, b.bgAlpha == null ? 0.18 : Number(b.bgAlpha)));
                    ctx.fillStyle = rgbaStr(b.bgColor || box.accent, alpha);
                    ctx.fillRect(x, y, bw, h);
                    if (b.bordered) {
                        ctx.fillStyle = b.bgColor || box.accent;
                        ctx.fillRect(x, y, bw, 1); ctx.fillRect(x, y + h - 1, bw, 1);
                        ctx.fillRect(x, y, 1, h); ctx.fillRect(x + bw - 1, y, 1, h);
                    }
                }, forExportBake, overrideFrameIdx);
                const textY = y + Math.max(2, Math.floor((h - 7) / 2));
                if (b.left) drawFieldText(b.left, x + 5, textY, Math.floor(bw * 0.65), 1, b.textColor || box.accent, false, 'left', b.textFx);
                if (b.right) drawFieldText(b.right, x + bw - 5, textY, Math.floor(bw * 0.5), 1, b.textColor || box.accent, false, 'right', b.textFx);
            } else if (b.type === 'stats') {
                if (b.left) drawFieldText(b.left, x, y + 1, Math.floor(bw * 0.6), 1, b.leftColor || box.text, false, 'left');
                if (b.right) drawFieldText(b.right, x + bw, y + 1, Math.floor(bw * 0.55), 1, b.rightColor || box.accent, false, 'right');
            } else if (b.type === 'gems') {
                const parts = String(b.items || '').split(',').map(s => s.trim()).filter(Boolean);
                let gx = x, gy = y;
                for (const part of parts) {
                    const [colRaw, lblRaw] = part.includes(':') ? part.split(':') : [box.accent, part];
                    const col = colRaw.trim().startsWith('#') ? colRaw.trim() : box.accent;
                    const lbl = (lblRaw || '').trim();
                    const lblRuns = lbl ? parseRuns(lbl, box.label) : [];
                    const itemW = 9 + (lbl ? measureRuns(lblRuns, 1) + 8 : 4);
                    if (gx > x && (gx - x) + itemW > bw) { gx = x; gy += 11; }
                    ctx.fillStyle = col;
                    ctx.fillRect(gx + 2, gy + 3, 4, 4); ctx.fillRect(gx + 1, gy + 4, 6, 2); ctx.fillRect(gx + 3, gy + 2, 2, 6);
                    gx += 9;
                    if (lbl) gx += drawRuns(ctx, gx, gy + 2, lblRuns, 1, box.shadow) + 8;
                    else gx += 4;
                }
            } else if (b.type === 'divider') {
                ctx.fillStyle = b.color || box.rim;
                ctx.fillRect(x, y + 1, bw, 1);
            }
        }

        // 3. Optional 9-Slice Frame Overlay (for imported 1.21.2+ tooltip_style packs with _frame.png)
        drawCardFrameOverlay(ctx, box, W, H, forExportBake, overrideFrameIdx);

        ctx.restore();
        if (forExportBake && fxStamps.length) {
            for (const st of fxStamps) {
                const sw = st.iconCanvas.width, sh = st.iconCanvas.height;
                const sx0 = Math.max(0, st.x), sy0 = Math.max(0, st.y);
                const rw = Math.min(sw, c.width - sx0), rh = Math.min(sh, c.height - sy0);
                if (rw <= 0 || rh <= 0) continue;
                const icData = st.iconCanvas.getContext('2d').getImageData(0, 0, sw, sh).data;
                const dstData = ctx.getImageData(sx0, sy0, rw, rh);
                for (let ry = 0; ry < rh; ry++) {
                    for (let rx = 0; rx < rw; rx++) {
                        const si = (ry * sw + rx) * 4;
                        const di = (ry * rw + rx) * 4;
                        if (icData[si + 3] >= 128) dstData.data[di + 3] = st.tagA;
                    }
                }
                ctx.putImageData(dstData, sx0, sy0);
            }
        }
        return { canvas: c, layouts, overlays, width: W, height: H, resScale: RS };
    }

    /* ---------- Center Stage Drawing ---------- */
    function drawStage() {
        const canvas = $('#tts-canvas');
        const d = doc();
        if (!canvas || !d) return;
        const ctx = canvas.getContext('2d');
        const rendered = renderTooltipCard(d, false);
        const Z = state.zoom;
        state.blockRects = [];
        state.lastLayouts = rendered.layouts;

        if (state.view === 'all3') {
            const cw = rendered.width, ch = rendered.height;
            const mobSc = ch > 200 ? (200 / ch) : 1;
            const colGap = 20;
            const totalW = cw + colGap + cw + colGap + Math.round(cw * mobSc) + 32;
            canvas.width = totalW * Z;
            canvas.height = (ch + 44) * Z;
            ctx.clearRect(0, 0, canvas.width, canvas.height);
            ctx.imageSmoothingEnabled = false;

            const cols = [
                { label: `Java 1.21.2+ (${cw}x${ch})`, x: 16, sc: 1, clickable: true },
                { label: `Bedrock PC 1:1 (${cw}x${ch})`, x: 16 + cw + colGap, sc: 1, clickable: false },
                { label: `Bedrock Mobile (${Math.round(cw * mobSc)}x${Math.round(ch * mobSc)})`, x: 16 + (cw + colGap) * 2, sc: mobSc, clickable: false },
            ];
            cols.forEach((col) => {
                drawRuns(ctx, col.x * Z, 6 * Z, parseRuns(col.label, '#c8d0e0'), Math.max(1, Math.floor(Z * 0.7)), true);
                ctx.drawImage(rendered.canvas, col.x * Z, 22 * Z, cw * col.sc * Z, ch * col.sc * Z);
                if (col.clickable) {
                    state.stageMetrics = { cardX: col.x, cardY: 22, cardW: cw, cardH: ch, Z };
                    recordAndDrawSelection(ctx, rendered.layouts, col.x, 22, cw, d.box.pad, Z);
                }
            });
        } else {
            const slotSize = 20, padOuter = 20;
            const cardX = padOuter + slotSize + 10, cardY = padOuter;
            canvas.width = (cardX + rendered.width + padOuter) * Z;
            canvas.height = (rendered.height + padOuter * 2) * Z;
            ctx.clearRect(0, 0, canvas.width, canvas.height);
            ctx.imageSmoothingEnabled = false;

            // Minecraft inventory slot
            const sx = padOuter, sy = cardY + 2;
            ctx.fillStyle = '#8b8b8b';
            ctx.fillRect(sx * Z, sy * Z, slotSize * Z, slotSize * Z);
            ctx.fillStyle = '#373737';
            ctx.fillRect(sx * Z, sy * Z, slotSize * Z, Z);
            ctx.fillRect(sx * Z, sy * Z, Z, slotSize * Z);
            ctx.fillStyle = '#ffffff';
            ctx.fillRect(sx * Z, (sy + slotSize - 1) * Z, slotSize * Z, Z);
            ctx.fillRect((sx + slotSize - 1) * Z, sy * Z, Z, slotSize * Z);
            const hdr = d.blocks.find(b => b.type === 'header' || b.type === 'image');
            const slotIc = buildIconCanvas(hdr ? hdr.icon : 'sword', hdr ? hdr.iconDataUrl : '', 16 * Math.max(2, Z), (hdr && hdr.iconUseSprite) ? '' : d.material, hdr ? hdr.iconMeta : null, false, 0);
            const slotDraw = d.glint ? applyFxToIconCanvas(slotIc, 'shimmer', state.animFrame) : slotIc;
            ctx.drawImage(slotDraw, (sx + 2) * Z, (sy + 2) * Z, 16 * Z, 16 * Z);

            ctx.drawImage(rendered.canvas, cardX * Z, cardY * Z, rendered.width * Z, rendered.height * Z);
            state.stageMetrics = { cardX, cardY, cardW: rendered.width, cardH: rendered.height, Z };
            recordAndDrawSelection(ctx, rendered.layouts, cardX, cardY, rendered.width, d.box.pad, Z);
        }

        const selB = d.blocks[state.selectedBlock];
        const liveCnt = extractPlaceholderKeys(d).length;
        $('#tts-doc-meta').textContent = `${rendered.width}×${rendered.height}px · GUI ${Z}x${liveCnt ? ` · ${liveCnt} live` : ''}`;
        $('#tts-stat-dims').textContent = `${rendered.width}×${rendered.height}px · ${d.blocks.length} block${d.blocks.length === 1 ? '' : 's'}${liveCnt ? ` · ${liveCnt} live var` : ''}`;
        $('#tts-stat-sel').textContent = selB ? `${blockLabel(selB.type)}${selB.free ? ` (XY ${Math.round(selB.fx || 0)},${Math.round(selB.fy || 0)})` : ''}: ${blockSnippet(selB)}` : 'Click "+" to add any block freely';
        $('#tts-zoom-lbl').textContent = `${Z * 100}%`;
    }

    function recordAndDrawSelection(ctx, layouts, cardX, cardY, cardW, pad, Z) {
        const drag = state.canvasDrag;
        for (const lay of layouts) {
            const rx = (cardX + lay.x - 2) * Z;
            const ry = (cardY + lay.y - 2) * Z;
            const rw = (lay.w + 4) * Z;
            const rh = (lay.h + 4) * Z;
            state.blockRects.push({ idx: lay.idx, x: rx, y: ry, w: rw, h: rh, free: lay.free, lay });
            if (lay.idx === state.selectedBlock) {
                ctx.save();
                ctx.strokeStyle = lay.free ? '#4ef095' : '#55e8ff';
                ctx.lineWidth = Math.max(1.5, Z * 0.5);
                if (lay.free) ctx.setLineDash([Math.max(3, Z * 1.5), Math.max(2, Z)]);
                ctx.strokeRect(rx + 0.5, ry + 0.5, rw - 1, rh - 1);
                ctx.restore();
                // Show crisp live coordinate badge while dragging a free block
                if (drag && drag.free && drag.moved && drag.idx === lay.idx) {
                    const tag = `${Math.round(lay.b.fx || 0)}, ${Math.round(lay.b.fy || 0)}`;
                    const tagW = tag.length * 6 + 10;
                    const tagX = Math.max(2, Math.min(ctx.canvas.width - tagW - 2, rx));
                    const tagY = Math.max(2, ry - 18);
                    ctx.fillStyle = 'rgba(10, 14, 18, 0.9)';
                    ctx.fillRect(tagX, tagY, tagW, 14);
                    ctx.strokeStyle = '#4ef095';
                    ctx.lineWidth = 1;
                    ctx.strokeRect(tagX + 0.5, tagY + 0.5, tagW - 1, 13);
                    ctx.fillStyle = '#4ef095';
                    ctx.font = 'bold 10px Consolas, monospace';
                    ctx.fillText(tag, tagX + 5, tagY + 10);
                }
            } else if (lay.idx === state.hoverBlock) {
                ctx.strokeStyle = 'rgba(85, 232, 255, 0.45)';
                ctx.lineWidth = 1;
                ctx.strokeRect(rx + 0.5, ry + 0.5, rw - 1, rh - 1);
            }
        }
        // Draw glowing green drop line when dragging a stacked block directly on preview
        if (drag && !drag.free && drag.moved && drag.dropLineY != null) {
            const lx = (cardX + pad - 2) * Z;
            const lw = (cardW - pad * 2 + 4) * Z;
            const ly = (cardY + drag.dropLineY) * Z;
            ctx.save();
            ctx.fillStyle = '#4ef095';
            ctx.fillRect(lx, ly - 1.5, lw, 3);
            ctx.fillRect(lx - 2, ly - 4, 4, 8);
            ctx.fillRect(lx + lw - 2, ly - 4, 4, 8);
            ctx.restore();
        }
    }

    /* ---------- Tabs, Block List & Inspector ---------- */
    function blockLabel(type) { const c = BLOCK_CATALOG.find(x => x.type === type); return c ? c.name : type; }
    function blockIcon(type) { const c = BLOCK_CATALOG.find(x => x.type === type); return c ? c.icon : '•'; }
    function blockSnippet(b) {
        if (b.type === 'header') return b.title || 'Header';
        if (b.type === 'big_stats') return (b.cols || []).map(c => c.val).join(' · ');
        if (b.type === 'text') return String(b.text || '').replace(/\n/g, ' ').slice(0, 28);
        if (b.type === 'image') return `${b.iconSize || 32}px · ${b.iconFx || 'still'}`;
        if (b.type === 'box') return `${b.w || 96}×${b.h || 32}px`;
        if (b.type === 'bar') return `${b.label || 'Bar'} ${b.value}/${b.max}`;
        if (b.type === 'card') return b.title || 'Ability Card';
        if (b.type === 'banner') return `${b.left || ''} · ${b.right || ''}`;
        if (b.type === 'stats') return `${b.left || ''}: ${b.right || ''}`;
        if (b.type === 'gems') return b.items || 'Sockets';
        if (b.type === 'divider') return 'Horizontal line';
        if (b.type === 'spacer') return `${b.height}px gap`;
        return '';
    }

    function renderDocTabs() {
        const wrap = $('#tts-doc-tabs');
        if (!wrap) return;
        wrap.innerHTML = state.docs.map((x, i) => `
            <div class="doc-tab ${i === state.activeDoc ? 'active' : ''}${proj(x).dirty ? ' dirty' : ''}" data-doctab="${i}">
                <img src="img/favicon.png" alt="" />
                <span class="kz-tab-name">${esc(x.id || x.name || 'tooltip')}</span>
                <span class="kz-tab-dirty">●</span>
                <button class="kz-tab-close" data-docclose="${i}" title="Close tab">×</button>
            </div>`).join('');
    }

    function renderPlaceholdersPanel() {
        const d = doc();
        const listEl = $('#tts-ph-list');
        const badge = $('#tts-ph-badge');
        const cntEl = $('#tts-ph-count');
        const keys = extractPlaceholderKeys(d);
        if (cntEl) cntEl.textContent = keys.length;
        if ($('#tts-acc-ph-count')) $('#tts-acc-ph-count').textContent = keys.length;
        if (badge) badge.hidden = keys.length === 0;
        if (!listEl) return;
        if (!keys.length) {
            listEl.innerHTML = '<div style="font-size:10.5px;color:var(--ink-dim);padding:4px 0">No <code>{placeholders}</code> yet. Click <b>+ Custom</b> or type e.g. <code>{damage}</code> / <code>%player_ping%</code> in any block!</div>';
            return;
        }
        const ph = ensurePlaceholders(d);
        listEl.innerHTML = keys.map((k) => {
            const entry = (ph[k] && typeof ph[k] === 'object') ? ph[k]
                : { source: typeof ph[k] === 'string' ? ph[k] : '', preview: '' };
            const src = entry.source || '';
            const prev = entry.preview || '';
            return `<div class="tts-ph-row" data-phkey="${esc(k)}">
                <div class="tts-ph-top">
                    <span class="tts-ph-key" title="{${esc(k)}}">{${esc(k)}}</span>
                    <div class="tts-ph-actions">
                        <button type="button" class="ghost-btn small" data-ph-pick="${esc(k)}" title="Browse all PlaceholderAPI & MMOItems placeholders">{ } Pick…</button>
                        <button type="button" class="icon-btn small danger tts-ph-del" data-ph-del="${esc(k)}" title="Delete {${esc(k)}}">×</button>
                    </div>
                </div>
                <div class="tts-ph-grid">
                    <input type="text" data-ph-src="${esc(k)}" value="${esc(src)}" placeholder="%player_ping% or MMO:ATTACK_DAMAGE" title="Live PAPI / MMOItems / default value" />
                    <input type="text" data-ph-prev="${esc(k)}" value="${esc(prev)}" placeholder="${esc(guessPreviewSample(k, src, d))}" title="Editor preview sample" />
                </div>
            </div>`;
        }).join('');
    }

    function renderBlockList() {
        const d = doc();
        const box = $('#tts-block-list');
        const hint = $('#tts-left-hint');
        renderPlaceholdersPanel();
        if (hint) {
            hint.innerHTML = 'Drag blocks directly on the preview to reorder, or toggle <b>Free Position</b> on any block to drag X/Y freely!';
        }
        $('#tts-block-count').textContent = d.blocks.length;
        if (!d.blocks.length) {
            box.innerHTML = '<div style="padding:10px;font-size:11px;color:var(--ink-dim)">No blocks yet. Click "+" above!</div>';
            return;
        }
        box.innerHTML = d.blocks.map((b, i) => `
            <div class="tts-block-row ${i === state.selectedBlock || (multiDoc === d && multi.size > 1 && multi.has(i)) ? 'active' : ''}" data-bidx="${i}" draggable="true">
                <span class="tts-block-badge">${esc(blockIcon(b.type))}</span>
                <div class="tts-block-meta">
                    <strong>${esc(blockLabel(b.type))}${b.free ? '<span class="tts-free-pill">XY</span>' : ''}</strong>
                    <span>${esc(blockSnippet(b))}</span>
                </div>
                <div class="tts-row-btns">
                    <button data-bact="up" data-bidx="${i}" title="Move up">↑</button>
                    <button data-bact="down" data-bidx="${i}" title="Move down">↓</button>
                    <button data-bact="dup" data-bidx="${i}" title="Duplicate">⧉</button>
                    <button class="del" data-bact="del" data-bidx="${i}" title="Delete">✕</button>
                </div>
            </div>`).join('');
    }

    function switchInspectorTab(tab) {
        $$('#inspector .dock-tab[data-itab]').forEach(b => b.classList.toggle('active', b.dataset.itab === tab));
        $$('#inspector .tts-insp-pane[data-ipane]').forEach(p => p.classList.toggle('active', p.dataset.ipane === tab));
    }

    function renderBlockInspector() {
        const d = doc();
        const titleEl = $('#tts-sel-block-title');
        const body = $('#tts-block-fields');
        const b = d.blocks[state.selectedBlock];
        if (!b) {
            titleEl.textContent = 'No Block Selected';
            body.innerHTML = '<div style="font-size:11px;color:var(--ink-dim)">Click any block on the canvas or left panel to edit.</div>';
            return;
        }
        titleEl.textContent = blockLabel(b.type);
        if (!state.inspOpen) state.inspOpen = { content: true, icon: true, style: false, anim: false, pos: false, vars: false };
        const secOpen = (key, defOpen) => (key in state.inspOpen ? !!state.inspOpen[key] : !!defOpen);
        const acc = (key, title, badge, innerHtml, defOpen) => `
            <details class="tts-acc" data-isec="${key}" ${secOpen(key, defOpen) ? 'open' : ''}>
                <summary><span>${title}</span>${badge ? `<em>${esc(badge)}</em>` : ''}</summary>
                <div class="tts-acc-body">${innerHtml}</div>
            </details>`;
        const safeNum = (v, def = 0) => { const n = Number(v); return Number.isFinite(n) ? n : def; };
        const safeColor = (val, fallback = '#ffffff') => {
            const s = String(val == null ? '' : val).trim();
            return /^#[0-9a-fA-F]{3,8}$/.test(s) ? s : fallback;
        };
        const colorPill = (label, field, val) => {
            const hex = esc(safeColor(val, '#ffffff'));
            return `<label class="tts-field"><span>${label}</span>
                <span class="tts-color-pill"><input type="color" data-bf="${field}" value="${hex}" /><code>${hex}</code></span>
            </label>`;
        };
        const fxLabel = (id) => {
            const found = FX_OPTIONS.find(x => x.id === (id || 'none'));
            return found ? found.label : 'Still';
        };
        const frameBadge = (blk) => {
            if (blk.importedFrameStyleId) {
                const st = (state.importedStyles || []).find(s => s.id === blk.importedFrameStyleId);
                return st ? st.name : 'Pack';
            }
            if ((typeof blk.frameDataUrl === 'string' && blk.frameDataUrl.startsWith('data:'))
                || (blk.type === 'box' && typeof blk.iconDataUrl === 'string' && blk.iconDataUrl.startsWith('data:'))) return 'Custom PNG';
            if (blk.panelPreset && blk.panelPreset !== 'none') {
                const p = PANEL_PRESETS.find(x => x.id === blk.panelPreset);
                return p ? p.name : blk.panelPreset;
            }
            return 'Flat';
        };
        const innerFrameControlsHtml = (blk) => {
            const hasCustom = (typeof blk.frameDataUrl === 'string' && blk.frameDataUrl.startsWith('data:'))
                || (typeof blk.frameOverlayDataUrl === 'string' && blk.frameOverlayDataUrl.startsWith('data:'))
                || (blk.type === 'box' && typeof blk.iconDataUrl === 'string' && blk.iconDataUrl.startsWith('data:'));
            const curVal = blk.importedFrameStyleId
                ? `imp:${blk.importedFrameStyleId}`
                : (blk.panelPreset || 'none');
            const impOpts = (state.importedStyles || []).map(st =>
                `<option value="imp:${esc(st.id)}" ${curVal === `imp:${st.id}` ? 'selected' : ''}>Pack: ${esc(st.name)}</option>`
            ).join('');
            return `
                <div class="tts-row-text-color" style="grid-template-columns:minmax(0,1fr) 68px">
                    <label class="tts-field"><span>Frame Style</span>
                        <select id="tts-blk-frame-preset">
                            <option value="none" ${curVal === 'none' && !hasCustom ? 'selected' : ''}>Flat Color (Default)</option>
                            ${PANEL_PRESETS.filter(p => p.id !== 'none').map(p => `<option value="${esc(p.id)}" ${curVal === p.id ? 'selected' : ''}>${esc(p.name)}</option>`).join('')}
                            ${impOpts}
                        </select>
                    </label>
                    <label class="tts-field"><span>9-Slice</span><input type="number" data-bf="frameSlice" data-num="1" min="2" max="24" value="${safeNum(blk.frameSlice || blk.sliceBorder, 5)}" /></label>
                </div>
                <div class="tts-btn-row">
                    <button type="button" class="ghost-btn small" id="tts-blk-frame-pixel" title="Draw a custom 9-slice inner frame in Pixel Studio">Pixel Studio</button>
                    <button type="button" class="ghost-btn small" id="tts-blk-frame-upload" title="Upload a PNG as a 9-slice inner frame">PNG…</button>
                    ${(hasCustom || (blk.panelPreset && blk.panelPreset !== 'none')) ? '<button type="button" class="ghost-btn small danger" id="tts-blk-frame-clear">Reset</button>' : ''}
                </div>`;
        };

        const hasCustomWidth = b.type !== 'image' && b.type !== 'box';
        const posBadge = b.free ? `${Math.round(Number(b.fx) || 0)}, ${Math.round(Number(b.fy) || 0)}` : 'Stacked';
        const posInnerHtml = `
            <label class="tts-check-row" title="Unlock to drag this block anywhere on the preview canvas">
                <input type="checkbox" data-bf="free" ${b.free ? 'checked' : ''} />
                <span>Free Position (Drag X/Y)</span>
            </label>
            ${b.free ? `
            <div class="tts-pos-grid">
                <label><span>X (px)</span><input type="number" id="tts-bf-fx" data-bf="fx" data-num="1" value="${Math.round(Number(b.fx) || 0)}" /></label>
                <label><span>Y (px)</span><input type="number" id="tts-bf-fy" data-bf="fy" data-num="1" value="${Math.round(Number(b.fy) || 0)}" /></label>
                ${hasCustomWidth ? `<label><span>Width (0=Auto)</span><input type="number" id="tts-bf-fw" data-bf="fw" data-num="1" min="0" max="280" value="${Math.round(Number(b.fw) || 0)}" /></label>` : '<div></div>'}
            </div>` : '<div class="tts-ph-hint">Drag this block vertically on the preview to reorder.</div>'}`;
        const posAccHtml = acc('pos', 'Position & Layout', posBadge, posInnerHtml, !!b.free);

        if (b.type === 'header') {
            const contentHtml = `
                <div class="tts-row-text-color">
                    <label class="tts-field"><span>Title</span><input type="text" data-bf="title" value="${esc(b.title)}" /></label>
                    ${colorPill('Color', 'titleColor', b.titleColor || d.box.accent)}
                </div>
                <div class="tts-row-2">
                    <label class="tts-field"><span>Title Size</span>
                        <select data-bf="titleLarge" data-bool="1">
                            <option value="false" ${!b.titleLarge ? 'selected' : ''}>Normal (1×)</option>
                            <option value="true" ${b.titleLarge ? 'selected' : ''}>Large (2×)</option>
                        </select>
                    </label>
                    <label class="tts-check-row" style="margin-top:16px"><input type="checkbox" data-bf="titleBold" ${b.titleBold ? 'checked' : ''} /> <span>Bold Title</span></label>
                </div>
                <div class="tts-row-text-color">
                    <label class="tts-field"><span>Subtitle</span><input type="text" data-bf="subtitle" value="${esc(b.subtitle)}" /></label>
                    ${colorPill('Color', 'subColor', b.subColor || d.box.label)}
                </div>
                <label class="tts-range-row"><span>Stars <strong>${Math.max(0, Math.min(5, Math.round(safeNum(b.stars, 0))))}</strong></span><input type="range" min="0" max="5" step="1" data-bf="stars" data-num="1" value="${Math.max(0, Math.min(5, Math.round(safeNum(b.stars, 0))))}" /></label>`;
            const iconHtml = `
                <div class="tts-icon-preview-row">
                    <canvas id="tts-hdr-icon-prev" width="32" height="32"></canvas>
                    <div style="flex:1;display:flex;flex-direction:column;gap:4px;min-width:0">
                        <select data-bf="icon">${ICON_PRESETS.map(p => `<option value="${p}" ${b.icon === p ? 'selected' : ''}>Sprite: ${p}</option>`).join('')}</select>
                        <div class="tts-btn-row">
                            <button class="ghost-btn small" id="tts-hdr-assets" title="Pick from shared Custom Assets Library">Assets…</button>
                            <button class="ghost-btn small" id="tts-hdr-pixel" title="Draw or edit icon in Pixel Studio">Pixel</button>
                            <button class="ghost-btn small" id="tts-hdr-upload">PNG…</button>
                            ${(typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:')) ? '<button class="ghost-btn small danger" id="tts-hdr-clear-img">×</button>' : ''}
                        </div>
                    </div>
                </div>
                <div class="tts-row-2">
                    <label class="tts-field"><span>Layout</span>
                        <select data-bf="iconPos">
                            <option value="left" ${(!b.iconPos || b.iconPos === 'left') ? 'selected' : ''}>Left</option>
                            <option value="right" ${b.iconPos === 'right' ? 'selected' : ''}>Right</option>
                            <option value="top" ${b.iconPos === 'top' ? 'selected' : ''}>Top Center</option>
                            <option value="none" ${b.iconPos === 'none' ? 'selected' : ''}>No Icon</option>
                        </select>
                    </label>
                    <label class="tts-field"><span>Size</span>
                        <select data-bf="iconSize" data-num="1">
                            <option value="16" ${Number(b.iconSize) === 16 ? 'selected' : ''}>16px</option>
                            <option value="32" ${![16, 40, 48].includes(Number(b.iconSize)) ? 'selected' : ''}>32px</option>
                            <option value="40" ${Number(b.iconSize) === 40 ? 'selected' : ''}>40px (HD)</option>
                            <option value="48" ${Number(b.iconSize) === 48 ? 'selected' : ''}>48px (HD)</option>
                        </select>
                    </label>
                </div>
                <label class="tts-check-row"><input type="checkbox" data-bf="iconFrame" ${b.iconFrame ? 'checked' : ''} /> <span>Show Icon Box Frame</span></label>`;
            const animBadge = [b.iconFx && b.iconFx !== 'none' ? `Icon: ${fxLabel(b.iconFx)}` : '', b.titleFx && b.titleFx !== 'none' ? `Text: ${fxLabel(b.titleFx)}` : ''].filter(Boolean).join(' · ') || 'Still';
            const animHtml = `
                <div class="tts-field"><span>Icon Animation</span>
                    <div class="tts-pill-grid">${FX_OPTIONS.map(fx => `<button data-setfx="${fx.id}" class="${(b.iconFx || 'none') === fx.id ? 'active' : ''}">${fx.label}</button>`).join('')}</div>
                </div>
                <div class="tts-field"><span>Title Animation</span>
                    <div class="tts-pill-grid">${FX_OPTIONS.map(fx => `<button data-settxtfx="titleFx" data-fxv="${fx.id}" class="${(b.titleFx || 'none') === fx.id ? 'active' : ''}">${fx.label}</button>`).join('')}</div>
                </div>`;
            body.innerHTML = acc('content', 'Title & Subtitle', '', contentHtml, true)
                + acc('icon', 'Icon', `${safeNum(b.iconSize, 32)}px`, iconHtml, true)
                + acc('anim', 'Animations', animBadge, animHtml, false)
                + posAccHtml;
            refreshHeaderIconPreview();
        } else if (b.type === 'image') {
            const iconSz = safeNum(b.iconSize, 32);
            const iconHtml = `
                <div class="tts-icon-preview-row">
                    <canvas id="tts-hdr-icon-prev" width="32" height="32"></canvas>
                    <div style="flex:1;display:flex;flex-direction:column;gap:4px;min-width:0">
                        <select data-bf="icon">${ICON_PRESETS.map(p => `<option value="${p}" ${b.icon === p ? 'selected' : ''}>Sprite: ${p}</option>`).join('')}</select>
                        <div class="tts-btn-row">
                            <button class="ghost-btn small" id="tts-hdr-assets">Assets…</button>
                            <button class="ghost-btn small" id="tts-hdr-pixel">Pixel</button>
                            <button class="ghost-btn small" id="tts-hdr-upload">PNG…</button>
                            ${(typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:')) ? '<button class="ghost-btn small danger" id="tts-hdr-clear-img">×</button>' : ''}
                        </div>
                    </div>
                </div>
                <label class="tts-range-row"><span>Image Size <strong>${iconSz}px</strong></span><input type="range" min="8" max="96" step="2" data-bf="iconSize" data-num="1" value="${iconSz}" /></label>
                <label class="tts-check-row"><input type="checkbox" data-bf="iconFrame" ${b.iconFrame ? 'checked' : ''} /> <span>Icon Box Frame</span></label>`;
            const animHtml = `<div class="tts-pill-grid">${FX_OPTIONS.map(fx => `<button data-setfx="${fx.id}" class="${(b.iconFx || 'none') === fx.id ? 'active' : ''}">${fx.label}</button>`).join('')}</div>`;
            body.innerHTML = acc('icon', 'Image & Size', `${iconSz}px`, iconHtml, true)
                + acc('anim', 'Animation FX', fxLabel(b.iconFx), animHtml, false)
                + posAccHtml;
            refreshHeaderIconPreview();
        } else if (b.type === 'box') {
            const boxW = safeNum(b.w, 96);
            const boxH = safeNum(b.h, 32);
            const boxAlpha = b.bgAlpha == null ? 0.78 : safeNum(b.bgAlpha, 0.78);
            const boxBorderW = b.borderWidth == null ? 1 : safeNum(b.borderWidth, 1);
            const alphaPct = Math.round(boxAlpha * 100);
            const sizeHtml = `
                <div class="tts-row-2">
                    <label class="tts-field"><span>Width (px)</span><input type="number" data-bf="w" data-num="1" min="8" max="280" value="${boxW}" /></label>
                    <label class="tts-field"><span>Height (px)</span><input type="number" data-bf="h" data-num="1" min="6" max="240" value="${boxH}" /></label>
                </div>
                <div class="tts-row-2">
                    ${colorPill('Fill Color', 'bgColor', b.bgColor || d.box.card)}
                    ${colorPill('Border Color', 'borderColor', b.borderColor || d.box.accent)}
                </div>
                <div class="tts-row-2">
                    <label class="tts-range-row"><span>Opacity <strong>${alphaPct}%</strong></span><input type="range" min="0" max="1" step="0.05" data-bf="bgAlpha" data-num="1" value="${boxAlpha}" /></label>
                    <label class="tts-field"><span>Border (px)</span><input type="number" data-bf="borderWidth" data-num="1" min="0" max="4" value="${boxBorderW}" /></label>
                </div>`;
            body.innerHTML = acc('content', 'Size & Colors', `${boxW}×${boxH}`, sizeHtml, true)
                + acc('style', 'Frame / Panel Style', frameBadge(b), innerFrameControlsHtml(b), true)
                + posAccHtml;
        } else if (b.type === 'big_stats') {
            const cols = b.cols || [];
            const statsHtml = `
                <div class="tts-row-2">
                    <label class="tts-field"><span>Align</span>
                        <select data-bf="align">
                            <option value="left" ${b.align !== 'center' ? 'selected' : ''}>Left</option>
                            <option value="center" ${b.align === 'center' ? 'selected' : ''}>Center</option>
                        </select>
                    </label>
                    <label class="tts-field"><span>Number Size</span>
                        <select data-bf="valScale" data-num="1">
                            <option value="2" ${Number(b.valScale) !== 1 ? 'selected' : ''}>Large (2×)</option>
                            <option value="1" ${Number(b.valScale) === 1 ? 'selected' : ''}>Compact (1×)</option>
                        </select>
                    </label>
                </div>` + cols.map((col, ci) => `
                <div style="padding:6px;background:var(--s-1);border:1px solid var(--line);border-radius:4px;display:flex;flex-direction:column;gap:5px">
                    <div style="display:flex;justify-content:space-between;align-items:center;font-size:10.5px;color:var(--ink-dim)">
                        <strong>Stat ${ci + 1}</strong>
                        <span class="tts-color-pill" style="height:20px;padding:1px 5px 1px 2px"><input type="color" data-bs-col="${ci}" data-bs-k="color" value="${esc(safeColor(col.color, '#ffffff'))}" style="width:16px;height:14px" /><code style="font-size:9.5px">${esc(safeColor(col.color, '#ffffff'))}</code></span>
                    </div>
                    <div class="tts-row-2">
                        <label class="tts-field"><span>Value</span><input type="text" data-bs-col="${ci}" data-bs-k="val" value="${esc(col.val)}" /></label>
                        <label class="tts-field"><span>Label</span><input type="text" data-bs-col="${ci}" data-bs-k="label" value="${esc(col.label)}" /></label>
                    </div>
                </div>`).join('') + `
                <div class="tts-btn-row">
                    ${cols.length < 4 ? '<button class="ghost-btn small" id="tts-bs-add">+ Add Column</button>' : ''}
                    ${cols.length > 1 ? '<button class="ghost-btn small danger" id="tts-bs-rem">− Remove</button>' : ''}
                </div>`;
            body.innerHTML = acc('content', 'Stat Columns', `${cols.length} cols`, statsHtml, true) + posAccHtml;
        } else if (b.type === 'text') {
            const textHtml = `
                <label class="tts-field"><span>Text (&amp; colors &amp; {placeholders})</span><textarea data-bf="text">${esc(b.text)}</textarea></label>
                <div class="tts-row-2">
                    ${colorPill('Text Color', 'color', b.color || d.box.text)}
                    <label class="tts-field"><span>Align</span>
                        <select data-bf="align">
                            <option value="left" ${b.align !== 'center' && b.align !== 'right' ? 'selected' : ''}>Left</option>
                            <option value="center" ${b.align === 'center' ? 'selected' : ''}>Center</option>
                            <option value="right" ${b.align === 'right' ? 'selected' : ''}>Right</option>
                        </select>
                    </label>
                </div>
                <div class="tts-row-2">
                    <label class="tts-field"><span>Text Size</span>
                        <select data-bf="scale" data-num="1">
                            <option value="1" ${Number(b.scale) !== 2 ? 'selected' : ''}>Normal (1×)</option>
                            <option value="2" ${Number(b.scale) === 2 ? 'selected' : ''}>Large (2×)</option>
                        </select>
                    </label>
                    <label class="tts-check-row" style="margin-top:16px"><input type="checkbox" data-bf="bold" ${b.bold ? 'checked' : ''} /> <span>Bold</span></label>
                </div>`;
            const animHtml = `<div class="tts-pill-grid">${FX_OPTIONS.map(fx => `<button data-settxtfx="textFx" data-fxv="${fx.id}" class="${(b.textFx || 'none') === fx.id ? 'active' : ''}">${fx.label}</button>`).join('')}</div>`;
            body.innerHTML = acc('content', 'Text & Formatting', Number(b.scale) === 2 ? '2×' : '1×', textHtml, true)
                + acc('anim', 'Text Animation', fxLabel(b.textFx), animHtml, false)
                + posAccHtml;
        } else if (b.type === 'bar') {
            const barVal = safeNum(b.value, 0);
            const barMax = safeNum(b.max, 100);
            const barSegs = safeNum(b.segments, 18);
            const barHtml = `
                <div class="tts-row-text-color">
                    <label class="tts-field"><span>Label</span><input type="text" data-bf="label" value="${esc(b.label)}" /></label>
                    ${colorPill('Fill', 'fillColor', b.fillColor || d.box.accent)}
                </div>
                <div class="tts-row-3">
                    <label class="tts-field"><span>Value</span><input type="number" data-bf="value" data-num="1" value="${barVal}" /></label>
                    <label class="tts-field"><span>Max</span><input type="number" data-bf="max" data-num="1" min="1" value="${barMax}" /></label>
                    <label class="tts-field"><span>Segs</span><input type="number" data-bf="segments" data-num="1" min="4" max="30" value="${barSegs}" /></label>
                </div>
                <label class="tts-check-row"><input type="checkbox" data-bf="showNumbers" ${b.showNumbers ? 'checked' : ''} /> <span>Show value / max</span></label>`;
            body.innerHTML = acc('content', 'Progress Bar', `${barVal}/${barMax}`, barHtml, true) + posAccHtml;
        } else if (b.type === 'card') {
            const contentHtml = `
                <div class="tts-row-text-color">
                    <label class="tts-field"><span>Title</span><input type="text" data-bf="title" value="${esc(b.title)}" /></label>
                    ${colorPill('Color', 'titleColor', b.titleColor || d.box.accent)}
                </div>
                <div class="tts-row-2">
                    <label class="tts-field"><span>Subtitle</span><input type="text" data-bf="subtitle" value="${esc(b.subtitle)}" /></label>
                    <label class="tts-field"><span>Top Right</span><input type="text" data-bf="rightTag" value="${esc(b.rightTag)}" /></label>
                </div>
                <label class="tts-field"><span>Description</span><textarea data-bf="body">${esc(b.body)}</textarea></label>`;
            const iconHtml = `
                <div class="tts-row-2">
                    <label class="tts-field"><span>Position</span>
                        <select data-bf="iconPos">
                            <option value="left" ${(!b.iconPos || b.iconPos === 'left') ? 'selected' : ''}>Left</option>
                            <option value="right" ${b.iconPos === 'right' ? 'selected' : ''}>Right</option>
                            <option value="none" ${b.iconPos === 'none' ? 'selected' : ''}>No Icon</option>
                        </select>
                    </label>
                    <label class="tts-field"><span>Sprite</span>
                        <select data-bf="icon"><option value="none" ${b.icon === 'none' ? 'selected' : ''}>None</option>${ICON_PRESETS.map(p => `<option value="${p}" ${b.icon === p ? 'selected' : ''}>${p}</option>`).join('')}</select>
                    </label>
                </div>
                <div class="tts-btn-row">
                    <button class="ghost-btn small" id="tts-hdr-assets">Assets…</button>
                    <button class="ghost-btn small" id="tts-hdr-pixel">Pixel Studio</button>
                    <button class="ghost-btn small" id="tts-hdr-upload">PNG…</button>
                    ${(typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:')) ? '<button class="ghost-btn small danger" id="tts-hdr-clear-img">Reset</button>' : ''}
                </div>`;
            const styleHtml = `
                <div class="tts-row-2">
                    ${colorPill('Edge Color', 'edgeColor', b.edgeColor || d.box.accent)}
                    ${colorPill('Card BG', 'bgColor', b.bgColor || d.box.card)}
                </div>
                ${innerFrameControlsHtml(b)}`;
            const animHtml = `
                <div class="tts-field"><span>Title Animation</span>
                    <div class="tts-pill-grid">${FX_OPTIONS.map(fx => `<button data-settxtfx="titleFx" data-fxv="${fx.id}" class="${(b.titleFx || 'none') === fx.id ? 'active' : ''}">${fx.label}</button>`).join('')}</div>
                </div>`;
            body.innerHTML = acc('content', 'Content', '', contentHtml, true)
                + acc('icon', 'Icon', b.iconPos === 'none' ? 'Off' : (b.icon || 'orb'), iconHtml, true)
                + acc('style', 'Frame & Colors', frameBadge(b), styleHtml, false)
                + acc('anim', 'Title Animation', fxLabel(b.titleFx), animHtml, false)
                + posAccHtml;
        } else if (b.type === 'banner') {
            const bannerH = safeNum(b.height, 15);
            const bannerAlpha = b.bgAlpha == null ? 0.18 : safeNum(b.bgAlpha, 0.18);
            const contentHtml = `
                <div class="tts-row-2">
                    <label class="tts-field"><span>Left Text</span><input type="text" data-bf="left" value="${esc(b.left)}" /></label>
                    <label class="tts-field"><span>Right Text</span><input type="text" data-bf="right" value="${esc(b.right)}" /></label>
                </div>
                <div class="tts-row-2">
                    ${colorPill('Text Color', 'textColor', b.textColor || d.box.accent)}
                    <label class="tts-field"><span>Height (px)</span><input type="number" data-bf="height" data-num="1" min="12" max="36" value="${bannerH}" /></label>
                </div>`;
            const styleHtml = `
                <div class="tts-row-2">
                    ${colorPill('Band Tint', 'bgColor', b.bgColor || d.box.accent)}
                    <label class="tts-range-row"><span>Opacity <strong>${Math.round(bannerAlpha * 100)}%</strong></span><input type="range" min="0" max="1" step="0.05" data-bf="bgAlpha" data-num="1" value="${bannerAlpha}" /></label>
                </div>
                <label class="tts-check-row"><input type="checkbox" data-bf="bordered" ${b.bordered ? 'checked' : ''} /> <span>Show 1px Border</span></label>
                ${innerFrameControlsHtml(b)}`;
            const animHtml = `<div class="tts-pill-grid">${FX_OPTIONS.map(fx => `<button data-settxtfx="textFx" data-fxv="${fx.id}" class="${(b.textFx || 'none') === fx.id ? 'active' : ''}">${fx.label}</button>`).join('')}</div>`;
            body.innerHTML = acc('content', 'Banner Text', `${bannerH}px`, contentHtml, true)
                + acc('style', 'Frame & Background', frameBadge(b), styleHtml, false)
                + acc('anim', 'Text Animation', fxLabel(b.textFx), animHtml, false)
                + posAccHtml;
        } else if (b.type === 'stats') {
            const statsHtml = `
                <div class="tts-row-text-color">
                    <label class="tts-field"><span>Left Label</span><input type="text" data-bf="left" value="${esc(b.left)}" /></label>
                    ${colorPill('Color', 'leftColor', b.leftColor || d.box.text)}
                </div>
                <div class="tts-row-text-color">
                    <label class="tts-field"><span>Right Value</span><input type="text" data-bf="right" value="${esc(b.right)}" /></label>
                    ${colorPill('Color', 'rightColor', b.rightColor || d.box.accent)}
                </div>`;
            body.innerHTML = acc('content', 'Key-Value Row', '', statsHtml, true) + posAccHtml;
        } else if (b.type === 'gems') {
            body.innerHTML = acc('content', 'Gem Sockets', '', `<label class="tts-field"><span>Sockets (#hex:Name, comma separated)</span><textarea data-bf="items">${esc(b.items)}</textarea></label>`, true) + posAccHtml;
        } else if (b.type === 'divider') {
            body.innerHTML = acc('content', 'Divider Line', '', colorPill('Line Color', 'color', b.color || d.box.rim), true) + posAccHtml;
        } else if (b.type === 'spacer') {
            const spacerH = safeNum(b.height, 6);
            body.innerHTML = acc('content', 'Spacer', `${spacerH}px`, `<label class="tts-range-row"><span>Height <strong>${spacerH}px</strong></span><input type="range" min="2" max="48" step="1" data-bf="height" data-num="1" value="${spacerH}" /></label>`, true) + posAccHtml;
        }
        if (['header', 'big_stats', 'text', 'bar', 'card', 'banner', 'stats'].includes(b.type)) {
            const keys = extractPlaceholderKeys(d);
            const varChips = keys.map(k => `<button type="button" class="tts-var-chip" data-insvar="{${esc(k)}}" title="Insert {${esc(k)}}">{${esc(k)}}</button>`).join('');
            const quickMmo = [
                ['{damage}', 'MMO:ATTACK_DAMAGE'],
                ['{lore1}', 'MMO:LORE_1'],
                ['{lore2}', 'MMO:LORE_2'],
                ['{ab_name}', 'MMO:ABILITY_1'],
            ].filter(([tok]) => !keys.includes(tok.slice(1, -1)))
             .map(([tok, src]) => `<button type="button" class="tts-var-chip mmo" data-insvar="${esc(tok)}" data-insmmo="${esc(src)}" title="Insert live ${esc(src)}">${esc(tok)}</button>`).join('');
            const quickPapi = ['%player_name%', '%player_ping%', '%player_level%']
                .map(p => `<button type="button" class="tts-var-chip papi" data-insvar="${esc(p)}" title="Insert live ${esc(p)}">${esc(p)}</button>`).join('');
            const varsInner = `
                <div class="tts-btn-row">
                    <button type="button" class="ghost-btn small" id="tts-var-browse" title="Browse full PlaceholderAPI & MMOItems catalog">{ } Browse…</button>
                    <button type="button" class="ghost-btn small" id="tts-var-manage">Manage…</button>
                </div>
                <div class="tts-var-chips">${varChips}${quickMmo}${quickPapi}</div>`;
            body.insertAdjacentHTML('beforeend', acc('vars', 'Quick Insert Variable', `${keys.length} live`, varsInner, false));
        }
    }

    function syncDocMetaAndBox() {
        const d = doc();
        $('#tts-doc-title').textContent = d.id || d.name;
        if (document.activeElement !== $('#tts-ob-id')) $('#tts-ob-id').value = d.id || '';
        if ($('#tts-meta-export-9slice')) $('#tts-meta-export-9slice').checked = !!d.export9Slice;
        const pic = cardPicture(d.box);
        for (const id of ['#tts-box-width', '#tts-box-minh', '#tts-box-slice', '#tts-box-frame']) $(id).disabled = !!pic;
        $('#tts-box-pic-note').hidden = !pic;
        $('#tts-box-width').value = d.box.width; $('#tts-val-width').textContent = `${pic ? pic.w : d.box.width}px`;
        const mh = Number(d.box.minHeight) || 0;
        if ($('#tts-box-minh')) $('#tts-box-minh').value = mh;
        if ($('#tts-val-minh')) $('#tts-val-minh').textContent = pic ? `${pic.h}px` : (mh > 0 ? `${mh}px` : 'Auto');
        $('#tts-box-pad').value = d.box.pad; $('#tts-val-pad').textContent = `${d.box.pad}px`;
        $('#tts-box-gap').value = d.box.gap; $('#tts-val-gap').textContent = `${d.box.gap}px`;
        $('#tts-box-frame').value = d.box.frame;
        if ($('#tts-box-res')) $('#tts-box-res').value = String(Number(d.box.resScale) === 1 ? 1 : 2);
        if ($('#tts-box-thai')) $('#tts-box-thai').value = THAI_FONTS[d.box.thaiFont] ? d.box.thaiFont : 'noto';
        $('#tts-col-bg').value = d.box.bg; $('#tts-col-rim').value = d.box.rim;
        $('#tts-col-accent').value = d.box.accent; $('#tts-col-text').value = d.box.text;
        $('#tts-col-label').value = d.box.label; $('#tts-col-card').value = d.box.card;
        $('#tts-box-shadow').checked = d.box.shadow !== false;
        const sl = Number(d.box.sliceBorder) || 6;
        if ($('#tts-box-slice')) $('#tts-box-slice').value = sl;
        if ($('#tts-val-slice')) $('#tts-val-slice').textContent = pic ? '-' : `${sl}px`;
        refreshPanelPresetsAndPreview();
        $('#tts-meta-id').value = d.id || '';
        $('#tts-meta-name').value = d.name || '';
        $('#tts-meta-mat').value = d.material || 'netherite_sword';
        $('#tts-meta-model').value = d.itemModel || '';
        $('#tts-meta-mmo').value = d.mmoRule || '';
        const mi = ensureMmoItem(d);
        const rp = getRpgPluginMeta(mi);
        if ($('#tts-rpg-plugin')) $('#tts-rpg-plugin').value = mi.plugin || 'mmoitems';
        if ($('#tts-meta-mmo-lbl')) $('#tts-meta-mmo-lbl').textContent = rp.ruleLabel;
        if ($('#tts-meta-mmo')) $('#tts-meta-mmo').placeholder = rp.rulePlaceholder;
        if ($('#tts-rpg-yaml-lbl')) {
            $('#tts-rpg-yaml-lbl').innerHTML = `<b>Create ${esc(rp.label)} Item YAML</b> (<code>${esc(rp.yamlPath)}</code>)`;
        }
        if ($('#tts-mmo-ab-heading')) $('#tts-mmo-ab-heading').textContent = rp.abilityHeading;
        if ($('#tts-mmo-lore-lbl')) $('#tts-mmo-lore-lbl').textContent = `${rp.label} Lore (previews {lore1}..{lore4})`;
        if ($('#tts-mmo-type-wrap')) {
            $('#tts-mmo-type-wrap').hidden = !rp.showType;
            const row = $('#tts-mmo-type-wrap').parentElement;
            if (row) row.style.gridTemplateColumns = rp.showType ? '' : '1fr';
        }
        if ($('#tts-mmo-tier-wrap')) $('#tts-mmo-tier-wrap').hidden = !rp.showTier;
        if ($('#tts-mmo-reqlvl-wrap')) $('#tts-mmo-reqlvl-wrap').hidden = !rp.showReqLvl;
        if ($('#tts-mmo-tier-lvl-row')) {
            $('#tts-mmo-tier-lvl-row').hidden = !rp.showTier && !rp.showReqLvl;
            $('#tts-mmo-tier-lvl-row').style.gridTemplateColumns = (rp.showTier && rp.showReqLvl) ? '' : '1fr';
        }
        if ($('#tts-mmo-tier-custom-row') && !rp.showTier) $('#tts-mmo-tier-custom-row').hidden = true;
        if ($('#tts-acc-mmo-state')) {
            $('#tts-acc-mmo-state').textContent = mi.enabled ? `${rp.short} On` : (d.mmoRule ? `${rp.short} Rule` : 'Off');
        }
        if ($('#tts-mmo-enable')) $('#tts-mmo-enable').checked = !!mi.enabled;
        if ($('#tts-mmo-box')) $('#tts-mmo-box').hidden = !mi.enabled;
        if ($('#tts-mmo-type')) $('#tts-mmo-type').value = mi.itemType || 'SWORD';
        if ($('#tts-mmo-id')) $('#tts-mmo-id').value = mi.itemId || '';
        if (rp.showTier) syncMmoTierSelect(mi);
        if ($('#tts-mmo-reqlvl')) $('#tts-mmo-reqlvl').value = mi.requiredLevel ?? '';
        if ($('#tts-mmo-dmg')) $('#tts-mmo-dmg').value = mi.attackDamage ?? '';
        if ($('#tts-mmo-crit')) $('#tts-mmo-crit').value = mi.critChance ?? '';
        if ($('#tts-mmo-spd')) $('#tts-mmo-spd').value = mi.attackSpeed ?? '';
        if ($('#tts-mmo-hp')) $('#tts-mmo-hp').value = mi.maxHealth ?? '';
        renderMmoAbilitiesList(mi);
        if ($('#tts-mmo-lore')) $('#tts-mmo-lore').value = mi.loreText || '';
        $('#tts-meta-glint').checked = !!d.glint;
    }

    // Exact default tiers shipped in MMOItems default/item-tiers.yml (+ user-saved custom tiers like S+, S++)
    const MMO_TIER_PRESETS = ['TRASH', 'COMMON', 'UNCOMMON', 'RARE', 'VERY_RARE', 'EPIC', 'LEGENDARY', 'MYTHICAL', 'MAGICAL', 'UNIQUE'];
    const CUSTOM_TIERS_KEY = 'kaizer_tt_custom_tiers_v1';
    function getAllMmoTiers() {
        let custom = [];
        try {
            const raw = localStorage.getItem(CUSTOM_TIERS_KEY);
            if (raw) custom = JSON.parse(raw);
        } catch {}
        const seen = new Set();
        const out = [];
        for (const t of MMO_TIER_PRESETS.concat(Array.isArray(custom) ? custom : [])) {
            const clean = String(t || '').trim().toUpperCase().replace(/[^A-Z0-9_+\-]/g, '_');
            if (clean && !seen.has(clean)) { seen.add(clean); out.push(clean); }
        }
        return out;
    }
    function saveCustomMmoTier(tierId) {
        const clean = String(tierId || '').trim().toUpperCase().replace(/[^A-Z0-9_+\-]/g, '_');
        if (!clean || MMO_TIER_PRESETS.includes(clean)) return clean;
        let custom = [];
        try { const raw = localStorage.getItem(CUSTOM_TIERS_KEY); if (raw) custom = JSON.parse(raw); } catch {}
        if (!Array.isArray(custom)) custom = [];
        if (!custom.includes(clean)) {
            custom.push(clean);
            try { localStorage.setItem(CUSTOM_TIERS_KEY, JSON.stringify(custom)); } catch {}
        }
        return clean;
    }
    function syncMmoTierSelect(mi) {
        const sel = $('#tts-mmo-tier-sel');
        const customRow = $('#tts-mmo-tier-custom-row');
        const customIn = $('#tts-mmo-tier');
        if (!sel) return;
        const tiers = getAllMmoTiers();
        const cur = String(mi.tier || '').trim().toUpperCase();
        const isCustom = !!mi._tierCustom || (cur !== '' && !tiers.includes(cur));
        const selVal = isCustom ? '__CUSTOM__' : cur;
        sel.innerHTML = `<option value="" ${selVal === '' ? 'selected' : ''}>None</option>`
            + tiers.map(t => `<option value="${esc(t)}" ${selVal === t ? 'selected' : ''}>${esc(t)}</option>`).join('')
            + `<option value="__CUSTOM__" ${selVal === '__CUSTOM__' ? 'selected' : ''}>+ Custom Tier…</option>`;
        if (customRow) customRow.hidden = !isCustom;
        if (customIn && document.activeElement !== customIn) customIn.value = mi.tier || '';
    }

    const MMO_CAST_MODES = ['RIGHT_CLICK', 'SHIFT_RIGHT_CLICK', 'LEFT_CLICK', 'SHIFT_LEFT_CLICK', 'ATTACK', 'ON_HIT', 'SNEAK'];
    const CUSTOM_SKILLS_KEY = 'kaizer_tt_custom_skills_v1';
    function getPluginSkills(pluginKey) {
        const pk = String(pluginKey || 'mmoitems').toLowerCase();
        const rp = RPG_PLUGINS[pk] || RPG_PLUGINS.mmoitems;
        const builtins = Array.isArray(rp.skills) ? rp.skills : MYTHICLIB_REAL_SKILLS;
        let custom = [];
        try {
            const raw = localStorage.getItem(CUSTOM_SKILLS_KEY);
            const map = raw ? JSON.parse(raw) : {};
            if (map && Array.isArray(map[pk])) custom = map[pk];
        } catch {}
        const seen = new Set();
        const out = [];
        for (const s of builtins.concat(custom)) {
            const clean = String(s || '').trim();
            if (clean && !seen.has(clean)) { seen.add(clean); out.push(clean); }
        }
        return { builtins, custom: custom.filter(s => s && !builtins.includes(s)), all: out };
    }
    function saveCustomPluginSkill(pluginKey, skillId) {
        const pk = String(pluginKey || 'mmoitems').toLowerCase();
        const rp = RPG_PLUGINS[pk] || RPG_PLUGINS.mmoitems;
        const rawClean = String(skillId || '').trim().replace(/\s+/g, '_');
        const clean = (pk === 'mmoitems' || pk === 'myitems' || pk === 'executableitems')
            ? rawClean.toUpperCase().replace(/[^A-Z0-9_\-]/g, '_')
            : rawClean.replace(/[^A-Za-z0-9_\-]/g, '_');
        if (!clean || (Array.isArray(rp.skills) && rp.skills.includes(clean))) return clean;
        let map = {};
        try { const raw = localStorage.getItem(CUSTOM_SKILLS_KEY); if (raw) map = JSON.parse(raw) || {}; } catch {}
        if (!Array.isArray(map[pk])) map[pk] = [];
        if (!map[pk].includes(clean)) {
            map[pk].push(clean);
            try { localStorage.setItem(CUSTOM_SKILLS_KEY, JSON.stringify(map)); } catch {}
        }
        return clean;
    }
    function addCardForMmoAbility(d, abNum) { state.selectedBlock = insertAbilityCard(d, abNum); }

    function renderMmoAbilitiesList(mi, force) {
        const wrap = $('#tts-mmo-ab-cards');
        if (!wrap) return;
        const rp = getRpgPluginMeta(mi);
        const triggers = rp.triggers || MMO_CAST_MODES;
        const list = Array.isArray(mi.abilities) ? mi.abilities : [];
        if ($('#tts-mmo-ab-count')) $('#tts-mmo-ab-count').textContent = String(list.length);
        const toggleBtn = $('#tts-mmo-ab-toggle-all');
        if (toggleBtn) {
            const anyOpen = list.some(a => !a._collapsed);
            toggleBtn.textContent = anyOpen ? 'Collapse All' : 'Expand All';
            toggleBtn.hidden = list.length <= 1;
        }
        const addAbBtn = $('#tts-mmo-ab-add');
        if (addAbBtn) {
            const full = list.length >= triggers.length;
            addAbBtn.disabled = full;
            addAbBtn.title = full ? `All ${triggers.length} ${rp.label} triggers are already in use` : `Add a ${rp.label} ability + Ability Card`;
        }
        if (!force && document.activeElement && wrap.contains(document.activeElement)) return;
        if (!list.length) {
            wrap.innerHTML = `<div style="font-size:10.5px;color:var(--ink-dim);padding:2px 0">No abilities yet. Click <b>+ Add Ability</b> to add a ${esc(rp.label)} skill &amp; card.</div>`;
            return;
        }
        const pluginKey = String(mi.plugin || 'mmoitems').toLowerCase();
        const skillPool = getPluginSkills(pluginKey);
        wrap.innerHTML = list.map((ab, idx) => {
            const curType = String(ab.type || '').trim();
            const isCustom = !!ab._custom || (curType !== '' && !skillPool.all.includes(curType));
            const selVal = isCustom ? '__CUSTOM__' : curType;
            const summaryName = curType || 'Unset';
            const usedByOthers = new Set(list.filter((_, j) => j !== idx).map(a => String(a.mode || triggers[0])));
            const curMode = String(ab.mode || triggers[0]);
            const modeOpts = triggers.includes(curMode) ? triggers : [curMode, ...triggers];
            const customOptGroup = skillPool.custom.length
                ? `<optgroup label="Saved Custom (${skillPool.custom.length})">${skillPool.custom.map(t => `<option value="${esc(t)}" ${selVal === t ? 'selected' : ''}>${esc(t)}</option>`).join('')}</optgroup>`
                : '';
            const builtinOptGroup = `<optgroup label="${esc(rp.label)} Built-in (${skillPool.builtins.length})">${skillPool.builtins.map(t => `<option value="${esc(t)}" ${selVal === t ? 'selected' : ''}>${esc(t)}</option>`).join('')}</optgroup>`;
            return `
            <details class="tts-mmo-ab-card" data-abidx="${idx}" ${ab._collapsed ? '' : 'open'}>
                <summary>
                    <span class="tts-mmo-ab-title">
                        <strong>Ability ${idx + 1}</strong>
                        <span class="tts-mmo-ab-sub" title="MMO:ABILITY_${idx + 1}">· ${esc(summaryName)} (${esc(curMode.replace(/_/g, ' '))})</span>
                    </span>
                    <div style="display:flex;gap:4px;align-items:center;flex-shrink:0">
                        <button type="button" class="ghost-btn small" data-abcard="${idx}" style="height:20px;padding:0 6px;font-size:10px" title="Insert an Ability Card block on the tooltip for Ability ${idx + 1}">+ Card</button>
                        <button type="button" class="icon-btn small danger tts-ph-del" data-abdel="${idx}" title="Remove Ability ${idx + 1}">×</button>
                    </div>
                </summary>
                <div class="tts-mmo-ab-body">
                    <div class="tts-row-2">
                        <label class="tts-field"><span>Ability / Skill</span>
                            <select data-abk="typeSelect" data-abidx="${idx}">
                                <option value="" ${selVal === '' ? 'selected' : ''}>Select ${esc(rp.label)} skill…</option>
                                ${customOptGroup}
                                ${builtinOptGroup}
                                <option value="__CUSTOM__" ${selVal === '__CUSTOM__' ? 'selected' : ''}>+ Add Custom Skill…</option>
                            </select>
                        </label>
                        <label class="tts-field"><span>Trigger</span>
                            <select data-abk="mode" data-abidx="${idx}">
                                ${modeOpts.map(m => {
                                    const taken = usedByOthers.has(m);
                                    return `<option value="${esc(m)}" ${curMode === m ? 'selected' : ''} ${taken ? 'disabled' : ''}>${esc(m)}${taken ? ' (Used)' : ''}</option>`;
                                }).join('')}
                            </select>
                        </label>
                    </div>
                    ${isCustom ? `<div class="tts-field"><span>Custom ${esc(rp.label)} / MythicMobs Skill ID</span><div style="display:flex;gap:4px"><input type="text" data-abk="type" data-abidx="${idx}" value="${esc(curType)}" placeholder="e.g. SPIRIT_TALON" style="flex:1" /><button type="button" class="ghost-btn small" data-absave="${idx}" title="Save custom skill ID to ${esc(rp.label)} dropdown">Save</button></div></div>` : ''}
                    <div class="tts-row-3">
                        <label class="tts-field"><span>CD (s)</span><input type="number" data-abk="cooldown" data-abidx="${idx}" step="0.5" value="${esc(ab.cooldown ?? '')}" placeholder="16" /></label>
                        <label class="tts-field"><span>Mana</span><input type="number" data-abk="mana" data-abidx="${idx}" step="1" value="${esc(ab.mana ?? '')}" placeholder="40" /></label>
                        <label class="tts-field"><span>Dmg</span><input type="number" data-abk="damage" data-abidx="${idx}" step="0.5" value="${esc(ab.damage ?? '')}" placeholder="22" /></label>
                    </div>
                </div>
            </details>`;
        }).join('');
    }

    function renderThemes() {
        $('#tts-theme-grid').innerHTML = THEMES.map(t => `
            <button class="tts-theme-card" data-theme="${t.id}">
                <span class="tts-swatch" style="background:${t.bg};border-color:${t.accent}"></span>
                <span>${esc(t.name)}</span>
            </button>`).join('');
    }

    const STYLE_DB_NAME = 'kaizer_tt_styles_db';
    const STYLE_STORE = 'styles';
    function openStyleDb() {
        return new Promise((resolve, reject) => {
            try {
                const req = indexedDB.open(STYLE_DB_NAME, 1);
                req.onupgradeneeded = () => {
                    const db = req.result;
                    if (!db.objectStoreNames.contains(STYLE_STORE)) db.createObjectStore(STYLE_STORE, { keyPath: 'id' });
                };
                req.onsuccess = () => resolve(req.result);
                req.onerror = () => reject(req.error);
            } catch (e) { reject(e); }
        });
    }
    async function loadImportedStyles() {
        try {
            const db = await openStyleDb();
            const items = await new Promise((resolve) => {
                const tx = db.transaction(STYLE_STORE, 'readonly');
                const req = tx.objectStore(STYLE_STORE).getAll();
                req.onsuccess = () => resolve(Array.isArray(req.result) ? req.result : []);
                req.onerror = () => resolve([]);
            });
            state.importedStyles = items;
            renderImportedStyles();
        } catch {}
    }
    async function saveImportedStylesToDb(list) {
        try {
            const db = await openStyleDb();
            await new Promise((resolve) => {
                const tx = db.transaction(STYLE_STORE, 'readwrite');
                const st = tx.objectStore(STYLE_STORE);
                st.clear();
                for (const item of list) st.put(item);
                tx.oncomplete = () => resolve();
                tx.onerror = () => resolve();
            });
        } catch {}
    }

    function parseStyleMcmeta(text) {
        try {
            const j = JSON.parse(text);
            const sc = j && j.gui && j.gui.scaling;
            const an = j && j.animation;
            let border = 0;
            if (sc && sc.border != null) {
                if (typeof sc.border === 'number') border = sc.border;
                else if (typeof sc.border === 'object') {
                    border = Math.max(Number(sc.border.left) || 0, Number(sc.border.right) || 0, Number(sc.border.top) || 0, Number(sc.border.bottom) || 0);
                }
            }
            return {
                frameW: sc && Number(sc.width) ? Number(sc.width) : 0,
                frameH: sc && Number(sc.height) ? Number(sc.height) : 0,
                border: border || 0,
                frameTime: an && Number(an.frametime) ? Number(an.frametime) : 0,
            };
        } catch { return {}; }
    }

    function blobToDataUrl(blob) {
        return new Promise((resolve, reject) => {
            const r = new FileReader();
            r.onload = () => resolve(String(r.result || ''));
            r.onerror = () => reject(r.error);
            r.readAsDataURL(blob);
        });
    }

    function probeImageDims(dataUrl) {
        return new Promise((resolve) => {
            const im = new Image();
            im.onload = () => resolve({ w: im.naturalWidth || im.width || 0, h: im.naturalHeight || im.height || 0 });
            im.onerror = () => resolve({ w: 0, h: 0 });
            im.src = dataUrl;
        });
    }

    function applyImportedStyleToDoc(st) {
        if (!st) return;
        const d = doc();
        pushUndo();
        d.box.panelPreset = 'none';
        d.box.bgPixelDoc = null;
        d.box.importedStyleId = st.id;
        d.box.bgDataUrl = st.bgDataUrl || '';
        d.box.bgMeta = st.bgMeta || null;
        d.box.frameDataUrl = st.frameDataUrl || '';
        d.box.frameMeta = st.frameMeta || null;
        const bdr = (st.frameMeta && st.frameMeta.border) || (st.bgMeta && st.bgMeta.border) || 10;
        d.box.sliceBorder = Math.max(2, Math.min(48, Number(bdr) || 10));
        if ((d.box.pad || 8) < 10 && st.frameDataUrl) d.box.pad = 12;
        persistLocal(); syncDocMetaAndBox(); drawStage();
        toast(`Applied imported style "${st.name}"`, 'ok');
    }

    async function importTooltipStylePackFiles(fileList) {
        const files = Array.from(fileList || []).filter(Boolean);
        if (!files.length) return;
        if (!window.GS || !window.GS.Items || !window.GS.Items.zipEntries) {
            toast('ZIP reader unavailable', 'err');
            return;
        }
        const discovered = [];
        for (const f of files) {
            try {
                const entries = await window.GS.Items.zipEntries(f);
                const mcmetaMap = new Map();
                for (const e of entries) {
                    const norm = String(e.name || '').replace(/\\/g, '/');
                    if (norm.toLowerCase().endsWith('.png.mcmeta')) {
                        mcmetaMap.set(norm.toLowerCase(), e);
                    }
                }
                const byKey = new Map();
                const scorePath = (p) => {
                    const low = p.toLowerCase();
                    if (low.includes('/textures/gui/sprites/tooltip/')) return 3;
                    if (low.includes('/textures/tooltip/')) return 2;
                    return 1;
                };
                for (const e of entries) {
                    const norm = String(e.name || '').replace(/\\/g, '/');
                    const low = norm.toLowerCase();
                    if (!low.endsWith('.png') || low.includes('__macosx/')) continue;
                    let baseName = '', kind = '';
                    let m = norm.match(/(?:^|\/)([a-zA-Z0-9_.-]+)_(background|frame)\.png$/i);
                    if (m) {
                        baseName = m[1];
                        kind = m[2].toLowerCase() === 'frame' ? 'frame' : 'bg';
                    } else if (/(?:^|\/)tooltips?\/(background|frame)\.png$/i.test(norm)) {
                        const m2 = norm.match(/(?:^|\/)(background|frame)\.png$/i);
                        baseName = f.name.replace(/\.zip$/i, '').replace(/[^a-zA-Z0-9_-]/g, '_');
                        kind = m2[1].toLowerCase() === 'frame' ? 'frame' : 'bg';
                    }
                    if (!baseName || !kind) continue;
                    // in a whole resource pack other pictures are called *_background.png too (menus, dialogs)
                    if (/(^|\/)assets\//.test(low) && !low.includes('tooltip')) continue;
                    const slug = baseName.toLowerCase().replace(/[^a-z0-9_-]/g, '_');
                    const sc = scorePath(norm);
                    let rec = byKey.get(slug);
                    if (!rec) { rec = { name: baseName, slug, bgScore: 0, frameScore: 0 }; byKey.set(slug, rec); }
                    if (kind === 'bg' && sc >= rec.bgScore) {
                        rec.bgEntry = e; rec.bgPath = norm; rec.bgScore = sc;
                    } else if (kind === 'frame' && sc >= rec.frameScore) {
                        rec.frameEntry = e; rec.framePath = norm; rec.frameScore = sc;
                    }
                }
                for (const rec of byKey.values()) {
                    let bgDataUrl = '', bgMeta = null, frameDataUrl = '', frameMeta = null;
                    if (rec.bgEntry) {
                        const blob = await rec.bgEntry.read();
                        bgDataUrl = await blobToDataUrl(blob);
                        const dims = await probeImageDims(bgDataUrl);
                        const mcEntry = mcmetaMap.get((rec.bgPath + '.mcmeta').toLowerCase());
                        const parsed = mcEntry ? parseStyleMcmeta(await (await mcEntry.read()).text()) : {};
                        const fw = parsed.frameW || dims.w;
                        const fh = parsed.frameH || (dims.h > dims.w && dims.w > 0 && dims.h % dims.w === 0 ? dims.w : dims.h);
                        bgMeta = { frameW: fw, frameH: fh, frameCount: Math.max(1, Math.floor(dims.h / Math.max(1, fh))), border: parsed.border || 9, frameTime: parsed.frameTime || 3 };
                    }
                    if (rec.frameEntry) {
                        const blob = await rec.frameEntry.read();
                        frameDataUrl = await blobToDataUrl(blob);
                        const dims = await probeImageDims(frameDataUrl);
                        const mcEntry = mcmetaMap.get((rec.framePath + '.mcmeta').toLowerCase());
                        const parsed = mcEntry ? parseStyleMcmeta(await (await mcEntry.read()).text()) : {};
                        const fw = parsed.frameW || dims.w;
                        const fh = parsed.frameH || (dims.h > dims.w && dims.w > 0 && dims.h % dims.w === 0 ? dims.w : dims.h);
                        frameMeta = { frameW: fw, frameH: fh, frameCount: Math.max(1, Math.floor(dims.h / Math.max(1, fh))), border: parsed.border || 10, frameTime: parsed.frameTime || 3 };
                    }
                    if (!bgDataUrl && !frameDataUrl) continue;
                    // Skip tiny 1x1 transparent placeholders like rpai:clear
                    if ((!bgMeta || bgMeta.frameW <= 2) && (!frameMeta || frameMeta.frameW <= 2)) continue;
                    const id = `${f.name.replace(/\.zip$/i, '').toLowerCase().replace(/[^a-z0-9_]/g, '_')}__${rec.slug}`;
                    discovered.push({
                        id,
                        name: rec.name.replace(/_/g, ' '),
                        slug: rec.slug,
                        pack: f.name,
                        bgDataUrl,
                        bgMeta,
                        frameDataUrl,
                        frameMeta,
                        animated: !!((bgMeta && bgMeta.frameCount > 1) || (frameMeta && frameMeta.frameCount > 1)),
                    });
                }
            } catch (err) {
                toast(`Could not read ${f.name}: ${err && err.message ? err.message : err}`, 'err');
            }
        }
        if (!discovered.length) {
            const cards = await readCards(files).catch(() => null);
            if (cards && cards.cards.length) {
                toast(`This pack has finished cards, no styles: pick the ones to open`, 'ok');
                openCardsDialog(cards);
                return;
            }
            toast('No tooltip *_background.png or *_frame.png styles found in ZIP', 'err');
            return;
        }
        const map = new Map(state.importedStyles.map(s => [s.id, s]));
        for (const st of discovered) map.set(st.id, st);
        state.importedStyles = Array.from(map.values());
        await saveImportedStylesToDb(state.importedStyles);
        renderImportedStyles();
        applyImportedStyleToDoc(discovered[0]);
        toast(`Imported ${discovered.length} tooltip style${discovered.length === 1 ? '' : 's'}!`, 'ok');
    }

    /* ---------- Finished cards out of a pack (tooltip_cards.js) ---------- */
    async function readPicture(blob) {
        const bmp = await createImageBitmap(blob, { premultiplyAlpha: 'none' });
        const c = document.createElement('canvas');
        c.width = bmp.width; c.height = bmp.height;
        const g = c.getContext('2d', { willReadFrequently: true });
        g.drawImage(bmp, 0, 0);
        bmp.close();
        return g.getImageData(0, 0, c.width, c.height);
    }

    /** fileList: .zip and .json files, or a whole folder (with the .zip files in it) */
    async function readCards(fileList) {
        const files = [], notes = [];
        const add = (name, size, blob) => files.push({ name, size, text: async () => (await blob()).text(), picture: async () => readPicture(await blob()) });
        const addZip = async (f, name, depth) => {
            try {
                for (const e of await window.GS.Items.zipEntries(f)) {
                    if (e.name.endsWith('/')) continue;
                    if (/\.zip$/i.test(e.name) && depth < 1) await addZip(await e.read(), `${name}/${e.name}`, depth + 1);
                    else if (/\.(json|png)$/i.test(e.name)) add(`${name}/${e.name}`, 0, e.read);
                }
            } catch (err) { notes.push(`${name}: ${errText(err)}`); }
        };
        // packs before loose files: a folder often holds an old unpacked copy of its .zip
        const list = Array.from(fileList || []).sort((a, b) => /\.zip$/i.test(b.name) - /\.zip$/i.test(a.name));
        for (const f of list) {
            const name = f.webkitRelativePath || f.name;
            if (/\.zip$/i.test(name)) { if (f.size < 1e9 && !/(^|\/)(cache|client_packs)\//i.test(name)) await addZip(f, name, 0); } else if (/\.(json|png)$/i.test(name)) add(name, f.size, async () => f);
        }
        const res = await window.KzTooltipCards.read(files);
        return { cards: res.cards, notes: notes.concat(res.notes) };
    }

    const cardsDialog = { cards: [], picked: new Set(), run: 0 };
    function cardCanvas(card) {
        const c = document.createElement('canvas');
        c.width = card.width * card.scale; c.height = card.height * card.scale;
        c.getContext('2d').putImageData(new ImageData(card.data, c.width, c.height), 0, 0);
        return c;
    }

    function openCardsDialog(res) {
        cardsDialog.run++;
        cardsDialog.cards = (res && res.cards) || [];
        cardsDialog.picked = new Set(cardsDialog.cards.length === 1 ? [0] : []);
        renderCardsDialog(res ? res.notes : [], !res);
        $('#tts-cards-modal').hidden = false;
    }

    function renderCardsDialog(notes, first) {
        const { cards } = cardsDialog, grid = $('#tts-cards-grid');
        $('#tts-cards-help').hidden = cards.length > 0;
        $('#tts-cards-msg').textContent = first || cards.length ? '' : 'No finished tooltip cards were found in what you picked.';
        $('#tts-cards-notes').innerHTML = (notes || []).slice(0, 8).map(n => `<li>${esc(n)}</li>`).join('');
        grid.hidden = !cards.length;
        grid.innerHTML = cards.map((c, i) => {
            const live = c.blocks.length;
            return `<button class="tts-tpl-card" data-card="${i}" aria-pressed="false">
                <div class="tts-tpl-thumb">${live ? `<span class="tts-tpl-tag live">${live} LIVE</span>` : ''}</div>
                <div class="tts-tpl-meta"><strong>${esc(c.name)}</strong><span>${c.width}×${c.height} px${live ? ` · ${live} live value${live === 1 ? '' : 's'}` : ''}</span></div>
            </button>`;
        }).join('');
        $$('.tts-tpl-thumb', grid).forEach((slot, i) => slot.prepend(cardCanvas(cards[i])));
        refreshCardsPicked();
    }

    function refreshCardsPicked() {
        const { cards, picked } = cardsDialog;
        $$('[data-card]', $('#tts-cards-grid')).forEach((el, i) => { el.classList.toggle('picked', picked.has(i)); el.setAttribute('aria-pressed', String(picked.has(i))); });
        const all = $('#tts-cards-all'), go = $('#tts-cards-go');
        all.hidden = cards.length < 2;
        all.textContent = picked.size === cards.length ? 'Select none' : 'Select all';
        go.hidden = !cards.length;
        go.disabled = !picked.size;
        go.textContent = picked.size > 1 ? `Import ${picked.size} cards` : 'Import card';
    }

    async function pickCards(fileList) {
        if (!fileList || !fileList.length) return;
        const run = ++cardsDialog.run;
        $('#tts-cards-msg').textContent = 'Reading the pack…';
        try {
            const res = await readCards(fileList);
            if (run === cardsDialog.run && !$('#tts-cards-modal').hidden) openCardsDialog(res);
        } catch (err) { if (run === cardsDialog.run) $('#tts-cards-msg').textContent = `Could not read it: ${errText(err)}`; }
    }

    function importPickedCards() {
        const list = cardsDialog.cards.filter((_, i) => cardsDialog.picked.has(i));
        if (!list.length) return;
        const ids = new Set(state.docs.map(d => d.id));
        for (const c of list) {
            const d = window.KzTooltipCards.toTooltip(c, cardCanvas(c).toDataURL('image/png'));
            for (let n = 2; ids.has(d.id); n++) d.id = `${c.id}_${n}`;
            ids.add(d.id);
            addDoc(d, null, true);
        }
        $('#tts-cards-modal').hidden = true;
        cardsDialog.cards = [];
        toast(`Imported ${list.length === 1 ? `"${doc().name}"` : `${list.length} cards`} - press Ctrl+S to save`, 'ok');
    }

    function renderImportedStyles() {
        const wrap = $('#tts-imported-styles-wrap');
        const grid = $('#tts-imported-styles');
        const cnt = $('#tts-imp-styles-count');
        if (!wrap || !grid) return;
        const list = state.importedStyles || [];
        if (cnt) cnt.textContent = String(list.length);
        wrap.hidden = list.length === 0;
        if (!list.length) { grid.innerHTML = ''; return; }
        const activeId = doc() && doc().box && doc().box.importedStyleId;
        grid.innerHTML = list.map((st, idx) => `
            <div class="tts-imp-style-tile ${activeId === st.id ? 'active' : ''}" data-impstyle="${idx}" title="${esc(st.name)} (${esc(st.pack || 'imported')})">
                ${st.animated ? '<span class="tts-imp-style-anim">ANIM</span>' : ''}
                <button type="button" class="tts-imp-style-del" data-impstyledel="${idx}" title="Remove">×</button>
                <canvas width="56" height="40"></canvas>
                <span>${esc(st.name)}</span>
            </div>`).join('');
        $$('.tts-imp-style-tile', grid).forEach((tile, idx) => {
            const st = list[idx];
            const cv = tile.querySelector('canvas');
            const gx = cv.getContext('2d');
            gx.imageSmoothingEnabled = false;
            const drawThumb = () => {
                gx.clearRect(0, 0, 56, 40);
                if (st.bgDataUrl) {
                    const im = getLoadedImage(st.bgDataUrl);
                    if (im) drawNineSliceSpriteLayer(gx, im, st.bgMeta, 0, 0, 56, 40, 10, 0, true);
                }
                if (st.frameDataUrl) {
                    const im = getLoadedImage(st.frameDataUrl);
                    if (im) drawNineSliceSpriteLayer(gx, im, st.frameMeta, 0, 0, 56, 40, 10, 0, true);
                }
            };
            drawThumb();
            if (st.bgDataUrl && !getLoadedImage(st.bgDataUrl)) {
                const im = state.imgCache.get(st.bgDataUrl);
                if (im) im.addEventListener('load', drawThumb, { once: true });
            }
            if (st.frameDataUrl && !getLoadedImage(st.frameDataUrl)) {
                const im = state.imgCache.get(st.frameDataUrl);
                if (im) im.addEventListener('load', drawThumb, { once: true });
            }
        });
    }

    function refreshPanelPresetsAndPreview() {
        const d = doc();
        if (!d) return;
        const wrap = $('#tts-panel-presets');
        if (wrap) {
            const activePreset = (d.box.bgDataUrl || d.box.frameDataUrl) ? '' : (d.box.panelPreset || 'none');
            wrap.innerHTML = PANEL_PRESETS.map(p => `<button class="tts-panel-tile ${activePreset === p.id ? 'active' : ''}" data-panelpreset="${p.id}" title="${esc(p.name)}"><canvas width="32" height="32"></canvas></button>`).join('');
            $$('.tts-panel-tile', wrap).forEach((btn, idx) => {
                const cv = btn.querySelector('canvas');
                const src = renderPanelPresetCanvas(PANEL_PRESETS[idx].id, d.box, 32);
                const gx = cv.getContext('2d');
                gx.imageSmoothingEnabled = false;
                gx.clearRect(0, 0, 32, 32);
                gx.drawImage(src, 0, 0);
            });
        }
        renderImportedStyles();
        const prev = $('#tts-bg-prev');
        if (prev) {
            const gx = prev.getContext('2d');
            gx.imageSmoothingEnabled = false;
            gx.clearRect(0, 0, prev.width, prev.height);
            drawCardBackdrop(gx, d.box, prev.width, prev.height, true);
            drawCardFrameOverlay(gx, d.box, prev.width, prev.height, true);
        }
        const clr = $('#tts-bg-clear');
        if (clr) clr.hidden = !(d.box.bgDataUrl || d.box.frameDataUrl || (d.box.panelPreset && d.box.panelPreset !== 'none'));
    }

    function stitchPixelStudioFrames(result, fallbackBorder) {
        return new Promise((resolve) => {
            if (typeof result === 'string') {
                resolve({ dataUrl: result, meta: null, frameCount: result ? 1 : 0, fps: 8 });
                return;
            }
            const rawFrames = (result && Array.isArray(result.frames) && result.frames.length)
                ? result.frames.filter(f => typeof f === 'string' && f.startsWith('data:'))
                : [];
            const single = (result && result.data) || rawFrames[0] || '';
            const fps = Math.max(1, Math.min(20, Number(result && result.fps) || 8));
            if (rawFrames.length <= 1) {
                resolve({ dataUrl: single, meta: null, frameCount: single ? 1 : 0, fps });
                return;
            }
            const frameTime = Math.max(1, Math.round(20 / fps));
            const imgs = new Array(rawFrames.length);
            let done = 0;
            const finish = () => {
                const valid = imgs.filter(Boolean);
                if (valid.length <= 1) {
                    resolve({ dataUrl: single, meta: null, frameCount: single ? 1 : 0, fps });
                    return;
                }
                const fw = Math.max(1, Number(result && result.w) || valid[0].naturalWidth || valid[0].width || 48);
                const fh = Math.max(1, Number(result && result.h) || valid[0].naturalHeight || valid[0].height || 48);
                const sc = document.createElement('canvas');
                sc.width = fw;
                sc.height = fh * valid.length;
                const sctx = sc.getContext('2d');
                sctx.imageSmoothingEnabled = false;
                for (let i = 0; i < valid.length; i++) {
                    sctx.drawImage(valid[i], 0, i * fh, fw, fh);
                }
                const stripUrl = sc.toDataURL('image/png');
                getLoadedImage(stripUrl);
                resolve({
                    dataUrl: stripUrl,
                    meta: {
                        frameW: fw,
                        frameH: fh,
                        frames: valid.length,
                        frameTime,
                        fps,
                        border: Math.max(2, Math.min(48, Number(fallbackBorder) || 6)),
                        fromPixelStudio: true,
                    },
                    frameCount: valid.length,
                    fps,
                });
            };
            rawFrames.forEach((url, idx) => {
                const im = new Image();
                im.onload = () => { imgs[idx] = im; if (++done === rawFrames.length) finish(); };
                im.onerror = () => { if (++done === rawFrames.length) finish(); };
                im.src = url;
            });
        });
    }

    function openPixelStudioForBackground() {
        if (!window.KzPixelStudio) { toast('Pixel Studio unavailable', 'err'); return; }
        const d = doc();
        const sz = 48;
        let initUrl = '';
        if (typeof d.box.bgDataUrl === 'string' && d.box.bgDataUrl.startsWith('data:')) {
            initUrl = d.box.bgDataUrl;
        } else {
            const tmp = document.createElement('canvas');
            tmp.width = sz; tmp.height = sz;
            drawCardBackdrop(tmp.getContext('2d'), d.box, sz, sz);
            initUrl = tmp.toDataURL('image/png');
        }
        window.KzPixelStudio.open({
            title: `Tooltip Frame / Background — ${d.name || d.id}`,
            saveLabel: 'Use as Tooltip Frame',
            name: `${d.id || 'tooltip'}_frame`,
            w: sz,
            h: sz,
            image: d.box.bgPixelDoc ? undefined : initUrl,
            doc: d.box.bgPixelDoc || undefined,
            onSave: async (result) => {
                const stitched = await stitchPixelStudioFrames(result, d.box.sliceBorder);
                if (!stitched.dataUrl) { toast('Pixel Studio returned an empty image', 'err'); return; }
                pushUndo();
                d.box.bgDataUrl = stitched.dataUrl;
                d.box.bgMeta = stitched.meta;
                d.box.frameDataUrl = '';
                d.box.frameMeta = null;
                d.box.importedStyleId = '';
                d.box.panelPreset = 'none';
                if (result && result.doc) d.box.bgPixelDoc = result.doc;
                persistLocal(); renderAll();
                toast(stitched.frameCount > 1
                    ? `Updated animated tooltip frame (${stitched.frameCount} frames @ ${stitched.fps} FPS)`
                    : 'Updated tooltip background from Pixel Studio', 'ok');
            },
        });
    }

    let tplCatFilter = 'all';
    function openTemplatesModal() {
        $('#tts-tpl-modal').hidden = false;
        if ($('#tts-tpl-search')) $('#tts-tpl-search').value = '';
        renderTemplatesGrid('');
        if ($('#tts-tpl-search')) $('#tts-tpl-search').focus();
    }

    function renderTemplatesGrid(q) {
        const grid = $('#tts-tpl-grid');
        if (!grid) return;
        const low = String(q || '').trim().toLowerCase();
        const items = TEMPLATES.filter(t => {
            if (tplCatFilter !== 'all' && t.cat !== tplCatFilter) return false;
            if (!low) return true;
            return t.name.toLowerCase().includes(low) || t.desc.toLowerCase().includes(low) || t.tag.toLowerCase().includes(low) || t.cat.includes(low);
        });
        if (!items.length) {
            grid.innerHTML = '<div style="grid-column:1/-1;padding:24px;text-align:center;color:var(--ink-dim)">No templates matching your filter.</div>';
            return;
        }
        grid.innerHTML = items.map(t => {
            const tagCls = t.cat === 'freeform' ? 'free' : (t.cat === 'mmo' ? 'live' : (t.cat === 'papi' ? 'papi' : ''));
            return `<button class="tts-tpl-card" data-loadtpl="${t.key}">
                <div class="tts-tpl-thumb" data-tplthumb="${t.key}">
                    <span class="tts-tpl-tag ${tagCls}">${esc(t.tag)}</span>
                </div>
                <div class="tts-tpl-meta">
                    <strong>${esc(t.icon)} ${esc(t.name)}</strong>
                    <span>${esc(t.desc)}</span>
                </div>
            </button>`;
        }).join('');
        // Live-render crisp miniature card preview inside each gallery tile
        $$('[data-tplthumb]', grid).forEach((slot) => {
            const key = slot.dataset.tplthumb;
            const sample = makeTemplate(key);
            sample.box.resScale = 1; // Fast 1x crisp preview for thumbnail gallery
            const rendered = renderTooltipCard(sample, false);
            slot.prepend(rendered.canvas);
        });
    }

    function renderAll() {
        renderDocTabs();
        refreshSaveState();
        syncDocMetaAndBox();
        renderBlockList();
        renderBlockInspector();
        drawStage();
    }

    /* ---------- Unified Assets Library (Vanilla Minecraft GS.Items + Plugin Packs GS.CustomAssets) ---------- */
    async function refreshAssetsBadge() {
        const vCnt = (window.GS && window.GS.Items) ? window.GS.Items.count() : 0;
        let cCnt = 0;
        if (window.GS && window.GS.CustomAssets) {
            const st = await window.GS.CustomAssets.ensureLoaded(false);
            cCnt = (st && st.items ? st.items.length : 0);
        }
        if ($('#tts-asset-count')) $('#tts-asset-count').textContent = vCnt + cCnt;
    }

    async function openAssetsModal(pickMode, targetBlock, initialTab) {
        state.assetPickMode = pickMode || 'icon';
        state.pendingIconTarget = targetBlock || doc().blocks.find(b => b.type === 'header') || null;
        if (initialTab) {
            const mappedTab = initialTab === 'v_items' ? 'mc_combat' : (initialTab === 'v_blocks' ? 'mc_building' : initialTab);
            state.assetTab = mappedTab;
            $$('#tts-assets-tabs button').forEach(x => x.classList.toggle('active', x.dataset.atab === mappedTab));
        }
        $('#tts-assets-modal').hidden = false;
        $('#tts-assets-search').value = '';
        await renderAssetsModal('');
        $('#tts-assets-search').focus();
    }

    const MC_CREATIVE_TABS = [
        { id: 'mc_combat',      label: 'Combat',        badge: 'COMBAT' },
        { id: 'mc_tools',       label: 'Tools',         badge: 'TOOL' },
        { id: 'mc_food',        label: 'Food',          badge: 'FOOD' },
        { id: 'mc_ingredients', label: 'Ingredients',   badge: 'ITEM' },
        { id: 'mc_building',    label: 'Building',      badge: 'BLOCK' },
        { id: 'mc_nature',      label: 'Nature',        badge: 'NATURE' },
        { id: 'mc_functional',  label: 'Functional',    badge: 'FUNC' },
        { id: 'mc_eggs',        label: 'Spawn Eggs',    badge: 'EGG' },
    ];
    function classifyVanillaAsset(rawId, isBlock) {
        const n = String(rawId || '').toLowerCase();
        if (n.endsWith('_spawn_egg')) return 'mc_eggs';
        if (/(^|_)(sword|bow|crossbow|trident|mace|spear|shield|helmet|chestplate|leggings|boots|horse_armor|wolf_armor|totem_of_undying|arrow|wind_charge|tnt|end_crystal|snowball|egg)$/.test(n)
            || n.endsWith('_harness')) return 'mc_combat';
        if (/(^|_)(pickaxe|axe|shovel|hoe|fishing_rod|flint_and_steel|shears|brush|spyglass|compass|clock|bucket|boat|raft|minecart|saddle|lead|name_tag|elytra|firework_rocket|goat_horn|bundle|written_book|writable_book|filled_map|map|bone_meal|fire_charge|ender_pearl|ender_eye)$/.test(n)
            || n.startsWith('music_disc_') || n.endsWith('_on_a_stick')) return 'mc_tools';
        if (/(^|_)(apple|bread|beef|porkchop|chicken|mutton|rabbit|cod|salmon|tropical_fish|pufferfish|potato|carrot|beetroot|melon_slice|berries|chorus_fruit|cookie|cake|pie|stew|soup|honey_bottle|potion|ominous_bottle|rotten_flesh|spider_eye|dried_kelp)$/.test(n)
            || n === 'milk_bucket' || n === 'cooked_beef' || n === 'steak') return 'mc_food';
        if (/(^|_)(redstone|repeater|comparator|piston|observer|hopper|dispenser|dropper|crafter|lever|button|pressure_plate|tripwire|daylight_detector|lightning_rod|target|note_block|jukebox|rail|lectern|bell|chest|barrel|shulker_box|furnace|smoker|crafting_table|loom|cartography_table|fletching_table|smithing_table|grindstone|stonecutter|anvil|enchanting_table|brewing_stand|cauldron|beacon|conduit|respawn_anchor|lodestone|composter|campfire|torch|lantern|candle|end_rod|chain|iron_bars|ladder|scaffolding|bed|banner|sign|item_frame|painting|armor_stand|decorated_pot|flower_pot|bookshelf|head|skull|vault|spawner|command_block|structure_block|barrier|light|jigsaw|bell)$/.test(n)
            || n.includes('redstone_') || n.endsWith('_rail') || n.includes('campfire') || n.endsWith('_bed') || n.endsWith('_banner') || n.endsWith('_sign')) return 'mc_functional';
        if (/(^|_)(ingot|nugget|diamond|emerald|coal|charcoal|quartz|shard|lapis_lazuli|scrap|dust|sugar|gunpowder|blaze_rod|blaze_powder|breeze_rod|heavy_core|nether_star|disc_fragment|shulker_shell|heart_of_the_sea|nautilus_shell|phantom_membrane|prismarine_crystals|resin_clump|resin_brick|scute|clay_ball|brick|flint|leather|rabbit_hide|rabbit_foot|feather|string|bone|slime_ball|magma_cream|ghast_tear|dragon_breath|glass_bottle|paper|book|experience_bottle|bowl|stick|wheat|cocoa_beans|honeycomb|dye|pottery_sherd|smithing_template|banner_pattern|trial_key|firework_star|ink_sac|popped_chorus_fruit)$/.test(n)
            || n.startsWith('raw_') || n.endsWith('_dye') || n.endsWith('_sherd') || n.endsWith('_template') || n.endsWith('_pattern')) return 'mc_ingredients';
        if (/(^|_)(grass|dirt|podzol|mycelium|farmland|sand|gravel|clay|snow|ice|leaves|sapling|propagule|azalea|moss|allium|tulip|poppy|dandelion|orchid|cornflower|lily|rose|peony|lilac|sunflower|eyeblossom|pitcher|torchflower|pink_petals|bush|cactus|sugar_cane|bamboo|kelp|seagrass|vine|lichen|roots|dripleaf|spore_blossom|mushroom|fungus|nylium|wart|shroomlight|coral|sea_pickle|sponge|cobweb|hay_block|pumpkin|melon|beehive|bee_nest|ore|ancient_debris|cluster|bud|dripstone|sculk|frogspawn|sniffer_egg|turtle_egg|dragon_egg|seeds|fern|bluet|daisy|wither_rose|wildflowers|leaf_litter|tall_grass|short_grass)$/.test(n)
            || n.endsWith('_ore') || n.endsWith('_sapling') || n.endsWith('_leaves') || n.endsWith('_seeds') || n.endsWith('_coral') || n.endsWith('_coral_fan')) return 'mc_nature';
        if (isBlock || /(^|_)(planks|log|wood|stem|hyphae|stone|cobblestone|bricks|deepslate|blackstone|basalt|granite|diorite|andesite|tuff|calcite|sandstone|prismarine|purpur|copper|concrete|terracotta|wool|carpet|glass|pane|stairs|slab|wall|fence|fence_gate|door|trapdoor|pillar|obsidian|bedrock|mud|netherrack|glowstone|block|grate|bulb|bars)$/.test(n)) return 'mc_building';
        return 'mc_ingredients';
    }
    function vanillaPriority(id) {
        const n = String(id || '').toLowerCase();
        if (n.startsWith('netherite_')) return 1;
        if (n.startsWith('diamond_')) return 2;
        if (n === 'mace' || n === 'trident' || n === 'bow' || n === 'crossbow' || n === 'shield' || n === 'elytra' || n === 'totem_of_undying') return 3;
        if (n.startsWith('golden_')) return 4;
        if (n.startsWith('iron_')) return 5;
        if (n.startsWith('copper_')) return 6;
        if (n.startsWith('stone_')) return 7;
        if (n.startsWith('wooden_') || n.startsWith('leather_')) return 8;
        return 20;
    }
    function prettyMcName(id) {
        return String(id || '').replace(/_/g, ' ').replace(/\b\w/g, c => c.toUpperCase());
    }

    function providerBadge(p) {
        if (p === 'itemsadder') return 'IA';
        if (p === 'craftengine') return 'CE';
        if (p === 'nexo') return 'Nexo';
        if (p === 'oraxen') return 'Oraxen';
        if (p === 'modelengine') return 'MEG';
        if (p === 'bettermodel') return 'BM';
        return 'Pack';
    }

    async function renderAssetsModal(q) {
        const srcBox = $('#tts-assets-sources');
        const grid = $('#tts-assets-grid');
        const vStatus = $('#tts-vanilla-status');
        const tab = state.assetTab || 'all';
        const rawQ = String(q || '').trim().toLowerCase();
        const normQ = rawQ.replace(/^minecraft:/, '').replace(/\s+/g, '_');

        // 1. Vanilla Minecraft Items & Blocks (GS.Items) grouped by Minecraft Creative tabs
        const hasItemsApi = !!(window.GS && window.GS.Items);
        const cat = hasItemsApi ? window.GS.Items.catalog() : { items: [], blocks: [] };
        const seenV = new Set();
        const vanillaAll = [];
        for (const n of cat.items) { if (!seenV.has(n)) { seenV.add(n); vanillaAll.push({ n, isBlock: false }); } }
        for (const n of cat.blocks) { if (!seenV.has(n)) { seenV.add(n); vanillaAll.push({ n, isBlock: true }); } }
        const vCount = vanillaAll.length;
        const vSource = hasItemsApi ? window.GS.Items.source() : '';

        // 2. Plugin Custom Assets (GS.CustomAssets)
        let sources = [], customAll = [];
        if (window.GS && window.GS.CustomAssets) {
            const st = await window.GS.CustomAssets.ensureLoaded(false);
            sources = st.sources || [];
            customAll = st.items || [];
        }
        if ($('#tts-asset-count')) $('#tts-asset-count').textContent = vCount + customAll.length;

        if (vStatus) {
            if (vCount > 0) {
                vStatus.innerHTML = `<strong>${vCount}</strong> Minecraft items &amp; blocks ready (${esc(vSource || 'loaded')}) · <strong>${customAll.length}</strong> plugin assets`;
            } else {
                vStatus.innerHTML = `Vanilla Minecraft items not downloaded yet (~40 MB, once) — shared with GUI Studio`;
            }
        }

        srcBox.innerHTML = sources.length
            ? sources.map(s => `<span class="tts-src-chip">${esc(s.label || s.kind || s.id)} (${s.itemCount || 0}) <button data-rmsrc="${esc(s.id)}" title="Remove source">×</button></span>`).join('')
            : '<span style="font-size:10.5px;color:var(--ink-dim)">No custom plugin packs imported yet. Click "+ Plugin Folder" or "+ Pack .zip" for ItemsAdder / CraftEngine / Nexo / Oraxen / MEG / BM.</span>';

        const buckets = {};
        for (const ct of MC_CREATIVE_TABS) buckets[ct.id] = [];
        for (const entry of vanillaAll) {
            if (normQ && !entry.n.includes(normQ)) continue;
            const cid = classifyVanillaAsset(entry.n, entry.isBlock);
            buckets[cid].push(entry);
        }
        for (const cid of Object.keys(buckets)) {
            buckets[cid].sort((a, b) => (vanillaPriority(a.n) - vanillaPriority(b.n)) || a.n.localeCompare(b.n));
        }

        const customHit = customAll.filter(it => !rawQ || String(it.id || '').toLowerCase().includes(rawQ) || String(it.name || '').toLowerCase().includes(rawQ));
        const customIa = customHit.filter(x => x.provider === 'itemsadder');
        const customCe = customHit.filter(x => x.provider === 'craftengine');
        const customNexo = customHit.filter(x => x.provider === 'nexo' || x.provider === 'oraxen');
        const customModels = customHit.filter(x => x.kind === 'custom_model' || x.provider === 'modelengine' || x.provider === 'bettermodel');
        const customItemsOnly = customHit.filter(x => x.kind !== 'custom_model' && x.provider !== 'modelengine' && x.provider !== 'bettermodel');

        // Update live count badges on category tabs
        const tabCounts = {
            all: vanillaAll.filter(e => !normQ || e.n.includes(normQ)).length + customHit.length,
            itemsadder: customIa.length,
            craftengine: customCe.length,
            nexo: customNexo.length,
            models: customModels.length,
        };
        for (const ct of MC_CREATIVE_TABS) tabCounts[ct.id] = buckets[ct.id].length;
        $$('#tts-assets-tabs button').forEach((btn) => {
            const k = btn.dataset.atab;
            if (!btn.dataset.baseLabel) btn.dataset.baseLabel = btn.textContent.trim();
            const cnt = tabCounts[k] || 0;
            btn.innerHTML = `${esc(btn.dataset.baseLabel)}${cnt > 0 ? `<em>${cnt}</em>` : ''}`;
        });

        const renderVanillaTile = (entry, badgeOverride) => {
            const n = entry.n;
            const u = window.GS.Items.url(n) || '';
            const badge = badgeOverride || (entry.isBlock ? 'BLOCK' : 'MC');
            return `<button class="tts-asset-tile" data-pickvanilla="${esc(n)}" title="${esc(prettyMcName(n))} (minecraft:${esc(n)})">
                <span class="tts-asset-badge">${esc(badge)}</span>
                ${u ? `<img src="${u}" alt="" loading="lazy" />` : '<div style="width:32px;height:32px;background:var(--s-3)"></div>'}
                <strong title="${esc(prettyMcName(n))}">${esc(prettyMcName(n))}</strong>
                <span title="minecraft:${esc(n)}">${esc(n)}</span>
            </button>`;
        };
        const renderCustomTile = (it) => {
            const u = (window.GS.CustomAssets && window.GS.CustomAssets.iconUrl(it.id)) || it.iconDataUrl || '';
            const badge = providerBadge(it.provider);
            return `<button class="tts-asset-tile" data-pickasset="${esc(it.id)}" title="${esc(it.id)} (${badge})">
                <span class="tts-asset-badge custom">${badge}</span>
                ${u ? `<img src="${u}" alt="" loading="lazy" />` : '<div style="width:32px;height:32px;background:var(--s-3)"></div>'}
                <strong title="${esc(it.name || it.id)}">${esc(it.name || it.id)}</strong>
                <span title="${esc(it.id)}">${esc(it.id)}</span>
            </button>`;
        };

        let html = '';
        const creativeDef = MC_CREATIVE_TABS.find(ct => ct.id === tab);
        if (creativeDef) {
            const list = buckets[tab] || [];
            if (list.length) {
                html += `<div class="tts-assets-sec-head">${esc(creativeDef.label)} <em>${list.length}</em></div>`
                    + list.slice(0, 320).map(e => renderVanillaTile(e, creativeDef.badge)).join('');
            } else {
                html = vCount
                    ? `<div style="grid-column:1/-1;padding:16px;text-align:center;color:var(--ink-dim)">No ${esc(creativeDef.label)} items matching "${esc(q)}".</div>`
                    : '<div style="grid-column:1/-1;padding:18px;text-align:center;color:var(--ink-dim)">Click <strong>Download Minecraft Assets</strong> above (~40 MB, once) or load a Minecraft <code>.jar</code> / resource pack <code>.zip</code>.</div>';
            }
        } else if (tab === 'itemsadder') {
            html = customIa.length
                ? `<div class="tts-assets-sec-head">ItemsAdder <em>${customIa.length}</em></div>` + customIa.slice(0, 240).map(renderCustomTile).join('')
                : '<div style="grid-column:1/-1;padding:16px;text-align:center;color:var(--ink-dim)">No ItemsAdder assets imported yet. Click "+ Plugin Folder" above.</div>';
        } else if (tab === 'craftengine') {
            html = customCe.length
                ? `<div class="tts-assets-sec-head">CraftEngine <em>${customCe.length}</em></div>` + customCe.slice(0, 240).map(renderCustomTile).join('')
                : '<div style="grid-column:1/-1;padding:16px;text-align:center;color:var(--ink-dim)">No CraftEngine assets imported yet. Click "+ Plugin Folder" above.</div>';
        } else if (tab === 'nexo') {
            html = customNexo.length
                ? `<div class="tts-assets-sec-head">Nexo / Oraxen <em>${customNexo.length}</em></div>` + customNexo.slice(0, 240).map(renderCustomTile).join('')
                : '<div style="grid-column:1/-1;padding:16px;text-align:center;color:var(--ink-dim)">No Nexo / Oraxen assets imported yet. Click "+ Plugin Folder" above.</div>';
        } else if (tab === 'models') {
            html = customModels.length
                ? `<div class="tts-assets-sec-head">3D Models (ModelEngine / BetterModel) <em>${customModels.length}</em></div>` + customModels.slice(0, 240).map(renderCustomTile).join('')
                : '<div style="grid-column:1/-1;padding:16px;text-align:center;color:var(--ink-dim)">No 3D models imported yet. Click "+ Plugin Folder" above.</div>';
        } else {
            // 'all' tab: show grouped Minecraft Creative sections + Server Packs cleanly!
            const perCatLimit = normQ ? 80 : 28;
            for (const ct of MC_CREATIVE_TABS) {
                const list = buckets[ct.id];
                if (list && list.length) {
                    html += `<div class="tts-assets-sec-head">${esc(ct.label)} <em>${list.length}</em></div>`
                        + list.slice(0, perCatLimit).map(e => renderVanillaTile(e, ct.badge)).join('');
                }
            }
            if (customItemsOnly.length) html += `<div class="tts-assets-sec-head">Plugin Custom Items <em>${customItemsOnly.length}</em></div>` + customItemsOnly.slice(0, 120).map(renderCustomTile).join('');
            if (customModels.length) html += `<div class="tts-assets-sec-head">3D Models (MEG / BM) <em>${customModels.length}</em></div>` + customModels.slice(0, 60).map(renderCustomTile).join('');
            if (!html) {
                html = '<div style="grid-column:1/-1;padding:18px;text-align:center;color:var(--ink-dim)">No assets loaded or matching your search. Click <strong>Download Minecraft Assets</strong> for vanilla items &amp; blocks, or <strong>+ Plugin Folder</strong> for server packs.</div>';
            }
        }
        grid.innerHTML = html;
    }

    async function downloadVanillaInModal() {
        if (!window.GS || !window.GS.Items) { toast('Vanilla asset loader unavailable', 'err'); return; }
        const prog = $('#tts-mc-prog'), bar = $('#tts-mc-bar'), msg = $('#tts-mc-msg'), btn = $('#tts-mc-download');
        if (prog) prog.hidden = false;
        if (btn) btn.disabled = true;
        if (bar) bar.style.width = '5%';
        if (msg) msg.textContent = 'Starting download from Mojang…';
        try {
            const res = await window.GS.Items.downloadVanilla((t) => {
                if (msg) msg.textContent = t;
                const m = /(\d+)%/.exec(t);
                if (m && bar) bar.style.width = m[1] + '%';
            });
            if (bar) bar.style.width = '100%';
            if (prog) prog.hidden = true;
            toast(`Minecraft ${res.version}: ${res.n} items & blocks ready`, 'ok');
            await renderAssetsModal($('#tts-assets-search').value);
            renderAll();
        } catch (err) {
            if (msg) msg.textContent = 'Download failed: ' + (err && err.message ? err.message : err);
            toast('Could not download Minecraft assets', 'err');
        } finally {
            if (btn) btn.disabled = false;
        }
    }

    async function importSharedAssets(isFolder) {
        if (!tauriInvoke) { toast('Desktop app required', 'err'); return; }
        try {
            const res = await tauriInvoke('custom_assets_pick_and_import', { folder: isFolder, sourceHint: null });
            if (!res || res.cancelled) return;
            await window.GS.CustomAssets.refresh();
            await renderAssetsModal($('#tts-assets-search').value);
            toast(`Imported ${(res.importedCount || res.itemCount || 0)} custom asset(s) to shared library`, 'ok');
        } catch (err) {
            toast(`Asset import failed: ${err}`, 'err');
        }
    }

    function openPixelStudioForBlockFrame(b) {
        if (!window.KzPixelStudio) { toast('Pixel Studio unavailable', 'err'); return; }
        const d = doc();
        const tintBox = {
            bg: b.bgColor || d.box.card,
            rim: b.borderColor || b.edgeColor || d.box.rim,
            accent: b.edgeColor || b.borderColor || d.box.accent,
        };
        const initUrl = (typeof b.frameDataUrl === 'string' && b.frameDataUrl.startsWith('data:'))
            ? b.frameDataUrl
            : renderPanelPresetCanvas(b.panelPreset && b.panelPreset !== 'none' ? b.panelPreset : 'ore_bevel', tintBox, 48).toDataURL('image/png');
        window.KzPixelStudio.open({
            title: `Inner Frame — ${b.title || b.type}`,
            saveLabel: 'Use as Inner Frame',
            name: `${d.id || 'tooltip'}_${b.type}_frame`,
            w: 48,
            h: 48,
            image: b.framePixelDoc ? undefined : initUrl,
            doc: b.framePixelDoc || undefined,
            onSave: async (result) => {
                const stitched = await stitchPixelStudioFrames(result, b.sliceBorder || d.box.sliceBorder);
                if (!stitched.dataUrl) { toast('Pixel Studio returned an empty image', 'err'); return; }
                pushUndo();
                b.frameDataUrl = stitched.dataUrl;
                b.frameBgMeta = stitched.meta;
                b.frameOverlayDataUrl = '';
                b.frameOverlayMeta = null;
                b.importedFrameStyleId = '';
                b.panelPreset = 'none';
                if (result && result.doc) b.framePixelDoc = result.doc;
                persistLocal(); renderBlockInspector(); drawStage();
                toast(stitched.frameCount > 1
                    ? `Updated animated inner frame (${stitched.frameCount} frames @ ${stitched.fps} FPS)`
                    : 'Updated inner frame from Pixel Studio', 'ok');
            },
        });
    }

    function openPixelStudioForIcon(targetBlock) {
        if (!window.KzPixelStudio) { toast('Pixel Studio unavailable', 'err'); return; }
        const b = (targetBlock && ['header', 'card', 'image', 'box'].includes(targetBlock.type))
            ? targetBlock : doc().blocks.find(x => x.type === 'header' || x.type === 'image');
        if (!b) { toast('Select a Header, Image, Ability Card or Box block first', 'err'); return; }
        const sz = b.type === 'card' ? 16 : (b.type === 'box' ? 32 : (Number(b.iconSize) === 16 ? 16 : 32));
        const curFallback = (b.type === 'header' || b.type === 'image') && !b.iconUseSprite ? doc().material : '';
        const initUrl = (typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:'))
            ? b.iconDataUrl
            : (b.type === 'box' ? '' : buildIconCanvas(b.icon, '', sz, curFallback).toDataURL('image/png'));
        window.KzPixelStudio.open({
            title: `Tooltip Icon — ${doc().name || doc().id}`,
            saveLabel: 'Use as Tooltip Icon',
            name: `${doc().id || 'tooltip'}_icon`,
            w: sz,
            h: sz,
            image: b.iconPixelDoc ? undefined : initUrl,
            doc: b.iconPixelDoc || undefined,
            onSave: async (result) => {
                const stitched = await stitchPixelStudioFrames(result, 0);
                if (!stitched.dataUrl) { toast('Pixel Studio returned an empty image', 'err'); return; }
                pushUndo();
                b.iconDataUrl = stitched.dataUrl;
                b.iconMeta = stitched.meta;
                b.iconUseSprite = false;
                if (result && result.doc) b.iconPixelDoc = result.doc;
                persistLocal(); renderAll();
                toast(stitched.frameCount > 1
                    ? `Updated animated tooltip icon (${stitched.frameCount} frames @ ${stitched.fps} FPS)`
                    : 'Updated tooltip icon from Pixel Studio', 'ok');
            },
        });
    }

    /* ---------- Add Block Modal ---------- */
    function openAddModal() {
        $('#tts-add-modal').hidden = false;
        $('#tts-add-search').value = '';
        renderAddGrid('');
        $('#tts-add-search').focus();
    }
    function renderAddGrid(q) {
        const low = String(q || '').trim().toLowerCase();
        const list = BLOCK_CATALOG.filter(b => !low || b.name.toLowerCase().includes(low) || b.desc.toLowerCase().includes(low) || b.type.includes(low));
        $('#tts-add-grid').innerHTML = list.map(b => `
            <button class="tts-add-card" data-addtype="${b.type}">
                <span class="ico">${esc(b.icon)}</span>
                <div><strong>${esc(b.name)}</strong><span>${esc(b.desc)}</span></div>
            </button>`).join('');
    }
    /* ---------- Several blocks at once: Ctrl / Shift + click or a drag beside the rows of the list ---------- */
    let blockClip = null, multiDoc = null;
    const multi = new Set();
    /** The chosen blocks, top to bottom */
    function chosenBlocks() {
        const n = doc().blocks.length, at = state.selectedBlock;
        if (multiDoc !== doc()) multi.clear();
        const list = [...multi].filter(i => i < n).sort((a, b) => a - b);
        return list.length > 1 ? list : at >= 0 && at < n ? [at] : [];
    }
    function choose(list) {
        multi.clear();
        multiDoc = doc();
        list.forEach(i => multi.add(i));
        if (list.length) state.selectedBlock = list[list.length - 1];
        switchInspectorTab('block'); renderBlockList(); renderBlockInspector(); drawStage();
    }
    function copyBlocks() {
        const d = doc(), list = chosenBlocks();
        if (!list.length) return false;
        const text = JSON.stringify(list.map(i => d.blocks[i])), vars = {};
        Object.entries(d.placeholders || {}).forEach(([k, v]) => { if (text.includes('{' + k + '}')) vars[k] = v; });
        blockClip = JSON.stringify({ blocks: JSON.parse(text), vars });
        toast(list.length > 1 ? `Copied ${list.length} blocks` : 'Copied', 'ok');
        return true;
    }
    function putBlocks(blocks, at) {
        const d = doc();
        d.blocks.splice(at, 0, ...blocks);
        persistLocal(); renderAll();
        choose(blocks.map((b, i) => at + i));
    }
    function pasteBlocks() {
        if (!blockClip) return;
        const clip = JSON.parse(blockClip), d = doc(), list = chosenBlocks();
        pushUndo();
        Object.entries(clip.vars).forEach(([k, v]) => { d.placeholders = d.placeholders || {}; if (!(k in d.placeholders)) d.placeholders[k] = v; });
        clip.blocks.forEach(b => { if (b.free) { b.fx = (Number(b.fx) || 0) + 6; b.fy = (Number(b.fy) || 0) + 6; } });
        putBlocks(clip.blocks, list.length ? list[list.length - 1] + 1 : d.blocks.length);
    }
    function duplicateBlocks() {
        const list = chosenBlocks();
        if (!list.length) return;
        pushUndo();
        putBlocks(list.map(i => deepClone(doc().blocks[i])), list[list.length - 1] + 1);
    }
    function deleteBlocks() {
        const d = doc(), list = chosenBlocks();
        if (!list.length) return;
        pushUndo();
        d.blocks = d.blocks.filter((b, i) => !list.includes(i));
        multi.clear();
        state.selectedBlock = Math.max(0, Math.min(list[0], d.blocks.length - 1));
        persistLocal(); renderAll();
    }
    function moveBlock(dir) {
        const d = doc(), i = state.selectedBlock, j = i + dir;
        if (i < 0 || j < 0 || j >= d.blocks.length) return;
        pushUndo();
        [d.blocks[i], d.blocks[j]] = [d.blocks[j], d.blocks[i]];
        multi.clear(); state.selectedBlock = j;
        persistLocal(); renderAll();
    }
    function blockItems() {
        const d = doc(), list = chosenBlocks(), one = list.length === 1, n = one ? '' : ` ${list.length}`, b = d.blocks[state.selectedBlock];
        return [
            { label: 'Cut' + n, key: 'Ctrl+X', run: () => { if (copyBlocks()) deleteBlocks(); } }, { label: 'Copy' + n, key: 'Ctrl+C', run: copyBlocks }, { label: 'Paste below', key: 'Ctrl+V', run: pasteBlocks, disabled: !blockClip }, { label: 'Duplicate' + n, key: 'Ctrl+D', run: duplicateBlocks }, '-',
            one && { label: 'Move up', run: () => moveBlock(-1), disabled: list[0] === 0 }, one && { label: 'Move down', run: () => moveBlock(1), disabled: list[0] === d.blocks.length - 1 }, '-',
            one && b && (b.type === 'header' || b.type === 'image' || b.type === 'card') && { label: 'Draw icon…', key: 'Shift+P', run: () => openPixelStudioForIcon(b) },
            { label: 'Add a block…', key: 'N', run: openAddModal }, '-', { label: 'Delete' + n, key: 'Del', run: deleteBlocks, danger: true }
        ];
    }
    const cardItems = () => [
        { label: 'Paste', key: 'Ctrl+V', run: pasteBlocks, disabled: !blockClip }, { label: 'Select all blocks', key: 'Ctrl+A', run: () => choose(doc().blocks.map((b, i) => i)) }, '-',
        { label: 'Add a block…', key: 'N', run: openAddModal }, { label: 'Templates…', key: 'M', run: openTemplatesModal }, '-', { label: 'Undo', key: 'Ctrl+Z', run: undo }
    ];

    function insertBlock(type) {
        pushUndo();
        const d = doc();
        const at = state.selectedBlock >= 0 && state.selectedBlock < d.blocks.length ? state.selectedBlock + 1 : d.blocks.length;
        const b = defaultBlock(type, d.box.accent, d);
        const pic = cardPicture(d.box);
        if (pic && !b.free) Object.assign(b, { free: true, fx: 8, fy: Math.max(8, Math.round(pic.h / 2) - 10), fw: pic.w - 16 });
        d.blocks.splice(at, 0, b);
        state.selectedBlock = at;
        $('#tts-add-modal').hidden = true;
        persistLocal(); switchInspectorTab('block'); renderAll();
    }

    /* ---------- Export Bundle Dialog (Matches HUD, GUI & Dialogue Studio) ---------- */
    const EXPORT_PLUGINS = {
        itemsadder: { label: 'ItemsAdder (IA)', dest: 'plugins/ItemsAdder/contents/kaizer_tooltips/', apply: 'drop into plugins/ and run /iazip' },
        craftengine: { label: 'CraftEngine (CE)', dest: 'plugins/CraftEngine/resources/kaizer_tooltips/', apply: 'drop into plugins/ and run /ce reload all' },
        nexo: { label: 'Nexo', dest: 'plugins/Nexo/pack/external_packs/kaizer_tooltips.zip + items/', apply: 'drop into plugins/ and run /nexo reload all' },
        oraxen: { label: 'Oraxen', dest: 'plugins/Oraxen/pack/ + items/', apply: 'drop into plugins/ and run /o reload all' },
        vanilla: { label: 'Vanilla Java RP (.zip)', dest: 'KaizerTooltips_java_pack.zip', apply: 'merge into server.properties resource pack' },
    };

    const exportState = { docs: null, asZip: true, targetPlugin: 'itemsadder', geyserPlatform: 'spigot' };

    function openExportDialog() {
        const gp = window.GeyserPlatforms;
        exportState.targetPlugin = ($('#tts-target-plugin') && $('#tts-target-plugin').value) || 'itemsadder';
        if (!EXPORT_PLUGINS[exportState.targetPlugin]) exportState.targetPlugin = 'itemsadder';
        exportState.geyserPlatform = gp ? gp.read() : 'spigot';
        exportState.docs = null;
        exportState.asZip = true;

        const d = doc();
        const multi = state.docs.length > 1;
        const body = $('#tts-exp-body');
        const geyserDir = () => (gp ? gp.packPath(exportState.geyserPlatform, 'KaizerTooltips.mcpack') : 'plugins/Geyser-Spigot/packs/KaizerTooltips.mcpack');
        const geyserHint = () => (gp ? gp.get(exportState.geyserPlatform).hint : "Drag this zip's plugins/ folder straight onto your server's plugins/ folder.");

        const pick = window.ExportTabs.create(state.docs.map(x => ({ name: x.name || x.id || 'tooltip', note: x.id && x.id !== x.name ? x.id : '' })), Math.max(0, state.docs.indexOf(d)), {
            fieldset: 'tts-exp-fieldset', check: 'tts-exp-radio', muted: 'tts-exp-hint',
            together: 'one Bedrock pack and one Java pack', alone: 'a pack with only this tooltip',
        });
        const docsPreview = () => pick.list().map(i => state.docs[i]);
        const summaryCounts = () => {
            const list = docsPreview();
            const liveCnt = list.filter(x => x.export9Slice).length;
            const overlayCards = list.filter(x => docHasPlaceholders(x)).length;
            const rpgEnabled = list.filter(x => x.mmoItem && x.mmoItem.enabled);
            const rpgPaths = [...new Set(rpgEnabled.map(x => `plugins/${getRpgPluginMeta(x.mmoItem).yamlPath}`))];
            return { total: list.length, liveCnt, cardCnt: list.length, overlayCards, mmoCnt: rpgEnabled.length, rpgPaths };
        };
        const sc0 = summaryCounts();

        body.innerHTML = `
            <div class="tts-exp-summary">
                <div><span>Tooltips</span><b id="tts-exp-sum-cards">${sc0.cardCnt}</b></div>
                <div><span>Live Overlays</span><b id="tts-exp-sum-ov">${sc0.overlayCards}</b></div>
                <div><span>RPG Item YAML</span><b id="tts-exp-sum-mmo">${sc0.mmoCnt}</b></div>
            </div>
            ${multi ? pick.html() : ''}
            <p class="tts-exp-hint" id="tts-exp-hint">${esc(geyserHint())}</p>
            <ul class="tts-exp-list">
                <li><b>plugins/KaizerCore/tooltips.yml</b> — Live RPG rules &amp; auto-bind NBT matchers</li>
                <li id="tts-exp-mmo-li" ${sc0.mmoCnt ? '' : 'hidden'}><b id="tts-exp-mmo-paths">${esc(sc0.rpgPaths.join(', ') || 'plugins/MMOItems/item/<type>.yml')}</b> — Custom RPG items, stats, lore &amp; abilities</li>
                <li><b id="tts-exp-bedrock">${esc(geyserDir())}</b> — Bedrock PC (1:1) &amp; Mobile (9-Slice + Cards)</li>
                <li><b id="tts-exp-java">${esc(EXPORT_PLUGINS[exportState.targetPlugin].dest)}</b> — Java 1.21.2+ resource pack</li>
                <li><b>give_commands.txt</b> — ready-to-paste <code>/minecraft:give</code> &amp; RPG plugin give commands</li>
            </ul>
            <fieldset class="tts-exp-fieldset">
                <legend>Geyser server (shared with HUD, GUI &amp; Dialogue Studio)</legend>
                <div class="tts-exp-row">
                    <label for="tts-exp-plat">Geyser on</label>
                    <select id="tts-exp-plat">${gp ? gp.optionsHtml(exportState.geyserPlatform) : '<option value="spigot">Spigot / Paper / Purpur / Folia — plugins/Geyser-Spigot/packs/</option>'}</select>
                </div>
            </fieldset>
            <fieldset class="tts-exp-fieldset">
                <legend>Java resource pack goes into</legend>
                ${Object.entries(EXPORT_PLUGINS).map(([k, info]) => `
                    <label class="tts-exp-radio">
                        <input type="radio" name="tts-exp-plugin" value="${k}" ${k === exportState.targetPlugin ? 'checked' : ''} />
                        <span><b>${esc(info.label)}</b> <em>— ${esc(info.apply)}</em></span>
                    </label>`).join('')}
            </fieldset>
            <fieldset class="tts-exp-fieldset">
                <legend>Export format</legend>
                <label class="tts-exp-radio"><input type="radio" name="tts-exp-fmt" value="zip" checked /> <span><b>Single .zip archive (Recommended)</b> <em>— drag <code>plugins/</code> straight onto your server</em></span></label>
                <label class="tts-exp-radio"><input type="radio" name="tts-exp-fmt" value="folder" /> <span><b>Unpacked folder</b> <em>— write loose files directly into a chosen folder</em></span></label>
            </fieldset>
            <p class="tts-exp-hint">Works on Java 1.21.2+ and Bedrock (requires <b>KaizerCore</b> + Geyser). Live RPG cards read MMOItems NBT &amp; <code>/kcore tooltip &lt;key&gt; &lt;val&gt;</code> in real time.</p>`;

        const refreshPreview = () => {
            const sc = summaryCounts();
            exportState.docs = docsPreview();
            if ($('#tts-exp-go')) $('#tts-exp-go').disabled = !exportState.docs.length;
            $('#tts-exp-sum-cards').textContent = sc.cardCnt;
            $('#tts-exp-sum-mmo').textContent = sc.mmoCnt;
            $('#tts-exp-sum-ov').textContent = sc.overlayCards;
            if ($('#tts-exp-mmo-li')) $('#tts-exp-mmo-li').hidden = sc.mmoCnt === 0;
            if ($('#tts-exp-mmo-paths') && sc.rpgPaths.length) $('#tts-exp-mmo-paths').textContent = sc.rpgPaths.join(', ');
            $('#tts-exp-bedrock').textContent = exportState.asZip ? geyserDir() : 'kaizer_tooltips_bedrock.mcpack';
            $('#tts-exp-java').textContent = EXPORT_PLUGINS[exportState.targetPlugin].dest;
            $('#tts-exp-hint').textContent = exportState.asZip ? geyserHint() : 'Writes loose plugin folders, Bedrock .mcpack, tooltips.yml and give_commands.txt into the folder you choose.';
        };
        pick.bind(body, refreshPreview);
        refreshPreview();
        $$('[name="tts-exp-plugin"]', body).forEach(el => el.addEventListener('change', () => {
            exportState.targetPlugin = el.value;
            if ($('#tts-target-plugin')) {
                $('#tts-target-plugin').value = el.value;
                const opt = $('#tts-target-plugin').options[$('#tts-target-plugin').selectedIndex];
                if ($('#tts-sb-plugin') && opt) $('#tts-sb-plugin').textContent = opt.textContent;
            }
            refreshPreview();
        }));
        $$('[name="tts-exp-fmt"]', body).forEach(el => el.addEventListener('change', () => { exportState.asZip = el.value === 'zip'; refreshPreview(); }));
        $('#tts-exp-plat', body).addEventListener('change', (e) => {
            exportState.geyserPlatform = e.target.value;
            if (gp) gp.write(exportState.geyserPlatform);
            refreshPreview();
        });
        $('#tts-export-modal').hidden = false;
    }

    /** Shared animation detector matching Rust tooltip.rs bake_java_card_anim_sprite */
    function detectDocAnimMeta(d) {
        let frames = 1;
        let frameTime = 2;
        const checkAnimMeta = (url, meta) => {
            if (!url || typeof url !== 'string' || !url.startsWith('data:')) return;
            const im = getLoadedImage(url);
            const iw = (im && (im.naturalWidth || im.width)) || 0;
            const ih = (im && (im.naturalHeight || im.height)) || 0;
            const fh = (meta && Number(meta.frameH)) || (ih > iw && iw > 0 && ih % iw === 0 ? iw : ih);
            const fc = (meta && Number(meta.frames)) || (fh > 0 ? Math.floor(ih / fh) : 1);
            if (fc > 1) {
                frames = Math.max(frames, Math.min(16, fc));
                if (meta && Number(meta.frameTime)) frameTime = Math.max(1, Math.min(20, Number(meta.frameTime)));
            }
        };
        checkAnimMeta(d.box && d.box.bgDataUrl, d.box && d.box.bgMeta);
        checkAnimMeta(d.box && d.box.frameDataUrl, d.box && d.box.frameMeta);
        for (const blk of (d.blocks || [])) {
            checkAnimMeta(blk.frameDataUrl, blk.frameBgMeta);
            checkAnimMeta(blk.frameOverlayDataUrl, blk.frameOverlayMeta);
            checkAnimMeta(blk.iconDataUrl, blk.iconMeta);
        }
        return { frames, frameTime };
    }

    function hasCardFxPixels(canvas) {
        if (!canvas || !canvas.width || !canvas.height) return false;
        const g = canvas.getContext('2d');
        if (!g) return false;
        const data = g.getImageData(0, 0, canvas.width, canvas.height).data;
        for (let i = 3; i < data.length; i += 4) {
            if (data[i] >= 240 && data[i] <= 254) return true;
        }
        return false;
    }

    /** to: { path, docs, targetPlugin, geyserPlatform } = no dialogs, returns the result or throws (MCP) */
    async function syncAndExportBundle(to) {
        const auto = !!(to && to.path);
        if (!tauriInvoke) { if (auto) throw new Error('Exporting needs the desktop app'); toast('Open KaizerHUD Studio desktop app to export files', 'err'); return; }
        const btn = $('#tts-export-btn');
        const goBtn = $('#tts-exp-go');
        const targetPlugin = (auto && to.targetPlugin) || exportState.targetPlugin || ($('#tts-target-plugin') && $('#tts-target-plugin').value) || 'itemsadder';
        const geyserPlatform = (auto && to.geyserPlatform) || exportState.geyserPlatform || (window.GeyserPlatforms ? window.GeyserPlatforms.read() : 'spigot');
        const asZip = auto || exportState.asZip !== false;
        const docsToExport = auto ? to.docs : (exportState.docs || state.docs);
        try {
            if (btn) btn.disabled = true;
            if (goBtn) goBtn.disabled = true;
            const cfg = {
                enabled: false, initialized: false, rows: 24, textX: null, textY: 0,
                lineHeight: 10, firstLineGap: 2, linePadding: 0, spaceWidth: 4,
                cursorOffset: [12, -12], bakeShadow: true, javaBackground: true,
                touch: true, touchOffset: [-84, -150], parts: [], debug: false,
                customStyles: [], customCards: [], rules: [],
                thaiAdvances: Object.fromEntries(Object.entries(THAI_FONTS).map(([k, f]) => [k, f.advances])),
            };

            // Preload all icon & background images across every tab before baking (so unvisited tabs never fall back to placeholder sprites)
            const preloadUrls = [];
            for (const d of docsToExport) {
                if (d.box && typeof d.box.bgDataUrl === 'string' && d.box.bgDataUrl.startsWith('data:')) preloadUrls.push(d.box.bgDataUrl);
                if (d.box && typeof d.box.frameDataUrl === 'string' && d.box.frameDataUrl.startsWith('data:')) preloadUrls.push(d.box.frameDataUrl);
                for (const b of (d.blocks || [])) {
                    if (typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:')) preloadUrls.push(b.iconDataUrl);
                    if (typeof b.frameDataUrl === 'string' && b.frameDataUrl.startsWith('data:')) preloadUrls.push(b.frameDataUrl);
                    if (typeof b.frameOverlayDataUrl === 'string' && b.frameOverlayDataUrl.startsWith('data:')) preloadUrls.push(b.frameOverlayDataUrl);
                }
            }
            if (preloadUrls.length) {
                await Promise.all(preloadUrls.map((u) => new Promise((resolve) => {
                    if (getLoadedImage(u)) { resolve(); return; }
                    const im = state.imgCache.get(u);
                    if (!im) { resolve(); return; }
                    im.addEventListener('load', () => resolve(), { once: true });
                    im.addEventListener('error', () => resolve(), { once: true });
                })));
            }

            for (const d of docsToExport) {
                const slug = String(d.id || 'tooltip').toLowerCase().replace(/[^a-z0-9_]/g, '_') || 'tooltip';
                const mat = String(d.material || 'netherite_sword').trim().toUpperCase().replace(/^MINECRAFT:/, '');
                const mmo = (d.mmoRule || '').trim();
                let tier = '', type = '', mmoId = '';
                if (mmo.includes(':')) [type, mmoId] = mmo.split(':');
                else if (mmo) tier = mmo;

                const optNum = (v) => (v !== '' && v != null && Number.isFinite(Number(v))) ? Number(v) : null;
                const mi = ensureMmoItem(d);
                const rpgPlugin = mi.plugin || 'mmoitems';
                const abilitiesExport = (mi.abilities || [])
                    .filter(a => a && String(a.type || '').trim())
                    .map(a => ({
                        abilityType: String(a.type || '').trim(),
                        mode: String(a.mode || 'RIGHT_CLICK').trim(),
                        cooldown: optNum(a.cooldown),
                        mana: optNum(a.mana),
                        damage: optNum(a.damage),
                    }));
                const firstAb = abilitiesExport[0] || null;
                const cleanItemIdUp = (mi.itemId || slug).trim().toUpperCase().replace(/[^A-Z0-9_]/g, '_');
                const cleanItemIdLow = (mi.itemId || slug).trim().toLowerCase().replace(/[^a-z0-9_]/g, '_');
                const mmoExport = mi.enabled ? {
                    enabled: true,
                    plugin: rpgPlugin,
                    itemType: (mi.itemType || 'SWORD').trim().toUpperCase(),
                    itemId: cleanItemIdUp,
                    tier: (mi.tier || '').trim().toUpperCase(),
                    displayName: (d.name || d.id || 'Custom Item').trim(),
                    requiredLevel: optNum(mi.requiredLevel) != null ? Math.max(0, Math.round(Number(mi.requiredLevel))) : null,
                    attackDamage: optNum(mi.attackDamage),
                    critChance: optNum(mi.critChance),
                    attackSpeed: optNum(mi.attackSpeed),
                    maxHealth: optNum(mi.maxHealth),
                    lore: String(mi.loreText || '').split('\n').map(s => s.trim()).filter(Boolean),
                    abilities: abilitiesExport,
                    abilityType: firstAb ? firstAb.abilityType : '',
                    abilityMode: firstAb ? firstAb.mode : 'RIGHT_CLICK',
                    abilityCooldown: firstAb ? firstAb.cooldown : null,
                    abilityMana: firstAb ? firstAb.mana : null,
                    abilityDamage: firstAb ? firstAb.damage : null,
                } : null;

                let nbtKey = '', nbtValue = '';
                if (rpgPlugin === 'mmoitems') {
                    if (mmoExport && !type && !mmoId) {
                        type = mmoExport.itemType;
                        mmoId = mmoExport.itemId;
                    }
                } else {
                    const ruleVal = mmo || (mmoExport ? (rpgPlugin === 'crucible' ? cleanItemIdUp : cleanItemIdLow) : '');
                    tier = ''; type = ''; mmoId = '';
                    if (ruleVal) {
                        if (rpgPlugin === 'crucible') {
                            nbtKey = 'MYTHIC_TYPE|mythicmobs:item';
                            nbtValue = ruleVal;
                        } else if (rpgPlugin === 'executableitems') {
                            nbtKey = 'executableitems:ei-id';
                            nbtValue = ruleVal.toLowerCase();
                        } else if (rpgPlugin === 'ecoitems') {
                            nbtKey = 'ecoitems:item';
                            nbtValue = ruleVal.toLowerCase();
                        } else if (rpgPlugin === 'myitems') {
                            nbtKey = 'kaizer_myitems_id';
                            nbtValue = ruleVal.toLowerCase();
                        }
                    }
                }

                // 1. Always export the unified Graphic Card (with blank slots + live font/Bedrock overlays for any {key}/%papi%)
                const baked = renderTooltipCard(d, true);
                const hdr = d.blocks.find(b => b.type === 'header');
                // Detect animated imported styles (outer card or any inner block) so all frames animate on Java + Bedrock!
                const { frames: animMaxFrames, frameTime: animFrameTime } = detectDocAnimMeta(d);
                const animFramesB64 = [];
                if (animMaxFrames > 1) {
                    for (let f = 0; f < animMaxFrames; f++) {
                        animFramesB64.push(renderTooltipCard(d, true, f).canvas.toDataURL('image/png'));
                    }
                }
                cfg.customCards.push({
                    id: slug,
                    font: `kaizer_tt:tooltip/${slug}`,
                    pngB64: baked.canvas.toDataURL('image/png'),
                    fxMode: hdr ? (hdr.iconFx || 'none') : 'none',
                    fxRect: null,
                    material: mat,
                    itemModel: (d.itemModel || '').trim(),
                    overlays: baked.overlays || [],
                    resScale: baked.resScale || 1,
                    thaiFont: THAI_FONTS[d.box.thaiFont] ? d.box.thaiFont : 'noto',
                    mmoItem: mmoExport,
                    animFramesB64,
                    animFrametime: animFrameTime,
                });
                if (mmo || mmoExport || nbtKey || (d.itemModel || '').trim()) {
                    cfg.rules.push({
                        name: `tt_${slug}`,
                        mmoitemsTier: tier.trim(),
                        mmoitemsType: type.trim(),
                        mmoitemsId: mmoId.trim(),
                        nbtKey,
                        nbtValue,
                        itemModel: (d.itemModel || '').trim(),
                        material: '',
                        loreContains: '',
                        outputMode: 'card',
                        style: '',
                        card: slug,
                        accent: d.box.accent,
                        stars: 5,
                        stats: [],
                        badgeLeft: '',
                        badgeRight: '',
                        preserveLore: true,
                        applyToJava: true,
                    });
                }
                // 2. Optional 9-slice tooltip_style export if checked in Item tab
                if (d.export9Slice && !cardPicture(d.box)) {
                    const styleId = `kaizer_tt:${slug}`;
                    let customFrameB64 = null;
                    if (typeof d.box.bgDataUrl === 'string' && d.box.bgDataUrl.startsWith('data:')) {
                        customFrameB64 = d.box.bgDataUrl;
                    } else if (d.box.panelPreset && d.box.panelPreset !== 'none') {
                        customFrameB64 = renderPanelPresetCanvas(d.box.panelPreset, d.box, 32).toDataURL('image/png');
                    }
                    cfg.customStyles.push({
                        id: styleId,
                        bgHex: d.box.bg || '#14101C',
                        borderHex: d.box.rim || '#3E2F54',
                        accentHex: d.box.accent || '#FFAA00',
                        borderPx: Math.max(2, Math.min(16, Number(d.box.sliceBorder) || 6)),
                        padX: Math.max(4, Math.min(14, Number(d.box.pad) || 8)),
                        padY: Math.max(4, Math.min(14, Number(d.box.pad) || 8)),
                        width: 32,
                        height: 32,
                        pngB64: customFrameB64,
                    });
                }
            }
            const fileName = docsToExport.length === 1
                ? `KaizerTooltips_${String(docsToExport[0].id || 'tooltip').toLowerCase().replace(/[^a-z0-9_]/g, '_')}.zip`
                : `KaizerTooltips_${targetPlugin}_${docsToExport.length}_cards.zip`;
            const res = await tauriInvoke('j2b_export_tooltip_bundle', {
                targetPlugin,
                outDir: auto ? to.path : null,
                geyserPlatform,
                asZip,
                fileName,
                config: cfg,
            });
            if (auto) return res;
            if (res && res.cancelled) return;
            $('#tts-export-modal').hidden = true;
            toast(`Exported ${res.targetPlugin.toUpperCase()} bundle (${res.cardsCount} card, ${res.stylesCount} frame) -> ${res.outDir}`, 'ok');
        } catch (err) {
            if (auto) throw new Error(errText(err));
            toast(`Export failed: ${err}`, 'err');
        } finally {
            if (btn) btn.disabled = false;
            if (goBtn) goBtn.disabled = false;
        }
    }

    function copyGiveCommand() {
        const d = doc();
        const slug = String(d.id || 'tooltip').toLowerCase().replace(/[^a-z0-9_]/g, '_') || 'tooltip';
        const mat = String(d.material || 'netherite_sword').trim().toLowerCase().replace(/^minecraft:/, '');
        const modelComp = d.itemModel ? `,item_model="${d.itemModel.trim()}"` : '';
        const glintComp = d.glint ? ',enchantment_glint_override=true' : '';
        const rendered = renderTooltipCard(d, true);
        const isAnim = detectDocAnimMeta(d).frames > 1 || hasCardFxPixels(rendered.canvas);
        const tooltipStyle = isAnim ? `kaizer_tt:card_${slug}` : 'kaizer_tt:clear';
        let seq = '\\ue000';
        if (!isAnim) {
            const slices = Math.ceil(rendered.canvas.height / 256);
            for (let i = 1; i < slices; i++) seq += `\\uf000\\u${(0xf000 + i).toString(16)}`;
        }
        const blanks = ',""'.repeat(Math.min(48, Math.max(4, Math.ceil(rendered.height / 10))));
        const cmd = `/minecraft:give @p minecraft:${mat}[item_name="",lore=[{text:"${seq}",font:"kaizer_tt:tooltip/${slug}",color:"#fdfefc",italic:false,shadow_color:0}${blanks}],tooltip_style="${tooltipStyle}"${modelComp}${glintComp}]`;
        navigator.clipboard.writeText(cmd).then(() => toast('Copied /minecraft:give command', 'ok'), () => toast('Clipboard unavailable', 'err'));
    }

    /* ---------- Event Wiring ---------- */
    function wireEvents() {
        if (!appWindow) document.body.classList.add('no-native');
        if (appWindow && typeof appWindow.onCloseRequested === 'function') {
            // HUD / GUI Studio register onCloseRequested; after switching to TT their handler is gone
            // and Tauri waits forever for it. Our own handler persists & lets X / Alt+F4 close cleanly.
            appWindow.onCloseRequested((event) => {
                if (closingWindow || persistTabs() || !state.docs.some(d => proj(d).dirty)) return;
                event.preventDefault();
                closeWindow();
            }).catch(() => {});
        }
        window.addEventListener('beforeunload', () => persistTabs());

        $('#titlebar').addEventListener('mousedown', (e) => {
            if (!appWindow || e.button !== 0 || e.target.closest('.menubar, .tb-controls, .ws-switch, button, input')) return;
            if (e.detail === 2) { appWindow.toggleMaximize().catch(() => {}); return; }
            appWindow.startDragging().catch(() => {});
        });
        $('#window-controls').addEventListener('click', (e) => {
            const b = e.target.closest('[data-wc]');
            if (!b || !appWindow) return;
            if (b.dataset.wc === 'min') appWindow.minimize().catch(() => {});
            else if (b.dataset.wc === 'max') appWindow.toggleMaximize().catch(() => {});
            else if (b.dataset.wc === 'close') closeWindow();
        });
        $('#ws-switch').addEventListener('click', (e) => {
            const b = e.target.closest('[data-ws]');
            if (!b || b.dataset.ws === 'tt') return;
            const map = { hud: 'index.html', gui: 'gui.html', j2b: 'j2b.html', dlg: 'dialogue.html' };
            if (map[b.dataset.ws]) toWorkspace(map[b.dataset.ws]);
        });

        $$('.menu-trigger').forEach(tr => {
            tr.addEventListener('click', (e) => {
                e.stopPropagation();
                const menu = tr.closest('.menu');
                const was = menu.classList.contains('open');
                $$('.menu.open').forEach(m => m.classList.remove('open'));
                if (!was) menu.classList.add('open');
            });
            tr.addEventListener('mouseenter', () => {
                if (!$('.menu.open')) return;
                const menu = tr.closest('.menu');
                if (menu.classList.contains('open')) return;
                $$('.menu.open').forEach(m => m.classList.remove('open'));
                menu.classList.add('open');
            });
        });
        document.addEventListener('click', () => $$('.menu.open').forEach(m => m.classList.remove('open')));

        const setView = (v) => {
            state.view = v;
            if (v === 'all3' && state.zoom > 2) state.zoom = 2;
            if (v === 'single' && state.zoom < 3) state.zoom = 3;
            $$('#tts-view-seg button').forEach(b => b.classList.toggle('active', b.dataset.view === v));
            drawStage();
        };

        const createNewTooltip = () => {
            const fresh = makeTemplate('blank');
            fresh.id = `tooltip_${state.docs.length + 1}`;
            fresh.name = `Tooltip ${state.docs.length + 1}`;
            state.docs.push(fresh);
            showDoc(state.docs.length - 1);
        };

        document.addEventListener('click', (e) => {
            const cmdEl = e.target.closest('[data-cmd]');
            if (!cmdEl) return;
            $$('.menu.open').forEach(m => m.classList.remove('open'));
            const cmd = cmdEl.dataset.cmd;
            if (cmd === 'to-hud') toWorkspace('index.html');
            else if (cmd === 'to-gui') toWorkspace('gui.html');
            else if (cmd === 'to-j2b') toWorkspace('j2b.html');
            else if (cmd === 'to-dlg') toWorkspace('dialogue.html');
            else if (cmd === 'exit') closeWindow();
            else if (cmd === 'new-tt') createNewTooltip();
            else if (cmd === 'mcp-connect') { if (window.KZMcp) window.KZMcp.openConnectDialog(); }
            else if (cmd === 'dup-tt') {
                const cp = deepClone(doc()); delete cp._uid; cp.id += '_copy'; cp.name += ' Copy';
                proj(cp).dirty = true;
                state.docs.push(cp);
                showDoc(state.docs.length - 1);
            } else if (cmd === 'open-project') openProjectDialog();
            else if (cmd === 'import-json') importJsonProject();
            else if (cmd === 'import-cards') openCardsDialog(null);
            else if (cmd === 'export-json') downloadJsonProject();
            else if (cmd === 'save') saveProject(false);
            else if (cmd === 'save-as') saveProject(true);
            else if (cmd === 'projects-folder') openProjectsFolder();
            else if (cmd === 'export-bundle') openExportDialog();
            else if (cmd === 'copy-give') copyGiveCommand();
            else if (cmd === 'templates') { openTemplatesModal(); }
            else if (cmd === 'open-assets') openAssetsModal('icon', doc().blocks[state.selectedBlock]);
            else if (cmd === 'download-mc') { openAssetsModal('icon', doc().blocks[state.selectedBlock], 'v_items').then(() => downloadVanillaInModal()); }
            else if (cmd === 'draw-icon') openPixelStudioForIcon(doc().blocks[state.selectedBlock]);
            else if (cmd === 'tab-style') switchInspectorTab('style');
            else if (cmd === 'tab-item') switchInspectorTab('item');
            else if (cmd === 'undo') undo();
            else if (cmd === 'redo') redo();
            else if (cmd === 'add-block') openAddModal();
            else if (cmd === 'dup-block') {
                const d = doc();
                if (state.selectedBlock >= 0 && state.selectedBlock < d.blocks.length) {
                    pushUndo(); d.blocks.splice(state.selectedBlock + 1, 0, deepClone(d.blocks[state.selectedBlock]));
                    state.selectedBlock++; persistLocal(); renderAll();
                }
            } else if (cmd === 'del-block') {
                const d = doc();
                if (state.selectedBlock >= 0 && state.selectedBlock < d.blocks.length) {
                    pushUndo(); d.blocks.splice(state.selectedBlock, 1);
                    state.selectedBlock = Math.max(0, Math.min(state.selectedBlock, d.blocks.length - 1));
                    persistLocal(); renderAll();
                }
            } else if (cmd === 'view-single') setView('single');
            else if (cmd === 'view-all3') setView('all3');
            else if (cmd === 'zoom-in') { state.zoom = Math.min(5, state.zoom + 1); drawStage(); }
            else if (cmd === 'zoom-out') { state.zoom = Math.max(1, state.zoom - 1); drawStage(); }
        });

        $('#tts-zoom-lbl').addEventListener('click', () => {
            state.zoom = state.view === 'all3' ? 2 : 3;
            drawStage();
        });

        // Options bar inputs
        $('#tts-ob-id').addEventListener('input', (e) => {
            doc().id = e.target.value;
            $('#tts-meta-id').value = e.target.value;
            $('#tts-doc-title').textContent = e.target.value || 'tooltip';
            renderDocTabs(); persistLocal();
        });
        const addCustomPlaceholder = () => {
            const inp = $('#tts-ph-new-key');
            const raw = inp ? inp.value : '';
            const clean = String(raw || '').trim().toLowerCase().replace(/^[{%]+|[}%]+$/g, '').replace(/[^a-z0-9_]/g, '_').replace(/^_+|_+$/g, '');
            if (!clean) { toast('Type a variable name first (e.g. kills, mana, rank)', 'err'); if (inp) inp.focus(); return; }
            pushUndo();
            const ph = ensurePlaceholders(doc());
            if (!ph[clean]) ph[clean] = { source: '', preview: guessPreviewSample(clean, '') };
            if (inp) inp.value = '';
            persistLocal(); renderPlaceholdersPanel(); renderBlockInspector(); drawStage();
            const srcInp = $(`#tts-ph-list input[data-ph-src="${clean}"]`);
            if (srcInp) srcInp.focus();
            toast(`Added {${clean}} — click it in any Block or type {${clean}}!`, 'ok');
        };
        $('#tts-ph-add-btn').addEventListener('click', addCustomPlaceholder);
        $('#tts-ph-new-key').addEventListener('keydown', (e) => {
            if (e.key === 'Enter') { e.preventDefault(); addCustomPlaceholder(); }
        });
        const buildTooltipExtraPapiGroups = () => {
            const d = doc();
            const customKeys = extractPlaceholderKeys(d);
            const groups = [];
            if (customKeys.length) {
                const ph = ensurePlaceholders(d);
                groups.push({
                    name: '⚡ Tooltip Variables',
                    install: 'Variables defined on this tooltip card — resolved via /kcore tooltip → MMOItems → PlaceholderAPI',
                    items: customKeys.map((k) => {
                        const entry = ph[k];
                        const src = (entry && typeof entry === 'object') ? (entry.source || '') : (typeof entry === 'string' ? entry : '');
                        return { p: `{${k}}`, d: src ? `Source: ${src}` : 'Custom live tooltip variable' };
                    }),
                });
            }
            for (const g of QUICK_PRESET_GROUPS) {
                if (g.group.startsWith('PlaceholderAPI')) continue; // Full PAPI catalog already follows right below!
                groups.push({
                    name: `⚔ ${g.group}`,
                    install: 'Built-in KaizerCore MMOItems NBT & Lore reader (requires MMOItems + KaizerCore — no PAPI expansion needed)',
                    items: g.items.map(it => ({ p: it.source, d: it.label.replace(/^MMO:[A-Z0-9_]+\s*/, '').replace(/^\(|\)$/g, '') || it.source })),
                });
            }
            return groups;
        };

        const openPapiPickerForKey = (k) => {
            if (!window.PapiPicker || !window.PapiPicker.pick) {
                toast('Placeholder Picker unavailable', 'err');
                return;
            }
            window.PapiPicker.pick({
                label: `Tooltip Variable {${k}}`,
                extraGroups: buildTooltipExtraPapiGroups().filter(g => !g.name.includes('Tooltip Variables')),
                onPick: (it) => {
                    if (!it || !it.p) return;
                    const d = doc();
                    const ph = ensurePlaceholders(d);
                    const preset = QUICK_PAPI_PRESETS.find(p => p.source === it.p);
                    pushUndo();
                    ph[k] = { source: it.p, preview: preset ? preset.preview : '' };
                    persistLocal(); renderPlaceholdersPanel(); drawStage();
                    toast(`Bound {${k}} -> ${it.p}`, 'ok');
                },
            });
        };

        $('#tts-ph-list').addEventListener('click', (e) => {
            const pickBtn = e.target.closest('[data-ph-pick]');
            if (pickBtn) {
                openPapiPickerForKey(pickBtn.dataset.phPick);
                return;
            }
            const del = e.target.closest('[data-ph-del]');
            if (!del) return;
            const k = del.dataset.phDel;
            pushUndo();
            const d = doc();
            const ph = ensurePlaceholders(d);
            delete ph[k];
            // Also strip {k} from blocks so deleting removes the row immediately (Ctrl+Z restores cleanly!)
            const tokRe = new RegExp(`\\{${k.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\}`, 'g');
            const stripStr = (s) => typeof s === 'string' ? s.replace(tokRe, '') : s;
            for (const b of (d.blocks || [])) {
                if (b.type === 'header') { b.title = stripStr(b.title); b.subtitle = stripStr(b.subtitle); }
                else if (b.type === 'big_stats' && Array.isArray(b.cols)) { b.cols.forEach(c => { c.val = stripStr(c.val); c.label = stripStr(c.label); }); }
                else if (b.type === 'text') b.text = stripStr(b.text);
                else if (b.type === 'bar') b.label = stripStr(b.label);
                else if (b.type === 'banner' || b.type === 'stats') { b.left = stripStr(b.left); b.right = stripStr(b.right); }
                else if (b.type === 'card') { b.title = stripStr(b.title); b.subtitle = stripStr(b.subtitle); b.rightTag = stripStr(b.rightTag); b.body = stripStr(b.body); }
            }
            persistLocal(); renderBlockList(); renderBlockInspector(); drawStage();
            toast(`Removed {${k}}`, 'ok');
        });
        $('#tts-open-ph-btn').addEventListener('click', () => {
            switchInspectorTab('item');
            if ($('#tts-acc-ph')) $('#tts-acc-ph').open = true;
            renderPlaceholdersPanel();
            const first = $('#tts-ph-list input');
            if (first) first.focus();
        });
        $('#tts-ph-list').addEventListener('input', (e) => {
            const d = doc();
            const ph = ensurePlaceholders(d);
            const srcK = e.target.dataset.phSrc;
            const prevK = e.target.dataset.phPrev;
            if (srcK) {
                pushUndoDebounced();
                const cur = (ph[srcK] && typeof ph[srcK] === 'object') ? ph[srcK] : { source: '', preview: '' };
                cur.source = e.target.value;
                ph[srcK] = cur;
                persistLocal(); drawStage();
            } else if (prevK) {
                pushUndoDebounced();
                const cur = (ph[prevK] && typeof ph[prevK] === 'object') ? ph[prevK] : { source: '', preview: '' };
                cur.preview = e.target.value;
                ph[prevK] = cur;
                persistLocal(); drawStage();
            }
        });
        $('#tts-target-plugin').addEventListener('change', (e) => {
            const opt = e.target.options[e.target.selectedIndex];
            $('#tts-sb-plugin').textContent = opt ? opt.textContent : e.target.value;
        });

        // Document tabs
        $('#tts-doc-tabs').addEventListener('click', (e) => {
            const cl = e.target.closest('[data-docclose]');
            if (cl) {
                e.stopPropagation();
                closeDoc(Number(cl.dataset.docclose));
                return;
            }
            const tab = e.target.closest('[data-doctab]');
            if (tab) showDoc(Number(tab.dataset.doctab));
        });
        $('#tts-doc-tabs').addEventListener('auxclick', (e) => {
            const tab = e.target.closest('[data-doctab]');
            if (tab && e.button === 1) { e.preventDefault(); closeDoc(Number(tab.dataset.doctab)); }
        });
        $('#tts-tab-add').addEventListener('click', createNewTooltip);
        $('#tts-view-seg').addEventListener('click', (e) => {
            const b = e.target.closest('[data-view]');
            if (b) setView(b.dataset.view);
        });

        // Right inspector tabs + draggable width resizer
        $$('#inspector .dock-tab[data-itab]').forEach(b => b.addEventListener('click', () => switchInspectorTab(b.dataset.itab)));
        const resizer = $('#tts-insp-resizer');
        const inspPane = $('#inspector');
        if (resizer && inspPane) {
            try {
                const savedW = Number(localStorage.getItem('kaizer_tt_insp_w'));
                if (savedW >= 260 && savedW <= 560) inspPane.style.width = `${savedW}px`;
            } catch {}
            resizer.addEventListener('pointerdown', (ev) => {
                ev.preventDefault();
                resizer.setPointerCapture(ev.pointerId);
                resizer.classList.add('dragging');
                const startX = ev.clientX;
                const startW = inspPane.getBoundingClientRect().width;
                const onMove = (m) => {
                    const nextW = Math.max(260, Math.min(560, Math.round(startW + (startX - m.clientX))));
                    inspPane.style.width = `${nextW}px`;
                };
                const onUp = () => {
                    resizer.classList.remove('dragging');
                    resizer.removeEventListener('pointermove', onMove);
                    resizer.removeEventListener('pointerup', onUp);
                    resizer.removeEventListener('pointercancel', onUp);
                    try { localStorage.setItem('kaizer_tt_insp_w', String(Math.round(inspPane.getBoundingClientRect().width))); } catch {}
                };
                resizer.addEventListener('pointermove', onMove);
                resizer.addEventListener('pointerup', onUp);
                resizer.addEventListener('pointercancel', onUp);
            });
            resizer.addEventListener('dblclick', () => {
                inspPane.style.width = '320px';
                try { localStorage.removeItem('kaizer_tt_insp_w'); } catch {}
            });
        }

        // Open Tooltip Project window
        const closeOpenModal = () => { $('#tts-open-modal').hidden = true; };
        $('#tts-open-x').addEventListener('click', closeOpenModal);
        $('#tts-open-close').addEventListener('click', closeOpenModal);
        $('#tts-open-folder').addEventListener('click', () => { closeOpenModal(); openProjectsFolder(); });
        for (const [btn, inp] of [['#tts-cards-zip', '#tts-cards-zip-input'], ['#tts-cards-folder', '#tts-cards-folder-input']]) {
            $(btn).addEventListener('click', () => { $(inp).value = ''; $(inp).click(); });
            $(inp).addEventListener('change', (e) => pickCards(e.target.files));
        }
        const closeCards = () => { cardsDialog.run++; $('#tts-cards-modal').hidden = true; };
        $('#tts-cards-x').addEventListener('click', closeCards);
        $('#tts-cards-cancel').addEventListener('click', closeCards);
        $('#tts-cards-go').addEventListener('click', importPickedCards);
        $('#tts-cards-all').addEventListener('click', () => {
            const { cards, picked } = cardsDialog;
            cardsDialog.picked = new Set(picked.size === cards.length ? [] : cards.keys());
            refreshCardsPicked();
        });
        $('#tts-cards-grid').addEventListener('click', (e) => {
            const el = e.target.closest('[data-card]');
            if (!el) return;
            const i = Number(el.dataset.card);
            if (!cardsDialog.picked.delete(i)) cardsDialog.picked.add(i);
            refreshCardsPicked();
        });
        $('#tts-open-import').addEventListener('click', () => { closeOpenModal(); importJsonProject(); });
        $('#tts-open-modal').addEventListener('click', (e) => {
            if (e.target.id === 'tts-open-modal') { closeOpenModal(); return; }
            const del = e.target.closest('[data-del]');
            if (del) { deleteProject(del.dataset.del); return; }
            const li = e.target.closest('li[data-id]');
            if (li) { closeOpenModal(); openProjectById(li.dataset.id); }
        });

        // Modals
        $('#tts-add-close').addEventListener('click', () => { $('#tts-add-modal').hidden = true; });
        $('#tts-add-modal').addEventListener('click', (e) => {
            if (e.target.id === 'tts-add-modal') $('#tts-add-modal').hidden = true;
            const card = e.target.closest('[data-addtype]');
            if (card) insertBlock(card.dataset.addtype);
        });
        $('#tts-add-search').addEventListener('input', (e) => renderAddGrid(e.target.value));

        $('#tts-tpl-close').addEventListener('click', () => { $('#tts-tpl-modal').hidden = true; });
        $('#tts-tpl-search').addEventListener('input', (e) => renderTemplatesGrid(e.target.value));
        $('#tts-tpl-tabs').addEventListener('click', (e) => {
            const b = e.target.closest('[data-tcat]');
            if (!b) return;
            tplCatFilter = b.dataset.tcat;
            $$('#tts-tpl-tabs button').forEach(x => x.classList.toggle('active', x === b));
            renderTemplatesGrid($('#tts-tpl-search') ? $('#tts-tpl-search').value : '');
        });
        $('#tts-tpl-modal').addEventListener('click', (e) => {
            if (e.target.id === 'tts-tpl-modal') $('#tts-tpl-modal').hidden = true;
            const c = e.target.closest('[data-loadtpl]');
            if (c) {
                pushUndo();
                state.docs[state.activeDoc] = makeTemplate(c.dataset.loadtpl);
                state.selectedBlock = 0;
                $('#tts-tpl-modal').hidden = true;
                persistLocal(); renderAll();
                toast(`Loaded "${doc().name}"`, 'ok');
            }
        });

        // Export Tooltip Dialog
        $('#tts-exp-close').addEventListener('click', () => { $('#tts-export-modal').hidden = true; });
        $('#tts-exp-cancel').addEventListener('click', () => { $('#tts-export-modal').hidden = true; });
        $('#tts-export-modal').addEventListener('click', (e) => { if (e.target.id === 'tts-export-modal') $('#tts-export-modal').hidden = true; });
        $('#tts-exp-go').addEventListener('click', () => syncAndExportBundle());

        // Unified Assets Modal (Vanilla Minecraft + Shared Plugin Packs)
        $('#tts-assets-close').addEventListener('click', () => { $('#tts-assets-modal').hidden = true; });
        $('#tts-assets-tabs').addEventListener('click', (e) => {
            const b = e.target.closest('[data-atab]');
            if (!b) return;
            state.assetTab = b.dataset.atab;
            $$('#tts-assets-tabs button').forEach(x => x.classList.toggle('active', x === b));
            renderAssetsModal($('#tts-assets-search').value);
            $('#tts-assets-grid').scrollTop = 0;
        });
        $('#tts-assets-modal').addEventListener('click', async (e) => {
            if (e.target.id === 'tts-assets-modal') { $('#tts-assets-modal').hidden = true; return; }
            const rm = e.target.closest('[data-rmsrc]');
            if (rm && tauriInvoke) {
                await tauriInvoke('custom_assets_remove_source', { sourceId: rm.dataset.rmsrc });
                await window.GS.CustomAssets.refresh();
                await renderAssetsModal($('#tts-assets-search').value);
                return;
            }
            const vanTile = e.target.closest('[data-pickvanilla]');
            if (vanTile && window.GS && window.GS.Items) {
                const vanId = vanTile.dataset.pickvanilla;
                const url = window.GS.Items.url(vanId) || '';
                pushUndo();
                const target = state.pendingIconTarget || doc().blocks.find(x => x.type === 'header');
                if (target && url) {
                    target.iconDataUrl = url;
                    target.iconUseSprite = false;
                    target.iconPixelDoc = null;
                }
                if (!target || target.type === 'header' || state.assetPickMode === 'bind') {
                    doc().material = vanId;
                    if (state.assetPickMode === 'bind') doc().itemModel = '';
                }
                $('#tts-assets-modal').hidden = true;
                persistLocal(); renderAll();
                toast(`Applied Minecraft item "minecraft:${vanId}"`, 'ok');
                return;
            }
            const tile = e.target.closest('[data-pickasset]');
            if (tile) {
                const id = tile.dataset.pickasset;
                const it = window.GS.CustomAssets.findItem(id);
                const url = window.GS.CustomAssets.iconUrl(id) || (it && it.iconDataUrl) || '';
                pushUndo();
                if (state.assetPickMode === 'bind') {
                    doc().itemModel = id;
                    if (it && it.material) doc().material = String(it.material).replace(/^minecraft:/i, '').toLowerCase();
                }
                const target = state.pendingIconTarget || doc().blocks.find(x => x.type === 'header');
                if (target && url) {
                    target.iconDataUrl = url;
                    target.iconUseSprite = false;
                    target.iconPixelDoc = null;
                }
                if (state.assetPickMode === 'icon' && (!target || target.type === 'header') && !doc().itemModel) doc().itemModel = id;
                $('#tts-assets-modal').hidden = true;
                persistLocal(); renderAll();
                toast(`Applied custom asset "${id}"`, 'ok');
            }
        });
        $('#tts-assets-search').addEventListener('input', (e) => renderAssetsModal(e.target.value));
        $('#tts-assets-import-folder').addEventListener('click', () => importSharedAssets(true));
        $('#tts-assets-import-zip').addEventListener('click', () => importSharedAssets(false));
        $('#tts-mc-download').addEventListener('click', downloadVanillaInModal);
        $('#tts-mc-file').addEventListener('click', () => { $('#tts-mc-jar-input').value = ''; $('#tts-mc-jar-input').click(); });
        $('#tts-mc-jar-input').addEventListener('change', async (e) => {
            const files = e.target.files;
            if (!files || !files.length || !window.GS || !window.GS.Items) return;
            const vStatus = $('#tts-vanilla-status');
            try {
                if (vStatus) vStatus.textContent = 'Reading Minecraft textures…';
                const n = await window.GS.Items.loadFiles(files, files[0].name, (t) => { if (vStatus) vStatus.textContent = t; });
                toast(`Loaded ${n} Minecraft items & blocks`, 'ok');
                await renderAssetsModal($('#tts-assets-search').value);
                renderAll();
            } catch (err) {
                toast(`Load failed: ${err && err.message ? err.message : err}`, 'err');
                await renderAssetsModal($('#tts-assets-search').value);
            }
        });
        $('#tts-pick-bound-asset').addEventListener('click', () => openAssetsModal('bind', doc().blocks.find(b => b.type === 'header')));
        $('#tts-pick-vanilla-mat').addEventListener('click', () => openAssetsModal('bind', doc().blocks.find(b => b.type === 'header'), 'v_items'));

        // Block list + drag reorder
        const listEl = $('#tts-block-list');
        listEl.addEventListener('click', (e) => {
            const actBtn = e.target.closest('[data-bact]');
            if (actBtn) {
                e.stopPropagation();
                const idx = Number(actBtn.dataset.bidx), act = actBtn.dataset.bact, d = doc();
                if (act === 'up' && idx > 0) { pushUndo(); [d.blocks[idx - 1], d.blocks[idx]] = [d.blocks[idx], d.blocks[idx - 1]]; state.selectedBlock = idx - 1; }
                else if (act === 'down' && idx < d.blocks.length - 1) { pushUndo(); [d.blocks[idx + 1], d.blocks[idx]] = [d.blocks[idx], d.blocks[idx + 1]]; state.selectedBlock = idx + 1; }
                else if (act === 'dup') { pushUndo(); d.blocks.splice(idx + 1, 0, deepClone(d.blocks[idx])); state.selectedBlock = idx + 1; }
                else if (act === 'del') { pushUndo(); d.blocks.splice(idx, 1); state.selectedBlock = Math.max(0, Math.min(state.selectedBlock, d.blocks.length - 1)); }
                persistLocal(); renderAll(); return;
            }
            const row = e.target.closest('[data-bidx]');
            if (row) {
                const i = Number(row.dataset.bidx), was = state.selectedBlock;
                if (multiDoc !== doc() || !multi.size) { multi.clear(); multiDoc = doc(); if (e.ctrlKey || e.shiftKey || e.metaKey) multi.add(was); }
                if (window.KZContext && KZContext.pick(multi, i, doc().blocks.map((b, k) => k), e, was)) { choose([...multi].filter(k => k !== i).concat(multi.has(i) ? [i] : [])); return; }
                multi.clear();
                state.selectedBlock = i;
                switchInspectorTab('block');
                renderBlockList(); renderBlockInspector(); drawStage();
            }
        });
        listEl.addEventListener('dragstart', (e) => { const r = e.target.closest('[data-bidx]'); if (r) { state.dragIdx = Number(r.dataset.bidx); r.classList.add('dragging'); } });
        listEl.addEventListener('dragover', (e) => { e.preventDefault(); const r = e.target.closest('[data-bidx]'); $$('.tts-block-row.drag-over').forEach(x => x.classList.remove('drag-over')); if (r) r.classList.add('drag-over'); });
        listEl.addEventListener('drop', (e) => {
            e.preventDefault(); $$('.tts-block-row.drag-over,.tts-block-row.dragging').forEach(x => x.classList.remove('drag-over', 'dragging'));
            const r = e.target.closest('[data-bidx]'); if (!r || state.dragIdx < 0) return;
            const toIdx = Number(r.dataset.bidx); if (toIdx === state.dragIdx) return;
            pushUndo(); const d = doc(); const [mv] = d.blocks.splice(state.dragIdx, 1); d.blocks.splice(toIdx, 0, mv);
            state.selectedBlock = toIdx; state.dragIdx = -1; persistLocal(); renderAll();
        });
        listEl.addEventListener('dragend', () => { state.dragIdx = -1; $$('.tts-block-row.drag-over,.tts-block-row.dragging').forEach(x => x.classList.remove('drag-over', 'dragging')); });

        if (window.KZContext) {
            KZContext.marquee(listEl, '[data-bidx]', n => Number(n.dataset.bidx), (got) => { if (got.length) choose(got); });
            KZContext.bind(listEl, (e) => {
                const row = e.target.closest('[data-bidx]');
                if (!row) return cardItems();
                const i = Number(row.dataset.bidx);
                if (!chosenBlocks().includes(i)) choose([i]);
                return blockItems();
            });
            KZContext.bind($('#tts-pasteboard'), (e) => {
                const i = e.target.closest('#tts-canvas') ? hitTest(e) : -1;
                if (i < 0) return cardItems();
                if (!chosenBlocks().includes(i)) choose([i]);
                return blockItems();
            });
            document.addEventListener('contextmenu', (e) => { if (!KZContext.typing(e.target)) e.preventDefault(); });
        }

        // Canvas click-to-select + direct mouse drag (reorder stacked blocks OR move freeform X/Y)
        const canvas = $('#tts-canvas');
        const canvasCoords = (ev) => {
            const rect = canvas.getBoundingClientRect();
            const x = (ev.clientX - rect.left) * (canvas.width / Math.max(1, rect.width));
            const y = (ev.clientY - rect.top) * (canvas.height / Math.max(1, rect.height));
            return { x, y };
        };
        const hitTest = (ev) => {
            const { x, y } = canvasCoords(ev);
            // Reverse order so topmost overlapping / free blocks win
            for (let i = state.blockRects.length - 1; i >= 0; i--) {
                const r = state.blockRects[i];
                if (x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h) return r.idx;
            }
            return -1;
        };
        canvas.addEventListener('pointerdown', (e) => {
            if (e.button !== 0) return;
            const h = hitTest(e);
            if (h < 0) return;
            const d = doc();
            const b = d.blocks[h];
            if (!b) return;
            multi.clear();
            state.selectedBlock = h;
            switchInspectorTab('block');
            renderBlockList(); renderBlockInspector();
            const lay = state.lastLayouts.find(l => l.idx === h);
            state.canvasDrag = {
                idx: h,
                free: !!b.free,
                pointerId: e.pointerId,
                startClientX: e.clientX,
                startClientY: e.clientY,
                origFx: Number(b.fx) || (lay ? lay.x : d.box.pad),
                origFy: Number(b.fy) || (lay ? lay.y : d.box.pad),
                moved: false,
                undoPushed: false,
                dropIdx: h,
                dropLineY: null,
            };
            try { canvas.setPointerCapture(e.pointerId); } catch {}
            canvas.style.cursor = 'grabbing';
            drawStage();
        });
        canvas.addEventListener('pointermove', (e) => {
            const drag = state.canvasDrag;
            if (drag) {
                const m = state.stageMetrics;
                const d = doc();
                const b = d && d.blocks[drag.idx];
                if (!m || !b) return;
                const dxPx = e.clientX - drag.startClientX;
                const dyPx = e.clientY - drag.startClientY;
                if (!drag.moved && Math.hypot(dxPx, dyPx) < 3) return;
                drag.moved = true;
                const rect = canvas.getBoundingClientRect();
                const scaleX = (canvas.width / Math.max(1, rect.width)) / Math.max(1, m.Z);
                const scaleY = (canvas.height / Math.max(1, rect.height)) / Math.max(1, m.Z);
                if (drag.free) {
                    if (!drag.undoPushed) { pushUndo(); drag.undoPushed = true; }
                    const nx = Math.max(0, Math.min(m.cardW - 4, Math.round(drag.origFx + dxPx * scaleX)));
                    const ny = Math.max(0, Math.min(freeBottom(doc()), Math.round(drag.origFy + dyPx * scaleY)));
                    b.fx = nx;
                    b.fy = ny;
                    const fxIn = $('#tts-bf-fx'), fyIn = $('#tts-bf-fy');
                    if (fxIn) fxIn.value = nx;
                    if (fyIn) fyIn.value = ny;
                    drawStage();
                } else {
                    const { y } = canvasCoords(e);
                    const cardRelY = (y / Math.max(1, m.Z)) - m.cardY;
                    const stacked = state.lastLayouts.filter(l => !l.free);
                    if (stacked.length) {
                        let targetIdx = stacked[stacked.length - 1].idx;
                        let lineY = stacked[stacked.length - 1].y + stacked[stacked.length - 1].h + 2;
                        let insertAfter = true;
                        for (const s of stacked) {
                            const mid = s.y + s.h / 2;
                            if (cardRelY < mid) {
                                targetIdx = s.idx;
                                lineY = s.y - 2;
                                insertAfter = false;
                                break;
                            }
                        }
                        drag.dropIdx = targetIdx;
                        drag.insertAfter = insertAfter;
                        drag.dropLineY = lineY;
                        drawStage();
                    }
                }
                return;
            }
            const h = hitTest(e);
            canvas.style.cursor = h >= 0 ? 'grab' : 'default';
            if (h !== state.hoverBlock) { state.hoverBlock = h; drawStage(); }
        });
        const finishCanvasDrag = () => {
            const drag = state.canvasDrag;
            if (!drag) return;
            state.canvasDrag = null;
            canvas.style.cursor = 'grab';
            if (drag.moved) {
                const d = doc();
                if (drag.free) {
                    persistLocal(); renderBlockList(); drawStage();
                } else if (drag.dropIdx != null) {
                    let toIdx = drag.insertAfter ? drag.dropIdx + 1 : drag.dropIdx;
                    const fromIdx = drag.idx;
                    if (fromIdx < toIdx) toIdx -= 1;
                    toIdx = Math.max(0, Math.min(d.blocks.length - 1, toIdx));
                    if (toIdx !== fromIdx) {
                        pushUndo();
                        const [mv] = d.blocks.splice(fromIdx, 1);
                        d.blocks.splice(toIdx, 0, mv);
                        state.selectedBlock = toIdx;
                        persistLocal(); renderAll();
                        return;
                    }
                    drawStage();
                }
            }
        };
        canvas.addEventListener('pointerup', finishCanvasDrag);
        canvas.addEventListener('pointercancel', finishCanvasDrag);
        canvas.addEventListener('mouseleave', () => {
            if (!state.canvasDrag && state.hoverBlock !== -1) { state.hoverBlock = -1; canvas.style.cursor = 'default'; drawStage(); }
        });

        // Block inspector edits
        const insp = $('#tts-block-fields');
        let lastInspInput = null;
        insp.addEventListener('focusin', (e) => {
            if (e.target && (e.target.tagName === 'TEXTAREA' || (e.target.tagName === 'INPUT' && e.target.type === 'text'))) {
                lastInspInput = e.target;
            }
        });
        const onInspEdit = (e) => {
            const d = doc();
            const t = e.target;
            const b = d.blocks[state.selectedBlock]; if (!b) return;
            if (t.dataset.bsCol != null) {
                const ci = Number(t.dataset.bsCol);
                if (b.cols && b.cols[ci]) { pushUndoDebounced(); b.cols[ci][t.dataset.bsK] = t.value; persistLocal(); renderBlockList(); drawStage(); }
                return;
            }
            const field = t.dataset.bf; if (!field) return;
            pushUndoDebounced();
            let val = t.type === 'checkbox' ? t.checked : t.value;
            if (t.dataset.num) val = Number(val);
            if (t.dataset.bool) val = val === 'true';
            if (field === 'free' && val && !b.free) {
                const lay = state.lastLayouts.find(l => l.idx === state.selectedBlock);
                if (lay) { b.fx = Math.round(lay.x); b.fy = Math.round(lay.y); }
                else { b.fx = d.box.pad || 8; b.fy = d.box.pad || 8; }
            }
            b[field] = val;
            if (field === 'free') {
                renderBlockInspector();
            } else if (t.type === 'range') {
                const st = t.closest('.tts-range-row') && t.closest('.tts-range-row').querySelector('strong');
                if (st) {
                    if (field === 'bgAlpha') st.textContent = `${Math.round(val * 100)}%`;
                    else if (field === 'stars') st.textContent = String(val);
                    else st.textContent = `${val}px`;
                }
            }
            if (field === 'icon') {
                b.iconDataUrl = '';
                b.iconPixelDoc = null;
                b.iconUseSprite = true;
                renderBlockInspector();
            }
            persistLocal(); renderBlockList(); drawStage();
        };
        insp.addEventListener('input', onInspEdit);
        insp.addEventListener('change', onInspEdit);
        const openBlockPapiPicker = () => {
            const b = doc().blocks[state.selectedBlock];
            if (!b || !window.PapiPicker || !window.PapiPicker.pick) { toast('Placeholder Picker unavailable', 'err'); return; }
            window.PapiPicker.pick({
                label: `${blockLabel(b.type)} Text`,
                extraGroups: buildTooltipExtraPapiGroups(),
                onPick: (it) => {
                    if (!it || !it.p) return;
                    let token = it.p;
                    if (/^MMO:/i.test(token)) {
                        const cleanKey = token.slice(4).toLowerCase().replace(/[^a-z0-9_]/g, '_');
                        const ph = ensurePlaceholders(doc());
                        if (!ph[cleanKey]) ph[cleanKey] = { source: token, preview: '' };
                        token = `{${cleanKey}}`;
                    }
                    const target = (lastInspInput && insp.contains(lastInspInput))
                        ? lastInspInput
                        : insp.querySelector('input[type="text"], textarea');
                    if (target) {
                        const start = target.selectionStart != null ? target.selectionStart : target.value.length;
                        const end = target.selectionEnd != null ? target.selectionEnd : target.value.length;
                        target.value = target.value.slice(0, start) + token + target.value.slice(end);
                        target.focus();
                        target.setSelectionRange(start + token.length, start + token.length);
                        target.dispatchEvent(new Event('input', { bubbles: true }));
                    }
                    renderPlaceholdersPanel();
                },
            });
        };
        $('#tts-blk-papi-btn').addEventListener('click', openBlockPapiPicker);
        insp.addEventListener('click', (e) => {
            const b = doc().blocks[state.selectedBlock]; if (!b) return;
            const insertTokenIntoInsp = (token) => {
                const target = (lastInspInput && insp.contains(lastInspInput))
                    ? lastInspInput
                    : insp.querySelector('input[type="text"], textarea');
                if (target) {
                    const start = target.selectionStart != null ? target.selectionStart : target.value.length;
                    const end = target.selectionEnd != null ? target.selectionEnd : target.value.length;
                    target.value = target.value.slice(0, start) + token + target.value.slice(end);
                    target.focus();
                    target.setSelectionRange(start + token.length, start + token.length);
                    target.dispatchEvent(new Event('input', { bubbles: true }));
                }
            };
            if (e.target.id === 'tts-var-browse') { openBlockPapiPicker(); return; }
            if (e.target.id === 'tts-var-manage') {
                switchInspectorTab('item');
                if ($('#tts-acc-ph')) $('#tts-acc-ph').open = true;
                renderPlaceholdersPanel();
                const nk = $('#tts-ph-new-key');
                if (nk) nk.focus();
                return;
            }
            const insBtn = e.target.closest('[data-insvar]');
            if (insBtn) {
                const token = insBtn.dataset.insvar;
                if (insBtn.dataset.insmmo && token.startsWith('{') && token.endsWith('}')) {
                    const k = token.slice(1, -1);
                    const ph = ensurePlaceholders(doc());
                    if (!ph[k]) ph[k] = { source: insBtn.dataset.insmmo, preview: '' };
                }
                insertTokenIntoInsp(token);
                return;
            }
            const fxBtn = e.target.closest('[data-setfx]');
            if (fxBtn) { pushUndo(); b.iconFx = fxBtn.dataset.setfx; persistLocal(); renderBlockInspector(); drawStage(); return; }
            const txtFxBtn = e.target.closest('[data-settxtfx]');
            if (txtFxBtn) { pushUndo(); b[txtFxBtn.dataset.settxtfx] = txtFxBtn.dataset.fxv; persistLocal(); renderBlockInspector(); drawStage(); return; }
            if (e.target.id === 'tts-hdr-assets') openAssetsModal('icon', b);
            else if (e.target.id === 'tts-hdr-pixel') openPixelStudioForIcon(b);
            else if (e.target.id === 'tts-hdr-upload') { state.pendingIconTarget = b; state.pendingUploadRole = 'icon'; $('#tts-icon-upload').value = ''; $('#tts-icon-upload').click(); }
            else if (e.target.id === 'tts-hdr-clear-img') { pushUndo(); b.iconDataUrl = ''; b.iconMeta = null; b.iconPixelDoc = null; b.iconUseSprite = false; persistLocal(); renderBlockInspector(); drawStage(); }
            else if (e.target.id === 'tts-blk-frame-pixel') openPixelStudioForBlockFrame(b);
            else if (e.target.id === 'tts-blk-frame-upload') { state.pendingIconTarget = b; state.pendingUploadRole = 'frame'; $('#tts-icon-upload').value = ''; $('#tts-icon-upload').click(); }
            else if (e.target.id === 'tts-blk-frame-clear') {
                pushUndo();
                b.panelPreset = 'none';
                b.frameDataUrl = ''; b.frameBgMeta = null;
                b.frameOverlayDataUrl = ''; b.frameOverlayMeta = null;
                b.framePixelDoc = null; b.importedFrameStyleId = '';
                if (b.type === 'box') { b.iconDataUrl = ''; b.iconPixelDoc = null; }
                persistLocal(); renderBlockInspector(); drawStage();
                toast('Reset inner frame to flat color', 'ok');
            }
            else if (e.target.id === 'tts-bs-add') { pushUndo(); b.cols.push({ val: '10', label: 'Stat', color: '#ffffff' }); persistLocal(); renderAll(); }
            else if (e.target.id === 'tts-bs-rem' && b.cols.length > 1) { pushUndo(); b.cols.pop(); persistLocal(); renderAll(); }
        });
        insp.addEventListener('toggle', (e) => {
            const det = e.target;
            if (det && det.dataset && det.dataset.isec) {
                if (!state.inspOpen) state.inspOpen = {};
                state.inspOpen[det.dataset.isec] = det.open;
            }
        }, true);
        insp.addEventListener('input', (e) => {
            if (e.target && e.target.type === 'color') {
                const pill = e.target.closest('.tts-color-pill');
                const code = pill && pill.querySelector('code');
                if (code) code.textContent = String(e.target.value || '').toUpperCase();
            }
        });
        insp.addEventListener('change', (e) => {
            if (e.target.id !== 'tts-blk-frame-preset') return;
            const b = doc().blocks[state.selectedBlock];
            if (!b) return;
            const val = e.target.value;
            pushUndo();
            if (val.startsWith('imp:')) {
                const stId = val.slice(4);
                const st = (state.importedStyles || []).find(s => s.id === stId);
                if (st) {
                    b.panelPreset = 'none';
                    b.importedFrameStyleId = st.id;
                    b.frameDataUrl = st.bgDataUrl || '';
                    b.frameBgMeta = st.bgMeta || null;
                    b.frameOverlayDataUrl = st.frameDataUrl || '';
                    b.frameOverlayMeta = st.frameMeta || null;
                    b.framePixelDoc = null;
                    const suggested = (st.frameMeta && st.frameMeta.border) || (st.bgMeta && st.bgMeta.border);
                    if (suggested) b.frameSlice = Math.min(24, suggested);
                }
            } else {
                const pDef = PANEL_PRESETS.find(p => p.id === val);
                b.panelPreset = val;
                b.importedFrameStyleId = '';
                b.frameDataUrl = ''; b.frameBgMeta = null;
                b.frameOverlayDataUrl = ''; b.frameOverlayMeta = null;
                b.framePixelDoc = null;
                if (pDef && pDef.border) b.frameSlice = pDef.border;
            }
            persistLocal(); renderBlockInspector(); drawStage();
        });
        $('#tts-icon-upload').addEventListener('change', (e) => {
            const f = e.target.files && e.target.files[0]; if (!f || !state.pendingIconTarget) return;
            const role = state.pendingUploadRole || 'icon';
            const r = new FileReader();
            r.onload = () => {
                pushUndo();
                if (role === 'frame') {
                    state.pendingIconTarget.frameDataUrl = String(r.result || '');
                    state.pendingIconTarget.frameBgMeta = null;
                    state.pendingIconTarget.frameOverlayDataUrl = '';
                    state.pendingIconTarget.frameOverlayMeta = null;
                    state.pendingIconTarget.importedFrameStyleId = '';
                    state.pendingIconTarget.panelPreset = 'none';
                    state.pendingIconTarget.framePixelDoc = null;
                    toast('Applied custom PNG inner frame', 'ok');
                } else {
                    state.pendingIconTarget.iconDataUrl = String(r.result || '');
                    state.pendingIconTarget.iconUseSprite = false;
                    state.pendingIconTarget.iconPixelDoc = null;
                }
                persistLocal(); renderBlockInspector(); drawStage();
            };
            r.readAsDataURL(f);
        });

        // Themes & Box/Meta inputs
        $('#tts-theme-grid').addEventListener('click', (e) => {
            const btn = e.target.closest('[data-theme]'); if (!btn) return;
            const t = THEMES.find(x => x.id === btn.dataset.theme); if (!t) return;
            pushUndo(); const d = doc();
            Object.assign(d.box, { bg: t.bg, rim: t.rim, accent: t.accent, text: t.text, label: t.label, card: t.card, frame: t.frame });
            for (const b of d.blocks) {
                if (b.type === 'header') { b.titleColor = t.accent; b.subColor = t.label; }
                else if (b.type === 'card') { b.titleColor = t.accent; b.edgeColor = t.accent; }
                else if (b.type === 'banner') { b.textColor = t.accent; b.bgColor = t.accent; }
                else if (b.type === 'bar') { b.fillColor = t.accent; }
                else if (b.type === 'divider') { b.color = t.rim; }
            }
            persistLocal(); renderAll(); toast(`Applied "${t.name}" look`, 'ok');
        });
        const bindBox = (sel, key, isNum) => $(sel).addEventListener('input', (e) => {
            pushUndoDebounced();
            doc().box[key] = e.target.type === 'checkbox' ? e.target.checked : (isNum ? Number(e.target.value) : e.target.value);
            syncDocMetaAndBox(); persistLocal(); drawStage();
        });
        bindBox('#tts-box-width', 'width', true); bindBox('#tts-box-minh', 'minHeight', true); bindBox('#tts-box-pad', 'pad', true); bindBox('#tts-box-gap', 'gap', true);
        bindBox('#tts-box-frame', 'frame', false); bindBox('#tts-box-res', 'resScale', true); bindBox('#tts-box-thai', 'thaiFont', false); bindBox('#tts-col-bg', 'bg', false); bindBox('#tts-col-rim', 'rim', false);
        bindBox('#tts-col-accent', 'accent', false); bindBox('#tts-col-text', 'text', false); bindBox('#tts-col-label', 'label', false);
        bindBox('#tts-col-card', 'card', false); bindBox('#tts-box-shadow', 'shadow', false);
        bindBox('#tts-box-slice', 'sliceBorder', true);

        // Background / Frame 9-Slice Presets + Pixel Studio + PNG upload
        $('#tts-panel-presets').addEventListener('click', (e) => {
            const tile = e.target.closest('[data-panelpreset]');
            if (!tile) return;
            const pid = tile.dataset.panelpreset;
            const pDef = PANEL_PRESETS.find(p => p.id === pid);
            pushUndo();
            doc().box.panelPreset = pid;
            doc().box.bgDataUrl = '';
            doc().box.bgMeta = null;
            doc().box.frameDataUrl = '';
            doc().box.frameMeta = null;
            doc().box.importedStyleId = '';
            doc().box.bgPixelDoc = null;
            if (pDef) doc().box.sliceBorder = pDef.border;
            persistLocal(); syncDocMetaAndBox(); drawStage();
            toast(`Applied "${pDef ? pDef.name : pid}" frame`, 'ok');
        });
        $('#tts-bg-import-pack').addEventListener('click', () => { $('#tts-style-pack-input').value = ''; $('#tts-style-pack-input').click(); });
        $('#tts-style-pack-input').addEventListener('change', (e) => {
            if (e.target.files && e.target.files.length) importTooltipStylePackFiles(e.target.files);
        });
        $('#tts-imported-styles').addEventListener('click', async (e) => {
            const del = e.target.closest('[data-impstyledel]');
            if (del) {
                e.stopPropagation();
                const idx = Number(del.dataset.impstyledel);
                state.importedStyles.splice(idx, 1);
                await saveImportedStylesToDb(state.importedStyles);
                renderImportedStyles();
                return;
            }
            const tile = e.target.closest('[data-impstyle]');
            if (tile) applyImportedStyleToDoc(state.importedStyles[Number(tile.dataset.impstyle)]);
        });
        $('#tts-imp-styles-clear').addEventListener('click', async () => {
            state.importedStyles = [];
            await saveImportedStylesToDb([]);
            renderImportedStyles();
            toast('Cleared imported styles', 'ok');
        });
        $('#tts-bg-pixel').addEventListener('click', openPixelStudioForBackground);
        $('#tts-bg-upload').addEventListener('click', () => { $('#tts-bg-upload-input').value = ''; $('#tts-bg-upload-input').click(); });
        $('#tts-bg-upload-input').addEventListener('change', (e) => {
            const f = e.target.files && e.target.files[0]; if (!f) return;
            const r = new FileReader();
            r.onload = () => {
                pushUndo();
                doc().box.bgDataUrl = String(r.result || '');
                doc().box.bgMeta = null;
                doc().box.frameDataUrl = '';
                doc().box.frameMeta = null;
                doc().box.importedStyleId = '';
                doc().box.panelPreset = 'none';
                doc().box.bgPixelDoc = null;
                persistLocal(); syncDocMetaAndBox(); drawStage();
                toast('Applied custom PNG tooltip background', 'ok');
            };
            r.readAsDataURL(f);
        });
        $('#tts-bg-clear').addEventListener('click', () => {
            pushUndo();
            doc().box.bgDataUrl = '';
            doc().box.bgMeta = null;
            doc().box.frameDataUrl = '';
            doc().box.frameMeta = null;
            doc().box.importedStyleId = '';
            doc().box.bgPixelDoc = null;
            doc().box.panelPreset = 'none';
            persistLocal(); syncDocMetaAndBox(); drawStage();
            toast('Reset tooltip frame to theme colors', 'ok');
        });

        const bindMeta = (sel, key) => $(sel).addEventListener('input', (e) => {
            pushUndoDebounced();
            doc()[key] = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
            syncDocMetaAndBox(); renderDocTabs(); refreshHeaderIconPreview(); persistLocal(); drawStage();
        });
        bindMeta('#tts-meta-id', 'id'); bindMeta('#tts-meta-name', 'name'); bindMeta('#tts-meta-mat', 'material');
        bindMeta('#tts-meta-model', 'itemModel'); bindMeta('#tts-meta-mmo', 'mmoRule'); bindMeta('#tts-meta-glint', 'glint');
        bindMeta('#tts-meta-export-9slice', 'export9Slice');

        const bindMmo = (sel, key) => $(sel).addEventListener('input', (e) => {
            pushUndoDebounced();
            const d = doc();
            const mi = ensureMmoItem(d);
            mi[key] = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
            if (mi.enabled) syncMmoPlaceholdersAndBlocks(d, key);
            syncDocMetaAndBox(); renderBlockList(); renderBlockInspector(); renderPlaceholdersPanel(); persistLocal(); drawStage();
        });
        bindMmo('#tts-rpg-plugin', 'plugin');
        $('#tts-rpg-plugin').addEventListener('change', (e) => {
            const d = doc();
            const mi = ensureMmoItem(d);
            const rp = getRpgPluginMeta(mi);
            const triggers = rp.triggers || MMO_CAST_MODES;
            // Remap existing abilities onto unique triggers supported by the newly selected plugin
            const used = new Set();
            for (const ab of (mi.abilities || [])) {
                if (!triggers.includes(ab.mode) || used.has(ab.mode)) {
                    const free = triggers.find(t => !used.has(t)) || triggers[0];
                    ab.mode = free;
                }
                used.add(ab.mode);
            }
            if (mi.enabled) syncMmoPlaceholdersAndBlocks(d, 'plugin');
            syncDocMetaAndBox(); renderPlaceholdersPanel(); persistLocal(); drawStage();
        });
        bindMmo('#tts-mmo-enable', 'enabled'); bindMmo('#tts-mmo-type', 'itemType'); bindMmo('#tts-mmo-id', 'itemId');
        bindMmo('#tts-mmo-reqlvl', 'requiredLevel'); bindMmo('#tts-mmo-dmg', 'attackDamage');
        bindMmo('#tts-mmo-crit', 'critChance'); bindMmo('#tts-mmo-spd', 'attackSpeed'); bindMmo('#tts-mmo-hp', 'maxHealth');
        bindMmo('#tts-mmo-lore', 'loreText');

        $('#tts-mmo-tier-sel').addEventListener('change', (e) => {
            const d = doc();
            const mi = ensureMmoItem(d);
            pushUndo();
            if (e.target.value === '__CUSTOM__') {
                mi._tierCustom = true;
                syncMmoTierSelect(mi);
                const ci = $('#tts-mmo-tier');
                if (ci) ci.focus();
            } else {
                mi._tierCustom = false;
                mi.tier = e.target.value;
                if (mi.enabled) syncMmoPlaceholdersAndBlocks(d, 'tier');
                syncMmoTierSelect(mi);
                renderBlockList(); renderBlockInspector(); renderPlaceholdersPanel(); persistLocal(); drawStage();
            }
        });
        $('#tts-mmo-tier').addEventListener('input', (e) => {
            pushUndoDebounced();
            const d = doc();
            const mi = ensureMmoItem(d);
            mi.tier = e.target.value;
            if (mi.enabled) syncMmoPlaceholdersAndBlocks(d, 'tier');
            renderPlaceholdersPanel(); persistLocal(); drawStage();
        });
        const commitCustomTier = () => {
            const ci = $('#tts-mmo-tier');
            if (!ci) return;
            const clean = saveCustomMmoTier(ci.value);
            if (!clean) { toast('Enter a tier name first (e.g. CELESTIAL)', 'err'); return; }
            const d = doc();
            const mi = ensureMmoItem(d);
            pushUndo();
            mi.tier = clean;
            mi._tierCustom = false;
            if (mi.enabled) syncMmoPlaceholdersAndBlocks(d, 'tier');
            syncMmoTierSelect(mi);
            renderBlockList(); renderBlockInspector(); renderPlaceholdersPanel(); persistLocal(); drawStage();
            toast(`Saved custom tier "${clean}"`, 'ok');
        };
        $('#tts-mmo-tier-save').addEventListener('click', commitCustomTier);
        $('#tts-mmo-tier').addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); commitCustomTier(); } });

        $('#tts-mmo-ab-toggle-all').addEventListener('click', (e) => {
            e.preventDefault();
            e.stopPropagation();
            const mi = ensureMmoItem(doc());
            const anyOpen = mi.abilities.some(a => !a._collapsed);
            mi.abilities.forEach(a => { a._collapsed = anyOpen; });
            if ($('#tts-mmo-ab-group')) $('#tts-mmo-ab-group').open = true;
            renderMmoAbilitiesList(mi, true);
            persistTabs();
        });
        $('#tts-mmo-ab-add').addEventListener('click', (e) => {
            e.preventDefault();
            e.stopPropagation();
            const d = doc();
            const mi = ensureMmoItem(d);
            const rp = getRpgPluginMeta(mi);
            const triggers = rp.triggers || MMO_CAST_MODES;
            const usedModes = new Set(mi.abilities.map(a => String(a.mode || triggers[0])));
            const nextMode = triggers.find(m => !usedModes.has(m));
            if (!nextMode) {
                toast(`All ${triggers.length} ${rp.label} triggers are already used on this item`, 'err');
                return;
            }
            pushUndo();
            if (mi.abilities.length >= 2) mi.abilities.forEach(a => { a._collapsed = true; });
            mi.abilities.push({ type: 'FIREBOLT', mode: nextMode, cooldown: '12', mana: '25', damage: '80', _collapsed: false });
            if ($('#tts-mmo-ab-group')) $('#tts-mmo-ab-group').open = true;
            const abNum = mi.abilities.length;
            addCardForMmoAbility(d, abNum);
            renderMmoAbilitiesList(mi, true);
            renderBlockList(); renderBlockInspector(); persistLocal(); drawStage();
            toast(`Added Ability ${abNum} (${nextMode}) + Ability Card`, 'ok');
            const sels = $$('#tts-mmo-ab-cards select[data-abk="typeSelect"]');
            if (sels.length) sels[sels.length - 1].focus();
        });
        $('#tts-mmo-ab-cards').addEventListener('toggle', (e) => {
            const card = e.target;
            if (!card || !card.classList || !card.classList.contains('tts-mmo-ab-card')) return;
            const mi = ensureMmoItem(doc());
            const ab = mi.abilities[Number(card.dataset.abidx)];
            if (ab) {
                ab._collapsed = !card.open;
                const toggleBtn = $('#tts-mmo-ab-toggle-all');
                if (toggleBtn) toggleBtn.textContent = mi.abilities.some(a => !a._collapsed) ? 'Collapse All' : 'Expand All';
                persistTabs();
            }
        }, true);
        const onMmoAbEdit = (e) => {
            const k = e.target.dataset.abk;
            const idx = e.target.dataset.abidx;
            if (!k || idx == null) return;
            const mi = ensureMmoItem(doc());
            const ab = mi.abilities[Number(idx)];
            if (!ab) return;
            pushUndoDebounced();
            if (k === 'typeSelect') {
                if (e.target.value === '__CUSTOM__') {
                    ab._custom = true;
                    renderMmoAbilitiesList(mi, true);
                    const customIn = $(`#tts-mmo-ab-cards input[data-abk="type"][data-abidx="${idx}"]`);
                    if (customIn) customIn.focus();
                } else {
                    ab._custom = false;
                    ab.type = e.target.value;
                    const abNum = Number(idx) + 1;
                    const linked = (doc().blocks || []).find(blk => blk.type === 'card' && blk.mmoAbilityIdx === abNum && !blk.iconDataUrl);
                    if (linked) linked.icon = guessAbilityIcon(ab.type, abNum);
                    renderMmoAbilitiesList(mi, true);
                }
            } else if (k === 'mode') {
                const nextMode = e.target.value;
                const conflict = mi.abilities.some((other, j) => j !== Number(idx) && String(other.mode || 'RIGHT_CLICK') === nextMode);
                if (conflict) {
                    toast(`Trigger ${nextMode} is already used by another ability on this item`, 'err');
                    renderMmoAbilitiesList(mi, true);
                    return;
                }
                ab.mode = nextMode;
                renderMmoAbilitiesList(mi, true);
            } else {
                ab[k] = e.target.value;
                if (k === 'type') {
                    const abNum = Number(idx) + 1;
                    const linked = (doc().blocks || []).find(blk => blk.type === 'card' && blk.mmoAbilityIdx === abNum && !blk.iconDataUrl);
                    if (linked) linked.icon = guessAbilityIcon(ab.type, abNum);
                }
            }
            renderPlaceholdersPanel(); persistLocal(); drawStage();
        };
        $('#tts-mmo-ab-cards').addEventListener('input', onMmoAbEdit);
        $('#tts-mmo-ab-cards').addEventListener('change', onMmoAbEdit);
        $('#tts-mmo-ab-cards').addEventListener('click', (e) => {
            const saveSk = e.target.closest('[data-absave]');
            if (saveSk) {
                e.preventDefault();
                e.stopPropagation();
                const idx = Number(saveSk.dataset.absave);
                const mi = ensureMmoItem(doc());
                const ab = mi.abilities[idx];
                const inp = $(`#tts-mmo-ab-cards input[data-abk="type"][data-abidx="${idx}"]`);
                const rawVal = inp ? inp.value : (ab ? ab.type : '');
                const saved = saveCustomPluginSkill(mi.plugin || 'mmoitems', rawVal);
                if (!saved) {
                    toast('Enter a custom skill ID first', 'err');
                    return;
                }
                if (ab) {
                    ab.type = saved;
                    ab._custom = false;
                    const abNum = idx + 1;
                    const linked = (doc().blocks || []).find(blk => blk.type === 'card' && blk.mmoAbilityIdx === abNum && !blk.iconDataUrl);
                    if (linked) linked.icon = guessAbilityIcon(saved, abNum);
                }
                renderMmoAbilitiesList(mi, true);
                renderPlaceholdersPanel(); persistLocal(); drawStage();
                toast(`Saved custom skill "${saved}"`, 'ok');
                return;
            }
            const addC = e.target.closest('[data-abcard]');
            if (addC) {
                e.preventDefault();
                e.stopPropagation();
                pushUndo();
                const d = doc();
                const abNum = Number(addC.dataset.abcard) + 1;
                addCardForMmoAbility(d, abNum);
                renderBlockList(); renderBlockInspector(); persistLocal(); drawStage();
                toast(`Added Ability ${abNum} Card to tooltip`, 'ok');
                return;
            }
            const del = e.target.closest('[data-abdel]');
            if (!del) return;
            e.preventDefault();
            e.stopPropagation();
            pushUndo();
            const d = doc();
            const mi = ensureMmoItem(d);
            const delIdx = Number(del.dataset.abdel);
            const removedNum = delIdx + 1;
            mi.abilities.splice(delIdx, 1);
            // Remove auto-linked Ability Card and re-index higher linked ability cards
            for (let i = d.blocks.length - 1; i >= 0; i--) {
                const blk = d.blocks[i];
                if (blk.mmoAbilityIdx === removedNum) {
                    d.blocks.splice(i, 1);
                } else if (blk.mmoAbilityIdx > removedNum) {
                    const oldN = blk.mmoAbilityIdx;
                    const newN = oldN - 1;
                    const re = new RegExp(`\\{ab${oldN}_(name|mode|cd|mana|dmg)\\}`, 'g');
                    const rep = (s) => typeof s === 'string' ? s.replace(re, `{ab${newN}_$1}`) : s;
                    blk.title = rep(blk.title); blk.subtitle = rep(blk.subtitle);
                    blk.rightTag = rep(blk.rightTag); blk.body = rep(blk.body);
                    blk.mmoAbilityIdx = newN;
                }
            }
            state.selectedBlock = Math.max(0, Math.min(state.selectedBlock, d.blocks.length - 1));
            renderMmoAbilitiesList(mi, true);
            renderBlockList(); renderBlockInspector(); persistLocal(); drawStage();
        });

        $('#tts-del-card-btn').addEventListener('click', () => {
            closeDoc(state.activeDoc);
        });

        document.addEventListener('keydown', (e) => {
            if (document.documentElement.classList.contains('kps-open') || document.querySelector('.kz-dlg-back')) return;
            const inInput = /^(INPUT|TEXTAREA|SELECT)$/.test((document.activeElement && document.activeElement.tagName) || '');
            const keyLow = e.key.toLowerCase();
            if (e.key === 'F11' && appWindow) { e.preventDefault(); appWindow.toggleMaximize().catch(() => {}); return; }
            if (e.key === 'Escape') {
                $$('.menu.open').forEach(m => m.classList.remove('open'));
                $('#tts-add-modal').hidden = true; $('#tts-tpl-modal').hidden = true;
                $('#tts-assets-modal').hidden = true; $('#tts-export-modal').hidden = true;
                $('#tts-open-modal').hidden = true;
                cardsDialog.run++; $('#tts-cards-modal').hidden = true;
                return;
            }
            if ((e.ctrlKey || e.metaKey) && keyLow === 's') { e.preventDefault(); saveProject(e.shiftKey); return; }
            if ((e.ctrlKey || e.metaKey) && keyLow === 'o') { e.preventDefault(); if (!anyOverlayOpen()) openProjectDialog(); return; }
            if ((e.ctrlKey || e.metaKey) && keyLow === 'e') { e.preventDefault(); openExportDialog(); return; }
            if ((e.ctrlKey || e.metaKey) && keyLow === 'n') { e.preventDefault(); createNewTooltip(); return; }
            if ((e.ctrlKey || e.metaKey) && !inInput) {
                if (keyLow === 'z' && e.shiftKey) { e.preventDefault(); redo(); return; }
                if (keyLow === 'z') { e.preventDefault(); undo(); return; }
                if (keyLow === 'y') { e.preventDefault(); redo(); return; }
            }
            if (inInput || anyOverlayOpen()) return;
            if (e.ctrlKey || e.metaKey) {
                const act = { c: copyBlocks, x: () => { if (copyBlocks()) deleteBlocks(); }, v: pasteBlocks, d: duplicateBlocks, a: () => choose(doc().blocks.map((b, i) => i)) }[keyLow];
                if (act && !(keyLow === 'c' && String(window.getSelection() || ''))) { e.preventDefault(); act(); return; }
            }
            if (keyLow === 'n') { e.preventDefault(); openAddModal(); }
            else if (keyLow === 'm') { e.preventDefault(); openTemplatesModal(); }
            else if (e.shiftKey && keyLow === 'p') { e.preventDefault(); openPixelStudioForIcon(doc().blocks[state.selectedBlock]); }
            else if (e.key === '+' || e.key === '=') { e.preventDefault(); state.zoom = Math.min(5, state.zoom + 1); drawStage(); }
            else if (e.key === '-' || e.key === '_') { e.preventDefault(); state.zoom = Math.max(1, state.zoom - 1); drawStage(); }
            else if (['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'].includes(e.key)) {
                const d = doc();
                const b = d && d.blocks[state.selectedBlock];
                if (b && b.free) {
                    e.preventDefault();
                    pushUndoDebounced();
                    const step = e.shiftKey ? 4 : 1;
                    if (e.key === 'ArrowLeft') b.fx = Math.max(0, (Number(b.fx) || 0) - step);
                    if (e.key === 'ArrowRight') b.fx = Math.min(layoutCard(d).W - 4, (Number(b.fx) || 0) + step);
                    if (e.key === 'ArrowUp') b.fy = Math.max(0, (Number(b.fy) || 0) - step);
                    if (e.key === 'ArrowDown') b.fy = Math.min(freeBottom(d), (Number(b.fy) || 0) + step);
                    const fxIn = $('#tts-bf-fx'), fyIn = $('#tts-bf-fy');
                    if (fxIn) fxIn.value = Math.round(b.fx);
                    if (fyIn) fyIn.value = Math.round(b.fy);
                    persistLocal(); drawStage();
                }
            } else if (e.key === 'Delete' || e.key === 'Backspace') {
                e.preventDefault();
                deleteBlocks();
            }
        });
    }

    /* ---------- For the MCP agent (tt_mcp_live.js) ---------- */
    /** Waits for every picture of these tooltips, so a drawing never shows stand-in sprites */
    async function loadPictures(docs) {
        const urls = new Set();
        for (const d of docs) {
            for (const o of [d.box, ...(d.blocks || [])]) for (const k of ['bgDataUrl', 'frameDataUrl', 'frameOverlayDataUrl', 'iconDataUrl']) if (typeof o[k] === 'string' && o[k].startsWith('data:')) urls.add(o[k]);
        }
        await Promise.all([...urls].map(u => new Promise((resolve) => {
            if (getLoadedImage(u)) { resolve(); return; }
            const im = state.imgCache.get(u);
            im.addEventListener('load', resolve, { once: true });
            im.addEventListener('error', resolve, { once: true });
        })));
    }

    /** The windows that hold on to a block would write into the old copy after an edit */
    function checkFree() {
        if (document.documentElement.classList.contains('kps-open')) throw new Error('Pixel Studio is open in the app: ask the user to save or close it first');
        if (!$('#tts-assets-modal').hidden) throw new Error('The Assets window is open in the app: ask the user to close it first');
    }

    const tabInfo = (d, i) => ({ tab: i, projectId: proj(d).pid, id: d.id, name: d.name, unsaved: proj(d).dirty, active: i === state.activeDoc });

    window.TTStudio = {
        notify: toast,
        current: () => { const { _uid, ...d } = deepClone(doc()); return d; },
        size: () => { const { W, H } = layoutCard(doc()); return { width: W, height: H }; },
        status() {
            const d = doc(), s = d.blocks[state.selectedBlock];
            return { workspace: 'tt', projectId: proj(d).pid, tooltip: d.id, name: d.name, unsaved: proj(d).dirty, blocks: d.blocks.length, selectedBlock: s ? { index: state.selectedBlock, type: s.type } : null, tabs: state.docs.map(tabInfo) };
        },
        edit(change) {
            checkFree();
            const next = deepClone(doc());
            const result = change(next);          // throws: nothing has changed
            pushUndo();
            state.docs[state.activeDoc] = next;
            const at = result && result.select != null ? result.select : (result && result.index != null ? result.index : state.selectedBlock);
            state.selectedBlock = Math.max(next.blocks.length ? 0 : -1, Math.min(at, next.blocks.length - 1));
            persistLocal(); renderAll();
            return result;
        },
        undo() { checkFree(); const n = state.undoStack.length; undo(); return n > 0; },
        redo() { checkFree(); const n = state.redoStack.length; redo(); return n > 0; },
        async save(name) {
            const id = String(name || '').trim().replace(/\s+/g, '_');
            if (id && id !== doc().id) window.TTStudio.edit((d) => { d.id = id; return {}; });
            await saveProject(false, true);
            return { projectId: proj(doc()).pid, name: projectName(doc()) };
        },
        async open({ id, tab }) {
            checkFree();
            if (tab != null) {
                if (!state.docs[tab]) throw new Error(`There is no tab ${tab} (0 to ${state.docs.length - 1})`);
                showDoc(tab);
            } else {
                await openProjectById(id);
                if (proj(doc()).pid !== id) throw new Error('The project was not opened: its file is damaged or the user said no');
            }
            return tabInfo(doc(), state.activeDoc);
        },
        /** A new tab; saved at once when a name is given */
        async create(data, name) {
            checkFree();
            const list = readTooltips(window.kzCheckImport ? window.kzCheckImport(data) : data, name);
            list.forEach(d => addDoc(d, null, true));
            if (name) await saveProject(false, true);
            return { ...tabInfo(doc(), state.activeDoc), blocks: doc().blocks.length };
        },
        /** Its project file was deleted: an open tab of it stays, as unsaved work */
        forget(pid) {
            const open = state.docs.filter(d => proj(d).pid === pid);
            open.forEach((d) => { const p = proj(d); p.pid = null; p.dirty = true; });
            if (open.length) { persistTabs(); renderDocTabs(); refreshSaveState(); }
            return { openTabs: open.length };
        },
        async otherIds() {
            const cur = doc(), pid = proj(cur).pid;
            const saved = await Backend.list().catch(() => []);
            return state.docs.filter(d => d !== cur).map(d => d.id).concat(saved.filter(p => p._id !== pid && !state.docs.some(d => proj(d).pid === p._id)).map(p => p.name));
        },
        async capture({ scale, view, overlay }) {
            const d = doc();
            await loadPictures([d]);
            const card = renderTooltipCard(d, false), { width: W, height: H } = card;
            const Z = Math.max(1, Math.min(4, Math.round(Number(scale) || 2)));
            const phone = H > 200 ? 200 / H : 1, all = view === 'all', gap = 12, top = all ? 14 : 0;
            const cols = [{ x: gap, k: 1, label: 'Java' }].concat(all ? [{ x: gap * 2 + W, k: 1, label: 'Bedrock PC' }, { x: gap * 3 + W * 2, k: phone, label: `Phone ${Math.round(phone * 100)}%` }] : []);
            const c = document.createElement('canvas');
            c.width = (all ? gap * 4 + W * 2 + Math.round(W * phone) : W + gap * 2) * Z;
            c.height = (H + gap * 2 + top) * Z;
            const g = c.getContext('2d');
            g.imageSmoothingEnabled = false;
            g.fillStyle = '#3a3f4a';
            g.fillRect(0, 0, c.width, c.height);
            for (const col of cols) {
                if (all) drawRuns(g, col.x * Z, gap * Z, parseRuns(col.label, '#ffffff'), Z, true);
                g.imageSmoothingEnabled = col.k !== 1;
                g.drawImage(card.canvas, col.x * Z, (gap + top) * Z, W * col.k * Z, H * col.k * Z);
            }
            if (overlay && overlay !== 'none') {
                for (const l of card.layouts) {
                    const x = (gap + l.x) * Z, y = (gap + top + l.y) * Z;
                    g.strokeStyle = l.free ? '#4ef095' : '#55e8ff';
                    g.lineWidth = 1;
                    g.strokeRect(x + 0.5, y + 0.5, l.w * Z - 1, l.h * Z - 1);
                    const tag = parseRuns(String(l.idx), '#000000');
                    g.fillStyle = g.strokeStyle;
                    g.fillRect(x + l.w * Z - measureRuns(tag, Z) - 3 * Z, y, measureRuns(tag, Z) + 3 * Z, 9 * Z);
                    drawRuns(g, x + l.w * Z - measureRuns(tag, Z) - Z, y + Z, tag, Z, false);
                }
            }
            return { workspace: 'tt', width: W, height: H, elementCount: d.blocks.length, tooltip: d.id, view: all ? 'all' : 'single', dataUrl: c.toDataURL('image/png') };
        },
        async export({ path, scope, targetPlugin, geyserPlatform }) {
            const docs = scope === 'all' ? state.docs : [doc()];
            const slugs = docs.map(d => String(d.id || 'tooltip').toLowerCase().replace(/[^a-z0-9_]/g, '_'));
            const twice = slugs.find((s, i) => slugs.indexOf(s) !== i);
            if (twice) throw new Error(`Two open tabs have the id "${twice}": one would replace the other`);
            await loadPictures(docs);
            const res = await syncAndExportBundle({ path, docs, targetPlugin, geyserPlatform });
            return { ...res, tooltips: slugs };
        },
        openPictures({ pages, title }) {
            checkFree();
            if (!window.KzPixelStudio) throw new Error('Pixel Studio is not loaded');
            const b = doc().blocks[state.selectedBlock];
            if (!b || !['header', 'image', 'card'].includes(b.type)) throw new Error('Select a header, image or ability card first: the picture becomes its icon');
            if (!Array.isArray(pages) || pages.length !== 1) throw new Error('Open one picture at a time in Tooltip Studio');
            window.KzPixelStudio.open({
                title: title || 'Tooltip icon from AI', saveLabel: 'Use as Tooltip Icon', name: pages[0].name, image: pages[0].doc ? undefined : pages[0].data, doc: pages[0].doc || undefined,
                onSave: async (result) => {
                    const s = await stitchPixelStudioFrames(result, 0);
                    if (!s.dataUrl) return;
                    pushUndo();
                    Object.assign(b, { iconDataUrl: s.dataUrl, iconMeta: s.meta, iconUseSprite: false, iconPixelDoc: (result && result.doc) || null });
                    persistLocal(); renderAll();
                },
            });
            return { opened: 1, workspace: 'tt', block: state.selectedBlock };
        },
        keepTabs() { if (!persistTabs() && state.docs.some(d => proj(d).dirty)) throw new Error('The open tooltips are too large to be kept while another tab is open: save them first (studio_save)'); },
    };

    function boot() {
        window.GS = window.GS || {};
        window.GS.toast = (msg, kind) => toast(msg, kind === 'error' ? 'err' : kind);
        loadDocs();
        loadImportedStyles();
        renderThemes();
        wireEvents();
        renderAll();
        // the fonts are read when text needs them: draw again once they are there
        if (document.fonts) Promise.all(Object.values(THAI_FONTS).map(f => document.fonts.load(`9px ${f.css}`, '\u0E01'))).then(drawStage).catch(() => {});
        refreshAssetsBadge();
        if (window.GS && window.GS.CustomAssets) {
            window.GS.CustomAssets.onUpdate(() => {
                refreshAssetsBadge();
                if (!$('#tts-assets-modal').hidden) renderAssetsModal($('#tts-assets-search').value);
            });
        }
        if (window.GS && window.GS.Items) {
            window.GS.Items.onUpdate(() => {
                refreshAssetsBadge();
                renderBlockInspector();
                drawStage();
                if (!$('#tts-assets-modal').hidden) renderAssetsModal($('#tts-assets-search').value);
                if (!$('#tts-tpl-modal').hidden) renderTemplatesGrid($('#tts-tpl-search') ? $('#tts-tpl-search').value : '');
            });
            window.GS.Items.autoStart();
        }
        setInterval(() => {
            state.animFrame = (state.animFrame + 1) % 20;
            state.animTick = (state.animTick + 1) % 100000;
            drawStage();
        }, 84);
    }

    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
    else boot();
})();
