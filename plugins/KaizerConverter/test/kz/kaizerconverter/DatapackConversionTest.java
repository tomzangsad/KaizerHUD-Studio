package kz.kaizerconverter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kz.kaizerconverter.j2b.DatapackIndex;
import kz.kaizerconverter.j2b.J2BPackBuilder;
import kz.kaizerconverter.pack.PackAssetSource;
import kz.kaizerconverter.scan.SourceScanner;
import kz.kaizerconverter.util.ReportWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** Data packs: base items, display-only models and several items per model (same cases as datapack.rs). */
final class DatapackConversionTest {

    static byte[] zip(Map<String, byte[]> files) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    static byte[] b(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    static byte[] png(int argb) throws Exception {
        BufferedImage im = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) im.setRGB(x, y, argb);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ImageIO.write(im, "png", o);
        return o.toByteArray();
    }

    private static Map<String, byte[]> dataPack() {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("pack.mcmeta", b("{\"pack\":{\"pack_format\":94,\"description\":\"x\"}}"));
        f.put("data/ex/loot_table/soup.json", b("{\"pools\":[{\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:poisonous_potato\",\"functions\":[{\"function\":\"minecraft:set_components\",\"components\":{\"minecraft:item_model\":\"ex:soup\",\"minecraft:item_name\":{\"translate\":\"item.ex.soup\",\"fallback\":\"Soup\"}}}]}]}]}"));
        f.put("data/ex/loot_table/big_soup.json", b("{\"pools\":[{\"entries\":[{\"type\":\"minecraft:loot_table\",\"value\":\"ex:soup\",\"functions\":[{\"function\":\"minecraft:set_components\",\"components\":{\"minecraft:item_model\":\"ex:big_soup\"}}]}]}]}"));
        f.put("data/ex/recipe/pan.json", b("{\"type\":\"minecraft:crafting_shaped\",\"result\":{\"id\":\"minecraft:player_head\",\"components\":{\"minecraft:item_model\":\"ex:pan\"}}}"));
        f.put("data/ex/function/give.mcfunction", b("give @s minecraft:stick[custom_data={a:[1,2]},item_model=\"ex:wand\"] 1\n"
                + "give @s minecraft:bowl[item_model=\"ex:soup\"] 1\n"
                + "summon item ~ ~ ~ {Item:{id:\"minecraft:bone\",count:1,components:{\"minecraft:item_model\":\"ex:club\"}}}\n"
                + "# give @s dirt[item_model=\"ex:no\"]"));
        f.put("data/ex/function/pot/place.mcfunction", b("$summon item_display ~ ~ ~ {Tags:[\"p\"],item:{id:\"minecraft:barrier\",count:1,components:{\"minecraft:item_model\":\"$(model)\"}}}"));
        f.put("data/ex/function/pot/fill.mcfunction", b("execute as @s run data modify entity @s item.components.\"minecraft:item_model\" set value \"ex:pot_full\""));
        f.put("data/ex/function/other/x.mcfunction", b("summon item_display ~ ~ ~ {item:{id:\"minecraft:stone\",count:1}}\ndata modify entity @s item.components.\"minecraft:item_model\" set value \"ex:other\""));
        return f;
    }

    private static Map<String, byte[]> resourcePack() throws Exception {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("pack.mcmeta", b("{\"pack\":{\"pack_format\":64,\"description\":\"x\"}}"));
        f.put("assets/ex/lang/en_us.json", b("{\"item.ex.soup\":\"Red Soup\"}"));
        for (String id : List.of("soup", "big_soup", "pan", "wand", "club", "pot_full", "other", "unused")) {
            f.put("assets/ex/items/" + id + ".json", b("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"ex:item/" + id + "\"}}"));
            f.put("assets/ex/models/item/" + id + ".json", b("{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"ex:item/" + id + "\"}}"));
            f.put("assets/ex/textures/item/" + id + ".png", png(0xFF000000 | id.hashCode()));
        }
        return f;
    }

    private static List<String> bases(DatapackIndex ix, String id) {
        return ix.get(id) == null ? List.of() : ix.get(id).bases;
    }

