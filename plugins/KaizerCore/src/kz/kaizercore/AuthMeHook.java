package kz.kaizercore;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * Sign-in pages made in GUI Studio for AuthMe. AuthMe keeps the accounts and does all the work; KaizerCore only shows
 * the page, hands over what was typed (as AuthMe's own commands, so its limits and checks stay in force) and looks
 * whether the player is in.
 *
 * <pre>
 *   auth:login:pw &gt; realm              /login with the password input "pw", then opens realm
 *   auth:register:pw:pw2 &gt; realm       /register
 *   auth:change:old:new:new2           /changepassword
 *   auth:logout                        /logout
 * </pre>
 * {account:state} is new (no account), out, in, or none (no AuthMe). What went wrong is in {auth_msg}. A typed
 * password is held here until it is used: it is not a menu variable, so no text, chat or log can show it.
 */
final class AuthMeHook implements Listener {

    private static final String MASK = "********";

    private final KaizerCorePlugin plugin;
    private final Map<UUID, Map<String, String>> typed = new ConcurrentHashMap<>();
    private final Map<UUID, Long> asked = new ConcurrentHashMap<>();
    private final Map<UUID, long[]> known = new ConcurrentHashMap<>();
    private Object api;
    private Method isIn, isKnown, check;
    private int min = 5;

    AuthMeHook(KaizerCorePlugin plugin) {
        this.plugin = plugin;
        if (!Bukkit.getPluginManager().isPluginEnabled("AuthMe")) return;
        try {
            Class<?> c = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
            isIn = c.getMethod("isAuthenticated", Player.class);
            isKnown = c.getMethod("isRegistered", String.class);
            check = c.getMethod("checkPassword", String.class, String.class);
            api = c.getMethod("getInstance").invoke(null);
            File f = new File(Bukkit.getPluginManager().getPlugin("AuthMe").getDataFolder(), "config.yml");
            min = YamlConfiguration.loadConfiguration(f).getInt("settings.security.minPasswordLength", 5);
            plugin.getLogger().info("Sign-in pages: on (AuthMe).");
        } catch (Throwable t) {
            api = null;
            plugin.getLogger().warning("AuthMe is installed but did not answer (" + t + "): sign-in pages are off.");
        }
    }

    private boolean ask(Method m, Object... args) {
        if (api == null) return false;
        try { return m.invoke(api, args) instanceof Boolean b && b; }
        catch (ReflectiveOperationException e) { return false; }
    }

    String state(Player p) {
        if (api == null || p == null) return "none";
        if (ask(isIn, p)) return "in";
        // every open page asks: the answer is kept for a moment
        long now = System.currentTimeMillis();
        long[] k = known.get(p.getUniqueId());
        if (k == null || now - k[0] > 2000) known.put(p.getUniqueId(), k = new long[]{now, ask(isKnown, p.getName()) ? 1 : 0});
        return k[1] == 1 ? "out" : "new";
    }

    String fill(Player p, String text) {
        return p == null || !text.contains("{account:") ? text
                : text.replace("{account:state}", state(p)).replace("{account:min}", String.valueOf(min));
    }

    /* ───────────── typed passwords ───────────── */

    /** Keeps what was typed until it is used; the menu only gets stars to show */
    void type(Player p, String var, String value) {
        Map<String, String> mine = typed.computeIfAbsent(p.getUniqueId(), k -> new ConcurrentHashMap<>());
        if (value == null || value.isEmpty()) mine.remove(var);
        else mine.put(var, value);
        plugin.setSessionVar(p.getUniqueId(), var, value == null || value.isEmpty() ? "" : MASK);
    }

    private String typed(Player p, String[] a, int i, String def) {
        Map<String, String> mine = typed.get(p.getUniqueId());
        String v = mine == null ? null : mine.get(a.length > i ? a[i] : def);
        return v == null ? "" : v;
    }

    private void forget(Player p) {
        Map<String, String> mine = typed.remove(p.getUniqueId());
        if (mine != null) mine.keySet().forEach(k -> plugin.setSessionVar(p.getUniqueId(), k, ""));
    }

    /* ───────────── actions ───────────── */

    /** arg: login:pw > page. AuthMe answers a moment later: then the next page comes, or this one again. */
    void action(Player p, MenuDef menu, String arg) {
        int to = arg.indexOf('>');
        String next = to < 0 ? "" : arg.substring(to + 1).trim();
        String[] a = (to < 0 ? arg : arg.substring(0, to)).trim().split(":");
        for (int i = 0; i < a.length; i++) a[i] = a[i].trim();
        String what = a[0].toLowerCase(Locale.ROOT), state = state(p);
        if ("none".equals(state)) { bad(p, menu, "&cThis page needs the AuthMe plugin."); return; }
        switch (what) {
            case "logout" -> {
                forget(p);
                p.performCommand("logout");
                known.remove(p.getUniqueId());
                plugin.close(p);
                plugin.clearBedrockSession(p.getUniqueId());
                begin(p);
            }
            case "login" -> {
                String pw = typed(p, a, 1, "pw");
                if ("in".equals(state)) done(p, menu, next);
                else if ("new".equals(state)) bad(p, menu, "&cNo account yet. Create one first.");
                else if (pw.isEmpty()) bad(p, menu, "&eType your password first.");
                else send(p, menu, next, "login " + pw, () -> ask(isIn, p), "&cWrong password. Try again.");
            }
            case "register" -> {
                String pw = typed(p, a, 1, "pw"), why = weak(p, pw, typed(p, a, 2, "pw2"));
                if ("in".equals(state)) done(p, menu, next);
                else if ("out".equals(state)) bad(p, menu, "&cYou have an account already. Sign in.");
                else if (why != null) bad(p, menu, why);
                else send(p, menu, next, "register " + pw + " " + pw, () -> ask(isIn, p) || ask(isKnown, p.getName()), "&cNot accepted. See the chat.");
            }
            case "change" -> {
                String old = typed(p, a, 1, "old"), pw = typed(p, a, 2, "pw"), why = weak(p, pw, typed(p, a, 3, "pw2")), name = p.getName();
                if (!"in".equals(state)) bad(p, menu, "&cSign in first.");
                else if (old.isEmpty()) bad(p, menu, "&eType your old password first.");
                else if (why != null) bad(p, menu, why);
                else send(p, menu, next, "changepassword " + old + " " + pw, () -> ask(check, name, pw), "&cThe old password is not right.");
            }
            default -> plugin.getLogger().warning("Menu " + menu.id + ": unknown action auth:" + what);
        }
    }

    private String weak(Player p, String pw, String again) {
        if (pw.isEmpty()) return "&eType a password first.";
        if (pw.indexOf(' ') >= 0) return "&cA password cannot have spaces.";
        if (pw.length() < min) return "&cUse at least " + min + " characters.";
        if (pw.equalsIgnoreCase(p.getName())) return "&cDo not use your name.";
        if (again.isEmpty()) return "&eType it a second time.";
        return pw.equals(again) ? null : "&cThe two are not the same.";
    }

    /** Runs AuthMe's command and waits up to 4 seconds for what it should bring */
    private void send(Player p, MenuDef menu, String next, String command, BooleanSupplier there, String no) {
        forget(p);
        if (!p.performCommand(command)) { bad(p, menu, no); return; }
        await(p, menu, next, there, no, 0);
    }

    private void await(Player p, MenuDef menu, String next, BooleanSupplier there, String no, int n) {
        Bukkit.getAsyncScheduler().runDelayed(plugin, t -> {
            boolean ok = there.getAsBoolean();
            if (!ok && n < 13) { if (p.isOnline()) await(p, menu, next, there, no, n + 1); return; }
            Sched.entity(plugin, p, () -> {
                if (!p.isOnline()) return;
                known.remove(p.getUniqueId());
                if (ok) done(p, menu, next); else bad(p, menu, no);
            });
        }, 300, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    private void bad(Player p, MenuDef menu, String why) {
        plugin.setSessionVar(p.getUniqueId(), "auth_msg", why);
        Actions.playSound(p, "minecraft:entity.villager.no;0.9;1.0");
        if (plugin.isBedrock(p)) Sched.entityLater(plugin, p, 1, () -> plugin.open(p, menu, false));
        else plugin.refreshOpenForPlayer(p);
    }

    private void done(Player p, MenuDef menu, String next) {
        forget(p);
        plugin.setSessionVar(p.getUniqueId(), "auth_msg", "");
        Actions.playSound(p, "minecraft:entity.experience_orb.pickup;0.7;1.2");
        MenuDef page = next.isEmpty() ? null : plugin.menuFor(p, next, menu.set());
        plugin.clearHistory(p.getUniqueId());
        if (page != null) Sched.entityLater(plugin, p, 1, () -> plugin.open(p, page, false));
        else {
            plugin.close(p);
            plugin.clearBedrockSession(p.getUniqueId());
        }
    }

    /* ───────────── the page when a player joins ───────────── */

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) { begin(e.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        asked.remove(id);
        typed.remove(id);
        known.remove(id);
    }

    private void begin(Player p) {
        if (api == null || !plugin.getConfig().getBoolean("authme.open-page", true)) return;
        if (asked.putIfAbsent(p.getUniqueId(), 0L) == null) show(p, 40);
    }

    /** The page of a player who is not in yet, and again when they closed it */
    private void show(Player p, long ticks) {
        Sched.entityLater(plugin, p, ticks, () -> {
            if (!p.isOnline() || !asked.containsKey(p.getUniqueId())) return;
            String state = state(p);
            boolean fresh = "new".equals(state);
            MenuDef page = "in".equals(state) ? null : plugin.menuFor(p, plugin.getConfig().getString(fresh ? "authme.register-page" : "authme.login-page", fresh ? "register" : "login"));
            if (page == null) { asked.remove(p.getUniqueId()); return; }   // in, or no such page: AuthMe's own messages do it
            // while the pack loads its pictures are not there yet
            if (plugin.packLoading(p)) { show(p, 10); return; }
            if (!plugin.menuOpen(p)) plugin.open(p, page);
            show(p, 40);
        });
    }
}
