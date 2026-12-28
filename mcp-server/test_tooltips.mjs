// Tooltip Studio tools (tt_*) with the app closed: every tool, every template, and what must be refused.
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'kaizer-tt-test-'));
const proc = spawn(process.execPath, [path.join(HERE, 'index.mjs')], {
  env: { ...process.env, KAIZER_TT_PROJECTS_DIR: path.join(tmp, 'tt'), KAIZER_GUI_PROJECTS_DIR: path.join(tmp, 'gui'), KAIZER_HUD_PROJECTS_DIR: path.join(tmp, 'hud'), KAIZER_DLG_PROJECTS_DIR: path.join(tmp, 'dlg'), KAIZER_MCP_BRIDGE_FILE: path.join(tmp, 'none.json') },
  stdio: ['pipe', 'pipe', 'inherit'],
});
let seq = 0, buf = '';
const waiting = new Map();
proc.stdout.on('data', (d) => {
  buf += d;
  for (let i; (i = buf.indexOf('\n')) >= 0; buf = buf.slice(i + 1)) { const m = JSON.parse(buf.slice(0, i)); waiting.get(m.id)?.(m); waiting.delete(m.id); }
});
const rpc = (method, params) => new Promise((resolve) => { const id = ++seq; waiting.set(id, resolve); proc.stdin.write(JSON.stringify({ jsonrpc: '2.0', id, method, params }) + '\n'); });
async function call(name, args = {}) {
  const r = (await rpc('tools/call', { name, arguments: args })).result;
  if (r.isError) throw new Error(r.content[0].text);
  const text = r.content.find((c) => c.type === 'text');
  return JSON.parse(text.text);
}
const refused = async (name, args, re) => assert.rejects(call(name, args), (e) => { assert.match(e.message, re); return true; });
const file = (id) => JSON.parse(fs.readFileSync(path.join(tmp, 'tt', `${id}.json`), 'utf8'));

