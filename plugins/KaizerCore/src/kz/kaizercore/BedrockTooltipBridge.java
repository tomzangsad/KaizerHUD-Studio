package kz.kaizercore;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemAttributeModifiers;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemLore;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemRarity;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemTooltipStyle;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.nbt.NBTCompound;
import com.github.retrooper.packetevents.protocol.nbt.NBTNumber;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetCursorItem;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Cross-platform Custom Tooltip Bridge (v2 + v3) for Bedrock &amp; Java players.
 *
 * <p>Reads {@code kaizer_tooltips.json} (v2 or v3) from the J2B {@code .mcpack} (for Bedrock), the Tooltip Designer's
 * copy in {@code plugins/KaizerCore/} (for Java, and for Bedrock without a pack) and optional rules from
 * {@code plugins/KaizerCore/tooltips.yml}, then rewrites outgoing item packets only (never mutating server items):</p>
 * <ul>
 *   <li><b>Mode B — Full-Card + Per-Icon FX ({@code §0§8§X§Y}):</b> auto-detects full-card lore fonts
 *       (e.g. {@code rpai:tooltip/...}) or matches {@code tooltips.yml} {@code card:} rules; injects the invisible
 *       marker into lore (safe even on {@code minecraft:filled_map}) and clears vanilla attribute lines.</li>
 *   <li><b>Mode A — Auto-Sizing 9-Slice Frame ({@code §0§7§X§Y}):</b> auto-detects Java 1.21.2+
 *       {@code minecraft:tooltip_style} or matches {@code tooltips.yml} {@code style:} rules (MMOItems tiers, etc.),
 *       injecting the invisible frame tag while preserving all live item text/stats/lore. Optionally injects
 *       {@code minecraft:tooltip_style} onto outgoing Java packets when {@code apply-to-java: true}.</li>
 *   <li><b>Legacy v2 — Font-Art Rows ({@code §0§9§0§9}):</b> preserves existing row-art header rewriting.</li>
 * </ul>
 */
final class BedrockTooltipBridge {

    private static final String MANIFEST = "kaizer_tooltips.json";
    private static final String NO_ART = "00";
    private static final String DEFAULT_STYLE_SENTINEL = "\u00A70\u00A77";
    private static final String DEFAULT_CARD_SENTINEL = "\u00A70\u00A78";
    private static final String DEFAULT_RPG_SENTINEL = "\u00A70\u00A76";

