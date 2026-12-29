/* ========================================
   KaizerHUD Studio - Dialogue Studio: the Layout tab and moving things on the canvas
   dialogue_app.js draws the page through render(); dlg_layout.js knows the places and pictures.
   ======================================== */
(function () {
  'use strict';

  const L = window.KzDlgLayout;
  const $ = (s) => document.querySelector(s);
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const S = 2;                       // the stage is 880 x 495: 440 x 247 GUI pixels
  const W = 440, H = 247;

  /** set by dialogue_app.js: { proj(), theme(), changed(structure), status(msg), play(answer), focus(what, i) } */
  let app = null;
  let view = null;                   // what was drawn last (see render)
  let pics = new Map(), picsKey = '', picsJob = 0;
  let picked = null;                 // id of the piece that is selected
  let drag = null;

  /* ───────────── The pieces: id, name, where their numbers are ───────────── */

  const PIECES = [
    { id: 'box', name: 'Box', get: l => l.box, tex: 'dialogueBg' },
    { id: 'avatar', name: 'NPC picture', get: l => l.avatar, tex: 'avatar' },
    { id: 'frame', name: 'NPC frame', get: l => l.frame, tex: 'portraitFrame' },
    { id: 'plate', name: 'Name background', get: l => l.plate, tex: 'nameplate' },
    { id: 'name', name: 'Name', get: l => l.name, text: true },
    { id: 'text', name: 'Text', get: l => l.text, text: true },
    { id: 'choices', name: 'Choices', get: l => l.choices },
    { id: 'panel', name: 'Choices background', get: l => l.choices.panel, tex: 'answerBg' },
    { id: 'shade', name: 'Dark backdrop', get: l => l.shade, fixed: true },
  ];
  const known = new WeakSet();       // layouts that are complete
  /** A layout from a file, a tool or an older version may miss pieces */
  function complete(p) {
    if (p.layout && !known.has(p.layout)) { p.layout = L.normalize(p.layout); known.add(p.layout); }
    return p;
  }
  const layout = () => complete(app.proj()).layout;
  const pieceOf = (id) => PIECES.find(p => p.id === id) || (id && id.startsWith('x_') ? (() => {
    const e = (layout().extras || []).find(x => 'x_' + x.id === id);
    return e ? { id, name: e.name, get: () => e, extra: e } : null;
  })() : null);
  const pieces = () => PIECES.concat((layout().extras || []).map(e => pieceOf('x_' + e.id)));
  const isOn = (id) => {
    const o = pieceOf(id).get(layout()), s = app.proj().settings;
    if ((id === 'name' || id === 'plate') && s.showName === false) return false;
    if ((id === 'avatar' || id === 'frame') && s.showPortrait === false) return false;
    if (id === 'shade' && s.backgroundFog === false) return false;
    return o.on !== false;
  };

  /** Box of a piece on the screen, in GUI pixels */
  function rectOf(id) {
    const l = layout(), o = pieceOf(id).get(l);
    if (id === 'name') return { x: o.x, y: o.y - 1, w: o.w, h: 10 };
    if (id === 'text') return { x: o.x, y: o.y - 1, w: o.w, h: o.rows * o.step };
    if (id === 'choices') return { x: o.x, y: o.y, w: o.dir === 'h' ? o.step * (o.max - 1) + o.w : o.w, h: o.dir === 'h' ? o.h : o.step * (o.max - 1) + o.h };
    return { x: o.x, y: o.y, w: o.w, h: o.h };
  }

  /* ───────────── Undo (layout and its pictures; text has its own editors) ───────────── */

  const past = [], future = [];
  const snap = () => { const p = app.proj(); return JSON.stringify({ layout: p.layout || null, customTextures: p.customTextures, colors: p.colors, settings: p.settings }); };
  let pid = null;
  /** Call before a change; `tag` joins changes of one kind that follow each other (typing in one field) */
  let lastTag = '', lastAt = 0;
  function remember(tag) {
    const now = Date.now(), same = tag && tag === lastTag && now - lastAt < 1200;
    lastTag = tag || ''; lastAt = now;
    if (same) return;
    const s = snap();
    if (past[past.length - 1] !== s) past.push(s);
    if (past.length > 80) past.shift();
    future.length = 0;
  }
  function step(from, to) {
    if (!from.length) { app.status('Nothing to undo'); return false; }
    to.push(snap());
    const o = JSON.parse(from.pop()), p = app.proj();
    if (o.layout) p.layout = o.layout; else delete p.layout;
    p.customTextures = o.customTextures; p.colors = o.colors; p.settings = o.settings;
    lastTag = '';
    if (picked && (!p.layout || !pieceOf(picked))) picked = null;
    app.changed(true);
    return true;
  }
  const undo = () => step(past, future), redo = () => step(future, past);

  /* ───────────── Canvas ───────────── */

  let layer, canvas, over;
  function mount() {
    layer = document.createElement('div');
    layer.className = 'dlg-free'; layer.id = 'dlg-free'; layer.hidden = true;
    canvas = document.createElement('canvas');
    canvas.width = W * S * 2; canvas.height = 495 * 2;
    over = document.createElement('div');
    over.className = 'dlg-free-over';
    layer.append(canvas, over);
    $('#dlg-world').appendChild(layer);
    layer.addEventListener('pointerdown', onDown);
    layer.addEventListener('pointermove', onMove);
    layer.addEventListener('pointerup', onUp);
    layer.addEventListener('pointercancel', onUp);
    layer.addEventListener('contextmenu', (e) => e.preventDefault());
    layer.addEventListener('click', onClick);
    layer.addEventListener('dblclick', (e) => { const id = hit(pointer(e)); if (view && !view.playing && id) app.focus(id, choiceAt(pointer(e))); });
    layer.addEventListener('wheel', (e) => {
      if (!view || !view.playing || !view.choices || view.choices.length < 2) return;
      e.preventDefault();
      app.select((view.selected + (e.deltaY > 0 ? 1 : -1) + view.choices.length) % view.choices.length);
    }, { passive: false });
    window.addEventListener('keydown', onKey);
  }

  /** Mouse position in GUI pixels from the middle of the bottom edge */
  function pointer(e) {
    const r = layer.getBoundingClientRect();
    return { x: (e.clientX - r.left) / r.width * W - W / 2, y: (e.clientY - r.top) / r.height * (495 / S) - 495 / S };
  }
  const inside = (p, r) => p.x >= r.x && p.x < r.x + r.w && p.y >= r.y && p.y < r.y + r.h;
  /** The empty rest of the text's room belongs to the box behind it, unless the text is selected already */
  function hitRect(id) {
    const r = rectOf(id);
    if (id === 'text' && picked !== 'text' && isOn('box')) r.h = Math.max(1, view.full.length) * layout().text.step;
    return r;
  }
  /** The piece under the mouse: texts and choices before pictures, small before large */
  function hit(p) {
    const all = pieces().filter(x => !x.fixed && isOn(x.id) && (x.id !== 'choices' || view.choices) && (x.id !== 'panel' || view.choices) && inside(p, hitRect(x.id)));
    const rank = (x) => { const r = rectOf(x.id); return r.w * r.h * (x.text ? 0.4 : 1); };
    return all.sort((a, b) => rank(a) - rank(b))[0]?.id || null;
  }
  function choiceAt(p) {
    if (!view || !view.choices) return -1;
    const c = L.normalize(layout()).choices, slots = view.places.choices.slots;
    const i = slots.findIndex(s => inside(p, { x: s.x, y: s.y, w: c.w, h: c.h }));
    const n = L.firstChoice(view.choices.length, view.selected, slots.length) + i;
    return i >= 0 && n < view.choices.length ? n : -1;
  }

  function onDown(e) {
    if (!view || view.playing || (e.button !== 0 && e.button !== 2)) return;
    const p = pointer(e), handle = e.target.closest('[data-h]'), turn = e.button === 2 || !!e.target.closest('[data-turn]');
    if (turn) {
      if (!picked || picked !== 'avatar') pick(hit(p));
      const a = layout().avatar;
      if (picked !== 'avatar' || !a.d3) return;
      drag = { p, turn: { yaw: a.yaw, pitch: a.pitch }, moved: false, before: snap() };
      layer.setPointerCapture(e.pointerId);
      e.preventDefault();
      return;
    }
    if (!handle) pick(picked && isOn(picked) && e.altKey ? picked : hit(p));
    if (!picked || pieceOf(picked).fixed) return;
    const o = pieceOf(picked).get(layout());
    drag = { p, start: { ...o }, resize: !!handle, moved: false, together: movers(picked), before: snap() };
    drag.starts = drag.together.map(id => ({ id, x: pieceOf(id).get(layout()).x, y: pieceOf(id).get(layout()).y }));
    layer.setPointerCapture(e.pointerId);
    e.preventDefault();
  }
  /** Moving the box takes what stands on it along (Ctrl: only the box itself) */
  function movers(id) {
    if (id !== 'box' && id !== 'plate' && id !== 'frame') return [id];
    if (id === 'plate') return ['plate', 'name'];
    if (id === 'frame') return ['frame', 'avatar'];
    const box = rectOf('box'), near = { x: box.x - 14, y: box.y - 18, w: box.w + 28, h: box.h + 24 };
    return ['box'].concat(pieces().filter(p => !p.fixed && p.id !== 'box' && p.id !== 'panel' && p.id !== 'choices' && isOn(p.id)).filter(p => {
      const r = rectOf(p.id);
      return inside({ x: r.x, y: r.y }, near) && r.x + r.w <= near.x + near.w && r.y + r.h <= near.y + near.h;
    }).map(p => p.id));
  }
  function onMove(e) {
    if (!drag) { if (view && !view.playing) layer.style.cursor = e.target.closest('[data-h]') ? 'nwse-resize' : hit(pointer(e)) ? 'move' : 'default'; else if (view) { const i = choiceAt(pointer(e)); layer.style.cursor = i >= 0 ? 'pointer' : 'default'; if (i >= 0 && i !== view.selected) app.select(i); } return; }
    const p = pointer(e);
    let dx = Math.round(p.x - drag.p.x), dy = Math.round(p.y - drag.p.y);
    if (!dx && !dy && !drag.moved) return;
    drag.moved = true;
    const o = pieceOf(picked).get(layout());
    if (drag.turn) {
      o.yaw = ((drag.turn.yaw - Math.round((p.x - drag.p.x) * 1.6) + 540) % 360) - 180;
      o.pitch = Math.max(-45, Math.min(45, drag.turn.pitch + Math.round((p.y - drag.p.y) * 0.8)));
      app.changed(false);
      fields();
      return;
    }
    let guide = false;
    if (drag.resize) {
      o.w = Math.max(picked === 'text' || picked === 'name' ? 20 : 1, drag.start.w + dx);
      if (picked === 'text') o.rows = Math.max(1, Math.min(12, Math.round((drag.start.rows * o.step + dy) / o.step)));
      else if (picked === 'choices') { if (o.dir === 'v') o.max = Math.max(1, Math.min(L.MAX_CHOICES, Math.round((drag.start.step * (drag.start.max - 1) + drag.start.h + dy - o.h) / o.step) + 1)); }
      else if (picked !== 'name') o.h = Math.max(1, drag.start.h + dy);
    } else {
      // the middle of the screen pulls a little
      const r = rectOf(picked), mid = drag.start.x + dx + r.w / 2;
      if (!e.shiftKey && Math.abs(mid) < 3) { dx = Math.round(-r.w / 2) - drag.start.x; guide = true; }
      const ids = e.ctrlKey ? [picked] : drag.together;
      for (const s of drag.starts) { const t = pieceOf(s.id).get(layout()), go = ids.includes(s.id); t.x = s.x + (go ? dx : 0); t.y = s.y + (go ? dy : 0); }
    }
    over.classList.toggle('mid', guide);
    app.changed(false);
    fields();
  }
  function onUp() {
    if (!drag) return;
    const d = drag;
    drag = null;
    over.classList.remove('mid');
    if (!d.moved) return;
    past.push(d.before); future.length = 0; lastTag = '';
    app.proj().layout = L.normalize(layout());
    app.changed(true);
  }
  function onClick(e) {
    if (!view || !view.playing) { e.stopPropagation(); return; }
    const i = choiceAt(pointer(e));
    if (i >= 0) { e.stopPropagation(); app.play(i); }
  }
  function onKey(e) {
    if (view ? view.playing : !past.length) return;
    const typing = ['INPUT', 'TEXTAREA', 'SELECT'].includes(document.activeElement?.tagName) || document.activeElement?.isContentEditable || $('.dlg-wmodal') || !$('#dlg-tpl-modal').hidden;
    if (typing) return;
    const k = e.key.toLowerCase();
    if (e.ctrlKey && k === 'z') { e.preventDefault(); if (e.shiftKey) redo(); else undo(); return; }
    if (e.ctrlKey && k === 'y') { e.preventDefault(); redo(); return; }
    if (!view || !picked) return;
    if (pieceOf(picked).fixed && k.startsWith('arrow')) return;
    const d = { arrowleft: [-1, 0], arrowright: [1, 0], arrowup: [0, -1], arrowdown: [0, 1] }[k];
    if (d) {
      e.preventDefault();
      const n = e.shiftKey ? 10 : 1;
      remember('nudge ' + picked);
      for (const id of e.ctrlKey ? [picked] : movers(picked)) { const o = pieceOf(id).get(layout()); o.x += d[0] * n; o.y += d[1] * n; }
      app.changed(false); fields();
    } else if (k === 'delete' || k === 'backspace') {
      e.preventDefault();
      hide(picked);
    } else if (k === 'escape') pick(null);
  }
  function hide(id) {
    const p = pieceOf(id);
    if (id === 'text' || id === 'choices') { app.status('The text and the choices are always there. Empty pages have no choices.'); return; }
    remember();
    if (p.extra) { layout().extras = layout().extras.filter(x => x !== p.extra); picked = null; } else p.get(layout()).on = false;
    app.changed(true);
  }

  function pick(id) {
    if (picked === id) { outline(); return; }
    const examples = [picked, id].some(x => x === 'choices' || x === 'panel');
    picked = id;
    if (examples) app.redraw(); else outline();
    if (id) { app.openTab(); }
    panel();
  }

  /** Frame and handle around the selected piece */
  function outline() {
    over.innerHTML = '';
    if (!view || view.playing) return;
    const px = (r, cls, inner) => `<div class="${cls}" style="left:${(r.x + W / 2) * S}px;top:${495 + r.y * S}px;width:${r.w * S}px;height:${r.h * S}px">${inner || ''}</div>`;
    let html = '<div class="dlg-free-mid"></div>';
    if (picked && pieceOf(picked) && !pieceOf(picked).fixed && isOn(picked)) {
      const r = rectOf(picked), p = pieceOf(picked);
      html += px(r, 'dlg-free-sel', `<b>${esc(p.name)}</b>${picked === 'avatar' && layout().avatar.d3 ? '<u data-turn title="Drag to turn (or drag with the right mouse button)"></u>' : ''}<i data-h></i>`);
    }
    over.innerHTML = html;
  }

  /**
   * Draws the dialogue on the stage.
   * @param v { playing, name, typed, full, choices: [{ glyphs, icon }], selected, colors } (glyphs from dialogue_app.js)
   */
  function render(v) {
    const p = app.proj(), on = !!p.layout;
    if (pid !== app.docId()) { pid = app.docId(); past.length = future.length = 0; picked = null; }
    $('#dlg-stage').classList.toggle('free-layout', on);
    layer.hidden = !on;
    if (!on) { view = null; panel(); return; }
    complete(p);
    view = { ...v, places: L.places(p) };
    // a page without choices: examples while they are being placed
    if (!v.playing && !view.choices && (picked === 'choices' || picked === 'panel')) view.choices = ['First choice', 'Second choice', 'Third choice'].map(t => ({ glyphs: [...t].map(ch => ({ ch, rgb: null, deco: 0 })), icon: '' }));
    if (view.choices) { const keys = L.iconKeys(p).byImage; view.choices.forEach(c => { c.icon = keys.get(c.icon) || ''; }); }
    draw();
    outline();
    refreshPics();
    if (!drag) panel();
  }
  function draw() {
    const g = canvas.getContext('2d');
    g.setTransform(1, 0, 0, 1, 0, 0);
    g.clearRect(0, 0, canvas.width, canvas.height);
    g.setTransform(S * 2, 0, 0, S * 2, canvas.width / 2, canvas.height);
    L.paint(g, view.places, pics, view);
  }
  /** Pictures change only with sizes, sources and the template */
  function refreshPics() {
    const p = app.proj(), l = L.normalize(p.layout), t = app.theme();
    const r = (o) => [o.w, o.h, o.edge, o.on], a = l.avatar;
    const key = JSON.stringify([l.shade, p.settings.backgroundFog, a.d3 && [a.yaw, a.pitch, a.headYaw, a.headPitch, a.full, a.skin.length, a.skin.slice(-24)], L.detail(a.y, a.h), l.extras.map(e => L.detail(e.y, e.h)), t.id, p.settings.showName, p.settings.showPortrait, r(l.box), r(l.frame), r(l.avatar), r(l.plate), r(l.choices.panel), r(l.choices.hand), l.choices.w, l.choices.h, l.choices.row, l.choices.sel, l.choices.icon.on, l.choices.icon.size])
      + Object.values(p.customTextures || {}).map(s => (s || '').length + (s || '').slice(-24)).join() + l.extras.map(e => [e.id, e.on, e.w, e.h, e.edge, e.img.length, e.img.slice(-24)]).join()
      + [...L.iconKeys(p).byImage.keys()].map(s => s.length + s.slice(-24)).join();
    if (key === picsKey) return;
    picsKey = key;
    const job = ++picsJob;
    L.pictures(p, t).then(m => { if (job === picsJob) { pics = m; if (view) draw(); } });
  }

  /* ───────────── The Layout tab ───────────── */

  const num = (path, label, value, lo, hi, title) => `<div class="dlg-field"><label${title ? ` title="${esc(title)}"` : ''}>${esc(label)}</label><input type="number" data-l="${path}" value="${value}" min="${lo}" max="${hi}" step="1" /></div>`;
  const chk = (path, label, value, title) => `<label class="dlg-check"${title ? ` title="${esc(title)}"` : ''}><input type="checkbox" data-l="${path}" ${value ? 'checked' : ''} /> ${esc(label)}</label>`;
  const sel = (path, label, value, opts) => `<div class="dlg-field"><label>${esc(label)}</label><select data-l="${path}">${opts.map(([v, n]) => `<option value="${v}" ${v === value ? 'selected' : ''}>${esc(n)}</option>`).join('')}</select></div>`;
  const texRow = (key, label) => {
    const own = (app.proj().customTextures || {})[key];
    return `<label class="dlg-tex-row"><span class="dlg-tex-name">${esc(label)}</span><input type="file" accept="image/png" data-ltex="${key}" hidden /><span class="dlg-tex-status${own ? ' custom' : ''}">${own ? 'Own picture' : 'Template'}</span></label>`;
  };

  let thumbs = null, thumbsOf = '';
  /** Small pictures of the ready-made layouts, drawn by the same code as the canvas */
  let thumbsJob = null;
  function makeThumbs() {
    const t = app.theme(), of = t.id + (t.bgPreview || '').length;
    if (!thumbsJob || thumbsOf !== of) { thumbsOf = of; thumbsJob = drawThumbs().then(m => (thumbs = m)); }
    return thumbsJob;
  }
  async function drawThumbs() {
    const made = {};
    const gl = (s) => [...s].map(ch => ({ ch, rgb: null, deco: 0 }));
    for (const d of L.PRESETS) {
      const fake = { settings: { ...app.proj().settings, showName: true, showPortrait: true }, customTextures: {}, colors: { name: '#ffea9f', dialogue: '#fff5d6', answer: '#fff5d6', selected: '#f5c542' }, pages: [] };
      L.applyPreset(fake, d.id, { theme: app.theme() });
      const p = L.places(fake), m = await L.pictures(fake, app.theme());
      const c = document.createElement('canvas');
      c.width = 360; c.height = 200;
      const g = c.getContext('2d');
      const z = 360 / 400;
      g.setTransform(z, 0, 0, z, 180, 200 + 34 * z);
      const txt = L.wrap([gl('Good morning! The bread is still warm. Will you carry a basket to the mill?')], p.text.w).slice(0, p.text.rows);
      L.paint(g, p, m, { name: gl('Baker'), typed: txt, full: txt, choices: ['I will go now', 'Tell me more', 'Goodbye'].map(s => ({ glyphs: gl(s), icon: '' })), selected: 0, colors: fake.colors });
      made[d.id] = c.toDataURL('image/png');
    }
    return made;
  }

  function panel() {
    const box = $('#dlg-layout-pane');
    if (!box || !app) return;
    const p = complete(app.proj()), l = p.layout && L.normalize(p.layout);
    const cards = `<div class="dlg-lay-presets">${L.PRESETS.map(d => `<button type="button" data-preset="${d.id}" class="${l && l.preset === d.id ? 'active' : ''}" title="${esc(d.desc)}"><img alt="" ${thumbs && thumbs[d.id] ? `src="${thumbs[d.id]}"` : ''} /><span>${esc(d.name)}</span></button>`).join('')}</div>`;
    if (!l) {
      box.innerHTML = `
        <div class="dlg-section">
          <div class="dlg-sec-head">Free layout</div>
          <div class="dlg-hint">Pick a layout to start from. Then drag every piece on the canvas where you want it: box, name, text, NPC picture and choices. Java and Bedrock show the same.</div>
          ${cards}
        </div>`;
    } else {
      const sp = picked && pieceOf(picked);
      box.innerHTML = `
        <div class="dlg-section">
          <div class="dlg-sec-row"><span class="dlg-sec-head">Pieces</span>
            <button class="icon-btn small" data-lcmd="undo" title="Undo (Ctrl+Z)" ${past.length ? '' : 'disabled'}><svg><use href="#d-reset"/></svg></button>
            <label class="ghost-btn dlg-sm" title="Add your own picture: an ornament, a logo, a tail for the bubble"><svg><use href="#d-image"/></svg><span>Add Picture</span><input type="file" accept="image/png" data-lcmd-file="extra" hidden /></label></div>
          <div class="dlg-lay-list">${pieces().map(x => `<div class="dlg-lay-item${picked === x.id ? ' active' : ''}" data-pick="${x.id}">
            <button type="button" class="dlg-lay-eye${isOn(x.id) ? ' on' : ''}" data-eye="${x.id}" title="${x.id === 'text' || x.id === 'choices' ? 'Always shown' : 'Show / hide'}" ${x.id === 'text' || x.id === 'choices' ? 'disabled' : ''}></button><span>${esc(x.name)}</span>${x.extra ? `<button type="button" class="icon-btn small danger" data-ldel="${x.id}" title="Remove picture"><svg><use href="#d-trash"/></svg></button>` : ''}</div>`).join('')}</div>
        </div>
        ${sp ? `<div class="dlg-section" id="dlg-lay-props">${props(sp, l)}</div>` : '<div class="dlg-section"><div class="dlg-hint">Click a piece on the canvas to move it. Arrow keys move by 1 px, with Shift by 10. The box takes what stands on it along; hold Ctrl to move it alone.</div></div>'}
        <div class="dlg-section">
          <div class="dlg-sec-row"><span class="dlg-sec-head">Ready-made layouts</span></div>
          ${cards}
        </div>
        <div class="dlg-section">
          <button class="ghost-btn dlg-sm" data-lcmd="off">Back to the fixed box</button>
        </div>`;
    }
    makeThumbs().then((m) => { box.querySelectorAll('[data-preset] img').forEach(i => { i.src = m[i.parentElement.dataset.preset]; }); });
  }

  function props(sp, l) {
    const o = sp.get(l), at = sp.extra ? `extras.${l.extras.findIndex(e => 'x_' + e.id === sp.id)}` : sp.id === 'panel' ? 'choices.panel' : sp.id;
    if (sp.id === 'shade') return `<div class="dlg-sec-head">Dark backdrop</div><div class="dlg-grid2">${num('shade.strength', 'Darkness %', o.strength, 10, 100, 'At the bottom edge of the screen; it fades out upwards')}${num('shade.h', 'Height', o.h, 40, 256)}</div><div class="dlg-hint">Lies behind the dialogue over the whole width of the screen, and over the hearts and the hotbar.</div>`;
    const place = num(at + '.x', 'X', o.x, -400, 400, 'From the middle of the screen') + num(at + '.y', 'Y', o.y, -300, 40, 'From the bottom of the screen, up is negative');
    const size = num(at + '.w', 'Width', o.w, 1, 512) + (sp.text ? '' : num(at + '.h', 'Height', o.h, 1, 256));
    const align = sel(at + '.align', 'Align', o.align, [['left', 'Left'], ['center', 'Center']]);
    const edge = o.edge !== undefined ? num(at + '.edge', 'Corner size', o.edge, 0, 64, 'This many pixels at the corners keep their size, the rest stretches. 0 = stretch the whole picture') : '';
    let more = '';
    if (sp.id === 'text') more = `<div class="dlg-grid2">${num('text.rows', 'Lines', o.rows, 1, 12)}${num('text.step', 'Line height', o.step, 8, 24)}${align}</div><div class="dlg-checks">${chk('text.shadow', 'Text shadow', o.shadow)}</div>`;
    else if (sp.id === 'name') more = `<div class="dlg-grid2">${align}</div><div class="dlg-checks">${chk('name.shadow', 'Text shadow', o.shadow)}</div>`;
    else if (sp.id === 'avatar') more = `
      <div class="dlg-grid2">${sel('avatar.d3', 'Shown as', o.d3 ? '1' : '', [['1', '3D player'], ['', 'Picture']])}${o.d3 ? sel('avatar.full', 'Part', o.full ? '1' : '', [['', 'Head to waist'], ['1', 'Whole player']]) : ''}</div>
      ${o.d3 ? `<div class="dlg-grid2">${num('avatar.yaw', 'Turn', o.yaw, -180, 180)}${num('avatar.pitch', 'Camera height', o.pitch, -45, 45)}${num('avatar.headYaw', 'Head left / right', o.headYaw, -80, 80)}${num('avatar.headPitch', 'Head up / down', o.headPitch, -60, 60)}</div>
      <div class="dlg-tex-list"><label class="dlg-tex-row"><span class="dlg-tex-name">Skin</span><input type="file" accept="image/png" data-lcmd-file="skin" hidden /><span class="dlg-tex-status${o.skin ? ' custom' : ''}">${o.skin ? 'Own skin' : 'Preview only'}</span></label></div>
      ${o.skin ? '<button class="ghost-btn dlg-sm" data-lcmd="noskin">Remove skin</button>' : '<div class="dlg-hint">This skin is only shown here. Choose the skin of your NPC: without one there is no NPC picture in game.</div>'}
      ${L.detail(o.y, o.h) < 2 ? '<div class="dlg-hint">This high up Java can only show it with coarse pixels. Lower down it gets sharper.</div>' : ''}`
        : `<div class="dlg-tex-list">${texRow('avatar', 'NPC picture')}</div>`}`;
    else if (sp.id === 'choices') more = `
      <div class="dlg-grid2">${sel('choices.dir', 'Direction', o.dir, [['v', 'One below the other'], ['h', 'Side by side']])}${num('choices.step', 'Distance', o.step, 6, 320, 'From the start of one choice to the start of the next')}
        ${num('choices.max', 'Shown at once', o.max, 1, L.MAX_CHOICES, 'With more choices than this, the list moves with the selected one')}${align}
        ${num('choices.textX', 'Text X', o.textX, -40, 200)}${num('choices.textY', 'Text Y', o.textY, -20, 60)}</div>
      <div class="dlg-checks">${chk('choices.row.on', 'Background', o.row.on)}${chk('choices.sel.on', 'Highlight', o.sel.on, 'Picture behind the selected choice')}${chk('choices.hand.on', 'Pointer', o.hand.on)}${chk('choices.icon.on', 'Icons', o.icon.on)}${chk('choices.shadow', 'Text shadow', o.shadow)}</div>
      <div class="dlg-tex-list">${o.row.on ? texRow('choiceRow', 'Choice background') : ''}${o.sel.on ? texRow('choiceSel', 'Selected choice') : ''}${o.hand.on ? texRow('choiceHand', 'Pointer') : ''}</div>
      ${o.hand.on ? `<div class="dlg-grid2">${num('choices.hand.x', 'Pointer X', o.hand.x, -120, 400)}${num('choices.hand.y', 'Pointer Y', o.hand.y, -60, 60)}</div>` : ''}
      ${o.icon.on ? `<div class="dlg-grid2">${num('choices.icon.x', 'Icon X', o.icon.x, -60, 400)}${num('choices.icon.y', 'Icon Y', o.icon.y, -40, 60)}${num('choices.icon.size', 'Icon size', o.icon.size, 5, 32)}</div><div class="dlg-hint">Pick the icon of a choice in the Page tab.</div>` : ''}`;
    else if (sp.extra) more = `<div class="dlg-grid2">${edge}${sel(at + '.show', 'Shown', o.show, [['always', 'Always'], ['choices', 'With the choices']])}</div><div class="dlg-checks">${chk(at + '.front', 'In front of the text', o.front)}</div>`;
    else more = `<div class="dlg-grid2">${edge}</div><div class="dlg-tex-list">${texRow(sp.tex, sp.name)}</div>`;
    return `<div class="dlg-sec-head">${esc(sp.name)}</div><div class="dlg-grid2">${place}${size}</div>${more}`;
  }

  /** While a piece moves only the numbers change */
  function fields() {
    document.querySelectorAll('#dlg-lay-props [data-l]').forEach(i => {
      if (i === document.activeElement || i.type === 'checkbox') return;
      const v = i.dataset.l.split('.').reduce((o, k) => o && o[k], layout());
      if (v !== undefined && String(v) !== i.value) i.value = v;
    });
  }

  const readFile = (f) => new Promise((ok, no) => { const r = new FileReader(); r.onload = () => ok(String(r.result || '')); r.onerror = () => no(r.error); r.readAsDataURL(f); });

  function bindPanel() {
    const box = $('#dlg-layout-pane');
    box.addEventListener('click', async (e) => {
      const pre = e.target.closest('[data-preset]');
      if (pre) { usePreset(pre.dataset.preset); return; }
      const cmd = e.target.closest('[data-lcmd]');
      if (cmd) {
        if (cmd.dataset.lcmd === 'undo') undo();
        else if (cmd.dataset.lcmd === 'noskin') { set('avatar.skin', ''); app.changed(true); }
        else { remember(); delete app.proj().layout; delete app.proj().layoutBuild; picked = null; app.changed(true); app.status('Back to the fixed box · Ctrl+Z brings the layout back'); }
        return;
      }
      const del = e.target.closest('[data-ldel]');
      if (del) { hide(del.dataset.ldel); return; }
      const eye = e.target.closest('[data-eye]');
      if (eye) { toggle(eye.dataset.eye); return; }
      const it = e.target.closest('[data-pick]');
      if (it) pick(it.dataset.pick);
    });
    box.addEventListener('input', (e) => {
      const i = e.target.closest('[data-l]');
      if (!i || i.type === 'checkbox' || i.tagName === 'SELECT') return;
      if (i.value === '' || i.value === '-') return;
      set(i.dataset.l, Number(i.value), i.dataset.l);
    });
    box.addEventListener('change', async (e) => {
      const i = e.target.closest('[data-l]');
      if (i && (i.type === 'checkbox' || i.tagName === 'SELECT')) { set(i.dataset.l, i.type === 'checkbox' ? i.checked : /\.(d3|full)$/.test(i.dataset.l) ? !!i.value : i.value); app.changed(true); return; }
      if (i) { app.proj().layout = L.normalize(layout()); app.changed(true); return; }
      const f = e.target.files && e.target.files[0];
      if (!f) return;
      const url = await readFile(f), key = e.target.dataset.ltex, what = e.target.dataset.lcmdFile;
      e.target.value = '';
      const img = await L.load(url);
      if (!img) { app.status('That file is not a picture the app can read'); return; }
      remember();
      if (key) app.setTexture(key, url);
      else if (what === 'skin') {
        if (img.w % 64 || (img.h !== img.w && img.h * 2 !== img.w)) { past.pop(); app.status('A player skin is 64 x 64 (or 64 x 32) pixels'); return; }
        layout().avatar.skin = url;
        app.changed(true);
      } else if (what === 'extra') {
        const l = layout();
        l.extras = l.extras || [];
        if (l.extras.length >= L.MAX_EXTRAS) { past.pop(); app.status(`At most ${L.MAX_EXTRAS} own pictures`); return; }
        let n = 1;
        while (l.extras.some(x => x.id === 'x' + n)) n++;
        const z = Math.min(1, 200 / img.w, 120 / img.h), w = Math.max(1, Math.round(img.w * z)), h = Math.max(1, Math.round(img.h * z));
        l.extras.push({ id: 'x' + n, name: f.name.replace(/\.png$/i, '').slice(0, 30) || 'Picture', img: url, x: Math.round(-w / 2), y: -120 - h, w, h, edge: 0, front: false, show: 'always', on: true });
        picked = 'x_x' + n;
        app.changed(true);
      }
    });
  }
  function set(path, value, tag) {
    remember(tag);
    const keys = path.split('.'), last = keys.pop();
    keys.reduce((o, k) => o[k], layout())[last] = value;
    app.changed(false);
    outline();
  }
  function toggle(id) {
    const o = pieceOf(id).get(layout()), s = app.proj().settings, now = !isOn(id);
    remember();
    o.on = now;
    if (now && (id === 'name' || id === 'plate')) s.showName = true;
    if (now && (id === 'avatar' || id === 'frame')) s.showPortrait = true;
    if (now && id === 'shade') s.backgroundFog = true;
    app.changed(true);
  }
  function usePreset(id) {
    const p = app.proj(), had = !!p.layout;
    remember();
    L.applyPreset(p, id, { theme: app.theme() });
    picked = null;
    app.ownPictures();
    app.changed(true);
    app.status(`Layout: ${L.PRESETS.find(d => d.id === id).name} · drag the pieces on the canvas${had ? ' · Ctrl+Z brings the last one back' : ''}`);
  }

  window.KzDlgLayoutUi = {
    init(a) {
      app = a;
      mount(); bindPanel(); panel();
    },
    render, panel, undo, redo, usePreset,
    selected: () => picked,
  };
})();
