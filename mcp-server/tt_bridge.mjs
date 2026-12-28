// Tooltip Studio tools (tt_*). Templates, layout, edits and the review are the app's own files (ui/js/tooltip_model.js and
// tooltip_ops.js), so a tooltip edited here without the app is the same as one edited in it.
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';
import { ProjectStorage } from './storage.mjs';
import { resolveAppDataDir } from './live_client.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));

/** Tooltip Studio projects folder (`tooltip_projects/`), matching the desktop app */
export function resolveTtProjectsDir() {
  return process.env.KAIZER_TT_PROJECTS_DIR ? path.resolve(process.env.KAIZER_TT_PROJECTS_DIR) : path.join(resolveAppDataDir(), 'tooltip_projects');
}

function loadStudioFiles() {
  const box = { console };
  box.window = box;
  vm.createContext(box);
  for (const name of ['tooltip_model.js', 'tooltip_ops.js']) {
    const file = [path.join(HERE, 'studio_js', name), path.join(HERE, '..', 'ui', 'js', name)].find((f) => fs.existsSync(f));
    if (!file) throw new Error(`${name} is missing next to the MCP server: restart KaizerHUD Studio once, it writes the files again`);
    vm.runInContext(fs.readFileSync(file, 'utf8'), box, { filename: name });
  }
  return { Model: box.KzTooltipModel, Ops: box.KzTooltipOps };
}

const { Model, Ops } = loadStudioFiles();

/* ── Tool list ── */
const PROJECT = { type: 'string', description: 'Saved project. Leave out for the tooltip that is open in the app.' };

/** JSON schema of fields the way tooltip_ops.js checks them */
function schemaOf(fields) {
  const out = {};
  for (const [k, f] of Object.entries(fields)) {
    out[k] = f.t === 'num' ? { type: 'number', minimum: f.min, maximum: f.max }
      : f.t === 'bool' ? { type: 'boolean' }
        : f.t === 'enum' ? { enum: Array.from(f.values) }
          : { type: 'string' };
    const d = [f.t === 'color' ? '#rrggbb' : '', f.d || ''].filter(Boolean).join(', ');
    if (d) out[k].description = d;
  }
  return out;
}

const tool = (name, description, properties = {}, required = []) => ({
  name,
  description,
  inputSchema: { type: 'object', properties, ...(required.length ? { required } : {}) },
});

