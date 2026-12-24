//! Picture dialogs (Minecraft 1.21.6+ `minecraft:dialog` screens drawn with bitmap fonts).
//!
//! Two jobs:
//! - [`add_to_pack`]: the pictures of every font dialogs use, plus `kaizer_dialogs.json`, so KaizerCore can draw the
//!   dialogs other plugins and data packs send to Bedrock players. Twin: `DialogFontConverter.java`.
//! - [`import_pages`]: the dialogs of a data pack as GUI Studio menu pages.

use crate::j2b::atlas::encode_rgba_png;
use crate::j2b::fontset::{layout_centered, norm_font_id, pack_font_ids, Cell, Font, FontSet};
use crate::j2b::vfs::PackVfs;
use base64::Engine;
use image::{imageops, RgbaImage};
use indexmap::IndexMap;
use serde_json::{json, Map, Value};
use std::collections::{BTreeMap, BTreeSet, HashMap};
use std::rc::Rc;

pub const MANIFEST_PATH: &str = "kaizer_dialogs.json";
pub const LANG_DIR: &str = "kaizer_lang/";
const LINE: i32 = 9;
/// Pictures taller than this (GUI px) are cut into strips of this height
pub const STRIP: i32 = 36;

/* ───────────────────────── Bedrock pictures + manifest ───────────────────────── */

/// Fonts dialogs draw with: every pack font a data pack names, plus the ones named like dialog fonts.
pub fn dialog_fonts(vfs: &PackVfs, named: &BTreeSet<String>) -> Vec<String> {
    let own = |id: &str| matches!(id, "minecraft:default" | "minecraft:uniform" | "minecraft:alt" | "minecraft:illageralt");
    pack_font_ids(vfs)
        .into_iter()
        .filter(|id| {
            let stem = id.rsplit([':', '/']).next().unwrap_or("");
            !own(id) && (named.contains(id) || stem.starts_with("dialog_") || stem.starts_with("state_"))
        })
        .collect()
}

/// Dialog fonts no item uses: their glyphs are drawn as pictures, so they are no emojis or Chest GUIs.
pub fn dialog_only_fonts(vfs: &PackVfs) -> BTreeSet<String> {
    let items = crate::j2b::datapack::item_ids(vfs);
    dialog_fonts(vfs, &crate::j2b::datapack::named_ids(vfs)).into_iter().filter(|id| !items.contains(id)).collect()
}

/// Writes the glyph pictures and the manifest. Returns the number of pictures.
pub fn add_to_pack(vfs: &PackVfs, named: &BTreeSet<String>, rp: &mut IndexMap<String, Vec<u8>>) -> usize {
    let ids = dialog_fonts(vfs, named);
    let mut set = FontSet::new(vfs);
    let mut names: HashMap<(u32, u32, Vec<u8>), String> = HashMap::new();
    let mut fonts = Map::new();
    for id in &ids {
        let f = set.font(id);
        let mut m = Map::new();
        for (cp, g) in f.iter() {
            let v = match &g.pic {
                Some(p) => {
                    let mut v = vec![num(g.advance), Value::Null, num(p.w), json!(p.h), json!(p.ascent)];
                    let mut parts = Vec::new();
                    for (y, h) in strips(p.h, p.cell.height()) {
                        let cell = imageops::crop_imm(&*p.cell, 0, y, p.cell.width(), h).to_image();
                        // an empty strip has nothing to draw
                        if cell.pixels().all(|q| q[3] == 0) {
                            parts.push(json!(""));
                            continue;
                        }
                        let key = (cell.width(), cell.height(), cell.as_raw().clone());
                        let n = names.len();
                        let name = match names.get(&key) {
                            Some(n) => n.clone(),
                            None => {
                                let Some(png) = encode_rgba_png(&cell) else { continue };
                                let name = format!("d{}", n);
                                rp.insert(format!("textures/kz_dlg/{}.png", name), png);
                                names.insert(key, name.clone());
                                name
                            }
                        };
                        parts.push(json!(name));
                    }
                    if parts.len() > 1 {
                        // strips reach this far into the next one, so no seam shows between them
                        v.push(num(strip_overlap(p.h, p.cell.height())));
                    }
                    v[1] = if parts.len() == 1 { parts.remove(0) } else { Value::Array(parts) };
                    Value::Array(v)
                }
                None if g.text => json!([num(g.advance), "", 0, g.h, g.ascent]),
                None => json!([num(g.advance)]),
            };
            m.insert(cp.to_string(), v);
        }
        if !m.is_empty() {
            fonts.insert(id.clone(), Value::Object(m));
        }
    }
    if names.is_empty() {
        return 0;
    }
    let doc = json!({ "version": 1, "fonts": Value::Object(fonts) });
    rp.insert(MANIFEST_PATH.into(), serde_json::to_vec(&doc).unwrap_or_default());
    names.len()
}

/// `(top, height)` in picture px of the strips of a picture drawn `gui_h` GUI px high. Whole when it is short, or
/// when its px do not divide evenly into strips. Every strip but the last also holds the first rows of the next one
/// (at least one GUI px, see [`strip_overlap`]): drawn edge to edge at a scale, strips leave a seam.
fn strips(gui_h: i32, px_h: u32) -> Vec<(u32, u32)> {
    let per = px_h as i64 * STRIP as i64;
    if gui_h <= STRIP || per % gui_h as i64 != 0 {
        return vec![(0, px_h)];
    }
    let step = ((per / gui_h as i64) as u32).max(1);
    let bleed = bleed_px(step);
    (0..px_h)
        .step_by(step as usize)
        .map(|y| (y, if y + step < px_h { (step + bleed).min(px_h - y) } else { px_h - y }))
        .collect()
}

/// Picture rows a strip of `step` rows reaches into the next one: one GUI px, rounded up to whole rows.
fn bleed_px(step: u32) -> u32 {
    step.div_ceil(STRIP as u32)
}

/// GUI px a strip reaches into the next one (KaizerCore draws every strip but the last this much taller).
fn strip_overlap(gui_h: i32, px_h: u32) -> f64 {
    let step = ((px_h as i64 * STRIP as i64 / gui_h.max(1) as i64) as u32).max(1);
    bleed_px(step) as f64 * gui_h as f64 / px_h.max(1) as f64
}

/// Custom translations for KaizerCore (dialogs, window titles): the server itself does not know them.
pub fn add_lang_to_pack(lang: &BTreeMap<String, Value>, rp: &mut IndexMap<String, Vec<u8>>) {
    for (code, v) in lang {
        if v.as_object().map(|o| !o.is_empty()).unwrap_or(false) {
            rp.insert(format!("{}{}.json", LANG_DIR, code), serde_json::to_vec(v).unwrap_or_default());
        }
    }
}

/// The HUD menu UI (`ui/kz_bhud.json`, click form, textures) KaizerCore draws dialogs with: the files GUI Studio
/// exports for a Real mouse page. Generated by `tests/bhud_ui.test.mjs --update`.
pub fn add_hud_ui(rp: &mut IndexMap<String, Vec<u8>>) {
    let doc: Value = serde_json::from_str(include_str!("../../res/bhud_ui.json")).unwrap_or(Value::Null);
    for (path, v) in doc.as_object().into_iter().flatten() {
        let bytes = match (v.get("text").and_then(|t| t.as_str()), v.get("base64").and_then(|t| t.as_str())) {
            (Some(t), _) => t.as_bytes().to_vec(),
            (_, Some(b)) => base64::engine::general_purpose::STANDARD.decode(b).unwrap_or_default(),
            _ => continue,
        };
        rp.entry(path.clone()).or_insert(bytes);
    }
}

/// `8` instead of `8.0`, at most two decimals
fn num(v: f64) -> Value {
    let r = (v * 100.0).round() / 100.0;
    if r.fract() == 0.0 { json!(r as i64) } else { json!(r) }
}

/* ───────────────────────── text components ───────────────────────── */

#[derive(Debug, Clone, Default)]
struct Style {
    font: String,
    color: Option<String>,
    click: Option<Value>,
    hover: Option<Value>,
    shadow: bool,
}

#[derive(Debug, Clone)]
struct Run {
    text: String,
    style: Style,
}

fn key_any<'v>(o: &'v Map<String, Value>, keys: &[&str]) -> Option<&'v Value> {
    keys.iter().find_map(|k| o.get(*k))
}

