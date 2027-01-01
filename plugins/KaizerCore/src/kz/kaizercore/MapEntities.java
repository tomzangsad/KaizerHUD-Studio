package kz.kaizercore;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.WaterMob;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nearby mob, animal, and player face sprites rendered on Java and Bedrock maps.
 *
 * <p>Loads authentic Minecraft mob face silhouettes from {@code /minimap/faces.txt} (preserving ears, horns,
 * tentacles, and fins), applies contrast-preserving downscaling when needed, and wraps each silhouette in a
 * crisp 1 px 4-connected outline (dark for animals, crimson red for hostiles, white for players).
 * Mob face dataset &amp; silhouette outline approach adapted with permission from yaayaas9/BedrockMinimap.</p>
 */
final class MapEntities {

    static final int SIZE = 10;
    private static final int OUTLINE_PASSIVE = 0x141418;
    private static final int OUTLINE_HOSTILE = 0xD83828;
    private static final int OUTLINE_PLAYER = 0xFFFFFF;
    private static final int CAVE_Y_RANGE = 24;
    private static final double SAME_TYPE_SPACING_PX = 10.0;
    private static final double ANY_ENTITY_SPACING_PX = 7.0;

    record Entry(String key, double x, double z, boolean isPlayer, String playerName, EntityType type, boolean hostile, double distSq) {}

    /** Raw pixel-art mob/player face (row-major RGB, {@code -1} = transparent). */
    record Face(int width, int height, int[] colors) {
        private static final double STANDS_OUT = 10_000.0;

        /**
         * Contrast-preserving resize where 8 pixels of the original face map to {@code eight} pixels.
         * Pixels that stand out from the face's median colour carry extra weight so eyes and mouths stay sharp.
         */
        Face shrink(int eight) {
            if (eight >= 8) return this;
            int across = Math.max(1, Math.round(width * eight / 8.0f));
            int down = Math.max(1, Math.round(height * eight / 8.0f));
            int[] small = new int[across * down];
            int usual = usualColor();
            for (int i = 0; i < small.length; i++) {
                double left = (double) (i % across) * width / across;
                double right = (double) (i % across + 1) * width / across;
                double top = (double) (i / across) * height / down;
                double bottom = (double) (i / across + 1) * height / down;
                double r = 0, g = 0, b = 0, drawn = 0, all = 0;
                for (int y = (int) top; y < Math.min(height, Math.ceil(bottom)); y++) {
                    for (int x = (int) left; x < Math.min(width, Math.ceil(right)); x++) {
                        int col = colors[y * width + x];
                        if (col >= 0) {
                            double share = (Math.min(right, x + 1) - Math.max(left, x))
                                    * (Math.min(bottom, y + 1) - Math.max(top, y));
                            drawn += share;
                            share *= 1.0 + colorDistSq(col, usual) / STANDS_OUT;
                            r += ((col >> 16) & 255) * share;
                            g += ((col >> 8) & 255) * share;
                            b += (col & 255) * share;
                            all += share;
                        }
                    }
                }
                small[i] = drawn * 2.0 < (right - left) * (bottom - top) || all <= 0.0
                        ? -1
                        : (Math.min(255, (int) (r / all)) << 16)
                          | (Math.min(255, (int) (g / all)) << 8)
                          | Math.min(255, (int) (b / all));
            }
            return new Face(across, down, small);
        }

        private int usualColor() {
            int count = 0;
            for (int c : colors) if (c >= 0) count++;
            if (count == 0) return 0;
            int[] rs = new int[count], gs = new int[count], bs = new int[count];
            int k = 0;
            for (int c : colors) {
                if (c >= 0) {
                    rs[k] = (c >> 16) & 255;
                    gs[k] = (c >> 8) & 255;
                    bs[k] = c & 255;
                    k++;
                }
            }
            Arrays.sort(rs);
            Arrays.sort(gs);
            Arrays.sort(bs);
            int mid = count / 2;
            return (rs[mid] << 16) | (gs[mid] << 8) | bs[mid];
        }

        private static double colorDistSq(int a, int b) {
            int dr = ((a >> 16) & 255) - ((b >> 16) & 255);
            int dg = ((a >> 8) & 255) - ((b >> 8) & 255);
            int db = (a & 255) - (b & 255);
            return (double) dr * dr + (double) dg * dg + (double) db * db;
        }
    }

