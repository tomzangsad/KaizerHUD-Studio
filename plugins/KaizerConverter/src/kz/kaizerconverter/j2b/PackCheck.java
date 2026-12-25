package kz.kaizerconverter.j2b;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import kz.kaizerconverter.util.ReportWriter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * Looks over the finished pack while it is still in memory, for mistakes a player would only see as something missing
 * or drawn wrong: a file that is used but not there, a letter page that would hide text. No picture is decoded.
 */
final class PackCheck {

    private static final int SHOWN = 5;
    private static final String HELP = "This is a fault of the converter: run /kconvert support and send the .zip it makes.";

    private PackCheck() {}

    static int run(Map<String, byte[]> pack, JsonObject itemsByBase, ReportWriter report) {
        int before = report.warningCount();
        Set<String> folders = new HashSet<>(), geometries = new HashSet<>(), animations = new HashSet<>(), controllers = new HashSet<>();
        List<JsonObject> attachables = new ArrayList<>();
        List<String> badJson = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : pack.entrySet()) {
            String path = e.getKey();
            if (path.startsWith("textures/") && path.endsWith(".png")) folders.add(path.substring(0, path.lastIndexOf('/') + 1));
            boolean geo = path.startsWith("models/"), anim = path.startsWith("animations/"),
                    rc = path.startsWith("render_controllers/"), att = path.startsWith("attachables/");
            if (!path.endsWith(".json") || !(geo || anim || rc || att)) continue;
            if (geo) {
                // the identifier is all that is needed, and these files are most of the pack
                identifiers(e.getValue(), geometries);
                continue;
            }
            JsonObject o = json(e.getValue());
            if (o == null) badJson.add(path);
            else if (anim) keys(o, "animations", animations);
            else if (rc) keys(o, "render_controllers", controllers);
            else attachables.add(o);
        }

        Set<String> noTexture = new TreeSet<>(), noGeometry = new TreeSet<>(), noAnimation = new TreeSet<>(), noController = new TreeSet<>();
        // only in folders the pack has itself: other paths are the game's own files
        Consumer<String> texture = t -> {
            int slash = t.lastIndexOf('/');
            if (slash > 0 && folders.contains(t.substring(0, slash + 1)) && !pack.containsKey(t + ".png") && !pack.containsKey(t)) noTexture.add(t);
        };
        for (JsonObject a : attachables) {
            JsonObject d = object(object(a, "minecraft:attachable"), "description");
            strings(d.get("textures"), texture);
            strings(d.get("geometry"), g -> { if (g.startsWith("geometry.kaizer") && !geometries.contains(g)) noGeometry.add(g); });
            strings(d.get("animations"), n -> { if (n.startsWith("animation.kaizer") && !animations.contains(n)) noAnimation.add(n); });
            strings(d.get("render_controllers"), r -> { if (r.startsWith("controller.render.kaizer") && !controllers.contains(r)) noController.add(r); });
        }

        Set<String> icons = new HashSet<>();
        for (String atlas : List.of("textures/item_texture.json", "textures/terrain_texture.json")) {
            JsonObject o = pack.containsKey(atlas) ? json(pack.get(atlas)) : null;
            if (o == null) continue;
            JsonObject data = object(o, "texture_data");
            if (atlas.contains("item_")) icons.addAll(data.keySet());
            for (Map.Entry<String, JsonElement> e : data.entrySet()) {
                if (e.getValue().isJsonObject()) strings(e.getValue().getAsJsonObject().get("textures"), texture);
            }
        }
        Set<String> noIcon = new TreeSet<>();
        for (Map.Entry<String, JsonElement> base : itemsByBase.entrySet()) {
            if (!base.getValue().isJsonArray()) continue;
            for (JsonElement e : base.getValue().getAsJsonArray()) {
                JsonElement icon = object(object(e.getAsJsonObject(), "bedrock_options"), "icons").get("default");
                if (icon != null && !icons.contains(icon.getAsString())) noIcon.add(icon.getAsString());
            }
        }