fn flatten(v: &Value, base: &Style, lang: &HashMap<String, String>, out: &mut Vec<Run>, depth: u8) {
    if depth > 24 {
        return;
    }
    match v {
        Value::String(s) => out.push(Run { text: s.clone(), style: base.clone() }),
        Value::Number(n) => out.push(Run { text: n.to_string(), style: base.clone() }),
        Value::Array(a) => {
            // the first one is the parent of the others
            let Some(first) = a.first() else { return };
            let st = first.as_object().map(|o| style_of(o, base)).unwrap_or_else(|| base.clone());
            flatten(first, base, lang, out, depth + 1);
            for x in &a[1..] {
                flatten(x, &st, lang, out, depth + 1);
            }
        }
        Value::Object(o) => {
            let st = style_of(o, base);
            if let Some(t) = o.get("text") {
                flatten(t, &st, lang, out, depth + 1);
            } else if let Some(k) = o.get("translate").and_then(|t| t.as_str()) {
                let fmt = lang
                    .get(k)
                    .cloned()
                    .or_else(|| o.get("fallback").and_then(|f| f.as_str()).map(String::from))
                    .unwrap_or_else(|| k.to_string());
                let empty = Vec::new();
                let with = o.get("with").and_then(|w| w.as_array()).unwrap_or(&empty);
                for part in split_format(&fmt) {
                    match part {
                        Part::Text(t) => out.push(Run { text: t, style: st.clone() }),
                        Part::Arg(i) => {
                            if let Some(a) = with.get(i) {
                                flatten(a, &st, lang, out, depth + 1);
                            }
                        }
                    }
                }
            }
            for x in o.get("extra").and_then(|e| e.as_array()).into_iter().flatten() {
                flatten(x, &st, lang, out, depth + 1);
            }
        }
        _ => {}
    }
}

fn style_of(o: &Map<String, Value>, base: &Style) -> Style {
    let mut s = base.clone();
    if let Some(f) = o.get("font").and_then(|f| f.as_str()) {
        s.font = norm_font_id(f);
    }
    if let Some(c) = o.get("color").and_then(|c| c.as_str()) {
        s.color = Some(c.to_string());
    }
    if let Some(c) = key_any(o, &["click_event", "clickEvent"]) {
        s.click = Some(c.clone());
    }
    if let Some(h) = key_any(o, &["hover_event", "hoverEvent"]) {
        s.hover = Some(h.clone());
    }
    if let Some(c) = o.get("shadow_color") {
        s.shadow = !matches!(c, Value::Number(n) if n.as_f64() == Some(0.0));
    }
    s
}

enum Part {
    Text(String),
    Arg(usize),
}

/// `%s`, `%2$s` and `%%` of a translation
fn split_format(fmt: &str) -> Vec<Part> {
    let ch: Vec<char> = fmt.chars().collect();
    let (mut out, mut buf, mut next, mut i) = (Vec::new(), String::new(), 0usize, 0usize);
    while i < ch.len() {
        if ch[i] == '%' && i + 1 < ch.len() {
            if ch[i + 1] == '%' {
                buf.push('%');
                i += 2;
                continue;
            }
            let mut j = i + 1;
            while j < ch.len() && ch[j].is_ascii_digit() {
                j += 1;
            }
            let explicit = j > i + 1 && j + 1 < ch.len() && ch[j] == '$' && ch[j + 1] == 's';
            if explicit || ch[i + 1] == 's' {
                if !buf.is_empty() {
                    out.push(Part::Text(std::mem::take(&mut buf)));
                }
                if explicit {
                    let n: usize = ch[i + 1..j].iter().collect::<String>().parse().unwrap_or(1);
                    out.push(Part::Arg(n.saturating_sub(1)));
                    i = j + 2;
                } else {
                    out.push(Part::Arg(next));
                    next += 1;
                    i += 2;
                }
                continue;
            }
        }
        buf.push(ch[i]);
        i += 1;
    }
    if !buf.is_empty() {
        out.push(Part::Text(buf));
    }
    out
}

const NAMED: [(&str, char); 16] = [
    ("black", '0'), ("dark_blue", '1'), ("dark_green", '2'), ("dark_aqua", '3'), ("dark_red", '4'), ("dark_purple", '5'),
    ("gold", '6'), ("gray", '7'), ("dark_gray", '8'), ("blue", '9'), ("green", 'a'), ("aqua", 'b'), ("red", 'c'),
    ("light_purple", 'd'), ("yellow", 'e'), ("white", 'f'),
];
const NAMED_HEX: [&str; 16] = [
    "#000000", "#0000aa", "#00aa00", "#00aaaa", "#aa0000", "#aa00aa", "#ffaa00", "#aaaaaa", "#555555", "#5555ff", "#55ff55",
    "#55ffff", "#ff5555", "#ff55ff", "#ffff55", "#ffffff",
];

fn color_hex(c: Option<&str>) -> String {
    match c {
        Some(s) if s.starts_with('#') && s.len() == 7 => s.to_ascii_lowercase(),
        Some(s) => NAMED.iter().position(|(n, _)| *n == s).map(|i| NAMED_HEX[i].to_string()).unwrap_or_else(|| "#ffffff".into()),
        None => "#ffffff".into(),
    }
}

/// `&#ffd56aTitle\n&7line` for a hover text (GUI Studio tooltip)
fn legacy_text(v: &Value, lang: &HashMap<String, String>) -> String {
    let mut runs = Vec::new();
    flatten(v, &Style::default(), lang, &mut runs, 0);
    let mut out = String::new();
    let mut last = String::new();
    for r in runs.iter().filter(|r| !r.text.is_empty()) {
        let code = match r.style.color.as_deref() {
            Some(c) if c.starts_with('#') => format!("&{}", c.to_ascii_lowercase()),
            Some(c) => NAMED.iter().find(|(n, _)| *n == c).map(|(_, k)| format!("&{}", k)).unwrap_or_default(),
            None => String::new(),
        };
        for c in r.text.chars().filter(|c| !('\u{e000}'..='\u{f8ff}').contains(c)) {
            if c != '\n' && code != last && !code.is_empty() {
                out.push_str(&code);
                last = code.clone();
            }
            out.push(c);
        }
    }
    // a colour does not carry over a line break in the Studio's tooltip text
    let mut fixed = String::new();
    let mut cur = String::new();
    for (i, line) in out.split('\n').enumerate() {
        if i > 0 {
            fixed.push('\n');
            if !line.starts_with('&') && !line.is_empty() {
                fixed.push_str(&cur);
            }
        }
        fixed.push_str(line);
        if let Some(p) = line.rfind('&') {
            let len = if line[p..].starts_with("&#") { 8 } else { 2 };
            cur = line[p..].chars().take(len).collect();
        }
    }
    fixed.trim_matches('\n').to_string()
}

/* ───────────────────────── import: dialog JSON -> GUI Studio pages ───────────────────────── */

/// `{name?value:text|value:text}`: one text per value of a saved setting
fn parse_state(text: &str) -> Option<(String, Vec<(String, String)>)> {
    let inner = text.strip_prefix('{')?.strip_suffix('}')?;
    let (name, opts) = inner.split_once('?')?;
    if name.is_empty() || !name.bytes().all(|b| b.is_ascii_alphanumeric() || matches!(b, b'_' | b'.' | b'-')) {
        return None;
    }
    let list: Vec<(String, String)> =
        opts.split('|').filter_map(|o| o.split_once(':').map(|(k, v)| (k.to_string(), v.to_string()))).collect();
    if list.is_empty() { None } else { Some((name.to_string(), list)) }
}

/// Values in the order a player steps through them: the cycle the click goes through, numbers by size, or as written.
fn order_values(opts: &[(String, String)]) -> Vec<String> {
    let vals: Vec<String> = opts.iter().map(|o| o.0.clone()).collect();
    if vals.iter().all(|v| v.parse::<f64>().is_ok()) {
        let mut s = vals;
        s.sort_by(|a, b| a.parse::<f64>().unwrap_or(0.0).partial_cmp(&b.parse::<f64>().unwrap_or(0.0)).unwrap_or(std::cmp::Ordering::Equal));
        return s;
    }
    vals
}

#[derive(Debug, Clone, PartialEq)]
struct Rect {
    x0: f64,
    y0: f64,
    x1: f64,
    y1: f64,
}

