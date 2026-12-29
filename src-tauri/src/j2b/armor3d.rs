//! Worn 3D armor.
//!
//! Java draws 3D armor with a core shader: every `equipment` layer of a piece uses one picture that holds model data
//! instead of armor art. Bedrock needs no shader, so the cubes of the piece's own item model are put on the player's
//! bones and shown by the item's attachable while it is worn.
//!
//! Where the cubes go, best source first:
//! 1. `assets/<ns>/armor3d.json` (or `studio-content.json` beside the pack): bone, position and tilt of every part.
//! 2. Part models beside the piece (`<piece>.<bone>[.n].json`): the bone of every cube.
//! 3. The place of a cube on the body.

use crate::j2b::model::resolve_model_by_ref;
use crate::j2b::types::{normalize_ref, split_ns, ArmorSlot, ModelElement};
use crate::j2b::vfs::PackVfs;
use serde_json::Value;
use std::collections::{HashMap, HashSet};

/// First pixel of an armor picture that holds model data (obj³ format)
const DATA_MARK: [u8; 3] = [12, 34, 56];
/// Height of a piece's item model below the body: helmets are centred on the head, the rest on the body
const HELMET_ANCHOR_Y: f32 = 28.0;
const BODY_ANCHOR_Y: f32 = 12.0;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum WornBone {
    Head,
    Body,
    RightArm,
    LeftArm,
    RightLeg,
    LeftLeg,
}

impl WornBone {
    pub const ALL: [WornBone; 6] = [
        WornBone::Head,
        WornBone::Body,
        WornBone::RightArm,
        WornBone::LeftArm,
        WornBone::RightLeg,
        WornBone::LeftLeg,
    ];

    fn parse(s: &str) -> Option<Self> {
        Some(match s {
            "head" => WornBone::Head,
            "body" | "waist" => WornBone::Body,
            "right_arm" => WornBone::RightArm,
            "left_arm" => WornBone::LeftArm,
            "right_leg" | "right_foot" => WornBone::RightLeg,
            "left_leg" | "left_foot" => WornBone::LeftLeg,
            _ => return None,
        })
    }

    /// Name and pivot of the bone in Bedrock's own player armor geometry (all but `body` hang from `body`)
    pub fn bedrock(self) -> (&'static str, [f64; 3]) {
        match self {
            WornBone::Head => ("head", [0.0, 24.0, 0.0]),
            WornBone::Body => ("body", [0.0, 24.0, 0.0]),
            WornBone::RightArm => ("rightArm", [-5.0, 22.0, 0.0]),
            WornBone::LeftArm => ("leftArm", [5.0, 22.0, 0.0]),
            WornBone::RightLeg => ("rightLeg", [-1.9, 12.0, 0.0]),
            WornBone::LeftLeg => ("leftLeg", [1.9, 12.0, 0.0]),
        }
    }
}

/// Cubes that sit on one bone. A point `p` of a cube is at `p - 8 + anchor` on the body (Y up, front = +Z), after
/// turning by `rotation` around `anchor`.
#[derive(Debug, Clone)]
pub struct WornPart {
    pub bone: WornBone,
    pub elements: Vec<ModelElement>,
    pub anchor: [f32; 3],
    pub rotation: [f32; 3],
}

struct PartRef {
    bone: WornBone,
    model: String,
    anchor: [f32; 3],
    rotation: [f32; 3],
}

#[derive(Default)]
pub struct Armor3dIndex {
    /// `ns:id` (lower case) of the equipment files whose picture holds model data
    assets: HashSet<String>,
    /// Item model of a piece -> its parts
    listed: HashMap<String, Vec<PartRef>>,
    /// Item model of a piece -> part models beside it
    beside: HashMap<String, Vec<(WornBone, String)>>,
}

pub fn is_model_data(png: &[u8]) -> bool {
    image::load_from_memory(png)
        .map(|i| {
            let i = i.to_rgba8();
            i.width() > 0 && i.height() > 0 && i.get_pixel(0, 0).0[..3] == DATA_MARK
        })
        .unwrap_or(false)
}

fn vec3(v: Option<&Value>) -> [f32; 3] {
    let mut out = [0.0; 3];
    if let Some(a) = v.and_then(|v| v.as_array()) {
        for (o, n) in out.iter_mut().zip(a) {
            *o = n.as_f64().unwrap_or(0.0) as f32;
        }
    }
    out
}

