package kz.kaizercore;

import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Rich terrain colour palette for KaizerCore maps: authentic per-block Minecraft texture colours
 * ({@code /minimap/blocks.txt}), biome grass/foliage/water/dry tinting ({@code /minimap/biomes.txt}),
 * translucent depth-blended water over the seabed, crisp north-west directional hill-shading, and
 * compact RGB565 storage.
 *
 * <p>Block/biome colour tables and NW relief shading curve adapted with permission from yaayaas9/BedrockMinimap.</p>
 */
final class MapPalette {

    private static final byte TINT_NONE = 0;
    private static final byte TINT_GRASS = 1;
    private static final byte TINT_FOLIAGE = 2;
    private static final byte TINT_WATER = 3;
    private static final byte TINT_DRY = 4;

    private record BiomeTint(int grass, int foliage, int water, int dry) {}

    private static final BiomeTint DEFAULT_TINT = new BiomeTint(0x91BD59, 0x77AB2F, 0x3F76E4, 0xA37546);
    private static final Map<String, BiomeTint> BIOMES = new HashMap<>();
    private static final EnumMap<Material, Integer> BLOCK_RGB = new EnumMap<>(Material.class);
    private static final EnumMap<Material, Byte> BLOCK_TINT = new EnumMap<>(Material.class);
    private static final EnumMap<Material, Boolean> SKIP_CLUTTER = new EnumMap<>(Material.class);

    static {
        initClutter();
        loadBiomes();
        loadBlocks();
    }

    private MapPalette() {}

    /** True for non-solid surface clutter (tall grass tufts, ferns, torches, etc.) that adds visual noise. */
    static boolean isClutter(Material m) {
        return Boolean.TRUE.equals(SKIP_CLUTTER.get(m));
    }

    /** True when the material should be traced through as water (including submerged aquatic plants). */
    static boolean isWater(Material m) {
        return m == Material.WATER || m == Material.KELP || m == Material.KELP_PLANT
                || m == Material.SEAGRASS || m == Material.TALL_SEAGRASS || m == Material.BUBBLE_COLUMN;
    }

    /** Unshaded top-face RGB for a block in a biome, or -1 if transparent/air/clutter. */
    static int blockColor(BlockData data, Biome biome) {
        Material m = data.getMaterial();
        if (m.isAir() || isClutter(m)) return -1;
        Integer base = BLOCK_RGB.get(m);
        if (base == null) {
            int mapRgb = data.getMapColor().asRGB();
            if (mapRgb == 0) return -1;
            base = mapRgb;
        }
        Byte tintKind = BLOCK_TINT.get(m);
        if (tintKind == null || tintKind == TINT_NONE) return base;
        BiomeTint t = biomeTint(biome);
        int mul = switch (tintKind) {
            case TINT_GRASS -> t.grass;
            case TINT_FOLIAGE -> t.foliage;
            case TINT_WATER -> t.water;
            default -> t.dry;
        };
        return multiply(base, mul);
    }

    /** Blends biome-tinted water over the seabed colour according to depth (1..24 blocks). */
    static int blendWater(int seabedRgb, Biome biome, int depth) {
        int bed = seabedRgb < 0 ? 0x868686 : seabedRgb;
        int waterRgb = multiply(0xBCBCBC, biomeTint(biome).water);
        int d = Math.max(1, Math.min(24, depth));
        float strength = Math.min(0.93f, 0.52f + d * 0.045f);
        float dark = 1.0f - Math.min(0.30f, d * 0.013f);
        int r = Math.min(255, Math.round(((waterRgb >> 16 & 255) * strength + (bed >> 16 & 255) * (1f - strength)) * dark));
        int g = Math.min(255, Math.round(((waterRgb >> 8 & 255) * strength + (bed >> 8 & 255) * (1f - strength)) * dark));
        int b = Math.min(255, Math.round(((waterRgb & 255) * strength + (bed & 255) * (1f - strength)) * dark));
        return (r << 16) | (g << 8) | b;
    }

    /**
     * Smooth luminous north-west directional relief shading + subtle altitude lift.
     * Light comes from the north-west; higher terrain is gently brighter while valleys stay rich.
     */
    static int shade(int rgb, double slope, double avgY) {
        if (rgb < 0) return -1;
        double clampedSlope = Math.max(-8.0, Math.min(8.0, slope));
        double light = 1.0 + (clampedSlope > 0.0
                ? Math.min(0.20, clampedSlope * 0.06)
                : Math.max(-0.38, clampedSlope * 0.075));
        double alt = Math.max(0.88, Math.min(1.12, 1.0 + (avgY - 70.0) * 0.0022));
        light *= 1.13 * alt;
        int r = Math.min(255, Math.max(0, (int) Math.round((rgb >> 16 & 255) * light)));
        int g = Math.min(255, Math.max(0, (int) Math.round((rgb >> 8 & 255) * light)));
        int b = Math.min(255, Math.max(0, (int) Math.round((rgb & 255) * light)));
        return (r << 16) | (g << 8) | b;
    }

