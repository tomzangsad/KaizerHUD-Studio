/* ========================================
   KaizerHUD Studio - Dialogue Studio: dialogues arranged freely
   Where every piece goes, the ready-made looks and the pictures at their final size. The canvas and the export
   (src-tauri/src/dialogue_layout.rs) both use what build() returns, so they show the same thing.
   Coordinates: GUI pixels from the middle of the bottom edge of the screen, x to the right, y up is negative.
   Pictures: { w, h, data, s } with RGBA bytes; s = pixels per GUI pixel (1 when left out). Nothing here touches the page except load() and toDataUrl().
   ======================================== */
(function (root) {
  'use strict';

  const clone = (v) => JSON.parse(JSON.stringify(v));
  const int = (v, lo, hi, d) => { const n = Math.round(Number(v)); return Number.isFinite(n) ? Math.max(lo, Math.min(hi, n)) : d; };
  const MAX_CHOICES = 8, MAX_EXTRAS = 12;

  /* ───────────── The layout: classic positions are those of the fixed box, 47 px higher (above hearts and hotbar) ───────────── */

  const CLASSIC = {
    preset: 'classic',
    // darkens the bottom of the screen behind everything: height, and how dark it is at the bottom edge (%)
    shade: { on: true, h: 170, strength: 72 },
    box: { on: true, x: -112, y: -118, w: 224, h: 68, edge: 8 },
    frame: { on: true, x: -121, y: -134, w: 36, h: 36, edge: 8 },
    // d3: a player skin in 3D, drawn like GUI Studio's Player Model (angles in degrees); else the picture "avatar"
    avatar: { on: true, x: -116, y: -129, w: 26, h: 26, d3: false, skin: '', yaw: 22, headYaw: -6, headPitch: 0, pitch: 6, full: false },
    plate: { on: true, x: -81, y: -125, w: 92, h: 16, edge: 6 },
    name: { on: true, x: -73, y: -120, w: 78, align: 'left', shadow: true },
    text: { x: -80, y: -102, w: 184, rows: 4, step: 11, align: 'left', shadow: true },
    choices: {
      x: 26, y: -160, w: 148, h: 11, dir: 'v', step: 11, max: 4, align: 'left', shadow: true,
      textX: 0, textY: 1,
      panel: { on: true, x: 16, y: -166, w: 166, h: 54, edge: 8 },
      row: { on: false, edge: 4 }, sel: { on: false, edge: 4 },
      hand: { on: true, x: -21, y: -1, w: 16, h: 12 },
      icon: { on: false, x: 0, y: 1, size: 9 },
    },
    extras: [],
  };

  function mix(base, over) {
    const out = clone(base);
    for (const [k, v] of Object.entries(over || {})) {
      if (v && typeof v === 'object' && !Array.isArray(v) && out[k] && typeof out[k] === 'object') out[k] = mix(out[k], v);
      else if (v !== undefined) out[k] = clone(v);
    }
    return out;
  }

  /** A complete layout with sane numbers, whatever was saved or sent by a tool. */
  function normalize(layout) {
    const l = mix(CLASSIC, layout && typeof layout === 'object' ? layout : {});
    const rect = (r) => { r.on = r.on !== false; r.x = int(r.x, -400, 400, 0); r.y = int(r.y, -300, 40, -100); r.w = int(r.w, 1, 512, 32); r.h = int(r.h, 1, 256, 16); if (r.edge !== undefined) r.edge = int(r.edge, 0, 64, 0); };
    [l.box, l.frame, l.avatar, l.plate, l.choices.panel].forEach(rect);
    l.shade.on = l.shade.on !== false; l.shade.h = int(l.shade.h, 40, 256, 170); l.shade.strength = int(l.shade.strength, 10, 100, 72);
    const a = l.avatar;
    a.d3 = !!a.d3; a.full = !!a.full;
    a.skin = /^data:image\/png;/.test(a.skin) ? a.skin : '';
    a.yaw = int(a.yaw, -180, 180, 22); a.headYaw = int(a.headYaw, -80, 80, 0); a.headPitch = int(a.headPitch, -60, 60, 0); a.pitch = int(a.pitch, -45, 45, 0);
    const line = (t) => { t.x = int(t.x, -400, 400, 0); t.y = int(t.y, -300, 40, -100); t.w = int(t.w, 20, 512, 180); t.align = t.align === 'center' ? 'center' : 'left'; t.shadow = t.shadow !== false; };
    line(l.name); line(l.text);
    l.name.on = l.name.on !== false;
    l.text.rows = int(l.text.rows, 1, 12, 4);
    l.text.step = int(l.text.step, 8, 24, 11);
    const c = l.choices;
    line(c);
    c.h = int(c.h, 6, 64, 12);
    c.dir = c.dir === 'h' ? 'h' : 'v';
    c.max = int(c.max, 1, MAX_CHOICES, 4);
    c.step = int(c.step, 6, 320, 12);
    c.textX = int(c.textX, -40, 200, 0); c.textY = int(c.textY, -20, 60, 1);
    c.row.on = !!c.row.on; c.sel.on = !!c.sel.on;
    c.row.edge = int(c.row.edge, 0, 64, 4); c.sel.edge = int(c.sel.edge, 0, 64, 4);
    c.hand.on = !!c.hand.on; c.hand.x = int(c.hand.x, -120, 400, -21); c.hand.y = int(c.hand.y, -60, 60, 0); c.hand.w = int(c.hand.w, 1, 64, 16); c.hand.h = int(c.hand.h, 1, 64, 12);
    c.icon.on = c.icon.on !== false; c.icon.x = int(c.icon.x, -60, 400, 0); c.icon.y = int(c.icon.y, -40, 60, 1); c.icon.size = int(c.icon.size, 5, 32, 9);
    l.extras = (Array.isArray(l.extras) ? l.extras : []).slice(0, MAX_EXTRAS).filter(e => e && typeof e.img === 'string' && /^data:image\/png;/.test(e.img)).map((e, i) => {
      const o = { id: String(e.id || 'x' + (i + 1)).replace(/[^a-z0-9_]/gi, '').toLowerCase().slice(0, 16) || 'x' + (i + 1), name: String(e.name || 'Picture').slice(0, 40), img: e.img, x: e.x, y: e.y, w: e.w, h: e.h, edge: e.edge || 0, front: !!e.front, show: e.show === 'choices' ? 'choices' : 'always', on: e.on !== false };
      rect(o);
      return o;
    });
    return l;
  }

  /* ───────────── Text ───────────── */

  const model = () => root.KzTooltipModel || null;
  const THAI = /[\u0E01-\u0E3A\u0E3F-\u0E5B]/;
  const thaiWidths = () => { const m = model(); return m ? m.THAI_FONTS.noto.advances[1] : null; };

  /** Advance of a character in game (KaizerCore: Fonts.java, DialogueText.advance). */
  function advance(ch, bold) {
    if (THAI.test(ch)) { const t = thaiWidths(); if (t) return t[ch.charCodeAt(0) - 0x0E01] || 0; }
    let w;
    if ("i!.,:;|'".includes(ch)) w = 2;
    else if ('l`'.includes(ch)) w = 3;
    else if ('It []"(){}*'.includes(ch)) w = 4;
    else if ('fk<>'.includes(ch)) w = 5;
    else if ('@~'.includes(ch)) w = 7;
    else w = ch.charCodeAt(0) < 128 ? 6 : 8;
    return w + (bold ? 1 : 0);
  }
  const width = (glyphs) => (glyphs.length ? Math.max(0, glyphs.reduce((n, g) => n + advance(g.ch, g.deco & 1), 0) - 1) : 0);

  let words = null;
  try { words = new Intl.Segmenter('th', { granularity: 'word' }); } catch (e) { /* old engine: Thai breaks between letters */ }

  /** Wraps lines of glyphs like DialogueText.wrap: at spaces, and between Thai words. */
  function wrap(lines, maxPx) {
    const out = [];
    for (const line of lines) {
      if (!line.length) { out.push([]); continue; }
      const plain = line.map(g => g.ch).join('');
      const cuts = new Set();
      if (words && THAI.test(plain)) for (const s of words.segment(plain)) cuts.add(s.index);
      let cur = [], i = 0;
      while (i < line.length) {
        let j = i;
        if (line[j].ch === ' ') j++;
        while (j < line.length && line[j].ch !== ' ') { j++; if (j < line.length && cuts.has(j) && THAI.test(line[j].ch) && THAI.test(line[j - 1].ch)) break; }
        const word = line.slice(i, j), cand = cur.concat(word);
        if (cur.length && width(cand) > maxPx) {
          out.push(cur);
          cur = word.filter((g, k) => !(k === 0 && g.ch === ' '));
        } else cur = cand;
        while (cur.length > 1 && width(cur) > maxPx) {
          let k = 1;
          while (k < cur.length && width(cur.slice(0, k + 1)) <= maxPx) k++;
          out.push(cur.slice(0, k));
          cur = cur.slice(k);
        }
        i = j;
      }
      if (cur.length) out.push(cur);
    }
    return out;
  }

  /** Cuts a line to its room, with ".." (DialogueText.trim). */
  function trim(glyphs, maxPx) {
    if (width(glyphs) <= maxPx) return glyphs;
    const out = [], dot = (g) => ({ ch: '.', rgb: g ? g.rgb : null, deco: 0 });
    for (const g of glyphs) { if (width(out.concat([g, dot(g), dot(g)])) > maxPx) break; out.push(g); }
    return out.concat([dot(out[out.length - 1]), dot(out[out.length - 1])]);
  }

  /* ───────────── Pictures ───────────── */

  const blank = (w, h) => ({ w, h, data: new Uint8ClampedArray(w * h * 4) });
  function rect(p, x, y, w, h, c) {
    for (let yy = Math.max(0, y); yy < Math.min(p.h, y + h); yy++) for (let xx = Math.max(0, x); xx < Math.min(p.w, x + w); xx++) p.data.set(c.length > 3 ? c : [...c, 255], (yy * p.w + xx) * 4);
    return p;
  }
  /** Rows of letters -> a picture; `pal` has a colour per letter */
  function sprite(rows, pal) {
    const p = blank(rows[0].length, rows.length);
    rows.forEach((r, y) => [...r].forEach((c, x) => { if (pal[c]) rect(p, x, y, 1, 1, pal[c]); }));
    return p;
  }
  const at = (p, x, y) => p.data.subarray((y * p.w + x) * 4, (y * p.w + x) * 4 + 4);

  /** Which column (row) of a picture `from` px long each of `to` px shows. `edge` px at both ends keep their size, and so
      do `keep` px in the middle (the crown of a frame); 0 = stretched as a whole. */
  function spread(from, to, edge, keep) {
    const out = new Array(to);
    if (from === to) { for (let i = 0; i < to; i++) out[i] = i; return out; }
    const e = Math.min(edge || 0, from >> 1, to >> 1);
    const fill = (a, b, sa, sb) => { for (let i = a; i < b; i++) out[i] = Math.min(sb - 1, sa + Math.floor((i - a + 0.5) * (sb - sa) / (b - a))); };
    for (let i = 0; i < e; i++) { out[i] = i; out[to - 1 - i] = from - 1 - i; }
    const k = keep && from - 2 * e > keep + 2 && to - 2 * e > keep + 2 ? keep : 0;
    if (!k) { fill(e, to - e, e, Math.max(e + 1, from - e)); return out; }
    const s = (from - k) >> 1, t = (to - k) >> 1;
    fill(e, t, e, s);
    for (let i = 0; i < k; i++) out[t + i] = s + i;
    fill(t + k, to - e, s + k, from - e);
    return out;
  }

  /** The picture at another size, pixels stay sharp. */
  function fit(p, w, h, edge, keep) {
    if (p.w === w && p.h === h) return p;
    const cols = spread(p.w, w, edge, keep), rows = spread(p.h, h, edge, 0), out = blank(w, h);
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) out.data.set(at(p, cols[x], rows[y]), (y * w + x) * 4);
    return out;
  }

  const cache = new Map();
  function load(url) {
    if (!url) return Promise.resolve(null);
    if (cache.has(url)) return cache.get(url);
    const job = new Promise((resolve) => {
      const img = new Image();
      img.onload = () => {
        const c = document.createElement('canvas');
        c.width = Math.max(1, Math.min(1024, img.naturalWidth)); c.height = Math.max(1, Math.min(1024, img.naturalHeight));
        const g = c.getContext('2d', { willReadFrequently: true });
        g.drawImage(img, 0, 0);
        resolve({ w: c.width, h: c.height, data: g.getImageData(0, 0, c.width, c.height).data });
      };
      img.onerror = () => resolve(null);
      img.src = url;
    });
    if (cache.size > 200) cache.clear();
    cache.set(url, job);
    return job;
  }
  function canvasOf(p) {
    if (!p.canvas) {
      p.canvas = document.createElement('canvas');
      p.canvas.width = p.w; p.canvas.height = p.h;
      p.canvas.getContext('2d').putImageData(new ImageData(new Uint8ClampedArray(p.data), p.w, p.h), 0, 0);
    }
    return p.canvas;
  }
  const toDataUrl = (p) => canvasOf(p).toDataURL('image/png');

  /** Skin shown in the app until the user picks the NPC's own (GUI Studio shows it too). It never goes into an export. */
  const PREVIEW_SKIN = 'img/preview_skin.png';
  const onlyPreview = (l) => l.avatar.on && l.avatar.d3 && !l.avatar.skin;

  /** The dark backdrop, 128 px wide; it is repeated over the width of the screen. The game leaves out everything fainter
      than a tenth: up there single dots stand for it, so that no edge shows. */
  function backdrop(o) {
    const p = blank(128, o.h), dots = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5], min = 27;
    for (let y = 0; y < o.h; y++) {
      const a = 255 * o.strength / 100 * Math.pow((y + 1) / o.h, 1.35);
      for (let x = 0; x < 128; x++) if (a >= min || a / min * 16 > dots[(y % 4) * 4 + x % 4] + 0.5) p.data.set([6, 6, 12, Math.round(Math.max(a, min))], (y * 128 + x) * 4);
    }
    return p;
  }

  /** Pixels per GUI pixel a picture can have on Java: a glyph is at most 256 px high and reaches from its top down to the
      line of the ActionBar (dialogue_layout.rs cuts it into pieces of 64 GUI pixels). */
  function detail(y, h) {
    const need = Math.ceil(Math.max(-65 - y, Math.min(64, h)) / 2) * 2;
    return [4, 3, 2.5, 2, 1.5].find(s => need * s <= 256) || 1;
  }

  /** The NPC in 3D, drawn by the same code as the Player Model of GUI Studio (gs_mcrender.js) */
  async function figure(a) {
    const gs = root.GS || {}, s = detail(a.y, a.h), out = blank(Math.round(a.w * s), Math.round(a.h * s));
    out.s = s;
    if (!gs.McRender) return out;
    const src = await load(a.skin || PREVIEW_SKIN);
    if (!src) return out;
    const k = src.w / 64, square = src.w === src.h;
    const slim = square && Number.isInteger(k) && at(src, 54 * k, 20 * k)[3] === 0;
    // head to waist, or the whole player; room at the sides for a turned body
    const unit = Math.min(out.w / (a.full ? 17 : 18.5), out.h / (a.full ? 33.5 : 21.5));
    const c = document.createElement('canvas'), o = document.createElement('canvas');
    c.width = Math.ceil(unit * 26); c.height = Math.ceil(unit * 33.5);
    gs.McRender.player(c, canvasOf(src), { yaw: a.yaw, headYaw: a.headYaw, headPitch: a.headPitch, pitch: a.pitch, slim });
    o.width = out.w; o.height = out.h;
    const g = o.getContext('2d', { willReadFrequently: true });
    g.drawImage(c, Math.round((out.w - c.width) / 2), a.full ? out.h - c.height : 0);
    out.data = g.getImageData(0, 0, out.w, out.h).data;
    return out;
  }
  /** A drawn or photographed picture keeps up to four pixels per GUI pixel */
  function sharp(src, r) {
    const s = r.edge ? 1 : Math.min(detail(r.y, r.h), src.w / r.w, src.h / r.h), step = [4, 3, 2.5, 2, 1.5].find(x => x <= s) || 1;
    const p = fit(src, Math.round(r.w * step), Math.round(r.h * step), r.edge || 0);
    return step === 1 ? p : { w: p.w, h: p.h, data: p.data, s: step };
  }

  /* ── drawn here: icons for choices ── */
  const IPAL = { k: [30, 28, 38], w: [250, 250, 252], g: [170, 174, 190], r: [226, 62, 72], R: [150, 32, 48], p: [255, 150, 156], y: [255, 206, 84], Y: [206, 138, 40], b: [92, 150, 230], B: [52, 92, 166], n: [150, 98, 58], N: [100, 62, 38], e: [96, 196, 108], E: [48, 130, 70] };
  const ICON_ART = {
    chat: ['.kkkkkkk.', 'kwwwwwwwk', 'kwwwwwwwk', 'kwkwkwkwk', 'kwwwwwwwk', 'kgwwwwwgk', '.kkwgkkk.', '..kwk....', '..kk.....'],
    heart: ['.........', '.kkk.kkk.', 'krrrkrrrk', 'krprrrrrk', 'krrrrrrrk', '.krrrrRk.', '..krrRk..', '...kRk...', '....k....'],
    gift: ['..kk.kk..', '.kyykyyk.', 'kkkyyykkk', 'krrryrrrk', 'kkkkkkkkk', '.krryrrk.', '.krryrrk.', '.kRRYRRk.', '.kkkkkkk.'],
    coin: ['..kkkkk..', '.kyyyyyk.', 'kyyYYYyyk', 'kyYyyyyyk', 'kyYyyyyyk', 'kyYyyyyyk', 'kyyYYYyyk', '.kYYYYYk.', '..kkkkk..'],
    sword: ['......kkk', '.....kwwk', '....kwgk.', '...kwgk..', 'kk.kgk...', 'kyyyk....', '.kyyk....', 'kNkyyk...', 'kkk.kk...'],
    book: ['.kkkkkkk.', 'kbbbbbbBk', 'kbyyyybBk', 'kbbbbbbBk', 'kbyyybbBk', 'kbbbbbbBk', 'kBBBBBBBk', 'kwwwwwwwk', '.kkkkkkk.'],
    star: ['....k....', '...kyk...', '...kyk...', 'kkkyyykkk', 'kyyyyyyYk', '.kyyyyYk.', '.kyyYyyk.', 'kyYk.kYYk', 'kk.....kk'],
    question: ['..kkkkk..', '.kbbbbbk.', 'kbbwwwbbk', 'kbbbbwbBk', 'kbbwwbbBk', 'kbbbbbbBk', 'kbbwbbBBk', '.kBBBBBk.', '..kkkkk..'],
    door: ['.kkkkkkk.', '.knnnnNk.', '.knNNnNk.', '.knNNnNk.', '.knnnnNk.', '.knnnyNk.', '.knNNnNk.', '.knNNnNk.', '.kkkkkkk.'],
    quest: ['...kkk...', '...kyk...', '...kyk...', '...kyk...', '...kyk...', '...kYk...', '...kkk...', '...kyk...', '...kkk...'],
    yes: ['.........', '.......kk', '......kek', '.....kek.', 'kk..kek..', 'kek.kEk..', '.kekEk...', '..kEk....', '...k.....'],
    no: ['kk.....kk', 'krk...krk', '.krk.krk.', '..krkrk..', '...krk...', '..kRkRk..', '.kRk.kRk.', 'kRk...kRk', 'kk.....kk'],
  };
  const icon = (name) => (ICON_ART[name] ? sprite(ICON_ART[name], IPAL) : null);

  /* ───────────── Ready-made layouts ───────────── */

  /** Filled panel with a 1 px outline and corners cut by one pixel */
  function panel(w, h, fill, line, more) {
    const p = blank(w, h);
    rect(p, 1, 0, w - 2, h, line); rect(p, 0, 1, w, h - 2, line);
    rect(p, 1, 1, w - 2, h - 2, fill);
    if (more) more(p);
    return p;
  }
  /** Fades out to the right (or to both sides) */
  function fade(w, h, c, both) {
    const p = blank(w, h);
    for (let x = 0; x < w; x++) {
      const t = both ? Math.min(1, Math.min(x + 1, w - x) / (w * 0.28)) : 1 - x / w;
      rect(p, x, 0, 1, h, [c[0], c[1], c[2], Math.round(c[3] * t * (both ? t * (3 - 2 * t) : 1))]);
    }
    return p;
  }

  const PRESETS = [
    {
      id: 'classic', name: 'RPG box', desc: 'The box you know, with every piece free to move. Uses the pictures of the template.',
      make: () => ({ layout: clone(CLASSIC), art: {} }),
    },
    {
      id: 'bubble', name: 'Speech bubble', desc: 'The NPC stands at the bottom of the screen and talks in a bubble. Choices are a short list below it.',
      make: () => ({
        layout: mix(CLASSIC, {
          preset: 'bubble',
          box: { x: -46, y: -154, w: 192, h: 50, edge: 5 },
          frame: { on: false }, avatar: { x: -120, y: -128, w: 68, h: 78, d3: true },
          plate: { x: -42, y: -162, w: 74, h: 14, edge: 4 }, name: { x: -38, y: -159, w: 66, align: 'center', shadow: true },
          text: { x: -38, y: -142, w: 178, rows: 3, step: 11, shadow: false },
          choices: { x: -40, y: -97, w: 140, h: 13, step: 15, max: 3, textX: 17, textY: 3, panel: { on: false }, row: { on: true, edge: 3 }, sel: { on: true, edge: 3 }, hand: { on: false }, icon: { on: true, x: 4, y: 2, size: 9 } },
          extras: [{ id: 'tail', name: 'Bubble tail', x: -40, y: -106, w: 9, h: 9, show: 'always', img: '' }],
        }),
        art: {
          dialogueBg: panel(192, 50, [250, 250, 253], [44, 42, 58], (p) => { rect(p, 1, 47, 190, 2, [214, 216, 228]); }),
          nameplate: panel(74, 14, [52, 44, 62], [28, 24, 36], (p) => { rect(p, 1, 1, 72, 1, [92, 80, 104]); }),
          choiceRow: fade(140, 13, [14, 13, 22, 165]),
          choiceSel: (() => { const p = fade(140, 13, [226, 160, 52, 215]); rect(p, 0, 0, 2, 13, [255, 222, 128]); return p; })(),
        },
        extra: { tail: sprite(['kffffffk.', 'kffffffk.', 'kddddddk.', 'kdddddk..', 'kddddk...', 'kdddk....', 'kddk.....', 'kdk......', 'kk.......'], { k: [44, 42, 58], f: [250, 250, 253], d: [214, 216, 228] }) },
        colors: { name: '#ffd97a', dialogue: '#38343f', answer: '#f2f0f6', selected: '#fff4cf' },
      }),
    },
    {
      id: 'novel', name: 'Visual novel', desc: 'A wide bar with the NPC standing behind it. Choices are buttons on the right.',
      make: () => ({
        layout: mix(CLASSIC, {
          preset: 'novel', shade: { h: 220 },
          box: { x: -160, y: -106, w: 320, h: 56, edge: 5 },
          frame: { on: false }, avatar: { x: -152, y: -192, w: 76, h: 86, d3: true },
          plate: { x: -66, y: -121, w: 88, h: 16, edge: 5 }, name: { x: -60, y: -117, w: 76, align: 'center' },
          text: { x: -148, y: -96, w: 296, rows: 4, step: 11 },
          choices: { x: 2, y: -194, w: 158, h: 16, step: 19, max: 4, textX: 18, textY: 5, panel: { on: false }, row: { on: true, edge: 4 }, sel: { on: true, edge: 4 }, hand: { on: false }, icon: { on: true, x: 5, y: 4, size: 9 } },
        }),
        art: {
          dialogueBg: panel(320, 56, [22, 25, 40, 232], [10, 11, 20], (p) => { rect(p, 1, 1, 318, 1, [214, 180, 112]); rect(p, 1, 2, 318, 1, [98, 80, 58]); }),
          nameplate: panel(88, 16, [40, 44, 66], [10, 11, 20], (p) => { rect(p, 1, 1, 86, 1, [214, 180, 112]); }),
          choiceRow: panel(158, 16, [26, 29, 46, 236], [10, 11, 20], (p) => { rect(p, 1, 14, 156, 1, [58, 62, 88]); }),
          choiceSel: panel(158, 16, [74, 66, 78, 246], [232, 198, 128]),
        },
        colors: { name: '#f2d59a', dialogue: '#ece9f2', answer: '#c9c6d6', selected: '#ffe3a6' },
      }),
    },
    {
      id: 'subtitle', name: 'Subtitle', desc: 'Only text, like a film. Choices stand side by side. Good for walking while someone talks.',
      make: () => ({
        layout: mix(CLASSIC, {
          preset: 'subtitle',
          box: { x: -160, y: -94, w: 320, h: 28, edge: 0 },
          frame: { on: false }, avatar: { on: false }, plate: { on: false },
          name: { x: -100, y: -106, w: 200, align: 'center' },
          text: { x: -140, y: -90, w: 280, rows: 2, step: 11, align: 'center' },
          choices: { x: -153, y: -64, w: 98, h: 13, dir: 'h', step: 104, max: 3, align: 'center', textX: 4, textY: 2, panel: { on: false }, row: { on: false }, sel: { on: true, edge: 0 }, hand: { on: false }, icon: { on: false } },
        }),
        art: {
          dialogueBg: fade(320, 28, [8, 8, 14, 170], true),
          choiceSel: (() => { const p = fade(98, 13, [255, 214, 120, 70], true), l = fade(98, 1, [255, 214, 120, 255], true); p.data.set(l.data, 12 * 98 * 4); return p; })(),
        },
        colors: { name: '#ffd678', dialogue: '#ffffff', answer: '#c8c8d0', selected: '#ffe9b0' },
        settings: { answerNumbers: false },
      }),
    },
    {
      id: 'card', name: 'Side card', desc: 'A card right of the crosshair, so the NPC stays in view.',
      make: () => ({
        layout: mix(CLASSIC, {
          preset: 'card', shade: { h: 200 },
          box: { x: 34, y: -196, w: 156, h: 92, edge: 18 },
          frame: { on: false }, avatar: { on: false }, plate: { on: false },
          name: { x: 46, y: -191, w: 138 },
          text: { x: 46, y: -173, w: 138, rows: 5, step: 12 },
          choices: { x: 34, y: -101, w: 156, h: 14, step: 16, max: 3, textX: 18, textY: 4, panel: { on: false }, row: { on: true, edge: 4 }, sel: { on: true, edge: 4 }, hand: { on: false }, icon: { on: true, x: 5, y: 3, size: 9 } },
        }),
        art: {
          dialogueBg: panel(156, 92, [31, 36, 42, 236], [13, 15, 19], (p) => { rect(p, 1, 1, 154, 15, [43, 51, 58, 244]); rect(p, 1, 16, 154, 1, [20, 24, 29]); rect(p, 1, 1, 4, 90, [96, 176, 140]); }),
          choiceRow: panel(156, 14, [31, 36, 42, 226], [13, 15, 19], (p) => { rect(p, 1, 1, 2, 12, [70, 82, 90]); }),
          choiceSel: panel(156, 14, [54, 84, 76, 244], [13, 15, 19], (p) => { rect(p, 1, 1, 4, 12, [130, 220, 176]); }),
        },
        colors: { name: '#9fe6c0', dialogue: '#e8ecee', answer: '#b9c2c6', selected: '#e6fff2' },
      }),
    },
  ];
  const ART_KEYS = ['dialogueBg', 'portraitFrame', 'nameplate', 'answerBg', 'choiceRow', 'choiceSel', 'choiceHand'];

  const luminance = (hex) => { const n = parseInt(String(hex || '').slice(1), 16) || 0; return (0.3 * (n >> 16 & 255) + 0.59 * (n >> 8 & 255) + 0.11 * (n & 255)) / 255; };

  /** Puts a ready-made layout into the project. Its pictures become the dialogue's own; an own NPC picture stays. */
  function applyPreset(proj, id, opts) {
    const def = PRESETS.find(p => p.id === id);
    if (!def) throw new Error('No such layout: ' + id + ' (' + PRESETS.map(p => p.id).join(', ') + ')');
    const m = def.make();
    const tex = proj.customTextures = proj.customTextures || {};
    for (const k of ART_KEYS) tex[k] = m.art[k] ? toDataUrl(m.art[k]) : '';
    // the skin and the angles of the 3D NPC stay the user's
    const was = proj.layout && proj.layout.avatar;
    if (was && m.layout.avatar.d3) for (const k of ['skin', 'yaw', 'headYaw', 'headPitch', 'pitch']) m.layout.avatar[k] = was[k];
    for (const e of m.layout.extras) e.img = toDataUrl(m.extra[e.id]);
    const o = opts || {}, t = o.theme, colors = m.colors || (t && { name: t.nameColor, dialogue: t.textColor, answer: t.textColor, selected: t.accent });
    if (!m.colors && t && luminance(t.textColor) < 0.35) {
      colors.name = t.textColor;
      m.layout.name.shadow = m.layout.text.shadow = m.layout.choices.shadow = false;
    }
    if (colors && !o.keepColors) proj.colors = { ...proj.colors, ...colors };
    proj.settings = { ...proj.settings, ...(m.settings || {}), showName: true, showPortrait: true, backgroundFog: true };
    proj.layout = normalize(m.layout);
    return proj.layout;
  }

  /* ───────────── The finished dialogue: places, and pictures at their size ───────────── */

  const TEX_OF = { box: 'dialogueBg', frame: 'portraitFrame', avatar: 'avatar', plate: 'nameplate', panel: 'answerBg', row: 'choiceRow', sel: 'choiceSel', hand: 'choiceHand' };
  const THEME_OF = { box: 'bgPreview', frame: 'portraitPreview', avatar: 'avatarPreview', plate: 'answerPreview', panel: 'answerBoxPreview', row: 'answerPreview', sel: 'answerPreview', hand: 'handPreview' };

  /** Where everything goes. The pictures are named; pictures() has them. */
  function places(proj) {
    const l = normalize(proj.layout), s = proj.settings || {}, c = l.choices;
    const name = s.showName !== false, face = s.showPortrait !== false;
    const pic = (id, r) => ({ pic: id, x: r.x, y: r.y });
    const extra = (e) => pic('x_' + e.id, e);
    const shown = l.extras.filter(e => e.on);
    const back = [];
    if (l.box.on) back.push(pic('box', l.box));
    shown.filter(e => !e.front && e.show === 'always').forEach(e => back.push(extra(e)));
    if (face && l.frame.on) back.push(pic('frame', l.frame));
    if (face && l.avatar.on) back.push(pic('avatar', l.avatar));
    if (name && l.plate.on) back.push(pic('plate', l.plate));
    const slots = [];
    for (let i = 0; i < c.max; i++) {
      const x = c.x + (c.dir === 'h' ? i * c.step : 0), y = c.y + (c.dir === 'h' ? 0 : i * c.step);
      slots.push({
        x, y,
        idle: c.row.on ? { pic: 'row', x, y } : null,
        sel: c.sel.on ? { pic: 'sel', x, y } : null,
        hand: c.hand.on ? { pic: 'hand', x: x + c.hand.x, y: y + c.hand.y } : null,
        icon: c.icon.on ? { x: x + c.icon.x, y: y + c.icon.y } : null,
        text: { x: x + c.textX, y: y + c.textY, w: Math.max(12, c.w - c.textX - (c.align === 'center' ? c.textX : 2)), align: c.align, shadow: c.shadow },
      });
    }
    return {
      back,
      front: shown.filter(e => e.front && e.show === 'always').map(extra),
      name: name && l.name.on ? { x: l.name.x, y: l.name.y, w: l.name.w, align: l.name.align, shadow: l.name.shadow } : null,
      text: { x: l.text.x, y: l.text.y, w: l.text.w, rows: l.text.rows, step: l.text.step, align: l.text.align, shadow: l.text.shadow },
      choices: { dir: c.dir, step: c.step, w: c.w, h: c.h, panel: (c.panel.on ? [pic('panel', c.panel)] : []).concat(shown.filter(e => e.show === 'choices').map(extra)), slots },
      shade: s.backgroundFog !== false && l.shade.on ? { pic: 'shade', h: l.shade.h } : null,
    };
  }

  /** Choices with a picture (one of ICONS by name, or a PNG data URL): their keys ("aa", "ab" ...) and the pictures behind them */
  function iconKeys(proj) {
    const byImage = new Map();
    if (normalize(proj.layout).choices.icon.on) {
      for (const p of proj.pages || []) for (const a of p.answers || []) {
        if (!a.icon || !(ICON_ART[a.icon] || /^data:image\/png;/.test(a.icon)) || byImage.has(a.icon) || byImage.size >= 60) continue;
        byImage.set(a.icon, 'abc'[Math.floor(byImage.size / 26)] + 'abcdefghijklmnopqrstuvwxyz'[byImage.size % 26]);
      }
    }
    return { byImage };
  }

  /** Every picture of the dialogue at its final size: Map name -> picture */
  async function pictures(proj, theme) {
    const l = normalize(proj.layout), c = l.choices, tex = proj.customTextures || {}, out = new Map();
    const sizes = { box: l.box, frame: l.frame, avatar: l.avatar, plate: l.plate, panel: c.panel, row: { w: c.w, h: c.h, edge: c.row.edge }, sel: { w: c.w, h: c.h, edge: c.sel.edge }, hand: c.hand };
    const used = new Set();
    const p = places(proj);
    if (p.shade) out.set('shade', backdrop(l.shade));
    [...p.back, ...p.front, ...p.choices.panel, ...p.choices.slots.flatMap(s => [s.idle, s.sel, s.hand])].forEach(a => a && used.add(a.pic));
    for (const [id, r] of Object.entries(sizes)) {
      if (!used.has(id)) continue;
      if (id === 'avatar' && l.avatar.d3) { out.set(id, await figure(l.avatar)); continue; }
      const own = tex[TEX_OF[id]];
      const src = await load(own || (theme && theme[THEME_OF[id]]) || '');
      // the crown or gem of a template's frame keeps its shape
      out.set(id, !src ? blank(r.w, r.h) : id === 'avatar' ? sharp(src, r) : fit(src, r.w, r.h, r.edge || 0, !own && id === 'box' ? 17 : 0));
    }
    for (const e of l.extras) {
      if (!used.has('x_' + e.id)) continue;
      const src = await load(e.img);
      out.set('x_' + e.id, src ? sharp(src, e) : blank(e.w, e.h));
    }
    for (const [img, key] of iconKeys(proj).byImage) {
      const src = icon(img) || await load(img);
      out.set('ic_' + key, src ? fit(src, c.icon.size, c.icon.size, 0) : blank(c.icon.size, c.icon.size));
    }
    return out;
  }

  const hasThai = (proj) => THAI.test([proj.speaker, ...(proj.pages || []).flatMap(p => [p.speaker, ...(p.lines || []), ...(p.answers || []).flatMap(a => [a.text, ...(a.reply || [])])])].join(' '));

  /** What the export needs (project.layoutBuild). Null when the dialogue uses the fixed box. */
  async function build(proj, theme) {
    if (!proj.layout) return null;
    const lay = normalize(proj.layout);
    if (onlyPreview(lay)) { lay.avatar.on = false; proj = { ...proj, layout: lay }; }
    const pics = {}, icons = {}, iconSrc = {};
    for (const [id, p] of await pictures(proj, theme)) pics[id] = { data: toDataUrl(p), s: p.s || 1 };
    for (const [src, key] of iconKeys(proj).byImage) { icons[key] = 'ic_' + key; iconSrc[key] = src; }
    return { v: 1, pics, ...places(proj), icons, iconSrc, thai: hasThai(proj) ? thaiWidths() || [] : [] };
  }

  /* ───────────── Drawing ───────────── */

  const shade = (hex) => { const n = parseInt(String(hex || '#ffffff').slice(1), 16) || 0; return `rgb(${(n >> 16 & 255) >> 2},${(n >> 8 & 255) >> 2},${(n & 255) >> 2})`; };

  /** One line of glyphs { ch, rgb, deco } with its capital letters starting at (x, y), in GUI pixels */
  function drawText(ctx, x, y, glyphs, color, shadow) {
    const font = model() ? model().PIXEL_FONT : {};
    const pass = (dx, dy, dark) => {
      let cx = x, i = 0;
      while (i < glyphs.length) {
        const g = glyphs[i], c = g.rgb || color, bold = g.deco & 1;
        ctx.fillStyle = dark ? shade(c) : c;
        const start = cx;
        if (THAI.test(g.ch)) {
          let run = '';
          while (i < glyphs.length && THAI.test(glyphs[i].ch) && (glyphs[i].rgb || color) === c) { run += glyphs[i].ch; cx += advance(glyphs[i].ch); i++; }
          ctx.font = '9px "KzThai", sans-serif';
          ctx.textBaseline = 'alphabetic';
          ctx.fillText(run, start + dx, y + 7 + dy);
        } else {
          const art = g.ch === '*' ? ['#.#', '.#.', '#.#'] : font[g.ch];
          if (art) {
            art.forEach((row, ry) => {
              const lean = g.deco & 2 ? Math.round((4 - ry) / 4) : 0;
              for (let rx = 0; rx < row.length; rx++) if (row[rx] === '#') ctx.fillRect(cx + rx + lean + dx, y + ry + dy, bold ? 2 : 1, 1);
            });
          } else { ctx.font = '8px sans-serif'; ctx.textBaseline = 'alphabetic'; ctx.fillText(g.ch, cx + dx, y + 7 + dy); }
          cx += advance(g.ch, bold);
          i++;
        }
        if (g.deco & 4) ctx.fillRect(start + dx, y + 8 + dy, cx - start, 1);
        if (g.deco & 8) ctx.fillRect(start + dx, y + 3 + dy, cx - start, 1);
      }
    };
    if (shadow) pass(1, 1, true);
    pass(0, 0, false);
  }
  function drawLine(ctx, line, glyphs, full, color) {
    const x = line.align === 'center' ? line.x + Math.round((line.w - width(full || glyphs)) / 2) : line.x;
    drawText(ctx, x, line.y, glyphs, color, line.shadow);
  }

  /**
   * Draws the dialogue; the context is already moved so that (0, 0) is the middle of the bottom edge and 1 = one GUI pixel.
   * @param v { name, typed, full: glyph lines, choices: [{ glyphs, icon }] or null, selected, colors }
   */
  function paint(ctx, p, pics, v) {
    ctx.imageSmoothingEnabled = false;
    const put = (a) => { const pic = a && pics.get(a.pic); if (pic) ctx.drawImage(canvasOf(pic), a.x, a.y, pic.w / (pic.s || 1), pic.h / (pic.s || 1)); };
    if (p.shade && pics.get('shade')) for (let x = -640; x < 640; x += 128) put({ pic: 'shade', x, y: -p.shade.h });
    p.back.forEach(put);
    if (p.name && v.name) drawLine(ctx, p.name, trim(v.name, p.name.w), null, v.colors.name);
    v.typed.slice(0, p.text.rows).forEach((g, i) => drawLine(ctx, { ...p.text, y: p.text.y + i * p.text.step }, g, v.full[i], v.colors.dialogue));
    if (v.choices && v.choices.length) {
      p.choices.panel.forEach(put);
      const first = firstChoice(v.choices.length, v.selected, p.choices.slots.length);
      p.choices.slots.forEach((s, i) => {
        const c = v.choices[first + i];
        if (!c) return;
        const on = first + i === v.selected;
        put(on && s.sel ? s.sel : s.idle);
        if (on) put(s.hand);
        if (s.icon && c.icon) put({ pic: 'ic_' + c.icon, ...s.icon });
        drawLine(ctx, s.text, trim(c.glyphs, s.text.w), null, on ? v.colors.selected : v.colors.answer);
      });
    }
    p.front.forEach(put);
  }

  /** First choice shown when more choices than places: the selected one stays in view (DialogueLayout.firstChoice) */
  const firstChoice = (count, selected, room) => Math.max(0, Math.min(selected - room + 1, count - room));

  root.KzDlgLayout = {
    CLASSIC, PRESETS, ICONS: Object.keys(ICON_ART), MAX_CHOICES, MAX_EXTRAS,
    normalize, applyPreset, places, pictures, build, iconKeys, paint, firstChoice, drawText,
    advance, width, wrap, trim, isThai: (s) => THAI.test(String(s || '')),
    spread, fit, blank, detail, icon, onlyPreview, load, toDataUrl, canvasOf,
  };
})(typeof window !== 'undefined' ? window : globalThis);
