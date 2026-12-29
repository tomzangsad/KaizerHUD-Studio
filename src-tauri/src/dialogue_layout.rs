//! Dialogues arranged freely in Dialogue Studio (`project.layout`).
//!
//! `ui/js/dlg_layout.js` works out where everything goes and draws every picture at its final size
//! (`project.layoutBuild`, refreshed on save and export), so the canvas and the game show the same thing. This
//! module turns that into:
//! - Java: one font per dialogue (`<ns>:dlg_<id>`), each picture a glyph at its own height, and a text font per height;
//! - Bedrock: JSON UI elements in the dialogue's skin slot of the HUD and the choice form;
//! - the `layout:` section KaizerCore reads (`DialogueLayout.java`).
//!
//! Coordinates are GUI pixels from the middle of the bottom edge of the screen: x to the right, y up is negative.

use image::RgbaImage;
use indexmap::IndexMap;
use serde::Deserialize;
use serde_json::{json, Value};
use std::collections::BTreeMap;

/// Field lengths of the Bedrock ActionBar: the same numbers as in KaizerCore's `DialogueLayout.java`.
const NAME_BYTES: usize = 100;
const TOKEN_BYTES: usize = 10;
const CHOICE_BYTES: usize = 150;
/// `§r` + `kzdlg|60L1|a00|` + 20 spaces + `|`
const HEADER_BYTES: usize = 39;

/// The ActionBar's text starts 72 px above the bottom edge and a glyph with ascent 7 fills its line from the top.
const ACTIONBAR_TOP: i32 = -65;
/// Pieces a picture is cut into, in GUI pixels; those with more pixels per GUI pixel are half as big
const TILE: u32 = 128;
const SHARP_TILE: u32 = 64;
const FIRST_GLYPH: u32 = 0xE200;
pub const MAX_CHOICES: usize = 8;

/// Same font as Tooltip Studio's Thai text (SIL Open Font License, `res/fonts/OFL-*.txt`).
const THAI_TTF: &[u8] = include_bytes!("../res/fonts/NotoSansThai-Regular.ttf");

#[derive(Debug, Deserialize)]
struct PicData {
    data: String,
    /// pixels per GUI pixel
    #[serde(default = "one")]
    s: f64,
}

fn one() -> f64 {
    1.0
}

/// A picture at its final size
#[derive(Debug)]
struct Pic {
    img: RgbaImage,
    s: f64,
}

impl Pic {
    fn size(&self) -> [i32; 2] {
        [self.img.width(), self.img.height()].map(|n| (n as f64 / self.s).round() as i32)
    }
}

#[derive(Debug, Clone, Deserialize)]
struct At {
    pic: String,
    x: i32,
    y: i32,
}

#[derive(Debug, Clone, Copy, Deserialize)]
struct Point {
    x: i32,
    y: i32,
}

#[derive(Debug, Clone, Deserialize)]
struct Line {
    x: i32,
    y: i32,
    w: i32,
    #[serde(default)]
    align: String,
    #[serde(default)]
    shadow: bool,
}

impl Line {
    fn center(&self) -> bool {
        self.align == "center"
    }
}

/// The dark backdrop: a picture 128 px wide that is repeated over the screen, standing on its bottom edge
#[derive(Debug, Deserialize)]
struct Shade {
    pic: String,
    h: i32,
}

#[derive(Debug, Deserialize)]
struct Body {
    #[serde(flatten)]
    line: Line,
    rows: i32,
    step: i32,
}

#[derive(Debug, Deserialize)]
struct Slot {
    x: i32,
    y: i32,
    text: Line,
    idle: Option<At>,
    sel: Option<At>,
    hand: Option<At>,
    icon: Option<Point>,
}

