package kz.kaizercore;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Java HUD minimap, drawn by BetterHud (HUD Studio's Java HUD export writes the layout). KaizerCore only gives
 * the map as placeholders; BetterHud puts them on the screen with its own shader, so nothing clashes with it.
 * <ul>
 *   <li>{@code %kaizercore_minimap_<n>_<s|c>_<blocks>_<px>_<row>%}: one row of an n x n map (s = square,
 *       c = circle), blocks per cell, px per cell. MiniMessage: each run of one colour is a BetterHud text image
 *       {@code <image:kzm<L>>} (L cells wide, made by the export) followed by {@code <space:-1>} (a glyph moves on
 *       1 px more than it is wide); places nobody has seen yet, and outside the circle, are {@code <space:L*px>}.</li>
 *   <li>{@code %kaizercore_minimap_arrow%}: {@code <image:kza_<a..p>>}, the player turned the way they face.</li>
 *   <li>{@code %kaizercore_minimap_on%}: true / false — the export shows the background and frame only while true.</li>
 * </ul>
 * BetterHud may ask from any thread and every tick: the rows are worked out on the main thread every
 * {@code minimap.java.hud-interval-ticks} for the players it asked about, and the answer is the last result.
 */
final class JavaHudMap {

    private static final long ASKED_MS = 4000;
    private static final long MIN_DRAW_MS_PAPI = 95L;
    private static final long MIN_DRAW_MS_DIRECT = 45L;
    private static final long ENT_CHECK_MS = 120L;
    private static final char[] HEX = "0123456789abcdef".toCharArray();
    static volatile JavaHudMap current;

    private record Spec(int n, boolean circle, int step, int px) {}

    private static final class View {
        volatile Spec spec;
        volatile String[] rows = new String[0];
        volatile Component[] rowComps = new Component[0];
        volatile Component rowsComp = Component.empty();
        volatile Component pinsComp = Component.empty();
        volatile Component directComp = Component.empty();
        volatile String arrow = "";
        volatile String pins = "";
        volatile boolean on;
        volatile long asked;
        long lastSig = Long.MIN_VALUE;
        long lastEntSig = Long.MIN_VALUE;
        long lastDrawAt;
        long lastPinsAt;
        long lastEntAt;
        char lastDir;
        int[][] terrainGrid;
        int[][] lastFinalGrid;
    }

    private final KaizerCorePlugin plugin;
    private final HudMap map;
    private final Map<UUID, View> views = new ConcurrentHashMap<>();
    private JavaDirectHud direct;
    private BukkitTask task;
    private BukkitTask lateInitTask;
    private int intervalTicks = 1;
    private long tickCount;

    JavaHudMap(KaizerCorePlugin plugin, HudMap map) {
        this.plugin = plugin;
        this.map = map;
    }

    void reload() {
        stop();
        current = this;
        if (MapRenderer.folia()) return;
        intervalTicks = (int) Math.max(1L, plugin.getConfig().getLong("minimap.java.hud-interval-ticks", 1));
        tickCount = 0;
        initDirect();
        if (direct != null && !direct.isReady()) {
            // BetterHud may build its font folder a few seconds after KaizerCore enables on first boot
            lateInitTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (direct != null && !direct.isReady()) direct.reload();
            }, 100L);
        }
        // Run every tick and stagger players across `intervalTicks` buckets so 50-100 players never clump into one tick
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void initDirect() {
        if (Bukkit.getPluginManager().getPlugin("packetevents") == null
                && Bukkit.getPluginManager().getPlugin("PacketEvents") == null) {
            return;
        }
        try {
            if (direct == null) direct = new JavaDirectHud(plugin, this);
            direct.reload();
        } catch (Throwable ignored) {
            direct = null;
        }
    }

    void stop() {
        if (task != null) { task.cancel(); task = null; }
        if (lateInitTask != null) { lateInitTask.cancel(); lateInitTask = null; }
        if (direct != null) direct.stop();
        views.clear();
        if (current == this) current = null;
    }

    void forget(UUID id) {
        views.remove(id);
        if (direct != null) direct.forget(id);
    }

    Component directComponent(UUID id) {
        View v = views.get(id);
        return v != null && v.on ? v.directComp : Component.empty();
    }

    private boolean useDirect(Spec s) {
        return direct != null && direct.isReady() && s != null
                && s.n() == direct.expectedN() && s.px() == direct.expectedPx();
    }

    /** BetterHud asked for this player's map lately */
    static boolean drawing(Player p) {
        JavaHudMap m = current;
        if (m == null) return false;
        View v = m.views.get(p.getUniqueId());
        return v != null && System.currentTimeMillis() - v.asked < ASKED_MS;
    }

    /** a %kaizercore_...% placeholder (any thread) */
    String request(Player p, String params) {
        if (p == null) return "";
        String s = params.toLowerCase(java.util.Locale.ROOT);
        if (!s.startsWith("minimap")) return null;
        View v = views.computeIfAbsent(p.getUniqueId(), k -> new View());
        v.asked = System.currentTimeMillis();
        if (s.equals("minimap_on")) return v.on ? "true" : "false";
        if (s.equals("minimap_arrow")) return useDirect(v.spec) ? "" : v.arrow;
        if (s.equals("minimap_pins")) return useDirect(v.spec) ? "" : v.pins;
        String[] a = s.split("_");
        // minimap _ n _ shape _ blocks _ px _ row
        if (a.length != 6) return "";
        try {
            int n = Integer.parseInt(a[1]), step = Integer.parseInt(a[3]), px = Integer.parseInt(a[4]), row = Integer.parseInt(a[5]);
            n = Math.max(16, Math.min(96, n));
            Spec spec = new Spec(n, "c".equals(a[2]), Math.max(1, Math.min(16, step)), Math.max(1, Math.min(8, px)));
            if (!spec.equals(v.spec)) v.spec = spec;
            if (useDirect(spec)) return ""; // Direct BossBar accelerator injects native Components with 0 MiniMessage overhead
            String[] rows = v.rows;
            return row >= 0 && row < rows.length ? rows[row] : "";
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** null when this Java player should see the HUD map */
    String whyNot(Player p) {
        if (!map.running()) return "the minimap is off on this server (minimap.enabled)";
        if (plugin.isBedrock(p)) return "Bedrock players get the Bedrock HUD minimap";
        if (!p.isOnline() || p.isDead()) return "dead";
        if (!p.hasPermission("kaizerui.minimap")) return "no permission kaizerui.minimap";
        if (p.getGameMode() == GameMode.SPECTATOR) return "spectator mode";
        String w = map.whyNotWorld(p.getWorld());
        if (w != null) return w;
        return map.isOn(p) ? null : "turned off with /kcore minimap off";
    }

    private void tick() {
        long t = ++tickCount;
        if (views.isEmpty()) return;
        int every = intervalTicks;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, View> en : views.entrySet()) {
            UUID id = en.getKey();
            if (every > 1 && ((t + (id.hashCode() & 0x7FFF)) % every != 0)) continue;
            View v = en.getValue();
            Player p = Bukkit.getPlayer(id);
            if (p == null) { views.remove(id); continue; }
            if (now - v.asked > ASKED_MS) continue;   // BetterHud stopped asking (no HUD, or it is hidden)
            boolean on = whyNot(p) == null;
            v.on = on;
            Spec spec = v.spec;
            if (!on || spec == null) {
                if (v.rows.length > 0 || v.rowComps.length > 0) {
                    v.rows = new String[0];
                    v.rowComps = new Component[0];
                    v.directComp = Component.empty();
                    v.arrow = "";
                    v.pins = "";
                    v.lastSig = Long.MIN_VALUE;
                    v.lastEntSig = Long.MIN_VALUE;
                    v.terrainGrid = null;
                    v.lastFinalGrid = null;
                    v.lastDir = 0;
                    if (direct != null && direct.isReady()) direct.push(p, Component.empty());
                }
                continue;
            }
            draw(p, v, spec, now);
        }
    }

    private void draw(Player p, View v, Spec s, long now) {
        Location loc = p.getLocation();
        World w = p.getWorld();
        int n = s.n();
        boolean isDirect = useDirect(s);
        int step = n >= 72 ? map.hdZoom(p) : s.step();
        int band = map.band(w, loc.getY());
        int cellX = Math.floorDiv((int) Math.floor(loc.getX()), step);
        int cellZ = Math.floorDiv((int) Math.floor(loc.getZ()), step);

        char dir = HudMap.direction(loc.getYaw());
        boolean dirChanged = dir != v.lastDir;
        if (dirChanged) {
            v.lastDir = dir;
            v.arrow = "<image:kza_" + dir + ">";
        }

        long sig = w.getUID().getMostSignificantBits();
        sig = sig * 31 + band;
        sig = sig * 31 + cellX;
        sig = sig * 31 + cellZ;
        sig = sig * 31 + s.hashCode();
        sig = sig * 31 + step;
        sig = sig * 31 + map.revision();

        boolean hasFrame = isDirect ? v.rowComps.length == n : v.rows.length == n;
        boolean terrainChanged = sig != v.lastSig || !hasFrame || v.terrainGrid == null || v.terrainGrid.length != n;
        long minGap = isDirect ? MIN_DRAW_MS_DIRECT : MIN_DRAW_MS_PAPI;
        if (terrainChanged && hasFrame && now - v.lastDrawAt < minGap) {
            return;
        }

        boolean entOn = map.showEntities() && map.layerOn(p.getUniqueId(), "entities");
        int half = n / 2;
        java.util.List<MapEntities.Entry> ents = null;
        boolean entChanged = false;
        if (entOn && (terrainChanged || now - v.lastEntAt >= ENT_CHECK_MS)) {
            v.lastEntAt = now;
            double leftCells = cellX - half;
            double topCells = cellZ - half;
            int cap = Math.min(12, map.maxEntities());
            ents = MapEntities.collect(p, w, band, leftCells, topCells, n, n, step, 1.0, loc.getX(), loc.getZ(), cap);
            long eSig = 17L;
            for (MapEntities.Entry en : ents) {
                int ec = Math.floorDiv((int) Math.floor(en.x()), step) - (cellX - half);
                int er = Math.floorDiv((int) Math.floor(en.z()), step) - (cellZ - half);
                eSig = eSig * 31L + (en.key() != null ? en.key().hashCode() : en.type().hashCode());
                eSig = eSig * 31L + (ec * 257 + er);
            }
            if (eSig != v.lastEntSig) {
                v.lastEntSig = eSig;
                entChanged = true;
            }
        } else if (!entOn && v.lastEntSig != 0L) {
            v.lastEntSig = 0L;
            entChanged = true;
        }

        boolean mapChanged = terrainChanged || entChanged;
        if (mapChanged) {
            v.lastDrawAt = now;
            double h = n / 2.0, hSq = h * h;
            boolean circle = s.circle();
            if (terrainChanged) {
                v.lastSig = sig;
                boolean rich = map.richColors();
                MapRenderer.Sampler sampler = map.renderer().sampler(w, band);
                int[][] raw = new int[n][n];
                for (int r = 0; r < n; r++) {
                    int bz = (cellZ + r - half) * step + step / 2;
                    double dy = r + 0.5 - h, dySq = dy * dy;
                    int[] line = raw[r];
                    for (int c = 0; c < n; c++) {
                        if (circle) {
                            double dx = c + 0.5 - h;
                            if (dx * dx + dySq > hSq) { line[c] = -1; continue; }
                        }
                        int bx = (cellX + c - half) * step + step / 2;
                        line[c] = rich
                                ? sampler.cellRgb(bx, bz, step)
                                : MapRenderer.paletteRgb(sampler.pixel(bx, bz));
                    }
                }
                int[][] base = new int[n][n];
                if (rich && n >= 64) {
                    // Pure 2D symmetric RGB quantization (ZERO horizontal smearing and ZERO gray-stone colour tint).
                    // Direct native BossBar mode bypasses MiniMessage completely, so we can deliver near-lossless
                    // true 24-bit hill-shading and water depth (step 4..8) at full 20 FPS!
                    int[] steps = isDirect ? new int[]{4, 8, 12, 16, 24} : new int[]{16, 20, 24, 32, 44};
                    int runCap = isDirect ? 3600 : 1200;
                    for (int st : steps) {
                        quantize2D(raw, base, st, st, st);
                        if (countRuns(base) <= runCap) break;
                    }
                } else if (rich) {
                    quantize2D(raw, base, 12, 12, 12);
                } else {
                    for (int r = 0; r < n; r++) System.arraycopy(raw[r], 0, base[r], 0, n);
                }
                v.terrainGrid = base;
            }

            int[][] grid = new int[n][n];
            for (int r = 0; r < n; r++) System.arraycopy(v.terrainGrid[r], 0, grid[r], 0, n);

            if (entOn && ents != null) {
                for (MapEntities.Entry en : ents) {
                    int ec = Math.floorDiv((int) Math.floor(en.x()), step) - (cellX - half);
                    int er = Math.floorDiv((int) Math.floor(en.z()), step) - (cellZ - half);
                    int[][] face = n >= 72
                            ? MapEntities.faceGrid(plugin, p, en, 8, null)
                            : MapEntities.faceGrid(plugin, p, en, 5, null);
                    int top = er - face.length / 2, left = ec - face[0].length / 2;
                    for (int fr = 0; fr < face.length; fr++) {
                        int gr = top + fr;
                        if (gr < 0 || gr >= n) continue;
                        double dy = gr + 0.5 - h, dySq = dy * dy;
                        for (int fc = 0; fc < face[fr].length; fc++) {
                            int gc = left + fc;
                            if (gc < 0 || gc >= n) continue;
                            if (circle) {
                                double dx = gc + 0.5 - h;
                                if (dx * dx + dySq > hSq) continue;
                            }
                            int argb = face[fr][fc];
                            if ((argb >>> 24) >= 128) grid[gr][gc] = argb & 0xFFFFFF;
                        }
                    }
                }
            }

            // Only re-encode rows whose pixels actually changed (saves ~90% work when only a mob moved)
            int[][] prevGrid = v.lastFinalGrid;
            if (isDirect) {
                Component[] prevComps = v.rowComps;
                Component[] comps = new Component[n];
                boolean canDiff = !terrainChanged && prevComps.length == n && prevGrid != null && prevGrid.length == n;
                net.kyori.adventure.text.TextComponent.Builder all = Component.text();
                for (int r = 0; r < n; r++) {
                    if (canDiff && java.util.Arrays.equals(grid[r], prevGrid[r])) {
                        comps[r] = prevComps[r];
                    } else {
                        comps[r] = direct.buildRow(r, grid[r]);
                    }
                    all.append(comps[r]);
                }
                v.lastFinalGrid = grid;
                v.rowComps = comps;
                v.rows = new String[0];
                v.rowsComp = all.build();
            } else {
                String[] prevRows = v.rows;
                String[] rows = new String[n];
                boolean canDiff = !terrainChanged && prevRows.length == n && prevGrid != null && prevGrid.length == n;
                for (int r = 0; r < n; r++) {
                    if (canDiff && java.util.Arrays.equals(grid[r], prevGrid[r])) {
                        rows[r] = prevRows[r];
                    } else {
                        rows[r] = row(grid[r], s.px());
                    }
                }
                v.lastFinalGrid = grid;
                v.rows = rows;
            }
        }

        boolean pinsChanged = false;
        if (terrainChanged || now - v.lastPinsAt >= 2000L) {
            v.lastPinsAt = now;
            pinsChanged = true;
            java.util.List<int[]> pCells = map.pinCells(p, w, loc.getX(), loc.getZ(), step, n, 5, s.circle());
            if (isDirect) {
                v.pinsComp = direct.buildPins(pCells, n, s.px());
                v.pins = "";
            } else {
                // home pins inside the frame: kzpin_<row> pictures (each made for its row by the export), moved along the
                // line with spaces; the pin's tip on the cell's middle
                StringBuilder pins = new StringBuilder(64);
                int ps = pinPx(s.px()), cursor = 0;
                for (int[] c : pCells) {
                    if (c[0] >= n || c[1] >= n) continue;
                    int x = c[0] * s.px() + s.px() / 2 - ps / 2;
                    if (x != cursor) pins.append("<space:").append(x - cursor).append('>');
                    pins.append("<image:kzpin_").append(c[1]).append("><space:-1>");
                    cursor = x + ps;
                }
                v.pins = pins.toString();
            }
        }

        if (isDirect && (mapChanged || dirChanged || pinsChanged)) {
            Component composed = direct.composeOverlay(v.rowsComp, v.pinsComp, dir);
            v.directComp = composed;
            direct.push(p, composed);
        }
    }

    /** Pure per-pixel 2D RGB quantization (never chains horizontally, so zero streaks or stripes). */
    private static void quantize2D(int[][] raw, int[][] dst, int sr, int sg, int sb) {
        int hr = sr / 2, hg = sg / 2, hb = sb / 2;
        for (int r = 0; r < raw.length; r++) {
            int[] srcRow = raw[r], dstRow = dst[r];
            for (int c = 0; c < srcRow.length; c++) {
                int rgb = srcRow[c];
                if (rgb < 0) { dstRow[c] = -1; continue; }
                int rr = Math.min(255, ((rgb >> 16 & 255) + hr) / sr * sr);
                int gg = Math.min(255, ((rgb >> 8 & 255) + hg) / sg * sg);
                int bb = Math.min(255, ((rgb & 255) + hb) / sb * sb);
                dstRow[c] = (rr << 16) | (gg << 8) | bb;
            }
        }
    }

    private static int countRuns(int[][] grid) {
        int total = 0;
        for (int[] line : grid) {
            int i = 0, len = line.length;
            while (i < len) {
                int c = line[i], j = i + 1;
                while (j < len && line[j] == c) j++;
                total++;
                i = j;
            }
        }
        return total;
    }

    /** the pin picture's size for px per cell (same as the Java HUD export: about 2.8 cells, at least 9 px) */
    static int pinPx(int px) { return (int) Math.max(9, Math.round(2.8 * px)); }

    /** one row as MiniMessage: runs of one colour as wide images, empty places as spaces */
    static String row(int[] line, int px) {
        StringBuilder sb = new StringBuilder(line.length * 12);
        int i = 0;
        while (i < line.length) {
            int c = line[i], j = i + 1;
            while (j < line.length && line[j] == c) j++;
            int len = j - i;
            if (c < 0) {
                sb.append("<space:").append(len * px).append('>');
            } else {
                sb.append("<color:#")
                  .append(HEX[(c >>> 20) & 15]).append(HEX[(c >>> 16) & 15])
                  .append(HEX[(c >>> 12) & 15]).append(HEX[(c >>> 8) & 15])
                  .append(HEX[(c >>> 4) & 15]).append(HEX[c & 15])
                  .append("><image:kzm").append(len)
                  .append("></color><space:-1>");
            }
            i = j;
        }
        return sb.toString();
    }
}
