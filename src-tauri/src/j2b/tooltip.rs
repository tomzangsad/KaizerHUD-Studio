//! Custom item tooltips: Java "font-art" tooltips (MMOItems / ItemsAdder / Nexo / Oraxen packs that draw
//! a framed card by putting wide bitmap glyphs at the start of the item name and every lore line)
//! rebuilt for Bedrock (Geyser) pixel-for-pixel.
//!
//! Java draws one art strip per line. Bedrock JSON UI cannot split `#hover_text` into lines, so KaizerCore
//! (`BedrockTooltipBridge`) rewrites items sent to Bedrock players: it removes the art/shift glyphs and puts an
//! invisible layout header (`§0§9§0§9` + 2 digit colour codes per row) at the start of the name. The UI reads the k-th row
//! code with byte slicing (`'%.Ns' * text`) and shows the matching pre-baked strip at the exact Java row.
//!
//! Every strip is baked onto one shared canvas (same size/offset for every row) so a row needs one image
//! control with a bound `#texture`. Controls per slot stay fixed (`rows + 7`) no matter how many items exist.

use crate::j2b::vfs::PackVfs;
use base64::Engine;
use image::{imageops, Rgba, RgbaImage};
use serde::{Deserialize, Serialize};
use serde_json::{json, Map, Value};
use std::collections::{BTreeMap, HashMap, HashSet};

/// Invisible header start written by KaizerCore. Geyser's item name/lore writer (`BedrockStyleWriter`) drops
/// every legacy code except Java colours `0-9 a-f` and `k l o r`, so the header uses DIGIT colour codes only:
/// the codes Geyser and the client put in front of it are letters (white `f`, rarity `b/d/e`, italic `o`,
/// reset `r`), which the decoder strips before reading the header at fixed byte offsets.
pub const SENTINEL: &str = "§0§9§0§9";
/// Invisible 9-slice `tooltip_style` marker (`§0§7§X§Y`, codes `01..99`) for live dynamic-text Bedrock frames.
pub const STYLE_SENTINEL: &str = "§0§7";
/// Invisible full-card PNG tooltip marker (`§0§8§X§Y`, codes `01..99`) for static RPG/Shop cards + icon flipbooks.
pub const CARD_SENTINEL: &str = "§0§8";
/// Invisible Mode C Dynamic RPG Stat Card marker (`§0§6§X§Y`, `00` = built-in dark gold frame, `01..99` = custom style).
pub const RPG_SENTINEL: &str = "§0§6";
const MAX_STYLES: usize = 99;
const MAX_CARDS: usize = 99;
const CARD_ANIM_FRAMES: u32 = 20;
const CARD_ANIM_FPS: u32 = 12;
const MOBILE_CARD_MAX_H: f32 = 200.0;
const SENTINEL_BYTES: usize = 12;
/// 2 digit codes (`§` + digit) per row = 6 UTF-8 bytes.
const ROW_BYTES: usize = 6;
/// Room for the client's own name prefix (italic + rarity colour) and Geyser's style codes. Only letter codes
/// may stand there (the decoder strips them); the window is wide so a longer run of them still finds the header.
const PREFIX_SLACK: usize = 96;
/// Every letter code that may precede the header (digits are the header itself).
const STRIP_CODES: &str = "abcdefghijklmnopqrstuvwxyz";
pub const TEX_DIR: &str = "textures/kz_tt";
pub const MANIFEST_PATH: &str = "kaizer_tooltips.json";
pub const UI_COMMON_PATH: &str = "ui/ui_common.json";
pub const UI_HUD_PATH: &str = "ui/hud_screen.json";
const HUD_OWNED_KEYS: &[&str] = &["item_name_text_root", "item_name_text"];
const MAX_PARTS: usize = 63;
pub const MAX_ROWS: u32 = 48;
/// Keys this module owns inside `ui/ui_common.json` (removed before a re-merge).
const OWNED_KEYS: &[&str] = &[
    "highlight_slot_panel",
    "selected_item_details",
    "item_panel_image",
    "kz_tt_root",
    "kz_tt_row",
    "kz_tt_text",
    "kz_tt_bg",
    "kz_tt_clip",
    "kz_tt_root_g",
    "kz_tt_row_g",
    "kz_tt_text_g",
    "kz_tt_bg_g",
    "kz_style_root",
    "kz_style_root_g",
    "kz_card_root",
    "kz_card_root_g",
    "kz_rpg_root",
    "kz_rpg_root_g",
];

// Java 1.20+ tooltip colours (`TooltipRenderUtil`): background 0xF0100010, frame gradient 0x505000FF -> 0x5028007F.
const JAVA_BG: [u8; 4] = [16, 0, 16, 240];
const JAVA_BORDER_TOP: [u8; 4] = [80, 0, 255, 80];
const JAVA_BORDER_BOTTOM: [u8; 4] = [40, 0, 127, 80];

/* ───────────────────────────── Config ───────────────────────────── */

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TooltipPartCfg {
    pub codepoint: u32,
    #[serde(default = "d_true")]
    pub enabled: bool,
    /// Java pen x where the art is drawn (relative to the tooltip text origin). `None` = auto from configs.
    #[serde(default)]
    pub glyph_x: Option<i32>,
    #[serde(default)]
    pub role: String,
}

/// User-designed 9-slice `tooltip_style` frame created in the KaizerStudio Tooltip Designer.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CustomStyleSpec {
    pub id: String,
    #[serde(default = "d_style_bg")]
    pub bg_hex: String,
    #[serde(default = "d_style_border")]
    pub border_hex: String,
    #[serde(default = "d_style_accent")]
    pub accent_hex: String,
    #[serde(default = "d_style_border_px")]
    pub border_px: u32,
    #[serde(default = "d_style_pad")]
    pub pad_x: u32,
    #[serde(default = "d_style_pad")]
    pub pad_y: u32,
    #[serde(default = "d_style_size")]
    pub width: u32,
    #[serde(default = "d_style_size")]
    pub height: u32,
    /// Optional uploaded custom PNG (base64 or data URL); if omitted, generated from colors above.
    #[serde(default)]
    pub png_b64: Option<String>,
}

/// Dynamic live text overlay drawn on top of a Full-Card PNG (Java bitmap font + Bedrock JSON UI label).
/// Supports `{key}` placeholders resolved via `/kcore tooltip`, MMOItems NBT, and PlaceholderAPI (`%...%`).
#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct CardOverlaySpec {
    pub template: String,
    #[serde(default)]
    pub defaults: BTreeMap<String, String>,
    #[serde(default)]
    pub x: i32,
    #[serde(default)]
    pub y: i32,
    #[serde(default)]
    pub width: u32,
    #[serde(default = "d_ov_scale")]
    pub scale: u8,
    #[serde(default = "d_ov_color")]
    pub color: String,
    #[serde(default)]
    pub bold: bool,
    #[serde(default)]
    pub align: String,
}

fn d_ov_scale() -> u8 { 1 }
fn d_ov_color() -> String { "#ffffff".into() }
fn d_card_res() -> u8 { 1 }

/// Single MMOItems ability entry (`ability1`, `ability2`, ...) exported under `base.ability:`.
#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct MmoAbilityExportSpec {
    #[serde(default)]
    pub ability_type: String,
    #[serde(default)]
    pub mode: String,
    #[serde(default)]
    pub cooldown: Option<f64>,
    #[serde(default)]
    pub mana: Option<f64>,
    #[serde(default)]
    pub damage: Option<f64>,
}

/// Optional RPG plugin custom item YAML definition exported alongside the tooltip bundle
/// (`MMOItems`, `MythicCrucible`, `ExecutableItems`, `EcoItems`, or `MyItems`).
#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct MmoItemExportSpec {
    #[serde(default)]
    pub enabled: bool,
    /// Target RPG item plugin: `"mmoitems"` (default), `"crucible"`, `"executableitems"`, `"ecoitems"`, `"myitems"`.
    #[serde(default)]
    pub plugin: String,
    #[serde(default)]
    pub item_type: String,
    #[serde(default)]
    pub item_id: String,
    #[serde(default)]
    pub tier: String,
    #[serde(default)]
    pub display_name: String,
    #[serde(default)]
    pub required_level: Option<u32>,
    #[serde(default)]
    pub attack_damage: Option<f64>,
    #[serde(default)]
    pub crit_chance: Option<f64>,
    #[serde(default)]
    pub attack_speed: Option<f64>,
    #[serde(default)]
    pub max_health: Option<f64>,
    #[serde(default)]
    pub lore: Vec<String>,
    #[serde(default)]
    pub abilities: Vec<MmoAbilityExportSpec>,
    #[serde(default)]
    pub ability_type: String,
    #[serde(default)]
    pub ability_mode: String,
    #[serde(default)]
    pub ability_cooldown: Option<f64>,
    #[serde(default)]
    pub ability_mana: Option<f64>,
    #[serde(default)]
    pub ability_damage: Option<f64>,
}

/// User-designed Full-Card PNG tooltip created in the KaizerStudio Tooltip Designer.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CustomCardSpec {
    pub id: String,
    #[serde(default)]
    pub font: String,
    /// Base64 PNG (or `data:image/png;base64,...`) rendered from the Designer canvas or imported.
    pub png_b64: String,
    /// Optional FX mode applied to `fx_rect`: `"none"|"shimmer"|"pulse"|"sparkle"|"hue"|"flicker"`.
    #[serde(default)]
    pub fx_mode: String,
    /// Optional icon bounding box `[x, y, w, h]` inside the card for automatic `alpha 240..254` animation baking.
    #[serde(default)]
    pub fx_rect: Option<[u32; 4]>,
    /// Optional Minecraft base material (e.g. `NETHERITE_SWORD`, `DIAMOND_HELMET`) used when exporting plugin item YAMLs.
    #[serde(default)]
    pub material: String,
    /// Optional Java `item_model` (e.g. `myns:starfall_sword`) bound to this card.
    #[serde(default)]
    pub item_model: String,
    /// Optional live dynamic text overlays drawn over blank slots on the card PNG.
    #[serde(default)]
    pub overlays: Vec<CardOverlaySpec>,
    /// Pixel density scale of `png_b64` (`1` = 1x native GUI pixels, `2` = 2x Retina/HD for crisp 64x64 custom icons).
    #[serde(default = "d_card_res")]
    pub res_scale: u8,
    /// Thai font of the card (`"noto"` or `"mitr"`), for live Thai text on Java. Needs its widths in `TooltipConfig::thai_advances`.
    #[serde(default)]
    pub thai_font: String,
    /// Optional MMOItems custom item YAML export config (`plugins/MMOItems/item/<type>.yml`).
    #[serde(default)]
    pub mmo_item: Option<MmoItemExportSpec>,
    /// Optional pre-rendered animation frames (base64 PNGs) when using animated imported style packs on outer/inner frames.
    #[serde(default)]
    pub anim_frames_b64: Vec<String>,
    /// Minecraft tick duration per animation frame (`frametime` from `.png.mcmeta`, default `2`).
    #[serde(default)]
    pub anim_frametime: u32,
}

/// Declarative rule serialized to `plugins/KaizerCore/tooltips.yml`.
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TooltipRuleSpec {
    pub name: String,
    #[serde(default)]
    pub mmoitems_tier: String,
    #[serde(default)]
    pub mmoitems_type: String,
    #[serde(default)]
    pub mmoitems_id: String,
    #[serde(default)]
    pub nbt_key: String,
    #[serde(default)]
    pub nbt_value: String,
    #[serde(default)]
    pub item_model: String,
    #[serde(default)]
    pub material: String,
    #[serde(default)]
    pub lore_contains: String,
    /// `"style"` (Mode A), `"card"` (Mode B), or `"rpg-card"` (Mode C).
    #[serde(default = "d_rule_mode")]
    pub output_mode: String,
    #[serde(default)]
    pub style: String,
    #[serde(default)]
    pub card: String,
    #[serde(default = "d_style_accent")]
    pub accent: String,
    #[serde(default = "d_stars")]
    pub stars: u8,
    #[serde(default)]
    pub stats: Vec<String>,
    #[serde(default)]
    pub badge_left: String,
    #[serde(default)]
    pub badge_right: String,
    #[serde(default = "d_true")]
    pub preserve_lore: bool,
    #[serde(default = "d_true")]
    pub apply_to_java: bool,
}

fn d_style_bg() -> String { "#14101C".into() }
fn d_style_border() -> String { "#3E2F54".into() }
fn d_style_accent() -> String { "#FFAA00".into() }
fn d_style_border_px() -> u32 { 4 }
fn d_style_pad() -> u32 { 8 }
fn d_style_size() -> u32 { 24 }
fn d_rule_mode() -> String { "style".into() }
fn d_stars() -> u8 { 5 }

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TooltipConfig {
    #[serde(default)]
    pub enabled: bool,
    /// Set once the user (or auto-detect) produced this config, so a re-scan does not override edits.
    #[serde(default)]
    pub initialized: bool,
    #[serde(default = "d_rows")]
    pub rows: u32,
    /// Bedrock label x (Java text start). `None` = most common Java text x found in the configs.
    #[serde(default)]
    pub text_x: Option<i32>,
    #[serde(default)]
    pub text_y: i32,
    /// Java tooltip line pitch (10) and the extra gap after the name line (2).
    #[serde(default = "d_line_height")]
    pub line_height: i32,
    #[serde(default = "d_gap")]
    pub first_line_gap: i32,
    /// Bedrock label `line_padding` (calibrate in game so Bedrock line pitch equals `line_height`).
    #[serde(default)]
    pub line_padding: f32,
    /// Bedrock width of a space, used by KaizerCore to re-create Java text indents.
    #[serde(default = "d_space")]
    pub space_width: i32,
    /// Java places the text origin at mouse + (12, -12).
    #[serde(default = "d_cursor")]
    pub cursor_offset: [i32; 2],
    #[serde(default = "d_true")]
    pub bake_shadow: bool,
    #[serde(default = "d_true")]
    pub java_background: bool,
    /// Also replace the touch / controller "selected item" details popup.
    #[serde(default = "d_true")]
    pub touch: bool,
    #[serde(default = "d_touch")]
    pub touch_offset: [i32; 2],
    #[serde(default)]
    pub parts: Vec<TooltipPartCfg>,
    /// In-game diagnostics: always show the card and print what Bedrock received (`§` removed so codes are visible).
    #[serde(default)]
    pub debug: bool,
    /// User-designed 9-slice `tooltip_style` frames from the Studio Designer.
    #[serde(default)]
    pub custom_styles: Vec<CustomStyleSpec>,
    /// User-designed Full-Card PNG tooltips from the Studio Designer.
    #[serde(default)]
    pub custom_cards: Vec<CustomCardSpec>,
    /// Declarative `plugins/KaizerCore/tooltips.yml` rules (MMOItems / MythicMobs / ItemsAdder / Vanilla).
    #[serde(default)]
    pub rules: Vec<TooltipRuleSpec>,
    /// Thai font -> text scale ("1", "2") -> widths of U+0E01..=U+0E5B in GUI pixels (`ui/js/tooltip_model.js`).
    #[serde(default)]
    pub thai_advances: BTreeMap<String, BTreeMap<String, Vec<f64>>>,
}

/// The fonts Tooltip Studio offers for Thai (SIL Open Font License, `res/fonts/OFL-*.txt`). Same files as in `ui/fonts`.
const THAI_TTF: &[(&str, &[u8])] = &[
    ("noto", include_bytes!("../../res/fonts/NotoSansThai-Regular.ttf")),
    ("mitr", include_bytes!("../../res/fonts/Mitr-Regular.ttf")),
];
/// Letters U+0E01..=U+0E5B
const THAI_LETTERS: usize = 91;

/// The Thai font for the live text of a card: only when the card has some and the widths came along.
fn live_thai_font<'a>(cfg: &TooltipConfig, card: &'a BakedTooltipCard) -> Option<&'a str> {
    let font = card.thai_font.as_str();
    let widths = cfg.thai_advances.get(font)?;
    let complete = ["1", "2"].iter().all(|s| widths.get(*s).map_or(false, |w| w.len() == THAI_LETTERS));
    (complete && !card.overlays.is_empty() && THAI_TTF.iter().any(|(n, _)| *n == font)).then_some(font)
}

fn d_true() -> bool {
    true
}
fn d_rows() -> u32 {
    24
}
fn d_line_height() -> i32 {
    10
}
fn d_gap() -> i32 {
    2
}
fn d_space() -> i32 {
    4
}
fn d_cursor() -> [i32; 2] {
    [12, -12]
}
fn d_touch() -> [i32; 2] {
    [-84, -150]
}

impl Default for TooltipConfig {
    fn default() -> Self {
        Self {
            enabled: false,
            initialized: false,
            rows: d_rows(),
            text_x: None,
            text_y: 0,
            line_height: d_line_height(),
            first_line_gap: d_gap(),
            line_padding: 0.0,
            space_width: d_space(),
            cursor_offset: d_cursor(),
            bake_shadow: true,
            java_background: true,
            touch: true,
            touch_offset: d_touch(),
            parts: Vec::new(),
            debug: false,
            custom_styles: Vec::new(),
            custom_cards: Vec::new(),
            rules: Vec::new(),
            thai_advances: BTreeMap::new(),
        }
    }
}

/* ───────────────────────────── Java font model ───────────────────────────── */

#[derive(Debug, Clone)]
pub struct FontGlyph {
    pub codepoint: u32,
    pub name: String,
    pub source: String,
    pub height: i32,
    pub ascent: i32,
    pub cell: RgbaImage,
    pub advance: i32,
}

impl FontGlyph {
    /// On-screen width in Java GUI pixels (`cellWidth * height / cellHeight`).
    pub fn scaled_width(&self) -> i32 {
        let (w, h) = self.cell.dimensions();
        ((w as f64) * (self.height as f64) / (h.max(1) as f64)).round() as i32
    }

    /// Glyph top relative to the line top (Java baseline sits 7px below the line top).
    pub fn top(&self) -> i32 {
        7 - self.ascent
    }

    pub fn is_shift(&self) -> bool {
        self.ascent <= -1000 || self.cell.pixels().all(|p| p[3] == 0)
    }
}

/// Java `BitmapProvider` advance: `(int)(0.5 + actualWidth * height / cellHeight) + 1`.
pub fn java_advance(cell: &RgbaImage, height: i32) -> i32 {
    let (w, h) = cell.dimensions();
    let mut actual = 0u32;
    'cols: for x in (0..w).rev() {
        for y in 0..h {
            if cell.get_pixel(x, y)[3] != 0 {
                actual = x + 1;
                break 'cols;
            }
        }
    }
    let f = height as f32 / h.max(1) as f32;
    (0.5 + (actual as f32 * f) as f64) as i32 + 1
}

/// Last two path segments (`mythic/tooltip_top`) so per-rarity parts with the same file name stay distinct.
fn file_stem(r: &str) -> String {
    let segs: Vec<&str> = r.split(['/', ':']).filter(|s| !s.is_empty()).collect();
    segs[segs.len().saturating_sub(2)..].join("/")
}

/// Collect single-character bitmap glyphs (art) and offscreen shift glyphs of the Java default font from
/// `assets/*/font/*.json` plus ItemsAdder `font_images:` configs (plugin folders without a generated pack).
pub fn scan_fonts(vfs: &PackVfs, yamls: &[(String, String)]) -> BTreeMap<u32, FontGlyph> {
    let mut out: BTreeMap<u32, FontGlyph> = BTreeMap::new();
    let mut fonts: Vec<(&str, &[u8])> = vfs
        .iter()
        .filter(|(p, _)| {
            let l = p.to_ascii_lowercase();
            l.ends_with(".json") && l.contains("/font/")
        })
        .collect();
    // `minecraft:default` (where lore text resolves) wins over any other font namespace.
    fonts.sort_by_key(|(p, _)| !p.to_ascii_lowercase().ends_with("minecraft/font/default.json"));

    for (path, bytes) in fonts {
        let Ok(raw) = std::str::from_utf8(bytes) else {
            continue;
        };
        if !raw.contains("bitmap") {
            continue;
        }
        let Ok(val) = serde_json::from_str::<Value>(raw.trim_start_matches('\u{feff}')) else {
            continue;
        };
        let Some(providers) = val.get("providers").and_then(|v| v.as_array()) else {
            continue;
        };
        for prov in providers {
            if prov.get("type").and_then(|v| v.as_str()) != Some("bitmap") {
                continue;
            }
            let Some(file) = prov.get("file").and_then(|v| v.as_str()) else {
                continue;
            };
            let rows: Vec<Vec<char>> = prov
                .get("chars")
                .and_then(|v| v.as_array())
                .map(|a| a.iter().filter_map(|r| r.as_str().map(|s| s.chars().collect())).collect())
                .unwrap_or_default();
            if rows.is_empty() {
                continue;
            }
            let height = prov.get("height").and_then(|v| v.as_i64()).unwrap_or(8) as i32;
            let ascent = prov.get("ascent").and_then(|v| v.as_i64()).unwrap_or(7) as i32;
            let real = rows.iter().flatten().filter(|c| **c != '\0' && **c != ' ').count();
            // Single-char art providers and offscreen shift grids only (skips text/emoji sheets cheaply).
            if real != 1 && ascent > -1000 {
                continue;
            }
            let tex = file.strip_suffix(".png").unwrap_or(file);
            let Some((_, png)) = vfs.get_texture(tex) else {
                continue;
            };
            let Ok(img) = image::load_from_memory(png) else {
                continue;
            };
            let img = img.to_rgba8();
            let cols = rows.iter().map(|r| r.len()).max().unwrap_or(1).max(1) as u32;
            let (cw, ch) = (img.width() / cols, img.height() / rows.len() as u32);
            if cw == 0 || ch == 0 {
                continue;
            }
            for (ri, row) in rows.iter().enumerate() {
                for (ci, &c) in row.iter().enumerate() {
                    if c == '\0' || c == ' ' {
                        continue;
                    }
                    let cell = imageops::crop_imm(&img, ci as u32 * cw, ri as u32 * ch, cw, ch).to_image();
                    let advance = java_advance(&cell, height);
                    out.entry(c as u32).or_insert(FontGlyph {
                        codepoint: c as u32,
                        name: file_stem(tex),
                        source: format!("{} ({})", tex, path),
                        height,
                        ascent,
                        cell,
                        advance,
                    });
                }
            }
        }
    }

    for (path, text) in yamls {
        if !text.contains("font_images") {
            continue;
        }
        let Ok(doc) = serde_yaml::from_str::<serde_yaml::Value>(text) else {
            continue;
        };
        let ns = doc
            .get("info")
            .and_then(|i| i.get("namespace"))
            .and_then(|v| v.as_str())
            .unwrap_or("minecraft")
            .to_string();
        let Some(images) = doc.get("font_images").and_then(|v| v.as_mapping()) else {
            continue;
        };
        for (key, entry) in images {
            let Some(sym) = entry.get("symbol").and_then(|v| v.as_str()).and_then(|s| s.chars().next()) else {
                continue;
            };
            let Some(p) = entry.get("path").and_then(|v| v.as_str()) else {
                continue;
            };
            let p = p.strip_suffix(".png").unwrap_or(p);
            let tex = if p.contains(':') { p.to_string() } else { format!("{}:{}", ns, p) };
            let Some((_, png)) = vfs.get_texture(&tex) else {
                continue;
            };
            let Ok(img) = image::load_from_memory(png) else {
                continue;
            };
            let cell = img.to_rgba8();
            let height = entry.get("scale_ratio").and_then(|v| v.as_i64()).unwrap_or(16) as i32;
            let ascent = entry.get("y_position").and_then(|v| v.as_i64()).unwrap_or(8) as i32;
            let advance = java_advance(&cell, height);
            out.entry(sym as u32).or_insert(FontGlyph {
                codepoint: sym as u32,
                name: key.as_str().map(str::to_string).unwrap_or_else(|| file_stem(&tex)),
                source: format!("{} ({})", tex, path),
                height,
                ascent,
                cell,
                advance,
            });
        }
    }
    out
}

pub fn is_part_candidate(g: &FontGlyph) -> bool {
    if g.is_shift() {
        return false;
    }
    let w = g.scaled_width();
    let named = format!("{} {}", g.name, g.source).to_ascii_lowercase().contains("tooltip");
    (named && w >= 48 && g.height <= 64) || (w >= 120 && g.height <= 40)
}

pub fn guess_role(name: &str) -> String {
    let l = name.to_ascii_lowercase();
    if l.contains("top") || l.contains("header") {
        "top"
    } else if l.contains("bottom") || l.contains("footer") {
        "bottom"
    } else if l.contains("middle") || l.contains("mid") || l.contains("body") {
        "middle"
    } else {
        "section"
    }
    .into()
}

/* ───────────────────────────── Java line layout ───────────────────────────── */

/// Advance lookup for everything KaizerCore removes from a tooltip line.
pub struct StripTable {
    pub parts: HashMap<u32, i32>,
    pub strip: HashMap<u32, i32>,
}

impl StripTable {
    pub fn build(cfg: &TooltipConfig, fonts: &BTreeMap<u32, FontGlyph>, space: &HashMap<char, i32>) -> Self {
        let mut parts = HashMap::new();
        for p in cfg.parts.iter().filter(|p| p.enabled) {
            if let Some(g) = fonts.get(&p.codepoint) {
                parts.insert(p.codepoint, g.advance);
            }
        }
        let mut strip = HashMap::new();
        for g in fonts.values().filter(|g| g.is_shift()) {
            strip.insert(g.codepoint, g.advance);
        }
        for (&c, &a) in space {
            if c != ' ' {
                strip.insert(c as u32, a);
            }
        }
        for p in cfg.parts.iter().filter(|p| !p.enabled) {
            strip.remove(&p.codepoint);
        }
        Self { parts, strip }
    }

    fn advance(&self, cp: u32) -> Option<i32> {
        self.parts.get(&cp).or_else(|| self.strip.get(&cp)).copied()
    }
}

#[derive(Debug, Clone, Default, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct LineLayout {
    pub part: Option<u32>,
    pub glyph_x: Option<i32>,
    /// Java x where the visible text starts (`None` for art-only lines).
    pub text_x: Option<i32>,
    /// The line without art / shift glyphs and without the leading spaces (colour codes kept).
    pub text: String,
}

/// Length of a legacy formatting token starting at `i` (`&a`, `§l`, `&#RRGGBB`, `<#hex>`, `<gradient:..>`).
fn format_token_len(chars: &[char], i: usize) -> usize {
    let c = chars[i];
    if (c == '&' || c == '§') && i + 1 < chars.len() {
        let n = chars[i + 1];
        if n == '#' && i + 8 <= chars.len() && chars[i + 2..i + 8].iter().all(|h| h.is_ascii_hexdigit()) {
            return 8;
        }
        if n.is_ascii_alphanumeric() {
            return 2;
        }
    }
    if c == '<' {
        if let Some(end) = chars[i..].iter().take(64).position(|&x| x == '>') {
            let inner: String = chars[i + 1..i + end].iter().collect();
            let low = inner.to_ascii_lowercase();
            let tag = low.trim_start_matches('/');
            if tag.starts_with('#')
                || ["gradient", "color", "c:", "bold", "b>", "italic", "i>", "reset", "r>", "rainbow", "shadow"]
                    .iter()
                    .any(|t| tag.starts_with(t.trim_end_matches('>')))
            {
                return end + 1;
            }
        }
    }
    0
}

/// Simulate the Java pen over the line prefix (art glyph, shifts, spaces) exactly like KaizerCore does.
pub fn layout_line(line: &str, table: &StripTable) -> LineLayout {
    let chars: Vec<char> = line.chars().collect();
    let mut out = LineLayout::default();
    let mut pen = 0i32;
    let mut text = String::new();
    let mut i = 0;
    let mut in_prefix = true;
    while i < chars.len() {
        let fmt = format_token_len(&chars, i);
        if fmt > 0 {
            text.extend(&chars[i..i + fmt]);
            i += fmt;
            continue;
        }
        let c = chars[i];
        let cp = c as u32;
        if in_prefix {
            if table.parts.contains_key(&cp) {
                if out.part.is_none() {
                    out.part = Some(cp);
                    out.glyph_x = Some(pen);
                }
                pen += table.advance(cp).unwrap_or(0);
            } else if let Some(a) = table.strip.get(&cp) {
                pen += a;
            } else if c == ' ' {
                pen += 4;
            } else {
                in_prefix = false;
                out.text_x = Some(pen);
                text.push(c);
            }
        } else if table.advance(cp).is_none() {
            text.push(c);
        }
        i += 1;
    }
    out.text = text;
    out
}

/* ───────────────────────────── Samples from plugin configs ───────────────────────────── */

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct TooltipSample {
    pub id: String,
    pub source: String,
    pub lines: Vec<String>,
}

/// Find `name` + `lore` item definitions (MMOItems `base:`, ItemsAdder `display_name`/`lore`, Nexo/Oraxen
/// `itemname`/`lore`) that use tooltip art glyphs.
pub fn collect_samples(yamls: &[(String, String)], parts: &HashSet<u32>, limit: usize) -> Vec<TooltipSample> {
    fn has_part(s: &str, parts: &HashSet<u32>) -> bool {
        s.chars().any(|c| parts.contains(&(c as u32)))
    }
    fn walk(v: &serde_yaml::Value, key: &str, src: &str, parts: &HashSet<u32>, out: &mut Vec<TooltipSample>, limit: usize) {
        if out.len() >= limit {
            return;
        }
        let Some(map) = v.as_mapping() else {
            return;
        };
        let name = ["name", "display_name", "itemname", "displayname"]
            .iter()
            .find_map(|k| map.get(serde_yaml::Value::String((*k).into())).and_then(|x| x.as_str()));
        let lore: Vec<String> = map
            .get(serde_yaml::Value::String("lore".into()))
            .and_then(|x| x.as_sequence())
            .map(|s| s.iter().filter_map(|l| l.as_str().map(str::to_string)).collect())
            .unwrap_or_default();
        if let Some(n) = name {
            if has_part(n, parts) || lore.iter().any(|l| has_part(l, parts)) {
                let mut lines = vec![n.to_string()];
                lines.extend(lore);
                out.push(TooltipSample { id: key.to_string(), source: src.to_string(), lines });
                return;
            }
        }
        for (k, child) in map {
            let k = k.as_str().unwrap_or("");
            let next = if k == "base" || k.is_empty() { key } else { k };
            walk(child, next, src, parts, out, limit);
        }
    }
    let mut out = Vec::new();
    if parts.is_empty() {
        return out;
    }
    for (path, text) in yamls {
        if !text.chars().any(|c| parts.contains(&(c as u32))) {
            continue;
        }
        if let Ok(doc) = serde_yaml::from_str::<serde_yaml::Value>(text) {
            walk(&doc, "", path, parts, &mut out, limit);
        }
        if out.len() >= limit {
            break;
        }
    }
    out
}

