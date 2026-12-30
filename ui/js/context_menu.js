/**
 * Right-click menus and drag-to-select for lists, shared by HUD, GUI, J2B, Dialogue and Tooltip Studio.
 *
 *   KZContext.bind(root, (event) => items | null)      items: { label, key, run, disabled, danger } or '-' (a line)
 *   KZContext.pick(set, key, keys, event)              click with Ctrl / Shift in a list of keys
 *   KZContext.marquee(root, selector, keyOf, onSelect) drag on an empty spot of root: everything the box touches
 */
(function () {
    'use strict';
    let open = null;

    const typing = (t) => !!t && (/^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName || '') || t.isContentEditable);

    function close() {
        if (!open) return;
        open.remove();
        open = null;
        document.removeEventListener('mousedown', outside, true);
        document.removeEventListener('keydown', onKey, true);
        window.removeEventListener('blur', close);
        window.removeEventListener('wheel', close, true);
        window.removeEventListener('resize', close);
    }
    const outside = (e) => { if (open && !open.contains(e.target)) close(); };
    const buttons = () => [...open.querySelectorAll('button:not(:disabled)')];
    function onKey(e) {
        if (!open) return;
        const list = buttons(), at = list.indexOf(document.activeElement);
        if (e.key === 'Escape') close();
        else if (e.key === 'ArrowDown') list[(at + 1) % list.length]?.focus();
        else if (e.key === 'ArrowUp') list[(at - 1 + list.length) % list.length]?.focus();
        else if ((e.key === 'Enter' || e.key === ' ') && at >= 0) list[at].click();
        else { close(); return; }   // any other key closes the menu and does what it always does
        e.preventDefault();
        e.stopPropagation();
    }

    function show(x, y, items) {
        close();
        // no line at the top, at the end, or twice in a row
        const list = (items || []).filter(Boolean).filter((it, i, a) => it !== '-' || (i > 0 && i < a.length - 1 && a[i - 1] !== '-'));
        if (!list.length) return;
        const box = document.createElement('div');
        box.className = 'menu-pop kz-ctx';
        box.setAttribute('role', 'menu');
        list.forEach(it => {
            if (it === '-') { box.appendChild(document.createElement('hr')); return; }
            const b = document.createElement('button');
            b.type = 'button';
            b.setAttribute('role', 'menuitem');
            b.disabled = !!it.disabled;
            if (it.danger) b.className = 'danger';
            const s = document.createElement('span');
            s.textContent = it.label;
            b.appendChild(s);
            if (it.key) { const k = document.createElement('kbd'); k.textContent = it.key; b.appendChild(k); }
            b.addEventListener('click', () => { close(); it.run(); });
            box.appendChild(b);
        });
        document.body.appendChild(box);
        open = box;
        const r = box.getBoundingClientRect();
        box.style.left = Math.max(4, Math.min(x, window.innerWidth - r.width - 6)) + 'px';
        box.style.top = Math.max(4, Math.min(y, window.innerHeight - r.height - 6)) + 'px';
        document.addEventListener('mousedown', outside, true);
        document.addEventListener('keydown', onKey, true);
        window.addEventListener('blur', close);
        window.addEventListener('wheel', close, true);
        window.addEventListener('resize', close);
    }

    function bind(root, itemsFor) {
        if (!root) return;
        root.addEventListener('contextmenu', (e) => {
            if (typing(e.target) || e.defaultPrevented) return;   // text fields keep the menu of the system
            const items = itemsFor(e);
            if (!items) return;
            e.preventDefault();
            e.stopPropagation();
            show(e.clientX, e.clientY, items);
        });
    }

    /** @returns {boolean} false: a plain click, the caller selects the one */
    function pick(set, key, keys, e, last) {
        if (e.shiftKey && last != null && keys.includes(last)) {
            const a = keys.indexOf(last), b = keys.indexOf(key);
            keys.slice(Math.min(a, b), Math.max(a, b) + 1).forEach(k => set.add(k));
            return true;
        }
        if (e.ctrlKey || e.metaKey) {
            if (set.has(key)) set.delete(key); else set.add(key);
            return true;
        }
        return false;
    }

    function marquee(root, selector, keyOf, onSelect) {
        if (!root) return;
        root.addEventListener('mousedown', (e) => {
            if (e.button !== 0 || typing(e.target) || e.target.closest(selector) || e.target.closest('button, a, input, [data-no-marquee]')) return;
            // the scroll bar of the list is not an empty spot
            const rr = root.getBoundingClientRect();
            if (e.clientX > rr.left + root.clientWidth || e.clientY > rr.top + root.clientHeight) return;
            const x0 = e.clientX, y0 = e.clientY, add = e.ctrlKey || e.shiftKey || e.metaKey;
            let box = null;
            const hits = () => {
                const b = box.getBoundingClientRect();
                return [...root.querySelectorAll(selector)].filter(n => { const r = n.getBoundingClientRect(); return r.width && r.left < b.right && r.right > b.left && r.top < b.bottom && r.bottom > b.top; }).map(keyOf);
            };
            const move = (m) => {
                if (!box) {
                    if (Math.abs(m.clientX - x0) < 4 && Math.abs(m.clientY - y0) < 4) return;
                    box = document.createElement('div');
                    box.className = 'kz-marquee';
                    document.body.appendChild(box);
                }
                Object.assign(box.style, { left: Math.min(x0, m.clientX) + 'px', top: Math.min(y0, m.clientY) + 'px', width: Math.abs(m.clientX - x0) + 'px', height: Math.abs(m.clientY - y0) + 'px' });
                m.preventDefault();
            };
            const up = () => {
                window.removeEventListener('mousemove', move);
                window.removeEventListener('mouseup', up);
                const got = box ? hits() : [];
                if (box) box.remove();
                if (box || !add) onSelect(got, add);
            };
            window.addEventListener('mousemove', move);
            window.addEventListener('mouseup', up);
        });
    }

    window.KZContext = { bind, show, close, pick, marquee, typing, isOpen: () => !!open };
})();