        say(report, "file(s) of the Bedrock pack are not valid JSON", badJson);
        say(report, "picture(s) are used but not in the Bedrock pack", noTexture);
        say(report, "3D model(s) are used but not in the Bedrock pack", noGeometry);
        say(report, "animation(s) are used but not in the Bedrock pack", noAnimation);
        say(report, "render controller(s) are used but not in the Bedrock pack", noController);
        say(report, "item(s) have no icon in the Bedrock pack", noIcon);
        fonts(pack, report);
        return report.warningCount() - before;
    }

    /** Bedrock takes the letters of a page from our sheet as soon as there is one: only icon and BedrockHex pages may exist. */
    private static void fonts(Map<String, byte[]> pack, ReportWriter report) {
        Set<String> colours = new HashSet<>();
        JsonObject hex = pack.containsKey("bedrockhex.json") ? json(pack.get("bedrockhex.json")) : null;
        if (hex != null && hex.has("pagesUsed")) strings(hex.get("pagesUsed"), colours::add);
        List<String> letters = new ArrayList<>(), sizes = new ArrayList<>();
        for (Map.Entry<String, byte[]> e : pack.entrySet()) {
            String path = e.getKey();
            if (!path.startsWith("font/glyph_") || !path.endsWith(".png")) continue;
            String page = path.substring(11, path.length() - 4);
            int p = Integer.parseInt(page, 16);
            if (!(p >= 0xE0 && p <= 0xF8) && !colours.contains(page)) letters.add(path);
            byte[] b = e.getValue();
            int w = size(b, 16), h = size(b, 20);
            if (w != h || w < 128 || w > 2048 || Integer.bitCount(w) != 1) sizes.add(path + " " + w + "x" + h);
        }
        say(report, "font sheet(s) replace letters of a language, text can disappear on Bedrock", letters);
        say(report, "font sheet(s) have a size Bedrock cannot use", sizes);
    }

    private static int size(byte[] png, int at) {
        return png.length < at + 4 ? 0 : java.nio.ByteBuffer.wrap(png).getInt(at);
    }

    private static void say(ReportWriter report, String what, java.util.Collection<String> list) {
        if (list.isEmpty()) return;
        String names = String.join(", ", list.stream().limit(SHOWN).toList());
        report.warn("Pack check: " + list.size() + " " + what + ": " + names + (list.size() > SHOWN ? ", ..." : ""), HELP);
    }

    private static JsonObject json(byte[] b) {
        try {
            JsonElement e = JsonParser.parseString(new String(b, StandardCharsets.UTF_8));
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Every {@code "identifier":"geometry...."} of a model file */
    private static void identifiers(byte[] b, Set<String> out) {
        String s = new String(b, StandardCharsets.ISO_8859_1);
        for (int i = 0; (i = s.indexOf("\"identifier\"", i)) >= 0; ) {
            int from = s.indexOf('"', i + 12), to = from < 0 ? -1 : s.indexOf('"', from + 1);
            if (to < 0) return;
            out.add(s.substring(from + 1, to));
            i = to;
        }
    }

    private static void keys(JsonObject o, String name, Set<String> out) {
        out.addAll(object(o, name).keySet());
    }

    private static JsonObject object(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    /** Every text in here, also inside lists; the names of objects in a list count too ({@code [{"controller.x":"cond"}]}). */
    private static void strings(JsonElement e, Consumer<String> out) {
        if (e == null) return;
        if (e instanceof JsonPrimitive p && p.isString()) out.accept(p.getAsString());
        else if (e instanceof JsonArray a) a.forEach(x -> {
            if (x.isJsonObject()) x.getAsJsonObject().keySet().forEach(out);
            strings(x, out);
        });
        else if (e.isJsonObject()) e.getAsJsonObject().asMap().values().forEach(x -> strings(x, out));
    }
}