export const TT_TOOLS = [
  tool('tt_reference', 'What Tooltip Studio offers: templates (34 finished cards), blocks (12 types with every field), style (themes, frames, icons, animations), item (placeholders: PlaceholderAPI, MMOItems values), rpg (MMOItems, MythicCrucible, ExecutableItems, EcoItems, MyItems: cast modes and skills). Read "blocks" once before the first tt_edit_blocks.', {
    topic: { type: 'string', enum: ['all', 'templates', 'blocks', 'style', 'item', 'rpg'], description: 'Default all (about 19 KB)' },
    plugin: { type: 'string', enum: Object.keys(Model.RPG_PLUGINS), description: 'topic rpg: only this plugin, with its full skill list' },
  }),
  tool('tt_list_projects', 'Saved tooltips, and the tabs open in Tooltip Studio (also unsaved ones).'),
  tool('tt_get_project', 'Read one tooltip: item, style, blocks with their index and place on the card, placeholders, RPG item. Pictures are left out unless include_pictures.', { project_id: PROJECT, include_pictures: { type: 'boolean' } }),
  tool('tt_create_project', 'Make a tooltip from a template (tt_reference topic templates), an empty card, or project JSON. With Tooltip Studio open it becomes a new unsaved tab; otherwise it is saved as a project file.', {
    template: { type: 'string', enum: Array.from(Model.TEMPLATES, (t) => t.key), description: 'Default blank' },
    data: { type: 'object', description: 'Project JSON instead of a template (as File > Download JSON Project writes it)' },
    file_path: { type: 'string', description: 'A .json project file instead of a template' },
    id: { type: 'string', description: 'Tooltip id (a-z, 0-9, _), also the project name' },
    name: { type: 'string', description: 'Item name' },
    save: { type: 'boolean', description: 'Save the new tab at once (default false when the app is open)' },
    open_live: { type: 'boolean', description: 'When the app shows another workspace: switch to Tooltip Studio and open it (default true)' },
  }),
  tool('tt_open_project', 'Open a saved tooltip in the app, or show one of the open tabs. Switches to Tooltip Studio when needed.', { project_id: { type: 'string' }, tab: { type: 'number', description: 'Tab number from tt_list_projects' } }),
  tool('tt_delete_project', 'Delete a saved tooltip project file. Cannot be undone. A tab that shows it stays open as unsaved work.', { project_id: { type: 'string' } }, ['project_id']),
  tool('tt_set_style', 'Look of the whole card. theme sets all colours at once and recolours the blocks (recolor_blocks: false keeps them). null = back to the default.', {
    project_id: PROJECT, theme: { type: 'string', enum: Array.from(Model.THEMES, (t) => t.id) }, recolor_blocks: { type: 'boolean' }, ...schemaOf(Ops.STYLE_FIELDS),
  }),
  tool('tt_set_item', 'The item behind the card: id, name, material, which items of a plugin show it (mmoRule), and the live values. One card for many items: write {name} with source MMO:NAME in the title, and set mmoRule to a tier (LEGENDARY) or a type (SWORD:).', {
    project_id: PROJECT, ...schemaOf(Ops.ITEM_FIELDS),
    placeholders: { type: 'object', description: '{ "damage": { "source": "MMO:ATTACK_DAMAGE", "preview": "148" }, "old": null }. Then write {damage} in a text. null removes it from the blocks too.' },
  }),
  tool('tt_set_rpg', 'Write the item file of an RPG plugin with the card (stats, lore, abilities) and connect both. Values appear on the card as live placeholders; every ability gets its own Ability Card.', {
    project_id: PROJECT,
    enabled: { type: 'boolean', description: 'false = no item file (default true when values are given)' },
    plugin: { type: 'string', enum: Object.keys(Model.RPG_PLUGINS) }, ...schemaOf(Ops.RPG_FIELDS),
    lore: { description: 'Text or list of lines' },
    abilities: { type: 'array', items: { type: 'object' }, description: 'Replaces all: [{ type: "FIREBOLT", mode: "RIGHT_CLICK", cooldown: 12, mana: 25, damage: 80 }]. One ability per mode.' },
    ability_cards: { type: 'boolean', description: 'Add an Ability Card for each new ability (default true)' },
  }),
  tool('tt_edit_blocks', `Change the blocks, several at once and all or nothing. Later blocks are drawn on top.
- { op: "add", type, at?, set } (at = place in the list, default the end) - types: ${Object.keys(Ops.BLOCK_FIELDS).join(', ')}
- { op: "update", index, type?, set } (type = safety check) - { op: "delete", index } - { op: "move", index, to } - { op: "duplicate", index, to? } - { op: "clear" }
index is the place before this call, for every op. Blocks stack from top to bottom; fx / fy place a block freely (fw = its width).
Texts take & colours (&f, &l bold, &#ffaa22), {placeholders} and %papi%. Columns of big_stats: cols: [{ val, label, color }], or { "1": { val } } for one of them.`, {
    project_id: PROJECT, ops: { type: 'array', items: { type: 'object' } },
  }, ['ops']),
  tool('tt_review', 'Check a tooltip: text that is cut or runs over the edge, blocks on top of each other, low contrast, too tall for phones, live values without a source or that Java cannot show, more than 16 live lines, double cast modes, double ids, and which items will show it. Returns a score and a fix for each finding.', { project_id: PROJECT }),
  tool('tt_export', 'Export as one .zip to drag onto the server: Java pack for the chosen plugin, Bedrock .mcpack, KaizerCore tooltips.yml, RPG item files and give commands. Needs the app open (it draws the cards).', {
    output_path: { type: 'string', description: 'Full path of the .zip' },
    project_id: PROJECT,
    scope: { type: 'string', enum: ['active', 'all'], description: 'all = every open tab in one pack (default active)' },
    target_plugin: { type: 'string', enum: ['itemsadder', 'craftengine', 'nexo', 'oraxen', 'vanilla'], description: 'Where the Java pack goes (default the choice in the app)' },
    geyser_platform: { type: 'string', enum: ['spigot', 'velocity', 'bungeecord', 'fabric', 'standalone'] },
    overwrite: { type: 'boolean', description: 'Replace an existing file (default false)' },
  }, ['output_path']),
];

export const TT_PICTURES = ['tt_icon', 'tt_background', 'tt_frame'];
const EDIT_TOOLS = { tt_set_style: 'setStyle', tt_set_item: 'setItem', tt_set_rpg: 'setRpg', tt_edit_blocks: 'editBlocks' };
const LIVE_METHODS = { setStyle: 'tt.set_style', setItem: 'tt.set_item', setRpg: 'tt.set_rpg', editBlocks: 'tt.edit_blocks', setPicture: 'tt.set_picture' };
const clone = (v) => JSON.parse(JSON.stringify(v));