fn mode<I: Iterator<Item = i32>>(it: I) -> Option<i32> {
    let mut counts: BTreeMap<i32, usize> = BTreeMap::new();
    for v in it {
        *counts.entry(v).or_default() += 1;
    }
    counts.into_iter().max_by_key(|(v, n)| (*n, -v.abs())).map(|(v, _)| v)
}

/// Per-part most common Java glyph x and the most common text x across all sample lines.
pub fn measure_samples(samples: &[TooltipSample], table: &StripTable) -> (HashMap<u32, i32>, Option<i32>) {
    let mut glyph_xs: HashMap<u32, Vec<i32>> = HashMap::new();
    let mut text_xs = Vec::new();
    for s in samples {
        for l in &s.lines {
            let lay = layout_line(l, table);
            if let (Some(cp), Some(x)) = (lay.part, lay.glyph_x) {
                glyph_xs.entry(cp).or_default().push(x);
                if let Some(tx) = lay.text_x {
                    text_xs.push(tx);
                }
            }
        }
    }
    let gx = glyph_xs.into_iter().filter_map(|(cp, v)| mode(v.into_iter()).map(|m| (cp, m))).collect();
    (gx, mode(text_xs.into_iter()))
}

/// Detect tooltip parts from the pack and build a ready-to-export config.
pub fn auto_config(fonts: &BTreeMap<u32, FontGlyph>, space: &HashMap<char, i32>, yamls: &[(String, String)]) -> TooltipConfig {
    let mut cfg = TooltipConfig::default();
    for g in fonts.values().filter(|g| is_part_candidate(g)).take(MAX_PARTS) {
        cfg.parts.push(TooltipPartCfg { codepoint: g.codepoint, enabled: true, glyph_x: None, role: guess_role(&g.name) });
    }
    let table = StripTable::build(&cfg, fonts, space);
    let ids: HashSet<u32> = table.parts.keys().copied().collect();
    let samples = collect_samples(yamls, &ids, 400);
    let (gx, tx) = measure_samples(&samples, &table);
    let common_x = mode(gx.values().copied());
    for p in &mut cfg.parts {
        p.glyph_x = gx.get(&p.codepoint).copied().or(common_x);
    }
    cfg.text_x = tx;
    let longest = samples.iter().map(|s| s.lines.len() as u32).max().unwrap_or(0);
    cfg.rows = (longest + 8).clamp(d_rows(), 40);
    cfg.enabled = !cfg.parts.is_empty();
    cfg.initialized = true;
    cfg
}

/* ───────────────────────────── Resolved layout ───────────────────────────── */

#[derive(Debug, Clone)]
pub struct ResolvedPart {
    pub codepoint: u32,
    pub id: u32,
    pub code: String,
    pub glyph_x: i32,
    pub glyph: FontGlyph,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CanvasBox {
    pub left: i32,
    pub top: i32,
    pub width: i32,
    pub height: i32,
    pub scale: u32,
}

pub struct Resolved {
    pub parts: Vec<ResolvedPart>,
    pub canvas: CanvasBox,
    pub text_x: i32,
    pub rows: u32,
}

/// Two-digit code of a part id (`00` = no art on that row).
pub fn id_code(id: u32) -> String {
    format!("{:02}", id.min(99))
}

pub fn resolve(cfg: &TooltipConfig, fonts: &BTreeMap<u32, FontGlyph>) -> Option<Resolved> {
    let mut parts = Vec::new();
    for p in cfg.parts.iter().filter(|p| p.enabled) {
        let Some(g) = fonts.get(&p.codepoint) else {
            continue;
        };
        if parts.len() >= MAX_PARTS {
            break;
        }
        let id = parts.len() as u32 + 1;
        parts.push(ResolvedPart {
            codepoint: p.codepoint,
            id,
            code: id_code(id),
            glyph_x: p.glyph_x.unwrap_or(0),
            glyph: g.clone(),
        });
    }
    if parts.is_empty() {
        return None;
    }
    let shadow = if cfg.bake_shadow { 1 } else { 0 };
    let left = parts.iter().map(|p| p.glyph_x).min().unwrap_or(0);
    let top = parts.iter().map(|p| p.glyph.top()).min().unwrap_or(0);
    let right = parts.iter().map(|p| p.glyph_x + p.glyph.scaled_width() + shadow).max().unwrap_or(1);
    let bottom = parts.iter().map(|p| p.glyph.top() + p.glyph.height + shadow).max().unwrap_or(1);
    let scale = parts
        .iter()
        .map(|p| (p.glyph.cell.height() as f32 / p.glyph.height.max(1) as f32).ceil() as u32)
        .max()
        .unwrap_or(1)
        .clamp(1, 4);
    Some(Resolved {
        parts,
        canvas: CanvasBox { left, top, width: (right - left).max(1), height: (bottom - top).max(1), scale },
        text_x: cfg.text_x.unwrap_or(0),
        rows: cfg.rows.clamp(1, MAX_ROWS),
    })
}

fn blend_over(dst: &mut Rgba<u8>, src: [u8; 4]) {
    let sa = src[3] as f32 / 255.0;
    if sa <= 0.0 {
        return;
    }
    let da = dst[3] as f32 / 255.0;
    let oa = sa + da * (1.0 - sa);
    for i in 0..3 {
        let c = (src[i] as f32 * sa + dst[i] as f32 * da * (1.0 - sa)) / oa.max(1e-6);
        dst[i] = c.round().clamp(0.0, 255.0) as u8;
    }
    dst[3] = (oa * 255.0).round() as u8;
}

/// Bake one part onto the shared canvas: Java drop shadow (`(rgb & 0xFCFCFC) >> 2` at +1,+1) then the art.
pub fn compose_part(p: &ResolvedPart, canvas: &CanvasBox, shadow: bool) -> RgbaImage {
    let s = canvas.scale;
    let mut img = RgbaImage::new(canvas.width as u32 * s, canvas.height as u32 * s);
    let dw = (p.glyph.scaled_width().max(1) as u32) * s;
    let dh = (p.glyph.height.max(1) as u32) * s;
    let art = imageops::resize(&p.glyph.cell, dw, dh, imageops::FilterType::Nearest);
    let ox = ((p.glyph_x - canvas.left) as u32) * s;
    let oy = ((p.glyph.top() - canvas.top) as u32) * s;
    let mut draw = |dx: u32, dy: u32, dark: bool| {
        for (x, y, px) in art.enumerate_pixels() {
            if px[3] == 0 {
                continue;
            }
            let (tx, ty) = (x + dx, y + dy);
            if tx >= img.width() || ty >= img.height() {
                continue;
            }
            let c = if dark {
                [(px[0] & 0xFC) >> 2, (px[1] & 0xFC) >> 2, (px[2] & 0xFC) >> 2, px[3]]
            } else {
                px.0
            };
            blend_over(img.get_pixel_mut(tx, ty), c);
        }
    };
    if shadow {
        draw(ox + s, oy + s, true);
    }
    draw(ox, oy, false);
    img
}

/// Java tooltip background + gradient frame as a 5x64 nine-slice (slice 2): corners cut like Java, the
/// stretched edge columns keep the vertical frame gradient.
pub fn java_background_png() -> RgbaImage {
    let (w, h) = (5u32, 64u32);
    let mut img = RgbaImage::new(w, h);
    let lerp = |t: f32| -> [u8; 4] {
        let mut c = [0u8; 4];
        for i in 0..4 {
            c[i] = (JAVA_BORDER_TOP[i] as f32 + (JAVA_BORDER_BOTTOM[i] as f32 - JAVA_BORDER_TOP[i] as f32) * t).round() as u8;
        }
        c
    };
    for y in 0..h {
        for x in 0..w {
            let outer_x = x == 0 || x == w - 1;
            let outer_y = y == 0 || y == h - 1;
            if outer_x && outer_y {
                continue;
            }
            let px = img.get_pixel_mut(x, y);
            *px = Rgba(JAVA_BG);
            if outer_x || outer_y {
                continue;
            }
            if y == 1 {
                blend_over(px, JAVA_BORDER_TOP);
            } else if y == h - 2 {
                blend_over(px, JAVA_BORDER_BOTTOM);
            } else if x == 1 || x == w - 2 {
                blend_over(px, lerp((y - 2) as f32 / (h - 5) as f32));
            }
        }
    }
    img
}

fn png_bytes(img: &RgbaImage) -> Vec<u8> {
    let mut out = Vec::new();
    let _ = image::DynamicImage::ImageRgba8(img.clone())
        .write_to(&mut std::io::Cursor::new(&mut out), image::ImageFormat::Png);
    out
}

pub fn data_url(img: &RgbaImage) -> String {
    format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(png_bytes(img)))
}

/* ───────────────────────────── JSON UI ───────────────────────────── */

fn row_top(cfg: &TooltipConfig, k: u32) -> i32 {
    if k == 0 {
        0
    } else {
        cfg.first_line_gap + cfg.line_height * k as i32
    }
}

fn clean_prefix_expr(rows: u32) -> String {
    let m = PREFIX_SLACK + SENTINEL_BYTES + ROW_BYTES * rows as usize;
    let mut e = format!("('%.{}s' * #kz_raw)", m);
    for c in STRIP_CODES.chars() {
        e.push_str(&format!(" - '§{}'", c));
    }
    format!("({})", e)
}

/// The two `§`-digit codes of row k (`'§1§2'`), cut by byte slicing from `#kz_cln`, the cleaned header.
///
/// Tested in game: the one-expression form (cleaned header computed twice inline, ~650 chars) comes out
/// blank, while the cleaned header alone (~330 chars) evaluates fine. So the cleaned header is first stored
/// in its own property by a binding of its own ([`row_chain_bindings`]) and the slicing stays short.
pub fn row_code_expr(k: u32) -> String {
    let s = SENTINEL_BYTES + ROW_BYTES * k as usize;
    let e = s + ROW_BYTES;
    format!("(('%.{}s' * #kz_cln) - ('%.{}s' * #kz_cln))", e, s)
}

/// Bindings that end with `target` = `final_expr`, which may read `#kz_code` (the row's `§`-digit codes).
/// Order matters: each view binding reads the property the one before it wrote.
fn row_chain_bindings(rows: u32, code_expr: &str, final_expr: &str, target: &str, condition: &str) -> Vec<Value> {
    vec![
        src_binding(condition),
        json!({ "binding_type": "view", "source_property_name": clean_prefix_expr(rows), "target_property_name": "#kz_cln", "binding_condition": condition }),
        json!({ "binding_type": "view", "source_property_name": code_expr, "target_property_name": "#kz_code", "binding_condition": condition }),
        json!({ "binding_type": "view", "source_property_name": final_expr, "target_property_name": target, "binding_condition": condition }),
    ]
}

/// `textures/kz_tt/pNN` from `#kz_code`. `§` is removed after joining the path: a bare digit string ("12")
/// turns into a number on Bedrock and the string concatenation then fails.
fn row_texture_from_code() -> String {
    format!("(('{}/p' + #kz_code) - '§')", TEX_DIR)
}

fn has_header_expr(prop: &str) -> String {
    format!("(not ((('%.{n}s' * {p}) - '{s}') = ('%.{n}s' * {p})))", n = PREFIX_SLACK, p = prop, s = SENTINEL)
}

fn no_header_expr(prop: &str) -> String {
    format!("((('%.{n}s' * {p}) - '{s}') = ('%.{n}s' * {p}))", n = PREFIX_SLACK, p = prop, s = SENTINEL)
}

fn src_binding(condition: &str) -> Value {
    json!({
        "binding_type": "$kz_src_type",
        "binding_name": "$kz_src_name",
        "binding_name_override": "#kz_raw",
        "binding_collection_name": "$item_collection_name",
        "binding_condition": condition
    })
}

/// Global-scope binding for Bedrock Mobile touch (`selected_item_details` has no `$item_collection_name`).
fn src_binding_global(condition: &str) -> Value {
    json!({
        "binding_type": "global",
        "binding_name": "#selected_hover_text",
        "binding_name_override": "#kz_raw",
        "binding_condition": condition
    })
}

fn row_chain_bindings_global(rows: u32, code_expr: &str, final_expr: &str, target: &str, condition: &str) -> Vec<Value> {
    vec![
        src_binding_global(condition),
        json!({ "binding_type": "view", "source_property_name": clean_prefix_expr(rows), "target_property_name": "#kz_cln", "binding_condition": condition }),
        json!({ "binding_type": "view", "source_property_name": code_expr, "target_property_name": "#kz_code", "binding_condition": condition }),
        json!({ "binding_type": "view", "source_property_name": final_expr, "target_property_name": target, "binding_condition": condition }),
    ]
}

/// All `ui/ui_common.json` (`namespace: common`) elements for the tooltip.
pub fn build_ui_common(cfg: &TooltipConfig, r: &Resolved) -> Map<String, Value> {
    let mut ui = Map::new();
    let pitch = cfg.line_height;
    let line1 = row_top(cfg, 1);
    let clip1_top = line1 - 1;

    ui.insert("kz_tt_row".into(), json!({
        "type": "image",
        // Must reference the bound property: a literal texture is never replaced by the view binding below
        "texture": "#texture",
        "size": [r.canvas.width, r.canvas.height],
        "anchor_from": "top_left",
        "anchor_to": "top_left",
        "layer": 2,
        "allow_clipping": false,
        "$kz_row_code|default": row_code_expr(0),
        "bindings": row_chain_bindings(r.rows, "$kz_row_code", &row_texture_from_code(), "#texture", "always_when_visible")
    }));
    ui.insert("kz_tt_text".into(), json!({
        "type": "label",
        "text": "#kz_raw",
        "color": [1.0, 1.0, 1.0],
        "shadow": true,
        "localize": false,
        "line_padding": cfg.line_padding,
        "size": ["default", "default"],
        "anchor_from": "top_left",
        "anchor_to": "top_left",
        "layer": 1,
        // Must stay clippable: every instance sits in a clip panel (kz_c0 = name row only, kz_c1 = rows >= 1,
        // kz_measure_clip). Tested in game: with "allow_clipping": false the label ignored its clip panel, so
        // kz_t0 drew ALL lines and kz_t1 drew them again first_line_gap px lower (the 2px "doubled" text).
        // The clip panels themselves keep allow_clipping false, so the card still escapes the container's clip.
        "allow_clipping": true,
        "bindings": [src_binding("always_when_visible")]
    }));
    ui.insert("kz_tt_clip".into(), json!({
        "type": "panel",
        "clips_children": true,
        "anchor_from": "top_left",
        "anchor_to": "top_left",
        "layer": 4,
        "allow_clipping": false
    }));
    // The background is sized by a copy of the text. Tested in game: `alpha: 0` does not hide a label, so the
    // copy is drawn. It is placed so that its lines from row 1 on fall exactly on `kz_t1`'s lines, and its name
    // line (which sits higher than row 1 by the gap) is clipped away; nothing shows twice.
    let hidden_top = pitch - 1;
    ui.insert("kz_tt_bg".into(), json!({
        "type": "image",
        "texture": format!("{}/bg", TEX_DIR),
        "size": [
            format!("100%c + {}px", 8 + r.text_x.max(0)),
            format!("100%c + {}px", 8 + cfg.first_line_gap + hidden_top)
        ],
        "offset": [-4, -4],
        "anchor_from": "top_left",
        "anchor_to": "top_left",
        "layer": 1,
        "allow_clipping": false,
        "controls": [
            { "kz_measure_clip": {
                "type": "panel",
                "clips_children": true,
                "allow_clipping": false,
                "size": ["100%c", format!("100%c - {}px", hidden_top)],
                "offset": [4 + r.text_x.max(0), 4 + cfg.text_y + cfg.first_line_gap + hidden_top],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "controls": [
                    { "kz_measure@common.kz_tt_text": { "offset": [0, -hidden_top], "alpha": 0.0 } }
                ]
            } }
        ]
    }));

    let mut controls: Vec<Value> = Vec::new();
    if cfg.java_background {
        controls.push(json!({ "kz_bg@common.kz_tt_bg": {} }));
    }
    for k in 0..r.rows {
        let mut row = Map::new();
        row.insert("offset".into(), json!([r.canvas.left, row_top(cfg, k) + r.canvas.top]));
        row.insert("$kz_row_code".into(), json!(row_code_expr(k)));
        let mut wrap = Map::new();
        wrap.insert(format!("kz_r{}@common.kz_tt_row", k), Value::Object(row));
        controls.push(Value::Object(wrap));
    }
    controls.push(json!({ "kz_c0@common.kz_tt_clip": {
        "size": [480, pitch],
        "offset": [r.text_x, cfg.text_y],
        "controls": [ { "kz_t0@common.kz_tt_text": { "offset": [0, 0] } } ]
    }}));
    controls.push(json!({ "kz_c1@common.kz_tt_clip": {
        "size": [480, pitch * r.rows as i32 + 16],
        "offset": [r.text_x, cfg.text_y + clip1_top],
        "controls": [ { "kz_t1@common.kz_tt_text": { "offset": [0, line1 - pitch - clip1_top] } } ]
    }}));

    let mut root_bindings = vec![src_binding("always")];
    if cfg.debug {
        // Always visible; two lines with every § removed: the first 160 chars of the raw text and the
        // 48-unit window the header check reads (shows the client/Geyser prefix and how %.Ns counts).
        let dbg = |k: &str, expr: String, y: i32, color: [f32; 3]| {
            let mut m = Map::new();
            m.insert(format!("kz_dbg_{}", k), json!({
                "type": "label",
                "text": "#kz_dbg",
                "color": color,
                "shadow": true,
                "localize": false,
                "layer": 30,
                "max_size": [400, 40],
                "size": ["default", "default"],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "offset": [0, y],
                "bindings": [
                    src_binding("always"),
                    { "binding_type": "view", "source_property_name": expr, "target_property_name": "#kz_dbg", "binding_condition": "always" }
                ]
            }));
            Value::Object(m)
        };
        // Spaced for wrapping: RAW takes up to 4 lines, CLN up to 2.
        controls.push(dbg("raw", "('RAW:' + ('%.160s' * (#kz_raw - '§')))".into(), -160, [1.0, 1.0, 0.3]));
        controls.push(dbg("win", format!("('W{}:' + (('%.{}s' * #kz_raw) - '§'))", PREFIX_SLACK, PREFIX_SLACK), -116, [0.4, 1.0, 1.0]));
        controls.push(dbg("cln", format!("('CLN:' + ({} - '§'))", clean_prefix_expr(r.rows)), -100, [0.5, 1.0, 0.5]));
        // Row 0 and row 1 through the same binding chain the art rows use: codes, then the texture path
        let chain_dbg = |k: &str, row: u32, final_expr: String, y: i32| {
            let mut m = Map::new();
            m.insert(format!("kz_dbg_{}", k), json!({
                "type": "label", "text": "#kz_dbg", "color": [1.0, 0.6, 1.0], "shadow": true, "localize": false,
                "layer": 30, "max_size": [400, 20], "size": ["default", "default"],
                "anchor_from": "top_left", "anchor_to": "top_left", "offset": [0, y],
                "bindings": row_chain_bindings(r.rows, &row_code_expr(row), &final_expr, "#kz_dbg", "always")
            }));
            Value::Object(m)
        };
        controls.push(chain_dbg("row0", 0, format!("(('ROW0:' + #kz_code + ' TEX:{}/p' + #kz_code) - '§')", TEX_DIR), -66));
        controls.push(chain_dbg("row1", 1, format!("(('ROW1:' + #kz_code + ' TEX:{}/p' + #kz_code) - '§')", TEX_DIR), -54));
        // Image probes to the right of the text lines: 1 literal texture (proved OK), 2 view binding of a
        // fixed path to #texture that re-runs with #kz_raw (bindings on constants never fire), 3 a real art
        // row (row 0 through the binding chain).
        let probe_tex = format!("(('{}/p12' + #kz_raw) - #kz_raw)", TEX_DIR);
        let tag = |n: u32, y: i32| {
            let mut m = Map::new();
            m.insert(format!("kz_dbg_tag{}", n), json!({
                "type": "label", "text": n.to_string(), "color": [1.0, 1.0, 0.3], "shadow": true,
                "localize": false, "layer": 30, "anchor_from": "top_left", "anchor_to": "top_left",
                "offset": [404, y + 8]
            }));
            Value::Object(m)
        };
        let probe_view = |n: u32, y: i32, src: String| {
            let mut m = Map::new();
            m.insert(format!("kz_dbg_img{}", n), json!({
                "type": "image", "texture": "#texture", "size": [r.canvas.width, r.canvas.height],
                "anchor_from": "top_left", "anchor_to": "top_left", "layer": 30, "offset": [412, y],
                "bindings": [
                    src_binding("always"),
                    { "binding_type": "view", "source_property_name": src, "target_property_name": "#texture", "binding_condition": "always" }
                ]
            }));
            Value::Object(m)
        };
        let mut lit = Map::new();
        lit.insert("kz_dbg_img1".into(), json!({
            "type": "image", "texture": format!("{}/p12", TEX_DIR), "size": [r.canvas.width, r.canvas.height],
            "anchor_from": "top_left", "anchor_to": "top_left", "layer": 30, "offset": [412, -120]
        }));
        controls.push(Value::Object(lit));
        controls.push(tag(1, -120));
        controls.push(probe_view(2, -90, probe_tex));
        controls.push(tag(2, -90));
        let mut real_row = Map::new();
        real_row.insert("kz_dbg_img3@common.kz_tt_row".into(), json!({
            "offset": [412, -60], "layer": 30, "$kz_row_code": row_code_expr(0)
        }));
        controls.push(Value::Object(real_row));
        controls.push(tag(3, -60));
    } else {
        root_bindings.push(json!({ "binding_type": "view", "source_property_name": has_header_expr("#kz_raw"), "target_property_name": "#visible", "binding_condition": "always" }));
    }
    ui.insert("kz_tt_root".into(), json!({
        "type": "panel",
        "size": [1, 1],
        "layer": 60,
        "visible": false,
        "allow_clipping": false,
        "anchor_from": "top_left",
        "anchor_to": "top_left",
        "$kz_src_type|default": "collection",
        "$kz_src_name|default": "#hover_text",
        "$kz_follow|default": true,
        "follows_cursor": "$kz_follow",
        "offset": cfg.cursor_offset,
        "bindings": root_bindings,
        "controls": controls
    }));

    // Vanilla hover control of every container slot (`container_slot_button_prototype.hover_control`)
    // with the vanilla tooltip hidden for rewritten items.
    ui.insert("highlight_slot_panel".into(), json!({
        "type": "panel",
        "controls": [
            {
                "highlight@common.highlight_slot": {
                    // Tested in game: `#visible` bound on the hover_text custom renderer itself does not hide
                    // it (the vanilla box still drew under the card), so the renderer sits in a panel whose
                    // visibility is bound instead; a hidden parent never renders its children.
                    "controls": [
                        {
                            "kz_vanilla_tt": {
                                "type": "panel",
                                "allow_clipping": false,
                                "bindings": [
                                    {
                                        "binding_type": "collection",
                                        "binding_name": "#hover_text",
                                        "binding_name_override": "#kz_raw",
                                        "binding_collection_name": "$item_collection_name",
                                        "binding_condition": "always"
                                    },
                                    { "binding_type": "view", "source_property_name": no_header_expr("#kz_raw"), "target_property_name": "#visible", "binding_condition": "always" }
                                ],
                                "controls": [
                                    {
                                        "hover_text@common.hover_text": {
                                            "layer": 29,
                                            "$hover_text_binding_name|default": "#hover_text",
                                            "bindings": [
                                                {
                                                    "binding_name": "$hover_text_binding_name",
                                                    "binding_name_override": "#hover_text",
                                                    "binding_type": "collection",
                                                    "binding_collection_name": "$item_collection_name"
                                                }
                                            ]
                                        }
                                    }
                                ]
                            }
                        }
                    ],
                    "bindings": [ { "binding_name": "#show_persistent_bundle_hover_text", "binding_name_override": "#visible" } ]
                }
            },
            {
                "white_border@common.white_border_slot": {
                    "bindings": [ { "binding_name": "#show_persistent_bundle_hover_text", "binding_name_override": "#visible" } ]
                }
            },
            { "kz_tt@common.kz_tt_root": {} }
        ]
    }));

    if cfg.touch {
        // Dedicated global-scope touch tooltip controls (no binding_collection_name: Bedrock ignores global bindings that carry an unresolved $item_collection_name, which caused kz_tt_root to stay visible on non-custom items on mobile!)
        ui.insert("kz_tt_row_g".into(), json!({
            "type": "image",
            "texture": "#texture",
            "size": [r.canvas.width, r.canvas.height],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 2,
            "allow_clipping": false,
            "$kz_row_code|default": row_code_expr(0),
            "bindings": row_chain_bindings_global(r.rows, "$kz_row_code", &row_texture_from_code(), "#texture", "always_when_visible")
        }));
        ui.insert("kz_tt_text_g".into(), json!({
            "type": "label",
            "text": "#kz_raw",
            "color": [1.0, 1.0, 1.0],
            "shadow": true,
            "localize": false,
            "line_padding": cfg.line_padding,
            "size": ["default", "default"],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 1,
            "allow_clipping": true,
            "bindings": [src_binding_global("always_when_visible")]
        }));
        ui.insert("kz_tt_bg_g".into(), json!({
            "type": "image",
            "texture": format!("{}/bg", TEX_DIR),
            "size": [
                format!("100%c + {}px", 8 + r.text_x.max(0)),
                format!("100%c + {}px", 8 + cfg.first_line_gap + hidden_top)
            ],
            "offset": [-4, -4],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 1,
            "allow_clipping": false,
            "controls": [
                { "kz_measure_clip": {
                    "type": "panel",
                    "clips_children": true,
                    "allow_clipping": false,
                    "size": ["100%c", format!("100%c - {}px", hidden_top)],
                    "offset": [4 + r.text_x.max(0), 4 + cfg.text_y + cfg.first_line_gap + hidden_top],
                    "anchor_from": "top_left",
                    "anchor_to": "top_left",
                    "controls": [
                        { "kz_measure@common.kz_tt_text_g": { "offset": [0, -hidden_top], "alpha": 0.0 } }
                    ]
                } }
            ]
        }));
        let mut g_controls: Vec<Value> = Vec::new();
        if cfg.java_background {
            g_controls.push(json!({ "kz_bg@common.kz_tt_bg_g": {} }));
        }
        for k in 0..r.rows {
            let mut m = Map::new();
            m.insert(format!("kz_r{}@common.kz_tt_row_g", k), json!({
                "offset": [r.canvas.left, row_top(cfg, k) + r.canvas.top],
                "$kz_row_code": row_code_expr(k)
            }));
            g_controls.push(Value::Object(m));
        }
        g_controls.push(json!({
            "kz_c0@common.kz_tt_clip": {
                "size": [480, pitch],
                "offset": [r.text_x, cfg.text_y],
                "controls": [ { "kz_t0@common.kz_tt_text_g": { "offset": [0, 0] } } ]
            }
        }));
        g_controls.push(json!({
            "kz_c1@common.kz_tt_clip": {
                "size": [480, (r.rows as i32) * pitch + 16],
                "offset": [r.text_x, clip1_top],
                "controls": [ { "kz_t1@common.kz_tt_text_g": { "offset": [0, -hidden_top] } } ]
            }
        }));
        ui.insert("kz_tt_root_g".into(), json!({
            "type": "panel",
            "size": [1, 1],
            "layer": 60,
            "visible": false,
            "allow_clipping": false,
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "offset": cfg.touch_offset,
            "bindings": [
                src_binding_global("always"),
                { "binding_type": "view", "source_property_name": has_header_expr("#kz_raw"), "target_property_name": "#visible", "binding_condition": "always" }
            ],
            "controls": g_controls
        }));
        ui.insert("selected_item_details".into(), json!({
            "type": "panel",
            "anchor_to": "bottom_middle",
            "anchor_from": "bottom_middle",
            "size": ["100%c", "100%c"],
            "offset": "$offset",
            "layer": 30,
            "$offset|default": [0, "-16px"],
            "$alpha_anim|default": "@common.anim_item_details_alpha",
            "controls": [
                { "item_panel_image@common.item_panel_image": {} },
                { "kz_tt@common.kz_tt_root_g": {} }
            ],
            "bindings": [ { "binding_name": "#recipe_details_label", "binding_name_override": "#visible" } ]
        }));
        ui.insert("item_panel_image".into(), json!({
            "type": "image",
            "size": ["100%c + 8px", "100%c + 8px"],
            "layer": 30,
            "alpha": "$alpha_anim",
            "texture": "textures/ui/purpleBorder",
            "controls": [ { "item_text_label@common.item_text_label": {} } ],
            "bindings": [
                { "binding_name": "#selected_hover_text" },
                { "binding_type": "view", "source_property_name": no_header_expr("#selected_hover_text"), "target_property_name": "#visible" }
            ]
        }));
    }
    ui
}

/// KaizerCore `BedrockTooltipBridge` manifest (shipped inside the `.mcpack`, read from Geyser's `packs/`).
pub fn build_manifest(cfg: &TooltipConfig, r: &Resolved, table: &StripTable) -> Value {
    let parts: Vec<Value> = r
        .parts
        .iter()
        .map(|p| json!({ "cp": p.codepoint, "id": p.id, "code": p.code, "advance": p.glyph.advance, "name": p.glyph.name }))
        .collect();
    let mut strip: Vec<(u32, i32)> = table.strip.iter().map(|(&c, &a)| (c, a)).collect();
    strip.sort();
    json!({
        "version": 2,
        "sentinel": SENTINEL,
        "rows": r.rows,
        "textX": r.text_x,
        "spaceWidth": cfg.space_width.max(1),
        "parts": parts,
        "strip": strip.iter().map(|(c, a)| json!({ "cp": c, "advance": a })).collect::<Vec<_>>(),
    })
}

