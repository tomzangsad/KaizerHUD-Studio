//! Dynamic, zero-collision Bedrock Hex RGB Gradient font generator (V2: 3-Tier High-Key Bright-Shell)
//! for KaizerHUD Studio J2B.
//!
//! Scans all existing `font/glyph_XX.png` files already present in the Bedrock resource pack
//! (both from J2B's Java font extraction AND from any merged Bedrock packs), automatically
//! avoids every occupied page plus all Emoji PUA (`E0-F8`), Thai (`0E`), CJK/Hangul (`30-9F`,
//! `AC-D7`, `F9-FF`), and RTL pages, then allocates clean proportional non-PUA pages using a
//! 3-tier priority budget:
//!   - Tier 0 (`core`, 69 chars: `A-Z a-z 0-9 . : - ! ? $ %`): up to 64 High-Key Bright-Shell base colors (~1,350+ shades)
//!   - Tier 1 (`smallcaps`, 25 chars: `ᴀ`..`ᴢ` e.g. `ᴛᴇꜱᴛ`): up to 34 base colors (~800+ shades)
//!   - Tier 2 (`symbols`, 51 chars: remaining ASCII punctuation + 26 server symbols): up to 12–16 base colors (~310–400 shades)
//!
//! The base colors are a fixed list (`BASE_COLORS`) fitted to gradients between popular colors.

use crate::j2b::atlas::encode_rgba_pngs;
use crate::j2b::vfs::PackVfs;
use image::{GenericImageView, ImageBuffer, Rgba, RgbaImage};
use indexmap::IndexMap;
use serde_json::{json, Value};
use std::collections::{BTreeMap, BTreeSet, HashMap, HashSet};

const BASE_ATLAS_PNG: &[u8] = include_bytes!("../../assets/bedrockhex_atlas.png");

const ASCII_START: u32 = 0x21;
const ASCII_END: u32 = 0x7E;
const LUMINANCE_WEIGHT: f32 = 1.25;

const TARGET_CORE_BASES: usize = 64;
const TARGET_SMALLCAPS_BASES: usize = 34;
const TARGET_SYMBOLS_BASES: usize = 12;

/// 25 Small Caps + 26 Popular Server Symbols (exact order matching `bedrockhex_atlas.png`).
const SMALLCAPS_CHARS: &[char] = &[
    '\u{1D00}', '\u{0299}', '\u{1D04}', '\u{1D05}', '\u{1D07}', '\u{A730}', '\u{0262}', '\u{029C}',
    '\u{026A}', '\u{1D0A}', '\u{1D0B}', '\u{029F}', '\u{1D0D}', '\u{0274}', '\u{1D0F}', '\u{1D18}',
    '\u{01EB}', '\u{0280}', '\u{A731}', '\u{1D1B}', '\u{1D1C}', '\u{1D20}', '\u{1D21}', '\u{028F}',
    '\u{1D22}',
];

const SERVER_SYMBOL_CHARS: &[char] = &[
    '\u{00AB}', '\u{00BB}', '\u{2022}', '\u{2039}', '\u{203A}', '\u{2605}', '\u{2606}', '\u{2726}',
    '\u{2727}', '\u{2756}', '\u{2666}', '\u{2665}', '\u{2764}', '\u{2714}', '\u{2718}', '\u{26A1}',
    '\u{2694}', '\u{25B8}', '\u{25B9}', '\u{279C}', '\u{27A4}', '\u{2502}', '\u{2503}', '\u{2501}',
    '\u{2500}', '\u{2550}',
];

