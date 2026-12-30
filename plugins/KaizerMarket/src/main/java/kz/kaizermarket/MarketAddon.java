package kz.kaizermarket;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kz.kaizercore.api.addon.ActionContext;
import kz.kaizercore.api.addon.ActionResult;
import kz.kaizercore.api.addon.KaizerAddon;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.scheduler.BukkitTask;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A market whose prices follow what players buy and sell, for KaizerCore menus.
 * <pre>
 *   actions  market:select:r1 | market:select:diamond   market:range:1h|24h|7d   market:qty:16 (+1, -1)
 *            market:buy   market:sell   market:sell:all   market:page:next|prev
 *   texts    {market_name} {market_price} {market_sell} {market_change} {market_high} {market_low} {market_state}
 *            {market_chart} (values for a Chart element) {market_candles} {market_curve} (the pieces this addon brings) {market_qty} {market_cost} {market_gain} {market_have}
 *            {market_volume} {market_balance} {market_range} · rows of the list: {market_r1_name} _price _change _shown _on
 *   items    market:selected   market:r1
 * </pre>
 */
public final class MarketAddon extends KaizerAddon implements Listener {

    private static final int ROWS = 7;
    private static final DecimalFormatSymbols US = DecimalFormatSymbols.getInstance(Locale.US);
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    /** What a player looks at */
    private static final class View {
        String good = "";
        Market.Range range = Market.Range.DAY;
        int qty = 1, page;
        long lastDeal;
        boolean bedrock;
    }

    private Market market;
    private Economy money;
    private BukkitTask ticker;
    private YamlConfiguration config = new YamlConfiguration();
    private final Map<UUID, View> views = new ConcurrentHashMap<>();
    private int ticks;

    @Override
    public void onEnable() {
        load();
        registerListener(this);
        registerAction("market", this::act);
        registerVarProvider("market_", this::text);
        registerItemProvider("market", (p, arg) -> {
            Market.Good g = "selected".equalsIgnoreCase(arg) ? selected(p) : row(p, arg);
            return g == null ? null : new ItemStack(material(g));
        });
        ticker = Bukkit.getScheduler().runTaskTimer(plugin(), () -> {
            market.tick(System.currentTimeMillis());
            if (++ticks % (5 * Market.MINUTE / Market.TICK) == 0) save();
        }, Market.TICK / 50, Market.TICK / 50);
        logger().info("[Market] " + market.all().size() + " goods, spread " + Math.round(market.rules().spread() * 100) + " %"
                + (economy() == null ? ". No Vault economy yet: nobody can trade." : "."));
    }

    @Override
    public void onReload() {
        save();
        load();
    }

    @Override
    public void onDisable() {
        if (ticker != null) ticker.cancel();
        if (market != null) save();
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) { views.remove(e.getPlayer().getUniqueId()); }

    /* ───────────── settings and saved prices ───────────── */

    private void load() {
        saveResourceIfAbsent("config.yml");
        config = YamlConfiguration.loadConfiguration(dataFolder().resolve("config.yml").toFile());
        Market.Rules rules = new Market.Rules(config.getDouble("spread-percent", 8) / 100, config.getDouble("half-life-hours", 12),
                config.getDouble("mood-percent", 2) / 100, config.getInt("max-order", 2304));
        long now = System.currentTimeMillis();
        JsonObject kept = saved();
        Market m = new Market(rules, kept != null && kept.has("time") ? Math.min(now, kept.get("time").getAsLong()) : now, new Random());
        ConfigurationSection goods = config.getConfigurationSection("goods");
        if (goods != null) for (String id : goods.getKeys(false)) {
            ConfigurationSection s = goods.getConfigurationSection(id);
            if (s == null) continue;
            try {
                String item = s.getString("item", id);
                Material mat = Material.matchMaterial(item);
                if (mat == null || !mat.isItem() || mat.isAir()) throw new IllegalArgumentException(id + ": unknown item " + item);
                double base = s.getDouble("price");
                Market.Good g = new Market.Good(id.toLowerCase(Locale.ROOT), s.getString("name", pretty(mat)), mat.getKey().toString(), s.getString("group", ""), base,
                        s.getDouble("min", Math.max(0.01, base * 0.25)), s.getDouble("max", base * 4), s.getDouble("depth", 640));
                restore(g, kept);
                m.add(g);
            } catch (IllegalArgumentException e) {
                logger().warning("[Market] Left out " + e.getMessage());
            }
        }
        m.tick(now);
        market = m;
    }

    private Path file() { return dataFolder().resolve("prices.json"); }