    @Test
    void readsBaseItemsFromLootRecipesFunctionsAndDisplays(@TempDir Path temp) throws Exception {
        Path world = temp.resolve("world").resolve("datapacks");
        Files.createDirectories(world);
        Files.write(world.resolve("ex.zip"), zip(dataPack()));
        Path rp = temp.resolve("rp.zip");
        Files.write(rp, zip(resourcePack()));

        SourceScanner.ScanResult scan = new SourceScanner(temp.resolve("plugins"), temp.resolve("input"), List.of(), world).scan();
        assertEquals(1, scan.datapacks().size());
        try (PackAssetSource src = new PackAssetSource()) {
            src.addZip(rp);
            DatapackIndex ix = DatapackIndex.build(scan.datapackSources(), src, DatapackIndex.customItemIds(src));
            assertEquals(List.of("minecraft:poisonous_potato", "minecraft:bowl"), bases(ix, "ex:soup"));
            assertEquals("Red Soup", ix.get("ex:soup").name);
            assertEquals(List.of("minecraft:poisonous_potato"), bases(ix, "ex:big_soup"));
            assertEquals(List.of("minecraft:player_head"), bases(ix, "ex:pan"));
            assertEquals(List.of("minecraft:stick"), bases(ix, "ex:wand"));
            assertEquals(List.of("minecraft:bone"), bases(ix, "ex:club"));
            assertEquals(List.of("minecraft:barrier"), bases(ix, "ex:pot_full"));
            assertTrue(ix.get("ex:pot_full").displayOnly);
            assertEquals(List.of("minecraft:stone"), bases(ix, "ex:other"));
            assertNull(ix.get("ex:unused"));
            assertNull(ix.get("ex:no"));
        }
    }

    @Test
    void oneDownloadWithBothPacksMapsEveryItemAModelIsUsedOn(@TempDir Path temp) throws Exception {
        Path input = temp.resolve("input");
        Files.createDirectories(input);
        Map<String, byte[]> outer = new LinkedHashMap<>();
        outer.put("Ex-Data-Pack.zip", zip(dataPack()));
        outer.put("Ex-Resource-Pack.zip", zip(resourcePack()));
        Files.write(input.resolve("Ex.zip"), zip(outer));

        SourceScanner.ScanResult scan = new SourceScanner(temp.resolve("plugins"), input, List.of()).scan();
        Path out = temp.resolve("out");
        JsonObject items;
        try (PackAssetSource src = new PackAssetSource()) {
            src.addDetected(scan.resourcePacks());
            DatapackIndex ix = DatapackIndex.build(scan.datapackSources(), src, DatapackIndex.customItemIds(src));
            J2BPackBuilder.BuildSummary sum = new J2BPackBuilder(src, 32).withDatapack(ix)
                    .build(out, 1, List.of(), List.of(), new ReportWriter("t"));
            items = JsonParser.parseString(Files.readString(sum.itemMappingsPath())).getAsJsonObject().getAsJsonObject("items");
        }
        Map<String, List<String>> got = mapped(items);
        assertEquals(List.of("minecraft:bowl", "minecraft:poisonous_potato"), got.get("ex:soup"));
        assertEquals(List.of("minecraft:barrier"), got.get("ex:pot_full"));
        Set<String> ids = new java.util.HashSet<>();
        for (String base : items.keySet()) {
            for (JsonElement e : items.getAsJsonArray(base)) {
                assertTrue(ids.add(e.getAsJsonObject().get("bedrock_identifier").getAsString()), "Bedrock ids must be unique");
            }
        }
    }

    static Map<String, List<String>> mapped(JsonObject items) {
        Map<String, List<String>> got = new TreeMap<>();
        for (String base : items.keySet()) {
            JsonArray arr = items.getAsJsonArray(base);
            for (JsonElement e : arr) {
                String m = e.getAsJsonObject().has("model") ? e.getAsJsonObject().get("model").getAsString() : "";
                List<String> l = got.computeIfAbsent(m, k -> new ArrayList<>());
                if (!l.contains(base)) l.add(base);
            }
        }
        got.values().forEach(java.util.Collections::sort);
        return got;
    }

    @Test
    void directoryAtlasSourcesRenameTheirSprites(@TempDir Path temp) throws Exception {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("pack.mcmeta", b("{\"pack\":{\"pack_format\":64,\"description\":\"x\"}}"));
        f.put("assets/minecraft/atlases/blocks.json", b("{\"sources\":[{\"type\":\"directory\",\"source\":\"ex_entity\",\"prefix\":\"entity/\"},{\"type\":\"directory\",\"source\":\"item\",\"prefix\":\"item/\"}]}"));
        for (String t : List.of("ex_entity/mob/head", "ex_entity/own", "entity/own", "item/soup")) f.put("assets/ex/textures/" + t + ".png", png(0xFF102030));
        Path rp = temp.resolve("rp.zip");
        Files.write(rp, zip(f));
        try (PackAssetSource src = new PackAssetSource()) {
            src.addZip(rp);
            assertEquals("assets/ex/textures/ex_entity/mob/head.png", src.resolveTexturePath("ex:entity/mob/head"));
            assertEquals("assets/ex/textures/entity/own.png", src.resolveTexturePath("ex:entity/own"));
            assertEquals("assets/ex/textures/item/soup.png", src.resolveTexturePath("ex:item/soup"));
        }
    }

