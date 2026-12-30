package kz.kaizercore;

import kz.kaizercore.api.event.MenuCloseEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Bedrock Dynamic HUD Menu engine.
 * <p>
 * Draws menu visuals dynamically on Bedrock {@code hud_screen.json} via per-player virtual
 * Adventure {@link BossBar} packets (prefix {@code KZH1}; inactive slots {@code KZH0}), while
 * an invisible {@code SimpleForm} click-catcher ({@code kz:bhud|}) unlocks the mouse cursor and
 * captures unlimited dynamic hitboxes + hover tooltips with 0% visual blink on every click and
 * page switch. Normal server/plugin bossbars remain untouched.
 */
final class BedrockHudMenus implements Listener {

    static final String WIRE_PREFIX = "KZH1";
    static final String WIRE_HIDDEN = "KZH0";
    static final String BTN_PREFIX = "KZB1";
    static final String FORM_PREFIX = "kz:bhud|";
    private static final double ORIGIN_SHIFT = 2000.0;
    private static final int MAX_HUD_SLOTS = 128;
    private static final double BEDROCK_MAX_W = 420.0;
    private static final double BEDROCK_MAX_H = 250.0;
    /** Height of the part of a scrolling page that is shown, and width of its scroll buttons (GUI px) */
    private static final double SCROLL_VIEW_H = 255.0;
    private static final double SCROLL_BTN_W = 18.0;

    private record HitTarget(String kind, MenuDef.Element el, String op, String val,
                             double x, double y, double w, double h, String tooltip, boolean fastRearm) {}

    /** Something other than a menu page drawn with the same bars and click form (a dialog of another plugin). */
    interface ExternalHandler {
        void click(Player p, int index);
        /** The player closed it (Escape) */
        void dismissed(Player p);
        /** It is gone for another reason: teleport, death, another menu */
        void closed(Player p);
    }

    /** {@code frames}: {@link #encodeLayer} strings, {@code buttons}: {@link #encodeButton} strings. */
    record External(String id, List<String> frames, List<String> buttons, ExternalHandler handler) {}

    private static final class Session {
        volatile External external;
        /** How far a scrolling page is moved up, in menu px */
        int scroll;
        final List<BossBar> bars;
        final List<String> lastFrames = new ArrayList<>();
        volatile MenuDef menu;          // null when running Phase 0 POC
        volatile boolean isPoc;
        int pocCount = 5;
        boolean pocAlert = true;
        int pocQuality = 1;
        String openDropdownId;
        volatile List<HitTarget> targets = List.of();
        volatile List<String> encodedButtons = List.of();
        final AtomicLong clickGen = new AtomicLong();
        final AtomicLong formTicket = new AtomicLong();
        volatile boolean awaitingForm;
        volatile boolean formScheduled;
        volatile boolean pausedForInput;
        volatile Location openLoc;
        volatile long lastFormSentAtMs;
        volatile long lastActivityAtMs;
        volatile int formRetries;

        Session(List<BossBar> bars) {
            this.bars = bars;
        }
    }

    private final KaizerCorePlugin plugin;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private volatile boolean tinyTextSupported = true;
    /** A page of gs_steady.js: the first bar names the page, the others hold what its form buttons would say */
    private static final String WIRE_PAGE = "KZHP", WIRE_SLOT = "KZHS";
    private static final HitTarget NOTHING = new HitTarget("none", null, "", "", 0, 0, 0, 0, "", false);

    BedrockHudMenus(KaizerCorePlugin plugin) {
        this.plugin = plugin;
    }