/// Exact calibrated Minecraft Bedrock 1.21+ § tint RGB table (26 safe colors, excluding §m/§n).
const BEDROCK_TINTS_26: &[(char, u8, u8, u8)] = &[
    ('0', 0x00, 0x00, 0x00),
    ('1', 0x00, 0x00, 0xAA),
    ('2', 0x00, 0xAA, 0x00),
    ('3', 0x00, 0xAA, 0xAA),
    ('4', 0xAA, 0x00, 0x00),
    ('5', 0xAA, 0x00, 0xAA),
    ('6', 0xFF, 0xAA, 0x00),
    ('7', 0xC6, 0xC6, 0xC6),
    ('8', 0x55, 0x55, 0x55),
    ('9', 0x44, 0x7F, 0xFF),
    ('a', 0x55, 0xFF, 0x55),
    ('b', 0x55, 0xFF, 0xFF),
    ('c', 0xFF, 0x55, 0x55),
    ('d', 0xFF, 0x55, 0xFF),
    ('e', 0xFF, 0xFF, 0x55),
    ('f', 0xFF, 0xFF, 0xFF),
    ('g', 0xEF, 0xCE, 0x16),
    ('h', 0xD9, 0xCC, 0xB8),
    ('i', 0xA9, 0xB4, 0xB7),
    ('j', 0x8F, 0x72, 0x7D),
    ('p', 0xFF, 0xBF, 0x1E),
    ('q', 0x13, 0xA0, 0x45),
    ('s', 0x5F, 0xEC, 0xFF),
    ('t', 0x57, 0x7B, 0xFF),
    ('u', 0xB6, 0x6C, 0xDD),
    ('v', 0xFF, 0x6A, 0x00),
];

/// Candidate proportional, non-CJK, non-PUA, non-Thai, non-RTL Unicode 7.0+ page tables (34 safe pages, ~5,900 slots).
/// Any page already present in `rp_entries/font/glyph_XX.png` is skipped automatically!
const CANDIDATE_PAGES: &[(u8, &[(u32, u32)])] = &[
    // Tier 1: Ultra-clean zero-shaping pages (preferred first)
    (0x14, &[(0x1400, 0x14FF)]),
    (0x15, &[(0x1500, 0x15FF)]),
    (0x28, &[(0x2800, 0x28FF)]),
    (0x29, &[(0x2900, 0x29FF)]),
    (0x2A, &[(0x2A00, 0x2AFF)]),
    (0xA5, &[(0xA500, 0xA5FF)]),
    (0xA6, &[(0xA600, 0xA62B), (0xA640, 0xA66E), (0xA680, 0xA69D)]),
    (0xAB, &[
        (0xAB01, 0xAB06), (0xAB09, 0xAB0E), (0xAB11, 0xAB16), (0xAB20, 0xAB26),
        (0xAB28, 0xAB2E), (0xAB30, 0xAB5A), (0xAB5C, 0xAB5F), (0xAB70, 0xABBF),
    ]),
    // Tier 2: Strictly Lo/Nd/So LTR pages (auto-skipped if occupied in pack)
    (0x16, &[(0x1600, 0x167F), (0x1681, 0x169A), (0x16A0, 0x16EA)]),
    (0x19, &[
        (0x1900, 0x191E), (0x1946, 0x196D), (0x1970, 0x1974), (0x1980, 0x19AB),
        (0x19B0, 0x19C9), (0x19D0, 0x19D9),
    ]),
    (0x1A, &[
        (0x1A00, 0x1A16), (0x1A20, 0x1A54), (0x1A80, 0x1A89), (0x1A90, 0x1A99),
    ]),
    (0x1B, &[
        (0x1B05, 0x1B33), (0x1B45, 0x1B4B), (0x1B50, 0x1B59), (0x1B83, 0x1BA0),
        (0x1BAE, 0x1BE5),
    ]),
    (0x1C, &[
        (0x1C00, 0x1C23), (0x1C40, 0x1C49), (0x1C4D, 0x1C77), (0x1CE9, 0x1CEC),
        (0x1CEE, 0x1CF1), (0x1CF5, 0x1CF6),
    ]),
    (0x2C, &[
        (0x2C00, 0x2C2E), (0x2C30, 0x2C5E), (0x2C60, 0x2CE4), (0x2CEB, 0x2CEE),
        (0x2CF2, 0x2CF3),
    ]),
    (0x2D, &[
        (0x2D00, 0x2D25), (0x2D30, 0x2D67), (0x2D80, 0x2D96), (0x2DA0, 0x2DA6),
        (0x2DA8, 0x2DAE), (0x2DB0, 0x2DB6), (0x2DB8, 0x2DBE), (0x2DC0, 0x2DC6),
        (0x2DC8, 0x2DCE), (0x2DD0, 0x2DD6), (0x2DD8, 0x2DDE),
    ]),
    // Latin Extended-D (strictly skips SmallCaps A730, A731, A7AF)
    (0xA7, &[
        (0xA722, 0xA72F), (0xA732, 0xA76F), (0xA771, 0xA787), (0xA78B, 0xA78E),
        (0xA790, 0xA793), (0xA7A0, 0xA7AA),
    ]),
    (0xA8, &[
        (0xA800, 0xA801), (0xA803, 0xA805), (0xA807, 0xA80A), (0xA80C, 0xA822),
        (0xA840, 0xA873), (0xA882, 0xA8B3), (0xA8D0, 0xA8D9), (0xA8F2, 0xA8F7),
    ]),
    // Skips Hangul Jamo Extended-A (A960..A97F = Fullwidth) & Myanmar Extended-B (A9E0..A9FE)
    (0xA9, &[
        (0xA900, 0xA925), (0xA930, 0xA946), (0xA984, 0xA9B2),
        (0xA9D0, 0xA9D9),
    ]),
    // Skips Myanmar Extended-A (AA60..AA7F)
    (0xAA, &[
        (0xAA00, 0xAA28), (0xAA40, 0xAA42), (0xAA44, 0xAA4B), (0xAA50, 0xAA59),
        (0xAA80, 0xAAAF), (0xAAB1, 0xAAB1), (0xAAB5, 0xAAB6), (0xAAB9, 0xAABD),
        (0xAAC0, 0xAAC0), (0xAAC2, 0xAAC2), (0xAADB, 0xAADC), (0xAAE0, 0xAAEA),
        (0xAAF2, 0xAAF2),
    ]),
];