impl Rect {
    fn join(&mut self, o: &Rect) {
        self.x0 = self.x0.min(o.x0);
        self.y0 = self.y0.min(o.y0);
        self.x1 = self.x1.max(o.x1);
        self.y1 = self.y1.max(o.y1);
    }
    fn ints(&self) -> (i32, i32, i32, i32) {
        let (x, y) = (self.x0.floor() as i32, self.y0.floor() as i32);
        (x, y, (self.x1.ceil() as i32 - x).max(1), (self.y1.ceil() as i32 - y).max(1))
    }
}

struct Zone {
    rect: Rect,
    click: Option<Value>,
    hover: Option<Value>,
}

/// Areas with the same action and tooltip become one: side by side on a line, then line under line.
fn merge_zones(mut v: Vec<Zone>) -> Vec<Zone> {
    let mut out: Vec<Zone> = Vec::new();
    for z in v.drain(..) {
        if let Some(l) = out.last_mut() {
            if l.click == z.click && l.hover == z.hover && l.rect.y0 == z.rect.y0 && (l.rect.x1 - z.rect.x0).abs() < 1.5 {
                l.rect.join(&z.rect);
                continue;
            }
        }
        out.push(z);
    }
    let mut merged: Vec<Zone> = Vec::new();
    for z in out {
        let hit = merged.iter_mut().find(|m| {
            m.click == z.click
                && m.hover == z.hover
                && (m.rect.y1 - z.rect.y0).abs() < 0.5
                && (m.rect.x0 - z.rect.x0).abs() <= 5.0
                && (m.rect.x1 - z.rect.x1).abs() <= 5.0
        });
        match hit {
            Some(m) => m.rect.join(&z.rect),
            None => merged.push(z),
        }
    }
    merged
}

fn data_url(img: &RgbaImage) -> String {
    let png = encode_rgba_png(img).unwrap_or_default();
    format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(png))
}

/// Draws a glyph picture at GUI px onto a canvas that has `scale` px per GUI px.
fn blit(canvas: &mut RgbaImage, cell: &RgbaImage, x: f64, y: f64, w: f64, h: f64, scale: u32) {
    let (dw, dh) = ((w * scale as f64).round().max(1.0) as u32, (h * scale as f64).round().max(1.0) as u32);
    let (dx, dy) = ((x * scale as f64).round() as i64, (y * scale as f64).round() as i64);
    if (dw, dh) == cell.dimensions() {
        imageops::overlay(canvas, cell, dx, dy);
    } else {
        let im = imageops::resize(cell, dw, dh, imageops::FilterType::Nearest);
        imageops::overlay(canvas, &im, dx, dy);
    }
}

fn slug(id: &str) -> String {
    let p = id.split_once(':').map(|x| x.1).unwrap_or(id).to_ascii_lowercase();
    let s: String = p.chars().map(|c| if c.is_ascii_alphanumeric() { c } else { '_' }).collect();
    let t = s.trim_matches('_').to_string();
    if t.is_empty() { "page".into() } else { t }
}

struct Dialog<'a> {
    id: String,
    json: &'a Value,
}

/// A dialog object of the game, so a stray JSON file outside a data pack is not taken for one.
fn is_dialog(v: &Value) -> bool {
    matches!(
        v.get("type").and_then(|t| t.as_str()).map(|t| t.trim_start_matches("minecraft:")),
        Some("notice" | "confirmation" | "multi_action" | "server_links" | "dialog_list")
    )
}

/// Every dialog by id, plus the other names page links use for some of them (`alias -> id`):
/// data packs, content packs of dialog plugins (`.../<ns>/dialogs/<name>.json`) and drawn dialogs
/// (`.../<ns>/<name>/dialogs.json`, a list of `{id, json}`). Pages of the last two are linked as `studio:<name>`.
/// A data pack wins over the others when both hold the same id.
fn dialogs(vfs: &PackVfs) -> (Vec<(String, Value)>, Vec<(String, String)>) {
    let mut out: BTreeMap<String, Value> = BTreeMap::new();
    let mut other: Vec<(String, String, Value)> = Vec::new(); // id, alias, dialog
    for (path, bytes) in vfs.iter() {
        let low = path.to_ascii_lowercase();
        if !low.ends_with(".json") {
            continue;
        }
        let start = if low.starts_with("data/") { 0 } else { low.find("/data/").map(|i| i + 1).unwrap_or(usize::MAX) };
        if start != usize::MAX {
            let mut it = low[start + 5..].splitn(3, '/');
            if let (Some(ns), Some("dialog"), Some(rest)) = (it.next(), it.next(), it.next()) {
                if let Ok(v) = serde_json::from_slice::<Value>(bytes) {
                    out.entry(format!("{}:{}", ns, rest.trim_end_matches(".json"))).or_insert(v);
                }
            }
            continue;
        }
        if low.contains("assets/") {
            continue;
        }
        let parts: Vec<&str> = low.split('/').collect();
        let n = parts.len();
        let name = parts[n - 1].trim_end_matches(".json");
        if name == "dialogs" {
            let Ok(Value::Array(list)) = serde_json::from_slice::<Value>(bytes) else { continue };
            let ns = if n >= 3 { parts[n - 3] } else { "studio" };
            for e in list {
                let (Some(id), Some(v)) = (e.get("id").and_then(|i| i.as_str()), e.get("json")) else { continue };
                if is_dialog(v) {
                    let id = id.to_ascii_lowercase();
                    other.push((format!("studio:{}", id), format!("{}:{}", ns, id), v.clone()));
                }
            }
        } else if n >= 2 && parts[..n - 1].contains(&"dialogs") {
            let at = parts.iter().rposition(|p| *p == "dialogs").unwrap_or(0);
            let ns = if at >= 1 { parts[at - 1] } else { "studio" };
            let Ok(v) = serde_json::from_slice::<Value>(bytes) else { continue };
            if is_dialog(&v) {
                let rest = parts[at + 1..].join("/");
                let rest = rest.trim_end_matches(".json");
                other.push((format!("studio:{}", rest), format!("{}:{}", ns, rest), v));
            }
        }
    }
    let mut aliases = Vec::new();
    for (id, alias, v) in other {
        aliases.push((alias, id.clone()));
        out.entry(id).or_insert(v);
    }
    (out.into_iter().collect(), aliases)
}

/// `rp click <key>` runs a console command the dialog plugin keeps in its `dialogs/*.yml`.
fn console_commands(vfs: &PackVfs) -> HashMap<String, String> {
    let mut out = HashMap::new();
    for (path, bytes) in vfs.iter() {
        let low = path.to_ascii_lowercase();
        if !(low.ends_with(".yml") || low.ends_with(".yaml")) || !format!("/{}", low).contains("/dialogs/") {
            continue;
        }
        let Ok(serde_yaml::Value::Mapping(doc)) = serde_yaml::from_slice::<serde_yaml::Value>(bytes) else { continue };
        for (_, d) in &doc {
            let Some(cmds) = d.get("console-commands").and_then(|c| c.as_mapping()) else { continue };
            for (k, v) in cmds {
                if let (Some(k), Some(v)) = (k.as_str(), v.as_str()) {
                    out.insert(k.to_string(), v.trim().trim_start_matches('/').to_string());
                }
            }
        }
    }
    out
}

/// The built-in `{names}` of dialog plugins that PlaceholderAPI also knows.
const LIVE: &[(&str, &str)] = &[
    ("{player}", "%player_name%"),
    ("{player_display}", "%player_displayname%"),
    ("{player_uuid}", "%player_uuid%"),
    ("{player_world}", "%player_world%"),
    ("{player_level}", "%player_level%"),
    ("{player_health}", "%player_health_rounded%"),
    ("{player_gamemode}", "%player_gamemode%"),
    ("{player_x}", "%player_x%"),
    ("{player_y}", "%player_y%"),
    ("{player_z}", "%player_z%"),
    ("{online}", "%server_online%"),
    ("{max_players}", "%server_max_players%"),
];

