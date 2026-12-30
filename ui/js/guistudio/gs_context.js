/** GUI Studio: right-click menus of the page, the layers and the list of pages */
(function () {
    'use strict';
    const GS = window.GS = window.GS || {};
    const C = window.KZContext;
    if (!C) return;
    const E = GS.Editor, M = GS.Model;
    const $ = (s) => document.querySelector(s);
    const it = (label, key, run, more) => Object.assign({ label, key, run }, more);

    /** The selected elements to the very front or back, in the order they have now */
    function toEnd(front) {
        const m = E.menu(), ids = E.selIds();
        if (!ids.length) return;
        E.checkpoint();
        const sel = m.elements.filter(e => ids.includes(e.id)), rest = m.elements.filter(e => !ids.includes(e.id));
        m.elements = front ? rest.concat(sel) : sel.concat(rest);
        E.changed();
    }
    function setAll(key, value) {
        E.checkpoint();
        E.selElements().forEach(e => { e[key] = value; });
        if (value) E.setSel([]);   // a locked or hidden element cannot be picked on the page
        E.changed();
    }

    function elementItems(at) {
        const els = E.selElements(), one = els.length === 1 ? els[0] : null, n = els.length > 1 ? ` ${els.length}` : '';
        const run = (cmd) => () => GS.run(cmd);
        const grouped = els.some(e => e.group);
        return [
            it('Cut' + n, 'Ctrl+X', () => E.cut()),
            it('Copy' + n, 'Ctrl+C', () => E.copy()),
            it(at ? 'Paste here' : 'Paste', 'Ctrl+V', () => E.paste(at), { disabled: !E.clipboard }),
            it('Duplicate' + n, 'Ctrl+D', () => E.duplicate()),
            '-',
            it('Bring to front', '', () => toEnd(true)),
            it('Bring forward', '', run('layer-up')),
            it('Send backward', '', run('layer-down')),
            it('Send to back', '', () => toEnd(false)),
            '-',
            els.length > 1 ? it('Group', 'Ctrl+G', run('group')) : null,
            grouped ? it('Ungroup', 'Ctrl+Shift+G', run('ungroup')) : null,
            it('Center horizontally', '', run('center-h')),
            it('Center vertically', '', run('center-v')),
            one && one.image && one.type !== 'item' ? it('Size to image', '', run('fit-image')) : null,
            '-',
            it(els.every(e => e.locked) ? 'Unlock' : 'Lock', '', () => setAll('locked', !els.every(e => e.locked))),
            it(els.every(e => e.hidden) ? 'Show' : 'Hide', '', () => setAll('hidden', !els.every(e => e.hidden))),
            '-',
            it('Delete' + n, 'Del', () => E.remove(), { danger: true })
        ];
    }
    function pageItems(at) {
        const run = (cmd) => () => GS.run(cmd), hasLocked = E.menu().elements.some(e => e.locked);
        return [
            it(at ? 'Paste here' : 'Paste', 'Ctrl+V', () => E.paste(at), { disabled: !E.clipboard }),
            it('Select all', 'Ctrl+A', run('select-all')),
            hasLocked ? it('Unlock everything on this page', '', () => { E.checkpoint(); E.menu().elements.forEach(e => { e.locked = false; }); E.changed(); }) : null,
            '-',
            it('Add button', 'B', run('add-button')),
            it('Add text', 'T', run('add-text')),
            it('Add panel', 'I', run('add-image')),
            it('Add item / 3D model…', 'K', run('add-item')),
            it('Add input box', 'N', run('add-input')),
            it('Menu from template…', 'M', run('templates')),
            '-',
            it('Undo', 'Ctrl+Z', run('undo')),
            it('Fit to window', 'Ctrl+0', run('zoom-fit')),
            it('Preview', 'P', run('preview'))
        ];
    }

    /** Selects what was right-clicked, unless it is part of the selection already */
    function choose(id) {
        if (E.isSel(id)) return;
        const m = E.menu(), e = E.element(id), g = e && M.groupOf(m, e);
        if (g && E.enteredGroup !== g.id) {
            E.setSel(m.elements.filter(x => x.group === g.id).map(x => x.id), id);
            E.activeGroup = g.id;
        } else E.setSel([id]);
        E.renderAll();
    }

    C.bind($('#gs-pasteboard'), (ev) => {
        if (E.previewMode) return [it('Leave preview', 'P', () => GS.run('preview'))];
        const r = $('#gs-screen').getBoundingClientRect();
        const at = { x: (ev.clientX - r.left) / E.zoom, y: (ev.clientY - r.top) / E.zoom };
        const div = ev.target.closest('.gs-el'), e = div && E.element(div.dataset.id);
        if (e && !e.locked) { choose(e.id); return elementItems(at); }
        // an empty spot inside the box of several selected ones is still about them
        const b = E.selIds().length > 1 && E.selBounds();
        if (b && at.x >= b.x && at.y >= b.y && at.x < b.x + b.w && at.y < b.y + b.h) return elementItems(at);
        return pageItems(at);
    });

    C.bind($('#gs-layer-list'), (ev) => {
        const li = ev.target.closest('li[data-id]'), gl = ev.target.closest('li[data-group]');
        if (li) { if (!E.isSel(li.dataset.id)) { E.setSel([li.dataset.id]); E.renderAll(); } return elementItems(null); }
        if (gl) {
            const ids = E.menu().elements.filter(x => x.group === gl.dataset.group).map(x => x.id);
            if (!ids.length) return null;
            E.setSel(ids, ids[0]); E.activeGroup = gl.dataset.group; E.renderAll();
            return elementItems(null);
        }
        return pageItems(null);
    });

    C.bind($('#gs-page-list'), (ev) => {
        const li = ev.target.closest('li[data-i]'), i = li ? Number(li.dataset.i) : -1;
        if (i >= 0 && i !== E.menuIndex) E.selectMenu(i);
        return [
            it('Copy page', '', () => E.copyPage(), { disabled: i < 0 }),
            it('Paste page', '', () => E.pastePage(), { disabled: !E.pageClipboard }),
            it('Duplicate page', '', () => GS.run('dup-menu'), { disabled: i < 0 }),
            '-',
            it('New page', 'Ctrl+M', () => GS.run('add-menu')),
            it('Page from template…', 'M', () => GS.run('templates')),
            it('UI flow…', '', () => GS.run('ui-flow')),
            '-',
            it('Delete page', '', () => GS.run('del-menu'), { danger: true, disabled: i < 0 || E.project.menus.length < 2 })
        ];
    });

    // no menu of the web view anywhere else in the window
    document.addEventListener('contextmenu', (e) => { if (!C.typing(e.target)) e.preventDefault(); });
})();