#[derive(Debug, Clone)]
pub struct BedrockHexResult {
    pub manifest_json: Value,
    pub sheets_added: usize,
    pub base_colors_count: usize,
    pub unique_shades: usize,
    pub mapped_chars_count: usize,
    pub used_pages: Vec<String>,
    pub skipped_pages: Vec<String>,
}

/// Detect all `font/glyph_XX.png` pages already occupied in `rp_entries` (plus any extra detected pages).
pub fn detect_occupied_glyph_pages(
    rp_entries: &IndexMap<String, Vec<u8>>,
    extra_occupied: &BTreeSet<u8>,
) -> BTreeSet<u8> {
    let mut occupied = extra_occupied.clone();
    // Always protect ASCII (00), Thai (0E), Surrogates (D8-DF), and Emoji PUA (E0-F8)
    occupied.insert(0x00);
    occupied.insert(0x0E);
    for p in 0xD8..=0xF8 {
        occupied.insert(p);
    }
    for key in rp_entries.keys() {
        let low = key.to_ascii_lowercase();
        if let Some(rest) = low.strip_prefix("font/glyph_") {
            if let Some(hex_str) = rest.strip_suffix(".png") {
                if hex_str.len() == 2 {
                    if let Ok(page) = u8::from_str_radix(hex_str, 16) {
                        occupied.insert(page);
                    }
                }
            }
        }
    }
    occupied
}

fn is_core_ascii(ch: char) -> bool {
    ch.is_ascii_alphanumeric() || matches!(ch, '.' | ':' | '-' | '!' | '?' | '$' | '%')
}

/// Compress a sorted/ordered list of codepoints into minimal `[start, end]` inclusive ranges.
fn compress_ranges(cps: &[u32]) -> Vec<[u32; 2]> {
    let mut out: Vec<[u32; 2]> = Vec::new();
    for &cp in cps {
        if let Some(last) = out.last_mut() {
            if cp == last[1] + 1 {
                last[1] = cp;
                continue;
            }
        }
        out.push([cp, cp]);
    }
    out
}