#[derive(Debug, Deserialize)]
struct Choices {
    #[serde(default)]
    dir: String,
    step: i32,
    w: i32,
    h: i32,
    #[serde(default)]
    panel: Vec<At>,
    slots: Vec<Slot>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LayoutBuild {
    pics: BTreeMap<String, PicData>,
    #[serde(default)]
    back: Vec<At>,
    #[serde(default)]
    front: Vec<At>,
    name: Option<Line>,
    text: Body,
    choices: Choices,
    /// icon key (two letters) -> picture
    #[serde(default)]
    icons: BTreeMap<String, String>,
    /// icon key -> the picture as it is in the choices of the project
    #[serde(default)]
    icon_src: BTreeMap<String, String>,
    /// widths of U+0E01..U+0E5B, when the dialogue has Thai text
    #[serde(default)]
    thai: Vec<f64>,
    shade: Option<Shade>,
    #[serde(skip)]
    decoded: BTreeMap<String, Pic>,
}

pub fn wants_layout(project: &Value) -> bool {
    project.get("layout").map(|l| l.is_object()).unwrap_or(false)
}

impl LayoutBuild {
    /// The layout of a project, `None` when it uses the fixed box.
    pub fn of(project: &Value, id: &str) -> Result<Option<LayoutBuild>, String> {
        if !wants_layout(project) {
            return Ok(None);
        }
        let raw = project
            .get("layoutBuild")
            .filter(|v| v.is_object())
            .ok_or_else(|| format!("\"{}\" has its own layout but was not saved since: open it in Dialogue Studio and save it once.", id))?;
        let mut b: LayoutBuild =
            serde_json::from_value(raw.clone()).map_err(|e| format!("Layout of \"{}\" cannot be read: {}", id, e))?;
        b.text.rows = b.text.rows.clamp(1, 12);
        b.choices.slots.truncate(MAX_CHOICES);
        if b.thai.len() != 91 {
            b.thai.clear();
        }
        for (name, p) in &b.pics {
            let png = super::dialogue::decode_data_url_png(&p.data).ok_or_else(|| format!("Picture \"{}\" of \"{}\" is not a PNG", name, id))?;
            let img = image::load_from_memory(&png).map_err(|e| format!("Picture \"{}\" of \"{}\": {}", name, id, e))?.to_rgba8();
            if img.width() == 0 || img.width() > 2048 || img.height() == 0 || img.height() > 1024 {
                return Err(format!("Picture \"{}\" of \"{}\" is {} x {}: at most 2048 x 1024.", name, id, img.width(), img.height()));
            }
            let s = if [1.5, 2.0, 2.5, 3.0, 4.0].contains(&p.s) { p.s } else { 1.0 };
            b.decoded.insert(name.clone(), Pic { img, s });
        }
        let used = b.back.iter().chain(&b.front).chain(&b.choices.panel).chain(b.choices.slots.iter().flat_map(|s| [&s.idle, &s.sel, &s.hand]).flatten());
        for a in used.map(|a| &a.pic).chain(b.icons.values()).chain(b.shade.iter().map(|s| &s.pic)) {
            if !b.decoded.contains_key(a) {
                return Err(format!("Layout of \"{}\" names a picture that is not there: {}", id, a));
            }
        }
        Ok(Some(b))
    }

    /// Key of a choice's picture ("" = none)
    pub fn icon_of(&self, answer: &Value) -> &str {
        let Some(src) = answer.get("icon").and_then(|v| v.as_str()).filter(|s| !s.is_empty()) else { return "" };
        self.icon_src.iter().find(|(k, v)| *v == src && self.icons.contains_key(*k)).map(|(k, _)| k.as_str()).unwrap_or("")
    }

    /* ───────────── Java ───────────── */