    /** Dialog plugins export one pack per content folder; dropped into input/ every one of them is read. */
    @Test
    void everyContentFolderOfAPluginExportIsMounted(@TempDir Path temp) throws Exception {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("README.txt", b("x"));
        f.put("RPEngine/content/a/resourcepack/assets/ex/textures/a.png", png(0xFF112233));
        f.put("RPEngine/content/b/resourcepack/assets/ex/textures/b.png", png(0xFF445566));
        f.put("DialogEngine/drawn/ex/one/pack/pack.mcmeta", b("{\"pack\":{\"pack_format\":64,\"description\":\"x\"}}"));
        f.put("DialogEngine/drawn/ex/one/pack/assets/ex/textures/c.png", png(0xFF778899));
        Path export = temp.resolve("export.zip");
        Files.write(export, zip(f));
        try (PackAssetSource src = new PackAssetSource()) {
            src.addZip(export);
            for (String t : List.of("a", "b", "c")) assertNotNull(src.readTexture("ex:" + t), t);
        }
    }

    /** A pack with wrong PNG checksums loads in the game, so the copies we ship get good ones. */
    @Test
    void pngChecksumsAreWrittenAgain(@TempDir Path temp) throws Exception {
        byte[] good = png(0xFF010203), bad = good.clone();
        java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(bad);
        for (int at = 8; at + 12 <= bad.length; at += 12 + buf.getInt(at)) bad[at + 8 + buf.getInt(at)] ^= (byte) 0xff;
        Path rp = temp.resolve("rp.zip");
        Files.write(rp, zip(new LinkedHashMap<>(Map.of("assets/ex/textures/a.png", bad))));
        try (PackAssetSource src = new PackAssetSource()) {
            src.addZip(rp);
            assertArrayEquals(good, src.readTextureBytes("ex:a"));
        }
    }

