//! Data pack reader: finds which vanilla item carries each custom `item_model`.
//!
//! A resource pack only says what `ns:thing` looks like. The data pack says which item it is put on
//! (`minecraft:poisonous_potato` with `item_model: "ns:thing"`), and Geyser mappings are keyed by that item.
//! Read from `data/**`: loot tables, recipes, trades, item modifiers (JSON) and functions (`.mcfunction`).
//! Models only ever swapped onto an `item_display` (`data modify ... item_model set value "ns:thing"`) get the
//! item their display entities are summoned with.
//!
//! Java twin: `plugins/KaizerConverter/.../j2b/DatapackIndex.java`. Keep both giving the same result.

use crate::j2b::vfs::PackVfs;
use serde_json::Value;
use std::collections::{BTreeMap, BTreeSet, HashMap};

const MODEL_KEYS: [&str; 2] = ["minecraft:item_model", "item_model"];

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct DatapackItem {
    /// Vanilla items that carry this model, in the order they were found
    pub bases: Vec<String>,
    pub name: Option<String>,
    pub equipment_asset: Option<String>,
    /// True when the base comes from the display entities, not from an item definition
    pub display_only: bool,
}

#[derive(Debug, Clone, Default)]
pub struct DatapackIndex {
    pub items: BTreeMap<String, DatapackItem>,
    /// Number of `data/**` files read (0 = no data pack in the sources)
    pub files: usize,
}

impl DatapackIndex {
    pub fn get(&self, item_model: &str) -> Option<&DatapackItem> {
        self.items.get(&item_model.to_ascii_lowercase())
    }
}

/// `.../data/<ns>/<kind>/<rest>` split into its parts (any wrapper or overlay folder in front is fine).
fn split_data_path(path: &str) -> Option<(String, String, String)> {
    let low = path.to_ascii_lowercase();
    let start = if low.starts_with("data/") { 0 } else { low.find("/data/")? + 1 };
    if low[..start].contains("assets/") {
        return None;
    }
    let mut it = low[start + 5..].splitn(3, '/');
    let (ns, kind, rest) = (it.next()?, it.next()?, it.next()?);
    if ns.is_empty() || kind.is_empty() || rest.is_empty() {
        return None;
    }
    Some((ns.to_string(), kind.to_string(), rest.to_string()))
}

fn norm_id(raw: &str) -> Option<String> {
    let s = raw.trim().to_ascii_lowercase();
    let full = if s.contains(':') { s } else { format!("minecraft:{}", s) };
    let ok = full.len() > 2
        && full.bytes().all(|c| c.is_ascii_alphanumeric() || matches!(c, b'_' | b'-' | b'.' | b'/' | b':'));
    if ok && !full.ends_with(':') { Some(full) } else { None }
}

struct Builder<'a> {
    index: DatapackIndex,
    lang: HashMap<String, String>,
    /// loot table id -> parsed JSON (for entries that point at another table)
    loot: HashMap<String, &'a Value>,
    /// (function folder, model) in the order they were met
    mentions: Vec<(String, String)>,
    /// function folder -> item its display entities are summoned with -> times
    display: BTreeMap<String, BTreeMap<String, usize>>,
    /// `assets/<ns>/items/*.json` ids of the resource pack
    known_models: &'a BTreeSet<String>,
}

impl<'a> Builder<'a> {
    fn add(&mut self, model: &str, base: &str) {
        let (Some(m), Some(b)) = (norm_id(model), norm_id(base)) else { return };
        if b == "minecraft:air" {
            return;
        }
        let e = self.index.items.entry(m).or_default();
        if !e.bases.contains(&b) {
            e.bases.push(b);
        }
    }

    fn text_of(&self, v: &Value) -> Option<String> {
        let s = match v {
            Value::String(s) => s.clone(),
            Value::Object(o) => {
                let tr = o.get("translate").and_then(|t| t.as_str());
                tr.and_then(|k| self.lang.get(k).cloned())
                    .or_else(|| o.get("fallback").and_then(|f| f.as_str()).map(String::from))
                    .or_else(|| o.get("text").and_then(|f| f.as_str()).map(String::from))?
            }
            Value::Array(a) => return a.first().and_then(|f| self.text_of(f)),
            _ => return None,
        };
        let t = s.trim().to_string();
        if t.is_empty() { None } else { Some(t) }
    }

