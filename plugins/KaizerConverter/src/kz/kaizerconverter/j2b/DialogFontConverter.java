package kz.kaizerconverter.j2b;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kz.kaizerconverter.pack.PackAssetSource;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Picture dialogs (Minecraft 1.21.6+ {@code minecraft:dialog} screens drawn with bitmap fonts): packs the pictures of
 * every font dialogs use plus {@code kaizer_dialogs.json}, so KaizerCore can draw the dialogs other plugins and data
 * packs send to Bedrock players.
 * <p>
 * Rust twin: {@code add_to_pack} in {@code src-tauri/src/j2b/dialog.rs}. Keep both giving the same files.
 */
public final class DialogFontConverter {

    public static final String MANIFEST = "kaizer_dialogs.json";
    public static final String LANG_DIR = "kaizer_lang/";
    /** Pictures taller than this (GUI px) are cut into strips of this height, so a long dialog can scroll. */
    static final int STRIP = 36;

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();
    private static final Set<String> VANILLA = Set.of(
            "minecraft:default", "minecraft:uniform", "minecraft:alt", "minecraft:illageralt");

    private record Key(int w, int h, int hash, int[] px) {
        @Override public boolean equals(Object o) {
            return o instanceof Key k && k.w == w && k.h == h && Arrays.equals(k.px, px);
        }
        @Override public int hashCode() { return hash; }
    }

    private DialogFontConverter() {}

    /** Fonts dialogs draw with: every pack font a data pack names, plus the ones named like dialog fonts. */
    public static List<String> fonts(PackAssetSource assets, Set<String> named) {
        List<String> out = new ArrayList<>();
        for (String id : PackFonts.ids(assets)) {
            if (VANILLA.contains(id)) continue;
            String stem = id.substring(Math.max(id.lastIndexOf('/'), id.lastIndexOf(':')) + 1);
            if (named.contains(id) || stem.startsWith("dialog_") || stem.startsWith("state_")) out.add(id);
        }
        return out;
    }

    /** Writes the pictures, the manifest and the HUD menu UI they are drawn with. Returns the number of pictures. */
    public static int convert(PackAssetSource assets, Set<String> named, Map<String, byte[]> zip) throws IOException {
        PackFonts set = new PackFonts(assets);
        Map<Key, String> names = new HashMap<>();
        JsonObject fonts = new JsonObject();
        for (String id : fonts(assets, named)) {
            JsonObject m = new JsonObject();
            for (Map.Entry<Integer, PackFonts.Glyph> e : set.font(id).entrySet()) {
                PackFonts.Glyph g = e.getValue();
                JsonArray v = new JsonArray();
                num(v, g.advance());
                if (g.pic() != null) {
                    PackFonts.Pic p = g.pic();
                    JsonArray parts = new JsonArray();
                    for (int[] s : strips(p.h(), p.cell().getHeight())) {
                        int w = p.cell().getWidth();
                        int[] px = p.cell().getRGB(0, s[0], w, s[1], null, 0, w);
                        boolean empty = true;
                        for (int i = 0; i < px.length; i++) {
                            if ((px[i] >>> 24) != 0) empty = false;
                        }
                        // an empty strip has nothing to draw
                        if (empty) { parts.add(""); continue; }
                        Key k = new Key(w, s[1], Arrays.hashCode(px), px);
                        String name = names.get(k);
                        if (name == null) {
                            name = "d" + names.size();
                            names.put(k, name);
                            BufferedImage im = new BufferedImage(w, s[1], BufferedImage.TYPE_INT_ARGB);
                            im.setRGB(0, 0, w, s[1], px, 0, w);
                            zip.put("textures/kz_dlg/" + name + ".png", CompactPngEncoder.encode(im));
                        }
                        parts.add(name);
                    }
                    v.add(parts.size() == 1 ? parts.get(0) : parts);
                    num(v, p.w());
                    v.add(p.h());
                    v.add(p.ascent());
                    // strips reach this far into the next one, so no seam shows between them
                    if (parts.size() > 1) num(v, stripOverlap(p.h(), p.cell().getHeight()));
                } else if (g.text()) {
                    v.add("");
                    v.add(0);
                    v.add(g.h());
                    v.add(g.ascent());
                }
                m.add(String.valueOf(e.getKey()), v);
            }
            if (!m.isEmpty()) fonts.add(id, m);
        }
        if (names.isEmpty()) return 0;
        JsonObject doc = new JsonObject();
        doc.addProperty("version", 1);
        doc.add("fonts", fonts);
        zip.put(MANIFEST, GSON.toJson(doc).getBytes(StandardCharsets.UTF_8));
        addHudUi(zip);
        return names.size();
    }

