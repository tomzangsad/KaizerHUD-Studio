package kz.kaizerconverter.j2b;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kz.kaizerconverter.pack.PackAssetSource;
import kz.kaizerconverter.util.ReportWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** The report must say what went wrong and where, without the rest of the pack paying for it. */
final class ReportContentTest {

    private static byte[] b(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static byte[] png(BufferedImage im) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ImageIO.write(im, "png", o);
        return o.toByteArray();
    }

    private static Path pack(Path dir, Map<String, byte[]> files) throws Exception {
        Path zip = dir.resolve("pack.zip");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return zip;
    }

    private static void item(Map<String, byte[]> f, String id, String model) {
        f.put("assets/ex/items/" + id + ".json", b("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"ex:item/" + id + "\"}}"));
        if (model != null) f.put("assets/ex/models/item/" + id + ".json", b(model));
    }

    @Test
    void oneBrokenItemIsNamedAndTheOthersAreConverted(@TempDir Path temp) throws Exception {
        Map<String, byte[]> f = new LinkedHashMap<>();
        String flat = "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"ex:item/%s\"}}";
        item(f, "good", flat.formatted("good"));
        item(f, "zlast", flat.formatted("good"));
        item(f, "no_picture", flat.formatted("lost"));
        item(f, "no_model", null);
        item(f, "typo", "{\"parent\": \"minecraft:item/generated\" \"textures\":{}}");
        // a number where a list belongs
        item(f, "broken", "{\"textures\":{\"0\":\"ex:item/good\"},\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"faces\":{\"north\":{\"uv\":[0,0,16,16],\"texture\":\"#0\"}}},"
                + "{\"from\":[0,0,0],\"to\":[4,4,4],\"rotation\":{\"origin\":7,\"axis\":\"y\",\"angle\":\"much\"},\"faces\":{\"north\":{\"uv\":[0,0,4,4],\"texture\":\"#0\"}}}]}");
        f.put("assets/ex/textures/item/good.png", png(new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB)));