/// Dynamically allocate collision-free non-PUA proportional glyph sheets for Bedrock Hex RGB (V2 3-Tier),
/// inject the generated `font/glyph_XX.png` files into `rp_entries`, and return the manifest
/// JSON for `plugins/KaizerCore/bedrockhex.json`.
pub fn inject_bedrock_hex(
    rp_entries: &mut IndexMap<String, Vec<u8>>,
    vfs: Option<&PackVfs>,
    extra_occupied_pages: &BTreeSet<u8>,
) -> Result<BedrockHexResult, String> {
    let occupied = detect_occupied_glyph_pages(rp_entries, extra_occupied_pages);

    // 1. Build the 3 priority character tiers (sum = 145 chars, matching `bedrockhex_atlas.png`)
    let mut core_chars: Vec<char> = Vec::with_capacity(69);
    let mut rare_ascii_chars: Vec<char> = Vec::with_capacity(25);
    for cp in ASCII_START..=ASCII_END {
        if let Some(ch) = char::from_u32(cp) {
            if is_core_ascii(ch) {
                core_chars.push(ch);
            } else {
                rare_ascii_chars.push(ch);
            }
        }
    }
    let smallcaps_chars: Vec<char> = SMALLCAPS_CHARS.to_vec();
    let mut symbol_chars: Vec<char> = Vec::with_capacity(rare_ascii_chars.len() + SERVER_SYMBOL_CHARS.len());
    symbol_chars.extend_from_slice(&rare_ascii_chars);
    symbol_chars.extend_from_slice(SERVER_SYMBOL_CHARS);

    let total_mapped_chars = core_chars.len() + smallcaps_chars.len() + symbol_chars.len();

    // Build char -> atlas index map (94 ASCII 0x21..=0x7E -> 0..94, SmallCaps -> 94..119, Symbols -> 119..145)
    let mut atlas_index_map: HashMap<char, usize> = HashMap::with_capacity(total_mapped_chars);
    for cp in ASCII_START..=ASCII_END {
        if let Some(ch) = char::from_u32(cp) {
            atlas_index_map.insert(ch, (cp - ASCII_START) as usize);
        }
    }
    for (i, &ch) in SMALLCAPS_CHARS.iter().enumerate() {
        atlas_index_map.insert(ch, 94 + i);
    }
    for (i, &ch) in SERVER_SYMBOL_CHARS.iter().enumerate() {
        atlas_index_map.insert(ch, 94 + SMALLCAPS_CHARS.len() + i);
    }

    // 2. Collect all free proportional slots by dynamically skipping every occupied page
    let mut all_slots: Vec<u32> = Vec::with_capacity(6000);
    let mut skipped_pages: Vec<String> = Vec::new();
    for &(page, ranges) in CANDIDATE_PAGES {
        if occupied.contains(&page) {
            skipped_pages.push(format!("{:02X}", page));
            continue;
        }
        for &(start, end) in ranges {
            for cp in start..=end {
                all_slots.push(cp);
            }
        }
    }

    let avail = all_slots.len();
    if avail < total_mapped_chars * 8 {
        return Err(format!(
            "Not enough free proportional font pages for BedrockHex (found {} slots, need >= {})",
            avail,
            total_mapped_chars * 8
        ));
    }

    // 3. Compute dynamic 3-tier base-color budgets that fit cleanly into `avail`
    let (core_bases, smallcaps_bases, symbols_bases) = compute_tier_budgets(
        avail,
        core_chars.len(),
        smallcaps_chars.len(),
        symbol_chars.len(),
    );
    let max_bases = core_bases.max(smallcaps_bases).max(symbols_bases);

    // 4. Base colours for the letter sheets
    let (base_colors, unique_shades) = pick_base_colors(max_bases);

    // 5. Load base 8x8 glyph masks (native vanilla 128x128 sheet resolution — prevents Bedrock MCPE-184059
    //    RGB channel-splitting bug when downscaling 256x256 sheets at GUI Scale 1x / windowed mode, and uses 4x less VRAM)
    let base_atlas = image::load_from_memory(BASE_ATLAS_PNG)
        .map_err(|e| format!("Failed to decode bundled bedrockhex_atlas.png: {}", e))?
        .to_rgba8();
    let custom_ascii_img: Option<RgbaImage> = find_pack_ascii_font(rp_entries, vfs);

    let mut mask_cache: HashMap<char, RgbaImage> = HashMap::with_capacity(total_mapped_chars);
    for (&ch, &atlas_idx) in &atlas_index_map {
        let mut cell8 = ImageBuffer::from_pixel(8, 8, Rgba([0, 0, 0, 0]));
        let code = ch as u32;
        if (ASCII_START..=ASCII_END).contains(&code) {
            if let Some(ref custom) = custom_ascii_img {
                let cw = (custom.width() / 16).max(1);
                let ch_h = (custom.height() / 16).max(1);
                let scol = (code & 0x0F) * cw;
                let srow = ((code >> 4) & 0x0F) * ch_h;
                for y in 0..8u32 {
                    let sy = srow + (y * ch_h) / 8;
                    for x in 0..8u32 {
                        let sx = scol + (x * cw) / 8;
                        if sx < custom.width() && sy < custom.height() {
                            let px = *custom.get_pixel(sx, sy);
                            if px[3] > 0 {
                                cell8.put_pixel(x, y, Rgba([px[0], px[1], px[2], 255]));
                            }
                        }
                    }
                }
                mask_cache.insert(ch, cell8);
                continue;
            }
        }
        let acol = ((atlas_idx % 16) as u32) * 16;
        let arow = ((atlas_idx / 16) as u32) * 16;
        for y in 0..8u32 {
            for x in 0..8u32 {
                // Sample 2x2 block cleanly so thin 1px strokes in symbols never vanish
                let mut picked = *base_atlas.get_pixel(acol + x * 2, arow + y * 2);
                if picked[3] == 0 {
                    for &(ox, oy) in &[(1u32, 0u32), (0, 1), (1, 1)] {
                        let cand = *base_atlas.get_pixel(acol + x * 2 + ox, arow + y * 2 + oy);
                        if cand[3] > 0 {
                            picked = cand;
                            break;
                        }
                    }
                }
                if picked[3] > 0 {
                    cell8.put_pixel(x, y, Rgba([picked[0], picked[1], picked[2], 255]));
                }
            }
        }
        mask_cache.insert(ch, cell8);
    }

    // 6. Partition `all_slots` cleanly across the 3 tiers and render tinted 128x128 `font/glyph_XX.png` sheets
    let tier_defs: [(&str, &[char], usize); 3] = [
        ("core", &core_chars, core_bases),
        ("smallcaps", &smallcaps_chars, smallcaps_bases),
        ("symbols", &symbol_chars, symbols_bases),
    ];

    let mut page_sheets: BTreeMap<u8, RgbaImage> = BTreeMap::new();
    let mut tiers_json: Vec<Value> = Vec::with_capacity(3);
    let mut cursor = 0usize;

    for (tier_name, chars, base_count) in tier_defs {
        let count = base_count * chars.len();
        let tier_slots = &all_slots[cursor..cursor + count];
        cursor += count;

        for color_idx in 0..base_count {
            let [br, bg, bb] = base_colors[color_idx];
            for (ci, &ch) in chars.iter().enumerate() {
                let cp = tier_slots[color_idx * chars.len() + ci];
                let page = ((cp >> 8) & 0xFF) as u8;
                let local = (cp & 0xFF) as u32;
                let dst_x = (local & 0x0F) * 8;
                let dst_y = ((local >> 4) & 0x0F) * 8;

                let sheet = page_sheets
                    .entry(page)
                    .or_insert_with(|| ImageBuffer::from_pixel(128, 128, Rgba([0, 0, 0, 0])));
                let mask = &mask_cache[&ch];

                for y in 0..8u32 {
                    for x in 0..8u32 {
                        let px = mask.get_pixel(x, y);
                        if px[3] == 0 {
                            continue;
                        }
                        let nr = ((px[0] as u32 * br as u32) / 255) as u8;
                        let ng = ((px[1] as u32 * bg as u32) / 255) as u8;
                        let nb = ((px[2] as u32 * bb as u32) / 255) as u8;
                        sheet.put_pixel(dst_x + x, dst_y + y, Rgba([nr, ng, nb, 255]));
                    }
                }
            }
        }

        let tier_chars_str: String = chars.iter().collect();
        let tier_ranges = compress_ranges(tier_slots);
        tiers_json.push(json!({
            "name": tier_name,
            "chars": tier_chars_str,
            "baseCount": base_count,
            "ranges": tier_ranges
        }));
    }

    // A BedrockHex sheet replaces Bedrock's whole native page, so the source characters that live on one of those
    // pages (small caps ꜰ U+A730 / ꜱ U+A731 on page A7; their slots are kept free) are drawn back untinted.
    // Seen in game: plain white "ꜰʀᴏᴢᴇɴ" showed as "ROZEN" and "ᴘʀᴇᴅᴀᴛᴏʀ'ꜱ" lost its S.
    for (&ch, mask) in &mask_cache {
        let cp = ch as u32;
        if cp > 0xFFFF {
            continue;
        }
        if let Some(sheet) = page_sheets.get_mut(&(((cp >> 8) & 0xFF) as u8)) {
            let local = cp & 0xFF;
            let (dst_x, dst_y) = ((local & 0x0F) * 8, ((local >> 4) & 0x0F) * 8);
            for y in 0..8u32 {
                for x in 0..8u32 {
                    let px = *mask.get_pixel(x, y);
                    if px[3] > 0 {
                        sheet.put_pixel(dst_x + x, dst_y + y, px);
                    }
                }
            }
        }
    }

    let sheets_added = page_sheets.len();
    let mut used_pages: Vec<String> = Vec::with_capacity(sheets_added);
    let (pages, sheets): (Vec<u8>, Vec<RgbaImage>) = page_sheets.into_iter().unzip();
    for (page, png) in pages.iter().zip(encode_rgba_pngs(&sheets)) {
        if let Some(png) = png {
            rp_entries.insert(format!("font/glyph_{:02X}.png", page), png);
            used_pages.push(format!("{:02X}", page));
        }
    }

    // 7. Build V2 `bedrockhex.json` manifest for KaizerCore
    let base_hex_list: Vec<String> = base_colors
        .iter()
        .map(|&[r, g, b]| format!("#{:02X}{:02X}{:02X}", r, g, b))
        .collect();

    let manifest_json = json!({
        "version": 2,
        "generator": "KaizerHUD Studio J2B",
        "colorSpace": "oklab",
        "luminanceWeight": LUMINANCE_WEIGHT,
        "aliases": {
            "\u{A7AF}": "\u{01EB}"
        },
        "baseColors": base_hex_list,
        "tiers": tiers_json,
        "pagesUsed": used_pages,
        "skippedOccupiedPages": skipped_pages,
        "uniqueShades": unique_shades
    });

    Ok(BedrockHexResult {
        manifest_json,
        sheets_added,
        base_colors_count: core_bases,
        unique_shades,
        mapped_chars_count: total_mapped_chars,
        used_pages,
        skipped_pages,
    })
}