    private static final EnumMap<EntityType, Face> RAW_FACES = new EnumMap<>(EntityType.class);
    private static final Map<String, int[][]> GRID_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Component> COMPONENT_CACHE = new ConcurrentHashMap<>();

    private static final Face FALLBACK_PASSIVE = fallbackFace(0x74C864, 0xA8E89A, 0x1E261E, 0x56A448);
    private static final Face FALLBACK_WATER = fallbackFace(0x52B4D8, 0x9ADBF2, 0x182630, 0x3A8AB0);
    private static final Face FALLBACK_HOSTILE = fallbackFace(0xD94C4C, 0xF29494, 0x241414, 0x9E2E2E);
    private static final Face FALLBACK_NEUTRAL = fallbackFace(0xE0AE4C, 0xF5D68E, 0x241E14, 0xB8842E);

    static {
        loadFaces();
    }

    private MapEntities() {}

    /**
     * Collects visible nearby players and living entities inside the current map viewport,
     * sorted nearest-first and decluttered by screen spacing.
     */
    static List<Entry> collect(
            Player viewer, World world, int band,
            double leftCells, double topCells, double wCells, double hCells,
            int step, double cellPx, double camX, double camZ, int maxCount
    ) {
        if (world == null || maxCount <= 0) return List.of();
        double minX = leftCells * step;
        double maxX = (leftCells + wCells) * step;
        double minZ = topCells * step;
        double maxZ = (topCells + hCells) * step;
        double viewerY = viewer.getWorld().equals(world) ? viewer.getLocation().getY() : 64.0;
        boolean cave = band != MapRenderer.SURFACE;
        boolean showMobs = step <= 4;

        List<Entry> raw = new ArrayList<>();
        for (Player other : world.getPlayers()) {
            if (other.getUniqueId().equals(viewer.getUniqueId()) || !viewer.canSee(other)) continue;
            Location loc = other.getLocation();
            double x = loc.getX(), z = loc.getZ();
            if (x < minX || x > maxX || z < minZ || z > maxZ) continue;
            if (cave && Math.abs(loc.getY() - viewerY) > CAVE_Y_RANGE) continue;
            double dx = x - camX, dz = z - camZ;
            raw.add(new Entry("p:" + other.getUniqueId(), x, z, true, other.getName(), EntityType.PLAYER, false, dx * dx + dz * dz));
        }

        if (showMobs) {
            double pad = Math.min(256.0, Math.max(wCells, hCells) * step * 0.55);
            double cx = (minX + maxX) * 0.5, cz = (minZ + maxZ) * 0.5;
            double halfX = Math.min(pad, (maxX - minX) * 0.5 + 4.0);
            double halfZ = Math.min(pad, (maxZ - minZ) * 0.5 + 4.0);
            double centerY = cave ? viewerY : 64.0;
            double halfY = cave ? CAVE_Y_RANGE : 260.0;
            for (Entity ent : world.getNearbyEntities(new Location(world, cx, centerY, cz), halfX, halfY, halfZ)) {
                if (!(ent instanceof LivingEntity le) || ent instanceof Player) continue;
                if (le.isInvisible() || le.isDead()) continue;
                EntityType type = ent.getType();
                if (type == EntityType.ARMOR_STAND) continue;
                Location loc = ent.getLocation();
                double x = loc.getX(), z = loc.getZ();
                if (x < minX || x > maxX || z < minZ || z > maxZ) continue;
                if (cave && Math.abs(loc.getY() - viewerY) > CAVE_Y_RANGE) continue;
                double dx = x - camX, dz = z - camZ;
                boolean hostile = isHostile(ent, type);
                raw.add(new Entry("e:" + ent.getEntityId(), x, z, false, "", type, hostile, dx * dx + dz * dz));
            }
        }

        if (raw.isEmpty()) return List.of();
        raw.sort(Comparator.comparingInt((Entry e) -> e.isPlayer() ? 0 : 1).thenComparingDouble(Entry::distSq));

        List<Entry> picked = new ArrayList<>(Math.min(maxCount, raw.size()));
        double[] pxX = new double[maxCount];
        double[] pxY = new double[maxCount];
        double sameSq = SAME_TYPE_SPACING_PX * SAME_TYPE_SPACING_PX;
        double anySq = ANY_ENTITY_SPACING_PX * ANY_ENTITY_SPACING_PX;
        for (Entry cand : raw) {
            if (picked.size() >= maxCount) break;
            double sx = (cand.x / step - leftCells) * cellPx;
            double sy = (cand.z / step - topCells) * cellPx;
            if (!cand.isPlayer) {
                boolean crowded = false;
                for (int i = 0; i < picked.size(); i++) {
                    double dx = sx - pxX[i], dy = sy - pxY[i];
                    double d2 = dx * dx + dy * dy;
                    double minSq = picked.get(i).type == cand.type ? sameSq : anySq;
                    if (d2 < minSq) { crowded = true; break; }
                }
                if (crowded) continue;
            }
            int idx = picked.size();
            pxX[idx] = sx;
            pxY[idx] = sy;
            picked.add(cand);
        }
        return picked;
    }

