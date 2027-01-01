package kz.kaizercore;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Self-contained high-resolution Bedrock HUD minimap (up to 122x122 sub-pixel font-glyph tiles) generated as a
 * lightweight deterministic {@code .mcpack} and delivered automatically via {@link GeyserPacks}.
 *
 * <p>Automatically scans installed Geyser and KaizerCore resource packs and picks 5 unoccupied Private Use Area
 * ({@code 0xE2..0xF3}) glyph pages (1,280 colours: 10x12x10 RGB cube + 79 dedicated outline/pin/mob/terrain tones).
 * Using PUA pages ensures Bedrock RenderDragon renders them as true-color sprite sheets without applying text
 * contrast sharpening at fractional mobile UI scales (60% / 100%), while reserving {@code E0..E1} (vanilla/IA)
 * and {@code F4..F8} (worldmap) and skipping any pages already used by ItemsAdder/Nexo/Oraxen/CraftEngine.</p>
 *
 * <p>Supports three selectable quality tiers inside one pack: {@link Quality#HIGH} (122x122, 2x2 sub-pixels per block
 * for full 8x8..12x12 mob silhouettes), {@link Quality#MEDIUM} (82x82), and {@link Quality#NORMAL} (61x61).</p>
 */
final class BedrockMinimapPack {

    enum Quality {
        NORMAL("normal", "qN", 61, 5, 0.142, 0.15, 0.12, true),
        MEDIUM("medium", "qM", 82, 6, 0.1056, 0.11, 0.0, false),
        HIGH("high", "qH", 122, 8, 0.071, 0.075, 0.0, false);

        final String name;
        final String token;
        final int size;
        final int faceEight;
        final double scale;
        final double fillDx;
        final double fillDy;
        final boolean fourLayer;

        Quality(String name, String token, int size, int faceEight, double scale, double fillDx, double fillDy, boolean fourLayer) {
            this.name = name;
            this.token = token;
            this.size = size;
            this.faceEight = faceEight;
            this.scale = scale;
            this.fillDx = fillDx;
            this.fillDy = fillDy;
            this.fourLayer = fourLayer;
        }

        static Quality parse(String s, Quality def) {
            if (s == null || s.isBlank()) return def;
            return switch (s.trim().toLowerCase(Locale.ROOT)) {
                case "normal", "low", "61", "light" -> NORMAL;
                case "medium", "med", "82" -> MEDIUM;
                case "high", "hd", "sharp", "122", "ultra" -> HIGH;
                default -> def;
            };
        }
    }

    static final int BASE_ACROSS = 61;
    static final int DIRS = 32;
    static final String MARK = "KZMH";
    static final String OFF = MARK + "OFF";

    /** Stable pack UUIDs so Bedrock caches the tiny ~65 KB pack across reconnects. */
    private static final String HEADER_UUID = "6d2c1b7e-48e9-4c72-9a1e-8c4f1d2e9b01";
    private static final String MODULE_UUID = "6d2c1b7e-48e9-4c72-9a1e-8c4f1d2e9b02";

    private static final int PAGE_COUNT = 5;
    private static final int TOTAL_SLOTS = PAGE_COUNT * 256; // 1280
    private static final int[] PUA_CANDIDATES = {
            0xF3, 0xF2, 0xF1, 0xEF, 0xEE, 0xED, 0xEC, 0xEB, 0xEA, 0xE9, 0xE8, 0xE7, 0xE6, 0xE5, 0xE4, 0xE3, 0xE2, 0xF0
    };
    private static final int[] FALLBACK_CANDIDATES = {0xE1, 0xE0, 0xA0, 0xA1, 0xA2, 0xA3, 0x12};
    private static final Pattern GLYPH_FILE = Pattern.compile("(?i)(?:^|.*/)font/glyph_([0-9a-f]{2})\\.png$");
    private static final Pattern GLYPH_NAME = Pattern.compile("(?i)^glyph_([0-9a-f]{2})\\.png$");

    private static volatile int[] activePages = {0xF3, 0xF2, 0xF1, 0xEF, 0xEE};
    private static final int[] PALETTE = buildPalette();
    private static final char[] CACHE_555 = new char[1 << 15];
    private static volatile char unexploredChar = slotChar(0);

    private static final int[][] CIRCLE_TRIM = new int[Quality.values().length][];
    static {
        for (Quality q : Quality.values()) {
            int n = q.size;
            int[] trim = new int[n];
            double center = (n - 1) / 2.0;
            double radUnits = (n / 2.0 - 0.3) * 10.0;
            for (int row = 0; row < n; row++) {
                double dyUnits = (row - center) * 10.0;
                double dxUnits = Math.sqrt(Math.max(0.0, radUnits * radUnits - dyUnits * dyUnits));
                int t = (int) Math.ceil(center - dxUnits / 10.0);
                trim[row] = Math.max(0, Math.min(n / 2 - 3, t));
            }
            CIRCLE_TRIM[q.ordinal()] = trim;
        }
    }

    /** Crisp 5x5 and 7x7 home drop-pin sprites: k=dark outline, c=pin colour, w=specular white center. */
    private static final String[] PIN_SMALL = {".kkk.", "kcwck", "kccck", ".kck.", "..k.."};
    private static final String[] PIN_LARGE = {"..kkk..", ".kccck.", "kccwcck", "kccwcck", ".kccck.", "..kck..", "...k..."};

    private BedrockMinimapPack() {}

    /** Generates (or updates only when bytes differ) plugins/KaizerCore/packs/kaizer_minimap.mcpack. */
    static Path ensurePack(KaizerCorePlugin plugin) throws IOException {
        selectSafePages(plugin);
        Path out = plugin.getDataFolder().toPath().resolve("packs").resolve("kaizer_minimap.mcpack");
        Map<String, byte[]> files = new LinkedHashMap<>();
        int defY = (plugin.hud() != null && plugin.hud().enabled()) ? 40 : 6;
        org.bukkit.configuration.file.YamlConfiguration hudCfg = plugin.hud() != null ? plugin.hud().config() : null;
        if (hudCfg != null && hudCfg.getBoolean("minimap.hd", false) && hudCfg.contains("minimap.offset-y")) {
            defY = hudCfg.getInt("minimap.offset-y", defY);
        }
        int offsetY = plugin.getConfig().getInt("minimap.offset-y", defY);
        files.put("manifest.json", manifestJson().getBytes(StandardCharsets.UTF_8));
        files.put("ui/_ui_defs.json", "{\"ui_defs\":[\"ui/kz_hmap.json\"]}\n".getBytes(StandardCharsets.UTF_8));
        files.put("ui/hud_screen.json", hudScreenJson().getBytes(StandardCharsets.UTF_8));
        files.put("ui/kz_hmap.json", hmapUiJson(offsetY).getBytes(StandardCharsets.UTF_8));

        // 5 auto-safe PUA 512x512 font glyph sheets (9x10 solid cell per 32x32 slot)
        int[] pages = activePages;
        for (int p = 0; p < pages.length; p++) {
            String name = String.format("font/glyph_%02X.png", pages[p]);
            files.put(name, buildGlyphSheet(p));
        }

        // Anti-aliased frames, backdrops, and 32 smooth directional arrows
        files.put("textures/kz_hmap/disc.png", buildDiscPng());
        files.put("textures/kz_hmap/ring.png", buildRingPng());
        files.put("textures/kz_hmap/bg.png", buildSquareBgPng());
        files.put("textures/kz_hmap/frame.png", buildSquareFramePng());
        for (int d = 0; d < DIRS; d++) {
            files.put(String.format("textures/kz_hmap/arrow_%02d.png", d), buildArrowPng(d));
        }

        GeyserPacks.writeZip(out, files);
        return out;
    }

    /** Returns the currently active hex glyph page list, e.g. {@code "F3, F2, F1, EF, EE"}. */
    static String activePagesSummary() {
        int[] pages = activePages;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pages.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(String.format("%02X", pages[i]));
        }
        return sb.toString();
    }

    private static synchronized void selectSafePages(KaizerCorePlugin plugin) {
        Set<Integer> occupied = new HashSet<>();
        occupied.add(0xE0);
        occupied.add(0xE1);
        for (int p = 0xF4; p <= 0xF8; p++) occupied.add(p);

        File pluginsDir = plugin.getDataFolder().getParentFile();
        File[] packDirs = {
                new File(pluginsDir, "Geyser-Spigot/packs"),
                new File(pluginsDir, "geyser-velocity/packs"),
                new File(pluginsDir, "Geyser-BungeeCord/packs"),
                new File(plugin.getDataFolder(), "packs")
        };
        for (File dir : packDirs) {
            scanPackDir(dir, occupied);
        }

        int[] chosen = new int[PAGE_COUNT];
        int count = 0;
        for (int cand : PUA_CANDIDATES) {
            if (count >= PAGE_COUNT) break;
            if (!occupied.contains(cand)) {
                chosen[count++] = cand;
                occupied.add(cand);
            }
        }
        for (int cand : FALLBACK_CANDIDATES) {
            if (count >= PAGE_COUNT) break;
            if (!occupied.contains(cand)) {
                chosen[count++] = cand;
                occupied.add(cand);
            }
        }
        activePages = chosen;
        Arrays.fill(CACHE_555, '\0');
        unexploredChar = slotChar(0);
    }

    private static void scanPackDir(File dir, Set<Integer> occupied) {
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String name = f.getName();
            if ("kaizer_minimap.mcpack".equalsIgnoreCase(name)) continue;
            if (f.isDirectory()) {
                File fontDir = new File(f, "font");
                File[] glyphs = fontDir.isDirectory() ? fontDir.listFiles() : null;
                if (glyphs != null) {
                    for (File g : glyphs) {
                        Matcher m = GLYPH_NAME.matcher(g.getName());
                        if (m.matches()) occupied.add(Integer.parseInt(m.group(1), 16));
                    }
                }
            } else if (name.matches("(?i).*[.](zip|mcpack)$")) {
                try (ZipFile z = new ZipFile(f)) {
                    Enumeration<? extends ZipEntry> en = z.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        if (e.isDirectory()) continue;
                        Matcher m = GLYPH_FILE.matcher(e.getName().replace('\\', '/'));
                        if (m.matches()) occupied.add(Integer.parseInt(m.group(1), 16));
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /* ───────────── live subtitle builder ───────────── */

    /** 32-direction index clockwise from North (0 = N, 8 = E, 16 = S, 24 = W). */
    static int dir32(float yaw) {
        double a = ((yaw + 180.0) % 360.0 + 360.0) % 360.0;
        return ((int) Math.round(a / (360.0 / DIRS))) % DIRS;
    }

    /** Renders the HD minimap subtitle string for a Bedrock player at the selected quality and zoom. */
    static String buildPayload(
            KaizerCorePlugin plugin, HudMap map, Player p,
            boolean circle, boolean rightSide, Quality quality, int zoom
    ) {
        Location loc = p.getLocation();
        World w = p.getWorld();
        int size = quality.size;
        int zoomBlocks = Math.max(1, Math.min(4, zoom));
        int across = BASE_ACROSS * zoomBlocks;
        int blocks = Math.max(1, Math.round((float) across / size));
        int repeat = Math.max(1, size / across);
        int side = size / repeat;
        int halfSide = side / 2;
        int leftCell = Math.floorDiv(loc.getBlockX(), blocks) - halfSide;
        int topCell = Math.floorDiv(loc.getBlockZ(), blocks) - halfSide;
        double leftWorld = (double) leftCell * blocks;
        double topWorld = (double) topCell * blocks;
        double tilesPerBlock = (double) repeat / blocks;

        int band = map.band(w, loc.getY());
        MapRenderer.Sampler sampler = map.renderer().sampler(w, band);
        boolean rich = map.richColors();

        // Sample terrain aligned to world block squares (eliminates shimmer while walking)
        int[][] land = new int[side][side];
        for (int r = 0; r < side; r++) {
            int bz = (topCell + r) * blocks + blocks / 2;
            int[] row = land[r];
            for (int c = 0; c < side; c++) {
                int bx = (leftCell + c) * blocks + blocks / 2;
                row[c] = rich ? sampler.cellRgb(bx, bz, blocks) : MapRenderer.paletteRgb(sampler.pixel(bx, bz));
            }
        }

        int[] trimArr = CIRCLE_TRIM[quality.ordinal()];
        int[][] rgb = new int[size][size];
        if (repeat == 1) {
            for (int r = 0; r < size; r++) {
                int trim = circle ? trimArr[r] : 0;
                System.arraycopy(land[r], trim, rgb[r], trim, size - 2 * trim);
            }
        } else {
            for (int r = 0; r < size; r++) {
                int trim = circle ? trimArr[r] : 0;
                int[] src = land[Math.min(side - 1, r / repeat)];
                int[] dst = rgb[r];
                for (int c = trim; c < size - trim; c++) {
                    dst[c] = src[Math.min(side - 1, c / repeat)];
                }
            }
        }

        double center = (size - 1) / 2.0;

        // Nearby animal, mob, and player authentic pixel-art silhouettes at full sub-pixel resolution!
        if (map.showEntities() && map.layerOn(p.getUniqueId(), "entities")) {
            double leftCells = leftWorld / blocks;
            double topCells = topWorld / blocks;
            int cap = Math.min(quality == Quality.HIGH ? 24 : 18, map.maxEntities());
            List<MapEntities.Entry> ents = MapEntities.collect(
                    p, w, band, leftCells, topCells, side, side, blocks, repeat, loc.getX(), loc.getZ(), cap);
            double maxRadSq = Math.pow((size / 2.0 - (quality == Quality.HIGH ? 6.5 : 4.5)) * 10.0, 2);
            int margin = quality == Quality.HIGH ? 5 : 3;
            for (MapEntities.Entry en : ents) {
                int ec = (int) Math.floor((en.x() - leftWorld) * tilesPerBlock);
                int er = (int) Math.floor((en.z() - topWorld) * tilesPerBlock);
                if (circle) {
                    double dx = (ec - center) * 10.0, dy = (er - center) * 10.0;
                    if (dx * dx + dy * dy > maxRadSq) continue;
                } else if (ec < margin || ec >= size - margin || er < margin || er >= size - margin) {
                    continue;
                }
                int[][] face = MapEntities.faceGrid(plugin, p, en, quality.faceEight, null);
                int top = er - face.length / 2, left = ec - face[0].length / 2;
                for (int fr = 0; fr < face.length; fr++) {
                    int gr = top + fr;
                    if (gr < 0 || gr >= size) continue;
                    int trim = circle ? trimArr[gr] : 0;
                    for (int fc = 0; fc < face[fr].length; fc++) {
                        int gc = left + fc;
                        if (gc < trim || gc >= size - trim) continue;
                        int argb = face[fr][fc];
                        if ((argb >>> 24) >= 128) rgb[gr][gc] = argb & 0xFFFFFF;
                    }
                }
            }
        }

        // Home pins on top of terrain & faces so homes always stand out clearly
        String[] pinShape = quality == Quality.HIGH ? PIN_LARGE : PIN_SMALL;
        double pinRadSq = Math.pow((size / 2.0 - 3.5) * 10.0, 2);
        for (Homes.Home h : map.homesOf(p)) {
            if (!h.world().equalsIgnoreCase(w.getName())) continue;
            int hc = (int) Math.floor((h.x() - leftWorld) * tilesPerBlock);
            int hr = (int) Math.floor((h.z() - topWorld) * tilesPerBlock);
            if (circle) {
                double dx = (hc - center) * 10.0, dy = (hr - center) * 10.0;
                if (dx * dx + dy * dy > pinRadSq) continue;
            } else if (hc < 3 || hc >= size - 3 || hr < pinShape.length || hr >= size - 1) {
                continue;
            }
            stampPin(rgb, size, circle ? trimArr : null, hc, hr, HudMap.HOME_COLOR, pinShape);
        }

        // Encode glyph rows + blank spacer line + hidden token footer
        StringBuilder sb = new StringBuilder(size * (size + 1) + 24);
        for (int r = 0; r < size; r++) {
            int trim = circle ? trimArr[r] : 0;
            int[] row = rgb[r];
            for (int c = trim; c < size - trim; c++) {
                int col = row[c];
                sb.append(col < 0 ? unexploredChar : tile(col));
            }
            sb.append('\n');
        }
        int dir = dir32(loc.getYaw());
        sb.append('\n')
                .append(MARK)
                .append(circle ? "sC" : "sQ")
                .append(rightSide ? "pR" : "pL")
                .append(quality.token)
                .append('d')
                .append(dir < 10 ? "0" : "")
                .append(dir);
        return sb.toString();
    }

    private static void stampPin(int[][] rgb, int size, int[] trimArr, int cx, int tipY, int pinColor, String[] shape) {
        int halfW = shape[0].length() / 2;
        for (int y = 0; y < shape.length; y++) {
            int gr = tipY - shape.length + 1 + y;
            if (gr < 0 || gr >= size) continue;
            int trim = trimArr != null ? trimArr[gr] : 0;
            String line = shape[y];
            for (int x = 0; x < line.length(); x++) {
                char ch = line.charAt(x);
                if (ch == '.') continue;
                int gc = cx - halfW + x;
                if (gc < trim || gc >= size - trim) continue;
                rgb[gr][gc] = ch == 'k' ? 0x181818 : ch == 'w' ? 0xFFFFFF : pinColor;
            }
        }
    }

    /* ───────────── 1,280-colour auto-safe PUA palette ───────────── */

    private static char slotChar(int index) {
        return (char) ((activePages[index >> 8] << 8) | (index & 0xFF));
    }

    static char tile(int rgb) {
        int key = ((rgb >> 19 & 31) << 10) | ((rgb >> 11 & 31) << 5) | (rgb >> 3 & 31);
        char cached = CACHE_555[key];
        if (cached != 0) return cached;
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int best = 1;
        long bestDist = Long.MAX_VALUE;
        for (int i = 1; i < PALETTE.length; i++) {
            int p = PALETTE[i];
            long dr = r - ((p >> 16) & 255);
            long dg = g - ((p >> 8) & 255);
            long db = b - (p & 255);
            long d = 3 * dr * dr + 6 * dg * dg + 2 * db * db;
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        char ch = slotChar(best);
        CACHE_555[key] = ch;
        return ch;
    }

    private static int[] buildPalette() {
        int[] pal = new int[TOTAL_SLOTS];
        pal[0] = 0x161B24;
        int idx = 1;
        for (int ri = 0; ri < 10; ri++) {
            int r = (int) Math.round(ri * 255.0 / 9.0);
            for (int gi = 0; gi < 12; gi++) {
                int g = (int) Math.round(gi * 255.0 / 11.0);
                for (int bi = 0; bi < 10; bi++) {
                    int b = (int) Math.round(bi * 255.0 / 9.0);
                    pal[idx++] = (r << 16) | (g << 8) | b;
                }
            }
        }
        int[] extras = {
                0x0E1014, 0x141418, 0x262626, 0x3A3A3A, 0xFFFFFF, 0xF2F4F8, 0xDCDCDC, 0xB8B8B8,
                0xD83828, 0xFF961E, 0xFFB54A, 0xFF3C3C, 0xFFD83C, 0x46D25A, 0x3CA0FF, 0xBE6EFF,
                // Signature mob & skin tones
                0xF1A5A8, 0xE58B90, 0xC96C72, 0x443626, 0x6B543D, 0x9C8368, 0xE8E4DC, 0xD2CCC0,
                0x4AB344, 0x348E30, 0x4B7540, 0x3B5E32, 0xF2C224, 0xD89E14, 0xE07A28, 0xC45E18,
                0xE8A820, 0xDFC0A8, 0xBD8B72, 0xA07058, 0xCC33FF, 0x8F1AD6, 0xC8C8C8, 0x625042,
                // Lush natural biome greens, warm sands, and translucent water gradient stops
                0x76B041, 0x699E3A, 0x5B8C34, 0x4F7C2E, 0x446E2A, 0x396025, 0x89BC4A, 0x98C554,
                0x5A8F4A, 0x4D7F44, 0x3F6C3A, 0x628A38, 0x7A9C3E, 0x92A842, 0xB2A852, 0xC4B45E,
                0xE5D89B, 0xD4C584, 0xC0B070, 0xD29C58, 0xB87E40, 0x9E6434, 0x86502C, 0x704224,
                0x4B96E8, 0x3D84D8, 0x3272C4, 0x2960AE, 0x224E96, 0x1C3F7E, 0x173268, 0x3496B8,
                0x2B7E9E, 0x44B4C8, 0x7E98A8, 0x6A7E8C, 0x566470, 0x888C92, 0xA0A6AE
        };
        for (int c : extras) {
            if (idx < TOTAL_SLOTS) pal[idx++] = c;
        }
        while (idx < TOTAL_SLOTS) pal[idx++] = 0x161B24;
        return pal;
    }

    /* ───────────── PNG generators (pure Java, deterministic) ───────────── */

    /**
     * 512x512 Bedrock PUA glyph sheet: 9x10 solid cell inside each 32x32 slot.
     * Bedrock measures PUA glyph dimensions 1:1 with PNG pixels: 9px wide (+1px spacing = 10 text units)
     * by 10px tall (= exact 10 text-unit vertical line pitch) -> razor-sharp 1:1 square pixels with
     * zero vertical overhang or cross-page drips between rows.
     */
    private static byte[] buildGlyphSheet(int pageIndex) throws IOException {
        BufferedImage img = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
        int base = pageIndex * 256;
        for (int slot = 0; slot < 256; slot++) {
            int argb = 0xFF000000 | PALETTE[base + slot];
            int gx = (slot & 15) * 32;
            int gy = (slot >> 4) * 32;
            for (int y = 0; y < 10; y++) {
                for (int x = 0; x < 9; x++) {
                    img.setRGB(gx + x, gy + y, argb);
                }
            }
        }
        return encodePng(img);
    }

    private static byte[] buildDiscPng() throws IOException {
        int n = 192;
        double c = n / 2.0;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double d = Math.hypot(x + 0.5 - c, y + 0.5 - c);
                if (d <= 88.5) {
                    img.setRGB(x, y, 0xF0141820);
                } else if (d <= 95.5) {
                    double t = 1.0 - (d - 88.5) / 7.0;
                    int a = clamp255(t * t * 140.0);
                    img.setRGB(x, y, (a << 24) | 0x080A0E);
                }
            }
        }
        return encodePng(img);
    }

    private static byte[] buildRingPng() throws IOException {
        int n = 192;
        double c = n / 2.0;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double dx = x + 0.5 - c, dy = y + 0.5 - c;
                double d = Math.hypot(dx, dy);
                double inMask = clamp01(d - 81.3);
                double outMask = clamp01(92.0 - d);
                double ringA = Math.min(inMask, outMask);
                if (ringA <= 0.0) {
                    if (d > 76.0 && d <= 81.3) {
                        double v = (d - 76.0) / 5.3;
                        int a = clamp255(v * v * 90.0);
                        img.setRGB(x, y, (a << 24) | 0x0A0D12);
                    }
                    continue;
                }
                double light = (-dx * 0.7 - dy * 0.7) / Math.max(1.0, d);
                int r, g, b;
                if (d >= 89.6) {
                    r = 16; g = 20; b = 28;
                } else if (d <= 83.2) {
                    int boost = (int) Math.round(light * 22);
                    r = clamp255(86 + boost);
                    g = clamp255(102 + boost);
                    b = clamp255(126 + boost);
                } else {
                    double mid = 1.0 - Math.abs((d - 86.4) / 3.2);
                    int base = (int) Math.round(38 + mid * 20 + light * 16);
                    r = clamp255(base);
                    g = clamp255(base + 7);
                    b = clamp255(base + 18);
                }
                int a = clamp255(ringA * 255.0);
                img.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return encodePng(img);
    }

    private static byte[] buildSquareBgPng() throws IOException {
        int n = 192;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double sd = roundedBoxSd(x + 0.5 - 96.0, y + 0.5 - 96.0, 90.0, 90.0, 12.0);
                if (sd <= 0.0) {
                    img.setRGB(x, y, 0xF0141820);
                } else if (sd <= 6.0) {
                    double t = 1.0 - sd / 6.0;
                    int a = clamp255(t * t * 140.0);
                    img.setRGB(x, y, (a << 24) | 0x080A0E);
                }
            }
        }
        return encodePng(img);
    }

    private static byte[] buildSquareFramePng() throws IOException {
        int n = 192;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double px = x + 0.5 - 96.0, py = y + 0.5 - 96.0;
                double outerSd = roundedBoxSd(px, py, 91.5, 91.5, 13.0);
                double innerSd = roundedBoxSd(px, py, 82.0, 82.0, 5.0);
                double outMask = clamp01(0.5 - outerSd);
                double inMask = clamp01(innerSd + 0.5);
                double alpha = Math.min(outMask, inMask);
                if (alpha <= 0.0) {
                    if (innerSd > -5.0 && innerSd <= -0.5) {
                        double v = (innerSd + 5.0) / 4.5;
                        int a = clamp255(v * v * 80.0);
                        img.setRGB(x, y, (a << 24) | 0x0A0D12);
                    }
                    continue;
                }
                double light = (-px - py) / 140.0;
                int r, g, b;
                if (outerSd > -2.0) {
                    r = 16; g = 20; b = 28;
                } else if (innerSd < 1.8) {
                    int boost = (int) Math.round(light * 20);
                    r = clamp255(86 + boost);
                    g = clamp255(102 + boost);
                    b = clamp255(126 + boost);
                } else {
                    int base = (int) Math.round(48 + light * 16);
                    r = clamp255(base);
                    g = clamp255(base + 7);
                    b = clamp255(base + 18);
                }
                img.setRGB(x, y, (clamp255(alpha * 255.0) << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return encodePng(img);
    }

    private static byte[] buildArrowPng(int dir) throws IOException {
        int outSize = 36;
        int hi = outSize * 4;
        BufferedImage big = new BufferedImage(hi, hi, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = big.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double cx = hi / 2.0, cy = hi / 2.0;
        g2.rotate(dir * (Math.PI * 2.0 / DIRS), cx, cy);

        int[] ox = {(int) cx, (int) (cx + 11.2 * 4), (int) cx, (int) (cx - 11.2 * 4)};
        int[] oy = {(int) (cy - 14.8 * 4), (int) (cy + 12.2 * 4), (int) (cy + 6.4 * 4), (int) (cy + 12.2 * 4)};
        g2.setColor(new Color(18, 22, 30, 255));
        g2.fillPolygon(ox, oy, 4);

        // Kaizer signature crisp white pointer
        int[] ix = {(int) cx, (int) (cx + 8.4 * 4), (int) cx, (int) (cx - 8.4 * 4)};
        int[] iy = {(int) (cy - 11.0 * 4), (int) (cy + 9.0 * 4), (int) (cy + 4.0 * 4), (int) (cy + 9.0 * 4)};
        g2.setColor(new Color(255, 255, 255, 255));
        g2.fillPolygon(ix, iy, 4);

        // Subtle cool-silver bevel on right wing for 3D crispness
        int[] sx = {(int) cx, (int) (cx + 8.4 * 4), (int) cx};
        int[] sy = {(int) (cy - 11.0 * 4), (int) (cy + 9.0 * 4), (int) (cy + 4.0 * 4)};
        g2.setColor(new Color(203, 213, 225, 255));
        g2.fillPolygon(sx, sy, 3);
        g2.dispose();

        BufferedImage small = new BufferedImage(outSize, outSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D sg = small.createGraphics();
        sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        sg.drawImage(big, 0, 0, outSize, outSize, null);
        sg.dispose();
        return encodePng(small);
    }

    private static double roundedBoxSd(double px, double py, double bx, double by, double r) {
        double qx = Math.abs(px) - bx + r;
        double qy = Math.abs(py) - by + r;
        return Math.hypot(Math.max(qx, 0.0), Math.max(qy, 0.0)) + Math.min(Math.max(qx, qy), 0.0) - r;
    }

    private static double clamp01(double v) { return v < 0.0 ? 0.0 : Math.min(1.0, v); }

    private static int clamp255(double v) { return Math.max(0, Math.min(255, (int) Math.round(v))); }

    private static byte[] encodePng(BufferedImage img) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "PNG", bos);
        return bos.toByteArray();
    }

    /* ───────────── Bedrock JSON UI ───────────── */

    private static String manifestJson() {
        return "{\n"
                + "  \"format_version\": 2,\n"
                + "  \"header\": {\n"
                + "    \"name\": \"KaizerCore HD Minimap\",\n"
                + "    \"description\": \"Auto-safe PUA HD Bedrock Minimap (61/82/122) by KaizerCore\",\n"
                + "    \"uuid\": \"" + HEADER_UUID + "\",\n"
                + "    \"version\": [1, 0, 10],\n"
                + "    \"min_engine_version\": [1, 20, 0]\n"
                + "  },\n"
                + "  \"modules\": [\n"
                + "    {\n"
                + "      \"type\": \"resources\",\n"
                + "      \"uuid\": \"" + MODULE_UUID + "\",\n"
                + "      \"version\": [1, 0, 10]\n"
                + "    }\n"
                + "  ]\n"
                + "}\n";
    }

    private static String hudScreenJson() {
        return "{\n"
                + "  \"namespace\": \"hud\",\n"
                + "  \"hud_title_text\": {\n"
                + "    \"bindings\": [\n"
                + "      { \"binding_name\": \"#hud_title_text_string\", \"binding_type\": \"global\" },\n"
                + "      { \"binding_name\": \"#hud_subtitle_text_string\", \"binding_type\": \"global\" },\n"
                + "      {\n"
                + "        \"binding_type\": \"view\",\n"
                + "        \"source_property_name\": \"(((#hud_title_text_string - '@zelisce') = #hud_title_text_string) and ((#hud_title_text_string - '@kz') = #hud_title_text_string) and ((#hud_subtitle_text_string - 'KZMg') = #hud_subtitle_text_string) and ((#hud_subtitle_text_string - 'KZMH') = #hud_subtitle_text_string))\",\n"
                + "        \"target_property_name\": \"#visible\"\n"
                + "      }\n"
                + "    ]\n"
                + "  },\n"
                + "  \"root_panel\": {\n"
                + "    \"modifications\": [\n"
                + "      { \"array_name\": \"controls\", \"operation\": \"insert_back\", \"value\": { \"kz_hmap_store@kaizer_hmap.store\": {} } },\n"
                + "      { \"array_name\": \"controls\", \"operation\": \"insert_back\", \"value\": { \"kz_hmap_root@kaizer_hmap.root\": {} } }\n"
                + "    ]\n"
                + "  }\n"
                + "}\n";
    }

    private static String mapLabelJson(String name, double scale, double dx, double dy, int layer) {
        return "              { \"" + name + "\": {\n"
                + "                \"type\": \"label\",\n"
                + "                \"text\": \"#map_text\",\n"
                + "                \"size\": [240, 140],\n"
                + "                \"anchor_from\": \"top_middle\",\n"
                + "                \"anchor_to\": \"top_middle\",\n"
                + "                \"offset\": [" + dx + ", " + dy + "],\n"
                + "                \"text_alignment\": \"center\",\n"
                + "                \"font_scale_factor\": " + scale + ",\n"
                + "                \"localize\": false,\n"
                + "                \"enable_profanity_filter\": false,\n"
                + "                \"shadow\": false,\n"
                + "                \"color\": [1, 1, 1],\n"
                + "                \"layer\": " + layer + ",\n"
                + "                \"bindings\": [\n"
                + "                  { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"#s\", \"target_property_name\": \"#map_text\" }\n"
                + "                ]\n"
                + "              } }";
    }

    private static String qualityLayerPanel(Quality q) {
        StringBuilder controls = new StringBuilder();
        if (q.fourLayer) {
            controls.append(mapLabelJson("fill_xy", q.scale, q.fillDx, q.fillDy, 1)).append(",\n");
            controls.append(mapLabelJson("fill_y", q.scale, 0, q.fillDy, 2)).append(",\n");
            controls.append(mapLabelJson("fill_x", q.scale, q.fillDx, 0, 3)).append(",\n");
            controls.append(mapLabelJson("front", q.scale, 0, 0, 4));
        } else {
            // 2-layer crisp gapless fill for 82x82 & 122x122 (half the GPU cost of 4-layer)
            controls.append(mapLabelJson("fill_x", q.scale, q.fillDx, 0, 1)).append(",\n");
            controls.append(mapLabelJson("front", q.scale, 0, 0, 2));
        }
        return "          { \"tier_" + q.name + "\": {\n"
                + "            \"type\": \"panel\",\n"
                + "            \"size\": [\"100%\", \"100%\"],\n"
                + "            \"bindings\": [\n"
                + "              { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - '" + q.token + "') = #s))\", \"target_property_name\": \"#visible\" }\n"
                + "            ],\n"
                + "            \"controls\": [\n"
                + controls + "\n"
                + "            ]\n"
                + "          } }";
    }

    private static String hmapUiJson(int offsetY) {
        StringBuilder arrows = new StringBuilder();
        for (int d = 0; d < DIRS; d++) {
            String ds = d < 10 ? "0" + d : String.valueOf(d);
            if (d > 0) arrows.append(",\n");
            arrows.append("      { \"arr_").append(ds).append("\": {\n")
                    .append("        \"type\": \"image\",\n")
                    .append("        \"texture\": \"textures/kz_hmap/arrow_").append(ds).append("\",\n")
                    .append("        \"size\": [12, 12],\n")
                    .append("        \"anchor_from\": \"center\",\n")
                    .append("        \"anchor_to\": \"center\",\n")
                    .append("        \"layer\": 12,\n")
                    .append("        \"bindings\": [\n")
                    .append("          { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - 'd").append(ds).append("') = #s))\", \"target_property_name\": \"#visible\" }\n")
                    .append("        ]\n")
                    .append("      } }");
        }

        StringBuilder tiers = new StringBuilder();
        Quality[] qs = Quality.values();
        for (int i = 0; i < qs.length; i++) {
            if (i > 0) tiers.append(",\n");
            tiers.append(qualityLayerPanel(qs[i]));
        }

        return "{\n"
                + "  \"namespace\": \"kaizer_hmap\",\n"
                + "  \"store\": {\n"
                + "    \"type\": \"panel\",\n"
                + "    \"size\": [0, 0],\n"
                + "    \"property_bag\": { \"#kzh_saved\": \"\" },\n"
                + "    \"bindings\": [\n"
                + "      { \"binding_name\": \"#hud_subtitle_text_string\", \"binding_type\": \"global\" },\n"
                + "      {\n"
                + "        \"binding_name\": \"#hud_subtitle_text_string\",\n"
                + "        \"binding_name_override\": \"#kzh_saved\",\n"
                + "        \"binding_type\": \"global\",\n"
                + "        \"binding_condition\": \"visibility_changed\"\n"
                + "      },\n"
                + "      {\n"
                + "        \"binding_type\": \"view\",\n"
                + "        \"source_property_name\": \"((not (#hud_subtitle_text_string = #kzh_saved)) and (not ((#hud_subtitle_text_string - 'KZMH') = #hud_subtitle_text_string)))\",\n"
                + "        \"target_property_name\": \"#visible\"\n"
                + "      }\n"
                + "    ]\n"
                + "  },\n"
                + "  \"widget\": {\n"
                + "    \"type\": \"panel\",\n"
                + "    \"size\": [96, 96],\n"
                + "    \"controls\": [\n"
                + "      { \"bg_circle\": {\n"
                + "        \"type\": \"image\",\n"
                + "        \"texture\": \"textures/kz_hmap/disc\",\n"
                + "        \"size\": [96, 96],\n"
                + "        \"anchor_from\": \"center\",\n"
                + "        \"anchor_to\": \"center\",\n"
                + "        \"layer\": 1,\n"
                + "        \"bindings\": [\n"
                + "          { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - 'sC') = #s))\", \"target_property_name\": \"#visible\" }\n"
                + "        ]\n"
                + "      } },\n"
                + "      { \"bg_square\": {\n"
                + "        \"type\": \"image\",\n"
                + "        \"texture\": \"textures/kz_hmap/bg\",\n"
                + "        \"size\": [96, 96],\n"
                + "        \"anchor_from\": \"center\",\n"
                + "        \"anchor_to\": \"center\",\n"
                + "        \"layer\": 1,\n"
                + "        \"bindings\": [\n"
                + "          { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - 'sQ') = #s))\", \"target_property_name\": \"#visible\" }\n"
                + "        ]\n"
                + "      } },\n"
                + "      { \"clip\": {\n"
                + "        \"type\": \"panel\",\n"
                + "        \"size\": [86.6, 86.6],\n"
                + "        \"anchor_from\": \"center\",\n"
                + "        \"anchor_to\": \"center\",\n"
                + "        \"clips_children\": true,\n"
                + "        \"layer\": 2,\n"
                + "        \"controls\": [\n"
                + tiers + "\n"
                + "        ]\n"
                + "      } },\n"
                + "      { \"ring_circle\": {\n"
                + "        \"type\": \"image\",\n"
                + "        \"texture\": \"textures/kz_hmap/ring\",\n"
                + "        \"size\": [96, 96],\n"
                + "        \"anchor_from\": \"center\",\n"
                + "        \"anchor_to\": \"center\",\n"
                + "        \"layer\": 10,\n"
                + "        \"bindings\": [\n"
                + "          { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - 'sC') = #s))\", \"target_property_name\": \"#visible\" }\n"
                + "        ]\n"
                + "      } },\n"
                + "      { \"frame_square\": {\n"
                + "        \"type\": \"image\",\n"
                + "        \"texture\": \"textures/kz_hmap/frame\",\n"
                + "        \"size\": [96, 96],\n"
                + "        \"anchor_from\": \"center\",\n"
                + "        \"anchor_to\": \"center\",\n"
                + "        \"layer\": 10,\n"
                + "        \"bindings\": [\n"
                + "          { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - 'sQ') = #s))\", \"target_property_name\": \"#visible\" }\n"
                + "        ]\n"
                + "      } },\n"
                + arrows + ",\n"
                + "      { \"compass_n\": {\n"
                + "        \"type\": \"label\", \"text\": \"N\", \"localize\": false, \"shadow\": true,\n"
                + "        \"color\": [1.0, 0.38, 0.34], \"font_scale_factor\": 0.56, \"layer\": 14,\n"
                + "        \"anchor_from\": \"top_middle\", \"anchor_to\": \"top_middle\", \"offset\": [0, 1]\n"
                + "      } },\n"
                + "      { \"compass_s\": {\n"
                + "        \"type\": \"label\", \"text\": \"S\", \"localize\": false, \"shadow\": true,\n"
                + "        \"color\": [0.94, 0.96, 1.0], \"font_scale_factor\": 0.52, \"layer\": 14,\n"
                + "        \"anchor_from\": \"bottom_middle\", \"anchor_to\": \"bottom_middle\", \"offset\": [0, -1]\n"
                + "      } },\n"
                + "      { \"compass_e\": {\n"
                + "        \"type\": \"label\", \"text\": \"E\", \"localize\": false, \"shadow\": true,\n"
                + "        \"color\": [0.94, 0.96, 1.0], \"font_scale_factor\": 0.52, \"layer\": 14,\n"
                + "        \"anchor_from\": \"right_middle\", \"anchor_to\": \"right_middle\", \"offset\": [-1.5, 0]\n"
                + "      } },\n"
                + "      { \"compass_w\": {\n"
                + "        \"type\": \"label\", \"text\": \"W\", \"localize\": false, \"shadow\": true,\n"
                + "        \"color\": [0.94, 0.96, 1.0], \"font_scale_factor\": 0.52, \"layer\": 14,\n"
                + "        \"anchor_from\": \"left_middle\", \"anchor_to\": \"left_middle\", \"offset\": [1.5, 0]\n"
                + "      } }\n"
                + "    ]\n"
                + "  },\n"
                + "  \"root\": {\n"
                + "    \"type\": \"panel\",\n"
                + "    \"size\": [\"100%\", \"100%\"],\n"
                + "    \"layer\": 32,\n"
                + "    \"controls\": [\n"
                + "      { \"hmap_holder\": {\n"
                + "        \"type\": \"panel\",\n"
                + "        \"size\": [\"100%\", \"100%\"],\n"
                + "        \"bindings\": [\n"
                + "          {\n"
                + "            \"binding_type\": \"view\",\n"
                + "            \"source_control_name\": \"kz_hmap_store\",\n"
                + "            \"source_property_name\": \"(#kzh_saved - '§r')\",\n"
                + "            \"target_property_name\": \"#s\"\n"
                + "          },\n"
                + "          {\n"
                + "            \"binding_type\": \"view\",\n"
                + "            \"source_property_name\": \"((not ((#s - 'KZMH') = #s)) and ((#s - 'KZMHOFF') = #s))\",\n"
                + "            \"target_property_name\": \"#visible\"\n"
                + "          }\n"
                + "        ],\n"
                + "        \"controls\": [\n"
                + "          { \"corner_right@kaizer_hmap.widget\": {\n"
                + "            \"anchor_from\": \"top_right\",\n"
                + "            \"anchor_to\": \"top_right\",\n"
                + "            \"offset\": [-6, " + offsetY + "],\n"
                + "            \"bindings\": [\n"
                + "              { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - 'pR') = #s))\", \"target_property_name\": \"#visible\" }\n"
                + "            ]\n"
                + "          } },\n"
                + "          { \"corner_left@kaizer_hmap.widget\": {\n"
                + "            \"anchor_from\": \"top_left\",\n"
                + "            \"anchor_to\": \"top_left\",\n"
                + "            \"offset\": [6, " + offsetY + "],\n"
                + "            \"bindings\": [\n"
                + "              { \"binding_type\": \"view\", \"source_control_name\": \"hmap_holder\", \"source_property_name\": \"(not ((#s - 'pL') = #s))\", \"target_property_name\": \"#visible\" }\n"
                + "            ]\n"
                + "          } }\n"
                + "        ]\n"
                + "      } }\n"
                + "    ]\n"
                + "  }\n"
                + "}\n";
    }
}
