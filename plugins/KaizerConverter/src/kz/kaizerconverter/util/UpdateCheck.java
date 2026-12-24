package kz.kaizerconverter.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.TimeUnit;

/**
 * Tells the console and admins ({@code kaizerconverter.admin}) when a newer KaizerConverter is on GitHub Releases.
 * A KaizerCore that tells about every Kaizer plugin does it instead, so admins get one message.
 * Nothing is downloaded or installed. Off with {@code update-check: false}.
 */
public final class UpdateCheck implements Listener {

    private static final String ADMIN = "kaizerconverter.admin";

    private final JavaPlugin plugin;
    private volatile String latest;

    private UpdateCheck(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public static void start(JavaPlugin plugin) {
        UpdateCheck uc = new UpdateCheck(plugin);
        Bukkit.getPluginManager().registerEvents(uc, plugin);
        Bukkit.getAsyncScheduler().runAtFixedRate(plugin, task -> uc.check(), 15, TimeUnit.HOURS.toSeconds(ReleaseInfo.EVERY_HOURS), TimeUnit.SECONDS);
    }

    private boolean active() {
        return plugin.getConfig().getBoolean("update-check", true) && !coreTells(Bukkit.getPluginManager().getPlugin("KaizerCore"));
    }

    /** Does this KaizerCore tell about KaizerConverter too? (1.1.7 and older only tell about themselves) */
    static boolean coreTells(Plugin core) {
        if (core == null || !core.isEnabled()) return false;
        try {
            Class.forName("kz.kaizercore.ReleaseInfo", false, core.getClass().getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private void check() {
        if (!active()) return;
        String mine = plugin.getPluginMeta().getVersion();
        String found = ReleaseInfo.fetch("KaizerConverter/" + mine).get("KaizerConverter");
        if (!ReleaseInfo.newer(found, mine) || found.equals(latest)) return;
        latest = found;
        plugin.getLogger().warning("Update available: KaizerConverter " + found + " (you have " + mine + ")");
        plugin.getLogger().warning("Please update: " + ReleaseInfo.PAGE);
        for (Player p : Bukkit.getOnlinePlayers()) p.getScheduler().run(plugin, task -> tell(p), null);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (latest == null || !active()) return;
        Player p = e.getPlayer();
        if (p.hasPermission(ADMIN)) p.getScheduler().runDelayed(plugin, task -> tell(p), null, 60L);
    }

    private void tell(Player p) {
        if (latest == null || !p.hasPermission(ADMIN)) return;
        p.sendMessage(Component.text()
                .append(Component.text("[Kaizer] ", NamedTextColor.GOLD))
                .append(Component.text("An update is available, please update:", NamedTextColor.YELLOW))
                .append(Component.newline())
                .append(Component.text(" - KaizerConverter ", NamedTextColor.WHITE))
                .append(Component.text(plugin.getPluginMeta().getVersion(), NamedTextColor.RED))
                .append(Component.text(" -> ", NamedTextColor.GRAY))
                .append(Component.text(latest, NamedTextColor.GREEN))
                .append(Component.newline())
                .append(Component.text(" Download: ", NamedTextColor.GRAY))
                .append(Component.text("github.com/tomzangsad/KaizerHUD-Studio/releases", NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.openUrl(ReleaseInfo.PAGE)))
                .append(Component.newline())
                .append(Component.text(" (Only admins see this message)", NamedTextColor.DARK_GRAY))
                .build());
    }
}
