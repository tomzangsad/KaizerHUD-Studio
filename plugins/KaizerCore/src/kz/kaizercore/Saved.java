package kz.kaizercore;

import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Values kept on the player (persistent data: they survive a restart).
 * <pre>
 *   save:season_xp=100        save:season_xp+=50        save:season_xp-=20        save:season_xp=      (forget it)
 *   {saved:season_xp|0}       the value, or what stands behind the | when there is none
 *   {toggle:skill_vigor}      true / false of a kept on / off ({@code toggle:skill_vigor:on})
 * </pre>
 * PlaceholderAPI: %kaizercore_saved_season_xp%, %kaizercore_toggle_skill_vigor%.
 */
final class Saved {
    private Saved() {}

    private static final Pattern TOKEN = Pattern.compile("\\{(saved|toggle):([A-Za-z0-9_.\\-]+)(?:\\|([^{}]*))?\\}");
    // the name takes as little as it can: the - of "points-=5" belongs to the sign, not to the name
    private static final Pattern ACTION = Pattern.compile("^\\s*([A-Za-z0-9_.\\-]+?)\\s*(\\+=|-=|=)\\s*(.*)$");

    private static org.bukkit.NamespacedKey key(String name) {
        return KaizerCorePlugin.key("sv_" + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]+", "_"));
    }

    static String get(Player p, String name, String def) {
        if (p == null || name == null || name.isBlank()) return def;
        String v = p.getPersistentDataContainer().get(key(name), PersistentDataType.STRING);
        return v == null ? def : v;
    }

    static void set(Player p, String name, String value) {
        if (p == null || name == null || name.isBlank()) return;
        if (value == null || value.isEmpty()) p.getPersistentDataContainer().remove(key(name));
        else p.getPersistentDataContainer().set(key(name), PersistentDataType.STRING, value.length() > 256 ? value.substring(0, 256) : value);
    }

    /** {@code save:} action; false when the line is not one */
    static boolean apply(KaizerCorePlugin plugin, Player p, String arg) {
        Matcher m = ACTION.matcher(plugin.resolveText(p, arg));
        if (!m.matches()) return false;
        String name = m.group(1), op = m.group(2), value = m.group(3).trim();
        if ("=".equals(op)) {
            set(p, name, value);
            return true;
        }
        try {
            double now = Double.parseDouble(get(p, name, "0").replace(",", "")), by = Double.parseDouble(value.replace(",", ""));
            if (!Double.isFinite(now) || !Double.isFinite(by)) return false;
            double next = "+=".equals(op) ? now + by : now - by;
            if (!Double.isFinite(next)) return false;
            set(p, name, KaizerCorePlugin.formatNumber(next));
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    static String fill(KaizerCorePlugin plugin, Player p, String text) {
        return fill(plugin, p, text, null);
    }

    static String fill(KaizerCorePlugin plugin, Player p, String text, UnaryOperator<String> protect) {
        if (p == null || (!text.contains("{saved:") && !text.contains("{toggle:"))) return text;
        Matcher m = TOKEN.matcher(text);
        StringBuilder sb = new StringBuilder(text.length() + 16);
        while (m.find()) {
            String def = m.group(3) == null ? "" : m.group(3);
            String v = "saved".equals(m.group(1)) ? get(p, m.group(2), def) : String.valueOf(plugin.getToggle(p, m.group(2), "true".equalsIgnoreCase(def)));
            if (protect != null) v = protect.apply(v);
            m.appendReplacement(sb, Matcher.quoteReplacement(v));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
