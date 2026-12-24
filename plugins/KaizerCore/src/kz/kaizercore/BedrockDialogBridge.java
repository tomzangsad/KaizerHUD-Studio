package kz.kaizercore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Shows Java dialogs that are drawn with picture fonts (dialog plugins, data packs) to Bedrock players as they look on
 * Java. Geyser turns a dialog into a plain form, which cannot show those pictures.
 * <p>
 * The dialog is read from the packet the server sends, so live values, pages and data pack macros are always right, and
 * a click runs exactly the command the Java button has. Pictures and fonts come from {@code kaizer_dialogs.json} in the
 * J2B pack; drawing and clicking use {@link BedrockHudMenus}. Dialogs without such pictures, and dialogs with text
 * boxes or sliders, are left to Geyser.
 * <p>
 * PacketEvents classes are only used inside {@link Impl}.
 */
final class BedrockDialogBridge {

    private static final String MANIFEST = "kaizer_dialogs.json";
    private static final String LANG_DIR = "kaizer_lang/";
    /** Room for the window on a Bedrock screen, in GUI px */
    private static final double MAX_W = 480, MAX_H = 262;
    private static final int BUTTON_H = 20, GAP = 2, SCROLL_W = 18;
    private static final String BUTTON_TEX = "textures/kz_bhud/input_bg";

    enum After { CLOSE, NONE, WAIT }

    record Body(Component text, int width) {}

    /** {@code action}: a PacketEvents action or an Adventure click event; null = only closes. */
    record Button(Component label, Component tooltip, int width, Object action) {}

    /** A dialog without anything PacketEvents-specific except the opaque actions. */
    record View(Component title, List<Body> body, List<Button> buttons, int columns, boolean canEscape, After after,
                Button cancel) {}

    private record Target(int scroll, Object action) {}

    private static final class State {
        final View view;
        final int gen;
        int scroll;
        List<Target> targets = List.of();

        State(View view, int gen) { this.view = view; this.gen = gen; }
    }

    private final KaizerCorePlugin plugin;
    private final BedrockLang lang = new BedrockLang();
    private final Map<UUID, State> open = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger gens = new java.util.concurrent.atomic.AtomicInteger();
    private volatile DialogLayout.Fonts fonts;
    private volatile boolean started;

    BedrockDialogBridge(KaizerCorePlugin plugin) { this.plugin = plugin; }

    BedrockLang lang() { return lang; }

    void start() {
        reload();
        if (started || !CameraHook.available()) return;
        try {
            Impl.register(this);
            started = true;
        } catch (Throwable t) {
            plugin.getLogger().warning("Bedrock dialogs could not start (PacketEvents 2.9 or newer is needed): " + t.getMessage());
        }
    }

    void stop() {
        if (!started) return;
        started = false;
        try { Impl.unregister(); } catch (Throwable ignored) {}
        open.clear();
    }

    void reload() {
        List<String> manifests = new ArrayList<>();
        Map<String, List<String>> langs = new HashMap<>();
        for (Path dir : PackDirs.all(plugin)) scan(dir, manifests, langs);
        fonts = DialogLayout.parse(manifests);
        lang.load(langs);
        if (fonts != null) {
            plugin.getLogger().info("Bedrock dialogs: " + fonts.byId().size() + " picture font(s), " + langs.size() + " language(s).");
        }
    }

