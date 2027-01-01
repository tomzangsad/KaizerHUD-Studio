package kz.kaizercore;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;

/**
 * Gives the map colour of any block column around the players, the way a vanilla map would. Chunks are read into
 * a colour cache a few per tick and read again after a while or when players break or place blocks; the renderer
 * never loads a chunk. Main thread only (not on Folia: it reads other regions).
 * <p>
 * Layers: {@link #SURFACE} is the view from the sky. In worlds with a roof (the Nether) a cave layer is used
 * instead: band = player Y / 8, and each column is the floor found going down from a little above the player
 * (through the rock they are under, then the air). One cache per world and layer.
 * <p>
 * Explored map: what was read once stays known. Chunks are kept in regions of 32 x 32 chunks, saved to
 * plugins/KaizerCore/maps/&lt;world&gt;/&lt;layer&gt;/&lt;rx&gt;_&lt;rz&gt;.bin (every few minutes and on stop), dropped from memory
 * when nobody looked at them for a while and read back when a map needs them again — so the big map shows every
 * place players have been, even where the chunks are not loaded now.
 */
final class MapRenderer implements Listener {

    /** the layer seen from the sky */
    static final int SURFACE = Integer.MIN_VALUE;

    private static final boolean IS_FOLIA = detectFolia();

    private final KaizerCorePlugin plugin;
    private BukkitTask task;
    private int chunksPerTick = 8;
    private long refreshMs = 30_000L;
    private long revision;

    private record Layer(UUID world, int band) {}

    /* chunk colour cache, per world and layer: primitive long chunk key -> 16x16 columns (no Long boxing / hash collision) */
    private final Map<Layer, LongColsMap> cache = new HashMap<>();
    private final LinkedHashSet<Pending> queue = new LinkedHashSet<>();
    private final Map<Integer, Integer> baseOfRgb = new HashMap<>();
    private int waterBase = -1;

    /* explored map on disk: regions of 32 x 32 chunks */
    private record Region(Layer layer, int rx, int rz) {}
    private final java.util.Set<Region> loaded = new java.util.HashSet<>();
    private final java.util.Set<Region> dirty = new java.util.HashSet<>();
    private final Map<Region, Long> lastUse = new HashMap<>();
    /** regions whose file is being read on another thread: not saved before they are here */
    private final java.util.Set<Region> reading = new java.util.HashSet<>();
    private final Map<Region, Long> regionRevision = new HashMap<>();
    /** seen from far away: one colour per chunk (32 x 32), 1 KB a region, so a wide view needs no full regions in memory */
    private final Map<Region, char[]> far = new HashMap<>();
    private final java.util.Set<Region> farReading = new java.util.HashSet<>();
    private int session;
    /** chunks that were loaded and that no map knows yet (somebody walks there, a pre-generator works), read when there is time */
    private final LinkedHashSet<Pending> learn = new LinkedHashSet<>();
    private boolean learning = true;
    private int learned;
    private Scan scan;
    private long ticks;
    private boolean saveExplored = true;
    private static final long SAVE_EVERY_TICKS = 20L * 60 * 5;
    private static final long FORGET_AFTER_MS = 10L * 60 * 1000;

    private record Pending(Layer layer, long chunk) {
        @Override
        public int hashCode() {
            return LongColsMap.mix(chunk) * 31 + layer.hashCode();
        }
    }

    /** 256 columns of a chunk: map base colour (0 = nothing), height, water depth, and optional RGB565 true colour */
    static final class Cols {
        final byte[] base = new byte[256];
        final short[] height = new short[256];
        final byte[] depth = new byte[256];
        /** Unshaded biome-tinted top-face / depth-blended water RGB565 (0 = unexplored, null on legacy KZM1 chunks) */
        short[] rgb;
        long time;
        /** how the big map draws it (see look): 16 x 16, 8 x 8, 4 x 4, 2 x 2 and 1 x 1 colours, null = not worked out yet */
        char[] look;
        /** shaded true-colour mipmap (16x16, 8x8, 4x4, 2x2, 1x1 RGB ints, -1 = unexplored), null = not worked out yet */
        int[] rgbLook;
    }

    /**
     * Open-addressing primitive {@code long -> Cols} map with 64-bit Fibonacci mixing.
     * Avoids {@code Long} boxing and fixes severe {@code HashMap} bucket treeification caused by
     * {@code Long.hashCode(Chunk.getChunkKey(x, z)) == x ^ z} around spawn.
     */
    private static final class LongColsMap {
        private long[] keys;
        private Cols[] vals;
        private boolean hasZero;
        private Cols zeroVal;
        private int size;
        private int mask;
        private int threshold;

        LongColsMap(int initialCapacity) {
            int cap = 16;
            while (cap < initialCapacity) cap <<= 1;
            keys = new long[cap];
            vals = new Cols[cap];
            mask = cap - 1;
            threshold = (cap * 2) / 3;
        }

        private static int mix(long k) {
            k ^= k >>> 33;
            k *= 0xff51afd7ed558ccdL;
            k ^= k >>> 33;
            k *= 0xc4ceb9fe1a85ec53L;
            return (int) (k ^ (k >>> 33));
        }

        int size() { return size + (hasZero ? 1 : 0); }

        Cols get(long key) {
            if (key == 0L) return hasZero ? zeroVal : null;
            int idx = mix(key) & mask;
            while (true) {
                long k = keys[idx];
                if (k == key) return vals[idx];
                if (k == 0L) return null;
                idx = (idx + 1) & mask;
            }
        }

        void put(long key, Cols val) {
            if (key == 0L) {
                hasZero = true;
                zeroVal = val;
                return;
            }
            if (size >= threshold) rehash();
            int idx = mix(key) & mask;
            while (true) {
                long k = keys[idx];
                if (k == 0L) {
                    keys[idx] = key;
                    vals[idx] = val;
                    size++;
                    return;
                }
                if (k == key) {
                    vals[idx] = val;
                    return;
                }
                idx = (idx + 1) & mask;
            }
        }

        void putIfAbsent(long key, Cols val) {
            if (get(key) == null) put(key, val);
        }

        void remove(long key) {
            if (key == 0L) {
                hasZero = false;
                zeroVal = null;
                return;
            }
            int idx = mix(key) & mask;
            while (true) {
                long k = keys[idx];
                if (k == 0L) return;
                if (k == key) {
                    keys[idx] = 0L;
                    vals[idx] = null;
                    size--;
                    // shift back entries in the same cluster
                    int next = (idx + 1) & mask;
                    while (keys[next] != 0L) {
                        long rk = keys[next];
                        Cols rv = vals[next];
                        keys[next] = 0L;
                        vals[next] = null;
                        int slot = mix(rk) & mask;
                        while (keys[slot] != 0L) slot = (slot + 1) & mask;
                        keys[slot] = rk;
                        vals[slot] = rv;
                        next = (next + 1) & mask;
                    }
                    return;
                }
                idx = (idx + 1) & mask;
            }
        }

