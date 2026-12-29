package kz.kaizercore;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.chat.Node;
import com.github.retrooper.packetevents.protocol.chat.Parsers;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatCommand;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatCommandUnsigned;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientNameItem;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTabComplete;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTimeUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDeclareCommands;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Typing into a field of a hologram menu (Java): the letters appear in the field itself, no window covers the menu.
 *
 * <p>The game never tells a server which letter keys are pressed. One of its windows does send a text after every key: the
 * anvil, for the name of an item. So a click on a field opens an anvil that exists only for the client, and the shaders of
 * {@link TypingPack} leave it undrawn: the player sees nothing but the menu, and types. The field starts with what is in
 * it. A click or Esc ends it. A name has 50 characters at most; longer texts go on in the next piece (see base).</p>
 *
 * <p>Without those shaders (another game version, pack not loaded) the window would lie over the menu, so the chat line
 * is used: the player gets a command tree with a single entry, "any text, ask the server for suggestions", and the client
 * sends what stands behind the "/" after every key. Enter comes as a command, which is taken here and never runs or
 * reaches a log.</p>
 *
 * <p>Needs PacketEvents: only made when it is there.</p>
 */
final class JavaTyping {

    /** What the field shows: the text so far, or the hint how to begin */
    record View(String text, boolean hint, boolean caret) {}

    private static final class Line {
        final JavaSession session;
        final MenuDef.Element el;
        String text = "";
        boolean begun, caret = true;
        ScheduledTask blink;
        /** Typed in the unseen window; opened: the client has it */
        final boolean window;
        /** How this client is told not to draw the window */
        final TypingPack.Style style;
        boolean opened;
        /** What stands before the piece the window holds, and the beginning that was just moved there */
        String base = "", cut;

        Line(JavaSession session, MenuDef.Element el, TypingPack.Style style) { this.session = session; this.el = el; this.style = style; this.window = style != null; }

        boolean byTime() { return style != null && !style.camera(); }
    }

    private final KaizerCorePlugin plugin;
    private final Map<UUID, Line> lines = new ConcurrentHashMap<>();
    private final PacketListenerCommon listener;

    JavaTyping(KaizerCorePlugin plugin) {
        this.plugin = plugin;
        listener = PacketEvents.getAPI().getEventManager().registerListener(new PacketListenerAbstract(PacketListenerPriority.LOWEST) {
            @Override
            public void onPacketReceive(PacketReceiveEvent e) {
                if (lines.isEmpty() || e.getUser() == null || e.getUser().getUUID() == null || !lines.containsKey(e.getUser().getUUID())) return;
                UUID id = e.getUser().getUUID();
                var type = e.getPacketType();
                Line line = lines.get(id);
                if (line == null) return;
                if (line.window) {
                    if (type == PacketType.Play.Client.NAME_ITEM) {
                        String t = new WrapperPlayClientNameItem(e).getItemName();
                        e.setCancelled(true);
                        later(id, p -> named(p, t));
                    } else if (type == PacketType.Play.Client.CLICK_WINDOW) {
                        if (new WrapperPlayClientClickWindow(e).getWindowId() != WINDOW) return;
                        e.setCancelled(true);
                        later(id, p -> clicked(p));
                    } else if (type == PacketType.Play.Client.CLOSE_WINDOW) {
                        if (new WrapperPlayClientCloseWindow(e).getWindowId() != WINDOW) return;
                        e.setCancelled(true);
                        later(id, p -> { line.opened = false; leave(p); });
                    }
                    return;
                }
                if (type == PacketType.Play.Client.TAB_COMPLETE) {
                    String t = new WrapperPlayClientTabComplete(e).getText();
                    e.setCancelled(true);
                    later(id, p -> live(p, t));
                } else if (type == PacketType.Play.Client.CHAT_COMMAND_UNSIGNED) {
                    String t = new WrapperPlayClientChatCommandUnsigned(e).getCommand();
                    e.setCancelled(true);
                    later(id, p -> enter(p, t));
                } else if (type == PacketType.Play.Client.CHAT_COMMAND) {
                    String t = new WrapperPlayClientChatCommand(e).getCommand();
                    e.setCancelled(true);
                    later(id, p -> enter(p, t));
                }
            }

            @Override
            public void onPacketSend(com.github.retrooper.packetevents.event.PacketSendEvent e) {
                // the server's own time, once a second: it would show the window
                if (lines.isEmpty() || e.getPacketType() != PacketType.Play.Server.TIME_UPDATE || e.getUser() == null || e.getUser().getUUID() == null) return;
                Line line = lines.get(e.getUser().getUUID());
                if (line == null || !line.byTime()) return;
                new WrapperPlayServerTimeUpdate(e).setWorldAge(-TypingPack.TICKS);
                e.markForReEncode(true);
            }
        });
    }