    /// The first item a loot table gives (follows table references a few levels)
    fn loot_base(&self, table: &str, depth: u8) -> Option<String> {
        if depth > 4 {
            return None;
        }
        fn first_item(b: &Builder<'_>, v: &Value, depth: u8) -> Option<String> {
            match v {
                Value::Array(a) => a.iter().find_map(|x| first_item(b, x, depth)),
                Value::Object(o) => {
                    let ty = o.get("type").and_then(|t| t.as_str()).unwrap_or("");
                    if ty.trim_start_matches("minecraft:") == "item" {
                        if let Some(n) = o.get("name").and_then(|n| n.as_str()) {
                            return norm_id(n);
                        }
                    }
                    if ty.trim_start_matches("minecraft:") == "loot_table" {
                        if let Some(n) = o.get("value").or_else(|| o.get("name")).and_then(|n| n.as_str()) {
                            return norm_id(n).and_then(|id| b.loot_base(&id, depth + 1));
                        }
                    }
                    ["pools", "entries", "children"].iter().find_map(|k| o.get(*k).and_then(|x| first_item(b, x, depth)))
                }
                _ => None,
            }
        }
        self.loot.get(table).and_then(|v| first_item(self, v, depth))
    }

    fn scan_json(&mut self, v: &Value, base: Option<&str>) {
        match v {
            Value::Array(a) => a.iter().for_each(|x| self.scan_json(x, base)),
            Value::Object(o) => {
                let ty = o.get("type").and_then(|t| t.as_str()).unwrap_or("");
                let ty = ty.trim_start_matches("minecraft:");
                let comps = o.get("components").and_then(|c| c.as_object());
                let mut here: Option<String> = None;
                if ty == "item" {
                    here = o.get("name").and_then(|n| n.as_str()).and_then(norm_id);
                } else if ty == "loot_table" {
                    here = o
                        .get("value")
                        .or_else(|| o.get("name"))
                        .and_then(|n| n.as_str())
                        .and_then(norm_id)
                        .and_then(|id| self.loot_base(&id, 0));
                }
                if here.is_none() && comps.is_some() {
                    here = ["id", "item", "items"]
                        .iter()
                        .find_map(|k| o.get(*k).and_then(|x| x.as_str()))
                        .and_then(norm_id);
                }
                let eff = here.as_deref().or(base);
                if let Some(c) = comps {
                    let model = MODEL_KEYS.iter().find_map(|k| c.get(*k)).and_then(|m| m.as_str()).and_then(norm_id);
                    if let Some(model) = model {
                        if let Some(b) = eff {
                            self.add(&model, b);
                        }
                        let name = ["minecraft:item_name", "item_name", "minecraft:custom_name", "custom_name"]
                            .iter()
                            .find_map(|k| c.get(*k))
                            .and_then(|n| self.text_of(n));
                        let asset = ["minecraft:equippable", "equippable"]
                            .iter()
                            .find_map(|k| c.get(*k))
                            .and_then(|q| q.get("asset_id"))
                            .and_then(|a| a.as_str())
                            .and_then(norm_id);
                        if eff.is_some() {
                            let e = self.index.items.entry(model).or_default();
                            if e.name.is_none() {
                                e.name = name;
                            }
                            if e.equipment_asset.is_none() {
                                e.equipment_asset = asset;
                            }
                        }
                    }
                }
                let eff_owned = eff.map(String::from);
                for x in o.values() {
                    self.scan_json(x, eff_owned.as_deref());
                }
            }
            Value::String(s) => self.mention("", s),
            _ => {}
        }
    }

    fn mention(&mut self, folder: &str, s: &str) {
        if !s.contains(':') || s.len() > 200 {
            return;
        }
        if let Some(id) = norm_id(s) {
            if self.known_models.contains(&id) {
                self.mentions.push((folder.to_string(), id));
            }
        }
    }

