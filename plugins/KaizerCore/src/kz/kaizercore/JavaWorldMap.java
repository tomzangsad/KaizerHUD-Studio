package kz.kaizercore;

import kz.kaizercore.api.addon.MapMarker;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The big map of a Java menu ("world" mode), drawn with text displays only.
 * <p>
 * The land is cut into tiles of 32 x 32 cells that belong to a place in the world. Dragging moves the displays (the
 * player's game glides them) and only tiles that come in at an edge are drawn; the tiles on the edge are cut to the
 * window. The pins, their names and the player's arrow are displays of their own above the land, so moving them or
 * switching them off never draws the land again. Zoomed out, a cell has the colour most of its blocks have.
 * <p>
 * Work per pass is limited in time (less when the server is busy); what does not fit comes with the next pass, the
 * middle of the window first. The texts are built on another thread. minimap.smooth-world-map: false in config.yml
 * brings back the older drawing.
 */
final class JavaWorldMap {

    static final int TILE = 32;
    static final int[] ZOOMS = {1, 2, 4, 8, 16};
    /** how long a move glides, and how soon the next one is sent while the map is dragged (ticks) */
    private static final int GLIDE = 3, STEP_TICKS = 2;
    private static final int MAX_NAMES = 24;

    private static final class Slot {
        JavaSession.Part part;
        int i = Integer.MIN_VALUE, j, step;
        long place;
        int[] px;
        int hash;
        long revision = -1, seen;
        int shown;          // what its text shows (0 = nothing)
        boolean jump;       // it stands for another place now: no glide
    }

    private static final class Pin {
        JavaSession.Part dot, name;
        String shows = "";
    }

    private static final class EntityMark {
        JavaSession.Part face;
        String shows = "";
    }

    private record Draw(Slot slot, int key, int[] px, int c0, int c1, int r0, int r1) {}

    private final JavaSession session;
    private final KaizerCorePlugin plugin;
    private final Player player;
    private final MenuDef.Element e;
    private final JavaSession.Anim anim;
    private final Key font;
    private final double p, wCells, hCells, depth, gap, pinSize;
    private final int nx, ny;
    /** the map lies under a whole full-screen page: tiles may reach over its edges, nobody sees that, and none is cut */
    private final boolean open;
    private final Slot[] slots;
    private final List<Pin> pins = new ArrayList<>();
    private final List<EntityMark> entityMarks = new ArrayList<>();
    private List<MapEntities.Entry> cachedEntities = List.of();
    private long lastEntityScanMs;
    private int lastEntityStep = -1;
    private JavaSession.Part arrow;
    private int arrowShows = -1;

    /** the block in the middle of the window, blocks per cell, and whether the map stays on the player */
    private double camX, camZ;
    private int step;
    private boolean follow = true;
    private World world;
    private int band;
    private long place;

    /** the left / upper edge of the window in cells, as it was sent last */
    private double shownX, shownZ;
    private int shownStep;
    private long shownPlace;
    private boolean shown, building, again, queued;

    JavaWorldMap(JavaSession session, KaizerCorePlugin plugin, Player player, MenuDef.Element e, JavaSession.Anim anim,
                 Key font, double cellPx, int startStep, double depth, double gap, boolean open) {
        this.open = open;
        this.session = session;
        this.plugin = plugin;
        this.player = player;
        this.e = e;
        this.anim = anim != null ? anim : new JavaSession.Anim(e);
        this.font = font;
        this.p = cellPx;
        this.depth = depth;
        this.gap = gap;
        this.step = Math.max(1, startStep);
        this.wCells = e.w / cellPx;
        this.hCells = e.h / cellPx;
        this.pinSize = Math.max(0.7, Math.min(1.25, Math.min(e.w, e.h) / 190.0));
        nx = (int) Math.ceil(wCells / TILE) + 2;
        ny = (int) Math.ceil(hCells / TILE) + 2;
        slots = new Slot[nx * ny];
        double ox = e.x - (1 - TILE / 2.0) * p, oy = e.y + (4 - plugin.offsetY()) * p;
        for (int k = 0; k < slots.length; k++) {
            slots[k] = new Slot();
            slots[k].part = session.mapDisplay(this.anim, ox, oy, depth, p);
        }
        if (e.mapBgAlpha > 0) session.mapBox(this.anim, e.x, e.y, e.w, e.h, depth - gap * 0.3, e.mapBgColor, e.mapBgAlpha);
        if (e.mapBorder) {
            double b = Math.max(1, p), top = depth + gap * 0.2;
            session.mapBox(this.anim, e.x, e.y, e.w, b, top, e.mapBorderColor, 1);
            session.mapBox(this.anim, e.x, e.y + e.h - b, e.w, b, top, e.mapBorderColor, 1);
            session.mapBox(this.anim, e.x, e.y + b, b, e.h - 2 * b, top, e.mapBorderColor, 1);
            session.mapBox(this.anim, e.x + e.w - b, e.y + b, b, e.h - 2 * b, top, e.mapBorderColor, 1);
        }
        place();
        plugin.hudMap().warmAround(world, camX, camZ, (int) (Math.max(wCells, hCells) / 2 + 1) * step, band);
        pass(true);
    }

    /* ───────────── what the player does ───────────── */

    /** dragged by (dx, dy) GUI px */
    void pan(double dx, double dy) {
        follow = false;
        camX = limit(camX + dx / p * step);
        camZ = limit(camZ + dy / p * step);
        ask(1);
    }

    void home() {
        follow = true;
        place();
        ask(1);
    }

    /** One step in (-1) or out (+1); the block under (px, py) stays there */
    void zoom(int dir, double px, double py) {
        double cx = (px - e.x - e.w / 2.0) / p, cy = (py - e.y - e.h / 2.0) / p;
        int next = nextZoom(step, dir);
        if (next == step) return;
        camX = limit(camX + cx * (step - next));
        camZ = limit(camZ + cy * (step - next));
        if (Math.abs(cx) > 0.5 || Math.abs(cy) > 0.5) follow = false;
        step = next;
        ask(1);
    }

    static int nextZoom(int step, int dir) {
        int at = 0;
        for (int i = 0; i < ZOOMS.length; i++) if (ZOOMS[i] <= step) at = i;
        return ZOOMS[Math.max(0, Math.min(ZOOMS.length - 1, at + (dir > 0 ? 1 : -1)))];
    }

    /** a map:<what> button */
    void action(String what) {
        double[] at = HudMap.place(what);
        if (at != null) {
            follow = false;
            camX = limit(at[0] + 0.5);
            camZ = limit(at[1] + 0.5);
            ask(1);
            return;
        }
        switch (what.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "up", "north" -> pan(0, -e.h / 4.0);
            case "down", "south" -> pan(0, e.h / 4.0);
            case "left", "west" -> pan(-e.w / 4.0, 0);
            case "right", "east" -> pan(e.w / 4.0, 0);
            case "home", "center", "centre", "me" -> home();
            case "in", "zoomin", "zoom_in" -> zoom(-1, e.x + e.w / 2.0, e.y + e.h / 2.0);
            case "out", "zoomout", "zoom_out" -> zoom(1, e.x + e.w / 2.0, e.y + e.h / 2.0);
            default -> ask(1);
        }
    }

    /** the page's refresh: the player may have moved, chunks may have been read */
    void refresh() {
        place();
        ask(1);
    }

    /* ───────────── one pass ───────────── */

    private static double limit(double v) { return Math.max(-30_000_000, Math.min(30_000_000, v)); }

    private void place() {
        HudMap.BigView v = plugin.hudMap().bigView(player, e);
        if (v == null) return;
        long now = v.world().getUID().getMostSignificantBits() * 31 + v.world().getUID().getLeastSignificantBits() * 7 + v.band();
        if (world == null || !v.world().equals(world)) follow = true;
        world = v.world();
        band = v.band();
        place = now;
        if (follow) { camX = v.x(); camZ = v.z(); }
    }

    private void ask(int ticks) {
        if (queued) return;
        queued = true;
        Sched.entityLater(plugin, player, ticks, () -> {
            queued = false;
            pass(false);
        });
    }

    /** nanoseconds this pass may spend reading colours */
    private long allowance(boolean opening) {
        double tick = Bukkit.getAverageTickTime();
        return opening ? 8_000_000L : tick > 45 ? 1_000_000L : tick > 35 ? 2_000_000L : 4_000_000L;
    }

    private void pass(boolean opening) {
        if (session.isClosed() || world == null || !player.isOnline()) return;
        if (building) { again = true; return; }
        int st = step;
        double left = camX / st - wCells / 2, top = camZ / st - hCells / 2;
        boolean jump = !shown || st != shownStep || place != shownPlace
                || Math.abs(left - shownX) > wCells / 2 || Math.abs(top - shownZ) > hCells / 2;
        double fromX = jump ? left : shownX, fromZ = jump ? top : shownZ;
        if (open) { fromX = left; fromZ = top; }
        // while it glides only what is inside the window at both ends may show
        double x0 = Math.max(left, fromX), x1 = Math.min(left, fromX) + wCells;
        double z0 = Math.max(top, fromZ), z1 = Math.min(top, fromZ) + hCells;
        boolean moving = !jump && (Math.abs(left - shownX) > 1e-6 || Math.abs(top - shownZ) > 1e-6);
        if (open) { x0 -= 4 * TILE; z0 -= 4 * TILE; x1 += 4 * TILE; z1 += 4 * TILE; }

        int i0 = (int) Math.round((left + wCells / 2) / TILE - nx / 2.0), j0 = (int) Math.round((top + hCells / 2) / TILE - ny / 2.0);
        MapRenderer renderer = plugin.hudMap().renderer();
        long now = System.currentTimeMillis();
        List<Slot> todo = new ArrayList<>();
        for (int j = j0; j < j0 + ny; j++) {
            for (int i = i0; i < i0 + nx; i++) {
                Slot s = slots[Math.floorMod(j, ny) * nx + Math.floorMod(i, nx)];
                boolean fresh = s.i != i || s.j != j || s.step != st || s.place != place;
                if (fresh) {
                    s.i = i; s.j = j; s.step = st; s.place = place;
                    s.px = null; s.hash = 0; s.revision = -1; s.jump = true;
                }
                if (fresh || s.px == null || revision(renderer, s) != s.revision || now - s.seen > renderer.refreshMs()) todo.add(s);
            }
        }
        double midI = (left + wCells / 2) / TILE - 0.5, midJ = (top + hCells / 2) / TILE - 0.5;
        todo.sort(java.util.Comparator.comparingDouble(s -> Math.hypot(s.i - midI, s.j - midJ)));
        boolean more = false;
        if (!todo.isEmpty()) {
            long until = System.nanoTime() + allowance(opening);
            MapRenderer.Sampler sampler = renderer.bigSampler(world, band);
            for (Slot s : todo) {
                if (System.nanoTime() > until) { more = true; break; }
                s.revision = revision(renderer, s);
                s.seen = now;
                read(sampler, s);
            }
        }

        List<Draw> draws = new ArrayList<>();
        for (Slot s : slots) {
            int c0 = (int) Math.ceil(x0 - s.i * TILE - 1e-6), c1 = (int) Math.floor(x1 - s.i * TILE + 1e-6);
            int r0 = (int) Math.ceil(z0 - s.j * TILE - 1e-6), r1 = (int) Math.floor(z1 - s.j * TILE + 1e-6);
            c0 = Math.max(0, c0); r0 = Math.max(0, r0);
            c1 = Math.min(TILE, c1); r1 = Math.min(TILE, r1);
            int key = s.px == null || s.hash == 0 || c0 >= c1 || r0 >= r1 ? 0 : key(s.hash, c0, c1, r0, r1);
            if (key != s.shown) draws.add(new Draw(s, key, s.px, c0, c1, r0, r1));
        }

        building = true;
        boolean unfinished = more;
        Runnable build = () -> {
            Component[] texts = new Component[draws.size()];
            for (int k = 0; k < texts.length; k++) {
                Draw d = draws.get(k);
                texts[k] = d.key() == 0 ? Component.empty() : MapText.tile(d.px(), TILE, d.c0(), d.c1(), d.r0(), d.r1(), font);
            }
            Runnable send = () -> send(draws, texts, left, top, st, jump, moving, unfinished);
            if (Bukkit.isPrimaryThread()) send.run();
            else if (plugin.isEnabled()) Sched.entity(plugin, player, send);
        };
        if (!opening && draws.size() > 2 && plugin.isEnabled() && PacketDisplays.isPacketDisplay(slots[0].part.d)) {
            Bukkit.getAsyncScheduler().runNow(plugin, t -> build.run());
        } else {
            build.run();
        }
    }

    private long revision(MapRenderer renderer, Slot s) {
        // a tile never reaches over a region of 32 x 32 chunks: 32 cells of up to 16 blocks
        return renderer.revision(world, band, Math.floorDiv(s.i * TILE * s.step, 512), Math.floorDiv(s.j * TILE * s.step, 512));
    }

    private void read(MapRenderer.Sampler sampler, Slot s) {
        int[] px = new int[TILE * TILE];
        int hash = 1, st = s.step;
        boolean any = false;
        if (plugin.hudMap().richColors()) {
            for (int r = 0; r < TILE; r++) {
                int bz = (s.j * TILE + r) * st;
                int rowOff = r * TILE;
                for (int c = 0; c < TILE; c++) {
                    int rgb = MapPalette.quantizeTile(sampler.cellRgb((s.i * TILE + c) * st, bz, st));
                    if (rgb >= 0) { px[rowOff + c] = 0xFF000000 | rgb; any = true; }
                }
                MapPalette.calmRow(px, rowOff, TILE);
                for (int c = 0; c < TILE; c++) hash = hash * 31 + px[rowOff + c];
            }
        } else {
            short[] row = new short[TILE];
            for (int r = 0, k = 0; r < TILE; r++) {
                int bz = (s.j * TILE + r) * st;
                for (int c = 0; c < TILE; c++) row[c] = (short) BedrockMapText.colour(sampler.cell((s.i * TILE + c) * st, bz, st));
                BedrockMapText.calm(row);
                for (int c = 0; c < TILE; c++, k++) {
                    int rgb = row[c] == 0 ? -1 : MapRenderer.lookRgb(row[c] + MapRenderer.SHADES - 1);
                    if (rgb >= 0) { px[k] = 0xFF000000 | rgb; any = true; }
                    hash = hash * 31 + px[k];
                }
            }
        }
        s.px = px;
        s.hash = !any ? 0 : hash == 0 ? 1 : hash;
    }

    private static int key(int hash, int c0, int c1, int r0, int r1) {
        int k = ((((hash * 31 + c0) * 37) + c1) * 41 + r0) * 43 + r1;
        return k == 0 ? 1 : k;
    }

    private void send(List<Draw> draws, Component[] texts, double left, double top, int st, boolean jump, boolean moving, boolean more) {
        building = false;
        if (session.isClosed() || !player.isOnline()) return;
        int dur = jump ? 0 : GLIDE;
        PacketDisplays.beginBatch(player);
        try {
            for (int k = 0; k < texts.length; k++) {
                Slot s = draws.get(k).slot();
                s.shown = draws.get(k).key();
                if (s.part.d.isValid()) s.part.d.setText(texts[k]);
            }
            if (jump || moving || !shown) {
                for (Slot s : slots) {
                    s.part.dx = (s.i * TILE - left) * p;
                    s.part.dy = (s.j * TILE - top) * p;
                    session.glide(anim, s.part, s.jump ? 0 : dur);
                    s.jump = false;
                }
            }
            shownX = left; shownZ = top; shownStep = st; shownPlace = place;
            shown = true;
            marks(left, top, st, dur);
        } finally {
            PacketDisplays.endBatch(player);
        }
        session.mapMoved(world, (int) Math.floor(camX), (int) Math.floor(camZ), step, Math.min(wCells, hCells));
        boolean on = again || step != st || Math.abs(camX / step - wCells / 2 - left) > 1e-6 || Math.abs(camZ / step - hCells / 2 - top) > 1e-6;
        again = false;
        if (on || more) ask(moving ? STEP_TICKS : 1);
        else if (moving && !open) ask(GLIDE);   // it stands still now: the edges are filled up to the frame
    }

    /* ───────────── pins and the player ───────────── */

    private void marks(double left, double top, int st, int dur) {
        // the player: an arrow turned the way they face
        Location me = player.getLocation();
        int dir = player.getWorld().equals(world) ? HudMap.direction(me.getYaw()) - 'a' : -1;
        double gx = (me.getX() / st - left) * p, gy = (me.getZ() / st - top) * p, half = MapText.ARROW_H / 2.0 * pinSize * 1.3;
        if (dir >= 0 && !inside(gx, gy, half, half, half)) dir = -1;
        if (arrow == null) {
            double q = pinSize * 1.3;
            arrow = session.mapDisplay(anim, e.x - q, e.y + (4 - plugin.offsetY() - MapText.ARROW_H / 2.0) * q, depth + gap * 0.6, q);
        }
        if (dir != arrowShows) arrow.d.setText(dir < 0 ? Component.empty() : MapText.arrow(dir, font));
        if (dir >= 0) move(arrow, gx, gy, arrowShows < 0 ? 0 : dur);
        arrowShows = dir;

        List<MapMarker> list = plugin.hudMap().markers(player, world);
        boolean on = plugin.hudMap().layerOn(player.getUniqueId(), "markers"), named = plugin.hudMap().layerOn(player.getUniqueId(), "names");
        int at = 0;
        double w2 = MapText.PIN_W / 2.0 * pinSize, h = MapText.PIN_H * pinSize;
        if (on) for (MapMarker m : list) {
            double mx = (m.x() / st - left) * p, my = (m.z() / st - top) * p;
            if (!inside(mx, my, w2, h, 0)) continue;
            if (at == pins.size()) pins.add(newPin());
            Pin pin = pins.get(at++);
            String label = named && at <= MAX_NAMES && inside(mx, my, w2, h + 6, 0) ? m.label() : "";
            String shows = m.id() + '\u0000' + m.color() + '\u0000' + label;
            boolean same = shows.equals(pin.shows);
            if (!same) {
                pin.dot.d.setText(MapText.pin(m.color(), font));
                pin.name.d.setText(label.isEmpty() ? Component.empty() : session.mapLabel(label));
                pin.shows = shows;
            }
            move(pin.dot, mx, my, same ? dur : 0);
            move(pin.name, mx, my, same ? dur : 0);
        }
        for (; at < pins.size(); at++) {
            Pin pin = pins.get(at);
            if (pin.shows.isEmpty()) continue;
            pin.dot.d.setText(Component.empty());
            pin.name.d.setText(Component.empty());
            pin.shows = "";
        }

        // Nearby animals, mobs, and other players' faces (scan throttled to every 500 ms for smooth dragging)
        int eat = 0;
        boolean entOn = plugin.hudMap().showEntities() && plugin.hudMap().layerOn(player.getUniqueId(), "entities");
        if (entOn) {
            long nowMs = System.currentTimeMillis();
            if (lastEntityStep != st || nowMs - lastEntityScanMs >= 500L) {
                lastEntityScanMs = nowMs;
                lastEntityStep = st;
                cachedEntities = MapEntities.collect(
                        player, world, band, left, top, wCells, hCells, st, p, camX, camZ, plugin.hudMap().maxEntities());
            }
            double eh = MapEntities.SIZE / 2.0 * pinSize;
            for (MapEntities.Entry en : cachedEntities) {
                double ex = (en.x() / st - left) * p, ey = (en.z() / st - top) * p;
                if (!inside(ex, ey, eh, eh, eh)) continue;
                if (eat == entityMarks.size()) entityMarks.add(newEntityMark());
                EntityMark mark = entityMarks.get(eat++);
                String shows = en.isPlayer() ? ("p:" + en.playerName()) : en.type().name();
                boolean same = shows.equals(mark.shows);
                if (!same) {
                    mark.face.d.setText(MapEntities.sprite(plugin, player, en, font, () -> ask(1)));
                    mark.shows = shows;
                }
                move(mark.face, ex, ey, same ? dur : 0);
            }
        }
        for (; eat < entityMarks.size(); eat++) {
            EntityMark mark = entityMarks.get(eat);
            if (mark.shows.isEmpty()) continue;
            mark.face.d.setText(Component.empty());
            mark.shows = "";
        }
    }

    private boolean inside(double x, double y, double side, double up, double down) {
        return x - side >= 0 && x + side <= e.w && y - up >= 0 && y + down <= e.h;
    }

    private void move(JavaSession.Part part, double x, double y, int dur) {
        if (Math.abs(part.dx - x) < 0.005 && Math.abs(part.dy - y) < 0.005) return;
        part.dx = x;
        part.dy = y;
        session.glide(anim, part, dur);
    }

    /** A pin stands with its tip on the place, its name above it */
    private Pin newPin() {
        Pin pin = new Pin();
        double q = pinSize;
        pin.dot = session.mapDisplay(anim, e.x - q, e.y + (4 - plugin.offsetY() - MapText.PIN_H) * q, depth + gap * 0.4, q);
        pin.name = session.mapName(anim, e.x, e.y - MapText.PIN_H * q - 3, depth + gap * 0.5);
        return pin;
    }

    /** A floating 8x8 mob or player face centred over the entity's position */
    private EntityMark newEntityMark() {
        EntityMark m = new EntityMark();
        double q = pinSize * 0.72;
        m.face = session.mapDisplay(anim, e.x - q, e.y + (4 - plugin.offsetY() - MapEntities.SIZE / 2.0) * q, depth + gap * 0.32, q);
        return m;
    }

    UUID worldId() { return world == null ? null : world.getUID(); }
}