    /// Adds the dialogue's fonts and pictures to the Java pack and returns the `layout:` section of its yml.
    pub fn java(&self, ns: &str, id: &str, pack: &mut IndexMap<String, Vec<u8>>) -> Result<String, String> {
        let mut font = JavaFont { build: self, ns, id, next: FIRST_GLYPH, providers: vec![super::dialogue::build_java_space_provider()], pack };
        let mut y = String::from("layout:\n");
        y.push_str(&format!("  font: \"{}:dlg_{}\"\n", ns, id));
        let list = |y: &mut String, pad: &str, key: &str, glyphs: Vec<String>| {
            if glyphs.iter().any(|g| !g.is_empty()) {
                y.push_str(&format!("{}{}:\n", pad, key));
                for g in glyphs.iter().filter(|g| !g.is_empty()) {
                    y.push_str(&format!("{}  - \"{}\"\n", pad, g));
                }
            }
        };
        let mut back = font.all(&self.back)?;
        if let Some(s) = &self.shade {
            back.insert(0, font.shade(s)?);
        }
        list(&mut y, "  ", "back", back);
        let front = font.all(&self.front)?;
        list(&mut y, "  ", "front", front);
        let line = |l: &Line| format!("x: {}, w: {}, align: {}, shadow: {}", l.x, l.w, if l.center() { "center" } else { "left" }, l.shadow);
        if let Some(n) = &self.name {
            y.push_str(&format!("  name: {{ {}, font: \"{}\" }}\n", line(n), font.text(n.y)?));
        }
        let mut fonts = Vec::new();
        for r in 0..self.text.rows {
            fonts.push(format!("\"{}\"", font.text(self.text.line.y + r * self.text.step)?));
        }
        y.push_str(&format!("  text: {{ {}, fonts: [{}] }}\n", line(&self.text.line), fonts.join(", ")));
        y.push_str("  choices:\n");
        let panel = font.all(&self.choices.panel)?;
        list(&mut y, "    ", "panel", panel);
        y.push_str("    slots:\n");
        for (i, s) in self.choices.slots.iter().enumerate() {
            y.push_str(&format!("      '{}':\n", i));
            y.push_str(&format!("        x: {}\n        w: {}\n", s.text.x, s.text.w));
            y.push_str(&format!("        align: {}\n        shadow: {}\n", if s.text.center() { "center" } else { "left" }, s.text.shadow));
            y.push_str(&format!("        font: \"{}\"\n", font.text(s.text.y)?));
            for (key, at) in [("idle", &s.idle), ("selected", &s.sel), ("hand", &s.hand)] {
                if let Some(a) = at {
                    y.push_str(&format!("        {}: \"{}\"\n", key, font.glyphs(&a.pic, a.x, a.y)?));
                }
            }
            if let (Some(p), false) = (&s.icon, self.icons.is_empty()) {
                y.push_str("        icons:\n");
                for (k, pic) in &self.icons {
                    y.push_str(&format!("          {}: \"{}\"\n", k, font.glyphs(pic, p.x, p.y)?));
                }
            }
        }
        if !self.thai.is_empty() {
            y.push_str(&format!("  thai: [{}]\n", self.thai.iter().map(|w| w.to_string()).collect::<Vec<_>>().join(", ")));
        }
        let providers = std::mem::take(&mut font.providers);
        pack.insert(
            format!("assets/{}/font/dlg_{}.json", ns, id),
            serde_json::to_vec_pretty(&json!({ "providers": providers })).map_err(|e| e.to_string())?,
        );
        Ok(y)
    }

    /* ───────────── Bedrock ───────────── */

    /// Pictures of the Bedrock pack.
    pub fn bedrock_files(&self, id: &str) -> Result<Vec<(String, Vec<u8>)>, String> {
        let mut out = Vec::new();
        for (name, p) in &self.decoded {
            let shade = self.shade.as_ref().map_or(false, |s| &s.pic == name);
            let png = if shade { super::dialogue::encode_png(&smooth_rows(&p.img))? } else { super::dialogue::encode_png(&p.img)? };
            out.push((format!("textures/kzdlg/skins/{}/p_{}.png", id, name), png));
        }
        for (k, pic) in &self.icons {
            out.push((format!("textures/kzdlg/skins/{}/icon_{}.png", id, k), super::dialogue::encode_png(&self.decoded[pic].img)?));
        }
        Ok(out)
    }

    fn image(&self, id: &str, a: &At, layer: i32) -> Value {
        json!({
            "type": "image", "texture": format!("textures/kzdlg/skins/{}/p_{}", id, a.pic),
            "size": self.decoded[&a.pic].size(),
            "anchor_from": "bottom_middle", "anchor_to": "top_left", "offset": [a.x, a.y], "layer": layer
        })
    }

    /// A label for a line of text. Bedrock's letters are a little wider than Java's: it gets some room on the open sides.
    fn label(l: &Line, rows: i32, step: i32, layer: i32, text: &str) -> Value {
        let extra = 10;
        let mut v = json!({
            "type": "label", "text": text, "localize": false, "shadow": l.shadow, "layer": layer,
            "anchor_from": "bottom_middle", "anchor_to": "top_left",
            "offset": [if l.center() { l.x - extra / 2 } else { l.x }, l.y - 1],
            "size": [l.w + extra, rows * step.max(10)],
            "text_alignment": if l.center() { "center" } else { "left" },
            "font_size": "normal"
        });
        if rows > 1 && step > 10 {
            v["line_padding"] = json!(step - 10);
        }
        v
    }

    fn backdrop(&self, id: &str, s: &Shade) -> Value {
        let img = &self.decoded[&s.pic].img;
        let texture = format!("textures/kzdlg/skins/{}/p_{}", id, s.pic);
        json!({
            "type": "panel", "size": ["100%", "100%"], "layer": 1,
            "controls": super::dialogue::wide_backdrop(&texture, [img.width(), img.height()], json!(s.h), None)
        })
    }