    fn scan_function(&mut self, folder: &str, text: &str) {
        for line in text.lines() {
            let l = line.trim();
            if l.is_empty() || l.starts_with('#') || !(l.contains(':') || l.contains("item_model")) {
                continue;
            }
            let parsed = parse_command(l);
            let is_display = l.contains("item_display");
            for (obj, model) in &parsed.models {
                let base = match obj {
                    Owner::Bracket(b) => Some(b.clone()),
                    Owner::Object(i) => {
                        let o = &parsed.objects[*i];
                        o.parent.and_then(|p| parsed.objects[p].id.clone()).or_else(|| o.id.clone())
                    }
                    Owner::None => None,
                };
                if let Some(b) = base {
                    self.add(model, &b);
                }
            }
            if is_display {
                for o in &parsed.objects {
                    if o.key == "item" {
                        if let Some(id) = o.id.as_deref().and_then(norm_id).filter(|i| i != "minecraft:air") {
                            *self.display.entry(folder.to_string()).or_default().entry(id).or_insert(0) += 1;
                        }
                    }
                }
            }
            for s in &parsed.strings {
                self.mention(folder, s);
            }
        }
    }

    fn finish(mut self) -> DatapackIndex {
        let mut global: BTreeMap<String, usize> = BTreeMap::new();
        for m in self.display.values() {
            for (k, n) in m {
                *global.entry(k.clone()).or_insert(0) += n;
            }
        }
        // most used wins, the first in alphabetical order on a tie
        let top = |m: &BTreeMap<String, usize>| -> Option<String> {
            let mut best: Option<(&String, usize)> = None;
            for (k, &n) in m {
                if best.map(|(_, b)| n > b).unwrap_or(true) {
                    best = Some((k, n));
                }
            }
            best.map(|(k, _)| k.clone())
        };
        let global_top = top(&global);
        for (folder, model) in std::mem::take(&mut self.mentions) {
            let e = self.index.items.entry(model.clone()).or_default();
            if !e.bases.is_empty() && !e.display_only {
                continue;
            }
            let own = self.display.get(&folder).and_then(&top);
            let Some(b) = own.or_else(|| global_top.clone()) else { continue };
            e.display_only = true;
            if !e.bases.contains(&b) {
                e.bases.push(b);
            }
        }
        self.index.items.retain(|_, v| !v.bases.is_empty());
        self.index
    }
}

#[derive(Debug)]
enum Owner {
    Bracket(String),
    Object(usize),
    None,
}

#[derive(Debug, Default)]
struct Obj {
    parent: Option<usize>,
    key: String,
    id: Option<String>,
}

#[derive(Debug, Default)]
struct ParsedCommand {
    objects: Vec<Obj>,
    models: Vec<(Owner, String)>,
    strings: Vec<String>,
}

enum Frame {
    Obj(usize),
    /// `[`: the item id written in front of it, if any
    Bracket(String),
}

fn is_word(c: char) -> bool {
    c.is_ascii_alphanumeric() || matches!(c, '_' | ':' | '.' | '/' | '-')
}