fn compute_tier_budgets(
    avail_slots: usize,
    core_len: usize,
    sc_len: usize,
    sym_len: usize,
) -> (usize, usize, usize) {
    let target_total =
        TARGET_CORE_BASES * core_len + TARGET_SMALLCAPS_BASES * sc_len + TARGET_SYMBOLS_BASES * sym_len;
    let (mut core, mut sc, mut sym) = if avail_slots >= target_total {
        (TARGET_CORE_BASES, TARGET_SMALLCAPS_BASES, TARGET_SYMBOLS_BASES)
    } else {
        let scale = avail_slots as f64 / target_total as f64;
        (
            ((TARGET_CORE_BASES as f64 * scale).floor() as usize).max(8),
            ((TARGET_SMALLCAPS_BASES as f64 * scale).floor() as usize).max(8),
            ((TARGET_SYMBOLS_BASES as f64 * scale).floor() as usize).max(6),
        )
    };

    // Trim if rounding exceeded `avail_slots`
    while core * core_len + sc * sc_len + sym * sym_len > avail_slots {
        if core > 8 {
            core -= 1;
        } else if sc > 8 {
            sc -= 1;
        } else if sym > 4 {
            sym -= 1;
        } else {
            break;
        }
    }

    // Spend any leftover slots to boost Core -> SmallCaps -> Symbols!
    loop {
        let used = core * core_len + sc * sc_len + sym * sym_len;
        let rem = avail_slots.saturating_sub(used);
        if core < 72 && rem >= core_len {
            core += 1;
        } else if sc < 44 && rem >= sc_len {
            sc += 1;
        } else if sym < 24 && rem >= sym_len {
            sym += 1;
        } else {
            break;
        }
    }

    (core, sc, sym)
}

