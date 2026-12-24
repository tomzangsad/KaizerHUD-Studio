//! Pictures a data pack draws on a hopper window through its title (`hopper{CustomName:{translate:"..",font:".."}}`).
//!
//! Java draws the title at (8, 6) of the 176x133 window; Bedrock's hopper screen has the same size, so every
//! picture keeps its Java position. Written to `ui/redstone_screen.json`.
//!
//! Java twin: `HopperGuiConverter.java`.

use crate::j2b::atlas::encode_rgba_png;
use crate::j2b::fontset::{Cell, FontSet};
use crate::j2b::vfs::PackVfs;
use indexmap::IndexMap;
use serde_json::{json, Map, Value};
use std::collections::{BTreeSet, HashMap};

const TITLE_X: f64 = 8.0;
const TITLE_Y: i32 = 6;

#[derive(Debug, Clone)]
pub struct HopperArt {
    pub ch: char,
    /// Translation key of the title: shown instead of the text where nobody translated it
    pub key: Option<String>,
    pub x: i32,
    pub y: i32,
    pub w: i32,
    pub h: i32,
    pub png: Vec<u8>,
}

/// Value of `name:"..."` / `name:'...'` in a piece of a command
fn field(s: &str, name: &str) -> Option<String> {
    let mut from = 0;
    while let Some(i) = s[from..].find(name) {
        let at = from + i;
        let after = s[at + name.len()..].trim_start_matches(['"', '\'']).trim_start();
        let before_ok = !s[..at].ends_with(|c: char| c.is_ascii_alphanumeric() || c == '_');
        if before_ok {
            if let Some(v) = after.strip_prefix(':').map(|v| v.trim_start()) {
                if let Some(q) = v.chars().next().filter(|c| *c == '"' || *c == '\'') {
                    return v[1..].find(q).map(|e| v[1..1 + e].to_string());
                }
            }
        }
        from = at + name.len();
    }
    None
}

/// `(text or translation key, is a key, font)` of every titled hopper the functions place, in file order
fn titles(vfs: &PackVfs) -> Vec<(String, bool, String)> {
    let mut files: Vec<(String, &str)> = vfs
        .iter()
        .filter(|(p, _)| p.to_ascii_lowercase().ends_with(".mcfunction"))
        .filter_map(|(p, b)| Some((p.to_ascii_lowercase(), std::str::from_utf8(b).ok()?)))
        .collect();
    files.sort_by(|a, b| a.0.cmp(&b.0));
    let mut out: Vec<(String, bool, String)> = Vec::new();
    for (_, text) in files {
        for line in text.lines().filter(|l| l.contains("CustomName") && l.contains("hopper")) {
            let Some(h) = line.find("hopper") else { continue };
            let Some(c) = line[h..].find("CustomName") else { continue };
            let part = &line[h + c..];
            let part = &part[..part.find('}').map(|e| e + 1).unwrap_or(part.len())];
            let Some(font) = field(part, "font") else { continue };
            let t = match (field(part, "translate"), field(part, "text")) {
                (Some(k), _) => (k, true, font),
                (None, Some(t)) if !t.is_empty() => (t, false, font),
                _ => continue,
            };
            if !out.contains(&t) {
                out.push(t);
            }
        }
    }
    out
}

pub fn find(vfs: &PackVfs, lang: &HashMap<String, String>) -> Vec<HopperArt> {
    let mut set = FontSet::new(vfs);
    let mut out: Vec<HopperArt> = Vec::new();
    for (text, is_key, font) in titles(vfs) {
        let shown = if is_key { lang.get(&text).cloned().unwrap_or_default() } else { text.clone() };
        let f = set.font(&font);
        let mut x = TITLE_X;
        for ch in shown.chars() {
            let cell = Cell { ch, font: f.clone(), run: 0 };
            if let Some(p) = cell.glyph().and_then(|g| g.pic.as_ref()) {
                if !out.iter().any(|a| a.ch == ch) {
                    if let Some(png) = encode_rgba_png(&p.cell) {
                        out.push(HopperArt {
                            ch,
                            key: is_key.then(|| text.clone()),
                            x: x.round() as i32,
                            y: TITLE_Y + 7 - p.ascent,
                            w: p.w.round().max(1.0) as i32,
                            h: p.h,
                            png,
                        });
                    }
                }
            }
            x += cell.advance();
        }
    }
    out
}

pub fn codepoints(art: &[HopperArt]) -> BTreeSet<u32> {
    art.iter().map(|a| a.ch as u32).collect()
}