    void shutdown() {
        // no tasks any more: everything at once
        lines.forEach((id, l) -> {
            Player p = Bukkit.getPlayer(id);
            stopBlink(l);
            if (p == null || !p.isOnline()) return;
            if (!l.window) { p.updateCommands(); return; }
            if (l.byTime()) time(p, p.getWorld().getGameTime());
            if (l.opened) send(p, new WrapperPlayServerCloseWindow(WINDOW));
        });
        lines.clear();
        PacketEvents.getAPI().getEventManager().unregisterListener(listener);
    }

    private void later(UUID id, java.util.function.Consumer<Player> what) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) Sched.entity(plugin, p, () -> { if (p.isOnline()) what.accept(p); });
    }

    boolean active(Player p) { return lines.containsKey(p.getUniqueId()); }

    /** Null while this field is not the one being typed in */
    View view(Player p, MenuDef.Element e) {
        Line l = lines.get(p.getUniqueId());
        if (l == null || l.el != e) return null;
        if (!l.begun) return new View(plugin.getConfig().getString("java.typing-hint", "Press / and type"), true, l.caret);
        return new View(secret(e) ? "*".repeat(l.text.length()) : l.text, false, l.caret);
    }

    private static boolean secret(MenuDef.Element e) { return "password".equals(e.inputType); }

    /** A number no window of the server has (they count from 1 to 100) */
    private static final int WINDOW = 113;
    private static final int ANVIL = 8, NAME_MAX = 50, KEEP = 8;
    /** Stands before the text in the window: when it is gone, the player deleted past the beginning of this piece */
    private static final String START = "\u200B";

    /** The way this client leaves the window undrawn: our shaders for its version in the pack, pack loaded. Null: it cannot */
    private TypingPack.Style unseen(Player p, JavaSession s) {
        if (!plugin.getConfig().getBoolean("java.typing-shaders", false) || !s.locked || !plugin.packReady(p)) return null;
        return TypingPack.Style.of(protocol(p));
    }

    private static java.lang.reflect.Method viaApi, viaVersion;
    private static boolean viaAsked;

    /** The protocol version of the player's own game, also behind ViaVersion and when it is newer than PacketEvents knows */
    private static int protocol(Player p) {
        if (!viaAsked) {
            viaAsked = true;
            if (Bukkit.getPluginManager().isPluginEnabled("ViaVersion")) {
                try {
                    viaApi = Class.forName("com.viaversion.viaversion.api.Via").getMethod("getAPI");
                    viaVersion = Class.forName("com.viaversion.viaversion.api.ViaAPI").getMethod("getPlayerVersion", UUID.class);
                } catch (ReflectiveOperationException | LinkageError ignored) { viaApi = null; }
            }
        }
        if (viaApi != null) {
            try {
                if (viaVersion.invoke(viaApi.invoke(null), p.getUniqueId()) instanceof Integer i && i > 0) return i;
            } catch (ReflectiveOperationException | RuntimeException ignored) { /* the other ways */ }
        }
        var v = PacketEvents.getAPI().getPlayerManager().getClientVersion(p);
        if (v != null && v.getProtocolVersion() > 0 && v != com.github.retrooper.packetevents.protocol.player.ClientVersion.HIGHER_THAN_SUPPORTED_VERSIONS) return v.getProtocolVersion();
        return p.getProtocolVersion();
    }

    /** Tells only this client how old the world is; the time of day stays */
    private void time(Player p, long age) {
        try {
            var v = PacketEvents.getAPI().getServerManager().getVersion();
            if (v.isNewerThanOrEquals(com.github.retrooper.packetevents.manager.server.ServerVersion.V_26_1)) {
                send(p, new WrapperPlayServerTimeUpdate(age, Map.of()));
                return;
            }
            boolean runs = !Boolean.FALSE.equals(p.getWorld().getGameRuleValue(org.bukkit.GameRule.DO_DAYLIGHT_CYCLE));
            long day = p.getPlayerTime();
            // before 1.21.2 a day that stands still is a negative one
            if (!v.isNewerThanOrEquals(com.github.retrooper.packetevents.manager.server.ServerVersion.V_1_21_2) && !runs) day = day == 0 ? -1 : -day;
            send(p, new WrapperPlayServerTimeUpdate(age, day, runs));
        } catch (Throwable t) {
            plugin.getLogger().warning("Typing in menus: could not send the time (" + t + ")");
        }
    }

    /** Before the window comes, and again while it is there */
    private void hide(Player p, Line l) {
        if (l.byTime()) time(p, -TypingPack.TICKS); else l.session.markTyping(true);
    }

    private void unhide(Player p, Line l) {
        if (l.byTime()) time(p, p.getWorld().getGameTime()); else if (!l.session.closed) l.session.markTyping(false);
    }

    /**
     * A kick while typing: older games keep the last time they were told and would leave the message on their screen
     * undrawn. The window goes first, the kick follows a moment later. True = wait, it comes again.
     */
    boolean holdKick(Player p, net.kyori.adventure.text.Component why) {
        Line l = lines.get(p.getUniqueId());
        if (l == null || !l.byTime()) return false;
        stop(p);
        Sched.entityLater(plugin, p, 6, () -> { if (p.isOnline()) p.kick(why); });
        return true;
    }

    private void send(Player p, com.github.retrooper.packetevents.wrapper.PacketWrapper<?> w) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(p, w);
    }

    /** Puts a text into the window, the caret behind it */
    private void fill(Player p, String text) {
        Line l = lines.get(p.getUniqueId());
        boolean bare = l != null && l.style != null && l.style.itemShows();
        org.bukkit.inventory.ItemStack paper = new org.bukkit.inventory.ItemStack(bare ? org.bukkit.Material.DISC_FRAGMENT_5 : org.bukkit.Material.PAPER);
        paper.editMeta(m -> {
            m.displayName(net.kyori.adventure.text.Component.text(START + text));
            if (bare) noModel(m, l.style);
        });
        send(p, new WrapperPlayServerSetSlot(WINDOW, 0, 0, io.github.retrooper.packetevents.util.SpigotConversionUtil.fromBukkitItemStack(paper)));
    }

    /** An item with nothing to see: up to 1.21.5 the item in the window is drawn on its own */
    @SuppressWarnings("deprecation")
    private static void noModel(org.bukkit.inventory.meta.ItemMeta m, TypingPack.Style style) {
        if (style == TypingPack.Style.V1_21) { m.setCustomModelData(TypingPack.NO_MODEL_DATA); return; }
        try {
            org.bukkit.inventory.meta.ItemMeta.class.getMethod("setItemModel", org.bukkit.NamespacedKey.class).invoke(m, org.bukkit.NamespacedKey.fromString(TypingPack.NO_MODEL));
        } catch (ReflectiveOperationException | LinkageError ignored) { /* a 1.21 server: the item is seen */ }
    }

    /** What the window holds after a key */
    private void named(Player p, String name) {
        Line l = lines.get(p.getUniqueId());
        if (l == null || !l.opened) return;
        String t = name == null ? "" : name;
        boolean whole = t.startsWith(START);
        t = t.replace(START, "");
        // sent before the client had the shorter piece
        if (l.cut != null && t.startsWith(l.cut)) t = t.substring(l.cut.length());
        else l.cut = null;
        if (!whole && t.isEmpty() && !l.base.isEmpty()) {
            // deleted past the beginning: the piece before comes back
            int from = Math.max(0, l.base.length() - (NAME_MAX - 2 * KEEP));
            t = l.base.substring(from);
            l.base = l.base.substring(0, from);
            fill(p, t);
        } else if (t.length() >= NAME_MAX - 3 && l.base.length() < 200) {
            l.cut = t.substring(0, t.length() - KEEP);
            l.base += l.cut;
            t = t.substring(t.length() - KEEP);
            fill(p, t);
        }
        l.text = l.base + t;
        l.caret = true;
        l.session.drawInput(l.el);
    }

    /** A click while typing. Where it was is not known: the field is done, a page with passwords goes on to its next empty one. */
    private void clicked(Player p) {
        Line l = lines.get(p.getUniqueId());
        if (l == null) return;
        MenuDef.Element next = null;
        if (secret(l.el) && !l.text.isEmpty() && !l.session.closed) {
            keep(p, l);
            next = nextSecret(p, l);
        }
        // the client may have picked up one of its own things
        p.updateInventory();
        Sched.entityLater(plugin, p, 1, () -> { if (!l.session.closed) CameraHook.hideHands(p); });
        if (next != null) start(p, l.session, next);
        else leave(p);
    }

    private MenuDef.Element nextSecret(Player p, Line l) {
        for (MenuDef.Element e : l.session.menu.elements) {
            if (e == l.el || e.type != MenuDef.Type.INPUT || !secret(e) || !ConditionEval.all(plugin, p, e.visibility)) continue;
            String v = plugin.getSessionVar(p.getUniqueId(), e.varName, "");
            if (v == null || v.isEmpty()) return e;
        }
        return null;
    }

    /** The field under the cursor was clicked */
    void start(Player p, JavaSession s, MenuDef.Element el) {
        Line old = lines.get(p.getUniqueId());
        Line l = new Line(s, el, unseen(p, s));
        lines.put(p.getUniqueId(), l);
        if (old != null) stopBlink(old);
        if (l.window) {
            l.begun = true;
            String now = secret(el) ? "" : plugin.getSessionVar(p.getUniqueId(), el.varName, el.defaultValue);
            l.text = now == null ? "" : now;
            int over = Math.max(0, l.text.length() - (NAME_MAX - 2 * KEEP));
            l.base = l.text.substring(0, over);
            String piece = l.text.substring(over);
            if (old != null && old.opened) {
                l.opened = true;
                fill(p, piece);
            } else {
                // the camera has to be on its marked spot before the window comes, or it is seen for a moment
                hide(p, l);
                Sched.entityLater(plugin, p, 2, () -> {
                    if (lines.get(p.getUniqueId()) != l || s.closed) return;
                    l.opened = true;
                    send(p, new WrapperPlayServerOpenWindow(WINDOW, ANVIL, net.kyori.adventure.text.Component.text(" ")));
                    fill(p, piece);
                });
            }
        } else if (old == null) {
            Node root = new Node((byte) Node.TYPE_ROOT, List.of(1), 0, null, (Parsers.Parser) null, null, null);
            Node any = new Node((byte) (Node.TYPE_ARGUMENT | Node.FLAG_EXECUTABLE | Node.FLAG_CUSTOM_SUGGESTIONS), List.of(), 0,
                    "text", Parsers.BRIGADIER_STRING, List.of(2), ResourceLocation.minecraft("ask_server"));
            PacketEvents.getAPI().getPlayerManager().sendPacket(p, new WrapperPlayServerDeclareCommands(List.of(root, any), 0));
        }
        l.blink = Sched.entityRepeat(plugin, p, 10, () -> {
            if (lines.get(p.getUniqueId()) != l) { stopBlink(l); return; }
            if (s.closed || !s.menu.elements.contains(el)) { stop(p); return; }
            l.caret = !l.caret;
            s.drawInput(el);
            // told again before it runs out
            if (l.byTime()) hide(p, l);
        });
        if (old != null && old.session == s && !s.closed) s.drawInput(old.el);
        s.drawInput(el);
    }

    private static void stopBlink(Line l) {
        if (l.blink != null) { l.blink.cancel(); l.blink = null; }
    }

    /** Back to the player's own commands; what was typed is not kept */
    void stop(Player p) {
        Line l = lines.remove(p.getUniqueId());
        if (l == null) return;
        stopBlink(l);
        if (!l.window) {
            if (p.isOnline()) p.updateCommands();
        } else {
            if (l.opened && p.isOnline()) send(p, new WrapperPlayServerCloseWindow(WINDOW));
            // not before the window is gone
            Sched.entityLater(plugin, p, 2, () -> { if (!lines.containsKey(p.getUniqueId())) unhide(p, l); });
        }
        if (!l.session.closed) l.session.drawInput(l.el);
    }

    void quit(Player p) {
        Line l = lines.remove(p.getUniqueId());
        if (l != null) stopBlink(l);
    }

    private static String bare(String t) { return t == null ? "" : t.startsWith("/") ? t.substring(1) : t; }

    private void live(Player p, String text) {
        Line l = lines.get(p.getUniqueId());
        if (l == null) return;
        l.begun = true;
        l.caret = true;
        l.text = bare(text);
        l.session.drawInput(l.el);
    }

    /** A click in the menu while typing: what stands in the field stays. Returns the field, or null. */
    MenuDef.Element leave(Player p) {
        Line l = lines.get(p.getUniqueId());
        if (l == null) return null;
        keep(p, l);
        stop(p);
        return l.el;
    }

    private void keep(Player p, Line l) {
        if (!l.begun) return;
        if (!secret(l.el)) plugin.keepTyped(p, l.el, l.text);
        else if (!l.text.isEmpty()) plugin.authMe().type(p, l.el.varName, l.text);
    }

    /** Enter: the value is kept. A page with passwords goes on to its next empty one, then presses its own button. */
    void enter(Player p, String text) {
        Line l = lines.get(p.getUniqueId());
        if (l == null) return;
        l.begun = true;
        l.text = bare(text);
        keep(p, l);
        JavaSession s = l.session;
        if (s.closed) { stop(p); return; }
        MenuDef menu = s.menu;
        if (secret(l.el)) {
            MenuDef.Element next = nextSecret(p, l);
            if (next != null) { start(p, s, next); return; }
            stop(p);
            MenuDef.Element main = menu.bedrockSubmit < 0 ? null : menu.bySlot(menu.bedrockSubmit);
            if (main != null && main.type == MenuDef.Type.BUTTON && ConditionEval.all(plugin, p, main.visibility)) s.runButton(main);
            else s.refreshNow();
            return;
        }
        stop(p);
        if (l.el.actions != null && !l.el.actions.isEmpty()) s.runButton(l.el);
        else s.refreshNow();
    }
}
