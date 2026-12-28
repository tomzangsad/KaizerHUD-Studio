/* ========================================
   KaizerHUD Studio - Live MCP agent of Tooltip Studio
   Every edit is one Undo step and leaves the tab unsaved, like an edit by hand. The edits themselves are in
   tooltip_ops.js, which the MCP server also runs on saved files while the app is closed.
   ======================================== */
(function () {
    'use strict';

    const Ops = window.KzTooltipOps;
    const T = window.TTStudio;
    const plural = (n, word) => `${n} ${word}${n === 1 ? '' : 's'}`;

    const EDITS = { 'tt.set_style': 'setStyle', 'tt.set_item': 'setItem', 'tt.set_rpg': 'setRpg', 'tt.edit_blocks': 'editBlocks', 'tt.set_picture': 'setPicture' };

    function edited(method, args) {
        const result = T.edit(d => Ops[EDITS[method]](d, args));
        const { select, ...rest } = result;
        const now = T.current();
        T.notify(`AI: ${method === 'tt.edit_blocks' ? plural(args.ops.length, 'block edit') : method.slice(3).replace('_', ' ')}`);
        return { ...rest, tooltip: now.id, size: T.size(), blocks: now.blocks.length, unsaved: true };
    }

    /** SVG markup -> PNG, for icons and backgrounds the AI writes as SVG */
    async function renderSvg({ svg, width, height, scale, crisp }) {
        const size = (v) => Math.max(4, Math.min(1024, Math.round(Number(v) || 64)));
        const w = size(width), h = size(height), k = Math.max(1, Math.min(4, Math.round(Number(scale) || 1)));
        if (!/<svg/i.test(String(svg || ''))) throw new Error('svg must contain an <svg> element');
        const img = new Image();
        await new Promise((resolve, reject) => {
            img.onload = resolve;
            img.onerror = () => reject(new Error('The SVG could not be drawn: check its markup and xmlns="http://www.w3.org/2000/svg"'));
            img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(String(svg).trim());
        });
        const c = document.createElement('canvas');
        c.width = w * k; c.height = h * k;
        const g = c.getContext('2d');
        g.imageSmoothingEnabled = !crisp;
        g.drawImage(img, 0, 0, c.width, c.height);
        return { width: w, height: h, texWidth: c.width, texHeight: c.height, scale: k, dataUrl: c.toDataURL('image/png') };
    }

    async function dispatch(method, params) {
        if (EDITS[method]) return edited(method, params.args || params);
        switch (method) {
            case 'studio.status': return T.status();
            case 'studio.undo': return { ok: T.undo(), workspace: 'tt' };
            case 'studio.redo': return { ok: T.redo(), workspace: 'tt' };
            case 'studio.save': return T.save(params.name);
            case 'studio.capture_preview': return T.capture(params);
            case 'tt.get': {
                const d = T.current();
                return { projectId: T.status().projectId, data: d };
            }
            case 'tt.review': return Ops.review(T.current(), await T.otherIds());
            case 'tt.open': return T.open(params);
            case 'tt.new': return T.create(params.data, params.name);
            case 'tt.deleted': return T.forget(params.id);
            case 'tt.export': return T.export(params);
            case 'pixel.read': return { pages: window.KzPixelStudio && window.KzPixelStudio.isOpen() ? window.KzPixelStudio.snapshot() : [] };
            case 'pixel.open': return T.openPictures(params);
            case 'art.render_svg': return renderSvg(params);
            default: throw new Error(`${method} is not available in Tooltip Studio. Switch with studio_switch_workspace first.`);
        }
    }

    window.KzMcpShell.start({
        workspace: 'tt',
        title: 'Tooltip Studio',
        about: 'AI edits appear on the open tooltip. Undo takes them back one by one; nothing is saved until you or the AI save it.',
        dispatch,
        notify: T.notify,
        beforeLeave: T.keepTabs,
    });
})();