/// Swaps the built-ins for placeholders in every string of a page; other `{names}` are collected.
fn live_values(v: &mut Value, unknown: &mut BTreeSet<String>) {
    match v {
        Value::String(s) if !s.starts_with("data:") && s.contains('{') => {
            for (from, to) in LIVE {
                if s.contains(from) {
                    *s = s.replace(from, to);
                }
            }
            for part in s.split('{').skip(1) {
                if let Some((name, _)) = part.split_once('}') {
                    if !name.is_empty() && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
                        unknown.insert(format!("{{{}}}", name));
                    }
                }
            }
        }
        Value::Array(a) => a.iter_mut().for_each(|x| live_values(x, unknown)),
        Value::Object(o) => o.values_mut().for_each(|x| live_values(x, unknown)),
        _ => {}
    }
}

/// Marks a dialog editor leaves on pieces that only a plugin can draw or hide.
fn plugin_marks(v: &Value, out: &mut BTreeSet<&'static str>) {
    match v {
        Value::Object(o) => {
            if let Some(m) = o.get("insertion").and_then(|i| i.as_str()) {
                if m.starts_with("rp:head:") {
                    out.insert("Live player heads are drawn by the plugin's shader and are not imported: add a head element where the grey box is.");
                } else if m.starts_with("rp:row:") {
                    out.insert("Pieces the plugin shows only on a condition are imported as always shown.");
                }
            }
            o.values().for_each(|x| plugin_marks(x, out));
        }
        Value::Array(a) => a.iter().for_each(|x| plugin_marks(x, out)),
        _ => {}
    }
}

/// Smallest `(x, y)` in GUI px that a picture really paints (transparent padding does not count).
fn painted_from(cell: &RgbaImage, x: f64, y: f64, w: f64, h: f64) -> Option<(f64, f64)> {
    let (mut left, mut top) = (u32::MAX, u32::MAX);
    for (px, py, p) in cell.enumerate_pixels() {
        if p[3] > 0 {
            left = left.min(px);
            top = top.min(py);
        }
    }
    (top != u32::MAX).then(|| (x + left as f64 * w / cell.width() as f64, y + top as f64 * h / cell.height() as f64))
}

pub fn english(vfs: &PackVfs) -> HashMap<String, String> {
    let mut lang = HashMap::new();
    for (p, b) in vfs.iter() {
        let low = p.to_ascii_lowercase();
        if low.ends_with("/lang/en_us.json") && low.contains("assets/") {
            if let Ok(Value::Object(o)) = serde_json::from_slice::<Value>(b) {
                for (k, v) in o {
                    if let Value::String(s) = v {
                        lang.entry(k).or_insert(s);
                    }
                }
            }
        }
    }
    for (k, v) in [
        ("gui.yes", "Yes"), ("gui.no", "No"), ("gui.back", "Back"), ("gui.done", "Done"), ("gui.ok", "OK"),
        ("gui.cancel", "Cancel"), ("gui.close", "Close"), ("gui.continue", "Continue"), ("gui.proceed", "Proceed"),
    ] {
        lang.entry(k.to_string()).or_insert_with(|| v.to_string());
    }
    lang
}

/// What GUI Studio imports: `{ pages: [...], skipped: n, warnings: [...] }`.
pub fn import_pages(vfs: &PackVfs) -> Value {
    let lang = english(vfs);
    let (mut all, aliases) = dialogs(vfs);
    let mut set = FontSet::new(vfs);
    let mut warnings: BTreeSet<String> = BTreeSet::new();
    // exports leave the pictures of dropdown list pages out: such a page would open as empty boxes
    let found = all.len();
    all.retain(|(id, v)| {
        let broken = id.contains(".main-") && lacks_pictures(v, &lang, &mut set);
        if broken {
            warnings.insert(format!("{}: its pictures are not in the resource pack, so the page was left out and its button cycles the value instead.", id));
        }
        !broken
    });
    let mut ids: BTreeMap<String, String> = all.iter().map(|(id, _)| (id.clone(), slug(id))).collect();
    for (alias, id) in aliases {
        if let Some(s) = ids.get(&id).cloned() {
            ids.entry(alias).or_insert(s);
        }
    }
    let links = Links { pages: ids, console: console_commands(vfs), all: &all };
    let mut pages = Vec::new();
    let mut unknown: BTreeSet<String> = BTreeSet::new();
    let mut marks: BTreeSet<&'static str> = BTreeSet::new();
    for (id, v) in &all {
        plugin_marks(v, &mut marks);
        let mut page = import_one(&Dialog { id: id.clone(), json: v }, &links, &lang, &mut set, &mut warnings);
        live_values(&mut page, &mut unknown);
        pages.push(page);
    }
    warnings.extend(marks.into_iter().map(String::from));
    if !unknown.is_empty() {
        let names: Vec<String> = unknown.into_iter().collect();
        warnings.insert(format!("Live values {} come from the source plugin: set them with placeholders.", names.join(", ")));
    }
    if found == 0 {
        warnings.insert("No dialogs found: pick a data pack, or the export of a dialog plugin, together with its resource pack.".into());
    }
    let live = vfs
        .iter()
        .filter(|(p, _)| p.to_ascii_lowercase().ends_with(".mcfunction"))
        .filter(|(_, b)| std::str::from_utf8(b).map(|s| s.lines().any(|l| l.trim_start().starts_with('$') && l.contains("dialog show"))).unwrap_or(false))
        .count();
    if live > 0 {
        warnings.insert(format!("{} dialog(s) are built in game by functions and cannot be imported; KaizerCore shows them on Bedrock as they are sent.", live));
    }
    json!({ "pages": pages, "live": live, "warnings": warnings.into_iter().collect::<Vec<_>>() })
}

/// GUI Studio: pick the data pack and resource pack (zips, or one folder) and read their dialogs.
/// `None` when the user cancelled.
#[tauri::command]
pub async fn gui_import_dialogs(app: tauri::AppHandle, folder: bool) -> Result<Option<Value>, String> {
    use tauri_plugin_dialog::DialogExt;
    let d = app.dialog().file().set_title("Import dialogs: data pack + resource pack");
    let picked = if folder {
        d.blocking_pick_folder().map(|f| vec![f])
    } else {
        d.add_filter("Data pack / resource pack", &["zip"]).blocking_pick_files()
    };
    let Some(picked) = picked.filter(|p| !p.is_empty()) else { return Ok(None) };
    let mut paths = Vec::new();
    for p in picked {
        paths.push(p.into_path().map_err(|e| e.to_string())?.to_string_lossy().into_owned());
    }
    tauri::async_runtime::spawn_blocking(move || PackVfs::load_paths(&paths).map(|vfs| import_pages(&vfs)))
        .await
        .map_err(|e| e.to_string())?
        .map(Some)
}

/// The bodies of a dialog, whether it lists one or several.
fn bodies_of(dialog: &Value) -> Vec<&Value> {
    match dialog.get("body") {
        Some(Value::Array(a)) => a.iter().collect(),
        Some(o @ Value::Object(_)) => vec![o],
        _ => vec![],
    }
}

/// The font a run draws with. A dropdown's list page names one of its own for the dialog behind it,
/// which exports leave out: the dialog's font holds those glyphs.
fn run_font(set: &mut FontSet<'_>, id: &str) -> Rc<Font> {
    let f = set.font(id);
    match id.split_once(".main-") {
        Some((dialog, _)) if f.is_empty() => set.font(dialog),
        _ => f,
    }
}

/// True when some picture of the dialog is in no font of the files (a value run is checked by its own control).
fn lacks_pictures(dialog: &Value, lang: &HashMap<String, String>, set: &mut FontSet<'_>) -> bool {
    for b in bodies_of(dialog) {
        let Some(contents) = b.get("contents") else { continue };
        let mut runs = Vec::new();
        flatten(contents, &Style { font: "minecraft:default".into(), shadow: true, ..Default::default() }, lang, &mut runs, 0);
        for r in runs {
            if matches!(r.style.font.as_str(), "minecraft:default" | "minecraft:uniform") || parse_state(&r.text).is_some() {
                continue;
            }
            let font = run_font(set, &r.style.font);
            // private-use characters are pictures: one the font does not have shows as a box
            if r.text.chars().any(|c| ('\u{e000}'..='\u{f8ff}').contains(&c) && !font.contains_key(&(c as u32))) {
                return true;
            }
        }
    }
    false
}

/// The click opens the list page of a value (`rp page <dialog>.main-<name>`) that is not imported.
fn opens_missing_list(click: &Value, name: &str, links: &Links<'_>) -> bool {
    let Some(cmd) = click.get("command").or_else(|| click.get("value")).and_then(|v| v.as_str()) else { return false };
    let Some(page) = cmd.trim().trim_start_matches('/').strip_prefix("rp page ") else { return false };
    page.trim().ends_with(&format!(".main-{}", name)) && !links.pages.contains_key(page.trim())
}