    private static final Pattern BRACE_PH = Pattern.compile("\\{([a-zA-Z0-9_]+)}");
    private static final DecimalFormat OV_NUM_FMT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));
    private static volatile boolean papiChecked;
    private static volatile Method papiSetPlaceholders;

    record Part(String code, int advance) {}

    record CardOverlay(
            String template,
            Map<String, String> defaults,
            int x,
            int y,
            int width,
            int scale,
            String color,
            boolean bold,
            String align
    ) {}

    record CardMeta(
            String id,
            String font,
            String code,
            int width,
            int height,
            int slices,
            boolean hasAnim,
            List<CardOverlay> overlays,
            ThaiText.Font thai      // null: the Java pack has no Thai letters for this card
    ) {}

    /**
     * Unified v2/v3 manifest loaded from {@code kaizer_tooltips.json}.
     * {@code remap}: Java icon codepoint on a native language page -> the PUA codepoint J2B packed it on.
     */
    record Manifest(
            int version,
            String sentinel,
            int rows,
            int textX,
            int spaceWidth,
            int overlaySlotBytes,
            String overlayAnchor,
            Map<Integer, Part> parts,
            Map<Integer, Integer> strip,
            Map<Integer, Integer> remap,
            String styleSentinel,
            String cardSentinel,
            String rpgSentinel,
            Map<String, String> stylesById,
            Map<String, String> cardsById,
            Map<String, String> cardsByFont,
            Map<String, CardMeta> cardsByCode
    ) {
        boolean hasJavaOverlays() {
            for (CardMeta cm : cardsByCode.values()) {
                if (cm.overlays() != null && !cm.overlays().isEmpty()) return true;
            }
            return false;
        }
        String resolveStyleCode(String rawId) {
            if (rawId == null || rawId.isBlank() || stylesById.isEmpty()) return null;
            String low = rawId.trim().toLowerCase(Locale.ROOT);
            String exact = stylesById.get(low);
            if (exact != null) return exact;
            if (!low.contains(":")) {
                String mc = stylesById.get("minecraft:" + low);
                if (mc != null) return mc;
                // Fallback: unique stem match
                String match = null;
                for (Map.Entry<String, String> e : stylesById.entrySet()) {
                    int colon = e.getKey().indexOf(':');
                    String stem = colon >= 0 ? e.getKey().substring(colon + 1) : e.getKey();
                    if (stem.equals(low)) {
                        if (match != null) return null; // ambiguous
                        match = e.getValue();
                    }
                }
                return match;
            }
            return null;
        }

        String resolveCardCode(String rawIdOrFont) {
            if (rawIdOrFont == null || rawIdOrFont.isBlank()) return null;
            String low = rawIdOrFont.trim().toLowerCase(Locale.ROOT);
            String byFont = cardsByFont.get(low);
            if (byFont != null) return byFont;
            return cardsById.get(low);
        }

        /** These cards plus the ones only {@code other} has. Two files number their cards alike, so those get new codes. */
        Manifest withCardsOf(Manifest other) {
            Map<String, String> byId = new HashMap<>(cardsById);
            Map<String, String> byFont = new HashMap<>(cardsByFont);
            Map<String, CardMeta> byCode = new HashMap<>(cardsByCode);
            for (CardMeta c : other.cardsByCode.values()) {
                if (cardsById.containsKey(c.id()) || cardsByFont.containsKey(c.font())) continue;
                String code = "+" + c.code();
                if (!c.id().isEmpty()) byId.put(c.id(), code);
                if (!c.font().isEmpty()) byFont.put(c.font(), code);
                byCode.put(code, new CardMeta(c.id(), c.font(), code, c.width(), c.height(), c.slices(), c.hasAnim(), c.overlays(), c.thai()));
            }
            return new Manifest(version, sentinel, rows, textX, spaceWidth, overlaySlotBytes, overlayAnchor, parts, strip,
                    remap, styleSentinel, cardSentinel, rpgSentinel, stylesById,
                    Map.copyOf(byId), Map.copyOf(byFont), Map.copyOf(byCode));
        }
    }

    private final KaizerCorePlugin plugin;
    /** What the Bedrock pack draws: its codes and pictures only fit that pack. Null exactly when javaManifest is. */
    private volatile Manifest manifest;
    /** Cards for Java players: the Tooltip Designer's own file, then the pack's. Its codes mean nothing to Bedrock. */
    private volatile Manifest javaManifest;
    private volatile TooltipRuleConfig rules = TooltipRuleConfig.DEFAULT;
    private volatile boolean started;
    private volatile boolean debug;
    private final AtomicInteger debugBudget = new AtomicInteger();
    private BukkitTask liveRefreshTask;
    private final Map<UUID, Map<Integer, String>> liveSigCache = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> lastStateId = new ConcurrentHashMap<>();

    BedrockTooltipBridge(KaizerCorePlugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        if (started || !plugin.getConfig().getBoolean("bedrock.custom-tooltips", true)) return;
        if (!CameraHook.available()) return;
        started = true;
        reload();
        try {
            PacketHook.register(this);
        } catch (Throwable t) {
            started = false;
            stopLiveRefresh();
            plugin.getLogger().warning("BedrockTooltipBridge: packet hook skipped: " + t.getMessage());
        }
    }

    void stop() {
        if (!started) return;
        started = false;
        stopLiveRefresh();
        try {
            PacketHook.unregister();
        } catch (Throwable ignored) {}
    }

    private void stopLiveRefresh() {
        if (liveRefreshTask != null) {
            try { liveRefreshTask.cancel(); } catch (Throwable ignored) {}
            liveRefreshTask = null;
        }
        liveSigCache.clear();
        lastStateId.clear();
    }

    private void startLiveRefresh() {
        stopLiveRefresh();
        if (!started || !hasLiveCards()) return;
        long period = Math.max(0L, plugin.getConfig().getLong("bedrock.custom-tooltips-refresh-ticks", 20L));
        if (period <= 0L) return;
        liveRefreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickLiveOverlays, period, period);
    }

    private boolean hasLiveCards() {
        Manifest bedrock = manifest, java = javaManifest;
        return bedrock != null && bedrock.hasJavaOverlays() || java != null && java.hasJavaOverlays();
    }

    private static int toPlayerWindowSlot(int bukkitSlot) {
        if (bukkitSlot >= 0 && bukkitSlot <= 8) return bukkitSlot + 36;
        if (bukkitSlot >= 9 && bukkitSlot <= 35) return bukkitSlot;
        return switch (bukkitSlot) {
            case 36 -> 8; // boots
            case 37 -> 7; // leggings
            case 38 -> 6; // chestplate
            case 39 -> 5; // helmet
            case 40 -> 45; // offhand
            default -> -1;
        };
    }

    private static boolean hasDynamicPapiToken(String s) {
        if (s == null || s.indexOf('%') < 0) return false;
        String stripped = s.replace("%player_name%", "").replace("%player_displayname%", "");
        return stripped.indexOf('%') >= 0;
    }

    private static boolean cardHasLivePapi(CardMeta cm) {
        if (cm == null || cm.overlays().isEmpty()) return false;
        for (CardOverlay ov : cm.overlays()) {
            if (hasDynamicPapiToken(ov.template())) return true;
            for (String v : ov.defaults().values()) {
                if (hasDynamicPapiToken(v)) return true;
            }
        }
        return false;
    }

    private void tickLiveOverlays() {
        if (!started) return;
        TooltipRuleConfig r = rules;
        if (!hasLiveCards()) return;

        liveSigCache.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        lastStateId.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        var pm = PacketEvents.getAPI().getPlayerManager();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.CREATIVE) continue;
            org.bukkit.inventory.ItemStack cursor = p.getItemOnCursor();
            if (cursor != null && !cursor.getType().isAir()) continue;
            if (p.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) continue;

            boolean bedrock = plugin.isBedrock(p.getUniqueId());
            Manifest m = bedrock ? manifest : javaManifest;
            if (m == null) continue;
            Map<Integer, String> slotCache = liveSigCache.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
            PlayerInventory inv = p.getInventory();
            for (int slot = 0; slot <= 40; slot++) {
                org.bukkit.inventory.ItemStack bStack = inv.getItem(slot);
                // Fast-skip plain vanilla items (blocks, food, dirt, etc.) with zero PacketEvents conversion / GC
                if (bStack == null || bStack.getType().isAir() || !bStack.hasItemMeta()) {
                    slotCache.remove(slot);
                    continue;
                }
                int protoSlot = toPlayerWindowSlot(slot);
                if (protoSlot < 0) continue;
                try {
                    ItemStack peItem = SpigotConversionUtil.fromBukkitItemStack(bStack);
                    if (peItem == null || peItem.isEmpty()) {
                        slotCache.remove(slot);
                        continue;
                    }
                    var loreOpt = peItem.getComponent(ComponentTypes.LORE);
                    List<Component> lore = loreOpt.isPresent() && loreOpt.get().getLines() != null
                            ? loreOpt.get().getLines() : List.of();
                    String cardCode = null;
                    TooltipRuleConfig.Rule matched = r.match(peItem, lore, !bedrock);
                    if (matched != null && matched.card() != null) {
                        cardCode = m.resolveCardCode(matched.card());
                    }
                    if (cardCode == null && r.autoDetectFullCardFonts()) {
                        for (Component l : lore) {
                            cardCode = findCardCodeInComponent(l, m);
                            if (cardCode != null) break;
                        }
                    }
                    CardMeta cm = cardCode != null ? m.cardsByCode().get(cardCode) : null;
                    // Only run periodic 1s packet refresh for cards containing real-time %papi% placeholders
                    if (!cardHasLivePapi(cm)) {
                        slotCache.remove(slot);
                        continue;
                    }
                    StringBuilder sig = new StringBuilder(cm.code());
                    for (CardOverlay ov : cm.overlays()) {
                        sig.append('\u0001').append(resolveOverlayText(p, peItem, ov));
                    }
                    String nextSig = sig.toString();
                    String prevSig = slotCache.put(slot, nextSig);
                    if (prevSig != null && !prevSig.equals(nextSig)) {
                        // Send with player's real window-0 stateId so client never desyncs & flashes ghost items on click!
                        int stateId = lastStateId.getOrDefault(p.getUniqueId(), 0);
                        pm.sendPacket(p, new WrapperPlayServerSetSlot(0, stateId, protoSlot, peItem));
                    }
                } catch (Throwable ignored) {}
            }
        }
    }

    void reload() {
        if (!started) return;
        debug = plugin.getConfig().getBoolean("bedrock.custom-tooltips-debug", false);
        debugBudget.set(400);
        rules = TooltipRuleConfig.load(plugin);
        Manifest m = loadManifests();
        startLiveRefresh();
        if (m != null) {
            plugin.getLogger().info("BedrockTooltipBridge v" + m.version() + " active ("
                    + m.parts().size() + " v2 part(s), "
                    + m.stylesById().size() + " 9-slice style(s), "
                    + m.cardsById().size() + " full card(s), "
                    + rules.rules().size() + " rule(s) from tooltips.yml)" + (debug ? " - debug ON." : "."));
        } else if (rules.hasJavaRules()) {
            plugin.getLogger().info("BedrockTooltipBridge active (Java tooltip_style rules: "
                    + rules.rules().size() + ", no " + MANIFEST + " found for Bedrock).");
        } else if (debug) {
            plugin.getLogger().info("[TooltipDebug] no " + MANIFEST + " found in Geyser packs/ - bridge idle.");
        }
    }

    void dbg(String msg) {
        if (debug && debugBudget.getAndDecrement() > 0) plugin.getLogger().info("[TooltipDebug] " + msg);
    }

    static String cps(Component c) {
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(c);
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int i = 0; i < plain.length() && n < 6; n++) {
            int cp = plain.codePointAt(i);
            sb.append(String.format("U+%04X ", cp));
            i += Character.charCount(cp);
        }
        return sb.toString().trim() + " \"" + (plain.length() > 40 ? plain.substring(0, 40) + "…" : plain) + "\"";
    }

    /* ───────────────────────── manifest ───────────────────────── */

    /** Fills {@link #manifest} and {@link #javaManifest}; returns the one for Bedrock. */
    private Manifest loadManifests() {
        List<String> found = new ArrayList<>();
        for (Path dir : PackDirs.all(plugin)) {
            List<String> here = new ArrayList<>();
            scanPacksDir(dir, here);
            for (String json : here) if (!found.contains(json)) found.add(json);
        }
        String loose = null;
        Path looseFile = plugin.getDataFolder().toPath().resolve(MANIFEST);
        if (Files.isRegularFile(looseFile)) {
            try {
                loose = Files.readString(looseFile, StandardCharsets.UTF_8);
            } catch (IOException ignored) {}
        }
        // of several packs with the same version, the one exported together with the loose file
        if (loose != null && found.remove(loose)) found.add(0, loose);
        Manifest designed = loose == null ? null : parse(loose);
        Manifest best = null;
        for (String json : found) {
            Manifest m = parse(json);
            if (m != null) {
                // Prefer v3 over v2 if multiple packs ship kaizer_tooltips.json
                if (best == null || m.version() > best.version()) {
                    best = m;
                }
            }
        }
        manifest = best != null ? best : designed;
        javaManifest = designed == null ? best : best == null ? designed : designed.withCardsOf(best);
        if (best != null) {
            if (found.size() > 1) {
                plugin.getLogger().warning("BedrockTooltipBridge: " + found.size() + " packs ship " + MANIFEST
                        + " - using highest-version manifest (v" + best.version() + "). Export all tooltip packs from one J2B project.");
            }
            List<String> javaOnly = designed == null ? List.of() : cardsWithoutLiveText(best, designed);
            if (!javaOnly.isEmpty()) {
                plugin.getLogger().info("BedrockTooltipBridge: the Bedrock pack has no live text for card(s) "
                        + String.join(", ", javaOnly) + " - Java players see the card, Bedrock players the normal tooltip."
                        + " Export the J2B pack from KaizerHUD Studio to have them on Bedrock too.");
            }
            return best;
        }
        if (designed != null) return designed;
        if (!found.isEmpty() || loose != null) {
            plugin.getLogger().warning("BedrockTooltipBridge: " + MANIFEST + " is from an older KaizerHUD Studio - "
                    + "re-export the J2B pack (tooltip header format v2/v3).");
        }
        return null;
    }

    /** Cards the Designer gave live text that the Bedrock pack cannot write (it lacks the card or its text slots). */
    static List<String> cardsWithoutLiveText(Manifest pack, Manifest designed) {
        List<String> out = new ArrayList<>();
        for (CardMeta card : designed.cardsByCode().values()) {
            if (!card.overlays().isEmpty() && losesLiveText(card.id(), pack, designed)) out.add(card.id());
        }
        java.util.Collections.sort(out);
        return out;
    }

    /** True when showing this card on Bedrock would hide the item's text behind a picture without it. */
    static boolean losesLiveText(String card, Manifest pack, Manifest designed) {
        if (designed == null || designed == pack) return false;
        String code = designed.resolveCardCode(card);
        CardMeta live = code == null ? null : designed.cardsByCode().get(code);
        if (live == null || live.overlays().isEmpty()) return false;
        String drawnCode = pack.resolveCardCode(card);
        CardMeta drawn = drawnCode == null ? null : pack.cardsByCode().get(drawnCode);
        return drawn == null || drawn.overlays().isEmpty();
    }

    private static void scanPacksDir(Path dir, List<String> out) {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return n.endsWith(".mcpack") || n.endsWith(".zip");
                    })
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
            for (Path file : files) {
                try (ZipFile zip = new ZipFile(file.toFile())) {
                    ZipEntry entry = zip.getEntry(MANIFEST);
                    if (entry == null) continue;
                    try (InputStream in = zip.getInputStream(entry)) {
                        out.add(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    }
                } catch (Throwable ignored) {}
            }
        } catch (IOException ignored) {}
    }

    static Manifest parse(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            int version = o.has("version") ? o.get("version").getAsInt() : 0;
            // v1 used w/x/y/z codes, which Geyser 2.10+ drops from item text
            if (version < 2) return null;

            Map<Integer, Part> parts = new HashMap<>();
            if (o.has("parts") && o.get("parts").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("parts")) {
                    JsonObject p = e.getAsJsonObject();
                    parts.put(p.get("cp").getAsInt(), new Part(p.get("code").getAsString(), p.get("advance").getAsInt()));
                }
            }
            Map<Integer, Integer> strip = new HashMap<>();
            if (o.has("strip") && o.get("strip").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("strip")) {
                    JsonObject s = e.getAsJsonObject();
                    strip.put(s.get("cp").getAsInt(), s.get("advance").getAsInt());
                }
            }
            Map<Integer, Integer> remap = new HashMap<>();
            if (o.has("remap") && o.get("remap").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("remap")) {
                    JsonObject r = e.getAsJsonObject();
                    remap.put(r.get("from").getAsInt(), r.get("to").getAsInt());
                }
            }

            Map<String, String> stylesById = new HashMap<>();
            if (o.has("styles") && o.get("styles").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("styles")) {
                    JsonObject s = e.getAsJsonObject();
                    if (s.has("id") && s.has("code")) {
                        stylesById.put(s.get("id").getAsString().toLowerCase(Locale.ROOT), s.get("code").getAsString());
                    }
                }
            }
            Map<String, String> cardsById = new HashMap<>();
            Map<String, String> cardsByFont = new HashMap<>();
            Map<String, CardMeta> cardsByCode = new HashMap<>();
            JsonObject thaiFonts = o.has("thaiFonts") && o.get("thaiFonts").isJsonObject() ? o.getAsJsonObject("thaiFonts") : null;
            if (o.has("cards") && o.get("cards").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("cards")) {
                    JsonObject c = e.getAsJsonObject();
                    if (!c.has("code")) continue;
                    String code = c.get("code").getAsString();
                    String id = c.has("id") ? c.get("id").getAsString().toLowerCase(Locale.ROOT) : "";
                    String font = c.has("font") ? c.get("font").getAsString().toLowerCase(Locale.ROOT) : "";
                    int cw = c.has("width") ? c.get("width").getAsInt() : 220;
                    int ch = c.has("height") ? c.get("height").getAsInt() : 160;
                    int slices = c.has("slices") ? Math.max(1, c.get("slices").getAsInt()) : Math.max(1, (ch + 255) / 256);
                    List<CardOverlay> overlays = new ArrayList<>();
                    if (c.has("overlays") && c.get("overlays").isJsonArray()) {
                        for (JsonElement oe : c.getAsJsonArray("overlays")) {
                            if (!oe.isJsonObject()) continue;
                            JsonObject ov = oe.getAsJsonObject();
                            String tpl = ov.has("template") ? ov.get("template").getAsString() : "";
                            if (tpl.isEmpty()) continue;
                            Map<String, String> defs = new LinkedHashMap<>();
                            if (ov.has("defaults") && ov.get("defaults").isJsonObject()) {
                                for (Map.Entry<String, JsonElement> de : ov.getAsJsonObject("defaults").entrySet()) {
                                    if (de.getValue().isJsonPrimitive()) defs.put(de.getKey(), de.getValue().getAsString());
                                }
                            }
                            int ox = ov.has("x") ? ov.get("x").getAsInt() : 0;
                            int oy = ov.has("y") ? ov.get("y").getAsInt() : 0;
                            int ow = ov.has("width") ? ov.get("width").getAsInt() : 64;
                            int osc = ov.has("scale") ? Math.max(1, Math.min(2, ov.get("scale").getAsInt())) : 1;
                            String ocol = ov.has("color") ? ov.get("color").getAsString() : "#ffffff";
                            boolean obold = ov.has("bold") && ov.get("bold").getAsBoolean();
                            String oalign = ov.has("align") ? ov.get("align").getAsString() : "left";
                            overlays.add(new CardOverlay(tpl, Map.copyOf(defs), ox, oy, ow, osc, ocol, obold, oalign));
                        }
                    }
                    boolean hasAnim = c.has("hasAnim") && c.get("hasAnim").getAsBoolean();
                    if (!id.isEmpty()) cardsById.put(id, code);
                    if (!font.isEmpty()) cardsByFont.put(font, code);
                    ThaiText.Font thai = c.has("thai") && c.get("thai").isJsonPrimitive()
                            ? ThaiText.read(thaiFonts, c.get("thai").getAsString()) : null;
                    cardsByCode.put(code, new CardMeta(id, font, code, cw, ch, slices, hasAnim, List.copyOf(overlays), thai));
                }
            }

            if (parts.isEmpty() && stylesById.isEmpty() && cardsById.isEmpty() && cardsByFont.isEmpty()) {
                return null;
            }
            String sentinel = o.has("sentinel") ? o.get("sentinel").getAsString() : "\u00A70\u00A79\u00A70\u00A79";
            int rows = o.has("rows") ? Math.max(1, o.get("rows").getAsInt()) : 30;
            String styleSentinel = o.has("styleSentinel") ? o.get("styleSentinel").getAsString() : DEFAULT_STYLE_SENTINEL;
            String cardSentinel = o.has("cardSentinel") ? o.get("cardSentinel").getAsString() : DEFAULT_CARD_SENTINEL;
            String rpgSentinel = o.has("rpgSentinel") ? o.get("rpgSentinel").getAsString() : DEFAULT_RPG_SENTINEL;
            int overlaySlotBytes = o.has("overlaySlotBytes") ? Math.max(16, Math.min(64, o.get("overlaySlotBytes").getAsInt())) : 24;
            String overlayAnchor = o.has("overlayAnchor") && o.get("overlayAnchor").isJsonPrimitive()
                    ? o.get("overlayAnchor").getAsString() : "";

            return new Manifest(
                    version,
                    sentinel,
                    rows,
                    o.has("textX") ? o.get("textX").getAsInt() : 0,
                    o.has("spaceWidth") ? Math.max(1, o.get("spaceWidth").getAsInt()) : 4,
                    overlaySlotBytes,
                    overlayAnchor,
                    Map.copyOf(parts),
                    Map.copyOf(strip),
                    Map.copyOf(remap),
                    styleSentinel,
                    cardSentinel,
                    rpgSentinel,
                    Map.copyOf(stylesById),
                    Map.copyOf(cardsById),
                    Map.copyOf(cardsByFont),
                    Map.copyOf(cardsByCode));
        } catch (Throwable t) {
            return null;
        }
    }

    static String digitMarker(String sentinel, String code) {
        StringBuilder sb = new StringBuilder(sentinel);
        for (int i = 0; i < code.length(); i++) {
            sb.append('\u00A7').append(code.charAt(i));
        }
        return sb.toString();
    }

    /* ───────────────────────── Live Graphic Card Overlays (PAPI + MMOItems + /kcore tooltip) ───────────────────────── */

    static String resolvePlaceholderApi(Player player, String text) {
        if (text == null || text.isEmpty() || text.indexOf('%') < 0 || player == null) return text == null ? "" : text;
        if (!papiChecked) {
            papiChecked = true;
            try {
                if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
                    Class<?> cls = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                    papiSetPlaceholders = cls.getMethod("setPlaceholders", Player.class, String.class);
                }
            } catch (Throwable ignored) {
                papiSetPlaceholders = null;
            }
        }
        Method m = papiSetPlaceholders;
        if (m == null) return text;
        try {
            Object res = m.invoke(null, player, text);
            return res instanceof String s ? s : text;
        } catch (Throwable ignored) {
            return text;
        }
    }

    private static String cleanPlainText(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String stripped = raw.replaceAll("[§&][0-9a-fk-orA-FK-OR]", "");
        StringBuilder sb = new StringBuilder(stripped.length());
        for (int i = 0; i < stripped.length(); ) {
            int cp = stripped.codePointAt(i);
            // Skip Private Use Area font glyphs (ItemsAdder/MMOItems prefix badges)
            if (cp < 0xE000 || cp > 0xF8FF) {
                sb.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static boolean hasKaizerCardFont(Component c) {
        if (c == null) return false;
        Key f = c.font();
        if (f != null && "kaizer_tt".equalsIgnoreCase(f.namespace())) return true;
        for (Component k : c.children()) {
            if (hasKaizerCardFont(k)) return true;
        }
        return false;
    }

    private static List<String> extractMmoLoreLines(ItemStack item, NBTCompound customData, NBTCompound pbv, boolean rawLoreOnly) {
        List<String> out = new ArrayList<>();
        if (!rawLoreOnly && customData != null) {
            String rawJson = customData.getStringTagValueOrNull("MMOITEMS_LORE");
            if (rawJson == null && pbv != null) rawJson = pbv.getStringTagValueOrNull("mmoitems:mmoitems_lore");
            if (rawJson != null && rawJson.trim().startsWith("[")) {
                try {
                    var arr = JsonParser.parseString(rawJson).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (el.isJsonPrimitive()) {
                            String line = cleanPlainText(el.getAsString());
                            if (!line.isEmpty()) out.add(line);
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }
        if (!out.isEmpty()) return out;
        if (item != null) {
            var loreOpt = item.getComponent(ComponentTypes.LORE);
            if (loreOpt.isPresent() && loreOpt.get().getLines() != null) {
                var ser = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
                for (Component c : loreOpt.get().getLines()) {
                    // Never treat a Kaizer Tooltip card font line as item lore (prevents Creative echo loop)
                    if (hasKaizerCardFont(c)) continue;
                    String line = cleanPlainText(ser.serialize(c));
                    if (!line.isEmpty()) out.add(line);
                }
            }
        }
        return out;
    }

    private static boolean isTextMmoKey(String rawKey) {
        if (rawKey == null) return false;
        String u = rawKey.trim().toUpperCase(Locale.ROOT);
        if (u.startsWith("MMO:")) u = u.substring(4);
        return u.equals("NAME") || u.equals("ITEM_NAME") || u.equals("TIER") || u.equals("ITEM_TYPE")
                || u.equals("ITEM_ID") || u.equals("TYPE") || u.equals("REQUIRED_CLASS") || u.equals("REQ_CLASS")
                || u.equals("ITEM_SET") || u.equals("SET") || u.equals("SOULBOUND")
                || u.startsWith("LORE_") || u.startsWith("LORE") || u.startsWith("RAW_LORE") || u.startsWith("ABILITY");
    }

    private static String titleCaseWords(String raw, char sep) {
        if (raw == null || raw.isBlank()) return "";
        String[] parts = raw.trim().split("[_\\-\\s]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    private static JsonElement getJsonCI(JsonObject obj, String... names) {
        if (obj == null) return null;
        for (String n : names) {
            if (obj.has(n)) return obj.get(n);
        }
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            for (String n : names) {
                if (e.getKey().equalsIgnoreCase(n)) return e.getValue();
            }
        }
        return null;
    }

    private static String lookupMmoOrNbt(ItemStack item, NBTCompound customData, NBTCompound pbv, String rawKey) {
        if (item == null && customData == null && pbv == null) return null;
        String k = rawKey == null ? "" : rawKey.trim();
        if (k.isEmpty()) return null;
        String upper = k.toUpperCase(Locale.ROOT);
        if (upper.startsWith("MMO:")) upper = upper.substring(4);

        // Item Display Name (MMO:NAME / ITEM_NAME)
        if (upper.equals("NAME") || upper.equals("ITEM_NAME")) {
            if (customData != null) {
                String mn = customData.getStringTagValueOrNull("MMOITEMS_NAME");
                if (mn != null && !mn.isBlank()) {
                    String cleaned = cleanPlainText(mn);
                    if (!cleaned.isEmpty()) return cleaned;
                }
            }
            if (item != null) {
                var ser = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
                Optional<Component> nm = item.getComponent(ComponentTypes.CUSTOM_NAME);
                if (nm.isEmpty()) nm = item.getComponent(ComponentTypes.ITEM_NAME);
                if (nm.isPresent()) {
                    String cleaned = cleanPlainText(ser.serialize(nm.get()));
                    if (!cleaned.isEmpty()) return cleaned;
                }
            }
            return null;
        }

        // MMOItems Lore & Raw Item Lore lines: MMO:LORE_1..6, lore1..6, MMO:RAW_LORE_1..6
        if (upper.startsWith("RAW_LORE_") || upper.startsWith("RAW_LORE") || upper.startsWith("LORE_") || (upper.startsWith("LORE") && upper.length() <= 6)) {
            boolean rawOnly = upper.startsWith("RAW_LORE");
            String numPart = upper.replaceAll("[^0-9]", "");
            int idx = numPart.isEmpty() ? 1 : Math.max(1, Integer.parseInt(numPart));
            List<String> lines = extractMmoLoreLines(item, customData, pbv, rawOnly);
            return (idx - 1) < lines.size() ? lines.get(idx - 1) : "";
        }

        // MMOItems Abilities JSON: MMO:ABILITY_1 / ABILITY_1_MODE / ABILITY_1_CD / ABILITY_1_MANA / ABILITY_1_DMG
        if (upper.startsWith("ABILITY")) {
            String numPart = upper.replaceAll("[^0-9]", "");
            int idx = numPart.isEmpty() ? 1 : Math.max(1, Integer.parseInt(numPart));
            String abJson = customData != null ? customData.getStringTagValueOrNull("MMOITEMS_ABILITY") : null;
            if (abJson == null && pbv != null) abJson = pbv.getStringTagValueOrNull("mmoitems:mmoitems_ability");
            if (abJson != null && abJson.trim().startsWith("[")) {
                try {
                    var arr = JsonParser.parseString(abJson).getAsJsonArray();
                    if ((idx - 1) < arr.size() && arr.get(idx - 1).isJsonObject()) {
                        JsonObject ao = arr.get(idx - 1).getAsJsonObject();
                        JsonElement modsEl = getJsonCI(ao, "Modifiers", "modifiers");
                        JsonObject mods = (modsEl != null && modsEl.isJsonObject()) ? modsEl.getAsJsonObject() : null;
                        if (upper.endsWith("_MODE")) {
                            JsonElement cmEl = getJsonCI(ao, "CastMode", "castMode", "mode", "trigger");
                            if (cmEl != null && cmEl.isJsonPrimitive()) {
                                return titleCaseWords(cmEl.getAsString(), '-');
                            }
                            return "";
                        }
                        if (upper.endsWith("_CD") || upper.endsWith("_COOLDOWN")) {
                            JsonElement cdEl = getJsonCI(mods, "cooldown");
                            return (cdEl != null && cdEl.isJsonPrimitive()) ? (OV_NUM_FMT.format(cdEl.getAsDouble()) + "s") : "";
                        }
                        if (upper.endsWith("_MANA")) {
                            JsonElement mEl = getJsonCI(mods, "mana");
                            return (mEl != null && mEl.isJsonPrimitive()) ? OV_NUM_FMT.format(mEl.getAsDouble()) : "";
                        }
                        if (upper.endsWith("_DMG") || upper.endsWith("_DAMAGE")) {
                            JsonElement dEl = getJsonCI(mods, "damage");
                            return (dEl != null && dEl.isJsonPrimitive()) ? OV_NUM_FMT.format(dEl.getAsDouble()) : "";
                        }
                        JsonElement idEl = getJsonCI(ao, "Id", "id", "type");
                        if (idEl != null && idEl.isJsonPrimitive()) {
                            return titleCaseWords(idEl.getAsString(), ' ');
                        }
                    }
                } catch (Throwable ignored) {}
            }
            return "";
        }

        // Soulbound check
        if (upper.equals("SOULBOUND")) {
            boolean hasSb = (customData != null && customData.getTagOrNull("MMOITEMS_SOULBOUND") != null)
                    || (pbv != null && pbv.getTagOrNull("mmoitems:mmoitems_soulbound") != null);
            return hasSb ? "Soulbound" : "";
        }

        String nbtKey = upper.startsWith("MMOITEMS_") ? upper : ("MMOITEMS_" + upper);
        // Short friendly aliases
        if (upper.equals("DAMAGE")) nbtKey = "MMOITEMS_ATTACK_DAMAGE";
        else if (upper.equals("CRIT")) nbtKey = "MMOITEMS_CRITICAL_STRIKE_CHANCE";
        else if (upper.equals("CRIT_PWR") || upper.equals("CRIT_POWER")) nbtKey = "MMOITEMS_CRITICAL_STRIKE_POWER";
        else if (upper.equals("SPEED")) nbtKey = "MMOITEMS_ATTACK_SPEED";
        else if (upper.equals("LEVEL") || upper.equals("UPGRADE")) nbtKey = "MMOITEMS_UPGRADE_LEVEL";
        else if (upper.equals("REQ_LEVEL")) nbtKey = "MMOITEMS_REQUIRED_LEVEL";
        else if (upper.equals("REQ_CLASS")) nbtKey = "MMOITEMS_REQUIRED_CLASS";
        else if (upper.equals("HEALTH") || upper.equals("HP")) nbtKey = "MMOITEMS_MAX_HEALTH";
        else if (upper.equals("MANA")) nbtKey = "MMOITEMS_MAX_MANA";
        else if (upper.equals("MAGIC")) nbtKey = "MMOITEMS_MAGIC_DAMAGE";
        else if (upper.equals("SKILL")) nbtKey = "MMOITEMS_SKILL_DAMAGE";
        else if (upper.equals("DODGE")) nbtKey = "MMOITEMS_DODGE_RATING";
        else if (upper.equals("TYPE")) nbtKey = "MMOITEMS_ITEM_TYPE";
        else if (upper.equals("SET")) nbtKey = "MMOITEMS_ITEM_SET";
        else if (upper.equals("DURABILITY")) nbtKey = "MMOITEMS_CUSTOM_DURABILITY";
        else if (upper.equals("MAX_DURABILITY")) nbtKey = "MMOITEMS_MAX_CUSTOM_DURABILITY";

        if (customData != null) {
            var tag = customData.getTagOrNull(nbtKey);
            if (tag instanceof NBTNumber num) return OV_NUM_FMT.format(num.getAsDouble());
            String s = customData.getStringTagValueOrNull(nbtKey);
            if (s != null && !s.isBlank()) return cleanPlainText(s);
        }
        if (pbv != null) {
            String lowNbt = "mmoitems:" + nbtKey.toLowerCase(Locale.ROOT);
            var tag = pbv.getTagOrNull(lowNbt);
            if (tag instanceof NBTNumber num) return OV_NUM_FMT.format(num.getAsDouble());
            String s = pbv.getStringTagValueOrNull(lowNbt);
            if (s != null && !s.isBlank()) return cleanPlainText(s);
        }
        return null;
    }

    static String resolveOverlayText(Player player, ItemStack item, CardOverlay ov) {
        NBTCompound customData = item.getComponent(ComponentTypes.CUSTOM_DATA).orElse(null);
        NBTCompound pbv = customData != null ? customData.getCompoundTagOrNull("PublicBukkitValues") : null;
        String tpl = ov.template();
        Matcher mat = BRACE_PH.matcher(tpl);
        StringBuilder sb = new StringBuilder(tpl.length() + 16);
        while (mat.find()) {
            String key = mat.group(1);
            String val = null;
            // 1. Item PDC from /kcore tooltip <key> <value>
            if (pbv != null) {
                String pdc = pbv.getStringTagValueOrNull("kaizercore:tt_" + key.toLowerCase(Locale.ROOT));
                if (pdc != null && !pdc.isEmpty()) val = pdc;
            }
            // 2. Configured source (if MMO:..., look up that exact MMOItems stat / lore / name)
            String def = ov.defaults().get(key);
            if (val == null && def != null && def.toUpperCase(Locale.ROOT).startsWith("MMO:")) {
                val = lookupMmoOrNbt(item, customData, pbv, def);
            }
            // 3. Direct MMOItems stat / lore by placeholder name
            if (val == null) {
                val = lookupMmoOrNbt(item, customData, pbv, key);
            }
            // 4. Configured default / PlaceholderAPI expression (never show raw "MMO:..." if item has no MMO NBT)
            if (val == null) {
                if (def != null && !def.toUpperCase(Locale.ROOT).startsWith("MMO:")) {
                    val = def;
                } else {
                    val = (isTextMmoKey(def) || isTextMmoKey(key)) ? "" : "0";
                }
            }
            mat.appendReplacement(sb, Matcher.quoteReplacement(val));
        }
        mat.appendTail(sb);
        String resolved = resolvePlaceholderApi(player, sb.toString());
        // Clean unresolved %plugin_placeholder% tokens when that optional plugin isn't installed
        resolved = resolved.replaceAll("%[a-zA-Z0-9_:-]+%", "-");
        // Strip legacy color codes for clean width measurement on overlay fonts
        resolved = resolved.replaceAll("[§&][0-9a-fk-orA-FK-OR]", "");
        // Clean dangling middle-dot separators when optional placeholders (e.g. {set}, {soul}) are empty
        resolved = resolved.replaceAll("\\s*\\u00B7\\s*(\\u00B7\\s*)+", " \u00B7 ");
        resolved = resolved.replaceAll("^\\s*\\u00B7\\s*", "");
        resolved = resolved.replaceAll("\\s*\\u00B7\\s*$", "");
        return resolved.trim();
    }

    static int asciiCharWidth(char ch, int scale) {
        int w1 = switch (ch) {
            case 'i', '!', '.', ',', ':', ';', '\'', '|' -> 2;
            case 'l', '`' -> 3;
            case ' ', 'I', 't', '[', ']', '(', ')', '{', '}', '"', '*' -> 4;
            case 'f', 'k', '<', '>' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
        return scale == 2 ? (2 * w1 - 1) : w1;
    }

    private static int measureAsciiWidth(String s, int scale, boolean bold) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += asciiCharWidth(s.charAt(i), scale) + (bold ? 1 : 0);
        }
        return w;
    }

    static String encodeSpaceShift(int px) {
        if (px == 0) return "";
        boolean neg = px < 0;
        int rem = Math.abs(px);
        StringBuilder sb = new StringBuilder();
        while (rem > 0) {
            int chunk = Math.min(511, rem);
            for (int bit = 8; bit >= 0; bit--) {
                if ((chunk & (1 << bit)) != 0) {
                    sb.append((char) ((neg ? 0xE210 : 0xE200) + bit));
                }
            }
            rem -= chunk;
        }
        return sb.toString();
    }

    /** Only the letters the overlay fonts of the pack have */
    private static String sanitizeLive(String s, boolean thai) {
        if (s == null || s.isEmpty()) return "";
        String norm = s
                .replace('\u00B7', '-') // · middle dot
                .replace('\u2022', '-') // • bullet
                .replace('\u2013', '-') // – en-dash
                .replace('\u2014', '-') // — em-dash
                .replace('\u00D7', 'x') // × multiply
                .replace('\u2605', '*') // ★ star
                .replace('\u2726', '*') // ✦ sparkle star
                .replace('\u2018', '\'')
                .replace('\u2019', '\'')
                .replace('\u201C', '"')
                .replace('\u201D', '"')
                .replace("\u26A1", "")  // ⚡ lightning emoji
                .replace("\u2764", "")  // ❤ heart emoji
                .replace("\uFE0F", ""); // variation selector
        StringBuilder sb = new StringBuilder(norm.length());
        for (int i = 0; i < norm.length(); ) {
            int cp = norm.codePointAt(i);
            i += Character.charCount(cp);
            if (cp >= 0x20 && cp <= 0x7E || thai && ThaiText.isThai(cp)) {
                sb.append((char) cp);
            }
        }
        return sb.toString().replaceAll(" {2,}", " ").trim();
    }

    private static String padUtf8Slot(String raw, int byteLen, String align) {
        String s = raw == null ? "" : raw.replace('\n', ' ').replace('\r', ' ');
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > byteLen) {
            StringBuilder cut = new StringBuilder();
            int used = 0;
            for (int i = 0; i < s.length(); ) {
                int cp = s.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                int cb = ch.getBytes(StandardCharsets.UTF_8).length;
                if (used + cb > byteLen) break;
                cut.append(ch);
                used += cb;
                i += Character.charCount(cp);
            }
            s = cut.toString();
            bytes = s.getBytes(StandardCharsets.UTF_8);
        }
        int pad = Math.max(0, byteLen - bytes.length);
        if (pad == 0) return s;
        if ("right".equalsIgnoreCase(align)) {
            return " ".repeat(pad) + s;
        }
        if ("center".equalsIgnoreCase(align)) {
            int left = (pad + 1) / 2;
            int right = pad - left;
            return " ".repeat(left) + s + " ".repeat(right);
        }
        return s + " ".repeat(pad);
    }

    private static String trimToWidth(String s, int maxW, int scale, boolean bold) {
        if (s == null || s.isEmpty() || maxW <= 0) return "";
        if (measureAsciiWidth(s, scale, bold) <= maxW) return s;
        int w = 0;
        int cut = 0;
        for (int i = 0; i < s.length(); i++) {
            int cw = asciiCharWidth(s.charAt(i), scale) + (bold ? 1 : 0);
            if (w + cw > maxW) break;
            w += cw;
            cut = i + 1;
        }
        return s.substring(0, cut).trim();
    }

    private static List<String> wrapToTwoLines(String s, int maxW, int scale, boolean bold) {
        if (s == null || s.isEmpty()) return List.of();
        if (maxW <= 0 || measureAsciiWidth(s, scale, bold) <= maxW) return List.of(s);
        String[] words = s.split(" ");
        StringBuilder l1 = new StringBuilder();
        int idx = 0;
        while (idx < words.length) {
            String w = words[idx];
            String cand = l1.length() == 0 ? w : (l1 + " " + w);
            if (measureAsciiWidth(cand, scale, bold) <= maxW) {
                l1.setLength(0);
                l1.append(cand);
                idx++;
            } else if (l1.length() == 0) {
                l1.append(trimToWidth(w, maxW, scale, bold));
                idx++;
                break;
            } else {
                break;
            }
        }
        if (idx >= words.length) return List.of(l1.toString());
        StringBuilder l2 = new StringBuilder();
        for (int i = idx; i < words.length; i++) {
            if (l2.length() > 0) l2.append(' ');
            l2.append(words[i]);
        }
        String s2 = trimToWidth(l2.toString(), maxW, scale, bold);
        return s2.isEmpty() ? List.of(l1.toString()) : List.of(l1.toString(), s2);
    }

    private static TextColor parseHex(String hex) {
        if (hex == null || hex.isBlank()) return NamedTextColor.WHITE;
        String clean = hex.trim();
        if (!clean.startsWith("#")) clean = "#" + clean;
        TextColor c = TextColor.fromHexString(clean);
        return c != null ? c : NamedTextColor.WHITE;
    }

    private static Component buildJavaCardLine0(Player player, ItemStack item, CardMeta card) {
        StringBuilder seq = new StringBuilder();
        seq.append('\uE000');
        for (int i = 1; i < card.slices(); i++) {
            seq.append('\uF000').append((char) (0xF000 + i));
        }
        boolean hasOverlays = card.overlays() != null && !card.overlays().isEmpty();
        if (hasOverlays) {
            seq.append('\uE002'); // reset cursor to exact x = 0 before drawing live overlays
        }

        Key cardFont = Key.key(card.font());
        Key spaceFont = Key.key("kaizer_tt:space");
        Component root = Component.empty().decoration(TextDecoration.ITALIC, false);
        root = root.append(Component.text(seq.toString(), TextColor.color(0xFDFEFC))
                .font(cardFont)
                .shadowColor(ShadowColor.none())
                .decoration(TextDecoration.ITALIC, false));

        if (hasOverlays) {
            for (CardOverlay ov : card.overlays()) {
                String rawVal = sanitizeLive(resolveOverlayText(player, item, ov), card.thai() != null);
                if (rawVal.isEmpty()) continue;
                ThaiText.Font thai = ThaiText.in(rawVal) ? card.thai() : null;
                int sc = Math.max(1, Math.min(2, ov.scale()));
                boolean isLeft = !"right".equalsIgnoreCase(ov.align()) && !"center".equalsIgnoreCase(ov.align());
                int maxW = Math.max(16, ov.width());
                List<String> lines;
                if (thai != null) {
                    String fits = isLeft && sc == 1 && maxW >= 100 ? null : ThaiText.trim(thai, rawVal, maxW, sc, ov.bold());
                    lines = fits == null ? ThaiText.twoLines(thai, rawVal, maxW, sc, ov.bold()) : List.of(fits);
                } else if (isLeft && sc == 1 && maxW >= 100 && measureAsciiWidth(rawVal, sc, ov.bold()) > maxW) {
                    lines = wrapToTwoLines(rawVal, maxW, sc, ov.bold());
                } else {
                    String clipped = trimToWidth(rawVal, maxW, sc, ov.bold());
                    lines = clipped.isEmpty() ? List.of() : List.of(clipped);
                }
                Key backFont = Key.key("kaizer_tt:back" + sc);
                TextColor col = parseHex(ov.color());
                for (int li = 0; li < lines.size(); li++) {
                    String val = lines.get(li);
                    if (val.isEmpty()) continue;
                    int tw = thai != null ? (int) Math.ceil(ThaiText.width(thai, val, sc, ov.bold())) : measureAsciiWidth(val, sc, ov.bold());
                    int startX;
                    if ("right".equalsIgnoreCase(ov.align())) {
                        startX = Math.max(0, ov.x() - tw);
                    } else if ("center".equalsIgnoreCase(ov.align())) {
                        startX = Math.max(0, ov.x() + Math.max(0, (ov.width() - tw) / 2));
                    } else {
                        startX = Math.max(0, ov.x());
                    }
                    int lineY = Math.max(0, ov.y() + li * (thai != null ? ThaiText.LINE : 10));
                    Key ovFont = Key.key("kaizer_tt:ov_" + lineY + "_" + sc);

                    if (startX > 0) {
                        root = root.append(Component.text(encodeSpaceShift(startX)).font(spaceFont).decoration(TextDecoration.ITALIC, false));
                    }
                    if (thai != null) {
                        root = root.append(ThaiText.draw(thai, val, lineY, sc, col, ov.bold()));
                        if (startX > 0) root = root.append(Component.text(encodeSpaceShift(-startX)).font(spaceFont).decoration(TextDecoration.ITALIC, false));
                        continue;
                    }
                    Component txt = Component.text(val, col)
                            .font(ovFont)
                            .decoration(TextDecoration.ITALIC, false)
                            .decoration(TextDecoration.BOLD, ov.bold());
                    root = root.append(txt);
                    root = root.append(Component.text(val).font(backFont).decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, false));
                    if (ov.bold()) {
                        root = root.append(Component.text(encodeSpaceShift(-val.length())).font(spaceFont).decoration(TextDecoration.ITALIC, false));
                    }
                    if (startX > 0) {
                        root = root.append(Component.text(encodeSpaceShift(-startX)).font(spaceFont).decoration(TextDecoration.ITALIC, false));
                    }
                }
            }
            // Animated cards render via tooltip_style sprite clipped to line width: restore width = card.width()!
            if (card.hasAnim()) {
                root = root.append(Component.text("\uE000").font(cardFont).decoration(TextDecoration.ITALIC, false));
            }
        }
        return root;
    }

    /* ───────────────────────── line rewrite (legacy v2) ───────────────────────── */

    /** Java pen over the line prefix: art glyph, negative-space shifts and spaces are removed and measured. */
    static final class LineState {
        final Manifest m;
        int pen;
        Integer firstPart;
        Integer textX;
        boolean prefixDone;

        LineState(Manifest m) {
            this.m = m;
        }

        String process(String s) {
            StringBuilder out = new StringBuilder(s.length());
            int i = 0;
            while (i < s.length()) {
                int cp = s.codePointAt(i);
                int len = Character.charCount(cp);
                if (cp == '§' && i + 1 < s.length()) {
                    out.append(s, i, i + 2);
                    i += 2;
                    continue;
                }
                Part part = m.parts().get(cp);
                Integer adv = part != null ? Integer.valueOf(part.advance()) : m.strip().get(cp);
                if (!prefixDone) {
                    if (part != null) {
                        if (firstPart == null) firstPart = cp;
                        pen += part.advance();
                    } else if (adv != null) {
                        pen += adv;
                    } else if (cp == ' ') {
                        pen += 4;
                    } else {
                        prefixDone = true;
                        textX = pen;
                        out.appendCodePoint(m.remap().getOrDefault(cp, cp));
                    }
                } else if (adv == null) {
                    out.appendCodePoint(m.remap().getOrDefault(cp, cp));
                }
                i += len;
            }
            return out.toString();
        }

        void visibleNonText() {
            if (!prefixDone) {
                prefixDone = true;
                textX = pen;
            }
        }
    }

    record Line(Component component, String code) {}

    static Component map(Component c, LineState st) {
        Component out = c;
        if (c instanceof TextComponent tc) {
            String s = tc.content();
            String ns = st.process(s);
            if (!ns.equals(s)) out = tc.content(ns);
        } else {
            st.visibleNonText();
        }
        List<Component> kids = c.children();
        if (!kids.isEmpty()) {
            List<Component> nk = new ArrayList<>(kids.size());
            boolean changed = false;
            for (Component k : kids) {
                Component mk = map(k, st);
                changed |= mk != k;
                nk.add(mk);
            }
            if (changed) out = out.children(nk);
        }
        return out;
    }

    static Line rewriteLine(Component c, Manifest m) {
        LineState st = new LineState(m);
        Component out = map(c, st);
        String code = st.firstPart != null ? m.parts().get(st.firstPart).code() : NO_ART;
        if (st.textX != null) {
            int n = Math.max(0, Math.round((st.textX - m.textX()) / (float) m.spaceWidth()));
            if (n > 0) out = Component.text(" ".repeat(n)).append(out);
        }
        return new Line(out, code);
    }

    static boolean hasPart(Component c, Manifest m) {
        if (c instanceof TextComponent tc) {
            String s = tc.content();
            for (int i = 0; i < s.length(); ) {
                int cp = s.codePointAt(i);
                if (m.parts().containsKey(cp)) return true;
                i += Character.charCount(cp);
            }
        }
        for (Component k : c.children()) {
            if (hasPart(k, m)) return true;
        }
        return false;
    }

    static String findCardCodeInComponent(Component c, Manifest m) {
        if (c == null || m.cardsByFont().isEmpty()) return null;
        Key font = c.font();
        if (font != null) {
            String code = m.cardsByFont().get(font.asString().toLowerCase(Locale.ROOT));
            if (code != null) return code;
        }
        for (Component k : c.children()) {
            String code = findCardCodeInComponent(k, m);
            if (code != null) return code;
        }
        return null;
    }

    static String header(Manifest m, List<String> codes) {
        StringBuilder sb = new StringBuilder(m.sentinel());
        for (int k = 0; k < m.rows(); k++) {
            String code = k < codes.size() ? codes.get(k) : NO_ART;
            for (int j = 0; j < code.length(); j++) sb.append('§').append(code.charAt(j));
        }
        return sb.toString();
    }

    /* ───────────────────────── packets (PacketEvents only) ───────────────────────── */

    private static final class PacketHook {
        private static com.github.retrooper.packetevents.event.PacketListenerCommon listener;

        static void register(BedrockTooltipBridge bridge) {
            unregister();
            // NORMAL runs before BedrockElytraBridge (HIGH), which then tags the rewritten chest item.
            listener = new com.github.retrooper.packetevents.event.PacketListenerAbstract(
                    com.github.retrooper.packetevents.event.PacketListenerPriority.NORMAL) {
                @Override
                public void onPacketSend(com.github.retrooper.packetevents.event.PacketSendEvent event) {
                    if (!bridge.started) return;
                    Manifest m = bridge.manifest;
                    TooltipRuleConfig rules = bridge.rules;
                    if (m == null && !rules.hasJavaRules()) return;

                    var type = event.getPacketType();
                    boolean setSlot = type == com.github.retrooper.packetevents.protocol.packettype.PacketType.Play.Server.SET_SLOT;
                    boolean windowItems = type == com.github.retrooper.packetevents.protocol.packettype.PacketType.Play.Server.WINDOW_ITEMS;
                    boolean playerInv = type == com.github.retrooper.packetevents.protocol.packettype.PacketType.Play.Server.SET_PLAYER_INVENTORY;
                    boolean cursorItem = type == com.github.retrooper.packetevents.protocol.packettype.PacketType.Play.Server.SET_CURSOR_ITEM;
                    if (!setSlot && !windowItems && !playerInv && !cursorItem) return;

                    var user = event.getUser();
                    UUID uid = user == null ? null : user.getUUID();
                    boolean bedrock = uid != null && bridge.plugin.isBedrock(uid);
                    if (!bedrock) m = bridge.javaManifest;
                    if (bedrock && m == null) return;
                    if (!bedrock && !rules.hasJavaRules() && (m == null || m.cardsByCode().isEmpty())) return;

                    Player p = uid == null ? null : Bukkit.getPlayer(uid);
                    if (bridge.debug) {
                        bridge.dbg(type.getName() + " -> " + (p != null ? p.getName() + " gm=" + p.getGameMode() : "uuid=" + uid)
                                + " bedrock=" + bedrock + " client=" + (user == null ? "?" : user.getClientVersion()));
                    }
                    boolean creative = p != null && p.getGameMode() == GameMode.CREATIVE;
                    // On Bedrock in Creative, skip entirely (Creative echoes items back to server).
                    if (creative && bedrock) return;

                    try {
                        if (setSlot) {
                            var w = new com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot(event);
                            if (uid != null && w.getWindowId() == 0) {
                                bridge.lastStateId.put(uid, w.getStateId());
                            }
                            boolean allowCreativeJava = !creative || w.getWindowId() != 0;
                            var item = w.getItem();
                            boolean changed = bedrock
                                    ? rewriteBedrock(bridge, p, item, m, rules)
                                    : rewriteJava(bridge, p, item, m, rules, !allowCreativeJava);
                            if (changed) {
                                w.setItem(item);
                                event.markForReEncode(true);
                            }
                        } else if (playerInv) {
                            var w = new com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPlayerInventory(event);
                            var item = w.getStack();
                            boolean changed = bedrock
                                    ? rewriteBedrock(bridge, p, item, m, rules)
                                    : rewriteJava(bridge, p, item, m, rules, creative);
                            if (changed) {
                                w.setStack(item);
                                event.markForReEncode(true);
                            }
                        } else if (cursorItem) {
                            var w = new WrapperPlayServerSetCursorItem(event);
                            var item = w.getStack();
                            boolean inContainer = p != null && p.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING;
                            boolean changed = bedrock
                                    ? rewriteBedrock(bridge, p, item, m, rules)
                                    : rewriteJava(bridge, p, item, m, rules, creative && !inContainer);
                            if (changed) {
                                w.setStack(item);
                                event.markForReEncode(true);
                            }
                        } else {
                            var w = new com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems(event);
                            if (uid != null && w.getWindowId() == 0) {
                                bridge.lastStateId.put(uid, w.getStateId());
                            }
                            boolean allowCreativeJava = !creative || w.getWindowId() != 0;
                            var items = w.getItems();
                            boolean any = false;
                            if (items != null) {
                                for (var item : items) {
                                    any |= bedrock
                                            ? rewriteBedrock(bridge, p, item, m, rules)
                                            : rewriteJava(bridge, p, item, m, rules, !allowCreativeJava);
                                }
                            }
                            Optional<ItemStack> carriedOpt = w.getCarriedItem();
                            if (carriedOpt != null && carriedOpt.isPresent()) {
                                ItemStack carried = carriedOpt.get();
                                boolean cChanged = bedrock
                                        ? rewriteBedrock(bridge, p, carried, m, rules)
                                        : rewriteJava(bridge, p, carried, m, rules, !allowCreativeJava);
                                if (cChanged) {
                                    w.setCarriedItem(carried);
                                    any = true;
                                }
                            }
                            if (any) {
                                if (items != null) w.setItems(items);
                                event.markForReEncode(true);
                            }
                        }
                    } catch (Throwable t) {
                        StackTraceElement[] st = t.getStackTrace();
                        bridge.dbg("ERROR " + t + (st.length > 0 ? " at " + st[0] : ""));
                    }
                }
            };
            com.github.retrooper.packetevents.PacketEvents.getAPI().getEventManager().registerListener(listener);
        }

        static void unregister() {
            if (listener != null) {
                try {
                    com.github.retrooper.packetevents.PacketEvents.getAPI().getEventManager().unregisterListener(listener);
                } catch (Throwable ignored) {}
                listener = null;
            }
        }

        private static boolean rewriteJava(BedrockTooltipBridge bridge, Player player, ItemStack item, Manifest m, TooltipRuleConfig rules, boolean creativePlayerInv) {
            if (item == null || item.isEmpty()) return false;
            var loreOpt = item.getComponent(ComponentTypes.LORE);
            List<Component> lore = loreOpt.isPresent() && loreOpt.get().getLines() != null ? loreOpt.get().getLines() : List.of();
            TooltipRuleConfig.Rule matched = rules.match(item, lore, true);

            // 1. Full Graphic Card (+ Live PAPI / MMOItems / /kcore tooltip overlays drawn via vanilla ascii.png overlay fonts)
            if (m != null && !m.cardsByCode().isEmpty()) {
                String cardCode = null;
                boolean matchedByFont = false;
                if (matched != null && matched.card() != null) {
                    cardCode = m.resolveCardCode(matched.card());
                }
                if (cardCode == null) {
                    for (Component l : lore) {
                        cardCode = findCardCodeInComponent(l, m);
                        if (cardCode != null) {
                            matchedByFont = true;
                            break;
                        }
                    }
                }
                if (cardCode != null) {
                    CardMeta cm = m.cardsByCode().get(cardCode);
                    if (cm != null) {
                        // In Creative PlayerInventory (windowId=0), only apply tooltip_style to dedicated card items
                        // (so clicking an MMOItems sword in Creative never echoes rewritten lore back to the server).
                        if (creativePlayerInv && !matchedByFont) return false;
                        Component line0 = buildJavaCardLine0(player, item, cm);
                        int padCount = Math.min(48, Math.max(4, (int) Math.ceil(cm.height() / 10.0)));
                        List<Component> newLore = new ArrayList<>(padCount + 1);
                        newLore.add(line0);
                        for (int i = 0; i < padCount; i++) newLore.add(Component.empty());
                        item.setComponent(ComponentTypes.ITEM_NAME, Component.empty());
                        if (item.getComponent(ComponentTypes.CUSTOM_NAME).isPresent()) {
                            item.setComponent(ComponentTypes.CUSTOM_NAME, Component.empty());
                        }
                        item.setComponent(ComponentTypes.LORE, new ItemLore(newLore));
                        String ttStyle = cm.hasAnim() ? ("kaizer_tt:card_" + cm.id()) : "kaizer_tt:clear";
                        Optional<ItemTooltipStyle> curStyle = item.getComponent(ComponentTypes.TOOLTIP_STYLE);
                        if (curStyle.isEmpty() || (cm.hasAnim() && curStyle.get().getTooltipLoc() != null && "kaizer_tt:clear".equals(curStyle.get().getTooltipLoc().toString()))) {
                            item.setComponent(ComponentTypes.TOOLTIP_STYLE, new ItemTooltipStyle(new ResourceLocation(ttStyle)));
                        }
                        bridge.dbg("java card -> " + cm.id() + " (" + cm.overlays().size() + " live overlays)");
                        return true;
                    }
                }
            }
            if (creativePlayerInv) return false;

            if (matched == null) return false;
            if (matched.rpgCard() != null) {
                boolean ok = DynamicCardFormatter.apply(item, matched.rpgCard(), false, "", true);
                if (ok) bridge.dbg("java rule '" + matched.name() + "' -> Mode C rpg-card");
                return ok;
            }
            // Never clobber an explicit tooltip_style already present on the item
            if (matched.style() == null || item.getComponent(ComponentTypes.TOOLTIP_STYLE).isPresent()) return false;
            item.setComponent(ComponentTypes.TOOLTIP_STYLE, new ItemTooltipStyle(new ResourceLocation(matched.style())));
            bridge.dbg("java rule '" + matched.name() + "' -> tooltip_style=" + matched.style());
            return true;
        }

        private static boolean rewriteBedrock(BedrockTooltipBridge bridge, Player player, ItemStack item, Manifest m, TooltipRuleConfig rules) {
            if (item == null || item.isEmpty()) return false;

            var ctCustom = ComponentTypes.CUSTOM_NAME;
            var ctItem = ComponentTypes.ITEM_NAME;
            var ctLore = ComponentTypes.LORE;
            Optional<Component> custom = item.getComponent(ctCustom);
            Optional<Component> name = custom.isPresent() ? custom : item.getComponent(ctItem);
            var loreOpt = item.getComponent(ctLore);
            List<Component> lore = loreOpt.isPresent() && loreOpt.get().getLines() != null ? loreOpt.get().getLines() : List.of();

            TooltipRuleConfig.Rule matchedRule = rules.match(item, lore, false);

            // 0. Mode C: Dynamic RPG Stat Card (§0§6§X§Y) — live MMOItems/NBT stats on both Java & Bedrock!
            if (matchedRule != null && matchedRule.rpgCard() != null) {
                String styleCode = m.resolveStyleCode(matchedRule.rpgCard().style());
                String rpgCode = styleCode != null ? styleCode : "00";
                String marker = digitMarker(m.rpgSentinel(), rpgCode);
                boolean ok = DynamicCardFormatter.apply(item, matchedRule.rpgCard(), true, marker, false);
                if (ok) bridge.dbg("rewrote -> Mode C rpg-card " + rpgCode);
                return ok;
            }

            // 1. Mode B: Full-Card PNG + Per-Icon Animation (§0§8§X§Y)
            String cardCode = null;
            if (matchedRule != null && matchedRule.card() != null
                    && !losesLiveText(matchedRule.card(), m, bridge.javaManifest)) {
                cardCode = m.resolveCardCode(matchedRule.card());
            }
            if (cardCode == null && rules.autoDetectFullCardFonts() && !m.cardsByFont().isEmpty()) {
                if (name.isPresent()) cardCode = findCardCodeInComponent(name.get(), m);
                if (cardCode == null) {
                    for (Component l : lore) {
                        cardCode = findCardCodeInComponent(l, m);
                        if (cardCode != null) break;
                    }
                }
            }
            if (cardCode != null) {
                CardMeta cm = m.cardsByCode().get(cardCode);
                if (cm != null && !cm.overlays().isEmpty()) {
                    // Pack 12-byte marker + fixed UTF-8 slots for up to 16 live overlays (PAPI + MMOItems + /kcore tooltip).
                    // Placed in CUSTOM_NAME (line 0) so Bedrock's built-in "+8 Attack Damage" / "+9 Chop Efficiency" lines
                    // appear AFTER our fixed-width slots and NEVER shift any overlay byte offsets!
                    int slotBytes = m.overlaySlotBytes();
                    StringBuilder packed = new StringBuilder(digitMarker(m.cardSentinel(), cardCode));
                    if (!m.overlayAnchor().isEmpty()) {
                        packed.append(m.overlayAnchor());
                    }
                    int lim = Math.min(16, cm.overlays().size());
                    for (int i = 0; i < lim; i++) {
                        CardOverlay ov = cm.overlays().get(i);
                        String val = resolveOverlayText(player, item, ov);
                        packed.append(padUtf8Slot(val, slotBytes, ov.align()));
                    }
                    Component packedComp = Component.text(packed.toString(), NamedTextColor.WHITE)
                            .decoration(TextDecoration.ITALIC, false)
                            .decoration(TextDecoration.BOLD, false)
                            .decoration(TextDecoration.OBFUSCATED, false);
                    item.setComponent(ctCustom, packedComp);
                    item.setComponent(ctLore, new ItemLore(List.of()));
                    item.setComponent(ComponentTypes.RARITY, ItemRarity.COMMON);
                    item.setComponent(ComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
                    bridge.dbg("rewrote -> full-card " + cardCode + " + " + lim + " live overlay(s)");
                    return true;
                }
                // Inject marker into lore with a trailing space so Geyser NEVER strips a colour-only line
                // and NEVER overwrites filled_map's name with "Unknown Map".
                String marker = digitMarker(m.cardSentinel(), cardCode) + " ";
                Component markerLine = Component.text(marker, NamedTextColor.WHITE)
                        .decoration(TextDecoration.ITALIC, false)
                        .decoration(TextDecoration.BOLD, false)
                        .decoration(TextDecoration.OBFUSCATED, false);
                item.setComponent(ctLore, new ItemLore(List.of(markerLine)));
                item.setComponent(ComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
                bridge.dbg("rewrote -> full-card " + cardCode);
                return true;
            }

            // 2. Mode A: Auto-Sizing 9-Slice Frame (§0§7§X§Y) — keeps all live item text/stats/lore intact!
            String styleCode = null;
            if (matchedRule != null && matchedRule.style() != null) {
                styleCode = m.resolveStyleCode(matchedRule.style());
            }
            if (styleCode == null && rules.autoDetectTooltipStyle() && !m.stylesById().isEmpty()) {
                Optional<ItemTooltipStyle> ts = item.getComponent(ComponentTypes.TOOLTIP_STYLE);
                if (ts.isPresent() && ts.get().getTooltipLoc() != null) {
                    styleCode = m.resolveStyleCode(ts.get().getTooltipLoc().toString());
                }
            }
            if (styleCode != null) {
                String marker = digitMarker(m.styleSentinel(), styleCode);
                Component tag = Component.text(marker, NamedTextColor.WHITE)
                        .decoration(TextDecoration.ITALIC, false)
                        .decoration(TextDecoration.BOLD, false)
                        .decoration(TextDecoration.OBFUSCATED, false);
                boolean isFilledMap = item.getType() != null && item.getType().getName() != null
                        && "minecraft:filled_map".equalsIgnoreCase(item.getType().getName().toString());
                if (name.isPresent() && !isFilledMap) {
                    Component newName = Component.empty().style(name.get().style()).append(tag).append(name.get());
                    if (custom.isPresent()) item.setComponent(ctCustom, newName);
                    else item.setComponent(ctItem, newName);
                } else if (!lore.isEmpty()) {
                    // Append invisible tag to first lore line -> zero extra line height, safe on filled_map & unnamed items
                    List<Component> newLore = new ArrayList<>(lore);
                    newLore.set(0, newLore.get(0).append(tag));
                    item.setComponent(ctLore, new ItemLore(newLore));
                } else {
                    Component markerLine = Component.text(marker + " ", NamedTextColor.WHITE)
                            .decoration(TextDecoration.ITALIC, false);
                    item.setComponent(ctLore, new ItemLore(List.of(markerLine)));
                }
                bridge.dbg("rewrote -> 9-slice style " + styleCode);
                return true;
            }

            // 3. Legacy v2: Font-Art Rows (§0§9§0§9)
            if (m.parts().isEmpty() || name.isEmpty()) return false;
            boolean found = hasPart(name.get(), m) || lore.stream().anyMatch(l -> hasPart(l, m));
            if (bridge.debug && (found || !lore.isEmpty())) {
                bridge.dbg((custom.isPresent() ? "custom_name " : "item_name ") + cps(name.get())
                        + " | lore=" + lore.size() + (lore.isEmpty() ? "" : " first: " + cps(lore.get(0)))
                        + " | tooltip glyph " + (found ? "FOUND" : "not found"));
            }
            if (!found) return false;

            List<String> codes = new ArrayList<>(lore.size() + 1);
            Line nameLine = rewriteLine(name.get(), m);
            codes.add(nameLine.code());
            List<Component> newLore = new ArrayList<>(lore.size());
            for (Component l : lore) {
                Line line = rewriteLine(l, m);
                codes.add(line.code());
                newLore.add(line.component());
            }
            Component head = Component.text(header(m, codes), NamedTextColor.WHITE)
                    .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, false).decoration(TextDecoration.OBFUSCATED, false);
            Component newName = Component.empty().style(name.get().style()).append(head).append(nameLine.component());
            if (custom.isPresent()) item.setComponent(ctCustom, newName);
            else item.setComponent(ctItem, newName);
            if (loreOpt.isPresent()) {
                item.setComponent(ctLore, new ItemLore(newLore));
            }
            item.setComponent(ComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            bridge.dbg("rewrote -> v2 rows " + String.join(" ", codes));
            return true;
        }
    }
}
