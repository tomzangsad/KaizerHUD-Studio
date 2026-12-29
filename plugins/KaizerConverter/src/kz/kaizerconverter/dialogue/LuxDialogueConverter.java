package kz.kaizerconverter.dialogue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kz.kaizerconverter.util.PackVersion;
import kz.kaizerconverter.util.ReportWriter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Phase 3 — Zero-PC Auto-Converter for {@code LuxDialogues}:
 * <ol>
 *   <li>Scans {@code plugins/LuxDialogues/Dialogues/*.yml} and converts every dialogue into
 *       KaizerCore-native {@code plugins/KaizerCore/dialogues/<id>.yml}.</li>
 *   <li>Builds {@code KaizerDialogue_kzdlg.mcpack} from the layout Dialogue Studio exports
 *       ({@code dialogue_base.zip}, dumped by the app's {@code write_converter_dialogue_base}): it always holds
 *       the built-in Studio themes, and each LuxDialogues look gets a skin slot (index 60 + slot), so
 *       dialogues made in the Studio keep their pictures next to the converted ones.</li>
 * </ol>
 */
public final class LuxDialogueConverter {

    public record ConvertSummary(int dialoguesConverted, int pagesConverted, int themesPacked, Path mcpackPath, List<Path> yamlFiles) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Pattern BARE_HEX = Pattern.compile("(?<!&)#([0-9a-fA-F]{6})");

    /** Skin slots of the shared dialogue layout, as in the app's dialogue.rs (SKIN_SLOTS, SKIN_INDEX_BASE). */
    private static final int SKIN_SLOTS = 32;
    private static final int SKIN_INDEX_BASE = 60;
    private static final int BUILTIN_THEMES = 6;
    private static final String SKIN_ROOT = "textures/kzdlg/skins/";
    /** Skins written here live in a folder of their own, so a later run knows which ones to replace. */
    private static final String LUX_SKINS = SKIN_ROOT + "luxdialogues/";
    private static final String[] HUD_PARTS = {"bg", "pf", "np", "av", "free", "pre"};
    private static final String[] FORM_PARTS = {"bg", "pf", "np", "abox", "av", "hand", "free", "btn"};

    private LuxDialogueConverter() {}

    public static ConvertSummary convert(
            Path luxDir,
            Path kaizerCoreDialoguesDir,
            Path outputDir,
            int patchVersion,
            ReportWriter report
    ) throws IOException {
        return convert(luxDir, kaizerCoreDialoguesDir, outputDir, patchVersion, null, List.of(), report);
    }

    /**
     * @param liveDialogues  the server's KaizerCore dialogues folder (may be null): its Studio dialogues keep their skin slots
     * @param existingPacks  dialogue packs already installed: pictures of Studio dialogues in them are kept
     */
    public static ConvertSummary convert(
            Path luxDir,
            Path kaizerCoreDialoguesDir,
            Path outputDir,
            int patchVersion,
            Path liveDialogues,
            List<Path> existingPacks,
            ReportWriter report
    ) throws IOException {
        Path dlgFolder = resolveCaseInsensitiveDir(luxDir, "Dialogues");
        if (dlgFolder == null || !Files.isDirectory(dlgFolder)) {
            return new ConvertSummary(0, 0, 0, null, List.of());
        }
        Files.createDirectories(kaizerCoreDialoguesDir);
        Files.createDirectories(outputDir);

        List<Path> ymlSources;
        try (Stream<Path> s = Files.list(dlgFolder)) {
            ymlSources = s.filter(p -> Files.isRegularFile(p)
                    && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                    .sorted()
                    .toList();
        }

        LuxImages images = LuxImages.of(luxDir);
        Set<String> luxIds = new HashSet<>();
        for (Path p : ymlSources) {
            String n = p.getFileName().toString();
            luxIds.add(sanitizeId(n.substring(0, n.length() - 4)));
        }
        TreeMap<Integer, StudioSkin> studioSkins = readStudioSkins(existingPacks);
        Set<Integer> taken = new HashSet<>(studioSkins.keySet());
        taken.addAll(slotsInUse(liveDialogues, luxIds));

        List<Path> writtenYamls = new ArrayList<>();
        Map<String, ThemeImages> themes = new LinkedHashMap<>();
        int totalPages = 0;

        for (Path src : ymlSources) {
            String rawName = src.getFileName().toString();
            String id = sanitizeId(rawName.substring(0, rawName.length() - 4));
            if (id.isEmpty()) continue;

            YamlConfiguration in = YamlConfiguration.loadConfiguration(src.toFile());
            ConfigurationSection pagesSec = in.getConfigurationSection("Pages");
            if (pagesSec == null) pagesSec = in.getConfigurationSection("pages");
            if (pagesSec == null || pagesSec.getKeys(false).isEmpty()) continue;

            String themeName = sanitizeId(in.getString("Images.dialogue-background", id));
            if (themeName.isEmpty()) themeName = id;
            ThemeImages look = themes.get(themeName);
            if (look == null) {
                int slot = freeSlot(themeName, taken);
                if (slot < 0) {
                    report.warn("LuxDialogues: no free Bedrock picture slot for \"" + themeName
                            + "\" (" + SKIN_SLOTS + " in use), " + id + " uses a built-in look");
                }
                look = ThemeImages.of(themeName, slot, in);
                themes.put(themeName, look);
            }
            // the look on Java, and the avatar on both, is one of the built-in Studio themes
            int themeIdx = new ArrayList<>(themes.keySet()).indexOf(themeName) % BUILTIN_THEMES;

            YamlConfiguration out = new YamlConfiguration();
            out.set("id", id);
            out.set("namespace", "kzdlg");
            out.set("theme", themeName);
            out.set("theme-index", themeIdx);
            out.set("speaker", in.getString("Character.name", prettify(id)));
            out.set("avatar", themeName);
            out.set("bedrock-theme-index", look.slot() < 0 ? themeIdx : SKIN_INDEX_BASE + look.slot());
            out.set("bedrock-avatar-index", themeIdx);

            // Settings
            out.set("settings.typing-speed", Math.max(1, in.getInt("Settings.typing-speed", 1)));
            out.set("settings.range", in.getDouble("Settings.range", 4.0));
            String eff = in.getString("Settings.effect", "Slowness").toLowerCase(Locale.ROOT);
            out.set("settings.effect", eff.contains("freeze") ? "freeze" : (eff.contains("none") ? "none" : "slowness"));
            out.set("settings.answer-numbers", in.getBoolean("Settings.answer-numbers", true));
            out.set("settings.prevent-exit", in.getBoolean("Settings.prevent-exit", false));
            out.set("settings.prevent-skip", in.getBoolean("Settings.prevent-skip", false));
            out.set("settings.character-name", in.getBoolean("Settings.character-name", true));
            out.set("settings.character-image", in.getBoolean("Settings.character-image", true));
            out.set("settings.background-fog", in.getBoolean("Settings.background-fog", true));
            out.set("settings.bedrock-mode", "hybrid");

            // Sounds
            out.set("sounds.typing", convertSound(in.getConfigurationSection("Sounds.typing"), "block.note_block.hat;0.45;1.5"));
            out.set("sounds.selection", convertSound(in.getConfigurationSection("Sounds.selection"), "ui.button.click;0.6;1.3"));
            out.set("sounds.confirm", "entity.experience_orb.pickup;0.7;1.2");

            // Colors
            out.set("colors.name", in.getString("Colors.name", "#ffea9f"));
            out.set("colors.dialogue", in.getString("Colors.dialogue", "#fff5d6"));
            out.set("colors.answer", in.getString("Colors.answer", "#fff5d6"));
            out.set("colors.selected", in.getString("Colors.selected", "#f5c542"));

            // Pages
            for (String pageId : pagesSec.getKeys(false)) {
                ConfigurationSection ps = pagesSec.getConfigurationSection(pageId);
                if (ps == null) continue;
                String base = "pages." + pageId;
                List<String> lines = new ArrayList<>();
                for (String l : ps.getStringList("lines")) lines.add(convertColors(l));
                out.set(base + ".lines", lines);

                String gotoPage = ps.getString("goto", "");
                if (gotoPage != null && !gotoPage.isBlank()) out.set(base + ".goto", gotoPage.trim());

                List<String> preActs = convertActions(ps.getConfigurationSection("pre-actions"));
                if (!preActs.isEmpty()) out.set(base + ".pre-actions", preActs);
                List<String> postActs = convertActions(ps.getConfigurationSection("post-actions"));
                if (!postActs.isEmpty()) out.set(base + ".post-actions", postActs);
                List<String> exitActs = convertActions(ps.getConfigurationSection("exit-actions"));
                if (!exitActs.isEmpty()) out.set(base + ".exit-actions", exitActs);

                ConfigurationSection ansSec = ps.getConfigurationSection("answers");
                if (ansSec != null) {
                    for (String aKey : ansSec.getKeys(false)) {
                        ConfigurationSection as = ansSec.getConfigurationSection(aKey);
                        if (as == null) continue;
                        String ab = base + ".answers." + aKey;
                        out.set(ab + ".text", convertColors(as.getString("text", "Continue")));
                        String aGoto = as.getString("goto", "");
                        if (aGoto != null && !aGoto.isBlank()) out.set(ab + ".goto", aGoto.trim());
                        String cond = as.getString("condition", "");
                        if (cond != null && !cond.isBlank()) out.set(ab + ".condition", cond.trim());
                        List<String> reply = new ArrayList<>();
                        for (String r : as.getStringList("reply")) reply.add(convertColors(r));
                        if (!reply.isEmpty()) out.set(ab + ".reply", reply);
                        if (as.isConfigurationSection("sound")) {
                            out.set(ab + ".sound", convertSound(as.getConfigurationSection("sound"), "ui.button.click;0.6;1.3"));
                        }
                        List<String> aActs = convertActions(as.getConfigurationSection("actions"));
                        if (!aActs.isEmpty()) out.set(ab + ".actions", aActs);
                    }
                }
                totalPages++;
            }

            Path dstYaml = kaizerCoreDialoguesDir.resolve(id + ".yml");
            out.save(dstYaml.toFile());
            writtenYamls.add(dstYaml);
        }

        if (writtenYamls.isEmpty()) {
            return new ConvertSummary(0, 0, 0, null, List.of());
        }

        Path mcpack = outputDir.resolve("KaizerDialogue_kzdlg.mcpack");
        buildBedrockDialoguePack(mcpack, themes.values(), images, studioSkins, patchVersion);

        report.info("LuxDialogues converted: " + writtenYamls.size() + " dialogue(s), " + totalPages
                + " page(s), " + themes.size() + " theme(s)"
                + (studioSkins.isEmpty() ? "" : ", " + studioSkins.size() + " Dialogue Studio skin(s) kept")
                + " -> " + mcpack.getFileName());
        return new ConvertSummary(writtenYamls.size(), totalPages, themes.size(), mcpack, writtenYamls);
    }

    /** One LuxDialogues look: its picture names and tints, and the Bedrock skin slot it got (-1 = none free). */
    private record ThemeImages(
            String name, int slot, Map<String, String> images, Map<String, Integer> tints
    ) {
        static ThemeImages of(String name, int slot, YamlConfiguration in) {
            Map<String, String> images = new LinkedHashMap<>();
            Map<String, Integer> tints = new LinkedHashMap<>();
            for (String k : List.of("dialogue-background", "answer-background", "character-background", "arrow",
                    "name-start", "name-mid", "name-end")) {
                images.put(k, in.getString("Images." + k, ""));
                String color = k.startsWith("name-") ? "name-background" : k;
                tints.put(k, parseColor(in.getString("Colors." + color), 0xFFFFFF));
            }
            tints.put("accent", parseColor(in.getString("Colors.name"), 0xF5C542));
            tints.put("panel", parseColor(in.getString("Colors.dialogue-background"), 0x1B2436));
            return new ThemeImages(name, slot, images, tints);
        }

        String tex(String part) {
            return LUX_SKINS + name + "/" + part;
        }
    }

    /** A dialogue made in Dialogue Studio with its own pictures, found in an installed dialogue pack. */
    private record StudioSkin(Map<String, JsonObject> hud, Map<String, JsonObject> form, Map<String, byte[]> pictures) {}

    /** The pictures of LuxDialogues by the names its dialogues use. */
    private record LuxImages(Path packImages, YamlConfiguration names, Path output) {
        static LuxImages of(Path luxDir) {
            Path dir = resolveCaseInsensitiveDir(resolveCaseInsensitiveDir(luxDir, "Pack"), "Images");
            YamlConfiguration names = new YamlConfiguration();
            if (dir != null && Files.isRegularFile(dir.resolve("images.yml"))) {
                names = YamlConfiguration.loadConfiguration(dir.resolve("images.yml").toFile());
            }
            Path out = resolveCaseInsensitiveDir(luxDir, "Output");
            Path tex = out == null ? null : out.resolve("assets").resolve("luxdialogues").resolve("textures");
            return new LuxImages(dir, names, tex != null && Files.isDirectory(tex) ? tex : null);
        }

        BufferedImage find(String name) {
            if (name == null || name.isBlank()) return null;
            // images.yml says which file a name stands for ("kingdom-dialogue" -> kingdom_dialogue.png)
            String file = names.getString("Images." + name.trim() + ".file", "");
            if (packImages != null && file != null && !file.isBlank()) {
                Path p = packImages.resolve(file.trim()).normalize();
                if (p.startsWith(packImages.normalize()) && Files.isRegularFile(p)) return read(p);
            }
            String clean = sanitizeId(name.trim().replaceAll("(?i)\\.png$", ""));
            for (Path root : new Path[]{packImages, output}) {
                if (root == null) continue;
                try (Stream<Path> s = Files.walk(root)) {
                    for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                        String fn = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        if (fn.endsWith(".png") && sanitizeId(fn.substring(0, fn.length() - 4)).equals(clean)) return read(p);
                    }
                } catch (IOException ignored) {}
            }
            return null;
        }

        private static BufferedImage read(Path p) {
            try {
                return ImageIO.read(p.toFile());
            } catch (IOException e) {
                return null;
            }
        }
    }

    /** The slot the app would pick from the name, else the next free one; -1 when all are used. */
    private static int freeSlot(String name, Set<Integer> taken) {
        int start = Math.floorMod(name.hashCode(), SKIN_SLOTS);
        for (int i = 0; i < SKIN_SLOTS; i++) {
            int s = (start + i) % SKIN_SLOTS;
            if (taken.add(s)) return s;
        }
        return -1;
    }

    /** Slots of the server's own dialogues; those converted from LuxDialogues are written again anyway. */
    private static Set<Integer> slotsInUse(Path dialogues, Set<String> luxIds) {
        Set<Integer> used = new HashSet<>();
        if (dialogues == null || !Files.isDirectory(dialogues)) return used;
        try (Stream<Path> s = Files.list(dialogues)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                String n = p.getFileName().toString();
                if (!n.toLowerCase(Locale.ROOT).endsWith(".yml") || luxIds.contains(sanitizeId(n.substring(0, n.length() - 4)))) continue;
                YamlConfiguration y = YamlConfiguration.loadConfiguration(p.toFile());
                for (String k : List.of("bedrock-theme-index", "bedrock-avatar-index")) {
                    int slot = y.getInt(k, 0) - SKIN_INDEX_BASE;
                    if (slot >= 0 && slot < SKIN_SLOTS) used.add(slot);
                }
            }
        } catch (IOException ignored) {}
        return used;
    }

    /** Skins of Dialogue Studio in the installed packs, by slot: a Studio export has the same file name as ours. */
    private static TreeMap<Integer, StudioSkin> readStudioSkins(List<Path> packs) {
        TreeMap<Integer, StudioSkin> out = new TreeMap<>();
        for (Path pack : packs) {
            if (!Files.isRegularFile(pack)) continue;
            try (ZipFile zf = new ZipFile(pack.toFile())) {
                ZipEntry he = zf.getEntry("ui/hud_screen.json"), fe = zf.getEntry("ui/server_form.json");
                if (he == null || fe == null) continue;
                JsonObject hud = parse(zf.getInputStream(he).readAllBytes()), form = parse(zf.getInputStream(fe).readAllBytes());
                for (int s = 0; s < SKIN_SLOTS; s++) {
                    if (out.containsKey(s)) continue;
                    Map<String, JsonObject> h = filled(hud, "kzdlg_hud_skin_", HUD_PARTS, s);
                    Map<String, JsonObject> f = filled(form, "kzdlg_sf_skin_", FORM_PARTS, s);
                    String text = h.values() + " " + f.values();
                    int at = text.indexOf(SKIN_ROOT);
                    if (at < 0 || text.contains(LUX_SKINS)) continue;
                    String dir = text.substring(at, text.indexOf('/', at + SKIN_ROOT.length()) + 1);
                    Map<String, byte[]> pics = new LinkedHashMap<>();
                    for (ZipEntry e : zf.stream().toList()) {
                        if (!e.isDirectory() && e.getName().startsWith(dir)) pics.put(e.getName(), zf.getInputStream(e).readAllBytes());
                    }
                    out.put(s, new StudioSkin(h, f, pics));
                }
            } catch (IOException | RuntimeException ignored) {
                // not a dialogue pack we can read: nothing to keep
            }
        }
        return out;
    }

    private static Map<String, JsonObject> filled(JsonObject ui, String prefix, String[] parts, int slot) {
        Map<String, JsonObject> out = new LinkedHashMap<>();
        for (String part : parts) {
            String key = prefix + part + "_" + slot;
            if (ui.has(key) && ui.getAsJsonObject(key).has("controls")) out.put(key, ui.getAsJsonObject(key));
        }
        return out;
    }

    private static JsonObject parse(byte[] json) {
        return JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static void buildBedrockDialoguePack(
            Path outMcpack,
            Iterable<ThemeImages> themes,
            LuxImages images,
            Map<Integer, StudioSkin> studioSkins,
            int patchVersion
    ) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("manifest.json", buildManifest(patchVersion).getBytes(StandardCharsets.UTF_8));
        try (InputStream in = LuxDialogueConverter.class.getResourceAsStream("/dialogue_base.zip")) {
            if (in == null) throw new IOException("dialogue_base.zip is missing from the plugin jar");
            ZipInputStream zis = new ZipInputStream(in);
            for (ZipEntry e = zis.getNextEntry(); e != null; e = zis.getNextEntry()) files.put(e.getName(), zis.readAllBytes());
        }
        JsonObject hud = parse(files.get("ui/hud_screen.json"));
        JsonObject form = parse(files.get("ui/server_form.json"));
        SlotSample hudSample = SlotSample.take(hud, "kzdlg_hud_skin_", HUD_PARTS);
        SlotSample formSample = SlotSample.take(form, "kzdlg_sf_skin_", FORM_PARTS);

        for (StudioSkin s : studioSkins.values()) {
            s.hud().forEach(hud::add);
            s.form().forEach(form::add);
            files.putAll(s.pictures());
        }
        for (ThemeImages t : themes) {
            if (t.slot() < 0) continue;
            hudSample.fill(hud, t);
            formSample.fill(form, t);
            addPictures(files, t, images);
        }
        files.put("ui/hud_screen.json", GSON.toJson(hud).getBytes(StandardCharsets.UTF_8));
        files.put("ui/server_form.json", GSON.toJson(form).getBytes(StandardCharsets.UTF_8));

        Path tmp = outMcpack.resolveSibling(outMcpack.getFileName() + ".tmp");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tmp))) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
        Files.move(tmp, outMcpack, StandardCopyOption.REPLACE_EXISTING);
    }

    /** How a filled skin slot looks: slot 0 of the base layout holds the app's sample skin {@code kzslot0}. */
    private record SlotSample(String prefix, Map<String, String> parts) {
        static SlotSample take(JsonObject ui, String prefix, String[] names) {
            Map<String, String> parts = new LinkedHashMap<>();
            for (String n : names) {
                String key = prefix + n + "_0";
                if (!ui.has(key) || !ui.getAsJsonObject(key).has("controls")) continue;
                parts.put(n, GSON.toJson(ui.get(key)));
                ui.add(key, ui.get(prefix + n + "_1").deepCopy());
            }
            return new SlotSample(prefix, parts);
        }

        void fill(JsonObject ui, ThemeImages t) {
            parts.forEach((n, json) -> ui.add(prefix + n + "_" + t.slot(), JsonParser.parseString(json
                    .replace(SKIN_ROOT + "kzslot0/", LUX_SKINS + t.name() + "/")
                    .replace("kzdlg|" + SKIN_INDEX_BASE, "kzdlg|" + (SKIN_INDEX_BASE + t.slot())))));
        }
    }

    /** The look's pictures, tinted as LuxDialogues tints them; a missing one is drawn from the look's colours. */
    private static void addPictures(Map<String, byte[]> files, ThemeImages t, LuxImages images) throws IOException {
        int accent = t.tints().get("accent"), panel = t.tints().get("panel");
        BufferedImage bg = tinted(t, images, "dialogue-background");
        files.put(t.tex("dialogue_bg") + ".png", bg != null ? png(bg) : synthPanelPng(224, 68, panel, accent));
        BufferedImage frame = tinted(t, images, "character-background");
        files.put(t.tex("portrait_frame") + ".png", frame != null ? png(frame) : synthPanelPng(36, 36, panel, accent));
        BufferedImage answers = tinted(t, images, "answer-background");
        files.put(t.tex("answer_box") + ".png", answers != null ? png(answers) : synthPanelPng(166, 54, panel, accent));
        BufferedImage name = nameplate(tinted(t, images, "name-start"), tinted(t, images, "name-mid"), tinted(t, images, "name-end"));
        files.put(t.tex("nameplate") + ".png", name != null ? png(name) : synthPanelPng(92, 16, panel, accent));
        BufferedImage hand = tinted(t, images, "arrow");
        files.put(t.tex("pointer_hand") + ".png", hand != null ? png(hand) : files.get("textures/kzdlg/royal_kingdom/pointer_hand.png"));
    }

    /** LuxDialogues repeats the middle piece as wide as the name; the Bedrock nameplate has one width. */
    private static BufferedImage nameplate(BufferedImage start, BufferedImage mid, BufferedImage end) {
        if (start == null || mid == null || end == null) return null;
        int w = Math.max(92, start.getWidth() + end.getWidth() + 1);
        BufferedImage img = new BufferedImage(w, mid.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(start, 0, 0, null);
        g.drawImage(mid, start.getWidth(), 0, w - start.getWidth() - end.getWidth(), mid.getHeight(), null);
        g.drawImage(end, w - end.getWidth(), 0, null);
        g.dispose();
        return img;
    }

    private static BufferedImage tinted(ThemeImages t, LuxImages images, String key) {
        BufferedImage src = images.find(t.images().get(key));
        if (src == null) return null;
        int c = t.tints().get(key);
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int p = src.getRGB(x, y);
                out.setRGB(x, y, (p & 0xFF000000)
                        | ((p >> 16 & 255) * (c >> 16 & 255) / 255) << 16
                        | ((p >> 8 & 255) * (c >> 8 & 255) / 255) << 8
                        | (p & 255) * (c & 255) / 255);
            }
        }
        return out;
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "PNG", bos);
        return bos.toByteArray();
    }

    private static byte[] synthPanelPng(int w, int h, int bgRgb, int borderRgb) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        Color top = new Color((bgRgb >> 16) & 255, (bgRgb >> 8) & 255, bgRgb & 255, 232);
        Color bot = new Color(Math.max(0, top.getRed() - 16), Math.max(0, top.getGreen() - 16), Math.max(0, top.getBlue() - 16), 240);
        g.setPaint(new GradientPaint(0, 0, top, 0, h, bot));
        g.fillRoundRect(1, 1, w - 2, h - 2, 8, 8);
        g.setColor(new Color((borderRgb >> 16) & 255, (borderRgb >> 8) & 255, borderRgb & 255, 220));
        g.drawRoundRect(1, 1, w - 3, h - 3, 8, 8);
        g.dispose();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "PNG", bos);
        return bos.toByteArray();
    }

    private static String buildManifest(int patchVersion) {
        UUID hUuid = UUID.nameUUIDFromBytes("KaizerConverter:Dialogue:Header".getBytes(StandardCharsets.UTF_8));
        UUID mUuid = UUID.nameUUIDFromBytes("KaizerConverter:Dialogue:Module".getBytes(StandardCharsets.UTF_8));
        JsonObject root = new JsonObject();
        root.addProperty("format_version", 2);
        JsonObject hdr = new JsonObject();
        hdr.addProperty("name", "KaizerConverter Dialogues");
        hdr.addProperty("description", "Auto-converted LuxDialogues pack for KaizerCore Bedrock");
        hdr.addProperty("uuid", hUuid.toString());
        hdr.add("version", PackVersion.json(patchVersion));
        hdr.add("min_engine_version", numArr(1, 20, 0));
        root.add("header", hdr);
        JsonArray mods = new JsonArray();
        JsonObject mod = new JsonObject();
        mod.addProperty("type", "resources");
        mod.addProperty("uuid", mUuid.toString());
        mod.add("version", PackVersion.json(patchVersion));
        mods.add(mod);
        root.add("modules", mods);
        return GSON.toJson(root);
    }

    private static List<String> convertActions(ConfigurationSection sec) {
        List<String> out = new ArrayList<>();
        if (sec == null) return out;
        for (String key : sec.getKeys(false)) {
            List<String> vals = sec.isList(key) ? sec.getStringList(key)
                    : (sec.isString(key) ? List.of(sec.getString(key, "")) : List.of());
            String lo = key.toLowerCase(Locale.ROOT);
            for (String v : vals) {
                if (v == null || v.isBlank()) continue;
                if (lo.contains("console")) out.add("console:" + v.trim());
                else if (lo.contains("player") || lo.contains("command")) out.add("player:" + v.trim());
                else if (lo.contains("message") || lo.contains("chat")) out.add("message:" + convertColors(v.trim()));
                else out.add(v.trim());
            }
        }
        return out;
    }

    private static String convertSound(ConfigurationSection sec, String def) {
        if (sec == null) return def;
        String id = sec.getString("id", "");
        if (id == null || id.isBlank()) return def;
        double vol = sec.getDouble("volume", 1.0);
        double pitch = sec.getDouble("pitch", 1.0);
        return id.trim() + ";" + vol + ";" + pitch;
    }

    private static String convertColors(String s) {
        if (s == null) return "";
        return BARE_HEX.matcher(s).replaceAll("&#$1");
    }

    private static Path resolveCaseInsensitiveDir(Path parent, String name) {
        if (parent == null || !Files.isDirectory(parent)) return null;
        Path direct = parent.resolve(name);
        if (Files.isDirectory(direct)) return direct;
        try (Stream<Path> s = Files.list(parent)) {
            return s.filter(Files::isDirectory)
                    .filter(p -> p.getFileName().toString().equalsIgnoreCase(name))
                    .findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static int parseColor(String hex, int fallback) {
        if (hex == null) return fallback;
        String s = hex.trim().replace("#", "");
        if (s.length() != 6) return fallback;
        try { return Integer.parseInt(s, 16); } catch (NumberFormatException e) { return fallback; }
    }

    private static String sanitizeId(String s) {
        if (s == null) return "";
        return s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_").replaceAll("^_+|_+$", "");
    }

    private static String prettify(String s) {
        String[] parts = s.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.isEmpty() ? "NPC" : sb.toString();
    }

    private static JsonArray numArr(int... vals) {
        JsonArray a = new JsonArray();
        for (int v : vals) a.add(v);
        return a;
    }
}