/// What a click can point at: pages by every name they have, the plugin's stored commands, and every dialog.
struct Links<'a> {
    pages: BTreeMap<String, String>,
    console: HashMap<String, String>,
    all: &'a [(String, Value)],
}

/// Menu actions of a click; `None` when it only sets a value a control on the page has (`rp var name value`).
fn actions_of(click: &Value, links: &Links<'_>, warnings: &mut BTreeSet<String>) -> Vec<String> {
    let ids = &links.pages;
    let get = |k: &str| click.get(k).and_then(|v| v.as_str()).map(String::from);
    let action = get("action").or_else(|| get("type")).unwrap_or_default();
    match action.trim_start_matches("minecraft:") {
        "run_command" => {
            let cmd = get("command").or_else(|| get("value")).unwrap_or_default();
            let cmd = cmd.trim().trim_start_matches('/').to_string();
            let w: Vec<&str> = cmd.split_whitespace().collect();
            let open = |p: &str| ids.get(p).map(|s| format!("open:{}", s));
            match w.as_slice() {
                ["rp", "page", "close"] => vec!["close".into()],
                ["rp", "page", p] => match open(p) {
                    Some(a) => vec![a],
                    None => {
                        warnings.insert(format!("Page {} is not in the data pack: its button does nothing.", p));
                        vec![]
                    }
                },
                ["rp", "var", name, val, page] if !val.contains('{') => {
                    let mut a = vec![format!("set:{}={}", name, val)];
                    a.extend(open(page));
                    a
                }
                ["rp", "var", name, val] if !val.contains('{') => vec![format!("set:{}={}", name, val)],
                ["rp", "click", key] if links.console.contains_key(*key) => vec![format!("console:{}", links.console[*key])],
                ["rp", "click" | "run", ..] => {
                    warnings.insert("Some buttons run a command the dialog plugin keeps (rp click / rp run): they need that plugin, or add the command yourself.".into());
                    vec![format!("player:{}", cmd)]
                }
                _ if cmd.is_empty() => vec![],
                _ => vec![format!("player:{}", cmd)],
            }
        }
        "open_url" => get("url").or_else(|| get("value")).map(|u| vec![format!("message:&b{}", u)]).unwrap_or_default(),
        "show_dialog" => get("dialog").and_then(|d| ids.get(&norm_font_id(&d)).map(|s| vec![format!("open:{}", s)])).unwrap_or_default(),
        "suggest_command" => get("command").or_else(|| get("value")).map(|c| vec![format!("message:&7{}", c)]).unwrap_or_default(),
        "copy_to_clipboard" => get("value").map(|c| vec![format!("message:{}", c)]).unwrap_or_default(),
        "" => vec![],
        other => {
            warnings.insert(format!("Click action \"{}\" has no menu action: the area was left without one.", other));
            vec![]
        }
    }
}

/// `set` / `prev` / `next` / `toggle` of a control, from `rp var <name> <value or {name?from:to|...}>`
fn control_op(click: &Value, name: &str, values: &[String]) -> Option<(String, String)> {
    let cmd = click.get("command").or_else(|| click.get("value"))?.as_str()?.trim().trim_start_matches('/');
    let rest = cmd.strip_prefix("rp var ")?.strip_prefix(name)?.strip_prefix(' ')?.trim();
    if let Some((n, map)) = parse_state(rest) {
        if n != name {
            return None;
        }
        let ix = |v: &str| values.iter().position(|x| x == v);
        let steps: Vec<(usize, usize)> = map.iter().filter_map(|(a, b)| Some((ix(a)?, ix(b)?))).collect();
        let last = values.len().saturating_sub(1);
        let op = if steps.iter().all(|&(a, b)| b == (a + 1).min(last)) && values.len() > 2 {
            "next"
        } else if steps.iter().all(|&(a, b)| b == a.saturating_sub(1)) && values.len() > 2 {
            "prev"
        } else {
            "toggle"
        };
        return Some((op.into(), String::new()));
    }
    (!rest.contains(' ') && values.iter().any(|v| v == rest)).then(|| ("set".into(), rest.to_string()))
}

struct StateCtl {
    name: String,
    values: Vec<String>,
    /// value -> its pictures (cell, x, y, w, h)
    pics: Vec<(String, Vec<(Rc<RgbaImage>, f64, f64, f64, f64)>)>,
    rect: Option<Rect>,
}

