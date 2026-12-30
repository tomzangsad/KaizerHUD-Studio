/* ========================================
   Which open tabs go into an export

   GUI, Dialogue and Tooltip Studio list their open tabs in the Export window,
   each with a checkbox. All are ticked at first; "All" and "Only this tab" tick for you.
   ======================================== */
(function () {
    'use strict';

    const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

    /**
     * rows: [{ name, note }] in tab order, active: index of the tab in front.
     * o: { fieldset, check, muted } = the page's own classes, together = what several tabs become, alone = what one tab becomes
     */
    function create(rows, active, o) {
        const picked = new Set(rows.map((_, i) => i));
        const list = () => [...picked].sort((a, b) => a - b);

        function status() {
            const n = picked.size;
            if (!n) return 'Tick at least one tab.';
            return `${n} of ${rows.length} tabs: ${n === 1 ? o.alone : o.together}`;
        }

        const html = () => `<fieldset class="${o.fieldset}" id="kz-export-tabs">
            <legend>What to export</legend>
            <div class="kz-xt-list">${rows.map((r, i) => `<label class="${o.check}"><input type="checkbox" data-xt="${i}" checked> <span><b>${esc(r.name)}</b> <em>${i === active ? '(this tab) ' : ''}${r.note ? '— ' + esc(r.note) : ''}</em></span></label>`).join('')}</div>
            <div class="kz-xt-bar">
                <button type="button" class="ghost-btn small" data-xt-all>All</button>
                <button type="button" class="ghost-btn small" data-xt-one>Only this tab</button>
                <span class="${o.muted}" data-xt-status>${esc(status())}</span>
            </div>
        </fieldset>`;

        function bind(root, onChange) {
            const box = root.querySelector('#kz-export-tabs');
            if (!box) return;
            const changed = () => {
                box.querySelectorAll('[data-xt]').forEach((x) => { x.checked = picked.has(+x.dataset.xt); });
                box.querySelector('[data-xt-status]').textContent = status();
                onChange();
            };
            const only = (idx) => { picked.clear(); idx.forEach((i) => picked.add(i)); changed(); };
            box.addEventListener('change', (e) => {
                const x = e.target.closest('[data-xt]');
                if (!x) return;
                if (x.checked) picked.add(+x.dataset.xt); else picked.delete(+x.dataset.xt);
                changed();
            });
            box.querySelector('[data-xt-all]').addEventListener('click', () => only(rows.map((_, i) => i)));
            box.querySelector('[data-xt-one]').addEventListener('click', () => only([active]));
        }

        return { list, html, bind, has: (i) => picked.has(i), get size() { return picked.size; } };
    }

    window.ExportTabs = { create };
})();
