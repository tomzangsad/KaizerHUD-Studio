/* ========================================
   GUI Studio - Import Minecraft dialogs (data pack + resource pack, e.g. made with RP Engine) as menu pages.
   Rust reads the packs and lays the pages out (src-tauri/src/j2b/dialog.rs); this turns them into a project.
   ======================================== */
(function () {
    'use strict';

    const GS = window.GS = window.GS || {};
    const ROW = 9;
    // Bedrock wants pack paths under 80 characters: textures/<set>_gui/ctrl_<menu>_<element>_s<n>.png
    const MAX_SET = 19, MAX_MENU = 22;

    const cut = (s, n) => s.slice(0, n).replace(/_+$/, '');

    function dataSize(src) { return { data: src.data, w: src.w, h: src.h }; }

    /** One imported page -> a Real mouse menu page. Pictures go into p.images. */
    function pageToMenu(p, page) {
        const M = GS.Model;
        const m = M.newMenu(page.id, page.title || page.id);
        m.javaMode = 'mouse';
        m.width = M.clamp(page.width, 16, M.MAX_SIDE);
        m.height = M.clamp(Math.ceil(page.height / ROW) * ROW, 18, M.MAX_SIDE - M.MAX_SIDE % ROW);
        m.mouseClose = page.closeLabel || 'Close';
        // the page is drawn exactly as it was made: no opening or cascade animation
        m.motion = { open: 'none', openMs: 0, cascade: 'none', cascadeMs: 0, cascadeGap: 35 };
        const add = (type, name, box, fields) => {
            const e = Object.assign(M.newElement(type), { name, x: box.x, y: box.y, w: Math.max(1, box.w), h: Math.max(1, box.h) }, fields);
            m.elements.push(e);
            return e;
        };
        if (page.background) {
            const id = M.addImage(p, Object.assign({ name: `${page.id}_background` }, dataSize(page.background), { res: Math.max(1, Math.round(page.background.w / page.width)) }));
            add('image', 'Background', { x: 0, y: 0, w: page.width, h: page.height }, { image: id, detail: 1 });
        }
        (page.texts || []).forEach((t, i) => add('text', `Text ${i + 1}`, t, {
            text: t.text, color: t.color, shadow: !!t.shadow, align: 'left', scale: 1
        }));
        (page.controls || []).forEach(c => {
            const stateImages = {};
            c.values.forEach(v => {
                const im = c.images[v];
                if (im) stateImages[v] = M.addImage(p, { name: `${page.id}_${c.name}_${v}`, data: im.data, w: im.w, h: im.h, res: Math.max(1, Math.round(im.w / c.w)) });
            });
            add('control', c.name, c, Object.assign(GS.Controls.defaultsFor('sprites'), {
                w: c.w, h: c.h, varName: c.name, choices: c.values.slice(), defaultValue: c.values[0],
                stateImages, zones: c.zones.map(z => Object.assign({}, z)), zoneSize: [c.w, c.h], tooltip: c.tooltip || ''
            }));
        });
        (page.areas || []).forEach((a, i) => add('button', `Area ${i + 1}`, a, {
            label: '', image: null, actions: a.actions.slice(), tooltip: a.tooltip || '', closeOnClick: false
        }));
        (page.buttons || []).forEach((b, i) => {
            const id = M.addImage(p, { name: `button_${b.w}x${b.h}`, data: b.image, w: b.w, h: b.h, res: 1 });
            add('button', b.label || `Button ${i + 1}`, b, {
                label: b.label || '', image: id, actions: b.actions.slice(), tooltip: b.tooltip || '', closeOnClick: false
            });
        });
        return m;
    }

    /** Result of gui_import_dialogs -> a GUI project (normalized), or null when there is no page */
    function toProject(res) {
        const M = GS.Model;
        if (!res || !Array.isArray(res.pages) || !res.pages.length) return null;
        const p = M.newProject();
        p.namespace = cut(M.slug(`dlg_${res.pages[0].id}`, 'dialogs'), MAX_SET);
        // shortened page ids stay unique, and the links between pages follow
        const ids = {}, taken = new Set();
        res.pages.forEach(page => {
            const base = cut(M.slug(page.id, 'page'), MAX_MENU);
            let id = base;
            for (let n = 2; taken.has(id); n++) id = `${cut(base, MAX_MENU - 1 - String(n).length)}_${n}`;
            taken.add(id);
            ids[page.id] = id;
        });
        const relink = (list) => list.map(a => {
            const m = /^open:(.+)$/.exec(a);
            return m && ids[m[1]] ? `open:${ids[m[1]]}` : a;
        });
        p.menus = res.pages.map(page => pageToMenu(p, Object.assign({}, page, {
            id: ids[page.id],
            areas: (page.areas || []).map(a => Object.assign({}, a, { actions: relink(a.actions) })),
            buttons: (page.buttons || []).map(b => Object.assign({}, b, { actions: relink(b.actions) }))
        })));
        return M.normalize(p);
    }

    GS.DialogImport = { toProject };
})();