    /** Returns the rendered map-font sprite for an entity or player face. */
    static Component sprite(KaizerCorePlugin plugin, Player viewer, Entry entry, Key font, Runnable onSkinLoaded) {
        if (entry.isPlayer) {
            return MapText.sprite(faceGrid(plugin, viewer, entry, 8, onSkinLoaded), font);
        }
        String cacheKey = font.asString() + "|" + entry.type.name() + "|" + (entry.hostile ? "H" : "P");
        return COMPONENT_CACHE.computeIfAbsent(cacheKey,
                k -> MapText.sprite(mobOutlined(entry.type, entry.hostile, 8), font));
    }

    /** Returns the full-resolution outlined ARGB pixel grid for an entity or player face. */
    static int[][] faceGrid(KaizerCorePlugin plugin, Player viewer, Entry entry, Runnable onSkinLoaded) {
        return faceGrid(plugin, viewer, entry, 8, onSkinLoaded);
    }

    /** Returns a compact contrast-preserved outlined ARGB grid for smaller minimaps (6/8 scale). */
    static int[][] faceGridSmall(KaizerCorePlugin plugin, Player viewer, Entry entry, Runnable onSkinLoaded) {
        return faceGrid(plugin, viewer, entry, 6, onSkinLoaded);
    }

    /**
     * Returns an outlined ARGB pixel grid for an entity or player face scaled so 8 original pixels map to {@code eight}.
     * Use {@code eight = 8} for high-res (122x122 / 88x88 / world map), {@code 7} for medium (82x82), {@code 6} for normal (61x61).
     */
    static int[][] faceGrid(KaizerCorePlugin plugin, Player viewer, Entry entry, int eight, Runnable onSkinLoaded) {
        if (entry.isPlayer) {
            String name = entry.playerName;
            Skins.Skin skin = Skins.cached(name);
            if (!Skins.fresh(name)) {
                Skins.load(plugin, name, loaded -> {
                    if (onSkinLoaded != null) Sched.entity(plugin, viewer, onSkinLoaded);
                });
            }
            Face head = skinFace(Skins.head(skin, true));
            return outlineGrid(head.shrink(eight), OUTLINE_PLAYER);
        }
        return mobOutlined(entry.type, entry.hostile, eight);
    }

    private static int[][] mobOutlined(EntityType type, boolean hostile, int eight) {
        String key = type.name() + "|" + (hostile ? 'H' : 'P') + "|" + eight;
        return GRID_CACHE.computeIfAbsent(key, k -> {
            Face base = rawFaceOf(type);
            Face scaled = eight >= 8 ? base : base.shrink(eight);
            int outline = hostile ? OUTLINE_HOSTILE : OUTLINE_PASSIVE;
            return outlineGrid(scaled, outline);
        });
    }

    private static Face skinFace(int[][] head8) {
        int h = head8.length, w = head8[0].length;
        int[] cols = new int[w * h];
        for (int r = 0; r < h; r++) {
            for (int c = 0; c < w; c++) {
                int argb = head8[r][c];
                cols[r * w + c] = (argb >>> 24) < 128 ? 0x9C7E62 : (argb & 0xFFFFFF);
            }
        }
        return new Face(w, h, cols);
    }

