package kz.kaizerconverter.j2b;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kz.kaizerconverter.pack.PackAssetSource;
import kz.kaizerconverter.util.ReportWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** Worn 3D armor: cubes on the player's bones, and no model data as armor art. */
final class Armor3dTest {

    private static final int DATA = 0xFF000000 | 12 << 16 | 34 << 8 | 56;
    private static final String FACES = "\"faces\":{\"north\":{\"uv\":[0,0,8,8],\"texture\":\"#0\"},\"up\":{\"uv\":[0,0,8,8],\"texture\":\"#0\"}}";

    private record Built(J2BPackBuilder.BuildSummary summary, Map<String, byte[]> pack, JsonObject mappings) {
        JsonObject json(String name) {
            assertTrue(pack.containsKey(name), name + " is missing");
            return JsonParser.parseString(new String(pack.get(name), StandardCharsets.UTF_8)).getAsJsonObject();
        }
        String only(String start, String end) {
            List<String> hits = pack.keySet().stream().filter(k -> k.startsWith(start) && k.endsWith(end)).toList();
            assertEquals(1, hits.size(), start + "*" + end + ": " + hits);
            return hits.get(0);
        }
        List<String> art() {
            return pack.keySet().stream().filter(k -> k.startsWith("textures/zarmor/")).toList();
        }
    }