        private void rehash() {
            long[] oldK = keys;
            Cols[] oldV = vals;
            int newCap = oldK.length << 1;
            keys = new long[newCap];
            vals = new Cols[newCap];
            mask = newCap - 1;
            threshold = (newCap * 2) / 3;
            for (int i = 0; i < oldK.length; i++) {
                long k = oldK[i];
                if (k != 0L) {
                    int idx = mix(k) & mask;
                    while (keys[idx] != 0L) idx = (idx + 1) & mask;
                    keys[idx] = k;
                    vals[idx] = oldV[i];
                }
            }
        }
    }

    /**
     * Reusable per-frame pixel sampler bound to one world + layer. Caches the layer table, timestamp, last chunk,
     * north chunk, and last 32x32 region so rendering a full minimap or World Map does zero per-pixel allocations
     * and skips redundant north-chunk lookups on 15 of every 16 rows.
     */
    final class Sampler {
        private final World w;
        private final Layer layer;
        private final LongColsMap wc;
        private final long now;
        private int lastChx = Integer.MIN_VALUE, lastChz = Integer.MIN_VALUE;
        private Cols lastCols;
        private int lastNChx = Integer.MIN_VALUE, lastNChz = Integer.MIN_VALUE;
        private Cols lastNCols;
        private int lastRx = Integer.MIN_VALUE, lastRz = Integer.MIN_VALUE;
        /** big maps: region files are read on another thread, only loaded chunks are asked for, water without its pattern */
        private boolean big;
        /** a form shows what is known now and nothing later: until then files are read at once */
        private long waitUntil;
        private Region farRegion;
        private char[] farChunks;

        Sampler(World w, Layer layer, LongColsMap wc, long now) {
            this.w = w;
            this.layer = layer;
            this.wc = wc;
            this.now = now;
        }

        private Cols fetchChunk(int chx, int chz) {
            int rx = chx >> 5, rz = chz >> 5;
            long key = Chunk.getChunkKey(chx, chz);
            Cols c = wc.get(key);
            if (rx != lastRx || rz != lastRz) {
                lastRx = rx;
                lastRz = rz;
                Region rg = new Region(layer, rx, rz);
                lastUse.put(rg, now);
                if (big && saveExplored && System.nanoTime() > waitUntil) readRegion(rg);
                else if (c == null && saveExplored && loaded.add(rg)) {
                    loadRegion(rg, wc);
                    c = wc.get(key);
                }
            } else if (c == null && saveExplored && (!big || System.nanoTime() <= waitUntil)) {
                Region rg = new Region(layer, rx, rz);
                if (loaded.add(rg)) {
                    loadRegion(rg, wc);
                    c = wc.get(key);
                }
            }
            if ((c == null || now - c.time > refreshMs) && (c == null && !big || c != null && c.time > 0 && !big || w.isChunkLoaded(chx, chz))) {
                queue.add(new Pending(layer, key));
            }
            return c;
        }

        int pixel(int bx, int bz) {
            int chx = bx >> 4, chz = bz >> 4;
            Cols c;
            if (chx == lastChx && chz == lastChz) {
                c = lastCols;
            } else {
                c = fetchChunk(chx, chz);
                lastChx = chx;
                lastChz = chz;
                lastCols = c;
            }
            if (c == null) return 0;
            int lx = bx & 15, lz = bz & 15;
            int i = (lz << 4) | lx;
            int base = c.base[i] & 0xFF;
            if (base == 0) return 0;
            int shade;
            if (base == waterBase) {
                double v = c.depth[i] * 0.1 + (big ? 0.1 : ((bx + bz) & 1) * 0.2);
                shade = v < 0.5 ? 2 : v > 0.9 ? 0 : 1;
            } else {
                Cols n;
                if (lz != 0) {
                    n = c;
                } else {
                    int nchz = chz - 1;
                    if (chx == lastNChx && nchz == lastNChz) {
                        n = lastNCols;
                    } else {
                        n = fetchChunk(chx, nchz);
                        lastNChx = chx;
                        lastNChz = nchz;
                        lastNCols = n;
                    }
                }
                if (n == null) {
                    shade = 1;
                } else {
                    int j = (((bz - 1) & 15) << 4) | lx;
                    double v = (c.height[i] - n.height[j]) * 4.0 / 5 + (big ? 0 : (((bx + bz) & 1) - 0.5) * 0.4);
                    shade = v > 0.6 ? 2 : v < -0.6 ? 0 : 1;
                }
            }
            return (base << 2) + shade;
        }

        /**
         * Colour number (see {@link #lookRgb}) of one cell of {@code step} x {@code step} blocks (1, 2, 4, 8 or 16) whose
         * first block is (bx, bz), a multiple of step: what most of it is, lit by how the land rises there. 0 = not known.
         */
        int cell(int bx, int bz, int step) {
            int chx = bx >> 4, chz = bz >> 4;
            if (step == 16) return chunk(chx, chz);
            Cols c;
            if (chx == lastChx && chz == lastChz) c = lastCols;
            else {
                c = fetchChunk(chx, chz);
                lastChx = chx;
                lastChz = chz;
                lastCols = c;
            }
            if (c == null) return 0;
            if (c.look == null) c.look = lookAt(chx, chz, c);
            return c.look[LOOK_AT[Integer.numberOfTrailingZeros(step)] + ((bz & 15) / step) * (16 / step) + (bx & 15) / step];
        }

        /** the same for a whole chunk, without its region in memory */
        private int chunk(int chx, int chz) {
            long key = Chunk.getChunkKey(chx, chz);
            Cols c = wc.get(key);
            if ((c == null || now - c.time > refreshMs) && w.isChunkLoaded(chx, chz)) queue.add(new Pending(layer, key));
            if (c != null) {
                if (c.look == null) c.look = lookAt(chx, chz, c);
                return c.look[340];
            }
            int rx = chx >> 5, rz = chz >> 5;
            if (farRegion == null || farRegion.rx() != rx || farRegion.rz() != rz) {
                farRegion = new Region(layer, rx, rz);
                farChunks = far.get(farRegion);
                if (farChunks == null && saveExplored) readFar(java.util.List.of(farRegion));
            }
            return farChunks == null ? 0 : farChunks[((chz & 31) << 5) | (chx & 31)];
        }