fn find_pack_ascii_font(
    rp_entries: &IndexMap<String, Vec<u8>>,
    vfs: Option<&PackVfs>,
) -> Option<RgbaImage> {
    if let Some(bytes) = rp_entries.get("font/default8.png") {
        if let Ok(img) = image::load_from_memory(bytes) {
            let (w, h) = img.dimensions();
            if w >= 128 && h >= 128 && w == h {
                return Some(img.to_rgba8());
            }
        }
    }
    if let Some(vfs) = vfs {
        for path in [
            "assets/minecraft/textures/font/ascii.png",
            "assets/minecraft/textures/font/default8.png",
        ] {
            if let Some(bytes) = vfs.get(path) {
                if let Ok(img) = image::load_from_memory(bytes) {
                    let (w, h) = img.dimensions();
                    if w >= 128 && h >= 128 && w == h {
                        return Some(img.to_rgba8());
                    }
                }
            }
        }
    }
    None
}

/// Letter-sheet colours, best first: a pack with fewer free pages takes fewer from the start. Chosen offline so that
/// they, multiplied by Bedrock's 26 colour codes, come closest to gradients between popular colours.
/// Same list as `BASE_COLORS` in KaizerConverter's BedrockHexGenerator.
const BASE_COLORS: [u32; 72] = [
    0xFFFFFF, 0xDDBBDD, 0xFFDDAA, 0x9999DD, 0xBBEEEE, 0xFF77BB, 0xDD77EE, 0xBBFF99,
    0xEECCFF, 0xCCBBAA, 0x9955EE, 0xFF99CC, 0x88CCDD, 0xDDDD88, 0xFF8888, 0xCCFFCC,
    0xAA99FF, 0xEEFF77, 0xAADDBB, 0xFF66EE, 0xBB77FF, 0xFFAAEE, 0xFF33AA, 0xFFCC77,
    0x8888EE, 0x77DDFF, 0x99EEAA, 0xFF6677, 0xEEEECC, 0xAABBFF, 0xEE88DD, 0x7722FF,
    0xEEAA88, 0x99BB77, 0x99BBCC, 0xDD99AA, 0x33FFDD, 0xDDEEFF, 0xFFFFAA, 0xEE66CC,
    0x99DD77, 0xFFBBFF, 0x99CCEE, 0xCC88FF, 0x88FFBB, 0xAA44DD, 0xEE77AA, 0xFF88EE,
    0xAAFFEE, 0xFFEE66, 0xCC22BB, 0xEEBB99, 0xFFAABB, 0x7799CC, 0xBBAAEE, 0x7766EE,
    0xCCDDCC, 0xEE9977, 0xAA77DD, 0x88EE66, 0x44FFFF, 0xDDBB77, 0xBBBB88, 0xEE77EE,
    0xEEDD66, 0xAA88EE, 0xEE7788, 0xEECCDD, 0xEE88BB, 0x77DD99, 0xDDFF99, 0x77FF88,
];