/// `armor3d:<set>/<piece>` is how RP Engine writes `minecraft:item/armor3d/<set>/<piece>`
fn listed_ref(raw: &str) -> String {
    match raw.strip_prefix("armor3d:") {
        Some(p) => normalize_ref(&format!("minecraft:item/armor3d/{}", p)),
        None => normalize_ref(raw),
    }
}

impl Armor3dIndex {
    pub fn build(vfs: &PackVfs) -> Self {
        let mut ix = Self::default();
        let mut seen: HashMap<String, bool> = HashMap::new();
        for (path, bytes) in vfs.iter() {
            let low = path.to_ascii_lowercase();
            if !low.ends_with(".json") {
                continue;
            }
            let rel = low.find("assets/").map(|p| &low[p + 7..]);
            if low.ends_with("studio-content.json") || rel.map(|r| r.ends_with("/armor3d.json") && r.matches('/').count() == 1).unwrap_or(false) {
                ix.read_list(bytes);
                continue;
            }
            let Some((ns, rest)) = rel.and_then(|r| r.split_once('/')) else { continue };
            if let Some(id) = rest.strip_prefix("equipment/").or_else(|| rest.strip_prefix("models/equipment/")) {
                let Ok(v) = serde_json::from_slice::<Value>(bytes) else { continue };
                let data = v.get("layers").and_then(|l| l.as_object()).into_iter().flatten().any(|(kind, list)| {
                    let Some(tex) = list.get(0).and_then(|l| l.get("texture")).and_then(|t| t.as_str()) else { return false };
                    let (tns, tp) = split_ns(tex);
                    let tref = format!("{}:entity/equipment/{}/{}", tns, kind, tp);
                    *seen.entry(tref).or_insert_with_key(|t| vfs.get_texture(t).map(|(_, b)| is_model_data(b)).unwrap_or(false))
                });
                if data {
                    ix.assets.insert(format!("{}:{}", ns, id.trim_end_matches(".json")));
                }
            } else if let Some(m) = rest.strip_prefix("models/") {
                let m = m.trim_end_matches(".json");
                let (dir, file) = m.rsplit_once('/').unwrap_or(("", m));
                let mut words = file.split('.');
                if let (Some(piece), Some(bone)) = (words.next(), words.next().and_then(WornBone::parse)) {
                    let base = normalize_ref(&format!("{}:{}/{}", ns, dir, piece));
                    ix.beside.entry(base).or_default().push((bone, format!("{}:{}", ns, m)));
                }
            }
        }
        for v in ix.beside.values_mut() {
            v.sort_by(|a, b| a.1.cmp(&b.1));
        }
        ix
    }

    fn read_list(&mut self, bytes: &[u8]) {
        let Ok(v) = serde_json::from_slice::<Value>(bytes) else { return };
        for piece in v
            .get("armor3d")
            .and_then(|a| a.as_array())
            .into_iter()
            .flatten()
            .filter_map(|s| s.get("pieces").and_then(|p| p.as_array()))
            .flatten()
        {
            let Some(item) = piece.get("item").and_then(|i| i.as_str()) else { continue };
            let parts: Vec<PartRef> = piece
                .get("parts")
                .and_then(|p| p.as_array())
                .into_iter()
                .flatten()
                .filter_map(|p| {
                    Some(PartRef {
                        bone: WornBone::parse(p.get("bone")?.as_str()?)?,
                        model: listed_ref(p.get("model")?.as_str()?),
                        anchor: vec3(p.get("anchor")),
                        rotation: vec3(p.get("rotation")),
                    })
                })
                .collect();
            if !parts.is_empty() {
                self.listed.insert(listed_ref(item), parts);
            }
        }
    }

    pub fn is_empty(&self) -> bool {
        self.assets.is_empty() && self.listed.is_empty()
    }

