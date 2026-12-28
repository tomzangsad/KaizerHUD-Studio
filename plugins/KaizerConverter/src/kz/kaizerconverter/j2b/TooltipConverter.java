package kz.kaizerconverter.j2b;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kz.kaizerconverter.pack.PackAssetSource;
import kz.kaizerconverter.util.ReportWriter;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Unified Bedrock Custom Tooltip (v2 + v3) &amp; Elytra Slot Icon Builder
 * (1:1 parity with KaizerStudio {@code src-tauri/src/j2b/tooltip.rs}):
 * <ul>
 *   <li><b>Mode A (9-Slice {@code tooltip_style}, sentinel {@code §0§7§X§Y}):</b> auto-discovers
 *       Java 1.21.2+ {@code assets/<ns>/textures/gui/sprites/tooltip/<id>_{background,frame}.png} +
 *       {@code .png.mcmeta} 9-slice borders, composites into {@code textures/kz_tt/sNN.png} + {@code sNN.json},
 *       and wraps live dynamic item text on PC &amp; Mobile (MMOItems / MythicMobs / ItemsAdder / Vanilla).</li>
 *   <li><b>Mode B (Full-Card + Per-Icon Animation, sentinel {@code §0§8§X§Y}):</b> auto-discovers
 *       full-card tooltip fonts (e.g. {@code assets/rpai/font/tooltip/**\/*.json}), stitches vertical slices
 *       into {@code textures/kz_tt/cNN.png}, bakes {@code alpha 240..254} {@code rtxm_color} icon pixels into
 *       horizontal 20-frame {@code flip_book} strips {@code textures/kz_tt/aNN.png}, renders 1:1 on PC
 *       and auto-fit (&le;200px) on Mobile.</li>
 *   <li><b>Legacy v2 (Font-Art Rows, sentinel {@code §0§9§0§9}):</b> preserves existing row-art tooltip baking.</li>
 * </ul>
 */
public final class TooltipConverter {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String SENTINEL = "\u00A70\u00A79\u00A70\u00A79";
    private static final String STYLE_SENTINEL = "\u00A70\u00A77";
    private static final String CARD_SENTINEL = "\u00A70\u00A78";
    private static final String RPG_SENTINEL = "\u00A70\u00A76";
    private static final int ROWS = 30;
    private static final int MAX_PARTS = 63;
    private static final int MAX_STYLES = 99;
    private static final int MAX_CARDS = 99;
    private static final int CARD_ANIM_FRAMES = 20;
    private static final int CARD_ANIM_FPS = 12;
    private static final double MOBILE_CARD_MAX_H = 200.0;

    private record TooltipPart(int cp, int id, String code, int advance, String name, BufferedImage img, int height, int ascent) {}

    private record BakedStyle(String id, String code, int width, int height, int[] border, int padX, int padY, byte[] png) {}

    private record BakedCardAnim(int minX, int minY, int width, int height, int frames, int fps, byte[] stripPng) {}

    private record BakedCard(String id, String font, String code, int width, int height, byte[] png, BakedCardAnim anim) {}

    private record CardSlice(int ascent, int idx, BufferedImage img) {}

    private record AnimPixel(int x, int y, int r, int g, int b, int role) {}

    private TooltipConverter() {}

    /** Characters {@code kaizer_tooltips.json} of this pack looks for in item text. */
    static Set<Integer> characters(Map<String, byte[]> zipFiles) {
        Set<Integer> out = new HashSet<>();
        byte[] json = zipFiles.get("kaizer_tooltips.json");
        if (json == null) return out;
        JsonObject o = com.google.gson.JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
        for (String list : List.of("parts", "strip")) {
            for (JsonElement e : o.getAsJsonArray(list)) out.add(e.getAsJsonObject().get("cp").getAsInt());
        }
        return out;
    }

    public static int convert(
            PackAssetSource assets,
            JsonArray elytrasArr,
            Map<String, byte[]> zipFiles,
            ReportWriter report
    ) {
        // 1. Discover v3 9-slice tooltip_style frames and full-card tooltip fonts first
        List<BakedStyle> styles = discoverStyles(assets);
        Set<String> consumedCardFonts = new HashSet<>();
        List<BakedCard> cards = discoverFullCards(assets, consumedCardFonts);

        // 2. Discover legacy v2 font-art tooltip row parts & shift codepoints (skipping full-card fonts)
        List<TooltipPart> parts = new ArrayList<>();
        Set<Integer> seenPartCps = new HashSet<>();
        Map<Integer, Integer> stripSpaces = new LinkedHashMap<>();

        for (String p : assets.listAll("assets/")) {
            if (!p.contains("/font/") || !p.endsWith(".json")) continue;
            if (consumedCardFonts.contains(p)) continue;
            String lowP = p.toLowerCase(Locale.ROOT);
            if (lowP.contains("betterhud") || lowP.contains("kaizer_icons") || lowP.contains("kaizer_vicons")) continue;

            Optional<JsonObject> opt = assets.readJson(p);
            if (opt.isEmpty() || !opt.get().has("providers")) continue;
            JsonArray providers = opt.get().getAsJsonArray("providers");
            for (JsonElement pe : providers) {
                if (!pe.isJsonObject()) continue;
                JsonObject po = pe.getAsJsonObject();
                String type = str(po, "type");
                if ("space".equals(type) && po.has("advances") && po.get("advances").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> ae : po.getAsJsonObject("advances").entrySet()) {
                        if (ae.getKey().codePointCount(0, ae.getKey().length()) == 1 && ae.getValue().isJsonPrimitive()) {
                            int cp = ae.getKey().codePointAt(0);
                            if (cp > 0x7F && cp <= 0xFFFF) {
                                try {
                                    int adv = (int) Math.round(ae.getValue().getAsDouble());
                                    if (adv != 0) stripSpaces.putIfAbsent(cp, adv);
                                } catch (Exception ignored) {}
                            }
                        }
                    }
                    continue;
                }
                if (!"bitmap".equals(type)) continue;
                JsonArray chars = po.getAsJsonArray("chars");
                if (chars == null || chars.isEmpty()) continue;
                String fileRef = str(po, "file");
                int height = po.has("height") && po.get("height").isJsonPrimitive() ? po.get("height").getAsInt() : 16;
                int ascent = po.has("ascent") && po.get("ascent").isJsonPrimitive() ? po.get("ascent").getAsInt() : 8;

                // Negative-space / invisible bitmap shift glyphs (AmberWat / ItemsAdder / MMOItems)
                if (height < 0 || ascent <= -1000) {
                    int adv = height < 0 ? (height + 2) : height;
                    for (JsonElement rowEl : chars) {
                        String rowStr = rowEl.getAsString();
                        for (int i = 0; i < rowStr.length(); ) {
                            int cp = rowStr.codePointAt(i);
                            if (cp > 0x7F && cp <= 0xFFFF) stripSpaces.putIfAbsent(cp, adv);
                            i += Character.charCount(cp);
                        }
                    }
                    continue;
                }

                if (parts.size() >= MAX_PARTS) continue;
                if (!fileRef.toLowerCase(Locale.ROOT).contains("tooltip") || isLetterSheet(po)) continue;
                String row = chars.get(0).getAsString();
                if (row.isEmpty()) continue;
                int cp = row.codePointAt(0);
                if (!seenPartCps.add(cp)) continue;

                String[] nsF = PackAssetSource.splitId(fileRef);
                BufferedImage img = readImage(assets, fileRef);
                if (img == null) continue;

                int advance = Math.max(8, (int) Math.round(img.getWidth() * (height / (double) Math.max(1, img.getHeight()))));
                int id = parts.size() + 1;
                String code = String.format("%02d", id);
                String name = nsF[1].replace(".png", "");
                parts.add(new TooltipPart(cp, id, code, advance, name, img, height, ascent));
            }
        }

        boolean hasElytras = elytrasArr != null && !elytrasArr.isEmpty();
        boolean hasV2 = !parts.isEmpty();
        boolean hasStyles = !styles.isEmpty();
        boolean hasCards = !cards.isEmpty();
        boolean hasAnyTooltips = hasV2 || hasStyles || hasCards;
        if (!hasAnyTooltips && !hasElytras) return 0;

        int canvasW = 162;
        int canvasH = 27;

        JsonArray partsArr = new JsonArray();
        JsonArray stripArr = new JsonArray();

        if (hasV2) {
            int maxW = 162;
            int maxH = 27;
            for (TooltipPart tp : parts) {
                maxW = Math.max(maxW, Math.min(256, tp.advance()));
                maxH = Math.max(maxH, Math.min(48, tp.height()));
            }
            canvasW = maxW;
            canvasH = maxH;

            zipFiles.put("textures/kz_tt/p00.png", makeTransparentPng(8, 8));
            zipFiles.put("textures/kz_tt/bg.png", makeTooltipBgPng());

            for (TooltipPart tp : parts) {
                BufferedImage baked = new BufferedImage(canvasW, canvasH, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = baked.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                int dw = Math.min(canvasW, tp.advance());
                int dh = Math.min(canvasH, tp.height());
                int dy = Math.max(0, (canvasH - dh) / 2);
                g.drawImage(tp.img(), 0, dy, dw, dh, null);
                g.dispose();
                zipFiles.put("textures/kz_tt/p" + tp.code() + ".png", toPng(baked));

                JsonObject po = new JsonObject();
                po.addProperty("cp", tp.cp());
                po.addProperty("id", tp.id());
                po.addProperty("code", tp.code());
                po.addProperty("advance", tp.advance());
                po.addProperty("name", tp.name());
                partsArr.add(po);
            }

            for (Map.Entry<Integer, Integer> se : stripSpaces.entrySet()) {
                JsonObject so = new JsonObject();
                so.addProperty("cp", se.getKey());
                so.addProperty("advance", se.getValue());
                stripArr.add(so);
            }
        }

        // Write v3 9-slice style textures & nineslice sidecars
        for (BakedStyle st : styles) {
            zipFiles.put("textures/kz_tt/s" + st.code() + ".png", st.png());
            JsonObject meta = new JsonObject();
            meta.add("nineslice_size", numArr(st.border()[0], st.border()[1], st.border()[2], st.border()[3]));
            meta.add("base_size", numArr(st.width(), st.height()));
            zipFiles.put("textures/kz_tt/s" + st.code() + ".json", GSON.toJson(meta).getBytes(StandardCharsets.UTF_8));
        }

        // Write v3 full-card textures & optional horizontal icon animation flip_books
        for (BakedCard c : cards) {
            zipFiles.put("textures/kz_tt/c" + c.code() + ".png", c.png());
            if (c.anim() != null) {
                zipFiles.put("textures/kz_tt/a" + c.code() + ".png", c.anim().stripPng());
            }
        }

        // Write built-in Mode C RPG card 9-slice frame (dark obsidian + gold top highlight)
        if (hasAnyTooltips) {
            zipFiles.put("textures/kz_tt/rpg_bg.png", makeRpgBgPng());
            JsonObject rpgMeta = new JsonObject();
            rpgMeta.add("nineslice_size", numArr(4, 5, 4, 4));
            rpgMeta.add("base_size", numArr(24, 24));
            zipFiles.put("textures/kz_tt/rpg_bg.json", GSON.toJson(rpgMeta).getBytes(StandardCharsets.UTF_8));
        }

        if (hasAnyTooltips) {
            JsonObject manifest = new JsonObject();
            boolean isV3 = hasStyles || hasCards;
            manifest.addProperty("version", isV3 ? 3 : 2);
            manifest.addProperty("sentinel", SENTINEL);
            manifest.addProperty("rows", ROWS);
            manifest.addProperty("textX", 8);
            manifest.addProperty("spaceWidth", 4);
            manifest.add("parts", partsArr);
            manifest.add("strip", stripArr);
            if (isV3) {
                manifest.addProperty("styleSentinel", STYLE_SENTINEL);
                manifest.addProperty("cardSentinel", CARD_SENTINEL);
                manifest.addProperty("rpgSentinel", RPG_SENTINEL);
                JsonArray stylesArr = new JsonArray();
                for (BakedStyle st : styles) {
                    JsonObject so = new JsonObject();
                    so.addProperty("id", st.id());
                    so.addProperty("code", st.code());
                    so.addProperty("padX", st.padX());
                    so.addProperty("padY", st.padY());
                    stylesArr.add(so);
                }
                manifest.add("styles", stylesArr);

                JsonArray cardsArr = new JsonArray();
                for (BakedCard c : cards) {
                    JsonObject co = new JsonObject();
                    co.addProperty("id", c.id());
                    co.addProperty("font", c.font());
                    co.addProperty("code", c.code());
                    co.addProperty("width", c.width());
                    co.addProperty("height", c.height());
                    co.addProperty("hasAnim", c.anim() != null);
                    cardsArr.add(co);
                }
                manifest.add("cards", cardsArr);
            }
            zipFiles.put("kaizer_tooltips.json", GSON.toJson(manifest).getBytes(StandardCharsets.UTF_8));
        }

        // Write unified ui/ui_common.json
        JsonObject uiCommon = buildUiCommonJson(elytrasArr, hasV2, canvasW, canvasH, styles, cards);
        zipFiles.put("ui/ui_common.json", GSON.toJson(uiCommon).getBytes(StandardCharsets.UTF_8));

        if (report != null && hasAnyTooltips) {
            long animCards = cards.stream().filter(c -> c.anim() != null).count();
            report.info("Custom Tooltips converted: " + parts.size() + " v2 part(s), "
                    + styles.size() + " 9-slice style(s), "
                    + cards.size() + " full card(s) (" + animCards + " animated), "
                    + stripSpaces.size() + " shift glyph(s) -> kaizer_tooltips.json + ui/ui_common.json");
        }
        return parts.size() + styles.size() + cards.size();
    }

    /* ───────────────────── Mode A: 9-Slice Tooltip Styles ───────────────────── */

    private static List<BakedStyle> discoverStyles(PackAssetSource assets) {
        Map<String, String[]> pairs = new TreeMap<>();
        for (String path : assets.listAll("assets/")) {
            String low = path.toLowerCase(Locale.ROOT);
            if (!low.startsWith("assets/") || !low.endsWith(".png")) continue;
            String rest = path.substring("assets/".length());
            int marker = rest.indexOf("/textures/gui/sprites/tooltip/");
            if (marker <= 0) continue;
            String ns = rest.substring(0, marker);
            String sub = rest.substring(marker + "/textures/gui/sprites/tooltip/".length());
            if (sub.endsWith("_background.png")) {
                String stem = sub.substring(0, sub.length() - "_background.png".length());
                if (!stem.isEmpty()) {
                    pairs.computeIfAbsent(ns + ":" + stem, k -> new String[2])[0] = path;
                }
            } else if (sub.endsWith("_frame.png")) {
                String stem = sub.substring(0, sub.length() - "_frame.png".length());
                if (!stem.isEmpty()) {
                    pairs.computeIfAbsent(ns + ":" + stem, k -> new String[2])[1] = path;
                }
            }
        }

        List<BakedStyle> out = new ArrayList<>();
        for (Map.Entry<String, String[]> entry : pairs.entrySet()) {
            if (out.size() >= MAX_STYLES) break;
            String styleId = entry.getKey();
            String bgPath = entry.getValue()[0];
            String frPath = entry.getValue()[1];
            BufferedImage bgImg = bgPath != null ? decodePng(assets.readBytes(bgPath)) : null;
            BufferedImage frImg = frPath != null ? decodePng(assets.readBytes(frPath)) : null;

            int w = bgImg != null ? bgImg.getWidth() : (frImg != null ? frImg.getWidth() : 0);
            int h = bgImg != null ? bgImg.getHeight() : (frImg != null ? frImg.getHeight() : 0);
            if (w <= 0 || h <= 0) continue;

            BufferedImage combined = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = combined.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.setComposite(AlphaComposite.SrcOver);
            if (bgImg != null) g.drawImage(bgImg, 0, 0, w, h, null);
            if (frImg != null) g.drawImage(frImg, 0, 0, w, h, null);
            g.dispose();

            // Skip transparent placeholders like rpai:clear (1x1 transparent)
            if (!hasVisiblePixels(combined) || (w <= 2 && h <= 2)) continue;

            String metaSrc = frPath != null ? frPath : bgPath;
            int[] border = parseNineSliceBorder(assets, metaSrc, w, h);
            int padX = Math.min(20, Math.max(4, Math.max(border[0], border[2])) + 2);
            int padY = Math.min(20, Math.max(4, Math.max(border[1], border[3])) + 2);
            String code = String.format("%02d", out.size() + 1);
            out.add(new BakedStyle(styleId, code, w, h, border, padX, padY, toPng(combined)));
        }
        return out;
    }

    private static int[] parseNineSliceBorder(PackAssetSource assets, String pngPath, int w, int h) {
        if (pngPath != null) {
            Optional<JsonObject> opt = assets.readJson(pngPath + ".mcmeta");
            if (opt.isPresent()) {
                JsonObject gui = opt.get().has("gui") && opt.get().get("gui").isJsonObject()
                        ? opt.get().getAsJsonObject("gui") : null;
                JsonObject scaling = gui != null && gui.has("scaling") && gui.get("scaling").isJsonObject()
                        ? gui.getAsJsonObject("scaling") : null;
                if (scaling != null && scaling.has("border")) {
                    JsonElement b = scaling.get("border");
                    if (b.isJsonPrimitive() && b.getAsJsonPrimitive().isNumber()) {
                        int v = Math.max(1, b.getAsInt());
                        return new int[]{v, v, v, v};
                    }
                    if (b.isJsonObject()) {
                        JsonObject bo = b.getAsJsonObject();
                        int l = Math.max(1, intOr(bo, "left", 4));
                        int t = Math.max(1, intOr(bo, "top", 4));
                        int r = Math.max(1, intOr(bo, "right", l));
                        int bt = Math.max(1, intOr(bo, "bottom", t));
                        return new int[]{l, t, r, bt};
                    }
                }
            }
        }
        int def = Math.max(2, Math.min(12, Math.min(w, h) / 3));
        return new int[]{def, def, def, def};
    }

    private static boolean hasVisiblePixels(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (((img.getRGB(x, y) >>> 24) & 0xFF) > 8) return true;
            }
        }
        return false;
    }

    /* ───────────────────── Mode B: Full-Card Tooltips + Icon FX ───────────────────── */

    /** A bitmap provider with more glyphs than a card is ever cut into draws letters (the font of live values beside the cards). */
    private static boolean isLetterSheet(JsonObject provider) {
        if (!provider.has("chars") || !provider.get("chars").isJsonArray()) return false;
        long glyphs = 0;
        for (JsonElement row : provider.getAsJsonArray("chars")) {
            if (row.isJsonPrimitive()) glyphs += row.getAsString().codePoints().filter(c -> c != 0 && c != ' ').count();
        }
        return glyphs > 16;
    }

    private static List<BakedCard> discoverFullCards(PackAssetSource assets, Set<String> consumedFontPaths) {
        List<String> fontPaths = new ArrayList<>();
        for (String p : assets.listAll("assets/")) {
            String low = p.toLowerCase(Locale.ROOT);
            if (low.startsWith("assets/") && low.endsWith(".json") && low.contains("/font/") && low.contains("tooltip")) {
                fontPaths.add(p);
            }
        }
        fontPaths.sort(String::compareTo);

        List<BakedCard> out = new ArrayList<>();
        for (String fpath : fontPaths) {
            if (out.size() >= MAX_CARDS) break;
            String rest = fpath.substring("assets/".length());
            int fidx = rest.indexOf("/font/");
            if (fidx <= 0) continue;
            String ns = rest.substring(0, fidx);
            String rel = rest.substring(fidx + "/font/".length());
            if (!rel.endsWith(".json")) continue;
            String relNoExt = rel.substring(0, rel.length() - ".json".length());
            String fontId = ns + ":" + relNoExt;
            int lastSlash = relNoExt.lastIndexOf('/');
            String cardId = lastSlash >= 0 ? relNoExt.substring(lastSlash + 1) : relNoExt;

            Optional<JsonObject> opt = assets.readJson(fpath);
            if (opt.isEmpty() || !opt.get().has("providers")) continue;
            JsonArray providers = opt.get().getAsJsonArray("providers");

            List<CardSlice> slices = new ArrayList<>();
            int idx = 0;
            boolean letters = false;
            for (JsonElement pe : providers) {
                idx++;
                if (!pe.isJsonObject()) continue;
                JsonObject po = pe.getAsJsonObject();
                if (!"bitmap".equals(str(po, "type"))) continue;
                if (isLetterSheet(po)) { letters = true; continue; }
                String fileRef = str(po, "file");
                if (fileRef.isEmpty()) continue;
                int ascent = intOr(po, "ascent", 0);
                BufferedImage img = readImage(assets, fileRef);
                if (img == null) continue;
                slices.add(new CardSlice(ascent, idx, img));
            }
            if (slices.isEmpty()) {
                if (letters) consumedFontPaths.add(fpath);   // not a row part either
                continue;
            }
            slices.sort(Comparator.comparingInt(CardSlice::ascent).reversed().thenComparingInt(CardSlice::idx));

            int w = 0;
            int h = 0;
            for (CardSlice s : slices) {
                w = Math.max(w, s.img().getWidth());
                h += s.img().getHeight();
            }
            // Full-card threshold: at least 64x64 px (keeps legacy v2 row strips separate)
            if (w < 64 || h < 64) continue;

            consumedFontPaths.add(fpath);

            // Copy raw ARGB pixels directly so alpha 240..254 animation masks are preserved bit-exact!
            BufferedImage stitched = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            int curY = 0;
            for (CardSlice s : slices) {
                BufferedImage si = s.img();
                int sw = si.getWidth();
                int sh = si.getHeight();
                int[] px = si.getRGB(0, 0, sw, sh, null, 0, sw);
                stitched.setRGB(0, curY, sw, sh, px, 0, sw);
                curY += sh;
            }

            BakedCardAnim anim = bakeCardIconAnim(stitched);
            String code = String.format("%02d", out.size() + 1);
            out.add(new BakedCard(cardId, fontId, code, w, h, toPng(stitched), anim));
        }
        return out;
    }

    private static int rtxmHash(int x, int y) {
        int h = (x * 73_856_093) ^ (y * 19_349_663);
        h ^= (h >> 13) & 524_287;
        h = h * 1_274_126_177;
        return h & 1023;
    }

    private static double[] rtxmHue(double r, double g, double b, double by) {
        double nr = r / 255.0, ng = g / 255.0, nb = b / 255.0;
        double mx = Math.max(nr, Math.max(ng, nb));
        double mn = Math.min(nr, Math.min(ng, nb));
        if (Math.abs(mx - mn) < 1e-6) return new double[]{r, g, b};
        double l = (mx + mn) * 0.5;
        double d = mx - mn;
        double s = l > 0.5 ? d / (2.0 - mx - mn) : d / (mx + mn);
        double h;
        if (Math.abs(mx - nr) < 1e-6) {
            h = (ng - nb) / d + (ng < nb ? 6.0 : 0.0);
        } else if (Math.abs(mx - ng) < 1e-6) {
            h = (nb - nr) / d + 2.0;
        } else {
            h = (nr - ng) / d + 4.0;
        }
        h = ((h / 6.0 + by) % 1.0 + 1.0) % 1.0;
        double a = s * Math.min(l, 1.0 - l);
        return new double[]{
                hslCh(h, l, a, 0.0),
                hslCh(h, l, a, 8.0),
                hslCh(h, l, a, 4.0)
        };
    }

    private static double hslCh(double h, double l, double a, double off) {
        double k = ((off + h * 12.0) % 12.0 + 12.0) % 12.0;
        double v = l - a * Math.max(-1.0, Math.min(1.0, Math.min(k - 3.0, 9.0 - k)));
        return Math.max(0.0, Math.min(255.0, v * 255.0));
    }

    /**
     * Bakes per-pixel icon animation ({@code alpha 240..254}, {@code role = 255 - alpha}) matching
     * Java {@code rtxm_color} into a compact horizontal {@code flip_book} strip covering only animated pixels.
     */
    private static BakedCardAnim bakeCardIconAnim(BufferedImage card) {
        int w = card.getWidth();
        int h = card.getHeight();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
        int maxX = 0, maxY = 0;
        List<AnimPixel> animPixels = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = card.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                if (a >= 240 && a <= 254) {
                    if (x < minX) minX = x;
                    if (y < minY) minY = y;
                    if (x > maxX) maxX = x;
                    if (y > maxY) maxY = y;
                    animPixels.add(new AnimPixel(x, y, (argb >>> 16) & 0xFF, (argb >>> 8) & 0xFF, argb & 0xFF, 255 - a));
                }
            }
        }
        if (animPixels.isEmpty()) return null;

        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        int frames = CARD_ANIM_FRAMES;
        BufferedImage strip = new BufferedImage(bw * frames, bh, BufferedImage.TYPE_INT_ARGB);
        double diagMax = bw + bh * 0.6;

        for (int f = 0; f < frames; f++) {
            double phase01 = f / (double) frames;
            for (AnimPixel ap : animPixels) {
                int fx = Math.max(0, ap.role() - 1) / 3;
                int lx = ap.x() - minX;
                int ly = ap.y() - minY;
                double r = ap.r(), g = ap.g(), b = ap.b();
                double or, og, ob;
                switch (fx) {
                    case 0 -> {
                        // Shimmer sweep across animated icon pixels (13 sweep frames + 7 calm frames)
                        if (f < 13) {
                            double ctr = -10.0 + (f / 12.0) * (diagMax + 22.0);
                            double d = lx + ly * 0.6 - ctr;
                            double intensity = Math.max(0.0, Math.min(1.0, 1.0 - Math.abs(d) / 6.5));
                            double k = 0.65 * intensity;
                            or = r + (255.0 - r) * k;
                            og = g + (255.0 - g) * k;
                            ob = b + (255.0 - b) * k;
                        } else {
                            or = r; og = g; ob = b;
                        }
                    }
                    case 1 -> {
                        // Pulse
                        double k = 0.30 * (0.5 - 0.5 * Math.cos(Math.PI * 2.0 * phase01));
                        or = r + (255.0 - r) * k;
                        og = g + (255.0 - g) * k;
                        ob = b + (255.0 - b) * k;
                    }
                    case 2 -> {
                        // Sparkle
                        double hval = rtxmHash(ap.x(), ap.y()) / 1024.0;
                        double ph = ((phase01 + hval) % 1.0 + 1.0) % 1.0;
                        double v = ph < 0.14 ? Math.sin(ph / 0.14 * Math.PI) : 0.0;
                        double k = 0.90 * v;
                        or = r + (255.0 - r) * k;
                        og = g + (255.0 - g) * k;
                        ob = b + (255.0 - b) * k;
                    }
                    case 3 -> {
                        // Rainbow hue wave
                        double[] rgb = rtxmHue(r, g, b, phase01 + ap.x() / 160.0);
                        or = rgb[0]; og = rgb[1]; ob = rgb[2];
                    }
                    default -> {
                        // Flicker / Flame
                        double n = 0.5
                                + 0.3 * Math.sin(Math.PI * 2.0 * phase01 * 3.0)
                                + 0.2 * Math.sin(Math.PI * 2.0 * phase01 * 2.0 + 1.3);
                        double m = 0.8 + 0.25 * n;
                        or = r * m; og = g * m; ob = b * m;
                    }
                }
                int rr = clampByte(or);
                int gg = clampByte(og);
                int bb = clampByte(ob);
                strip.setRGB(f * bw + lx, ly, (0xFF << 24) | (rr << 16) | (gg << 8) | bb);
            }
        }
        return new BakedCardAnim(minX, minY, bw, bh, frames, CARD_ANIM_FPS, toPng(strip));
    }

    private static int clampByte(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    /* ───────────────────── Unified Bedrock JSON UI ───────────────────── */

    private static String digitMarker(String sentinel, String code) {
        StringBuilder sb = new StringBuilder(sentinel);
        for (int i = 0; i < code.length(); i++) {
            sb.append('\u00A7').append(code.charAt(i));
        }
        return sb.toString();
    }

    private static String noAnyCustomExpr(String prop, boolean hasV2, boolean hasStyles, boolean hasCards) {
        List<String> clauses = new ArrayList<>();
        if (hasV2) {
            clauses.add("((('%.96s' * " + prop + ") - '" + SENTINEL + "') = ('%.96s' * " + prop + "))");
        }
        if (hasStyles) {
            clauses.add("((" + prop + " - '" + STYLE_SENTINEL + "') = " + prop + ")");
        }
        if (hasCards) {
            clauses.add("((" + prop + " - '" + CARD_SENTINEL + "') = " + prop + ")");
        }
        clauses.add("((" + prop + " - '" + RPG_SENTINEL + "') = " + prop + ")");
        if (clauses.isEmpty()) return "true";
        if (clauses.size() == 1) return clauses.get(0);
        return "(" + String.join(" and ", clauses) + ")";
    }

    private static JsonObject buildUiCommonJson(
            JsonArray elytrasArr,
            boolean hasV2,
            int canvasW,
            int canvasH,
            List<BakedStyle> styles,
            List<BakedCard> cards
    ) {
        JsonObject root = new JsonObject();
        root.addProperty("namespace", "common");

        // 1. Custom Elytra icon renderer inside armor_items slot
        if (elytrasArr != null && !elytrasArr.isEmpty()) {
            JsonObject contItem = new JsonObject();
            JsonArray mods = new JsonArray();
            JsonObject mod = new JsonObject();
            mod.addProperty("array_name", "variables");
            mod.addProperty("operation", "insert_back");
            JsonArray vals = new JsonArray();
            JsonObject v = new JsonObject();
            v.addProperty("requires", "($item_collection_name = 'armor_items')");
            v.addProperty("$item_renderer", "common.kz_elytra_item_renderer");
            vals.add(v);
            mod.add("value", vals);
            mods.add(mod);
            contItem.add("modifications", mods);
            root.add("container_item", contItem);

            JsonObject renderer = new JsonObject();
            renderer.addProperty("type", "panel");
            renderer.addProperty("size", "$item_renderer_size");
            JsonArray kids = new JsonArray();

            JsonObject vanWrap = new JsonObject();
            vanWrap.addProperty("type", "panel");
            vanWrap.addProperty("size", "$item_renderer_size");
            JsonArray vb = new JsonArray();
            vb.add(collBind("#hover_text"));
            vb.add(viewBind("((#hover_text - '\u00A7e\u00A7c\u00A7e\u00A7c') = #hover_text)", "#visible", null));
            vanWrap.add("bindings", vb);
            JsonArray vk = new JsonArray();
            vk.add(refObj("kz_vanilla_item@common.item_renderer", new JsonObject()));
            vanWrap.add("controls", vk);
            kids.add(refObj("kz_vanilla_wrap", vanWrap));

            for (JsonElement el : elytrasArr) {
                JsonObject o = el.getAsJsonObject();
                int id = o.get("id").getAsInt();
                String iconPath = o.has("_iconTex") ? o.get("_iconTex").getAsString() : null;
                if (iconPath == null || iconPath.isBlank()) continue;
                String code = String.format("\u00A7e\u00A7c\u00A7e\u00A7c\u00A7%d\u00A7%d\u00A7%d",
                        (id / 100) % 10, (id / 10) % 10, id % 10);
                JsonObject img = new JsonObject();
                img.addProperty("type", "image");
                img.addProperty("texture", iconPath);
                img.add("size", numArr(16, 16));
                img.addProperty("layer", 5);
                img.addProperty("anchor_from", "center");
                img.addProperty("anchor_to", "center");
                img.addProperty("bilinear", false);
                JsonArray ib = new JsonArray();
                ib.add(collBind("#hover_text"));
                ib.add(viewBind("(not ((#hover_text - '" + code + "') = #hover_text))", "#visible", null));
                img.add("bindings", ib);
                kids.add(refObj("kz_elytra_icon_" + id, img));
            }
            renderer.add("controls", kids);
            root.add("kz_elytra_item_renderer", renderer);
        }

        boolean hasStyles = !styles.isEmpty();
        boolean hasCards = !cards.isEmpty();
        if (!hasV2 && !hasStyles && !hasCards) return root;

        // 2. Legacy v2 Font-Art Row controls
        if (hasV2) {
            String cleanExpr = "(('%.288s' * #kz_raw) - '\u00A7a' - '\u00A7b' - '\u00A7c' - '\u00A7d' - '\u00A7e' - '\u00A7f'"
                    + " - '\u00A7g' - '\u00A7h' - '\u00A7i' - '\u00A7j' - '\u00A7k' - '\u00A7l' - '\u00A7m' - '\u00A7n'"
                    + " - '\u00A7o' - '\u00A7p' - '\u00A7q' - '\u00A7r' - '\u00A7s' - '\u00A7t' - '\u00A7u' - '\u00A7v'"
                    + " - '\u00A7w' - '\u00A7x' - '\u00A7y' - '\u00A7z')";

            root.add("kz_tt_row", buildTtRow(false, canvasW, canvasH, cleanExpr));
            root.add("kz_tt_text", buildTtText(false));
            root.add("kz_tt_clip", buildTtClip());
            root.add("kz_tt_bg", buildTtBg(false));
            root.add("kz_tt_root", buildTtRoot(false));

            root.add("kz_tt_row_g", buildTtRow(true, canvasW, canvasH, cleanExpr));
            root.add("kz_tt_text_g", buildTtText(true));
            root.add("kz_tt_bg_g", buildTtBg(true));
            root.add("kz_tt_root_g", buildTtRoot(true));
        }

        // 3. v3 Flipbook animations for animated card icons
        for (BakedCard c : cards) {
            if (c.anim() != null) {
                JsonObject anim = new JsonObject();
                anim.addProperty("anim_type", "flip_book");
                anim.add("initial_uv", numArr(0, 0));
                anim.addProperty("frame_count", c.anim().frames());
                anim.addProperty("frame_step", c.anim().width());
                anim.addProperty("fps", c.anim().fps());
                anim.addProperty("reversible", false);
                anim.addProperty("easing", "linear");
                root.add("kz_card_anim_" + c.code(), anim);
            }
        }

        // 4. v3 Mode A (9-Slice tooltip_style) roots
        if (hasStyles) {
            root.add("kz_style_root", buildStyleRoot(styles, false));
            root.add("kz_style_root_g", buildStyleRoot(styles, true));
        }

        // 5. v3 Mode B (Full-Card + Icon FX) roots
        if (hasCards) {
            root.add("kz_card_root", buildCardRoot(cards, false));
            root.add("kz_card_root_g", buildCardRoot(cards, true));
        }

        // 5B. v3 Mode C (Dynamic RPG Stat Card) roots — works with built-in rpg_bg (00) or any 9-slice style (01..NN)
        root.add("kz_rpg_root", buildRpgRoot(styles, false));
        root.add("kz_rpg_root_g", buildRpgRoot(styles, true));

        // 6. Unified PC hover + Mobile touch hooks
        root.add("highlight_slot_panel", buildHighlightSlotPanel(hasV2, hasStyles, hasCards));
        root.add("selected_item_details", buildSelectedItemDetails(hasV2, hasStyles, hasCards));
        root.add("item_panel_image", buildItemPanelImage(hasV2, hasStyles, hasCards));

        return root;
    }

    private static JsonObject buildStyleRoot(List<BakedStyle> styles, boolean global) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "panel");
        o.add("size", numArr(1, 1));
        o.addProperty("layer", 60);
        o.addProperty("visible", false);
        o.addProperty("allow_clipping", false);
        if (!global) {
            o.addProperty("anchor_from", "top_left");
            o.addProperty("anchor_to", "top_left");
            o.addProperty("$kz_src_type|default", "collection");
            o.addProperty("$kz_src_name|default", "#hover_text");
            o.addProperty("follows_cursor", true);
            o.add("offset", numArr(12, -12));
        } else {
            o.addProperty("anchor_from", "bottom_middle");
            o.addProperty("anchor_to", "bottom_middle");
            o.add("offset", numArr(0, -4));
        }
        JsonArray b = new JsonArray();
        b.add(srcBind(global, "always"));
        b.add(viewBind("(not ((#kz_raw - '" + STYLE_SENTINEL + "') = #kz_raw))", "#visible", "always"));
        o.add("bindings", b);

        JsonArray kids = new JsonArray();
        String anchor = global ? "bottom_middle" : "top_left";
        for (BakedStyle st : styles) {
            String marker = digitMarker(STYLE_SENTINEL, st.code());
            JsonObject img = new JsonObject();
            img.addProperty("type", "image");
            img.addProperty("texture", "textures/kz_tt/s" + st.code());
            img.add("size", strArr("100%c + " + (st.padX() * 2) + "px", "100%c + " + (st.padY() * 2) + "px"));
            img.addProperty("anchor_from", anchor);
            img.addProperty("anchor_to", anchor);
            img.addProperty("visible", false);
            img.addProperty("allow_clipping", false);
            img.addProperty("layer", 60);
            JsonArray ib = new JsonArray();
            ib.add(srcBind(global, "always"));
            ib.add(viewBind("(not ((#kz_raw - '" + marker + "') = #kz_raw))", "#visible", "always"));
            img.add("bindings", ib);

            JsonObject txt = new JsonObject();
            txt.addProperty("type", "label");
            txt.addProperty("text", "#kz_raw");
            JsonArray col = new JsonArray(); col.add(1.0); col.add(1.0); col.add(1.0);
            txt.add("color", col);
            txt.addProperty("shadow", true);
            txt.addProperty("localize", false);
            txt.add("size", strArr("default", "default"));
            txt.addProperty("anchor_from", "center");
            txt.addProperty("anchor_to", "center");
            txt.addProperty("layer", 2);
            txt.addProperty("allow_clipping", false);
            JsonArray tb = new JsonArray();
            tb.add(srcBind(global, "always_when_visible"));
            txt.add("bindings", tb);

            JsonArray ik = new JsonArray();
            ik.add(refObj("txt", txt));
            img.add("controls", ik);
            kids.add(refObj("kz_style_" + st.code(), img));
        }
        o.add("controls", kids);
        return o;
    }

    private static JsonObject buildCardRoot(List<BakedCard> cards, boolean global) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "panel");
        o.add("size", numArr(1, 1));
        o.addProperty("layer", 60);
        o.addProperty("visible", false);
        o.addProperty("allow_clipping", false);
        if (!global) {
            o.addProperty("anchor_from", "left_middle");
            o.addProperty("anchor_to", "left_middle");
            o.addProperty("$kz_src_type|default", "collection");
            o.addProperty("$kz_src_name|default", "#hover_text");
            o.addProperty("follows_cursor", true);
            o.add("offset", numArr(14, 0));
        } else {
            o.addProperty("anchor_from", "bottom_middle");
            o.addProperty("anchor_to", "bottom_middle");
            o.add("offset", numArr(0, -4));
        }
        JsonArray b = new JsonArray();
        b.add(srcBind(global, "always"));
        b.add(viewBind("(not ((#kz_raw - '" + CARD_SENTINEL + "') = #kz_raw))", "#visible", "always"));
        o.add("bindings", b);

        JsonArray kids = new JsonArray();
        String anchor = global ? "bottom_middle" : "left_middle";
        for (BakedCard c : cards) {
            String marker = digitMarker(CARD_SENTINEL, c.code());
            double scale = (global && c.height() > MOBILE_CARD_MAX_H) ? (MOBILE_CARD_MAX_H / c.height()) : 1.0;
            int uiW = (int) Math.round(c.width() * scale);
            int uiH = (int) Math.round(c.height() * scale);

            JsonArray inner = new JsonArray();
            JsonObject img = new JsonObject();
            img.addProperty("type", "image");
            img.addProperty("texture", "textures/kz_tt/c" + c.code());
            img.add("size", numArr(uiW, uiH));
            img.addProperty("bilinear", false);
            img.addProperty("allow_clipping", false);
            img.addProperty("layer", 2);
            inner.add(refObj("img", img));

            if (c.anim() != null) {
                BakedCardAnim a = c.anim();
                int ox = (int) Math.round(a.minX() * scale);
                int oy = (int) Math.round(a.minY() * scale);
                int aw = Math.max(1, (int) Math.round(a.width() * scale));
                int ah = Math.max(1, (int) Math.round(a.height() * scale));
                JsonObject fx = new JsonObject();
                fx.addProperty("type", "image");
                fx.addProperty("texture", "textures/kz_tt/a" + c.code());
                fx.addProperty("uv", "@common.kz_card_anim_" + c.code());
                fx.add("uv_size", numArr(a.width(), a.height()));
                fx.addProperty("disable_anim_fast_forward", true);
                fx.addProperty("anchor_from", "top_left");
                fx.addProperty("anchor_to", "top_left");
                fx.add("offset", numArr(ox, oy));
                fx.add("size", numArr(aw, ah));
                fx.addProperty("bilinear", false);
                fx.addProperty("allow_clipping", false);
                fx.addProperty("layer", 4);
                inner.add(refObj("icon_fx", fx));
            }

            JsonObject cardPanel = new JsonObject();
            cardPanel.addProperty("type", "panel");
            cardPanel.add("size", numArr(uiW, uiH));
            cardPanel.addProperty("anchor_from", anchor);
            cardPanel.addProperty("anchor_to", anchor);
            cardPanel.addProperty("visible", false);
            cardPanel.addProperty("allow_clipping", false);
            cardPanel.addProperty("layer", 60);
            JsonArray cb = new JsonArray();
            cb.add(srcBind(global, "always"));
            cb.add(viewBind("(not ((#kz_raw - '" + marker + "') = #kz_raw))", "#visible", "always"));
            cardPanel.add("bindings", cb);
            cardPanel.add("controls", inner);
            kids.add(refObj("kz_card_" + c.code(), cardPanel));
        }
        o.add("controls", kids);
        return o;
    }

    private static JsonObject buildRpgRoot(List<BakedStyle> styles, boolean global) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "panel");
        o.add("size", numArr(1, 1));
        o.addProperty("layer", 60);
        o.addProperty("visible", false);
        o.addProperty("allow_clipping", false);
        if (!global) {
            o.addProperty("anchor_from", "top_left");
            o.addProperty("anchor_to", "top_left");
            o.addProperty("$kz_src_type|default", "collection");
            o.addProperty("$kz_src_name|default", "#hover_text");
            o.addProperty("follows_cursor", true);
            o.add("offset", numArr(14, -12));
        } else {
            o.addProperty("anchor_from", "bottom_middle");
            o.addProperty("anchor_to", "bottom_middle");
            o.add("offset", numArr(0, -4));
        }
        JsonArray b = new JsonArray();
        b.add(srcBind(global, "always"));
        b.add(viewBind("(not ((#kz_raw - '" + RPG_SENTINEL + "') = #kz_raw))", "#visible", "always"));
        o.add("bindings", b);

        JsonArray kids = new JsonArray();
        String anchor = global ? "bottom_middle" : "top_left";
        // Built-in default RPG card frame (code 00 -> textures/kz_tt/rpg_bg)
        kids.add(refObj("kz_rpg_00", buildRpgFrame("00", "textures/kz_tt/rpg_bg", 10, 9, anchor, global)));
        // Custom 9-slice frames (codes 01..NN -> textures/kz_tt/sNN)
        for (BakedStyle st : styles) {
            kids.add(refObj("kz_rpg_" + st.code(), buildRpgFrame(
                    st.code(), "textures/kz_tt/s" + st.code(),
                    Math.max(10, st.padX() + 2), Math.max(9, st.padY() + 2), anchor, global)));
        }
        o.add("controls", kids);
        return o;
    }

    private static JsonObject buildRpgFrame(String code, String texture, int padX, int padY, String anchor, boolean global) {
        String marker = digitMarker(RPG_SENTINEL, code);
        JsonObject img = new JsonObject();
        img.addProperty("type", "image");
        img.addProperty("texture", texture);
        img.add("size", strArr("100%c + " + (padX * 2) + "px", "100%c + " + (padY * 2) + "px"));
        img.addProperty("anchor_from", anchor);
        img.addProperty("anchor_to", anchor);
        img.addProperty("visible", false);
        img.addProperty("allow_clipping", false);
        img.addProperty("layer", 60);
        JsonArray ib = new JsonArray();
        ib.add(srcBind(global, "always"));
        ib.add(viewBind("(not ((#kz_raw - '" + marker + "') = #kz_raw))", "#visible", "always"));
        img.add("bindings", ib);

        JsonObject txt = new JsonObject();
        txt.addProperty("type", "label");
        txt.addProperty("text", "#kz_raw");
        JsonArray col = new JsonArray(); col.add(1.0); col.add(1.0); col.add(1.0);
        txt.add("color", col);
        txt.addProperty("shadow", true);
        txt.addProperty("localize", false);
        txt.addProperty("line_padding", 1);
        txt.add("size", strArr("default", "default"));
        txt.addProperty("anchor_from", "center");
        txt.addProperty("anchor_to", "center");
        txt.addProperty("layer", 2);
        txt.addProperty("allow_clipping", false);
        JsonArray tb = new JsonArray();
        tb.add(srcBind(global, "always_when_visible"));
        txt.add("bindings", tb);

        JsonArray ik = new JsonArray();
        ik.add(refObj("txt", txt));
        img.add("controls", ik);
        return img;
    }

    private static byte[] makeRpgBgPng() {
        BufferedImage img = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                boolean topAccent = y <= 1;
                boolean border = x == 0 || x == 23 || y == 23;
                boolean inner = x == 1 || x == 22 || y == 2 || y == 22;
                int argb;
                if (topAccent) argb = 0xFFFFAA22;
                else if (border) argb = 0xFF3E2F54;
                else if (inner) argb = 0xF5221830;
                else argb = 0xF514101C;
                img.setRGB(x, y, argb);
            }
        }
        return toPng(img);
    }

    private static JsonObject buildTtRow(boolean global, int w, int h, String cleanExpr) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "image");
        o.addProperty("texture", "#texture");
        o.add("size", numArr(w, h));
        o.addProperty("anchor_from", "top_left");
        o.addProperty("anchor_to", "top_left");
        o.addProperty("layer", 2);
        o.addProperty("allow_clipping", false);
        o.addProperty("$kz_row_code|default", "(('%.18s' * #kz_cln) - ('%.12s' * #kz_cln))");
        JsonArray b = new JsonArray();
        b.add(srcBind(global, "always_when_visible"));
        b.add(viewBind(cleanExpr, "#kz_cln", "always_when_visible"));
        b.add(viewBind("$kz_row_code", "#kz_code", "always_when_visible"));
        b.add(viewBind("(('textures/kz_tt/p' + #kz_code) - '\u00A7')", "#texture", "always_when_visible"));
        o.add("bindings", b);
        return o;
    }

    private static JsonObject buildTtText(boolean global) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "label");
        o.addProperty("text", "#kz_raw");
        JsonArray col = new JsonArray(); col.add(1); col.add(1); col.add(1);
        o.add("color", col);
        o.addProperty("shadow", true);
        o.addProperty("localize", false);
        o.addProperty("line_padding", 0);
        o.add("size", strArr("default", "default"));
        o.addProperty("anchor_from", "top_left");
        o.addProperty("anchor_to", "top_left");
        o.addProperty("layer", 1);
        o.addProperty("allow_clipping", true);
        JsonArray b = new JsonArray();
        b.add(srcBind(global, "always_when_visible"));
        o.add("bindings", b);
        return o;
    }

    private static JsonObject buildTtClip() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "panel");
        o.addProperty("clips_children", true);
        o.addProperty("anchor_from", "top_left");
        o.addProperty("anchor_to", "top_left");
        o.addProperty("layer", 4);
        o.addProperty("allow_clipping", false);
        return o;
    }

    private static JsonObject buildTtBg(boolean global) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "image");
        o.addProperty("texture", "textures/kz_tt/bg");
        o.add("size", strArr("100%c + 16px", "100%c + 19px"));
        o.add("offset", numArr(-4, -4));
        o.addProperty("anchor_from", "top_left");
        o.addProperty("anchor_to", "top_left");
        o.addProperty("layer", 1);
        o.addProperty("allow_clipping", false);

        JsonObject mClip = new JsonObject();
        mClip.addProperty("type", "panel");
        mClip.addProperty("clips_children", true);
        mClip.addProperty("allow_clipping", false);
        mClip.add("size", strArr("100%c", "100%c - 9px"));
        mClip.add("offset", numArr(12, 15));
        mClip.addProperty("anchor_from", "top_left");
        mClip.addProperty("anchor_to", "top_left");
        JsonObject mTxt = new JsonObject();
        mTxt.add("offset", numArr(0, -9));
        mTxt.addProperty("alpha", 0);
        JsonArray mk = new JsonArray();
        mk.add(refObj("kz_measure@common." + (global ? "kz_tt_text_g" : "kz_tt_text"), mTxt));
        mClip.add("controls", mk);

        JsonArray kids = new JsonArray();
        kids.add(refObj("kz_measure_clip", mClip));
        o.add("controls", kids);
        return o;
    }

    private static JsonObject buildTtRoot(boolean global) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "panel");
        o.add("size", numArr(1, 1));
        o.addProperty("layer", 60);
        o.addProperty("allow_clipping", false);
        o.addProperty("anchor_from", "top_left");
        o.addProperty("anchor_to", "top_left");
        if (!global) {
            o.addProperty("$kz_src_type|default", "collection");
            o.addProperty("$kz_src_name|default", "#hover_text");
            o.addProperty("$kz_follow|default", true);
            o.addProperty("follows_cursor", "$kz_follow");
            o.add("offset", numArr(12, -12));
        } else {
            o.add("offset", numArr(-80, -140));
            o.addProperty("visible", false);
        }
        JsonArray b = new JsonArray();
        b.add(srcBind(global, "always"));
        b.add(viewBind("(not ((('%.96s' * #kz_raw) - '" + SENTINEL + "') = ('%.96s' * #kz_raw)))", "#visible", "always"));
        o.add("bindings", b);

        JsonArray kids = new JsonArray();
        kids.add(refObj("kz_bg@common." + (global ? "kz_tt_bg_g" : "kz_tt_bg"), new JsonObject()));

        String rowTpl = global ? "common.kz_tt_row_g" : "common.kz_tt_row";
        for (int r = 0; r < ROWS; r++) {
            int s = 12 + r * 6;
            int e = s + 6;
            int y = (r == 0) ? -12 : ((r - 1) * 10);
            JsonObject row = new JsonObject();
            row.add("offset", numArr(-4, y));
            row.addProperty("$kz_row_code", "(('%." + e + "s' * #kz_cln) - ('%." + s + "s' * #kz_cln))");
            kids.add(refObj("kz_r" + r + "@" + rowTpl, row));
        }

        String txtTpl = global ? "common.kz_tt_text_g" : "common.kz_tt_text";
        JsonObject c0 = new JsonObject();
        c0.add("size", numArr(480, 10));
        c0.add("offset", numArr(8, 0));
        JsonObject t0 = new JsonObject(); t0.add("offset", numArr(0, 0));
        JsonArray c0k = new JsonArray(); c0k.add(refObj("kz_t0@" + txtTpl, t0));
        c0.add("controls", c0k);
        kids.add(refObj("kz_c0@common.kz_tt_clip", c0));

        JsonObject c1 = new JsonObject();
        c1.add("size", numArr(480, 316));
        c1.add("offset", numArr(8, 11));
        JsonObject t1 = new JsonObject(); t1.add("offset", numArr(0, -9));
        JsonArray c1k = new JsonArray(); c1k.add(refObj("kz_t1@" + txtTpl, t1));
        c1.add("controls", c1k);
        kids.add(refObj("kz_c1@common.kz_tt_clip", c1));

        o.add("controls", kids);
        return o;
    }

    private static JsonObject buildHighlightSlotPanel(boolean hasV2, boolean hasStyles, boolean hasCards) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "panel");
        JsonArray kids = new JsonArray();

        JsonObject hl = new JsonObject();
        JsonObject van = new JsonObject();
        van.addProperty("type", "panel");
        van.addProperty("allow_clipping", false);
        JsonArray vb = new JsonArray();
        JsonObject s1 = new JsonObject();
        s1.addProperty("binding_type", "collection");
        s1.addProperty("binding_name", "#hover_text");
        s1.addProperty("binding_name_override", "#kz_raw");
        s1.addProperty("binding_collection_name", "$item_collection_name");
        s1.addProperty("binding_condition", "always");
        vb.add(s1);
        vb.add(viewBind(noAnyCustomExpr("#kz_raw", hasV2, hasStyles, hasCards), "#visible", "always"));
        van.add("bindings", vb);

        JsonObject ht = new JsonObject();
        ht.addProperty("layer", 29);
        ht.addProperty("$hover_text_binding_name|default", "#hover_text");
        JsonArray htb = new JsonArray();
        JsonObject hb = new JsonObject();
        hb.addProperty("binding_name", "$hover_text_binding_name");
        hb.addProperty("binding_name_override", "#hover_text");
        hb.addProperty("binding_type", "collection");
        hb.addProperty("binding_collection_name", "$item_collection_name");
        htb.add(hb);
        ht.add("bindings", htb);
        JsonArray vk = new JsonArray(); vk.add(refObj("hover_text@common.hover_text", ht));
        van.add("controls", vk);

        JsonArray hlk = new JsonArray(); hlk.add(refObj("kz_vanilla_tt", van));
        hl.add("controls", hlk);
        JsonArray hlb = new JsonArray();
        JsonObject bnd = new JsonObject();
        bnd.addProperty("binding_name", "#show_persistent_bundle_hover_text");
        bnd.addProperty("binding_name_override", "#visible");
        hlb.add(bnd);
        hl.add("bindings", hlb);
        kids.add(refObj("highlight@common.highlight_slot", hl));

        JsonObject wb = new JsonObject();
        wb.add("bindings", hlb.deepCopy());
        kids.add(refObj("white_border@common.white_border_slot", wb));
        if (hasV2) kids.add(refObj("kz_tt@common.kz_tt_root", new JsonObject()));
        if (hasStyles) kids.add(refObj("kz_styles@common.kz_style_root", new JsonObject()));
        if (hasCards) kids.add(refObj("kz_cards@common.kz_card_root", new JsonObject()));
        kids.add(refObj("kz_rpg@common.kz_rpg_root", new JsonObject()));

        p.add("controls", kids);
        return p;
    }

    private static JsonObject buildSelectedItemDetails(boolean hasV2, boolean hasStyles, boolean hasCards) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "panel");
        p.addProperty("anchor_to", "bottom_middle");
        p.addProperty("anchor_from", "bottom_middle");
        p.add("size", strArr("100%c", "100%c"));
        p.addProperty("offset", "$offset");
        p.addProperty("layer", 30);
        JsonArray defOff = new JsonArray(); defOff.add(0); defOff.add("-16px");
        p.add("$offset|default", defOff);
        p.addProperty("$alpha_anim|default", "@common.anim_item_details_alpha");
        JsonArray kids = new JsonArray();
        kids.add(refObj("item_panel_image@common.item_panel_image", new JsonObject()));
        if (hasV2) kids.add(refObj("kz_tt@common.kz_tt_root_g", new JsonObject()));
        if (hasStyles) kids.add(refObj("kz_styles@common.kz_style_root_g", new JsonObject()));
        if (hasCards) kids.add(refObj("kz_cards@common.kz_card_root_g", new JsonObject()));
        kids.add(refObj("kz_rpg@common.kz_rpg_root_g", new JsonObject()));
        p.add("controls", kids);
        JsonArray b = new JsonArray();
        JsonObject b1 = new JsonObject();
        b1.addProperty("binding_name", "#recipe_details_label");
        b1.addProperty("binding_name_override", "#visible");
        b.add(b1);
        p.add("bindings", b);
        return p;
    }

    private static JsonObject buildItemPanelImage(boolean hasV2, boolean hasStyles, boolean hasCards) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "image");
        p.add("size", strArr("100%c + 8px", "100%c + 8px"));
        p.addProperty("layer", 30);
        p.addProperty("alpha", "$alpha_anim");
        p.addProperty("texture", "textures/ui/purpleBorder");
        JsonArray kids = new JsonArray();
        kids.add(refObj("item_text_label@common.item_text_label", new JsonObject()));
        p.add("controls", kids);
        JsonArray b = new JsonArray();
        JsonObject b1 = new JsonObject(); b1.addProperty("binding_name", "#selected_hover_text");
        b.add(b1);
        b.add(viewBind(noAnyCustomExpr("#selected_hover_text", hasV2, hasStyles, hasCards), "#visible", null));
        p.add("bindings", b);
        return p;
    }

    private static JsonObject srcBind(boolean global, String cond) {
        JsonObject o = new JsonObject();
        if (global) {
            o.addProperty("binding_type", "global");
            o.addProperty("binding_name", "#selected_hover_text");
            o.addProperty("binding_name_override", "#kz_raw");
        } else {
            o.addProperty("binding_type", "$kz_src_type");
            o.addProperty("binding_name", "$kz_src_name");
            o.addProperty("binding_name_override", "#kz_raw");
            o.addProperty("binding_collection_name", "$item_collection_name");
        }
        if (cond != null) o.addProperty("binding_condition", cond);
        return o;
    }

    private static JsonObject collBind(String name) {
        JsonObject o = new JsonObject();
        o.addProperty("binding_type", "collection");
        o.addProperty("binding_collection_name", "$item_collection_name");
        o.addProperty("binding_name", name);
        return o;
    }

    private static JsonObject viewBind(String src, String dst, String cond) {
        JsonObject o = new JsonObject();
        o.addProperty("binding_type", "view");
        o.addProperty("source_property_name", src);
        o.addProperty("target_property_name", dst);
        if (cond != null) o.addProperty("binding_condition", cond);
        return o;
    }

    private static BufferedImage readImage(PackAssetSource assets, String fileRef) {
        byte[] bytes = assets.readTextureBytes(fileRef);
        if (bytes == null) {
            String[] nsF = PackAssetSource.splitId(fileRef);
            String texPath = "assets/" + nsF[0] + "/textures/" + nsF[1];
            if (!texPath.endsWith(".png")) texPath += ".png";
            bytes = assets.readBytes(texPath);
        }
        return decodePng(bytes);
    }

    private static BufferedImage decodePng(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] makeTransparentPng(int w, int h) {
        return toPng(new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB));
    }

    /** Java 1.20+ authentic tooltip dark background with purple inner border. */
    private static byte[] makeTooltipBgPng() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(16, 0, 16, 240));
        g.fillRoundRect(0, 0, 16, 16, 3, 3);
        g.setPaint(new GradientPaint(0, 1, new Color(80, 0, 255, 96), 0, 14, new Color(40, 0, 127, 96)));
        g.drawRect(1, 1, 13, 13);
        g.dispose();
        return toPng(img);
    }

    private static byte[] toPng(BufferedImage img) {
        try {
            return CompactPngEncoder.encode(img);
        } catch (IOException e) {
            return new byte[0];
        }
    }

    private static String str(JsonObject o, String k) {
        return (o != null && o.has(k) && o.get(k).isJsonPrimitive()) ? o.get(k).getAsString() : "";
    }

    private static int intOr(JsonObject o, String k, int def) {
        return (o != null && o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber())
                ? o.get(k).getAsInt() : def;
    }

    private static JsonObject refObj(String key, JsonObject body) {
        JsonObject o = new JsonObject();
        o.add(key, body);
        return o;
    }

    private static JsonArray strArr(String... vals) {
        JsonArray a = new JsonArray();
        for (String v : vals) a.add(v);
        return a;
    }

    private static JsonArray numArr(int... vals) {
        JsonArray a = new JsonArray();
        for (int v : vals) a.add(v);
        return a;
    }
}
