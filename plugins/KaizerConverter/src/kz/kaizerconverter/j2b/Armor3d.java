package kz.kaizerconverter.j2b;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kz.kaizerconverter.pack.PackAssetSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Worn 3D armor (same as {@code j2b/armor3d.rs} in the desktop app).
 *
 * <p>Java draws 3D armor with a core shader: every {@code equipment} layer of a piece uses one picture that holds model
 * data instead of armor art. Bedrock needs no shader, so the cubes of the piece's own item model are put on the player's
 * bones and shown by the item's attachable while it is worn.</p>
 *
 * <p>Where the cubes go, best source first:</p>
 * <ol>
 *   <li>{@code assets/<ns>/armor3d.json} (or {@code studio-content.json} beside the pack): bone, position and tilt of
 *       every part.</li>
 *   <li>Part models beside the piece ({@code <piece>.<bone>[.n].json}): the bone of every cube.</li>
 *   <li>The place of a cube on the body.</li>
 * </ol>
 */
final class Armor3d {

    /** Height of a piece's item model below the body: helmets are centred on the head, the rest on the body */
    private static final double HELMET_ANCHOR_Y = 28.0;
    private static final double BODY_ANCHOR_Y = 12.0;

    /** Name, parent and pivot as in Bedrock's own player armor geometry, in the order the parts are written. */
    enum Bone {
        HEAD("head", 0.0, 24.0),
        BODY("body", 0.0, 24.0),
        RIGHT_ARM("rightArm", -5.0, 22.0),
        LEFT_ARM("leftArm", 5.0, 22.0),
        RIGHT_LEG("rightLeg", -1.9, 12.0),
        LEFT_LEG("leftLeg", 1.9, 12.0);

        final String bedrock;
        final double pivotX, pivotY;

        Bone(String bedrock, double pivotX, double pivotY) {
            this.bedrock = bedrock;
            this.pivotX = pivotX;
            this.pivotY = pivotY;
        }

        static Bone parse(String s) {
            return switch (s == null ? "" : s) {
                case "head" -> HEAD;
                case "body", "waist" -> BODY;
                case "right_arm" -> RIGHT_ARM;
                case "left_arm" -> LEFT_ARM;
                case "right_leg", "right_foot" -> RIGHT_LEG;
                case "left_leg", "left_foot" -> LEFT_LEG;
                default -> null;
            };
        }
    }

    /**
     * Cubes that sit on one bone. A point {@code p} of a cube is at {@code p - 8 + anchor} on the body (Y up,
     * front = +Z), after turning by {@code rotation} around {@code anchor}.
     */
    record Part(Bone bone, JsonArray elements, Map<String, String> textures, double[] anchor, double[] rotation) {}

    /** A model with its parents merged: cubes and texture variables. */
    record Model(JsonArray elements, Map<String, String> textures) {}

    private record PartRef(Bone bone, String model, double[] anchor, double[] rotation) {}

    private record Known(Bone bone, JsonObject cube, Map<String, String> textures) {}

    /** {@code ns:id} of the equipment files whose picture holds model data */
    private final Set<String> dataAssets = new HashSet<>();
    /** Item model of a piece -> its parts */
    private final Map<String, List<PartRef>> listed = new HashMap<>();
    /** Item model of a piece -> part models beside it */
    private final Map<String, List<String>> beside = new HashMap<>();

    private Armor3d() {}