    /** Wraps any silhouette Face in a crisp 1 px 4-connected outline (keeps horns, ears, tentacles, fins!). */
    private static int[][] outlineGrid(Face face, int outlineRgb) {
        int w = face.width, h = face.height;
        int outW = w + 2, outH = h + 2;
        int[][] out = new int[outH][outW];
        int edgeArgb = 0xFF000000 | (outlineRgb & 0xFFFFFF);
        for (int r = -1; r <= h; r++) {
            for (int c = -1; c <= w; c++) {
                int col = facePixel(face, c, r);
                if (col >= 0) {
                    out[r + 1][c + 1] = 0xFF000000 | col;
                } else if (facePixel(face, c - 1, r) >= 0
                        || facePixel(face, c + 1, r) >= 0
                        || facePixel(face, c, r - 1) >= 0
                        || facePixel(face, c, r + 1) >= 0) {
                    out[r + 1][c + 1] = edgeArgb;
                }
            }
        }
        return out;
    }

    private static int facePixel(Face f, int x, int y) {
        return x < 0 || y < 0 || x >= f.width || y >= f.height ? -1 : f.colors[y * f.width + x];
    }

    private static boolean isHostile(Entity ent, EntityType type) {
        if (ent instanceof Monster || ent instanceof Enemy || ent instanceof Boss) return true;
        String n = type.name();
        return n.equals("SLIME") || n.equals("MAGMA_CUBE") || n.equals("GHAST")
                || n.equals("PHANTOM") || n.equals("SHULKER") || n.equals("HOGLIN")
                || n.equals("ENDER_DRAGON") || n.equals("WITHER");
    }

    private static Face rawFaceOf(EntityType type) {
        Face f = RAW_FACES.get(type);
        if (f != null) return f;
        Class<? extends Entity> cls = type.getEntityClass();
        if (cls != null) {
            if (Monster.class.isAssignableFrom(cls) || Enemy.class.isAssignableFrom(cls)) return FALLBACK_HOSTILE;
            if (WaterMob.class.isAssignableFrom(cls)) return FALLBACK_WATER;
            if (Animals.class.isAssignableFrom(cls)) return FALLBACK_PASSIVE;
        }
        return FALLBACK_NEUTRAL;
    }

    private static void loadFaces() {
        try (InputStream in = MapEntities.class.getResourceAsStream("/minimap/faces.txt")) {
            if (in == null) return;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] parts = line.split(" ");
                    if (parts.length < 3) continue;
                    int width = Integer.parseInt(parts[1]);
                    String hex = parts[2];
                    int count = hex.length() / 6;
                    if (width <= 0 || count <= 0 || count % width != 0) continue;
                    int[] colors = new int[count];
                    for (int i = 0; i < count; i++) {
                        int off = i * 6;
                        colors[i] = hex.charAt(off) == '.' ? -1 : Integer.parseInt(hex, off, off + 6, 16);
                    }
                    Face face = new Face(width, count / width, colors);
                    String name = parts[0].toUpperCase(Locale.ROOT);
                    registerFace(name, face);
                    if ("MOOSHROOM".equals(name)) registerFace("MUSHROOM_COW", face);
                    if ("SNOW_GOLEM".equals(name)) registerFace("SNOWMAN", face);
                }
            }
        } catch (Throwable ignored) {
            // Fallbacks remain available
        }
    }

    private static void registerFace(String enumName, Face face) {
        try {
            RAW_FACES.put(EntityType.valueOf(enumName), face);
        } catch (IllegalArgumentException ignored) {
            // Entity added in a newer Minecraft version than this server
        }
    }

    private static Face fallbackFace(int base, int accent, int eye, int nose) {
        String[] pat = {
                "aaaaaa",
                "abbbba",
                "be..eb",
                "bbbbbb",
                "b.nn.b",
                "bbnnbb"
        };
        int[] cols = new int[36];
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 6; c++) {
                cols[r * 6 + c] = switch (pat[r].charAt(c)) {
                    case 'a' -> accent;
                    case 'e' -> eye;
                    case 'n' -> nose;
                    default -> base;
                };
            }
        }
        return new Face(6, 6, cols);
    }
}
