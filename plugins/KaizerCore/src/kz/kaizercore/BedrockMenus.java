package kz.kaizercore;

import kz.kaizercore.api.event.MenuCloseEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Menus for Bedrock players: each menu page is sent as a server form (SimpleForm).
 * The Bedrock pack exported with the menus (ui/server_form.json) sees the title marker
 * {@code kz:<namespace>:<menu>|} and draws the form with the menu's layout; the form's buttons
 * carry the button labels and the text elements (in "bedrock-slot" order).
 */
final class BedrockMenus {

    /** Floodgate or Geyser, whichever is installed on this server */
    interface Bridge {
        boolean isBedrock(UUID id);
        boolean send(UUID id, Object form);
        default boolean canSendForms() { return true; }
        /** Device and input as they were at the login: {"GOOGLE", "TOUCH"}, or null */
        default String[] input(UUID id) { return null; }
        String name();
    }

    private final KaizerCorePlugin plugin;
    private final Bridge bridge;
    private final java.util.Map<UUID, String> openDropdown = new java.util.concurrent.ConcurrentHashMap<>();
    /** Smooth pages: where the sliders of the pages stood, while the player goes from page to page */
    private final java.util.Map<UUID, java.util.Map<String, int[]>> places = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * What the pack reads from the form's text: whether the page comes after another page of the set (its opening is
     * not played again), then the start of every slider, 1000 to 2000.
     */
    private String smoothText(Player p, MenuDef menu, boolean again) {
        if (!menu.bedrockSmooth) return "";
        if (!again) places.remove(p.getUniqueId());
        int[] at = places.getOrDefault(p.getUniqueId(), java.util.Map.of()).get(menu.bedrockTitle);
        StringBuilder sb = new StringBuilder(again ? "kz1|" : "kz0|");
        for (int i = 0; i < menu.bedrockBars; i++) sb.append(1000 + (at != null && i < at.length ? at[i] : 0)).append('|');
        return sb.toString();
    }

    /** a page with a big map is in the pack once for every size of it: "kz:set:menu~a|" picks one */
    private String pageTitle(Player p, MenuDef menu) {
        char zoom = plugin.hudMap().zoomLetter(p, menu);
        int end = menu.bedrockTitle.indexOf('|');
        return zoom == 0 || end < 0 ? menu.bedrockTitle : menu.bedrockTitle.substring(0, end) + '~' + zoom + menu.bedrockTitle.substring(end);
    }

    /** A click does not say where the list stood, only that this element was seen: the last known place, moved as little as needed */
    private void remember(Player p, MenuDef menu, MenuDef.Element e) {
        if (!menu.bedrockSmooth || e == null || e.bedrockBar == null) return;
        int[] at = places.computeIfAbsent(p.getUniqueId(), k -> new java.util.concurrent.ConcurrentHashMap<>())
                .computeIfAbsent(menu.bedrockTitle, k -> new int[menu.bedrockBars]);
        for (int k = 0; k + 2 < e.bedrockBar.length; k += 3) {
            int i = e.bedrockBar[k];
            if (i >= 0 && i < at.length) at[i] = Math.max(e.bedrockBar[k + 1], Math.min(e.bedrockBar[k + 2], at[i]));
        }
    }

    BedrockMenus(KaizerCorePlugin plugin) {
        this.plugin = plugin;
        Bridge b = null;
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) b = new FloodgateBridge();
            else if (Bukkit.getPluginManager().isPluginEnabled("Geyser-Spigot")) b = new GeyserBridge();
            else if (ProxyLink.get() != null) b = new ProxyBridge(plugin);
        } catch (Throwable t) {
            plugin.getLogger().warning("Bedrock support is off: " + t);
        }
        this.bridge = b;
        if (b != null) plugin.getLogger().info("Bedrock players get menus as forms through " + b.name() + ".");
    }

    boolean available() { return bridge != null; }

    boolean canSendForms() { return bridge != null && bridge.canSendForms(); }

    /**
     * Whether buttons to tap suit the player better than the hotbar: a touch screen, or a phone / tablet without a
     * controller. Geyser on this server knows what the player uses right now; Floodgate knows how they logged in.
     */
    boolean isTouch(UUID id) {
        if (bridge == null || id == null) return false;
        String device = "", login = "", now = "";
        try {
            String[] in = bridge.input(id);
            if (in != null) { device = in[0]; login = in[1]; }
        } catch (Throwable ignored) {}
        if (Bukkit.getPluginManager().isPluginEnabled("Geyser-Spigot")) {
            try {
                String[] in = GeyserInput.of(id);
                if (in != null) { now = in[1]; if (device.isEmpty()) device = in[0]; }
            } catch (Throwable ignored) {}
        }
        String mode = now.isEmpty() || "UNKNOWN".equals(now) ? login : now;
        boolean phone = switch (device) { case "GOOGLE", "IOS", "AMAZON", "WINDOWS_PHONE" -> true; default -> false; };
        boolean touch = "TOUCH".equals(mode) || (phone && !"CONTROLLER".equals(mode));
        if (plugin.bedrockDisplayDebug()) {
            plugin.getLogger().info("[Input] " + id + " device=" + device + " login=" + login + " now=" + now + " touch=" + touch);
        }
        return touch;
    }

    /** Read by name: which jar brings these enums differs between Geyser versions. */
    private static final class GeyserInput {
        static String[] of(UUID id) throws ReflectiveOperationException {
            Object c = org.geysermc.geyser.api.GeyserApi.api().connectionByUuid(id);
            return c == null ? null : new String[]{name(c, "platform"), name(c, "inputMode")};
        }

        private static String name(Object c, String method) throws ReflectiveOperationException {
            return c.getClass().getMethod(method).invoke(c) instanceof Enum<?> e ? e.name() : "";
        }
    }

    boolean isBedrock(Player p) {
        return p != null && isBedrock(p.getUniqueId());
    }

    boolean isBedrock(UUID id) {
        try {
            return bridge != null && id != null && bridge.isBedrock(id);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Send any Cumulus form (used by DialogueManager Hybrid Choice Forms as well as GUI Studio). */
    boolean sendForm(UUID id, Object form) {
        return bridge != null && id != null && form != null && bridge.send(id, form);
    }

    /** Sends the menu as a form. Any thread is fine; results come back on the player's thread. */
    void open(Player p, MenuDef menu) {
        if (!canSendForms()) {
            if (bridge != null) bridge.send(p.getUniqueId(), null);
            return;
        }
        if (plugin.hudMap().waitFor(p, menu, () -> { if (p.isOnline()) open(p, menu); })) return;
        CumulusForms.open(this, p, menu, menu.bedrockFill && menu.bedrockTypeFirst());
    }

    /** Text of a form: §-codes, and the icon characters the Bedrock pack uses */
    private static String text(KaizerCorePlugin plugin, String raw) {
        String s = Texts.section(raw);
        BedrockHex hex = plugin.bedrockHex();
        return hex == null ? s : hex.icons().swap(s);
    }

    /** Prevents Bedrock JSON UI strtod() / #property expression parsing from swallowing labels starting with #, $, symbols, or digits. */
    private static String safeBedrockText(String text, String hexColor) {
        if (text == null || text.isEmpty()) return "";
        if (text.charAt(0) == '§') return text;
        int idx = 0;
        while (idx < text.length() && Character.isWhitespace(text.charAt(idx))) idx++;
        if (idx >= text.length()) return text;
        char c = text.charAt(idx);
        if (c == '#' || c == '$' || c == '@' || c == '%' || !Character.isLetter(c)) {
            return "§" + nearestBedrockColor(hexColor) + text;
        }
        // seen in game: buttons that say only "Yes" and "No" stayed empty
        if (VALUE_WORDS.contains(text.trim().toLowerCase(java.util.Locale.ROOT))) return "§" + nearestBedrockColor(hexColor) + text;
        return text;
    }

    private static final java.util.Set<String> VALUE_WORDS = java.util.Set.of("yes", "no", "true", "false", "on", "off", "null", "none", "nan", "inf", "infinity");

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
        int bestIdx = 15;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < pal.length; i++) {
            int dr = r - pal[i][0], dg = g - pal[i][1], db = b - pal[i][2];
            int dist = dr * dr + dg * dg + db * db;
            if (dist < bestDist) { bestDist = dist; bestIdx = i; }
        }
        return codes[bestIdx];
    }

    private int resolveControlIndex(Player p, MenuDef.Element e) {
        java.util.List<String> vals = e.controlValues;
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

    /**
     * The same page again after a click, one tick later: the game is still taking the old page down when its answer
     * arrives, and a page sent in that moment was now and then left empty (nothing to see, nothing to press).
     */
    private void reopen(Player p, MenuDef menu) {
        Sched.entityLater(plugin, p, 1, () -> open(p, menu));
    }

    /** Text ("kzs05|Text", "kzh05|" = hidden) and picture of every form button of a page */
    void slotTexts(Player p, MenuDef menu, String[] texts, String[] pictures) { CumulusForms.slotTexts(this, p, menu, texts, pictures); }

    /** bedrock.display-debug: which page a player was sent and what came back */
    void note(Player p, String what) {
        if (plugin.bedrockDisplayDebug()) plugin.getLogger().info("[Form] " + p.getName() + " " + what);
    }

    /**
     * Players whose click is being worked on. The page is shown again after it anyway: an addon that asks for a refresh in
     * its action would send it twice, and the first one, sent while the old page still closes, could end the menu.
     */
    private final java.util.Set<UUID> answering = java.util.concurrent.ConcurrentHashMap.newKeySet();

    boolean answering(UUID id) { return answering.contains(id); }

    private void clicked(Player p, MenuDef menu, int slot) {
        if (!p.isOnline()) return;
        MenuDef.Element pressed = menu.bySlot(slot);
        note(p, "pressed " + slot + (pressed == null ? "" : " " + pressed.id) + " on " + menu.id);
        remember(p, menu, menu.bySlot(slot));
        // 1. Check inline control zones & expanded dropdown popup options first (100% in-place parity with Java)
        for (MenuDef.Element ce : menu.elements) {
            if (ce.type != MenuDef.Type.CONTROL || ce.bedrockControl == null || !ConditionEval.all(plugin, p, ce.visibility)) continue;
            MenuDef.BedrockControl bc = ce.bedrockControl;
            if (bc.popup() != null && (ce.bedrockOwnList || ce.id.equals(openDropdown.get(p.getUniqueId())))) {
                for (MenuDef.BedrockPopupItem it : bc.popup().items()) {
                    if (it.slot() == slot) {
                        openDropdown.remove(p.getUniqueId());
                        plugin.setControlValue(p, ce, it.val());
                        finishControlClick(p, menu, ce);
                        return;
                    }
                }
            }
            for (MenuDef.BedrockZone z : bc.zones()) {
                if (z.slot() != slot) continue;
                if ("dropdown".equals(z.op())) {
                    if (ce.id.equals(openDropdown.get(p.getUniqueId()))) openDropdown.remove(p.getUniqueId());
                    else openDropdown.put(p.getUniqueId(), ce.id);
                    reopen(p, menu);
                    return;
                }
                openDropdown.remove(p.getUniqueId());
                java.util.List<String> vals = ce.controlValues;
                if (vals != null && !vals.isEmpty()) {
                    int curIdx = resolveControlIndex(p, ce);
                    String cur = vals.get(curIdx);
                    String next = switch (z.op()) {
                        case "prev" -> vals.get(Math.max(0, curIdx - 1));
                        case "next" -> vals.get(Math.min(vals.size() - 1, curIdx + 1));
                        case "toggle" -> "on".equals(cur) && vals.contains("off") ? "off" : (vals.contains("on") ? "on" : vals.get((curIdx + 1) % vals.size()));
                        default -> (z.val() != null && !z.val().isEmpty()) ? z.val() : cur;
                    };
                    plugin.setControlValue(p, ce, next);
                }
                finishControlClick(p, menu, ce);
                return;
            }
        }
        openDropdown.remove(p.getUniqueId());
        MenuDef.Element e = menu.bySlot(slot);
        if (e != null && e.type == MenuDef.Type.MAP && plugin.hudMap().toSpot(p, e, slot - e.bedrockSlot)) {
            plugin.hudMap().whenReady(p, menu, () -> { if (p.isOnline()) plugin.open(p, menu, false); });
            return;
        }
        if (e != null && e.type == MenuDef.Type.INPUT) {
            // the same page with real text fields; the next page is a list of buttons again
            if (menu.bedrockFill && e.bedrockInline) {
                Sched.entityLater(plugin, p, 1, () -> {
                    if (p.isOnline() && canSendForms()) CumulusForms.open(this, p, menu, true);
                });
            } else openInputForm(p, menu, e);
            return;
        }
        if (e != null && e.type == MenuDef.Type.CONTROL && ConditionEval.all(plugin, p, e.visibility)) {
            if ("switch".equals(e.controlKind) || "checkbox".equals(e.controlKind)) {
                String cur = plugin.getSessionVar(p.getUniqueId(), e.varName, e.defaultValue);
                boolean isOn = "on".equalsIgnoreCase(cur) || "true".equalsIgnoreCase(cur) || "1".equals(cur);
                plugin.setControlValue(p, e, isOn ? "off" : "on");
                finishControlClick(p, menu, e);
                return;
            }
            openControlForm(p, menu, e);
            return;
        }
        if (e == null || e.type != MenuDef.Type.BUTTON || !ConditionEval.all(plugin, p, e.visibility)) {
            // a text slot (not clickable in our pack) or an unknown button: show the menu again
            reopen(p, menu);
            return;
        }
        Actions.After after;
        answering.add(p.getUniqueId());
        try {
            after = Actions.run(plugin, p, menu, e, true);
        } finally {
            answering.remove(p.getUniqueId());
        }
        if (after == Actions.After.CLOSE) {
            plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BUTTON_CLOSE, true);
            plugin.clearBedrockSession(p.getUniqueId());
        } else if (after == Actions.After.STAY) {
            // a form closes on every click: show the same page again unless the button closes it or opens another.
            // A map on it stays where it was
            plugin.hudMap().keepViews(p);
            reopen(p, menu);
        }
    }

    /**
     * The answer to a page with fields: what was typed is kept first, then the pressed button does its work.
     * typed: by slot, null where nothing can be typed; slot: the pressed button, -1 = sent without one.
     */
    private void filled(Player p, MenuDef menu, String[] typed, int slot) {
        if (!p.isOnline()) return;
        java.util.List<MenuDef.Element> changed = new java.util.ArrayList<>();
        for (MenuDef.Element e : menu.elements) {
            if (e.type != MenuDef.Type.INPUT || !e.bedrockInline || e.bedrockSlot < 0 || e.bedrockSlot >= typed.length || typed[e.bedrockSlot] == null) continue;
            if (!ConditionEval.all(plugin, p, e.visibility)) continue;
            if ("password".equals(e.inputType)) {
                // an empty field keeps what was typed before
                if (!typed[e.bedrockSlot].isEmpty()) plugin.authMe().type(p, e.varName, typed[e.bedrockSlot]);
                continue;
            }
            String was = plugin.getSessionVar(p.getUniqueId(), e.varName, e.defaultValue), now = inputValue(e, typed[e.bedrockSlot], was);
            if (now.equals(was)) continue;
            plugin.setPlayerInputVar(p.getUniqueId(), e.varName, now);
            changed.add(e);
        }
        if (plugin.bedrockDisplayDebug()) plugin.getLogger().info("[Fill] " + menu.id + " button=" + slot + " changed=" + changed.stream().map(e -> e.varName).toList());
        if (slot < 0 && menu.bedrockSubmit >= 0) {
            MenuDef.Element main = menu.bySlot(menu.bedrockSubmit);
            if (main != null && ConditionEval.all(plugin, p, main.visibility)) slot = menu.bedrockSubmit;
        }
        if (slot >= 0) {
            clicked(p, menu, slot);
            return;
        }
        for (MenuDef.Element e : changed) {
            if (e.actions == null || e.actions.isEmpty()) continue;
            Actions.After after = Actions.run(plugin, p, menu, e, true);
            if (after == Actions.After.CLOSE) {
                plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BUTTON_CLOSE, true);
                plugin.clearBedrockSession(p.getUniqueId());
            }
            if (after != Actions.After.STAY) return;
        }
        reopen(p, menu);
    }

    /** What a player typed, as the value of the input: a number stays between its limits, nonsense keeps the old value */
    private static String inputValue(MenuDef.Element el, String typed, String old) {
        String t = typed == null ? "" : typed.trim();
        if ("text".equals(el.inputType)) return t;
        try {
            double n = Double.parseDouble(t.replace(",", ""));
            if (!Double.isFinite(n)) return old == null ? "" : old;
            return KaizerCorePlugin.formatNumber(Math.max(el.inputMin, Math.min(el.inputMax, n)));
        } catch (NumberFormatException ex) {
            return old == null ? "" : old;
        }
    }

    private void finishControlClick(Player p, MenuDef menu, MenuDef.Element e) {
        Actions.After after = e.actions.isEmpty() && e.onActions.isEmpty() && e.offActions.isEmpty()
                ? Actions.After.STAY : Actions.run(plugin, p, menu, e, true);
        if (after == Actions.After.CLOSE) {
            openDropdown.remove(p.getUniqueId());
            plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BUTTON_CLOSE, true);
            plugin.clearBedrockSession(p.getUniqueId());
        } else if (after == Actions.After.STAY) {
            reopen(p, menu);
        } else if (after == Actions.After.OPENED_OTHER) {
            openDropdown.remove(p.getUniqueId());
        }
    }

    /** Native Bedrock Cumulus CustomForm dialog for interactive number / slider / text inputs. */
    void openInputForm(Player p, MenuDef menu, MenuDef.Element el) {
        if (!p.isOnline() || !canSendForms()) return;
        CumulusForms.openInputForm(this, p, menu, el);
    }

    void openSellPriceForm(Player p, MenuDef menu, org.bukkit.inventory.ItemStack hand) {
        if (!p.isOnline() || !canSendForms()) return;
        CumulusForms.openSellPriceForm(this, p, menu, hand);
    }

    boolean openCustomInputForm(Player p, String title, String initial, java.util.function.Consumer<String> onSubmit) {
        if (p == null || !p.isOnline() || !canSendForms() || onSubmit == null) return false;
        return CumulusForms.openCustomInputForm(this, p, title, initial, onSubmit);
    }

    /** Native Bedrock Cumulus CustomForm dialog for inline controls (slider / stepper / segmented / dropdown). */
    void openControlForm(Player p, MenuDef menu, MenuDef.Element el) {
        if (!p.isOnline() || !canSendForms()) return;
        CumulusForms.openControlForm(this, p, menu, el);
    }

    /** Opens an in-place animated crate spin on the same Bedrock menu page and awards the server-rolled outcome. */
    void openSpinForm(Player p, MenuDef menu, MenuDef.Element rouletteEl) {
        if (!p.isOnline() || !canSendForms() || rouletteEl.rewards.isEmpty()) return;
        CumulusForms.openSpinForm(this, p, menu, rouletteEl);
    }

    /** Isolated Cumulus form builder (never loaded when neither Floodgate nor Geyser-Spigot is on this server). */
    private static final class CumulusForms {
        /** typing: as the fill-in form with the real text fields; else as a list of buttons */
        static void open(BedrockMenus bm, Player p, MenuDef menu, boolean typing) {
            KaizerCorePlugin plugin = bm.plugin;
            if (!plugin.fireOpenEvent(p, menu, true)) return;
            boolean again = menu.bedrockSmooth && plugin.bedrockMenuOpen(p.getUniqueId());
            plugin.setBedrockMenu(p.getUniqueId(), menu.id);
            plugin.hudMap().openedMenu(p, menu);
            long sent = System.currentTimeMillis();
            bm.note(p, "open " + menu.id + (typing ? " (typing)" : "") + (again ? " after another page" : ""));
            Runnable closed = () -> Sched.entity(plugin, p, () -> {
                bm.note(p, "closed " + menu.id + " after " + (System.currentTimeMillis() - sent) + " ms");
                bm.openDropdown.remove(p.getUniqueId());
                bm.places.remove(p.getUniqueId());
                plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BEDROCK_DISMISSED, true);
                plugin.clearBedrockSession(p.getUniqueId());
            });
            org.geysermc.cumulus.form.Form form;
            if (typing) form = fillForm(bm, p, menu, again, closed);
            else {
                org.geysermc.cumulus.form.SimpleForm.Builder b = org.geysermc.cumulus.form.SimpleForm.builder()
                        .title(bm.pageTitle(p, menu))
                        .content(bm.smoothText(p, menu, again));
                addMenuSlotButtons(bm, b, p, menu);
                b.validResultHandler(res -> {
                    int id = res.clickedButtonId();
                    Sched.entity(plugin, p, () -> bm.clicked(p, menu, id));
                });
                b.closedOrInvalidResultHandler(closed);
                form = b.build();
            }
            if (!bm.bridge.send(p.getUniqueId(), form)) {
                plugin.getLogger().warning("Could not send menu " + menu.id + " to Bedrock player " + p.getName());
                plugin.clearBedrockSession(p.getUniqueId());
                return;
            }
            Actions.playSound(p, menu.openSound);
        }

        /**
         * The page as a fill-in form: entry n is slot n, a text field for a field and a switch for everything else
         * (the pack draws it as a button, see gs_smooth.js toFill). Such a form has no text and no pictures of its own:
         * the text goes behind the marker in the title, the path of a picture behind the marker of its entry.
         */
        private static org.geysermc.cumulus.form.Form fillForm(BedrockMenus bm, Player p, MenuDef menu, boolean again, Runnable closed) {
            String[] slots = new String[Math.max(0, menu.bedrockSlots)], images = new String[slots.length];
            slotTexts(bm, p, menu, slots, images);
            MenuDef.Element[] fields = new MenuDef.Element[slots.length];
            for (MenuDef.Element e : menu.elements) {
                if (e.type == MenuDef.Type.INPUT && e.bedrockInline && e.bedrockSlot >= 0 && e.bedrockSlot < slots.length) fields[e.bedrockSlot] = e;
            }
            org.geysermc.cumulus.form.CustomForm.Builder b = org.geysermc.cumulus.form.CustomForm.builder()
                    .title(menu.bedrockTitle.substring(0, menu.bedrockTitle.indexOf('|') + 1) + bm.smoothText(p, menu, again));
            for (int i = 0; i < slots.length; i++) {
                MenuDef.Element f = fields[i];
                if (f != null) {
                    String now = "password".equals(f.inputType) ? "" : bm.plugin.getSessionVar(p.getUniqueId(), f.varName, f.defaultValue);
                    b.input(slots[i].substring(0, slots[i].indexOf('|') + 1), "", now == null ? "" : now);
                } else {
                    b.toggle(images[i] != null && !images[i].isBlank() ? slots[i] + images[i] : slots[i], false);
                }
            }
            b.validResultHandler(res -> {
                String[] typed = new String[slots.length];
                int pressed = -1;
                for (int i = 0; i < slots.length; i++) {
                    if (fields[i] != null) typed[i] = res.asInput(i);
                    else if (pressed < 0 && res.asToggle(i)) pressed = i;
                }
                int slot = pressed;
                Sched.entity(bm.plugin, p, () -> bm.filled(p, menu, typed, slot));
            });
            b.closedOrInvalidResultHandler(closed);
            return b.build();
        }

        private static void addMenuSlotButtons(BedrockMenus bm, org.geysermc.cumulus.form.SimpleForm.Builder b, Player p, MenuDef menu) {
            String[] slots = new String[Math.max(0, menu.bedrockSlots)], images = new String[slots.length];
            slotTexts(bm, p, menu, slots, images);
            for (int i = 0; i < slots.length; i++) {
                if (images[i] != null && !images[i].isBlank()) {
                    b.button(slots[i], org.geysermc.cumulus.util.FormImage.of(org.geysermc.cumulus.util.FormImage.Type.PATH, images[i]));
                } else {
                    b.button(slots[i]);
                }
            }
        }

        /** Text and picture of every slot of the page */
        private static void slotTexts(BedrockMenus bm, Player p, MenuDef menu, String[] slots, String[] slotImages) {
            KaizerCorePlugin plugin = bm.plugin;
            for (int i = 0; i < slots.length; i++) slots[i] = String.format("kzs%02d|", i);
            for (MenuDef.Element e : menu.elements) {
                if (e.type == MenuDef.Type.CONTROL && e.bedrockControl != null) {
                    MenuDef.BedrockControl bc = e.bedrockControl;
                    boolean vis = ConditionEval.all(plugin, p, e.visibility);
                    if (!vis) {
                        if (bc.visualSlot() >= 0 && bc.visualSlot() < slots.length) slots[bc.visualSlot()] = String.format("kzh%02d|", bc.visualSlot());
                        for (MenuDef.BedrockZone z : bc.zones()) {
                            if (z.slot() >= 0 && z.slot() < slots.length) slots[z.slot()] = String.format("kzh%02d|", z.slot());
                        }
                        if (bc.popup() != null) {
                            int pv = bc.popup().visualSlot();
                            if (pv >= 0 && pv < slots.length) slots[pv] = String.format("kzh%02d|", pv);
                            for (MenuDef.BedrockPopupItem it : bc.popup().items()) {
                                if (it.slot() >= 0 && it.slot() < slots.length) slots[it.slot()] = String.format("kzh%02d|", it.slot());
                            }
                        }
                        continue;
                    }
                    int curIdx = bm.resolveControlIndex(p, e);
                    if (bc.visualSlot() >= 0 && bc.visualSlot() < slots.length) {
                        slots[bc.visualSlot()] = String.format("kzs%02d|", bc.visualSlot());
                        slotImages[bc.visualSlot()] = bc.texPrefix() + "_s" + curIdx;
                    }
                    for (MenuDef.BedrockZone z : bc.zones()) {
                        if (z.slot() >= 0 && z.slot() < slots.length) slots[z.slot()] = String.format("kzs%02d|", z.slot());
                    }
                    if (bc.popup() != null) {
                        // a list that opens on the player's own device is always there
                        boolean ddOpen = e.bedrockOwnList || e.id.equals(bm.openDropdown.get(p.getUniqueId()));
                        int pv = bc.popup().visualSlot();
                        if (pv >= 0 && pv < slots.length) {
                            slots[pv] = String.format(ddOpen ? "kzs%02d|" : "kzh%02d|", pv);
                            if (ddOpen) slotImages[pv] = bc.texPrefix() + "_pop_s" + curIdx;
                        }
                        for (MenuDef.BedrockPopupItem it : bc.popup().items()) {
                            if (it.slot() >= 0 && it.slot() < slots.length) {
                                slots[it.slot()] = String.format(ddOpen ? "kzs%02d|" : "kzh%02d|", it.slot());
                            }
                        }
                    }
                    continue;
                }
                if (e.bedrockSlot < 0 || e.bedrockSlot >= slots.length) continue;
                if (!ConditionEval.all(plugin, p, e.visibility)) {
                    // the rows of a map have no switch of their own: hidden, they are empty
                    int rows = e.type == MenuDef.Type.MAP && e.mapCols > 0 ? 1 + e.mapRows + e.mapFarRows : 0;
                    for (int i = e.bedrockSlot; i < Math.min(slots.length, e.bedrockSlot + e.bedrockParts); i++) slots[i] = String.format(i > e.bedrockSlot && i < e.bedrockSlot + rows ? "kzs%02d|" : "kzh%02d|", i);
                    if (e.type == MenuDef.Type.MAP && e.mapLabels > 0 && e.mapLabelSlot >= 0) {
                        for (int i = 0; i < e.mapLabels && e.mapLabelSlot + i < slots.length; i++) slots[e.mapLabelSlot + i] = String.format("kzh%02d|", e.mapLabelSlot + i);
                    }
                    continue;
                }
                if (e.type == MenuDef.Type.MAP && e.mapCols > 0) {
                    String[] rows = plugin.hudMap().rows(p, e);
                    for (int i = 0; i < rows.length && e.bedrockSlot + i < slots.length; i++) slots[e.bedrockSlot + i] = String.format(rows[i] == null ? "kzh%02d|" : "kzs%02d|", e.bedrockSlot + i) + (rows[i] == null ? "" : rows[i]);
                    if (e.mapLabels > 0 && e.mapLabelSlot >= 0) {
                        String[] labels = plugin.hudMap().mapLabels(p, e);
                        for (int i = 0; i < labels.length && e.mapLabelSlot + i < slots.length; i++) {
                            int slotIdx = e.mapLabelSlot + i;
                            slots[slotIdx] = String.format(labels[i] == null ? "kzh%02d|" : "kzs%02d|", slotIdx) + (labels[i] == null ? "" : labels[i]);
                        }
                    }
                    continue;
                }
                if (e.type == MenuDef.Type.MAP) {
                    slots[e.bedrockSlot] = String.format("kzs%02d|", e.bedrockSlot)
                            + ("world".equalsIgnoreCase(e.mapMode) ? plugin.hudMap().worldSnapshot(p, e) : plugin.hudMap().snapshot(p, e));
                    continue;
                }
                if (e.type == MenuDef.Type.TILES) {
                    String[] parts = TilesData.bedrock(plugin.resolveText(p, e.tilesSource), e);
                    for (int i = 0; i < parts.length && e.bedrockSlot + i < slots.length; i++) slots[e.bedrockSlot + i] = String.format("kzs%02d|", e.bedrockSlot + i) + parts[i];
                    continue;
                }
                if (e.type == MenuDef.Type.CHART) {
                    slots[e.bedrockSlot] = String.format("kzs%02d|", e.bedrockSlot) + ChartData.bedrock(plugin.resolveText(p, e.chartSource), e.chartColumns);
                    continue;
                }
                if (e.type == MenuDef.Type.ITEM) {
                    slots[e.bedrockSlot] = String.format("kzs%02d|", e.bedrockSlot);
                    org.bukkit.inventory.ItemStack dynStack = plugin.dynamicItem(p, e.id);
                    slotImages[e.bedrockSlot] = (dynStack != null && !dynStack.getType().isAir())
                            ? Items.bedrockTextureOfStack(plugin, dynStack)
                            : (!e.bedrockTexture.isEmpty() ? e.bedrockTexture : Items.bedrockTextureOf(plugin, p, e.item));
                    continue;
                }
                if (e.type != MenuDef.Type.BUTTON && e.type != MenuDef.Type.TEXT && e.type != MenuDef.Type.INPUT && e.type != MenuDef.Type.CONTROL) {
                    slots[e.bedrockSlot] = String.format("kzs%02d|", e.bedrockSlot);
                    continue;
                }
                String dyn = plugin.dynamicText(p, e.id);
                String raw;
                if (e.type == MenuDef.Type.INPUT) {
                    String cur = plugin.getSessionVar(p.getUniqueId(), e.varName, e.defaultValue);
                    if (menu.bedrockFill && e.bedrockInline) {
                        // a field that is not typed in right now: what is in it, or its hint
                        boolean secret = "password".equals(e.inputType);
                        cur = secret || cur == null || cur.isBlank() ? e.placeholder : cur;
                    }
                    raw = dyn != null ? dyn : ((e.prefix != null ? e.prefix : "") + cur + (e.suffix != null ? e.suffix : ""));
                } else if (e.type == MenuDef.Type.CONTROL) {
                    String cur = plugin.getSessionVar(p.getUniqueId(), e.varName, e.defaultValue);
                    if ("switch".equals(e.controlKind)) {
                        boolean isOn = "on".equalsIgnoreCase(cur) || "true".equalsIgnoreCase(cur) || "1".equals(cur);
                        raw = isOn ? ("§a" + e.controlOnLabel) : ("§7" + e.controlOffLabel);
                    } else if ("checkbox".equals(e.controlKind)) {
                        boolean isOn = "on".equalsIgnoreCase(cur) || "true".equalsIgnoreCase(cur) || "1".equals(cur);
                        raw = (isOn ? "§a[✓] " : "§7[ ] ") + (isOn ? e.controlOnLabel : e.controlOffLabel);
                    } else {
                        raw = e.choiceLabel(cur) + (e.controlUnit != null ? e.controlUnit : "");
                    }
                } else {
                    raw = dyn != null ? dyn : (e.type == MenuDef.Type.BUTTON ? e.label : e.text);
                }
                String elCol = e.type == MenuDef.Type.BUTTON ? e.labelColor
                        : ((e.type == MenuDef.Type.INPUT || e.type == MenuDef.Type.CONTROL) ? e.textColor : e.color);
                String resolved = safeBedrockText(text(plugin, plugin.resolveText(p, raw)), elCol);
                if (e.type == MenuDef.Type.BUTTON && e.isToggle()) {
                    boolean isOn = plugin.getToggle(p, e);
                    slots[e.bedrockSlot] = String.format("kzs%02d:%d|", e.bedrockSlot, isOn ? 1 : 0) + resolved;
                } else {
                    slots[e.bedrockSlot] = String.format("kzs%02d|", e.bedrockSlot) + resolved;
                }
            }
        }

        static void openInputForm(BedrockMenus bm, Player p, MenuDef menu, MenuDef.Element el) {
            KaizerCorePlugin plugin = bm.plugin;
            String title = text(plugin, plugin.resolveText(p, el.promptTitle != null && !el.promptTitle.isBlank() ? el.promptTitle : menu.title));
            boolean secret = "password".equals(el.inputType);
            String curVal = secret ? "" : plugin.getSessionVar(p.getUniqueId(), el.varName, el.defaultValue);
            String fieldLabel = text(plugin, plugin.resolveText(p, (el.name != null && !el.name.isBlank() ? el.name : el.varName)));
            boolean sliderMode = "slider".equals(el.inputType);

            org.geysermc.cumulus.form.CustomForm.Builder cb = org.geysermc.cumulus.form.CustomForm.builder().title(title);
            if (sliderMode) {
                float min = (float) el.inputMin;
                float max = (float) Math.max(el.inputMin + 1, el.inputMax);
                float step = (float) Math.max(0.01, el.inputStep);
                float defNum = min;
                try {
                    float parsed = Float.parseFloat(curVal);
                    if (Float.isFinite(parsed)) defNum = Math.max(min, Math.min(max, parsed));
                } catch (NumberFormatException ignored) {}
                cb.slider(fieldLabel, min, max, step, defNum);
            } else {
                cb.input(fieldLabel, text(plugin, el.placeholder != null ? el.placeholder : ""), curVal != null ? curVal : "");
            }

            cb.validResultHandler(res -> Sched.entity(plugin, p, () -> {
                String out;
                if (sliderMode) {
                    float fv = res.asSlider(0);
                    out = Float.isFinite(fv)
                            ? KaizerCorePlugin.formatNumber(Math.max(el.inputMin, Math.min(el.inputMax, fv)))
                            : (curVal == null ? "" : curVal);
                } else {
                    out = secret ? res.asInput(0) : inputValue(el, res.asInput(0), curVal);
                }
                if (secret) {
                    plugin.authMe().type(p, el.varName, out == null ? "" : out);
                    Sched.entityLater(plugin, p, 1, () -> plugin.openBedrock(p, menu));
                    return;
                }
                plugin.setPlayerInputVar(p.getUniqueId(), el.varName, out);
                if (el.actions != null && !el.actions.isEmpty()) {
                    Actions.After after = Actions.run(plugin, p, menu, el, true);
                    if (after == Actions.After.CLOSE) {
                        plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BUTTON_CLOSE, true);
                        plugin.clearBedrockSession(p.getUniqueId());
                        return;
                    } else if (after == Actions.After.OPENED_OTHER) {
                        return;
                    }
                }
                Sched.entityLater(plugin, p, 1, () -> plugin.openBedrock(p, menu));
            }));

            cb.closedOrInvalidResultHandler(() -> Sched.entityLater(plugin, p, 1, () -> plugin.openBedrock(p, menu)));
            if (!bm.bridge.send(p.getUniqueId(), cb.build())) {
                Sched.entityLater(plugin, p, 1, () -> plugin.openBedrock(p, menu));
            }
        }

        static void openSellPriceForm(BedrockMenus bm, Player p, MenuDef menu, org.bukkit.inventory.ItemStack hand) {
            KaizerCorePlugin plugin = bm.plugin;
            String itemName = hand.getType().getKey().getKey().replace('_', ' ');
            org.bukkit.inventory.meta.ItemMeta meta = hand.getItemMeta();
            if (meta != null && meta.hasDisplayName() && meta.displayName() != null) {
                String s = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(meta.displayName()).trim();
                if (!s.isEmpty()) itemName = s;
            }
            org.geysermc.cumulus.form.CustomForm.Builder cb = org.geysermc.cumulus.form.CustomForm.builder()
                    .title("Sell Hand Item")
                    .input("Sell price for " + itemName + " x" + hand.getAmount(), "e.g. 5000", "1000");
            cb.validResultHandler(res -> Sched.entity(plugin, p, () -> {
                String raw = res.asInput(0);
                String val = raw == null ? "" : raw.trim();
                if (plugin.auctions() != null && !val.isEmpty()) {
                    plugin.auctions().handleAction(p, "sell:" + val, () -> plugin.refreshOpenForPlayer(p));
                }
                Sched.entityLater(plugin, p, 2, () -> plugin.openBedrock(p, menu));
            }));
            cb.closedOrInvalidResultHandler(() -> Sched.entityLater(plugin, p, 1, () -> plugin.openBedrock(p, menu)));
            if (!bm.bridge.send(p.getUniqueId(), cb.build())) {
                Sched.entityLater(plugin, p, 1, () -> plugin.openBedrock(p, menu));
            }
        }

        static boolean openCustomInputForm(BedrockMenus bm, Player p, String titleRaw, String initial,
                                           java.util.function.Consumer<String> onSubmit) {
            KaizerCorePlugin plugin = bm.plugin;
            String title = text(plugin, plugin.resolveText(p, titleRaw == null || titleRaw.isBlank() ? "Input" : titleRaw));
            org.geysermc.cumulus.form.CustomForm.Builder cb = org.geysermc.cumulus.form.CustomForm.builder()
                    .title(title)
                    .input("", "", initial == null ? "" : initial);
            cb.validResultHandler(res -> Sched.entity(plugin, p, () -> {
                String val = res.asInput(0);
                try { onSubmit.accept(val == null ? "" : val); }
                catch (Throwable t) { plugin.getLogger().warning("openInput callback error: " + t.getMessage()); }
                if (plugin.bedrockHud() != null && plugin.bedrockHud().isOpen(p)) {
                    Sched.entityLater(plugin, p, 1, () -> plugin.bedrockHud().rearm(p));
                }
            }));
            cb.closedOrInvalidResultHandler(() -> Sched.entity(plugin, p, () -> {
                if (plugin.bedrockHud() != null && plugin.bedrockHud().isOpen(p)) {
                    Sched.entityLater(plugin, p, 1, () -> plugin.bedrockHud().rearm(p));
                }
            }));
            return bm.bridge.send(p.getUniqueId(), cb.build());
        }

        static void openControlForm(BedrockMenus bm, Player p, MenuDef menu, MenuDef.Element el) {
            KaizerCorePlugin plugin = bm.plugin;
            java.util.List<String> vals = el.controlValues;
            if (vals == null || vals.isEmpty()) {
                Sched.entityLater(plugin, p, 1, () -> bm.open(p, menu));
                return;
            }
            String title = text(plugin, plugin.resolveText(p, (el.name != null && !el.name.isBlank() ? el.name : menu.title)));
            String curVal = plugin.getSessionVar(p.getUniqueId(), el.varName, el.defaultValue);
            int curIdx = 0;
            for (int i = 0; i < vals.size(); i++) {
                if (vals.get(i).equalsIgnoreCase(curVal)) { curIdx = i; break; }
            }
            boolean isSlider = "slider".equals(el.controlKind) || "stepper".equals(el.controlKind);
            java.util.List<String> labels = new java.util.ArrayList<>(vals.size());
            String unit = el.controlUnit != null ? el.controlUnit : "";
            for (String v : vals) labels.add(isSlider && !unit.isEmpty() ? (v + unit) : el.choiceLabel(v));

            org.geysermc.cumulus.form.CustomForm.Builder cb = org.geysermc.cumulus.form.CustomForm.builder().title(title);
            if (isSlider) {
                cb.stepSlider(title, labels, curIdx);
            } else {
                cb.dropdown(title, labels, curIdx);
            }
            cb.validResultHandler(res -> Sched.entity(plugin, p, () -> {
                int pickedIdx = isSlider ? res.asStepSlider(0) : res.asDropdown(0);
                if (pickedIdx >= 0 && pickedIdx < vals.size()) {
                    plugin.setControlValue(p, el, vals.get(pickedIdx));
                }
                if (el.actions != null && !el.actions.isEmpty()) {
                    Actions.After after = Actions.run(plugin, p, menu, el, true);
                    if (after == Actions.After.CLOSE) {
                        plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BUTTON_CLOSE, true);
                        plugin.clearBedrockSession(p.getUniqueId());
                        return;
                    } else if (after == Actions.After.OPENED_OTHER) {
                        return;
                    }
                }
                Sched.entityLater(plugin, p, 1, () -> bm.open(p, menu));
            }));
            cb.closedOrInvalidResultHandler(() -> Sched.entityLater(plugin, p, 1, () -> bm.open(p, menu)));
            if (!bm.bridge.send(p.getUniqueId(), cb.build())) {
                Sched.entityLater(plugin, p, 1, () -> bm.open(p, menu));
            }
        }

        static void openSpinForm(BedrockMenus bm, Player p, MenuDef menu, MenuDef.Element rouletteEl) {
            KaizerCorePlugin plugin = bm.plugin;
            boolean isWin = RoulettePart.rollIsWin(rouletteEl);
            MenuDef.Reward winner = RoulettePart.rollWinner(rouletteEl.rewards);
            MenuDef.Reward shown = isWin ? winner : RoulettePart.MISS_CARD;
            String winnerTex = Items.bedrockTextureOf(plugin, p, shown.item());
            String ns = !menu.titleNamespace().isEmpty() ? menu.titleNamespace() : plugin.studioOf(menu).namespace;
            String title = "kz:" + ns + ":spin:" + menu.id + ":" + rouletteEl.id + (isWin ? "|" : "|MISS");

            java.util.concurrent.atomic.AtomicBoolean granted = new java.util.concurrent.atomic.AtomicBoolean(false);
            Runnable grant = () -> {
                if (!granted.compareAndSet(false, true)) return;
                if (isWin) {
                    plugin.setSessionVar(p.getUniqueId(), "reward_id", winner.id());
                    plugin.setSessionVar(p.getUniqueId(), "reward_name", winner.name());
                    plugin.setSessionVar(p.getUniqueId(), "reward_item", winner.item());
                    Actions.playSound(p, rouletteEl.winSound);
                    Actions.runList(plugin, p, menu, winner.actions(), true);
                } else {
                    plugin.setSessionVar(p.getUniqueId(), "reward_id", "miss");
                    plugin.setSessionVar(p.getUniqueId(), "reward_name", "MISS");
                    plugin.setSessionVar(p.getUniqueId(), "reward_item", "");
                    Actions.playSound(p, rouletteEl.loseSound);
                    if (rouletteEl.loseMessage != null && !rouletteEl.loseMessage.isBlank()) {
                        p.sendMessage(Texts.component(plugin.resolveText(p, rouletteEl.loseMessage)));
                    }
                }
            };

            long ticks = Math.max(20L, Math.round(rouletteEl.durationSec * 20.0));
            double[] tickFracs = {0.10, 0.22, 0.36, 0.52, 0.70, 0.86};
            for (int i = 0; i < tickFracs.length; i++) {
                final float mul = 0.85f + i * 0.11f;
                long dt = Math.max(2L, Math.round(ticks * tickFracs[i]));
                Sched.entityLater(plugin, p, dt, () -> {
                    if (p.isOnline() && !granted.get()) Actions.playSoundPitch(p, rouletteEl.tickSound, mul);
                });
            }
            Sched.entityLater(plugin, p, ticks, () -> { if (p.isOnline()) grant.run(); });

            org.geysermc.cumulus.form.SimpleForm.Builder b = org.geysermc.cumulus.form.SimpleForm.builder().title(title).content("");
            addMenuSlotButtons(bm, b, p, menu);
            int winSlot = Math.max(0, menu.bedrockSlots);
            String rawResult = isWin ? ("&a&l" + winner.name()) : "&c&lMISS! Try Again";
            String resHex = isWin ? "#55ff55" : "#ff5555";
            String btnText = String.format("kzs%02d|", winSlot) + safeBedrockText(text(plugin, rawResult), resHex);
            if (winnerTex != null && !winnerTex.isBlank()) {
                b.button(btnText, org.geysermc.cumulus.util.FormImage.of(org.geysermc.cumulus.util.FormImage.Type.PATH, winnerTex));
            } else {
                b.button(btnText);
            }

            b.validResultHandler(res -> Sched.entity(plugin, p, () -> {
                grant.run();
                int id = res.clickedButtonId();
                if (id >= 0 && id < menu.bedrockSlots) bm.clicked(p, menu, id);
                else bm.open(p, menu);
            }));
            b.closedOrInvalidResultHandler(() -> Sched.entity(plugin, p, () -> {
                grant.run();
                plugin.fireCloseEvent(p, menu.id, MenuCloseEvent.Reason.BEDROCK_DISMISSED, true);
                plugin.clearBedrockSession(p.getUniqueId());
            }));
            if (!bm.bridge.send(p.getUniqueId(), b.build())) {
                grant.run();
                Sched.entityLater(plugin, p, 1, () -> bm.open(p, menu));
            }
        }
    }

    /* Each bridge is its own class so only the installed plugin's classes are loaded */

    static final class FloodgateBridge implements Bridge {
        public boolean isBedrock(UUID id) { return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(id); }
        public boolean send(UUID id, Object form) { return org.geysermc.floodgate.api.FloodgateApi.getInstance().sendForm(id, (org.geysermc.cumulus.form.Form) form); }
        public String[] input(UUID id) {
            var fp = org.geysermc.floodgate.api.FloodgateApi.getInstance().getPlayer(id);
            return fp == null ? null : new String[]{String.valueOf(fp.getDeviceOs().name()), fp.getInputMode().name()};
        }
        public String name() { return "Floodgate"; }
    }

    static final class GeyserBridge implements Bridge {
        public boolean isBedrock(UUID id) { return org.geysermc.geyser.api.GeyserApi.api().isBedrockPlayer(id); }
        public boolean send(UUID id, Object form) { return org.geysermc.geyser.api.GeyserApi.api().sendForm(id, (org.geysermc.cumulus.form.Form) form); }
        public String name() { return "Geyser"; }
    }

    /**
     * Geyser on the proxy and no Floodgate here: KaizerProxy says who is a Bedrock player, but forms need
     * Floodgate on this server (Geyser's own proxy setup: Floodgate on the proxy AND every backend). Sending
     * "succeeds" so callers do not retry in a loop; the console says what is missing once.
     */
    static final class ProxyBridge implements Bridge {
        private final KaizerCorePlugin plugin;
        private volatile boolean warned;

        ProxyBridge(KaizerCorePlugin plugin) {
            this.plugin = plugin;
        }

        public boolean isBedrock(UUID id) { return ProxyLink.isBedrock(id); }

        public boolean canSendForms() { return false; }

        public boolean send(UUID id, Object form) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("A Bedrock menu/form could not open: Geyser runs on the proxy and Floodgate is not on this server."
                        + " Install Floodgate on this server too (with the proxy's key.pem) - Geyser's standard proxy setup.");
            }
            return true;
        }

        public String name() { return "KaizerProxy (no Floodgate here: forms off)"; }
    }
}
