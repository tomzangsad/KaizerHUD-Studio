package kz.kaizercore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.permissions.Permissible;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Tells the console and admins (never other players) when GitHub Releases has newer Kaizer plugins than the ones
 * installed: KaizerCore, KaizerConverter, KaizerExtension on this server's or the proxy's Geyser, and KaizerProxy.
 * It only tells: nothing is downloaded or installed. Off with {@code update-check: false}.
 */
final class UpdateCheck implements Listener {

    private static final String PERMISSION = "kaizerui.update";
    private static final String ADMIN = "kaizerui.admin";
    private static final long JOIN_DELAY_TICKS = 60L;   // after the join messages, and after KaizerProxy said hello

    private final JavaPlugin plugin;
    private volatile Map<String, String> latest = Map.of();
    private String announced = "";

    private UpdateCheck(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    static void start(JavaPlugin plugin) {
        UpdateCheck uc = new UpdateCheck(plugin);
        Bukkit.getPluginManager().registerEvents(uc, plugin);
        Bukkit.getAsyncScheduler().runAtFixedRate(plugin, task -> uc.check(), 10, TimeUnit.HOURS.toSeconds(ReleaseInfo.EVERY_HOURS), TimeUnit.SECONDS);
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("update-check", true);
    }

    private void check() {
        if (!enabled()) return;
        Map<String, String> found = ReleaseInfo.fetch(plugin.getName() + "/" + plugin.getPluginMeta().getVersion());
        if (found.isEmpty()) return;   // offline or rate-limited: what was found before still counts
        latest = found;
        Map<String, String[]> old = outdated(installed(), found);
        if (old.isEmpty() || old.keySet().toString().concat(found.toString()).equals(announced)) return;
        announced = old.keySet().toString().concat(found.toString());
        old.forEach((name, v) -> plugin.getLogger().warning("Update available: " + name + " " + v[1] + " (you have " + v[0] + ")"));
        plugin.getLogger().warning("Please update: " + ReleaseInfo.PAGE);
        for (Player p : Bukkit.getOnlinePlayers()) p.getScheduler().run(plugin, task -> tell(p), null);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (latest.isEmpty() || !enabled() || !mayKnow(p)) return;
        p.getScheduler().runDelayed(plugin, task -> tell(p), null, JOIN_DELAY_TICKS);
    }

    private void tell(Player p) {
        if (!mayKnow(p)) return;
        Map<String, String[]> old = outdated(installed(), latest);
        if (!old.isEmpty()) p.sendMessage(message(old));
    }

    /** Admins only. kaizerui.update decides when a permission plugin sets it, else ops and kaizerui.admin. */
    static boolean mayKnow(Permissible p) {
        return p.hasPermission(PERMISSION) || (!p.isPermissionSet(PERMISSION) && p.hasPermission(ADMIN));
    }

    /** name -> {installed, newest} of every plugin that is behind */
    static Map<String, String[]> outdated(Map<String, String> installed, Map<String, String> latest) {
        Map<String, String[]> out = new LinkedHashMap<>();
        installed.forEach((name, mine) -> {
            String now = latest.get(name);
            if (ReleaseInfo.newer(now, mine)) out.put(name, new String[]{mine, now});
        });
        return out;
    }

    static Component message(Map<String, String[]> old) {
        TextComponent.Builder m = Component.text()
                .append(Component.text("[Kaizer] ", NamedTextColor.GOLD))
                .append(Component.text(old.size() == 1 ? "An update is available, please update:" : "Updates are available, please update:", NamedTextColor.YELLOW));
        old.forEach((name, v) -> m.append(Component.newline())
                .append(Component.text(" - " + name + " ", NamedTextColor.WHITE))
                .append(Component.text(v[0], NamedTextColor.RED))
                .append(Component.text(" -> ", NamedTextColor.GRAY))
                .append(Component.text(v[1], NamedTextColor.GREEN)));
        if (old.containsKey("KaizerCore") && old.containsKey("KaizerConverter")) {
            m.append(Component.newline()).append(Component.text(" Update KaizerCore and KaizerConverter together.", NamedTextColor.GRAY));
        }
        // the address is readable as it is: Bedrock chat has no clickable links
        return m.append(Component.newline())
                .append(Component.text(" Download: ", NamedTextColor.GRAY))
                .append(Component.text("github.com/tomzangsad/KaizerHUD-Studio/releases", NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.openUrl(ReleaseInfo.PAGE))
                        .hoverEvent(HoverEvent.showText(Component.text("Open the download page and what is new"))))
                .append(Component.newline())
                .append(Component.text(" (Only admins see this message)", NamedTextColor.DARK_GRAY))
                .build();
    }

    /** Every Kaizer plugin this server can see -> its version */
    private Map<String, String> installed() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("KaizerCore", plugin.getPluginMeta().getVersion());
        Plugin converter = Bukkit.getPluginManager().getPlugin("KaizerConverter");
        if (converter != null) out.put("KaizerConverter", converter.getPluginMeta().getVersion());
        String extension = localExtension();
        if (extension == null) extension = ProxyLink.extensionVersion();
        if (extension != null) out.put("KaizerExtension", extension);
        String proxy = ProxyLink.proxyVersion();
        if (proxy != null) out.put("KaizerProxy", proxy);
        return out;
    }

    /** KaizerExtension on this server's own Geyser, or null */
    private static String localExtension() {
        try {
            Object api = Class.forName("org.geysermc.geyser.api.GeyserApi").getMethod("api").invoke(null);
            return api == null ? null : Geyser.version();
        } catch (Throwable t) {
            return null;   // no Geyser here
        }
    }

    /** Apart, so it is never loaded without Geyser */
    private static final class Geyser {
        static String version() {
            for (org.geysermc.geyser.api.extension.Extension ext : org.geysermc.geyser.api.GeyserApi.api().extensionManager().extensions()) {
                if ("kaizerextension".equals(ext.description().id())) return ext.description().version();
            }
            return null;
        }
    }
}
