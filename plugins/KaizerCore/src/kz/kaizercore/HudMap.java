package kz.kaizercore;

import java.util.List;

import java.util.concurrent.ConcurrentHashMap;

import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The minimap on the Bedrock HUD, drawn by JSON UI only (no glyphs, no add-on). The HUD pack from HUD Studio draws
 * it when the HUD has a Minimap element (src-tauri/src/minimap.rs); else the small pack this class writes.
 * Both read the same SUBTITLE (keep them in step):
 * <pre>"KZMg" + X + Y + D + 2 letters per cell, (n + 1) x (n + 1) cells, row by row (n = 32: ~2.2 KB)</pre>
 * <ul>
 *   <li>Cells sit on fixed world squares (blocks-per-cell wide): walking does not change what a cell shows.</li>
 *   <li>X / Y ("a".."h"): how far the player is inside the middle cell, in eighths; the pack slides the grid by
 *       that much, so the map glides instead of jumping a whole cell. The player is a dot fixed in the middle.</li>
 *   <li>D ("a".."p"): which way the player faces, 16 steps clockwise from north (the arrow's picture).</li>
 *   <li>"aa" = nothing, else the map palette index (base * 4 + shade) as two letters; "KZMgOFF" hides the map.</li>
 *   <li>n (cells across, 32 / 40 / 48) is the Minimap element's Detail, in hud.yml (minimap.cells).</li>
 * </ul>
 * The HUD goes out as the title with no subtitle, so the subtitle is the map's own; {@link TitleChannel} sends
 * both and pauses them while another plugin's title is on screen. A store panel in the pack keeps the last map
 * after the game clears the subtitle, so only a changed map is sent.
 * Letters only, and no "#": JSON UI read slices that looked like numbers ("00") or began with "#" wrongly.
 */
final class HudMap {

    /** cells across the map's box (menu maps); a HUD Minimap element may set 40 or 48 */
    static final int CELLS = 32;
    /** "KZMg" + X + Y + D */
    static final int HEAD_LEN = 7;
    /** directions of the player arrow (letters a..p) */
    static final int DIRS = 16;
    /** slide steps per cell (letters a..h) */
    static final int SLIDE = 8;
    /** what every map string starts with (the pack's store keeps only these) */
    static final String MARK = "KZMg";
    static final String OFF = MARK + "OFF";

    private final KaizerCorePlugin plugin;
    private final MapRenderer renderer;
    private Settings cfg = Settings.read(null);
    /** the HUD pack or built-in HD minimap pack draws the map on Bedrock */
    private boolean bedrockDrawn;
    /** true when KaizerCore's built-in 61x61 collision-free glyph minimap pack is active */
    private volatile boolean bedrockHdActive;
    private final Map<UUID, Boolean> circleCache = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> rightSideCache = new ConcurrentHashMap<>();
    private final Map<UUID, BedrockMinimapPack.Quality> qualityCache = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> zoomCache = new ConcurrentHashMap<>();

    record Settings(boolean enabled, boolean defaultOn, int step, int intervalTicks, int chunksPerTick,
                    long refreshSeconds, Set<String> worlds, boolean caves) {

        static Settings read(ConfigurationSection c) {
            if (c == null) c = new org.bukkit.configuration.MemoryConfiguration();
            Set<String> worlds = new HashSet<>();
            for (String w : c.getStringList("worlds")) worlds.add(w.toLowerCase(Locale.ROOT));
            return new Settings(
                    c.getBoolean("enabled", false),
                    c.getBoolean("default-on", true),
                    Math.max(1, Math.min(4, c.getInt("blocks-per-cell", 2))),
                    Math.max(2, c.getInt("interval-ticks", 3)),
                    Math.max(1, c.getInt("chunks-per-tick", 8)),
                    Math.max(1, c.getLong("refresh-seconds", 30)),
                    worlds,
                    !"off".equalsIgnoreCase(c.getString("roofed-worlds", "cave")));
        }
    }

    HudMap(KaizerCorePlugin plugin) {
        this.plugin = plugin;
        this.renderer = new MapRenderer(plugin);
    }

    Settings settings() { return cfg; }

    boolean running() { return renderer.running(); }

    /**
     * (Re)reads config.yml's minimap section and starts or stops the renderer.
     * Who draws the map on Bedrock: the HUD pack, when the HUD made in HUD Studio has a Minimap element (hud.yml
     * says so: minimap.enabled, with its place and size in the pack), and GUI Studio menus with a Map element.
     * minimap.enabled alone only keeps the renderer ready for them; KaizerCore no longer makes its own pack.
     */
    private final Map<UUID, Boolean> onCache = new ConcurrentHashMap<>();
    private volatile org.bukkit.configuration.file.YamlConfiguration cachedHudCfg;
    private volatile boolean cachedInHud;
    private volatile boolean cachedHudHd;
    private volatile boolean cachedHudRight = true;
    private volatile int cachedStep = 2;
    private volatile int cachedCells = CELLS;
    private volatile int cachedPins;
    private volatile boolean cachedCircle;

    private void syncHudCache() {
        Hud h = plugin.hud();
        org.bukkit.configuration.file.YamlConfiguration y = h != null ? h.config() : null;
        if (y == cachedHudCfg && y != null) return;
        boolean in = y != null && y.getBoolean("minimap.enabled", false);
        boolean hd = in && y.getBoolean("minimap.hd", false);
        int st = in ? y.getInt("minimap.blocks-per-cell", cfg.step()) : cfg.step();
        int n = in ? y.getInt("minimap.cells", CELLS) : CELLS;
        cachedInHud = in;
        cachedHudHd = hd;
        cachedHudRight = !in || !"left".equalsIgnoreCase(y.getString("minimap.side", "right"));
        cachedStep = Math.max(1, Math.min(4, st));
        cachedCells = n >= 48 ? 48 : n >= 40 ? 40 : 32;
        cachedPins = in ? Math.max(0, Math.min(5, y.getInt("minimap.pins", 5))) : 0;
        cachedCircle = in && "circle".equalsIgnoreCase(y.getString("minimap.shape", "square"));
        cachedHudCfg = y;
    }

    void reload() {
        cfg = Settings.read(plugin.getConfig().getConfigurationSection("minimap"));
        cachedHudCfg = null;
        onCache.clear();
        circleCache.clear();
        rightSideCache.clear();
        qualityCache.clear();
        zoomCache.clear();
        syncHudCache();
        renderer.stop();
        GeyserPacks.forget("map");   // older versions handed out their own map pack under this name
        removeOldPack();
        bedrockHdActive = false;
        bedrockDrawn = false;
        if (!cfg.enabled()) {
            GeyserPacks.forget("minimap");
            return;
        }
        if (MapRenderer.folia()) {
            GeyserPacks.forget("minimap");
            plugin.getLogger().warning("The minimap is not available on Folia yet.");
            return;
        }
        boolean hudDraws = inHud();
        boolean wantHd = (!hudDraws || cachedHudHd) && plugin.getConfig().getBoolean("minimap.bedrock-hd", true);
        if (wantHd) {
            try {
                java.nio.file.Path pack = BedrockMinimapPack.ensurePack(plugin);
                GeyserPacks.use(plugin, "minimap", pack);
                bedrockHdActive = true;
                bedrockDrawn = true;
                plugin.getLogger().info("Minimap: HD Bedrock pack ready (61/82/122, auto-safe PUA pages " + BedrockMinimapPack.activePagesSummary() + ") -> " + pack.getFileName());
            } catch (Throwable t) {
                GeyserPacks.forget("minimap");
                plugin.getLogger().warning("Minimap: could not build HD Bedrock pack: " + t.getMessage());
            }
        } else {
            GeyserPacks.forget("minimap");
            bedrockDrawn = hudDraws;
            if (!hudDraws) {
                plugin.getLogger().info("Minimap: ready (minimap.enabled). The Bedrock HUD shows it once the HUD from HUD Studio has a Minimap element"
                        + " (or set minimap.bedrock-hd: true); GUI Studio menus with a Map element use it too.");
            }
        }
        // the renderer feeds Bedrock HUD minimap, Java HUD (BetterHud), and GUI Studio Map elements
        renderer.start(cfg.chunksPerTick(), cfg.refreshSeconds());
    }

    /** true when KaizerCore's built-in 61x61 HD Bedrock minimap pack is active */
    boolean bedrockHd() { return bedrockHdActive; }

    /** Subtitle string that hides the currently active Bedrock HUD minimap. */
    String offPayload() { return bedrockHdActive ? BedrockMinimapPack.OFF : OFF; }

    /** True when {@code plain} is a KaizerCore minimap subtitle (either HUD Studio KZMg or HD KZMH). */
    static boolean isOwnSubtitle(String plain) {
        return plain != null && (plain.startsWith(MARK) || plain.contains(BedrockMinimapPack.MARK));
    }

    static boolean isOffPayload(String payload) {
        return OFF.equals(payload) || BedrockMinimapPack.OFF.equals(payload);
    }

    boolean isCircle(Player p) {
        boolean def = cachedHudHd ? cachedCircle : !"square".equalsIgnoreCase(plugin.getConfig().getString("minimap.shape", "circle"));
        if (p == null) return def;
        Boolean cached = circleCache.get(p.getUniqueId());
        if (cached != null) return cached;
        Byte b = p.getPersistentDataContainer().get(KaizerCorePlugin.key("map_circle"), PersistentDataType.BYTE);
        boolean v = b == null ? def : b != 0;
        circleCache.put(p.getUniqueId(), v);
        return v;
    }

    void setCircle(Player p, boolean circle) {
        p.getPersistentDataContainer().set(KaizerCorePlugin.key("map_circle"), PersistentDataType.BYTE, (byte) (circle ? 1 : 0));
        circleCache.put(p.getUniqueId(), circle);
    }

    boolean isRightSide(Player p) {
        boolean def = cachedHudHd ? cachedHudRight : !"left".equalsIgnoreCase(plugin.getConfig().getString("minimap.side", "right"));
        if (p == null) return def;
        Boolean cached = rightSideCache.get(p.getUniqueId());
        if (cached != null) return cached;
        Byte b = p.getPersistentDataContainer().get(KaizerCorePlugin.key("map_right"), PersistentDataType.BYTE);
        boolean v = b == null ? def : b != 0;
        rightSideCache.put(p.getUniqueId(), v);
        return v;
    }

    void setRightSide(Player p, boolean right) {
        p.getPersistentDataContainer().set(KaizerCorePlugin.key("map_right"), PersistentDataType.BYTE, (byte) (right ? 1 : 0));
        rightSideCache.put(p.getUniqueId(), right);
    }

    BedrockMinimapPack.Quality hdQuality(Player p) {
        BedrockMinimapPack.Quality def = BedrockMinimapPack.Quality.parse(
                plugin.getConfig().getString("minimap.bedrock-quality", "high"), BedrockMinimapPack.Quality.HIGH);
        if (p == null) return def;
        BedrockMinimapPack.Quality cached = qualityCache.get(p.getUniqueId());
        if (cached != null) return cached;
        String saved = p.getPersistentDataContainer().get(KaizerCorePlugin.key("map_quality"), PersistentDataType.STRING);
        BedrockMinimapPack.Quality v = BedrockMinimapPack.Quality.parse(saved, def);
        qualityCache.put(p.getUniqueId(), v);
        return v;
    }

    void setHdQuality(Player p, BedrockMinimapPack.Quality q) {
        p.getPersistentDataContainer().set(KaizerCorePlugin.key("map_quality"), PersistentDataType.STRING, q.name);
        qualityCache.put(p.getUniqueId(), q);
    }

    /** Blocks per world cell for HD Java/Bedrock minimaps (defaults to 1 = crisp 1:1 blocks). */
    int hdZoom(Player p) {
        int def = Math.max(1, Math.min(4, plugin.getConfig().getInt("minimap.hd-zoom", 1)));
        if (p == null) return def;
        Integer cached = zoomCache.get(p.getUniqueId());
        if (cached != null) return cached;
        Byte b = p.getPersistentDataContainer().get(KaizerCorePlugin.key("map_zoom"), PersistentDataType.BYTE);
        int v = b == null ? def : Math.max(1, Math.min(4, b.intValue()));
        zoomCache.put(p.getUniqueId(), v);
        return v;
    }

    void setHdZoom(Player p, int zoom) {
        int z = Math.max(1, Math.min(4, zoom));
        p.getPersistentDataContainer().set(KaizerCorePlugin.key("map_zoom"), PersistentDataType.BYTE, (byte) z);
        zoomCache.put(p.getUniqueId(), z);
    }

    /** the HUD from HUD Studio has a Minimap element: its pack draws the map */
    boolean inHud() {
        syncHudCache();
        return cachedInHud;
    }

    /** blocks per map cell: the Minimap element's setting, else config.yml's */
    int step() {
        syncHudCache();
        return cachedStep;
    }

    void stop() { renderer.stop(); }

    /* ───────────── per player ───────────── */

    boolean isOn(Player p) {
        UUID id = p.getUniqueId();
        Boolean cached = onCache.get(id);
        if (cached != null) return cached;
        Byte b = p.getPersistentDataContainer().get(KaizerCorePlugin.key("map"), PersistentDataType.BYTE);
        boolean on = b == null ? cfg.defaultOn() : b != 0;
        onCache.put(id, on);
        return on;
    }

    void setOn(Player p, boolean on) {
        p.getPersistentDataContainer().set(KaizerCorePlugin.key("map"), PersistentDataType.BYTE, (byte) (on ? 1 : 0));
        onCache.put(p.getUniqueId(), on);
    }

    /* ───────────── the big map of menus ───────────── */

    /** which world a big map shows, whether the player is in it, the place it opens on and the cave band */
    record BigView(World world, boolean here, double x, double z, int band) {}

    BigView bigView(Player p, MenuDef.Element e) {
        if (MapRenderer.folia()) return null;
        if (!renderer.running()) renderer.start(cfg.chunksPerTick(), cfg.refreshSeconds());
        World w = p.getWorld();
        String wanted = plugin.resolveText(p, e.mapWorld).trim();
        if (!wanted.isEmpty() && !wanted.contains("{")) {
            World named = org.bukkit.Bukkit.getWorld(wanted);
            if (named != null) w = named;
        }
        boolean here = w.equals(p.getWorld());
        org.bukkit.Location c = here ? p.getLocation() : w.getSpawnLocation();
        boolean point = "point".equalsIgnoreCase(e.mapCenter);
        return new BigView(w, here, point ? e.mapX + 0.5 : c.getX(), point ? e.mapZ + 0.5 : c.getZ(), band(w, c.getY()));
    }

    /** config.yml minimap.smooth-world-map: false = the big map on Java as KaizerCore 1.2.1 drew it */
    boolean smoothWorldMap() { return !MapRenderer.folia() && plugin.getConfig().getBoolean("minimap.smooth-world-map", true); }

    boolean richColors() { return plugin.getConfig().getBoolean("minimap.rich-colors", true); }

    boolean showEntities() { return plugin.getConfig().getBoolean("minimap.show-entities", true); }

    int maxEntities() { return Math.max(0, Math.min(96, plugin.getConfig().getInt("minimap.max-entities", 32))); }

    /** menus with a big map are here: the map keeps up with the world from now on, whether somebody looks at it or not */
    void menusLoaded(java.util.Collection<MenuDef> menus) {
        if (MapRenderer.folia()) return;
        boolean big = menus.stream().anyMatch(m -> m.elements.stream().anyMatch(e -> e.type == MenuDef.Type.MAP && "world".equalsIgnoreCase(e.mapMode)));
        renderer.learning(big && plugin.getConfig().getBoolean("minimap.learn", true));
        if (big && !renderer.running()) renderer.start(cfg.chunksPerTick(), cfg.refreshSeconds());
    }

    void warmAround(World w, double x, double z, int radius, int band) {
        if (w != null) renderer.warm(w, (int) Math.floor(x), (int) Math.floor(z), radius, 32, band);
    }

    static final int HOME_COLOR = 0xFF961E;

    /** pins on a big map: the player's homes and what add-ons give, at most 120 */
    List<kz.kaizercore.api.addon.MapMarker> markers(Player p, World w) {
        List<kz.kaizercore.api.addon.MapMarker> out = new java.util.ArrayList<>();
        for (Homes.Home h : homesOf(p)) {
            if (h.world().equalsIgnoreCase(w.getName())) out.add(new kz.kaizercore.api.addon.MapMarker("home:" + h.name(), h.x(), h.z(), h.name(), HOME_COLOR));
        }
        if (plugin.addons() != null) out.addAll(plugin.addons().mapMarkers(p, w));
        return out.size() > 120 ? out.subList(0, 120) : out;
    }

    /** what a player switched off on the big map: "markers", "names" */
    private final Map<UUID, Set<String>> layersOff = new ConcurrentHashMap<>();

    boolean layerOn(UUID id, String layer) {
        Set<String> off = layersOff.get(id);
        return off == null || !off.contains(layer);
    }

    /** map:markers / map:names / map:entities, true when it was one of them */
    boolean toggleLayer(Player p, String what) {
        String w = what.trim().toLowerCase(Locale.ROOT);
        if (w.equals("mobs") || w.equals("faces")) w = "entities";
        if (!w.equals("markers") && !w.equals("names") && !w.equals("entities")) return false;
        Set<String> off = layersOff.computeIfAbsent(p.getUniqueId(), k -> ConcurrentHashMap.newKeySet());
        if (!off.remove(w)) off.add(w);
        return true;
    }

    /** "to 120 -340" → {120, -340}, else null */
    static double[] place(String what) {
        String[] s = what.trim().split("[\\s,]+");
        if (s.length < 3 || !s[0].equalsIgnoreCase("to")) return null;
        try {
            return new double[]{Double.parseDouble(s[1]), Double.parseDouble(s[2])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** a world's name for people: "world_the_end" → "World the end" */
    static String worldName(World w) {
        String s = w.getName().replaceAll("[_\\-]+", " ").trim();
        return s.isEmpty() ? w.getName() : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** {map_world} {map_x} {map_z} {map_zoom} {map_bar} (blocks in a sixth of the map's short side) {map_markers} {map_names} for the texts of the page; true when one of them changed */
    boolean publish(Player p, World world, int x, int z, int step, double shortCells) {
        UUID id = p.getUniqueId();
        boolean changed = false;
        String[][] all = {{"map_world", worldName(world)}, {"map_x", String.valueOf(x)}, {"map_z", String.valueOf(z)}, {"map_zoom", String.valueOf(step)}, {"map_bar", String.valueOf(Math.round(shortCells * step / 6))},
                {"map_markers", layerOn(id, "markers") ? "ON" : "OFF"}, {"map_names", layerOn(id, "names") ? "ON" : "OFF"}};
        for (String[] kv : all) {
            if (kv[1].equals(plugin.getSessionVar(id, kv[0], null))) continue;
            plugin.setSessionVar(id, kv[0], kv[1]);
            changed = true;
        }
        return changed;
    }

    /** the first block of the middle cell of a Bedrock big map, in cells of the view's step */
    private static int middle(double at, int pan, int step) { return Math.floorDiv((int) Math.floor(at), step) + pan; }

    /**
     * Bedrock's big map as rows of coloured strips (BedrockMapText): the first text is the way the player faces (a..p,
     * z = no arrow), then one text per row. All of it is on the player's device, so it is dragged without the server.
     */
    String[] rows(Player p, MenuDef.Element e) {
        int rows = e.mapRows, cols = e.mapCols;
        String[] out = new String[e.bedrockParts];
        java.util.Arrays.fill(out, "");
        out[0] = "z";
        BigView v = bigView(p, e);
        if (v == null || rows < 1) return out;
        int[] view = bedrockView(p, e);
        int st = view[2], left = middle(v.x(), view[0], st) - cols / 2, top = middle(v.z(), view[1], st) - rows / 2;
        renderer.warm(v.world(), (left + cols / 2) * st, (top + rows / 2) * st, (Math.max(cols, rows) / 2 + 1) * st, 32, v.band());
        MapRenderer.Sampler sampler = renderer.bigSampler(v.world(), v.band(), 60);
        short[][] g = new short[rows][cols];
        boolean rich = richColors();
        boolean v2 = e.mapPalette >= 2;
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
            if (v2) {
                int rgb = rich ? sampler.cellRgb((left + c) * st, (top + r) * st, st)
                        : MapRenderer.lookRgb(sampler.cell((left + c) * st, (top + r) * st, st));
                g[r][c] = BedrockMapText.matchRgb640(rgb);
            } else {
                g[r][c] = rich
                        ? BedrockMapText.matchTerrainRgb(sampler.cellRgb((left + c) * st, (top + r) * st, st))
                        : (short) BedrockMapText.colour(sampler.cell((left + c) * st, (top + r) * st, st));
            }
        }
        if (!v2 && !rich) {
            for (short[] row : g) BedrockMapText.calm(row);
        }
        if (showEntities() && layerOn(p.getUniqueId(), "entities")) {
            List<MapEntities.Entry> ents = MapEntities.collect(
                    p, v.world(), v.band(), left, top, cols, rows, st, 1.0,
                    (left + cols / 2.0) * st, (top + rows / 2.0) * st, maxEntities());
            int faceEight = v2 ? 8 : 5;
            for (MapEntities.Entry en : ents) {
                int ec = Math.floorDiv((int) Math.floor(en.x()), st) - left;
                int er = Math.floorDiv((int) Math.floor(en.z()), st) - top;
                BedrockMapText.stamp(g, ec, er, MapEntities.faceGrid(plugin, p, en, faceEight, null), v2);
            }
        }
        boolean showMarkers = layerOn(p.getUniqueId(), "markers");
        boolean showNames = layerOn(p.getUniqueId(), "names");
        if (showMarkers) {
            List<kz.kaizercore.api.addon.MapMarker> list = markers(p, v.world());
            List<int[]> occupied = new java.util.ArrayList<>(list.size() * 2);
            List<int[]> coords = new java.util.ArrayList<>(list.size());
            // Pass 1: stamp all pins first so later pins never overwrite earlier labels
            for (kz.kaizercore.api.addon.MapMarker m : list) {
                int mc = Math.floorDiv((int) Math.floor(m.x()), st) - left;
                int mr = Math.floorDiv((int) Math.floor(m.z()), st) - top;
                coords.add(new int[]{mc, mr});
                if (mc >= -3 && mc < cols + 3 && mr >= -5 && mr < rows + 5) {
                    BedrockMapText.pin(g, mc, mr, m.color(), v2);
                    occupied.add(new int[]{mc - 3, mr - 5, mc + 3, mr + 1});
                }
            }
            // Pass 2: draw bitmap labels only when the pack does not have native Bedrock text label slots
            if (showNames && e.mapLabels == 0) {
                int labelCount = 0;
                for (int i = 0; i < list.size() && labelCount < 24; i++) {
                    kz.kaizercore.api.addon.MapMarker m = list.get(i);
                    if (m.label() == null || m.label().isBlank()) continue;
                    int[] pos = coords.get(i);
                    int mc = pos[0], mr = pos[1];
                    if (mc < 2 || mc >= cols - 2 || mr < 2 || mr >= rows - 2) continue;
                    BedrockMapText.label(g, mc, mr - 4, mr, m.label(), occupied, v2);
                    labelCount++;
                }
            }
        }
        if (v.here()) {
            org.bukkit.Location me = p.getLocation();
            int c = Math.floorDiv(me.getBlockX(), st) - left, r = Math.floorDiv(me.getBlockZ(), st) - top;
            // the picture of the arrow stands in the middle of the map; anywhere else the player is a dot in the land
            if (c == cols / 2 && r == rows / 2) out[0] = String.valueOf(direction(me.getYaw()));
            else BedrockMapText.dot(g, c, r, v2);
        }
        for (int r = 0; r < rows; r++) out[r + 1] = BedrockMapText.row(g[r], e.mapPage, v2);
        // the land around it, coarser. The four sharp cells of a coarse one start at the middle cell, so both lie on each
        // other whatever the middle is
        int far = st * 4, midC = left + cols / 2, midR = top + rows / 2;
        short[] line = new short[e.mapFarCols];
        for (int r = 0; r < e.mapFarRows; r++) {
            int z = (midR + (r - e.mapFarRows / 2) * 4 + 2) * st;
            for (int c = 0; c < line.length; c++) {
                int farLook = sampler.far((midC + (c - line.length / 2) * 4 + 2) * st, z, far);
                line[c] = v2 ? BedrockMapText.matchRgb640(MapRenderer.lookRgb(farLook)) : (short) BedrockMapText.colour(farLook);
            }
            out[1 + rows + r] = BedrockMapText.row(line, e.mapPage, v2);
        }
        // a spot is offered only where somebody has been
        for (int i = 0; i < e.mapSpots.length / 2; i++) {
            boolean land = false;
            for (int dz = -1; dz <= 1 && !land; dz++) for (int dx = -1; dx <= 1 && !land; dx++) {
                land = sampler.far((midC + e.mapSpots[i * 2] + dx * 24) * st, (midR + e.mapSpots[i * 2 + 1] + dz * 16) * st, Math.max(16, far)) != 0;
            }
            out[1 + rows + e.mapFarRows + i] = land ? "" : null;
        }
        return out;
    }

    /**
     * Native Bedrock text labels for visible markers on a big map: each non-null entry encodes
     * {@code "~" + 9 bits X + 9 bits Y + "~" + name} so Bedrock JSON UI binary spacers position real crisp
     * Minecraft text (lowercase, Thai, Unicode, drop shadow) right above each pin — matching Java World Map.
     */
    String[] mapLabels(Player p, MenuDef.Element e) {
        String[] out = new String[Math.max(0, e.mapLabels)];
        if (out.length == 0 || !layerOn(p.getUniqueId(), "markers") || !layerOn(p.getUniqueId(), "names")) return out;
        BigView v = bigView(p, e);
        if (v == null || e.mapRows < 1 || e.mapCols < 1) return out;
        int[] view = bedrockView(p, e);
        int st = view[2], cols = e.mapCols, rows = e.mapRows;
        int left = middle(v.x(), view[0], st) - cols / 2, top = middle(v.z(), view[1], st) - rows / 2;
        List<int[]> placed = new java.util.ArrayList<>(out.length);
        int count = 0;
        for (kz.kaizercore.api.addon.MapMarker m : markers(p, v.world())) {
            if (count >= out.length) break;
            if (m.label() == null || m.label().isBlank()) continue;
            String clean = m.label().replaceAll("§.", "").replaceAll("&[0-9a-fk-orA-FK-OR]", "").trim();
            if (clean.isEmpty()) continue;
            if (clean.length() > 18) clean = clean.substring(0, 18);
            int mc = Math.floorDiv((int) Math.floor(m.x()), st) - left;
            int mr = Math.floorDiv((int) Math.floor(m.z()), st) - top;
            if (mc < 4 || mc >= cols - 4 || mr < 8 || mr >= rows - 4) continue;
            // Light vertical collision nudge so close homes stack neatly without overlapping text
            int ny = mr;
            for (int tries = 0; tries < 4; tries++) {
                boolean clash = false;
                for (int[] prev : placed) {
                    if (Math.abs(mc - prev[0]) < 16 && Math.abs(ny - prev[1]) < 7) {
                        clash = true;
                        break;
                    }
                }
                if (!clash) break;
                ny -= 7;
            }
            if (ny < 6) ny = mr + 10;
            mc = Math.max(0, Math.min(511, mc));
            ny = Math.max(0, Math.min(511, ny));
            placed.add(new int[]{mc, ny});
            out[count++] = encodeMapLabel(mc, ny, clean);
        }
        return out;
    }

    private static String encodeMapLabel(int x, int y, String text) {
        StringBuilder sb = new StringBuilder(20 + text.length());
        sb.append('~');
        for (int b = 8; b >= 0; b--) sb.append(((x >> b) & 1) != 0 ? 'b' : 'a');
        for (int b = 8; b >= 0; b--) sb.append(((y >> b) & 1) != 0 ? 'b' : 'a');
        sb.append('~').append(text);
        return sb.toString();
    }

    /** a Bedrock player pressed form button {@code part} of the map: true when it was a spot, the sheet's middle goes there */
    boolean toSpot(Player p, MenuDef.Element e, int part) {
        int i = part - 1 - e.mapRows - e.mapFarRows;
        if (e.mapCols == 0 || i < 0 || i >= e.mapSpots.length / 2) return false;
        int[] v = bedrockView(p, e);
        v[0] = Math.max(-1_000_000, Math.min(1_000_000, v[0] + e.mapSpots[i * 2]));
        v[1] = Math.max(-1_000_000, Math.min(1_000_000, v[1] + e.mapSpots[i * 2 + 1]));
        keepViews(p);
        return true;
    }

    /** the letter the pack picks the size of the map by ('a' = the whole sheet), 0 when no map of the page has sizes */
    char zoomLetter(Player p, MenuDef menu) {
        for (MenuDef.Element e : menu.elements) if (e.type == MenuDef.Type.MAP && e.mapCols > 0 && e.mapZooms > 1) return (char) ('a' + Math.min(e.mapZooms - 1, bedrockView(p, e)[3]));
        return 0;
    }

    /**
     * Zooms of the Bedrock map: first the same sheet in the sizes the pack has (mapZooms), then sheets of finer land,
     * half the blocks per cell each, down to one block. Close up every house is there; the coarse land goes on around it.
     */
    private static int zooms(MenuDef.Element e) { return e.mapZooms + Integer.numberOfTrailingZeros(Integer.highestOneBit(Math.max(1, e.mapBlocksPerCell))); }

    private static void zoomTo(int[] view, MenuDef.Element e, int zoom) {
        zoom = Math.max(0, Math.min(zooms(e) - 1, zoom));
        int step = Math.max(1, Math.max(1, Math.min(16, e.mapBlocksPerCell)) >> Math.max(0, zoom - e.mapZooms + 1));
        view[0] = (int) Math.round(view[0] * (double) view[2] / step);
        view[1] = (int) Math.round(view[1] * (double) view[2] / step);
        view[2] = step;
        view[3] = zoom;
    }

    private final Set<UUID> waited = ConcurrentHashMap.newKeySet();

    /** the page has a big map whose files are not read yet: it opens a moment later (at most a second). true = wait */
    boolean waitFor(Player p, MenuDef menu, Runnable open) {
        if (waited.remove(p.getUniqueId())) return false;
        boolean map = false;
        for (MenuDef.Element e : menu.elements) map |= e.type == MenuDef.Type.MAP && e.mapCols > 0;
        if (!map || MapRenderer.folia() || !org.bukkit.Bukkit.isPrimaryThread()) return false;
        if (!keepViews.contains(p.getUniqueId())) bedrockViews.remove(p.getUniqueId());
        if (allReady(p, menu)) return false;
        whenReady(p, menu, () -> {
            waited.add(p.getUniqueId());
            open.run();
        });
        return true;
    }

    private boolean allReady(Player p, MenuDef menu) {
        boolean ready = true;
        for (MenuDef.Element e : menu.elements) {
            if (e.type != MenuDef.Type.MAP || e.mapCols == 0) continue;
            BigView v = bigView(p, e);
            if (v == null) continue;
            int[] view = bedrockView(p, e);
            int st = view[2], x = middle(v.x(), view[0], st) * st, z = middle(v.z(), view[1], st) * st, w = (e.mapCols / 2 + 1) * st, h = (e.mapRows / 2 + 1) * st;
            ready &= st >= 16 ? renderer.farReady(v.world(), v.band(), x - w, z - h, x + w, z + h) : renderer.ready(v.world(), v.band(), x - w, z - h, x + w, z + h);
            if (e.mapFarRows == 0) continue;
            int fw = (e.mapFarCols / 2 + 1) * 4 * st, fh = (e.mapFarRows / 2 + 1) * 4 * st;
            ready &= st * 4 >= 16 ? renderer.farReady(v.world(), v.band(), x - fw, z - fh, x + fw, z + fh) : renderer.ready(v.world(), v.band(), x - fw, z - fh, x + fw, z + fh);
        }
        return ready;
    }

    /** opens a Bedrock page again once the files of its big maps are read (at most a second) */
    void whenReady(Player p, MenuDef menu, Runnable open) { whenReady(p, menu, open, 10); }

    private void whenReady(Player p, MenuDef menu, Runnable open, int tries) {
        boolean ready = tries <= 0 || allReady(p, menu);
        Sched.entityLater(plugin, p, ready ? 1 : 2, ready ? open : () -> whenReady(p, menu, open, tries - 1));
    }

    /** null when the player should see the map, else why not (for /kcore map status) */
    String whyNot(Player p) {
        if (!running()) return "the minimap is off on this server (minimap.enabled)";
        if (!bedrockDrawn) return "the HUD has no Minimap element (add one in HUD Studio and export the HUD)";
        if (!plugin.isBedrock(p)) return JavaHudMap.drawing(p) ? "Java: BetterHud draws it on the HUD" : "Java: shown only when a HUD Minimap element (BetterHud) or GUI Map element is added";
        if (!p.isOnline() || p.isDead()) return "dead";
        if (!p.hasPermission("kaizerui.minimap")) return "no permission kaizerui.minimap";
        if (p.getGameMode() == GameMode.SPECTATOR) return "spectator mode";
        String world = whyNotWorld(p.getWorld());
        if (world != null) return world;
        return isOn(p) ? null : "turned off with /kcore minimap off";
    }

    /** null when the minimap may show in this world */
    String whyNotWorld(World w) {
        if (!cfg.caves() && w.hasCeiling()) return "this world has a roof (minimap.roofed-worlds: off)";
        if (!cfg.worlds().isEmpty() && !cfg.worlds().contains(w.getName().toLowerCase(Locale.ROOT))) return "world " + w.getName() + " is not in minimap.worlds";
        return null;
    }

    /** a map colour for HUD / menu maps */
    int pixel(World w, int x, int z, int band) {
        return renderer.pixel(w, x, z, band);
    }

    MapRenderer renderer() { return renderer; }

    long revision() { return renderer.revision(); }

    /** cells across for the HUD map: the Minimap element's Detail (hud.yml minimap.cells), else 32 */
    int cells() {
        syncHudCache();
        return cachedCells;
    }

    /** the cave band in a roofed world (the Nether), else the view from the sky */
    int band(World w, double y) {
        return w.hasCeiling() && cfg.caves() ? MapRenderer.band(y) : MapRenderer.SURFACE;
    }

    /** the map string for this player now (main thread); HD glyph map when active, else HUD Studio format */
    String data(Player p) {
        if (bedrockHdActive) {
            return BedrockMinimapPack.buildPayload(plugin, this, p, isCircle(p), isRightSide(p), hdQuality(p), hdZoom(p));
        }
        org.bukkit.Location loc = p.getLocation();
        World w = p.getWorld();
        int step = step(), n = cells();
        String s = dataAt(p, w, loc.getX(), loc.getZ(), step, n, loc.getYaw(), band(w, loc.getY()), hudCircle());
        int pins = hudPins();
        if (pins <= 0) return s;
        StringBuilder sb = new StringBuilder(s);
        List<int[]> cells = pinCells(p, w, loc.getX(), loc.getZ(), step, n, pins, hudCircle());
        for (int[] c : cells) {
            sb.append((char) ('a' + c[0] / 7)).append((char) ('a' + c[0] % 7)).append((char) ('a' + c[1] / 7)).append((char) ('a' + c[1] % 7));
        }
        for (int i = cells.size(); i < pins; i++) sb.append("zzzz");
        return sb.toString();
    }

    /** home pins the HUD's Minimap element draws (hud.yml minimap.pins; defaults to 5 when inHud so older hud.yml still gets pins) */
    int hudPins() {
        syncHudCache();
        return cachedPins;
    }

    boolean hudCircle() {
        syncHudCache();
        return cachedCircle;
    }

    /** the player's homes, read at most every 2 s (the HUD asks several times a second) */
    private final Map<UUID, Object[]> homeCache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    List<Homes.Home> homesOf(Player p) {
        Object[] c = homeCache.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (c != null && now - (long) c[0] < 2000) return (List<Homes.Home>) c[1];
        List<Homes.Home> list = Homes.of(p);
        homeCache.put(p.getUniqueId(), new Object[]{now, list});
        return list;
    }

    /**
     * Homes inside the map's frame, nearest first (at most max): {column, row} in the (n + 1) grid of
     * {@link #dataAt}, whose middle cell holds (x, z). A pin only shows while its home is on the visible map.
     */
    List<int[]> pinCells(Player p, World w, double x, double z, int step, int n, int max, boolean circle) {
        List<int[]> out = new java.util.ArrayList<>();
        if (max <= 0) return out;
        double u = x / step, v = z / step;
        int cellX = (int) Math.floor(u), cellZ = (int) Math.floor(v), half = n / 2;
        // the map's middle in grid cells (the player, a part of the way into the middle cell)
        double cx = half + (u - cellX), cz = half + (v - cellZ), reach = n / 2.0 - 1.2;
        List<double[]> found = new java.util.ArrayList<>();
        for (Homes.Home h : homesOf(p)) {
            if (!h.world().equalsIgnoreCase(w.getName())) continue;
            int hc = Math.floorDiv((int) Math.floor(h.x()), step) - cellX + half;
            int hr = Math.floorDiv((int) Math.floor(h.z()), step) - cellZ + half;
            double dx = hc + 0.5 - cx, dz = hr + 0.5 - cz;
            boolean inside = circle ? dx * dx + dz * dz <= reach * reach : Math.abs(dx) <= n / 2.0 - 0.6 && Math.abs(dz) <= n / 2.0 - 0.6;
            if (!inside || hc < 0 || hr < 0 || hc > n || hr > n) continue;
            found.add(new double[]{dx * dx + dz * dz, hc, hr});
        }
        found.sort(java.util.Comparator.comparingDouble(a -> a[0]));
        for (int i = 0; i < Math.min(max, found.size()); i++) out.add(new int[]{(int) found.get(i)[1], (int) found.get(i)[2]});
        return out;
    }

    void forgetHomes(UUID id) { homeCache.remove(id); }

    /** arrow letter: yaw 180 = north = "a", then clockwise (east "e", south "i", west "m") */
    static char direction(float yaw) {
        double a = ((yaw + 180.0) % 360.0 + 360.0) % 360.0;
        return (char) ('a' + ((int) Math.round(a / (360.0 / DIRS)) % DIRS));
    }

    /**
     * The map string around (x, z): (n + 1) x (n + 1) cells on fixed world squares of {@code step} blocks, the
     * middle one holding (x, z), the slide letters for where (x, z) is inside it, and the facing letter.
     */
    String dataAt(World w, double x, double z, int step, int n, float yaw, int band) {
        return dataAt(null, w, x, z, step, n, yaw, band, false);
    }

    String dataAt(Player viewer, World w, double x, double z, int step, int n, float yaw, int band, boolean circle) {
        double u = x / step, v = z / step;
        int cellX = (int) Math.floor(u), cellZ = (int) Math.floor(v);
        int sx = Math.min(SLIDE - 1, (int) Math.floor((u - cellX) * SLIDE));
        int sz = Math.min(SLIDE - 1, (int) Math.floor((v - cellZ) * SLIDE));
        int half = n / 2, data = n + 1;
        MapRenderer.Sampler sampler = renderer.sampler(w, band);
        int[] grid = new int[data * data];
        boolean rich = richColors();
        for (int r = 0; r < data; r++) {
            int bz = (cellZ + r - half) * step + step / 2;
            int rowOff = r * data;
            for (int c = 0; c < data; c++) {
                int bx = (cellX + c - half) * step + step / 2;
                if (rich) {
                    int rgb = sampler.cellRgb(bx, bz, step);
                    grid[rowOff + c] = rgb < 0 ? 0 : matchHudPalette(rgb);
                } else {
                    grid[rowOff + c] = sampler.pixel(bx, bz);
                }
            }
        }
        if (viewer != null && showEntities() && layerOn(viewer.getUniqueId(), "entities")) {
            double leftCells = cellX - half;
            double topCells = cellZ - half;
            int cap = Math.min(12, maxEntities());
            List<MapEntities.Entry> ents = MapEntities.collect(viewer, w, band, leftCells, topCells, data, data, step, 1.0, x, z, cap);
            double maxDistSq = (n / 2.0 - 2.5) * (n / 2.0 - 2.5);
            for (MapEntities.Entry en : ents) {
                int ec = Math.floorDiv((int) Math.floor(en.x()), step) - (cellX - half);
                int er = Math.floorDiv((int) Math.floor(en.z()), step) - (cellZ - half);
                if (circle) {
                    double dx = ec - half, dy = er - half;
                    if (dx * dx + dy * dy > maxDistSq) continue;
                }
                int[][] face = MapEntities.faceGridSmall(plugin, viewer, en, null);
                int top = er - face.length / 2, left = ec - face[0].length / 2;
                for (int fr = 0; fr < face.length; fr++) {
                    int gr = top + fr;
                    if (gr < 0 || gr >= data) continue;
                    for (int fc = 0; fc < face[fr].length; fc++) {
                        int gc = left + fc;
                        if (gc < 0 || gc >= data) continue;
                        int argb = face[fr][fc];
                        if ((argb >>> 24) < 128) continue;
                        grid[gr * data + gc] = matchHudPalette(argb & 0xFFFFFF);
                    }
                }
            }
        }
        StringBuilder sb = new StringBuilder(HEAD_LEN + data * data * 2)
                .append(MARK).append((char) ('a' + sx)).append((char) ('a' + sz)).append(direction(yaw));
        for (int idx : grid) sb.append(code(idx));
        return sb.toString();
    }

    /**
     * A Map element of a menu (Bedrock form), when the page opens: the area around the player or a fixed point.
     * The renderer runs from now on even when the HUD minimap is off; nearby chunks are read at once (up to 16),
     * the rest fill in for the next opening.
     */
    String snapshot(Player p, MenuDef.Element e) {
        if (MapRenderer.folia()) return OFF;
        if (!renderer.running()) renderer.start(cfg.chunksPerTick(), cfg.refreshSeconds());
        World w = p.getWorld();
        double x = p.getLocation().getX(), y = p.getLocation().getY(), z = p.getLocation().getZ();
        if ("point".equalsIgnoreCase(e.mapCenter)) {
            if (!e.mapWorld.isEmpty()) {
                World named = org.bukkit.Bukkit.getWorld(e.mapWorld);
                if (named != null) w = named;
            }
            x = e.mapX + 0.5;
            z = e.mapZ + 0.5;
        }
        int step = e.mapBlocksPerCell, band = band(w, y);
        renderer.warm(w, (int) Math.floor(x), (int) Math.floor(z), (CELLS / 2 + 1) * step, 16, band);
        return dataAt(p, w, x, z, step, CELLS, p.getLocation().getYaw(), band, "circle".equalsIgnoreCase(e.mapShape));
    }

    /**
     * The big map of a menu ("world" mode): (2 x view) x (2 x view) cells around the player, or the world's spawn
     * when the page shows another world (map-world, e.g. "{world}" from open:page?world=world_nether). Homes in
     * that world are painted in as 3 x 3 pins (orange "zh" with a dark "zk" edge). Facing letter "z" = the player
     * is not in this world (no arrow). Only explored places have colours (the renderer's map on disk).
     */
    String worldSnapshot(Player p, MenuDef.Element e) {
        int[] v = bedrockView(p, e);
        String s = worldSnapshot(p, e, e.mapDataCells, v[0], v[1], v[2], true);
        if ((v[0] == 0 && v[1] == 0) || s.length() < HEAD_LEN) return s;
        // moved away from the player: the pack's arrow sits in the middle, so it goes, and the player is a red cell
        char[] out = s.toCharArray();
        boolean here = out[6] != 'z';
        out[6] = 'z';
        if (here) {
            int n = e.mapDataCells, data = n + 1;
            int r = n / 2 - v[1], c = n / 2 - v[0];
            if (r >= 0 && c >= 0 && r < data && c < data) {
                int at = HEAD_LEN + 2 * (r * data + c);
                out[at] = 'z';
                out[at + 1] = 'z';
            }
        }
        return new String(out);
    }

    /* ───────────── map buttons (map:up / down / left / right / in / out / home) ───────────── */

    private static final int[] ZOOMS = {1, 2, 4, 8, 16};
    private final Map<UUID, Map<String, int[]>> bedrockViews = new ConcurrentHashMap<>();
    private final Set<UUID> keepViews = ConcurrentHashMap.newKeySet();

    /** a Bedrock player's big map: {pan x, pan z (cells), blocks per cell, size it is drawn in: 0 = the whole sheet} */
    int[] bedrockView(Player p, MenuDef.Element e) {
        return bedrockViews.computeIfAbsent(p.getUniqueId(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(e.id, k -> new int[]{0, 0, Math.max(1, Math.min(16, e.mapBlocksPerCell)), e.mapZooms / 2});
    }

    /** the next opening of a page is a map button's reopen: keep where the map was */
    void keepViews(Player p) { keepViews.add(p.getUniqueId()); }

    /** a Bedrock page opens: the map starts on the player again, unless a map button reopened it */
    void openedMenu(Player p, MenuDef menu) {
        if (!keepViews.remove(p.getUniqueId())) bedrockViews.remove(p.getUniqueId());
        if (menu == null) return;
        for (MenuDef.Element e : menu.elements) {
            if (e.type != MenuDef.Type.MAP || !"world".equalsIgnoreCase(e.mapMode)) continue;
            BigView v = bigView(p, e);
            if (v == null) continue;
            int[] view = bedrockView(p, e);
            publish(p, v.world(), (int) Math.floor(v.x()) + view[0] * view[2], (int) Math.floor(v.z()) + view[1] * view[2], view[2], e.mapCols > 0 ? e.mapShort / (double) (1 << Math.min(e.mapZooms - 1, view[3])) : e.mapViewCells);
        }
    }

    void forgetViews(UUID id) { layersOff.remove(id); waited.remove(id); bedrockViews.remove(id); keepViews.remove(id); onCache.remove(id); circleCache.remove(id); rightSideCache.remove(id); }

    /** one map button on a view {pan x, pan z, blocks per cell}; move = cells per press */
    static void mapAction(int[] v, String what, int move) {
        switch (what.trim().toLowerCase(Locale.ROOT)) {
            case "up", "north" -> v[1] -= move;
            case "down", "south" -> v[1] += move;
            case "left", "west" -> v[0] -= move;
            case "right", "east" -> v[0] += move;
            case "home", "center", "centre", "me" -> { v[0] = 0; v[1] = 0; }
            case "in", "zoomin", "zoom_in", "out", "zoomout", "zoom_out" -> {
                boolean in = what.trim().toLowerCase(Locale.ROOT).contains("in");
                int at = 0;
                for (int i = 0; i < ZOOMS.length; i++) if (ZOOMS[i] <= v[2]) at = i;
                int next = ZOOMS[Math.max(0, Math.min(ZOOMS.length - 1, at + (in ? -1 : 1)))];
                if (next != v[2]) {
                    v[0] = (int) Math.round(v[0] * (double) v[2] / next);
                    v[1] = (int) Math.round(v[1] * (double) v[2] / next);
                    v[2] = next;
                }
            }
            default -> { }
        }
        v[0] = Math.max(-1_000_000, Math.min(1_000_000, v[0]));
        v[1] = Math.max(-1_000_000, Math.min(1_000_000, v[1]));
    }

    /** a map button on Bedrock: every big map of the page moves (the page is then opened again) */
    void bedrockMapAction(Player p, MenuDef menu, String what) {
        if (toggleLayer(p, what)) return;
        for (MenuDef.Element e : menu.elements) {
            if (e.type != MenuDef.Type.MAP || !"world".equalsIgnoreCase(e.mapMode)) continue;
            String how = what.trim().toLowerCase(Locale.ROOT);
            if (e.mapCols > 0 && e.mapZooms > 1 && (how.endsWith("in") || how.endsWith("out"))) {
                // the same sheet, drawn larger or smaller
                int[] view = bedrockView(p, e);
                zoomTo(view, e, view[3] + (how.endsWith("in") ? 1 : -1));
                continue;
            }
            double[] at = place(what);
            BigView v = at == null ? null : bigView(p, e);
            if (v != null) {
                int[] view = bedrockView(p, e);
                view[0] = middle(at[0], 0, view[2]) - middle(v.x(), 0, view[2]);
                view[1] = middle(at[1], 0, view[2]) - middle(v.z(), 0, view[2]);
                continue;
            }
            mapAction(bedrockView(p, e), what, Math.max(1, e.mapCols > 0 ? e.mapCols / 4 : e.mapViewCells / 2));
        }
    }

    /** The big map's data, n x n cells, its middle moved by (panX, panZ) cells from the player / spawn (Java panning) */
    String worldSnapshot(Player p, MenuDef.Element e, int n, int panX, int panZ, int step, boolean pins) {
        if (MapRenderer.folia()) return OFF;
        if (!renderer.running()) renderer.start(cfg.chunksPerTick(), cfg.refreshSeconds());
        World w = p.getWorld();
        String wanted = plugin.resolveText(p, e.mapWorld).trim();
        if (!wanted.isEmpty() && !wanted.contains("{")) {
            World named = org.bukkit.Bukkit.getWorld(wanted);
            if (named != null) w = named;
        }
        boolean here = w.equals(p.getWorld());
        org.bukkit.Location c = here ? p.getLocation() : w.getSpawnLocation();
        if ("point".equalsIgnoreCase(e.mapCenter)) c = new org.bukkit.Location(w, e.mapX + 0.5, c.getY(), e.mapZ + 0.5);
        int band = band(w, c.getY());
        double x = c.getX() + (double) panX * step, z = c.getZ() + (double) panZ * step;
        renderer.warm(w, (int) Math.floor(x), (int) Math.floor(z), (n / 2 + 1) * step, 16, band);
        String s = dataAt(w, x, z, step, n, c.getYaw(), band);
        char[] out = s.toCharArray();
        if (!here) out[6] = 'z';
        if (!pins) return new String(out);
        // homes as pins
        int cellX = Math.floorDiv((int) Math.floor(x), step), cellZ = Math.floorDiv((int) Math.floor(z), step);
        int half = n / 2, data = n + 1;
        for (Homes.Home h : homesOf(p)) {
            if (!h.world().equalsIgnoreCase(w.getName())) continue;
            int hc = Math.floorDiv((int) Math.floor(h.x()), step) - cellX + half, hr = Math.floorDiv((int) Math.floor(h.z()), step) - cellZ + half;
            for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
                int r = hr + dr, col = hc + dc;
                if (r < 0 || col < 0 || r >= data || col >= data) continue;
                int at = HEAD_LEN + 2 * (r * data + col);
                out[at] = 'z';
                out[at + 1] = dr == 0 && dc == 0 ? 'h' : 'k';
            }
        }
        return new String(out);
    }

    /**
     * The Map element as a 32 x 32 picture (ARGB) for Java menus, drawn as text like the player heads: the same
     * letters as Bedrock (area or big map, pins included), the player as a red dot with a lighter pixel the way
     * they face, nothing outside a circle when the element is round. The big map is drawn around its own middle,
     * moved by (panX, panZ) cells, step blocks per cell (Java players click / scroll it).
     */
    int[][] javaPicture(Player p, MenuDef.Element e) { return javaPicture(p, e, 0, 0, e.mapBlocksPerCell); }

    int[][] javaPicture(Player p, MenuDef.Element e, int panX, int panZ, int step) {
        boolean big = "world".equalsIgnoreCase(e.mapMode);
        String s = big ? worldSnapshot(p, e, CELLS, panX, panZ, step, true) : snapshot(p, e);
        if (!big) { panX = 0; panZ = 0; }
        int n = CELLS, data = n + 1, from = 0;
        // Java text has no see-through colours: places not explored yet are empty (or the background when it is
        // mostly solid)
        int bgA = e.mapBgAlpha >= 0.5 ? 0xFF : 0;
        int bg = 0xFFFFFF & parseHex(e.mapBgColor);
        boolean circle = "circle".equalsIgnoreCase(e.mapShape);
        int[][] g = new int[CELLS][CELLS];
        for (int r = 0; r < CELLS; r++) {
            for (int c = 0; c < CELLS; c++) {
                double dx = c + 0.5 - CELLS / 2.0, dy = r + 0.5 - CELLS / 2.0;
                if (circle && dx * dx + dy * dy > (CELLS / 2.0) * (CELLS / 2.0)) { g[r][c] = 0; continue; }
                int at = HEAD_LEN + 2 * ((r + from) * data + (c + from));
                int argb = (bgA << 24) | bg;
                if (s.length() >= at + 2) {
                    char a = s.charAt(at), b = s.charAt(at + 1);
                    if (a == 'z') argb = b == 'h' ? 0xFFFF961E : 0xFF1C1C1C;
                    else {
                        int idx = (a - 'a') * 26 + (b - 'a');
                        int rgb = MapRenderer.paletteRgb(idx);
                        if (rgb >= 0) argb = 0xFF000000 | rgb;
                    }
                }
                g[r][c] = argb;
            }
        }
        int pr = CELLS / 2 - panZ, pc = CELLS / 2 - panX;
        if (s.length() > 6 && s.charAt(6) != 'z' && pr >= 1 && pc >= 1 && pr < CELLS - 1 && pc < CELLS - 1) {
            g[pr][pc] = 0xFFFF3030;
            // a lighter pixel next to it, the way the player faces (8 ways)
            int d = ((s.charAt(6) - 'a') + 1) / 2 % 8;
            int[][] way = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};
            g[pr + way[d][1]][pc + way[d][0]] = 0xFFFFC0C0;
        }
        return g;
    }

    /** A Java menu map: n x n colours (ARGB, 0 = empty), the player's cell and the way they face (dir -1 = none) */
    record JavaPic(int[][] g, int dir, int pr, int pc) {}

    /**
     * The Map element for Java menus drawn with the map font (MapText): gw x gh cells around the player / the
     * point / the other world's spawn, moved by (panX, panZ) cells, step blocks per cell (read straight from the
     * renderer, no data string); homes as pins on the big map; the frame (map-border) as a 1 px edge; places not
     * explored yet are empty (Java text has no see-through colours) unless the background is mostly solid.
     */
    JavaPic javaMap(Player p, MenuDef.Element e, int gw, int gh, int panX, int panZ, int step) {
        return javaMap(p, e, gw, gh, panX, panZ, step, 12);
    }

    JavaPic javaMap(Player p, MenuDef.Element e, int gw, int gh, int panX, int panZ, int step, int warmCap) {
        int[][] g = new int[gh][gw];
        if (MapRenderer.folia()) return new JavaPic(g, -1, 0, 0);
        if (!renderer.running()) renderer.start(cfg.chunksPerTick(), cfg.refreshSeconds());
        boolean big = "world".equalsIgnoreCase(e.mapMode);
        World w = p.getWorld();
        String wanted = plugin.resolveText(p, e.mapWorld).trim();
        if ((big || "point".equalsIgnoreCase(e.mapCenter)) && !wanted.isEmpty() && !wanted.contains("{")) {
            World named = org.bukkit.Bukkit.getWorld(wanted);
            if (named != null) w = named;
        }
        boolean here = w.equals(p.getWorld());
        org.bukkit.Location c = here ? p.getLocation() : w.getSpawnLocation();
        if ("point".equalsIgnoreCase(e.mapCenter)) c = new org.bukkit.Location(w, e.mapX + 0.5, c.getY(), e.mapZ + 0.5);
        int band = band(w, c.getY());
        double x = c.getX() + (double) panX * step, z = c.getZ() + (double) panZ * step;
        if (warmCap > 0) renderer.warm(w, (int) Math.floor(x), (int) Math.floor(z), (Math.max(gw, gh) / 2 + 1) * step, warmCap, band);
        int cellX = Math.floorDiv((int) Math.floor(x), step), cellZ = Math.floorDiv((int) Math.floor(z), step);
        int hx = gw / 2, hz = gh / 2;
        int bg = e.mapBgAlpha >= 0.5 ? 0xFF000000 | (0xFFFFFF & parseHex(e.mapBgColor)) : 0;
        MapRenderer.Sampler sampler = renderer.sampler(w, band);
        boolean rich = richColors();
        for (int r = 0; r < gh; r++) {
            int bz = (cellZ + r - hz) * step + step / 2;
            int[] row = g[r];
            for (int col = 0; col < gw; col++) {
                int bx = (cellX + col - hx) * step + step / 2;
                int rgb = rich ? sampler.pixelRgb(bx, bz) : MapRenderer.paletteRgb(sampler.pixel(bx, bz));
                row[col] = rgb < 0 ? bg : 0xFF000000 | rgb;
            }
        }
        if (showEntities() && layerOn(p.getUniqueId(), "entities")) {
            double leftCells = cellX - hx;
            double topCells = cellZ - hz;
            int cap = Math.min(big ? maxEntities() : 12, maxEntities());
            List<MapEntities.Entry> ents = MapEntities.collect(p, w, band, leftCells, topCells, gw, gh, step, 1.0, x, z, cap);
            for (MapEntities.Entry en : ents) {
                int ec = Math.floorDiv((int) Math.floor(en.x()), step) - (cellX - hx);
                int er = Math.floorDiv((int) Math.floor(en.z()), step) - (cellZ - hz);
                int[][] face = gw >= 96
                        ? MapEntities.faceGrid(plugin, p, en, null)
                        : MapEntities.faceGridSmall(plugin, p, en, null);
                int top = er - face.length / 2, left = ec - face[0].length / 2;
                for (int fr = 0; fr < face.length; fr++) {
                    int gr = top + fr;
                    if (gr < 0 || gr >= gh) continue;
                    for (int fc = 0; fc < face[fr].length; fc++) {
                        int gc = left + fc;
                        if (gc < 0 || gc >= gw) continue;
                        int argb = face[fr][fc];
                        if ((argb >>> 24) >= 128) g[gr][gc] = argb;
                    }
                }
            }
        }
        if (big) {
            for (Homes.Home h : homesOf(p)) {
                if (!h.world().equalsIgnoreCase(w.getName())) continue;
                int hc = Math.floorDiv((int) Math.floor(h.x()), step) - cellX + hx, hr = Math.floorDiv((int) Math.floor(h.z()), step) - cellZ + hz;
                for (int dr = -2; dr <= 2; dr++) for (int dc = -2; dc <= 2; dc++) {
                    int rr = hr + dr, cc = hc + dc;
                    if (rr < 0 || cc < 0 || rr >= gh || cc >= gw || Math.abs(dr) + Math.abs(dc) > 2) continue;
                    g[rr][cc] = Math.abs(dr) + Math.abs(dc) == 2 ? 0xFF1C1C1C : 0xFFFF961E;   // an orange diamond, dark edge
                }
            }
        }
        boolean circle = gw == gh && "circle".equalsIgnoreCase(e.mapShape);
        int edge = 0xFF000000 | (0xFFFFFF & parseHex(e.mapBorderColor));
        if (circle) {
            double half = gw / 2.0, halfSq = half * half, innerSq = (half - 1.1) * (half - 1.1);
            for (int r = 0; r < gh; r++) {
                double dy = r + 0.5 - half, dySq = dy * dy;
                int[] row = g[r];
                for (int col = 0; col < gw; col++) {
                    double dx = col + 0.5 - half, dSq = dx * dx + dySq;
                    if (dSq > halfSq) row[col] = 0;
                    else if (e.mapBorder && dSq > innerSq) row[col] = edge;
                }
            }
        } else if (e.mapBorder && gh > 0 && gw > 0) {
            java.util.Arrays.fill(g[0], edge);
            java.util.Arrays.fill(g[gh - 1], edge);
            for (int r = 1; r < gh - 1; r++) {
                g[r][0] = edge;
                g[r][gw - 1] = edge;
            }
        }
        int pr = Math.floorDiv((int) Math.floor(c.getZ()), step) - cellZ + hz, pc = Math.floorDiv((int) Math.floor(c.getX()), step) - cellX + hx;
        int dir = here && !"point".equalsIgnoreCase(e.mapCenter) ? direction(c.getYaw()) - 'a' : -1;
        if (here && "point".equalsIgnoreCase(e.mapCenter)) {
            org.bukkit.Location me = p.getLocation();
            pr = Math.floorDiv(me.getBlockZ(), step) - cellZ + hz;
            pc = Math.floorDiv(me.getBlockX(), step) - cellX + hx;
            dir = direction(me.getYaw()) - 'a';
        }
        return new JavaPic(g, dir, pr, pc);
    }

    /** map colour index → RGB, -1 = nothing (cached) */
    static int rgbOf(int idx) {
        return MapRenderer.paletteRgb(idx);
    }

    private static final String[] CODE_CACHE = new String[256];
    private static final short[] HUD_PALETTE_CACHE = new short[1 << 15];
    static {
        for (int i = 0; i < 256; i++) {
            int k = (i >> 2) == 0 ? 0 : i;
            CODE_CACHE[i] = "" + (char) ('a' + k / 26) + (char) ('a' + k % 26);
        }
    }

    /** Maps a 24-bit RGB colour to the nearest Bedrock HUD minimap palette index (4..247). */
    private static int matchHudPalette(int rgb) {
        int key = ((rgb >> 19 & 31) << 10) | ((rgb >> 11 & 31) << 5) | (rgb >> 3 & 31);
        short cached = HUD_PALETTE_CACHE[key];
        if (cached != 0) return cached & 0xFF;
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int best = 4;
        long bestDist = Long.MAX_VALUE;
        for (int i = 4; i < 248; i++) {
            int prgb = MapRenderer.paletteRgb(i);
            if (prgb < 0) continue;
            long dr = r - ((prgb >> 16) & 255);
            long dg = g - ((prgb >> 8) & 255);
            long db = b - (prgb & 255);
            long d = 3 * dr * dr + 6 * dg * dg + 2 * db * db;
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        HUD_PALETTE_CACHE[key] = (short) best;
        return best;
    }

    private static int parseHex(String hex) {
        try {
            return Integer.parseInt(hex.replace("#", "").trim(), 16);
        } catch (Exception ex) {
            return 0;
        }
    }

    int[] counts(Player p) { return renderer.counts(p.getWorld()); }

    /** Two letters per cell ("aa" = nothing) */
    private static String code(int idx) {
        if (idx < 0) return "zz";
        return CODE_CACHE[idx & 255];
    }

    /* ───────────── old fallback pack ───────────── */

    /**
     * Older versions wrote their own minimap pack (plugins/KaizerCore/bedrock/KaizerCore_map.mcpack) when the HUD
     * had no Minimap element. The map now comes only from the packs HUD Studio / GUI Studio export, so that
     * leftover file is removed (and the bedrock folder, when nothing else is in it).
     */
    private void removeOldPack() {
        File dir = new File(plugin.getDataFolder(), "bedrock");
        File old = new File(dir, "KaizerCore_map.mcpack");
        if (old.isFile() && old.delete()) {
            plugin.getLogger().info("Minimap: removed the old plugins/KaizerCore/bedrock/KaizerCore_map.mcpack"
                    + " (the map now comes from the HUD / GUI packs made in KaizerHUD Studio).");
        }
        String[] left = dir.list();
        if (dir.isDirectory() && left != null && left.length == 0) dir.delete();
    }
}
