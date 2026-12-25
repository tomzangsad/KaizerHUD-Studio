package kz.kaizerconverter.j2b;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kz.kaizerconverter.pack.PackAssetSource;
import kz.kaizerconverter.util.ReportWriter;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Extracts custom Java bitmap emojis, rank badges and UI icons from {@code assets/* /font/*.json} and packs them
 * onto Bedrock {@code font/glyph_XX.png} 16x16 page sheets inside {@code kaizerj2b.mcpack}.
 * <p>
 * Only the private-use pages E0-F8 are written. An icon the Java pack draws on a letter of a language (ItemsAdder
 * goes on with U+4E00.. when E0-F8 is full) moves to a free slot in F000-F7FF, and {@code kaizer_icons.json} tells
 * KaizerCore which character to swap in the text it sends to Bedrock players. Writing the language's own page
 * replaced all its letters, and one such character makes Bedrock draw the whole line from these sheets: with
 * our {@code glyph_00.png}, which had no A-Z, player names in chat disappeared.
 * <p>
 * Rust twin: {@code extract_font_glyphs} in {@code src-tauri/src/j2b/assets.rs}.
 * <p>
 * Runs BEFORE {@link BedrockHexGenerator} so BedrockHex automatically detects and avoids every
 * occupied glyph page with zero collisions!
 */
public final class EmojiFontConverter {

    public record ConvertResult(int glyphsPacked, int pagesWritten) {}

    /**
     * What KaizerCore does to the characters of a text for Bedrock:
     * {@code {"version":1,"remap":[{"from":20017,"to":61440}],"drop":[[63489,63503]],"dropInMenus":[[57871,57873]]}}.
     * {@code drop}: characters that only move the text on Java (Bedrock draws a box). {@code dropInMenus}: pieces of
     * a menu that belong far away from the title, where Bedrock would draw them.
     */
    public static final String ICONS = "kaizer_icons.json";
    /** Free private-use slots for icons on other pages (below CraftEngine's U+F800.. offset characters) */
    private static final int FREE_FROM = 0xF000, FREE_TO = 0xF7FF;
    /** A sheet without any colour is a text font when it has European letters (below this) or many others */
    private static final int EUROPEAN_LETTERS_END = 0x0600, TEXT_FONT_LETTERS = 16;

    private EmojiFontConverter() {}

    public static ConvertResult convert(
            PackAssetSource assets,
            Map<String, byte[]> zipFiles,
            ReportWriter report
    ) {
        return convert(assets, Set.of(), Set.of(), Set.of(), zipFiles, report);
    }

    /**
     * {@code skipFonts}: font ids ({@code ns:path}) that only dialogs use; KaizerCore draws those as pictures.
     * {@code tooltips}: characters KaizerCore looks for in item text; they are never swapped.
     * {@code screens}: characters the pack's screens look for in a title; they are always sent as they are.
     */
    public static ConvertResult convert(
            PackAssetSource assets,
            Set<String> skipFonts,
            Set<Integer> tooltips,
            Set<Integer> screens,
            Map<String, byte[]> zipFiles,
            ReportWriter report
    ) {
        Map<Integer, Map<Integer, BufferedImage>> byPage = new TreeMap<>();
        int glyphCount = 0;
        TreeMap<Integer, BufferedImage> elsewhere = new TreeMap<>();   // icons outside E0-F8, by their Java character
        Set<Integer> taken = new HashSet<>();
        Set<String> large = new java.util.TreeSet<>();
        Set<Integer> invisible = new java.util.TreeSet<>(), drawn = new HashSet<>(), far = new java.util.TreeSet<>();

        Set<String> skipNs = ChestGuiConverter.detectInternalUiFontNamespaces(assets, Set.of());
        for (String p : ChestGuiConverter.listPrioritizedFontJsons(assets, skipNs)) {
            if (skipFonts.contains(ChestGuiConverter.fontId(p))) continue;
            Optional<JsonObject> opt = assets.readJson(p);
            if (opt.isEmpty() || !opt.get().has("providers")) continue;
            // other fonts may reuse normal letters for anything, so only their private characters count
            boolean main = p.equalsIgnoreCase("assets/minecraft/font/default.json");
            java.util.function.IntPredicate counts = cp -> isIconPage(cp) || main && cp > 0x7F && !isBlank(cp);
            JsonArray providers = opt.get().getAsJsonArray("providers");
            for (JsonElement pe : providers) {
                if (!pe.isJsonObject()) continue;
                JsonObject po = pe.getAsJsonObject();
                if (po.has("advances") && po.get("advances").isJsonObject()) {
                    for (String k : po.getAsJsonObject("advances").keySet()) {
                        k.codePoints().forEach(taken::add);
                        k.codePoints().filter(counts).forEach(invisible::add);
                    }
                }
                if (!"bitmap".equals(str(po, "type"))) continue;
                String fileRef = str(po, "file");
                if (fileRef.isEmpty() || isVanillaTextSheet(fileRef)) continue;
                String lowFile = fileRef.toLowerCase(Locale.ROOT);
                if (lowFile.contains("tooltip") || lowFile.contains("betterhud")
                        || lowFile.contains("hud/") || lowFile.contains("kzdlg")) {
                    continue;
                }
                int providerH = po.has("height") && po.get("height").isJsonPrimitive() ? po.get("height").getAsInt() : 8;
                int ascent = po.has("ascent") && po.get("ascent").isJsonPrimitive() ? po.get("ascent").getAsInt() : 7;
                JsonArray chars = po.getAsJsonArray("chars");
                if (chars == null || chars.isEmpty()) continue;
                if (report != null) {
                    int[] cps = chars.asList().stream().flatMapToInt(r -> r.getAsString().codePoints()).filter(cp -> cp != 0).toArray();
                    if (cps.length > 0) {
                        report.detail("Font pictures", ChestGuiConverter.fontId(p) + " " + fileRef + ", height " + providerH + ", ascent " + ascent + ", "
                                + chars.size() + " row(s), " + String.format("%d letter(s) U+%04X..U+%04X", cps.length, cps[0], cps[cps.length - 1])
                                + (java.util.Arrays.stream(cps).anyMatch(screens::contains) ? " -> menu" : providerH <= 0 || ascent <= -1000 ? " -> moves text, left out"
                                : ascent < -20 || providerH >= 48 ? " -> not shown in menus" : " -> icon"));
                    }
                }
                // Packs without a "space" provider move text with an empty picture, or one far below the screen
                if (providerH <= 0 || ascent <= -1000) {
                    for (JsonElement row : chars) row.getAsString().codePoints().filter(counts).forEach(invisible::add);
                    continue;
                }
                if (ascent < -20 || providerH >= 48) {
                    for (JsonElement row : chars) row.getAsString().codePoints().filter(counts).filter(cp -> !screens.contains(cp)).forEach(far::add);
                }
                // Large panels (>= 48px) are Chest GUIs handled by ChestGuiConverter, not inline emojis
                if (providerH >= 48) {
                    for (JsonElement row : chars) row.getAsString().codePoints().forEach(drawn::add);
                    continue;
                }

                String[] nsF = PackAssetSource.splitId(fileRef);
                byte[] bytes = assets.readTextureBytes(fileRef);
                if (bytes == null) {
                    String texPath = "assets/" + nsF[0] + "/textures/" + nsF[1];
                    if (!texPath.endsWith(".png")) texPath += ".png";
                    bytes = assets.readBytes(texPath);
                }
                if (bytes == null) continue;
                BufferedImage sheet;
                try {
                    sheet = ImageIO.read(new ByteArrayInputStream(bytes));
                } catch (IOException e) {
                    continue;
                }
                if (sheet == null || sheet.getWidth() < 2 || sheet.getHeight() < 2) continue;

                int rows = chars.size();
                int cellH = Math.max(1, sheet.getHeight() / rows);
                Set<Integer> letters = new HashSet<>();
                for (JsonElement row : chars) row.getAsString().codePoints().filter(cp -> cp > 0x7F && !isIconPage(cp)).forEach(letters::add);
                // one letter alone is an icon, whatever its colour
                boolean textFont = (letters.size() > TEXT_FONT_LETTERS || cellsOf(chars) > 1 && letters.stream().anyMatch(cp -> cp < EUROPEAN_LETTERS_END))
                        && !hasColour(sheet);
                for (int r = 0; r < rows; r++) {
                    String rowStr = chars.get(r).getAsString();
                    int[] cps = rowStr.codePoints().toArray();
                    if (cps.length == 0) continue;
                    int cellW = Math.max(1, sheet.getWidth() / cps.length);
                    for (int c = 0; c < cps.length; c++) {
                        int cp = cps[c];
                        taken.add(cp);
                        boolean icon = isIconPage(cp);
                        // ASCII and Thai are always text
                        if (!icon && (cp <= 0x7F || cp >> 8 == 0x0E || textFont || tooltips.contains(cp) || screens.contains(cp))) continue;

                        int sx = c * cellW;
                        int sy = r * cellH;
                        int sw = Math.min(cellW, sheet.getWidth() - sx);
                        int sh = Math.min(cellH, sheet.getHeight() - sy);
                        if (sw <= 0 || sh <= 0) continue;

                        BufferedImage cell = sheet.getSubimage(sx, sy, sw, sh);
                        if (isFullyTransparent(cell)) {
                            if (counts.test(cp)) invisible.add(cp);
                            continue;
                        }
                        drawn.add(cp);
                        if (sh > 24 && sh >= providerH * 3) large.add(fileRef + " (" + sh + " px, " + providerH + " on Java)");
                        if (!icon) {
                            // large pictures belong to menus (ChestGuiConverter)
                            if (providerH < 40 && sh < 64 && sw < 120) elsewhere.putIfAbsent(cp, cell);
                            continue;
                        }

                        Map<Integer, BufferedImage> pageMap = byPage.computeIfAbsent(cp >> 8, k -> new LinkedHashMap<>());
                        if (!pageMap.containsKey(cp & 0xFF)) {
                            pageMap.put(cp & 0xFF, cell);
                            glyphCount++;
                        }
                    }
                }
            }
        }

        if (report != null && !large.isEmpty()) {
            report.warn(large.size() + " icon(s) are much larger on Bedrock than on Java: "
                    + String.join(", ", large.stream().limit(5).toList()) + (large.size() > 5 ? ", ..." : ""),
                    "Bedrock draws every pixel of an icon: use a smaller picture (16 px high fits a line of text well).");
        }

        JsonArray remap = new JsonArray();
        int free = FREE_FROM;
        for (Map.Entry<Integer, BufferedImage> e : elsewhere.entrySet()) {
            while (free <= FREE_TO && taken.contains(free)) free++;
            if (free > FREE_TO) {
                if (report != null) report.warn((elsewhere.size() - remap.size()) + " icon(s) left out: no free character for Bedrock.");
                break;
            }
            byPage.computeIfAbsent(free >> 8, k -> new LinkedHashMap<>()).put(free & 0xFF, e.getValue());
            JsonObject swap = new JsonObject();
            swap.addProperty("from", e.getKey());
            swap.addProperty("to", free++);
            remap.add(swap);
            glyphCount++;
        }
        invisible.removeAll(drawn);
        invisible.removeAll(screens);
        invisible.removeAll(elsewhere.keySet());
        if (!remap.isEmpty() || !invisible.isEmpty() || !far.isEmpty()) {
            if (report != null) {
                if (!remap.isEmpty()) report.needs("KaizerCore", "1.1.9", remap.size() + " icon(s) show as letters of another language");
                if (!invisible.isEmpty()) report.needs("KaizerCore", "1.1.9", "Characters that only move text show as boxes");
            }
            JsonObject icons = new JsonObject();
            icons.addProperty("version", 1);
            icons.add("remap", remap);
            icons.add("drop", ranges(invisible));
            icons.add("dropInMenus", ranges(far));
            zipFiles.put(ICONS, icons.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        int pagesWritten = 0;
        for (Map.Entry<Integer, Map<Integer, BufferedImage>> pe : byPage.entrySet()) {
            int page = pe.getKey();
            Map<Integer, BufferedImage> cells = pe.getValue();
            if (cells.isEmpty()) continue;

            // Pick power-of-two cell size matching Desktop J2B (16..128px -> 256..2048px sheet)
            // so wide rank/NPC badges (e.g. 35..95px wide) are never crushed down to 32px!
            int maxDim = 16;
            for (BufferedImage img : cells.values()) {
                maxDim = Math.max(maxDim, Math.max(img.getWidth(), img.getHeight()));
            }
            int cellSize = nextPowerOfTwo(maxDim);
            if (cellSize < 16) cellSize = 16;
            if (cellSize > 128) cellSize = 128;
            int sheetDim = cellSize * 16;

            BufferedImage pageImg = new BufferedImage(sheetDim, sheetDim, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = pageImg.createGraphics();

            for (Map.Entry<Integer, BufferedImage> ce : cells.entrySet()) {
                int local = ce.getKey();
                int dstX = (local & 0x0F) * cellSize;
                int dstY = ((local >> 4) & 0x0F) * cellSize;
                BufferedImage src = ce.getValue();

                // Bedrock draws one sheet pixel as one GUI pixel whatever the sheet size, so an icon keeps its own
                // size (same as Desktop J2B). Filling the cell made a 35x7 rank tag 128x26 next to a wide one.
                // Images larger than a 128px cell are scaled down, Bilinear (avoids dropping pixel columns).
                double scale = Math.min(1.0, Math.min(cellSize / (double) src.getWidth(), cellSize / (double) src.getHeight()));
                g.setRenderingHint(
                        RenderingHints.KEY_INTERPOLATION,
                        scale < 1.0
                                ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                                : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
                );
                int dw = Math.max(1, Math.min(cellSize, (int) Math.round(src.getWidth() * scale)));
                int dh = Math.max(1, Math.min(cellSize, (int) Math.round(src.getHeight() * scale)));
                int ox = dstX + (cellSize - dw) / 2;
                int oy = dstY + (cellSize - dh) / 2;
                g.drawImage(src, ox, oy, dw, dh, null);
            }
            g.dispose();

            try {
                String entryName = String.format("font/glyph_%02X.png", page);
                zipFiles.put(entryName, CompactPngEncoder.encode(pageImg));
                pagesWritten++;
            } catch (IOException ignored) {}
        }

        if (report != null && glyphCount > 0) {
            report.info("Custom Font/Emojis packed: " + glyphCount + " glyph(s) across "
                    + pagesWritten + " Bedrock font/glyph_XX.png sheet(s)."
                    + (remap.isEmpty() ? "" : " " + remap.size() + " of them are on letters of a language in Java: KaizerCore swaps them for Bedrock."));
        }
        return new ConvertResult(glyphCount, pagesWritten);
    }

    /** Spaces, joiners and the like: every font has them */
    private static boolean isBlank(int cp) {
        int t = Character.getType(cp);
        return Character.isWhitespace(cp) || Character.isSpaceChar(cp) || t == Character.FORMAT || t == Character.CONTROL;
    }

    /** {@code [[from, to], ...]}, both included */
    private static JsonArray ranges(Set<Integer> sorted) {
        JsonArray out = new JsonArray();
        int from = -1, to = -2;
        for (int cp : sorted) {
            if (cp == to + 1) {
                to = cp;
                continue;
            }
            if (from >= 0) out.add(range(from, to));
            from = to = cp;
        }
        if (from >= 0) out.add(range(from, to));
        return out;
    }

    private static JsonArray range(int from, int to) {
        JsonArray r = new JsonArray();
        r.add(from);
        r.add(to);
        return r;
    }

    private static int cellsOf(JsonArray chars) {
        int n = 0;
        for (JsonElement row : chars) n += row.getAsString().codePointCount(0, row.getAsString().length());
        return n;
    }

    /** Private-use characters: free for icons, no language uses them */
    private static boolean isIconPage(int cp) {
        return cp >= 0xE000 && cp <= 0xF8FF;
    }

    /** Minecraft's own letters: Bedrock has them already */
    private static boolean isVanillaTextSheet(String fileRef) {
        String[] id = PackAssetSource.splitId(fileRef.toLowerCase(Locale.ROOT));
        if (!id[0].equals("minecraft") || !id[1].startsWith("font/")) return false;
        String name = id[1].substring(5).replace(".png", "");
        return switch (name) {
            case "ascii", "accented", "nonlatin_european", "ascii_sga", "sga", "illageralt" -> true;
            default -> name.startsWith("unicode_page_");
        };
    }

    private static boolean hasColour(BufferedImage img) {
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int p = img.getRGB(x, y), r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
                if ((p >>> 24) > 10 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 16) return true;
            }
        }
        return false;
    }

    private static int nextPowerOfTwo(int n) {
        if (n <= 16) return 16;
        int p = 16;
        while (p < n && p < 1024) p <<= 1;
        return p;
    }

    private static boolean isFullyTransparent(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (((img.getRGB(x, y) >>> 24) & 0xFF) > 10) return false;
            }
        }
        return true;
    }

    private static String str(JsonObject o, String k) {
        return (o != null && o.has(k) && o.get(k).isJsonPrimitive()) ? o.get(k).getAsString() : "";
    }
}