pub fn controls_per_slot(cfg: &TooltipConfig) -> u32 {
    cfg.rows.clamp(1, MAX_ROWS) + 6 + if cfg.java_background { 2 } else { 0 }
}

/// Remove every tooltip output from the pack (before a rebuild or when disabled).
pub fn remove_from_pack(rp: &mut indexmap::IndexMap<String, Vec<u8>>) {
    rp.retain(|k, _| !k.starts_with(&format!("{}/", TEX_DIR)) && k != MANIFEST_PATH);
    if let Some(bytes) = rp.get(UI_COMMON_PATH) {
        if let Ok(Value::Object(mut obj)) = serde_json::from_slice::<Value>(bytes) {
            for k in OWNED_KEYS {
                obj.remove(*k);
            }
            obj.retain(|k, _| !k.starts_with("kz_card_anim_"));
            if obj.keys().all(|k| k == "namespace") {
                rp.shift_remove(UI_COMMON_PATH);
            } else if let Ok(b) = serde_json::to_vec_pretty(&Value::Object(obj)) {
                rp.insert(UI_COMMON_PATH.into(), b);
            }
        }
    }
    if let Some(bytes) = rp.get(UI_HUD_PATH) {
        if let Ok(Value::Object(mut obj)) = serde_json::from_slice::<Value>(bytes) {
            for k in HUD_OWNED_KEYS {
                obj.remove(*k);
            }
            if obj.keys().all(|k| k == "namespace") {
                rp.shift_remove(UI_HUD_PATH);
            } else if let Ok(b) = serde_json::to_vec_pretty(&Value::Object(obj)) {
                rp.insert(UI_HUD_PATH.into(), b);
            }
        }
    }
}

/* ───────────────────── Mode A: 9-Slice tooltip_style & Mode B: Full-Card PNG ───────────────────── */

#[derive(Debug, Clone)]
pub struct BakedTooltipStyle {
    pub id: String,
    pub code: String,
    pub width: u32,
    pub height: u32,
    pub border: [u32; 4], // [left, top, right, bottom]
    pub pad_x: u32,
    pub pad_y: u32,
    pub png: Vec<u8>,
}

#[derive(Debug, Clone)]
pub struct BakedCardAnim {
    pub bbox: [u32; 4], // [x, y, w, h]
    pub frames: u32,
    pub fps: u32,
    pub strip_png: Vec<u8>,
}

#[derive(Debug, Clone)]
pub struct BakedTooltipCard {
    pub id: String,
    pub font: String,
    pub code: String,
    pub width: u32,
    pub height: u32,
    pub png: Vec<u8>,
    pub anim: Option<BakedCardAnim>,
    pub material: String,
    pub item_model: String,
    pub overlays: Vec<CardOverlaySpec>,
    pub res_scale: u8,
    pub thai_font: String,
    pub anim_frames: Vec<Vec<u8>>,
    pub anim_frametime: u32,
}

fn digit_marker(sentinel: &str, code: &str) -> String {
    let mut s = String::from(sentinel);
    for ch in code.chars() {
        s.push('§');
        s.push(ch);
    }
    s
}

fn parse_nineslice_border(vfs: &PackVfs, png_path: &str, w: u32, h: u32) -> [u32; 4] {
    let mcmeta = format!("{}.mcmeta", png_path);
    if let Some(bytes) = vfs.get(&mcmeta) {
        if let Ok(val) = serde_json::from_slice::<Value>(bytes) {
            if let Some(b) = val.pointer("/gui/scaling/border") {
                if let Some(n) = b.as_u64() {
                    let v = (n as u32).clamp(1, (w.min(h) / 2).max(1));
                    return [v, v, v, v];
                }
                if let Some(o) = b.as_object() {
                    let l = o.get("left").and_then(|v| v.as_u64()).unwrap_or(4) as u32;
                    let t = o.get("top").and_then(|v| v.as_u64()).unwrap_or(4) as u32;
                    let r = o.get("right").and_then(|v| v.as_u64()).unwrap_or(l as u64) as u32;
                    let bt = o.get("bottom").and_then(|v| v.as_u64()).unwrap_or(t as u64) as u32;
                    let max_x = (w / 2).max(1);
                    let max_y = (h / 2).max(1);
                    return [l.clamp(1, max_x), t.clamp(1, max_y), r.clamp(1, max_x), bt.clamp(1, max_y)];
                }
            }
        }
    }
    let def = (w.min(h) / 3).clamp(2, 12);
    [def, def, def, def]
}

fn has_visible_pixels(img: &RgbaImage) -> bool {
    img.pixels().any(|p| p[3] > 8)
}

/// Auto-discover Java 1.21.2+ `tooltip_style` 9-slice sprites
/// (`assets/<ns>/textures/gui/sprites/tooltip/<id>_{background,frame}.png`).
pub fn discover_tooltip_styles(vfs: &PackVfs) -> Vec<BakedTooltipStyle> {
    let mut pairs: BTreeMap<String, (Option<String>, Option<String>)> = BTreeMap::new();
    for (path, _) in vfs.iter() {
        let low = path.to_ascii_lowercase();
        if !low.starts_with("assets/") || !low.ends_with(".png") {
            continue;
        }
        let Some(rest) = path.strip_prefix("assets/") else { continue };
        let Some((ns, sub)) = rest.split_once("/textures/gui/sprites/tooltip/") else { continue };
        if let Some(stem) = sub.strip_suffix("_background.png") {
            if !stem.is_empty() {
                pairs.entry(format!("{}:{}", ns, stem)).or_default().0 = Some(path.to_string());
            }
        } else if let Some(stem) = sub.strip_suffix("_frame.png") {
            if !stem.is_empty() {
                pairs.entry(format!("{}:{}", ns, stem)).or_default().1 = Some(path.to_string());
            }
        }
    }

    let mut out = Vec::new();
    for (style_id, (bg_opt, fr_opt)) in pairs {
        if out.len() >= MAX_STYLES {
            break;
        }
        let bg_img = bg_opt
            .as_deref()
            .and_then(|p| vfs.get(p))
            .and_then(|b| image::load_from_memory(b).ok())
            .map(|i| i.to_rgba8());
        let fr_img = fr_opt
            .as_deref()
            .and_then(|p| vfs.get(p))
            .and_then(|b| image::load_from_memory(b).ok())
            .map(|i| i.to_rgba8());

        let Some((w, h)) = bg_img
            .as_ref()
            .map(|i| i.dimensions())
            .or_else(|| fr_img.as_ref().map(|i| i.dimensions()))
        else {
            continue;
        };
        if w == 0 || h == 0 {
            continue;
        }
        let mut combined = RgbaImage::new(w, h);
        if let Some(bg) = &bg_img {
            for (x, y, px) in bg.enumerate_pixels() {
                if x < w && y < h && px[3] > 0 {
                    *combined.get_pixel_mut(x, y) = *px;
                }
            }
        }
        if let Some(fr) = &fr_img {
            let src = if fr.dimensions() == (w, h) {
                std::borrow::Cow::Borrowed(fr)
            } else {
                std::borrow::Cow::Owned(imageops::resize(fr, w, h, imageops::FilterType::Nearest))
            };
            for (x, y, px) in src.enumerate_pixels() {
                if x < w && y < h && px[3] > 0 {
                    blend_over(combined.get_pixel_mut(x, y), px.0);
                }
            }
        }
        // Skip transparent clear placeholders such as `rpai:clear` (1x1 transparent)
        if !has_visible_pixels(&combined) || (w <= 2 && h <= 2) {
            continue;
        }
        let meta_src = fr_opt.as_deref().or(bg_opt.as_deref()).unwrap_or("");
        let border = parse_nineslice_border(vfs, meta_src, w, h);
        let pad_x = (border[0].max(border[2]).max(4) + 2).min(20);
        let pad_y = (border[1].max(border[3]).max(4) + 2).min(20);
        let code = format!("{:02}", out.len() + 1);
        let png = crate::j2b::atlas::encode_rgba_png(&combined).unwrap_or_else(|| png_bytes(&combined));
        out.push(BakedTooltipStyle {
            id: style_id,
            code,
            width: w,
            height: h,
            border,
            pad_x,
            pad_y,
            png,
        });
    }
    out
}

fn rtxm_hash(x: i32, y: i32) -> i32 {
    let mut h = x.wrapping_mul(73_856_093) ^ y.wrapping_mul(19_349_663);
    h ^= (h >> 13) & 524_287;
    h = h.wrapping_mul(1_274_126_177);
    h & 1023
}

fn rtxm_hue(c: [f32; 3], by: f32) -> [f32; 3] {
    let n = [c[0] / 255.0, c[1] / 255.0, c[2] / 255.0];
    let mx = n[0].max(n[1]).max(n[2]);
    let mn = n[0].min(n[1]).min(n[2]);
    if (mx - mn).abs() < 1e-6 {
        return c;
    }
    let l = (mx + mn) * 0.5;
    let d = mx - mn;
    let s = if l > 0.5 { d / (2.0 - mx - mn) } else { d / (mx + mn) };
    let mut h = if (mx - n[0]).abs() < 1e-6 {
        (n[1] - n[2]) / d + if n[1] < n[2] { 6.0 } else { 0.0 }
    } else if (mx - n[1]).abs() < 1e-6 {
        (n[2] - n[0]) / d + 2.0
    } else {
        (n[0] - n[1]) / d + 4.0
    };
    h = ((h / 6.0 + by).rem_euclid(1.0)).rem_euclid(1.0);
    let a = s * l.min(1.0 - l);
    let ch = |off: f32| {
        let k = (off + h * 12.0).rem_euclid(12.0);
        let v = l - a * (k - 3.0).min(9.0 - k).min(1.0).max(-1.0);
        (v * 255.0).clamp(0.0, 255.0)
    };
    [ch(0.0), ch(8.0), ch(4.0)]
}

fn eval_rtxm_fx_pixel(
    fx: u8,
    rgb: [u8; 3],
    lx: u32,
    ly: u32,
    px: u32,
    py: u32,
    diag_max: f32,
    f: u32,
    frames: u32,
) -> [u8; 3] {
    let phase01 = (f as f32) / (frames.max(1) as f32);
    let c = [rgb[0] as f32, rgb[1] as f32, rgb[2] as f32];
    let lift = |k: f32| -> [f32; 3] {
        [
            c[0] + (255.0 - c[0]) * k,
            c[1] + (255.0 - c[1]) * k,
            c[2] + (255.0 - c[2]) * k,
        ]
    };
    let out = match fx {
        0 => {
            // Shimmer sweep (~65% sweep + 35% calm)
            let sweep_end = ((frames as f32) * 0.65).round().max(1.0) as u32;
            if f < sweep_end {
                let denom = (sweep_end.saturating_sub(1)).max(1) as f32;
                let ctr = -10.0 + ((f as f32) / denom) * (diag_max + 22.0);
                let d = (lx as f32) + (ly as f32) * 0.6 - ctr;
                let i = (1.0 - d.abs() / 6.5).clamp(0.0, 1.0);
                lift(0.65 * i)
            } else {
                c
            }
        }
        1 => {
            // Pulse
            let k = 0.30 * (0.5 - 0.5 * (std::f32::consts::TAU * phase01).cos());
            lift(k)
        }
        2 => {
            // Sparkle (hashed pixel twinkle)
            let hval = (rtxm_hash(px as i32, py as i32) as f32) / 1024.0;
            let ph = (phase01 + hval).rem_euclid(1.0);
            let v = if ph < 0.14 {
                (ph / 0.14 * std::f32::consts::PI).sin()
            } else {
                0.0
            };
            lift(0.90 * v)
        }
        3 => {
            // Rainbow hue wave
            rtxm_hue(c, phase01 + (px as f32) / 160.0)
        }
        _ => {
            // Flicker / Flame
            let n = 0.5
                + 0.3 * (std::f32::consts::TAU * phase01 * 3.0).sin()
                + 0.2 * (std::f32::consts::TAU * phase01 * 2.0 + 1.3).sin();
            let m = 0.8 + 0.25 * n;
            [c[0] * m, c[1] * m, c[2] * m]
        }
    };
    [
        out[0].round().clamp(0.0, 255.0) as u8,
        out[1].round().clamp(0.0, 255.0) as u8,
        out[2].round().clamp(0.0, 255.0) as u8,
    ]
}

/// Bake per-pixel icon & text animation (`alpha 240..=254`, `role = 255 - alpha`) matching Java `rtxm_color`
/// into a compact horizontal `flip_book` strip covering only the animated pixels' tight bounding box (for Bedrock).
fn bake_card_icon_anim(card: &RgbaImage) -> Option<BakedCardAnim> {
    let (w, h) = card.dimensions();
    let mut min_x = u32::MAX;
    let mut min_y = u32::MAX;
    let mut max_x = 0u32;
    let mut max_y = 0u32;
    let mut anim_pixels: Vec<(u32, u32, [u8; 3], u8)> = Vec::new();
    for y in 0..h {
        for x in 0..w {
            let p = card.get_pixel(x, y);
            if p[3] >= 240 && p[3] <= 254 {
                min_x = min_x.min(x);
                min_y = min_y.min(y);
                max_x = max_x.max(x);
                max_y = max_y.max(y);
                anim_pixels.push((x, y, [p[0], p[1], p[2]], 255 - p[3]));
            }
        }
    }
    if anim_pixels.is_empty() {
        return None;
    }
    let bw = max_x - min_x + 1;
    let bh = max_y - min_y + 1;
    let frames = CARD_ANIM_FRAMES;
    let mut strip = RgbaImage::new(bw * frames, bh);
    let diag_max = (bw as f32) + (bh as f32) * 0.6;

    for f in 0..frames {
        for &(px, py, rgb, role) in &anim_pixels {
            let fx = (role.saturating_sub(1)) / 3;
            let lx = px - min_x;
            let ly = py - min_y;
            let out = eval_rtxm_fx_pixel(fx, rgb, lx, ly, px, py, diag_max, f, frames);
            strip.put_pixel(f * bw + lx, ly, Rgba([out[0], out[1], out[2], 255]));
        }
    }
    let strip_png = crate::j2b::atlas::encode_rgba_png(&strip).unwrap_or_else(|| png_bytes(&strip));
    Some(BakedCardAnim {
        bbox: [min_x, min_y, bw, bh],
        frames,
        fps: CARD_ANIM_FPS,
        strip_png,
    })
}

/// Bake multi-frame imported style animation (+ any `alpha 240..=254` Icon/Text FX) into a compact Bedrock
/// horizontal `flip_book` strip covering the tight bounding box of all changing/animated pixels.
fn bake_card_multiframe_anim(frames_imgs: &[RgbaImage], frametime: u32) -> Option<BakedCardAnim> {
    if frames_imgs.len() < 2 {
        return None;
    }
    let (w, h) = frames_imgs[0].dimensions();
    let mut min_x = u32::MAX;
    let mut min_y = u32::MAX;
    let mut max_x = 0u32;
    let mut max_y = 0u32;
    let mut has_change = false;
    for y in 0..h {
        for x in 0..w {
            let p0 = *frames_imgs[0].get_pixel(x, y);
            let mut changed = p0[3] >= 240 && p0[3] <= 254;
            if !changed {
                for fi in &frames_imgs[1..] {
                    if fi.width() == w && fi.height() == h && *fi.get_pixel(x, y) != p0 {
                        changed = true;
                        break;
                    }
                }
            }
            if changed {
                has_change = true;
                min_x = min_x.min(x);
                min_y = min_y.min(y);
                max_x = max_x.max(x);
                max_y = max_y.max(y);
            }
        }
    }
    if !has_change {
        return None;
    }
    let bw = max_x - min_x + 1;
    let bh = max_y - min_y + 1;
    let max_fit = (4096u32 / bw.max(1)).clamp(2, 16) as usize;
    let n_frames = frames_imgs.len().min(max_fit);
    let mut strip = RgbaImage::new(bw * (n_frames as u32), bh);
    let diag_max = (bw as f32) + (bh as f32) * 0.6;
    for f in 0..n_frames {
        let src = &frames_imgs[(f * frames_imgs.len()) / n_frames];
        for y in min_y..=max_y {
            for x in min_x..=max_x {
                let p = if x < src.width() && y < src.height() { *src.get_pixel(x, y) } else { Rgba([0, 0, 0, 0]) };
                let lx = x - min_x;
                let ly = y - min_y;
                let out_px = if p[3] >= 240 && p[3] <= 254 {
                    let role = 255 - p[3];
                    let fx = (role.saturating_sub(1)) / 3;
                    let rgb = eval_rtxm_fx_pixel(fx, [p[0], p[1], p[2]], lx, ly, x, y, diag_max, f as u32, n_frames as u32);
                    Rgba([rgb[0], rgb[1], rgb[2], 255])
                } else {
                    p
                };
                strip.put_pixel((f as u32) * bw + lx, ly, out_px);
            }
        }
    }
    let strip_png = crate::j2b::atlas::encode_rgba_png(&strip).unwrap_or_else(|| png_bytes(&strip));
    let ft = frametime.clamp(1, 20);
    let fps = (20 / ft).clamp(4, 15);
    Some(BakedCardAnim {
        bbox: [min_x, min_y, bw, bh],
        frames: n_frames as u32,
        fps,
        strip_png,
    })
}

/// Bake a zero-shader Java 1.21.2+ animated `tooltip_style` sprite strip (`_background.png` + `.png.mcmeta`)
/// whenever a card contains animated Icon/Text pixels (`alpha 240..=254`) OR multi-frame imported animated styles.
/// Uses `"gui": { "scaling": { "type": "tile" } }` with exact vanilla `TooltipRenderUtil` margins (`off_x=12, off_y=24`)
/// plus generous transparent right/bottom buffer so `F3+H` or extra lines never stretch or tile the card!
fn bake_java_card_anim_sprite(
    card: &RgbaImage,
    extra_frames: &[RgbaImage],
    frametime: u32,
    disp_w: u32,
    disp_h: u32,
    rs: u32,
) -> Option<(Vec<u8>, Vec<u8>)> {
    let to_1x = |img: &RgbaImage| -> RgbaImage {
        if rs > 1 || img.width() != disp_w || img.height() != disp_h {
            imageops::resize(img, disp_w, disp_h, imageops::FilterType::Nearest)
        } else {
            img.clone()
        }
    };
    let img_1x = to_1x(card);
    let (cw, ch) = img_1x.dimensions();
    let mut min_x = u32::MAX;
    let mut min_y = u32::MAX;
    let mut max_x = 0u32;
    let mut max_y = 0u32;
    let mut has_fx = false;
    for y in 0..ch {
        for x in 0..cw {
            let a = img_1x.get_pixel(x, y)[3];
            if a >= 240 && a <= 254 {
                has_fx = true;
                min_x = min_x.min(x);
                min_y = min_y.min(y);
                max_x = max_x.max(x);
                max_y = max_y.max(y);
            }
        }
    }
    let has_multi = extra_frames.len() >= 2;
    if !has_fx && !has_multi {
        return None;
    }
    let off_x = 12u32;
    let off_y = 24u32;
    let tile_w = cw + off_x + 80;
    let tile_h = ch + off_y + 80;
    let max_fit = (4000u32 / tile_h.max(1)).clamp(4, 16);
    let frames = if has_multi {
        (extra_frames.len() as u32).min(max_fit).max(2)
    } else {
        max_fit.max(8)
    };
    let bw = if has_fx { max_x - min_x + 1 } else { cw };
    let bh = if has_fx { max_y - min_y + 1 } else { ch };
    let diag_max = (bw as f32) + (bh as f32) * 0.6;
    let frames_1x: Vec<RgbaImage> = if has_multi {
        (0..frames)
            .map(|f| {
                let idx = ((f as usize) * extra_frames.len()) / (frames as usize);
                to_1x(&extra_frames[idx])
            })
            .collect()
    } else {
        Vec::new()
    };

    let mut strip = RgbaImage::new(tile_w, tile_h * frames);
    for f in 0..frames {
        let base_y = f * tile_h + off_y;
        let src = if has_multi { &frames_1x[f as usize] } else { &img_1x };
        for y in 0..ch {
            for x in 0..cw {
                let p = *src.get_pixel(x, y);
                if p[3] == 0 {
                    continue;
                }
                if p[3] >= 240 && p[3] <= 254 {
                    let role = 255 - p[3];
                    let fx = (role.saturating_sub(1)) / 3;
                    let lx = x.saturating_sub(min_x);
                    let ly = y.saturating_sub(min_y);
                    let out = eval_rtxm_fx_pixel(fx, [p[0], p[1], p[2]], lx, ly, x, y, diag_max, f, frames);
                    strip.put_pixel(off_x + x, base_y + y, Rgba([out[0], out[1], out[2], 255]));
                } else {
                    strip.put_pixel(off_x + x, base_y + y, p);
                }
            }
        }
    }
    let strip_png = crate::j2b::atlas::encode_rgba_png(&strip).unwrap_or_else(|| png_bytes(&strip));
    let ft = if frametime > 0 { frametime.clamp(1, 20) } else { 2 };
    let mcmeta = serde_json::to_vec_pretty(&json!({
        "animation": {
            "frametime": ft,
            "width": tile_w,
            "height": tile_h
        },
        "gui": {
            "scaling": {
                "type": "tile",
                "width": tile_w,
                "height": tile_h
            }
        }
    }))
    .unwrap_or_default();
    Some((strip_png, mcmeta))
}

/// A bitmap provider with more glyphs than a card is ever cut into draws letters (the font of live values beside the cards).
fn is_letter_sheet(provider: &Value) -> bool {
    provider.get("chars").and_then(|v| v.as_array()).map_or(0, |rows| {
        rows.iter().filter_map(|r| r.as_str()).flat_map(|r| r.chars()).filter(|c| *c != '\0' && *c != ' ').count()
    }) > 16
}

/// Auto-discover full-card tooltip fonts (e.g. `assets/rpai/font/tooltip/**/*.json`, or any
/// `assets/<ns>/font/*tooltip*.json` whose bitmap providers stitch a full card >= 64x64 px).
pub fn discover_full_cards(vfs: &PackVfs) -> Vec<BakedTooltipCard> {
    let mut font_paths: Vec<String> = vfs
        .iter()
        .filter_map(|(p, _)| {
            let low = p.to_ascii_lowercase();
            if low.starts_with("assets/") && low.ends_with(".json") && low.contains("/font/") && low.contains("tooltip") {
                Some(p.to_string())
            } else {
                None
            }
        })
        .collect();
    font_paths.sort();

    let mut out = Vec::new();
    for fpath in font_paths {
        if out.len() >= MAX_CARDS {
            break;
        }
        let Some(rest) = fpath.strip_prefix("assets/") else { continue };
        let Some((ns, rel_json)) = rest.split_once("/font/") else { continue };
        let Some(rel_no_ext) = rel_json.strip_suffix(".json") else { continue };
        let font_id = format!("{}:{}", ns, rel_no_ext);
        let card_id = rel_no_ext.rsplit('/').next().unwrap_or(rel_no_ext).to_string();

        let Some(raw) = vfs.get(&fpath) else { continue };
        let Ok(doc) = serde_json::from_slice::<Value>(raw) else { continue };
        let Some(providers) = doc.get("providers").and_then(|v| v.as_array()) else { continue };

        // Collect bitmap slices sorted by descending ascent (top slice _0 first, then _1, etc.)
        let mut slices: Vec<(i32, usize, RgbaImage)> = Vec::new();
        for (idx, p) in providers.iter().enumerate() {
            if p.get("type").and_then(|v| v.as_str()) != Some("bitmap") || is_letter_sheet(p) {
                continue;
            }
            let Some(file_ref) = p.get("file").and_then(|v| v.as_str()) else { continue };
            let ascent = p.get("ascent").and_then(|v| v.as_i64()).unwrap_or(0) as i32;
            let (tns, tsub) = crate::j2b::types::split_ns(file_ref);
            let tpath = if tsub.ends_with(".png") {
                format!("assets/{}/textures/{}", tns, tsub)
            } else {
                format!("assets/{}/textures/{}.png", tns, tsub)
            };
            let Some(tbytes) = vfs.get(&tpath) else { continue };
            let Ok(img) = image::load_from_memory(tbytes) else { continue };
            slices.push((ascent, idx, img.to_rgba8()));
        }
        if slices.is_empty() {
            continue;
        }
        slices.sort_by(|a, b| b.0.cmp(&a.0).then(a.1.cmp(&b.1)));

        let w = slices.iter().map(|s| s.2.width()).max().unwrap_or(0);
        let h: u32 = slices.iter().map(|s| s.2.height()).sum();
        // Full-card threshold: at least 64x64 px (excludes tiny icons/row strips)
        if w < 64 || h < 64 {
            continue;
        }

        let mut stitched = RgbaImage::new(w, h);
        let mut cur_y = 0u32;
        for (_, _, slice) in &slices {
            imageops::overlay(&mut stitched, slice, 0, cur_y as i64);
            cur_y += slice.height();
        }

        let anim = bake_card_icon_anim(&stitched);
        let code = format!("{:02}", out.len() + 1);
        let png = crate::j2b::atlas::encode_rgba_png(&stitched).unwrap_or_else(|| png_bytes(&stitched));
        out.push(BakedTooltipCard {
            id: card_id,
            font: font_id,
            code,
            width: w,
            height: h,
            png,
            anim,
            material: "NETHERITE_SWORD".into(),
            item_model: String::new(),
            overlays: Vec::new(),
            res_scale: 1,
            thai_font: String::new(),
            anim_frames: Vec::new(),
            anim_frametime: 2,
        });
    }
    out
}

fn no_any_custom_expr(prop: &str, has_v2: bool, has_styles: bool, has_cards: bool) -> String {
    let mut clauses: Vec<String> = Vec::new();
    if has_v2 {
        clauses.push(no_header_expr(prop));
    }
    if has_styles {
        clauses.push(format!("(({p} - '{s}') = {p})", p = prop, s = STYLE_SENTINEL));
    }
    if has_cards {
        clauses.push(format!("(({p} - '{s}') = {p})", p = prop, s = CARD_SENTINEL));
    }
    clauses.push(format!("(({p} - '{s}') = {p})", p = prop, s = RPG_SENTINEL));
    if clauses.is_empty() {
        return "true".into();
    }
    if clauses.len() == 1 {
        return clauses.into_iter().next().unwrap();
    }
    format!("({})", clauses.join(" and "))
}

fn build_style_controls(styles: &[BakedTooltipStyle], is_touch: bool) -> Vec<Value> {
    let mut out = Vec::with_capacity(styles.len());
    for st in styles {
        let marker = digit_marker(STYLE_SENTINEL, &st.code);
        let src = if is_touch { src_binding_global("always") } else { src_binding("always") };
        let txt_src = if is_touch { src_binding_global("always_when_visible") } else { src_binding("always_when_visible") };
        let anchor = if is_touch { "bottom_middle" } else { "top_left" };
        let mut wrap = Map::new();
        wrap.insert(
            format!("kz_style_{}", st.code),
            json!({
                "type": "image",
                "texture": format!("{}/s{}", TEX_DIR, st.code),
                "size": [format!("100%c + {}px", st.pad_x * 2), format!("100%c + {}px", st.pad_y * 2)],
                "anchor_from": anchor,
                "anchor_to": anchor,
                "visible": false,
                "allow_clipping": false,
                "layer": 60,
                "bindings": [
                    src,
                    {
                        "binding_type": "view",
                        "source_property_name": format!("(not ((#kz_raw - '{}') = #kz_raw))", marker),
                        "target_property_name": "#visible",
                        "binding_condition": "always"
                    }
                ],
                "controls": [
                    {
                        "txt": {
                            "type": "label",
                            "text": "#kz_raw",
                            "color": [1.0, 1.0, 1.0],
                            "shadow": true,
                            "localize": false,
                            "size": ["default", "default"],
                            "anchor_from": "center",
                            "anchor_to": "center",
                            "layer": 2,
                            "allow_clipping": false,
                            "bindings": [txt_src]
                        }
                    }
                ]
            }),
        );
        out.push(Value::Object(wrap));
    }
    out
}

