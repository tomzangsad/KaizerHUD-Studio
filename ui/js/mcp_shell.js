/* ========================================
   KaizerHUD Studio - MCP pill, connect dialog and request loop
   Used by the tabs without a live agent of their own (Tooltip Studio, J2B). HUD / GUI: mcp_live.js, Dialogue:
   dlg_mcp_live.js. KzMcpShell.start({ workspace, title, dispatch(method, params), notify(message, kind) })
   ======================================== */
(function () {
    'use strict';

    const TAURI = window.__TAURI__;
    const PAGES = { hud: 'index.html', gui: 'gui.html', dlg: 'dialogue.html', tt: 'tooltip.html', j2b: 'j2b.html' };
    const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    const recent = [];
    let conf = null, info = {}, pillTimer = null;

    function invoke(cmd, args) {
        if (!TAURI || !TAURI.core || typeof TAURI.core.invoke !== 'function') return Promise.reject(new Error('The desktop app is not available'));
        return TAURI.core.invoke(cmd, args || {});
    }

    function addPill() {
        const controls = document.getElementById('window-controls');
        if (!controls || document.getElementById('kz-mcp-pill')) return;
        const pill = document.createElement('button');
        pill.id = 'kz-mcp-pill';
        pill.className = 'tb-mcp-pill';
        pill.type = 'button';
        pill.title = 'AI MCP Live Bridge: click for the config and the last AI actions';
        pill.innerHTML = '<span class="kz-mcp-dot"></span><span id="kz-mcp-pill-label">MCP</span>';
        pill.addEventListener('mousedown', (e) => e.stopPropagation());
        pill.addEventListener('click', openConnectDialog);
        controls.parentNode.insertBefore(pill, controls);
    }

    function pulse(label) {
        const pill = document.getElementById('kz-mcp-pill'), text = document.getElementById('kz-mcp-pill-label');
        if (!pill || !text) return;
        pill.classList.add('busy');
        text.textContent = `MCP \u00B7 ${label}`;
        setTimeout(() => pill.classList.remove('busy'), 700);
        clearTimeout(pillTimer);
        pillTimer = setTimeout(() => { text.textContent = 'MCP'; }, 2600);
    }

    async function openConnectDialog() {
        try { info = await invoke('mcp_bridge_info'); } catch (e) { /* page opened outside the app */ }
        const snippet = JSON.stringify({ mcpServers: { 'kaizer-studio': { command: 'node', args: [info.mcpServerPath || '<path-to-kaizer-studio-mcp>/index.mjs'] } } }, null, 2);
        const list = recent.length ? recent.slice(0, 20) : (Array.isArray(info.recentActions) ? info.recentActions.slice(0, 15) : []);
        const rows = list.length
            ? list.map(a => `<div class="kz-mcp-log-row ${a.ok ? 'ok' : 'err'}"><code>${esc(a.time ? `[${a.time}] ${a.method}` : a.method)}</code><span>${esc(a.summary)}</span></div>`).join('')
            : '<p class="kz-upd-msg muted">No MCP calls in this session yet.</p>';
        document.querySelectorAll('.kz-mcp-back').forEach(n => n.remove());
        const back = document.createElement('div');
        back.className = 'kz-upd-back kz-mcp-back';
        back.innerHTML = `
            <div class="kz-upd-dialog kz-mcp-dialog" role="dialog" aria-modal="true" aria-label="Connect AI (MCP)">
              <div class="kz-upd-head">
                <div class="kz-upd-head-title"><span class="kz-mcp-dot"></span><span>Connect AI (MCP Live Bridge)</span></div>
                <button class="icon-btn small" data-mcp-close title="Close"><svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6L6 18"/></svg></button>
              </div>
              <div class="kz-upd-body">
                <div class="kz-upd-card ok"><div>
                  <b>Live Bridge Active (${esc(conf.title)})</b>
                  <p class="kz-upd-msg">Listening on <code>127.0.0.1:${esc(info.port || '...')}</code>. ${esc(conf.about || '')}</p>
                </div></div>
                <div>
                  <div class="kz-upd-label">Client configuration (Claude Desktop, Claude Code, Antigravity <code>mcp_config.json</code>, Gemini CLI <code>settings.json</code>):</div>
                  <pre class="kz-mcp-pre">${esc(snippet)}</pre>
                  <p class="kz-upd-msg muted">Comes with the app. Needs Node.js 18 or newer.</p>
                </div>
                <div>
                  <div class="kz-upd-label">Recent AI activity:</div>
                  <div class="kz-mcp-logs">${rows}</div>
                </div>
              </div>
              <div class="kz-upd-foot">
                ${info.mcpServerDir ? '<button class="ghost-btn" data-mcp-folder>Open MCP Folder</button>' : ''}
                <button class="ghost-btn" data-mcp-copy>Copy Config JSON</button>
                <button class="primary-btn" data-mcp-close>Close</button>
              </div>
            </div>`;
        const close = () => { back.remove(); document.removeEventListener('keydown', onKey, true); };
        const onKey = (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } };
        back.addEventListener('click', (e) => {
            if (e.target === back || e.target.closest('[data-mcp-close]')) close();
            else if (e.target.closest('[data-mcp-folder]')) invoke('open_folder', { path: info.mcpServerDir }).catch(err => conf.notify(String(err), 'err'));
            else if (e.target.closest('[data-mcp-copy]')) navigator.clipboard.writeText(snippet).then(() => conf.notify('Copied the MCP config', 'ok'), () => conf.notify('Copy failed: select the text in the box', 'err'));
        });
        document.addEventListener('keydown', onKey, true);
        document.body.appendChild(back);
    }

    async function answer(event) {
        const { reqId, method, params } = (event && event.payload) || {};
        if (!reqId) return;
        const label = String(method || '').replace(/^\w+\./, '');
        pulse(label);
        const log = (ok, summary) => { recent.unshift({ time: new Date().toTimeString().slice(0, 8), method, ok, summary }); recent.length = Math.min(recent.length, 40); };
        try {
            let result;
            if (method === 'studio.switch_workspace') {
                const to = (params || {}).workspace;
                if (!PAGES[to]) throw new Error(`workspace: ${Object.keys(PAGES).join(', ')}`);
                result = { workspace: to, switched: to !== conf.workspace };
                if (result.switched && conf.beforeLeave) await conf.beforeLeave();
                // after the reply: the page is gone then
                if (result.switched) setTimeout(() => { window.location.href = PAGES[to]; }, 60);
            } else result = await conf.dispatch(method, params || {});
            log(true, label);
            await invoke('mcp_bridge_reply', { reqId, ok: true, result: result === undefined ? null : result, error: null });
        } catch (err) {
            const msg = (err && err.message) || String(err);
            log(false, msg);
            conf.notify(`MCP: ${msg}`, 'err');
            await invoke('mcp_bridge_reply', { reqId, ok: false, result: null, error: msg }).catch(() => {});
        }
    }

    async function start(options) {
        conf = options;
        window.KZMcp = { openConnectDialog, workspace: conf.workspace };
        addPill();
        if (!TAURI || !TAURI.event || typeof TAURI.event.listen !== 'function') return;
        await TAURI.event.listen('mcp:request', answer);
        // last: from now on the server sends this tab's commands here
        try { info = await invoke('mcp_bridge_hello', { workspace: conf.workspace }); } catch (e) { /* no bridge */ }
    }

    window.KzMcpShell = { start };
})();