fn import_one(d: &Dialog<'_>, links: &Links<'_>, lang: &HashMap<String, String>, set: &mut FontSet<'_>, warnings: &mut BTreeSet<String>) -> Value {
    let text_of = |v: Option<&Value>| v.map(|t| legacy_text(t, lang)).unwrap_or_default().trim().to_string();
    let title = text_of(d.json.get("external_title").filter(|_| text_of(d.json.get("title")).is_empty()).or_else(|| d.json.get("title")));
    let bodies = bodies_of(d.json);
    let mut width = bodies.iter().map(|b| b.get("width").and_then(|w| w.as_i64()).unwrap_or(200) as i32).max().unwrap_or(200).clamp(16, 1024);

    let mut statics: Vec<(Rc<RgbaImage>, f64, f64, f64, f64)> = Vec::new();
    let mut texts: Vec<Value> = Vec::new();
    let mut zones: Vec<Zone> = Vec::new();
    let mut states: Vec<StateCtl> = Vec::new();
    let mut top = 0.0f64;
    let mut bottom = 0.0f64;

    for b in &bodies {
        let w = b.get("width").and_then(|w| w.as_i64()).unwrap_or(200).clamp(1, 1024) as i32;
        let Some(contents) = b.get("contents").or_else(|| b.get("description").map(|x| x.get("contents").unwrap_or(x))) else { continue };
        if b.get("type").and_then(|t| t.as_str()).map(|t| t.ends_with("item")).unwrap_or(false) {
            warnings.insert("Item pictures in a dialog body are not imported: add an Item element for them.".into());
        }
        let mut runs: Vec<Run> = Vec::new();
        flatten(contents, &Style { font: "minecraft:default".into(), shadow: true, ..Default::default() }, lang, &mut runs, 0);
        let mut cells: Vec<Cell> = Vec::new();
        let mut state_at: Vec<(usize, usize, String, Vec<(String, String)>, Rc<Font>)> = Vec::new();
        for (ri, r) in runs.iter().enumerate() {
            let f = run_font(set, &r.style.font);
            if f.is_empty() && r.style.font != "minecraft:default" && r.style.font != "minecraft:uniform" {
                warnings.insert(format!("Font {} is not in the files you picked: add the resource pack, its pictures are missing.", r.style.font));
            }
            let mut text = r.text.clone();
            if let Some((name, opts)) = parse_state(&r.text) {
                // every value is as wide as the others: the first one stands in for the layout
                text = opts[0].1.clone();
                state_at.push((ri, cells.len(), name, opts, f.clone()));
            }
            cells.extend(text.chars().map(|ch| Cell { ch, font: f.clone(), run: ri }));
        }
        let (placed, lines) = layout_centered(&cells, w);
        let ox = (width - w) as f64 / 2.0;
        let state_runs: BTreeSet<usize> = state_at.iter().map(|s| s.0).collect();
        let mut line_text: Option<(usize, usize, f64, f64, String)> = None;
        let flush = |t: &mut Option<(usize, usize, f64, f64, String)>, texts: &mut Vec<Value>| {
            if let Some((run, line, x0, x1, s)) = t.take() {
                if !s.trim().is_empty() {
                    let st = &runs[run].style;
                    texts.push(json!({
                        "x": (x0 + ox).floor() as i32, "y": (top + (line as i32 * LINE) as f64) as i32, "w": (x1 - x0).ceil() as i32, "h": LINE,
                        "text": s, "color": color_hex(st.color.as_deref()), "shadow": st.shadow
                    }));
                }
            }
        };
        for p in &placed {
            let c = &cells[p.cell];
            let adv = c.advance();
            let y = top + (p.line as i32 * LINE) as f64;
            let st = &runs[c.run].style;
            if adv > 0.0 && (st.click.is_some() || st.hover.is_some()) {
                zones.push(Zone {
                    rect: Rect { x0: p.x + ox, y0: y, x1: p.x + ox + adv, y1: y + LINE as f64 },
                    click: st.click.clone(),
                    hover: st.hover.clone(),
                });
            }
            if state_runs.contains(&c.run) {
                continue;
            }
            let g = c.glyph();
            if let Some(pic) = g.and_then(|g| g.pic.as_ref()) {
                statics.push((pic.cell.clone(), p.x + ox, y + (7 - pic.ascent) as f64, pic.w, pic.h as f64));
            }
            let is_text = g.map(|g| g.text || (g.pic.is_none() && c.ch == ' ')).unwrap_or(!c.ch.is_control());
            let same = line_text.as_ref().map(|t| t.0 == c.run && t.1 == p.line).unwrap_or(false);
            if !same || !is_text {
                flush(&mut line_text, &mut texts);
            }
            if is_text {
                match line_text.as_mut() {
                    Some(t) => {
                        t.4.push(c.ch);
                        t.3 = p.x + adv;
                    }
                    None => line_text = Some((c.run, p.line, p.x, p.x + adv, c.ch.to_string())),
                }
            }
        }
        flush(&mut line_text, &mut texts);

        for (_, at, name, opts, f) in state_at {
            let Some(p) = placed.iter().find(|p| p.cell >= at) else { continue };
            let y = top + (p.line as i32 * LINE) as f64;
            let mut ctl = StateCtl { values: order_values(&opts), name, pics: Vec::new(), rect: None };
            for (val, text) in &opts {
                let mut x = p.x + ox;
                let mut list = Vec::new();
                for ch in text.chars() {
                    let c = Cell { ch, font: f.clone(), run: 0 };
                    if let Some(pic) = c.glyph().and_then(|g| g.pic.as_ref()) {
                        let (px, py) = (x, y + (7 - pic.ascent) as f64);
                        list.push((pic.cell.clone(), px, py, pic.w, pic.h as f64));
                        let r = Rect { x0: px, y0: py, x1: px + pic.w, y1: py + pic.h as f64 };
                        match ctl.rect.as_mut() {
                            Some(q) => q.join(&r),
                            None => ctl.rect = Some(r),
                        }
                    }
                    x += c.advance();
                }
                ctl.pics.push((val.clone(), list));
            }
            states.push(ctl);
        }
        top += (lines as i32 * LINE) as f64 + 10.0;
        bottom = top - 10.0;
    }

    // tall ascents and negative spaces paint above the first line or left of the body: the page grows to hold them
    let (mut min_x, mut min_y) = (0.0f64, 0.0f64);
    for (cell, x, y, w, h) in statics.iter().chain(states.iter().flat_map(|s| s.pics.iter().flat_map(|p| &p.1))) {
        if let Some((px, py)) = painted_from(cell, *x, *y, *w, *h) {
            min_x = min_x.min(px);
            min_y = min_y.min(py);
        }
    }
    let (dx, dy) = ((-min_x).ceil().max(0.0), (-min_y).ceil().max(0.0));
    if dx > 0.0 || dy > 0.0 {
        let move_pic = |p: &mut (Rc<RgbaImage>, f64, f64, f64, f64)| {
            p.1 += dx;
            p.2 += dy;
        };
        let move_rect = |r: &mut Rect| {
            r.x0 += dx;
            r.x1 += dx;
            r.y0 += dy;
            r.y1 += dy;
        };
        statics.iter_mut().for_each(move_pic);
        for s in states.iter_mut() {
            s.pics.iter_mut().for_each(|p| p.1.iter_mut().for_each(move_pic));
            if let Some(r) = s.rect.as_mut() {
                move_rect(r);
            }
        }
        zones.iter_mut().for_each(|z| move_rect(&mut z.rect));
        for t in texts.iter_mut() {
            t["x"] = json!(t["x"].as_i64().unwrap_or(0) + dx as i64);
            t["y"] = json!(t["y"].as_i64().unwrap_or(0) + dy as i64);
        }
        width = (width + 2 * dx as i32).min(1024);
        bottom += dy;
    }
    for s in &statics {
        bottom = bottom.max(s.2 + s.4);
    }

    // bottom buttons of the dialog (a notice with one plain button closes by itself: the window has its own Close)
    let mut buttons: Vec<Value> = Vec::new();
    let mut close_label = "Close".to_string();
    let mut foot: Vec<&Value> = Vec::new();
    for k in ["yes", "no", "action"] {
        foot.extend(d.json.get(k).filter(|v| v.is_object()));
    }
    foot.extend(d.json.get("actions").and_then(|a| a.as_array()).into_iter().flatten());
    let ty = d.json.get("type").and_then(|t| t.as_str()).unwrap_or("").trim_start_matches("minecraft:").to_string();
    // a dialog list has one button per dialog it names
    let mut listed: Vec<Value> = Vec::new();
    if ty == "dialog_list" {
        let names: Vec<&str> = match d.json.get("dialogs") {
            Some(Value::Array(a)) => a.iter().filter_map(|v| v.as_str()).collect(),
            Some(Value::String(s)) => vec![s.as_str()],
            _ => vec![],
        };
        for name in names {
            let id = norm_font_id(name);
            let Some((_, target)) = links.all.iter().find(|(i, _)| *i == id) else {
                warnings.insert(format!("{}: the list names {}, which is not in the files you picked.", d.id, name));
                continue;
            };
            let label = target.get("external_title").or_else(|| target.get("title")).cloned().unwrap_or_else(|| json!(id));
            let width = d.json.get("button_width").cloned().unwrap_or_else(|| json!(150));
            listed.push(json!({ "label": label, "width": width, "action": { "type": "show_dialog", "dialog": id } }));
        }
    }
    if ty == "server_links" {
        warnings.insert(format!("{}: server links come from the server's settings, add their buttons yourself.", d.id));
    }
    foot.extend(listed.iter());
    if let Some(e) = d.json.get("exit_action") {
        foot.push(e);
    }
    if d.json.get("inputs").and_then(|i| i.as_array()).map(|a| !a.is_empty()).unwrap_or(false) {
        warnings.insert(format!("{}: text boxes, sliders and switches of a dialog are not imported, add Controls for them.", d.id));
    }
    let mut y = bottom.ceil() as i32 + 8;
    if ty == "notice" && foot.len() <= 1 {
        if let Some(l) = foot.first().map(|f| text_of(f.get("label"))).filter(|l| !l.is_empty()) {
            close_label = l;
        }
    } else if !foot.is_empty() {
        let cols = d.json.get("columns").and_then(|c| c.as_i64()).unwrap_or(2).clamp(1, 4) as usize;
        for row in foot.chunks(cols) {
            let ws: Vec<i32> = row.iter().map(|b| b.get("width").and_then(|w| w.as_i64()).unwrap_or(150).clamp(20, 400) as i32).collect();
            let total: i32 = ws.iter().sum::<i32>() + 2 * (ws.len() as i32 - 1);
            let mut x = (width - total) / 2;
            for (b, w) in row.iter().zip(&ws) {
                let acts = b.get("action").map(|a| actions_of(a, links, warnings)).unwrap_or_else(|| vec!["close".into()]);
                buttons.push(json!({
                    "x": x, "y": y, "w": w, "h": 20, "label": text_of(b.get("label")), "tooltip": text_of(b.get("tooltip")),
                    "actions": acts, "image": data_url(&plain_button(*w as u32, 20))
                }));
                x += w + 2;
            }
            y += 22;
        }
        bottom = y as f64;
    }
    let height = (bottom.ceil() as i32).clamp(16, 1024);

    // background: every picture that never changes, as sharp as its sharpest one
    let scale = statics.iter().map(|s| (s.0.height() as f64 / s.4).ceil() as u32).max().unwrap_or(1).clamp(1, 4);
    let bg = if statics.is_empty() {
        Value::Null
    } else {
        let mut canvas = RgbaImage::new(width as u32 * scale, height as u32 * scale);
        for (cell, x, y, w, h) in &statics {
            blit(&mut canvas, cell, *x, *y, *w, *h, scale);
        }
        json!({ "data": data_url(&canvas), "w": canvas.width(), "h": canvas.height() })
    };

    let zones = merge_zones(zones);
    let mut used = vec![false; zones.len()];
    let mut controls = Vec::new();
    for ctl in &states {
        let Some(r) = &ctl.rect else { continue };
        let (x, y, w, h) = r.ints();
        let s = ctl.pics.iter().flat_map(|p| &p.1).map(|p| (p.0.height() as f64 / p.4).ceil() as u32).max().unwrap_or(1).clamp(1, 4);
        let mut images = Map::new();
        for v in &ctl.values {
            let mut canvas = RgbaImage::new(w as u32 * s, h as u32 * s);
            for (cell, px, py, pw, ph) in ctl.pics.iter().find(|p| &p.0 == v).map(|p| p.1.as_slice()).unwrap_or(&[]) {
                blit(&mut canvas, cell, px - x as f64, py - y as f64, *pw, *ph, s);
            }
            images.insert(v.clone(), json!({ "data": data_url(&canvas), "w": canvas.width(), "h": canvas.height() }));
        }
        let mut zs = Vec::new();
        let mut tip = String::new();
        for (i, z) in zones.iter().enumerate() {
            let op = z.click.as_ref().and_then(|c| {
                control_op(c, &ctl.name, &ctl.values)
                    .or_else(|| opens_missing_list(c, &ctl.name, links).then(|| ("toggle".to_string(), String::new())))
            });
            let Some((op, val)) = op else { continue };
            used[i] = true;
            let (zx, zy, zw, zh) = z.rect.ints();
            zs.push(json!({ "x": zx - x, "y": zy - y, "w": zw, "h": zh, "op": op, "val": val }));
            if tip.is_empty() {
                tip = hover_text(z.hover.as_ref(), lang);
            }
        }
        controls.push(json!({
            "name": ctl.name, "values": ctl.values, "x": x, "y": y, "w": w, "h": h, "images": images, "zones": zs, "tooltip": tip
        }));
    }
    let mut areas = Vec::new();
    for (i, z) in zones.iter().enumerate() {
        if used[i] {
            continue;
        }
        let acts = z.click.as_ref().map(|c| actions_of(c, links, warnings)).unwrap_or_default();
        let tip = hover_text(z.hover.as_ref(), lang);
        if acts.is_empty() && tip.is_empty() {
            continue;
        }
        let (x, y, w, h) = z.rect.ints();
        areas.push(json!({ "x": x, "y": y, "w": w, "h": h, "actions": acts, "tooltip": tip }));
    }
    json!({
        "id": slug(&d.id), "source": d.id, "title": title, "closeLabel": close_label,
        "width": width, "height": height, "background": bg,
        "texts": texts, "controls": controls, "areas": areas, "buttons": buttons
    })
}

