import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import crypto from 'node:crypto';

const APP_ID = 'xyz.kaizermc.hudmaker';

/**
 * Resolves the GUI Studio projects folder (`gui_projects/`), matching Tauri's `app_data_dir`.
 */
export function resolveProjectsDir() {
  if (process.env.KAIZER_GUI_PROJECTS_DIR) {
    return path.resolve(process.env.KAIZER_GUI_PROJECTS_DIR);
  }
  const home = os.homedir();
  if (process.platform === 'win32') {
    const appData = process.env.APPDATA || path.join(home, 'AppData', 'Roaming');
    return path.join(appData, APP_ID, 'gui_projects');
  }
  if (process.platform === 'darwin') {
    return path.join(home, 'Library', 'Application Support', APP_ID, 'gui_projects');
  }
  const xdg = process.env.XDG_DATA_HOME || path.join(home, '.local', 'share');
  return path.join(xdg, APP_ID, 'gui_projects');
}

export function resolveCustomAssetsDir() {
  if (process.env.KAIZER_CUSTOM_ASSETS_DIR) {
    return path.resolve(process.env.KAIZER_CUSTOM_ASSETS_DIR);
  }
  return path.join(path.dirname(resolveProjectsDir()), 'custom_assets');
}

export function sanitizeName(name) {
  let out = String(name || '').trim().replace(/[<>:"/\\|?*]/g, '_').replace(/\.+$/, '');
  out = out.replace(/\s+/g, ' ').slice(0, 100);
  return out || 'untitled';
}

export function validId(id) {
  return typeof id === 'string' && id.length > 0 && id.length <= 64 && /^[a-zA-Z0-9_-]+$/.test(id);
}

function newId() {
  const ts = Math.floor(Date.now() / 1000) >>> 0;
  return ts.toString(16).padStart(8, '0') + crypto.randomBytes(8).toString('hex');
}

function nowIso() {
  return new Date().toISOString();
}

function fileMtimeIso(filePath) {
  try {
    return fs.statSync(filePath).mtime.toISOString();
  } catch {
    return nowIso();
  }
}

/**
 * Mirrors `normalize_stored_project` in `src-tauri/src/storage.rs`: accepts both wrapped
 * Storage files (`{ _id, name, data: {...} }`) and raw project JSON files dropped directly
 * into `projects/` or `gui_projects/` (e.g. `kaizer_daily.json`).
 */
export function normalizeStoredProject(filePath, stem, v) {
  const isObj = (x) => x !== null && typeof x === 'object' && !Array.isArray(x);
  if (isObj(v) && isObj(v.data)) {
    const obj = { ...v };
    if (typeof obj._id !== 'string' || !obj._id) obj._id = stem;
    if (typeof obj.name !== 'string' || !obj.name) obj.name = stem;
    if (typeof obj.updatedAt !== 'string') obj.updatedAt = fileMtimeIso(filePath);
    return obj;
  }
  const rawName = isObj(v) ? (v.name ?? v.title ?? v.namespace) : null;
  const fallbackName = (typeof rawName === 'string' && rawName.trim()) ? rawName.trim() : stem;
  const ts = fileMtimeIso(filePath);
  return {
    _id: stem,
    name: fallbackName,
    data: v,
    createdAt: ts,
    updatedAt: ts,
  };
}

export class ProjectStorage {
  constructor(dir = resolveProjectsDir()) {
    this.dir = dir;
    fs.mkdirSync(this.dir, { recursive: true });
  }

  filePath(id) {
    if (!validId(id)) throw new Error(`Invalid project id: ${id}`);
    return path.join(this.dir, `${id}.json`);
  }

  readRaw(id) {
    const p = this.filePath(id);
    if (!fs.existsSync(p)) throw new Error(`Project not found: ${id}`);
    const raw = JSON.parse(fs.readFileSync(p, 'utf8'));
    return normalizeStoredProject(p, id, raw);
  }

  writeRaw(id, record) {
    const p = this.filePath(id);
    const tmp = `${p}.${process.pid}.${Date.now()}.${crypto.randomBytes(6).toString('hex')}.tmp`;
    try {
      fs.writeFileSync(tmp, JSON.stringify(record), 'utf8');
      fs.renameSync(tmp, p);
    } catch (err) {
      try { fs.unlinkSync(tmp); } catch { /* ignore cleanup error */ }
      throw err;
    }
  }

  listProjects() {
    fs.mkdirSync(this.dir, { recursive: true });
    const out = [];
    for (const file of fs.readdirSync(this.dir)) {
      if (!file.endsWith('.json')) continue;
      const stem = file.slice(0, -5);
      if (!validId(stem)) continue;
      try {
        const fullPath = path.join(this.dir, file);
        const raw = JSON.parse(fs.readFileSync(fullPath, 'utf8'));
        const v = normalizeStoredProject(fullPath, stem, raw);
        out.push({
          _id: v._id ?? null,
          name: v.name ?? null,
          updatedAt: v.updatedAt ?? null,
          createdAt: v.createdAt ?? null,
        });
      } catch {
        // skip unreadable files
      }
    }
    out.sort((a, b) => String(b.updatedAt || '').localeCompare(String(a.updatedAt || '')));
    return out;
  }

  getProject(id) {
    return this.readRaw(id);
  }

  createProject(name, data) {
    const id = newId();
    const now = nowIso();
    const rec = {
      _id: id,
      name: sanitizeName(name),
      data,
      createdAt: now,
      updatedAt: now,
    };
    this.writeRaw(id, rec);
    return rec;
  }

  updateProject(id, name, data) {
    const rec = this.readRaw(id);
    const nextName = name ? sanitizeName(name) : sanitizeName(rec.name || 'untitled');
    rec.name = nextName;
    rec.data = data;
    rec.updatedAt = nowIso();
    this.writeRaw(id, rec);
    return rec;
  }

  deleteProject(id) {
    const p = this.filePath(id);
    if (!fs.existsSync(p)) throw new Error(`Project not found: ${id}`);
    fs.unlinkSync(p);
    return { deleted: id };
  }
}