    private static byte[] png(int first, int rest) throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, i == 0 ? first : rest);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static Map<String, Object> files(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static Built build(Path temp, Map<String, Object> files, List<ServerItemInspector.InspectedItem> live) throws Exception {
        Path zip = temp.resolve("pack.zip");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (Map.Entry<String, Object> e : files.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue() instanceof byte[] b ? b : ((String) e.getValue()).getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        try (PackAssetSource assets = new PackAssetSource()) {
            assets.addZip(zip);
            J2BPackBuilder.BuildSummary sum = new J2BPackBuilder(assets, 32)
                    .build(temp.resolve("out"), 1, live, List.of(), new ReportWriter("Armor3d"));
            Map<String, byte[]> pack = new LinkedHashMap<>();
            try (ZipFile zf = new ZipFile(sum.mcpackPath().toFile())) {
                var en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    pack.put(e.getName(), zf.getInputStream(e).readAllBytes());
                }
            }
            return new Built(sum, pack, JsonParser.parseString(Files.readString(sum.itemMappingsPath())).getAsJsonObject());
        }
    }

    private static String model(String... cubes) {
        return "{\"textures\":{\"0\":\"demo:item/plate\"},\"elements\":[" + String.join(",", cubes) + "]}";
    }

    private static String cube(String from, String to) {
        return "{\"from\":[" + from + "],\"to\":[" + to + "]," + FACES + "}";
    }

    private static String item(String model) {
        return "{\"model\":{\"type\":\"model\",\"model\":\"" + model + "\"}}";
    }

    private static ServerItemInspector.InspectedItem live(String id, String base, String slot, String asset) {
        return new ServerItemInspector.InspectedItem("Demo", id, base, id, null, "Demo", slot, asset, true);
    }

    private static String equipment(String kind, String texture) {
        return "{\"layers\":{\"" + kind + "\":[{\"texture\":\"" + texture + "\",\"dyeable\":{\"color_when_undyed\":1}},"
                + "{\"texture\":\"" + texture + "\",\"dyeable\":{\"color_when_undyed\":2}}]}}";
    }

    private static Map<String, JsonObject> bones(JsonObject geo) {
        Map<String, JsonObject> out = new LinkedHashMap<>();
        for (JsonElement b : geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
            out.put(b.getAsJsonObject().get("name").getAsString(), b.getAsJsonObject());
        }
        return out;
    }

    private static double[] nums(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
    }

    private static void near(double[] got, double x, double y, double z) {
        assertArrayEquals(new double[]{x, y, z}, got, 1e-6);
    }

    /** The list gives bone, place and tilt of every part; the item in hand keeps its own model. */
    @Test
    void listedPartsKeepTheirBonePlaceAndTilt(@TempDir Path temp) throws Exception {
        Built b = build(temp, files(
                "assets/demo/textures/item/plate.png", png(0xFF808080, 0xFF808080),
                "assets/demo/items/knight_chest.json", item("demo:item/knight/chestplate"),
                "assets/demo/models/item/knight/chestplate.json", model(cube("4,8,6", "12,20,10")),
                "assets/demo/models/item/knight/chestplate.body.json", model(cube("4,-4,6", "12,8,10")),
                "assets/demo/models/item/knight/chestplate.right_arm.0.json", model(cube("6,6,7", "9,10,9")),
                "assets/demo/armor3d.json", "{\"armor3d\":[{\"id\":\"knight\",\"pieces\":[{\"piece\":\"chestplate\","
                        + "\"item\":\"demo:item/knight/chestplate\",\"parts\":["
                        + "{\"bone\":\"body\",\"model\":\"demo:item/knight/chestplate.body\",\"anchor\":[0,24,0]},"
                        + "{\"bone\":\"right_arm\",\"model\":\"demo:item/knight/chestplate.right_arm.0\",\"anchor\":[-6,20,2],\"rotation\":[10,20,30]}]}]}]}"),
                List.of(live("demo:knight_chest", "minecraft:iron_chestplate", "chest", null)));

        assertEquals(1, b.summary.armors());
        Map<String, JsonObject> bones = bones(b.json(b.only("models/entity/worn_", ".geo.json")));
        assertEquals(List.of("waist", "body", "head", "rightArm", "leftArm", "rightLeg", "leftLeg", "kz_a0", "kz_a1_r", "kz_a1"),
                List.copyOf(bones.keySet()));
        assertEquals("waist", bones.get("body").get("parent").getAsString());
        assertEquals("body", bones.get("leftLeg").get("parent").getAsString());
        near(nums(bones.get("rightArm"), "pivot"), -5, 22, 0);

        JsonObject body = bones.get("kz_a0");
        assertEquals("body", body.get("parent").getAsString());
        near(nums(body, "pivot"), 0, 24, 0);
        near(nums(body, "rotation"), 0, 180, 0);
        near(nums(body.getAsJsonArray("cubes").get(0).getAsJsonObject(), "origin"), -4, 12, -2);

        JsonObject tilt = bones.get("kz_a1_r"), arm = bones.get("kz_a1");
        assertEquals("rightArm", tilt.get("parent").getAsString());
        near(nums(tilt, "pivot"), -6, 20, -2);
        near(nums(tilt, "rotation"), 10, -20, -30);
        assertEquals("kz_a1_r", arm.get("parent").getAsString());
        near(nums(arm.getAsJsonArray("cubes").get(0).getAsJsonObject(), "origin"), -7, 18, -3);

        JsonObject desc = b.json(b.only("attachables/kz_", ".attachable.json"))
                .getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
        assertTrue(desc.getAsJsonObject("geometry").get("worn").getAsString().startsWith("geometry.kaizer_j2b.worn_"));
        String held = "c.item_slot == 'main_hand' || c.item_slot == 'off_hand'";
        JsonArray rcs = desc.getAsJsonArray("render_controllers");
        assertEquals(held, rcs.get(0).getAsJsonObject().get("controller.render.kaizer_j2b_item_default").getAsString());
        assertEquals("!(" + held + ") && !c.is_first_person",
                rcs.get(1).getAsJsonObject().get("controller.render.kaizer_j2b_item_worn").getAsString());
        JsonObject rc = b.json("render_controllers/kaizer_j2b_item_worn.render_controllers.json")
                .getAsJsonObject("render_controllers").getAsJsonObject("controller.render.kaizer_j2b_item_worn");
        JsonObject plain = b.json("render_controllers/kaizer_j2b_item_default.render_controllers.json")
                .getAsJsonObject("render_controllers").getAsJsonObject("controller.render.kaizer_j2b_item_default");
        assertEquals("geometry.worn", rc.get("geometry").getAsString());
        rc.addProperty("geometry", "geometry.default");
        assertEquals(plain, rc, "drawn like the item in hand");
        assertTrue(b.mappings.toString().contains("\"armor_type\":\"chestplate\""), b.mappings.toString());
    }

    /** Without a list the bone comes from the place of a cube (CustomModelData item, equipment found by name). */
    @Test
    void bonesAreGuessedFromThePlaceOfACube(@TempDir Path temp) throws Exception {
        Built b = build(temp, files(
                "assets/demo/textures/item/plate.png", png(0xFF808080, 0xFF808080),
                "assets/demo/textures/entity/equipment/humanoid/knight.png", png(DATA, 0xFF102030),
                "assets/demo/equipment/knight_chestplate.json", equipment("humanoid", "demo:knight"),
                "assets/demo/models/item/knight/chestplate.json",
                model(cube("4,8,6", "12,20,10"), cube("0,8,6", "4,20,10"), cube("12,8,6", "16,20,10")),
                "assets/minecraft/models/item/iron_chestplate.json",
                "{\"overrides\":[{\"predicate\":{\"custom_model_data\":7},\"model\":\"demo:item/knight/chestplate\"}]}"),
                List.of());

        assertEquals(1, b.summary.armors());
        assertEquals(List.of(), b.art());
        Map<String, JsonObject> bones = bones(b.json(b.only("models/entity/worn_", ".geo.json")));
        assertEquals("body", bones.get("kz_a0").get("parent").getAsString());
        assertEquals("rightArm", bones.get("kz_a1").get("parent").getAsString());
        assertEquals("leftArm", bones.get("kz_a2").get("parent").getAsString());
        // turned around, x stays: the arm at 0..4 of the model is at -8..-4 on the body
        near(nums(bones.get("kz_a1").getAsJsonArray("cubes").get(0).getAsJsonObject(), "origin"), 4, 12, -2);
        near(nums(bones.get("kz_a1"), "pivot"), 0, 12, 0);
        assertTrue(b.mappings.toString().contains("\"armor_type\":\"chestplate\""));
    }

    /** Part models beside the piece name the bone of a cube that its place would get wrong. */
    @Test
    void partModelsBesideThePieceNameTheBone(@TempDir Path temp) throws Exception {
        Built b = build(temp, files(
                "assets/demo/textures/item/plate.png", png(0xFF808080, 0xFF808080),
                "assets/demo/textures/entity/equipment/humanoid_leggings/knight.png", png(DATA, 0xFF102030),
                "assets/demo/equipment/knight_leggings.json", equipment("humanoid_leggings", "demo:knight"),
                "assets/demo/items/knight_legs.json", item("demo:item/knight/leggings"),
                "assets/demo/models/item/knight/leggings.json", model(cube("9,4,7", "11,7,9"), cube("10,-2,7", "12,6,8")),
                "assets/demo/models/item/knight/leggings.waist.0.json", model(cube("7,0,7", "9,3,9"))),
                List.of(live("demo:knight_legs", "minecraft:iron_leggings", "legs", "demo:knight_leggings")));
        Map<String, JsonObject> bones = bones(b.json(b.only("models/entity/worn_", ".geo.json")));
        assertEquals("body", bones.get("kz_a0").get("parent").getAsString());
        assertEquals("leftLeg", bones.get("kz_a1").get("parent").getAsString());
    }

    /** A flat item whose equipment file holds model data gets no armor art at all. */
    @Test
    void modelDataIsNeverArmorArt(@TempDir Path temp) throws Exception {
        assertTrue(Armor3d.isModelData(png(DATA, 0)));
        assertFalse(Armor3d.isModelData(png(0xFF000000, DATA)));
        assertFalse(Armor3d.isModelData(new byte[]{1, 2, 3}));
        Built b = build(temp, files(
                "assets/demo/textures/item/icon.png", png(0xFF808080, 0xFF808080),
                "assets/demo/textures/entity/equipment/humanoid/knight.png", png(DATA, 0xFF102030),
                "assets/demo/equipment/knight_chestplate.json", equipment("humanoid", "demo:knight"),
                "assets/demo/items/knight_chest.json", item("demo:item/knight_chest"),
                "assets/demo/models/item/knight_chest.json", "{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"demo:item/icon\"}}"),
                List.of(live("demo:knight_chest", "minecraft:iron_chestplate", "chest", "demo:knight_chestplate")));
        assertEquals(List.of(), b.art());
        assertEquals(0, b.summary.armors());
    }

    /** Ordinary armor, also with a 3D item model, converts as before: art on Bedrock's own armor geometry. */
    @Test
    void ordinaryArmorIsUnchanged(@TempDir Path temp) throws Exception {
        for (boolean model3D : new boolean[]{false, true}) {
            Path dir = Files.createDirectories(temp.resolve("m" + model3D));
            Built b = build(dir, files(
                    "assets/demo/textures/item/plate.png", png(0xFF808080, 0xFF808080),
                    "assets/demo/textures/entity/equipment/humanoid/plain.png", png(0xFF405060, 0xFF405060),
                    "assets/demo/equipment/plain.json", "{\"layers\":{\"humanoid\":[{\"texture\":\"demo:plain\"}]}}",
                    "assets/demo/items/plain_chest.json", item("demo:item/plain/chestplate"),
                    "assets/demo/models/item/plain/chestplate.json", model3D ? model(cube("4,8,6", "12,20,10"))
                            : "{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"demo:item/plate\"}}"),
                    List.of(live("demo:plain_chest", "minecraft:iron_chestplate", "chest", "demo:plain")));
            assertEquals(1, b.summary.armors());
            assertEquals(List.of("textures/zarmor/demo/entity/equipment/humanoid/plain.png"), b.art());
            JsonObject desc = b.json(b.only("attachables/kz_", ".attachable.json"))
                    .getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
            assertEquals("geometry.player.armor.chestplate", desc.getAsJsonObject("geometry").get("default").getAsString());
            assertFalse(desc.getAsJsonObject("geometry").has("worn"));
            assertTrue(b.pack.keySet().stream().noneMatch(k -> k.contains("worn")));
        }
    }
}