    /// The dialogue in the HUD: drawn from the ActionBar while the marker carries this slot's index.
    pub fn bedrock_hud(&self, id: &str, index: usize) -> Value {
        let slots = self.choices.slots.len();
        let tokens = HEADER_BYTES + NAME_BYTES;
        let texts = tokens + 3 + slots * TOKEN_BYTES;
        let body = texts + slots * CHOICE_BYTES;
        let cut = |mut v: Value, from: usize, to: Option<usize>| {
            let source = match to {
                // KaizerCore fills a field up with "`" (spaces would show as "...")
                Some(t) => format!("(('%.{}s' * #kzdlg_raw) - ('%.{}s' * #kzdlg_raw) - '`')", t, from),
                None => format!("(#kzdlg_raw - ('%.{}s' * #kzdlg_raw))", from),
            };
            v["property_bag"] = json!({ "#kzdlg_raw": "$actionbar_text" });
            v["bindings"] = json!([{ "binding_type": "view", "binding_condition": "always", "source_property_name": source, "target_property_name": "#value" }]);
            v
        };
        let when = |mut v: Value, tag: &str| {
            v["property_bag"] = json!({ "#kzdlg_raw": "$actionbar_text" });
            v["bindings"] = super::dialogue::hud_tag_bindings(tag);
            v
        };
        let mut c: Vec<Value> = Vec::new();
        if let Some(s) = &self.shade {
            c.push(json!({ "shade": self.backdrop(id, s) }));
        }
        for (i, a) in self.back.iter().enumerate() {
            c.push(json!({ format!("back_{}", i): self.image(id, a, 2 + i as i32) }));
        }
        if let Some(n) = &self.name {
            c.push(json!({ "speaker": cut(Self::label(n, 1, 10, 40, "#value"), HEADER_BYTES, Some(tokens)) }));
        }
        c.push(json!({ "body": cut(Self::label(&self.text.line, self.text.rows, self.text.step, 41, "#value"), body, None) }));
        for (i, a) in self.choices.panel.iter().enumerate() {
            c.push(json!({ format!("panel_{}", i): when(self.image(id, a, 42 + i as i32), "cA~") }));
        }
        for (i, s) in self.choices.slots.iter().enumerate() {
            if let Some(a) = &s.idle {
                c.push(json!({ format!("idle_{}", i): when(self.image(id, a, 60), &format!("c{}I~", i)) }));
            }
            if let Some(a) = s.sel.as_ref().or(s.idle.as_ref()) {
                c.push(json!({ format!("selected_{}", i): when(self.image(id, a, 60), &format!("c{}S~", i)) }));
            }
            if let Some(a) = &s.hand {
                c.push(json!({ format!("hand_{}", i): when(self.image(id, a, 62), &format!("c{}S~", i)) }));
            }
            if let Some(p) = &s.icon {
                for (k, pic) in &self.icons {
                    let at = At { pic: pic.clone(), x: p.x, y: p.y };
                    c.push(json!({ format!("icon_{}_{}", i, k): when(self.image(id, &at, 63), &format!("i{}{}~", i, k)) }));
                }
            }
            let from = texts + i * CHOICE_BYTES;
            c.push(json!({ format!("choice_{}", i): cut(Self::label(&s.text, 1, 10, 64, "#value"), from, Some(from + CHOICE_BYTES)) }));
        }
        for (i, a) in self.front.iter().enumerate() {
            c.push(json!({ format!("front_{}", i): self.image(id, a, 70 + i as i32) }));
        }
        json!({
            "type": "panel", "size": ["100%", "100%"],
            "controls": [{ "layout": {
                "type": "panel", "size": ["100%", "100%"],
                "property_bag": { "#kzdlg_raw": "$actionbar_text" },
                "bindings": super::dialogue::hud_tag_bindings(&format!("kzdlg|{:02}L1", index)),
                "controls": c
            } }]
        })
    }