/// One command line read far enough to know, for every `item_model`, which item it belongs to: the id in front
/// of `id[...]`, or the `id` next to the `components` compound.
fn parse_command(line: &str) -> ParsedCommand {
    let ch: Vec<char> = line.chars().collect();
    let mut out = ParsedCommand::default();
    let mut stack: Vec<Frame> = Vec::new();
    let mut i = 0usize;
    let mut last_word = String::new();
    let mut last_word_end = usize::MAX;
    let mut pending_key = String::new();
    while i < ch.len() {
        let c = ch[i];
        let mut token: Option<(String, bool)> = None;
        if c == '"' || c == '\'' {
            let mut s = String::new();
            i += 1;
            while i < ch.len() && ch[i] != c {
                if ch[i] == '\\' && i + 1 < ch.len() {
                    i += 1;
                }
                s.push(ch[i]);
                i += 1;
            }
            i += 1;
            token = Some((s, true));
        } else if is_word(c) {
            let mut s = String::new();
            while i < ch.len() && is_word(ch[i]) {
                s.push(ch[i]);
                i += 1;
            }
            // `key:value` without quotes: the colon ends a known key
            if let Some((k, v)) = split_bare_key(&s) {
                let next_at = i;
                handle_key(&mut out, &stack, &k, if v.is_empty() { read_value(&ch, &mut i) } else { Some(v) });
                pending_key = k;
                if i != next_at {
                    last_word.clear();
                }
                continue;
            }
            last_word = s.clone();
            last_word_end = i;
            token = Some((s, false));
        }
        if let Some((s, quoted)) = token {
            let mut j = i;
            while j < ch.len() && ch[j] == ' ' {
                j += 1;
            }
            if j < ch.len() && (ch[j] == ':' || ch[j] == '=') {
                i = j + 1;
                let v = read_value(&ch, &mut i);
                handle_key(&mut out, &stack, &s, v);
                pending_key = s;
            } else if quoted {
                out.strings.push(s);
            }
            continue;
        }
        match c {
            '{' => {
                let parent = stack.iter().rev().find_map(|f| match f {
                    Frame::Obj(o) => Some(*o),
                    Frame::Bracket(_) => None,
                });
                out.objects.push(Obj { parent, key: std::mem::take(&mut pending_key), id: None });
                stack.push(Frame::Obj(out.objects.len() - 1));
            }
            '[' => {
                let id = if last_word_end == i { last_word.clone() } else { String::new() };
                pending_key.clear();
                stack.push(Frame::Bracket(id));
            }
            '}' | ']' => {
                stack.pop();
            }
            ',' => pending_key.clear(),
            _ => {}
        }
        i += 1;
    }
    out
}

/// `id:` / `item_model:` / `components:` glued to what follows (`{id:stone}`), where `:` is also an id character
fn split_bare_key(s: &str) -> Option<(String, String)> {
    for k in ["minecraft:item_model:", "item_model:", "components:", "item:", "id:"] {
        if let Some(rest) = s.strip_prefix(k) {
            return Some((k[..k.len() - 1].to_string(), rest.to_string()));
        }
    }
    s.strip_suffix(':').map(|k| (k.to_string(), String::new()))
}

/// A quoted or bare value at `i`; nothing is consumed for `{` and `[`
fn read_value(ch: &[char], i: &mut usize) -> Option<String> {
    while *i < ch.len() && ch[*i] == ' ' {
        *i += 1;
    }
    if *i >= ch.len() {
        return None;
    }
    let q = ch[*i];
    let mut s = String::new();
    if q == '"' || q == '\'' {
        *i += 1;
        while *i < ch.len() && ch[*i] != q {
            if ch[*i] == '\\' && *i + 1 < ch.len() {
                *i += 1;
            }
            s.push(ch[*i]);
            *i += 1;
        }
        *i += 1;
        return Some(s);
    }
    while *i < ch.len() && is_word(ch[*i]) {
        s.push(ch[*i]);
        *i += 1;
    }
    if s.is_empty() { None } else { Some(s) }
}

fn handle_key(out: &mut ParsedCommand, stack: &[Frame], key: &str, value: Option<String>) {
    let Some(v) = value else { return };
    if MODEL_KEYS.contains(&key) {
        let owner = match stack.last() {
            Some(Frame::Bracket(id)) if !id.is_empty() => Owner::Bracket(id.clone()),
            Some(Frame::Obj(o)) => Owner::Object(*o),
            _ => Owner::None,
        };
        if let Some(m) = norm_id(&v) {
            out.models.push((owner, m));
        }
    } else if key == "id" {
        if let Some(Frame::Obj(o)) = stack.last() {
            out.objects[*o].id = norm_id(&v);
        }
    }
    out.strings.push(v);
}