fn hover_text(h: Option<&Value>, lang: &HashMap<String, String>) -> String {
    h.and_then(|h| h.get("value").or_else(|| h.get("contents"))).map(|v| legacy_text(v, lang)).unwrap_or_default()
}

/// A flat button in the colours of the game's own
fn plain_button(w: u32, h: u32) -> RgbaImage {
    RgbaImage::from_fn(w, h, |x, y| {
        let edge = x == 0 || y == 0 || x == w - 1 || y == h - 1;
        let light = !edge && (x == 1 || y == 1);
        let dark = !edge && (y >= h - 3);
        image::Rgba(if edge { [0, 0, 0, 255] } else if light { [170, 170, 170, 255] } else if dark { [86, 86, 86, 255] } else { [111, 111, 111, 255] })
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn png(w: u32, h: u32, px: impl Fn(u32, u32) -> [u8; 4]) -> Vec<u8> {
        encode_rgba_png(&RgbaImage::from_fn(w, h, |x, y| image::Rgba(px(x, y)))).unwrap()
    }

    /// 40 px wide page: a 36x18 picture, a two-value switch at x 20..30 on the first line, a hover area, a page link
    pub(crate) fn sample() -> PackVfs {
        let space = r#"{"providers":[{"type":"space","advances":{"\ue001":10,"\ue002":20,"\ue003":-37,"\ue004":6}}]}"#;
        let font = r#"{"providers":[{"type":"bitmap","file":"ex:bg.png","height":18,"ascent":7,"chars":["\ue000"]}]}"#;
        let state = r#"{"providers":[{"type":"space","advances":{"\ue010":-11}},{"type":"bitmap","file":"ex:sw.png","height":8,"ascent":7,"chars":["\ue011","\ue012"]}]}"#;
        let sp = |t: &str| format!(r#"{{"text":"{}","font":"minecraft:dialog_space"}}"#, t);
        let click = r##""click_event":{"action":"run_command","command":"rp var music {music?off:on|on:off}"},"hover_event":{"action":"show_text","value":{"text":"","extra":[{"text":"Music","color":"#ffd56a"},{"text":"\nClick!","color":"gray"}]}}"##;
        let page = format!(
            r##"{{"type":"minecraft:notice","title":" ","external_title":"Settings","after_action":"none","action":{{"label":"Done","action":{{"type":"run_command","command":"rp page close"}}}},
            "body":[{{"type":"minecraft:plain_message","width":40,"contents":{{"text":"","extra":[
              {{"text":"\ue000","font":"ex:dialog_1"}},{},{},
              {{"text":"{{music?off:\ue011\ue010|on:\ue012\ue010}}","font":"ex:state_1"}},
              {{"text":"\ue001","font":"minecraft:dialog_space",{}}},{},
              {{"text":"\n"}},
              {{"text":"\ue002","font":"minecraft:dialog_space","click_event":{{"action":"run_command","command":"rp page ex:other"}}}},{}
            ]}}}}]}}"##,
            sp("\\ue003"), sp("\\ue002"), click, sp("\\ue004"), sp("\\ue001\\ue004")
        );
        PackVfs::from_entries("t", vec![
            ("assets/minecraft/font/dialog_space.json".into(), space.into()),
            ("assets/ex/font/dialog_1.json".into(), font.into()),
            ("assets/ex/font/state_1.json".into(), state.into()),
            ("assets/ex/textures/bg.png".into(), png(36, 18, |_, _| [10, 20, 30, 255])),
            ("assets/ex/textures/sw.png".into(), png(10, 16, |_, y| if y < 8 { [255, 0, 0, 255] } else { [0, 255, 0, 255] })),
            ("data/ex/dialog/settings.json".into(), page.into_bytes()),
            ("data/ex/dialog/other.json".into(), br#"{"type":"minecraft:confirmation","title":"Sure?","body":{"type":"minecraft:plain_message","contents":"Really?"},"yes":{"label":"Yes","action":{"type":"run_command","command":"/spawn"}},"no":{"label":"No"}}"#.to_vec()),
        ])
    }

    #[test]
    fn imports_pictures_switches_areas_and_links() {
        let out = import_pages(&sample());
        let pages = out["pages"].as_array().unwrap();
        assert_eq!(pages.len(), 2);
        let p = pages.iter().find(|p| p["id"] == "settings").unwrap();
        assert_eq!((p["title"].as_str(), p["closeLabel"].as_str(), p["width"].as_i64(), p["height"].as_i64()), (Some("Settings"), Some("Done"), Some(40), Some(18)));
        assert_eq!(p["background"]["w"], 40);
        let c = &p["controls"][0];
        assert_eq!(c["name"], "music");
        assert_eq!(c["values"], json!(["off", "on"]));
        // line width 36 -> starts at x 2; the switch is 20 px in, its click area right on top of it
        assert_eq!((c["x"].as_i64(), c["y"].as_i64(), c["w"].as_i64(), c["h"].as_i64()), (Some(22), Some(0), Some(10), Some(8)));
        assert_eq!(c["zones"], json!([{ "x": 0, "y": 0, "w": 10, "h": 9, "op": "toggle", "val": "" }]));
        assert_eq!(c["tooltip"], "&#ffd56aMusic\n&7Click!");
        assert_eq!(p["areas"].as_array().unwrap().len(), 1);
        assert_eq!(p["areas"][0]["actions"], json!(["open:other"]));
        assert_eq!(p["areas"][0]["y"], 9);

        let o = pages.iter().find(|p| p["id"] == "other").unwrap();
        assert_eq!(o["texts"][0]["text"], "Really?");
        assert_eq!(o["buttons"][0]["actions"], json!(["player:spawn"]));
        assert_eq!(o["buttons"][1]["actions"], json!(["close"]));
    }

    /// Dialog plugins ship their pages outside data packs; pictures may reach above the first line.
    #[test]
    fn reads_plugin_content_drawn_dialogs_and_tall_pictures() {
        let font = r#"{"providers":[{"type":"bitmap","file":"ex:tall.png","ascent":12,"height":12,"chars":["\ue000"]}]}"#;
        let page = r##"{"type":"minecraft:notice","body":{"type":"minecraft:plain_message","width":200,"contents":{"text":"","extra":[
              {"text":"\ue000","font":"ex:dialog_2","click_event":{"action":"run_command","command":"rp page studio:menu.sub"}},
              {"text":"{player} {coins}"}]}}}"##;
        let list = r#"{"type":"minecraft:dialog_list","dialogs":["studio:menu","studio:menu.sub","studio:gone"]}"#;
        let run = r#"{"type":"minecraft:notice","body":{"type":"minecraft:plain_message","contents":{"text":"go","click_event":{"action":"run_command","command":"rp click ab12"}}}}"#;
        let drawn = json!([{ "id": "drawn", "json": serde_json::from_str::<Value>(run).unwrap() }]);
        let vfs = PackVfs::from_entries("t", vec![
            ("assets/ex/font/dialog_2.json".into(), font.into()),
            ("assets/ex/textures/tall.png".into(), png(12, 12, |_, _| [1, 2, 3, 255])),
            ("RPEngine/content/d/dialogs/menu.json".into(), page.as_bytes().to_vec()),
            ("RPEngine/content/d/dialogs/menu.sub.json".into(), list.into()),
            ("RPEngine/content/d/dialogs/notes.json".into(), br#"{"type":"something else"}"#.to_vec()),
            ("RPEngine/content/d/dialogs/menu.yml".into(), b"drawn:\n  console-commands:\n    ab12: /give {player} stone\n".to_vec()),
            ("DialogEngine/drawn/d/drawn/dialogs.json".into(), serde_json::to_vec(&drawn).unwrap()),
        ]);
        let out = import_pages(&vfs);
        let pages = out["pages"].as_array().unwrap();
        let page = |id: &str| pages.iter().find(|p| p["id"] == id).unwrap_or_else(|| panic!("no page {}", id));
        assert_eq!(pages.len(), 3);

        // ascent 12 starts 5 px above the first line: everything moves down by 5
        assert_eq!(page("menu")["areas"][0]["y"], 5);
        assert_eq!(page("menu")["areas"][0]["actions"], json!(["open:menu_sub"]));
        let text = page("menu")["texts"].as_array().unwrap().iter().map(|t| t["text"].as_str().unwrap()).collect::<String>();
        assert!(text.contains("%player_name%") && text.contains("{coins}"), "{}", text);

        let buttons = page("menu_sub")["buttons"].as_array().unwrap();
        assert_eq!(buttons.len(), 2);
        assert_eq!(buttons[0]["actions"], json!(["open:menu"]));
        assert_eq!(page("drawn")["areas"][0]["actions"], json!(["console:give %player_name% stone"]));

        let warnings = out["warnings"].to_string();
        assert!(warnings.contains("studio:gone") && warnings.contains("{coins}"), "{}", warnings);
    }

    #[test]
    fn a_list_page_without_pictures_becomes_a_cycling_value() {
        let font = r#"{"providers":[{"type":"bitmap","file":"ex:v.png","ascent":7,"height":8,"chars":["\ue001\ue002\ue003"]}]}"#;
        let main = r##"{"type":"minecraft:notice","body":{"type":"minecraft:plain_message","contents":{"text":"","extra":[
              {"text":"{size?a:\ue001|b:\ue002|c:\ue003}","font":"ex:state_1","click_event":{"action":"run_command","command":"rp page studio:menu.main-size"}}]}}}"##;
        let list = r#"{"type":"minecraft:notice","body":{"type":"minecraft:plain_message","contents":{"text":"\ue00f","font":"ex:state_1"}}}"#;
        let out = import_pages(&PackVfs::from_entries("t", vec![
            ("assets/ex/font/state_1.json".into(), font.into()),
            ("assets/ex/textures/v.png".into(), png(24, 8, |_, _| [1, 2, 3, 255])),
            ("data/studio/dialog/menu.json".into(), main.as_bytes().to_vec()),
            ("data/studio/dialog/menu.main-size.json".into(), list.into()),
        ]));
        let pages = out["pages"].as_array().unwrap();
        assert_eq!(pages.len(), 1);
        assert_eq!(pages[0]["controls"][0]["zones"][0]["op"], "toggle");
        assert_eq!(pages[0]["areas"], json!([]));
        assert!(out["warnings"].to_string().contains("menu.main-size"));
    }

    #[test]
    fn sliders_and_steppers_keep_their_order() {
        let vals: Vec<String> = ["0", "10", "20"].iter().map(|s| s.to_string()).collect();
        let op = |c: &str| control_op(&json!({ "command": c }), "vol", &vals).map(|x| x.0);
        assert_eq!(op("rp var vol {vol?0:10|20:20|10:20}").as_deref(), Some("next"));
        assert_eq!(op("rp var vol {vol?0:0|20:10|10:0}").as_deref(), Some("prev"));
        assert_eq!(op("rp var vol 10").as_deref(), Some("set"));
        assert_eq!(op("rp var volume 10"), None);
        assert_eq!(order_values(&parse_state("{v?0:a|20:b|10:c}").unwrap().1), ["0", "10", "20"]);
    }

    #[test]
    fn pack_gets_pictures_and_manifest() {
        let mut rp = IndexMap::new();
        assert_eq!(add_to_pack(&sample(), &BTreeSet::new(), &mut rp), 3);
        let m: Value = serde_json::from_slice(&rp[MANIFEST_PATH]).unwrap();
        assert_eq!(m["fonts"]["ex:dialog_1"]["57344"], json!([37, "d0", 36, 18, 7]));
        assert_eq!(m["fonts"]["ex:state_1"]["57360"], json!([-11]));
        assert_eq!(m["fonts"]["minecraft:dialog_space"]["57347"], json!([-37]));
        assert!(rp.contains_key("textures/kz_dlg/d2.png"));
        assert_eq!(strips(252, 252), [(0, 37), (36, 37), (72, 37), (108, 37), (144, 37), (180, 37), (216, 36)]);
        assert_eq!(strips(80, 160), [(0, 74), (72, 74), (144, 16)]);
        assert_eq!(strips(73, 73), [(0, 37), (36, 37), (72, 1)]);
        assert_eq!(strip_overlap(252, 252), 1.0);
        assert_eq!(strip_overlap(80, 160), 1.0);
        assert_eq!(strip_overlap(90, 45), 2.0);
        assert_eq!(strips(30, 120), [(0, 120)]);
        assert_eq!(strips(50, 33), [(0, 33)]);
    }

    /// `KZ_DIALOG_SRC` = zips/folders (`;` between them), `KZ_OUT` = folder for the pages and pictures
    #[test]
    #[ignore]
    fn dialog_import_report() {
        let Ok(src) = std::env::var("KZ_DIALOG_SRC") else { return };
        let vfs = PackVfs::load_paths(&src.split(';').map(String::from).collect::<Vec<_>>()).unwrap();
        let out = import_pages(&vfs);
        for p in out["pages"].as_array().unwrap() {
            eprintln!("{} {}x{} controls={} areas={} texts={} buttons={}", p["id"], p["width"], p["height"],
                p["controls"].as_array().unwrap().len(), p["areas"].as_array().unwrap().len(), p["texts"].as_array().unwrap().len(), p["buttons"].as_array().unwrap().len());
        }
        eprintln!("warnings {}", out["warnings"]);
        if let Ok(dir) = std::env::var("KZ_OUT") {
            let dir = std::path::PathBuf::from(dir);
            std::fs::write(dir.join("dialog_pages.json"), serde_json::to_vec_pretty(&out).unwrap()).unwrap();
            let mut rp = IndexMap::new();
            let named = crate::j2b::datapack::named_ids(&vfs);
            let n = add_to_pack(&vfs, &named, &mut rp);
            eprintln!("pictures {} fonts {:?}", n, dialog_fonts(&vfs, &named));
            for (p, b) in rp {
                let f = dir.join("rust_dlg").join(p);
                std::fs::create_dir_all(f.parent().unwrap()).unwrap();
                std::fs::write(f, b).unwrap();
            }
        }
    }
}