fn build_card_controls(cards: &[BakedTooltipCard], is_touch: bool) -> Vec<Value> {
    let mut out = Vec::with_capacity(cards.len());
    for c in cards {
        let marker = digit_marker(CARD_SENTINEL, &c.code);
        let src = if is_touch { src_binding_global("always") } else { src_binding("always") };
        // PC renders razor-sharp 1:1 native pixels; Mobile auto-fits tall cards <= 200px so they stay on-screen
        let scale = if is_touch && (c.height as f32) > MOBILE_CARD_MAX_H {
            MOBILE_CARD_MAX_H / (c.height as f32)
        } else {
            1.0
        };
        let ui_w = ((c.width as f32) * scale).round() as u32;
        let ui_h = ((c.height as f32) * scale).round() as u32;
        let mut inner = vec![json!({
            "img": {
                "type": "image",
                "texture": format!("{}/c{}", TEX_DIR, c.code),
                "size": [ui_w, ui_h],
                "bilinear": false,
                "allow_clipping": false,
                "layer": 2
            }
        })];
        if let Some(ref anim) = c.anim {
            let rs = (c.res_scale.clamp(1, 2)) as f32;
            let ox = ((anim.bbox[0] as f32) / rs * scale).round() as i32;
            let oy = ((anim.bbox[1] as f32) / rs * scale).round() as i32;
            let aw = ((anim.bbox[2] as f32) / rs * scale).round().max(1.0) as u32;
            let ah = ((anim.bbox[3] as f32) / rs * scale).round().max(1.0) as u32;
            inner.push(json!({
                "icon_fx": {
                    "type": "image",
                    "texture": format!("{}/a{}", TEX_DIR, c.code),
                    "uv": format!("@common.kz_card_anim_{}", c.code),
                    "uv_size": [anim.bbox[2], anim.bbox[3]],
                    "disable_anim_fast_forward": true,
                    "anchor_from": "top_left",
                    "anchor_to": "top_left",
                    "offset": [ox, oy],
                    "size": [aw, ah],
                    "bilinear": false,
                    "allow_clipping": false,
                    "layer": 4
                }
            }));
        }
        // Live dynamic text overlays (up to 16 slots, each 44 UTF-8 bytes after a 1-byte 'K' anchor + §0§8§X§Y marker).
        // Two short chained '-' expressions (5 ops + 4 ops) strip ALL 4 Minecraft rarities (§f/§e/§b/§d), §r, §o, and marker
        // without ever hitting Bedrock's UIExpression token depth limit. The 'K' anchor guarantees every '%.Ns' prefix starts
        // with a letter so Bedrock NEVER coerces leading spaces/digits (e.g. "   0   ") into a float!
        const OV_SLOT_BYTES: usize = 44;
        let ov_txt_src = if is_touch { src_binding_global("always_when_visible") } else { src_binding("always_when_visible") };
        let ov_clean1_expr = "(#kz_raw - '§r' - '§f' - '§e' - '§b' - '§d')";
        let ov_clean2_expr = format!("(#kz_c1 - '§r' - '§f' - '§o' - '{}')", marker);
        for (oi, ov) in c.overlays.iter().take(16).enumerate() {
            let start = 1 + oi * OV_SLOT_BYTES;
            let end = start + OV_SLOT_BYTES;
            let ov_w = ((ov.width.max(24) as f32) * scale).round().max(12.0) as u32;
            let is_right = ov.align.eq_ignore_ascii_case("right");
            let is_center = ov.align.eq_ignore_ascii_case("center");
            // Prefix with `§l` (bold, preserves exact RGB `color`) on 2x/bold/centered stat overlays BEFORE subtracting
            // the prior prefix so Bedrock UIExpression never sees a bare digit string like "21" / "1" / "0"
            // and coerces #text into a number (which causes a Bedrock label to render blank!).
            let pfx = if ov.scale >= 2 || ov.bold || is_center { "§l" } else { "" };
            let slice_expr = if pfx.is_empty() {
                format!("(('%.{}s' * #kz_ocln) - ('%.{}s' * #kz_ocln))", end, start)
            } else {
                format!("(('{}' + ('%.{}s' * #kz_ocln)) - ('%.{}s' * #kz_ocln))", pfx, end, start)
            };
            let ox = ((ov.x.max(0) as f32) * scale).round() as i32;
            // Bedrock font ascent is ~1px taller than Java 1x (and ~2px on 2x/large), so nudge Y up slightly to match Studio/Java baseline
            let y_nudge = if ov.scale >= 2 { 2 } else { 1 };
            let oy = ((((ov.y.max(0) as f32) * scale).round() as i32) - y_nudge).max(0);
            let font_size = if ov.scale >= 2 {
                if scale < 0.75 { "normal" } else { "large" }
            } else if scale < 0.75 {
                "small"
            } else {
                "normal"
            };
            let rgb = parse_hex_rgba(&ov.color, 255, [255, 255, 255, 255]);
            let col = [
                ((rgb[0] as f32) / 255.0 * 1000.0).round() / 1000.0,
                ((rgb[1] as f32) / 255.0 * 1000.0).round() / 1000.0,
                ((rgb[2] as f32) / 255.0 * 1000.0).round() / 1000.0,
            ];
            let (anchor_to, draw_ox, size_val) = if is_right {
                // Right-aligned slots are left-padded: anchor_to top_right at x = ox places the text's right edge at exact ox!
                ("top_right", ox, json!(["default", "default"]))
            } else if is_center {
                // Center-aligned slots are symmetrically space-padded: anchor_to top_middle at column center (ox + ov_w/2)
                // centers the visible text without wrapping trailing spaces!
                ("top_middle", ox + ((ov_w as i32) / 2), json!(["default", "default"]))
            } else if ov.scale == 1 && ov_w >= 120 {
                // Wide left-aligned slots (e.g. ability descriptions / banners) wrap cleanly inside ov_w!
                ("top_left", ox, json!([ov_w, "default"]))
            } else {
                // Narrow/2x left-aligned slots use default size so trailing padding never wraps/clips!
                ("top_left", ox, json!(["default", "default"]))
            };
            let mut ov_ctrl = Map::new();
            ov_ctrl.insert(
                format!("ov_{}", oi),
                json!({
                    "type": "label",
                    "text": "#text",
                    "localize": false,
                    "color": col,
                    "shadow": true,
                    "font_size": font_size,
                    "text_alignment": if is_right { "right" } else if is_center { "center" } else { "left" },
                    "anchor_from": "top_left",
                    "anchor_to": anchor_to,
                    "offset": [draw_ox, oy],
                    "size": size_val,
                    "allow_clipping": false,
                    "layer": 6,
                    "bindings": [
                        ov_txt_src.clone(),
                        {
                            "binding_type": "view",
                            "source_property_name": ov_clean1_expr,
                            "target_property_name": "#kz_c1",
                            "binding_condition": "always_when_visible"
                        },
                        {
                            "binding_type": "view",
                            "source_property_name": ov_clean2_expr.clone(),
                            "target_property_name": "#kz_ocln",
                            "binding_condition": "always_when_visible"
                        },
                        {
                            "binding_type": "view",
                            "source_property_name": slice_expr,
                            "target_property_name": "#text",
                            "binding_condition": "always_when_visible"
                        }
                    ]
                }),
            );
            inner.push(Value::Object(ov_ctrl));
        }
        let anchor = if is_touch { "bottom_middle" } else { "left_middle" };
        let mut wrap = Map::new();
        wrap.insert(
            format!("kz_card_{}", c.code),
            json!({
                "type": "panel",
                "size": [ui_w, ui_h],
                "anchor_from": anchor,
                "anchor_to": anchor,
                "visible": false,
                "allow_clipping": false,
                "layer": 60,
                "bindings": [
                    src,
                    {
                        "binding_type": "view",
                        "source_property_name": "('%.96s' * #kz_raw)",
                        "target_property_name": "#kz_head",
                        "binding_condition": "always"
                    },
                    {
                        "binding_type": "view",
                        "source_property_name": format!("(not ((#kz_head - '{}') = #kz_head))", marker),
                        "target_property_name": "#visible",
                        "binding_condition": "always"
                    }
                ],
                "controls": inner
            }),
        );
        out.push(Value::Object(wrap));
    }
    out
}

fn build_ui_common_unified(
    cfg: &TooltipConfig,
    resolved: Option<&Resolved>,
    styles: &[BakedTooltipStyle],
    cards: &[BakedTooltipCard],
) -> Map<String, Value> {
    let has_v2 = resolved.is_some();
    let has_styles = !styles.is_empty();
    let has_cards = !cards.is_empty();

    let mut ui = if let Some(r) = resolved {
        build_ui_common(cfg, r)
    } else {
        Map::new()
    };

    // Register flip_book animations for animated card icons
    for c in cards {
        if let Some(ref anim) = c.anim {
            ui.insert(
                format!("kz_card_anim_{}", c.code),
                json!({
                    "anim_type": "flip_book",
                    "initial_uv": [0, 0],
                    "frame_count": anim.frames,
                    "frame_step": anim.bbox[2],
                    "fps": anim.fps,
                    "reversible": false,
                    "easing": "linear"
                }),
            );
        }
    }

    if has_styles {
        let has_s_expr = format!("(not ((#kz_raw - '{}') = #kz_raw))", STYLE_SENTINEL);
        ui.insert(
            "kz_style_root".into(),
            json!({
                "type": "panel",
                "size": [1, 1],
                "layer": 60,
                "visible": false,
                "allow_clipping": false,
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "$kz_src_type|default": "collection",
                "$kz_src_name|default": "#hover_text",
                "follows_cursor": true,
                "offset": cfg.cursor_offset,
                "bindings": [
                    src_binding("always"),
                    { "binding_type": "view", "source_property_name": has_s_expr, "target_property_name": "#visible", "binding_condition": "always" }
                ],
                "controls": build_style_controls(styles, false)
            }),
        );
        ui.insert(
            "kz_style_root_g".into(),
            json!({
                "type": "panel",
                "size": [1, 1],
                "layer": 60,
                "visible": false,
                "allow_clipping": false,
                "anchor_from": "bottom_middle",
                "anchor_to": "bottom_middle",
                "offset": [0, -4],
                "bindings": [
                    src_binding_global("always"),
                    { "binding_type": "view", "source_property_name": has_s_expr, "target_property_name": "#visible", "binding_condition": "always" }
                ],
                "controls": build_style_controls(styles, true)
            }),
        );
    }

    if has_cards {
        let has_c_expr = format!("(not ((#kz_head - '{}') = #kz_head))", CARD_SENTINEL);
        ui.insert(
            "kz_card_root".into(),
            json!({
                "type": "panel",
                "size": [1, 1],
                "layer": 60,
                "visible": false,
                "allow_clipping": false,
                "anchor_from": "left_middle",
                "anchor_to": "left_middle",
                "$kz_src_type|default": "collection",
                "$kz_src_name|default": "#hover_text",
                "follows_cursor": true,
                "offset": [14, 0],
                "bindings": [
                    src_binding("always"),
                    { "binding_type": "view", "source_property_name": "('%.96s' * #kz_raw)", "target_property_name": "#kz_head", "binding_condition": "always" },
                    { "binding_type": "view", "source_property_name": has_c_expr, "target_property_name": "#visible", "binding_condition": "always" }
                ],
                "controls": build_card_controls(cards, false)
            }),
        );
        ui.insert(
            "kz_card_root_g".into(),
            json!({
                "type": "panel",
                "size": [1, 1],
                "layer": 60,
                "visible": false,
                "allow_clipping": false,
                "anchor_from": "bottom_middle",
                "anchor_to": "bottom_middle",
                "offset": [0, -4],
                "bindings": [
                    src_binding_global("always"),
                    { "binding_type": "view", "source_property_name": "('%.96s' * #kz_raw)", "target_property_name": "#kz_head", "binding_condition": "always" },
                    { "binding_type": "view", "source_property_name": has_c_expr, "target_property_name": "#visible", "binding_condition": "always" }
                ],
                "controls": build_card_controls(cards, true)
            }),
        );
    }

    // Mode C (Dynamic RPG Stat Card) roots — built-in dark gold frame (00) + all custom 9-slice styles (01..NN)
    ui.insert("kz_rpg_root".into(), build_rpg_root(styles, false));
    ui.insert("kz_rpg_root_g".into(), build_rpg_root(styles, true));

    // Unified highlight_slot_panel (PC hover) & selected_item_details (Mobile touch)
    let mut pc_controls = vec![
        json!({
            "highlight@common.highlight_slot": {
                "controls": [
                    {
                        "kz_vanilla_tt": {
                            "type": "panel",
                            "allow_clipping": false,
                            "bindings": [
                                {
                                    "binding_type": "collection",
                                    "binding_name": "#hover_text",
                                    "binding_name_override": "#kz_raw",
                                    "binding_collection_name": "$item_collection_name",
                                    "binding_condition": "always"
                                },
                                {
                                    "binding_type": "view",
                                    "source_property_name": "('%.96s' * #kz_raw)",
                                    "target_property_name": "#kz_head",
                                    "binding_condition": "always"
                                },
                                {
                                    "binding_type": "view",
                                    "source_property_name": no_any_custom_expr("#kz_head", has_v2, has_styles, has_cards),
                                    "target_property_name": "#visible",
                                    "binding_condition": "always"
                                }
                            ],
                            "controls": [
                                {
                                    "hover_text@common.hover_text": {
                                        "layer": 29,
                                        "$hover_text_binding_name|default": "#hover_text",
                                        "bindings": [
                                            {
                                                "binding_name": "$hover_text_binding_name",
                                                "binding_name_override": "#hover_text",
                                                "binding_type": "collection",
                                                "binding_collection_name": "$item_collection_name"
                                            }
                                        ]
                                    }
                                }
                            ]
                        }
                    }
                ],
                "bindings": [ { "binding_name": "#show_persistent_bundle_hover_text", "binding_name_override": "#visible" } ]
            }
        }),
        json!({
            "white_border@common.white_border_slot": {
                "bindings": [ { "binding_name": "#show_persistent_bundle_hover_text", "binding_name_override": "#visible" } ]
            }
        }),
    ];
    if has_v2 {
        pc_controls.push(json!({ "kz_tt@common.kz_tt_root": {} }));
    }
    if has_styles {
        pc_controls.push(json!({ "kz_styles@common.kz_style_root": {} }));
    }
    if has_cards {
        pc_controls.push(json!({ "kz_cards@common.kz_card_root": {} }));
    }
    pc_controls.push(json!({ "kz_rpg@common.kz_rpg_root": {} }));
    ui.insert(
        "highlight_slot_panel".into(),
        json!({ "type": "panel", "controls": pc_controls }),
    );

    if cfg.touch || has_styles || has_cards {
        let mut mob_controls = vec![json!({ "item_panel_image@common.item_panel_image": {} })];
        if has_v2 && cfg.touch {
            mob_controls.push(json!({ "kz_tt@common.kz_tt_root_g": {} }));
        }
        if has_styles {
            mob_controls.push(json!({ "kz_styles@common.kz_style_root_g": {} }));
        }
        if has_cards {
            mob_controls.push(json!({ "kz_cards@common.kz_card_root_g": {} }));
        }
        mob_controls.push(json!({ "kz_rpg@common.kz_rpg_root_g": {} }));
        ui.insert(
            "selected_item_details".into(),
            json!({
                "type": "panel",
                "anchor_to": "bottom_middle",
                "anchor_from": "bottom_middle",
                "size": ["100%c", "100%c"],
                "offset": "$offset",
                "layer": 30,
                "$offset|default": [0, "-16px"],
                "$alpha_anim|default": "@common.anim_item_details_alpha",
                "controls": mob_controls,
                "bindings": [ { "binding_name": "#recipe_details_label", "binding_name_override": "#visible" } ]
            }),
        );
        ui.insert(
            "item_panel_image".into(),
            json!({
                "type": "image",
                "size": ["100%c + 8px", "100%c + 8px"],
                "layer": 30,
                "alpha": "$alpha_anim",
                "texture": "textures/ui/purpleBorder",
                "controls": [ { "item_text_label@common.item_text_label": {} } ],
                "bindings": [
                    { "binding_name": "#selected_hover_text" },
                    {
                        "binding_type": "view",
                        "source_property_name": "('%.96s' * #selected_hover_text)",
                        "target_property_name": "#kz_head"
                    },
                    {
                        "binding_type": "view",
                        "source_property_name": no_any_custom_expr("#kz_head", has_v2 && cfg.touch, has_styles, has_cards),
                        "target_property_name": "#visible"
                    }
                ]
            }),
        );
    }

    ui
}

pub fn build_manifest_v3(
    cfg: &TooltipConfig,
    resolved: Option<&Resolved>,
    table: Option<&StripTable>,
    styles: &[BakedTooltipStyle],
    cards: &[BakedTooltipCard],
) -> Value {
    let mut base = if let (Some(r), Some(t)) = (resolved, table) {
        build_manifest(cfg, r, t)
    } else {
        json!({
            "version": 3,
            "sentinel": SENTINEL,
            "rows": cfg.rows.clamp(1, MAX_ROWS),
            "textX": cfg.text_x.unwrap_or(0),
            "spaceWidth": cfg.space_width.max(1),
            "parts": [],
            "strip": []
        })
    };
    if !styles.is_empty() || !cards.is_empty() || !cfg.rules.is_empty() {
        if let Some(obj) = base.as_object_mut() {
            obj.insert("version".into(), json!(3));
            obj.insert("overlaySlotBytes".into(), json!(44));
            obj.insert("overlayAnchor".into(), json!("K"));
            obj.insert("styleSentinel".into(), json!(STYLE_SENTINEL));
            obj.insert("cardSentinel".into(), json!(CARD_SENTINEL));
            obj.insert("rpgSentinel".into(), json!(RPG_SENTINEL));
            obj.insert(
                "styles".into(),
                json!(styles
                    .iter()
                    .map(|s| json!({
                        "id": s.id,
                        "code": s.code,
                        "padX": s.pad_x,
                        "padY": s.pad_y
                    }))
                    .collect::<Vec<_>>()),
            );
            obj.insert(
                "cards".into(),
                json!(cards
                    .iter()
                    .map(|c| json!({
                        "id": c.id,
                        "font": c.font,
                        "code": c.code,
                        "width": c.width,
                        "height": c.height,
                        "slices": ((c.height * (c.res_scale.clamp(1, 2) as u32) + 255) / 256).max(1),
                        "hasAnim": c.anim.is_some(),
                        "overlays": c.overlays,
                        "thai": live_thai_font(cfg, c)
                    }))
                    .collect::<Vec<_>>()),
            );
            let used: std::collections::BTreeSet<&str> = cards.iter().filter_map(|c| live_thai_font(cfg, c)).collect();
            if !used.is_empty() {
                obj.insert(
                    "thaiFonts".into(),
                    json!(used.iter().map(|f| (f.to_string(), &cfg.thai_advances[*f])).collect::<BTreeMap<_, _>>()),
                );
            }
        }
    }
    base
}

/// Write the tooltip textures, `ui/ui_common.json` elements (merged with other J2B overrides such as the
/// custom Elytra slot icon) and `kaizer_tooltips.json`. Returns the number of baked parts/styles/cards.
pub fn apply_to_pack(
    rp: &mut indexmap::IndexMap<String, Vec<u8>>,
    cfg: &TooltipConfig,
    fonts: &BTreeMap<u32, FontGlyph>,
    space: &HashMap<char, i32>,
) -> usize {
    apply_to_pack_with_vfs(rp, cfg, fonts, space, None)
}

/// Extended `apply_to_pack` that also discovers Java 1.21.2+ 9-slice `tooltip_style` frames and
/// full-card tooltip fonts (e.g. RPEngine) directly from `vfs`, unifying all 3 modes in `v3`.
pub fn apply_to_pack_with_vfs(
    rp: &mut indexmap::IndexMap<String, Vec<u8>>,
    cfg: &TooltipConfig,
    fonts: &BTreeMap<u32, FontGlyph>,
    space: &HashMap<char, i32>,
    vfs: Option<&PackVfs>,
) -> usize {
    remove_from_pack(rp);
    let explicitly_disabled = cfg.initialized && !cfg.enabled;
    let resolved = if cfg.enabled { resolve(cfg, fonts) } else { None };
    let (styles, cards) = if !explicitly_disabled {
        collect_styles_and_cards(cfg, vfs)
    } else {
        (Vec::new(), Vec::new())
    };
    let has_rpg_rules = !explicitly_disabled && cfg.rules.iter().any(|r| r.output_mode == "rpg-card");

    if resolved.is_none() && styles.is_empty() && cards.is_empty() && !has_rpg_rules {
        return 0;
    }

    // Built-in Mode C dark gold RPG 9-slice frame (code 00 -> textures/kz_tt/rpg_bg)
    rp.insert(format!("{}/rpg_bg.png", TEX_DIR), rpg_bg_png());
    rp.insert(
        format!("{}/rpg_bg.json", TEX_DIR),
        serde_json::to_vec_pretty(&json!({ "nineslice_size": [4, 5, 4, 4], "base_size": [24, 24] })).unwrap_or_default(),
    );

    if let Some(ref r) = resolved {
        for p in &r.parts {
            rp.insert(format!("{}/p{}.png", TEX_DIR, p.code), png_bytes(&compose_part(p, &r.canvas, cfg.bake_shadow)));
        }
        rp.insert(format!("{}/p00.png", TEX_DIR), png_bytes(&RgbaImage::new(1, 1)));
        rp.insert(format!("{}/bg.png", TEX_DIR), png_bytes(&java_background_png()));
        rp.insert(
            format!("{}/bg.json", TEX_DIR),
            serde_json::to_vec_pretty(&json!({ "nineslice_size": 2, "base_size": [5, 64] })).unwrap_or_default(),
        );
    }

    for st in &styles {
        rp.insert(format!("{}/s{}.png", TEX_DIR, st.code), st.png.clone());
        rp.insert(
            format!("{}/s{}.json", TEX_DIR, st.code),
            serde_json::to_vec_pretty(&json!({
                "nineslice_size": st.border,
                "base_size": [st.width, st.height]
            }))
            .unwrap_or_default(),
        );
    }

    for c in &cards {
        rp.insert(format!("{}/c{}.png", TEX_DIR, c.code), c.png.clone());
        if let Some(ref anim) = c.anim {
            rp.insert(format!("{}/a{}.png", TEX_DIR, c.code), anim.strip_png.clone());
        }
    }

    let mut obj = rp
        .get(UI_COMMON_PATH)
        .and_then(|b| serde_json::from_slice::<Value>(b).ok())
        .and_then(|v| v.as_object().cloned())
        .unwrap_or_default();
    obj.insert("namespace".into(), json!("common"));
    obj.extend(build_ui_common_unified(cfg, resolved.as_ref(), &styles, &cards));
    if let Ok(b) = serde_json::to_vec_pretty(&Value::Object(obj)) {
        rp.insert(UI_COMMON_PATH.into(), b);
    }

    // Hide Bedrock's hotbar held-item popup ONLY for full-card items (§0§8 packed CUSTOM_NAME),
    // leaving all vanilla and regular custom items 100% untouched (both Classic PC & Pocket Mobile HUDs).
    if !cards.is_empty() {
        let mut hud_obj = rp
            .get(UI_HUD_PATH)
            .and_then(|b| serde_json::from_slice::<Value>(b).ok())
            .and_then(|v| v.as_object().cloned())
            .unwrap_or_default();
        hud_obj.insert("namespace".into(), json!("hud"));
        let hide_card_expr = format!("((#kz_item_head - '{}') = #kz_item_head)", CARD_SENTINEL);
        hud_obj.insert(
            "item_name_text_root".into(),
            json!({
                "bindings": [
                    {
                        "binding_name": "$text_binding",
                        "binding_name_override": "#kz_item_raw",
                        "binding_condition": "always"
                    },
                    {
                        "binding_type": "view",
                        "source_property_name": "('%.64s' * #kz_item_raw)",
                        "target_property_name": "#kz_item_head",
                        "binding_condition": "always"
                    },
                    {
                        "binding_type": "view",
                        "source_property_name": hide_card_expr.clone(),
                        "target_property_name": "#visible",
                        "binding_condition": "always"
                    }
                ]
            }),
        );
        hud_obj.insert(
            "item_name_text".into(),
            json!({
                "bindings": [
                    {
                        "binding_name": "#item_name_text_offset",
                        "binding_name_override": "#offset"
                    },
                    {
                        "binding_name": "$text_binding",
                        "binding_name_override": "#kz_item_raw",
                        "binding_condition": "always"
                    },
                    {
                        "binding_type": "view",
                        "source_property_name": "('%.64s' * #kz_item_raw)",
                        "target_property_name": "#kz_item_head",
                        "binding_condition": "always"
                    },
                    {
                        "binding_type": "view",
                        "source_property_name": hide_card_expr,
                        "target_property_name": "#visible",
                        "binding_condition": "always"
                    }
                ]
            }),
        );
        if let Ok(b) = serde_json::to_vec_pretty(&Value::Object(hud_obj)) {
            rp.insert(UI_HUD_PATH.into(), b);
        }
    }

    let table = resolved.as_ref().map(|_| StripTable::build(cfg, fonts, space));
    let manifest = build_manifest_v3(cfg, resolved.as_ref(), table.as_ref(), &styles, &cards);
    if let Ok(b) = serde_json::to_vec_pretty(&manifest) {
        rp.insert(MANIFEST_PATH.into(), b);
    }

    resolved.as_ref().map(|r| r.parts.len()).unwrap_or(0) + styles.len() + cards.len()
}

/// Every codepoint the tooltip removes on Bedrock (art + shifts): kept out of the Emoji glyph sheets so
/// Bedrock language pages (U+B0xx is Hangul) stay untouched.
pub fn owned_codepoints(cfg: &TooltipConfig, fonts: &BTreeMap<u32, FontGlyph>, space: &HashMap<char, i32>) -> HashSet<u32> {
    if !cfg.enabled {
        return HashSet::new();
    }
    let t = StripTable::build(cfg, fonts, space);
    t.parts.keys().chain(t.strip.keys()).copied().collect()
}

/* ───────────────────────────── Studio tab payload ───────────────────────────── */

pub fn ui_payload(
    cfg: &TooltipConfig,
    fonts: &BTreeMap<u32, FontGlyph>,
    space: &HashMap<char, i32>,
    yamls: &[(String, String)],
) -> Value {
    let table = StripTable::build(cfg, fonts, space);
    let mut auto_cfg = cfg.clone();
    for p in &mut auto_cfg.parts {
        p.enabled = true;
    }
    let all_table = StripTable::build(&auto_cfg, fonts, space);
    let all_ids: HashSet<u32> = all_table.parts.keys().copied().collect();
    let samples = collect_samples(yamls, &all_ids, 120);
    let (auto_gx, auto_tx) = measure_samples(&samples, &all_table);
    let resolved = resolve(cfg, fonts);

    let candidates: HashSet<u32> = fonts.values().filter(|g| is_part_candidate(g)).map(|g| g.codepoint).collect();
    let mut listed: Vec<u32> = cfg.parts.iter().map(|p| p.codepoint).collect();
    for cp in &candidates {
        if !listed.contains(cp) {
            listed.push(*cp);
        }
    }
    let parts: Vec<Value> = listed
        .iter()
        .filter_map(|cp| fonts.get(cp).map(|g| (cp, g)))
        .map(|(cp, g)| {
            let pc = cfg.parts.iter().find(|p| p.codepoint == *cp);
            let rp = resolved.as_ref().and_then(|r| r.parts.iter().find(|p| p.codepoint == *cp));
            json!({
                "codepoint": cp,
                "hex": format!("U+{:04X}", cp),
                "ch": char::from_u32(*cp).map(|c| c.to_string()).unwrap_or_default(),
                "name": g.name,
                "source": g.source,
                "role": pc.map(|p| p.role.clone()).unwrap_or_else(|| guess_role(&g.name)),
                "configured": pc.is_some(),
                "enabled": pc.map(|p| p.enabled).unwrap_or(false),
                "glyphX": pc.and_then(|p| p.glyph_x),
                "autoGlyphX": auto_gx.get(cp),
                "advance": g.advance,
                "height": g.height,
                "ascent": g.ascent,
                "top": g.top(),
                "width": g.scaled_width(),
                "cellW": g.cell.width(),
                "cellH": g.cell.height(),
                "code": rp.map(|p| p.code.clone()),
                "dataUrl": data_url(&g.cell),
                "canvasUrl": rp.zip(resolved.as_ref()).map(|(p, r)| data_url(&compose_part(p, &r.canvas, cfg.bake_shadow))),
            })
        })
        .collect();

    let sample_out: Vec<Value> = samples
        .iter()
        .map(|s| {
            json!({
                "id": s.id,
                "source": s.source,
                "lines": s.lines.iter().map(|l| layout_line(l, &table)).collect::<Vec<_>>(),
            })
        })
        .collect();

    let mut ui_preview = String::new();
    if let Some(r) = &resolved {
        let mut ui = build_ui_common(cfg, r);
        if let Some(Value::Object(root)) = ui.get_mut("kz_tt_root") {
            if let Some(Value::Array(c)) = root.get_mut("controls") {
                let n = c.len();
                if n > 6 {
                    let keep_tail = c.split_off(n - 2);
                    c.truncate(if cfg.java_background { 3 } else { 2 });
                    c.push(json!(format!("... {} more rows ...", r.rows.saturating_sub(2))));
                    c.extend(keep_tail);
                }
            }
        }
        ui_preview = serde_json::to_string_pretty(&Value::Object(ui)).unwrap_or_default();
    }

    json!({
        "config": cfg,
        "parts": parts,
        "shiftCount": fonts.values().filter(|g| g.is_shift()).count() + space.keys().filter(|c| **c != ' ').count(),
        "samples": sample_out,
        "autoTextX": auto_tx,
        "canvas": resolved.as_ref().map(|r| &r.canvas),
        "textX": resolved.as_ref().map(|r| r.text_x),
        "rows": resolved.as_ref().map(|r| r.rows),
        "controlsPerSlot": controls_per_slot(cfg),
        "backgroundUrl": data_url(&java_background_png()),
        "uiPreview": ui_preview,
        "manifestPreview": resolved
            .as_ref()
            .map(|r| serde_json::to_string_pretty(&build_manifest(cfg, r, &table)).unwrap_or_default()),
    })
}

/* ───────────────────── Mode C + Designer + Multi-Plugin Bundle Export ───────────────────── */

fn rpg_bg_png() -> Vec<u8> {
    let mut img = RgbaImage::new(24, 24);
    for y in 0..24u32 {
        for x in 0..24u32 {
            let px = if y <= 1 {
                Rgba([255, 170, 34, 255])
            } else if x == 0 || x == 23 || y == 23 {
                Rgba([62, 47, 84, 255])
            } else if x == 1 || x == 22 || y == 2 || y == 22 {
                Rgba([34, 24, 48, 245])
            } else {
                Rgba([20, 16, 28, 245])
            };
            img.put_pixel(x, y, px);
        }
    }
    crate::j2b::atlas::encode_rgba_png(&img).unwrap_or_else(|| png_bytes(&img))
}

fn build_rpg_frame(code: &str, texture: &str, pad_x: u32, pad_y: u32, anchor: &str, is_touch: bool) -> Value {
    let marker = digit_marker(RPG_SENTINEL, code);
    let src = if is_touch { src_binding_global("always") } else { src_binding("always") };
    let txt_src = if is_touch { src_binding_global("always_when_visible") } else { src_binding("always_when_visible") };
    json!({
        "type": "image",
        "texture": texture,
        "size": [format!("100%c + {}px", pad_x * 2), format!("100%c + {}px", pad_y * 2)],
        "anchor_from": anchor,
        "anchor_to": anchor,
        "visible": false,
        "allow_clipping": false,
        "layer": 60,
        "bindings": [
            src,
            {
                "binding_type": "view",
                "source_property_name": format!("(not ((#kz_raw - '{}') = #kz_raw))", marker),
                "target_property_name": "#visible",
                "binding_condition": "always"
            }
        ],
        "controls": [
            {
                "txt": {
                    "type": "label",
                    "text": "#kz_raw",
                    "color": [1.0, 1.0, 1.0],
                    "shadow": true,
                    "localize": false,
                    "line_padding": 1,
                    "size": ["default", "default"],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "layer": 2,
                    "allow_clipping": false,
                    "bindings": [txt_src]
                }
            }
        ]
    })
}