        /**
         * Rich 24-bit RGB colour of one cell of {@code step} x {@code step} blocks (1, 2, 4, 8 or 16) with
         * biome tinting, translucent depth-blended water, and north-west relief shading. Returns -1 if unexplored.
         */
        int cellRgb(int bx, int bz, int step) {
            int chx = bx >> 4, chz = bz >> 4;
            if (step == 16) {
                long key = Chunk.getChunkKey(chx, chz);
                Cols c = wc.get(key);
                if ((c == null || now - c.time > refreshMs) && w.isChunkLoaded(chx, chz)) queue.add(new Pending(layer, key));
                if (c != null) {
                    if (c.rgb != null) {
                        if (c.rgbLook == null) c.rgbLook = rgbLookAt(chx, chz, c);
                        return c.rgbLook[340];
                    }
                    if (c.look == null) c.look = lookAt(chx, chz, c);
                    return lookRgb(c.look[340]);
                }
                return lookRgb(chunk(chx, chz));
            }
            Cols c;
            if (chx == lastChx && chz == lastChz) c = lastCols;
            else {
                c = fetchChunk(chx, chz);
                lastChx = chx;
                lastChz = chz;
                lastCols = c;
            }
            if (c == null) return -1;
            int idx = LOOK_AT[Integer.numberOfTrailingZeros(step)] + ((bz & 15) / step) * (16 / step) + (bx & 15) / step;
            if (c.rgb != null) {
                if (c.rgbLook == null) c.rgbLook = rgbLookAt(chx, chz, c);
                return c.rgbLook[idx];
            }
            if (c.look == null) c.look = lookAt(chx, chz, c);
            return lookRgb(c.look[idx]);
        }

        /** Single-block rich 24-bit RGB colour (for small Java minimaps), -1 if unexplored. */
        int pixelRgb(int bx, int bz) {
            return cellRgb(bx, bz, 1);
        }

        private char[] lookAt(int chx, int chz, Cols c) {
            if (waterBase < 0) waterBase = baseOf(Material.WATER.createBlockData());
            return look(c, wc.get(Chunk.getChunkKey(chx, chz - 1)), wc.get(Chunk.getChunkKey(chx - 1, chz)), waterBase);
        }

        private int[] rgbLookAt(int chx, int chz, Cols c) {
            if (waterBase < 0) waterBase = baseOf(Material.WATER.createBlockData());
            return rgbLook(c, wc.get(Chunk.getChunkKey(chx, chz - 1)), wc.get(Chunk.getChunkKey(chx - 1, chz)), waterBase);
        }

        /** A cell of any size from 16 blocks up (a power of two) around the block (x, z): the middle of the ring around the sharp map */
        int far(int x, int z, int step) {
            if (step <= 16) return cell(Math.floorDiv(x, step) * step, Math.floorDiv(z, step) * step, step);
            // four chunks out of the square say enough: the colour two of them share, else the first that is known
            int q = step / 4, a = 0;
            int[] v = {chunk((x - q) >> 4, (z - q) >> 4), chunk((x + q) >> 4, (z + q) >> 4), chunk((x + q) >> 4, (z - q) >> 4), chunk((x - q) >> 4, (z + q) >> 4)};
            for (int i = 0; i < 4; i++) {
                if (v[i] == 0) continue;
                if (a == 0) a = v[i];
                for (int k = i + 1; k < 4; k++) if (v[k] / SHADES == v[i] / SHADES) return v[i];
            }
            return a;
        }

    }

    /* ───────────── how the big map looks ───────────── */

    /** shades of every colour, dark to light (water: deep to shallow) */
    static final int SHADES = 5;
    private static final int[] LOOK_AT = {0, 256, 320, 336, 340};
    /** the further away, the flatter the land would look */
    private static final double[] RELIEF = {1, 1.5, 2.2, 3, 4};
    static final double[] LIGHT = {0.72, 0.84, 0.94, 1.03, 1.13};
    /** the game's map colours are made for paper: softer ones for what there is most of. {map colour, rgb}, gs_worldmap.js has the same */
    static final int[][] SOFT = {{1, 0x7DB04A}, {2, 0xEBDDA0}, {4, 0xF0641E}, {5, 0xA5C4F5}, {7, 0x3F7F35}, {8, 0xF4F8FB}, {9, 0xA9AFBC}, {10, 0x9A7450}, {11, 0x85878B}, {13, 0x9C7F4E}, {27, 0x6E8A3C}};
    static final int WATER_COLOUR = 12;
    static final int[] WATER = {0x2B4F9E, 0x3159AE, 0x3A66BF, 0x4877CF, 0x5C8FDD};
    private static int[] lookRgb;

    /** RGB of a colour number (map colour * SHADES + shade), -1 = nothing */
    static int lookRgb(int number) {
        int[] all = lookRgb;
        if (all == null) {
            all = new int[64 * SHADES];
            for (int b = 0; b < 64; b++) for (int s = 0; s < SHADES; s++) {
                int rgb = b == 0 ? -1 : paletteRgb((b << 2) + 2);
                for (int[] soft : SOFT) if (soft[0] == b) rgb = soft[1];
                if (b == WATER_COLOUR) rgb = WATER[s];
                else if (rgb >= 0) {
                    int r = lit(rgb >> 16 & 255, s), g = lit(rgb >> 8 & 255, s), bl = lit(rgb & 255, s);
                    rgb = r << 16 | g << 8 | bl;
                }
                all[b * SHADES + s] = rgb;
            }
            lookRgb = all;
        }
        return number < SHADES || number >= all.length ? -1 : all[number];
    }

    private static int lit(int v, int shade) { return Math.min(255, (int) Math.round(v * LIGHT[shade])); }

    /**
     * A chunk as colour numbers: 16 x 16 cells of one block, then 8 x 8, 4 x 4, 2 x 2, 1 x 1. A cell is what most of it
     * is; its light is how the land rises there on average, seen with the sun in the north-west, so hills and valleys
     * show in every size. Water is lighter where it is shallow. north / west: the chunks beside it, null = not known.
     */
    static char[] look(Cols c, Cols north, Cols west, int water) {
        char[] out = new char[341];
        double[] rise = new double[256];
        for (int i = 0; i < 256; i++) {
            int base = c.base[i] & 0xFF;
            if (base == 0) continue;
            if (base == water) { rise[i] = c.depth[i]; continue; }
            int h = c.height[i], hn = i >= 16 ? c.height[i - 16] : north != null && north.base[i + 240] != 0 ? north.height[i + 240] : h;
            int hw = (i & 15) != 0 ? c.height[i - 1] : west != null && west.base[i + 15] != 0 ? west.height[i + 15] : h;
            rise[i] = Math.max(-3, Math.min(3, h - hn)) + 0.5 * Math.max(-3, Math.min(3, h - hw));
        }
        int[] many = new int[64];
        int at = 0;
        for (int step = 1, size = 0; step <= 16; step *= 2, size++) {
            for (int z = 0; z < 16; z += step) for (int x = 0; x < 16; x += step) {
                int best = 0;
                for (int dz = 0; dz < step; dz++) for (int dx = 0; dx < step; dx++) {
                    int b = c.base[((z + dz) << 4) | (x + dx)] & 63;
                    if (++many[b] > many[best]) best = b;
                }
                double sum = 0;
                for (int dz = 0; dz < step; dz++) for (int dx = 0; dx < step; dx++) {
                    int i = ((z + dz) << 4) | (x + dx), b = c.base[i] & 63;
                    if (b == best) sum += rise[i];
                }
                double v = many[best] == 0 ? 0 : sum / many[best];
                for (int dz = 0; dz < step; dz++) for (int dx = 0; dx < step; dx++) many[c.base[((z + dz) << 4) | (x + dx)] & 63] = 0;
                int shade;
                if (best == water) shade = v < 1 ? 4 : v < 3 ? 3 : v < 6 ? 2 : v < 9 ? 1 : 0;
                else {
                    v *= RELIEF[size];
                    shade = v < -1.4 ? 0 : v < -0.4 ? 1 : v <= 0.4 ? 2 : v <= 1.4 ? 3 : 4;
                }
                out[at++] = (char) (best == 0 ? 0 : best * SHADES + shade);
            }
        }
        return out;
    }

