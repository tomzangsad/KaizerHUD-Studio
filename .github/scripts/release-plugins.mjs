#!/usr/bin/env node
// Plugin fixes without a new version of the desktop app (plugins-release.yml).
//   node release-plugins.mjs names      the plugins named in the top section of CHANGELOG.md
//   node release-plugins.mjs publish    puts their jars in the newest release and removes the older ones
// That section starts with a line like: ## KaizerCore 1.1.9 + KaizerConverter 1.0.7 (2026-12-25)
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const HEADING = "## What's Changed\n";

function readSection() {
  const log = fs.readFileSync(path.join(ROOT, 'CHANGELOG.md'), 'utf8').replace(/\r\n/g, '\n');
  const at = /^## (.+)$/m.exec(log);
  const m = at && /^((?:Kaizer(?:Core|Converter|Extension|Proxy) \d+\.\d+\.\d+)(?: \+ Kaizer(?:Core|Converter|Extension|Proxy) \d+\.\d+\.\d+)*) \((\d{4}-\d{2}-\d{2})\)$/.exec(at[1]);
  if (!m) throw new Error(`The top section of CHANGELOG.md is not about plugins: ${at ? at[1] : 'none'}`);
  const rest = log.slice(at.index + at[0].length), end = rest.search(/^## /m);
  return {
    title: at[1],
    date: m[2],
    notes: (end < 0 ? rest : rest.slice(0, end)).trim().replace(/^###/gm, '####'),
    plugins: m[1].split(' + ').map((p) => { const [name, version] = p.split(' '); return { name, version, file: `${name}-${version}.jar` }; }),
  };
}

/** -1, 0 or 1 for two x.y.z versions */
function compare(a, b) {
  const x = a.split('.').map(Number), y = b.split('.').map(Number);
  for (let i = 0; i < 3; i++) if (x[i] !== y[i]) return x[i] < y[i] ? -1 : 1;
  return 0;
}

/** The downloads show the new jars; the notes of the app version below stay as they were written. */
function updateBody(text, section) {
  const body = text.replace(/\r\n/g, '\n');
  const cut = body.indexOf(HEADING);
  let top = cut < 0 ? body : body.slice(0, cut);
  const notes = cut < 0 ? '' : body.slice(cut + HEADING.length);
  for (const { name, file } of section.plugins) {
    top = top.replace(new RegExp(`${name}-\\d+\\.\\d+\\.\\d+\\.jar`, 'g'), file);
    top = top.split('\n').map((line) => (line.startsWith('|') && line.includes(file)
      ? line.replace(/\*\*Updated in v[\d.]+!\*\*/, `**Updated ${section.date}!**`).replace(/\*\*อัปเดตใหม่ใน v[\d.]+!\*\*/, `**อัปเดตใหม่ ${section.date}!**`)
      : line)).join('\n');
  }
  if (notes.includes(`### ${section.title}\n`)) return top + HEADING + notes;
  return `${top}${cut < 0 ? '\n\n' : ''}${HEADING}\n### ${section.title}\n\n${section.notes}\n\n---\n${notes}`;
}

async function api(url, options = {}) {
  const res = await fetch(url, {
    ...options,
    headers: { Accept: 'application/vnd.github+json', Authorization: `Bearer ${process.env.GITHUB_TOKEN}`, 'User-Agent': 'release-plugins', ...options.headers },
  });
  if (!res.ok) throw new Error(`${options.method || 'GET'} ${url}: HTTP ${res.status} ${(await res.text()).slice(0, 300)}`);
  return res.status === 204 ? null : res.json();
}

async function publish() {
  const section = readSection();
  for (const p of section.plugins) {
    p.path = path.join(ROOT, 'plugins', p.name, 'target', p.file);
    if (!fs.existsSync(p.path)) throw new Error(`${p.file} was not built: the versions in CHANGELOG.md and plugins/${p.name}/pom.xml must be the same`);
  }
  const repo = `${process.env.GITHUB_API_URL || 'https://api.github.com'}/repos/${process.env.GITHUB_REPOSITORY}`;
  const release = await api(`${repo}/releases/latest`);
  const old = [];
  for (const p of section.plugins) {
    for (const asset of release.assets) {
      const m = /^(Kaizer[A-Za-z]+)-(\d+\.\d+\.\d+)\.jar$/.exec(asset.name);
      if (!m || m[1] !== p.name) continue;
      if (compare(m[2], p.version) > 0) throw new Error(`${release.tag_name} already has the newer ${asset.name}`);
      if (m[2] === p.version) p.done = asset.state === 'uploaded' && asset.size === fs.statSync(p.path).size;
      if (!p.done || m[2] !== p.version) old.push({ asset, same: m[2] === p.version });
    }
  }
  // a second run after a failed one: its half-finished file is in the way of the new one
  for (const { asset } of old.filter((o) => o.same)) await api(asset.url, { method: 'DELETE' });
  const upload = release.upload_url.replace(/\{.*$/, '');
  for (const p of section.plugins.filter((x) => !x.done)) {
    await api(`${upload}?name=${encodeURIComponent(p.file)}`, { method: 'POST', body: fs.readFileSync(p.path), headers: { 'Content-Type': 'application/java-archive' } });
    console.log(`Added ${p.file} to ${release.tag_name}`);
  }
  await api(`${repo}/releases/${release.id}`, { method: 'PATCH', body: JSON.stringify({ body: updateBody(release.body || '', section) }), headers: { 'Content-Type': 'application/json' } });
  // the older jars go last: there is always one to download
  for (const { asset } of old.filter((o) => !o.same)) {
    await api(asset.url, { method: 'DELETE' });
    console.log(`Removed ${asset.name}`);
  }
}

if (process.argv[2] === 'names') console.log(readSection().plugins.map((p) => p.name).join(' '));
else if (process.argv[2] === 'publish') await publish();
else throw new Error('usage: release-plugins.mjs names|publish');