try {
  await rpc('initialize', { protocolVersion: '2025-06-18', capabilities: {} });
  const tools = (await rpc('tools/list', {})).result.tools;
  const mine = tools.filter((t) => t.name.startsWith('tt_'));
  assert.equal(mine.length, 12);
  assert.equal(new Set(tools.map((t) => t.name)).size, tools.length, 'no tool name twice');
  for (const t of mine) assert.ok(t.description.length > 40 && t.inputSchema.type === 'object', t.name);
  assert.deepEqual(mine.find((t) => t.name === 'tt_set_style').inputSchema.properties.width, { type: 'number', minimum: 150, maximum: 280, description: 'card width in px' });

  // reference
  const ref = await call('tt_reference');
  assert.equal(ref.templates.length, 34);
  assert.equal(ref.blocks.length, 12);
  assert.ok(ref.blocks.find((b) => b.type === 'card').set.rightTag);
  assert.equal(ref.plugins.length, 5);
  assert.ok((await call('tt_reference', { topic: 'rpg', plugin: 'mmoitems' })).plugins[0].skills.includes('FIREBOLT'));
  await refused('tt_reference', { topic: 'nope' }, /topic/);

  // every template: made, read back, reviewed
  for (const t of ref.templates) {
    const p = await call('tt_create_project', { template: t.key, id: `t_${t.key}` });
    const d = await call('tt_get_project', { project_id: p.project_id });
    assert.equal(d.id, `t_${t.key}`);
    assert.equal(d.blocks.length, p.blocks);
    const r = await call('tt_review', { project_id: p.project_id });
    assert.equal(r.errors, t.key === 'blank' ? 1 : 0, `${t.key}: ${JSON.stringify(r.findings)}`);
    await call('tt_delete_project', { project_id: p.project_id });
  }
  assert.equal((await call('tt_list_projects')).projects.length, 0);

  // a card from nothing
  const { project_id: id } = await call('tt_create_project', { id: 'fire blade', name: 'Fire Blade' });
  assert.equal(file(id).name, 'fire_blade');
  assert.equal(file(id).data.kind, 'kaizer-tooltip');
  await call('tt_set_style', { project_id: id, theme: 'crimson', panelPreset: 'crimson_rivet', width: 230, min_height: 0 });
  let d = await call('tt_get_project', { project_id: id });
  assert.deepEqual([d.box.accent, d.box.panelPreset, d.box.sliceBorder, d.box.width, d.box.minHeight], ['#ff4d63', 'crimson_rivet', 6, 230, 0]);

  const made = await call('tt_edit_blocks', { project_id: id, ops: [
    { op: 'add', type: 'header', set: { title: '{name}', subtitle: 'Mythic', icon: 'flame', stars: 5 } },
    { op: 'add', type: 'big_stats', set: { cols: [{ val: '{damage}', label: 'Damage', color: '#fff' }, { val: '12%', label: 'Crit' }] } },
    { op: 'add', type: 'text', set: { text: 'Burns all night.' } },
    { op: 'add', type: 'gems', set: { items: [{ color: '#ff4d63', label: 'Ruby' }] } },
    { op: 'add', type: 'divider', at: 1 },
  ] });
  assert.deepEqual(made.done.map((x) => `${x.type}@${x.index}`), ['header@0', 'big_stats@2', 'text@3', 'gems@4', 'divider@1']);
  d = await call('tt_get_project', { project_id: id });
  assert.equal(d.blocks[0].iconUseSprite, true, 'a named sprite is shown, not the item');
  assert.equal(d.blocks[2].cols[0].color, '#ffffff');
  assert.equal(d.blocks[4].items, '#ff4d63:Ruby');

  // index = the place before the call, also after a delete
  await call('tt_edit_blocks', { project_id: id, ops: [
    { op: 'delete', index: 1 }, { op: 'update', index: 2, type: 'big_stats', set: { cols: { 1: { val: '18%' } } } }, { op: 'duplicate', index: 3 }, { op: 'move', index: 4, to: 1 },
  ] });
  d = await call('tt_get_project', { project_id: id });
  assert.deepEqual(d.blocks.map((b) => b.type), ['header', 'gems', 'big_stats', 'text', 'text']);
  assert.deepEqual(d.blocks[2].cols.map((c) => c.val), ['{damage}', '18%']);

  // all or nothing
  const before = fs.readFileSync(path.join(tmp, 'tt', `${id}.json`), 'utf8');
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'delete', index: 0 }, { op: 'update', index: 99, set: {} }] }, /ops\[1\].*no block 99/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'update', index: 0, type: 'text', set: { text: 'x' } }] }, /is a header, not a text/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'update', index: 0, set: { colour: 'x' } }] }, /unknown field "colour".*titleColor/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'update', index: 0, set: { titleColor: 'red' } }] }, /not a colour/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'update', index: 0, set: { stars: 9 } }] }, /0 to 5/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'add', type: 'video' }] }, /not one of header/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'add', type: 'text', text: 'x' }] }, /go into "set"/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'delete', index: 0 }, { op: 'update', index: 0, set: { title: 'x' } }] }, /deleted earlier/);
  await refused('tt_edit_blocks', { project_id: id, ops: [] }, /expected a list/);
  await refused('tt_edit_blocks', { project_id: id, ops: [{ op: 'update', index: 2, set: { cols: [] } }] }, /1 to 4 columns/);
  await refused('tt_set_style', { project_id: id }, /Nothing to change/);
  await refused('tt_set_style', { project_id: id, theme: 'pink' }, /mythic/);
  await refused('tt_set_item', { project_id: id, placeholders: { 'a b': 'x' } }, /letters, digits/);
  await refused('tt_set_rpg', { project_id: id, abilities: [{ type: 'A', mode: 'SNEAK' }, { type: 'B', mode: 'SNEAK' }] }, /already used/);
  await refused('tt_set_rpg', { project_id: id, abilities: [{ type: 'A', mode: 'JUMP' }] }, /not one of RIGHT_CLICK/);
  assert.equal(fs.readFileSync(path.join(tmp, 'tt', `${id}.json`), 'utf8'), before, 'a refused edit changes nothing');

  // free blocks
  await call('tt_edit_blocks', { project_id: id, ops: [{ op: 'update', index: 4, set: { free: true } }] });
  d = await call('tt_get_project', { project_id: id });
  assert.deepEqual([d.blocks[4].fx, d.blocks[4].fy > 60, d.blocks[4].free], [8, true, true], 'it stays where it was drawn');
  await call('tt_edit_blocks', { project_id: id, ops: [{ op: 'update', index: 4, set: { fx: 45, fy: 12, fw: 100 } }] });
  let r = await call('tt_review', { project_id: id });
  assert.ok(r.findings.some((f) => f.level === 'error' && f.block === 4 && /drawn over/.test(f.issue)), JSON.stringify(r.findings));
  assert.ok(r.findings.some((f) => /\{damage\} has no source/.test(f.issue)));
  await call('tt_edit_blocks', { project_id: id, ops: [{ op: 'delete', index: 4 }] });

  // item, live values, RPG item with ability cards
  await call('tt_set_item', { project_id: id, material: 'minecraft:DIAMOND_SWORD', mmoRule: 'SWORD:', glint: true, placeholders: { name: { source: 'MMO:NAME', preview: 'Fire Blade' }, damage: 'MMO:ATTACK_DAMAGE', extra: '1' } });
  d = await call('tt_get_project', { project_id: id });
  assert.deepEqual([d.material, d.mmoRule, d.glint, d.placeholders.damage.source], ['diamond_sword', 'SWORD:', true, 'MMO:ATTACK_DAMAGE']);
  assert.ok((await call('tt_review', { project_id: id })).findings.some((f) => /\{extra\} is defined but no block/.test(f.issue)));
  await call('tt_set_item', { project_id: id, placeholders: { extra: null } });
  const rpg = await call('tt_set_rpg', { project_id: id, itemType: 'sword', itemId: 'FIRE_BLADE', tier: 'legendary', attackDamage: 148, lore: ['One', 'Two'], abilities: [{ type: 'FIREBOLT', cooldown: 12, mana: 25, damage: 80 }, { type: 'LEAP', mode: 'SNEAK' }] });
  assert.match(rpg.file, /MMOItems\/item/);
  d = await call('tt_get_project', { project_id: id });
  assert.deepEqual(d.rpg.abilities.map((a) => a.mode), ['RIGHT_CLICK', 'SNEAK']);
  assert.deepEqual(d.blocks.filter((b) => b.type === 'card').map((b) => [b.title, b.icon]), [['{ab1_name}', 'flame'], ['{ab2_name}', 'wing']]);
  assert.equal(d.placeholders.ab1_cd.source, 'MMO:ABILITY_1_CD');
  await call('tt_set_rpg', { project_id: id, abilities: [{ type: 'FREEZE' }] });
  d = await call('tt_get_project', { project_id: id });
  assert.deepEqual(d.blocks.filter((b) => b.type === 'card').map((b) => b.icon), ['frost'], 'one card per ability, the other is gone');
  await call('tt_set_rpg', { project_id: id, plugin: 'ecoitems' });
  assert.equal((await call('tt_get_project', { project_id: id })).rpg.abilities[0].mode, 'alt_click', 'modes follow the plugin');
  r = await call('tt_review', { project_id: id });
  assert.equal(r.errors, 0, JSON.stringify(r.findings));

  // what the review must see
  const bad = async (ops, item, re, level) => {
    const p = await call('tt_create_project', { id: 'check' });
    if (ops) await call('tt_edit_blocks', { project_id: p.project_id, ops });
    if (item) await call('tt_set_item', { project_id: p.project_id, ...item });
    const x = await call('tt_review', { project_id: p.project_id });
    assert.ok(x.findings.some((f) => f.level === level && re.test(f.issue)), `${re} in ${JSON.stringify(x.findings)}`);
    await call('tt_delete_project', { project_id: p.project_id });
  };
  await bad([{ op: 'add', type: 'stats', set: { left: 'A very long label for one row', right: 'And a long value as well' } }], null, /touch/, 'error');
  await bad([{ op: 'add', type: 'header', set: { title: 'The Extremely Long Name Of A Sword Nobody Can Read' } }], null, /px wide, there is room/, 'error');
  await bad([{ op: 'add', type: 'text', set: { text: 'dark', color: '#222222' } }], null, /contrast/, 'warning');
  await bad([{ op: 'add', type: 'text', set: { text: 'under', fx: 10, fy: 10 } }, { op: 'add', type: 'box', set: { fx: 5, fy: 5 } }], null, /covers/, 'error');
  await bad([{ op: 'add', type: 'box', set: { fx: 200, fy: 5, w: 90 } }], null, /wider than the card/, 'error');
  await bad([{ op: 'add', type: 'text', set: { text: Array.from({ length: 17 }, (_, i) => `L${i} %player_ping%`).join('\n') } }], null, /17 lines have live values/, 'error');
  await bad([{ op: 'add', type: 'text', set: { text: '\u9f8d %player_ping%' } }], null, /missing on Java/, 'warning');
  // Thai: known widths, words kept whole, taller lines, and nothing to complain about
  const th = await call('tt_create_project', { id: 'thai' });
  await call('tt_set_style', { project_id: th.project_id, thaiFont: 'mitr', minHeight: 0 });
  await call('tt_set_item', { project_id: th.project_id, itemModel: 'a:b' });
  await call('tt_edit_blocks', { project_id: th.project_id, ops: [{ op: 'add', type: 'text', set: { text: 'ผู้ถือดาบเล่มนี้จะแช่แข็งศัตรูทั้งหมดที่อยู่ใกล้เป็นเวลานาน', color: '#ffffff' } }, { op: 'add', type: 'text', set: { text: 'ค่า %player_ping%', color: '#ffffff' } }] });
  const thai = await call('tt_get_project', { project_id: th.project_id });
  assert.deepEqual([thai.box.thaiFont, thai.blocks[0].at.h, thai.blocks[1].at.h], ['mitr', 23, 11], 'two lines of 12 px, one of 12');
  assert.deepEqual((await call('tt_review', { project_id: th.project_id })).findings, []);
  await call('tt_delete_project', { project_id: th.project_id });
  await bad([{ op: 'add', type: 'text', set: { text: 'x' } }], { id: 'Not Good!' }, /becomes/, 'warning');
  await bad(Array.from({ length: 12 }, () => ({ op: 'add', type: 'card' })), null, /tall/, 'warning');

  // pictures: drawn with pixel_*, placed, read back with their frames
  const c = await call('pixel_canvas', { action: 'create', name: 'flame', w: 16, h: 16, starter: 'gem', preview: false });
  await call('pixel_layers', { canvas_id: c.canvas_id || c.id, action: 'frame_copy', frame: 0 });
  const placed = (await call('pixel_place', { target: 'tt_icon', canvas_id: c.canvas_id || c.id, project_id: id, block: 0 })).placed[0];
  assert.deepEqual([placed.attachedTo, placed.index, placed.frames], ['tt_offline', 0, 2]);
  const head = file(id).data.blocks[0];
  assert.deepEqual([head.iconMeta.frameH, head.iconMeta.frames, head.iconUseSprite], [c.h, 2, false]);
  assert.match((await call('tt_get_project', { project_id: id })).blocks[0].iconDataUrl, /^\[picture/);
  const again = await call('pixel_canvas', { action: 'create', from: { tt_icon: 0, project_id: id }, preview: false });
  assert.deepEqual([again.w, again.h, Array.isArray(again.frames) ? again.frames.length : again.frames], [c.w, c.h, 2]);
  await call('art_compose_layers', { width: 48, height: 48, layers: [{ type: 'rect', x: 0, y: 0, w: 48, h: 48, color: '#223344' }], attach_to: { target: 'tt_background', project_id: id } });
  assert.match(file(id).data.box.bgDataUrl, /^data:image\/png/);
  await refused('pixel_place', { target: 'tt_icon', canvas_id: c.canvas_id || c.id, project_id: id, block: 2 }, /icon works on/);

  // JSON in, and what needs the app
  const copy = await call('tt_create_project', { data: { name: 'x', data: { ...file(id).data, id: 'copy' } } });
  assert.equal((await call('tt_get_project', { project_id: copy.project_id })).blocks.length, file(id).data.blocks.length);
  await refused('tt_create_project', { data: { hello: 1 } }, /does not look like a Tooltip Studio project/);
  await refused('tt_create_project', { template: 'blank', data: {} }, /one of template/);
  await refused('tt_export', { output_path: path.join(tmp, 'x.zip'), project_id: id }, /needs KaizerHUD Studio open/);
  await refused('tt_open_project', { project_id: id }, /must be open/);
  await refused('tt_get_project', {}, /project_id is required/);
  await refused('tt_get_project', { project_id: '../../etc' }, /Invalid project id/);
  await refused('studio_layout_helper', { workspace: 'tt', op: 'align_left' }, /works on hud and gui/);

  const prompt = (await rpc('prompts/get', { name: 'build_tooltip', arguments: { item: 'a shared card', many: 'yes' } })).result.messages[0].content.text;
  assert.match(prompt, /MANY items/);
  assert.match((await rpc('resources/read', { uri: 'kaizer://docs/schema' })).result.contents[0].text, /Tooltip Studio \(tt_\*\)/);
  console.log(`Tooltip tools test passed (${mine.length} tools, ${ref.templates.length} templates).`);
} finally {
  proc.kill();
  fs.rmSync(tmp, { recursive: true, force: true });
}