/// Reads every data pack file in the sources. `known_models`: ids of the resource pack's own item definitions.
pub fn build_index(vfs: &PackVfs, known_models: &BTreeSet<String>) -> DatapackIndex {
    let mut json_files: Vec<(String, String, String, Value)> = Vec::new();
    let mut functions: Vec<(String, String, &str)> = Vec::new();
    let mut lang: HashMap<String, String> = HashMap::new();
    let mut files = 0usize;
    for (path, bytes) in vfs.iter() {
        let low = path.to_ascii_lowercase();
        if low.ends_with("/lang/en_us.json") && low.contains("assets/") {
            if let Ok(Value::Object(o)) = serde_json::from_slice::<Value>(bytes) {
                for (k, v) in o {
                    if let Value::String(s) = v {
                        lang.entry(k).or_insert(s);
                    }
                }
            }
            continue;
        }
        let Some((ns, kind, rest)) = split_data_path(path) else { continue };
        let Ok(raw) = std::str::from_utf8(bytes) else { continue };
        if rest.ends_with(".json") && !matches!(kind.as_str(), "tags" | "worldgen" | "lang") {
            if let Ok(v) = serde_json::from_str::<Value>(raw.trim_start_matches('\u{feff}')) {
                files += 1;
                json_files.push((low, ns, format!("{}/{}", kind, rest), v));
            }
        } else if rest.ends_with(".mcfunction") && (kind == "function" || kind == "functions") {
            files += 1;
            // `cooking_pot/place.mcfunction` and `cooking_pot/ui/tick.mcfunction` share their display entities
            let folder = rest.split_once('/').map(|(f, _)| f).unwrap_or("");
            functions.push((low, format!("{}:{}", ns, folder), raw));
        }
    }
    json_files.sort_by(|a, b| a.0.cmp(&b.0));
    functions.sort_by(|a, b| a.0.cmp(&b.0));

    let mut loot: HashMap<String, &Value> = HashMap::new();
    for (_, ns, rel, v) in &json_files {
        if let Some(r) = rel.strip_prefix("loot_table/").or_else(|| rel.strip_prefix("loot_tables/")) {
            loot.entry(format!("{}:{}", ns, r.trim_end_matches(".json"))).or_insert(v);
        }
    }
    let mut b = Builder {
        index: DatapackIndex { files, ..Default::default() },
        lang,
        loot,
        mentions: Vec::new(),
        display: BTreeMap::new(),
        known_models,
    };
    for (_, _, _, v) in &json_files {
        b.scan_json(v, None);
    }
    for (_, folder, raw) in &functions {
        b.scan_function(folder, raw);
    }
    b.finish()
}

/// Every `ns:path` written anywhere in the data packs (a font a dialog names, a model, ...).
pub fn named_ids(vfs: &PackVfs) -> BTreeSet<String> {
    collect_ids(vfs, |_, _| true)
}

/// The ones written outside dialogs and functions: loot tables, recipes, advancements...
pub fn item_ids(vfs: &PackVfs) -> BTreeSet<String> {
    collect_ids(vfs, |kind, rest| rest.ends_with(".json") && kind != "dialog")
}