fn build_rpg_root(styles: &[BakedTooltipStyle], is_touch: bool) -> Value {
    let has_r_expr = format!("(not ((#kz_raw - '{}') = #kz_raw))", RPG_SENTINEL);
    let anchor = if is_touch { "bottom_middle" } else { "top_left" };
    let mut kids: Vec<Value> = Vec::with_capacity(styles.len() + 1);
    let mut def_map = Map::new();
    def_map.insert(
        "kz_rpg_00".into(),
        build_rpg_frame("00", &format!("{}/rpg_bg", TEX_DIR), 10, 9, anchor, is_touch),
    );
    kids.push(Value::Object(def_map));
    for st in styles {
        let mut m = Map::new();
        m.insert(
            format!("kz_rpg_{}", st.code),
            build_rpg_frame(
                &st.code,
                &format!("{}/s{}", TEX_DIR, st.code),
                (st.pad_x + 2).max(10),
                (st.pad_y + 2).max(9),
                anchor,
                is_touch,
            ),
        );
        kids.push(Value::Object(m));
    }
    if is_touch {
        json!({
            "type": "panel",
            "size": [1, 1],
            "layer": 60,
            "visible": false,
            "allow_clipping": false,
            "anchor_from": "bottom_middle",
            "anchor_to": "bottom_middle",
            "offset": [0, -4],
            "bindings": [
                src_binding_global("always"),
                { "binding_type": "view", "source_property_name": has_r_expr, "target_property_name": "#visible", "binding_condition": "always" }
            ],
            "controls": kids
        })
    } else {
        json!({
            "type": "panel",
            "size": [1, 1],
            "layer": 60,
            "visible": false,
            "allow_clipping": false,
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "$kz_src_type|default": "collection",
            "$kz_src_name|default": "#hover_text",
            "follows_cursor": true,
            "offset": [14, -12],
            "bindings": [
                src_binding("always"),
                { "binding_type": "view", "source_property_name": has_r_expr, "target_property_name": "#visible", "binding_condition": "always" }
            ],
            "controls": kids
        })
    }
}

fn parse_hex_rgba(hex: &str, alpha: u8, fallback: [u8; 4]) -> [u8; 4] {
    let clean = hex.trim().trim_start_matches('#');
    if clean.len() == 6 && clean.is_ascii() {
        if let (Ok(r), Ok(g), Ok(b)) = (
            u8::from_str_radix(&clean[0..2], 16),
            u8::from_str_radix(&clean[2..4], 16),
            u8::from_str_radix(&clean[4..6], 16),
        ) {
            return [r, g, b, alpha];
        }
    }
    fallback
}

fn decode_b64_png(raw: &str) -> Option<RgbaImage> {
    let payload = raw
        .trim()
        .strip_prefix("data:image/png;base64,")
        .or_else(|| raw.trim().split_once("base64,").map(|(_, b)| b))
        .unwrap_or(raw.trim());
    let bytes = base64::engine::general_purpose::STANDARD.decode(payload).ok()?;
    image::load_from_memory(&bytes).ok().map(|i| i.to_rgba8())
}

fn sanitize_style_id(raw: &str) -> String {
    let low = raw.trim().to_ascii_lowercase();
    let (ns, stem) = match low.split_once(':') {
        Some((a, b)) => (a, b),
        None => ("kaizer", low.as_str()),
    };
    let clean = |s: &str, def: &str| -> String {
        let out: String = s
            .chars()
            .filter(|c| c.is_ascii_alphanumeric() || *c == '_' || *c == '-' || *c == '/')
            .collect();
        if out.is_empty() { def.to_string() } else { out }
    };
    format!("{}:{}", clean(ns, "kaizer"), clean(stem, "custom_frame"))
}

fn sanitize_slug(raw: &str, def: &str) -> String {
    let out: String = raw
        .trim()
        .to_ascii_lowercase()
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() || c == '_' { c } else { '_' })
        .collect();
    let trimmed = out.trim_matches('_').to_string();
    if trimmed.is_empty() { def.to_string() } else { trimmed }
}

fn render_custom_style_layers(spec: &CustomStyleSpec) -> (RgbaImage, RgbaImage, RgbaImage) {
    let w = spec.width.clamp(12, 128);
    let h = spec.height.clamp(12, 128);
    if let Some(ref b64) = spec.png_b64 {
        if let Some(img) = decode_b64_png(b64) {
            let bg = RgbaImage::new(img.width(), img.height());
            return (bg, img.clone(), img);
        }
    }
    let bg_col = parse_hex_rgba(&spec.bg_hex, 245, [20, 16, 28, 245]);
    let br_col = parse_hex_rgba(&spec.border_hex, 255, [62, 47, 84, 255]);
    let ac_col = parse_hex_rgba(&spec.accent_hex, 255, [255, 170, 0, 255]);
    let mut bg = RgbaImage::new(w, h);
    let mut frame = RgbaImage::new(w, h);
    let mut combined = RgbaImage::new(w, h);
    for y in 0..h {
        for x in 0..w {
            let is_top_accent = y <= 1 && x >= 1 && x + 1 < w;
            let is_outer = x == 0 || x + 1 == w || y == 0 || y + 1 == h;
            let is_inner_bevel = x == 1 || x + 2 == w || y == 2 || y + 2 == h;
            if is_top_accent {
                frame.put_pixel(x, y, Rgba(ac_col));
                combined.put_pixel(x, y, Rgba(ac_col));
            } else if is_outer {
                frame.put_pixel(x, y, Rgba(br_col));
                combined.put_pixel(x, y, Rgba(br_col));
            } else {
                let mut fill = bg_col;
                if is_inner_bevel {
                    fill = [
                        ((bg_col[0] as u16 + br_col[0] as u16) / 2) as u8,
                        ((bg_col[1] as u16 + br_col[1] as u16) / 2) as u8,
                        ((bg_col[2] as u16 + br_col[2] as u16) / 2) as u8,
                        bg_col[3],
                    ];
                }
                bg.put_pixel(x, y, Rgba(fill));
                combined.put_pixel(x, y, Rgba(fill));
            }
        }
    }
    (bg, frame, combined)
}

fn fx_mode_to_alpha(fx_mode: &str) -> Option<u8> {
    match fx_mode.trim().to_ascii_lowercase().as_str() {
        "shimmer" => Some(254), // role 1 -> fx 0
        "pulse" => Some(251),   // role 4 -> fx 1
        "sparkle" => Some(248), // role 7 -> fx 2
        "hue" => Some(245),     // role 10 -> fx 3
        "flicker" => Some(242), // role 13 -> fx 4
        _ => None,
    }
}

pub fn collect_styles_and_cards(cfg: &TooltipConfig, vfs: Option<&PackVfs>) -> (Vec<BakedTooltipStyle>, Vec<BakedTooltipCard>) {
    let mut styles = vfs.map(discover_tooltip_styles).unwrap_or_default();
    let mut style_ids: HashSet<String> = styles.iter().map(|s| s.id.to_ascii_lowercase()).collect();

    for spec in &cfg.custom_styles {
        if styles.len() >= MAX_STYLES {
            break;
        }
        let id = sanitize_style_id(&spec.id);
        let (_, _, combined) = render_custom_style_layers(spec);
        let (w, h) = (combined.width(), combined.height());
        let b = spec.border_px.clamp(1, (w.min(h) / 2).max(1));
        let border = [b, b, b, b];
        let pad_x = spec.pad_x.clamp(4, 24);
        let pad_y = spec.pad_y.clamp(4, 24);
        let png = crate::j2b::atlas::encode_rgba_png(&combined).unwrap_or_else(|| png_bytes(&combined));
        if let Some(existing) = styles.iter_mut().find(|s| s.id.eq_ignore_ascii_case(&id)) {
            existing.width = w;
            existing.height = h;
            existing.border = border;
            existing.pad_x = pad_x;
            existing.pad_y = pad_y;
            existing.png = png;
        } else if style_ids.insert(id.to_ascii_lowercase()) {
            let code = format!("{:02}", styles.len() + 1);
            styles.push(BakedTooltipStyle { id, code, width: w, height: h, border, pad_x, pad_y, png });
        }
    }

    let mut cards = vfs.map(discover_full_cards).unwrap_or_default();
    let mut card_ids: HashSet<String> = cards.iter().map(|c| c.id.to_ascii_lowercase()).collect();

    for spec in &cfg.custom_cards {
        if cards.len() >= MAX_CARDS {
            break;
        }
        let Some(mut img) = decode_b64_png(&spec.png_b64) else { continue };
        let (w, h) = (img.width(), img.height());
        if w < 16 || h < 16 {
            continue;
        }
        // Optional Designer FX mask stamping: tag opaque icon pixels in fx_rect with alpha 240..254
        if let (Some(tag_alpha), Some([rx, ry, rw, rh])) = (fx_mode_to_alpha(&spec.fx_mode), spec.fx_rect) {
            for y in ry..(ry + rh).min(h) {
                for x in rx..(rx + rw).min(w) {
                    let p = img.get_pixel_mut(x, y);
                    if p[3] >= 200 {
                        p[3] = tag_alpha;
                    }
                }
            }
        }
        let decoded_extra_frames: Vec<RgbaImage> = spec
            .anim_frames_b64
            .iter()
            .filter_map(|b64| decode_b64_png(b64))
            .collect();
        let anim_frametime = if spec.anim_frametime > 0 { spec.anim_frametime.clamp(1, 20) } else { 2 };
        let anim = if decoded_extra_frames.len() >= 2 {
            bake_card_multiframe_anim(&decoded_extra_frames, anim_frametime).or_else(|| bake_card_icon_anim(&img))
        } else {
            bake_card_icon_anim(&img)
        };
        let anim_frames_bytes: Vec<Vec<u8>> = decoded_extra_frames
            .iter()
            .map(|fi| crate::j2b::atlas::encode_rgba_png(fi).unwrap_or_else(|| png_bytes(fi)))
            .collect();
        let png = crate::j2b::atlas::encode_rgba_png(&img).unwrap_or_else(|| png_bytes(&img));
        let id = sanitize_slug(&spec.id, "custom_card");
        let font = if spec.font.trim().is_empty() {
            format!("kaizer_tt:tooltip/{}", id)
        } else {
            spec.font.trim().to_ascii_lowercase()
        };
        let mat = if spec.material.trim().is_empty() {
            "NETHERITE_SWORD".to_string()
        } else {
            spec.material.trim().trim_start_matches("minecraft:").to_ascii_uppercase()
        };
        let rs = spec.res_scale.clamp(1, 2);
        let disp_w = (w / (rs as u32)).max(16);
        let disp_h = (h / (rs as u32)).max(16);
        let model = spec.item_model.trim().to_ascii_lowercase();
        if let Some(existing) = cards.iter_mut().find(|c| c.id.eq_ignore_ascii_case(&id)) {
            existing.font = font;
            existing.width = disp_w;
            existing.height = disp_h;
            existing.png = png;
            existing.anim = anim;
            existing.material = mat;
            existing.item_model = model;
            existing.overlays = spec.overlays.clone();
            existing.res_scale = rs;
            existing.thai_font = spec.thai_font.trim().to_ascii_lowercase();
            existing.anim_frames = anim_frames_bytes;
            existing.anim_frametime = anim_frametime;
        } else if card_ids.insert(id.to_ascii_lowercase()) {
            let code = format!("{:02}", cards.len() + 1);
            cards.push(BakedTooltipCard {
                id,
                font,
                code,
                width: disp_w,
                height: disp_h,
                png,
                anim,
                material: mat,
                item_model: model,
                overlays: spec.overlays.clone(),
                res_scale: rs,
                thai_font: spec.thai_font.trim().to_ascii_lowercase(),
                anim_frames: anim_frames_bytes,
                anim_frametime,
            });
        }
    }

    (styles, cards)
}

pub fn render_tooltips_yml(rules: &[TooltipRuleSpec]) -> String {
    let mut out = String::from(
        "# KaizerCore Cross-Platform Custom Tooltips (Java + Bedrock PC & Mobile)\n\
         # Generated by KaizerHUD Studio Tooltip Designer — drop into plugins/KaizerCore/tooltips.yml and run /kcore reload\n\
         auto-detect-tooltip-style: true\n\
         auto-detect-full-card-fonts: true\n\n",
    );
    if rules.is_empty() {
        out.push_str("rules: []\n");
        return out;
    }
    out.push_str("rules:\n");
    for (idx, r) in rules.iter().enumerate() {
        let name = if r.name.trim().is_empty() {
            format!("rule_{}", idx + 1)
        } else {
            sanitize_slug(&r.name, "rule")
        };
        out.push_str(&format!("  - name: {}\n    match:\n", name));
        let mut any_match = false;
        let mut push_m = |k: &str, v: &str| {
            if !v.trim().is_empty() {
                out.push_str(&format!("      {}: \"{}\"\n", k, v.trim().replace('"', "\\\"")));
                any_match = true;
            }
        };
        push_m("mmoitems_tier", &r.mmoitems_tier);
        push_m("mmoitems_type", &r.mmoitems_type);
        push_m("mmoitems_id", &r.mmoitems_id);
        push_m("nbt_key", &r.nbt_key);
        push_m("nbt_value", &r.nbt_value);
        push_m("item_model", &r.item_model);
        push_m("material", &r.material);
        push_m("lore_contains", &r.lore_contains);
        if !any_match {
            out.push_str("      material: \"NETHERITE_SWORD\"\n");
        }
        match r.output_mode.as_str() {
            "card" => {
                if !r.card.trim().is_empty() {
                    out.push_str(&format!("    card: \"{}\"\n", r.card.trim()));
                }
                if r.apply_to_java {
                    out.push_str("    apply-to-java: true\n");
                }
            }
            "rpg-card" => {
                out.push_str("    rpg-card:\n");
                if !r.style.trim().is_empty() {
                    out.push_str(&format!("      style: \"{}\"\n", r.style.trim()));
                }
                let acc = if r.accent.trim().is_empty() { "#ffaa00" } else { r.accent.trim() };
                out.push_str(&format!("      accent: \"{}\"\n", acc));
                out.push_str(&format!("      stars: {}\n", r.stars.min(5)));
                if !r.stats.is_empty() {
                    let list = r
                        .stats
                        .iter()
                        .filter(|s| !s.trim().is_empty())
                        .map(|s| format!("\"{}\"", s.trim()))
                        .collect::<Vec<_>>()
                        .join(", ");
                    if !list.is_empty() {
                        out.push_str(&format!("      stats: [{}]\n", list));
                    }
                }
                if !r.badge_left.trim().is_empty() {
                    out.push_str(&format!("      badge-left: \"{}\"\n", r.badge_left.trim().replace('"', "\\\"")));
                }
                if !r.badge_right.trim().is_empty() {
                    out.push_str(&format!("      badge-right: \"{}\"\n", r.badge_right.trim().replace('"', "\\\"")));
                }
                out.push_str(&format!("      preserve-lore: {}\n", r.preserve_lore));
                out.push_str(&format!("    apply-to-java: {}\n", r.apply_to_java));
            }
            _ => {
                if !r.style.trim().is_empty() {
                    out.push_str(&format!("    style: \"{}\"\n", r.style.trim()));
                }
                out.push_str(&format!("    apply-to-java: {}\n", r.apply_to_java));
            }
        }
    }
    out
}

fn png_bytes_data_url(bytes: &[u8]) -> String {
    format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(bytes))
}

/// Extended Studio Tooltip tab payload: includes v2 parts/samples + v3 styles + v3 full cards + tooltips.yml preview.
pub fn ui_payload_with_vfs(
    cfg: &TooltipConfig,
    fonts: &BTreeMap<u32, FontGlyph>,
    space: &HashMap<char, i32>,
    yamls: &[(String, String)],
    vfs: Option<&PackVfs>,
) -> Value {
    let mut payload = ui_payload(cfg, fonts, space, yamls);
    let (styles, cards) = collect_styles_and_cards(cfg, vfs);
    let custom_style_ids: HashSet<String> = cfg
        .custom_styles
        .iter()
        .map(|s| sanitize_style_id(&s.id).to_ascii_lowercase())
        .collect();
    let custom_card_ids: HashSet<String> = cfg
        .custom_cards
        .iter()
        .map(|c| sanitize_slug(&c.id, "custom_card"))
        .collect();

    let resolved = if cfg.enabled { resolve(cfg, fonts) } else { None };
    let table = resolved.as_ref().map(|_| StripTable::build(cfg, fonts, space));
    let has_v3 = !styles.is_empty() || !cards.is_empty() || !cfg.rules.is_empty();

    if let Some(obj) = payload.as_object_mut() {
        obj.insert(
            "styles".into(),
            json!(styles
                .iter()
                .map(|s| json!({
                    "id": s.id,
                    "code": s.code,
                    "width": s.width,
                    "height": s.height,
                    "border": s.border,
                    "padX": s.pad_x,
                    "padY": s.pad_y,
                    "source": if custom_style_ids.contains(&s.id.to_ascii_lowercase()) { "designer" } else { "pack" },
                    "dataUrl": png_bytes_data_url(&s.png),
                }))
                .collect::<Vec<_>>()),
        );
        obj.insert(
            "cards".into(),
            json!(cards
                .iter()
                .map(|c| json!({
                    "id": c.id,
                    "font": c.font,
                    "code": c.code,
                    "width": c.width,
                    "height": c.height,
                    "hasAnim": c.anim.is_some(),
                    "animBbox": c.anim.as_ref().map(|a| a.bbox),
                    "animFrames": c.anim.as_ref().map(|a| a.frames).unwrap_or(0),
                    "animFps": c.anim.as_ref().map(|a| a.fps).unwrap_or(0),
                    "source": if custom_card_ids.contains(&c.id.to_ascii_lowercase()) { "designer" } else { "pack" },
                    "dataUrl": png_bytes_data_url(&c.png),
                    "animDataUrl": c.anim.as_ref().map(|a| png_bytes_data_url(&a.strip_png)),
                }))
                .collect::<Vec<_>>()),
        );
        obj.insert("rpgBgUrl".into(), json!(png_bytes_data_url(&rpg_bg_png())));
        obj.insert("tooltipsYml".into(), json!(render_tooltips_yml(&cfg.rules)));
        if has_v3 {
            let ui = build_ui_common_unified(cfg, resolved.as_ref(), &styles, &cards);
            obj.insert("uiPreview".into(), json!(serde_json::to_string_pretty(&Value::Object(ui)).unwrap_or_default()));
            let man = build_manifest_v3(cfg, resolved.as_ref(), table.as_ref(), &styles, &cards);
            obj.insert("manifestPreview".into(), json!(serde_json::to_string_pretty(&man).unwrap_or_default()));
        }
    }
    payload
}

/// Fonts for live Thai text on Java, next to the `ov_*` fonts of the ASCII text (KaizerCore: `ThaiText`):
/// `th_<font>_<y>_<scale>` letters and marks, `..._up` the marks that stand on another mark, `th_<font>_back<scale>` the way back.
fn insert_thai_fonts(files: &mut indexmap::IndexMap<String, Vec<u8>>, cfg: &TooltipConfig, fonts: &std::collections::BTreeSet<(&str, i32, u8)>) {
    let names: std::collections::BTreeSet<&str> = fonts.iter().map(|(f, _, _)| *f).collect();
    for (name, ttf) in THAI_TTF.iter().filter(|(n, _)| names.contains(n)) {
        files.insert(format!("assets/kaizer_tt/font/thai_{}.ttf", name), ttf.to_vec());
        for scale in ["1", "2"] {
            let back: Map<String, Value> = cfg.thai_advances[*name][scale]
                .iter()
                .enumerate()
                .filter_map(|(i, w)| Some((char::from_u32(0x0E01 + i as u32)?.to_string(), json!(-w))))
                .collect();
            files.insert(
                format!("assets/kaizer_tt/font/th_{}_back{}.json", name, scale),
                serde_json::to_vec(&json!({ "providers": [{ "type": "space", "advances": back }] })).unwrap_or_default(),
            );
        }
    }
    for (name, y, scale) in fonts {
        let sc = *scale as i32;
        // the same line as the ASCII text: its glyphs start 8 - y above the line of the lore and are 7 px high
        let down = y - 8 + 7 * sc;
        for (suffix, shift) in [("", down), ("_up", down - 2 * sc)] {
            let font = json!({ "providers": [{
                "type": "ttf",
                "file": format!("kaizer_tt:thai_{}.ttf", name),
                "shift": [0, shift],
                "size": 9 * sc,
                "oversample": 4
            }] });
            files.insert(
                format!("assets/kaizer_tt/font/th_{}_{}_{}{}.json", name, y, scale, suffix),
                serde_json::to_vec(&font).unwrap_or_default(),
            );
        }
    }
}

/// Build provider-agnostic Java RP assets (`assets/...`) for all 9-slice styles & full cards
/// (including RPEngine cards converted cleanly so they work in Vanilla, ItemsAdder, CraftEngine, Nexo, or Oraxen
/// with zero RPEngine plugin dependency and zero Core Shader clashes).
fn build_java_tooltip_assets(
    cfg: &TooltipConfig,
    styles: &[BakedTooltipStyle],
    cards: &[BakedTooltipCard],
) -> (indexmap::IndexMap<String, Vec<u8>>, Vec<(String, String, String, u32, String, String, String)>) {
    let mut files: indexmap::IndexMap<String, Vec<u8>> = indexmap::IndexMap::new();
    let custom_map: HashMap<String, &CustomStyleSpec> = cfg
        .custom_styles
        .iter()
        .map(|s| (sanitize_style_id(&s.id).to_ascii_lowercase(), s))
        .collect();

    // 1. Native Java 1.21.2+ 9-slice tooltip_style sprites
    for st in styles {
        let (ns, stem) = crate::j2b::types::split_ns(&st.id);
        let mcmeta = serde_json::to_vec_pretty(&json!({
            "gui": {
                "scaling": {
                    "type": "nine_slice",
                    "width": st.width,
                    "height": st.height,
                    "border": {
                        "left": st.border[0],
                        "top": st.border[1],
                        "right": st.border[2],
                        "bottom": st.border[3]
                    }
                }
            }
        }))
        .unwrap_or_default();

        if let Some(spec) = custom_map.get(&st.id.to_ascii_lowercase()) {
            let (bg, fr, _) = render_custom_style_layers(spec);
            let bg_bytes = crate::j2b::atlas::encode_rgba_png(&bg).unwrap_or_else(|| png_bytes(&bg));
            let fr_bytes = crate::j2b::atlas::encode_rgba_png(&fr).unwrap_or_else(|| png_bytes(&fr));
            files.insert(format!("assets/{}/textures/gui/sprites/tooltip/{}_background.png", ns, stem), bg_bytes);
            files.insert(format!("assets/{}/textures/gui/sprites/tooltip/{}_frame.png", ns, stem), fr_bytes);
        } else {
            let empty = png_bytes(&RgbaImage::new(st.width, st.height));
            files.insert(format!("assets/{}/textures/gui/sprites/tooltip/{}_background.png", ns, stem), empty);
            files.insert(format!("assets/{}/textures/gui/sprites/tooltip/{}_frame.png", ns, stem), st.png.clone());
        }
        files.insert(format!("assets/{}/textures/gui/sprites/tooltip/{}_background.png.mcmeta", ns, stem), mcmeta.clone());
        files.insert(format!("assets/{}/textures/gui/sprites/tooltip/{}_frame.png.mcmeta", ns, stem), mcmeta);
    }

    // 2. Transparent 1x1 clear tooltip_style + vertically-sliced bitmap fonts (or zero-shader animated tooltip_style sprites!)
    let mut card_meta: Vec<(String, String, String, u32, String, String, String)> = Vec::new(); // (id, canonical_font, glyph_text, blank_lines, material, item_model, tooltip_style)
    if !cards.is_empty() {
        let clear_1x1 = png_bytes(&RgbaImage::new(1, 1));
        files.insert("assets/kaizer_tt/textures/gui/sprites/tooltip/clear_background.png".into(), clear_1x1.clone());
        files.insert("assets/kaizer_tt/textures/gui/sprites/tooltip/clear_frame.png".into(), clear_1x1.clone());

        for c in cards {
            let Ok(dyn_img) = image::load_from_memory(&c.png) else { continue };
            let rgba = dyn_img.to_rgba8();
            let (w, h) = (rgba.width(), rgba.height());
            let rs = c.res_scale.clamp(1, 2) as u32;
            let disp_w = (w / rs).max(1);
            let disp_h = (h / rs).max(1);
            let slug = sanitize_slug(&c.id, "card");
            let canonical_font = format!("kaizer_tt:tooltip/{}", slug);
            let mut tooltip_style = "kaizer_tt:clear".to_string();
            let glyph_seq: String;
            let font_json: Vec<u8>;

            let extra_imgs: Vec<RgbaImage> = c
                .anim_frames
                .iter()
                .filter_map(|b| image::load_from_memory(b).ok().map(|d| d.to_rgba8()))
                .collect();
            if let Some((anim_strip_png, anim_mcmeta)) =
                bake_java_card_anim_sprite(&rgba, &extra_imgs, c.anim_frametime, disp_w, disp_h, rs)
            {
                // Zero-shader native Java 1.21.2+ animated tooltip_style sprite (animates Icon + Text FX smoothly!)
                let style_name = format!("card_{}", slug);
                files.insert(
                    format!("assets/kaizer_tt/textures/gui/sprites/tooltip/{}_background.png", style_name),
                    anim_strip_png,
                );
                files.insert(
                    format!("assets/kaizer_tt/textures/gui/sprites/tooltip/{}_background.png.mcmeta", style_name),
                    anim_mcmeta,
                );
                files.insert(
                    format!("assets/kaizer_tt/textures/gui/sprites/tooltip/{}_frame.png", style_name),
                    clear_1x1.clone(),
                );
                tooltip_style = format!("kaizer_tt:{}", style_name);
                // Space-only font sets exact tooltip width = disp_w without covering the animated background sprite
                let mut adv = Map::new();
                adv.insert("\u{E000}".into(), json!(disp_w as i32));
                adv.insert("\u{E002}".into(), json!(-(disp_w as i32)));
                for idx in 0..9u32 {
                    if let Some(ch) = char::from_u32(0xF000 + idx) {
                        adv.insert(ch.to_string(), json!(0));
                    }
                }
                font_json = serde_json::to_vec_pretty(&json!({
                    "providers": [{ "type": "space", "advances": adv }]
                }))
                .unwrap_or_default();
                glyph_seq = "\u{E000}".to_string();
            } else {
                // Slice vertically into <= 256px texture chunks (Java bitmap font supports 2x HD textures rendered at disp_sh GUI height!)
                let mut providers: Vec<Value> = vec![json!({
                    "type": "space",
                    "advances": {
                        "\u{F000}": -((disp_w as i32) + 1),
                        "\u{E002}": -((disp_w as i32) + 1)
                    }
                })];
                let mut seq = String::new();
                let mut cur_y = 0u32;
                let mut slice_idx = 0u32;
                while cur_y < h {
                    let sh = (h - cur_y).min(256);
                    let disp_cur_y = cur_y / rs;
                    let disp_sh = ((sh + rs - 1) / rs).max(1);
                    let sub = imageops::crop_imm(&rgba, 0, cur_y, w, sh).to_image();
                    let sub_png = crate::j2b::atlas::encode_rgba_png(&sub).unwrap_or_else(|| png_bytes(&sub));
                    let tex_rel = format!("kaizer_tt:tooltip/{}_{}.png", slug, slice_idx);
                    files.insert(format!("assets/kaizer_tt/textures/tooltip/{}_{}.png", slug, slice_idx), sub_png);
                    let cp = if slice_idx == 0 { 0xE000u32 } else { 0xF000u32 + slice_idx };
                    let ch = char::from_u32(cp).unwrap_or('\u{E000}');
                    if slice_idx > 0 {
                        seq.push('\u{F000}');
                    }
                    seq.push(ch);
                    // Ascent = 8 - disp_cur_y guarantees every overlay at logical y >= 0 has ascent = 8 - y <= 8 <= height (Java valid!)
                    let ascent = 8i32 - (disp_cur_y as i32);
                    providers.push(json!({
                        "type": "bitmap",
                        "file": tex_rel,
                        "ascent": ascent,
                        "height": disp_sh,
                        "chars": [ch.to_string()]
                    }));
                    cur_y += sh;
                    slice_idx += 1;
                }
                font_json = serde_json::to_vec_pretty(&json!({ "providers": providers })).unwrap_or_default();
                glyph_seq = seq;
            }
            files.insert(format!("assets/kaizer_tt/font/tooltip/{}.json", slug), font_json.clone());
            // If card originated from another namespace (e.g. rpai:tooltip/...), mirror font JSON there too
            // so both existing commands AND new IA/CE/Nexo/Oraxen items render seamlessly!
            if !c.font.eq_ignore_ascii_case(&canonical_font) {
                if let Some((orig_ns, orig_rel)) = c.font.split_once(':') {
                    files.insert(format!("assets/{}/font/{}.json", orig_ns, orig_rel), font_json);
                }
            }
            let blank_lines = ((disp_h as f32) / 10.0).ceil().clamp(4.0, 48.0) as u32;
            let mat = if c.material.is_empty() { "NETHERITE_SWORD".to_string() } else { c.material.clone() };
            card_meta.push((slug, canonical_font, glyph_seq, blank_lines, mat, c.item_model.clone(), tooltip_style));
        }

        // 3. Emit Java live overlay fonts (space.json, back1.json, back2.json, ov_<y>_<s>.json using vanilla ascii.png)
        let mut needed_ov_fonts: std::collections::BTreeSet<(i32, u8)> = std::collections::BTreeSet::new();
        let mut thai_fonts: std::collections::BTreeSet<(&str, i32, u8)> = std::collections::BTreeSet::new();
        for c in cards {
            let thai = live_thai_font(cfg, c);
            for ov in &c.overlays {
                let y0 = ov.y.max(0);
                let sc = ov.scale.clamp(1, 2);
                needed_ov_fonts.insert((y0, sc));
                let is_left = !ov.align.eq_ignore_ascii_case("right") && !ov.align.eq_ignore_ascii_case("center");
                let wraps = is_left && sc == 1 && ov.width >= 100;
                if wraps {
                    needed_ov_fonts.insert((y0 + 10, 1));
                }
                if let Some(font) = thai {
                    thai_fonts.insert((font, y0, sc));
                    if wraps {
                        // a second line with Thai is 12 px lower: marks stand above and below the letters
                        needed_ov_fonts.insert((y0 + 12, 1));
                        thai_fonts.insert((font, y0 + 12, 1));
                    }
                }
            }
        }
        if !needed_ov_fonts.is_empty() {
            // Binary power-of-two horizontal cursor shifts
            let mut sp_adv = Map::new();
            for bit in 0..9u32 {
                let v = 1i32 << bit;
                sp_adv.insert(char::from_u32(0xE200 + bit).unwrap().to_string(), json!(v));
                sp_adv.insert(char::from_u32(0xE210 + bit).unwrap().to_string(), json!(-v));
            }
            files.insert(
                "assets/kaizer_tt/font/space.json".into(),
                serde_json::to_vec(&json!({ "providers": [{ "type": "space", "advances": sp_adv }] })).unwrap_or_default(),
            );
            // Negative advance return fonts for 1x and 2x vanilla ASCII glyphs (returns cursor to exact x = 0!)
            let mut back1 = Map::new();
            let mut back2 = Map::new();
            for code in 0x20u32..=0x7Eu32 {
                let ch = char::from_u32(code).unwrap();
                let w1: i32 = match ch {
                    'i' | '!' | '.' | ',' | ':' | ';' | '\'' | '|' => 2,
                    'l' | '`' => 3,
                    ' ' | 'I' | 't' | '[' | ']' | '(' | ')' | '{' | '}' | '"' | '*' => 4,
                    'f' | 'k' | '<' | '>' => 5,
                    '@' | '~' => 7,
                    _ => 6,
                };
                let w2 = 2 * w1 - 1;
                back1.insert(ch.to_string(), json!(-w1));
                back2.insert(ch.to_string(), json!(-w2));
            }
            files.insert(
                "assets/kaizer_tt/font/back1.json".into(),
                serde_json::to_vec(&json!({ "providers": [{ "type": "space", "advances": back1 }] })).unwrap_or_default(),
            );
            files.insert(
                "assets/kaizer_tt/font/back2.json".into(),
                serde_json::to_vec(&json!({ "providers": [{ "type": "space", "advances": back2 }] })).unwrap_or_default(),
            );
            let empty_row = "\u{0000}".repeat(16);
            let ascii_chars = vec![
                empty_row.clone(),
                empty_row.clone(),
                " !\"#$%&'()*+,-./".to_string(),
                "0123456789:;<=>?".to_string(),
                "@ABCDEFGHIJKLMNO".to_string(),
                "PQRSTUVWXYZ[\\]^_".to_string(),
                "`abcdefghijklmno".to_string(),
                "pqrstuvwxyz{|}~\u{0000}".to_string(),
                empty_row.clone(),
                empty_row.clone(),
                empty_row.clone(),
                empty_row.clone(),
                empty_row.clone(),
                empty_row.clone(),
                empty_row.clone(),
                empty_row,
            ];
            for (y, sc) in needed_ov_fonts {
                let h_px = 8 * (sc as i32);
                let sp_px = if sc == 2 { 7 } else { 4 };
                let ascent = 8 - y;
                let fjson = serde_json::to_vec(&json!({
                    "providers": [
                        { "type": "space", "advances": { " ": sp_px } },
                        {
                            "type": "bitmap",
                            "file": "minecraft:font/ascii.png",
                            "height": h_px,
                            "ascent": ascent,
                            "chars": ascii_chars
                        }
                    ]
                }))
                .unwrap_or_default();
                files.insert(format!("assets/kaizer_tt/font/ov_{}_{}.json", y, sc), fjson);
            }
            insert_thai_fonts(&mut files, cfg, &thai_fonts);
        }
    }

    (files, card_meta)
}