    /**
     * Multi-resolution shaded true-colour mipmap (16x16, 8x8, 4x4, 2x2, 1x1) using biome-tinted RGB565 columns,
     * translucent seabed-blended water, and north-west directional relief shading.
     */
    static int[] rgbLook(Cols c, Cols north, Cols west, int water) {
        int[] out = new int[341];
        int[] baseRgb = new int[256];
        double[] rise = new double[256];
        for (int i = 0; i < 256; i++) {
            int col = c.rgb != null ? MapPalette.unpack565(c.rgb[i]) : -1;
            baseRgb[i] = col;
            if (col < 0) continue;
            int b = c.base[i] & 0xFF;
            if (b == water) {
                rise[i] = 0.0;
                continue;
            }
            int h = c.height[i];
            int hn = i >= 16 ? c.height[i - 16] : north != null && north.base[i + 240] != 0 ? north.height[i + 240] : h;
            int hw = (i & 15) != 0 ? c.height[i - 1] : west != null && west.base[i + 15] != 0 ? west.height[i + 15] : h;
            rise[i] = Math.max(-4, Math.min(4, h - hn)) + Math.max(-4, Math.min(4, h - hw));
        }
        int at = 0;
        for (int step = 1, size = 0; step <= 16; step *= 2, size++) {
            double rel = 1.0 + size * 0.25;
            for (int z = 0; z < 16; z += step) {
                for (int x = 0; x < 16; x += step) {
                    int sr = 0, sg = 0, sb = 0, cnt = 0, waterCnt = 0;
                    double sumSlope = 0.0, sumY = 0.0;
                    for (int dz = 0; dz < step; dz++) {
                        int row = (z + dz) << 4;
                        for (int dx = 0; dx < step; dx++) {
                            int i = row | (x + dx);
                            int col = baseRgb[i];
                            if (col < 0) continue;
                            sr += (col >> 16) & 255;
                            sg += (col >> 8) & 255;
                            sb += col & 255;
                            sumSlope += rise[i];
                            sumY += c.height[i];
                            if ((c.base[i] & 0xFF) == water) waterCnt++;
                            cnt++;
                        }
                    }
                    if (cnt == 0) {
                        out[at++] = -1;
                    } else {
                        int avgRgb = ((sr / cnt) << 16) | ((sg / cnt) << 8) | (sb / cnt);
                        if (waterCnt * 2 >= cnt) {
                            out[at++] = avgRgb;
                        } else {
                            out[at++] = MapPalette.shade(avgRgb, (sumSlope / cnt) * rel, sumY / cnt);
                        }
                    }
                }
            }
        }
        return out;
    }

    private static char[] farOf(Region rg, java.util.function.LongFunction<Cols> chunks, int water) {
        char[] out = new char[1024];
        for (int z = 0; z < 32; z++) for (int x = 0; x < 32; x++) {
            int chx = (rg.rx() << 5) | x, chz = (rg.rz() << 5) | z;
            Cols c = chunks.apply(Chunk.getChunkKey(chx, chz));
            if (c != null) out[(z << 5) | x] = c.look != null ? c.look[340] : look(c, chunks.apply(Chunk.getChunkKey(chx, chz - 1)), chunks.apply(Chunk.getChunkKey(chx - 1, chz)), water)[340];
        }
        return out;
    }

    private static byte[] bytes(char[] v) {
        byte[] b = new byte[v.length * 2];
        for (int i = 0; i < v.length; i++) { b[i * 2] = (byte) (v[i] >> 8); b[i * 2 + 1] = (byte) v[i]; }
        return b;
    }

    private static char[] chars(byte[] b) {
        char[] v = new char[b.length / 2];
        for (int i = 0; i < v.length; i++) v[i] = (char) ((b[i * 2] & 255) << 8 | b[i * 2 + 1] & 255);
        return v;
    }

    private java.io.File farFile(java.io.File region) { return new java.io.File(region.getParentFile(), region.getName().replace(".bin", ".far")); }

