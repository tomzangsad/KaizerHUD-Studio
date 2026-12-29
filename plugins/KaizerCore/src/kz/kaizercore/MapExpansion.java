package kz.kaizercore;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * %kaizercore_minimap_...% for BetterHud's Java HUD map (JavaHudMap), %kaizercore_saved_&lt;key&gt;% and
 * %kaizercore_toggle_&lt;key&gt;% (values kept on the player), %kaizercore_account_state%.
 * Only loaded when PlaceholderAPI is there.
 */
final class MapExpansion extends PlaceholderExpansion {

    private final KaizerCorePlugin plugin;

    private MapExpansion(KaizerCorePlugin plugin) { this.plugin = plugin; }

    static Object add(KaizerCorePlugin plugin) {
        MapExpansion ex = new MapExpansion(plugin);
        return ex.register() ? ex : null;
    }

    static void remove(Object ex) {
        if (ex instanceof MapExpansion m) m.unregister();
    }

    @Override
    public @NotNull String getIdentifier() { return "kaizercore"; }

    @Override
    public @NotNull String getAuthor() { return "KaizerMC"; }

    @Override
    public @NotNull String getVersion() { return "1.0"; }

    @Override
    public boolean persist() { return true; }

    @Override
    public @Nullable String onPlaceholderRequest(Player p, @NotNull String params) {
        if (params.startsWith("saved_")) return p == null ? "" : Saved.get(p, params.substring(6), "");
        if (params.startsWith("toggle_")) return p == null ? "" : String.valueOf(plugin.getToggle(p, params.substring(7), false));
        if (params.equals("account_state")) return p == null || plugin.authMe() == null ? "" : plugin.authMe().state(p);
        JavaHudMap m = JavaHudMap.current;
        return m == null ? "" : m.request(p, params);
    }
}