fn build_plugin_item_yaml(
    target_plugin: &str,
    styles: &[BakedTooltipStyle],
    card_meta: &[(String, String, String, u32, String, String, String)],
) -> Option<(String, String)> {
    match target_plugin {
        "itemsadder" => {
            let mut y = String::from(
                "# Drop this folder into plugins/ItemsAdder/contents/kaizer_tooltips/ and run /iazip\n\
                 info:\n  namespace: kaizer_tt\nitems:\n",
            );
            for st in styles {
                let slug = sanitize_slug(&st.id.replace(':', "_"), "style");
                y.push_str(&format!(
                    "  sample_{slug}:\n    display_name: \"&6{id} Sample\"\n    resource:\n      material: NETHERITE_SWORD\n      generate: false\n      model_path: minecraft:item/netherite_sword\n    lore:\n      - \"&7Styled with 9-slice frame {id}\"\n      - \"&aLive stats update automatically!\"\n",
                    slug = slug,
                    id = st.id
                ));
            }
            for (slug, font, seq, blanks, mat, model, _tt_style) in card_meta {
                let escaped_seq: String = seq.chars().map(|c| format!("\\u{:04X}", c as u32)).collect();
                let mat_low = mat.to_ascii_lowercase();
                let model_path = if !model.trim().is_empty() {
                    model.trim().to_string()
                } else {
                    format!("minecraft:item/{}", mat_low)
                };
                y.push_str(&format!(
                    "  card_{slug}:\n    display_name: \"\"\n    resource:\n      material: {mat}\n      generate: false\n      model_path: {model_path}\n    item_flags:\n      - HIDE_ATTRIBUTES\n      - HIDE_ENCHANTS\n      - HIDE_UNBREAKABLE\n    lore:\n      - \"<!i><#fdfefc><font:{font}>{seq}</font>\"\n",
                    slug = slug,
                    mat = mat,
                    model_path = model_path,
                    font = font,
                    seq = escaped_seq
                ));
                for _ in 0..(*blanks).min(48) {
                    y.push_str("      - \"\"\n");
                }
            }
            Some(("ItemsAdder/contents/kaizer_tooltips/configs/tooltips.yml".into(), y))
        }
        "craftengine" => {
            let mut y = String::from(
                "# Drop this folder into plugins/CraftEngine/resources/kaizer_tooltips/ and run /ce reload\n\
                 items:\n",
            );
            for st in styles {
                let slug = sanitize_slug(&st.id.replace(':', "_"), "style");
                y.push_str(&format!(
                    "  kaizer_tt:sample_{slug}:\n    material: netherite_sword\n    data:\n      item-name: \"<gold>{id} Sample\"\n      tooltip-style: \"{id}\"\n      lore:\n        - \"<gray>Styled with 9-slice frame {id}\"\n        - \"<green>Works on Java, Bedrock PC & Mobile!\"\n",
                    slug = slug,
                    id = st.id
                ));
            }
            for (slug, font, seq, blanks, mat, model, tt_style) in card_meta {
                let escaped_seq: String = seq.chars().map(|c| format!("\\u{:04X}", c as u32)).collect();
                let mat_low = mat.to_ascii_lowercase();
                let model_line = if model.is_empty() { String::new() } else { format!("      item-model: \"{}\"\n", model) };
                y.push_str(&format!(
                    "  kaizer_tt:card_{slug}:\n    material: {mat_low}\n    data:\n      item-name: \"\"\n{model_line}      tooltip-style: \"{tt_style}\"\n      lore:\n        - \"<!i><font:{font}>{seq}</font>\"\n",
                    slug = slug,
                    mat_low = mat_low,
                    model_line = model_line,
                    tt_style = tt_style,
                    font = font,
                    seq = escaped_seq
                ));
                for _ in 0..(*blanks).min(48) {
                    y.push_str("        - \"\"\n");
                }
            }
            Some(("CraftEngine/resources/kaizer_tooltips/configuration/tooltips.yml".into(), y))
        }
        "nexo" => {
            let mut y = String::from(
                "# Copy Nexo/pack/external_packs/kaizer_tooltips.zip + Nexo/items/kaizer_tooltips.yml and run /nexo reload all\n",
            );
            for st in styles {
                let slug = sanitize_slug(&st.id.replace(':', "_"), "style");
                y.push_str(&format!(
                    "kaizer_style_{slug}:\n  itemname: \"<gold>{id} Sample\"\n  material: NETHERITE_SWORD\n  Components:\n    tooltip_style: \"{id}\"\n  lore:\n    - \"<gray>Styled with 9-slice frame {id}\"\n",
                    slug = slug,
                    id = st.id
                ));
            }
            for (slug, font, seq, blanks, mat, _model, tt_style) in card_meta {
                let escaped_seq: String = seq.chars().map(|c| format!("\\u{:04X}", c as u32)).collect();
                y.push_str(&format!(
                    "kaizer_card_{slug}:\n  itemname: \"\"\n  material: {mat}\n  Components:\n    tooltip_style: \"{tt_style}\"\n  lore:\n    - \"<!i><font:{font}>{seq}</font>\"\n",
                    slug = slug,
                    mat = mat,
                    tt_style = tt_style,
                    font = font,
                    seq = escaped_seq
                ));
                for _ in 0..(*blanks).min(48) {
                    y.push_str("    - \"\"\n");
                }
            }
            Some(("Nexo/items/kaizer_tooltips.yml".into(), y))
        }
        "oraxen" => {
            let mut y = String::from(
                "# Copy Oraxen/pack/assets/* + Oraxen/items/kaizer_tooltips.yml and run /o reload all\n",
            );
            for st in styles {
                let slug = sanitize_slug(&st.id.replace(':', "_"), "style");
                y.push_str(&format!(
                    "kaizer_style_{slug}:\n  displayname: \"<gold>{id} Sample\"\n  material: NETHERITE_SWORD\n  lore:\n    - \"<gray>Styled with 9-slice frame {id}\"\n",
                    slug = slug,
                    id = st.id
                ));
            }
            for (slug, font, seq, blanks, mat, _model, _tt_style) in card_meta {
                let escaped_seq: String = seq.chars().map(|c| format!("\\u{:04X}", c as u32)).collect();
                y.push_str(&format!(
                    "kaizer_card_{slug}:\n  displayname: \"\"\n  material: {mat}\n  lore:\n    - \"<!i><font:{font}>{seq}</font>\"\n",
                    slug = slug,
                    mat = mat,
                    font = font,
                    seq = escaped_seq
                ));
                for _ in 0..(*blanks).min(48) {
                    y.push_str("    - \"\"\n");
                }
            }
            Some(("Oraxen/items/kaizer_tooltips.yml".into(), y))
        }
        _ => None,
    }
}

fn normalize_rpg_plugin(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "crucible" | "mythiccrucible" | "mythicmobs" | "mythic" => "crucible",
        "executableitems" | "ei" => "executableitems",
        "ecoitems" | "eco" => "ecoitems",
        "myitems" | "myitem" => "myitems",
        _ => "mmoitems",
    }
}

fn collect_rpg_abilities(mi: &MmoItemExportSpec) -> Vec<MmoAbilityExportSpec> {
    let mut ab_list: Vec<MmoAbilityExportSpec> = mi
        .abilities
        .iter()
        .filter(|a| !a.ability_type.trim().is_empty())
        .cloned()
        .collect();
    if ab_list.is_empty() && !mi.ability_type.trim().is_empty() {
        ab_list.push(MmoAbilityExportSpec {
            ability_type: mi.ability_type.clone(),
            mode: mi.ability_mode.clone(),
            cooldown: mi.ability_cooldown,
            mana: mi.ability_mana,
            damage: mi.ability_damage,
        });
    }
    ab_list
}

fn rpg_item_give_command(spec: &CustomCardSpec, mi: &MmoItemExportSpec) -> Option<String> {
    if !mi.enabled {
        return None;
    }
    let raw_id = mi.item_id.trim();
    if raw_id.is_empty() {
        return None;
    }
    let id_up: String = raw_id
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() { c.to_ascii_uppercase() } else { '_' })
        .collect();
    let id_low = sanitize_slug(raw_id, "custom_item");
    match normalize_rpg_plugin(&mi.plugin) {
        "crucible" => Some(format!("/mm items give @p {} # MythicCrucible custom item -> {}\n", id_up, spec.id)),
        "executableitems" => Some(format!("/ei give @p {} 1 # ExecutableItems custom item -> {}\n", id_low, spec.id)),
        "ecoitems" => Some(format!("/ecoitems give @p {} 1 # EcoItems custom item -> {}\n", id_low, spec.id)),
        "myitems" => Some(format!("/myitems load {} @p # MyItems custom item -> {}\n", id_low, spec.id)),
        _ => {
            let t = mi.item_type.trim().to_ascii_uppercase();
            if t.is_empty() {
                None
            } else {
                Some(format!("/mi give {} {} # MMOItems custom item -> {}\n", t, id_up, spec.id))
            }
        }
    }
}

fn map_crucible_trigger(mode: &str) -> String {
    let m = mode.trim();
    if m.starts_with('~') {
        return m.to_string();
    }
    match m.to_ascii_uppercase().replace('-', "_").as_str() {
        "LEFT_CLICK" | "SWING" => "~onSwing".into(),
        "ATTACK" => "~onAttack".into(),
        "ON_HIT" | "DAMAGED" => "~onDamaged".into(),
        "SHIFT_RIGHT_CLICK" | "SNEAK" | "CROUCH" => "~onCrouch".into(),
        "SHIFT_LEFT_CLICK" => "~onSwing".into(),
        "KILL" => "~onKill".into(),
        "BREAK" => "~onBlockBreak".into(),
        _ => "~onUse".into(),
    }
}

fn map_ei_activator_option(mode: &str) -> String {
    let up = mode.trim().to_ascii_uppercase().replace('-', "_");
    if up.starts_with("PLAYER_") {
        return up;
    }
    match up.as_str() {
        "LEFT_CLICK" | "~ONSWING" => "PLAYER_LEFT_CLICK".into(),
        "ATTACK" | "ON_HIT" | "~ONATTACK" | "~ONDAMAGED" => "PLAYER_HIT_ENTITY".into(),
        "SHIFT_RIGHT_CLICK" | "~ONCROUCH" => "PLAYER_SHIFT_RIGHT_CLICK".into(),
        "SHIFT_LEFT_CLICK" => "PLAYER_SHIFT_LEFT_CLICK".into(),
        "SNEAK" => "PLAYER_SNEAK".into(),
        "KILL" | "~ONKILL" => "PLAYER_KILL_ENTITY".into(),
        "BREAK" | "~ONBLOCKBREAK" => "PLAYER_BLOCK_BREAK".into(),
        _ => "PLAYER_RIGHT_CLICK".into(),
    }
}

fn map_eco_trigger(mode: &str) -> String {
    let low = mode.trim().to_ascii_lowercase().replace('-', "_");
    match low.as_str() {
        "alt_click" | "right_click" | "shift_right_click" | "~onuse" | "player_right_click" => "alt_click".into(),
        "swing" | "left_click" | "shift_left_click" | "~onswing" | "player_left_click" => "swing".into(),
        "melee_attack" | "attack" | "~onattack" | "player_hit_entity" => "melee_attack".into(),
        "take_damage" | "on_hit" | "~ondamaged" => "take_damage".into(),
        "kill" | "~onkill" | "player_kill_entity" => "kill".into(),
        "mine_block" | "break" | "~onblockbreak" | "player_block_break" => "mine_block".into(),
        "toggle_sneak" | "sneak" | "~oncrouch" | "player_sneak" => "toggle_sneak".into(),
        _ => "alt_click".into(),
    }
}

/// Generate ready-to-drop RPG plugin custom item YAML files for every card with `mmo_item.enabled == true`.
/// Supports:
/// - `mmoitems` -> `MMOItems/item/<type>.yml`
/// - `crucible` -> `MythicMobs/Items/<id>.yml`
/// - `executableitems` -> `ExecutableItems/items/<id>.yml`
/// - `ecoitems` -> `EcoItems/items/<id>.yml`
/// - `myitems` -> `MyItems/Items/<id>.yml`
fn build_mmoitems_item_yamls(custom_cards: &[CustomCardSpec]) -> Vec<(String, String)> {
    let mut mmo_by_type: BTreeMap<String, Vec<(&CustomCardSpec, &MmoItemExportSpec)>> = BTreeMap::new();
    let mut out: Vec<(String, String)> = Vec::new();

    for spec in custom_cards {
        let Some(ref mi) = spec.mmo_item else { continue };
        if !mi.enabled {
            continue;
        }
        let item_id_raw = mi.item_id.trim();
        if item_id_raw.is_empty() {
            continue;
        }
        let plugin = normalize_rpg_plugin(&mi.plugin);
        if plugin == "mmoitems" {
            let item_type = sanitize_slug(&mi.item_type, "sword");
            mmo_by_type.entry(item_type).or_default().push((spec, mi));
            continue;
        }

        let id_up: String = item_id_raw
            .chars()
            .map(|c| if c.is_ascii_alphanumeric() { c.to_ascii_uppercase() } else { '_' })
            .collect();
        let id_low = sanitize_slug(item_id_raw, "custom_item");
        let mat = if spec.material.trim().is_empty() {
            "NETHERITE_SWORD".to_string()
        } else {
            spec.material.trim().trim_start_matches("minecraft:").to_ascii_uppercase()
        };
        let mat_low = mat.to_ascii_lowercase();
        let name = if mi.display_name.trim().is_empty() {
            spec.id.clone()
        } else {
            mi.display_name.trim().replace('\'', "''")
        };
        let lore_lines: Vec<&str> = mi.lore.iter().map(|s| s.trim()).filter(|s| !s.is_empty()).collect();
        let ab_list = collect_rpg_abilities(mi);

        match plugin {
            "crucible" => {
                let mut y = format!(
                    "# MythicCrucible / MythicMobs Custom Item generated by KaizerHUD Studio\n\
                     # Drop into plugins/MythicMobs/Items/{id}.yml and run /mm reload (then /kcore reload)\n\n",
                    id = id_low
                );
                y.push_str(&format!("{id}:\n  Id: {mat}\n  Display: '{name}'\n", id = id_up, mat = mat, name = name));
                if !spec.item_model.trim().is_empty() {
                    y.push_str(&format!("  ItemModel: '{}'\n", spec.item_model.trim().replace('\'', "''")));
                }
                if !lore_lines.is_empty() {
                    y.push_str("  Lore:\n");
                    for line in &lore_lines {
                        y.push_str(&format!("    - '{}'\n", line.replace('\'', "''")));
                    }
                }
                y.push_str("  Options:\n    Unbreakable: true\n");
                if mi.attack_damage.is_some() || mi.attack_speed.is_some() || mi.max_health.is_some() {
                    y.push_str("  Attributes:\n    MainHand:\n");
                    if let Some(v) = mi.attack_damage {
                        y.push_str(&format!("      Damage: {}\n", v));
                    }
                    if let Some(v) = mi.attack_speed {
                        y.push_str(&format!("      AttackSpeed: {}\n", v));
                    }
                    if let Some(v) = mi.max_health {
                        y.push_str(&format!("      Health: {}\n", v));
                    }
                }
                if !ab_list.is_empty() {
                    y.push_str("  Skills:\n");
                    const CRUCIBLE_BUILTINS: &[&str] = &[
                        "damage", "ignite", "lightning", "heal", "leap", "lunge", "potion",
                        "pull", "push", "teleport", "explosion", "shootfireball", "projectile",
                        "throw", "forcepull", "shieldpercent",
                    ];
                    for ab in &ab_list {
                        let raw_sk = ab.ability_type.trim().replace(' ', "_");
                        let sk_low = raw_sk.to_ascii_lowercase();
                        let trig = map_crucible_trigger(&ab.mode);
                        let cd_opt = ab.cooldown.map(|c| format!(";cd={}", c)).unwrap_or_default();
                        if CRUCIBLE_BUILTINS.contains(&sk_low.as_str()) {
                            let arg = match sk_low.as_str() {
                                "damage" => format!("a={}", ab.damage.unwrap_or(10.0)),
                                "heal" => format!("a={}", ab.damage.unwrap_or(6.0)),
                                "ignite" => "ticks=80".to_string(),
                                "explosion" => "yield=2;bd=false;fd=false".to_string(),
                                "leap" => "v=180".to_string(),
                                "lunge" => "velocity=1.4;velocityY=0.4".to_string(),
                                "potion" => "type=SPEED;duration=100;level=1".to_string(),
                                _ => String::new(),
                            };
                            let inner = if arg.is_empty() {
                                cd_opt.trim_start_matches(';').to_string()
                            } else {
                                format!("{}{}", arg, cd_opt)
                            };
                            if inner.is_empty() {
                                y.push_str(&format!("    - {sk} @target {trig}\n", sk = sk_low, trig = trig));
                            } else {
                                y.push_str(&format!("    - {sk}{{{inner}}} @target {trig}\n", sk = sk_low, inner = inner, trig = trig));
                            }
                        } else {
                            y.push_str(&format!("    - skill{{s={sk}{cd}}} @target {trig}\n", sk = raw_sk, cd = cd_opt, trig = trig));
                        }
                    }
                }
                out.push((format!("MythicMobs/Items/{}.yml", id_low), y));
            }
            "executableitems" => {
                let mut y = format!(
                    "# ExecutableItems Custom Item generated by KaizerHUD Studio\n\
                     # Drop into plugins/ExecutableItems/items/{id}.yml and run /ei reload (then /kcore reload)\n\n",
                    id = id_low
                );
                y.push_str(&format!("name: '{name}'\nmaterial: {mat}\n", name = name, mat = mat));
                if !spec.item_model.trim().is_empty() {
                    y.push_str(&format!("itemModel: '{}'\n", spec.item_model.trim().replace('\'', "''")));
                }
                if !lore_lines.is_empty() {
                    y.push_str("lore:\n");
                    for line in &lore_lines {
                        y.push_str(&format!("  - '{}'\n", line.replace('\'', "''")));
                    }
                }
                y.push_str("unbreakable: true\n");
                y.push_str(&format!("nbt:\n  - 'STRING::kaizer_item_id::{}'\n", id_low));
                let mut attrs: Vec<(&str, f64)> = Vec::new();
                if let Some(v) = mi.attack_damage {
                    attrs.push(("GENERIC_ATTACK_DAMAGE", v));
                }
                if let Some(v) = mi.attack_speed {
                    attrs.push(("GENERIC_ATTACK_SPEED", v));
                }
                if let Some(v) = mi.max_health {
                    attrs.push(("GENERIC_MAX_HEALTH", v));
                }
                if !attrs.is_empty() {
                    y.push_str("attributes:\n");
                    for (ai, (attr_name, val)) in attrs.iter().enumerate() {
                        y.push_str(&format!(
                            "  attribute{idx}:\n    attribute: {attr}\n    operation: ADD_NUMBER\n    amount: {val}\n    slot: HAND\n",
                            idx = ai,
                            attr = attr_name,
                            val = val
                        ));
                    }
                }
                if !ab_list.is_empty() {
                    y.push_str("activators:\n");
                    for (ai, ab) in ab_list.iter().enumerate() {
                        let sk = ab.ability_type.trim().replace('\'', "''");
                        let sk_up = sk.to_ascii_uppercase();
                        let opt = map_ei_activator_option(&ab.mode);
                        let cd = ab.cooldown.unwrap_or(0.0).max(0.0).round() as u32;
                        let cmd = match sk_up.as_str() {
                            "DAMAGE" => format!("DAMAGE {}", ab.damage.unwrap_or(10.0)),
                            "HEAL" => format!("HEAL {}", ab.damage.unwrap_or(6.0)),
                            "BURN" => "BURN 80".to_string(),
                            "LIGHTNING" | "STRIKE_LIGHTNING" => "LIGHTNING".to_string(),
                            "LAUNCH" => "LAUNCH 1.2".to_string(),
                            "JUMP" => "JUMP 1.2".to_string(),
                            "DASH" => "DASH 1.5".to_string(),
                            "EXPLOSION" => "EXPLOSION 2 false false".to_string(),
                            "FIREBALL" => "FIREBALL".to_string(),
                            "TELEPORT" => "TELEPORT 8".to_string(),
                            "VEIN_BREAKER" => "VEIN_BREAKER 16".to_string(),
                            "SMELT" => "SMELT".to_string(),
                            _ => sk.clone(),
                        };
                        y.push_str(&format!(
                            "  activator{idx}:\n    name: '{sk}'\n    option: {opt}\n    usageModification: 0\n    cooldownOptions:\n      cooldown: {cd}\n    playerCommands:\n      - '{cmd}'\n",
                            idx = ai,
                            sk = sk,
                            opt = opt,
                            cd = cd,
                            cmd = cmd
                        ));
                    }
                }
                out.push((format!("ExecutableItems/items/{}.yml", id_low), y));
            }
            "ecoitems" => {
                let mut y = format!(
                    "# EcoItems Custom Item generated by KaizerHUD Studio\n\
                     # Drop into plugins/EcoItems/items/{id}.yml and run /ecoitems reload (then /kcore reload)\n\n",
                    id = id_low
                );
                let item_line = if spec.item_model.trim().is_empty() {
                    format!("{} unbreakable", mat_low)
                } else {
                    format!("{} unbreakable item_model:{}", mat_low, spec.item_model.trim())
                };
                y.push_str(&format!(
                    "item:\n  item: {item_line}\n  display-name: '{name}'\n",
                    item_line = item_line,
                    name = name
                ));
                if !lore_lines.is_empty() {
                    y.push_str("  lore:\n");
                    for line in &lore_lines {
                        y.push_str(&format!("    - '{}'\n", line.replace('\'', "''")));
                    }
                }
                y.push_str("slot: mainhand\n");
                let mut effects = String::new();
                if let Some(v) = mi.attack_damage {
                    effects.push_str(&format!("  - id: bonus_damage\n    args:\n      damage: {}\n    triggers:\n      - melee_attack\n", v));
                }
                if let Some(v) = mi.max_health {
                    effects.push_str(&format!("  - id: bonus_health\n    args:\n      health: {}\n", v));
                }
                if let Some(v) = mi.crit_chance {
                    effects.push_str(&format!("  - id: crit_multiplier\n    args:\n      multiplier: 1.5\n      chance: {}\n    triggers:\n      - melee_attack\n", v));
                }
                const ECO_BUILTINS: &[&str] = &[
                    "bonus_damage", "damage_multiplier", "crit_multiplier", "lifesteal", "give_health",
                    "potion_effect", "ignite", "strike_lightning", "launch", "pull_in",
                    "knockback_multiplier", "aoe", "drill", "vein_mine", "auto_smelt",
                    "telekinesis", "give_xp", "run_player_command", "play_sound", "spawn_particle",
                ];
                for ab in &ab_list {
                    let sk = ab.ability_type.trim().replace('\'', "''");
                    let sk_low = sk.to_ascii_lowercase().replace(' ', "_");
                    let trig = map_eco_trigger(&ab.mode);
                    if ECO_BUILTINS.contains(&sk_low.as_str()) {
                        effects.push_str(&format!("  - id: {}\n    args:\n", sk_low));
                        match sk_low.as_str() {
                            "bonus_damage" => effects.push_str(&format!("      damage: {}\n", ab.damage.unwrap_or(10.0))),
                            "damage_multiplier" => effects.push_str("      multiplier: 1.25\n"),
                            "crit_multiplier" => effects.push_str("      multiplier: 1.5\n"),
                            "lifesteal" => effects.push_str("      percent: 15\n"),
                            "give_health" => effects.push_str(&format!("      amount: {}\n", ab.damage.unwrap_or(4.0))),
                            "ignite" => effects.push_str("      ticks: 80\n"),
                            "strike_lightning" => effects.push_str(&format!("      damage: {}\n", ab.damage.unwrap_or(8.0))),
                            "launch" => effects.push_str("      velocity: 1.2\n"),
                            "pull_in" => effects.push_str("      velocity: 1.0\n"),
                            "vein_mine" => effects.push_str("      limit: 16\n"),
                            "drill" => effects.push_str("      amount: 3\n"),
                            _ => effects.push_str("      amount: 1\n"),
                        }
                    } else {
                        effects.push_str(&format!("  - id: {}\n    args:\n      amount: 1\n", sk_low));
                    }
                    if let Some(cd) = ab.cooldown {
                        effects.push_str(&format!("      cooldown: {}\n", cd));
                    }
                    effects.push_str(&format!("    triggers:\n      - {}\n", trig));
                }
                if !effects.is_empty() {
                    y.push_str("effects:\n");
                    y.push_str(&effects);
                } else {
                    y.push_str("effects: []\n");
                }
                y.push_str("conditions: []\n");
                out.push((format!("EcoItems/items/{}.yml", id_low), y));
            }
            "myitems" => {
                let mut y = format!(
                    "# MyItems Custom Item generated by KaizerHUD Studio\n\
                     # Drop into plugins/MyItems/Items/{id}.yml and run /myitems reload (then /kcore reload)\n\n",
                    id = id_low
                );
                y.push_str(&format!("{id}:\n  Material: {mat}\n  DisplayName: '{name}'\n", id = id_up, mat = mat, name = name));
                if !spec.item_model.trim().is_empty() {
                    y.push_str(&format!("  ItemModel: '{}'\n", spec.item_model.trim().replace('\'', "''")));
                }
                if !lore_lines.is_empty() {
                    y.push_str("  Lore:\n");
                    for line in &lore_lines {
                        y.push_str(&format!("    - '{}'\n", line.replace('\'', "''")));
                    }
                }
                let has_stats = mi.attack_damage.is_some()
                    || mi.crit_chance.is_some()
                    || mi.max_health.is_some()
                    || mi.required_level.unwrap_or(0) > 0;
                if has_stats {
                    y.push_str("  Stats:\n");
                    if let Some(v) = mi.attack_damage {
                        y.push_str(&format!("    Damage: '{0}-{0}'\n", v));
                    }
                    if let Some(v) = mi.crit_chance {
                        y.push_str(&format!("    CriticalChance: {}\n", v));
                    }
                    if let Some(v) = mi.max_health {
                        y.push_str(&format!("    MaxHealth: {}\n", v));
                    }
                    if let Some(rl) = mi.required_level {
                        if rl > 0 {
                            y.push_str(&format!("    Level: {}\n", rl));
                        }
                    }
                }
                if !ab_list.is_empty() {
                    y.push_str("  Abilities:\n");
                    for ab in &ab_list {
                        let sk = ab.ability_type.trim().to_ascii_uppercase().replace(' ', "_");
                        let trig = if ab.mode.trim().is_empty() { "RIGHT_CLICK".to_string() } else { ab.mode.trim().to_ascii_uppercase() };
                        let cd = ab.cooldown.unwrap_or(10.0);
                        y.push_str(&format!("    - '{}:{}:{}'\n", sk, trig, cd));
                    }
                }
                y.push_str(&format!("  NBT:\n    kaizer_myitems_id: '{}'\n", id_low));
                out.push((format!("MyItems/Items/{}.yml", id_low), y));
            }
            _ => {}
        }
    }

    for (type_low, entries) in mmo_by_type {
        let mut y = format!(
            "# MMOItems Custom Items generated by KaizerHUD Studio Tooltip Designer\n\
             # Merge into plugins/MMOItems/item/{t}.yml and run /mi reload (then /kcore reload)\n\n",
            t = type_low
        );
        for (spec, mi) in entries {
            let id_up = mi
                .item_id
                .trim()
                .chars()
                .map(|c| if c.is_ascii_alphanumeric() { c.to_ascii_uppercase() } else { '_' })
                .collect::<String>();
            let mat = if spec.material.trim().is_empty() {
                "NETHERITE_SWORD".to_string()
            } else {
                spec.material.trim().trim_start_matches("minecraft:").to_ascii_uppercase()
            };
            let name = if mi.display_name.trim().is_empty() {
                spec.id.clone()
            } else {
                mi.display_name.trim().replace('\'', "''")
            };
            y.push_str(&format!("{id}:\n  base:\n    material: {mat}\n    name: '{name}'\n", id = id_up, mat = mat, name = name));
            if !spec.item_model.trim().is_empty() {
                y.push_str(&format!("    item-model: '{}'\n", spec.item_model.trim().replace('\'', "''")));
            }
            if !mi.tier.trim().is_empty() {
                y.push_str(&format!("    tier: {}\n", mi.tier.trim().to_ascii_uppercase()));
            }
            if let Some(rl) = mi.required_level {
                if rl > 0 {
                    y.push_str(&format!("    required-level: {}\n", rl));
                }
            }
            if let Some(v) = mi.attack_damage {
                y.push_str(&format!("    attack-damage: {}\n", v));
            }
            if let Some(v) = mi.crit_chance {
                y.push_str(&format!("    critical-strike-chance: {}\n", v));
            }
            if let Some(v) = mi.attack_speed {
                y.push_str(&format!("    attack-speed: {}\n", v));
            }
            if let Some(v) = mi.max_health {
                y.push_str(&format!("    max-health: {}\n", v));
            }
            let lore_lines: Vec<&str> = mi.lore.iter().map(|s| s.trim()).filter(|s| !s.is_empty()).collect();
            if !lore_lines.is_empty() {
                y.push_str("    lore:\n");
                for line in lore_lines {
                    y.push_str(&format!("      - '{}'\n", line.replace('\'', "''")));
                }
            }
            let ab_list = collect_rpg_abilities(mi);
            if !ab_list.is_empty() {
                y.push_str("    ability:\n");
                for (ai, ab) in ab_list.iter().enumerate() {
                    let ab_type = ab.ability_type.trim().to_ascii_uppercase().replace(' ', "_");
                    let ab_mode = if ab.mode.trim().is_empty() {
                        "RIGHT_CLICK".to_string()
                    } else {
                        ab.mode.trim().to_ascii_uppercase().replace('-', "_").replace(' ', "_")
                    };
                    y.push_str(&format!("      ability{}:\n", ai + 1));
                    y.push_str(&format!("        type: {}\n", ab_type));
                    y.push_str(&format!("        mode: {}\n", ab_mode));
                    if let Some(cd) = ab.cooldown {
                        y.push_str(&format!("        cooldown: {}\n", cd));
                    }
                    if let Some(mana) = ab.mana {
                        y.push_str(&format!("        mana: {}\n", mana));
                    }
                    if let Some(dmg) = ab.damage {
                        y.push_str(&format!("        damage: {}\n", dmg));
                    }
                }
            }
            y.push('\n');
        }
        out.push((format!("MMOItems/item/{}.yml", type_low), y));
    }
    out
}