    /** reads (or, for a map saved by an older version, works out once) the far view of these regions on another thread */
    private void readFar(java.util.Collection<Region> list) {
        Map<Region, java.io.File> files = new java.util.LinkedHashMap<>();
        for (Region rg : list) if (!far.containsKey(rg) && farReading.add(rg)) files.put(rg, regionFile(rg));
        if (files.isEmpty()) return;
        if (waterBase < 0) waterBase = baseOf(Material.WATER.createBlockData());
        int mine = session, water = waterBase;
        Bukkit.getAsyncScheduler().runNow(plugin, t -> {
            Map<Region, char[]> got = new java.util.LinkedHashMap<>();
            for (Map.Entry<Region, java.io.File> e : files.entrySet()) {
                java.io.File bin = e.getValue(), small = farFile(bin);
                char[] b = new char[1024];
                try {
                    byte[] read = small.isFile() && small.lastModified() + 5000 >= bin.lastModified() ? java.nio.file.Files.readAllBytes(small.toPath()) : null;
                    if (read != null && read.length == 2048) b = chars(read);
                    else if (bin.isFile()) {
                        Map<Long, Cols> chunks = readFile(e.getKey(), bin);
                        b = farOf(e.getKey(), chunks::get, water);
                        java.nio.file.Files.write(small.toPath(), bytes(b));
                    }
                } catch (Exception ex) {
                    plugin.getLogger().warning("Map: could not read " + bin + ": " + ex);
                }
                got.put(e.getKey(), b);
            }
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (mine != session) return;
                got.forEach((rg, b) -> {
                    farReading.remove(rg);
                    if (far.putIfAbsent(rg, b) == null) changed(rg.layer(), rg.rx() << 5, rg.rz() << 5);
                });
            });
        });
    }

    /** the same as {@link #ready} for the far view */
    boolean farReady(World w, int band, int x0, int z0, int x1, int z1) {
        if (!saveExplored || !running()) return true;
        Layer layer = new Layer(w.getUID(), band);
        java.util.List<Region> missing = new java.util.ArrayList<>();
        for (int rx = x0 >> 9; rx <= x1 >> 9; rx++) for (int rz = z0 >> 9; rz <= z1 >> 9; rz++) {
            Region rg = new Region(layer, rx, rz);
            if (!far.containsKey(rg)) missing.add(rg);
        }
        readFar(missing);
        return missing.isEmpty();
    }

    /** 16 x 16 palette indices → 8 x 8, 4 x 4, 2 x 2, 1 x 1 one after the other (85 values), each the most common one */
    static byte[] shrink(int[] px) {
        byte[] out = new byte[85];
        int[] bases = new int[64], shades = new int[256];
        int at = 0;
        for (int step = 2; step <= 16; step *= 2) {
            for (int z = 0; z < 16; z += step) {
                for (int x = 0; x < 16; x += step) {
                    int best = 0;
                    for (int dz = 0; dz < step; dz++) for (int dx = 0; dx < step; dx++) {
                        int v = px[((z + dz) << 4) | (x + dx)];
                        shades[v]++;
                        if (++bases[v >> 2] > bases[best]) best = v >> 2;
                    }
                    int shade = 0;
                    for (int k = 1; k < 4; k++) if (shades[(best << 2) + k] > shades[(best << 2) + shade]) shade = k;
                    out[at++] = (byte) (best == 0 ? 0 : (best << 2) + shade);
                    for (int dz = 0; dz < step; dz++) for (int dx = 0; dx < step; dx++) {
                        int v = px[((z + dz) << 4) | (x + dx)];
                        shades[v] = 0;
                        bases[v >> 2] = 0;
                    }
                }
            }
        }
        return out;
    }

    MapRenderer(KaizerCorePlugin plugin) {
        this.plugin = plugin;
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    static boolean folia() {
        return IS_FOLIA;
    }

    /** Increments whenever cached chunk colours change (new chunk computed or block modified). */
    long revision() { return revision; }

    /** the same for one region of 32 x 32 chunks, so a big map only looks again at what may have changed */
    long revision(World w, int band, int rx, int rz) {
        Long r = regionRevision.get(new Region(new Layer(w.getUID(), band), rx, rz));
        return r == null ? 0 : r;
    }

    private void changed(Layer layer, int chx, int chz) {
        revision++;
        regionRevision.put(new Region(layer, chx >> 5, chz >> 5), revision);
    }

    long refreshMs() { return refreshMs; }

    /** the cave band for a player's Y in a roofed world */
    static int band(double y) {
        return Math.floorDiv((int) Math.floor(y), 8);
    }

    boolean running() { return task != null; }

    void start(int chunksPerTick, long refreshSeconds) {
        start(chunksPerTick, refreshSeconds, true);
    }

    void start(int chunksPerTick, long refreshSeconds, boolean saveExplored) {
        stop();
        this.saveExplored = saveExplored;
        this.chunksPerTick = Math.max(1, chunksPerTick);
        this.refreshMs = Math.max(1, refreshSeconds) * 1000L;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::work, 1L, 1L);
    }

    void stop() {
        if (task != null) { task.cancel(); task = null; }
        HandlerList.unregisterAll(this);
        saveDirty(false);   // on the calling thread: stop runs on disable too
        cache.clear();
        queue.clear();
        loaded.clear();
        dirty.clear();
        lastUse.clear();
        reading.clear();
        learn.clear();
        scan = null;
        far.clear();
        farReading.clear();
        regionRevision.clear();
        session++;
        revision++;
    }

    /** chunks read so far in this world (all layers), and chunks waiting (for /kcore minimap status) */
    int[] counts(World w) {
        int n = 0;
        for (Map.Entry<Layer, LongColsMap> e : cache.entrySet()) if (e.getKey().world().equals(w.getUID())) n += e.getValue().size();
        return new int[]{n, queue.size()};
    }

    /** Fast per-map pixel sampler for bulk map rendering (main thread). */
    Sampler sampler(World w, int band) {
        Layer layer = new Layer(w.getUID(), band);
        LongColsMap wc = cache.computeIfAbsent(layer, k -> new LongColsMap(256));
        return new Sampler(w, layer, wc, System.currentTimeMillis());
    }

    /** For big maps: never waits for a file, never asks for chunks that are not loaded (main thread). */
    Sampler bigSampler(World w, int band) {
        Sampler s = sampler(w, band);
        s.big = true;
        return s;
    }

    /** the same for a picture that cannot be drawn again (a Bedrock form): waits for files, at most this long */
    Sampler bigSampler(World w, int band, long waitMs) {
        Sampler s = bigSampler(w, band);
        s.waitUntil = System.nanoTime() + waitMs * 1_000_000L;
        return s;
    }

    /** starts reading what is known of this area (blocks) and says whether all of it is here */
    boolean ready(World w, int band, int x0, int z0, int x1, int z1) {
        if (!saveExplored || !running()) return true;
        Layer layer = new Layer(w.getUID(), band);
        boolean all = true;
        for (int rx = x0 >> 9; rx <= x1 >> 9; rx++) for (int rz = z0 >> 9; rz <= z1 >> 9; rz++) {
            Region rg = new Region(layer, rx, rz);
            lastUse.put(rg, System.currentTimeMillis());
            if (loaded.contains(rg)) continue;
            readRegion(rg);
            all = false;
        }
        return all;
    }

    /**
     * Palette index (base * 4 + shade) of the block column (bx, bz) like a vanilla map draws it, 0 while its chunk
     * is not read yet (it is then asked for). Shade compares the height with the block to the north.
     */
    int pixel(World w, int bx, int bz, int band) {
        return sampler(w, band).pixel(bx, bz);
    }

    /* ───────────── explored map on disk ───────────── */

    private java.io.File regionFile(Region rg) {
        World w = Bukkit.getWorld(rg.layer().world());
        String world = (w == null ? rg.layer().world().toString() : w.getName()).replaceAll("[^A-Za-z0-9_.-]", "_");
        String layer = rg.layer().band() == SURFACE ? "surface" : "cave_" + rg.layer().band();
        return new java.io.File(plugin.getDataFolder(), "maps/" + world + "/" + layer + "/" + rg.rx() + "_" + rg.rz() + ".bin");
    }

    private void loadRegion(Region rg, LongColsMap wc) {
        java.io.File f = regionFile(rg);
        if (!f.isFile()) return;
        try {
            Map<Long, Cols> got = readFile(rg, f);
            for (Map.Entry<Long, Cols> e : got.entrySet()) wc.putIfAbsent(e.getKey(), e.getValue());
            if (!got.isEmpty()) changed(rg.layer(), rg.rx() << 5, rg.rz() << 5);
        } catch (Exception e) {
            plugin.getLogger().warning("Map: could not read " + f + ": " + e);
        }
    }

    /** the same without waiting: the file is read on another thread and its chunks appear a moment later */
    private void readRegion(Region rg) {
        if (loaded.contains(rg) || !reading.add(rg)) return;
        java.io.File f = regionFile(rg);
        int mine = session;
        Bukkit.getAsyncScheduler().runNow(plugin, t -> {
            Map<Long, Cols> got = Map.of();
            Exception wrong = null;
            try {
                if (f.isFile()) got = readFile(rg, f);
            } catch (Exception e) {
                wrong = e;
            }
            Map<Long, Cols> chunks = got;
            Exception failed = wrong;
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (mine != session) return;
                reading.remove(rg);
                if (failed != null) plugin.getLogger().warning("Map: could not read " + f + ": " + failed);
                if (!loaded.add(rg)) return;
                LongColsMap wc = cache.computeIfAbsent(rg.layer(), k -> new LongColsMap(256));
                for (Map.Entry<Long, Cols> e : chunks.entrySet()) wc.putIfAbsent(e.getKey(), e.getValue());
                if (!chunks.isEmpty()) changed(rg.layer(), rg.rx() << 5, rg.rz() << 5);
            });
        });
    }

    private static Map<Long, Cols> readFile(Region rg, java.io.File f) throws java.io.IOException {
        Map<Long, Cols> out = new java.util.LinkedHashMap<>();
        try (java.io.DataInputStream in = new java.io.DataInputStream(new java.util.zip.GZIPInputStream(
                new java.io.BufferedInputStream(new java.io.FileInputStream(f))))) {
            int magic = in.readInt();
            if (magic != 0x4B5A4D31 && magic != 0x4B5A4D32) return out;   // "KZM1" or "KZM2"
            boolean v2 = magic == 0x4B5A4D32;
            int n = in.readInt();
            for (int k = 0; k < n; k++) {
                int idx = in.readShort();
                Cols c = new Cols();
                in.readFully(c.base);
                for (int i = 0; i < 256; i++) c.height[i] = in.readShort();
                in.readFully(c.depth);
                if (v2 && in.readByte() != 0) {
                    c.rgb = new short[256];
                    for (int i = 0; i < 256; i++) c.rgb[i] = in.readShort();
                }
                c.time = 0;   // known, but read it again when it is loaded
                int chx = (rg.rx() << 5) | (idx & 31), chz = (rg.rz() << 5) | ((idx >> 5) & 31);
                out.put(Chunk.getChunkKey(chx, chz), c);
            }
        }
        return out;
    }

    /** writes the regions that changed; async = the file writes go to another thread */
    private void saveDirty(boolean async) {
        if (!saveExplored || dirty.isEmpty()) return;
        Map<java.io.File, byte[]> out = new java.util.LinkedHashMap<>();   // the far view after its region: it must not look older
        java.util.Set<Region> later = new java.util.HashSet<>();
        for (Region rg : dirty) {
            LongColsMap wc = cache.get(rg.layer());
            if (wc == null) continue;
            // what the file already knows has to be here first, or saving would forget it
            if (async && reading.contains(rg)) { later.add(rg); continue; }
            if (loaded.add(rg)) loadRegion(rg, wc);
            try {
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                try (java.io.DataOutputStream o = new java.io.DataOutputStream(new java.util.zip.GZIPOutputStream(bytes))) {
                    java.util.List<Object[]> rows = new java.util.ArrayList<>();
                    for (int lz = 0; lz < 32; lz++) for (int lx = 0; lx < 32; lx++) {
                        Cols c = wc.get(Chunk.getChunkKey((rg.rx() << 5) | lx, (rg.rz() << 5) | lz));
                        if (c != null) rows.add(new Object[]{lz * 32 + lx, c});
                    }
                    o.writeInt(0x4B5A4D32);
                    o.writeInt(rows.size());
                    for (Object[] r : rows) {
                        Cols c = (Cols) r[1];
                        o.writeShort((Integer) r[0]);
                        o.write(c.base);
                        for (int i = 0; i < 256; i++) o.writeShort(c.height[i]);
                        o.write(c.depth);
                        if (c.rgb != null) {
                            o.writeByte(1);
                            for (int i = 0; i < 256; i++) o.writeShort(c.rgb[i]);
                        } else {
                            o.writeByte(0);
                        }
                    }
                }
                java.io.File file = regionFile(rg);
                out.put(file, bytes.toByteArray());
                char[] seen = farOf(rg, wc::get, waterBase);
                far.put(rg, seen);
                out.put(farFile(file), bytes(seen));
            } catch (java.io.IOException e) {
                plugin.getLogger().warning("Map: could not save a region: " + e);
            }
        }
        dirty.clear();
        dirty.addAll(later);
        Runnable write = () -> {
            for (Map.Entry<java.io.File, byte[]> e : out.entrySet()) {
                try {
                    e.getKey().getParentFile().mkdirs();
                    java.nio.file.Files.write(e.getKey().toPath(), e.getValue());
                } catch (java.io.IOException ex) {
                    plugin.getLogger().warning("Map: could not write " + e.getKey() + ": " + ex);
                }
            }
        };
        if (async && plugin.isEnabled()) Bukkit.getAsyncScheduler().runNow(plugin, t -> write.run());
        else write.run();
    }

    /** saves and drops regions nobody looked at for a while (memory stays small) */
    private void forgetOld(long unusedFor) {
        long now = System.currentTimeMillis();
        java.util.List<Region> old = new java.util.ArrayList<>();
        for (Map.Entry<Region, Long> e : lastUse.entrySet()) if (now - e.getValue() > unusedFor && !reading.contains(e.getKey())) old.add(e.getKey());
        if (old.isEmpty()) return;
        saveDirty(true);
        for (Region rg : old) {
            LongColsMap wc = cache.get(rg.layer());
            if (wc != null) {
                for (int lz = 0; lz < 32; lz++) for (int lx = 0; lx < 32; lx++) {
                    wc.remove(Chunk.getChunkKey((rg.rx() << 5) | lx, (rg.rz() << 5) | lz));
                }
            }
            lastUse.remove(rg);
            loaded.remove(rg);
            regionRevision.remove(rg);
        }
    }

    /** Reads the loaded chunks around (cx, cz) that are missing now, at most {@code cap} (a menu map opening) */
    void warm(World w, int cx, int cz, int radius, int cap, int band) {
        if (cap <= 0) return;
        Layer layer = new Layer(w.getUID(), band);
        LongColsMap wc = cache.computeIfAbsent(layer, k -> new LongColsMap(256));
        int r = Math.max(0, radius >> 4);
        int chx0 = cx >> 4, chz0 = cz >> 4;
        for (int d = 0; d <= r && cap > 0; d++) {   // nearest rings first
            for (int dx = -d; dx <= d && cap > 0; dx++) {
                for (int dz = -d; dz <= d && cap > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != d) continue;
                    int chx = chx0 + dx, chz = chz0 + dz;
                    long key = Chunk.getChunkKey(chx, chz);
                    Cols have = wc.get(key);
                    if ((have != null && have.time > 0) || !w.isChunkLoaded(chx, chz)) continue;
                    wc.put(key, compute(w, w.getChunkAt(chx, chz), band));
                    dirty.add(new Region(layer, chx >> 5, chz >> 5));
                    changed(layer, chx, chz);
                    cap--;
                }
            }
        }
    }

    /** computes a few chunks a tick (chunks-per-tick), in the order the maps asked for them */
    private void work() {
        ticks++;
        if (ticks % SAVE_EVERY_TICKS == 0) saveDirty(true);
        if (ticks % 2400 == 0) forgetOld(FORGET_AFTER_MS);
        // much was read that nobody looks at (a scan, a pre-generator): saved and out of memory soon
        if (learned > 6000) { learned = 0; forgetOld(30_000); }
        if (scan != null) scan.tick();
        if (!learn.isEmpty()) learn();
        int budget = chunksPerTick;
        Iterator<Pending> it = queue.iterator();
        while (budget > 0 && it.hasNext()) {
            Pending pd = it.next();
            it.remove();
            World w = Bukkit.getWorld(pd.layer().world());
            if (w == null) continue;
            int chx = (int) pd.chunk(), chz = (int) (pd.chunk() >> 32);
            if (!w.isChunkLoaded(chx, chz)) continue;   // never load chunks for the map
            cache.computeIfAbsent(pd.layer(), k -> new LongColsMap(256))
                    .put(pd.chunk(), compute(w, w.getChunkAt(chx, chz), pd.layer().band()));
            dirty.add(new Region(pd.layer(), chx >> 5, chz >> 5));
            changed(pd.layer(), chx, chz);
            budget--;
        }
        if (queue.size() > 4096) queue.clear();   // players moved on; what is still needed is asked again
    }

    /* ───────────── knowing the world without anybody looking at a map ───────────── */

    void learning(boolean on) {
        learning = on;
        if (!on) learn.clear();
    }

    /** 1 = known, 0 = not known, -1 = the file that says so is being read */
    private int known(Layer layer, int chx, int chz) {
        LongColsMap wc = cache.get(layer);
        if (wc != null && wc.get(Chunk.getChunkKey(chx, chz)) != null) return 1;
        Region rg = new Region(layer, chx >> 5, chz >> 5);
        char[] o = far.get(rg);
        if (o == null) {
            readFar(java.util.List.of(rg));
            return -1;
        }
        return o[((chz & 31) << 5) | (chx & 31)] != 0 ? 1 : 0;
    }

    private void take(World w, Layer layer, Chunk chunk) {
        int chx = chunk.getX(), chz = chunk.getZ();
        cache.computeIfAbsent(layer, k -> new LongColsMap(256)).put(Chunk.getChunkKey(chx, chz), compute(w, chunk, layer.band()));
        Region rg = new Region(layer, chx >> 5, chz >> 5);
        dirty.add(rg);
        lastUse.put(rg, System.currentTimeMillis());
        changed(layer, chx, chz);
        learned++;
    }

    private void learn() {
        double tick = Bukkit.getAverageTickTime();
        if (tick > 45) return;
        long until = System.nanoTime() + (tick > 30 ? 500_000L : 1_500_000L);
        Iterator<Pending> it = learn.iterator();
        int waiting = 0;
        while (it.hasNext() && waiting < 64 && System.nanoTime() < until) {
            Pending pd = it.next();
            int chx = (int) pd.chunk(), chz = (int) (pd.chunk() >> 32);
            World w = Bukkit.getWorld(pd.layer().world());
            if (w == null || !w.isChunkLoaded(chx, chz)) { it.remove(); continue; }
            int k = known(pd.layer(), chx, chz);
            if (k < 0) { waiting++; continue; }
            it.remove();
            if (k == 0) take(w, pd.layer(), w.getChunkAt(chx, chz));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent e) {
        // under a roof the map depends on how high somebody stands: known only where a map was opened
        if (!learning || !saveExplored || e.getWorld().hasCeiling() || learn.size() > 20_000) return;
        Layer layer = new Layer(e.getWorld().getUID(), SURFACE);
        if (known(layer, e.getChunk().getX(), e.getChunk().getZ()) != 1) learn.add(new Pending(layer, e.getChunk().getChunkKey()));
    }

    /** Reads a square of chunks that exist already (a pre-generated world). Never generates one. */
    private final class Scan {
        final World w;
        final Layer layer;
        final int cx, cz, radius;
        final long total;
        final java.util.function.Consumer<String> say;
        int ring, at, active;
        long done, found, news;
        long told = System.currentTimeMillis();

        Scan(World w, int cx, int cz, int radius, java.util.function.Consumer<String> say) {
            this.w = w;
            this.layer = new Layer(w.getUID(), SURFACE);
            this.cx = cx;
            this.cz = cz;
            this.radius = radius;
            this.total = (2L * radius + 1) * (2L * radius + 1);
            this.say = say;
        }

        void tick() {
            if (ring > radius && active == 0) {
                scan = null;
                saveDirty(true);
                say.accept("&aMap scan of &f" + w.getName() + "&a done: &f" + found + "&a chunks on the map (&f" + news + "&a new), &f" + (done - found) + "&a not generated.");
                return;
            }
            long now = System.currentTimeMillis();
            if (now - told > 10_000) {
                told = now;
                say.accept("&7Map scan of &f" + w.getName() + "&7: &f" + done * 100 / total + " %&7 (" + done + " of " + total + " chunks)");
            }
            if (Bukkit.getAverageTickTime() > 45) return;
            int looked = 0;
            while (active < 24 && ring <= radius && looked++ < 2000) {
                // ring by ring from the middle: the four sides of a square
                int side = Math.max(1, ring * 2), x, z;
                switch (ring == 0 ? 0 : at / side) {
                    case 0 -> { x = -ring + (ring == 0 ? 0 : at % side); z = -ring; }
                    case 1 -> { x = ring; z = -ring + at % side; }
                    case 2 -> { x = ring - at % side; z = ring; }
                    default -> { x = -ring; z = ring - at % side; }
                }
                int chx = cx + x, chz = cz + z, k = known(layer, chx, chz);
                if (k < 0) return;   // a moment later
                if (++at >= (ring == 0 ? 1 : side * 4)) { at = 0; ring++; }
                if (k == 1) { done++; found++; continue; }
                active++;
                int mine = session;
                w.getChunkAtAsync(chx, chz, false).whenComplete((chunk, wrong) -> {
                    if (mine != session) return;
                    active--;
                    done++;
                    if (chunk == null) return;
                    found++;
                    if (known(layer, chx, chz) != 1) { news++; take(w, layer, chunk); }
                });
            }
        }
    }

    boolean scanning() { return scan != null; }

    void scan(World w, int cx, int cz, int radius, java.util.function.Consumer<String> say) { scan = new Scan(w, cx, cz, radius, say); }

    boolean stopScan() {
        if (scan == null) return false;
        scan = null;
        saveDirty(true);
        return true;
    }

    private Cols compute(World w, Chunk chunk, int band) {
        if (waterBase < 0) waterBase = baseOf(Material.WATER.createBlockData());
        ChunkSnapshot s = chunk.getChunkSnapshot(band == SURFACE, true, false);
        int minY = w.getMinHeight(), maxY = w.getMaxHeight() - 1;
        Cols c = new Cols();
        c.rgb = new short[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = (z << 4) | x;
                int y, base = 0;
                BlockData topData = null;
                if (band == SURFACE) {
                    y = Math.min(maxY, s.getHighestBlockYAt(x, z));
                    for (; y >= minY; y--) {
                        BlockData d = s.getBlockData(x, y, z);
                        if (MapPalette.isClutter(d.getMaterial())) continue;
                        base = baseOf(d);
                        if (base != 0) { topData = d; break; }
                    }
                } else {
                    // cave: from a little above the player down, through the rock above them, then the air,
                    // to the floor
                    y = Math.min(maxY, band * 8 + 12);
                    while (y >= minY && baseOf(s.getBlockData(x, y, z)) != 0) y--;
                    for (; y >= minY; y--) {
                        BlockData d = s.getBlockData(x, y, z);
                        if (MapPalette.isClutter(d.getMaterial())) continue;
                        base = baseOf(d);
                        if (base != 0) { topData = d; break; }
                    }
                }
                if (base == 0 || y < minY || topData == null) continue;
                c.base[i] = (byte) base;
                c.height[i] = (short) y;
                org.bukkit.block.Biome biome = s.getBiome(x, y, z);
                if (base == waterBase || MapPalette.isWater(topData.getMaterial())) {
                    int d = 1;
                    int bedY = y - 1;
                    int bedRgb = -1;
                    for (; bedY >= minY && d < 24; bedY--, d++) {
                        BlockData bd = s.getBlockData(x, bedY, z);
                        if (!MapPalette.isWater(bd.getMaterial()) && baseOf(bd) != waterBase) {
                            bedRgb = MapPalette.blockColor(bd, biome);
                            break;
                        }
                    }
                    c.depth[i] = (byte) Math.min(12, Math.max(0, d - 1));
                    c.rgb[i] = MapPalette.pack565(MapPalette.blendWater(bedRgb, biome, d));
                } else {
                    int rgb = MapPalette.blockColor(topData, biome);
                    c.rgb[i] = MapPalette.pack565(rgb);
                }
            }
        }
        c.time = System.currentTimeMillis();
        return c;
    }

    @SuppressWarnings("deprecation")
    private int baseOf(BlockData data) {
        int rgb = data.getMapColor().asRGB();
        if (rgb == 0) return 0;   // MapColor.NONE: air, glass, plants the map looks through
        Integer cached = baseOfRgb.get(rgb);
        if (cached != null) return cached;
        // a block's map colour is the brightest shade of one of the palette's colours. MapPalette.matchColor would first build
        // a table of 16 million colours (a second or two on the main thread), and fails when that file is damaged
        int base = 0;
        long near = Long.MAX_VALUE;
        for (int b = 1; b < 64 && near > 0; b++) {
            int c = paletteRgb((b << 2) + 2);
            if (c < 0) continue;
            long dr = (c >> 16 & 255) - (rgb >> 16 & 255), dg = (c >> 8 & 255) - (rgb >> 8 & 255), db = (c & 255) - (rgb & 255), d = dr * dr + dg * dg + db * db;
            if (d < near) { near = d; base = b; }
        }
        baseOfRgb.put(rgb, base);
        return base;
    }

    /** RGB of a map palette index, -1 for none (cached per palette index 0..255). */
    private static final int[] PALETTE_RGB = new int[256];
    static { Arrays.fill(PALETTE_RGB, Integer.MIN_VALUE); }

    @SuppressWarnings("deprecation")
    static int paletteRgb(int idx) {
        if ((idx >> 2) == 0) return -1;
        int k = idx & 255;
        int cached = PALETTE_RGB[k];
        if (cached != Integer.MIN_VALUE) return cached;
        int rgb;
        try {
            java.awt.Color c = org.bukkit.map.MapPalette.getColor((byte) k);
            rgb = c.getAlpha() < 128 ? -1 : (c.getRGB() & 0xFFFFFF);
        } catch (Throwable t) {
            rgb = -1;
        }
        PALETTE_RGB[k] = rgb;
        return rgb;
    }

    /* ───────────── cache upkeep ───────────── */

    private void stale(org.bukkit.block.Block b) {
        long key = Chunk.getChunkKey(b.getX() >> 4, b.getZ() >> 4);
        UUID w = b.getWorld().getUID();
        for (Map.Entry<Layer, LongColsMap> e : cache.entrySet()) {
            if (!e.getKey().world().equals(w)) continue;
            Cols c = e.getValue().get(key);
            if (c != null) {
                c.time = 0;
                changed(e.getKey(), b.getX() >> 4, b.getZ() >> 4);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { stale(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { stale(e.getBlock()); }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent e) {
        if (saveExplored && !learn.isEmpty()) {
            // it goes before its turn came: now or never
            Layer layer = new Layer(e.getWorld().getUID(), SURFACE);
            if (learn.remove(new Pending(layer, e.getChunk().getChunkKey())) && known(layer, e.getChunk().getX(), e.getChunk().getZ()) != 1) take(e.getWorld(), layer, e.getChunk());
        }
        if (saveExplored) return;   // explored chunks stay known (saved with their region)
        long key = e.getChunk().getChunkKey();
        UUID w = e.getWorld().getUID();
        for (Map.Entry<Layer, LongColsMap> en : cache.entrySet()) {
            if (en.getKey().world().equals(w)) en.getValue().remove(key);
        }
    }

    @EventHandler
    public void onWorldUnload(WorldUnloadEvent e) {
        UUID w = e.getWorld().getUID();
        saveDirty(false);
        cache.keySet().removeIf(l -> l.world().equals(w));
        loaded.removeIf(r -> r.layer().world().equals(w));
        lastUse.keySet().removeIf(r -> r.layer().world().equals(w));
        regionRevision.keySet().removeIf(r -> r.layer().world().equals(w));
        far.keySet().removeIf(r -> r.layer().world().equals(w));
    }
}