    /// The same dialogue as a form with buttons, and the button: (slot panel, button).
    pub fn bedrock_form(&self, id: &str, index: usize, button: &str, answer: [f64; 3], selected: [f64; 3]) -> (Value, Value) {
        let mut c: Vec<Value> = Vec::new();
        if let Some(s) = &self.shade {
            c.push(json!({ "shade": self.backdrop(id, s) }));
        }
        for (i, a) in self.back.iter().enumerate() {
            c.push(json!({ format!("back_{}", i): self.image(id, a, 2 + i as i32) }));
        }
        if let Some(n) = &self.name {
            let mut v = Self::label(n, 1, 10, 40, "#speaker");
            v["bindings"] = json!([
                { "binding_name": "#title_text" },
                { "binding_type": "view", "source_property_name": "(#title_text - ('%.13s' * #title_text))", "target_property_name": "#speaker" }
            ]);
            c.push(json!({ "speaker": v }));
        }
        let mut body = Self::label(&self.text.line, self.text.rows, self.text.step, 41, "#form_text");
        body["bindings"] = json!([{ "binding_name": "#form_text" }]);
        c.push(json!({ "body": body }));
        for (i, a) in self.choices.panel.iter().enumerate() {
            c.push(json!({ format!("panel_{}", i): self.image(id, a, 42 + i as i32) }));
        }
        let ch = &self.choices;
        let across = ch.dir == "h";
        let count = ch.slots.len().max(1) as i32;
        let mut face = Vec::new();
        if let Some(first) = ch.slots.first() {
            c.push(json!({ "choices": {
                "type": "stack_panel",
                "orientation": if across { "horizontal" } else { "vertical" },
                "anchor_from": "bottom_middle", "anchor_to": "top_left", "offset": [first.x, first.y],
                "size": if across { json!([ch.step * count, ch.h]) } else { json!([ch.w, ch.step * count]) },
                "layer": 60,
                "factory": { "name": "buttons", "control_name": format!("server_form.{}", button) },
                "collection_name": "form_buttons",
                "bindings": [{ "binding_name": "#form_button_length", "binding_name_override": "#collection_length" }]
            } }));
            // the same pieces, measured from the corner of the button
            for (state, over, color) in [("def_face", false, answer), ("hov_face", true, selected), ("prs_face", true, selected)] {
                let place = |mut v: Value, x: i32, y: i32| {
                    v["anchor_from"] = json!("top_left");
                    v["offset"] = json!([x - first.x, y - first.y]);
                    v
                };
                let mut f: Vec<Value> = Vec::new();
                let row = if over { first.sel.as_ref().or(first.idle.as_ref()) } else { first.idle.as_ref() };
                if let Some(a) = row {
                    f.push(json!({ "row": place(self.image(id, a, 1), a.x, a.y) }));
                }
                if let (true, Some(a)) = (over, &first.hand) {
                    f.push(json!({ "hand": place(self.image(id, a, 3), a.x, a.y) }));
                }
                if let (Some(p), Some(pic)) = (&first.icon, self.icons.values().next()) {
                    f.push(json!({ "icon": {
                        "type": "image", "size": self.decoded[pic].size(), "layer": 4,
                        "anchor_from": "top_left", "anchor_to": "top_left", "offset": [p.x - first.x, p.y - first.y],
                        "bindings": [
                            { "binding_name": "#form_button_texture", "binding_name_override": "#texture", "binding_type": "collection", "binding_collection_name": "form_buttons" },
                            { "binding_name": "#form_button_texture_file_system", "binding_name_override": "#texture_file_system", "binding_type": "collection", "binding_collection_name": "form_buttons" },
                            { "binding_type": "view", "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))", "target_property_name": "#visible" }
                        ]
                    } }));
                }
                let mut t = Self::label(&first.text, 1, 10, 5, "#form_button_text");
                let at = t["offset"].clone();
                t = place(t, at[0].as_i64().unwrap_or(0) as i32, at[1].as_i64().unwrap_or(0) as i32);
                t["color"] = json!(color);
                t["bindings"] = json!([{ "binding_type": "collection", "binding_name": "#form_button_text", "binding_collection_name": "form_buttons" }]);
                f.push(json!({ "text": t }));
                face.push(json!({ state: { "type": "panel", "size": ["100%", "100%"], "controls": f } }));
            }
        }
        for (i, a) in self.front.iter().enumerate() {
            c.push(json!({ format!("front_{}", i): self.image(id, a, 70 + i as i32) }));
        }
        let panel = json!({
            "type": "panel", "size": ["100%", "100%"],
            "controls": [{ "layout": {
                "type": "panel", "size": ["100%", "100%"],
                "bindings": [
                    { "binding_name": "#title_text" },
                    { "binding_type": "view", "source_property_name": format!("(not ((#title_text - 'kzdlg|{:02}|L') = #title_text))", index), "target_property_name": "#visible" }
                ],
                "controls": c
            } }]
        });
        let btn = json!({
            "type": "panel",
            "size": if across { json!([ch.step, ch.h]) } else { json!([ch.w, ch.step]) },
            "controls": [{ "btn@common.button": {
                "size": [ch.w, ch.h], "anchor_from": "top_left", "anchor_to": "top_left",
                "$pressed_button_name": "button.form_button_click",
                "default_control": "def_face", "hover_control": "hov_face", "pressed_control": "prs_face",
                "bindings": [{ "binding_type": "collection_details", "binding_collection_name": "form_buttons" }],
                "controls": face
            } }]
        });
        (panel, btn)
    }
}

/// Java's text shader drops faint pixels, so the backdrop is dotted there; Bedrock gets the plain gradient.
fn smooth_rows(img: &image::RgbaImage) -> image::RgbaImage {
    let mut out = img.clone();
    for y in 0..img.height() {
        let (mut sum, mut color) = (0u32, [0u8; 3]);
        for x in 0..img.width() {
            let p = img.get_pixel(x, y).0;
            sum += p[3] as u32;
            if p[3] > 0 {
                color = [p[0], p[1], p[2]];
            }
        }
        let a = (sum as f32 / img.width() as f32).round() as u8;
        for x in 0..img.width() {
            out.put_pixel(x, y, image::Rgba([color[0], color[1], color[2], a]));
        }
    }
    out
}

/// The font of one dialogue while its glyphs are handed out.
struct JavaFont<'a> {
    build: &'a LayoutBuild,
    ns: &'a str,
    id: &'a str,
    next: u32,
    providers: Vec<Value>,
    pack: &'a mut IndexMap<String, Vec<u8>>,
}