    @Test
    void hopperTitlesAndDialogFontsGoIntoThePack(@TempDir Path temp) throws Exception {
        Map<String, byte[]> rp = resourcePack();
        rp.put("assets/ex/lang/en_us.json", b("{\"gui.ex.pot\":\"\ua002\ua000\"}"));
        rp.put("assets/ex/font/gui.json", b("{\"providers\":[{\"type\":\"space\",\"advances\":{\"\ua002\":13}},{\"type\":\"bitmap\",\"file\":\"ex:item/pan.png\",\"height\":29,\"ascent\":5,\"chars\":[\"\ua000\"]}]}"));
        BufferedImage tall = new BufferedImage(20, 160, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 160; y++) for (int x = 0; x < 20; x++) tall.setRGB(x, y, 0xFF000000 | y * 99);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ImageIO.write(tall, "png", o);
        rp.put("assets/ex/textures/tall.png", o.toByteArray());
        rp.put("assets/ex/font/dialog_1.json", b("{\"providers\":[{\"type\":\"bitmap\",\"file\":\"ex:tall.png\",\"height\":80,\"ascent\":7,\"chars\":[\"\uc000\"]}]}"));
        Map<String, byte[]> dp = dataPack();
        dp.put("data/ex/function/pot/hopper.mcfunction", b("setblock ~ ~ ~ minecraft:hopper[facing=down]{CustomName: {translate: \"gui.ex.pot\", font: \"ex:gui\", color: \"white\"}, TransferCooldown: 1000} replace"));
        Path rpZip = temp.resolve("rp.zip"), dpZip = temp.resolve("dp.zip");
        Files.write(rpZip, zip(rp));
        Files.write(dpZip, zip(dp));
        try (PackAssetSource src = new PackAssetSource()) {
            src.addZip(rpZip);
            DatapackIndex ix = DatapackIndex.build(List.of(dpZip), src, DatapackIndex.customItemIds(src));
            J2BPackBuilder.BuildSummary sum = new J2BPackBuilder(src, 32).withDatapack(ix)
                    .build(temp.resolve("out"), 1, List.of(), List.of(), new ReportWriter("t"));
            try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(sum.mcpackPath().toFile())) {
                JsonObject ui = json(z, "ui/redstone_screen.json");
                JsonArray ctl = ui.getAsJsonObject("kz_hopper_label").getAsJsonArray("controls");
                assertEquals("[21,8]", ctl.get(1).getAsJsonObject().getAsJsonObject("kz_hopper_art_0").get("offset").toString());
                JsonObject fonts = json(z, "kaizer_dialogs.json").getAsJsonObject("fonts");
                assertEquals("[11,[\"d0\",\"d1\",\"d2\"],10,80,7,1]", fonts.getAsJsonObject("ex:dialog_1").get(String.valueOf(0xc000)).toString());
                // every strip but the last reaches one GUI px (2 rows) into the next, so no seam shows on Bedrock
                assertEquals(74, ImageIO.read(z.getInputStream(z.getEntry("textures/kz_dlg/d0.png"))).getHeight());
                assertEquals(16, ImageIO.read(z.getInputStream(z.getEntry("textures/kz_dlg/d2.png"))).getHeight());
                assertTrue(fonts.has("ex:gui"), "a font a function names");
                assertNotNull(z.getEntry("ui/kz_bhud.json"));
                assertNotNull(z.getEntry("kaizer_lang/en_us.json"));
                assertNull(z.getEntry("font/glyph_C0.png"), "a dialog picture must not replace real letters");
            }
        }
    }

    private static JsonObject json(java.util.zip.ZipFile z, String name) throws Exception {
        assertNotNull(z.getEntry(name), name);
        return JsonParser.parseString(new String(z.getInputStream(z.getEntry(name)).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** KZ_DIALOG_SRC = packs (';' between them), KZ_RUST_DLG = folder dialog_import_report wrote for the same packs. */
    @Test
    @EnabledIfEnvironmentVariable(named = "KZ_RUST_DLG", matches = ".+")
    void dialogPicturesSameAsTheDesktopApp() throws Exception {
        List<Path> packs = new ArrayList<>();
        for (String s : System.getenv("KZ_DIALOG_SRC").split(";")) packs.add(Path.of(s));
        Path rust = Path.of(System.getenv("KZ_RUST_DLG"));
        try (PackAssetSource src = new PackAssetSource()) {
            for (Path p : packs) { if (Files.isDirectory(p)) src.addDirectory(p); else src.addZip(p); }
            DatapackIndex ix = DatapackIndex.build(packs, src, DatapackIndex.customItemIds(src));
            Map<String, byte[]> zip = new LinkedHashMap<>();
            int n = kz.kaizerconverter.j2b.DialogFontConverter.convert(src, ix.namedIds(), zip);
            assertEquals(JsonParser.parseString(Files.readString(rust.resolve("kaizer_dialogs.json"))),
                    JsonParser.parseString(new String(zip.get("kaizer_dialogs.json"), StandardCharsets.UTF_8)));
            for (int i = 0; i < n; i++) {
                String f = "textures/kz_dlg/d" + i + ".png";
                BufferedImage a = ImageIO.read(rust.resolve(f).toFile()), c = ImageIO.read(new java.io.ByteArrayInputStream(zip.get(f)));
                assertEquals(a.getWidth() + "x" + a.getHeight(), c.getWidth() + "x" + c.getHeight(), f);
                for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
                    int p = a.getRGB(x, y), q = c.getRGB(x, y);
                    if ((p >>> 24) != 0 || (q >>> 24) != 0) assertEquals(p, q, f + " " + x + "," + y);
                }
            }
            System.out.println("[parity] " + n + " dialog pictures and the manifest identical to the desktop app");
        }
    }

    /** Real pack: KZ_DATAPACK = the zip, KZ_RUST_JSON = what datapack_index_report wrote for the same zip. */
    @Test
    @EnabledIfEnvironmentVariable(named = "KZ_RUST_JSON", matches = ".+")
    void sameResultAsTheDesktopApp() throws Exception {
        Path pack = Path.of(System.getenv("KZ_DATAPACK"));
        JsonObject rust = JsonParser.parseString(Files.readString(Path.of(System.getenv("KZ_RUST_JSON")))).getAsJsonObject();
        try (PackAssetSource src = new PackAssetSource()) {
            src.addZip(pack);
            Set<String> ids = DatapackIndex.customItemIds(src);
            DatapackIndex ix = DatapackIndex.build(List.of(pack), src, ids);
            int n = 0;
            for (String id : ids) {
                DatapackIndex.Item it = ix.get(id);
                assertEquals(rust.has(id), it != null, id);
                if (it == null) continue;
                JsonObject r = rust.getAsJsonObject(id);
                List<String> want = new ArrayList<>();
                r.getAsJsonArray("bases").forEach(x -> want.add(x.getAsString()));
                assertEquals(want, it.bases, id);
                assertEquals(r.get("name").isJsonNull() ? null : r.get("name").getAsString(), it.name, id);
                assertEquals(r.get("display").getAsBoolean(), it.displayOnly, id);
                n++;
            }
            System.out.println("[parity] " + n + " of " + ids.size() + " item models identical to the desktop app");
        }
    }
}
