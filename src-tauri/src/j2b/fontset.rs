//! Java font loader and line layout: what a font id draws for every character, and where a run of
//! characters ends up, the way the Java client lays out a centred, wrapped text block.
//!
//! Java twin: `plugins/KaizerConverter/.../j2b/PackFonts.java`.

use crate::j2b::types::split_ns;
use crate::j2b::vfs::PackVfs;
use image::{imageops, RgbaImage};
use serde_json::Value;
use std::collections::{BTreeMap, BTreeSet, HashMap};
use std::rc::Rc;

/// A picture a character draws. `w`/`h` in GUI px; its top is at `line top + 7 - ascent`.
#[derive(Debug, Clone)]
pub struct Pic {
    pub cell: Rc<RgbaImage>,
    pub w: f64,
    pub h: i32,
    pub ascent: i32,
}

#[derive(Debug, Clone)]
pub struct Glyph {
    pub advance: f64,
    pub pic: Option<Pic>,
    /// A letter of a text font (drawn as live text on Bedrock), not a picture
    pub text: bool,
    pub h: i32,
    pub ascent: i32,
}

pub type Font = BTreeMap<u32, Glyph>;

pub struct FontSet<'a> {
    vfs: &'a PackVfs,
    cache: HashMap<String, Rc<Font>>,
}

/// Sheets with this many characters hold letters; smaller ones hold icons
const TEXT_SHEET_MIN: usize = 40;

pub fn norm_font_id(id: &str) -> String {
    let (ns, p) = split_ns(id);
    format!("{}:{}", ns, p)
}

/// Every font id the pack defines (`assets/<ns>/font/**.json`).
pub fn pack_font_ids(vfs: &PackVfs) -> BTreeSet<String> {
    let mut out = BTreeSet::new();
    for (path, _) in vfs.iter() {
        let low = path.to_ascii_lowercase();
        let Some(i) = low.find("assets/") else { continue };
        let Some((ns, rest)) = low[i + 7..].split_once('/') else { continue };
        if let Some(p) = rest.strip_prefix("font/").and_then(|p| p.strip_suffix(".json")) {
            out.insert(format!("{}:{}", ns, p));
        }
    }
    out
}

impl<'a> FontSet<'a> {
    pub fn new(vfs: &'a PackVfs) -> Self {
        Self { vfs, cache: HashMap::new() }
    }

    pub fn font(&mut self, id: &str) -> Rc<Font> {
        let id = norm_font_id(id);
        if let Some(f) = self.cache.get(&id) {
            return f.clone();
        }
        let mut out = Font::new();
        self.collect(&id, &mut out, 0);
        let rc = Rc::new(out);
        self.cache.insert(id, rc.clone());
        rc
    }

    fn collect(&mut self, id: &str, out: &mut Font, depth: u8) {
        if depth > 6 {
            return;
        }
        let (ns, p) = split_ns(id);
        let Some(doc) = self.vfs.json(&format!("assets/{}/font/{}.json", ns, p)) else { return };
        for prov in doc.get("providers").and_then(|v| v.as_array()).unwrap_or(&Vec::new()) {
            let ty = prov.get("type").and_then(|v| v.as_str()).unwrap_or("");
            match ty.trim_start_matches("minecraft:") {
                // the first provider that has a character wins
                "space" => {
                    for (k, v) in prov.get("advances").and_then(|v| v.as_object()).into_iter().flatten() {
                        let mut it = k.chars();
                        if let (Some(c), None, Some(a)) = (it.next(), it.next(), v.as_f64()) {
                            out.entry(c as u32).or_insert(Glyph { advance: a, pic: None, text: false, h: 8, ascent: 7 });
                        }
                    }
                }
                "bitmap" => self.bitmap(prov, out),
                "reference" => {
                    if let Some(r) = prov.get("id").and_then(|v| v.as_str()) {
                        let r = r.to_string();
                        self.collect(&r, out, depth + 1);
                    }
                }
                _ => {}
            }
        }
    }

