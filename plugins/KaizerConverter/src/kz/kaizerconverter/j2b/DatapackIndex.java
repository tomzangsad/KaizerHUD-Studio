package kz.kaizerconverter.j2b;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kz.kaizerconverter.pack.PackAssetSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Data pack reader: finds which vanilla item carries each custom {@code item_model}.
 * <p>
 * A resource pack only says what {@code ns:thing} looks like. The data pack says which item it is put on
 * ({@code minecraft:poisonous_potato} with {@code item_model: "ns:thing"}), and Geyser mappings are keyed by that
 * item. Read from {@code data/**}: loot tables, recipes, trades, item modifiers (JSON) and functions. Models only
 * ever swapped onto an {@code item_display} get the item their display entities are summoned with.
 * <p>
 * Rust twin: {@code src-tauri/src/j2b/datapack.rs}. Keep both giving the same result.
 */
public final class DatapackIndex {

    /** One model: the items that carry it, its name, and whether the item came from display entities only. */
    public static final class Item {
        public final List<String> bases = new ArrayList<>();
        public String name;
        public String equipmentAsset;
        public boolean displayOnly;
    }

    private static final int MAX_ENTRY = 64 * 1024 * 1024;
    private static final String[] NAME_KEYS = {"minecraft:item_name", "item_name", "minecraft:custom_name", "custom_name"};

    private final Map<String, Item> items = new TreeMap<>();
    private int files;

    private final Map<String, String> lang = new HashMap<>();
    private final Map<String, JsonElement> loot = new HashMap<>();
    private final List<String[]> mentions = new ArrayList<>();
    private final Map<String, Map<String, Integer>> display = new TreeMap<>();
    private Set<String> knownModels = Set.of();
    private final Set<String> namedIds = new TreeSet<>();
    private final Set<String> itemIds = new TreeSet<>();
    private final List<HopperGuiConverter.Title> hopperTitles = new ArrayList<>();

    private DatapackIndex() {}

    public Map<String, Item> items() { return items; }

    /** Number of {@code data/**} files read (0 = no data pack found). */
    public int files() { return files; }

    /** Every {@code ns:path} written anywhere in the data packs (a font a dialog names, a model, ...). */
    public Set<String> namedIds() { return namedIds; }

    /** The ones written outside dialogs and functions: loot tables, recipes, advancements... */
    Set<String> itemIds() { return itemIds; }

    List<HopperGuiConverter.Title> hopperTitles() { return hopperTitles; }

    /** English text of the packs' translation keys. */
    Map<String, String> lang() { return lang; }

    public Item get(String itemModel) {
        return itemModel == null ? null : items.get(itemModel.toLowerCase(Locale.ROOT));
    }

    /** Ids of the packs' own item definitions, without vanilla, model plugin and item plugin namespaces. */
    public static Set<String> customItemIds(PackAssetSource assets) {
        Set<String> out = new TreeSet<>();
        for (String id : assets.listClientItemIds()) {
            String low = id.toLowerCase(Locale.ROOT);
            String ns = low.substring(0, low.indexOf(':'));
            if (ns.equals("minecraft") || ns.equals("modelengine") || ns.equals("bettermodel") || ns.equals("_iainternal")) continue;
            out.add(low);
        }
        return out;
    }

    /** Reads every data pack in {@code sources} (zips, zips inside zips, or folders). */
    public static DatapackIndex build(List<Path> sources, PackAssetSource assets, Set<String> knownModels) {
        DatapackIndex ix = new DatapackIndex();
        ix.knownModels = knownModels;
        if (assets != null) {
            for (String p : assets.listAll("assets/")) {
                if (!p.toLowerCase(Locale.ROOT).endsWith("/lang/en_us.json")) continue;
                assets.readJson(p).ifPresent(o -> {
                    for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                        if (isString(e.getValue())) ix.lang.putIfAbsent(e.getKey(), e.getValue().getAsString());
                    }
                });
            }
        }
        Map<String, byte[]> data = new TreeMap<>();
        for (Path src : sources) {
            try {
                if (Files.isDirectory(src)) readDirectory(src, data);
                else if (Files.isRegularFile(src)) readZip(src, data);
            } catch (Exception ignored) {
                // one broken pack must not stop the others
            }
        }
        ix.read(data);
        return ix;
    }

    private static void readDirectory(Path root, Map<String, byte[]> out) throws IOException {
        List<Path> all;
        try (Stream<Path> s = Files.walk(root)) {
            all = s.filter(Files::isRegularFile).toList();
        }
        for (Path f : all) {
            String rel = root.relativize(f).toString().replace('\\', '/');
            if (splitDataPath(rel) != null) out.put(rel.toLowerCase(Locale.ROOT), Files.readAllBytes(f));
        }
    }

    private static void readZip(Path zip, Map<String, byte[]> out) throws IOException {
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName().replace('\\', '/');
                boolean nested = name.toLowerCase(Locale.ROOT).endsWith(".zip");
                if (!nested && splitDataPath(name) == null) continue;
                try (InputStream in = zf.getInputStream(e)) {
                    byte[] b = in.readNBytes(nested ? 192 * 1024 * 1024 : MAX_ENTRY);
                    if (nested) readNested(b, out, 1);
                    else out.put(name.toLowerCase(Locale.ROOT), b);
                }
            }
        }
    }

    private static void readNested(byte[] zip, Map<String, byte[]> out, int depth) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String name = e.getName().replace('\\', '/');
                boolean nested = depth < 2 && name.toLowerCase(Locale.ROOT).endsWith(".zip");
                if (nested) readNested(in.readAllBytes(), out, depth + 1);
                else if (splitDataPath(name) != null) out.put(name.toLowerCase(Locale.ROOT), in.readNBytes(MAX_ENTRY));
            }
        }
    }

    /** {@code .../data/<ns>/<kind>/<rest>} split into its parts; any wrapper or overlay folder in front is fine. */
    static String[] splitDataPath(String path) {
        String low = path.toLowerCase(Locale.ROOT);
        int start = low.startsWith("data/") ? 0 : low.indexOf("/data/") + 1;
        if (start == 0 && !low.startsWith("data/")) return null;
        if (low.substring(0, start).contains("assets/")) return null;
        String[] p = low.substring(start + 5).split("/", 3);
        if (p.length < 3 || p[0].isEmpty() || p[1].isEmpty() || p[2].isEmpty()) return null;
        return p;
    }

    private void read(Map<String, byte[]> data) {
        List<JsonElement> docs = new ArrayList<>();
        List<String[]> functions = new ArrayList<>();
        for (Map.Entry<String, byte[]> en : data.entrySet()) {
            String[] p = splitDataPath(en.getKey());
            if (p == null) continue;
            String kind = p[1], rest = p[2];
            if ((rest.endsWith(".json") || rest.endsWith(".mcfunction")) && !kind.equals("tags")) {
                collectIds(new String(en.getValue(), StandardCharsets.UTF_8), namedIds);
                if (rest.endsWith(".json") && !kind.equals("dialog")) {
                    collectIds(new String(en.getValue(), StandardCharsets.UTF_8), itemIds);
                }
            }
            if (rest.endsWith(".json") && !kind.equals("tags") && !kind.equals("worldgen") && !kind.equals("lang")) {
                JsonElement v;
                try {
                    String raw = new String(en.getValue(), StandardCharsets.UTF_8);
                    v = JsonParser.parseString(raw.startsWith("\uFEFF") ? raw.substring(1) : raw);
                } catch (RuntimeException ex) {
                    continue;
                }
                files++;
                docs.add(v);
                if (kind.equals("loot_table") || kind.equals("loot_tables")) {
                    loot.putIfAbsent(p[0] + ":" + rest.substring(0, rest.length() - 5), v);
                }
            } else if (rest.endsWith(".mcfunction") && (kind.equals("function") || kind.equals("functions"))) {
                files++;
                int slash = rest.indexOf('/');
                functions.add(new String[]{p[0] + ":" + (slash < 0 ? "" : rest.substring(0, slash)),
                        new String(en.getValue(), StandardCharsets.UTF_8)});
            }
        }
        for (JsonElement v : docs) scanJson(v, null);
        for (String[] f : functions) scanFunction(f[0], f[1]);
        finish();
    }

    private static void collectIds(String raw, Set<String> out) {
        int n = raw.length(), i = 0;
        while (i < n) {
            int from = i;
            boolean colon = false;
            while (i < n && Command.isWord(raw.charAt(i))) colon |= raw.charAt(i++) == ':';
            if (colon && i - from > 3 && i - from <= 200) {
                String id = normId(raw.substring(from, i));
                if (id != null) out.add(id);
            }
            if (i == from) i++;
        }
    }

    private static boolean isString(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString();
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return isString(e) ? e.getAsString() : null;
    }

    static String normId(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        String full = s.indexOf(':') >= 0 ? s : "minecraft:" + s;
        if (full.length() <= 2 || full.endsWith(":")) return null;
        for (int i = 0; i < full.length(); i++) {
            char c = full.charAt(i);
            boolean ok = c < 128 && Character.isLetterOrDigit(c) || "_-./:".indexOf(c) >= 0;
            if (!ok) return null;
        }
        return full;
    }

    private void add(String model, String base) {
        String m = normId(model), b = normId(base);
        if (m == null || b == null || b.equals("minecraft:air")) return;
        Item e = items.computeIfAbsent(m, k -> new Item());
        if (!e.bases.contains(b)) e.bases.add(b);
    }

    private String textOf(JsonElement v) {
        if (v == null) return null;
        String s = null;
        if (isString(v)) s = v.getAsString();
        else if (v.isJsonArray()) return v.getAsJsonArray().isEmpty() ? null : textOf(v.getAsJsonArray().get(0));
        else if (v.isJsonObject()) {
            JsonObject o = v.getAsJsonObject();
            String tr = str(o, "translate");
            if (tr != null) s = lang.get(tr);
            if (s == null) s = str(o, "fallback");
            if (s == null) s = str(o, "text");
        }
        if (s == null || s.isBlank()) return null;
        return s.trim();
    }

    private static String bare(String type) {
        if (type == null) return "";
        return type.startsWith("minecraft:") ? type.substring(10) : type;
    }

    private String lootBase(String table, int depth) {
        if (table == null || depth > 4) return null;
        return firstItem(loot.get(table), depth);
    }

    private String firstItem(JsonElement v, int depth) {
        if (v == null) return null;
        if (v.isJsonArray()) {
            for (JsonElement x : v.getAsJsonArray()) {
                String r = firstItem(x, depth);
                if (r != null) return r;
            }
            return null;
        }
        if (!v.isJsonObject()) return null;
        JsonObject o = v.getAsJsonObject();
        String ty = bare(str(o, "type"));
        if (ty.equals("item") && str(o, "name") != null) return normId(str(o, "name"));
        if (ty.equals("loot_table")) {
            String ref = str(o, o.has("value") ? "value" : "name");
            if (ref != null) return lootBase(normId(ref), depth + 1);
        }
        for (String k : new String[]{"pools", "entries", "children"}) {
            String r = firstItem(o.get(k), depth);
            if (r != null) return r;
        }
        return null;
    }

    private void scanJson(JsonElement v, String base) {
        if (v.isJsonArray()) {
            for (JsonElement x : v.getAsJsonArray()) scanJson(x, base);
            return;
        }
        if (isString(v)) {
            mention("", v.getAsString());
            return;
        }
        if (!v.isJsonObject()) return;
        JsonObject o = v.getAsJsonObject();
        String ty = bare(str(o, "type"));
        JsonObject comps = o.has("components") && o.get("components").isJsonObject() ? o.getAsJsonObject("components") : null;
        String here = null;
        if (ty.equals("item")) here = normId(str(o, "name"));
        else if (ty.equals("loot_table")) here = lootBase(normId(str(o, o.has("value") ? "value" : "name")), 0);
        if (here == null && comps != null) {
            for (String k : new String[]{"id", "item", "items"}) {
                if (str(o, k) != null) { here = normId(str(o, k)); break; }
            }
        }
        String eff = here != null ? here : base;
        if (comps != null && eff != null) {
            String model = normId(str(comps, comps.has("minecraft:item_model") ? "minecraft:item_model" : "item_model"));
            if (model != null) {
                add(model, eff);
                Item e = items.computeIfAbsent(model, k -> new Item());
                if (e.name == null) {
                    for (String k : NAME_KEYS) if (comps.has(k)) { e.name = textOf(comps.get(k)); break; }
                }
                if (e.equipmentAsset == null) {
                    JsonElement q = comps.get(comps.has("minecraft:equippable") ? "minecraft:equippable" : "equippable");
                    if (q != null && q.isJsonObject()) e.equipmentAsset = normId(str(q.getAsJsonObject(), "asset_id"));
                }
            }
        }
        for (Map.Entry<String, JsonElement> en : o.entrySet()) scanJson(en.getValue(), eff);
    }

    private void mention(String folder, String s) {
        if (s.indexOf(':') < 0 || s.length() > 200) return;
        String id = normId(s);
        if (id != null && knownModels.contains(id)) mentions.add(new String[]{folder, id});
    }

    private void finish() {
        Map<String, Integer> global = new TreeMap<>();
        for (Map<String, Integer> m : display.values()) m.forEach((k, n) -> global.merge(k, n, Integer::sum));
        String globalTop = top(global);
        for (String[] mn : mentions) {
            Item e = items.computeIfAbsent(mn[1], k -> new Item());
            if (!e.bases.isEmpty() && !e.displayOnly) continue;
            String b = top(display.get(mn[0]));
            if (b == null) b = globalTop;
            if (b == null) continue;
            e.displayOnly = true;
            if (!e.bases.contains(b)) e.bases.add(b);
        }
        items.values().removeIf(i -> i.bases.isEmpty());
        mentions.clear();
        loot.clear();
    }

    /** Most used wins, the first in alphabetical order on a tie. */
    private static String top(Map<String, Integer> m) {
        if (m == null) return null;
        String best = null;
        int n = 0;
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            if (best == null || e.getValue() > n) { best = e.getKey(); n = e.getValue(); }
        }
        return best;
    }

    /* ───────────── functions ───────────── */

    private static final class Obj {
        final int parent;
        final String key;
        String id;
        Obj(int parent, String key) { this.parent = parent; this.key = key; }
    }

    /** {@code bracket}: the item id in front of {@code [}; {@code object}: index of the compound, or -1. */
    private record Model(String bracket, int object, String model) {}

    private record Frame(int object, String bracket) {}

    private void scanFunction(String folder, String text) {
        for (String raw : text.split("\n")) {
            String l = raw.trim();
            HopperGuiConverter.Title title = HopperGuiConverter.title(raw);
            if (title != null && !hopperTitles.contains(title)) hopperTitles.add(title);
            if (l.isEmpty() || l.startsWith("#") || !(l.indexOf(':') >= 0 || l.contains("item_model"))) continue;
            Command c = new Command(l);
            for (Model m : c.models) {
                String base = null;
                if (m.bracket() != null) base = m.bracket();
                else if (m.object() >= 0) {
                    Obj o = c.objects.get(m.object());
                    if (o.parent >= 0) base = c.objects.get(o.parent).id;
                    if (base == null) base = o.id;
                }
                if (base != null) add(m.model(), base);
            }
            if (l.contains("item_display")) {
                for (Obj o : c.objects) {
                    if (o.key.equals("item") && o.id != null && !o.id.equals("minecraft:air")) {
                        display.computeIfAbsent(folder, k -> new TreeMap<>()).merge(o.id, 1, Integer::sum);
                    }
                }
            }
            for (String s : c.strings) mention(folder, s);
        }
    }

    /** One command line read far enough to know, for every item_model, which item it belongs to. */
    private static final class Command {
        final List<Obj> objects = new ArrayList<>();
        final List<Model> models = new ArrayList<>();
        final List<String> strings = new ArrayList<>();
        private final List<Frame> stack = new ArrayList<>();
        private final String s;
        private int i;

        Command(String line) {
            this.s = line;
            parse();
        }

        private static boolean isWord(char c) {
            return c < 128 && Character.isLetterOrDigit(c) || "_:./-".indexOf(c) >= 0;
        }

        private void parse() {
            String lastWord = "";
            int lastWordEnd = -1;
            String pendingKey = "";
            int n = s.length();
            while (i < n) {
                char c = s.charAt(i);
                String token = null;
                boolean quoted = false;
                if (c == '"' || c == '\'') {
                    token = quotedAt(c);
                    quoted = true;
                } else if (isWord(c)) {
                    String w = wordAt();
                    String[] kv = splitBareKey(w);
                    if (kv != null) {
                        int at = i;
                        handleKey(kv[0], kv[1].isEmpty() ? readValue() : kv[1]);
                        pendingKey = kv[0];
                        if (i != at) lastWord = "";
                        continue;
                    }
                    lastWord = w;
                    lastWordEnd = i;
                    token = w;
                }
                if (token != null) {
                    int j = i;
                    while (j < n && s.charAt(j) == ' ') j++;
                    if (j < n && (s.charAt(j) == ':' || s.charAt(j) == '=')) {
                        i = j + 1;
                        handleKey(token, readValue());
                        pendingKey = token;
                    } else if (quoted) strings.add(token);
                    continue;
                }
                switch (c) {
                    case '{' -> {
                        int parent = -1;
                        for (int k = stack.size() - 1; k >= 0; k--) {
                            if (stack.get(k).object() >= 0) { parent = stack.get(k).object(); break; }
                        }
                        objects.add(new Obj(parent, pendingKey));
                        pendingKey = "";
                        stack.add(new Frame(objects.size() - 1, null));
                    }
                    case '[' -> {
                        stack.add(new Frame(-1, lastWordEnd == i ? lastWord : ""));
                        pendingKey = "";
                    }
                    case '}', ']' -> { if (!stack.isEmpty()) stack.remove(stack.size() - 1); }
                    case ',' -> pendingKey = "";
                    default -> {}
                }
                i++;
            }
        }

        private String quotedAt(char q) {
            StringBuilder sb = new StringBuilder();
            i++;
            while (i < s.length() && s.charAt(i) != q) {
                if (s.charAt(i) == '\\' && i + 1 < s.length()) i++;
                sb.append(s.charAt(i++));
            }
            i++;
            return sb.toString();
        }

        private String wordAt() {
            int from = i;
            while (i < s.length() && isWord(s.charAt(i))) i++;
            return s.substring(from, i);
        }

        /** {@code {id:stone}}: a known key glued to its value, where ':' is also an id character. */
        private static String[] splitBareKey(String w) {
            for (String k : new String[]{"minecraft:item_model:", "item_model:", "components:", "item:", "id:"}) {
                if (w.startsWith(k)) return new String[]{k.substring(0, k.length() - 1), w.substring(k.length())};
            }
            return w.endsWith(":") ? new String[]{w.substring(0, w.length() - 1), ""} : null;
        }

        private String readValue() {
            while (i < s.length() && s.charAt(i) == ' ') i++;
            if (i >= s.length()) return null;
            char q = s.charAt(i);
            if (q == '"' || q == '\'') return quotedAt(q);
            String w = wordAt();
            return w.isEmpty() ? null : w;
        }

        private void handleKey(String key, String v) {
            if (v == null) return;
            Frame top = stack.isEmpty() ? null : stack.get(stack.size() - 1);
            if (key.equals("minecraft:item_model") || key.equals("item_model")) {
                String m = normId(v);
                if (m != null) {
                    boolean br = top != null && top.object() < 0 && !top.bracket().isEmpty();
                    models.add(new Model(br ? top.bracket() : null, top != null ? top.object() : -1, m));
                }
            } else if (key.equals("id") && top != null && top.object() >= 0) {
                objects.get(top.object()).id = normId(v);
            }
            strings.add(v);
        }
    }
}
