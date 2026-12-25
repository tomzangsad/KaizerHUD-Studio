package kz.kaizerconverter.j2b;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import kz.kaizerconverter.pack.PackAssetSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pictures a data pack draws on a hopper window through its title
 * ({@code hopper{CustomName:{translate:"..",font:".."}}}). Java draws the title at (8, 6) of the 176x133 window and
 * Bedrock's hopper screen has the same size, so every picture keeps its Java position.
 * <p>
 * Rust twin: {@code src-tauri/src/j2b/hopper_gui.rs}.
 */
final class HopperGuiConverter {

    /** Title of a placed hopper: its text or translation key, and the font it is drawn with. */
    record Title(String text, boolean key, String font) {}

    private record Art(int cp, String key, int x, int y, int w, int h, byte[] png) {}

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final int TITLE_X = 8, TITLE_Y = 6;

    private HopperGuiConverter() {}

    /** Value of {@code name:"..."} in a piece of a command, or null. */
    private static String field(String s, String name) {
        int from = 0, at;
        while ((at = s.indexOf(name, from)) >= 0) {
            boolean own = at == 0 || !(Character.isLetterOrDigit(s.charAt(at - 1)) || s.charAt(at - 1) == '_');
            int i = at + name.length();
            while (i < s.length() && (s.charAt(i) == '"' || s.charAt(i) == '\'' || s.charAt(i) == ' ')) i++;
            if (own && i < s.length() && s.charAt(i) == ':') {
                i++;
                while (i < s.length() && s.charAt(i) == ' ') i++;
                if (i < s.length() && (s.charAt(i) == '"' || s.charAt(i) == '\'')) {
                    int e = s.indexOf(s.charAt(i), i + 1);
                    return e < 0 ? null : s.substring(i + 1, e);
                }
            }
            from = at + name.length();
        }
        return null;
    }

    /** The titled hopper a command places, or null. */
    static Title title(String line) {
        if (!line.contains("CustomName")) return null;
        int h = line.indexOf("hopper");
        int c = h < 0 ? -1 : line.indexOf("CustomName", h);
        if (c < 0) return null;
        int end = line.indexOf('}', c);
        String part = end < 0 ? line.substring(c) : line.substring(c, end + 1);
        String font = field(part, "font");
        if (font == null) return null;
        String key = field(part, "translate");
        if (key != null) return new Title(key, true, font);
        String text = field(part, "text");
        return text == null || text.isEmpty() ? null : new Title(text, false, font);
    }

    private static List<Art> find(PackAssetSource assets, List<Title> titles, Map<String, String> lang) throws IOException {
        PackFonts set = new PackFonts(assets);
        List<Art> out = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        for (Title t : titles) {
            TreeMap<Integer, PackFonts.Glyph> f = set.font(t.font());
            double x = TITLE_X;
            for (int cp : (t.key() ? lang.getOrDefault(t.text(), "") : t.text()).codePoints().toArray()) {
                PackFonts.Glyph g = f.get(cp);
                if (g != null && g.pic() != null && seen.add(cp)) {
                    PackFonts.Pic p = g.pic();
                    out.add(new Art(cp, t.key() ? t.text() : null, (int) Math.round(x), TITLE_Y + 7 - p.ascent(),
                            Math.max(1, (int) Math.round(p.w())), p.h(), CompactPngEncoder.encode(p.cell())));
                }
                x += g != null ? g.advance() : PackFonts.vanillaAdvance(cp);
            }
        }
        return out;
    }

    /** Characters the hopper screen looks for in a title: KaizerCore must send them as they are. */
    static Set<Integer> characters(PackAssetSource assets, List<Title> titles, Map<String, String> lang) throws IOException {
        Set<Integer> out = new LinkedHashSet<>();
        for (Art a : find(assets, titles, lang)) out.add(a.cp());
        return out;
    }

    private static String esc(String s) { return s.replace("\\", "\\\\").replace("'", "\\'"); }

    /** Adds {@code ui/redstone_screen.json} and its pictures. Returns the number of pictures. */
    static int convert(PackAssetSource assets, List<Title> titles, Map<String, String> lang, Map<String, byte[]> zip) throws IOException {
        List<Art> art = find(assets, titles, lang);
        if (art.isEmpty()) return 0;
        Set<String> strip = new LinkedHashSet<>();
        List<Object> controls = new ArrayList<>();
        for (int i = 0; i < art.size(); i++) {
            Art a = art.get(i);
            String tex = "textures/zgui/hopper/h" + i;
            zip.put(tex + ".png", a.png());
            String sym = Character.toString(a.cp());
            String visible = "(not (($atext - '" + esc(sym) + "') = $atext))";
            strip.add(sym);
            if (a.key() != null) {
                visible = "(" + visible + " or (not (($atext - '" + esc(a.key()) + "') = $atext)))";
                strip.add(a.key());
            }
            Map<String, Object> img = new java.util.LinkedHashMap<>();
            img.put("type", "image");
            img.put("texture", tex);
            img.put("anchor_from", "top_left");
            img.put("anchor_to", "top_left");
            img.put("offset", List.of(a.x(), a.y()));
            img.put("size", List.of(a.w(), a.h()));
            img.put("layer", 12);
            img.put("$atext", "$container_title");
            img.put("visible", visible);
            controls.add(Map.of("kz_hopper_art_" + i, img));
        }
        StringBuilder text = new StringBuilder("($kz_title");
        for (String s : strip) text.append(" - '").append(esc(s)).append("'");
        text.append(')');
        Map<String, Object> label = new java.util.LinkedHashMap<>();
        label.put("$kz_title", "$container_title");
        label.put("text", text.toString());
        controls.add(0, Map.of("kz_hopper_title@redstone.hopper_label", label));

        Map<String, Object> panel = new java.util.LinkedHashMap<>();
        panel.put("type", "panel");
        panel.put("size", List.of("100%", "100%"));
        panel.put("controls", controls);
        JsonObject root = new JsonObject();
        root.addProperty("namespace", "redstone");
        root.add("kz_hopper_label", GSON.toJsonTree(panel));
        root.add("hopper_screen@common.inventory_screen_common", com.google.gson.JsonParser.parseString("""
                {"$close_on_player_hurt|default":true,"$use_custom_pocket_toast|default":false,
                 "close_on_player_hurt":"$close_on_player_hurt","use_custom_pocket_toast":"$use_custom_pocket_toast",
                 "variables":[
                  {"requires":"$desktop_screen","$screen_label":"redstone.kz_hopper_label","$screen_dimensions":[176,133],
                   "$grid_dimensions":[5,1],"$grid_offset":[0,-7],"$screen_content":"redstone.panel",
                   "$screen_bg_content":"common.screen_background","$screen_background_alpha":0.4},
                  {"requires":"$pocket_screen","$use_custom_pocket_toast":true,"$screen_content":"pocket_containers.hopper_panel"}]}
                """));
        zip.put("ui/redstone_screen.json", GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        return art.size();
    }
}