    private static void scan(Path dir, List<String> manifests, Map<String, List<String>> langs) {
        List<Path> packs;
        try (Stream<Path> s = Files.list(dir)) {
            packs = s.filter(p -> {
                String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                return Files.isRegularFile(p) && (n.endsWith(".mcpack") || n.endsWith(".zip"));
            }).sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
        } catch (IOException e) {
            return;
        }
        for (Path p : packs) {
            try (ZipFile z = new ZipFile(p.toFile())) {
                ZipEntry m = z.getEntry(MANIFEST);
                if (m != null) manifests.add(text(z, m));
                for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    String n = e.getName();
                    if (!n.startsWith(LANG_DIR) || !n.endsWith(".json")) continue;
                    langs.computeIfAbsent(n.substring(LANG_DIR.length(), n.length() - 5), k -> new ArrayList<>()).add(text(z, e));
                }
            } catch (Throwable ignored) {
                // not a readable pack
            }
        }
    }

    private static String text(ZipFile z, ZipEntry e) throws IOException {
        try (InputStream in = z.getInputStream(e)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private boolean enabled() {
        return started && fonts != null && plugin.getConfig().getBoolean("bedrock.dialogs", true)
                && plugin.bedrockHud() != null && plugin.canSendBedrockForms();
    }

    /** True when this dialog is ours to draw (any thread). */
    private boolean wants(View v, Locale locale) {
        for (Body b : v.body()) if (DialogLayout.hasPictures(b.text(), fonts, lang, locale)) return true;
        return false;
    }

    /* ───────────── drawing ───────────── */

    private void show(Player p, View v) {
        State old = open.get(p.getUniqueId());
        State s = new State(v, gens.incrementAndGet());
        // the same page drawn again after a click keeps its scroll position
        if (old != null && old.view.body().size() == v.body().size() && old.scroll > 0) s.scroll = old.scroll;
        open.put(p.getUniqueId(), s);
        draw(p, s);
    }

    private void draw(Player p, State s) {
        DialogLayout.Fonts f = fonts;
        BedrockHudMenus hud = plugin.bedrockHud();
        if (f == null || hud == null || !p.isOnline()) return;
        View v = s.view;
        Locale locale = p.locale();
        int width = 1;
        for (Body b : v.body()) width = Math.max(width, b.width());
        DialogLayout lay = new DialogLayout(f, lang, locale, width);
        for (Body b : v.body()) lay.add(b.text(), b.width());

        Component title = lang.render(v.title(), locale);
        boolean hasTitle = !PlainTextComponentSerializer.plainText().serialize(title).isBlank();
        int cols = Math.max(1, v.columns());
        int rows = (v.buttons().size() + cols - 1) / cols;
        double head = hasTitle ? 14 : 0, foot = rows == 0 ? 0 : 4 + rows * (BUTTON_H + GAP);
        double rowW = 0;
        for (int r = 0; r < rows; r++) rowW = Math.max(rowW, rowWidth(v, r, cols));

        double content = lay.height, viewH = content;
        // a little too tall: draw it smaller; much too tall: scroll by whole picture strips
        boolean scrolls = head + content + foot > MAX_H / 0.8;
        if (scrolls) {
            viewH = Math.max(2, Math.floor((MAX_H - head - foot) / DialogLayout.STRIP)) * DialogLayout.STRIP;
            int max = (int) Math.ceil((content - viewH) / DialogLayout.STRIP) * DialogLayout.STRIP;
            s.scroll = Math.max(0, Math.min(s.scroll, max));
        } else {
            s.scroll = 0;
        }
        double fullW = Math.max(width + (scrolls ? 2 * (SCROLL_W + GAP) : 0), rowW), fullH = head + viewH + foot;
        double k = Math.min(1, Math.min(MAX_W / fullW, MAX_H / fullH));
        double ox = -width * k / 2, oy = -fullH * k / 2 - 4;
        double bodyY = oy + head * k;

        List<String> frames = new ArrayList<>();
        List<String> hits = new ArrayList<>();
        List<Target> targets = new ArrayList<>();
        if (hasTitle) {
            String t = hud.bedrockText(title);
            if (!t.isEmpty()) frames.add(BedrockHudMenus.encodeLayer(hud.textKind("center", k, t), ox, oy + 2 * k, width * k, 9 * k, t));
        }
        double lo = s.scroll - 0.5, hi = s.scroll + viewH + 0.5;
        for (DialogLayout.Pic q : lay.pics) {
            if (scrolls && (q.y() < lo || q.y() + q.h() > hi)) continue;
            // cover the seam to the next strip, unless that one is scrolled out of view
            double h = scrolls && q.y() + q.h() + q.over() > hi ? q.h() : q.h() + q.over();
            frames.add(BedrockHudMenus.encodeLayer('I', ox + q.x() * k, bodyY + (q.y() - s.scroll) * k, q.w() * k, h * k, q.tex()));
        }
        for (DialogLayout.Text t : lay.texts) {
            if (scrolls && (t.y() < lo || t.y() + DialogLayout.LINE > hi)) continue;
            String str = hud.bedrockText(t.text());
            if (str.isEmpty()) continue;
            char kind = hud.textKind(t.center() ? "center" : "left", t.scale() * k, str);
            // the large kind is always centred: a text that starts at a point uses the normal one
            if (kind == 'B' && !t.center()) kind = 'T';
            frames.add(BedrockHudMenus.encodeLayer(kind, ox + t.x() * k, bodyY + (t.y() - s.scroll) * k,
                    (t.center() ? t.w() : t.w() + 12) * k, 9 * k, str));
        }
        for (DialogLayout.Zone z : lay.zones()) {
            double y0 = z.y0, y1 = z.y1;
            if (scrolls) {
                y0 = Math.max(y0, s.scroll);
                y1 = Math.min(y1, s.scroll + viewH);
                if (y1 - y0 < 4) continue;
            }
            String tip = z.hover == null ? "" : hud.bedrockText(lang.render(z.hover, locale));
            if (z.click == null && tip.isEmpty()) continue;
            hits.add(BedrockHudMenus.encodeButton(ox + z.x0 * k, bodyY + (y0 - s.scroll) * k, (z.x1 - z.x0) * k, (y1 - y0) * k, tip));
            targets.add(new Target(0, z.click));
        }
        if (scrolls) {
            double sx = ox + (width + GAP) * k, sh = 2 * BUTTON_H;
            boolean up = s.scroll > 0, down = s.scroll + viewH < content - 1;
            if (up) button(hud, frames, hits, sx, bodyY, SCROLL_W * k, sh * k, k, "\u00A7f\u25B2", "");
            if (up) targets.add(new Target(-1, null));
            if (down) button(hud, frames, hits, sx, bodyY + (viewH - sh) * k, SCROLL_W * k, sh * k, k, "\u00A7f\u25BC", "");
            if (down) targets.add(new Target(1, null));
        }
        double by = bodyY + (viewH + 4) * k;
        for (int i = 0; i < v.buttons().size(); i++) {
            Button b = v.buttons().get(i);
            int r = i / cols;
            double bx = ox + width * k / 2 - rowWidth(v, r, cols) * k / 2;
            for (int j = r * cols; j < i; j++) bx += (v.buttons().get(j).width() + GAP) * k;
            button(hud, frames, hits, bx, by + r * (BUTTON_H + GAP) * k, b.width() * k, BUTTON_H * k, k,
                    hud.bedrockText(lang.render(b.label(), locale)),
                    b.tooltip() == null ? "" : hud.bedrockText(lang.render(b.tooltip(), locale)));
            targets.add(new Target(0, b));
        }
        s.targets = targets;
        hud.showExternal(p, new BedrockHudMenus.External("dialog", frames, hits, new BedrockHudMenus.ExternalHandler() {
            @Override public void click(Player who, int index) { clicked(who, s, index); }
            @Override public void dismissed(Player who) { escaped(who, s); }
            @Override public void closed(Player who) { open.remove(who.getUniqueId(), s); }
        }));
    }

    private static double rowWidth(View v, int row, int cols) {
        double w = -GAP;
        for (int i = row * cols; i < Math.min(v.buttons().size(), (row + 1) * cols); i++) w += v.buttons().get(i).width() + GAP;
        return w;
    }

    private static void button(BedrockHudMenus hud, List<String> frames, List<String> hits,
                               double x, double y, double w, double h, double k, String label, String tip) {
        frames.add(BedrockHudMenus.encodeLayer('I', x, y, w, h, BUTTON_TEX));
        if (!label.isEmpty()) {
            char kind = hud.textKind("center", k, label);
            frames.add(BedrockHudMenus.encodeLayer(kind, x, y + Math.max(0, (h - 9 * k) / 2), w, 9 * k, label));
        }
        hits.add(BedrockHudMenus.encodeButton(x, y, w, h, tip));
    }

    /* ───────────── clicks ───────────── */

    private boolean current(Player p, State s) { return open.get(p.getUniqueId()) == s; }

    private void clicked(Player p, State s, int index) {
        if (!current(p, s)) return;
        Target t = index >= 0 && index < s.targets.size() ? s.targets.get(index) : null;
        if (t == null || (t.scroll() == 0 && t.action() == null)) {
            draw(p, s);
            return;
        }
        if (t.scroll() != 0) {
            s.scroll += t.scroll() * 2 * DialogLayout.STRIP;
            draw(p, s);
            return;
        }
        Object action = t.action() instanceof Button b ? b.action() : t.action();
        run(p, s, action, s.view.after());
    }

    private void escaped(Player p, State s) {
        if (!current(p, s)) return;
        if (!s.view.canEscape()) {
            draw(p, s);
            return;
        }
        // Escape does what the dialog's own cancel button does
        run(p, s, s.view.cancel() == null ? null : s.view.cancel().action(), After.CLOSE);
    }

    private void run(Player p, State s, Object action, After after) {
        if (after == After.CLOSE) {
            open.remove(p.getUniqueId(), s);
            plugin.bedrockHud().close(p);
        }
        if (action != null) {
            try {
                Impl.execute(this, p, action);
            } catch (Throwable t) {
                plugin.getLogger().warning("Dialog button failed for " + p.getName() + ": " + t);
            }
        }
        if (after == After.CLOSE) return;
        // The click closed the invisible form. A new dialog brings its own; without one this dialog stays open
        // ("none") or waited long enough for an answer ("wait_for_response").
        Sched.entityLater(plugin, p, after == After.NONE ? 4 : 60, () -> {
            if (!p.isOnline() || !current(p, s)) return;
            if (after == After.NONE) draw(p, s);
            else plugin.bedrockHud().close(p);
        });
    }

    private void command(Player p, String cmd) {
        String c = cmd == null ? "" : cmd.trim();
        if (c.startsWith("/")) c = c.substring(1);
        if (!c.isEmpty()) p.performCommand(c);
    }

    /* ───────────── PacketEvents ───────────── */

    private static final class Impl {
        private static com.github.retrooper.packetevents.event.PacketListenerCommon listener;

        static void register(BedrockDialogBridge bridge) {
            unregister();
            listener = new com.github.retrooper.packetevents.event.PacketListenerAbstract(
                    com.github.retrooper.packetevents.event.PacketListenerPriority.HIGH) {
                @Override
                public void onPacketSend(com.github.retrooper.packetevents.event.PacketSendEvent event) {
                    var type = event.getPacketType();
                    boolean show = type == com.github.retrooper.packetevents.protocol.packettype.PacketType.Play.Server.SHOW_DIALOG;
                    boolean clear = type == com.github.retrooper.packetevents.protocol.packettype.PacketType.Play.Server.CLEAR_DIALOG;
                    if ((!show && !clear) || event.isCancelled() || event.getUser() == null) return;
                    UUID id = event.getUser().getUUID();
                    if (id == null || !bridge.plugin.isBedrock(id) || !bridge.enabled()) return;
                    Player p = Bukkit.getPlayer(id);
                    if (p == null) return;
                    if (clear) {
                        Sched.entity(bridge.plugin, p, () -> bridge.cleared(p));
                        return;
                    }
                    View v;
                    try {
                        var dialog = new com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerShowDialog(event).getDialog();
                        v = view(dialog);
                        if (v == null || !bridge.wants(v, p.locale())) v = null;
                    } catch (Throwable t) {
                        bridge.plugin.getLogger().warning("A dialog for " + p.getName() + " could not be read, Geyser shows it: " + t);
                        return;
                    }
                    if (v == null) {
                        // Geyser opens its own form: ours must not stay on top of it
                        Sched.entity(bridge.plugin, p, () -> bridge.cleared(p));
                        return;
                    }
                    event.setCancelled(true);
                    View ready = v;
                    Sched.entity(bridge.plugin, p, () -> { if (p.isOnline()) bridge.show(p, ready); });
                }
            };
            com.github.retrooper.packetevents.PacketEvents.getAPI().getEventManager().registerListener(listener);
        }

        static void unregister() {
            if (listener == null) return;
            com.github.retrooper.packetevents.PacketEvents.getAPI().getEventManager().unregisterListener(listener);
            listener = null;
        }

        private static Button button(com.github.retrooper.packetevents.protocol.dialog.button.ActionButton b) {
            if (b == null) return null;
            var d = b.getButton();
            return new Button(d.getLabel(), d.getTooltip(), Math.max(10, Math.min(400, d.getWidth())), b.getAction());
        }

        /** Null when Geyser should show it: dialog lists, links, or anything to type or slide. */
        static View view(com.github.retrooper.packetevents.protocol.dialog.Dialog d) {
            com.github.retrooper.packetevents.protocol.dialog.CommonDialogData c;
            List<Button> buttons = new ArrayList<>();
            Button cancel;
            int columns = 2;
            if (d instanceof com.github.retrooper.packetevents.protocol.dialog.NoticeDialog n) {
                c = n.getCommon();
                cancel = button(n.getAction());
                buttons.add(cancel);
            } else if (d instanceof com.github.retrooper.packetevents.protocol.dialog.ConfirmationDialog n) {
                c = n.getCommon();
                buttons.add(button(n.getYesButton()));
                cancel = button(n.getNoButton());
                buttons.add(cancel);
            } else if (d instanceof com.github.retrooper.packetevents.protocol.dialog.MultiActionDialog n) {
                c = n.getCommon();
                for (var b : n.getActions()) buttons.add(button(b));
                cancel = button(n.getExitAction());
                if (cancel != null) buttons.add(cancel);
                columns = n.getColumns();
            } else {
                return null;
            }
            if (c.getInputs() != null && !c.getInputs().isEmpty()) return null;
            buttons.removeIf(java.util.Objects::isNull);
            List<Body> body = new ArrayList<>();
            for (var b : c.getBody()) {
                if (b instanceof com.github.retrooper.packetevents.protocol.dialog.body.PlainMessageDialogBody m) {
                    body.add(new Body(m.getMessage().getContents(), Math.max(1, Math.min(1024, m.getMessage().getWidth()))));
                } else if (b instanceof com.github.retrooper.packetevents.protocol.dialog.body.ItemDialogBody it && it.getDescription() != null) {
                    body.add(new Body(it.getDescription().getContents(), Math.max(1, Math.min(1024, it.getDescription().getWidth()))));
                }
            }
            After after = switch (c.getAfterAction().getName()) {
                case "none" -> After.NONE;
                case "wait_for_response" -> After.WAIT;
                default -> After.CLOSE;
            };
            return new View(c.getTitle(), body, buttons, columns, c.isCanCloseWithEscape(), after, cancel);
        }

        static void execute(BedrockDialogBridge bridge, Player p, Object action) {
            Object a = action;
            if (a instanceof com.github.retrooper.packetevents.protocol.dialog.action.StaticAction s) a = s.getClickEvent();
            if (a instanceof net.kyori.adventure.text.event.ClickEvent c) {
                a = com.github.retrooper.packetevents.protocol.chat.clickevent.ClickEvent.fromAdventure(c);
            }
            var pm = com.github.retrooper.packetevents.PacketEvents.getAPI().getPlayerManager();
            if (a instanceof com.github.retrooper.packetevents.protocol.chat.clickevent.RunCommandClickEvent c) {
                bridge.command(p, c.getCommand());
            } else if (a instanceof com.github.retrooper.packetevents.protocol.dialog.action.DynamicRunCommandAction c) {
                bridge.command(p, c.getTemplate().getRaw());
            } else if (a instanceof com.github.retrooper.packetevents.protocol.chat.clickevent.CustomClickEvent c) {
                // as if the client had sent it: plugins get their usual custom click event
                pm.receivePacket(p, new com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCustomClickAction(c.getId(), c.getPayload()));
            } else if (a instanceof com.github.retrooper.packetevents.protocol.dialog.action.DynamicCustomAction c) {
                pm.receivePacket(p, new com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCustomClickAction(c.getId(), c.getAdditions()));
            } else if (a instanceof com.github.retrooper.packetevents.protocol.chat.clickevent.ShowDialogClickEvent c) {
                pm.sendPacket(p, new com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerShowDialog(c.getDialog()));
            } else if (a instanceof com.github.retrooper.packetevents.protocol.chat.clickevent.OpenUrlClickEvent c) {
                // Bedrock cannot open a link from the server
                p.sendMessage(Component.text(c.getUrl(), NamedTextColor.AQUA));
            } else if (a instanceof com.github.retrooper.packetevents.protocol.chat.clickevent.CopyToClipboardClickEvent c) {
                p.sendMessage(Component.text(c.getValue(), NamedTextColor.AQUA));
            }
        }
    }

    private void cleared(Player p) {
        if (open.remove(p.getUniqueId()) != null && plugin.bedrockHud() != null) plugin.bedrockHud().close(p);
    }
}