/// Export a complete cross-platform tooltip bundle (Java target RP/plugin files + Bedrock `.mcpack` +
/// `KaizerCore/tooltips.yml` + `/minecraft:give` test commands) for ANY Java plugin ecosystem:
/// `"vanilla" | "itemsadder" | "craftengine" | "nexo" | "oraxen"`.
pub fn export_tooltip_bundle(
    cfg: &TooltipConfig,
    fonts: &BTreeMap<u32, FontGlyph>,
    space: &HashMap<char, i32>,
    vfs: Option<&PackVfs>,
    target_plugin: &str,
    out_dir: &std::path::Path,
) -> Result<Value, String> {
    let target = match target_plugin.trim().to_ascii_lowercase().as_str() {
        "ia" | "itemsadder" => "itemsadder",
        "ce" | "craftengine" => "craftengine",
        "nexo" => "nexo",
        "oraxen" => "oraxen",
        _ => "vanilla",
    };
    let (styles, cards) = collect_styles_and_cards(cfg, vfs);
    std::fs::create_dir_all(out_dir).map_err(|e| format!("create out_dir failed: {}", e))?;

    // 1. Bedrock .mcpack (v3 unified pack with valid manifest.json)
    let mut brp: indexmap::IndexMap<String, Vec<u8>> = indexmap::IndexMap::new();
    let mut cfg_export = cfg.clone();
    cfg_export.initialized = false; // ensure styles/cards/rpg_bg are always emitted in standalone export
    apply_to_pack_with_vfs(&mut brp, &cfg_export, fonts, space, vfs);
    if !brp.contains_key(MANIFEST_PATH) {
        // Ensure Mode C built-in RPG frame pack still emits valid manifest + ui_common even with 0 custom styles/cards
        brp.insert(format!("{}/rpg_bg.png", TEX_DIR), rpg_bg_png());
        brp.insert(
            format!("{}/rpg_bg.json", TEX_DIR),
            serde_json::to_vec_pretty(&json!({ "nineslice_size": [4, 5, 4, 4], "base_size": [24, 24] })).unwrap_or_default(),
        );
        let mut obj = Map::new();
        obj.insert("namespace".into(), json!("common"));
        obj.extend(build_ui_common_unified(&cfg_export, None, &styles, &cards));
        brp.insert(UI_COMMON_PATH.into(), serde_json::to_vec_pretty(&Value::Object(obj)).unwrap_or_default());
        brp.insert(
            MANIFEST_PATH.into(),
            serde_json::to_vec_pretty(&build_manifest_v3(&cfg_export, None, None, &styles, &cards)).unwrap_or_default(),
        );
    }
    let b_manifest = crate::j2b::pack::build_manifest("KaizerTooltips", "KaizerHUD Studio Cross-Platform Tooltips v3");
    brp.insert("manifest.json".into(), serde_json::to_vec_pretty(&b_manifest).unwrap_or_default());
    let mcpack_bytes = crate::j2b::pack::zip_entries(&brp, true)?;
    let mcpack_path = out_dir.join("kaizer_tooltips_bedrock.mcpack");
    std::fs::write(&mcpack_path, &mcpack_bytes).map_err(|e| format!("write mcpack failed: {}", e))?;

    // 2. Java assets packaged for the selected target plugin
    let (mut java_assets, card_meta) = build_java_tooltip_assets(cfg, &styles, &cards);
    let pack_mcmeta = serde_json::to_vec_pretty(&json!({
        "pack": {
            "pack_format": 46,
            "supported_formats": { "min_inclusive": 34, "max_inclusive": 99 },
            "description": "KaizerHUD Studio Cross-Platform Tooltips"
        }
    }))
    .unwrap_or_default();

    let java_output_path: String;
    match target {
        "itemsadder" => {
            let rp_root = out_dir.join("ItemsAdder").join("contents").join("kaizer_tooltips").join("resourcepack");
            for (rel, bytes) in &java_assets {
                let dst = rp_root.join(rel);
                if let Some(p) = dst.parent() {
                    let _ = std::fs::create_dir_all(p);
                }
                std::fs::write(&dst, bytes).map_err(|e| format!("write {} failed: {}", rel, e))?;
            }
            java_output_path = out_dir.join("ItemsAdder").join("contents").join("kaizer_tooltips").to_string_lossy().to_string();
        }
        "craftengine" => {
            let rp_root = out_dir.join("CraftEngine").join("resources").join("kaizer_tooltips").join("resourcepack");
            for (rel, bytes) in &java_assets {
                let dst = rp_root.join(rel);
                if let Some(p) = dst.parent() {
                    let _ = std::fs::create_dir_all(p);
                }
                std::fs::write(&dst, bytes).map_err(|e| format!("write {} failed: {}", rel, e))?;
            }
            java_output_path = out_dir.join("CraftEngine").join("resources").join("kaizer_tooltips").to_string_lossy().to_string();
        }
        "nexo" => {
            java_assets.insert("pack.mcmeta".into(), pack_mcmeta);
            let nexo_zip_bytes = crate::j2b::pack::zip_entries(&java_assets, true)?;
            let nexo_zip = out_dir.join("Nexo").join("pack").join("external_packs").join("kaizer_tooltips.zip");
            if let Some(p) = nexo_zip.parent() {
                let _ = std::fs::create_dir_all(p);
            }
            std::fs::write(&nexo_zip, &nexo_zip_bytes).map_err(|e| format!("write nexo zip failed: {}", e))?;
            java_output_path = out_dir.join("Nexo").to_string_lossy().to_string();
        }
        "oraxen" => {
            let rp_root = out_dir.join("Oraxen").join("pack");
            for (rel, bytes) in &java_assets {
                let dst = rp_root.join(rel);
                if let Some(p) = dst.parent() {
                    let _ = std::fs::create_dir_all(p);
                }
                std::fs::write(&dst, bytes).map_err(|e| format!("write {} failed: {}", rel, e))?;
            }
            java_output_path = out_dir.join("Oraxen").to_string_lossy().to_string();
        }
        _ => {
            java_assets.insert("pack.mcmeta".into(), pack_mcmeta);
            let zip_bytes = crate::j2b::pack::zip_entries(&java_assets, true)?;
            let zp = out_dir.join("kaizer_tooltips_java.zip");
            std::fs::write(&zp, &zip_bytes).map_err(|e| format!("write java zip failed: {}", e))?;
            java_output_path = zp.to_string_lossy().to_string();
        }
    }

    if let Some((rel_yml, yml_content)) = build_plugin_item_yaml(target, &styles, &card_meta) {
        let dst = out_dir.join(rel_yml);
        if let Some(p) = dst.parent() {
            let _ = std::fs::create_dir_all(p);
        }
        std::fs::write(&dst, yml_content).map_err(|e| format!("write plugin yaml failed: {}", e))?;
    }
    let mmo_yamls = build_mmoitems_item_yamls(&cfg.custom_cards);
    for (rel_yml, yml_content) in &mmo_yamls {
        let dst = out_dir.join(rel_yml);
        if let Some(p) = dst.parent() {
            let _ = std::fs::create_dir_all(p);
        }
        std::fs::write(&dst, yml_content).map_err(|e| format!("write {} failed: {}", rel_yml, e))?;
    }

    // 3. KaizerCore/tooltips.yml + KaizerCore/kaizer_tooltips.json (so even Java-only servers without Geyser load live overlays!)
    let kc_dir = out_dir.join("KaizerCore");
    std::fs::create_dir_all(&kc_dir).map_err(|e| format!("create KaizerCore dir failed: {}", e))?;
    let yml_path = kc_dir.join("tooltips.yml");
    std::fs::write(&yml_path, render_tooltips_yml(&cfg.rules)).map_err(|e| format!("write tooltips.yml failed: {}", e))?;
    if let Some(man_bytes) = brp.get(MANIFEST_PATH) {
        let _ = std::fs::write(kc_dir.join("kaizer_tooltips.json"), man_bytes);
    }

    // 4. Ready-to-run /minecraft:give test commands
    let mut cmds = String::from("# Ready-to-test Vanilla /minecraft:give commands (Java 1.21.2+ & Bedrock via KaizerCore)\n\n");
    for st in &styles {
        cmds.push_str(&format!(
            "/minecraft:give @p minecraft:netherite_sword[custom_name={{text:\"{id} Blade\",color:\"gold\",italic:false}},lore=[{{text:\"Live dynamic stats + 9-slice frame\",color:\"gray\",italic:false}}],tooltip_style=\"{id}\"]\n",
            id = st.id
        ));
    }
    for (slug, font, seq, blanks, mat, model, tt_style) in &card_meta {
        let escaped_seq: String = seq.chars().map(|c| format!("\\u{:04x}", c as u32)).collect();
        let pad_lines = ",\"\"".repeat((*blanks).min(48) as usize);
        let mat_low = mat.to_ascii_lowercase();
        let model_comp = if model.is_empty() { String::new() } else { format!(",item_model=\"{}\"", model) };
        cmds.push_str(&format!(
            "/minecraft:give @p minecraft:{mat_low}[item_name=\"\",lore=[{{text:\"{seq}\",font:\"{font}\",color:\"#fdfefc\",italic:false,shadow_color:0}}{pad}],tooltip_style=\"{tt_style}\"{model_comp}] # {slug}\n",
            mat_low = mat_low,
            seq = escaped_seq,
            font = font,
            pad = pad_lines,
            tt_style = tt_style,
            model_comp = model_comp,
            slug = slug
        ));
    }
    for spec in &cfg.custom_cards {
        if let Some(ref mi) = spec.mmo_item {
            if let Some(cmd) = rpg_item_give_command(spec, mi) {
                cmds.push_str(&cmd);
            }
        }
    }
    let cmds_path = out_dir.join("give_commands.txt");
    std::fs::write(&cmds_path, cmds).map_err(|e| format!("write give_commands.txt failed: {}", e))?;

    Ok(json!({
        "targetPlugin": target,
        "outDir": out_dir.to_string_lossy(),
        "javaPath": java_output_path,
        "bedrockPath": mcpack_path.to_string_lossy(),
        "tooltipsYmlPath": yml_path.to_string_lossy(),
        "commandsPath": cmds_path.to_string_lossy(),
        "stylesCount": styles.len(),
        "cardsCount": cards.len(),
        "rulesCount": cfg.rules.len(),
    }))
}

/// Export the complete tooltip bundle as a single server-ready `.zip` archive (matching HUD / GUI / DLG):
/// - `plugins/KaizerCore/tooltips.yml`
/// - `<geyser_packs_dir>/KaizerTooltips.mcpack`
/// - `plugins/<ItemsAdder|CraftEngine|Nexo|Oraxen>/...` (or `KaizerTooltips_java_pack.zip` for Vanilla)
/// - `give_commands.txt` + `README.txt`
pub fn export_tooltip_bundle_zip(
    cfg: &TooltipConfig,
    fonts: &BTreeMap<u32, FontGlyph>,
    space: &HashMap<char, i32>,
    vfs: Option<&PackVfs>,
    target_plugin: &str,
    geyser_platform: Option<&str>,
    zip_path: &std::path::Path,
) -> Result<Value, String> {
    let target = match target_plugin.trim().to_ascii_lowercase().as_str() {
        "ia" | "itemsadder" => "itemsadder",
        "ce" | "craftengine" => "craftengine",
        "nexo" => "nexo",
        "oraxen" => "oraxen",
        _ => "vanilla",
    };
    let (styles, cards) = collect_styles_and_cards(cfg, vfs);
    let mut bundle: indexmap::IndexMap<String, Vec<u8>> = indexmap::IndexMap::new();

    // 1. Bedrock .mcpack placed in the user's chosen Geyser packs directory
    let mut brp: indexmap::IndexMap<String, Vec<u8>> = indexmap::IndexMap::new();
    let mut cfg_export = cfg.clone();
    cfg_export.initialized = false;
    apply_to_pack_with_vfs(&mut brp, &cfg_export, fonts, space, vfs);
    if !brp.contains_key(MANIFEST_PATH) {
        brp.insert(format!("{}/rpg_bg.png", TEX_DIR), rpg_bg_png());
        brp.insert(
            format!("{}/rpg_bg.json", TEX_DIR),
            serde_json::to_vec_pretty(&json!({ "nineslice_size": [4, 5, 4, 4], "base_size": [24, 24] })).unwrap_or_default(),
        );
        let mut obj = Map::new();
        obj.insert("namespace".into(), json!("common"));
        obj.extend(build_ui_common_unified(&cfg_export, None, &styles, &cards));
        brp.insert(UI_COMMON_PATH.into(), serde_json::to_vec_pretty(&Value::Object(obj)).unwrap_or_default());
        brp.insert(
            MANIFEST_PATH.into(),
            serde_json::to_vec_pretty(&build_manifest_v3(&cfg_export, None, None, &styles, &cards)).unwrap_or_default(),
        );
    }
    let b_manifest = crate::j2b::pack::build_manifest("KaizerTooltips", "KaizerHUD Studio Cross-Platform Tooltips v3");
    brp.insert("manifest.json".into(), serde_json::to_vec_pretty(&b_manifest).unwrap_or_default());
    let mcpack_bytes = crate::j2b::pack::zip_entries(&brp, true)?;
    let geyser_dir = crate::export::geyser_packs_dir(geyser_platform);
    let bedrock_entry = format!("{}/KaizerTooltips.mcpack", geyser_dir);
    bundle.insert(bedrock_entry.clone(), mcpack_bytes);

    // 2. Java assets packaged for the target plugin (under plugins/ so the user drags straight onto their server)
    let (mut java_assets, card_meta) = build_java_tooltip_assets(cfg, &styles, &cards);
    let pack_mcmeta = serde_json::to_vec_pretty(&json!({
        "pack": {
            "pack_format": 46,
            "supported_formats": { "min_inclusive": 34, "max_inclusive": 99 },
            "description": "KaizerHUD Studio Cross-Platform Tooltips"
        }
    }))
    .unwrap_or_default();

    let java_entry: String;
    match target {
        "itemsadder" => {
            for (rel, bytes) in &java_assets {
                bundle.insert(format!("plugins/ItemsAdder/contents/kaizer_tooltips/resourcepack/{}", rel), bytes.clone());
            }
            java_entry = "plugins/ItemsAdder/contents/kaizer_tooltips/".into();
        }
        "craftengine" => {
            for (rel, bytes) in &java_assets {
                bundle.insert(format!("plugins/CraftEngine/resources/kaizer_tooltips/resourcepack/{}", rel), bytes.clone());
            }
            java_entry = "plugins/CraftEngine/resources/kaizer_tooltips/".into();
        }
        "nexo" => {
            java_assets.insert("pack.mcmeta".into(), pack_mcmeta);
            let nexo_zip_bytes = crate::j2b::pack::zip_entries(&java_assets, true)?;
            bundle.insert("plugins/Nexo/pack/external_packs/kaizer_tooltips.zip".into(), nexo_zip_bytes);
            java_entry = "plugins/Nexo/pack/external_packs/kaizer_tooltips.zip".into();
        }
        "oraxen" => {
            for (rel, bytes) in &java_assets {
                bundle.insert(format!("plugins/Oraxen/pack/{}", rel), bytes.clone());
            }
            java_entry = "plugins/Oraxen/pack/".into();
        }
        _ => {
            java_assets.insert("pack.mcmeta".into(), pack_mcmeta);
            let zip_bytes = crate::j2b::pack::zip_entries(&java_assets, true)?;
            bundle.insert("KaizerTooltips_java_pack.zip".into(), zip_bytes);
            java_entry = "KaizerTooltips_java_pack.zip".into();
        }
    }
    if let Some((rel_yml, yml_content)) = build_plugin_item_yaml(target, &styles, &card_meta) {
        bundle.insert(format!("plugins/{}", rel_yml), yml_content.into_bytes());
    }

    // 3. plugins/KaizerCore/tooltips.yml + plugins/KaizerCore/kaizer_tooltips.json (for Java-only & cross-platform live overlays)
    bundle.insert("plugins/KaizerCore/tooltips.yml".into(), render_tooltips_yml(&cfg.rules).into_bytes());
    if let Some(man_bytes) = brp.get(MANIFEST_PATH) {
        bundle.insert("plugins/KaizerCore/kaizer_tooltips.json".into(), man_bytes.clone());
    }
    // 3b. Optional MMOItems custom item configs (`plugins/MMOItems/item/<type>.yml`)
    let mmo_yamls = build_mmoitems_item_yamls(&cfg.custom_cards);
    for (rel_yml, yml_content) in &mmo_yamls {
        bundle.insert(format!("plugins/{}", rel_yml), yml_content.as_bytes().to_vec());
    }

    // 4. give_commands.txt
    let mut cmds = String::from("# Ready-to-test Vanilla /minecraft:give commands (Java 1.21.2+ & Bedrock via KaizerCore)\n\n");
    for st in &styles {
        cmds.push_str(&format!(
            "/minecraft:give @p minecraft:netherite_sword[custom_name={{text:\"{id} Blade\",color:\"gold\",italic:false}},lore=[{{text:\"Live dynamic stats + 9-slice frame\",color:\"gray\",italic:false}}],tooltip_style=\"{id}\"]\n",
            id = st.id
        ));
    }
    for (slug, font, seq, blanks, mat, model, tt_style) in &card_meta {
        let escaped_seq: String = seq.chars().map(|c| format!("\\u{:04x}", c as u32)).collect();
        let pad_lines = ",\"\"".repeat((*blanks).min(48) as usize);
        let mat_low = mat.to_ascii_lowercase();
        let model_comp = if model.is_empty() { String::new() } else { format!(",item_model=\"{}\"", model) };
        cmds.push_str(&format!(
            "/minecraft:give @p minecraft:{mat_low}[item_name=\"\",lore=[{{text:\"{seq}\",font:\"{font}\",color:\"#fdfefc\",italic:false,shadow_color:0}}{pad}],tooltip_style=\"{tt_style}\"{model_comp}] # {slug}\n",
            mat_low = mat_low,
            seq = escaped_seq,
            font = font,
            pad = pad_lines,
            tt_style = tt_style,
            model_comp = model_comp,
            slug = slug
        ));
    }
    for spec in &cfg.custom_cards {
        if let Some(ref mi) = spec.mmo_item {
            if let Some(cmd) = rpg_item_give_command(spec, mi) {
                cmds.push_str(&cmd);
            }
        }
    }
    bundle.insert("give_commands.txt".into(), cmds.into_bytes());

    // 5. README.txt
    let apply_step = match target {
        "itemsadder" => "Run /iazip (and /kcore reload) to rebuild your ItemsAdder resource pack.",
        "craftengine" => "Run /ce reload all (and /kcore reload) to rebuild your CraftEngine resource pack.",
        "nexo" => "Run /nexo reload all (and /kcore reload) to include external_packs/kaizer_tooltips.zip.",
        "oraxen" => "Run /o reload all (and /kcore reload) to rebuild your Oraxen resource pack.",
        _ => "Merge KaizerTooltips_java_pack.zip into your server resource pack and run /kcore reload.",
    };
    let readme = format!(
        "KaizerHUD Studio — Cross-Platform Tooltip Bundle\n\
         ================================================\n\n\
         1. Extract plugins/ onto your server (Geyser pack: {bedrock}).\n\
         2. {apply}\n\
         3. Restart Geyser so Bedrock players load KaizerTooltips.mcpack.\n\
         4. Test in-game with commands from give_commands.txt, or update live values with:\n\
            /kcore tooltip damage 240\n",
        bedrock = bedrock_entry,
        apply = apply_step
    );
    bundle.insert("README.txt".into(), readme.into_bytes());

    let final_zip = crate::j2b::pack::zip_entries(&bundle, true)?;
    if let Some(p) = zip_path.parent() {
        let _ = std::fs::create_dir_all(p);
    }
    std::fs::write(zip_path, &final_zip).map_err(|e| format!("write zip failed: {}", e))?;

    Ok(json!({
        "targetPlugin": target,
        "outDir": zip_path.to_string_lossy(),
        "zipPath": zip_path.to_string_lossy(),
        "javaPath": java_entry,
        "bedrockPath": bedrock_entry,
        "tooltipsYmlPath": "plugins/KaizerCore/tooltips.yml",
        "commandsPath": "give_commands.txt",
        "stylesCount": styles.len(),
        "cardsCount": cards.len(),
        "rulesCount": cfg.rules.len(),
    }))
}

// ── Tooltip Studio project storage (multi-project, same pattern as GUI / Dialogue Studio) ──

/// Tooltip Studio projects live in their own folder `<app data>/tooltip_projects/`
/// (HUD: `projects/`, GUI: `gui_projects/`, Dialogue: `dlg_projects/`).
pub struct TtState {
    storage: std::sync::Mutex<crate::storage::Storage>,
}

impl TtState {
    pub fn new(dir: std::path::PathBuf) -> Result<Self, String> {
        Ok(Self { storage: std::sync::Mutex::new(crate::storage::Storage::new(dir)?) })
    }
}

#[tauri::command]
pub fn tt_list_projects(state: tauri::State<TtState>) -> Result<Vec<Value>, String> {
    state.storage.lock().unwrap().list()
}

#[tauri::command]
pub fn tt_get_project(state: tauri::State<TtState>, id: String) -> Result<Value, String> {
    state.storage.lock().unwrap().get(&id)
}

#[tauri::command]
pub fn tt_create_project(state: tauri::State<TtState>, name: String, data: Value) -> Result<Value, String> {
    state.storage.lock().unwrap().create(&name, data)
}

#[tauri::command]
pub fn tt_update_project(state: tauri::State<TtState>, id: String, name: Option<String>, data: Value) -> Result<Value, String> {
    state.storage.lock().unwrap().update(&id, name.as_deref(), data)
}

#[tauri::command]
pub fn tt_delete_project(state: tauri::State<TtState>, id: String) -> Result<Value, String> {
    state.storage.lock().unwrap().delete(&id)
}

#[tauri::command]
pub fn tt_open_projects_folder(state: tauri::State<TtState>) -> Result<(), String> {
    let dir = state.storage.lock().unwrap().dir().to_path_buf();
    crate::open_path_in_system(&dir)
}

#[cfg(test)]
mod tests {
    use super::*;
    use image::GenericImageView;

    #[test]
    fn tooltip_projects_live_in_their_own_folder() {
        let dir = std::env::temp_dir().join(format!("kz_tt_test_{}", std::process::id()));
        let st = TtState::new(dir.join("tooltip_projects")).unwrap();
        let s = st.storage.lock().unwrap();
        let data = json!({ "kind": "kaizer-tooltip", "id": "blade", "box": {}, "blocks": [{ "type": "header" }] });
        let id = s.create("blade", data).unwrap()["projectId"].as_str().unwrap().to_string();
        assert!(dir.join("tooltip_projects").join(format!("{}.json", id)).exists());
        assert_eq!(s.get(&id).unwrap()["data"]["id"], "blade");
        s.update(&id, Some("blade_2"), json!({ "id": "blade_2", "blocks": [] })).unwrap();
        assert_eq!(s.get(&id).unwrap()["name"], "blade_2");
        assert_eq!(s.list().unwrap().len(), 1);
        s.delete(&id).unwrap();
        assert!(s.list().unwrap().is_empty());
        drop(s);
        let _ = std::fs::remove_dir_all(dir);
    }

    fn opaque(w: u32, h: u32) -> RgbaImage {
        RgbaImage::from_pixel(w, h, Rgba([255, 255, 255, 255]))
    }

    fn glyph(cp: u32, name: &str, w: u32, h: i32, ascent: i32) -> FontGlyph {
        let cell = opaque(w, h.max(1) as u32);
        FontGlyph { codepoint: cp, name: name.into(), source: name.into(), height: h, ascent, advance: java_advance(&cell, h), cell }
    }

    #[test]
    fn java_advance_matches_vanilla_formula_for_shift_glyphs() {
        let null = opaque(1, 1);
        // ItemsAdder / Hyronic `required/null` shifts (1x1 opaque, height = scale_ratio)
        assert_eq!(java_advance(&null, -3), -1);
        assert_eq!(java_advance(&null, -10), -8);
        assert_eq!(java_advance(&null, -130), -128);
        assert_eq!(java_advance(&null, -1), 1);
        assert_eq!(java_advance(&opaque(161, 10), 10), 162);
        let mut half = RgbaImage::new(16, 16);
        half.put_pixel(7, 3, Rgba([1, 1, 1, 255]));
        assert_eq!(java_advance(&half, 8), 5, "actual width 8 * 0.5 + 1");
    }

    fn hyronic_fonts() -> BTreeMap<u32, FontGlyph> {
        let mut f = BTreeMap::new();
        for (cp, h) in [(0xEA6E, -10), (0xEA72, -130), (0xEA6F, -18), (0xEA6C, -4)] {
            let cell = opaque(1, 1);
            f.insert(cp, FontGlyph { codepoint: cp, name: "null".into(), source: "required/null".into(), height: h, ascent: -32768, advance: java_advance(&cell, h), cell });
        }
        f.insert(0xB001, glyph(0xB001, "tooltip_middle", 161, 10, 8));
        f.insert(0xB00A, glyph(0xB00A, "rare_tooltip_top", 161, 23, 19));
        f.insert(0xB00B, glyph(0xB00B, "rare_tooltip_bottom", 161, 21, 14));
        f
    }

    #[test]
    fn hyronic_line_layout_puts_art_at_minus_4_and_text_at_8() {
        let fonts = hyronic_fonts();
        let space = HashMap::new();
        let cfg = auto_config(&fonts, &space, &[]);
        assert_eq!(cfg.parts.len(), 3, "middle/top/bottom detected, shifts excluded");
        let table = StripTable::build(&cfg, &fonts, &space);
        let line = "&f\u{EA6E} \u{B001} \u{EA72}\u{EA6F}\u{EA6E}\u{EA6C}&7For each <#7D8F69>Uranium";
        let lay = layout_line(line, &table);
        assert_eq!(lay.part, Some(0xB001));
        assert_eq!(lay.glyph_x, Some(-4));
        assert_eq!(lay.text_x, Some(8));
        assert_eq!(lay.text, "&f&7For each <#7D8F69>Uranium");
        let art_only = layout_line("&f\u{EA6E} \u{B00B} \u{EA72}\u{EA6F}\u{EA6E}\u{EA6C}", &table);
        assert_eq!(art_only.part, Some(0xB00B));
        assert_eq!(art_only.text_x, None);
    }

    #[test]
    fn samples_drive_auto_glyph_x_text_x_and_rows() {
        let fonts = hyronic_fonts();
        let yml = "URANIUM_RING:\n  base:\n    name: \"&f\u{EA6E} \u{B00A} \u{EA72}\u{EA6F}\u{EA6E}\u{EA6C}<GRADIENT:#7D8F69:#E6E5A3>Uranium Rings\"\n    lore:\n    - '&f\u{EA6E} \u{B001} \u{EA72}\u{EA6F}\u{EA6E}\u{EA6C}&7line one'\n    - '&f\u{EA6E} \u{B00B} \u{EA72}\u{EA6F}\u{EA6E}\u{EA6C}'\n";
        let cfg = auto_config(&fonts, &HashMap::new(), &[("item/accessory.yml".into(), yml.into())]);
        assert_eq!(cfg.text_x, Some(8));
        assert!(cfg.parts.iter().all(|p| p.glyph_x == Some(-4)), "{:?}", cfg.parts);
        assert!(cfg.enabled && cfg.initialized);
        assert!(cfg.rows >= 24);
    }