    private JsonObject saved() {
        try {
            return Files.isRegularFile(file()) ? new Gson().fromJson(Files.readString(file(), StandardCharsets.UTF_8), JsonObject.class) : null;
        } catch (Exception e) {
            // never written over: whatever is in it can still be looked at
            Path aside = dataFolder().resolve("prices-broken-" + System.currentTimeMillis() + ".json");
            try { Files.move(file(), aside); } catch (Exception ignored) {}
            logger().warning("[Market] prices.json could not be read, prices start from their base. The old file is " + aside.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    private static void restore(Market.Good g, JsonObject kept) {
        if (kept == null || !kept.has("goods") || !kept.getAsJsonObject("goods").has(g.id)) return;
        JsonObject o = kept.getAsJsonObject("goods").getAsJsonObject(g.id);
        double pressure = o.get("pressure").getAsDouble(), mood = o.get("mood").getAsDouble();
        if (Double.isFinite(pressure)) g.pressure = pressure;
        if (Double.isFinite(mood)) g.mood = mood;
        g.hour = o.get("hour").getAsLong();
        for (int i = 0; i < 24; i++) {
            g.bought[i] = o.getAsJsonArray("bought").get(i).getAsLong();
            g.sold[i] = o.getAsJsonArray("sold").get(i).getAsLong();
        }
        JsonObject h = o.getAsJsonObject("history");
        for (Market.Range r : Market.Range.values()) {
            if (!h.has(r.id)) continue;
            for (JsonElement e : h.getAsJsonArray(r.id)) g.history.get(r).addLast(e.getAsDouble());
        }
    }

    private void save() {
        JsonObject root = new JsonObject(), goods = new JsonObject();
        synchronized (market) {
            root.addProperty("time", market.last());
            for (Market.Good g : market.all()) {
                JsonObject o = new JsonObject(), h = new JsonObject();
                o.addProperty("pressure", g.pressure);
                o.addProperty("mood", g.mood);
                o.addProperty("hour", g.hour);
                JsonArray b = new JsonArray(), s = new JsonArray();
                for (int i = 0; i < 24; i++) { b.add(g.bought[i]); s.add(g.sold[i]); }
                o.add("bought", b);
                o.add("sold", s);
                for (Market.Range r : Market.Range.values()) {
                    JsonArray a = new JsonArray();
                    g.history.get(r).forEach(a::add);
                    h.add(r.id, a);
                }
                o.add("history", h);
                goods.add(g.id, o);
            }
        }
        root.add("goods", goods);
        try {
            Files.createDirectories(dataFolder());
            Path tmp = dataFolder().resolve("prices.json.tmp");
            Files.writeString(tmp, new Gson().toJson(root), StandardCharsets.UTF_8);
            try { Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (java.nio.file.AtomicMoveNotSupportedException e) { Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING); }
        } catch (Exception e) {
            logger().warning("[Market] Could not save the prices: " + e.getMessage());
        }
    }

    private Economy economy() {
        if (money != null) return money;
        RegisteredServiceProvider<Economy> r = Bukkit.getServicesManager().getRegistration(Economy.class);
        return r == null ? null : (money = r.getProvider());
    }

    /* ───────────── what a player looks at ───────────── */

    private View view(Player p) { return views.computeIfAbsent(p.getUniqueId(), k -> new View()); }

    private Market.Good selected(Player p) {
        Market.Good g = market.good(view(p).good);
        if (g != null) return g;
        List<Market.Good> all = market.all();
        return all.isEmpty() ? null : all.get(0);
    }

    private int pages() { return Math.max(1, (market.all().size() + ROWS - 1) / ROWS); }

    /** "r1" = first row of the page the player is on */
    private Market.Good row(Player p, String key) {
        if (key == null || !key.matches("r\\d{1,2}")) return market.good(key);
        int i = Math.min(view(p).page, pages() - 1) * ROWS + Integer.parseInt(key.substring(1)) - 1;
        List<Market.Good> all = market.all();
        return i >= 0 && i < all.size() ? all.get(i) : null;
    }

    private String text(Player p, String key) {
        if (p == null || !key.startsWith("market_")) return null;
        String k = key.substring(7);
        View v = view(p);
        if (k.matches("r\\d{1,2}_\\w+")) {
            int u = k.indexOf('_');
            Market.Good g = row(p, k.substring(0, u));
            return switch (k.substring(u + 1)) {
                case "shown" -> String.valueOf(g != null);
                case "on" -> String.valueOf(g != null && g == selected(p));
                case "name" -> g == null ? "" : g.name;
                case "price" -> g == null ? "" : cash(market.buyPrice(g));
                case "change" -> g == null ? "" : percent(market.change(g, Market.Range.DAY));
                default -> null;
            };
        }
        if (k.equals("page")) return String.valueOf(Math.min(v.page, pages() - 1) + 1);
        if (k.equals("pages")) return String.valueOf(pages());
        if (k.equals("range")) return v.range.id;
        if (k.equals("qty")) return String.valueOf(v.qty);
        if (k.equals("balance")) return economy() == null ? "-" : cash(economy().getBalance(p));
        Market.Good g = selected(p);
        if (g == null) return "";
        return switch (k) {
            case "id" -> g.id;
            case "name" -> g.name;
            case "group" -> g.group;
            case "price" -> cash(market.buyPrice(g));
            case "sell" -> cash(market.sellPrice(g));
            case "base" -> cash(g.base);
            case "change" -> percent(market.change(g, v.range));
            case "rising" -> String.valueOf(market.change(g, v.range) >= 0);
            case "high" -> cash(market.history(g, v.range).stream().mapToDouble(d -> d).max().orElse(g.price()));
            case "low" -> cash(market.history(g, v.range).stream().mapToDouble(d -> d).min().orElse(g.price()));
            case "chart" -> {
                StringJoiner s = new StringJoiner(";");
                for (double d : market.history(g, v.range)) s.add(String.valueOf(d));
                yield s.toString();
            }
            case "candles" -> Candles.codes(market.history(g, v.range));
            case "curve" -> Curve.codes(market.history(g, v.range));
            case "state" -> state(g);
            case "volume" -> whole(g.volume());
            case "bought" -> whole(g.bought());
            case "sold" -> whole(g.sold());
            case "cost" -> cash(market.cost(g, v.qty));
            case "gain" -> cash(market.gain(g, v.qty));
            case "have" -> whole(count(p, material(g)));
            default -> null;
        };
    }

    private String state(Market.Good g) {
        double r = g.price() / g.base;
        return r >= 1.25 ? config.getString("words.scarce", "&cScarce") : r <= 0.8 ? config.getString("words.flooded", "&bFlooded") : config.getString("words.steady", "&7Steady");
    }

    /* ───────────── buttons ───────────── */

    private ActionResult act(ActionContext c) {
        Player p = c.player();
        View v = view(p);
        v.bedrock = c.isBedrock();
        String rest = c.rest() == null ? "" : c.rest().trim().toLowerCase(Locale.ROOT);
        switch (c.sub().toLowerCase(Locale.ROOT)) {
            case "select" -> { Market.Good g = row(p, rest); if (g != null) v.good = g.id; }
            case "range" -> v.range = Market.Range.of(rest);
            case "page" -> v.page = Math.max(0, Math.min(pages() - 1, "prev".equals(rest) ? Math.min(v.page, pages() - 1) - 1 : v.page + 1));
            case "qty" -> {
                try {
                    long n = Long.parseLong(rest.startsWith("+") ? rest.substring(1) : rest);
                    v.qty = (int) Math.max(1, Math.min(market.rules().maxOrder(), rest.startsWith("+") || rest.startsWith("-") ? v.qty + n : n));
                } catch (NumberFormatException ignored) {}
            }
            case "buy" -> buy(p, v);
            case "sell" -> sell(p, v, "all".equals(rest));
            default -> { return ActionResult.STAY; }
        }
        // on Bedrock every click brings the page back by itself; asking for it too would send it twice
        if (!c.isBedrock()) c.refresh();
        return ActionResult.STAY;
    }

    /** a double click must not be two orders; on Bedrock every press comes from a new form, so each one is meant */
    private boolean tooFast(View v) {
        long now = System.currentTimeMillis();
        if (now - v.lastDeal < (v.bedrock ? 40 : 250)) return true;
        v.lastDeal = now;
        return false;
    }

    private void buy(Player p, View v) {
        Market.Good g = selected(p);
        Economy eco = economy();
        if (g == null || tooFast(v)) return;
        if (eco == null) { say(p, "no-economy", "&cTrading needs Vault and an economy plugin.", false); return; }
        Material mat = material(g);
        int n = v.qty;
        if (room(p, mat) < n) { say(p, "no-room", "&cYour inventory has no room for that.", false); return; }
        double cost;
        // price, payment and the move of the price belong together: nobody buys in between at the old price
        synchronized (market) {
            cost = market.cost(g, n);
            if (!eco.has(p, cost)) { say(p, "no-money", "&cYou need {money}.", false, "{money}", cash(cost)); return; }
            if (!eco.withdrawPlayer(p, cost).transactionSuccess()) { say(p, "failed", "&cThe payment did not work. Nothing was changed.", false); return; }
            market.bought(g, n, System.currentTimeMillis());
        }
        for (int left = n; left > 0; left -= mat.getMaxStackSize()) {
            // room was counted before: nothing should be left over, and if it is, it lies at the player's feet
            p.getInventory().addItem(new ItemStack(mat, Math.min(left, mat.getMaxStackSize()))).values().forEach(s -> p.getWorld().dropItem(p.getLocation(), s));
        }
        say(p, "bought", "&aBought &f{n}x {item} &afor &e{money}", true, "{n}", whole(n), "{item}", g.name, "{money}", cash(cost));
    }

    private void sell(Player p, View v, boolean all) {
        Market.Good g = selected(p);
        Economy eco = economy();
        if (g == null || tooFast(v)) return;
        if (eco == null) { say(p, "no-economy", "&cTrading needs Vault and an economy plugin.", false); return; }
        Material mat = material(g);
        int have = count(p, mat), n = all ? Math.min(have, market.rules().maxOrder()) : v.qty;
        if (have < 1 || have < n) { say(p, "no-goods", "&cYou only have {n}x {item}.", false, "{n}", whole(have), "{item}", g.name); return; }
        double gain;
        synchronized (market) {
            gain = market.gain(g, n);
            take(p, mat, n);
            if (!eco.depositPlayer(p, gain).transactionSuccess()) {
                for (int left = n; left > 0; left -= mat.getMaxStackSize()) p.getInventory().addItem(new ItemStack(mat, Math.min(left, mat.getMaxStackSize())));
                say(p, "failed", "&cThe payment did not work. Nothing was changed.", false);
                return;
            }
            market.sold(g, n, System.currentTimeMillis());
        }
        say(p, "sold", "&aSold &f{n}x {item} &afor &e{money}", true, "{n}", whole(n), "{item}", g.name, "{money}", cash(gain));
    }

    private void say(Player p, String key, String def, boolean good, String... fill) {
        String s = config.getString("messages." + key, def);
        for (int i = 0; i + 1 < fill.length; i += 2) s = s.replace(fill[i], fill[i + 1]);
        if (!s.isBlank()) p.sendMessage(LEGACY.deserialize(s));
        p.playSound(p.getLocation(), good ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.ENTITY_VILLAGER_NO, 0.6f, good ? 1.3f : 1f);
    }

    /* ───────────── items: only plain ones, a named or enchanted one is never sold by accident ───────────── */

    private static Material material(Market.Good g) { return Material.matchMaterial(g.item); }

    private static int count(Player p, Material mat) {
        ItemStack plain = new ItemStack(mat);
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) if (s != null && s.isSimilar(plain)) n += s.getAmount();
        return n;
    }

    private static int room(Player p, Material mat) {
        ItemStack plain = new ItemStack(mat);
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s == null || s.getType().isAir()) n += mat.getMaxStackSize();
            else if (s.isSimilar(plain)) n += Math.max(0, mat.getMaxStackSize() - s.getAmount());
        }
        return n;
    }