    fn bitmap(&self, prov: &Value, out: &mut Font) {
        let Some(file) = prov.get("file").and_then(|v| v.as_str()) else { return };
        let rows: Vec<Vec<char>> = prov
            .get("chars")
            .and_then(|v| v.as_array())
            .map(|a| a.iter().filter_map(|r| r.as_str().map(|s| s.chars().collect())).collect())
            .unwrap_or_default();
        let cols = rows.iter().map(|r| r.len()).max().unwrap_or(0) as u32;
        if cols == 0 {
            return;
        }
        let Some((_, png)) = self.vfs.get_texture(file.strip_suffix(".png").unwrap_or(file)) else { return };
        let Ok(img) = image::load_from_memory(png) else { return };
        let img = img.to_rgba8();
        let (cw, ch) = (img.width() / cols, img.height() / rows.len() as u32);
        if cw == 0 || ch == 0 {
            return;
        }
        let height = prov.get("height").and_then(|v| v.as_i64()).unwrap_or(8) as i32;
        let ascent = prov.get("ascent").and_then(|v| v.as_i64()).unwrap_or(7) as i32;
        let letters = rows.iter().flatten().filter(|c| **c != '\0').count() >= TEXT_SHEET_MIN;
        let scale = height as f64 / ch as f64;
        for (ri, row) in rows.iter().enumerate() {
            for (ci, &c) in row.iter().enumerate() {
                if c == '\0' || out.contains_key(&(c as u32)) {
                    continue;
                }
                let cell = imageops::crop_imm(&img, ci as u32 * cw, ri as u32 * ch, cw, ch).to_image();
                let used = (0..cw).rev().find(|&x| (0..ch).any(|y| cell.get_pixel(x, y)[3] != 0)).map(|x| x + 1).unwrap_or(0);
                let advance = (0.5 + used as f64 * scale).floor() + 1.0;
                let text = letters && (c as u32) < 0x2E80;
                let pic = (used > 0 && !text && height > 0).then(|| Pic { cell: Rc::new(cell), w: cw as f64 * scale, h: height, ascent });
                out.insert(c as u32, Glyph { advance, pic, text, h: height, ascent });
            }
        }
    }
}

/// Width of a character of the game's own font (used when a font has no glyph for it).
pub fn vanilla_advance(c: char) -> f64 {
    match c {
        '\u{200c}' => 0.0,
        'i' | '!' | ',' | '.' | ':' | ';' | '|' | '\'' => 2.0,
        'l' | '`' => 3.0,
        ' ' | 'I' | 't' | '[' | ']' | '"' => 4.0,
        'f' | 'k' | '<' | '>' | '(' | ')' | '{' | '}' | '*' => 5.0,
        '@' | '~' => 7.0,
        _ => 6.0,
    }
}

/// One character to place: its code point, the font it is drawn with and the run it came from.
#[derive(Debug, Clone)]
pub struct Cell {
    pub ch: char,
    pub font: Rc<Font>,
    pub run: usize,
}

impl Cell {
    pub fn glyph(&self) -> Option<&Glyph> {
        self.font.get(&(self.ch as u32))
    }
    pub fn advance(&self) -> f64 {
        self.glyph().map(|g| g.advance).unwrap_or_else(|| vanilla_advance(self.ch))
    }
}

#[derive(Debug, Clone)]
pub struct Placed {
    pub cell: usize,
    pub line: usize,
    pub x: f64,
}

/// Wraps at `max_width` like the client (at the last space, else in the middle of a word) and centres every
/// line in a block that is `max_width` wide. Returns the placed cells and the number of lines.
pub fn layout_centered(cells: &[Cell], max_width: i32) -> (Vec<Placed>, usize) {
    let mut lines: Vec<(usize, usize)> = Vec::new();
    let mut start = 0usize;
    while start <= cells.len() {
        let (mut w, mut last_space, mut any) = (0.0f64, None::<usize>, false);
        let mut end = cells.len();
        let mut next = cells.len() + 1;
        for (i, c) in cells.iter().enumerate().skip(start) {
            if c.ch == '\n' {
                end = i;
                next = i + 1;
                break;
            }
            if c.ch == ' ' {
                last_space = Some(i);
            }
            let a = c.advance();
            w += a;
            if any && w > max_width as f64 {
                end = last_space.unwrap_or(i);
                next = if last_space.is_some() { end + 1 } else { end };
                break;
            }
            any |= a != 0.0;
        }
        lines.push((start, end));
        start = next;
    }
    let mut out = Vec::with_capacity(cells.len());
    for (li, &(a, b)) in lines.iter().enumerate() {
        let total: f64 = cells[a..b].iter().map(|c| c.advance()).sum();
        let mut x = (max_width / 2 - total.ceil() as i32 / 2) as f64;
        for (i, c) in cells.iter().enumerate().take(b).skip(a) {
            out.push(Placed { cell: i, line: li, x });
            x += c.advance();
        }
    }
    (out, lines.len())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn font(adv: &[(char, f64)]) -> Rc<Font> {
        Rc::new(adv.iter().map(|&(c, a)| (c as u32, Glyph { advance: a, pic: None, text: false, h: 8, ascent: 7 })).collect())
    }

    #[test]
    fn wraps_and_centres_like_the_client() {
        let f = font(&[('a', 30.0), ('b', 8.0), (' ', 4.0)]);
        let cells: Vec<Cell> = "aaaab aab".chars().map(|ch| Cell { ch, font: f.clone(), run: 0 }).collect();
        let (p, lines) = layout_centered(&cells, 100);
        // no space yet: breaks before the glyph that does not fit; later at the space
        assert_eq!(lines, 3);
        assert_eq!((p[0].line, p[0].x), (0, 5.0));
        assert_eq!((p[3].line, p[3].x), (1, 31.0));
        assert_eq!((p[5].line, p[5].x), (2, 16.0));
    }
}