    #[test]
    fn canvas_covers_every_part_with_shadow() {
        let fonts = hyronic_fonts();
        let mut cfg = auto_config(&fonts, &HashMap::new(), &[]);
        for p in &mut cfg.parts {
            p.glyph_x = Some(-4);
        }
        let r = resolve(&cfg, &fonts).unwrap();
        // top: 7 - 19 = -12 ; bottom part ends 7 - 14 + 21 + 1 shadow = 15
        assert_eq!((r.canvas.left, r.canvas.top), (-4, -12));
        assert_eq!((r.canvas.width, r.canvas.height), (162, 27));
        let img = compose_part(&r.parts[0], &r.canvas, true);
        assert_eq!(img.dimensions(), (162, 27));
        // middle (top = -1): art pixel at canvas y = 11, shadow below-right at x = 161, y = 21
        assert_eq!(img.get_pixel(0, 11)[3], 255);
        let sh = img.get_pixel(161, 21);
        assert_eq!((sh[0], sh[3]), (63, 255), "Java shadow = (255 & 0xFC) >> 2");
    }

    #[test]
    fn row_codes_and_byte_slices_match_kaizercore_header() {
        assert_eq!(id_code(0), "00");
        assert_eq!(id_code(1), "01");
        assert_eq!(id_code(63), "63");
        assert_eq!(SENTINEL.len(), SENTINEL_BYTES);
        assert_eq!("§1§2".len(), ROW_BYTES);
        assert_eq!(row_code_expr(2), "(('%.30s' * #kz_cln) - ('%.24s' * #kz_cln))");
        assert_eq!(row_texture_from_code(), "(('textures/kz_tt/p' + #kz_code) - '§')",
            "strip § only after joining the path: digits alone become a number");
        let c = clean_prefix_expr(24);
        assert!(c.contains("('%.252s' * #kz_raw)"), "96 + 12 + 6*24");
        assert!(!c.contains("'§0'") && c.contains("'§a'") && c.contains("'§r'"), "digits are the header, letters are stripped");
        // The chain writes #kz_cln, then #kz_code, then the target, in that order
        let b = row_chain_bindings(24, "$kz_row_code", &row_texture_from_code(), "#texture", "always_when_visible");
        let targets: Vec<&str> = b.iter().skip(1).map(|v| v["target_property_name"].as_str().unwrap()).collect();
        assert_eq!(targets, ["#kz_cln", "#kz_code", "#texture"]);
        assert!(b.iter().skip(1).all(|v| v["source_property_name"].as_str().unwrap().len() < 400),
            "every expression stays short: the long one-expression form came out blank in game");
    }

    #[test]
    fn ui_common_merges_with_existing_elytra_override_and_is_removable() {
        let fonts = hyronic_fonts();
        let mut cfg = auto_config(&fonts, &HashMap::new(), &[]);
        cfg.rows = 4;
        let mut rp = indexmap::IndexMap::new();
        rp.insert(UI_COMMON_PATH.to_string(), serde_json::to_vec(&json!({ "namespace": "common", "container_item": { "a": 1 } })).unwrap());
        assert_eq!(apply_to_pack(&mut rp, &cfg, &fonts, &HashMap::new()), 3);
        let ui: Value = serde_json::from_slice(&rp[UI_COMMON_PATH]).unwrap();
        assert!(ui.get("container_item").is_some(), "elytra override kept");
        let root = &ui["kz_tt_root"];
        assert_eq!(root["controls"].as_array().unwrap().len(), 1 + 4 + 2);
        assert_eq!(root["follows_cursor"], "$kz_follow");
        assert!(ui["highlight_slot_panel"].to_string().contains("kz_tt@common.kz_tt_root"));
        assert!(rp.contains_key("textures/kz_tt/p01.png") && rp.contains_key("textures/kz_tt/bg.json"));
        let manifest: Value = serde_json::from_slice(&rp[MANIFEST_PATH]).unwrap();
        assert_eq!(manifest["parts"].as_array().unwrap().len(), 3);
        assert_eq!(manifest["strip"].as_array().unwrap().len(), 4);
        assert_eq!(manifest["sentinel"], SENTINEL);

        cfg.enabled = false;
        apply_to_pack(&mut rp, &cfg, &fonts, &HashMap::new());
        let ui: Value = serde_json::from_slice(&rp[UI_COMMON_PATH]).unwrap();
        assert!(ui.get("kz_tt_root").is_none() && ui.get("container_item").is_some());
        assert!(!rp.keys().any(|k| k.starts_with(TEX_DIR)) && !rp.contains_key(MANIFEST_PATH));
    }

    /// The background's sizing copy of the text is drawn in game (`alpha: 0` does not hide a label), so its
    /// lines from row 1 on must land exactly on the real text (`kz_t1`) and its name line must be clipped away.
    #[test]
    fn text_labels_are_clipped_by_their_row_panels() {
        let fonts = hyronic_fonts();
        let cfg = auto_config(&fonts, &HashMap::new(), &[]);
        let r = resolve(&cfg, &fonts).unwrap();
        let ui = build_ui_common(&cfg, &r);
        // allow_clipping false let kz_t0 draw every line on top of kz_t1 (2px doubled text, seen in game)
        assert_eq!(ui["kz_tt_text"]["allow_clipping"], true);
        let root = ui["kz_tt_root"]["controls"].as_array().unwrap();
        for key in ["kz_c0@common.kz_tt_clip", "kz_c1@common.kz_tt_clip"] {
            let clip = root.iter().find_map(|c| c.get(key)).unwrap();
            assert!(clip["size"][1].as_i64().unwrap() > 0, "{} must have a height to clip to", key);
        }
        assert_eq!(ui["kz_tt_clip"]["clips_children"], true);
    }

    #[test]
    fn background_measure_text_lines_up_with_the_real_text() {
        let fonts = hyronic_fonts();
        let mut cfg = auto_config(&fonts, &HashMap::new(), &[]);
        cfg.rows = 4;
        cfg.text_y = 1;
        let r = resolve(&cfg, &fonts).unwrap();
        let ui = build_ui_common(&cfg, &r);
        let px = |v: &Value| v.as_i64().unwrap() as i32;
        let bg = &ui["kz_tt_bg"];
        let clip = &bg["controls"][0]["kz_measure_clip"];
        assert_eq!(clip["clips_children"], true);
        let label = &clip["controls"][0]["kz_measure@common.kz_tt_text"];
        // Row 0 of the measure copy (pitch lines from here) relative to the card root
        let measure_y0 = px(&bg["offset"][1]) + px(&clip["offset"][1]) + px(&label["offset"][1]);
        let measure_x = px(&bg["offset"][0]) + px(&clip["offset"][0]) + px(&label["offset"][0]);
        let controls = ui["kz_tt_root"]["controls"].as_array().unwrap();
        let c1 = controls.iter().find_map(|c| c.get("kz_c1@common.kz_tt_clip")).unwrap();
        let t1 = &c1["controls"][0]["kz_t1@common.kz_tt_text"];
        let real_y0 = px(&c1["offset"][1]) + px(&t1["offset"][1]);
        assert_eq!(measure_y0, real_y0, "rows >= 1 coincide");
        assert_eq!(measure_x, px(&c1["offset"][0]));
        // Both clip at the same top: the name line of either copy is cut at the same place
        assert_eq!(px(&bg["offset"][1]) + px(&clip["offset"][1]), px(&c1["offset"][1]));
        // Background height still = text height + 8 + gap (the clip is `pitch - 1` shorter than the text)
        let hidden = cfg.line_height - 1;
        assert_eq!(clip["size"][1], format!("100%c - {}px", hidden));
        assert_eq!(bg["size"][1], format!("100%c + {}px", 8 + cfg.first_line_gap + hidden));
    }

    #[test]
    fn java_background_has_cut_corners_and_gradient_frame() {
        let bg = java_background_png();
        assert_eq!(bg.get_pixel(0, 0)[3], 0);
        assert_eq!(bg.get_pixel(2, 0).0, JAVA_BG);
        assert_eq!(bg.get_pixel(2, 30).0, JAVA_BG);
        let top = bg.get_pixel(1, 2).0;
        let bottom = bg.get_pixel(1, 61).0;
        assert!(top[2] > bottom[2], "frame darkens toward the bottom: {:?} {:?}", top, bottom);
    }

    #[test]
    fn tooltip_v3_converts_9slice_styles_and_full_cards_with_icon_anim() {
        // 1. Build a 9-slice Java tooltip_style (`kaizer:ice`) with background + frame + mcmeta
        let bg = RgbaImage::from_pixel(24, 24, Rgba([16, 28, 46, 235]));
        let mut fr = RgbaImage::new(24, 24);
        for x in 0..24 {
            fr.put_pixel(x, 0, Rgba([120, 210, 255, 255]));
            fr.put_pixel(x, 23, Rgba([120, 210, 255, 255]));
        }
        // 2. Build a 2-slice full-card font tooltip (`rpai:tooltip/c5/starfall`) with alpha=254 shimmer pixels
        let mut slice0 = RgbaImage::from_pixel(200, 128, Rgba([22, 18, 28, 255]));
        for y in 12..44 {
            for x in 10..42 {
                slice0.put_pixel(x, y, Rgba([200, 160, 80, 254])); // role = 1 (shimmer)
            }
        }
        let slice1 = RgbaImage::from_pixel(200, 72, Rgba([22, 18, 28, 255]));
        let card_font = json!({
            "providers": [
                { "type": "bitmap", "file": "rpai:font/tooltip/c5/starfall_0.png", "ascent": 19, "height": 128, "chars": ["\u{E000}"] },
                { "type": "bitmap", "file": "rpai:font/tooltip/c5/starfall_1.png", "ascent": -109, "height": 72, "chars": ["\u{E001}"] }
            ]
        });

        let vfs = PackVfs::from_entries(
            "V3TooltipPack",
            vec![
                ("assets/kaizer/textures/gui/sprites/tooltip/ice_background.png".into(), png_bytes(&bg)),
                ("assets/kaizer/textures/gui/sprites/tooltip/ice_frame.png".into(), png_bytes(&fr)),
                ("assets/kaizer/textures/gui/sprites/tooltip/ice_frame.png.mcmeta".into(), br#"{"gui":{"scaling":{"type":"nine_slice","border":6}}}"#.to_vec()),
                ("assets/rpai/textures/gui/sprites/tooltip/clear_background.png".into(), png_bytes(&RgbaImage::new(1, 1))),
                ("assets/rpai/textures/font/tooltip/c5/starfall_0.png".into(), png_bytes(&slice0)),
                ("assets/rpai/textures/font/tooltip/c5/starfall_1.png".into(), png_bytes(&slice1)),
                ("assets/rpai/font/tooltip/c5/starfall.json".into(), serde_json::to_vec(&card_font).unwrap()),
                // the letters of live values are in a "tooltip" font too, and are no card
                ("assets/rpai/font/tooltip_live/w1_d0.json".into(), serde_json::to_vec(&json!({ "providers": [{ "type": "bitmap", "file": "rpai:font/tooltip_live/ascii.png", "ascent": 7, "height": 20, "chars": ["ABCDEFGHIJKLMNOP", "QRSTUVWXYZ012345"] }] })).unwrap()),
                ("assets/rpai/textures/font/tooltip_live/ascii.png".into(), png_bytes(&RgbaImage::from_pixel(128, 128, Rgba([255, 255, 255, 255])))),
            ],
        );

        let cfg = TooltipConfig::default();
        let mut rp = indexmap::IndexMap::new();
        rp.insert(UI_COMMON_PATH.to_string(), serde_json::to_vec(&json!({ "namespace": "common", "container_item": { "ok": true } })).unwrap());
        let count = apply_to_pack_with_vfs(&mut rp, &cfg, &BTreeMap::new(), &HashMap::new(), Some(&vfs));
        assert_eq!(count, 2, "expected 1 9-slice style (clear skipped) + 1 stitched full card");

        assert!(rp.contains_key("textures/kz_tt/s01.png"));
        assert!(rp.contains_key("textures/kz_tt/s01.json"));
        assert!(rp.contains_key("textures/kz_tt/c01.png"));
        assert!(rp.contains_key("textures/kz_tt/a01.png"));

        let c_img = image::load_from_memory(&rp["textures/kz_tt/c01.png"]).unwrap();
        assert_eq!(c_img.dimensions(), (200, 200), "2 slices stitched vertically 128 + 72 = 200");
        let a_img = image::load_from_memory(&rp["textures/kz_tt/a01.png"]).unwrap();
        assert_eq!(a_img.dimensions(), (32 * CARD_ANIM_FRAMES, 32), "horizontal flip_book strip for 32x32 icon");

        let manifest: Value = serde_json::from_slice(&rp[MANIFEST_PATH]).unwrap();
        assert_eq!(manifest["version"], 3);
        assert_eq!(manifest["styles"][0]["id"], "kaizer:ice");
        assert_eq!(manifest["cards"][0]["font"], "rpai:tooltip/c5/starfall");
        assert_eq!(manifest["cards"][0]["hasAnim"], true);

        let ui: Value = serde_json::from_slice(&rp[UI_COMMON_PATH]).unwrap();
        assert!(ui.get("container_item").is_some(), "existing ui_common override preserved");
        assert!(ui.get("kz_style_root").is_some() && ui.get("kz_card_root").is_some());
        assert!(ui.get("kz_rpg_root").is_some() && ui.get("kz_rpg_root_g").is_some());
        assert!(ui.get("kz_card_anim_01").is_some());
        assert!(rp.contains_key("textures/kz_tt/rpg_bg.png"));
    }

    #[test]
    fn designer_exports_multi_plugin_bundles_for_ia_ce_nexo_oraxen_and_vanilla() {
        let mut card_img = RgbaImage::from_pixel(180, 140, Rgba([20, 16, 28, 255]));
        for y in 12..44 {
            for x in 12..44 {
                card_img.put_pixel(x, y, Rgba([200, 140, 255, 255]));
            }
        }
        let card_b64 = png_bytes_data_url(&png_bytes(&card_img));
        let mut cfg = TooltipConfig::default();
        cfg.custom_styles.push(CustomStyleSpec {
            id: "kaizer:legendary".into(),
            bg_hex: "#14101C".into(),
            border_hex: "#3E2F54".into(),
            accent_hex: "#FFAA00".into(),
            border_px: 4,
            pad_x: 8,
            pad_y: 8,
            width: 24,
            height: 24,
            png_b64: None,
        });
        let mut ov_defs = BTreeMap::new();
        ov_defs.insert("damage".into(), "%player_ping%".into());
        cfg.custom_cards.push(CustomCardSpec {
            id: "starfall_blade".into(),
            font: String::new(),
            png_b64: card_b64,
            fx_mode: "shimmer".into(),
            fx_rect: Some([12, 12, 32, 32]),
            material: "NETHERITE_SWORD".into(),
            item_model: String::new(),
            overlays: vec![CardOverlaySpec {
                template: "{damage}".into(),
                defaults: ov_defs,
                x: 10,
                y: 48,
                width: 60,
                scale: 2,
                color: "#ffffff".into(),
                bold: false,
                align: "left".into(),
            }],
            res_scale: 1,
            thai_font: String::new(),
            mmo_item: None,
            anim_frames_b64: Vec::new(),
            anim_frametime: 2,
        });
        cfg.rules.push(TooltipRuleSpec {
            name: "mmo_legendary".into(),
            mmoitems_tier: "LEGENDARY".into(),
            mmoitems_type: String::new(),
            mmoitems_id: String::new(),
            nbt_key: String::new(),
            nbt_value: String::new(),
            item_model: String::new(),
            material: String::new(),
            lore_contains: String::new(),
            output_mode: "rpg-card".into(),
            style: "kaizer:legendary".into(),
            card: String::new(),
            accent: "#FFAA00".into(),
            stars: 5,
            stats: vec!["ATTACK_DAMAGE".into(), "CRITICAL_STRIKE_CHANCE".into(), "ATTACK_SPEED".into()],
            badge_left: "Level {req_level} Raid".into(),
            badge_right: "{type}".into(),
            preserve_lore: true,
            apply_to_java: true,
        });

        let fonts = BTreeMap::new();
        let space = HashMap::new();
        let base_tmp = std::env::temp_dir().join(format!("kz_tt_bundle_test_{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&base_tmp);

        for (target, expected_rel) in [
            ("itemsadder", "ItemsAdder/contents/kaizer_tooltips/configs/tooltips.yml"),
            ("craftengine", "CraftEngine/resources/kaizer_tooltips/configuration/tooltips.yml"),
            ("nexo", "Nexo/pack/external_packs/kaizer_tooltips.zip"),
            ("oraxen", "Oraxen/items/kaizer_tooltips.yml"),
            ("vanilla", "kaizer_tooltips_java.zip"),
        ] {
            let out = base_tmp.join(target);
            let res = export_tooltip_bundle(&cfg, &fonts, &space, None, target, &out).expect("bundle export");
            assert_eq!(res["stylesCount"], 1);
            assert_eq!(res["cardsCount"], 1);
            assert_eq!(res["rulesCount"], 1);
            assert!(out.join(expected_rel).is_file(), "missing {} for target {}", expected_rel, target);
            assert!(out.join("kaizer_tooltips_bedrock.mcpack").is_file());
            assert!(out.join("KaizerCore/kaizer_tooltips.json").is_file());
            if target == "itemsadder" {
                let rp = out.join("ItemsAdder/contents/kaizer_tooltips/resourcepack/assets/kaizer_tt/font");
                assert!(rp.join("space.json").is_file(), "space.json emitted for live overlays");
                assert!(rp.join("back2.json").is_file(), "back2.json emitted for 2x overlays");
                assert!(rp.join("ov_48_2.json").is_file(), "ov_48_2.json emitted for y=48 scale=2");
                let sp = out.join("ItemsAdder/contents/kaizer_tooltips/resourcepack/assets/kaizer_tt/textures/gui/sprites/tooltip");
                assert!(sp.join("card_starfall_blade_background.png").is_file(), "zero-shader Java animated sprite strip emitted");
                let mcmeta = std::fs::read_to_string(sp.join("card_starfall_blade_background.png.mcmeta")).unwrap();
                assert!(mcmeta.contains("\"animation\"") && mcmeta.contains("\"tile\""), "animated sprite mcmeta has animation + tile scaling");
            }
            assert!(out.join("KaizerCore/tooltips.yml").is_file());
            assert!(out.join("give_commands.txt").is_file());
            let cmds_txt = std::fs::read_to_string(out.join("give_commands.txt")).unwrap();
            assert!(cmds_txt.contains("tooltip_style=\"kaizer_tt:card_starfall_blade\""), "give command binds animated tooltip_style");
            let yml = std::fs::read_to_string(out.join("KaizerCore/tooltips.yml")).unwrap();
            assert!(yml.contains("mmoitems_tier: \"LEGENDARY\""));
            assert!(yml.contains("rpg-card:"));
        }
        let _ = std::fs::remove_dir_all(&base_tmp);
    }

    #[test]
    fn multi_plugin_rpg_item_yamls_emit_valid_configs() {
        let make_card = |id: &str, plugin: &str| CustomCardSpec {
            id: id.into(),
            font: format!("kaizer_tt:tooltip/{}", id),
            png_b64: String::new(),
            fx_mode: "none".into(),
            fx_rect: None,
            material: "NETHERITE_SWORD".into(),
            item_model: "myns:blade".into(),
            overlays: vec![],
            res_scale: 1,
            thai_font: String::new(),
            anim_frames_b64: Vec::new(),
            anim_frametime: 2,
            mmo_item: Some(MmoItemExportSpec {
                enabled: true,
                plugin: plugin.into(),
                item_type: "SWORD".into(),
                item_id: format!("SOLARIS_{}", plugin.to_ascii_uppercase()),
                tier: "LEGENDARY".into(),
                display_name: "Solaris Edge".into(),
                required_level: Some(45),
                attack_damage: Some(148.0),
                crit_chance: Some(18.0),
                attack_speed: Some(1.4),
                max_health: Some(20.0),
                lore: vec!["Forged in a dying star.".into()],
                abilities: vec![MmoAbilityExportSpec {
                    ability_type: "FIREBOLT".into(),
                    mode: "RIGHT_CLICK".into(),
                    cooldown: Some(12.0),
                    mana: Some(25.0),
                    damage: Some(80.0),
                }],
                ..Default::default()
            }),
        };
        let cards = vec![
            make_card("c_mmo", "mmoitems"),
            make_card("c_crucible", "crucible"),
            make_card("c_ei", "executableitems"),
            make_card("c_eco", "ecoitems"),
            make_card("c_my", "myitems"),
        ];
        let yamls = build_mmoitems_item_yamls(&cards);
        let map: HashMap<String, String> = yamls.into_iter().collect();
        assert!(map.get("MMOItems/item/sword.yml").unwrap().contains("attack-damage: 148"));
        assert!(map.get("MythicMobs/Items/solaris_crucible.yml").unwrap().contains("~onUse"));
        assert!(map.get("ExecutableItems/items/solaris_executableitems.yml").unwrap().contains("PLAYER_RIGHT_CLICK"));
        assert!(map.get("EcoItems/items/solaris_ecoitems.yml").unwrap().contains("bonus_damage"));
        assert!(map.get("MyItems/Items/solaris_myitems.yml").unwrap().contains("kaizer_myitems_id: 'solaris_myitems'"));
        assert!(rpg_item_give_command(&cards[0], cards[0].mmo_item.as_ref().unwrap()).unwrap().starts_with("/mi give SWORD"));
        assert!(rpg_item_give_command(&cards[1], cards[1].mmo_item.as_ref().unwrap()).unwrap().starts_with("/mm items give"));
        assert!(rpg_item_give_command(&cards[2], cards[2].mmo_item.as_ref().unwrap()).unwrap().starts_with("/ei give"));
        assert!(rpg_item_give_command(&cards[3], cards[3].mmo_item.as_ref().unwrap()).unwrap().starts_with("/ecoitems give"));
        assert!(rpg_item_give_command(&cards[4], cards[4].mmo_item.as_ref().unwrap()).unwrap().starts_with("/myitems load"));
    }

    /// `KZ_TT_PACK=<folder or zip> cargo test --lib -j 1 tooltip_pack_report -- --ignored --nocapture`
    #[test]
    #[ignore]
    fn tooltip_pack_report() {
        let Ok(path) = std::env::var("KZ_TT_PACK") else {
            return;
        };
        let vfs = PackVfs::load_paths(&[path]).expect("load pack");
        let yamls: Vec<(String, String)> = vfs
            .iter()
            .filter(|(p, _)| p.to_ascii_lowercase().ends_with(".yml"))
            .filter_map(|(p, b)| std::str::from_utf8(b).ok().map(|s| (p.to_string(), s.to_string())))
            .collect();
        let fonts = scan_fonts(&vfs, &yamls);
        let space = crate::j2b::chest_gui::extract_space_advances(&vfs);
        let cfg = auto_config(&fonts, &space, &yamls);
        println!("glyphs={} shifts={} parts={} textX={:?} rows={}", fonts.len(), fonts.values().filter(|g| g.is_shift()).count(), cfg.parts.len(), cfg.text_x, cfg.rows);
        for p in &cfg.parts {
            let g = &fonts[&p.codepoint];
            println!("  U+{:04X} {:<28} role={:<8} x={:?} top={} w={} h={} adv={}", p.codepoint, g.name, p.role, p.glyph_x, g.top(), g.scaled_width(), g.height, g.advance);
        }
        let mut rp = indexmap::IndexMap::new();
        let n = apply_to_pack(&mut rp, &cfg, &fonts, &space);
        println!("baked parts={} controls/slot={}", n, controls_per_slot(&cfg));
        if let Ok(out) = std::env::var("KZ_TT_OUT") {
            let dir = std::path::Path::new(&out);
            let _ = std::fs::create_dir_all(dir);
            let _ = std::fs::write(dir.join("payload.json"), ui_payload(&cfg, &fonts, &space, &yamls).to_string());
            for (k, v) in &rp {
                let p = dir.join(k);
                let _ = std::fs::create_dir_all(p.parent().unwrap());
                let _ = std::fs::write(p, v);
            }
        }
    }

    #[test]
    fn live_thai_text_brings_its_fonts_only_when_a_card_needs_them() {
        let overlay = CardOverlaySpec {
            template: "{name}".into(), defaults: BTreeMap::new(), x: 10, y: 20, width: 120, scale: 1,
            color: "#ffffff".into(), bold: false, align: "left".into(),
        };
        let mut cfg = TooltipConfig::default();
        cfg.custom_cards.push(CustomCardSpec {
            id: "sword".into(), font: String::new(), png_b64: png_bytes_data_url(&png_bytes(&opaque(180, 60))),
            fx_mode: String::new(), fx_rect: None, material: "STONE".into(), item_model: String::new(),
            overlays: vec![overlay.clone(), CardOverlaySpec { y: 40, scale: 2, width: 60, ..overlay }],
            res_scale: 1, thai_font: "noto".into(), mmo_item: None, anim_frames_b64: Vec::new(), anim_frametime: 2,
        });
        let build = |cfg: &TooltipConfig| {
            let (styles, cards) = collect_styles_and_cards(cfg, None);
            let files = build_java_tooltip_assets(cfg, &styles, &cards).0;
            (files, build_manifest_v3(cfg, None, None, &styles, &cards))
        };
        // no widths: nothing Thai, the ASCII fonts as ever
        let (files, manifest) = build(&cfg);
        assert!(files.keys().all(|k| !k.contains("thai") && !k.contains("/th_")));
        assert!(files.contains_key("assets/kaizer_tt/font/ov_20_1.json") && files.contains_key("assets/kaizer_tt/font/ov_30_1.json"));
        assert!(manifest.get("thaiFonts").is_none() && manifest["cards"][0]["thai"].is_null());

        let widths = |w: f64| vec![w; THAI_LETTERS];
        for font in ["noto", "mitr"] {
            cfg.thai_advances.insert(font.into(), BTreeMap::from([("1".to_string(), widths(5.25)), ("2".to_string(), widths(10.5))]));
        }
        let (files, manifest) = build(&cfg);
        let font = |name: &str| -> Value { serde_json::from_slice(&files[&format!("assets/kaizer_tt/font/{}.json", name)]).unwrap() };
        assert_eq!(files["assets/kaizer_tt/font/thai_noto.ttf"], THAI_TTF[0].1);
        assert!(files.keys().all(|k| !k.contains("mitr")), "only the font that is used");
        // on the line of the ASCII text: 7 px high from y at scale 1, 14 px at scale 2; raised marks 2 px per scale higher
        assert_eq!(font("th_noto_20_1")["providers"][0]["shift"], json!([0, 19]));
        assert_eq!(font("th_noto_20_1_up")["providers"][0]["shift"], json!([0, 17]));
        assert_eq!(font("th_noto_40_2")["providers"][0]["shift"], json!([0, 46]));
        assert_eq!(font("th_noto_40_2_up")["providers"][0]["shift"], json!([0, 42]));
        assert_eq!(font("th_noto_40_2")["providers"][0]["size"], 18);
        assert!(files.contains_key("assets/kaizer_tt/font/th_noto_32_1.json") && files.contains_key("assets/kaizer_tt/font/ov_32_1.json"), "second line");
        assert_eq!(font("th_noto_back1")["providers"][0]["advances"]["\u{0E01}"], json!(-5.25));
        assert_eq!(font("th_noto_back2")["providers"][0]["advances"].as_object().unwrap().len(), THAI_LETTERS);
        assert_eq!(manifest["cards"][0]["thai"], "noto");
        assert_eq!(manifest["thaiFonts"].as_object().unwrap().keys().collect::<Vec<_>>(), ["noto"]);

        // a card without live text needs none of it
        cfg.custom_cards[0].overlays.clear();
        assert!(build(&cfg).0.keys().all(|k| !k.contains("thai_")));
    }

    #[test]
    fn parse_hex_rgba_handles_thai_without_panicking() {
        let fb = [1, 2, 3, 255];
        // Two Thai chars = 6 UTF-8 bytes, previously panicked slicing &clean[0..2]
        assert_eq!(parse_hex_rgba("กข", 255, fb), fb);
        assert_eq!(parse_hex_rgba("#กข", 200, fb), fb);
        assert_eq!(parse_hex_rgba("#1a2b3c", 200, fb), [0x1a, 0x2b, 0x3c, 200]);
    }

    #[test]
    fn thai_fonts_are_the_ones_the_app_draws_with() {
        let ui = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../ui/fonts");
        for (file, (_, bytes)) in ["NotoSansThai-Regular.ttf", "Mitr-Regular.ttf"].iter().zip(THAI_TTF) {
            assert!(std::fs::read(ui.join(file)).unwrap() == *bytes, "{} differs from src-tauri/res/fonts", file);
        }
    }

    /// `KZ_TT_CFG=<cfg.json> KZ_TT_ZIP=<out.zip> KZ_TT_TARGET=itemsadder KZ_TT_GEYSER=spigot cargo test --lib -j 1 tooltip_export_from_env -- --ignored --nocapture`
    #[test]
    #[ignore]
    fn tooltip_export_from_env() {
        let Ok(cfg_path) = std::env::var("KZ_TT_CFG") else { return; };
        let Ok(zip_path) = std::env::var("KZ_TT_ZIP") else { return; };
        let target = std::env::var("KZ_TT_TARGET").unwrap_or_else(|_| "itemsadder".into());
        let geyser = std::env::var("KZ_TT_GEYSER").ok();
        let raw = std::fs::read_to_string(&cfg_path).expect("read KZ_TT_CFG");
        let cfg: TooltipConfig = serde_json::from_str(&raw).expect("parse TooltipConfig");
        let res = export_tooltip_bundle_zip(
            &cfg,
            &BTreeMap::new(),
            &HashMap::new(),
            None,
            &target,
            geyser.as_deref(),
            std::path::Path::new(&zip_path),
        )
        .expect("export_tooltip_bundle_zip");
        println!("{}", serde_json::to_string_pretty(&res).unwrap());
    }
}