    private static void take(Player p, Material mat, int n) {
        ItemStack plain = new ItemStack(mat);
        ItemStack[] all = p.getInventory().getStorageContents();
        for (int i = 0; i < all.length && n > 0; i++) {
            if (all[i] == null || !all[i].isSimilar(plain)) continue;
            int t = Math.min(n, all[i].getAmount());
            n -= t;
            if (t == all[i].getAmount()) all[i] = null; else all[i].setAmount(all[i].getAmount() - t);
        }
        p.getInventory().setStorageContents(all);
    }

    /* ───────────── words ───────────── */

    private String cash(double v) {
        String sign = config.getString("currency", "$");
        return sign + new DecimalFormat(v >= 10_000 ? "#,##0" : "#,##0.00", US).format(v);
    }

    private static String whole(long v) { return new DecimalFormat("#,##0", US).format(v); }

    private static String percent(double c) {
        double v = Math.round(c * 1000) / 10.0;
        return v > 0 ? "&a▲ " + v + "%" : v < 0 ? "&c▼ " + -v + "%" : "&70.0%";
    }

    private static String pretty(Material m) {
        List<String> out = new ArrayList<>();
        for (String w : m.getKey().getKey().split("_")) out.add(Character.toUpperCase(w.charAt(0)) + w.substring(1));
        return String.join(" ", out);
    }

    /** the goods with the largest moves first, for a list of its own later */
    List<Market.Good> movers() {
        List<Market.Good> l = market.all();
        l.sort(Comparator.comparingDouble((Market.Good g) -> Math.abs(market.change(g, Market.Range.DAY))).reversed());
        return l;
    }
}