    /**
     * {@code (top, height)} in picture px; whole when short, or when its px do not divide evenly into strips. Every
     * strip but the last also holds the first rows of the next one (at least one GUI px, see {@link #stripOverlap}):
     * drawn edge to edge at a scale, strips leave a seam.
     */
    static List<int[]> strips(int guiH, int pxH) {
        long per = (long) pxH * STRIP;
        if (guiH <= STRIP || per % guiH != 0) return List.of(new int[]{0, pxH});
        int step = Math.max(1, (int) (per / guiH));
        int bleed = bleedPx(step);
        List<int[]> out = new ArrayList<>();
        for (int y = 0; y < pxH; y += step) {
            out.add(new int[]{y, y + step < pxH ? Math.min(step + bleed, pxH - y) : pxH - y});
        }
        return out;
    }

    /** Picture rows a strip of {@code step} rows reaches into the next one: one GUI px, rounded up to whole rows. */
    private static int bleedPx(int step) {
        return (step + STRIP - 1) / STRIP;
    }

    /** GUI px a strip reaches into the next one (KaizerCore draws every strip but the last this much taller). */
    static double stripOverlap(int guiH, int pxH) {
        int step = Math.max(1, (int) ((long) pxH * STRIP / Math.max(1, guiH)));
        return bleedPx(step) * (double) guiH / Math.max(1, pxH);
    }

    private static void num(JsonArray a, double v) {
        double r = Math.round(v * 100.0) / 100.0;
        if (r == Math.rint(r)) a.add((long) r);
        else a.add(r);
    }

    /** The HUD menu UI GUI Studio exports for a Real mouse page (generated by {@code tests/bhud_ui.test.mjs}). */
    private static void addHudUi(Map<String, byte[]> zip) throws IOException {
        try (InputStream in = DialogFontConverter.class.getResourceAsStream("/bhud_ui.json")) {
            if (in == null) throw new IOException("bhud_ui.json is missing from the jar");
            JsonObject doc = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : doc.entrySet()) {
                JsonObject f = e.getValue().getAsJsonObject();
                zip.putIfAbsent(e.getKey(), f.has("text")
                        ? f.get("text").getAsString().getBytes(StandardCharsets.UTF_8)
                        : Base64.getDecoder().decode(f.get("base64").getAsString()));
            }
        }
    }

    /** Custom translations of every language ({@code <code> -> json}), without the game's own namespace. */
    public static Map<String, JsonObject> languages(PackAssetSource assets) {
        Map<String, JsonObject> out = new TreeMap<>();
        for (String p : assets.listAll("assets/")) {
            String low = p.toLowerCase(java.util.Locale.ROOT);
            int i = low.indexOf("/lang/");
            if (i < 0 || !low.endsWith(".json") || low.startsWith("assets/minecraft/")) continue;
            Optional<JsonObject> o = assets.readJson(p);
            if (o.isEmpty()) continue;
            JsonObject dst = out.computeIfAbsent(low.substring(i + 6, low.length() - 5), k -> new JsonObject());
            for (Map.Entry<String, JsonElement> e : o.get().entrySet()) {
                if (e.getValue().isJsonPrimitive()) dst.add(e.getKey(), e.getValue());
            }
        }
        out.values().removeIf(JsonObject::isEmpty);
        return out;
    }

    /** For KaizerCore (dialogs, window titles): the server itself does not know custom translations. */
    public static void addLanguages(Map<String, JsonObject> langs, Map<String, byte[]> zip) {
        langs.forEach((code, o) -> zip.put(LANG_DIR + code + ".json", GSON.toJson(o).getBytes(StandardCharsets.UTF_8)));
    }
}