    void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        detectBhudPackCapabilities();
    }

    /**
     * Scans Geyser's {@code packs/} folder for any {@code ui/kz_bhud.json} that lacks the
     * {@code l/x/y} tiny-text kinds (0.48 scale). Because Bedrock stacks packs by filename/order,
     * a single older {@code KaizerUI_*.mcpack} can overwrite a newer pack's {@code ui/kz_bhud.json}
     * and make every tiny label invisible unless we fall back to the older {@code t/c/r} kinds.
     */
    private void detectBhudPackCapabilities() {
        tinyTextSupported = true;
        Path pluginsDir = plugin.getDataFolder().toPath().getParent();
        if (pluginsDir == null) return;
        Path packsDir = pluginsDir.resolve("Geyser-Spigot").resolve("packs");
        if (!Files.isDirectory(packsDir)) return;
        List<String> outdated = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(packsDir)) {
            for (Path p : ds) {
                String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!Files.isRegularFile(p) || (!n.endsWith(".mcpack") && !n.endsWith(".zip"))) continue;
                try (ZipFile zf = new ZipFile(p.toFile())) {
                    ZipEntry e = zf.getEntry("ui/kz_bhud.json");
                    if (e == null) continue;
                    String content = new String(zf.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
                    if (!content.contains("= 'l'") || !content.contains("= 'x'") || !content.contains("= 'y'")) {
                        outdated.add(p.getFileName().toString());
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        if (!outdated.isEmpty()) {
            tinyTextSupported = false;
            plugin.getLogger().warning("[BedrockHudMenus] Outdated ui/kz_bhud.json (missing tiny-text kinds l/x/y) found in "
                    + outdated + " — falling back to small text (t/c/r) so labels stay visible. Re-export those packs with the latest Studio to restore 0.48 tiny text.");
        }
    }

    boolean isOpen(Player p) {
        return p != null && sessions.containsKey(p.getUniqueId());
    }

    /** True if any element in this menu uses dynamic fan-group reflow. */
    private static boolean hasFanGroup(MenuDef menu) {
        if (menu == null) return false;
        for (MenuDef.Element e : menu.elements) {
            if (e.fanGroup != null && !e.fanGroup.isEmpty()) return true;
        }
        return false;
    }

    /** True if this menu page can be rendered via Bedrock Dynamic HUD. */
    boolean supports(MenuDef menu) {
        if (menu == null) return false;
        if (!menu.bedrockSteady.isEmpty()) return menu.bedrockSlots < MAX_HUD_SLOTS && plugin.bedrock() != null && plugin.bedrock().canSendForms();
        if (!"mouse".equalsIgnoreCase(menu.javaMode) && !menu.bedrockDynamic && !hasFanGroup(menu)) return false;
        if (plugin.bedrock() == null || !plugin.bedrock().canSendForms()) return false;
        boolean hasSheet = menu.bedrockSheet != null && !menu.bedrockSheet.isEmpty();
        boolean hasSolidBackdrop = menu.fullscreen && menu.backdropAlpha >= 0.9;
        int estLayers = (hasSheet ? 1 : 0) + (hasSolidBackdrop ? 1 : 0);
        int conditionalCount = 0;
        for (MenuDef.Element e : menu.elements) {
            if (e.type == MenuDef.Type.MAP || e.type == MenuDef.Type.CHART || e.type == MenuDef.Type.TILES || e.type == MenuDef.Type.ROULETTE || e.type == MenuDef.Type.SCROLL_AREA) {
                return false;
            }
            if (hasSheet && e.bedrockBaked) continue;
            int cost;
            if (e.type == MenuDef.Type.BUTTON) {
                boolean bgLayer = !e.bedrockImage.isEmpty() && !(hasSheet && e.bedrockBakedBg);
                cost = (bgLayer ? 1 : 0) + (!e.label.isEmpty() ? 1 : 0);
            } else if (e.type == MenuDef.Type.INPUT) {
                cost = 2;
            } else {
                cost = 1;
            }
            if (e.visibility != null && !e.visibility.isEmpty()) conditionalCount += cost;
            else estLayers += cost;
        }
        return (estLayers + conditionalCount) > 0 && estLayers < MAX_HUD_SLOTS;
    }

    /** Formats a KZH1 bossbar wire string: KZH1 + kind(1) + x(6) + y(6) + w(6) + h(6) + payload. */
    static String encodeLayer(char kind, double x, double y, double w, double h, String payload) {
        double sx = Math.max(0.0, Math.min(9999.9, x + ORIGIN_SHIFT));
        double sy = Math.max(0.0, Math.min(9999.9, y + ORIGIN_SHIFT));
        double sw = Math.max(0.0, Math.min(9999.9, w));
        double sh = Math.max(0.0, Math.min(9999.9, h));
        return WIRE_PREFIX + kind
                + String.format(Locale.US, "%06.1f%06.1f%06.1f%06.1f", sx, sy, sw, sh)
                + (payload == null ? "" : payload);
    }

    /** Formats a KZB1 button wire string: KZB1 + x(6) + y(6) + w(6) + h(6) + tooltip. */
    static String encodeButton(double x, double y, double w, double h, String tooltip) {
        double sx = Math.max(0.0, Math.min(9999.9, x + ORIGIN_SHIFT));
        double sy = Math.max(0.0, Math.min(9999.9, y + ORIGIN_SHIFT));
        double sw = Math.max(0.0, Math.min(9999.9, w));
        double sh = Math.max(0.0, Math.min(9999.9, h));
        return BTN_PREFIX
                + String.format(Locale.US, "%06.1f%06.1f%06.1f%06.1f", sx, sy, sw, sh)
                + (tooltip == null ? "" : tooltip);
    }

    /* ───────────────────── Real MenuDef Rendering ───────────────────── */

    void open(Player p, MenuDef menu) {
        if (p == null || !p.isOnline() || menu == null) return;
        if (!plugin.fireOpenEvent(p, menu, true)) return;

        plugin.setBedrockMenu(p.getUniqueId(), menu.id);
        plugin.hudMap().openedMenu(p, null);
        if (plugin.channel() != null) plugin.channel().setMenuHidden(p, true);
        if (plugin.auctions() != null) plugin.auctions().invalidatePlayer(p.getUniqueId());

        Session existing = sessions.get(p.getUniqueId());
        boolean freshOpen = (existing == null);
        Session s = existing;
        if (s == null) {
            s = new Session(new ArrayList<>());
            sessions.put(p.getUniqueId(), s);
        }
        s.isPoc = false;
        dropExternal(p, s);
        // a page of the same size (an open list drawn as its own page) keeps the position
        if (s.menu == null || s.menu.height != menu.height || s.menu.width != menu.width) s.scroll = 0;
        s.menu = menu;
        s.openDropdownId = null;
        s.pausedForInput = false;
        s.awaitingForm = false;
        s.openLoc = p.getLocation().clone();
        s.lastActivityAtMs = System.currentTimeMillis();
        s.formRetries = 0;
        long openGen = s.clickGen.incrementAndGet();
        s.formTicket.incrementAndGet();

        if (freshOpen) {
            // Brief 2-tick (100ms) handoff so chat_screen finishes closing on Bedrock without colliding with BossBar bursts
            Session fs = s;
            s.formScheduled = true;
            Sched.entityLater(plugin, p, 2, () -> {
                if (!p.isOnline() || sessions.get(p.getUniqueId()) != fs || fs.menu != menu || fs.clickGen.get() != openGen) return;
                fs.openLoc = p.getLocation().clone();
                fs.lastActivityAtMs = System.currentTimeMillis();
                renderMenu(p, fs, true);
                Actions.playSound(p, menu.openSound);
            });
        } else {
            // Page switch inside an already-open Dynamic HUD: update BossBars immediately (0% flicker),
            // then hand off the new click-catcher form after 2 ticks so Bedrock finishes popping the old form cleanly.
            renderMenu(p, s, false);
            scheduleClickForm(p, s, 2);
            Actions.playSound(p, menu.openSound);
        }
    }

    private static void dropExternal(Player p, Session s) {
        External e = s.external;
        s.external = null;
        if (e != null) e.handler().closed(p);
    }

    /** Draws something that is not a menu page, or redraws it. Replaces whatever is open. */
    void showExternal(Player p, External view) {
        if (p == null || !p.isOnline()) return;
        Session s = sessions.get(p.getUniqueId());
        boolean fresh = s == null;
        if (fresh) {
            s = new Session(new ArrayList<>());
            sessions.put(p.getUniqueId(), s);
        } else if (s.menu != null) {
            String mid = s.menu.id;
            s.menu = null;
            plugin.clearBedrockSession(p.getUniqueId());
            plugin.fireCloseEvent(p, mid, MenuCloseEvent.Reason.BEDROCK_DISMISSED, true);
        }
        if (plugin.channel() != null) plugin.channel().setMenuHidden(p, true);
        External before = s.external;
        boolean formOpen = s.awaitingForm && before != null;
        s.isPoc = false;
        s.external = view;
        s.pausedForInput = false;
        s.formRetries = 0;
        s.openLoc = p.getLocation().clone();
        s.lastActivityAtMs = System.currentTimeMillis();
        Session fs = s;
        if (fresh) {
            // chat or the previous screen closes first, as for a menu
            s.formScheduled = true;
            Sched.entityLater(plugin, p, 2, () -> {
                External now = fs.external;
                if (now == null || sessions.get(p.getUniqueId()) != fs) return;
                applyFrames(p, fs, now.frames());
                scheduleExternalForm(p, fs, 1);
            });
            return;
        }
        applyFrames(p, s, view.frames());
        if (formOpen && before.buttons().equals(view.buttons())) return;
        if (formOpen) {
            // other areas to click: the open form has to go first (its close answer is ignored)
            s.clickGen.incrementAndGet();
            s.awaitingForm = false;
            GeyserFormBridge.closeForms(p.getUniqueId());
        }
        scheduleExternalForm(p, s, formOpen ? 4 : 2);
    }

    private void scheduleExternalForm(Player p, Session s, long delay) {
        long ticket = s.formTicket.incrementAndGet();
        s.formScheduled = true;
        s.lastActivityAtMs = System.currentTimeMillis();
        Sched.entityLater(plugin, p, delay, () -> {
            External v = s.external;
            if (!p.isOnline() || v == null || sessions.get(p.getUniqueId()) != s || s.formTicket.get() != ticket) return;
            s.formScheduled = false;
            long gen = s.clickGen.incrementAndGet();
            s.lastFormSentAtMs = s.lastActivityAtMs = System.currentTimeMillis();
            s.awaitingForm = true;
            Object form = Forms.build(FORM_PREFIX + v.id(), v.buttons(),
                    id -> Sched.entity(plugin, p, () -> {
                        if (sessions.get(p.getUniqueId()) != s || s.clickGen.get() != gen || s.external == null) return;
                        s.awaitingForm = false;
                        s.lastActivityAtMs = System.currentTimeMillis();
                        s.external.handler().click(p, id);
                    }),
                    () -> Sched.entity(plugin, p, () -> {
                        if (sessions.get(p.getUniqueId()) != s || s.clickGen.get() != gen || s.external == null) return;
                        s.awaitingForm = false;
                        if (System.currentTimeMillis() - s.lastFormSentAtMs < 250L && s.formRetries < 2) {
                            s.formRetries++;
                            scheduleExternalForm(p, s, 5);
                            return;
                        }
                        s.external.handler().dismissed(p);
                    }));
            if (!sendFormSafe(p.getUniqueId(), form)) {
                s.awaitingForm = false;
                close(p);
            }
        });
    }

    /** Text for a layer, a button or a tooltip, with colours as close as Bedrock gets. */
    String bedrockText(Component c) { return formatBedrockTooltipComponent(c); }

    /** Re-renders and re-sends the invisible click-catcher form (used when an action aborts opening a sub-form). */
    void rearm(Player p) {
        if (p == null || !p.isOnline()) return;
        Session s = sessions.get(p.getUniqueId());
        if (s == null || s.isPoc || s.menu == null) return;
        s.pausedForInput = false;
        s.awaitingForm = false;
        s.formRetries = 0;
        s.openLoc = p.getLocation().clone();
        s.lastActivityAtMs = System.currentTimeMillis();
        renderMenu(p, s, false);
        scheduleClickForm(p, s, 2);
    }

    void refresh(Player p) {
        if (p == null || !p.isOnline()) return;
        Session s = sessions.get(p.getUniqueId());
        if (s == null || s.isPoc || s.menu == null || s.pausedForInput) return;
        renderMenu(p, s, false);
    }

    void refreshAll() {
        if (sessions.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Session> en : sessions.entrySet()) {
            Session s = en.getValue();
            if (s != null && s.external != null) {
                // Escape without an answer from the client would leave the pictures on the screen
                Player ep = Bukkit.getPlayer(en.getKey());
                boolean lost = !s.formScheduled && s.awaitingForm && (now - s.lastFormSentAtMs) > 1500L
                        && GeyserFormBridge.isFormDefinitelyClosed(en.getKey());
                boolean idle = !s.formScheduled && !s.awaitingForm && (now - s.lastActivityAtMs) > 5000L;
                if (ep != null && (lost || idle)) Sched.entity(plugin, ep, () -> { if (sessions.get(ep.getUniqueId()) == s) close(ep); });
                continue;
            }
            if (s == null || s.isPoc || s.menu == null || s.pausedForInput) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null && p.isOnline()) {
                Sched.entity(plugin, p, () -> {
                    if (!p.isOnline() || sessions.get(p.getUniqueId()) != s || s.pausedForInput) return;
                    // Orphan watchdog: if no click-catcher form is active or scheduled for > 2s
                    // (or local Geyser confirms no form is open > 1.5s after send), clean up so HUD can NEVER stay stuck!
                    boolean noFormTooLong = !s.formScheduled && !s.awaitingForm && (now - s.lastActivityAtMs) > 2000L;
                    boolean geyserLostForm = !s.formScheduled && s.awaitingForm && s.lastFormSentAtMs > 0L
                            && (now - s.lastFormSentAtMs) > 1500L && GeyserFormBridge.isFormDefinitelyClosed(p.getUniqueId());
                    if (noFormTooLong || geyserLostForm) {
                        String mid = s.menu != null ? s.menu.id : "";
                        close(p);
                        if (!mid.isEmpty()) plugin.fireCloseEvent(p, mid, MenuCloseEvent.Reason.BEDROCK_DISMISSED, true);
                        plugin.clearBedrockSession(p.getUniqueId());
                        return;
                    }
                    // Skip periodic BossBar redraw while a click/rearm transition is in progress to avoid packet bursts
                    if (!s.awaitingForm || s.formScheduled) return;
                    renderMenu(p, s, false);
                });
            }
        }
    }

    void close(Player p) {
        if (p == null) return;
        Session s = sessions.remove(p.getUniqueId());
        if (s != null) {
            s.clickGen.incrementAndGet();
            s.formTicket.incrementAndGet();
            s.awaitingForm = false;
            s.formScheduled = false;
            dropExternal(p, s);
            GeyserFormBridge.closeForms(p.getUniqueId());
            hideBars(p, s);
            if (plugin.channel() != null) plugin.channel().setMenuHidden(p, false);
        }
    }

    void closeAll() {
        for (Map.Entry<UUID, Session> en : sessions.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null && p.isOnline()) {
                en.getValue().clickGen.incrementAndGet();
                en.getValue().formTicket.incrementAndGet();
                GeyserFormBridge.closeForms(p.getUniqueId());
                hideBars(p, en.getValue());
                if (plugin.channel() != null) plugin.channel().setMenuHidden(p, false);
            }
        }
        sessions.clear();
    }

    private void hideBars(Player p, Session s) {
        List<BossBar> copy = new ArrayList<>(s.bars);
        // Keep the KZH0 marker intact before removing: NEVER rename to Component.empty(),
        // because Geyser converts empty bossbar titles to whitespace (" "/"§r "), which would
        // bypass the KZH filter in boss_health_panel and flash pink vanilla bars during removal!
        Component hidden = Component.text(WIRE_HIDDEN);
        for (int i = 0; i < copy.size(); i++) {
            BossBar bar = copy.get(i);
            if (i >= s.lastFrames.size() || !WIRE_HIDDEN.equals(s.lastFrames.get(i))) {
                try { bar.name(hidden); } catch (Throwable ignored) {}
            }
        }
        s.bars.clear();
        s.lastFrames.clear();
        if (!copy.isEmpty() && p.isOnline()) {
            // Remove 1 tick after KZH0 name update so Bedrock hides both HUD slot & vanilla bar first
            Sched.entityLater(plugin, p, 1, () -> {
                if (!p.isOnline()) return;
                for (BossBar bar : copy) {
                    try { p.hideBossBar(bar); } catch (Throwable ignored) {}
                }
            });
        } else {
            for (BossBar bar : copy) {
                try { p.hideBossBar(bar); } catch (Throwable ignored) {}
            }
        }
    }

    private void blankBars(Session s) {
        Component hidden = Component.text(WIRE_HIDDEN);
        for (int i = 0; i < s.bars.size(); i++) {
            if (!WIRE_HIDDEN.equals(s.lastFrames.get(i))) {
                s.bars.get(i).name(hidden);
                s.lastFrames.set(i, WIRE_HIDDEN);
            }
        }
    }

    /** Diff-only BossBar sync: only sends UPDATE_TITLE for slots whose wire string actually changed. */
    private void applyFrames(Player p, Session s, List<String> frames) {
        int count = Math.min(frames.size(), MAX_HUD_SLOTS);
        for (int i = 0; i < count; i++) {
            String wire = frames.get(i);
            if (i < s.bars.size()) {
                if (!wire.equals(s.lastFrames.get(i))) {
                    s.bars.get(i).name(Component.text(wire));
                    s.lastFrames.set(i, wire);
                }
            } else {
                BossBar bar = BossBar.bossBar(Component.text(wire), 0.0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
                s.bars.add(bar);
                s.lastFrames.add(wire);
                p.showBossBar(bar);
            }
        }
        Component hidden = Component.text(WIRE_HIDDEN);
        for (int i = count; i < s.bars.size(); i++) {
            if (!WIRE_HIDDEN.equals(s.lastFrames.get(i))) {
                s.bars.get(i).name(hidden);
                s.lastFrames.set(i, WIRE_HIDDEN);
            }
        }
    }

    private static double scaleOf(MenuDef m) {
        if (m.bedrockScroll > 0) return Math.min(1.0, (480.0 - 2 * (SCROLL_BTN_W + 2)) / Math.max(1, m.width));
        double maxW = m.fullscreen ? 480.0 : BEDROCK_MAX_W;
        double maxH = m.fullscreen ? 270.0 : BEDROCK_MAX_H;
        return Math.min(1.0, Math.min(maxW / Math.max(1, m.width), maxH / Math.max(1, m.height)));
    }

    private static boolean hasThinScript(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0E00 && c <= 0x109F) return true;
        }
        return false;
    }

    char textKind(String align, double scale, String text) {
        String a = align == null ? "center" : align.trim().toLowerCase(Locale.ROOT);
        if (tinyTextSupported && scale <= 0.56 && !hasThinScript(text)) return "left".equals(a) ? 'l' : ("right".equals(a) ? 'y' : 'x');
        if (scale <= 0.85 && !hasThinScript(text)) return "left".equals(a) ? 't' : ("right".equals(a) ? 'r' : 'c');
        if (scale >= 1.2) return 'B';
        return "left".equals(a) ? 'T' : ("right".equals(a) ? 'R' : 'C');
    }

    private static double fontHeight(char kind) {
        return switch (kind) {
            case 'l', 'x', 'y' -> 5.0;
            case 't', 'c', 'r' -> 7.0;
            case 'B' -> 11.0;
            default -> 9.0;
        };
    }

    private static int lineCount(String s) {
        if (s == null || s.isEmpty()) return 1;
        int n = 1;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '\n') n++;
        return n;
    }

    private static char nearestBedrockColor(String hex) {
        if (hex == null) return 'f';
        String clean = hex.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        if (clean.length() != 6) return 'f';
        int rgb;
        try { rgb = Integer.parseInt(clean, 16); }
        catch (NumberFormatException ex) { return 'f'; }
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        final char[] codes = {'0','1','2','3','4','5','6','7','8','9','a','b','c','d','e','f'};
        final int[][] pal = {
            {0,0,0},{0,0,170},{0,170,0},{0,170,170},{170,0,0},{170,0,170},{255,170,0},{170,170,170},
            {85,85,85},{85,85,255},{85,255,85},{85,255,255},{255,85,85},{255,85,255},{255,255,85},{255,255,255}
        };
        int bestIdx = 15, bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < pal.length; i++) {
            int dr = r - pal[i][0], dg = g - pal[i][1], db = b - pal[i][2];
            int d = dr * dr + dg * dg + db * db;
            if (d < bestDist) { bestDist = d; bestIdx = i; }
        }
        return codes[bestIdx];
    }

    private String styledText(Player p, String raw, String hexColor) {
        String resolved = plugin.resolveText(p, raw == null ? "" : raw);
        if (resolved.isEmpty()) return "";
        if (plugin.bedrockHex() != null) resolved = plugin.bedrockHex().icons().swap(resolved);
        String hexOut = plugin.bedrockHex() != null ? plugin.bedrockHex().convertForHud(resolved) : null;
        String s = hexOut != null ? hexOut : Texts.section(resolved);
        if (s.isEmpty()) return "";
        // Always prefix with a § color code (even §f): Bedrock JSON UI's (#bossName - #hd)
        // coerces payloads starting with a digit or '-' (e.g. "1 / 1", "64", "-", "8 ชม. ที่แล้ว")
        // into numbers and blanks the label unless the string starts with a non-numeric char.
        if (s.charAt(0) != '\u00A7') {
            s = "\u00A7" + nearestBedrockColor(hexColor) + s;
        }
        return s;
    }

    void pauseForInput(Player p) {
        if (p == null) return;
        Session s = sessions.get(p.getUniqueId());
        if (s == null) return;
        s.openDropdownId = null;
        s.pausedForInput = true;
        s.awaitingForm = false;
        s.formScheduled = false;
        s.clickGen.incrementAndGet();
        s.formTicket.incrementAndGet();
        blankBars(s);
    }

    private String cleanTooltip(Player p, MenuDef.Element e) {
        if (e == null) return "";
        Component dynTip = plugin.dynamicTooltip(p, e.id);
        if (dynTip != null) {
            return formatBedrockTooltipComponent(dynTip);
        }
        if (e.tooltip == null || e.tooltip.isBlank()) return "";
        String raw = e.tooltip.trim();
        if (raw.toLowerCase(Locale.ROOT).startsWith("ah:")) {
            if (plugin.auctions() != null) {
                Component rich = plugin.auctions().richTooltip(p, raw.substring(3).trim());
                if (rich != null) return formatBedrockTooltipComponent(rich);
            }
            String sub = raw.substring(3).trim().toLowerCase(Locale.ROOT);
            if (sub.startsWith("slot:")) raw = "{ah_s" + sub.substring(5).trim() + "_tip}";
            else if ("selected".equals(sub)) raw = "{ah_sel_tip}";
        } else if (plugin.addons() != null) {
            Component addonTip = plugin.addons().resolveTooltip(p, raw);
            if (addonTip != null) return formatBedrockTooltipComponent(addonTip);
        }
        String resolved = plugin.resolveText(p, raw);
        if (resolved == null || resolved.isBlank()) return "";
        Component comp = Texts.component(resolved);
        return formatBedrockTooltipComponent(comp);
    }

    private static final net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer HEX_LEGACY =
            net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder()
                    .character('\u00A7')
                    .hexColors()
                    .useUnusualXRepeatedCharacterHexFormat()
                    .build();

    private String formatBedrockTooltipComponent(Component c) {
        if (c == null) return "";
        String legacy = HEX_LEGACY.serialize(c);
        if (legacy == null || legacy.isEmpty()) return "";
        BedrockHex hx = plugin.bedrockHex();
        boolean useHex = hx != null && hx.enabled();
        String[] rawLines = legacy.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        StringBuilder sb = new StringBuilder();
        int kept = 0;
        boolean prevBlank = false;
        for (String line : rawLines) {
            // Strip custom tooltip-art PUA glyphs BEFORE BedrockHex conversion so BedrockHex PUA glyphs stay intact!
            String cleaned = AuctionHook.stripPua(line).trim();
            String plain = cleaned.replaceAll("\u00A7x(\u00A7[0-9a-fA-F]){6}", "").replaceAll("\u00A7.", "").trim();
            if (plain.isEmpty()) {
                if (kept > 0 && !prevBlank && kept < 13) {
                    sb.append('\n');
                    prevBlank = true;
                    kept++;
                }
                continue;
            }
            if (kept >= 14) break;
            if (hx != null) cleaned = hx.icons().swap(cleaned);
            if (useHex) {
                try {
                    String conv = hx.convertForHud(cleaned);
                    if (conv != null && !conv.isEmpty()) cleaned = conv;
                } catch (Throwable ignored) {}
            }
            if (sb.length() > 0 && !prevBlank) sb.append('\n');
            sb.append(cleaned);
            prevBlank = false;
            kept++;
        }
        String res = sb.toString().trim();
        if (res.isEmpty()) return "";
        if (res.charAt(0) != '\u00A7') res = "\u00A7f" + res;
        return res;
    }

    private int resolveControlIndex(Player p, MenuDef.Element e) {
        List<String> vals = e.controlValues;
        if (vals == null || vals.isEmpty()) return 0;
        String raw = plugin.getSessionVar(p.getUniqueId(), e.varName, e.defaultValue);
        if (raw == null) raw = "";
        String t = raw.trim();
        for (int i = 0; i < vals.size(); i++) if (vals.get(i).equals(t)) return i;
        for (int i = 0; i < vals.size(); i++) if (vals.get(i).equalsIgnoreCase(t)) return i;
        if ("switch".equals(e.controlKind) || "checkbox".equals(e.controlKind)) {
            boolean on = "true".equalsIgnoreCase(t) || "1".equals(t) || "yes".equalsIgnoreCase(t) || "on".equalsIgnoreCase(t);
            int onIdx = vals.indexOf("on");
            if (on && onIdx >= 0) return onIdx;
        }
        return 0;
    }

    private static boolean overlaps(double ax, double ay, double aw, double ah,
                                    double bx, double by, double bw, double bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
    }

    private boolean hasMenuClosingOrNavAction(MenuDef.Element e) {
        if (e == null) return true;
        if (e.closeOnClick) return true;
        List<List<String>> lists = List.of(e.actions, e.onActions, e.offActions);
        for (List<String> list : lists) {
            if (list == null) continue;
            for (String raw : list) {
                if (raw == null) continue;
                String low = raw.trim().toLowerCase(Locale.ROOT);
                if (low.equals("close") || low.equals("back") || low.equals("next") || low.equals("prev")
                        || low.equals("ah:sellprompt") || low.equals("ah:action") || low.equals("ah:confirm_buy")
                        || low.startsWith("open:") || low.startsWith("server:") || low.startsWith("input:")
                        || low.startsWith("sk:")) {
                    return true;
                }
                int col = low.indexOf(':');
                if (col > 0 && plugin.addons() != null && plugin.addons().hasAction(low.substring(0, col))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Only clickable hitboxes with conditional visibility prevent 0-tick Netty fastRearm. */
    private static boolean hasConditionalHitbox(MenuDef menu) {
        for (MenuDef.Element e : menu.elements) {
            if (e.visibility != null && !e.visibility.isEmpty()
                    && (e.type == MenuDef.Type.BUTTON || e.type == MenuDef.Type.INPUT || e.type == MenuDef.Type.CONTROL)) {
                return true;
            }
        }
        return false;
    }

    /** Adds a layer, moved by the page's scroll position; left out when it is not wholly in view. */
    private static void put(List<String> frames, double[] clip, char kind, double x, double y, double w, double h, String payload) {
        if (clip != null) {
            y -= clip[0];
            if (y < clip[1] - 0.5 || y + h > clip[2] + 0.5) return;
        }
        frames.add(encodeLayer(kind, x, y, w, h, payload));
    }

    private static void scrollButton(List<String> frames, List<HitTarget> targets, double x, double y, double w, double h,
                                     String label, String dir) {
        frames.add(encodeLayer('I', x, y, w, h, "textures/kz_bhud/input_bg"));
        frames.add(encodeLayer('C', x, y + (h - 9) / 2, w, 9, label));
        targets.add(new HitTarget("scroll", null, dir, "", x, y, w, h, "", false));
    }

    /** Computes live centered curved-fan (dx, dy) offsets in GUI px for every fan-group so hidden cards pack with zero gaps. */
    private Map<String, double[]> computeFanOffsets(Player p, MenuDef menu) {
        Map<String, List<MenuDef.Element>> groups = new java.util.LinkedHashMap<>();
        for (MenuDef.Element e : menu.elements) {
            if (e.fanGroup != null && !e.fanGroup.isEmpty()) {
                groups.computeIfAbsent(e.fanGroup, k -> new ArrayList<>()).add(e);
            }
        }
        if (groups.isEmpty()) return Map.of();
        Map<String, double[]> offsets = new java.util.HashMap<>();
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
            double maxU = (total - 1.0) / 2.0;
            double arcDrop = maxU > 0.01 ? (maxY - minY) / (maxU * maxU) : 0.0;

            List<MenuDef.Element> active = new ArrayList<>();
            for (MenuDef.Element e : grp) {
                boolean vis = ConditionEval.all(plugin, p, e.visibility);
                if (!vis) {
                    for (MenuDef.Element ch : menu.elements) {
                        if (e.id.equals(ch.parent) && ConditionEval.all(plugin, p, ch.visibility)) {
                            vis = true;
                            break;
                        }
                    }
                }
                if (vis) active.add(e);
            }
            int n = active.size();
            for (int i = 0; i < n; i++) {
                MenuDef.Element e = active.get(i);
                double u = i - (n - 1.0) / 2.0;
                double tgtX = centerX + u * spacing - e.w / 2.0;
                double tgtY = minY + u * u * arcDrop;
                offsets.put(e.id, new double[]{ tgtX - e.x, tgtY - e.y });
            }
        }
        return offsets;
    }

    /**
     * A page of gs_steady.js. Every button and live text keeps its own bar, so a press changes only the names that differ,
     * and the form gets the same markers without the words: a button that is hidden cannot be pressed.
     */
    private void renderPage(Player p, Session s, MenuDef menu) {
        String[] texts = new String[Math.max(0, menu.bedrockSlots)], pictures = new String[texts.length];
        plugin.bedrock().slotTexts(p, menu, texts, pictures);
        List<String> frames = new ArrayList<>(texts.length + 1), buttons = new ArrayList<>(texts.length);
        List<HitTarget> targets = new ArrayList<>(texts.length);
        frames.add(WIRE_PAGE + menu.bedrockSteady);
        for (int i = 0; i < texts.length; i++) {
            MenuDef.Element e = menu.bySlot(i);
            boolean shown = e != null && texts[i].startsWith("kzs"), picture = e != null && e.type == MenuDef.Type.ITEM;
            String path = pictures[i] == null ? "" : pictures[i];
            // Geyser doubles a percent sign in a bar's name: the wide one looks the same and stays single
            frames.add(!shown || picture && path.isBlank() ? WIRE_HIDDEN : WIRE_SLOT + (picture ? texts[i] + path : texts[i].replace('%', '\uFF05')));
            boolean button = shown && e.type == MenuDef.Type.BUTTON;
            buttons.add(button ? texts[i].substring(0, texts[i].indexOf('|') + 1) : String.format("kzh%02d|", i));
            targets.add(button ? new HitTarget("btn", e, "", "", 0, 0, 0, 0, "", false) : NOTHING);
        }
        applyFrames(p, s, frames);
        s.targets = List.copyOf(targets);
        s.encodedButtons = List.copyOf(buttons);
    }

    private void renderMenu(Player p, Session s, boolean sendForm) {
        MenuDef menu = s.menu;
        if (menu == null) return;
        if (!menu.bedrockSteady.isEmpty()) {
            renderPage(p, s, menu);
            if (sendForm) sendMenuClickForm(p, s);
            return;
        }
        double k = scaleOf(menu);
        double ox = -(menu.width * k) / 2.0;
        // Shift slightly upward on Bedrock so bottom action buttons stay clear of mobile touch hotbars
        double oy = -(menu.height * k) / 2.0 - 6.0;
        // A tall page shows a window of whole strips: {how far it is moved up, top, bottom}
        double[] clip = null;
        double viewH = 0;
        if (menu.bedrockScroll > 0) {
            int strip = menu.bedrockScroll;
            viewH = Math.min(menu.height, Math.max(2, Math.floor(SCROLL_VIEW_H / k / strip)) * strip);
            int max = (int) Math.ceil(Math.max(0, menu.height - viewH) / strip) * strip;
            s.scroll = Math.max(0, Math.min(s.scroll, max));
            oy = -(viewH * k) / 2.0 - 6.0;
            clip = new double[]{s.scroll * k, oy, oy + viewH * k};
        }
        boolean allowFast = s.openDropdownId == null && !hasConditionalHitbox(menu);

        List<String> frames = new ArrayList<>();
        List<HitTarget> rawTargets = new ArrayList<>();
        if (menu.fullscreen && menu.backdropAlpha >= 0.9) {
            frames.add(encodeLayer('I', -1000.0, -600.0, 2000.0, 1200.0, "textures/kz_bhud/solid_dark"));
        }
        boolean hasSheet = menu.bedrockSheet != null && !menu.bedrockSheet.isEmpty();
        if (hasSheet) {
            if (clip == null) {
                frames.add(encodeLayer('S', ox, oy, menu.width * k, menu.height * k, menu.bedrockSheet));
            } else {
                int strip = menu.bedrockScroll;
                for (int i = 0; i * strip < menu.height; i++) {
                    put(frames, clip, 'S', ox, oy + i * strip * k, menu.width * k,
                            Math.min(strip, menu.height - i * strip) * k, menu.bedrockSheet + "_" + i);
                }
            }
        }

        Map<String, double[]> fanOffsets = computeFanOffsets(p, menu);

        // Track active expanded dropdown popup to render on top + occlude underlying hitboxes
        MenuDef.Element openDdEl = null;
        MenuDef.DlgPopup openDdPop = null;
        int openDdIdx = 0;

        for (MenuDef.Element e : menu.elements) {
            if (!ConditionEval.all(plugin, p, e.visibility)) {
                // Pin conditional non-fan ITEM slots (e.g. socket icons) in-place with WIRE_HIDDEN
                // so toggling them never shifts 20+ later BossBar indices on Bedrock.
                if (e.type == MenuDef.Type.ITEM && (e.fanGroup == null || e.fanGroup.isEmpty())
                        && (e.parent == null || e.parent.isEmpty())) {
                    frames.add(WIRE_HIDDEN);
                }
                continue;
            }
            double[] fanOff = null;
            if (!fanOffsets.isEmpty()) {
                if (e.fanGroup != null && !e.fanGroup.isEmpty()) fanOff = fanOffsets.get(e.id);
                else if (e.parent != null && !e.parent.isEmpty()) fanOff = fanOffsets.get(e.parent);
            }
            double fx = fanOff != null ? fanOff[0] : 0.0;
            double fy = fanOff != null ? fanOff[1] : 0.0;
            double ex = ox + (e.x + fx) * k;
            double ey = oy + (e.y + fy) * k;
            double ew = Math.max(1.0, e.w * k);
            double eh = Math.max(1.0, e.h * k);

            if (hasSheet && e.bedrockBaked) {
                if (e.type == MenuDef.Type.BUTTON) {
                    boolean fastBtn = allowFast && !hasMenuClosingOrNavAction(e);
                    rawTargets.add(new HitTarget("btn", e, "", "", ex, ey, ew, eh, cleanTooltip(p, e), fastBtn));
                } else if (e.type == MenuDef.Type.ITEM) {
                    org.bukkit.inventory.ItemStack dynStack = plugin.dynamicItem(p, e.id);
                    if (dynStack != null && !dynStack.getType().isAir()) {
                        String tex = Items.bedrockTextureOfStack(plugin, dynStack);
                        if (tex != null && !tex.isEmpty()) put(frames, clip, 'I', ex, ey, ew, eh, tex);
                    }
                }
                continue;
            }

            switch (e.type) {
                case IMAGE -> {
                    if (!e.bedrockImage.isEmpty()) {
                        put(frames, clip, 'I', ex, ey, ew, eh, e.bedrockImage);
                    }
                }
                case ITEM -> {
                    org.bukkit.inventory.ItemStack dynStack = plugin.dynamicItem(p, e.id);
                    String tex = (dynStack != null && !dynStack.getType().isAir())
                            ? Items.bedrockTextureOfStack(plugin, dynStack)
                            : ((e.bedrockTexture != null && !e.bedrockTexture.isEmpty())
                                    ? e.bedrockTexture
                                    : Items.bedrockTextureOf(plugin, p, e.item));
                    if (tex != null && !tex.isEmpty()) {
                        put(frames, clip, 'I', ex, ey, ew, eh, tex);
                    }
                }
                case PLAYER_HEAD -> {
                    put(frames, clip, 'H', ex, ey, ew, eh, "");
                }
                case TEXT -> {
                    String dyn = plugin.dynamicText(p, e.id);
                    String txt = styledText(p, dyn != null ? dyn : e.text, e.color);
                    if (!txt.isEmpty()) {
                        char tk = textKind(e.align, e.scale * k, txt);
                        double ly = ey + Math.max(0.0, (eh - fontHeight(tk) * lineCount(txt)) / 2.0);
                        put(frames, clip, tk, ex, ly, ew, eh, txt);
                    }
                }
                case BUTTON -> {
                    if (!(hasSheet && e.bedrockBakedBg)) {
                        String tex = e.bedrockImage;
                        if (e.isToggle() && !plugin.getToggle(p, e) && !e.bedrockOffImage.isEmpty()) {
                            tex = e.bedrockOffImage;
                        }
                        if (!tex.isEmpty()) {
                            put(frames, clip, 'I', ex, ey, ew, eh, tex);
                        }
                    }
                    String dyn = plugin.dynamicText(p, e.id);
                    String lbl = styledText(p, dyn != null ? dyn : e.label, e.labelColor);
                    if (!lbl.isEmpty()) {
                        char tk = textKind("center", e.labelScale * k, lbl);
                        double ly = ey + Math.max(0.0, (eh - fontHeight(tk) * lineCount(lbl)) / 2.0);
                        put(frames, clip, tk, ex, ly, ew, eh, lbl);
                    }
                    boolean fastBtn = allowFast && !hasMenuClosingOrNavAction(e);
                    rawTargets.add(new HitTarget("btn", e, "", "", ex, ey, ew, eh, cleanTooltip(p, e), fastBtn));
                }
                case INPUT -> {
                    put(frames, clip, 'I', ex, ey, ew, eh, "textures/kz_bhud/input_bg");
                    String dyn = plugin.dynamicText(p, e.id);
                    String cur = plugin.getSessionVar(p.getUniqueId(), e.varName, e.defaultValue);
                    boolean empty = (cur == null || cur.isEmpty()) && dyn == null;
                    String raw = dyn != null ? dyn
                            : (empty ? (e.placeholder != null ? e.placeholder : "")
                                     : ((e.prefix != null ? e.prefix : "") + cur + (e.suffix != null ? e.suffix : "")));
                    String txt = styledText(p, raw, empty ? "#8a9ab5" : e.textColor);
                    if (!txt.isEmpty()) {
                        char tk = textKind(e.align, e.scale * k, txt);
                        double pad = "left".equalsIgnoreCase(e.align) ? 4.0 * k : 0.0;
                        double ly = ey + Math.max(0.0, (eh - fontHeight(tk)) / 2.0);
                        put(frames, clip, tk, ex + pad, ly, Math.max(1.0, ew - pad * 2.0), eh, txt);
                    }
                    rawTargets.add(new HitTarget("input", e, "", "", ex, ey, ew, eh, cleanTooltip(p, e), false));
                }
                case CONTROL -> {
                    int curIdx = resolveControlIndex(p, e);
                    if (e.bedrockControl != null && !e.bedrockControl.texPrefix().isEmpty()) {
                        put(frames, clip, 'S', ex, ey, ew, eh, e.bedrockControl.texPrefix() + "_s" + curIdx);
                    }
                    String tip = cleanTooltip(p, e);
                    boolean baseFastCtrl = allowFast && !hasMenuClosingOrNavAction(e);
                    if (e.dlgControl != null && !e.dlgControl.zones().isEmpty()) {
                        for (MenuDef.DlgZone z : e.dlgControl.zones()) {
                            boolean fastZone = baseFastCtrl && !"dropdown".equals(z.op());
                            rawTargets.add(new HitTarget(
                                    "ctrl", e, z.op(), z.val(),
                                    ox + z.x() * k, oy + z.y() * k,
                                    Math.max(1.0, z.w() * k), Math.max(1.0, z.h() * k),
                                    tip, fastZone
                            ));
                        }
                        if ("dropdown".equals(e.controlKind) && e.id.equals(s.openDropdownId)
                                && e.dlgControl.popup() != null && e.bedrockControl != null) {
                            openDdEl = e;
                            openDdPop = e.dlgControl.popup();
                            openDdIdx = curIdx;
                        }
                    } else {
                        rawTargets.add(new HitTarget("ctrl", e, "toggle", "", ex, ey, ew, eh, tip, baseFastCtrl));
                    }
                }
                default -> {}
            }
        }

        // Render expanded dropdown popup ON TOP of everything and filter occluded hitboxes
        List<HitTarget> finalTargets = new ArrayList<>(rawTargets.size() + 8);
        if (openDdEl != null && openDdPop != null) {
            double px = ox + openDdPop.x() * k;
            double py = oy + openDdPop.y() * k;
            double pw = Math.max(1.0, openDdPop.w() * k);
            double ph = Math.max(1.0, openDdPop.h() * k);
            put(frames, clip, 'S', px, py, pw, ph, openDdEl.bedrockControl.texPrefix() + "_pop_s" + openDdIdx);
            for (HitTarget ht : rawTargets) {
                if (!overlaps(ht.x, ht.y, ht.w, ht.h, px, py, pw, ph)) {
                    finalTargets.add(ht);
                }
            }
            for (MenuDef.DlgPopupItem it : openDdPop.items()) {
                finalTargets.add(new HitTarget(
                        "dd_opt", openDdEl, "set", it.value(),
                        px, oy + it.y() * k, pw, Math.max(1.0, it.h() * k),
                        "", false
                ));
            }
        } else {
            finalTargets.addAll(rawTargets);
        }

        if (clip != null) {
            List<HitTarget> shown = new ArrayList<>(finalTargets.size() + 2);
            for (HitTarget ht : finalTargets) {
                double y0 = Math.max(ht.y - clip[0], clip[1]), y1 = Math.min(ht.y + ht.h - clip[0], clip[2]);
                if (y1 - y0 >= Math.min(4.0, ht.h * 0.5)) {
                    shown.add(new HitTarget(ht.kind, ht.el, ht.op, ht.val, ht.x, y0, ht.w, y1 - y0, ht.tooltip, ht.fastRearm));
                }
            }
            double sx = ox + menu.width * k + 2, sw = SCROLL_BTN_W, sh = 40;
            if (s.scroll > 0) scrollButton(frames, shown, sx, clip[1], sw, sh, "\u00A7f\u25B2", "-1");
            if (s.scroll + viewH < menu.height) scrollButton(frames, shown, sx, clip[2] - sh, sw, sh, "\u00A7f\u25BC", "1");
            finalTargets = shown;
        }

        applyFrames(p, s, frames);
        List<HitTarget> immutableTargets = List.copyOf(finalTargets);
        List<String> enc = new ArrayList<>(immutableTargets.size());
        for (HitTarget ht : immutableTargets) enc.add(encodeButton(ht.x, ht.y, ht.w, ht.h, ht.tooltip));
        List<String> immutableEnc = List.copyOf(enc);
        boolean changed = !immutableEnc.equals(s.encodedButtons);
        s.targets = immutableTargets;
        if (changed) s.encodedButtons = immutableEnc;
        if (sendForm) {
            sendMenuClickForm(p, s);
        }
    }

    /**
     * Single-flight debounced form scheduler. Cancels any earlier pending form send and waits
     * {@code delayTicks} before opening the next invisible click-catcher so Bedrock finishes
     * tearing down the previous form screen without triggering USER_BUSY or UI deadlocks.
     */
    private void scheduleClickForm(Player p, Session s, long delayTicks) {
        MenuDef menu = s.menu;
        if (menu == null || !p.isOnline()) return;
        long ticket = s.formTicket.incrementAndGet();
        s.formScheduled = true;
        s.lastActivityAtMs = System.currentTimeMillis();
        Runnable task = () -> {
            if (!p.isOnline() || sessions.get(p.getUniqueId()) != s || s.menu != menu
                    || s.pausedForInput || s.formTicket.get() != ticket) {
                return;
            }
            s.formScheduled = false;
            sendMenuClickForm(p, s);
        };
        if (delayTicks <= 0) Sched.entity(plugin, p, task);
        else Sched.entityLater(plugin, p, delayTicks, task);
    }

    /** Sends the invisible click-catcher SimpleForm on Geyser's event loop (thread-safe with FormCache). */
    private void sendMenuClickForm(Player p, Session s) {
        MenuDef menu = s.menu;
        if (menu == null || !p.isOnline() || sessions.get(p.getUniqueId()) != s || s.pausedForInput) return;
        s.formScheduled = false;
        long gen = s.clickGen.incrementAndGet();
        long nowMs = System.currentTimeMillis();
        s.lastFormSentAtMs = nowMs;
        s.lastActivityAtMs = nowMs;
        s.awaitingForm = true;
        List<String> buttons = s.encodedButtons;
        boolean steady = !menu.bedrockSteady.isEmpty();
        Object form = Forms.build(steady ? menu.bedrockTouchTitle : FORM_PREFIX + menu.id, buttons,
                id -> {
                    s.awaitingForm = false;
                    s.formRetries = 0;
                    s.lastActivityAtMs = System.currentTimeMillis();
                    Sched.entity(plugin, p, () -> handleMenuClick(p, s, menu, gen, id));
                },
                () -> Sched.entity(plugin, p, () -> {
                    if (sessions.get(p.getUniqueId()) != s || s.clickGen.get() != gen || s.pausedForInput) return;
                    s.awaitingForm = false;
                    long elapsed = System.currentTimeMillis() - s.lastFormSentAtMs;
                    // Bedrock rejects forms with USER_BUSY inside ~250ms when the previous screen is still popping;
                    // auto-retry up to 2 times with 250ms backoff instead of dropping or stranding the HUD.
                    // A steady page is pressed again and again: it asks sooner and more often
                    if (elapsed < 250L && s.formRetries < (steady ? 5 : 2)) {
                        s.formRetries++;
                        scheduleClickForm(p, s, steady ? 2 : 5);
                        return;
                    }
                    close(p);
                    plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BEDROCK_DISMISSED, true);
                    plugin.clearBedrockSession(p.getUniqueId());
                }));
        if (!sendFormSafe(p.getUniqueId(), form)) {
            s.awaitingForm = false;
            Sched.entity(plugin, p, () -> {
                if (sessions.get(p.getUniqueId()) == s) {
                    close(p);
                    plugin.clearBedrockSession(p.getUniqueId());
                }
            });
        }
    }

    private boolean sendFormSafe(UUID id, Object form) {
        Boolean sent = GeyserFormBridge.sendForm(id, form);
        if (sent != null) return sent;
        return plugin.bedrock() != null && plugin.bedrock().sendForm(id, form);
    }

    private void handleMenuClick(Player p, Session s, MenuDef clickMenu, long expectedGen, int id) {
        if (!p.isOnline() || sessions.get(p.getUniqueId()) != s || s.menu != clickMenu) return;
        if (expectedGen >= 0 && s.clickGen.get() != expectedGen) return;
        try {
            List<HitTarget> curTargets = s.targets;
            if (id < 0 || id >= curTargets.size() || curTargets.get(id) == NOTHING) {
                renderMenu(p, s, false);
                scheduleClickForm(p, s, 2);
                return;
            }
            MenuDef menu = s.menu;
            HitTarget ht = curTargets.get(id);
            MenuDef.Element el = ht.el;
            MenuDef.Studio st = plugin.studioOf(menu);

            if ("scroll".equals(ht.kind)) {
                s.scroll += ("1".equals(ht.op) ? 2 : -2) * menu.bedrockScroll;
                renderMenu(p, s, false);
                scheduleClickForm(p, s, 2);
                return;
            }

            if ("dd_opt".equals(ht.kind)) {
                s.openDropdownId = null;
                Actions.playSound(p, st != null ? st.clickSound : "");
                plugin.setControlValue(p, el, ht.val);
                finishMenuAction(p, s, el);
                return;
            }

            if ("ctrl".equals(ht.kind)) {
                Actions.playSound(p, st != null ? st.clickSound : "");
                if ("dropdown".equals(ht.op)) {
                    s.openDropdownId = el.id.equals(s.openDropdownId) ? null : el.id;
                    renderMenu(p, s, false);
                    scheduleClickForm(p, s, 2);
                    return;
                }
                s.openDropdownId = null;
                List<String> vals = el.controlValues;
                if (vals != null && !vals.isEmpty()) {
                    int curIdx = resolveControlIndex(p, el);
                    String cur = vals.get(curIdx);
                    String next = switch (ht.op) {
                        case "prev" -> vals.get(Math.max(0, curIdx - 1));
                        case "next" -> vals.get(Math.min(vals.size() - 1, curIdx + 1));
                        case "toggle" -> "on".equals(cur) && vals.contains("off") ? "off"
                                : (vals.contains("on") ? "on" : vals.get((curIdx + 1) % vals.size()));
                        default -> (ht.val != null && !ht.val.isEmpty()) ? ht.val : cur;
                    };
                    plugin.setControlValue(p, el, next);
                }
                finishMenuAction(p, s, el);
                return;
            }

            if ("input".equals(ht.kind)) {
                s.openDropdownId = null;
                s.pausedForInput = true;
                s.awaitingForm = false;
                s.formScheduled = false;
                s.clickGen.incrementAndGet();
                s.formTicket.incrementAndGet();
                blankBars(s);
                Actions.playSound(p, st != null ? st.clickSound : "");
                plugin.bedrock().openInputForm(p, menu, el);
                return;
            }

            if ("btn".equals(ht.kind)) {
                s.openDropdownId = null;
                Actions.playSound(p, st != null ? st.clickSound : "");
                Actions.After after = Actions.run(plugin, p, menu, el, true);
                if (sessions.get(p.getUniqueId()) != s || s.menu != menu) return;
                if (after == Actions.After.CLOSE) {
                    close(p);
                    plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BUTTON_CLOSE, true);
                    plugin.clearBedrockSession(p.getUniqueId());
                } else if (after == Actions.After.STAY) {
                    renderMenu(p, s, false);
                    scheduleClickForm(p, s, menu.bedrockSteady.isEmpty() ? 2 : 1);
                    if (hasMenuClosingOrNavAction(el)) {
                        Sched.entityLater(plugin, p, 4, () -> {
                            if (p.isOnline() && sessions.get(p.getUniqueId()) == s && s.menu == menu && !s.pausedForInput) {
                                renderMenu(p, s, false);
                            }
                        });
                    }
                } else if (after == Actions.After.OPENED_OTHER) {
                    // Safety net: if a navigation/sub-form action fails to open anything within 8 ticks,
                    // re-arm the current menu instead of leaving BossBars frozen with no active form.
                    long navGen = s.clickGen.get();
                    Sched.entityLater(plugin, p, 8, () -> {
                        if (p.isOnline() && sessions.get(p.getUniqueId()) == s && s.menu == menu
                                && s.clickGen.get() == navGen && !s.pausedForInput && !s.awaitingForm && !s.formScheduled) {
                            renderMenu(p, s, false);
                            scheduleClickForm(p, s, 1);
                        }
                    });
                }
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("[BedrockHudMenus] Error handling click in menu '"
                    + (clickMenu != null ? clickMenu.id : "?") + "': " + t);
            if (p.isOnline() && sessions.get(p.getUniqueId()) == s && !s.pausedForInput) {
                scheduleClickForm(p, s, 2);
            }
        }
    }

    private void finishMenuAction(Player p, Session s, MenuDef.Element el) {
        MenuDef menu = s.menu;
        boolean hasActs = !el.actions.isEmpty() || !el.onActions.isEmpty() || !el.offActions.isEmpty();
        Actions.After after = hasActs ? Actions.run(plugin, p, menu, el, true) : Actions.After.STAY;
        if (sessions.get(p.getUniqueId()) != s || s.menu != menu) return;
        if (after == Actions.After.CLOSE) {
            close(p);
            plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BUTTON_CLOSE, true);
            plugin.clearBedrockSession(p.getUniqueId());
        } else if (after == Actions.After.STAY) {
            renderMenu(p, s, false);
            scheduleClickForm(p, s, 2);
        } else if (after == Actions.After.OPENED_OTHER) {
            long navGen = s.clickGen.get();
            Sched.entityLater(plugin, p, 8, () -> {
                if (p.isOnline() && sessions.get(p.getUniqueId()) == s && s.menu == menu
                        && s.clickGen.get() == navGen && !s.pausedForInput && !s.awaitingForm && !s.formScheduled) {
                    renderMenu(p, s, false);
                    scheduleClickForm(p, s, 1);
                }
            });
        }
    }

    /* ───────────────────── Phase 0 Diagnostic POC (/kcore bhudtest) ───────────────────── */

    void openPoc(Player p) {
        if (p == null || !p.isOnline()) return;
        if (plugin.bedrock() == null || !plugin.bedrock().canSendForms()) {
            p.sendMessage(Texts.component("&cBedrock forms bridge is not available."));
            return;
        }
        close(p);
        Session s = new Session(new ArrayList<>());
        s.isPoc = true;
        sessions.put(p.getUniqueId(), s);
        syncPocBars(p, s);
        sendPocClickForm(p, s);
    }

    private void syncPocBars(Player p, Session s) {
        final double ox = -160.0, oy = -90.0;
        String qName = s.pocQuality == 0 ? "Low" : (s.pocQuality == 1 ? "Med" : "High");
        String status = "\u00A77Count: \u00A7b" + s.pocCount
                + "  \u00A78|  \u00A77Alert: " + (s.pocAlert ? "\u00A7aON" : "\u00A7cOFF")
                + "  \u00A78|  \u00A77Quality: \u00A7e" + qName;
        List<String> frames = List.of(
                encodeLayer('I', ox, oy, 320, 180, "textures/kz_bhud/bg"),
                encodeLayer('I', ox, oy, 320, 24, "textures/kz_bhud/hdr"),
                encodeLayer('T', ox + 10, oy + 7, 260, 12, "\u00A7e\u00A7lKAIZER DYNAMIC HUD \u00A77(Phase 0)"),
                encodeLayer('I', ox + 294, oy + 2, 22, 20, "textures/kz_bhud/btn_red"),
                encodeLayer('C', ox + 294, oy + 7, 22, 12, "\u00A7f\u00A7lX"),
                encodeLayer('T', ox + 14, oy + 34, 292, 12, status),
                encodeLayer('T', ox + 14, oy + 62, 110, 12, "\u00A7fStep Counter"),
                encodeLayer('I', ox + 168, oy + 56, 32, 22, "textures/kz_bhud/btn_off"),
                encodeLayer('C', ox + 168, oy + 62, 32, 12, "\u00A7f-"),
                encodeLayer('C', ox + 206, oy + 62, 46, 12, "\u00A7b\u00A7l" + s.pocCount + "x"),
                encodeLayer('I', ox + 258, oy + 56, 32, 22, "textures/kz_bhud/btn_off"),
                encodeLayer('C', ox + 258, oy + 62, 32, 12, "\u00A7f+"),
                encodeLayer('T', ox + 14, oy + 96, 140, 12, "\u00A7fSale Alerts"),
                encodeLayer('I', ox + 226, oy + 90, 64, 22, s.pocAlert ? "textures/kz_bhud/sw_on" : "textures/kz_bhud/sw_off"),
                encodeLayer('C', ox + 226, oy + 96, 64, 12, s.pocAlert ? "\u00A7f\u00A7lON" : "\u00A77OFF"),
                encodeLayer('T', ox + 14, oy + 130, 110, 12, "\u00A7fRender Quality"),
                encodeLayer('I', ox + 150, oy + 124, 44, 22, s.pocQuality == 0 ? "textures/kz_bhud/btn_on" : "textures/kz_bhud/btn_off"),
                encodeLayer('C', ox + 150, oy + 130, 44, 12, s.pocQuality == 0 ? "\u00A7f\u00A7lLow" : "\u00A77Low"),
                encodeLayer('I', ox + 198, oy + 124, 44, 22, s.pocQuality == 1 ? "textures/kz_bhud/btn_on" : "textures/kz_bhud/btn_off"),
                encodeLayer('C', ox + 198, oy + 130, 44, 12, s.pocQuality == 1 ? "\u00A7f\u00A7lMed" : "\u00A77Med"),
                encodeLayer('I', ox + 246, oy + 124, 44, 22, s.pocQuality == 2 ? "textures/kz_bhud/btn_on" : "textures/kz_bhud/btn_off"),
                encodeLayer('C', ox + 246, oy + 130, 44, 12, s.pocQuality == 2 ? "\u00A7f\u00A7lHigh" : "\u00A77High")
        );
        applyFrames(p, s, frames);
    }

    private void sendPocClickForm(Player p, Session s) {
        final double ox = -160.0, oy = -90.0;
        long gen = s.clickGen.incrementAndGet();
        List<String> buttons = List.of(
                encodeButton(ox + 294, oy + 2, 22, 20, "Close Menu"),
                encodeButton(ox + 168, oy + 56, 32, 22, "Decrease Count"),
                encodeButton(ox + 258, oy + 56, 32, 22, "Increase Count"),
                encodeButton(ox + 226, oy + 90, 64, 22, "Toggle Sale Alerts"),
                encodeButton(ox + 150, oy + 124, 44, 22, "Set Quality: Low"),
                encodeButton(ox + 198, oy + 124, 44, 22, "Set Quality: Med"),
                encodeButton(ox + 246, oy + 124, 44, 22, "Set Quality: High")
        );
        Object form = Forms.build(FORM_PREFIX + "poc", buttons,
                id -> Sched.entity(plugin, p, () -> {
                    if (!p.isOnline() || sessions.get(p.getUniqueId()) != s) return;
                    if (id == 0) { close(p); return; }
                    switch (id) {
                        case 1 -> s.pocCount = Math.max(1, s.pocCount - 1);
                        case 2 -> s.pocCount = Math.min(99, s.pocCount + 1);
                        case 3 -> s.pocAlert = !s.pocAlert;
                        case 4 -> s.pocQuality = 0;
                        case 5 -> s.pocQuality = 1;
                        case 6 -> s.pocQuality = 2;
                        default -> {}
                    }
                    Actions.playSound(p, "minecraft:ui.button.click");
                    syncPocBars(p, s);
                    Sched.entityLater(plugin, p, 2, () -> {
                        if (p.isOnline() && sessions.get(p.getUniqueId()) == s && s.isPoc) sendPocClickForm(p, s);
                    });
                }),
                () -> Sched.entity(plugin, p, () -> {
                    if (sessions.get(p.getUniqueId()) == s && s.clickGen.get() == gen) close(p);
                }));
        if (!sendFormSafe(p.getUniqueId(), form)) close(p);
    }

    /**
     * Thread-safe local Geyser FormCache helper (reflection-isolated so proxy/non-Geyser servers never fail).
     * Serializes {@code sendForm} and {@code closeForm} onto Geyser's own Netty event loop so Geyser's
     * non-thread-safe {@code FormCache.forms} map is never concurrently mutated by Paper's main thread.
     */
    private static final class GeyserFormBridge {
        private static volatile boolean checked;
        private static java.lang.reflect.Method apiMethod;
        private static java.lang.reflect.Method connByUuid;
        private static java.lang.reflect.Method executeInEventLoop;
        private static java.lang.reflect.Method sendFormMethod;
        private static java.lang.reflect.Method closeFormMethod;
        private static java.lang.reflect.Method hasFormOpenMethod;
        private static Class<?> geyserFormClass;
        private static java.lang.reflect.Method fgInstanceMethod;
        private static java.lang.reflect.Method fgCloseFormMethod;

        private static void initOnce() {
            if (checked) return;
            checked = true;
            try {
                Class<?> apiCls = Class.forName("org.geysermc.geyser.api.GeyserApi");
                apiMethod = apiCls.getMethod("api");
                connByUuid = apiCls.getMethod("connectionByUuid", UUID.class);
                Class<?> connCls = Class.forName("org.geysermc.geyser.api.connection.GeyserConnection");
                closeFormMethod = connCls.getMethod("closeForm");
                hasFormOpenMethod = connCls.getMethod("hasFormOpen");
                Class<?> sessCls = Class.forName("org.geysermc.geyser.session.GeyserSession");
                ClassLoader gcl = sessCls.getClassLoader();
                geyserFormClass = Class.forName("org.geysermc.cumulus.form.Form", false, gcl);
                executeInEventLoop = sessCls.getMethod("executeInEventLoop", Runnable.class);
                sendFormMethod = sessCls.getMethod("sendForm", geyserFormClass);
            } catch (Throwable ignored) {
                apiMethod = null;
            }
            try {
                Class<?> fgCls = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                fgInstanceMethod = fgCls.getMethod("getInstance");
                fgCloseFormMethod = fgCls.getMethod("closeForm", UUID.class);
            } catch (Throwable ignored) {
                fgInstanceMethod = null;
            }
        }

        private static Object sessionOf(UUID id) {
            if (id == null) return null;
            initOnce();
            if (apiMethod == null || connByUuid == null) return null;
            try {
                Object api = apiMethod.invoke(null);
                return api != null ? connByUuid.invoke(api, id) : null;
            } catch (Throwable ignored) {
                return null;
            }
        }

        /** Returns Boolean.TRUE/FALSE if handled on local Geyser event loop, or null to fall back to Floodgate/API. */
        static Boolean sendForm(UUID id, Object form) {
            Object sess = sessionOf(id);
            if (sess == null || executeInEventLoop == null || sendFormMethod == null
                    || geyserFormClass == null || !geyserFormClass.isInstance(form)) {
                return null;
            }
            try {
                Runnable r = () -> {
                    try {
                        sendFormMethod.invoke(sess, form);
                    } catch (Throwable ignored) {}
                };
                executeInEventLoop.invoke(sess, r);
                return Boolean.TRUE;
            } catch (Throwable ignored) {
                return null;
            }
        }

        static void closeForms(UUID id) {
            Object sess = sessionOf(id);
            if (sess != null && closeFormMethod != null) {
                try {
                    Runnable r = () -> {
                        try {
                            closeFormMethod.invoke(sess);
                        } catch (Throwable ignored) {}
                    };
                    if (executeInEventLoop != null) executeInEventLoop.invoke(sess, r);
                    else r.run();
                    return;
                } catch (Throwable ignored) {}
            }
            initOnce();
            if (fgInstanceMethod != null && fgCloseFormMethod != null && id != null) {
                try {
                    Object fg = fgInstanceMethod.invoke(null);
                    if (fg != null) fgCloseFormMethod.invoke(fg, id);
                } catch (Throwable ignored) {}
            }
        }

        static boolean isFormDefinitelyClosed(UUID id) {
            Object sess = sessionOf(id);
            if (sess == null || hasFormOpenMethod == null) return false;
            try {
                return !Boolean.TRUE.equals(hasFormOpenMethod.invoke(sess));
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    /** Isolated Cumulus holder so servers without Floodgate/Cumulus never fail class loading. */
    private static final class Forms {
        static Object build(String title, List<String> buttons, java.util.function.IntConsumer onClick, Runnable onClose) {
            org.geysermc.cumulus.form.SimpleForm.Builder b = org.geysermc.cumulus.form.SimpleForm.builder()
                    .title(title)
                    .content("");
            for (String btn : buttons) b.button(btn);
            b.validResultHandler(res -> onClick.accept(res.clickedButtonId()));
            b.closedOrInvalidResultHandler(onClose);
            return b.build();
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent ev) {
        Player p = ev.getPlayer();
        Session s = sessions.get(p.getUniqueId());
        if (s == null || s.openLoc == null) return;
        Location to = ev.getTo();
        if (to == null) return;
        if (to.getWorld() != s.openLoc.getWorld()) {
            close(p);
            plugin.clearBedrockSession(p.getUniqueId());
            return;
        }
        double dx = to.getX() - s.openLoc.getX();
        double dz = to.getZ() - s.openLoc.getZ();
        double distSq = dx * dx + dz * dz;
        // If the Bedrock player can walk away, their modal form is gone — clean up HUD & virtual bossbars immediately
        double limitSq = s.pausedForInput ? 2.25 : 0.30;
        if (distSq > limitSq) {
            String mid = s.menu != null ? s.menu.id : null;
            close(p);
            if (mid != null) plugin.fireCloseEvent(p, mid, MenuCloseEvent.Reason.BEDROCK_DISMISSED, true);
            plugin.clearBedrockSession(p.getUniqueId());
        }
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent ev) {
        if (!ev.isSneaking()) return;
        Player p = ev.getPlayer();
        Session s = sessions.get(p.getUniqueId());
        if (s == null || s.pausedForInput || s.formScheduled) return;
        // Emergency escape: if no form is active on Bedrock (so player can sneak), Shift immediately clears the HUD
        if (!s.awaitingForm || GeyserFormBridge.isFormDefinitelyClosed(p.getUniqueId())) {
            String mid = s.menu != null ? s.menu.id : null;
            close(p);
            if (mid != null) plugin.fireCloseEvent(p, mid, MenuCloseEvent.Reason.BEDROCK_DISMISSED, true);
            plugin.clearBedrockSession(p.getUniqueId());
        }
    }

    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent ev) {
        if (!(ev.getPlayer() instanceof Player p)) return;
        if (!sessions.containsKey(p.getUniqueId())) return;
        close(p);
        plugin.clearBedrockSession(p.getUniqueId());
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent ev) {
        Player p = ev.getPlayer();
        if (!sessions.containsKey(p.getUniqueId())) return;
        close(p);
        plugin.clearBedrockSession(p.getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent ev) {
        Player p = ev.getEntity();
        if (sessions.containsKey(p.getUniqueId())) {
            close(p);
            plugin.clearBedrockSession(p.getUniqueId());
        } else if (plugin.channel() != null) {
            plugin.channel().setMenuHidden(p, false);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent ev) {
        Player p = ev.getPlayer();
        if (sessions.containsKey(p.getUniqueId())) {
            close(p);
            plugin.clearBedrockSession(p.getUniqueId());
        } else if (plugin.channel() != null) {
            plugin.channel().setMenuHidden(p, false);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent ev) {
        sessions.remove(ev.getPlayer().getUniqueId());
    }
}