/// Adds the screen and its pictures. Returns the number of pictures.
pub fn add_to_pack(art: &[HopperArt], rp: &mut IndexMap<String, Vec<u8>>) -> usize {
    if art.is_empty() {
        return 0;
    }
    let mut strip: Vec<String> = Vec::new();
    let mut images: Vec<Value> = Vec::new();
    for (i, a) in art.iter().enumerate() {
        let tex = format!("textures/zgui/hopper/h{}", i);
        rp.insert(format!("{}.png", tex), a.png.clone());
        let has = |s: &str| format!("(not (($atext - '{}') = $atext))", s.replace('\\', "\\\\").replace('\'', "\\'"));
        let mut marks = vec![a.ch.to_string()];
        marks.extend(a.key.clone());
        let visible = if marks.len() > 1 { format!("({} or {})", has(&marks[0]), has(&marks[1])) } else { has(&marks[0]) };
        images.push(json!({
            (format!("kz_hopper_art_{}", i)): {
                "type": "image", "texture": tex, "anchor_from": "top_left", "anchor_to": "top_left",
                "offset": [a.x, a.y], "size": [a.w, a.h], "layer": 12, "$atext": "$container_title", "visible": visible
            }
        }));
        for m in marks {
            if !strip.contains(&m) {
                strip.push(m);
            }
        }
    }
    let mut text = String::from("($kz_title");
    for s in &strip {
        text.push_str(&format!(" - '{}'", s.replace('\\', "\\\\").replace('\'', "\\'")));
    }
    text.push(')');
    let mut controls = vec![json!({ "kz_hopper_title@redstone.hopper_label": { "$kz_title": "$container_title", "text": text } })];
    controls.extend(images);
    let mut root = Map::new();
    root.insert("namespace".into(), json!("redstone"));
    root.insert("kz_hopper_label".into(), json!({ "type": "panel", "size": ["100%", "100%"], "controls": controls }));
    root.insert("hopper_screen@common.inventory_screen_common".into(), json!({
        "$close_on_player_hurt|default": true,
        "$use_custom_pocket_toast|default": false,
        "close_on_player_hurt": "$close_on_player_hurt",
        "use_custom_pocket_toast": "$use_custom_pocket_toast",
        "variables": [
            {
                "requires": "$desktop_screen",
                "$screen_label": "redstone.kz_hopper_label",
                "$screen_dimensions": [176, 133],
                "$grid_dimensions": [5, 1],
                "$grid_offset": [0, -7],
                "$screen_content": "redstone.panel",
                "$screen_bg_content": "common.screen_background",
                "$screen_background_alpha": 0.4
            },
            { "requires": "$pocket_screen", "$use_custom_pocket_toast": true, "$screen_content": "pocket_containers.hopper_panel" }
        ]
    }));
    rp.insert("ui/redstone_screen.json".into(), serde_json::to_vec(&Value::Object(root)).unwrap_or_default());
    art.len()
}

#[cfg(test)]
mod tests {
    use super::*;
    use image::{Rgba, RgbaImage};

    #[test]
    fn title_pictures_keep_their_java_position() {
        let png = encode_rgba_png(&RgbaImage::from_pixel(134, 29, Rgba([9, 9, 9, 255]))).unwrap();
        let v = PackVfs::from_entries("t", vec![
            ("assets/ex/lang/en_us.json".into(), "{\"gui.ex.pot\":\"\u{a002}\u{a000}\"}".as_bytes().to_vec()),
            ("assets/ex/font/gui.json".into(), "{\"providers\":[{\"type\":\"space\",\"advances\":{\"\u{a002}\":13}},{\"type\":\"bitmap\",\"file\":\"ex:gui/pot.png\",\"height\":29,\"ascent\":5,\"chars\":[\"\u{a000}\"]}]}".as_bytes().to_vec()),
            ("assets/ex/textures/gui/pot.png".into(), png),
            ("data/ex/function/pot/place.mcfunction".into(), b"setblock ~ ~ ~ minecraft:hopper[facing=down]{CustomName: {translate: \"gui.ex.pot\", font: \"ex:gui\", color: \"white\"}, TransferCooldown: 1000} replace".to_vec()),
        ]);
        let art = find(&v, &crate::j2b::dialog::english(&v));
        assert_eq!(art.len(), 1);
        assert_eq!((art[0].x, art[0].y, art[0].w, art[0].h), (21, 8, 134, 29));
        assert_eq!(art[0].key.as_deref(), Some("gui.ex.pot"));
        let mut rp = IndexMap::new();
        assert_eq!(add_to_pack(&art, &mut rp), 1);
        let ui: Value = serde_json::from_slice(&rp["ui/redstone_screen.json"]).unwrap();
        assert_eq!(ui["hopper_screen@common.inventory_screen_common"]["variables"][0]["$screen_label"], "redstone.kz_hopper_label");
        assert_eq!(ui["kz_hopper_label"]["controls"][1]["kz_hopper_art_0"]["offset"], json!([21, 8]));
        assert!(rp.contains_key("textures/zgui/hopper/h0.png"));
    }
}
