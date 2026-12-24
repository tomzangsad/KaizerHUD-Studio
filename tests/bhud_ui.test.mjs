// The Bedrock HUD menu UI that J2B and KaizerConverter put in their pack must be the files GUI Studio exports.
//   node tests/bhud_ui.test.mjs            compare
//   node tests/bhud_ui.test.mjs --update   write both copies from the exporter
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import { loadStudio } from '../mcp-server/studio_export.mjs';

const root = fileURLToPath(new URL('..', import.meta.url));
const targets = ['src-tauri/res/bhud_ui.json', 'plugins/KaizerConverter/resources/bhud_ui.json'];

const { GS } = loadStudio();
const p = GS.Model.newProject();
p.namespace = 'kz_dialogs';
const m = p.menus[0];
m.javaMode = 'mouse';
m.elements.push(Object.assign(GS.Model.newElement('button', m), { label: 'x' }));

const files = {};
const out = GS.Export.hudUiFiles(p);
for (const f of out) files[f.path] = f.text != null ? { text: f.text } : { base64: f.base64 };

for (const need of ['ui/hud_screen.json', 'ui/kz_bhud.json', 'ui/server_form.json', 'ui/_ui_defs.json', 'textures/kz_bhud/tip_bg.png']) {
    assert.ok(files[need], need);
}
const form = JSON.parse(files['ui/server_form.json'].text);
assert.ok(JSON.stringify(form).includes('kz_bhud.click_screen'), 'click form is wired in');
assert.deepEqual(JSON.parse(files['ui/_ui_defs.json'].text).ui_defs, ['ui/kz_bhud.json']);

const text = JSON.stringify(files, null, 1) + '\n';
for (const t of targets) {
    if (process.argv.includes('--update')) {
        fs.writeFileSync(root + t, text);
        console.log('wrote', t);
    } else {
        assert.equal(fs.readFileSync(root + t, 'utf8').replace(/\r\n/g, '\n'), text, `${t} is out of date: node tests/bhud_ui.test.mjs --update`);
    }
}
console.log('bhud_ui OK', Object.keys(files).length, 'files');