        ReportWriter report = new ReportWriter("t");
        try (PackAssetSource assets = new PackAssetSource()) {
            assets.addZip(pack(temp, f));
            J2BPackBuilder.BuildSummary sum = new J2BPackBuilder(assets, 32).build(temp.resolve("out"), 1, List.of(), List.of(), report);
            String r = report.render();
            assertEquals(2, sum.items2D(), r);
            assertTrue(Files.isRegularFile(sum.mcpackPath()));
            assertTrue(r.contains("ex:no_picture - no file assets/ex/textures/item/lost.png"), r);
            assertTrue(r.contains("ex:no_model - no file assets/ex/models/item/no_model.json"), r);
            assertTrue(r.contains("ex:typo - broken JSON assets/ex/models/item/typo.json"), r);
            assertTrue(r.contains("Broken file in the Java pack, not used: assets/ex/models/item/typo.json (not valid JSON"), r);
            assertTrue(r.contains("Left out (Items, ex:broken): "), r);
            assertTrue(r.contains("at kz.kaizerconverter."), r);
            assertTrue(r.contains("DONE, but 1 thing(s) broke"), r);
            assertTrue(r.contains("nothing missing."), r);
        }
    }

    @Test
    void packCheckFindsWhatAPlayerWouldMiss() throws Exception {
        Map<String, byte[]> pack = new LinkedHashMap<>();
        byte[] sheet = png(new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB));
        pack.put("textures/zicons/a.png", sheet);
        pack.put("textures/item_texture.json", b("{\"texture_data\":{\"a\":{\"textures\":\"textures/zicons/a\"},\"b\":{\"textures\":[\"textures/zicons/gone\"]},\"v\":{\"textures\":\"textures/items/apple\"}}}"));
        pack.put("attachables/a.json", b("{\"minecraft:attachable\":{\"description\":{\"textures\":{\"default\":\"textures/zicons/a\",\"enchanted\":\"textures/misc/enchanted_item_glint\"},"
                + "\"geometry\":{\"default\":\"geometry.kaizer_j2b.here\",\"x\":\"geometry.kaizer_j2b.gone\"},\"render_controllers\":[{\"controller.render.kaizer_gone\":\"q.x\"}]}}}"));
        pack.put("models/entity/a.geo.json", b("{\"minecraft:geometry\":[{\"description\":{\"identifier\": \"geometry.kaizer_j2b.here\"}}]}"));
        pack.put("font/glyph_00.png", sheet);
        pack.put("font/glyph_E0.png", sheet);
        pack.put("font/glyph_14.png", sheet);
        pack.put("bedrockhex.json", b("{\"pagesUsed\":[\"14\"]}"));
        JsonObject items = JsonParser.parseString("{\"minecraft:paper\":[{\"bedrock_options\":{\"icons\":{\"default\":\"a\"}}},{\"bedrock_options\":{\"icons\":{\"default\":\"nope\"}}}]}").getAsJsonObject();
        ReportWriter report = new ReportWriter("t");
        assertEquals(5, PackCheck.run(pack, items, report));
        String r = report.render();
        for (String s : List.of("1 picture(s) are used but not in the Bedrock pack: textures/zicons/gone\n", ": geometry.kaizer_j2b.gone\n", ": controller.render.kaizer_gone\n",
                "1 item(s) have no icon in the Bedrock pack: nope\n", "replace letters of a language, text can disappear on Bedrock: font/glyph_00.png\n")) assertTrue(r.contains(s), s + r);
        assertEquals(1, r.split("fault of the converter", -1).length - 1, "the same advice once");
    }

    /** ItemsAdder 5 puts all menu pictures of one size into one sheet; the lower piece belongs to the player's slots. */
    @Test
    void menusInOneSheetAndTheirPositionLetters(@TempDir Path temp) throws Exception {
        BufferedImage sheet = new BufferedImage(416, 256, BufferedImage.TYPE_INT_ARGB), grid = new BufferedImage(162, 76, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(Color.DARK_GRAY);
        g.fillRect(14, 19, 180, 232);
        g.setColor(Color.RED);
        g.fillRect(208 + 14, 19, 180, 232);
        g.dispose();
        g = grid.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 162, 76);
        g.dispose();
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("assets/ex/textures/atlas.png", png(sheet));
        f.put("assets/ex/textures/grid.png", png(grid));
        f.put("assets/ex/textures/dot.png", png(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB)));
        f.put("assets/ex/textures/rail.png", png(grid));
        f.put("assets/minecraft/font/default.json", b("{\"providers\":[{\"type\":\"bitmap\",\"file\":\"ex:grid.png\",\"height\":76,\"ascent\":-125,\"chars\":[\"\uE212\"]},"
                + "{\"type\":\"bitmap\",\"file\":\"ex:atlas.png\",\"height\":256,\"ascent\":36,\"chars\":[\"\uE20D\uE20E\"]},"
                + "{\"type\":\"bitmap\",\"file\":\"ex:rail.png\",\"height\":11,\"ascent\":-113,\"chars\":[\"\uE20F\"]},"
                + "{\"type\":\"bitmap\",\"file\":\"ex:dot.png\",\"height\":-3,\"ascent\":-32768,\"chars\":[\"\uF801\"]},"
                + "{\"type\":\"space\",\"advances\":{\"\uF802\":-8,\" \":4}}]}"));
        Path plugins = temp.resolve("plugins"), cache = plugins.resolve("ItemsAdder").resolve("storage");
        Files.createDirectories(cache);
        Files.writeString(cache.resolve("font_images_unicode_cache.yml"), "'_iainternal:panel': \"\uE20E\"\n");

        Map<String, byte[]> out = new LinkedHashMap<>();
        Set<Integer> shown = new HashSet<>();
        try (PackAssetSource assets = new PackAssetSource()) {
            assets.addZip(pack(temp, f));
            assertEquals(3, ChestGuiConverter.convert(assets, plugins, Set.of(), shown, out, null));
            EmojiFontConverter.convert(assets, Set.of(), Set.of(), shown, out, null);
        }
        assertEquals(Set.of(0xE20D, 0xE20E, 0xE212), shown);
        JsonObject screen = JsonParser.parseString(new String(out.get("ui/chest_screen.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        BufferedImage panel = ImageIO.read(new ByteArrayInputStream(out.get("textures/zgui/chest_gui/kz_gui_panel.png")));
        assertEquals("208x256", panel.getWidth() + "x" + panel.getHeight());
        assertEquals(Color.RED.getRGB(), panel.getRGB(100, 100), "the second picture of the sheet");
        String large = screen.get("large_chest_panel").toString();
        assertTrue(large.indexOf("kz_gui_panel@") > 0 && large.indexOf("kz_gui_grid@") > large.indexOf("kz_gui_panel@"), "the player's slots lie on the panel");
        // 220 high window: the first slot of the player is at y 140, with a 1 px frame around it
        assertEquals("[0,67]", screen.getAsJsonObject("kz_gui_grid").get("offset").toString());

        JsonObject icons = JsonParser.parseString(new String(out.get("kaizer_icons.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("[[" + 0xF801 + "," + 0xF802 + "]]", icons.get("drop").toString());
        assertEquals("[[" + 0xE20F + "," + 0xE20F + "]]", icons.get("dropInMenus").toString());
    }
}