fn collect_ids(vfs: &PackVfs, want: impl Fn(&str, &str) -> bool) -> BTreeSet<String> {
    let mut out = BTreeSet::new();
    for (path, bytes) in vfs.iter() {
        let Some((_, kind, rest)) = split_data_path(path) else { continue };
        if !(rest.ends_with(".json") || rest.ends_with(".mcfunction")) || kind == "tags" || !want(&kind, &rest) {
            continue;
        }
        let Ok(raw) = std::str::from_utf8(bytes) else { continue };
        for w in raw.split(|c: char| !(c.is_ascii_alphanumeric() || matches!(c, '_' | '-' | '.' | '/' | ':'))) {
            if w.len() > 3 && w.len() <= 200 && w.contains(':') {
                if let Some(id) = norm_id(w) {
                    out.insert(id);
                }
            }
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn vfs(files: &[(&str, &str)]) -> PackVfs {
        PackVfs::from_entries("t", files.iter().map(|(p, s)| (p.to_string(), s.as_bytes().to_vec())).collect())
    }

    fn known(ids: &[&str]) -> BTreeSet<String> {
        ids.iter().map(|s| s.to_string()).collect()
    }

    #[test]
    fn reads_base_items_from_loot_recipes_and_functions() {
        let v = vfs(&[
            ("assets/ex/lang/en_us.json", r#"{"item.ex.soup":"Red Soup"}"#),
            ("data/ex/loot_table/soup.json", r#"{"pools":[{"entries":[{"type":"minecraft:item","name":"minecraft:poisonous_potato","functions":[{"function":"minecraft:set_components","components":{"minecraft:item_model":"ex:soup","minecraft:item_name":{"translate":"item.ex.soup","fallback":"Soup"}}}]}]}]}"#),
            ("data/ex/loot_table/big_soup.json", r#"{"pools":[{"entries":[{"type":"minecraft:loot_table","value":"ex:soup","functions":[{"function":"minecraft:set_components","components":{"minecraft:item_model":"ex:big_soup"}}]}]}]}"#),
            ("data/ex/recipe/pan.json", r#"{"type":"minecraft:crafting_shaped","result":{"id":"minecraft:player_head","components":{"minecraft:item_model":"ex:pan"}}}"#),
            ("data/ex/function/give.mcfunction", "give @s minecraft:stick[custom_data={a:[1,2]},item_model=\"ex:wand\"] 1\nsummon item ~ ~ ~ {Item:{id:\"minecraft:bone\",count:1,components:{\"minecraft:item_model\":\"ex:club\"}}}\n# give @s dirt[item_model=\"ex:no\"]"),
        ]);
        let ix = build_index(&v, &known(&["ex:soup"]));
        let base = |m: &str| ix.get(m).map(|i| i.bases.clone()).unwrap_or_default();
        assert_eq!(base("ex:soup"), ["minecraft:poisonous_potato"]);
        assert_eq!(ix.get("ex:soup").unwrap().name.as_deref(), Some("Red Soup"));
        assert_eq!(base("ex:big_soup"), ["minecraft:poisonous_potato"]);
        assert_eq!(base("ex:pan"), ["minecraft:player_head"]);
        assert_eq!(base("ex:wand"), ["minecraft:stick"]);
        assert_eq!(base("ex:club"), ["minecraft:bone"]);
        assert!(base("ex:no").is_empty());
    }

    #[test]
    fn display_only_models_use_the_item_their_entities_are_summoned_with() {
        let v = vfs(&[
            ("data/ex/function/pot/place.mcfunction", "$summon item_display ~ ~ ~ {Tags:[\"p\"],item:{id:\"minecraft:barrier\",count:1,components:{\"minecraft:item_model\":\"$(model)\"}}}"),
            ("data/ex/function/pot/fill.mcfunction", "execute as @s run data modify entity @s item.components.\"minecraft:item_model\" set value \"ex:pot_full\""),
            ("data/ex/function/other/x.mcfunction", "summon item_display ~ ~ ~ {item:{id:\"minecraft:stone\",count:1}}\ndata modify entity @s item.components.\"minecraft:item_model\" set value \"ex:other\""),
        ]);
        let ix = build_index(&v, &known(&["ex:pot_full", "ex:other", "ex:unused"]));
        assert_eq!(ix.get("ex:pot_full").unwrap().bases, ["minecraft:barrier"]);
        assert!(ix.get("ex:pot_full").unwrap().display_only);
        assert_eq!(ix.get("ex:other").unwrap().bases, ["minecraft:stone"]);
        assert!(ix.get("ex:unused").is_none());
    }

    /// `$env:KZ_DATAPACK="C:\pack.zip"; $env:KZ_OUT="C:\out.json"; cargo test --lib -j 1 datapack_index_report -- --ignored --nocapture`
    #[test]
    #[ignore]
    fn datapack_index_report() {
        let Ok(p) = std::env::var("KZ_DATAPACK") else { return };
        let v = PackVfs::load_paths(&[p]).unwrap();
        let ids = crate::j2b::parsers::custom_item_ids(&v);
        let ix = build_index(&v, &ids);
        let missing: Vec<&String> = ids.iter().filter(|i| ix.get(i).is_none()).collect();
        let shown = ids.iter().filter_map(|i| ix.get(i)).filter(|i| i.display_only).count();
        eprintln!("files={} models={} matched={} by_display={} missing={:?}", ix.files, ids.len(), ids.len() - missing.len(), shown, missing);
        if let Ok(out) = std::env::var("KZ_OUT") {
            let m: serde_json::Map<String, Value> = ids.iter().filter_map(|i| ix.get(i).map(|v| {
                (i.clone(), serde_json::json!({ "bases": v.bases, "name": v.name, "display": v.display_only }))
            })).collect();
            std::fs::write(out, serde_json::to_string_pretty(&m).unwrap()).unwrap();
        }
    }
}