    /// Whether this armor piece is drawn in 3D when worn: its equipment file says so, or one named after its model does
    pub fn matches(&self, equipment_asset: Option<&str>, model_ref: &str) -> bool {
        if self.is_empty() {
            return false;
        }
        if self.listed.contains_key(&normalize_ref(model_ref)) {
            return true;
        }
        if let Some(a) = equipment_asset {
            return self.assets.contains(&normalize_ref(a).to_ascii_lowercase());
        }
        let low = normalize_ref(model_ref).to_ascii_lowercase();
        let (_, path) = split_ns(&low);
        let mut words = path.rsplit('/');
        let (Some(piece), Some(set)) = (words.next(), words.next()) else { return false };
        let name = format!("{}_{}", set, piece);
        self.assets.iter().any(|a| {
            let id = a.split_once(':').map(|(_, i)| i).unwrap_or(a);
            id == name || id == piece || id.strip_suffix(name.as_str()).map(|p| p.ends_with('_')).unwrap_or(false)
        })
    }

    pub fn parts(
        &self,
        vfs: &PackVfs,
        sprite_aliases: &HashMap<String, String>,
        model_ref: &str,
        slot: ArmorSlot,
        whole: &[ModelElement],
    ) -> Vec<WornPart> {
        let key = normalize_ref(model_ref);
        if let Some(list) = self.listed.get(&key) {
            let parts: Option<Vec<WornPart>> = list
                .iter()
                .map(|p| {
                    let m = resolve_model_by_ref(vfs, &p.model, sprite_aliases)?;
                    Some(WornPart { bone: p.bone, elements: m.elements, anchor: p.anchor, rotation: p.rotation })
                })
                .collect();
            if let Some(parts) = parts {
                return parts;
            }
        }

        let mut known: Vec<(WornBone, ModelElement)> = Vec::new();
        for (bone, r) in self.beside.get(&key).into_iter().flatten() {
            if let Some(m) = resolve_model_by_ref(vfs, r, sprite_aliases) {
                known.extend(m.elements.into_iter().map(|e| (*bone, e)));
            }
        }
        let anchor = [0.0, if slot == ArmorSlot::Helmet { HELMET_ANCHOR_Y } else { BODY_ANCHOR_Y }, 0.0];
        let mut by_bone: Vec<WornPart> = Vec::new();
        for e in whole {
            let bone = match known.iter().position(|(_, k)| same_cube(k, e)) {
                Some(i) => known.swap_remove(i).0,
                None => guess_bone(slot, e, anchor[1]),
            };
            match by_bone.iter_mut().find(|p| p.bone == bone) {
                Some(p) => p.elements.push(e.clone()),
                None => by_bone.push(WornPart { bone, elements: vec![e.clone()], anchor, rotation: [0.0; 3] }),
            }
        }
        by_bone.sort_by_key(|p| WornBone::ALL.iter().position(|b| *b == p.bone));
        by_bone
    }
}

/// Same size and same pictures on the same sides: a part's cube and its copy in the whole piece
fn same_cube(a: &ModelElement, b: &ModelElement) -> bool {
    (0..3).all(|i| ((a.to[i] - a.from[i]) - (b.to[i] - b.from[i])).abs() < 0.05)
        && a.faces.len() == b.faces.len()
        && a.faces.iter().all(|(k, f)| {
            b.faces.get(k).map(|g| f.texture == g.texture && f.rotation == g.rotation && f.uv.iter().zip(&g.uv).all(|(x, y)| (x - y).abs() < 0.01)).unwrap_or(false)
        })
}

/// Left/right and up/down reach of a cube on the body: `[min x, max x, min y, max y]`
fn reach(e: &ModelElement, anchor_y: f32) -> [f32; 4] {
    let mut r = [f32::INFINITY, f32::NEG_INFINITY, f32::INFINITY, f32::NEG_INFINITY];
    for i in 0..8 {
        let p = [
            if i & 1 == 0 { e.from[0] } else { e.to[0] },
            if i & 2 == 0 { e.from[1] } else { e.to[1] },
            if i & 4 == 0 { e.from[2] } else { e.to[2] },
        ];
        let (mut x, mut y) = (p[0], p[1]);
        if let Some(t) = &e.rotation {
            let (s, c) = t.angle.to_radians().sin_cos();
            let d = [p[0] - t.origin[0], p[1] - t.origin[1], p[2] - t.origin[2]];
            match t.axis {
                'x' => y = t.origin[1] + d[1] * c - d[2] * s,
                'y' => x = t.origin[0] + d[0] * c + d[2] * s,
                _ => {
                    x = t.origin[0] + d[0] * c - d[1] * s;
                    y = t.origin[1] + d[0] * s + d[1] * c;
                }
            }
        }
        let (x, y) = (x - 8.0, y - 8.0 + anchor_y);
        r = [r[0].min(x), r[1].max(x), r[2].min(y), r[3].max(y)];
    }
    r
}