fn pick_base_colors(count: usize) -> (Vec<[u8; 3]>, usize) {
    let chosen: Vec<[u8; 3]> =
        BASE_COLORS.iter().take(count).map(|c| [(c >> 16) as u8, (c >> 8) as u8, *c as u8]).collect();
    let mut unique: HashSet<[u8; 3]> = HashSet::new();
    for base in &chosen {
        for &(_, r, g, b) in BEDROCK_TINTS_26 {
            let mul = |a: u8, t: u8| (a as u32 * t as u32 / 255) as u8;
            unique.insert([mul(base[0], r), mul(base[1], g), mul(base[2], b)]);
        }
    }
    (chosen, unique.len())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn avoids_all_occupied_pages_and_pua() {
        let mut rp = IndexMap::new();
        // Simulate a heavy pack occupying E0-E5, F8, 10, 16, 1E, 2B, 2C, 2D
        for page in [0xE0u8, 0xE2, 0xE3, 0xE5, 0xF8, 0x10, 0x16, 0x1E, 0x2B, 0x2C, 0x2D] {
            rp.insert(format!("font/glyph_{:02X}.png", page), vec![1, 2, 3]);
        }
        let res = inject_bedrock_hex(&mut rp, None, &BTreeSet::new()).expect("bedrock_hex failed");
        println!(
            "BedrockHex V2 test: core_bases={}, unique_shades={}, sheets={}, skipped={:?}",
            res.base_colors_count, res.unique_shades, res.sheets_added, res.skipped_pages
        );
        assert!(res.base_colors_count >= 30, "expected >=30 core base colors, got {}", res.base_colors_count);
        assert!(res.unique_shades >= 600, "expected >=600 unique shades, got {}", res.unique_shades);
        assert_eq!(res.mapped_chars_count, 145);
        assert_eq!(res.manifest_json["version"], 2);
        assert_eq!(res.manifest_json["tiers"].as_array().unwrap().len(), 3);
        for used in &res.used_pages {
            let p = u8::from_str_radix(used, 16).unwrap();
            assert!(!(0xE0..=0xF8).contains(&p), "must never touch PUA page {:02X}", p);
            assert!(
                !matches!(p, 0x00 | 0x0E | 0x10 | 0x16 | 0x1E | 0x2B | 0x2C | 0x2D),
                "collided with occupied page {:02X}",
                p
            );
        }
        assert_eq!(rp.get("font/glyph_10.png").unwrap(), &vec![1, 2, 3]);
        assert_eq!(rp.get("font/glyph_E2.png").unwrap(), &vec![1, 2, 3]);
    }

    #[test]
    fn letter_colours_match_the_plugin() {
        let path = concat!(
            env!("CARGO_MANIFEST_DIR"),
            "/../plugins/KaizerConverter/src/kz/kaizerconverter/j2b/BedrockHexGenerator.java"
        );
        let Ok(java) = std::fs::read_to_string(path) else { return };
        let list = java.split("int[] BASE_COLORS = {").nth(1).and_then(|s| s.split('}').next()).expect("BASE_COLORS");
        let theirs: Vec<u32> = list
            .split(',')
            .filter_map(|h| u32::from_str_radix(h.trim().strip_prefix("0x")?, 16).ok())
            .collect();
        assert_eq!(theirs, BASE_COLORS);
    }

    #[test]
    fn clean_pack_leaves_languages_alone() {
        let mut rp = IndexMap::new();
        let res = inject_bedrock_hex(&mut rp, None, &BTreeSet::new()).expect("bedrock_hex failed");
        println!(
            "BedrockHex V2 clean pack: core_bases={}, unique_shades={}, sheets={}",
            res.base_colors_count, res.unique_shades, res.sheets_added
        );
        assert!(res.base_colors_count >= 34, "expected >=34 core base colors, got {}", res.base_colors_count);
        // languages people write in and common symbols stay the game's own
        for page in [0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x0D, 0x0E, 0x10, 0x12, 0x13, 0x17, 0x18, 0x1E, 0x1F, 0x22, 0x23, 0x24, 0x2B, 0xE0, 0xE1] {
            assert!(!rp.contains_key(&format!("font/glyph_{:02X}.png", page)), "page {:02X}", page);
        }
        assert!(res.unique_shades >= 700, "expected >=700 unique shades, got {}", res.unique_shades);
        let sheet14 = image::load_from_memory(rp.get("font/glyph_14.png").unwrap()).unwrap();
        assert_eq!(sheet14.dimensions(), (128, 128), "BedrockHex sheets must be native 128x128");
        // Verify no Hangul Jamo Extended-A (A960..A97F) or Myanmar (1000..109F) slots are allocated
        for tier in res.manifest_json["tiers"].as_array().unwrap() {
            for r in tier["ranges"].as_array().unwrap() {
                let s = r[0].as_u64().unwrap() as u32;
                let e = r[1].as_u64().unwrap() as u32;
                assert!(e < 0xA960 || s > 0xA97F, "must not allocate Hangul Jamo Fullwidth {:X}..{:X}", s, e);
                assert!(e < 0x1000 || s > 0x109F, "must not allocate Myanmar {:X}..{:X}", s, e);
            }
        }
    }

    #[test]
    fn native_small_caps_on_a_replaced_page_are_drawn_back() {
        let mut rp = IndexMap::new();
        inject_bedrock_hex(&mut rp, None, &BTreeSet::new()).expect("bedrock_hex failed");
        let a7 = image::load_from_memory(rp.get("font/glyph_A7.png").expect("page A7 is used")).unwrap().to_rgba8();
        for cp in [0xA730u32, 0xA731] {
            let local = cp & 0xFF;
            let (x0, y0) = ((local & 0x0F) * 8, ((local >> 4) & 0x0F) * 8);
            let lit = (0..8).flat_map(|y| (0..8).map(move |x| (x, y))).filter(|&(x, y)| a7.get_pixel(x0 + x, y0 + y)[3] > 0).count();
            assert!(lit > 4, "U+{:04X} must keep a visible glyph on the replaced page", cp);
        }
    }
}
