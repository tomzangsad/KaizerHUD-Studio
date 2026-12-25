package kz.kaizerconverter.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Says which file of the Java pack an item cannot be drawn without. Only called for items that were skipped. */
public final class MissingFiles {

    private static final int MAX = 4;

    private MissingFiles() {}

    /** For a client item definition ({@code assets/<ns>/items/*.json}) */
    public static String ofItem(PackAssetSource assets, JsonObject definition) {
        Set<String> refs = new LinkedHashSet<>(), out = new LinkedHashSet<>();
        models(definition, refs);
        for (String ref : refs) model(assets, ref, out);
        return text(out, refs.isEmpty() ? "its definition names no model" : "nothing in its model can be drawn");
    }

    public static String ofModel(PackAssetSource assets, String ref) {
        Set<String> out = new LinkedHashSet<>();
        model(assets, ref, out);
        return text(out, "nothing in its model can be drawn");
    }

    /** Whether adding a file to the pack can help, for a text of this class */
    public static boolean fixable(String reason) {
        return reason.contains("no file ") || reason.contains("is not in the pack");
    }

    private static String text(Set<String> out, String none) {
        if (out.isEmpty()) return none;
        String s = String.join("; ", out.stream().limit(MAX).toList());
        return out.size() > MAX ? s + "; and " + (out.size() - MAX) + " more" : s;
    }

    private static void models(JsonElement e, Set<String> out) {
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> models(x, out));
        if (!e.isJsonObject()) return;
        for (Map.Entry<String, JsonElement> x : e.getAsJsonObject().entrySet()) {
            if (x.getKey().equals("model") && x.getValue().isJsonPrimitive()) out.add(x.getValue().getAsString());
            else models(x.getValue(), out);
        }
    }

    private static void model(PackAssetSource assets, String ref, Set<String> out) {
        Set<String> textures = new LinkedHashSet<>(), seen = new LinkedHashSet<>();
        for (String cur = ref; cur != null && !cur.isBlank() && seen.add(cur); ) {
            String[] id = PackAssetSource.splitId(cur);
            if (id[1].equals("builtin/entity") || id[1].endsWith("template_skull")) {
                out.add("the game draws this one itself, like a head or a shield");
                break;
            }
            if (id[1].startsWith("builtin/")) break;
            Optional<JsonObject> m = assets.readModel(cur);
            if (m.isEmpty()) {
                String path = "assets/" + id[0] + "/models/" + id[1] + ".json";
                // the game's own parents (item/generated ...) are never in a pack
                if (!id[0].equals("minecraft")) out.add((assets.exists(path) ? "broken JSON " : "no file ") + path);
                else if (seen.size() == 1) out.add("the game's own model " + cur + " is not in the pack");
                break;
            }
            if (m.get().has("textures") && m.get().get("textures").isJsonObject()) {
                for (JsonElement t : m.get().getAsJsonObject("textures").asMap().values()) {
                    if (t.isJsonPrimitive() && !t.getAsString().startsWith("#")) textures.add(t.getAsString());
                }
            }
            JsonElement parent = m.get().get("parent");
            cur = parent != null && parent.isJsonPrimitive() ? parent.getAsString() : null;
        }
        for (String t : textures) {
            String path = assets.resolveTexturePath(t);
            if (path == null || assets.exists(path)) continue;
            out.add(path.startsWith("assets/minecraft/") ? "the game's own texture " + path + " is not in the pack" : "no file " + path);
        }
    }
}