    /** Cleanly buckets RGB colours so each 32x32 Java map tile stays compact (high FPS & small packets). */
    static int quantizeTile(int rgb) {
        if (rgb < 0) return -1;
        int r = ((rgb >> 16 & 255) + 8) / 16 * 16;
        int g = ((rgb >> 8 & 255) + 6) / 12 * 12;
        int b = ((rgb & 255) + 8) / 16 * 16;
        return (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b);
    }

    /** Smooths isolated 1-pixel micro-shade speckles along a tile row to cut text-display strip count. */
    static void calmRow(int[] px, int rowOff, int width) {
        for (int c = 1; c < width; c++) {
            int i = rowOff + c;
            int a = px[i - 1], b = px[i];
            if (a == b || a == 0 || b == 0) continue;
            int dr = Math.abs(((a >> 16) & 255) - ((b >> 16) & 255));
            int dg = Math.abs(((a >> 8) & 255) - ((b >> 8) & 255));
            int db = Math.abs((a & 255) - (b & 255));
            if (dr + dg + db > 28) continue;
            if (c + 2 < width && px[i + 1] == b && px[i + 2] == b) continue;
            px[i] = a;
        }
    }

    /** Packs 24-bit RGB into non-zero 16-bit RGB565 (0 is reserved for unexplored). */
    static short pack565(int rgb) {
        if (rgb < 0) return 0;
        int r = (rgb >> 19) & 31;
        int g = (rgb >> 10) & 63;
        int b = (rgb >> 3) & 31;
        int packed = (r << 11) | (g << 5) | b;
        return (short) (packed == 0 ? 1 : packed);
    }

    /** Unpacks non-zero RGB565 back to 24-bit RGB, or -1 if 0 (unexplored). */
    static int unpack565(short packed) {
        if (packed == 0) return -1;
        int v = packed & 0xFFFF;
        int r = (v >> 11) & 31;
        int g = (v >> 5) & 63;
        int b = v & 31;
        return ((r << 3 | r >> 2) << 16) | ((g << 2 | g >> 4) << 8) | (b << 3 | b >> 2);
    }

    private static int multiply(int a, int b) {
        int r = ((a >> 16 & 255) * (b >> 16 & 255)) / 255;
        int g = ((a >> 8 & 255) * (b >> 8 & 255)) / 255;
        int bl = ((a & 255) * (b & 255)) / 255;
        return (r << 16) | (g << 8) | bl;
    }

    private static BiomeTint biomeTint(Biome biome) {
        if (biome == null) return DEFAULT_TINT;
        String key;
        try {
            key = biome.getKey().getKey().toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return DEFAULT_TINT;
        }
        return BIOMES.getOrDefault(key, DEFAULT_TINT);
    }

    private static void initClutter() {
        String[] names = {
                "short_grass", "tall_grass", "fern", "large_fern", "dead_bush",
                "short_dry_grass", "tall_dry_grass", "bush", "firefly_bush", "leaf_litter",
                "torch", "wall_torch", "soul_torch", "redstone_torch", "cobweb",
                "rail", "powered_rail", "detector_rail", "activator_rail", "tripwire"
        };
        for (String n : names) {
            Material m = Material.matchMaterial(n);
            if (m != null) SKIP_CLUTTER.put(m, Boolean.TRUE);
        }
    }

    private static void loadBiomes() {
        try (InputStream in = MapPalette.class.getResourceAsStream("/minimap/biomes.txt")) {
            if (in == null) return;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] p = line.split(" ");
                    if (p.length < 5) continue;
                    String id = p[0].toLowerCase(Locale.ROOT);
                    int colon = id.indexOf(':');
                    if (colon >= 0) id = id.substring(colon + 1);
                    BIOMES.put(id, new BiomeTint(
                            Integer.parseInt(p[1], 16),
                            Integer.parseInt(p[2], 16),
                            Integer.parseInt(p[3], 16),
                            Integer.parseInt(p[4], 16)));
                }
            }
        } catch (Throwable ignored) {
            // DEFAULT_TINT fallback remains available
        }
    }

    private static void loadBlocks() {
        try (InputStream in = MapPalette.class.getResourceAsStream("/minimap/blocks.txt")) {
            if (in == null) return;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] p = line.split(" ");
                    if (p.length < 3) continue;
                    Material m = Material.matchMaterial(p[0]);
                    if (m == null) continue;
                    BLOCK_RGB.put(m, Integer.parseInt(p[1], 16));
                    char kind = p[2].charAt(0);
                    byte tint = switch (kind) {
                        case 'g' -> TINT_GRASS;
                        case 'f' -> TINT_FOLIAGE;
                        case 'w' -> TINT_WATER;
                        case 'd' -> TINT_DRY;
                        default -> TINT_NONE;
                    };
                    if (tint != TINT_NONE) BLOCK_TINT.put(m, tint);
                }
            }
        } catch (Throwable ignored) {
            // Bukkit MapColor fallback remains available
        }
    }
}