/** bridge: { getLiveStatus, callLive, switchTo, markMutated, gateStatus } from index.mjs */
export function createTtTools({ getLiveStatus, callLive, switchTo, markMutated, gateStatus }) {
  const storage = new ProjectStorage(resolveTtProjectsDir());

  function readFile(id) {
    if (!id) throw new Error('project_id is required while Tooltip Studio is not the open workspace (tt_list_projects shows them)');
    const rec = storage.getProject(id);
    const list = Model.readTooltips(rec, rec.name);
    if (list.length !== 1) throw new Error(`${rec.name} holds ${list.length} tooltips. Open it in the app once (tt_open_project): each gets its own tab and project.`);
    return { rec, d: list[0] };
  }
  const writeFile = (rec, d) => { const { mode, ...data } = d; storage.updateProject(rec._id, d.id, { kind: 'kaizer-tooltip', ...clone(data) }); };

  /** True when the edit goes to the open app. A project that is open in another tab is shown first, so its unsaved work is not lost. */
  async function useApp(projectId) {
    const st = await getLiveStatus();
    if (!st.live || st.workspace !== 'tt') return false;
    if (!projectId) return true;
    const now = await callLive('studio.status', {});
    if (now.projectId === projectId) return true;
    const tab = (now.tabs || []).find((t) => t.projectId === projectId);
    if (!tab) return false;
    await callLive('tt.open', { tab: tab.tab });
    return true;
  }

  async function edit(op, projectId, args) {
    if (await useApp(projectId)) {
      const r = await callLive(LIVE_METHODS[op], { args });
      markMutated('tt');
      return { ...r, source: 'live' };
    }
    const { rec, d } = readFile(projectId);
    const { select, ...r } = Ops[op](d, args);
    writeFile(rec, d);
    markMutated('tt');
    const { W, H } = Model.layoutCard(d);
    const live = (await getLiveStatus()).live;
    return {
      ...r, tooltip: d.id, project_id: rec._id, size: { width: W, height: H }, blocks: d.blocks.length, source: 'disk',
      ...(live ? { note: 'Saved to its file. If this tooltip is also open in a tab of the app, open it again there before editing it by hand.' } : {}),
    };
  }

  async function current(projectId) {
    if (await useApp(projectId)) {
      const r = await callLive('tt.get', {});
      return { d: Model.readTooltips(r.data, r.data.id)[0], id: r.projectId, source: 'live' };
    }
    const { rec, d } = readFile(projectId);
    return { d, id: rec._id, source: 'disk' };
  }

  async function handle(name, args) {
    if (EDIT_TOOLS[name]) {
      const { project_id: id, ...rest } = args;
      return edit(EDIT_TOOLS[name], id, rest);
    }
    switch (name) {
      case 'tt_reference':
        return Ops.reference(args);

      case 'tt_list_projects': {
        const out = { projects: storage.listProjects(), projectsDir: storage.dir };
        const st = await getLiveStatus();
        if (st.live && st.workspace === 'tt') out.openTabs = (await callLive('studio.status', {})).tabs;
        return out;
      }

      case 'tt_get_project': {
        const { d, id, source } = await current(args.project_id);
        return { project_id: id, source, ...Ops.describe(d, !!args.include_pictures) };
      }

      case 'tt_create_project': {
        if ([args.template, args.data, args.file_path].filter((x) => x !== undefined).length > 1) throw new Error('Give one of template, data, file_path');
        let list;
        if (args.data || args.file_path) {
          const raw = args.data || JSON.parse(fs.readFileSync(String(args.file_path), 'utf8').replace(/^\uFEFF/, ''));
          list = Model.readTooltips(raw, args.file_path ? path.basename(String(args.file_path)).replace(/\.json$/i, '') : 'imported_tooltip');
          if (list.length !== 1) throw new Error(`This JSON holds ${list.length} tooltips: import it in the app (File > Import .json)`);
        } else {
          const key = args.template || 'blank';
          if (!Model.TEMPLATES.some((t) => t.key === key)) throw new Error(`template: "${key}" is not one of ${Model.TEMPLATES.map((t) => t.key).join(', ')}`);
          list = [Model.makeTemplate(key)];
        }
        const d = list[0];
        if (args.id) d.id = String(args.id).trim().replace(/\s+/g, '_');
        if (args.name) {
          // the title of a card made from a template is the name of its item
          for (const b of d.blocks) if (b.type === 'header' && b.title === d.name) b.title = String(args.name);
          d.name = String(args.name);
          if (!args.id && !args.data && !args.file_path) d.id = d.name.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '') || d.id;
        }
        const st = await getLiveStatus();
        markMutated('tt');
        if (st.live && st.workspace === 'tt') {
          const r = await callLive('tt.new', { data: clone(d), ...(args.save ? { name: d.id } : {}) });
          return { ...r, source: 'live' };
        }
        const { mode, ...data } = d;
        const rec = storage.createProject(d.id, { kind: 'kaizer-tooltip', ...clone(data) });
        const out = { project_id: rec._id, id: d.id, name: d.name, blocks: d.blocks.length, source: 'disk' };
        if (st.live && args.open_live !== false) {
          try {
            await switchTo('tt');
            await callLive('tt.open', { id: rec._id });
            out.openedLive = true;
          } catch (err) { out.note = `Saved, but not opened in the app: ${err.message}`; }
        }
        return out;
      }

      case 'tt_open_project': {
        const st = await getLiveStatus();
        if (!st.live) throw new Error('KaizerHUD Studio must be open to show a tooltip');
        if ((args.project_id === undefined) === (args.tab === undefined)) throw new Error('Give project_id or tab');
        if (args.project_id !== undefined) storage.getProject(args.project_id);   // it must exist
        if (st.workspace !== 'tt') await switchTo('tt');
        return callLive('tt.open', args.tab !== undefined ? { tab: args.tab } : { id: args.project_id });
      }

      case 'tt_delete_project': {
        const name0 = storage.getProject(args.project_id).name;
        storage.deleteProject(args.project_id);
        const st = await getLiveStatus();
        const tabs = st.live && st.workspace === 'tt' ? (await callLive('tt.deleted', { id: args.project_id })).openTabs : 0;
        return { deleted: args.project_id, name: name0, ...(tabs ? { note: 'It is still open in the app, as unsaved work.' } : {}) };
      }

      case 'tt_review': {
        if (await useApp(args.project_id)) return { ...(await callLive('tt.review', {})), source: 'live', previewGate: gateStatus('tt', true) };
        const { rec, d } = readFile(args.project_id);
        return { ...Ops.review(d, storage.listProjects().filter((p) => p._id !== rec._id).map((p) => p.name)), source: 'disk' };
      }

      case 'tt_export': {
        const st = await getLiveStatus();
        if (!st.live) throw new Error('tt_export needs KaizerHUD Studio open: the app draws the cards');
        const out = path.resolve(String(args.output_path || ''));
        if (!args.output_path || !/\.zip$/i.test(out)) throw new Error('output_path must be the full path of a .zip file');
        if (fs.existsSync(out) && !args.overwrite) throw new Error(`${out} already exists: choose another name or pass overwrite: true`);
        if (st.workspace !== 'tt') {
          if (!args.project_id) throw new Error('Tooltip Studio is not the open workspace: pass project_id, or switch with studio_switch_workspace');
          storage.getProject(args.project_id);
          await switchTo('tt');
        }
        if (args.project_id && !(await useApp(args.project_id))) await callLive('tt.open', { id: args.project_id });
        const review = await callLive('tt.review', {});
        const r = await callLive('tt.export', { path: out, scope: args.scope, targetPlugin: args.target_plugin, geyserPlatform: args.geyser_platform }, 60000);
        const problems = review.findings.filter((f) => f.level === 'error').map((f) => f.issue);
        return { ...r, ...(problems.length ? { visibleProblems: problems } : {}) };
      }

      default:
        throw Object.assign(new Error(`Unknown tool: ${name}`), { code: -32601 });
    }
  }

  return {
    dir: storage.dir,
    list: () => storage.listProjects(),
    handle,
    /** target: tt_icon | tt_background | tt_frame; picture: { data, meta?, doc? } */
    async placePicture(target, picture, { project_id: id, block } = {}) {
      const r = await edit('setPicture', id, { target: target.slice(3), ...(block === undefined ? {} : { index: Number(block) }), ...picture });
      return { ...r, attachedTo: r.source === 'live' ? 'tt_live' : 'tt_offline' };
    },
    /** The picture of an icon, a frame or the background: { data, meta, doc, name } */
    async readPicture(from) {
      const target = TT_PICTURES.find((t) => from[t] !== undefined);
      const { d } = await current(from.project_id);
      if (target === 'tt_background') {
        if (!d.box.bgDataUrl) throw new Error('This tooltip has no background picture of its own (it uses a frame style). Start from a blank canvas or a starter.');
        return { data: d.box.bgDataUrl, meta: d.box.bgMeta, doc: d.box.bgPixelDoc, name: `${d.id}_background` };
      }
      const key = target === 'tt_icon' ? 'iconDataUrl' : 'frameDataUrl';
      const at = Number.isInteger(from[target]) ? from[target] : d.blocks.findIndex((b) => b[key]);
      const b = d.blocks[at];
      if (!b || !b[key]) throw new Error(`${target}: ${b ? `block ${at} (${b.type})` : 'no block'} has a picture of its own. Start from a blank canvas or a starter.`);
      return target === 'tt_icon' ? { data: b.iconDataUrl, meta: b.iconMeta, doc: b.iconPixelDoc, name: `${d.id}_icon` } : { data: b.frameDataUrl, meta: b.frameBgMeta, doc: b.framePixelDoc, name: `${d.id}_frame` };
    },
  };
}
