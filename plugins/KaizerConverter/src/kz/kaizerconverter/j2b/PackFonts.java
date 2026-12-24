package kz.kaizerconverter.j2b;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kz.kaizerconverter.pack.PackAssetSource;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Java font loader: what a font id draws for every character, and how far the pen moves.
 * <p>
 * Rust twin: {@code src-tauri/src/j2b/fontset.rs}.
 */
final class PackFonts {

    /** A picture a character draws: {@code w}/{@code h} in GUI px, its top at {@code line top + 7 - ascent}. */
    record Pic(BufferedImage cell, double w, int h, int ascent) {}

    /** {@code text}: a letter of a text font, drawn as live text on Bedrock instead of a picture. */
    record Glyph(double advance, Pic pic, boolean text, int h, int ascent) {}

    /** Sheets with this many characters hold letters; smaller ones hold icons. */
    private static final int TEXT_SHEET_MIN = 40;

    private final PackAssetSource assets;
    private final Map<String, TreeMap<Integer, Glyph>> cache = new HashMap<>();

    PackFonts(PackAssetSource assets) { this.assets = assets; }

    /** Every font id the packs define ({@code assets/<ns>/font/**.json}). */
    static Set<String> ids(PackAssetSource assets) {
        Set<String> out = new TreeSet<>();
        for (String p : assets.listAll("assets/")) {
            String low = p.toLowerCase(Locale.ROOT);
            if (!low.endsWith(".json")) continue;
            int slash = low.indexOf('/', 7);
            if (slash < 0 || !low.startsWith("font/", slash + 1)) continue;
            out.add(low.substring(7, slash) + ":" + low.substring(slash + 6, low.length() - 5));
        }
        return out;
    }

    TreeMap<Integer, Glyph> font(String id) {
        String[] s = PackAssetSource.splitId(id);
        String key = s[0] + ":" + s[1];
        TreeMap<Integer, Glyph> f = cache.get(key);
        if (f == null) {
            f = new TreeMap<>();
            collect(s, f, 0);
            cache.put(key, f);
        }
        return f;
    }

    private void collect(String[] id, TreeMap<Integer, Glyph> out, int depth) {
        if (depth > 6) return;
        Optional<JsonObject> doc = assets.readJson("assets/" + id[0] + "/font/" + id[1] + ".json");
        if (doc.isEmpty() || !doc.get().has("providers") || !doc.get().get("providers").isJsonArray()) return;
        for (JsonElement pe : doc.get().getAsJsonArray("providers")) {
            if (!pe.isJsonObject()) continue;
            JsonObject po = pe.getAsJsonObject();
            String type = str(po, "type");
            if (type.startsWith("minecraft:")) type = type.substring(10);
            // the first provider that has a character wins
            switch (type) {
                case "space" -> {
                    if (!po.has("advances") || !po.get("advances").isJsonObject()) break;
                    for (Map.Entry<String, JsonElement> e : po.getAsJsonObject("advances").entrySet()) {
                        String k = e.getKey();
                        if (k.isEmpty() || k.codePointCount(0, k.length()) != 1 || !e.getValue().isJsonPrimitive()) continue;
                        out.putIfAbsent(k.codePointAt(0), new Glyph(e.getValue().getAsDouble(), null, false, 8, 7));
                    }
                }
                case "bitmap" -> bitmap(po, out);
                case "reference" -> {
                    String ref = str(po, "id");
                    if (!ref.isEmpty()) collect(PackAssetSource.splitId(ref), out, depth + 1);
                }
                default -> {}
            }
        }
    }

    private void bitmap(JsonObject po, TreeMap<Integer, Glyph> out) {
        if (!po.has("chars") || !po.get("chars").isJsonArray()) return;
        JsonArray chars = po.getAsJsonArray("chars");
        int[][] rows = new int[chars.size()][];
        int cols = 0, real = 0;
        for (int r = 0; r < rows.length; r++) {
            rows[r] = chars.get(r).getAsString().codePoints().toArray();
            cols = Math.max(cols, rows[r].length);
            for (int cp : rows[r]) if (cp != 0) real++;
        }
        if (cols == 0) return;
        BufferedImage img = assets.readTexture(str(po, "file"));
        if (img == null) return;
        int cw = img.getWidth() / cols, ch = img.getHeight() / rows.length;
        if (cw == 0 || ch == 0) return;
        int height = po.has("height") ? po.get("height").getAsInt() : 8;
        int ascent = po.has("ascent") ? po.get("ascent").getAsInt() : 7;
        boolean letters = real >= TEXT_SHEET_MIN;
        double scale = height / (double) ch;
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length; c++) {
                int cp = rows[r][c];
                if (cp == 0 || out.containsKey(cp)) continue;
                BufferedImage cell = crop(img, c * cw, r * ch, cw, ch);
                int used = usedWidth(cell);
                double advance = Math.floor(0.5 + used * scale) + 1;
                boolean text = letters && cp < 0x2E80;
                Pic pic = used > 0 && !text && height > 0 ? new Pic(cell, cw * scale, height, ascent) : null;
                out.put(cp, new Glyph(advance, pic, text, height, ascent));
            }
        }
    }

    static BufferedImage crop(BufferedImage src, int x, int y, int w, int h) {
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] px = src.getRGB(x, y, w, h, null, 0, w);
        o.setRGB(0, 0, w, h, px, 0, w);
        return o;
    }

    private static int usedWidth(BufferedImage cell) {
        for (int x = cell.getWidth() - 1; x >= 0; x--) {
            for (int y = 0; y < cell.getHeight(); y++) {
                if ((cell.getRGB(x, y) >>> 24) != 0) return x + 1;
            }
        }
        return 0;
    }

    /** Width of a character of the game's own font (used when a font has no glyph for it). */
    static double vanillaAdvance(int c) {
        return switch (c) {
            case 0x200C -> 0;
            case 'i', '!', ',', '.', ':', ';', '|', '\'' -> 2;
            case 'l', '`' -> 3;
            case ' ', 'I', 't', '[', ']', '"' -> 4;
            case 'f', 'k', '<', '>', '(', ')', '{', '}', '*' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }
}