impl JavaFont<'_> {
    fn all(&mut self, list: &[At]) -> Result<Vec<String>, String> {
        list.iter().map(|a| self.glyphs(&a.pic, a.x, a.y)).collect()
    }

    /// `"e200 -112 129; e201 16 97"`: the glyphs of a picture with its top left corner at (x, y). Minecraft takes glyphs
    /// up to 256 px and none that stands higher than it is tall, so pictures are cut and get empty rows below.
    fn glyphs(&mut self, pic: &str, x: i32, y: i32) -> Result<String, String> {
        let build = self.build;
        let Pic { img, s } = &build.decoded[pic];
        let mut out = Vec::new();
        let gui = if *s > 1.0 { SHARP_TILE } else { TILE };
        let tile = (gui as f64 * s) as u32;
        for (row, ty) in (0..img.height()).step_by(tile as usize).enumerate() {
            for (col, tx) in (0..img.width()).step_by(tile as usize).enumerate() {
                let (w, h) = (tile.min(img.width() - tx), tile.min(img.height() - ty));
                let used = (0..w).rev().find(|cx| (0..h).any(|cy| img.get_pixel(tx + cx, ty + cy)[3] != 0));
                let Some(used) = used else { continue };
                let left = x + (col as u32 * gui) as i32;
                let ascent = ACTIONBAR_TOP - (y + (row as u32 * gui) as i32);
                // whole GUI pixels, and an even number so that one and a half pixels each still add up
                let tall = (h as f64 / s).ceil() as i32;
                let height = if *s > 1.0 { (ascent.max(tall) as u32).div_ceil(2) * 2 } else if ascent <= tall { h } else { (ascent as u32).div_ceil(16) * 16 };
                let pixels = (height as f64 * s) as u32;
                if pixels > 256 {
                    return Err(format!("\"{}\": a picture is too high up on the screen for Java (at most 320 px above the bottom).", self.id));
                }
                let file = format!("dialogue/lay_{}/{}_{}_{}_{}.png", self.id, pic, col, row, height);
                let path = format!("assets/{}/textures/{}", self.ns, file);
                if !self.pack.contains_key(&path) {
                    let mut cell = RgbaImage::new(w, pixels);
                    image::imageops::replace(&mut cell, &image::imageops::crop_imm(img, tx, ty, w, h).to_image(), 0, 0);
                    self.pack.insert(path, super::dialogue::encode_png(&cell)?);
                }
                let ch = char::from_u32(self.next).filter(|_| self.next < 0xF900).ok_or("Too many pictures in one dialogue")?;
                self.providers.push(json!({ "type": "bitmap", "file": format!("{}:{}", self.ns, file), "ascent": ascent, "height": height, "chars": [ch.to_string()] }));
                // the advance the game works out: the used width in GUI pixels, rounded, and one more
                out.push(format!("{:x} {} {}", self.next, left, (0.5 + (used + 1) as f64 / s) as i32 + 1));
                self.next += 1;
            }
        }
        Ok(out.join("; "))
    }

    /// One glyph, next to itself ten times: 1280 GUI px, wider than the screen at every usual GUI scale
    fn shade(&mut self, s: &Shade) -> Result<String, String> {
        let build = self.build;
        let img = &build.decoded[&s.pic].img;
        let (w, h) = (img.width() as i32, img.height() as i32);
        if w > 256 || h > 256 {
            return Err(format!("\"{}\": the backdrop is larger than 256 px.", self.id));
        }
        let file = format!("dialogue/lay_{}/{}.png", self.id, s.pic);
        self.pack.insert(format!("assets/{}/textures/{}", self.ns, file), super::dialogue::encode_png(img)?);
        let ch = char::from_u32(self.next).ok_or("Too many pictures in one dialogue")?;
        self.providers.push(json!({ "type": "bitmap", "file": format!("{}:{}", self.ns, file), "ascent": h + ACTIONBAR_TOP, "height": h, "chars": [ch.to_string()] }));
        let out: Vec<String> = (0..10).map(|i| format!("{:x} {} {}", self.next, (i - 5) * w, w + 1)).collect();
        self.next += 1;
        Ok(out.join("; "))
    }

    /// The text font whose capital letters start at `y`; shared by every dialogue of the namespace.
    fn text(&mut self, y: i32) -> Result<String, String> {
        let ascent = ACTIONBAR_TOP - y;
        let cell = [8u32, 64, 128, 256].into_iter().find(|c| ascent <= *c as i32)
            .ok_or_else(|| format!("\"{}\": a text is too high up on the screen for Java (at most 320 px above the bottom).", self.id))?;
        let thai = !self.build.thai.is_empty();
        let name = format!("{}_{}{}", if thai { "lt" } else { "ln" }, if ascent < 0 { "m" } else { "" }, ascent.abs());
        let path = format!("assets/{}/font/{}.json", self.ns, name);
        if !self.pack.contains_key(&path) {
            let sheet = match cell { 8 => "ascii.png".to_string(), 64 => "ascii_tall.png".to_string(), c => format!("ascii_{}.png", c) };
            if cell > 64 {
                self.pack.insert(format!("assets/{}/textures/dialogue/{}", self.ns, sheet), super::dialogue::build_java_ascii_cells(cell)?);
            }
            let mut v = super::dialogue::build_java_sheet_font_json(self.ns, &sheet, ascent, cell as i32);
            if thai {
                self.pack.insert(format!("assets/{}/font/thai_noto.ttf", self.ns), THAI_TTF.to_vec());
                // letters and marks on the line; tone marks that stand on another mark 2 px higher (KaizerCore: ThaiText)
                let ttf = |up: i32| json!({
                    "type": "ttf", "file": format!("{}:thai_noto.ttf", self.ns), "shift": [0, 7 - ascent - up], "size": 9, "oversample": 4, "skip": " \u{a0}"
                });
                if let Some(p) = v["providers"].as_array_mut() {
                    p.insert(1, ttf(0));
                    // the font also has Latin letters: ours stay in front of it
                    p.swap(1, 2);
                }
                self.pack.insert(
                    format!("assets/{}/font/{}_up.json", self.ns, name),
                    serde_json::to_vec_pretty(&json!({ "providers": [super::dialogue::build_java_space_provider(), ttf(2)] })).map_err(|e| e.to_string())?,
                );
            }
            self.pack.insert(path, serde_json::to_vec_pretty(&v).map_err(|e| e.to_string())?);
        }
        Ok(format!("{}:{}", self.ns, name))
    }
}

/// `#RRGGBB` as JSON UI colour, white when it is not one.
pub fn ui_color(hex: &str) -> [f64; 3] {
    let h = hex.trim().trim_start_matches('#');
    match u32::from_str_radix(h, 16) {
        Ok(v) if h.len() == 6 => [16, 8, 0].map(|s| ((v >> s & 255) as f64 / 255.0 * 1000.0).round() / 1000.0),
        _ => [1.0, 1.0, 1.0],
    }
}