fn guess_bone(slot: ArmorSlot, e: &ModelElement, anchor_y: f32) -> WornBone {
    let [x0, x1, y0, y1] = reach(e, anchor_y);
    let (x, y) = ((x0 + x1) * 0.5, (y0 + y1) * 0.5);
    let side = |r, l| if x < 0.0 { r } else { l };
    match slot {
        ArmorSlot::Helmet => WornBone::Head,
        ArmorSlot::Boots => side(WornBone::RightLeg, WornBone::LeftLeg),
        // arms reach from 4 to 8 beside the body
        ArmorSlot::Chestplate if x.abs() >= 4.0 && (x0 >= 0.0 || x1 <= 0.0) && x0.abs().max(x1.abs()) > 5.0 => {
            side(WornBone::RightArm, WornBone::LeftArm)
        }
        ArmorSlot::Chestplate => WornBone::Body,
        ArmorSlot::Leggings if y >= 10.5 || (x0 < -1.0 && x1 > 1.0) => WornBone::Body,
        ArmorSlot::Leggings => side(WornBone::RightLeg, WornBone::LeftLeg),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::j2b::types::ConvertOptions;
    use crate::j2b::{atlas, run_conversion, run_scan};
    use image::{ImageBuffer, Rgba};
    use serde_json::json;

    fn png(first: [u8; 4], rest: [u8; 4]) -> Vec<u8> {
        let mut img = ImageBuffer::from_pixel(64, 64, Rgba(rest));
        img.put_pixel(0, 0, Rgba(first));
        atlas::encode_rgba_png(&img).unwrap()
    }

    fn cube(from: [f32; 3], to: [f32; 3], u: f32) -> Value {
        let face = json!({ "uv": [u, 0, u + 1.0, 1], "texture": "#a" });
        json!({ "from": from, "to": to, "faces": { "north": face, "south": face, "up": face } })
    }

    /// A chestplate of three cubes: body, right arm (x < 0), left arm
    fn pack(extra: Vec<(&str, Vec<u8>)>, data: bool) -> PackVfs {
        let tex = json!({ "a": "my:item/set/art" });
        let model = json!({ "textures": tex, "elements": [
            cube([4.0, 8.0, 5.0], [12.0, 20.0, 11.0], 0.0),
            cube([0.0, 8.0, 5.0], [4.0, 20.0, 11.0], 2.0),
            cube([12.0, 8.0, 5.0], [16.0, 20.0, 11.0], 4.0)
        ] });
        let items = json!({ "model": { "type": "range_dispatch", "property": "custom_model_data", "entries": [
            { "threshold": 7, "model": { "type": "model", "model": "my:item/set/chestplate" } }
        ] } });
        let layer = json!({ "layers": { "humanoid": [{ "texture": "my:set", "dyeable": { "color_when_undyed": 1 } }] } });
        let mut f: Vec<(String, Vec<u8>)> = vec![
            ("assets/minecraft/items/iron_chestplate.json".into(), serde_json::to_vec(&items).unwrap()),
            ("assets/my/models/item/set/chestplate.json".into(), serde_json::to_vec(&model).unwrap()),
            ("assets/my/textures/item/set/art.png".into(), png([9, 9, 9, 255], [200, 30, 30, 255])),
            ("assets/my/equipment/set_chestplate.json".into(), serde_json::to_vec(&layer).unwrap()),
            (
                "assets/my/textures/entity/equipment/humanoid/set.png".into(),
                png(if data { [12, 34, 56, 252] } else { [1, 2, 3, 255] }, [80, 80, 80, 255]),
            ),
        ];
        f.extend(extra.into_iter().map(|(k, v)| (k.to_string(), v)));
        PackVfs::from_entries("armor", f)
    }

    fn convert(vfs: PackVfs) -> (usize, HashMap<String, Value>, Vec<String>) {
        let (mut session, _) = run_scan(vfs, vec!["memory".into()], None);
        let summary = run_conversion(&mut session, ConvertOptions::default(), None).unwrap();
        let rp = &session.built.as_ref().unwrap().rp_entries;
        let names = rp.keys().cloned().collect();
        let json = rp.iter().filter_map(|(k, v)| serde_json::from_slice(v).ok().map(|j| (k.clone(), j))).collect();
        (summary.armor_attachables, json, names)
    }

    fn worn(files: &HashMap<String, Value>) -> Vec<Value> {
        let g = files.iter().find(|(k, _)| k.starts_with("models/entity/worn_")).expect("worn geometry").1;
        g["minecraft:geometry"][0]["bones"].as_array().unwrap().clone()
    }

    #[test]
    fn cubes_go_to_the_bones_they_sit_on() {
        let (armor, files, names) = convert(pack(vec![], true));
        assert_eq!(armor, 1);
        let bones = worn(&files);
        let on = |n: &str| bones.iter().filter(|b| b["parent"] == n && b.get("cubes").is_some()).count();
        assert_eq!((on("body"), on("rightArm"), on("leftArm"), on("head")), (1, 1, 1, 0));
        // turned around the anchor: x 0..4 on the model is x -8..-4 on the body, as is Bedrock's right arm
        let arm = bones.iter().find(|b| b["parent"] == "rightArm").unwrap();
        assert_eq!((&arm["rotation"], &arm["pivot"]), (&json!([0.0, 180.0, 0.0]), &json!([0.0, 12.0, 0.0])));
        assert_eq!(arm["cubes"][0]["origin"][0].as_f64().unwrap().round(), 4.0);
        assert_eq!(arm["cubes"][0]["origin"][1].as_f64().unwrap().round(), 12.0);
        let att = files.iter().find(|(k, _)| k.starts_with("attachables/")).unwrap().1;
        let d = &att["minecraft:attachable"]["description"];
        assert!(d["geometry"]["worn"].as_str().unwrap().contains("worn_"));
        assert_eq!(d["render_controllers"].as_array().unwrap().len(), 2);
        assert!(!names.iter().any(|n| n.starts_with("textures/zarmor")), "model data is no armor art");
    }

    #[test]
    fn the_part_list_wins_and_keeps_the_tilt() {
        let part = json!({ "textures": { "a": "my:item/set/art" }, "elements": [cube([7.0, 7.0, 7.0], [9.0, 9.0, 9.0], 0.0)] });
        let list = json!({ "armor3d": [{ "id": "set", "pieces": [{ "piece": "chestplate", "item": "my:item/set/chestplate", "parts": [
            { "bone": "left_arm", "model": "my:item/set/chestplate.left_arm", "anchor": [6, 20, 2], "rotation": [10, 20, 30] }
        ] }] }] });
        let (armor, files, _) = convert(pack(
            vec![
                ("assets/my/models/item/set/chestplate.left_arm.json", serde_json::to_vec(&part).unwrap()),
                ("assets/my/armor3d.json", serde_json::to_vec(&list).unwrap()),
            ],
            false,
        ));
        assert_eq!(armor, 1);
        let bones = worn(&files);
        let tilt = bones.iter().find(|b| b["name"] == "kz_a0_r").expect("tilted bone");
        assert_eq!((&tilt["parent"], &tilt["pivot"], &tilt["rotation"]), (&json!("leftArm"), &json!([6.0, 20.0, -2.0]), &json!([10.0, -20.0, -30.0])));
        assert_eq!(bones.iter().filter(|b| b.get("cubes").is_some()).count(), 1);
    }

    #[test]
    fn a_part_model_names_the_bone_of_its_cubes() {
        // the cube over the right arm belongs to the body
        let part = json!({ "textures": { "a": "my:item/set/art" }, "elements": [cube([1.0, 1.0, 1.0], [5.0, 13.0, 7.0], 2.0)] });
        let (_, files, _) = convert(pack(vec![("assets/my/models/item/set/chestplate.body.1.json", serde_json::to_vec(&part).unwrap())], true));
        let bones = worn(&files);
        assert!(!bones.iter().any(|b| b["parent"] == "rightArm"));
        assert_eq!(bones.iter().find(|b| b["parent"] == "body" && b.get("cubes").is_some()).unwrap()["cubes"].as_array().unwrap().len(), 2);
    }

    #[test]
    fn ordinary_armor_gets_no_worn_geometry() {
        let (_, files, _) = convert(pack(vec![], false));
        assert!(!files.keys().any(|k| k.contains("worn_")));
    }
}