    /** An armor picture that holds model data starts with this pixel (obj³ format). */
    static boolean isModelData(byte[] png) {
        if (png == null) return false;
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
            return img != null && (img.getRGB(0, 0) & 0xFFFFFF) == (12 << 16 | 34 << 8 | 56);
        } catch (Exception e) {
            return false;
        }
    }

    static Armor3d build(PackAssetSource assets) {
        Armor3d ix = new Armor3d();
        Map<String, Boolean> seen = new HashMap<>();
        for (String path : assets.listAll("")) {
            String low = path.toLowerCase(Locale.ROOT);
            if (!low.endsWith(".json")) continue;
            int at = low.indexOf("assets/");
            String rel = at >= 0 ? low.substring(at + 7) : null;
            if (low.endsWith("studio-content.json")
                    || (rel != null && rel.endsWith("/armor3d.json") && rel.indexOf('/') == rel.lastIndexOf('/'))) {
                assets.readJson(path).ifPresent(ix::readList);
                continue;
            }
            // overlay folders are mounted as layers of their own, so every pack file shows up below assets/ too
            if (at != 0) continue;
            int slash = rel.indexOf('/');
            if (slash <= 0) continue;
            String ns = rel.substring(0, slash), rest = rel.substring(slash + 1, rel.length() - 5);
            String id = rest.startsWith("equipment/") ? rest.substring(10)
                    : rest.startsWith("models/equipment/") ? rest.substring(17) : null;
            if (id != null) {
                for (JsonObject eq : assets.readAllJsonLayers(path)) {
                    if (ix.holdsModelData(eq, assets, seen)) ix.dataAssets.add(ns + ":" + id);
                }
            } else if (rest.startsWith("models/")) {
                String model = rest.substring(7);
                int dir = model.lastIndexOf('/') + 1;
                String[] words = model.substring(dir).split("\\.");
                if (words.length > 1 && Bone.parse(words[1]) != null) {
                    ix.beside.computeIfAbsent(ns + ":" + model.substring(0, dir) + words[0], k -> new ArrayList<>())
                            .add(ns + ":" + model);
                }
            }
        }
        ix.beside.values().forEach(Collections::sort);
        return ix;
    }

    private boolean holdsModelData(JsonObject equipment, PackAssetSource assets, Map<String, Boolean> seen) {
        if (!equipment.has("layers") || !equipment.get("layers").isJsonObject()) return false;
        for (Map.Entry<String, JsonElement> layer : equipment.getAsJsonObject("layers").entrySet()) {
            if (!layer.getValue().isJsonArray() || layer.getValue().getAsJsonArray().isEmpty()) continue;
            JsonElement first = layer.getValue().getAsJsonArray().get(0);
            String tex = first.isJsonObject() ? text(first.getAsJsonObject(), "texture") : null;
            if (tex == null) continue;
            String[] t = PackAssetSource.splitId(tex);
            if (seen.computeIfAbsent(t[0] + ":entity/equipment/" + layer.getKey() + "/" + t[1],
                    ref -> isModelData(assets.readTextureBytes(ref)))) {
                return true;
            }
        }
        return false;
    }

    private void readList(JsonObject root) {
        for (JsonElement set : array(root, "armor3d")) {
            if (!set.isJsonObject()) continue;
            for (JsonElement pe : array(set.getAsJsonObject(), "pieces")) {
                if (!pe.isJsonObject()) continue;
                JsonObject piece = pe.getAsJsonObject();
                String item = text(piece, "item");
                if (item == null) continue;
                List<PartRef> parts = new ArrayList<>();
                for (JsonElement e : array(piece, "parts")) {
                    if (!e.isJsonObject()) continue;
                    JsonObject p = e.getAsJsonObject();
                    Bone bone = Bone.parse(text(p, "bone"));
                    String model = text(p, "model");
                    if (bone != null && model != null) {
                        parts.add(new PartRef(bone, listedRef(model), vec3(p, "anchor"), vec3(p, "rotation")));
                    }
                }
                if (!parts.isEmpty()) listed.put(listedRef(item), parts);
            }
        }
    }

    /** {@code armor3d:<set>/<piece>} is how RP Engine writes {@code minecraft:item/armor3d/<set>/<piece>} */
    private static String listedRef(String raw) {
        return raw.startsWith("armor3d:") ? key("minecraft:item/armor3d/" + raw.substring(8)) : key(raw);
    }

    private static String key(String ref) {
        String[] s = PackAssetSource.splitId(ref);
        return s[0] + ":" + (s[1].endsWith(".json") ? s[1].substring(0, s[1].length() - 5) : s[1]);
    }

    /** Whether this armor piece is drawn in 3D when worn: its equipment file says so, or one named after its model does. */
    boolean matches(String equipmentAsset, String modelRef) {
        if (modelRef == null || (dataAssets.isEmpty() && listed.isEmpty())) return false;
        String model = key(modelRef);
        if (listed.containsKey(model)) return true;
        if (equipmentAsset != null) return dataAssets.contains(key(equipmentAsset));
        String[] path = model.substring(model.indexOf(':') + 1).split("/");
        if (path.length < 2) return false;
        String piece = path[path.length - 1], name = path[path.length - 2] + "_" + piece;
        for (String a : dataAssets) {
            String id = a.substring(a.indexOf(':') + 1);
            if (id.equals(name) || id.equals(piece) || id.endsWith("_" + name)) return true;
        }
        return false;
    }

    /** The cubes of a piece on their bones; {@code slot} is {@code head/chest/legs/feet}, {@code whole} the item model. */
    List<Part> parts(String modelRef, String slot, Model whole, Function<String, Model> models) {
        List<PartRef> list = listed.get(key(modelRef));
        if (list != null) {
            List<Part> out = new ArrayList<>();
            for (PartRef p : list) {
                Model m = models.apply(p.model());
                if (m == null || m.elements() == null) break;
                out.add(new Part(p.bone(), m.elements(), m.textures(), p.anchor(), p.rotation()));
            }
            if (out.size() == list.size()) return out;
        }

        List<Known> known = new ArrayList<>();
        for (String ref : beside.getOrDefault(key(modelRef), List.of())) {
            Model m = models.apply(ref);
            if (m == null || m.elements() == null) continue;
            Bone bone = Bone.parse(ref.substring(ref.lastIndexOf('/') + 1).split("\\.")[1]);
            for (JsonElement e : m.elements()) {
                if (e.isJsonObject()) known.add(new Known(bone, e.getAsJsonObject(), m.textures()));
            }
        }
        double[] anchor = {0.0, "head".equals(slot) ? HELMET_ANCHOR_Y : BODY_ANCHOR_Y, 0.0};
        List<Part> byBone = new ArrayList<>();
        for (JsonElement el : whole.elements()) {
            if (!el.isJsonObject()) continue;
            JsonObject cube = el.getAsJsonObject();
            Bone bone = null;
            for (int i = 0; i < known.size(); i++) {
                if (!sameCube(known.get(i), cube, whole.textures())) continue;
                bone = known.get(i).bone();
                Known last = known.remove(known.size() - 1);
                if (i < known.size()) known.set(i, last);
                break;
            }
            if (bone == null) bone = guessBone(slot, cube, anchor[1]);
            Part part = null;
            for (Part p : byBone) if (p.bone() == bone) part = p;
            if (part == null) {
                part = new Part(bone, new JsonArray(), whole.textures(), anchor, new double[3]);
                byBone.add(part);
            }
            part.elements().add(cube);
        }
        byBone.sort(Comparator.comparing(Part::bone));
        return byBone;
    }

    /** Same size and same pictures on the same sides: a part's cube and its copy in the whole piece */
    private static boolean sameCube(Known a, JsonObject b, Map<String, String> bTextures) {
        double[] af = BedrockGeometryBuilder.readVec3(a.cube().getAsJsonArray("from"), 0, 0, 0);
        double[] at = BedrockGeometryBuilder.readVec3(a.cube().getAsJsonArray("to"), 16, 16, 16);
        double[] bf = BedrockGeometryBuilder.readVec3(b.getAsJsonArray("from"), 0, 0, 0);
        double[] bt = BedrockGeometryBuilder.readVec3(b.getAsJsonArray("to"), 16, 16, 16);
        for (int i = 0; i < 3; i++) if (Math.abs((at[i] - af[i]) - (bt[i] - bf[i])) >= 0.05) return false;
        JsonObject fa = faces(a.cube()), fb = faces(b);
        if (fa.size() != fb.size()) return false;
        for (Map.Entry<String, JsonElement> e : fa.entrySet()) {
            if (!e.getValue().isJsonObject() || !fb.has(e.getKey()) || !fb.get(e.getKey()).isJsonObject()) return false;
            JsonObject x = e.getValue().getAsJsonObject(), y = fb.getAsJsonObject(e.getKey());
            String tx = BedrockGeometryBuilder.resolveTex(a.textures(), text(x, "texture"));
            String ty = BedrockGeometryBuilder.resolveTex(bTextures, text(y, "texture"));
            if (tx == null ? ty != null : !tx.equals(ty)) return false;
            if (number(x, "rotation") != number(y, "rotation")) return false;
            double[] ux = BedrockGeometryBuilder.faceUv(e.getKey(), x, af, at);
            double[] uy = BedrockGeometryBuilder.faceUv(e.getKey(), y, bf, bt);
            for (int i = 0; i < 4; i++) if (Math.abs(ux[i] - uy[i]) >= 0.01) return false;
        }
        return true;
    }

    private static JsonObject faces(JsonObject cube) {
        return cube.has("faces") && cube.get("faces").isJsonObject() ? cube.getAsJsonObject("faces") : new JsonObject();
    }

    /** Left/right and up/down reach of a cube on the body: {@code [min x, max x, min y, max y]} */
    private static double[] reach(JsonObject cube, double anchorY) {
        double[] from = BedrockGeometryBuilder.readVec3(cube.getAsJsonArray("from"), 0, 0, 0);
        double[] to = BedrockGeometryBuilder.readVec3(cube.getAsJsonArray("to"), 16, 16, 16);
        JsonObject rot = cube.has("rotation") && cube.get("rotation").isJsonObject()
                ? ModelRotation.classic(cube.getAsJsonObject("rotation")) : null;
        double[] r = {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? from[0] : to[0], y = (i & 2) == 0 ? from[1] : to[1], z = (i & 4) == 0 ? from[2] : to[2];
            if (rot != null) {
                double[] o = BedrockGeometryBuilder.readVec3(rot.getAsJsonArray("origin"), 8, 8, 8);
                double a = Math.toRadians(number(rot, "angle")), s = Math.sin(a), c = Math.cos(a);
                double dx = x - o[0], dy = y - o[1], dz = z - o[2];
                String axis = text(rot, "axis");
                switch (axis == null ? "y" : axis.toLowerCase(Locale.ROOT)) {
                    case "x" -> y = o[1] + dy * c - dz * s;
                    case "y" -> x = o[0] + dx * c + dz * s;
                    default -> {
                        x = o[0] + dx * c - dy * s;
                        y = o[1] + dx * s + dy * c;
                    }
                }
            }
            x -= 8.0;
            y += anchorY - 8.0;
            r[0] = Math.min(r[0], x);
            r[1] = Math.max(r[1], x);
            r[2] = Math.min(r[2], y);
            r[3] = Math.max(r[3], y);
        }
        return r;
    }

    private static Bone guessBone(String slot, JsonObject cube, double anchorY) {
        double[] r = reach(cube, anchorY);
        double x = (r[0] + r[1]) * 0.5, y = (r[2] + r[3]) * 0.5;
        boolean right = x < 0.0;
        return switch (slot) {
            case "head" -> Bone.HEAD;
            case "feet" -> right ? Bone.RIGHT_LEG : Bone.LEFT_LEG;
            // arms reach from 4 to 8 beside the body
            case "chest" -> Math.abs(x) >= 4.0 && (r[0] >= 0.0 || r[1] <= 0.0) && Math.max(Math.abs(r[0]), Math.abs(r[1])) > 5.0
                    ? (right ? Bone.RIGHT_ARM : Bone.LEFT_ARM) : Bone.BODY;
            default -> y >= 10.5 || (r[0] < -1.0 && r[1] > 1.0) ? Bone.BODY : right ? Bone.RIGHT_LEG : Bone.LEFT_LEG;
        };
    }

    private static JsonArray array(JsonObject o, String name) {
        return o.has(name) && o.get(name).isJsonArray() ? o.getAsJsonArray(name) : new JsonArray();
    }

    private static String text(JsonObject o, String name) {
        return o.has(name) && o.get(name).isJsonPrimitive() ? o.get(name).getAsString() : null;
    }

    private static double number(JsonObject o, String name) {
        return o.has(name) && o.get(name).isJsonPrimitive() && o.getAsJsonPrimitive(name).isNumber() ? o.get(name).getAsDouble() : 0.0;
    }

    private static double[] vec3(JsonObject o, String name) {
        return BedrockGeometryBuilder.readVec3(o.has(name) && o.get(name).isJsonArray() ? o.getAsJsonArray(name) : null, 0, 0, 0);
    }
}
