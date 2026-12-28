/* The J2B tab has no AI tools yet. It answers at once, so a command does not wait for its timeout. */
window.KzMcpShell.start({
    workspace: 'j2b',
    title: 'J2B',
    about: 'This tab has no AI tools yet. The HUD, GUI, DLG and TT tabs have.',
    notify: (msg) => { const el = document.getElementById('j2b-status'); if (el) el.textContent = msg; },
    dispatch: async (method) => {
        if (method === 'studio.status') return { workspace: 'j2b', note: 'The J2B tab has no AI tools. Use studio_switch_workspace (hud, gui, dlg, tt).' };
        throw new Error('The J2B tab has no AI tools. Use studio_switch_workspace first (hud, gui, dlg, tt).');
    },
});
