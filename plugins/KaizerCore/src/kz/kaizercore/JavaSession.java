package kz.kaizercore;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import kz.kaizercore.api.event.MenuCloseEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A menu open for one Java player, drawn with TextDisplay holograms.
 *
 * <p>Geometry: the menu is a flat panel {@code distance} blocks in front of the camera, facing it.
 * 1 GUI pixel = {@code s} blocks. Every picture is one font glyph exactly w×h text pixels, and a
 * TextDisplay at scale {@code s / 0.025} draws 1 text pixel as 1 GUI pixel.</p>
 *
 * <p>Vanilla text display layout (1.21 client, TextDisplayRenderer): the text block is centred on
 * x at {@code 1 - width/2} and its first line top sits 10 px above the entity origin; a bitmap
 * glyph's top is {@code 7 - ascent} px below the line top and it is {@code w + 1} px wide
 * (advance). So a w×h glyph with ascent a has its centre {@code +0.5} px right of the origin and
 * {@code 3 + a - h/2} px above it.</p>
 *
 * <p>Cursor: with camera lock (PacketEvents) the client's view is moved to a still entity, so turning
 * the head no longer turns the view; the head's yaw / pitch changes move the cursor. A client whose
 * camera is another entity stops sending its rotation (LocalPlayer.sendPosition checks
 * isControlledCamera) — except while riding, when it sends a rotation packet every tick. So the
 * player rides an invisible display entity while the menu is open, and the rotation is read every
 * tick. Without PacketEvents the crosshair is the cursor (ray from the eye onto the panel).</p>
 *
 * <p>Pictures bigger than 256 px arrive as several tiles (the client's font atlas is 256×256);
 * each tile is its own TextDisplay.</p>
 *
 * <p>Motion: every animated element keeps its displays ("parts"). Each tick the element's state
 * (move, scale, turn, opacity — see {@link Motion}) is worked out and sent as the displays'
 * transformation with a 1–2 tick interpolation, so the client glides between the samples. The
 * page's opening animation is applied around the menu's pivot on top of each element's own.</p>
 */
final class JavaSession {

    private static final double TEXT_PX = 0.025;      // blocks per text pixel at scale 1
    private static final double LAYER = 0.0008;       // gap between layers at the menu's normal distance
    private static final double HOVER_LIFT = 0.018;   // a button under the cursor comes forward by this much
    private static final double CAMERA_FORWARD = 0.4; // camera sits in front of the head model
    private static final double NEAR_CLIP = 0.06;     // the client draws nothing closer to the camera than 0.05

    final KaizerCorePlugin plugin;
    final Player player;
    final MenuDef.Studio studio;
    final boolean locked;
    private final Key fontKey;
    private final Key mapFontKey;
    private final Key skinFontKey;
    private final Key bigFontKey;
    MenuDef menu;

    private final World world;
    private final Location lock;
    private final float yaw0;
    private final Vector f, r, u, cam;
    private Vector center;
    private double s;            // blocks per GUI pixel at menu plane (depth 0)
    private double menuDist = 1.2;
    private double near = 1;     // menuDist / the normal distance: below 1 when blocks are close, the whole menu shrinks with it
    private double gap = LAYER;  // gap between layers, towards the camera
    /** Where the cursor is: in front of everything, also of a button that comes forward and of 3D items */
    private double cursorDepth;
    private double pxPerDeg;
    private double cx, cy;       // cursor, GUI pixels
    /** Where the cursor may go (GUI px): the menu, or with Full screen the whole visible screen */
    private double minX, minY, maxX, maxY;
    private float lastYaw, lastPitch;
    private boolean rotationKnown;
    private boolean cursorPlaced;
    private final double eyeX, eyeY, eyeZ;
    private boolean recenterPending;
    private long recenterSentMs;
    private long lastRecenterMs;
    private float recenterTargetYaw;
    private long lastRotMs;
    private boolean cursorPredicted;
    private double smoothVx, smoothVy;

    private final Object peUser;
    private DisplayHandle camera;
    private Entity vehicle;
    private ScheduledTask rotationTask;
    private ScheduledTask sneakHoldTask;
    private long sneakHoldStartMs;
    private long lastDismountPingMs;
    private boolean sneakHoldComplete;
    boolean closing;
    private DisplayHandle cursor;
    private volatile int cursorEntityId = -1;
    private volatile float cursorYaw;
    private volatile int tooltipEntityId = -1;
    private volatile float tooltipYaw;
    private volatile FastHoverState fastHover;
    private FastButton fastHovered;
    private final Object inputLock = new Object();
    private final AtomicBoolean hoverSyncQueued = new AtomicBoolean(false);
    private final List<DisplayHandle> menuVisuals = new ArrayList<>();
    private final Map<String, List<DisplayHandle>> elemVisuals = new HashMap<>();
    private final Set<String> hiddenElems = new HashSet<>();
    private final List<DisplayHandle> deferredVisuals = new ArrayList<>();
    private boolean visualsShown;
    private final List<Location> fakeLights = new ArrayList<>();
    private final Set<String> fakeLightKeys = new HashSet<>();
    private final Map<String, List<DisplayHandle>> pictures = new HashMap<>();
    private final Map<String, DisplayHandle> labels = new HashMap<>();
    private final Map<String, DisplayHandle> texts = new HashMap<>();
    /** Player Head / Model displays and the name whose skin each one shows */
    private final Map<String, Part> skinParts = new HashMap<>();
    /** Map elements (32 x 32 picture as text, like the flat player heads) */
    /** Map elements: their tile displays, the arrow, where the picture sits */
    private record PendingTileDraw(int[][] g, Key font, int tc, int epoch) {}

    private static final class MapView {
        final Part[] tiles;
        final int[] keys;
        Part arrow;
        int arrowKey = Integer.MIN_VALUE;
        final int tx, ty;
        /** the big map (null: a small one, an older export, or minimap.smooth-world-map: false) */
        JavaWorldMap big;
        double bx, by, p, fx, fy;
        volatile boolean drawn;
        boolean moved;
        volatile boolean drawPending;
        volatile int epoch;
        long lastSig = Long.MIN_VALUE;
        final java.util.concurrent.atomic.AtomicReference<PendingTileDraw> pendingTiles = new java.util.concurrent.atomic.AtomicReference<>();
        final java.util.concurrent.atomic.AtomicBoolean tilesBusy = new java.util.concurrent.atomic.AtomicBoolean();
        MapView(int tx, int ty) { this.tx = tx; this.ty = ty; tiles = new Part[tx * ty]; keys = new int[tx * ty]; }
    }
    private final Map<String, MapView> maps = new java.util.concurrent.ConcurrentHashMap<>();
    /** Text elements: the display with its place, and the motion it follows (none = it stands still) */
    private final Map<String, Part> lines = new HashMap<>();
    private final Map<String, Anim> lineAnims = new HashMap<>();
    /** Chart elements and add-on pieces: display and the values it shows */
    private final Map<String, DisplayHandle> charts = new HashMap<>();
    private final Map<String, String> chartValues = new HashMap<>();
    /** Big maps on Java: {pan x, pan z (cells), blocks per cell}; a click moves the view there, the wheel zooms */
    private final Map<String, int[]> mapViews = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int[] MAP_ZOOMS = {1, 2, 4, 8, 16};
    private final Map<String, String> skinNames = new HashMap<>();
    /** Player Model in 3D (Mannequin) and Item displays, with the task that turns them */
    private final Map<String, ModelPart> models = new HashMap<>();
    private final Map<String, CustomModelPart> customModels = new HashMap<>();
    private final Map<String, DisplayHandle> items = new HashMap<>();
    private final Map<String, DisplayHandle> inputLabels = new HashMap<>();
    private final Map<String, RoulettePart> roulettes = new HashMap<>();
    private record ScrollNode(DisplayHandle visual, double ox, double oy, double depth, float yaw, float pitch, MenuDef.Element el, MenuDef.Element area, double midX, double midY) {}
    private final List<ScrollNode> scrollNodes = new ArrayList<>();
    private final Map<String, double[]> scrollOffsets = new HashMap<>();
    private volatile String panGrabbed;
    private float panLastYaw, panLastPitch;
    private boolean panKnown;
    private final java.util.concurrent.ConcurrentHashMap<String, double[]> panPending = new java.util.concurrent.ConcurrentHashMap<>();
    private ScheduledTask turnTask;
    private long turnTick;
    /**
     * Turn = drag: a click on the model grabs it, moving the mouse turns it (the cursor stays put),
     * the next click lets go. Java sends no "button held", so press + move works and one more click drops it.
     */
    private volatile String grabbed;
    private float grabLastYaw;
    private boolean grabKnown;
    private final Map<String, Float> dragYaw = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, Float> dragShown = new HashMap<>();
    private static final float DRAG_DEG_PER_DEG = 3f;
    private MenuDef.Element hovered;
    private MenuDef.Element tooltipEl;
    private DisplayHandle tooltipDisplay;
    private ScheduledTask refreshTask;
    private long lastClick;
    private long lastScrollMs;
    private boolean inFwd, inBack, inLeft, inRight, inJump;
    private long lastKeyMs;
    boolean closed;

    /* motion */
    private static final int ANIM_LEAD = 1;           // ticks before the first frame: the client has the displays by then
    private final List<Anim> anims = new ArrayList<>();
    private final Map<String, Anim> animById = new HashMap<>();
    private static final class FanState {
        double curDx, curDy, curDRot;
        double tgtDx, tgtDy, tgtDRot;
        boolean initialized;
        boolean moving() {
            return Math.abs(tgtDx - curDx) > 0.04 || Math.abs(tgtDy - curDy) > 0.04 || Math.abs(tgtDRot - curDRot) > 0.04;
        }
    }
    private final Map<String, FanState> fanStates = new HashMap<>();
    private final Map<String, List<Part>> boxBorders = new HashMap<>();
    private Motion.Clip openClip;
    private double[] menuState = Motion.rest();
    private ScheduledTask animTask;
    private long animTick;
    private DisplayHandle backdrop;
    private Color backdropColor;

    /** One display of an element: its entity origin in GUI px, base scale, and depth-adjusted GUI scale */
    static final class Part {
        final DisplayHandle d;
        final double ox, oy;
        final float kx, ky, kz;
        final double sd;
        final boolean isItem;
        Color baseBg;
        /** Buttons of one place this part lies on (see findRiders), null = at most one */
        List<Anim> carriers;
        /** Moved to the right by this many GUI px since it was made (see retext) */
        double dx;
        /** and down by this many (tiles and pins of the big map) */
        double dy;
        int opacity = 255;
        int bgAlphaSent = -1;
        int lastAlphaPct = 100;
        Part(DisplayHandle d, double ox, double oy, float k, double sd) {
            this(d, ox, oy, k, k, k, sd, false, null);
        }
        Part(DisplayHandle d, double ox, double oy, float kx, float ky, float kz, double sd, boolean isItem, Color baseBg) {
            this.d = d;
            this.ox = ox;
            this.oy = oy;
            this.kx = kx;
            this.ky = ky;
            this.kz = kz;
            this.sd = sd;
            this.isItem = isItem;
            this.baseBg = baseBg;
        }
    }

    /** Motion state of one element */
    static final class Anim {
        final MenuDef.Element el;
        final List<Part> parts = new ArrayList<>();
        final List<Part> picture = new ArrayList<>();   // tile displays, for frame changes
        double[] last;
        double hoverW;
        boolean hoverOn;
        double pressAt = -1;
        int frame;
        Anim(MenuDef.Element el) { this.el = el; }
    }

    JavaSession(KaizerCorePlugin plugin, Player player, MenuDef menu, MenuDef.Studio studio, boolean locked) {
        this.plugin = plugin;
        this.player = player;
        this.menu = menu;
        this.studio = studio;
        this.locked = locked;
        this.fontKey = Key.key(studio.font);
        this.mapFontKey = studio.mapFont.isEmpty() ? null : Key.key(studio.mapFont);
        this.skinFontKey = studio.skinFont.isEmpty() ? null : Key.key(studio.skinFont);
        this.bigFontKey = studio.bigFont.isEmpty() ? null : Key.key(studio.bigFont);
        this.world = player.getWorld();
        this.lock = player.getLocation().clone();
        Location eye = player.getEyeLocation();
        // Snap to Minecraft's exact 1/256-circle protocol yaw grid (1.40625° = 45/32, exact IEEE-754 float)
        // so every display's SpawnEntity yaw matches the layout basis (f, r) with 0.000° error.
        this.yaw0 = Math.round(eye.getYaw() * 256f / 360f) * 1.40625f;
        this.eyeX = eye.getX();
        this.eyeY = eye.getY();
        this.eyeZ = eye.getZ();
        double yr = Math.toRadians(yaw0);
        this.f = new Vector(-Math.sin(yr), 0, Math.cos(yr));
        this.r = new Vector(-Math.cos(yr), 0, -Math.sin(yr));
        this.u = new Vector(0, 1, 0);
        this.cam = eye.toVector().add(f.clone().multiply(locked ? cameraForward(eye.toVector()) : 0));
        this.peUser = locked ? CameraHook.userHandle(player) : null;
    }

    /** Half the height of the player's view one block ahead. The game doesn't tell the FOV, so rather too much than too little */
    private double viewHalfHeight() {
        return Math.tan(Math.toRadians(Math.max(90, Math.min(110, plugin.fovOf(player))) / 2));
    }

    /** {@link #CAMERA_FORWARD}, or less when a wall right in front of the player leaves no room for the menu there */
    private double cameraForward(Vector eye) {
        try {
            double hh = viewHalfHeight(), hw = hh * 16.0 / 9.0, want = 0.25;
            List<double[]> boxes = ViewSpace.boxes(world, eye, f, r, hw, hh, CAMERA_FORWARD + want);
            double best = CAMERA_FORWARD, room = -1;
            for (int i = 8; i >= 0; i--) {
                double at = CAMERA_FORWARD * i / 8;
                double free = ViewSpace.free(boxes, eye.getX() + f.getX() * at, eye.getY(), eye.getZ() + f.getZ() * at, f.getX(), f.getZ(), hw, hh, want);
                if (free > room + 1e-6) { room = free; best = at; }
                if (free >= want) break;
            }
            return best;
        } catch (Throwable t) {
            return CAMERA_FORWARD;
        }
    }

    /**
     * Distance for the menu: the normal one, or closer when a block would cover it. Everything is sized from this
     * distance, so the menu looks the same on the screen.
     */
    private double freeDistance(MenuDef m, double normal) {
        try {
            double hh = viewHalfHeight(), hw = hh * 16.0 / 9.0;
            if (!m.fullscreen) {
                // only what the menu covers; with a locked FOV the client keeps it at this part of the screen
                double fov = m.fovLock ? 70.0 : Math.max(30, Math.min(110, plugin.fovOf(player)));
                double menuH = Math.tan(Math.toRadians(fov / 2)) * studio.fill * (m.fovLock ? hh / Math.tan(Math.toRadians(35)) : 1);
                double menuW = menuH * m.width / Math.max(1, m.height);
                hh = Math.min(hh, menuH * 1.05);
                hw = Math.min(hw, menuW * 1.05);
            }
            double free = ViewSpace.free(ViewSpace.boxes(world, cam, f, r, hw, hh, normal * 1.1), cam.getX(), cam.getY(), cam.getZ(),
                    f.getX(), f.getZ(), hw, hh, normal * 1.1);
            // the parts nearest to the camera must stay in front of the client's near plane
            double front = ((m.elements.size() + 5) * LAYER + HOVER_LIFT) / normal;
            double px = 2 * Math.tan(Math.toRadians(35)) * studio.fill / Math.max(1, m.height);
            for (MenuDef.Element e : m.elements) {
                if (e.type == MenuDef.Type.ITEM && e.item3d) front = Math.max(front, Math.min(e.w, e.h) * px);
                else if (e.type == MenuDef.Type.CUSTOM_MODEL) front = Math.max(front, Math.min(e.w, e.h) * px * 0.6);
                else if (e.type == MenuDef.Type.PLAYER_MODEL && e.java3d) front = Math.max(front, e.h * px * 0.2);
            }
            double floor = NEAR_CLIP / Math.max(0.15, 1 - front);
            // without camera lock the player can still move a little: not right in front of the eye
            if (!locked) floor = Math.max(floor, normal * 0.4);
            return Math.min(normal, Math.max(floor, free * 0.92));
        } catch (Throwable t) {
            return normal;
        }
    }

    Location lockLocation() { return lock; }

    /* ───────────── open / switch / close ───────────── */

    void start() {
        // drops fall between the eye and the menu; also without camera lock
        if (plugin.hideRain()) CameraHook.hideRain(player, true);
        if (locked) {
            camera = PacketDisplays.spawnCameraAnchor(plugin, player, new Location(world, cam.getX(), cam.getY(), cam.getZ(), yaw0, 0f));
            // the player sits on an invisible entity where they stand: a riding client keeps sending
            // its head rotation even while its camera is somewhere else
            vehicle = spawnVehicle();
            player.showEntity(plugin, vehicle);
            // mount one tick later so the client already knows the vehicle
            Sched.entityLater(plugin, player, 1, () -> {
                if (closed || vehicle == null || !vehicle.isValid()) return;
                vehicle.addPassenger(player);
            });
            // camera + hidden hands; sent again a little later because the very first menu after
            // joining sometimes arrived before the client had the entities (cursor stuck)
            if (Math.abs(lock.getPitch()) > 5f) {
                synchronized (inputLock) {
                    recenterPending = true;
                    recenterSentMs = System.currentTimeMillis();
                    lastRecenterMs = recenterSentMs;
                    recenterTargetYaw = yaw0;
                }
                CameraHook.lookLevel(player, eyeX, eyeY, eyeZ, yaw0);
            }
            Sched.entityLater(plugin, player, 2, () -> {
                if (closed) return;
                boolean needLevel;
                float ry = yaw0;
                synchronized (inputLock) {
                    needLevel = !rotationKnown || Math.abs(lastPitch) > 15f;
                    if (needLevel) {
                        recenterPending = true;
                        recenterSentMs = System.currentTimeMillis();
                        lastRecenterMs = recenterSentMs;
                        if (rotationKnown) ry = lastYaw;
                        recenterTargetYaw = ry;
                    }
                }
                if (needLevel) CameraHook.lookLevel(player, eyeX, eyeY, eyeZ, ry);
            });
            for (long delay : new long[]{3, 10, 30}) {
                Sched.entityLater(plugin, player, delay, () -> {
                    if (closed) return;
                    if (vehicle != null && vehicle.isValid()) {
                        boolean missing = !vehicle.getPassengers().contains(player);
                        if (missing) vehicle.addPassenger(player);
                        if (missing || delay == 3) CameraHook.setPassenger(player, vehicle.getEntityId());
                    }
                    if (camera != null && camera.isValid()) CameraHook.setCamera(player, camera.entityId());
                    CameraHook.hideHands(player);
                    CameraHook.setSelfInvisible(player, true);
                });
            }
            CameraHook.hideHud(player, plugin.hideActionBar(), plugin.hideBossBars(), plugin.hideScoreboard());
            rotationTask = Sched.entityRepeat(plugin, player, 20, () -> {
                // the server re-sends the player's flags when they change: keep the arm hidden
                CameraHook.setSelfInvisible(player, true);
                // action bars sent past the packet listeners (AuraSkills) pause when they see this one
                if (plugin.hideActionBar()) CameraHook.quietActionBar(player);
            });
        }
        build(menu);
    }

    /** Shows another menu in the same session (camera and cursor stay). */
    void switchTo(MenuDef next) {
        plugin.fireCloseEvent(player, this.menu.id, MenuCloseEvent.Reason.SWITCH_MENU, false);
        if (plugin.typing() != null) plugin.typing().stop(player);
        clearMenu();
        this.menu = next;
        build(next);
    }

    /**
     * Live Sync: shows a new version of the open menu in place — no opening / entrance animation,
     * scroll positions kept, no close event. Returns false (nothing done) while a roulette spins.
     */
    boolean refresh(MenuDef next) {
        if (closed) return false;
        for (RoulettePart rp : roulettes.values()) if (rp.isSpinning()) return false;
        Map<String, double[]> scroll = new HashMap<>();
        scrollOffsets.forEach((k, v) -> scroll.put(k, v.clone()));
        clearMenu();
        scrollOffsets.putAll(scroll);
        this.menu = next;
        build(next, true);
        return true;
    }

    void close() {
        close(MenuCloseEvent.Reason.API);
    }

    void close(MenuCloseEvent.Reason reason) {
        if (closed) return;
        teardown(reason, true);
    }

    /** Closes the hologram temporarily for private chat input without clearing navHistory or sessionVars. */
    void closeForInput() {
        if (closed) return;
        teardown(MenuCloseEvent.Reason.API, false);
    }

    private void teardown(MenuCloseEvent.Reason reason, boolean clearSessionData) {
        closed = true;
        closing = true;
        if (plugin.typing() != null) plugin.typing().stop(player);
        cancelSneakHold();
        if (rotationTask != null) { rotationTask.cancel(); rotationTask = null; }
        clearMenu();
        cursorEntityId = -1;
        if (camera != null && locked && player.isOnline()) {
            CameraHook.setCamera(player, player.getEntityId());
        }
        List<Integer> exitIds = new ArrayList<>(2);
        if (cursor != null) {
            if (cursor.isPacket() && cursor.isSpawned()) {
                exitIds.add(cursor.entityId());
                cursor.markDestroyedQuietly();
            } else {
                cursor.destroy();
            }
            cursor = null;
        }
        if (camera != null) {
            if (camera.isPacket() && camera.isSpawned()) {
                exitIds.add(camera.entityId());
                camera.markDestroyedQuietly();
            } else {
                camera.destroy();
            }
            camera = null;
        }
        PacketDisplays.destroyBatch(player, exitIds);
        if (locked && player.isOnline()) CameraHook.showHud(player);
        if (player.isOnline()) CameraHook.hideRain(player, false);
        if (clearSessionData) {
            plugin.fireCloseEvent(player, menu.id, reason, false);
            plugin.clearHistory(player.getUniqueId());
            plugin.clearSessionVars(player.getUniqueId());
            plugin.clearPlayerOverrides(player.getUniqueId());
        }
        if (vehicle != null) {
            Entity v = vehicle;
            vehicle = null;
            boolean inside = v.getPassengers().contains(player);
            if (reason == MenuCloseEvent.Reason.PLAYER_SNEAK && plugin.isEnabled() && player.isOnline()) {
                // Let Paper finish ServerPlayer.stopRiding() before removing the vehicle / teleporting back,
                // avoiding re-entrant Entity.removePassenger() and vehicle removal mid-dismount.
                CameraHook.setSelfInvisible(player, false);
                player.updateInventory();
                Sched.entityLater(plugin, player, 1, () -> {
                    if (v.isValid()) {
                        if (player.isOnline() && v.getPassengers().contains(player)) v.removePassenger(player);
                        v.remove();
                    }
                    if (player.isOnline()) player.teleportAsync(lock);
                });
            } else {
                if (inside) v.removePassenger(player);
                v.remove();
                if (player.isOnline()) {
                    CameraHook.setSelfInvisible(player, false);
                    player.teleportAsync(lock);   // back to where the menu was opened, facing the same way
                    player.updateInventory();     // show the held items again
                }
            }
        }
    }

    Entity vehicle() { return vehicle; }

    /** Tells the client's shaders that the player types (see TypingPack): the camera moves by less than 1/512 of a block */
    void markTyping(boolean on) {
        if (closed || !locked || camera == null || !camera.isValid()) return;
        Vector c = on ? TypingPack.mark(cam) : cam;
        CameraHook.teleportEntity(player, camera.entityId(), c.getX(), c.getY(), c.getZ(), yaw0, 0f);
    }

    boolean sneakHoldReady() { return sneakHoldComplete; }

    /** Called when Sneak / Dismount is pressed while hold-to-exit is enabled (silent — no countdown UI). */
    void onSneakHoldPulse() {
        if (closed || closing) return;
        long now = System.currentTimeMillis();
        lastDismountPingMs = now;
        if (sneakHoldStartMs == 0L) sneakHoldStartMs = now;
        if (sneakHoldTask == null) {
            sneakHoldTask = Sched.entityRepeat(plugin, player, 2, this::tickSneakHold);
        }
    }

    void cancelSneakHold() {
        if (sneakHoldTask != null) {
            sneakHoldTask.cancel();
            sneakHoldTask = null;
        }
        sneakHoldStartMs = 0L;
    }

    private boolean isSneakInputActive(long now) {
        try {
            return player.getCurrentInput().isSneak();
        } catch (NoSuchMethodError ignored) {
            return player.isSneaking() || (now - lastDismountPingMs <= 220L);
        }
    }

    private void tickSneakHold() {
        if (closed || closing || !player.isOnline() || sneakHoldStartMs == 0L) {
            cancelSneakHold();
            return;
        }
        long now = System.currentTimeMillis();
        if (!isSneakInputActive(now)) {
            cancelSneakHold();
            return;
        }
        long holdMs = plugin.sneakExitHoldMs();
        if (now - sneakHoldStartMs >= holdMs) {
            sneakHoldComplete = true;
            cancelSneakHold();
            plugin.java().close(player, MenuCloseEvent.Reason.PLAYER_SNEAK);
        }
    }

    /**
     * An untamed, invisible horse: while riding something with its own inventory screen the client
     * asks the server before opening the inventory (key E) instead of opening it itself, and an
     * untamed horse opens nothing — so E does nothing while the menu is open. If a protection or
     * mob plugin blocks the spawn, an invisible display entity is used instead (E then still works).
     */
    private Entity spawnVehicle() {
        if (plugin.horseVehicle()) {
            try {
                Horse h = world.spawn(lock.clone(), Horse.class, e -> {
                    e.setVisibleByDefault(false);
                    e.setPersistent(false);
                    e.setInvisible(true);
                    e.setSilent(true);
                    e.setAI(false);
                    e.setGravity(false);
                    e.setInvulnerable(true);
                    e.setCollidable(false);
                    e.setTamed(false);
                    e.setAdult();
                });
                if (h.isValid()) return h;
            } catch (Throwable ignored) {
                // spawn refused: fall back below
            }
        }
        return world.spawn(lock.clone(), ItemDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
        });
    }

    private void clearMenu() {
        synchronized (inputLock) {
            fastHover = null;
            fastHovered = null;
            tooltipEntityId = -1;
            cursorPredicted = false;
            smoothVx = 0;
            smoothVy = 0;
        }
        if (refreshTask != null) { refreshTask.cancel(); refreshTask = null; }
        if (animTask != null) { animTask.cancel(); animTask = null; }
        if (turnTask != null) { turnTask.cancel(); turnTask = null; }
        restoreFakeLights();
        grabbed = null;
        panGrabbed = null;
        panPending.clear();
        if (!closing) setCursorGrabbing(false);
        models.clear();
        for (CustomModelPart cmp : customModels.values()) cmp.destroy();
        customModels.clear();
        List<Integer> packetIds = new ArrayList<>();
        for (RoulettePart rp : roulettes.values()) rp.collectAndDestroy(packetIds);
        roulettes.clear();
        scrollNodes.clear();
        scrollOffsets.clear();
        items.clear();
        inputLabels.clear();
        inputDepths.clear();
        dragYaw.clear();
        dragShown.clear();
        anims.clear();
        animById.clear();
        fanStates.clear();
        boxBorders.clear();
        backdrop = null;
        openClip = null;
        deferredVisuals.clear();
        visualsShown = false;
        if (tooltipDisplay != null) {
            if (tooltipDisplay.isPacket()) {
                if (tooltipDisplay.isSpawned()) packetIds.add(tooltipDisplay.entityId());
                tooltipDisplay.markDestroyedQuietly();
            } else {
                tooltipDisplay.destroy();
            }
            tooltipDisplay = null;
        }
        tooltipEl = null;
        for (DisplayHandle h : menuVisuals) {
            if (h.isPacket()) {
                if (h.isSpawned()) packetIds.add(h.entityId());
                h.markDestroyedQuietly();
            } else {
                h.destroy();
            }
        }
        PacketDisplays.destroyBatch(player, packetIds);
        menuVisuals.clear();
        elemVisuals.clear();
        hiddenElems.clear();
        pictures.clear();
        labels.clear();
        texts.clear();
        skinParts.clear();
        for (MapView mv : maps.values()) {
            mv.epoch++;
            mv.pendingTiles.set(null);
        }
        maps.clear();
        charts.clear();
        chartValues.clear();
        lines.clear();
        lineAnims.clear();
        mapViews.clear();
        skinNames.clear();
        hovered = null;
    }

    /* ───────────── layout ───────────── */

    private void build(MenuDef m) { build(m, false); }

    /** @param skipIntro Live Sync refresh: no page opening and element entrances, loops keep going */
    private void build(MenuDef m, boolean skipIntro) {
        double d = freeDistance(m, studio.distance);
        menuDist = d;
        near = d / studio.distance;
        gap = LAYER * near;
        double fov = m.fovLock ? 70.0 : Math.max(30, Math.min(110, plugin.fovOf(player)));
        double visH = 2 * d * Math.tan(Math.toRadians(fov / 2));
        double visW = visH * 16.0 / 9.0;
        // full screen: as big as a 16:9 screen allows, keeping a small safe edge
        double fill = m.fillScreen ? 1.0 : m.fullscreen ? plugin.fullscreenFill() : studio.fill;
        // edge to edge: a page a little wider than 16:9 may lose a hair at its sides rather than leave a gap above and below
        double widthCap = m.fillScreen ? 1.025 : m.fullscreen ? Math.min(0.99, fill + 0.04) : 0.95;
        s = visH * fill / m.height;
        if (m.width * s > visW * widthCap) s = visW * widthCap / m.width;
        if (m.fullscreen) {
            // the cursor roams the whole screen (as wide as the FOV the menu is sized for), not only the menu
            double hw = visW / (2 * s) * 0.995, hh = visH / (2 * s) * 0.99;
            minX = Math.min(0, m.width / 2.0 - hw); maxX = Math.max(m.width, m.width / 2.0 + hw);
            minY = Math.min(0, m.height / 2.0 - hh); maxY = Math.max(m.height, m.height / 2.0 + hh);
        } else {
            minX = 0; minY = 0; maxX = m.width; maxY = m.height;
        }
        center = cam.clone().add(f.clone().multiply(d));
        openClip = skipIntro ? null : m.open;
        // a minute in: every entrance has finished, loops are mid-cycle
        animTick = skipIntro ? 20L * 60 : 0;
        menuState = openClip != null ? openClip.sample(0) : Motion.rest();
        Set<String> parentIds = new HashSet<>();
        for (MenuDef.Element e : m.elements) {
            if (!e.parent.isEmpty()) parentIds.add(e.parent);
        }
        for (MenuDef.Element e : m.elements) {
            if (openClip != null || e.animated() || parentIds.contains(e.id) || !e.fanGroup.isEmpty()) {
                Anim a = new Anim(e);
                anims.add(a);
                animById.put(e.id, a);
            }
            if (!e.fanGroup.isEmpty()) {
                fanStates.put(e.id, new FanState());
            }
        }
        findRiders(m);
        double halfDeg = Math.toDegrees(Math.atan((m.height * s / 2) / d));
        double sensScale = plugin.autoSensitivity() ? plugin.sensitivity().scaleFor(player.getUniqueId()) : 1.0;
        pxPerDeg = (m.height / 2.0) / Math.max(1, halfDeg) * plugin.speedOf(player) * studio.sensitivity * sensScale;

        cursorDepth = cursorDepthOf(m);

        PacketDisplays.beginBatch(player);
        PacketDisplays.setFovLockContext(m.fovLock);
        try {
            if (locked) CameraHook.setHideVanillaHud(player, m.hideVanillaHud);
            if (m.fullscreen && m.backdropAlpha > 0) backdrop(m, d);
            boolean deferVisuals = openClip != null;
            visualsShown = !deferVisuals;
            int layer = 1;
            for (MenuDef.Element e : m.elements) {
                double depth = layer++ * gap;
                List<String> under = riders.getOrDefault(e.id, List.of());
                String carrier = !e.parent.isEmpty() ? e.parent : under.isEmpty() ? "" : under.get(0);
                Anim a = !carrier.isEmpty() && animById.containsKey(carrier) ? animById.get(carrier) : animById.get(e.id);
                int startIdx = menuVisuals.size(), partsBefore = a == null ? 0 : a.parts.size();
                switch (e.type) {
                    case IMAGE -> {
                        if (!e.tiles.isEmpty()) pictures.put(e.id, picture(a, e, e.tiles, e.x, e.y, depth));
                        else if (!e.boxBgColor.isEmpty()) boxParts(a, e, depth);
                    }
                    case BUTTON -> {
                        List<MenuDef.Tile> bt = buttonTiles(e, false);
                        if (!bt.isEmpty()) pictures.put(e.id, picture(a, e, bt, e.x, e.y, depth));
                        else if (!e.boxBgColor.isEmpty()) boxParts(a, e, depth);
                        String rawLabel = plugin.dynamicText(player, e.id);
                        if (rawLabel == null) rawLabel = e.label;
                        if (!rawLabel.isEmpty()) {
                            labels.put(e.id, text(a, plugin.resolveText(player, rawLabel), e.labelColor, e.labelScale, e.labelShadow, "center",
                                    e.x, e.y, e.w, e.h, depth + gap / 2, e.bigLabel));
                        }
                    }
                    case TEXT -> {
                        String rawText = plugin.dynamicText(player, e.id);
                        if (rawText == null) rawText = e.text;
                        Part line = textPart(a, plugin.resolveText(player, rawText), e.color, e.scale, e.shadow, e.align,
                                e.x, e.y, e.w, e.h, depth, e.bigText);
                        texts.put(e.id, line.d);
                        lines.put(e.id, line);
                        if (a != null) lineAnims.put(e.id, a);
                    }
                    case PLAYER_HEAD -> playerPart(a, e, depth);
                    case PLAYER_MODEL -> {
                        if (e.java3d && plugin.models3d() && ModelPart.available() && (skinFontKey == null || modelFits(e))) model3d(e, depth, !deferVisuals);
                        else playerPart(a, e, depth);
                    }
                    case ITEM -> itemPart(a, e, depth, !deferVisuals);
                    case CUSTOM_MODEL -> customModelPart(e, depth, !deferVisuals);
                    case INPUT -> inputPart(a, e, depth);
                    case ROULETTE -> roulettes.put(e.id, new RoulettePart(this, e, depth));
                    case MAP -> mapPart(a, e, depth);
                    case CHART -> chartPart(a, e, depth);
                    case TILES -> tilesPart(a, e, depth);
                    case SCROLL_AREA -> {
                        scrollOffsets.putIfAbsent(e.id, new double[]{0, 0});
                        scrollAreaPart(e, depth);
                    }
                }
                if (a != null && under.size() > 1) {
                    List<Part> mine = new ArrayList<>(a.parts.subList(partsBefore, a.parts.size()));
                    List<Anim> all = new ArrayList<>();
                    for (String id : under) if (animById.get(id) != null) all.add(animById.get(id));
                    for (Part p : mine) p.carriers = all;
                    for (Anim o : all) if (o != a) o.parts.addAll(mine);
                }
                if (menuVisuals.size() > startIdx) {
                    elemVisuals.put(e.id, new ArrayList<>(menuVisuals.subList(startIdx, menuVisuals.size())));
                }
                if (!e.scrollGroup.isEmpty() && menuVisuals.size() > startIdx) {
                    MenuDef.Element area = scrollAreaOf(m, e);
                    if (area != null) {
                        for (int ei = startIdx; ei < menuVisuals.size(); ei++) {
                            DisplayHandle vh = menuVisuals.get(ei);
                            vh.setTeleportDuration(1);
                            Location vLoc = vh.location();
                            Vector rel = vLoc.toVector().subtract(center);
                            double eDepth = -rel.dot(f);
                            double sd = sAt(eDepth);
                            double ox = rel.dot(r) / sd + m.width / 2.0;
                            double oy = m.height / 2.0 - rel.dot(u) / sd;
                            // each piece of a large picture comes and goes on its own
                            MenuDef.Tile piece = e.type == MenuDef.Type.IMAGE && e.tiles.size() > 1 && ei - startIdx < e.tiles.size() ? e.tiles.get(ei - startIdx) : null;
                            scrollNodes.add(new ScrollNode(vh, ox, oy, eDepth, vLoc.getYaw(), vLoc.getPitch(), e, area,
                                    piece == null ? e.x + e.w / 2.0 : e.x + piece.x() + piece.w() / 2.0, piece == null ? e.y + e.h / 2.0 : e.y + piece.y() + piece.h() / 2.0));
                        }
                    }
                }
            }
            applyAllScrolls();
            syncVisibility();
            if (!models.isEmpty() || !customModels.isEmpty() || items.keySet().stream().anyMatch(id -> elementById(m, id).spin)) {
                turnTick = 0;
                turnTask = Sched.entityRepeat(plugin, player, 1, this::turn);
            }
            if (!anims.isEmpty() || openClip != null) {
                animTask = Sched.entityRepeat(plugin, player, 1, this::animate);
            }

            if (locked) {
                // the cursor keeps its place between pages; it is respawned because the scale may change
                cursorEntityId = -1;
                if (cursor != null) { cursor.destroy(); cursor = null; }
                if (!cursorPlaced) { cx = m.width / 2.0; cy = m.height / 2.0; cursorPlaced = true; }
                cx = clamp(cx, minX, maxX);
                cy = clamp(cy, minY, maxY);
                if (studio.cursorGlyph != null) {
                    cursor = spawnText(cursorOrigin(), glyphComponent(studio.cursorGlyph), (float) (sAt(cursorDepth) / TEXT_PX), false);
                } else {
                    cursor = spawnText(cursorOrigin(), Component.text("↖").color(NamedTextColor.WHITE), (float) (sAt(cursorDepth) * 1.15 / TEXT_PX), true);
                }
                cursor.setTeleportDuration(plugin.cursorInterpolationTicks());
                cursorYaw = cursor.location().getYaw();
                cursorEntityId = cursor.entityId();
                synchronized (inputLock) {
                    cursorPredicted = false;
                    lastRotMs = 0L;
                    smoothVx = 0;
                    smoothVy = 0;
                }
            }
            if (m.refreshTicks > 0 && hasPlaceholders(m)) {
                refreshTask = Sched.entityRepeat(plugin, player, m.refreshTicks, this::refreshTexts);
            }
            updateHover();
            rebuildFastHover();
        } finally {
            PacketDisplays.setFovLockContext(false);
            PacketDisplays.endBatch(player);
        }
    }

    private boolean hasPlaceholders(MenuDef m) {
        for (MenuDef.Element e : m.elements) {
            if (e.type == MenuDef.Type.TEXT && (e.text.indexOf('%') >= 0 || e.text.indexOf('{') >= 0)) return true;
            if (e.type == MenuDef.Type.BUTTON && (e.label.indexOf('%') >= 0 || e.label.indexOf('{') >= 0)) return true;
            if (e.type == MenuDef.Type.INPUT) return true;
            if (e.isPlayer() && e.player.indexOf('%') >= 0 && !isViewer(e)) return true;
            if (e.type == MenuDef.Type.ITEM && Items.dynamic(plugin, e.item)) return true;
            if (!e.visibility.isEmpty() || !e.togglePapi.isEmpty()) return true;
            if (e.type == MenuDef.Type.PLAYER_MODEL && e.outfit) return true;
            if (e.type == MenuDef.Type.MAP || e.type == MenuDef.Type.CHART || e.type == MenuDef.Type.TILES) return true;   // the map follows the player
        }
        return false;
    }

    void refreshNow() {
        if (!closed) refreshTexts();
    }

    private void refreshTexts() {
        if (closed) return;
        PacketDisplays.beginBatch(player);
        try {
            for (MenuDef.Element e : menu.elements) {
                if (e.type == MenuDef.Type.TEXT) {
                    DisplayHandle t = texts.get(e.id);
                    String dyn = plugin.dynamicText(player, e.id);
                    String raw = dyn != null ? dyn : e.text;
                    if (t != null && (dyn != null || raw.indexOf('%') >= 0 || raw.indexOf('{') >= 0)) {
                        retext(e, t, plugin.resolveText(player, raw));
                    }
                } else if (e.type == MenuDef.Type.BUTTON) {
                    if (e.isToggle()) {
                        List<DisplayHandle> pic = pictures.get(e.id);
                        List<MenuDef.Tile> tiles = buttonTiles(e, e == hovered);
                        if (pic != null && !tiles.isEmpty()) {
                            for (int i = 0; i < pic.size() && i < tiles.size(); i++) pic.get(i).setText(glyphComponent(tiles.get(i).glyph()));
                        }
                    }
                    DisplayHandle t = labels.get(e.id);
                    String dyn = plugin.dynamicText(player, e.id);
                    String raw = dyn != null ? dyn : e.label;
                    if (t != null && (dyn != null || raw.indexOf('%') >= 0 || raw.indexOf('{') >= 0)) {
                        t.setText(styled(plugin.resolveText(player, raw), e == hovered && !e.hasHover() ? plugin.labelHoverColor() : e.labelColor, e.bigLabel));
                    }
                } else if (e.type == MenuDef.Type.INPUT) {
                    drawInput(e);
                } else if (e.type == MenuDef.Type.PLAYER_MODEL && models.containsKey(e.id)) {
                    models.get(e.id).refreshOutfit(player);
                } else if (e.type == MenuDef.Type.ITEM && items.containsKey(e.id)) {
                    ItemStack dyn = plugin.dynamicItem(player, e.id);
                    if (dyn != null || Items.dynamic(plugin, e.item)) {
                        DisplayHandle d = items.get(e.id);
                        if (d.isValid()) d.setItemStack(dyn != null ? dyn : Items.resolve(plugin, player, e.item, e.glint));
                    }
                } else if (e.type == MenuDef.Type.MAP && maps.containsKey(e.id)) {
                    drawMap(e, false, false);
                } else if (e.type == MenuDef.Type.CHART && charts.containsKey(e.id)) {
                    String now = plugin.resolveText(player, e.chartSource);
                    if (!now.equals(chartValues.put(e.id, now))) charts.get(e.id).setText(chartText(e, now));
                } else if (e.type == MenuDef.Type.TILES && charts.containsKey(e.id)) {
                    String now = plugin.resolveText(player, e.tilesSource);
                    if (!now.equals(chartValues.put(e.id, now))) charts.get(e.id).setText(TilesData.java(now, e, Key.key(studio.tilesFont)));
                } else if (e.isPlayer() && skinParts.containsKey(e.id)) {
                    // e.g. a leaderboard: the name behind the placeholder changed → show the new skin
                    String name = skinName(e);
                    if (!name.equalsIgnoreCase(skinNames.getOrDefault(e.id, ""))) showSkin(e, name);
                }
            }
            syncVisibility();
            if (tooltipEl != null && tooltipDisplay != null && tooltipDisplay.isValid()) {
                tooltipDisplay.setText(Texts.component(plugin.resolveText(player, tooltipEl.tooltip)));
            }
        } finally {
            PacketDisplays.endBatch(player);
        }
    }

    private void syncVisibility() {
        if (closed || menu == null) return;
        PacketDisplays.beginBatch(player);
        try {
            for (MenuDef.Element e : menu.elements) {
                if (e.visibility.isEmpty()) continue;
                boolean vis = ConditionEval.all(plugin, player, e.visibility);
                boolean wasHidden = hiddenElems.contains(e.id);
                if (vis && wasHidden) hiddenElems.remove(e.id);
                else if (!vis && !wasHidden) hiddenElems.add(e.id);
                List<DisplayHandle> ents = elemVisuals.get(e.id);
                if (ents == null) continue;
                for (DisplayHandle ent : ents) {
                    if (!ent.isValid()) continue;
                    if (!vis) ent.hide();
                    else if (visualsShown && !isClippedOut(ent)) ent.show();
                }
            }
            updateFanTargets(animTick <= ANIM_LEAD);
            rebuildFastHover();
        } finally {
            PacketDisplays.endBatch(player);
        }
    }

    /** Recomputes centered curved-fan targets for every fan-group so hidden cards never leave gaps. */
    private void updateFanTargets(boolean snap) {
        if (fanStates.isEmpty() || menu == null) return;
        Map<String, List<MenuDef.Element>> groups = new java.util.LinkedHashMap<>();
        for (MenuDef.Element e : menu.elements) {
            if (!e.fanGroup.isEmpty()) groups.computeIfAbsent(e.fanGroup, k -> new ArrayList<>()).add(e);
        }
        for (List<MenuDef.Element> grp : groups.values()) {
            int total = grp.size();
            if (total < 2) continue;
            double sumCx = 0, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
            for (MenuDef.Element e : grp) {
                sumCx += e.x + e.w / 2.0;
                if (e.y < minY) minY = e.y;
                if (e.y > maxY) maxY = e.y;
            }
            double centerX = sumCx / total;
            double spacing = 0;
            for (int i = 1; i < total; i++) {
                MenuDef.Element prev = grp.get(i - 1), cur = grp.get(i);
                spacing += (cur.x + cur.w / 2.0) - (prev.x + prev.w / 2.0);
            }
            spacing /= (total - 1);
            double angleStep = (grp.get(total - 1).rotation - grp.get(0).rotation) / (total - 1.0);
            double maxU = (total - 1.0) / 2.0;
            double arcDrop = maxU > 0.01 ? (maxY - minY) / (maxU * maxU) : 0.0;

            List<MenuDef.Element> active = new ArrayList<>();
            for (MenuDef.Element e : grp) {
                boolean vis = !hiddenElems.contains(e.id);
                if (!vis) {
                    for (MenuDef.Element ch : menu.elements) {
                        if (ch.parent.equals(e.id) && !hiddenElems.contains(ch.id)) { vis = true; break; }
                    }
                }
                if (vis) active.add(e);
            }
            int n = active.size();
            for (int k = 0; k < n; k++) {
                MenuDef.Element e = active.get(k);
                FanState fs = fanStates.get(e.id);
                if (fs == null) continue;
                double u = k - (n - 1.0) / 2.0;
                double tgtX = centerX + u * spacing - e.w / 2.0;
                double tgtY = minY + u * u * arcDrop;
                double tgtRot = u * angleStep;
                fs.tgtDx = tgtX - e.x;
                fs.tgtDy = tgtY - e.y;
                fs.tgtDRot = tgtRot - e.rotation;
                if (snap || !fs.initialized) {
                    fs.curDx = fs.tgtDx;
                    fs.curDy = fs.tgtDy;
                    fs.curDRot = fs.tgtDRot;
                    fs.initialized = true;
                    Anim a = animById.get(e.id);
                    if (a != null && !a.parts.isEmpty()) {
                        double[] es = elementState(a, now());
                        a.last = es;
                        int op = opacity(es, menuState);
                        double alphaFactor = Math.max(0.0, Math.min(1.0, es[Motion.ALPHA] * menuState[Motion.ALPHA] / 10000.0));
                        for (Part p : a.parts) push(p, transform(p, e, es, menuState, 0.0), op, 0, alphaFactor);
                    }
                }
            }
        }
    }

    /* ───────────── player head / model ───────────── */

    private static boolean isViewer(MenuDef.Element e) {
        String p = e.player.trim().toLowerCase(java.util.Locale.ROOT);
        return p.isEmpty() || p.equals("%player_name%") || p.equals("%player%");
    }

    /** The player name behind the element's player text (placeholders, colour codes removed) */
    private String skinName(MenuDef.Element e) {
        if (isViewer(e)) return player.getName();
        String n = Texts.papi(player, e.player).replaceAll("[&§][0-9a-fk-orA-FK-OR]", "").trim();
        return n.isEmpty() ? player.getName() : n;
    }

    private int[][] skinPixels(MenuDef.Element e, Skins.Skin skin) {
        return e.type == MenuDef.Type.PLAYER_HEAD ? Skins.head(skin, e.hat) : Skins.body(skin, e.hat);
    }

    /**
     * One display drawing the skin as coloured pixels (see {@link Skins}), fitted in the box and
     * centred: a head is 8 × 8 skin px, a model 16 × 32. Steve until the skin has loaded.
     */
    private void playerPart(Anim a, MenuDef.Element e, double depth) {
        boolean head = e.type == MenuDef.Type.PLAYER_HEAD;
        int gw = head ? 8 : 16, gh = head ? 8 : 32;
        double p = Math.min(e.w / (double) gw, e.h / (double) gh);
        double bx = e.x + (e.w - gw * p) / 2, by = e.y + (e.h - gh * p) / 2;
        double ox = bx - (1 - gw / 2.0) * p;          // text block starts 1 - W/2 text px from the origin
        double oy = by + (4 - plugin.offsetY()) * p;   // row 0 top is 4 text px above the origin
        String name = skinName(e);
        Skins.Skin known = Skins.cached(name);
        Part part = spawnPart(a, ox, oy, depth, Skins.text(skinPixels(e, known), Key.key(studio.skinFont)), (float) (s * p / TEXT_PX), false);
        skinParts.put(e.id, part);
        skinNames.put(e.id, name);
        if (known == null || !Skins.fresh(name)) showSkin(e, name);
    }

    /** tiles across the short side of a Java menu map (each 64 x 64 with the map font); an older export: one 32 x 32 picture */
    private int mapTiles(MenuDef.Element e) { return studio.mapFont.isEmpty() ? 1 : Math.max(1, Math.min(4, e.mapJavaTiles)); }

    private int tileCells() { return studio.mapFont.isEmpty() ? HudMap.CELLS : MapText.ROWS; }

    /** blocks per cell on Java: half the element's with the map font, so 64 cells cover Bedrock's area */
    private int javaStep(MenuDef.Element e) { return studio.mapFont.isEmpty() ? e.mapBlocksPerCell : Math.max(1, e.mapBlocksPerCell / 2); }

    /**
     * Map element: text displays of 64 x 64 coloured pixels (MapText) side by side: mapJavaTiles of them along the
     * box's short side, as many along the long side as fill it (a wide box gets a wide map), and the player arrow
     * as its own display a little in front, moved by its transformation (it glides).
     */
    private Component chartText(MenuDef.Element e, String values) {
        return ChartData.java(values, e.chartColumns, e.chartBars, e.chartUp, e.chartDown, Key.key(studio.chartFont));
    }

    /** One text line of the chart font, stretched to the element: a column is 4 px wide and 48 px high in it */
    private void chartPart(Anim a, MenuDef.Element e, double depth) {
        if (studio.chartFont.isEmpty()) return;
        String values = plugin.resolveText(player, e.chartSource);
        double px = e.w / (double) (e.chartColumns * ChartData.COLUMN_PX), py = e.h / (double) ChartData.HEIGHT_PX;
        // the text's middle lies 1 px left of the picture's; its base line is 3 px above the origin
        double ox = e.x + e.w / 2.0 - px, oy = e.y + (ChartData.HEIGHT_PX + 3 - plugin.offsetY()) * py;
        charts.put(e.id, spawnPart(a, ox, oy, depth, chartText(e, values), (float) (s * px / TEXT_PX), (float) (s * py / TEXT_PX), false).d);
        chartValues.put(e.id, values);
    }

    /** An add-on piece: one text with a line per row, stretched to the element */
    private void tilesPart(Anim a, MenuDef.Element e, double depth) {
        if (studio.tilesFont.isEmpty()) return;
        String values = plugin.resolveText(player, e.tilesSource);
        double px = e.w / (double) (e.tilesColumns * e.tilesCell), py = e.h / (double) (e.tilesRows * TilesData.ROW_PX);
        // as in chartPart: the middle lies 1 px left; the origin is the lower edge of the last line
        double ox = e.x + e.w / 2.0 - px, oy = e.y + (e.tilesRows * TilesData.ROW_PX - plugin.offsetY()) * py;
        charts.put(e.id, spawnPart(a, ox, oy, depth, TilesData.java(values, e, Key.key(studio.tilesFont)), (float) (s * px / TEXT_PX), (float) (s * py / TEXT_PX), false).d);
        chartValues.put(e.id, values);
    }

    private void mapPart(Anim a, MenuDef.Element e, double depth) {
        int t = mapTiles(e), tc = tileCells();
        int ntx = t, nty = t;
        if (!studio.mapFont.isEmpty() && !"circle".equalsIgnoreCase(e.mapShape)) {
            if (e.w >= e.h) ntx = Math.max(t, Math.min(8, (int) Math.round(e.w / (double) e.h * t)));
            else nty = Math.max(t, Math.min(8, (int) Math.round(e.h / (double) e.w * t)));
        }
        int gw = ntx * tc, gh = nty * tc;
        double p = Math.min(e.w / (double) gw, e.h / (double) gh);
        if (isBigMap(e) && !studio.mapFont.isEmpty() && !"circle".equalsIgnoreCase(e.mapShape) && plugin.hudMap().smoothWorldMap()) {
            MapView mv = new MapView(0, 0);
            mv.p = p;
            maps.put(e.id, mv);
            mv.big = new JavaWorldMap(this, plugin, player, e, a, mapFontKey != null ? mapFontKey : Key.key(studio.mapFont), p, javaStep(e), depth, gap,
                    menu.fullscreen && e.x <= 0 && e.y <= 0 && e.x + e.w >= menu.width && e.y + e.h >= menu.height);
            return;
        }
        double bx = e.x + (e.w - gw * p) / 2, by = e.y + (e.h - gh * p) / 2;
        MapView mv = new MapView(ntx, nty);
        mv.bx = bx; mv.by = by; mv.p = p;
        float k = (float) (s * p / TEXT_PX);
        for (int ty = 0; ty < nty; ty++) {
            for (int tx = 0; tx < ntx; tx++) {
                double tbx = bx + tx * tc * p, tby = by + ty * tc * p;
                mv.tiles[ty * ntx + tx] = spawnPart(a, tbx - (1 - tc / 2.0) * p, tby + (4 - plugin.offsetY()) * p, depth, Component.empty(), k, false);
            }
        }
        if (!studio.mapFont.isEmpty()) {
            mv.arrow = spawnPart(null, bx - (1 - MapText.ARROW_H / 2.0) * p, by + (4 - plugin.offsetY()) * p, depth + gap / 2, Component.empty(), k, false);
        }
        maps.put(e.id, mv);
        drawMap(e, true, true);
    }

    /* what JavaWorldMap needs of the page */

    boolean isClosed() { return closed; }

    Part mapDisplay(Anim a, double ox, double oy, double depth, double px) {
        return spawnPart(a, ox, oy, depth, Component.empty(), (float) (s * px / TEXT_PX), false);
    }

    void mapBox(Anim a, double x, double y, double w, double h, double depth, String color, double alpha) {
        spawnBoxQuad(a, x, y, w, h, depth, parseArgb(color, (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255)));
    }

    /** the name of a pin: one line, half size, its middle on (x, y) */
    Part mapName(Anim a, double x, double y, double depth) {
        double k = 0.5;
        return spawnPart(a, x - 0.5 * k, y + (6 - plugin.offsetY()) * k, depth, Component.empty(), (float) (s * k / TEXT_PX), true);
    }

    Component mapLabel(String text) { return styled(text, "#ffffff", false); }

    /** a display of the map goes to its dx / dy in {@code ticks} ticks, on top of the page's own motion */
    void glide(Anim a, Part part, int ticks) {
        if (!part.d.isValid()) return;
        part.d.setTransformationAnimated(transform(part, a.el, a.last != null ? a.last : elementState(a, 0), menuState, 0.0), 0, ticks);
    }

    /** the middle of the big map is over (x, z) now: texts with {map_...} follow */
    void mapMoved(World shown, int x, int z, int step, double shortCells) {
        if (closed || !plugin.hudMap().publish(player, shown, x, z, step, shortCells)) return;
        for (MenuDef.Element e : menu.elements) {
            if (e.type == MenuDef.Type.TEXT && e.text.contains("{map_")) {
                DisplayHandle t = texts.get(e.id);
                if (t != null) retext(e, t, plugin.resolveText(player, e.text));
            }
        }
    }

    private static boolean isBigMap(MenuDef.Element e) { return e.type == MenuDef.Type.MAP && "world".equalsIgnoreCase(e.mapMode); }

    private int[] mapView(MenuDef.Element e) { return mapViews.computeIfAbsent(e.id, k -> new int[]{0, 0, javaStep(e)}); }

    /** draws the map again: only the tiles whose pixels changed are sent, the arrow glides to the player */
    private void drawMap(MenuDef.Element e) { drawMap(e, false, true); }

    private void drawMap(MenuDef.Element e, boolean initialOpen, boolean force) {
        MapView mv = maps.get(e.id);
        if (mv == null) return;
        if (mv.big != null) { mv.big.refresh(); return; }
        int[] v = isBigMap(e) ? mapView(e) : new int[]{0, 0, javaStep(e)};
        if (studio.mapFont.isEmpty()) {
            Part part = mv.tiles[0];
            if (part.d.isValid()) part.d.setText(Skins.text(plugin.hudMap().javaPicture(player, e, v[0], v[1], v[2]), Key.key(studio.skinFont)));
            return;
        }
        int step = Math.max(1, v[2]);
        org.bukkit.Location loc = player.getLocation();
        int band = plugin.hudMap().band(player.getWorld(), loc.getY());
        long sig = player.getWorld().getUID().getMostSignificantBits();
        sig = sig * 31 + band;
        sig = sig * 31 + Math.floorDiv(loc.getBlockX(), step);
        sig = sig * 31 + Math.floorDiv(loc.getBlockZ(), step);
        sig = sig * 31 + HudMap.direction(loc.getYaw());
        sig = sig * 31 + v[0];
        sig = sig * 31 + v[1];
        sig = sig * 31 + step;
        sig = sig * 31 + plugin.hudMap().revision();
        if (!force && mv.drawn && sig == mv.lastSig) return;
        mv.lastSig = sig;

        Key font = mapFontKey != null ? mapFontKey : Key.key(studio.mapFont);
        int tc = tileCells(), gw = mv.tx * tc, gh = mv.ty * tc;
        HudMap.JavaPic pic = plugin.hudMap().javaMap(player, e, gw, gh, v[0], v[1], v[2], initialOpen ? 12 : 0);

        // Update the gliding player arrow immediately on the main thread (single tiny packet)
        Part ar = mv.arrow;
        if (ar != null && ar.d.isValid()) {
            int top = pic.pr() - MapText.ARROW_H / 2, left = pic.pc() - MapText.ARROW_H / 2;
            boolean show = pic.dir() >= 0 && top >= 0 && left >= 0 && top + MapText.ARROW_H <= gh && left + MapText.ARROW_H <= gw;
            int key = show ? (pic.dir() << 20) ^ (top << 10) ^ left : -1;
            if (key != mv.arrowKey) {
                PacketDisplays.beginBatch(player);
                try {
                    int oldDir = mv.arrowKey < 0 ? -1 : mv.arrowKey >>> 20;
                    if (!show) ar.d.setText(Component.empty());
                    else {
                        if (oldDir != pic.dir()) ar.d.setText(MapText.arrow(pic.dir(), font));
                        Transformation tf = new Transformation(new Vector3f((float) (left * mv.p * ar.sd), (float) (-top * mv.p * ar.sd), 0f),
                                new AxisAngle4f(), new Vector3f(ar.kx, ar.ky, ar.kz), new AxisAngle4f());
                        ar.d.setTransformationAnimated(tf, 0, mv.arrowKey < 0 ? 0 : 3);
                    }
                    mv.arrowKey = key;
                } finally {
                    PacketDisplays.endBatch(player);
                }
            }
        }

        // Offload heavy MapText Component construction off the main thread, while keeping all PacketDisplays
        // packet writes strictly on the player's entity thread (prevents cross-thread Netty/PacketEvents races).
        if (mv.tiles.length > 0 && PacketDisplays.isPacketDisplay(mv.tiles[0].d) && plugin.isEnabled()) {
            mv.pendingTiles.set(new PendingTileDraw(pic.g(), font, tc, mv.epoch));
            if (mv.tilesBusy.compareAndSet(false, true)) {
                org.bukkit.Bukkit.getAsyncScheduler().runNow(plugin, task -> drainMapTiles(mv));
            }
            return;
        }
        pushMapTiles(mv, pic.g(), font, tc);
    }

    private void drainMapTiles(MapView mv) {
        try {
            while (!closed && player.isOnline()) {
                PendingTileDraw job = mv.pendingTiles.getAndSet(null);
                if (job == null) break;
                if (job.epoch() != mv.epoch) continue;
                int n = mv.tx * mv.ty;
                int[] hashes = new int[n];
                Component[] comps = new Component[n];
                boolean any = false;
                int tc = job.tc();
                int[][] g = job.g();
                for (int ty = 0; ty < mv.ty; ty++) {
                    int r0 = ty * tc;
                    for (int tx = 0; tx < mv.tx; tx++) {
                        if (closed || job.epoch() != mv.epoch) break;
                        int c0 = tx * tc;
                        int hash = 1;
                        for (int r = 0; r < tc; r++) {
                            int[] row = g[r0 + r];
                            for (int c = 0; c < tc; c++) hash = 31 * hash + row[c0 + c];
                        }
                        int i = ty * mv.tx + tx;
                        hashes[i] = hash;
                        if (!mv.drawn || hash != mv.keys[i]) {
                            comps[i] = MapText.textTile(g, r0, c0, tc, job.font());
                            any = true;
                        }
                    }
                }
                if (any && !closed && job.epoch() == mv.epoch && plugin.isEnabled()) {
                    Sched.entity(plugin, player, () -> applyMapTiles(mv, job.epoch(), hashes, comps));
                }
            }
        } finally {
            mv.tilesBusy.set(false);
            if (!closed && player.isOnline() && mv.pendingTiles.get() != null && mv.tilesBusy.compareAndSet(false, true)) {
                org.bukkit.Bukkit.getAsyncScheduler().runNow(plugin, task -> drainMapTiles(mv));
            }
        }
    }

    private void applyMapTiles(MapView mv, int epoch, int[] hashes, Component[] comps) {
        if (closed || !player.isOnline() || epoch != mv.epoch) return;
        PacketDisplays.beginBatch(player);
        try {
            for (int i = 0; i < comps.length; i++) {
                Component c = comps[i];
                if (c == null) continue;
                Part part = mv.tiles[i];
                if (!part.d.isValid()) continue;
                mv.keys[i] = hashes[i];
                part.d.setText(c);
            }
            mv.drawn = true;
        } finally {
            PacketDisplays.endBatch(player);
        }
    }

    private void pushMapTiles(MapView mv, int[][] g, Key font, int tc) {
        if (closed || !player.isOnline()) return;
        PacketDisplays.beginBatch(player);
        try {
            for (int ty = 0; ty < mv.ty; ty++) {
                int r0 = ty * tc;
                for (int tx = 0; tx < mv.tx; tx++) {
                    if (closed || !player.isOnline()) return;
                    int c0 = tx * tc;
                    int hash = 1;
                    for (int r = 0; r < tc; r++) {
                        int[] row = g[r0 + r];
                        for (int c = 0; c < tc; c++) hash = 31 * hash + row[c0 + c];
                    }
                    int i = ty * mv.tx + tx;
                    Part part = mv.tiles[i];
                    if ((mv.drawn && hash == mv.keys[i]) || !part.d.isValid()) continue;
                    mv.keys[i] = hash;
                    part.d.setText(MapText.textTile(g, r0, c0, tc, font));
                }
            }
            mv.drawn = true;
        } finally {
            PacketDisplays.endBatch(player);
        }
    }

    private void redrawMap(MenuDef.Element e) { drawMap(e, false, true); }

    /** at most one map draw every 3 ticks while it is dragged */
    private void scheduleMapDraw(MenuDef.Element e) {
        MapView mv = maps.get(e.id);
        if (mv == null || mv.drawPending) return;
        mv.drawPending = true;
        Sched.entityLater(plugin, player, 3, () -> {
            mv.drawPending = false;
            if (!closed) drawMap(e, false, true);
        });
    }

    /** dragging the grabbed map: the land follows the mouse (dx, dy in GUI px) */
    private void mapPanBy(MenuDef.Element e, double dx, double dy) {
        MapView mv = maps.get(e.id);
        if (mv == null || mv.p <= 0) return;
        if (mv.big != null) {
            if (dx == 0 && dy == 0) return;
            mv.moved = true;
            mv.big.pan(dx, dy);
            return;
        }
        mv.fx += dx / mv.p;
        mv.fy += dy / mv.p;
        int ix = (int) mv.fx, iy = (int) mv.fy;
        if (ix == 0 && iy == 0) return;
        mv.fx -= ix;
        mv.fy -= iy;
        int[] v = mapView(e);
        v[0] = (int) clamp(v[0] + ix, -1_000_000, 1_000_000);
        v[1] = (int) clamp(v[1] + iy, -1_000_000, 1_000_000);
        mv.moved = true;
        scheduleMapDraw(e);
    }

    private MenuDef.Element mapById(String id) {
        if (id == null || !maps.containsKey(id)) return null;
        for (MenuDef.Element e : menu.elements) if (e.id.equals(id)) return e;
        return null;
    }

    /** The big map under the cursor (Java), or null */
    private MenuDef.Element bigMapAt(double px, double py) {
        for (int i = menu.elements.size() - 1; i >= 0; i--) {
            MenuDef.Element e = menu.elements.get(i);
            if (hiddenElems.contains(e.id)) continue;
            if (isBigMap(e) && maps.containsKey(e.id) && containsEffective(e, px, py)) return e;
            // what lies on the map (a list, a panel, a button) keeps the wheel and the click for itself
            if ((e.type == MenuDef.Type.SCROLL_AREA || e.type == MenuDef.Type.IMAGE || e.type == MenuDef.Type.BUTTON) && containsEffective(e, px, py)) return null;
        }
        return null;
    }

    /** An older export (no map font): a click on the big map makes the clicked cell the middle of the view */
    private void panMapTo(MenuDef.Element e, double px, double py) {
        int g = tileCells();
        double k = Math.min(e.w / (double) g, e.h / (double) g);
        double bx = e.x + (e.w - g * k) / 2, by = e.y + (e.h - g * k) / 2;
        int col = (int) Math.floor((px - bx) / k), row = (int) Math.floor((py - by) / k);
        if (col < 0 || row < 0 || col >= g || row >= g) return;
        int[] v = mapView(e);
        v[0] = (int) clamp(v[0] + col - g / 2, -100000, 100000);
        v[1] = (int) clamp(v[1] + row - g / 2, -100000, 100000);
        redrawMap(e);
    }

    /** a map:<what> button on Java: every big map of the page moves (a quarter of its width per press) */
    void mapAction(String what) {
        plugin.hudMap().toggleLayer(player, what);
        for (MenuDef.Element e : menu.elements) {
            if (!isBigMap(e) || !maps.containsKey(e.id)) continue;
            MapView mv = maps.get(e.id);
            if (mv.big != null) { mv.big.action(what); continue; }
            HudMap.mapAction(mapView(e), what, Math.max(1, mv.tx * tileCells() / 4));
            drawMap(e);
        }
    }

    /** The wheel on the big map: more or fewer blocks per cell, the same place stays in the middle */
    private void zoomMap(MenuDef.Element e, int dir) {
        MapView mv = maps.get(e.id);
        if (mv != null && mv.big != null) { mv.big.zoom(dir, cx, cy); return; }
        int[] v = mapView(e);
        int at = 0;
        for (int i = 0; i < MAP_ZOOMS.length; i++) if (MAP_ZOOMS[i] <= v[2]) at = i;
        int next = MAP_ZOOMS[(int) clamp(at + (dir > 0 ? 1 : -1), 0, MAP_ZOOMS.length - 1)];
        if (next == v[2]) return;
        v[0] = (int) Math.round(v[0] * (double) v[2] / next);
        v[1] = (int) Math.round(v[1] * (double) v[2] / next);
        v[2] = next;
        redrawMap(e);
    }

    private static MenuDef.Element elementById(MenuDef m, String id) {
        for (MenuDef.Element e : m.elements) if (e.id.equals(id)) return e;
        throw new IllegalStateException(id);
    }

    /** Yaw that makes a display / model face the camera (same as the text displays) */
    private float facingYaw() { return plugin.flipFacing() ? yaw0 : yaw0 + 180f; }

    /** The game has no player smaller than 1/16; very close to a wall the flat picture is shown instead */
    private boolean modelFits(MenuDef.Element e) {
        return near >= 1 || Math.min(e.w * s / ModelPart.MODEL_W, e.h * s / ModelPart.MODEL_H) * 0.8 >= 0.0625;
    }

    /**
     * Player Model as a real 3D player (see {@link ModelPart}): fitted in the element's box,
     * feet on its bottom, a little in front of the menu so the background never cuts it.
     */
    private void model3d(MenuDef.Element e, double depth, boolean showNow) {
        double k0 = Math.min(e.w * s / ModelPart.MODEL_W, e.h * s / ModelPart.MODEL_H);
        double modelDepth = depth + gap + 0.16 * k0;
        double sd = sAt(modelDepth);
        double k = Math.min(e.w * sd / ModelPart.MODEL_W, e.h * sd / ModelPart.MODEL_H);
        double bottom = e.y + (e.h + ModelPart.MODEL_H * k / sd) / 2.0;
        Vector feet = world(e.x + e.w / 2.0, bottom, modelDepth);
        float yaw = facingYaw() + (float) e.angle;
        Location feetLoc = new Location(world, feet.getX(), feet.getY(), feet.getZ());
        ModelPart mp = new ModelPart(plugin, player, world, feetLoc, k, yaw,
                skinName(e), isViewer(e), e.outfit, e.crouch, showNow);
        DisplayHandle vh = DisplayHandle.wrapEntity(plugin, player, mp.handle());
        menuVisuals.add(vh);
        if (!showNow) deferredVisuals.add(vh);
        models.put(e.id, mp);
        dragYaw.put(e.id, yaw);
        if (plugin.light3dModels()) {
            placeFakeLight(feetLoc);
            placeFakeLight(feetLoc.clone().add(0, 0.5 * ModelPart.MODEL_H * k, 0));
        }
    }

    private void placeFakeLight(Location loc) {
        int bx = loc.getBlockX(), by = loc.getBlockY(), bz = loc.getBlockZ();
        String key = bx + "," + by + "," + bz;
        if (!fakeLightKeys.add(key)) return;
        Block block = world.getBlockAt(bx, by, bz);
        if (!block.getType().isAir()) return;
        BlockData light = Material.LIGHT.createBlockData(d -> ((Levelled) d).setLevel(15));
        Location bLoc = new Location(world, bx, by, bz);
        player.sendBlockChange(bLoc, light);
        fakeLights.add(bLoc);
    }

    private void restoreFakeLights() {
        if (fakeLights.isEmpty()) return;
        if (player.isOnline()) {
            for (Location loc : fakeLights) {
                player.sendBlockChange(loc, loc.getBlock().getBlockData());
            }
        }
        fakeLights.clear();
        fakeLightKeys.clear();
    }

    /**
     * Item element: the real item (ItemDisplay). Flat = drawn like in the inventory and pressed
     * flat so it stays in front of the menu; 3D = the item model, brought forward by its depth.
     */
    private void itemPart(Anim a, MenuDef.Element e, double depth, boolean showNow) {
        ItemStack dyn = plugin.dynamicItem(player, e.id);
        ItemStack stack = dyn != null ? dyn : Items.resolve(plugin, player, e.item, e.glint);
        double baseDepth = depth + gap / 2;
        double dEff = baseDepth + (e.item3d ? Math.min(e.w, e.h) * sAt(baseDepth) * 0.5 : 0);
        double sd = sAt(dEff);
        float k = (float) (Math.min(e.w, e.h) * sd);
        float kz = e.item3d ? k : k * 0.05f;
        double ox = e.x + e.w / 2.0;
        double oy = e.y + e.h / 2.0;
        Part part = new Part(null, ox, oy, k, k, kz, sd, true, null);
        Transformation tf;
        if (a != null) {
            double[] es = elementState(a, 0);
            tf = transform(part, a.el, es, menuState, 0.0);
            if (a.last == null) a.last = es;
        } else {
            tf = new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(k, k, kz), new AxisAngle4f());
        }
        Vector pos = world(ox, oy, dEff);
        float yaw = facingYaw() + (plugin.itemFlip() ? 0f : 180f);
        DisplayHandle d = PacketDisplays.spawnItem(
                plugin, player, new Location(world, pos.getX(), pos.getY(), pos.getZ(), yaw, 0f),
                stack,
                e.item3d ? ItemDisplay.ItemDisplayTransform.NONE : ItemDisplay.ItemDisplayTransform.GUI,
                tf,
                0, showNow);
        Part real = new Part(d, ox, oy, k, k, kz, sd, true, null);
        if (!showNow) deferredVisuals.add(d);
        menuVisuals.add(d);
        items.put(e.id, d);
        if (a != null) a.parts.add(real);
    }

    private void customModelPart(MenuDef.Element e, double depth, boolean showNow) {
        String resolvedId = plugin.resolveText(player, e.modelId);
        double worldScale = Math.max(0.12 * near, Math.min(e.w, e.h) * sAt(depth + gap) * 0.55 * e.scale3d);
        Vector feet = world(e.x + e.w / 2.0, e.y + e.h * 0.85, depth + gap);
        float yaw = facingYaw() + (float) e.angle;
        CustomModelPart cmp = CustomModelPart.spawn(plugin, player, new Location(world, feet.getX(), feet.getY(), feet.getZ(), yaw, 0f), e, resolvedId, worldScale, showNow);
        if (cmp == null) return;
        DisplayHandle vh = DisplayHandle.wrapEntity(plugin, player, cmp.host);
        if (!showNow) deferredVisuals.add(vh);
        menuVisuals.add(vh);
        customModels.put(e.id, cmp);
        if (plugin.light3dModels()) {
            placeFakeLight(cmp.host.getLocation());
        }
    }

    /** What an input box shows: its value, or the hint while it is empty */
    private String inputText(MenuDef.Element e) {
        String now = plugin.getSessionVar(player.getUniqueId(), e.varName, e.defaultValue);
        if ((now == null || now.isEmpty()) && e.placeholder != null && !e.placeholder.isBlank()) return "&7" + e.placeholder + " ✎";
        return (e.prefix != null ? e.prefix : "") + (now == null ? "" : now) + (e.suffix != null ? e.suffix : "") + " &7✎";
    }

    private void inputPart(Anim a, MenuDef.Element e, double depth) {
        Color bgCol = parseArgb(e.bgColor, 220);
        Color brCol = parseArgb(e.borderColor, 240);
        // Box fill (using stretched space background quad 5x11 px)
        double sd = sAt(depth);
        double boxW = Math.max(2, e.w) * sd;
        double boxH = Math.max(2, e.h) * sd;
        float sx = (float) (boxW / (5 * TEXT_PX)), sy = (float) (boxH / (11 * TEXT_PX));
        Vector origin = world(e.x + e.w / 2.0, e.y + e.h / 2.0, depth)
                .subtract(r.clone().multiply(0.5 * TEXT_PX * sx))
                .subtract(u.clone().multiply(5.5 * TEXT_PX * sy));
        DisplayHandle box = PacketDisplays.spawnText(
                plugin, player, toLocation(origin), Component.text(" "),
                new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sx, sy, 1f), new AxisAngle4f()),
                (byte) -1, bgCol, false, TextDisplay.TextAlignment.CENTER, 200, 0, true);
        menuVisuals.add(box);

        // Bottom accent bar
        double sdBar = sAt(depth + gap * 0.25);
        float barSx = (float) ((Math.max(2, e.w) * sdBar) / (5 * TEXT_PX));
        float barH = (float) ((1.5 * sdBar) / (11 * TEXT_PX));
        Vector barOrigin = world(e.x + e.w / 2.0, e.y + e.h - 0.75, depth + gap * 0.25)
                .subtract(r.clone().multiply(0.5 * TEXT_PX * barSx))
                .subtract(u.clone().multiply(5.5 * TEXT_PX * barH));
        DisplayHandle bar = PacketDisplays.spawnText(
                plugin, player, toLocation(barOrigin), Component.text(" "),
                new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(barSx, barH, 1f), new AxisAngle4f()),
                (byte) -1, brCol, false, TextDisplay.TextAlignment.CENTER, 200, 0, true);
        menuVisuals.add(bar);

        inputDepths.put(e.id, depth + gap / 2);
        inputLabels.put(e.id, text(a, plugin.resolveText(player, inputText(e)), e.textColor, e.scale, e.shadow, e.align, e.x + INPUT_PAD, e.y, e.w - 2 * INPUT_PAD, e.h, depth + gap / 2, false));
        if (plugin.typing() != null && plugin.typing().view(player, e) != null) drawInput(e);
    }

    /** Room left and right of what stands in a field (GUI px) */
    private static final int INPUT_PAD = 4;
    private final Map<String, Double> inputDepths = new HashMap<>();

    /**
     * What stands in the field, or what is being typed. A text display is drawn around its middle: a text that starts at
     * the left edge has to be moved when it gets longer.
     */
    void drawInput(MenuDef.Element e) {
        DisplayHandle d = inputLabels.get(e.id);
        Double depth = inputDepths.get(e.id);
        if (closed || d == null || depth == null || !d.isValid()) return;
        double k = Math.max(0.1, e.scale), width;
        Component c;
        JavaTyping.View v = plugin.typing() == null ? null : plugin.typing().view(player, e);
        if (v == null) {
            String s = plugin.resolveText(player, inputText(e));
            c = Texts.component(s, e.textColor);
            width = Fonts.width(s);
        } else {
            net.kyori.adventure.text.format.TextColor ink = net.kyori.adventure.text.format.TextColor.fromHexString(e.textColor == null ? "" : e.textColor);
            net.kyori.adventure.text.format.TextColor back = net.kyori.adventure.text.format.TextColor.fromHexString(e.bgColor == null ? "" : e.bgColor);
            if (ink == null) ink = NamedTextColor.WHITE;
            // the end of a long text stays in sight
            String s = v.text();
            double room = Math.max(12, (e.w - 2 * INPUT_PAD) / k - 6);
            while (s.length() > 1 && TextWidth.measure(s, false) > room) s = s.substring(1);
            // the caret is always there, so the text does not jump when it blinks
            c = Component.text(s, v.hint() ? NamedTextColor.YELLOW : ink)
                    .append(Component.text("_", v.caret() ? ink : back == null ? NamedTextColor.BLACK : back)).shadowColor(net.kyori.adventure.text.format.ShadowColor.none());
            width = TextWidth.measure(s, false) + 5;
        }
        double x = e.x + INPUT_PAD, w = e.w - 2 * INPUT_PAD, px = width * k;
        double centreX = switch (e.align == null ? "center" : e.align) {
            case "left" -> x + px / 2.0;
            case "right" -> x + w - px / 2.0;
            default -> x + w / 2.0;
        };
        PacketDisplays.beginBatch(player);
        try {
            d.setText(c);
            // a scrolled field is moved by its list
            if (e.scrollGroup.isEmpty()) {
                Location l = toLocation(world(centreX - 0.5 * k, e.y + e.h / 2.0 + (6 - plugin.offsetY()) * k, depth));
                d.teleport(l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
            }
        } finally {
            PacketDisplays.endBatch(player);
        }
    }

    private void scrollAreaPart(MenuDef.Element e, double depth) {
        if (e.bgColor == null || e.bgColor.isBlank() || e.bgAlpha == 0) return;
        Color bgCol = parseArgb(e.bgColor, 85);
        double sd = sAt(depth);
        double boxW = Math.max(2, e.w) * sd, boxH = Math.max(2, e.h) * sd;
        float sx = (float) (boxW / (5 * TEXT_PX)), sy = (float) (boxH / (11 * TEXT_PX));
        Vector origin = world(e.x + e.w / 2.0, e.y + e.h / 2.0, depth)
                .subtract(r.clone().multiply(0.5 * TEXT_PX * sx))
                .subtract(u.clone().multiply(5.5 * TEXT_PX * sy));
        DisplayHandle box = PacketDisplays.spawnText(
                plugin, player, toLocation(origin), Component.text(" "),
                new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sx, sy, 1f), new AxisAngle4f()),
                (byte) -1, bgCol, false, TextDisplay.TextAlignment.CENTER, 200, 0, true);
        menuVisuals.add(box);
    }

    double guiScale() { return s; }
    /** Below 1 when the menu was moved closer (and made smaller) because of blocks around the player */
    double nearScale() { return near; }
    double guiScaleAt(double depth) { return sAt(depth); }
    private double depthFactor(double depth) { return Math.max(0.15, (menuDist - depth) / menuDist); }
    private double sAt(double depth) { return s * depthFactor(depth); }
    Vector worldCenter(double px, double py, double depth) { return world(px, py, depth); }
    Vector rightVec() { return r.clone(); }
    Vector upVec() { return u.clone(); }
    Location facingLoc(Vector v) { return toLocation(v); }
    Location itemFacingLoc(Vector v) {
        float yaw = facingYaw() + (plugin.itemFlip() ? 0f : 180f);
        return new Location(world, v.getX(), v.getY(), v.getZ(), yaw, 0f);
    }

    void spinRoulette(String id) {
        if (closed || roulettes.isEmpty()) return;
        RoulettePart rp = id != null && !id.isBlank() ? roulettes.get(id.trim()) : null;
        if (rp == null) rp = roulettes.values().iterator().next();
        if (rp != null) rp.startSpin();
    }

    void scrollByAction(String arg) {
        if (closed || arg == null || arg.isBlank()) return;
        String[] parts = arg.trim().split(":");
        MenuDef.Element area = null;
        double dx = 0, dy = 0;
        if (parts.length >= 3) {
            area = findScrollArea(parts[0].trim());
            dx = parseDouble(parts[1], 0);
            dy = parseDouble(parts[2], 0);
        } else if (parts.length == 2) {
            area = findScrollArea(parts[0].trim());
            if (area != null) {
                if ("reset".equalsIgnoreCase(parts[1].trim())) {
                    scrollOffsets.put(area.id, new double[]{0, 0});
                    applyScroll(area);
                    updateHover();
                    return;
                }
                dy = parseDouble(parts[1], 0);
            } else {
                area = findScrollArea("");
                dx = parseDouble(parts[0], 0);
                dy = parseDouble(parts[1], 0);
            }
        } else {
            area = findScrollArea("");
            dy = parseDouble(parts[0], 0);
        }
        if (area != null) {
            panAreaBy(area, dx, dy);
            updateHover();
        }
    }

    private static double parseDouble(String sVal, double def) {
        try { return Double.parseDouble(sVal.trim()); }
        catch (NumberFormatException ex) { return def; }
    }

    private MenuDef.Element findScrollArea(String id) {
        if (menu == null) return null;
        for (MenuDef.Element el : menu.elements) {
            if (el.type == MenuDef.Type.SCROLL_AREA && (id.isEmpty() || el.id.equals(id))) return el;
        }
        return null;
    }

    private MenuDef.Element scrollAreaOf(MenuDef m, MenuDef.Element e) {
        if (m == null || e == null || e.scrollGroup == null || e.scrollGroup.isEmpty()) return null;
        for (MenuDef.Element el : m.elements) {
            if (el.type == MenuDef.Type.SCROLL_AREA && e.scrollGroup.equals(el.id)) return el;
        }
        return null;
    }

    private void panAreaBy(MenuDef.Element area, double dx, double dy) {
        double maxSx = "vertical".equals(area.scrollMode) ? 0 : Math.max(0, area.contentW - area.w);
        double maxSy = "horizontal".equals(area.scrollMode) ? 0 : Math.max(0, area.contentH - area.h);
        double[] off = scrollOffsets.computeIfAbsent(area.id, k -> new double[]{0, 0});
        double nx = clamp(off[0] + dx, 0, maxSx);
        double ny = clamp(off[1] + dy, 0, maxSy);
        if (nx != off[0] || ny != off[1]) {
            off[0] = nx;
            off[1] = ny;
            applyScroll(area);
            rebuildFastHover();
        }
    }

    private void applyAllScrolls() {
        if (menu == null || scrollNodes.isEmpty()) return;
        for (MenuDef.Element el : menu.elements) {
            if (el.type == MenuDef.Type.SCROLL_AREA) applyScroll(el);
        }
    }

    private void applyScroll(MenuDef.Element area) {
        double[] off = scrollOffsets.getOrDefault(area.id, new double[]{0, 0});
        PacketDisplays.beginBatch(player);
        try {
            for (ScrollNode n : scrollNodes) {
                if (!area.id.equals(n.area.id) || !n.visual.isValid()) continue;
                if (!inArea(n, off)) {
                    n.visual.hide();
                    continue;
                }
                Vector p = world(n.ox - off[0], n.oy - off[1], n.depth);
                n.visual.teleport(p.getX(), p.getY(), p.getZ(), n.yaw, n.pitch);
                if (visualsShown || !deferredVisuals.contains(n.visual)) {
                    n.visual.show();
                }
            }
        } finally {
            PacketDisplays.endBatch(player);
        }
    }

    private static boolean inArea(ScrollNode n, double[] off) {
        MenuDef.Element area = n.area;
        double cxEl = n.midX - off[0], cyEl = n.midY - off[1];
        return cxEl >= area.x && cxEl <= area.x + area.w && cyEl >= area.y && cyEl <= area.y + area.h;
    }

    private boolean isClippedOut(DisplayHandle ent) {
        for (ScrollNode n : scrollNodes) {
            if (n.visual == ent) {
                double[] off = scrollOffsets.getOrDefault(n.area.id, new double[]{0, 0});
                return !inArea(n, off);
            }
        }
        return false;
    }

    private boolean containsEffective(MenuDef.Element e, double px, double py) {
        MenuDef.Element area = scrollAreaOf(menu, e);
        double qx = px, qy = py;
        if (area != null) {
            if (!area.contains(px, py)) return false;
            double[] off = scrollOffsets.getOrDefault(area.id, new double[]{0, 0});
            qx += off[0];
            qy += off[1];
        }
        String fanKey = !e.parent.isEmpty() && fanStates.containsKey(e.parent) ? e.parent : e.id;
        FanState fs = fanStates.get(fanKey);
        if (fs != null && fs.initialized) {
            Anim fa = animById.get(fanKey);
            double baseRot = (fa != null ? fa.el.rotation : e.rotation);
            return e.containsAt(qx, qy, fs.curDx, fs.curDy, baseRot + fs.curDRot);
        }
        return e.contains(qx, qy);
    }

    private MenuDef.Element hoveredButtonAt(double px, double py) {
        for (int i = menu.elements.size() - 1; i >= 0; i--) {
            MenuDef.Element e = menu.elements.get(i);
            if (hiddenElems.contains(e.id)) continue;
            if ((e.type == MenuDef.Type.BUTTON || e.type == MenuDef.Type.INPUT) && containsEffective(e, px, py)) return e;
        }
        return null;
    }

    private MenuDef.Element hoveredTooltipAt(double px, double py) {
        for (int i = menu.elements.size() - 1; i >= 0; i--) {
            MenuDef.Element e = menu.elements.get(i);
            if (hiddenElems.contains(e.id)) continue;
            if (!e.tooltip.isBlank() && containsEffective(e, px, py)) return e;
        }
        return null;
    }

    private void flushPan() {
        if (closed || panPending.isEmpty()) return;
        for (var en : panPending.entrySet()) {
            double[] delta = panPending.remove(en.getKey());
            if (delta == null) continue;
            MenuDef.Element area = findScrollArea(en.getKey());
            if (area != null) panAreaBy(area, delta[0], delta[1]);
            else {
                MenuDef.Element map = mapById(en.getKey());
                if (map != null) mapPanBy(map, delta[0], delta[1]);
            }
        }
        updateHover();
    }

    private static Color parseArgb(String hex, int alpha) {
        try {
            int rgb = Integer.parseInt(String.valueOf(hex).replace("#", "").trim(), 16);
            return Color.fromARGB(alpha, (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255);
        } catch (NumberFormatException ex) {
            return Color.fromARGB(alpha, 22, 27, 38);
        }
    }

    /** Every tick while something turns: spinning models / items, heads following the cursor */
    private void turn() {
        if (closed) return;
        long t = turnTick++;
        String g = grabbed;
        for (Map.Entry<String, ModelPart> en : models.entrySet()) {
            String id = en.getKey();
            MenuDef.Element e = elementById(menu, id);
            ModelPart mp = en.getValue();
            if (id.equals(g) || "drag".equals(e.turn) || "none".equals(e.turn)) {
                Float y = dragYaw.get(id);
                if (y != null && !y.equals(dragShown.get(id))) {
                    dragShown.put(id, y);
                    mp.look(y, y, 0f);
                }
            } else if ("spin".equals(e.turn)) {
                float base = dragYaw.getOrDefault(id, mp.baseYaw);
                float yaw = base + (float) (e.spinSpeed * t / 20.0);
                mp.look(yaw, yaw, 0f);
            } else if ("mouse".equals(e.turn) && t % 2 == 0) {
                float base = dragYaw.getOrDefault(id, mp.baseYaw);
                // the whole player turns as the cursor moves left / right over the menu: side to side = a full turn (360°)
                double rel = cx < 0 ? 0 : clamp((cx - (e.x + e.w / 2.0)) / Math.max(1, menu.width / 2.0), -1, 1);
                float yaw = base - (float) (rel * 180);   // the front follows the cursor's side
                mp.look(yaw, yaw, 0f);
            } else if ("cursor".equals(e.turn) && t % 2 == 0) {
                float base = dragYaw.getOrDefault(id, mp.baseYaw);
                Location eye = mp.entity.getEyeLocation();
                Vector target = world(cx, cy, 0);
                Vector dir = target.subtract(eye.toVector());
                double horiz = Math.hypot(dir.getX(), dir.getZ());
                float headYaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
                float pitch = (float) -Math.toDegrees(Math.atan2(dir.getY(), Math.max(1e-6, horiz)));
                float rel = wrap(headYaw - base);
                headYaw = base + (float) clamp(rel, -60, 60);
                mp.look(base, headYaw, (float) clamp(pitch, -50, 50));
            }
        }
        if (t % 2 == 0) {
            PacketDisplays.beginBatch(player);
            try {
                for (Map.Entry<String, DisplayHandle> en : items.entrySet()) {
                    MenuDef.Element e = elementById(menu, en.getKey());
                    DisplayHandle d = en.getValue();
                    if (!e.spin || !d.isValid()) continue;
                    Transformation old = d.getTransformation();
                    float ang = (float) Math.toRadians((t * 6) % 360);   // 60° a second
                    d.setTransformationAnimated(
                            new Transformation(old.getTranslation(), new AxisAngle4f(ang, 0, 1, 0), old.getScale(), new AxisAngle4f()),
                            0, 2);
                }
            } finally {
                PacketDisplays.endBatch(player);
            }
            for (Map.Entry<String, CustomModelPart> en : customModels.entrySet()) {
                MenuDef.Element e = elementById(menu, en.getKey());
                CustomModelPart cmp = en.getValue();
                if (!e.spin) continue;
                float yaw = cmp.baseYaw + (float) (e.spinSpeed * t / 20.0);
                cmp.look(yaw);
            }
        }
    }

    /** Loads the skin of {@code name} and puts it on the element's display when it arrives */
    private void showSkin(MenuDef.Element e, String name) {
        skinNames.put(e.id, name);
        Skins.load(plugin, name, skin -> Sched.entity(plugin, player, () -> {
            if (closed) return;
            Part part = skinParts.get(e.id);
            if (part == null || !part.d.isValid() || !name.equals(skinNames.get(e.id))) return;
            part.d.setText(Skins.text(skinPixels(e, skin), Key.key(studio.skinFont)));
        }));
    }

    /** World position of a point of the menu (GUI px from its top-left), {@code depth} blocks towards the camera (perspective-compensated) */
    private Vector world(double px, double py, double depth) {
        double sd = sAt(depth);
        return center.clone()
                .add(r.clone().multiply((px - menu.width / 2.0) * sd))
                .add(u.clone().multiply((menu.height / 2.0 - py) * sd))
                .subtract(f.clone().multiply(depth));
    }

    /** Entity origin that puts the centre of a w×h glyph (ascent a) at the given GUI point */
    private Vector glyphOrigin(double centreX, double centreY, int h, int ascent, double depth) {
        double sd = sAt(depth);
        double up = 3 + ascent - h / 2.0 - plugin.offsetY();
        return world(centreX, centreY, depth)
                .subtract(r.clone().multiply(0.5 * sd))
                .subtract(u.clone().multiply(up * sd));
    }

    /**
     * The last button of a page, once it came forward, was in front of a cursor that only stood a few layers above the
     * page. 3D things reach further: see where each of them ends.
     */
    private double cursorDepthOf(MenuDef m) {
        double top = m.elements.size() * gap, front = top + HOVER_LIFT * near;
        for (MenuDef.Element e : m.elements) {
            double reach = e.type == MenuDef.Type.ITEM && e.item3d ? Math.min(e.w, e.h)
                    : e.type == MenuDef.Type.CUSTOM_MODEL ? Math.min(e.w, e.h) * 0.6
                    : e.type == MenuDef.Type.PLAYER_MODEL && e.java3d ? e.h * 0.2 : 0;
            if (reach > 0) front = Math.max(front, top + reach * s);
        }
        // never so close to the eye that the client stops drawing it
        return Math.max(top, Math.min(front, menuDist - NEAR_CLIP - 4 * gap)) + 3 * gap;
    }

    private Vector cursorOrigin() {
        return cursorOriginAt(cx, cy);
    }

    private Vector cursorOriginAt(double x, double y) {
        if (studio.cursorGlyph == null) {
            return world(x + 3.0, y + 5.0, cursorDepth);
        }
        double gx = x - studio.hotX + studio.cursorW / 2.0;
        double gy = y - studio.hotY + studio.cursorH / 2.0;
        return glyphOrigin(gx, gy, studio.cursorH, studio.cursorAscent, cursorDepth);
    }

    /** Zero-RP box background + optional 4 border strips for IMAGE / BUTTON elements */
    private void boxParts(Anim a, MenuDef.Element e, double depth) {
        int baseAlpha = (int) Math.round(e.boxBgAlpha * 255);
        Color fillCol = parseArgb(e.boxBgColor, baseAlpha);
        spawnBoxQuad(a, e.x, e.y, e.w, e.h, depth, fillCol);
        if (!e.boxBorderColor.isEmpty()) {
            Color brCol = parseArgb(e.boxBorderColor, Math.max(baseAlpha, 235));
            double bw = e.boxBorderWidth;
            double bd = depth + gap * 0.25;
            List<Part> borders = new ArrayList<>(4);
            borders.add(spawnBoxQuad(a, e.x, e.y, e.w, bw, bd, brCol));
            borders.add(spawnBoxQuad(a, e.x, e.y + e.h - bw, e.w, bw, bd, brCol));
            borders.add(spawnBoxQuad(a, e.x, e.y + bw, bw, Math.max(1.0, e.h - 2 * bw), bd, brCol));
            borders.add(spawnBoxQuad(a, e.x + e.w - bw, e.y + bw, bw, Math.max(1.0, e.h - 2 * bw), bd, brCol));
            boxBorders.put(e.id, borders);
        }
    }

    private Part spawnBoxQuad(Anim a, double bx, double by, double bw, double bh, double depth, Color col) {
        double sd = sAt(depth);
        double boxW = Math.max(0.5, bw) * sd;
        double boxH = Math.max(0.5, bh) * sd;
        float sx = (float) (boxW / (5 * TEXT_PX));
        float sy = (float) (boxH / (11 * TEXT_PX));
        double cxBox = bx + bw / 2.0, cyBox = by + bh / 2.0;
        double ox = cxBox - 0.5 * TEXT_PX * sx / sd;
        double oy = cyBox + 5.5 * TEXT_PX * sy / sd;
        Part part = new Part(null, ox, oy, sx, sy, 1f, sd, false, col);
        Transformation tf;
        double af = 1.0;
        if (a != null) {
            double[] es = elementState(a, 0);
            tf = transform(part, a.el, es, menuState, 0.0);
            af = Math.max(0.0, Math.min(1.0, es[Motion.ALPHA] * menuState[Motion.ALPHA] / 10000.0));
            if (a.last == null) a.last = es;
        } else {
            tf = new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sx, sy, 1f), new AxisAngle4f());
        }
        Color initial = withAlpha(col, af);
        DisplayHandle box = PacketDisplays.spawnText(
                plugin, player, toLocation(world(ox, oy, depth)), Component.text(" "),
                tf, (byte) -1, initial, false, TextDisplay.TextAlignment.CENTER, 200, 0, true);
        Part real = new Part(box, ox, oy, sx, sy, 1f, sd, false, col);
        real.bgAlphaSent = initial.getAlpha();
        real.lastAlphaPct = (int) Math.round(af * 100.0);
        menuVisuals.add(box);
        if (a != null) a.parts.add(real);
        return real;
    }

    /** One TextDisplay per tile of the picture at x, y */
    private List<DisplayHandle> picture(Anim a, MenuDef.Element owner, List<MenuDef.Tile> tiles, int x, int y, double depth) {
        List<DisplayHandle> out = new ArrayList<>(tiles.size());
        for (MenuDef.Tile t : tiles) {
            // entity origin (GUI px) that puts the glyph's centre on the tile's centre
            double ox = x + t.x() + t.w() / 2.0 - 0.5;
            double oy = y + t.y() + t.h() / 2.0 + (3 + t.ascent() - t.h() / 2.0 - plugin.offsetY());
            Part part = spawnPart(a, ox, oy, depth, glyphComponent(t.glyph()), (float) (s / TEXT_PX), false);
            if (a != null && a.el == owner) a.picture.add(part);
            out.add(part.d);
        }
        return out;
    }

    /** Spawns one display of an element, already in the element's first animation state */
    private Part spawnPart(Anim a, double ox, double oy, double depth, Component text, float k, boolean shadow) {
        return spawnPart(a, ox, oy, depth, text, k, k, shadow);
    }

    private Part spawnPart(Anim a, double ox, double oy, double depth, Component text, float k, float ky, boolean shadow) {
        double sd = sAt(depth);
        float kd = (float) (k * depthFactor(depth)), kyd = (float) (ky * depthFactor(depth));
        Part part = new Part(null, ox, oy, kd, kyd, kd, sd, false, null);
        Transformation tf;
        int op = 255;
        if (a != null) {
            double[] es = elementState(a, 0);
            tf = transform(part, a.el, es, menuState, 0.0);
            op = opacity(es, menuState);
            if (a.last == null) a.last = es;
        } else {
            tf = new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(kd, kyd, kd), new AxisAngle4f());
        }
        Part real = new Part(spawnText(world(ox, oy, depth), text, tf, (byte) op, shadow), ox, oy, kd, kyd, kd, sd, false, null);
        real.opacity = op;
        menuVisuals.add(real.d);
        if (a != null) a.parts.add(real);
        return real;
    }

    /** Pictures, texts, items and heads that lie on a button: element id -> button ids (twins in one place: only one of them is shown) */
    private final Map<String, List<String>> riders = new HashMap<>();
    private static final Set<MenuDef.Type> RIDES = java.util.EnumSet.of(MenuDef.Type.IMAGE, MenuDef.Type.TEXT, MenuDef.Type.ITEM, MenuDef.Type.PLAYER_HEAD);

    /**
     * A button under the cursor grows and comes forward. What was put on top of it (a title, an icon) has to come along,
     * or the button covers it.
     */
    private void findRiders(MenuDef m) {
        riders.clear();
        for (int i = 0; i < m.elements.size(); i++) {
            MenuDef.Element e = m.elements.get(i);
            if (!RIDES.contains(e.type) || !e.parent.isEmpty() || !e.fanGroup.isEmpty() || e.animated()) continue;
            double mx = e.x + e.w / 2.0, my = e.y + e.h / 2.0;
            for (int k = i - 1; k >= 0; k--) {
                MenuDef.Element b = m.elements.get(k);
                if (b.type != MenuDef.Type.BUTTON || b.hover == null && b.press == null || !b.scrollGroup.equals(e.scrollGroup)) continue;
                // a text's box may be wider than its words: only its start and its height count
                boolean on = e.type == MenuDef.Type.TEXT && "left".equals(e.align) ? b.contains(e.x + 1, my) : b.contains(mx, my) && e.w <= b.w * 1.3 && e.h <= b.h * 1.3;
                if (!on) continue;
                List<String> twins = new ArrayList<>();
                for (int q = k; q >= 0; q--) {
                    MenuDef.Element o = m.elements.get(q);
                    if (o.type == MenuDef.Type.BUTTON && o.x == b.x && o.y == b.y && o.w == b.w && o.h == b.h && o.scrollGroup.equals(b.scrollGroup)) twins.add(o.id);
                }
                riders.put(e.id, twins);
                break;
            }
        }
    }

    private Component styled(String content, String color, boolean big) {
        Component c = Texts.component(content, color);
        return big && bigFontKey != null ? c.font(bigFontKey) : c;
    }

    /** A line of text inside the box x,y,w,h (vertically centred; aligned left / centre / right) */
    private DisplayHandle text(Anim a, String content, String color, double scale, boolean shadow, String align,
                               int x, int y, int w, int h, double depth, boolean big) {
        return textPart(a, content, color, scale, shadow, align, x, y, w, h, depth, big).d;
    }

    /** Where the origin of a text goes: a display is always centred on it, so its length decides */
    private double textX(String content, double k, boolean large, String align, int x, int w) {
        double width = Fonts.width(content, large ? studio.bigWidths : null) * k;      // GUI px, approximate for unusual characters
        double centreX = switch (align == null ? "center" : align) {
            case "left" -> x + width / 2.0;
            case "right" -> x + w - width / 2.0;
            default -> x + w / 2.0;
        };
        return centreX - 0.5 * k;
    }

    /** Another text in a Text element: its left or right edge stays where it was */
    private void retext(MenuDef.Element e, DisplayHandle d, String content) {
        d.setText(styled(content, e.color, e.bigText));
        Part p = lines.get(e.id);
        if (p == null || p.d != d) return;
        boolean large = e.bigText && bigFontKey != null;
        double dx = textX(content, Math.max(0.1, e.scale) * (large ? Fonts.BIG_PX : 1), large, e.align, e.x, e.w) - p.ox;
        if (Math.abs(dx - p.dx) < 0.01) return;
        p.dx = dx;
        Anim a = lineAnims.get(e.id);
        if (p.carriers != null) for (Anim o : p.carriers) if (leads(o, p)) a = o;
        if (a == null) {
            d.setTransformationAnimated(new Transformation(new Vector3f((float) (dx * p.sd), 0f, 0f), new AxisAngle4f(), new Vector3f(p.kx, p.ky, p.kz), new AxisAngle4f()), 0, 0);
            return;
        }
        double hoverZ = a.el.hover != null && a.hoverW > 0 ? HOVER_LIFT * near * a.hoverW : 0.0;
        d.setTransformationAnimated(transform(p, a.el, a.last != null ? a.last : elementState(a, now()), menuState, hoverZ), 0, 0);
    }

    private Part textPart(Anim a, String content, String color, double scale, boolean shadow, String align,
                          int x, int y, int w, int h, double depth, boolean big) {
        boolean large = big && bigFontKey != null;
        double k = Math.max(0.1, scale) * (large ? Fonts.BIG_PX : 1);
        // default font: 8 px glyphs, ascent 7 → centre 6 px above the origin (in text px)
        double ox = textX(content, k, large, align, x, w);
        // big font: the base line is the same 3 px above the origin, capitals are 10 px high → centre 8 px above it
        double oy = y + h / 2.0 + ((large ? 8 : 6) - plugin.offsetY()) * k;
        return spawnPart(a, ox, oy, depth, styled(content, color, large), (float) (s * k / TEXT_PX), shadow);
    }

    /**
     * A big dimmed sheet behind the menu that covers the whole view (any FOV / screen shape):
     * the background quad of a TextDisplay showing one space, stretched. For " " the quad is
     * 5 × 11 text px, centred 0.5 px right of and 5.5 px above the entity origin.
     */
    private void backdrop(MenuDef m, double d) {
        double w = d * 8, h = d * 5;
        float sx = (float) (w / (5 * TEXT_PX)), sy = (float) (h / (11 * TEXT_PX));
        Vector origin = center.clone().add(f.clone().multiply(gap))           // just behind the menu
                .subtract(r.clone().multiply(0.5 * TEXT_PX * sx))
                .subtract(u.clone().multiply(5.5 * TEXT_PX * sy));
        Color col;
        try {
            int rgb = Integer.parseInt(m.backdrop.replace("#", ""), 16);
            col = Color.fromARGB((int) Math.round(m.backdropAlpha * 255), (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255);
        } catch (NumberFormatException e) {
            col = Color.fromARGB((int) Math.round(m.backdropAlpha * 255), 0, 0, 0);
        }
        backdropColor = col;
        final Color bg = openClip != null ? withAlpha(col, menuState[Motion.ALPHA] / 100) : col;
        DisplayHandle t = PacketDisplays.spawnText(
                plugin, player, toLocation(origin), Component.text(" "),
                new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sx, sy, 1f), new AxisAngle4f()),
                (byte) -1, bg, false, TextDisplay.TextAlignment.CENTER, 200, 0, true);
        menuVisuals.add(t);
        backdrop = t;
    }

    private static Color withAlpha(Color c, double k) {
        return Color.fromARGB((int) Math.round(Math.max(0, Math.min(1, k)) * c.getAlpha()), c.getRed(), c.getGreen(), c.getBlue());
    }

    private Component glyphComponent(String glyph) {
        return Component.text(glyph).font(fontKey).color(NamedTextColor.WHITE);
    }

    private Location toLocation(Vector v) {
        float yaw = plugin.flipFacing() ? yaw0 : yaw0 + 180f;
        return new Location(world, v.getX(), v.getY(), v.getZ(), yaw, 0f);
    }

    private DisplayHandle spawnText(Vector pos, Component text, float scale, boolean shadow) {
        return spawnText(pos, text, new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()), (byte) -1, shadow);
    }

    private DisplayHandle spawnText(Vector pos, Component text, Transformation tf, byte opacity, boolean shadow) {
        return PacketDisplays.spawnText(
                plugin, player, toLocation(pos), text, tf, opacity,
                Color.fromARGB(0, 0, 0, 0), shadow, TextDisplay.TextAlignment.CENTER, 100000, 0, true);
    }

    /* ───────────── motion ───────────── */

    private double now() { return Math.max(0, animTick - ANIM_LEAD) / 20.0; }

    /** The element's own state at t (static rotation/opacity + entrance, loop, hover, click) */
    private double[] elementState(Anim a, double t) {
        MenuDef.Element e = a.el;
        double[] st = {0, 0, 100, 100, 100, e.rotation, e.opacity * 100.0};
        FanState fs = fanStates.get(e.id);
        if (fs != null && fs.initialized) {
            st[Motion.X] += fs.curDx;
            st[Motion.Y] += fs.curDy;
            st[Motion.ROT] += fs.curDRot;
        }
        if (e.intro != null) st = Motion.combine(st, e.intro.sample(t));
        if (e.loop != null && t >= e.loop.delay) st = Motion.combine(st, e.loop.sample(t));
        if (e.hover != null && a.hoverW > 0) st = Motion.combine(st, e.hover.at(a.hoverW));
        if (e.press != null && a.pressAt >= 0) {
            double pt = t - a.pressAt;
            if (pt > e.press.length) a.pressAt = -1;
            else st = Motion.combine(st, e.press.sample(pt));
        }
        return st;
    }

    /** True while something of the element changes every tick (not only a slow loop) */
    private boolean busy(Anim a, double t) {
        MenuDef.Element e = a.el;
        if (e.intro != null && !e.intro.finished(t)) return true;
        if (a.pressAt >= 0) return true;
        FanState fs = fanStates.get(e.id);
        if (fs != null && fs.moving()) return true;
        return e.hover != null && (a.hoverOn ? a.hoverW < 1 : a.hoverW > 0);
    }

    private void animate() {
        if (closed) return;
        long tick = animTick++;
        if (tick < ANIM_LEAD) return;
        double t = (tick - ANIM_LEAD) / 20.0;
        double[] ms;
        if (openClip != null) {
            ms = openClip.sample(t);
            if (openClip.finished(t)) openClip = null;
        } else {
            ms = Motion.rest();
        }
        PacketDisplays.beginBatch(player);
        try {
            if (!visualsShown && !deferredVisuals.isEmpty() && (ms[Motion.ALPHA] >= 25.0 || tick >= ANIM_LEAD + 2)) {
                visualsShown = true;
                for (DisplayHandle ent : deferredVisuals) {
                    if (ent.isValid() && !isClippedOut(ent)) ent.show();
                }
                deferredVisuals.clear();
            }
            boolean menuMoved = !Motion.same(ms, menuState);
            menuState = ms;
            if (menuMoved && backdrop != null && backdrop.isValid() && backdropColor != null) {
                backdrop.setBackgroundColorAnimated(withAlpha(backdropColor, ms[Motion.ALPHA] / 100), 0, 1);
            }
            for (FanState fs : fanStates.values()) {
                if (!fs.initialized || !fs.moving()) continue;
                fs.curDx += (fs.tgtDx - fs.curDx) * 0.38;
                fs.curDy += (fs.tgtDy - fs.curDy) * 0.38;
                fs.curDRot += (fs.tgtDRot - fs.curDRot) * 0.38;
                if (Math.abs(fs.tgtDx - fs.curDx) <= 0.04) fs.curDx = fs.tgtDx;
                if (Math.abs(fs.tgtDy - fs.curDy) <= 0.04) fs.curDy = fs.tgtDy;
                if (Math.abs(fs.tgtDRot - fs.curDRot) <= 0.04) fs.curDRot = fs.tgtDRot;
            }
            for (Anim a : anims) {
                MenuDef.Element e = a.el;
                if (e.hover != null) {
                    double step = e.hover.length > 0 ? 0.05 / e.hover.length : 1;
                    a.hoverW = a.hoverOn ? Math.min(1, a.hoverW + step) : Math.max(0, a.hoverW - step);
                }
                boolean fast = menuMoved || busy(a, t);
                // slow loops are sent every other tick (2-tick glide); everything else every tick
                if (fast || tick % 2 == 0) {
                    double[] es = elementState(a, t);
                    if (menuMoved || !Motion.same(es, a.last)) {
                        a.last = es;
                        int dur = fast ? 1 : 2;
                        int op = opacity(es, ms);
                        double alphaFactor = Math.max(0.0, Math.min(1.0, es[Motion.ALPHA] * ms[Motion.ALPHA] / 10000.0));
                        double hoverZ = (e.hover != null && a.hoverW > 0) ? HOVER_LIFT * near * a.hoverW : 0.0;
                        for (Part p : a.parts) if (leads(a, p)) push(p, transform(p, e, es, ms, hoverZ), op, dur, alphaFactor);
                    }
                }
                // animated picture (the hover picture wins while the cursor is on it)
                if (!e.frames.isEmpty() && !(a.hoverOn && e.hasHover())) {
                    int fi = (int) Math.floor(t * e.fps) % e.frames.size();
                    if (fi != a.frame) {
                        a.frame = fi;
                        List<MenuDef.Tile> ts = e.frames.get(fi);
                        for (int i = 0; i < a.picture.size() && i < ts.size(); i++) a.picture.get(i).d.setText(glyphComponent(ts.get(i).glyph()));
                    }
                }
            }
        } finally {
            PacketDisplays.endBatch(player);
        }
    }

    /** With twins under it a part follows the button that is hovered, or the one still on its way back */
    private static boolean leads(Anim a, Part p) {
        if (p.carriers == null || a.hoverOn) return true;
        for (Anim o : p.carriers) if (o != a && (o.hoverOn || o.hoverW > a.hoverW)) return false;
        return true;
    }

    private void push(Part p, Transformation tf, int op, int dur, double alphaFactor) {
        if (!p.d.isValid()) return;
        p.lastAlphaPct = (int) Math.round(alphaFactor * 100.0);
        if (p.isItem) {
            p.d.setTransformationAnimated(tf, 0, dur);
            return;
        }
        if (p.baseBg != null) {
            p.d.setTransformationAnimated(tf, 0, dur);
            Color nextBg = withAlpha(p.baseBg, alphaFactor);
            if (nextBg.getAlpha() != p.bgAlphaSent) {
                p.bgAlphaSent = nextBg.getAlpha();
                p.d.setBackgroundColorAnimated(nextBg, 0, dur);
            }
            return;
        }
        // opacity is a signed byte on the client and is interpolated as one: crossing 127 ↔ 128
        // would sweep through every value in between, so that one step is sent without a glide
        boolean flip = (p.opacity > 127) != (op > 127);
        p.d.setTransformationAndOpacity(tf, (byte) op, op != p.opacity, 0, flip ? 0 : dur);
        if (op != p.opacity) p.opacity = op;
    }

    /** Text opacity for a state: 0 % → 8 (hidden; 0–3 would draw fully opaque), else 26..255 */
    private static int opacity(double[] es, double[] ms) {
        double a = es[Motion.ALPHA] * ms[Motion.ALPHA] / 10000;
        if (a <= 0.02) return 8;
        return (int) Math.max(26, Math.min(255, Math.round(255 * a)));
    }

    /**
     * Display transformation for one part: the element's state around its pivot, then the page's
     * opening state around the menu pivot. Worked out in the display's own plane (blocks, x to the
     * player's right, y up, origin = the entity), then split into rotation · scale · rotation.
     */
    private Transformation transform(Part p, MenuDef.Element e, double[] es, double[] ms, double hoverZ) {
        double epx = e.x + e.w * (e.intro != null ? e.intro.px : 0.5);
        double epy = e.y + e.h * (e.intro != null ? e.intro.py : 0.5);
        double mpx = menu.width * (openClip != null ? openClip.px : 0.5);
        double mpy = menu.height * (openClip != null ? openClip.py : 0.5);
        double pex = (epx - p.ox) * p.sd, pey = (p.oy - epy) * p.sd;     // element pivot
        double cx0 = (mpx - p.ox) * p.sd, cy0 = (p.oy - mpy) * p.sd;     // menu pivot
        double[] ae = linear(es), am = linear(ms);
        double[] a = {am[0] * ae[0] + am[1] * ae[2], am[0] * ae[1] + am[1] * ae[3], am[2] * ae[0] + am[3] * ae[2], am[2] * ae[1] + am[3] * ae[3]};
        // point → C + Am (Pe + Ae (v - Pe) + de - C) + dm
        double vx = pex - (ae[0] * pex + ae[1] * pey) + es[Motion.X] * p.sd - cx0;
        double vy = pey - (ae[2] * pex + ae[3] * pey) - es[Motion.Y] * p.sd - cy0;
        double tx = cx0 + am[0] * vx + am[1] * vy + ms[Motion.X] * p.sd;
        double ty = cy0 + am[2] * vx + am[3] * vy - ms[Motion.Y] * p.sd;
        tx += (a[0] * p.dx - a[1] * p.dy) * p.sd;
        ty += (a[2] * p.dx - a[3] * p.dy) * p.sd;
        double m0 = a[0] * p.kx, m1 = a[1] * p.ky, m2 = a[2] * p.kx, m3 = a[3] * p.ky;
        // 2×2 SVD: m = R(phi) · diag(s1, s2) · R(theta)
        double E = (m0 + m3) / 2, F = (m0 - m3) / 2, G = (m2 + m1) / 2, H = (m2 - m1) / 2;
        double Q = Math.hypot(E, H), R = Math.hypot(F, G);
        double s1 = Math.max(1e-4, Q + R), s2 = Math.max(1e-4, Q - R);
        double a1 = Math.atan2(G, F), a2 = Math.atan2(H, E);
        float theta = (float) ((a2 - a1) / 2), phi = (float) ((a2 + a1) / 2);
        float zTextSign = plugin.flipFacing() ? -1f : 1f;
        float zBoost = (float) hoverZ;
        if (!p.isItem) {
            return new Transformation(new Vector3f((float) tx, (float) ty, zBoost * zTextSign),
                    new Quaternionf().rotateZ(phi), new Vector3f((float) s1, (float) s2, p.kz), new Quaternionf().rotateZ(theta));
        }
        boolean flipped = !plugin.itemFlip();
        float ix = flipped ? (float) -tx : (float) tx;
        float iz = (flipped ? -zTextSign : zTextSign) * zBoost;
        float iphi = flipped ? -phi : phi;
        float itheta = flipped ? -theta : theta;
        return new Transformation(new Vector3f(ix, (float) ty, iz),
                new Quaternionf().rotateZ(iphi), new Vector3f((float) s1, (float) s2, p.kz), new Quaternionf().rotateZ(itheta));
    }

    /** Rotation · stretch of a state as a 2×2 matrix [a b; c d] in a y-up plane (rot is clockwise on screen) */
    private static double[] linear(double[] st) {
        double k = st[Motion.SCALE] / 100;
        double kx = k * st[Motion.SX] / 100, ky = k * st[Motion.SY] / 100;
        double ang = -Math.toRadians(st[Motion.ROT]);
        double c = Math.cos(ang), sn = Math.sin(ang);
        return new double[]{c * kx, -sn * ky, sn * kx, c * ky};
    }

    /* ───────────── fast Netty hover snapshot (TPS-independent) ───────────── */

    private static final class FastButton {
        final MenuDef.Element el;
        final boolean clipped;
        final double clipX, clipY, clipW, clipH;
        final double scrollOffX, scrollOffY;
        final int[] picIds;
        final Component[] picNormal;
        final Component[] picHover;
        final int labelId;
        final Component labelNormal;
        final Component labelHover;
        final int[] borderIds;
        final int borderNormalArgb;
        final int borderHoverArgb;

        FastButton(
                MenuDef.Element el,
                boolean clipped, double clipX, double clipY, double clipW, double clipH,
                double scrollOffX, double scrollOffY,
                int[] picIds, Component[] picNormal, Component[] picHover,
                int labelId, Component labelNormal, Component labelHover,
                int[] borderIds, int borderNormalArgb, int borderHoverArgb
        ) {
            this.el = el;
            this.clipped = clipped;
            this.clipX = clipX;
            this.clipY = clipY;
            this.clipW = clipW;
            this.clipH = clipH;
            this.scrollOffX = scrollOffX;
            this.scrollOffY = scrollOffY;
            this.picIds = picIds;
            this.picNormal = picNormal;
            this.picHover = picHover;
            this.labelId = labelId;
            this.labelNormal = labelNormal;
            this.labelHover = labelHover;
            this.borderIds = borderIds;
            this.borderNormalArgb = borderNormalArgb;
            this.borderHoverArgb = borderHoverArgb;
        }

        boolean hit(double px, double py) {
            if (clipped && (px < clipX || py < clipY || px >= clipX + clipW || py >= clipY + clipH)) {
                return false;
            }
            return el.contains(px + scrollOffX, py + scrollOffY);
        }

        boolean writeVisuals(Object user, Player player, boolean hover) {
            boolean wrote = false;
            if (picIds != null) {
                Component[] comps = hover ? picHover : picNormal;
                for (int i = 0; i < picIds.length; i++) {
                    CameraHook.writeText(user, player, picIds[i], comps[i]);
                    wrote = true;
                }
            }
            if (labelId >= 0) {
                CameraHook.writeText(user, player, labelId, hover ? labelHover : labelNormal);
                wrote = true;
            }
            if (borderIds != null) {
                int argb = hover ? borderHoverArgb : borderNormalArgb;
                for (int id : borderIds) {
                    CameraHook.writeBgColor(user, player, id, argb);
                    wrote = true;
                }
            }
            return wrote;
        }
    }

    private static final class FastHoverState {
        final List<FastButton> buttons;

        FastHoverState(List<FastButton> buttons) {
            this.buttons = buttons;
        }

        FastButton hit(double px, double py) {
            for (int i = 0; i < buttons.size(); i++) {
                FastButton fb = buttons.get(i);
                if (fb.hit(px, py)) return fb;
            }
            return null;
        }

        FastButton byElement(MenuDef.Element el) {
            if (el == null) return null;
            for (int i = 0; i < buttons.size(); i++) {
                FastButton fb = buttons.get(i);
                if (fb.el == el) return fb;
            }
            return null;
        }
    }

    /** Builds an immutable Netty-safe snapshot of visible packet buttons for TPS-independent hover visuals. */
    private void rebuildFastHover() {
        if (!locked || closed || menu == null || !plugin.fastCursorHover()) {
            synchronized (inputLock) {
                fastHover = null;
                fastHovered = null;
            }
            return;
        }
        List<FastButton> list = new ArrayList<>();
        for (int i = menu.elements.size() - 1; i >= 0; i--) {
            MenuDef.Element e = menu.elements.get(i);
            if (hiddenElems.contains(e.id)) continue;
            if (e.type != MenuDef.Type.BUTTON && e.type != MenuDef.Type.INPUT) continue;
            String fanKey = !e.parent.isEmpty() && fanStates.containsKey(e.parent) ? e.parent : e.id;
            if (fanStates.containsKey(fanKey)) continue;

            MenuDef.Element area = scrollAreaOf(menu, e);
            boolean clipped = area != null;
            double clipX = 0, clipY = 0, clipW = 0, clipH = 0, scrollOffX = 0, scrollOffY = 0;
            if (area != null) {
                double[] off = scrollOffsets.getOrDefault(area.id, new double[]{0, 0});
                clipX = area.x;
                clipY = area.y;
                clipW = area.w;
                clipH = area.h;
                scrollOffX = off[0];
                scrollOffY = off[1];
            }

            int[] picIds = null;
            Component[] picNormal = null;
            Component[] picHover = null;
            if (e.type == MenuDef.Type.BUTTON && e.frames.isEmpty() && (e.hasHover() || (e.isToggle() && e.hasOffHover()))) {
                List<DisplayHandle> pic = pictures.get(e.id);
                List<MenuDef.Tile> normTiles = buttonTiles(e, false);
                List<MenuDef.Tile> hovTiles = buttonTiles(e, true);
                if (pic != null && !pic.isEmpty() && pic.size() <= normTiles.size() && pic.size() <= hovTiles.size()) {
                    boolean allPacket = true;
                    for (DisplayHandle h : pic) {
                        if (!h.isPacket() || !h.isValid()) { allPacket = false; break; }
                    }
                    if (allPacket) {
                        picIds = new int[pic.size()];
                        picNormal = new Component[pic.size()];
                        picHover = new Component[pic.size()];
                        for (int ti = 0; ti < pic.size(); ti++) {
                            picIds[ti] = pic.get(ti).entityId();
                            picNormal[ti] = glyphComponent(normTiles.get(ti).glyph());
                            picHover[ti] = glyphComponent(hovTiles.get(ti).glyph());
                        }
                    }
                }
            }

            int labelId = -1;
            Component labelNormal = null;
            Component labelHover = null;
            if (e.type == MenuDef.Type.BUTTON && !e.hasHover()) {
                DisplayHandle lab = labels.get(e.id);
                if (lab != null && lab.isPacket() && lab.isValid()
                        && e.label.indexOf('%') < 0 && e.label.indexOf('{') < 0
                        && plugin.dynamicText(player, e.id) == null) {
                    labelId = lab.entityId();
                    labelNormal = styled(e.label, e.labelColor, e.bigLabel);
                    labelHover = styled(e.label, plugin.labelHoverColor(), e.bigLabel);
                }
            }

            int[] borderIds = null;
            int borderNormalArgb = 0;
            int borderHoverArgb = 0;
            if (!e.hoverBorderColor.isEmpty() && !e.animated()) {
                List<Part> borders = boxBorders.get(e.id);
                if (borders != null && !borders.isEmpty()) {
                    boolean allPacket = true;
                    for (Part bp : borders) {
                        if (!bp.d.isPacket() || !bp.d.isValid()) { allPacket = false; break; }
                    }
                    if (allPacket) {
                        int baseAlpha = Math.max((int) Math.round(e.boxBgAlpha * 255), 235);
                        borderNormalArgb = parseArgb(e.boxBorderColor, baseAlpha).asARGB();
                        borderHoverArgb = parseArgb(e.hoverBorderColor, baseAlpha).asARGB();
                        borderIds = new int[borders.size()];
                        for (int bi = 0; bi < borders.size(); bi++) borderIds[bi] = borders.get(bi).d.entityId();
                    }
                }
            }

            list.add(new FastButton(
                    e, clipped, clipX, clipY, clipW, clipH, scrollOffX, scrollOffY,
                    picIds, picNormal, picHover,
                    labelId, labelNormal, labelHover,
                    borderIds, borderNormalArgb, borderHoverArgb
            ));
        }
        FastHoverState next = new FastHoverState(list);
        synchronized (inputLock) {
            fastHover = next;
            fastHovered = next.byElement(hovered);
        }
    }

    /* ───────────── input ───────────── */

    private static final float RECENTER_SOFT_PITCH = 60f;
    private static final float RECENTER_HARD_PITCH = 80f;

    /**
     * Checks whether this packet is the client's pitch snap back to 0° after {@code lookLevel}.
     * Returns {@code true} if the pitch jump was absorbed (caller preserves any residual horizontal
     * motion after the snap instead of dropping the whole tick).
     */
    private boolean consumeRecenterPitch(float yaw, float pitch, long now) {
        if (!recenterPending) return false;
        if (now - recenterSentMs > 450L) {
            recenterPending = false;
            return false;
        }
        if (Math.abs(pitch - lastPitch) > 18f && Math.abs(pitch) < 28f) {
            recenterPending = false;
            lastYaw = yaw;
            lastPitch = pitch;
            rotationKnown = true;
            if (panGrabbed != null) {
                panLastYaw = yaw;
                panLastPitch = pitch;
                panKnown = true;
            }
            if (grabbed != null) {
                grabLastYaw = yaw;
                grabKnown = true;
            }
            return true;
        }
        return false;
    }

    /** Head turned directly from Netty rotation packet (may run on Netty IO thread). */
    void onPacketRotate(float yaw, float pitch) {
        if (closed || !locked) return;
        Vector pos = null;
        Vector tipPos = null;
        boolean needRecenter = false;
        float recenterYaw = yaw;
        boolean needHoverSync = false;
        FastButton fastOff = null;
        FastButton fastOn = null;
        boolean fastChanged = false;
        long now = System.currentTimeMillis();
        synchronized (inputLock) {
            boolean recentered = consumeRecenterPitch(yaw, pitch, now);
            String pg = panGrabbed;
            if (recentered) {
                // Preserve any horizontal mouse movement that happened after FacePlayer snapped yaw -> recenterTargetYaw
                float rawExtraDy = wrap(yaw - recenterTargetYaw);
                final float extraDy = (Math.abs(rawExtraDy) < 0.05f || Math.abs(rawExtraDy) > 30f) ? 0f : rawExtraDy;
                if (extraDy != 0f) {
                    if (pg != null) {
                        panPending.compute(pg, (k, v) -> {
                            if (v == null) return new double[]{-extraDy * pxPerDeg, 0};
                            v[0] -= extraDy * pxPerDeg;
                            return v;
                        });
                        Sched.entity(plugin, player, this::flushPan);
                    } else if (grabbed != null) {
                        dragYaw.computeIfPresent(grabbed, (k, v) -> v - extraDy * DRAG_DEG_PER_DEG);
                    } else {
                        cx = clamp(cx + extraDy * pxPerDeg, minX, maxX);
                        cursorPredicted = false;
                        lastRotMs = now;
                        if (cursorEntityId != -1) pos = cursorOriginAt(cx, cy);
                        if (tooltipEntityId != -1) tipPos = tooltipWorldPosAt(cx, cy);
                        needHoverSync = true;
                        FastHoverState fh = plugin.fastCursorHover() ? fastHover : null;
                        if (fh != null) {
                            FastButton hit = fh.hit(cx, cy);
                            if (hit != fastHovered) {
                                fastOff = fastHovered;
                                fastOn = hit;
                                fastHovered = hit;
                                fastChanged = true;
                            }
                        }
                    }
                }
            } else if (pg != null) {
                if (!panKnown) { panLastYaw = yaw; panLastPitch = pitch; panKnown = true; }
                float dy = wrap(yaw - panLastYaw);
                float rawDp = pitch - panLastPitch;
                final float dp = Math.abs(rawDp) > 55f ? 0f : rawDp;
                panLastYaw = yaw; panLastPitch = pitch;
                lastYaw = yaw; lastPitch = pitch; rotationKnown = true;
                if (dy != 0 || dp != 0) {
                    panPending.compute(pg, (k, v) -> {
                        if (v == null) return new double[]{-dy * pxPerDeg, -dp * pxPerDeg};
                        v[0] -= dy * pxPerDeg; v[1] -= dp * pxPerDeg;
                        return v;
                    });
                    Sched.entity(plugin, player, this::flushPan);
                }
                if ((!recenterPending && Math.abs(pitch) >= RECENTER_SOFT_PITCH && now - lastRecenterMs >= 160L)
                        || (Math.abs(pitch) >= RECENTER_HARD_PITCH && now - lastRecenterMs >= 80L)) {
                    recenterPending = true;
                    recenterSentMs = now;
                    lastRecenterMs = now;
                    needRecenter = true;
                    recenterYaw = yaw;
                    recenterTargetYaw = yaw;
                }
            } else {
                String g = grabbed;
                if (g != null) {
                    if (!grabKnown) { grabLastYaw = yaw; grabKnown = true; }
                    float d = wrap(yaw - grabLastYaw);
                    grabLastYaw = yaw;
                    if (d != 0) dragYaw.computeIfPresent(g, (k, v) -> v - d * DRAG_DEG_PER_DEG);
                    lastYaw = yaw; lastPitch = pitch; rotationKnown = true;
                } else if (!rotationKnown) {
                    lastYaw = yaw; lastPitch = pitch; rotationKnown = true;
                    lastRotMs = now;
                } else {
                    float dy = wrap(yaw - lastYaw);
                    float dp = pitch - lastPitch;
                    if (Math.abs(dp) > 55f) dp = 0f;
                    lastYaw = yaw;
                    lastPitch = pitch;
                    if (dy != 0 || dp != 0) {
                        double prevCx = cx, prevCy = cy;
                        cx = clamp(cx + dy * pxPerDeg, minX, maxX);
                        cy = clamp(cy + dp * pxPerDeg, minY, maxY);
                        double rawVx = cx - prevCx;
                        double rawVy = cy - prevCy;
                        long dt = lastRotMs > 0L ? (now - lastRotMs) : 0L;
                        if (dt == 0L || dt > 110L) {
                            // Starting from rest: ramp in gently so there is no initial jump
                            smoothVx = rawVx * 0.5;
                            smoothVy = rawVy * 0.5;
                        } else {
                            // EMA filter on client-tick delta (never divide by arrival dt, which injects network jitter)
                            smoothVx = smoothVx * 0.40 + rawVx * 0.60;
                            smoothVy = smoothVy * 0.40 + rawVy * 0.60;
                        }
                        double visX = cx, visY = cy;
                        double pred = plugin.cursorPrediction();
                        if (pred > 0.0) {
                            double leadX = clamp(smoothVx * pred, -28.0, 28.0);
                            double leadY = clamp(smoothVy * pred, -28.0, 28.0);
                            visX = clamp(cx + leadX, minX, maxX);
                            visY = clamp(cy + leadY, minY, maxY);
                            cursorPredicted = Math.abs(visX - cx) > 0.05 || Math.abs(visY - cy) > 0.05;
                        } else {
                            cursorPredicted = false;
                        }
                        lastRotMs = now;
                        if (cursorEntityId != -1) pos = cursorOriginAt(visX, visY);
                        if (tooltipEntityId != -1) tipPos = tooltipWorldPosAt(visX, visY);
                        needHoverSync = true;
                        FastHoverState fh = plugin.fastCursorHover() ? fastHover : null;
                        if (fh != null) {
                            FastButton hit = fh.hit(cx, cy);
                            if (hit != fastHovered) {
                                fastOff = fastHovered;
                                fastOn = hit;
                                fastHovered = hit;
                                fastChanged = true;
                            }
                        }
                    } else {
                        lastRotMs = now;
                        smoothVx = 0;
                        smoothVy = 0;
                        if (cursorPredicted) {
                            // Mouse stopped: settle visual cursor smoothly onto the exact real (cx, cy)
                            cursorPredicted = false;
                            if (cursorEntityId != -1) pos = cursorOriginAt(cx, cy);
                            if (tooltipEntityId != -1) tipPos = tooltipWorldPosAt(cx, cy);
                        }
                    }
                    if ((!recenterPending && Math.abs(pitch) >= RECENTER_SOFT_PITCH && now - lastRecenterMs >= 160L)
                            || (Math.abs(pitch) >= RECENTER_HARD_PITCH && now - lastRecenterMs >= 80L)) {
                        recenterPending = true;
                        recenterSentMs = now;
                        lastRecenterMs = now;
                        needRecenter = true;
                        recenterYaw = yaw;
                        recenterTargetYaw = yaw;
                    }
                }
            }
        }
        boolean wrote = false;
        if (needRecenter) {
            CameraHook.writeLookLevel(peUser, player, eyeX, eyeY, eyeZ, recenterYaw);
            wrote = true;
        }
        if (pos != null) {
            CameraHook.writeTeleport(peUser, player, cursorEntityId, pos.getX(), pos.getY(), pos.getZ(), cursorYaw, 0f);
            wrote = true;
        }
        if (tipPos != null) {
            CameraHook.writeTeleport(peUser, player, tooltipEntityId, tipPos.getX(), tipPos.getY(), tipPos.getZ(), tooltipYaw, 0f);
            wrote = true;
        }
        if (fastChanged) {
            if (fastOff != null && fastOff.writeVisuals(peUser, player, false)) wrote = true;
            if (fastOn != null && fastOn.writeVisuals(peUser, player, true)) wrote = true;
        }
        if (wrote) {
            CameraHook.flush(peUser, player);
        }
        if (needHoverSync && hoverSyncQueued.compareAndSet(false, true)) {
            Sched.entity(plugin, player, this::syncHoverAndTooltip);
        }
    }

    /** Keyboard WASD / Space packet while riding the invisible anchor (may run on Netty IO thread). */
    void onPacketInput(boolean fwd, boolean back, boolean left, boolean right, boolean jump) {
        if (closed || !locked || menu == null || menu.keybinds.isEmpty()) return;
        String[] aliases = null;
        long now = System.currentTimeMillis();
        synchronized (inputLock) {
            boolean pf = inFwd, pb = inBack, pl = inLeft, pr = inRight, pj = inJump;
            inFwd = fwd; inBack = back; inLeft = left; inRight = right; inJump = jump;
            if (now - lastKeyMs < 120L) return;
            if (left && !pl) aliases = new String[]{"a", "left"};
            else if (right && !pr) aliases = new String[]{"d", "right"};
            else if (fwd && !pf) aliases = new String[]{"w", "up"};
            else if (back && !pb) aliases = new String[]{"s", "down"};
            else if (jump && !pj) aliases = new String[]{"space", "jump"};
            if (aliases != null) lastKeyMs = now;
        }
        if (aliases != null) {
            final String[] trigger = aliases;
            Sched.entity(plugin, player, () -> onKeybind(trigger));
        }
    }

    boolean hasKeybind(String... aliases) {
        return menu != null && !menu.keybind(aliases).isEmpty();
    }

    void onKeybind(String... aliases) {
        if (closed || menu == null) return;
        List<String> acts = menu.keybind(aliases);
        if (acts.isEmpty()) return;
        Actions.After after = Actions.runList(plugin, player, menu, acts, false);
        if (after == Actions.After.CLOSE) plugin.java().close(player, MenuCloseEvent.Reason.BUTTON_CLOSE);
        else if (after == Actions.After.STAY) refreshTexts();
    }

    private void syncHoverAndTooltip() {
        hoverSyncQueued.set(false);
        if (closed) return;
        updateHover();
        updateTooltipPosition();
    }

    /** Head turned (from PlayerMoveEvent in crosshair mode, player's thread). */
    void onRotate(float yaw, float pitch) {
        if (closed) return;
        synchronized (inputLock) {
            String pg = panGrabbed;
            if (pg != null) {
                if (!panKnown) { panLastYaw = yaw; panLastPitch = pitch; panKnown = true; }
                float dy = wrap(yaw - panLastYaw);
                float dp = pitch - panLastPitch;
                panLastYaw = yaw; panLastPitch = pitch;
                if (locked) { lastYaw = yaw; lastPitch = pitch; rotationKnown = true; }
                if (dy != 0 || dp != 0) {
                    MenuDef.Element area = findScrollArea(pg);
                    if (area != null) panAreaBy(area, -dy * pxPerDeg, -dp * pxPerDeg);
                    else {
                        MenuDef.Element map = mapById(pg);
                        if (map != null) mapPanBy(map, -dy * pxPerDeg, -dp * pxPerDeg);
                    }
                }
                return;
            }
            String g = grabbed;
            if (g != null) {
                if (!grabKnown) { grabLastYaw = yaw; grabKnown = true; }
                float d = wrap(yaw - grabLastYaw);
                grabLastYaw = yaw;
                if (d != 0) dragYaw.computeIfPresent(g, (k, v) -> v - d * DRAG_DEG_PER_DEG);
                if (locked) { lastYaw = yaw; lastPitch = pitch; rotationKnown = true; }
                return;
            }
            if (locked) {
                if (!rotationKnown) { lastYaw = yaw; lastPitch = pitch; rotationKnown = true; return; }
                float dy = wrap(yaw - lastYaw);
                float dp = pitch - lastPitch;
                lastYaw = yaw;
                lastPitch = pitch;
                if (dy == 0 && dp == 0) return;
                cx = clamp(cx + dy * pxPerDeg, minX, maxX);
                cy = clamp(cy + dp * pxPerDeg, minY, maxY);
                if (cursor != null && cursor.isValid()) {
                    Location cLoc = toLocation(cursorOrigin());
                    cursor.teleport(cLoc.getX(), cLoc.getY(), cLoc.getZ(), cLoc.getYaw(), cLoc.getPitch());
                }
            } else {
                // crosshair mode: where the look ray meets the panel
                double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
                Vector dir = new Vector(-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr));
                double along = dir.dot(f);
                if (along < 0.05) { cx = -1; cy = -1; }
                else {
                    Vector hit = cam.clone().add(dir.multiply(menuDist / along));
                    Vector rel = hit.subtract(center);
                    cx = rel.dot(r) / s + menu.width / 2.0;
                    cy = menu.height / 2.0 - rel.dot(u) / s;
                }
            }
        }
        updateHover();
        updateTooltipPosition();
    }

    /** Mouse wheel scrolled (slot change while locked). */
    void onScroll(int dir) {
        if (closed || dir == 0) return;
        long now = System.currentTimeMillis();
        // the big map under the cursor zooms
        MenuDef.Element bigMap = bigMapAt(cx, cy);
        if (bigMap != null) {
            if (now - lastScrollMs < 120) return;
            lastScrollMs = now;
            zoomMap(bigMap, dir);
            return;
        }
        // Scroll area under cursor captures mouse wheel before page-turning
        for (int i = menu.elements.size() - 1; i >= 0; i--) {
            MenuDef.Element el = menu.elements.get(i);
            if (el.type == MenuDef.Type.SCROLL_AREA && !hiddenElems.contains(el.id) && el.contains(cx, cy)) {
                double maxSx = "vertical".equals(el.scrollMode) ? 0 : Math.max(0, el.contentW - el.w);
                double maxSy = "horizontal".equals(el.scrollMode) ? 0 : Math.max(0, el.contentH - el.h);
                if (maxSx > 0 || maxSy > 0) {
                    if (now - lastScrollMs < 40) return;
                    lastScrollMs = now;
                    if ("horizontal".equals(el.scrollMode)) panAreaBy(el, dir * el.stepPx, 0);
                    else panAreaBy(el, 0, dir * el.stepPx);
                    updateHover();
                    updateTooltipPosition();
                    return;
                }
            }
        }
        if (now - lastScrollMs < 200) return;
        lastScrollMs = now;
        String target = dir > 0 ? menu.nextPage : menu.prevPage;
        if (target == null || target.isEmpty()) return;
        MenuDef next = plugin.menuFor(player, target, menu.set());
        if (next == null) return;
        Actions.playSound(player, studio.clickSound);
        if (plugin.studioOf(next) != studio) { plugin.open(player, next, false); return; }   // another GUI set: new session
        switchTo(next);
    }

    private void updateHover() {
        boolean ranHoverActions = false;
        PacketDisplays.beginBatch(player);
        try {
            MenuDef.Element now = hoveredButtonAt(cx, cy);
            if (now != hovered) {
                MenuDef.Element old = hovered;
                if (old != null) setHover(old, false);
                hovered = now;
                if (now != null) {
                    setHover(now, true);
                    String snd = !now.hoverSound.isBlank() ? now.hoverSound : studio.hoverSound;
                    Actions.playSound(player, snd);
                }
                if (old != null && !old.unhoverActions.isEmpty()) {
                    Actions.runList(plugin, player, menu, old.unhoverActions, false);
                    ranHoverActions = true;
                }
                if (now != null && !now.hoverActions.isEmpty()) {
                    Actions.runList(plugin, player, menu, now.hoverActions, false);
                    ranHoverActions = true;
                }
            }
            MenuDef.Element tip = hoveredTooltipAt(cx, cy);
            if (tip != tooltipEl) {
                tooltipEl = tip;
                if (tip == null) {
                    tooltipEntityId = -1;
                    if (tooltipDisplay != null) { tooltipDisplay.destroy(); tooltipDisplay = null; }
                } else {
                    Component txt = Texts.component(plugin.resolveText(player, tip.tooltip));
                    if (tooltipDisplay == null || !tooltipDisplay.isValid()) {
                        float scale = (float) (sAt(cursorDepth - gap) * 0.85 / TEXT_PX);
                        Vector pos = tooltipWorldPos();
                        PacketDisplays.setFovLockContext(menu != null && menu.fovLock);
                        try {
                            tooltipDisplay = PacketDisplays.spawnText(
                                    plugin, player, toLocation(pos), txt,
                                    new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()),
                                    (byte) -1, Color.fromARGB(235, 16, 0, 16), true, TextDisplay.TextAlignment.LEFT, 220, plugin.cursorInterpolationTicks(), true);
                            if (tooltipDisplay != null && tooltipDisplay.isPacket() && tooltipDisplay.isValid()) {
                                tooltipYaw = tooltipDisplay.location().getYaw();
                                tooltipEntityId = tooltipDisplay.entityId();
                            }
                        } finally {
                            PacketDisplays.setFovLockContext(false);
                        }
                    } else {
                        tooltipDisplay.setText(txt);
                        updateTooltipPosition();
                    }
                }
            }
            FastHoverState fh = fastHover;
            if (fh != null) {
                synchronized (inputLock) {
                    if (fastHover == fh) fastHovered = fh.byElement(hovered);
                }
            }
        } finally {
            PacketDisplays.endBatch(player);
        }
        if (ranHoverActions && !closed) refreshTexts();
    }

    private Vector tooltipWorldPos() {
        return tooltipWorldPosAt(cx, cy);
    }

    private Vector tooltipWorldPosAt(double x, double y) {
        double tx = x + 10;
        if (tx > maxX - 95) tx = Math.max(minX + 4, x - 95);
        double ty = y + 6;
        if (ty > maxY - 40) ty = Math.max(minY + 4, y - 30);
        return world(tx, ty, cursorDepth - gap);
    }

    private void updateTooltipPosition() {
        if (tooltipDisplay == null || !tooltipDisplay.isValid()) return;
        if (locked && tooltipEntityId != -1) return; // moved directly on Netty thread with the cursor
        Location loc = toLocation(tooltipWorldPos());
        tooltipDisplay.teleport(loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch());
    }

    private void setCursorGrabbing(boolean on) {
        if (cursor == null || !cursor.isValid()) return;
        if (studio.cursorGlyph != null) {
            cursor.setText(Component.text(studio.cursorGlyph)
                    .font(Key.key(studio.font))
                    .color(on ? NamedTextColor.GOLD : NamedTextColor.WHITE));
        } else {
            cursor.setText(Component.text("↖").color(on ? NamedTextColor.GOLD : NamedTextColor.WHITE));
        }
    }

    private List<MenuDef.Tile> buttonTiles(MenuDef.Element e, boolean hover) {
        if (e.isToggle()) {
            boolean isOn = plugin.getToggle(player, e);
            if (isOn) return hover && e.hasHover() ? e.hoverTiles : e.tiles;
            if (hover && e.hasOffHover()) return e.offHoverTiles;
            return e.hasOffTiles() ? e.offTiles : e.tiles;
        }
        Anim a = animById.get(e.id);
        return hover && e.hasHover() ? e.hoverTiles : (!e.frames.isEmpty() && a != null ? e.frames.get(a.frame) : e.tiles);
    }

    private void setHover(MenuDef.Element e, boolean on) {
        Anim a = animById.get(e.id);
        if (a != null) a.hoverOn = on;
        if (!e.parent.isEmpty() && fanStates.containsKey(e.parent)) {
            Anim pa = animById.get(e.parent);
            if (pa != null) pa.hoverOn = on;
        }
        List<DisplayHandle> pic = pictures.get(e.id);
        if (pic != null && (e.hasHover() || e.isToggle())) {
            List<MenuDef.Tile> tiles = buttonTiles(e, on);
            for (int i = 0; i < pic.size() && i < tiles.size(); i++) pic.get(i).setText(glyphComponent(tiles.get(i).glyph()));
        }
        List<Part> borders = boxBorders.get(e.id);
        if (borders != null && !e.hoverBorderColor.isEmpty()) {
            String hex = on ? e.hoverBorderColor : e.boxBorderColor;
            int baseAlpha = Math.max((int) Math.round(e.boxBgAlpha * 255), 235);
            Color col = parseArgb(hex, baseAlpha);
            for (Part bp : borders) {
                bp.baseBg = col;
                Color applied = withAlpha(col, bp.lastAlphaPct / 100.0);
                bp.bgAlphaSent = applied.getAlpha();
                bp.d.setBackgroundColor(applied);
            }
        }
        DisplayHandle lab = labels.get(e.id);
        if (lab != null && !e.hasHover()) {
            String dyn = plugin.dynamicText(player, e.id);
            String raw = dyn != null ? dyn : e.label;
            lab.setText(styled(plugin.resolveText(player, raw), on ? plugin.labelHoverColor() : e.labelColor, e.bigLabel));
        }
    }

    /** Attack / use key (player's thread) */
    void click() {
        if (closed) return;
        long now = System.currentTimeMillis();
        if (now - lastClick < plugin.clickCooldownMs()) return;
        lastClick = now;
        if (plugin.dialogs() != null) plugin.dialogs().typingOver(player);
        if (plugin.typing() != null) {
            // a click somewhere else ends typing and does what it always does; one on the field only ends it
            MenuDef.Element was = plugin.typing().leave(player);
            if (was != null && was == hovered) return;
        }
        if (panGrabbed != null) {
            // letting go of a map that did not move: back to the player
            MenuDef.Element map = mapById(panGrabbed);
            if (map != null && !maps.get(map.id).moved) {
                if (maps.get(map.id).big != null) maps.get(map.id).big.home();
                else {
                    int[] v = mapView(map);
                    v[0] = 0; v[1] = 0;
                    drawMap(map);
                }
            }
            panGrabbed = null;
            setCursorGrabbing(false);
            Actions.playSound(player, studio.clickSound);
            return;
        }
        if (grabbed != null) {
            grabbed = null;
            setCursorGrabbing(false);
            Actions.playSound(player, studio.clickSound);
            return;      // let go of the model
        }
        // Sync hover against the latest Netty (cx, cy) so fast flick-clicks never hit a stale button
        if (hoveredButtonAt(cx, cy) != hovered) {
            updateHover();
        }
        MenuDef.Element b = hovered;
        if (b == null) {
            MenuDef.Element bigMap = bigMapAt(cx, cy);
            if (bigMap != null && !bigMap.mapDrag) return;
            if (bigMap != null) {
                Actions.playSound(player, studio.clickSound);
                if (studio.mapFont.isEmpty()) {
                    panMapTo(bigMap, cx, cy);
                } else {
                    // grab: moving the mouse drags the land, the next click lets go
                    MapView mv = maps.get(bigMap.id);
                    mv.moved = false; mv.fx = 0; mv.fy = 0;
                    panKnown = false;
                    panGrabbed = bigMap.id;
                    setCursorGrabbing(true);
                }
                return;
            }
            // a click on any 3D Player Model grabs it so moving the mouse turns it
            for (int i = menu.elements.size() - 1; i >= 0; i--) {
                MenuDef.Element e = menu.elements.get(i);
                if (e.type == MenuDef.Type.PLAYER_MODEL && models.containsKey(e.id) && !"spin".equals(e.turn) && containsEffective(e, cx, cy)) {
                    grabKnown = false;
                    grabbed = e.id;
                    setCursorGrabbing(true);
                    Actions.playSound(player, studio.clickSound);
                    return;
                }
                if (e.type == MenuDef.Type.SCROLL_AREA && !hiddenElems.contains(e.id) && ("pan2d".equals(e.scrollMode) || "both".equals(e.scrollMode)) && e.contains(cx, cy)) {
                    panKnown = false;
                    panGrabbed = e.id;
                    setCursorGrabbing(true);
                    Actions.playSound(player, studio.clickSound);
                    return;
                }
            }
            return;
        }
        Anim a = animById.get(b.id);
        if (a != null && b.press != null) a.pressAt = now();
        Actions.playSound(player, studio.clickSound);
        if (b.type == MenuDef.Type.INPUT) {
            plugin.beginJavaChatInput(player, menu, b);
            return;
        }
        runButton(b);
    }

    /** What the button does, then the page again or gone */
    void runButton(MenuDef.Element b) {
        Actions.After after = Actions.run(plugin, player, menu, b, false);
        if (after == Actions.After.CLOSE) plugin.java().close(player, MenuCloseEvent.Reason.BUTTON_CLOSE);
        else if (after == Actions.After.STAY) {
            refreshTexts();
            // console commands run on the next tick: look again so worn items / the model's outfit update
            Sched.entityLater(plugin, player, 3, () -> { if (!closed) refreshTexts(); });
        }
    }

    private static float wrap(float deg) {
        deg %= 360f;
        if (deg >= 180f) deg -= 360f;
        if (deg < -180f) deg += 360f;
        return deg;
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
}
