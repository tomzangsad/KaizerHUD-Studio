package kz.kaizerconverter.util;

import kz.kaizerconverter.scan.SourceScanner;
import org.bukkit.Bukkit;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

/** Versions and settings a conversion depends on, for the report. */
public final class ServerInfo {

    /** Plugins the converter reads from, writes for, or shares packets with */
    private static final List<String> PLUGINS = List.of("KaizerCore", "Geyser-Spigot", "floodgate", "packetevents", "ItemsAdder", "Oraxen", "Nexo",
            "CraftEngine", "BetterModel", "ModelEngine", "MythicMobs", "MMOItems", "BetterHud", "MythicHUD", "HappyHUD", "LuxDialogues",
            "RPEngine", "zMenu", "DeluxeMenus", "ProtocolLib", "ViaVersion");

    private ServerInfo() {}

    public static List<String> lines(Plugin plugin) {
        List<String> out = new ArrayList<>();
        Runtime rt = Runtime.getRuntime();
        long mb = 1024 * 1024;
        out.add("Server: " + Bukkit.getName() + " " + Bukkit.getVersion());
        out.add("Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name") + " " + System.getProperty("os.arch") + ", "
                + rt.availableProcessors() + " cores, memory " + (rt.totalMemory() - rt.freeMemory()) / mb + " of " + rt.maxMemory() / mb + " MB used");
        List<String> found = new ArrayList<>();
        for (String name : PLUGINS) {
            Plugin p = Bukkit.getPluginManager().getPlugin(name);
            if (p != null) found.add(name(p));
        }
        out.add("Plugins: " + (found.isEmpty() ? "none of those the converter knows" : String.join(", ", found)));
        if (Bukkit.getPluginManager().getPlugin("Geyser-Spigot") == null) out.add("Geyser is not on this server (on the proxy?)");
        List<String> ext = extensions(plugin.getDataFolder().toPath().toAbsolutePath().getParent().resolve("Geyser-Spigot").resolve("extensions"));
        if (!ext.isEmpty()) out.add("Geyser extensions: " + String.join(", ", ext));
        List<String> changed = changedSettings(plugin.getConfig());
        out.add("Settings: " + (changed.isEmpty() ? "all as delivered" : String.join(", ", changed)));
        return out;
    }

    public static String name(Plugin p) {
        return p.getName() + " " + p.getPluginMeta().getVersion() + (p.isEnabled() ? "" : " (not running)");
    }

    public static String packs(List<SourceScanner.DetectedPack> packs) {
        List<String> out = new ArrayList<>();
        for (SourceScanner.DetectedPack p : packs) {
            String size = "";
            try {
                if (p.isZip()) size = String.format(Locale.ROOT, " (%.1f MB)", Files.size(p.path()) / 1048576.0);
            } catch (IOException ignored) {}   // only a detail
            out.add(p.sourceName() + size);
        }
        return "Java packs: " + String.join(", ", out);
    }

    private static List<String> extensions(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".jar")).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** {@code name=value} of every setting that is not the one in the jar's config.yml */
    static List<String> changedSettings(ConfigurationSection config) {
        List<String> out = new ArrayList<>();
        Configuration defaults = config.getRoot() == null ? null : config.getRoot().getDefaults();
        if (defaults == null) return out;
        for (String key : defaults.getKeys(true)) {
            Object was = defaults.get(key), now = config.get(key);
            if (was instanceof ConfigurationSection || now instanceof ConfigurationSection || key.equals("config-version")) continue;
            if (!Objects.equals(String.valueOf(was), String.valueOf(now))) out.add(key + "=" + now);
        }
        return out;
    }
}
