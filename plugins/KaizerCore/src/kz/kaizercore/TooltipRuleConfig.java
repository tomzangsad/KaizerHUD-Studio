package kz.kaizercore;

import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.nbt.NBTCompound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Loads {@code plugins/KaizerCore/tooltips.yml} and matches outgoing PacketEvents {@link ItemStack}s
 * against MMOItems NBT tags, custom NBT tags, {@code item_model}, material, or lore text — with zero
 * compile-time dependency on MMOItems or other item plugins.
 */
final class TooltipRuleConfig {

    static final TooltipRuleConfig DEFAULT = new TooltipRuleConfig(true, true, List.of());

    record RpgCardConfig(
            String style,
            String accent,
            int stars,
            List<String> stats,
            String badgeLeft,
            String badgeRight,
            boolean preserveLore
    ) {}

    record Rule(
            String name,
            String mmoitemsTier,
            String mmoitemsType,
            String mmoitemsId,
            String nbtKey,
            String nbtValue,
            String itemModel,
            String material,
            String loreContains,
            String style,
            String card,
            RpgCardConfig rpgCard,
            boolean applyToJava
    ) {
        boolean needsCustomData() {
            return mmoitemsTier != null || mmoitemsType != null || mmoitemsId != null || nbtKey != null;
        }

        boolean needsItemModel() {
            return itemModel != null;
        }

        boolean needsMaterial() {
            return material != null;
        }

        boolean needsLore() {
            return loreContains != null;
        }

        boolean hasMatchCondition() {
            return needsCustomData() || needsItemModel() || needsMaterial() || needsLore();
        }
    }

    private final boolean autoDetectTooltipStyle;
    private final boolean autoDetectFullCardFonts;
    private final List<Rule> rules;
    private final boolean hasJavaRules;

    TooltipRuleConfig(boolean autoDetectTooltipStyle, boolean autoDetectFullCardFonts, List<Rule> rules) {
        this.autoDetectTooltipStyle = autoDetectTooltipStyle;
        this.autoDetectFullCardFonts = autoDetectFullCardFonts;
        this.rules = List.copyOf(rules);
        this.hasJavaRules = this.rules.stream().anyMatch(r -> r.applyToJava() && (r.style() != null || r.rpgCard() != null || r.card() != null));
    }

    boolean autoDetectTooltipStyle() { return autoDetectTooltipStyle; }
    boolean autoDetectFullCardFonts() { return autoDetectFullCardFonts; }
    List<Rule> rules() { return rules; }
    boolean hasJavaRules() { return hasJavaRules; }

    static TooltipRuleConfig load(KaizerCorePlugin plugin) {
        File file = new File(plugin.getDataFolder(), "tooltips.yml");
        if (!file.exists()) {
            try {
                plugin.saveResource("tooltips.yml", false);
            } catch (Throwable ignored) {}
        }
        if (!file.isFile()) return DEFAULT;
        try {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
            return fromYaml(yml);
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not read tooltips.yml: " + t.getMessage());
            return DEFAULT;
        }
    }

    static TooltipRuleConfig fromYaml(YamlConfiguration yml) {
        boolean autoStyle = yml.getBoolean("auto-detect-tooltip-style", true);
        boolean autoCards = yml.getBoolean("auto-detect-full-card-fonts", true);
        List<Rule> parsed = new ArrayList<>();
        List<Map<?, ?>> rawList = yml.getMapList("rules");
        int idx = 0;
        for (Map<?, ?> raw : rawList) {
            idx++;
            String name = strObj(raw.get("name"));
            if (name == null) name = "rule_" + idx;
            String style = normId(strObj(raw.get("style")));
            String card = normId(strObj(raw.get("card")));
            RpgCardConfig rpgCard = parseRpgCard(raw.get("rpg-card"));
            if (style == null && card == null && rpgCard == null) continue;
            boolean applyJava = boolObj(raw.get("apply-to-java"), card != null);
            if (!applyJava && raw.get("rpg-card") instanceof Map<?, ?> rcMap) {
                applyJava = boolObj(rcMap.get("apply-to-java"), false);
            }

            Object matchObj = raw.get("match");
            if (!(matchObj instanceof Map<?, ?> match)) continue;
            Rule r = new Rule(
                    name,
                    normUpper(strObj(match.get("mmoitems_tier"))),
                    normUpper(strObj(match.get("mmoitems_type"))),
                    normUpper(strObj(match.get("mmoitems_id"))),
                    strObj(match.get("nbt_key")),
                    strObj(match.get("nbt_value")),
                    normId(strObj(match.get("item_model"))),
                    normMat(strObj(match.get("material"))),
                    normLower(strObj(match.get("lore_contains"))),
                    style,
                    card,
                    rpgCard,
                    applyJava
            );
            if (r.hasMatchCondition()) parsed.add(r);
        }
        return new TooltipRuleConfig(autoStyle, autoCards, parsed);
    }

    Rule match(ItemStack item, List<Component> lore, boolean javaOnly) {
        if (rules.isEmpty() || item == null || item.isEmpty()) return null;

        boolean dataLoaded = false;
        NBTCompound customData = null;
        NBTCompound pbv = null;

        boolean modelLoaded = false;
        String itemModel = null;

        boolean matLoaded = false;
        String material = null;

        boolean loreLoaded = false;
        String plainLore = null;

        for (Rule r : rules) {
            if (javaOnly && (!r.applyToJava() || (r.style() == null && r.rpgCard() == null && r.card() == null))) continue;

            if (r.needsMaterial()) {
                if (!matLoaded) {
                    matLoaded = true;
                    material = item.getType() != null && item.getType().getName() != null
                            ? normMat(item.getType().getName().toString()) : null;
                }
                if (material == null || !material.equals(r.material())) continue;
            }

            if (r.needsItemModel()) {
                if (!modelLoaded) {
                    modelLoaded = true;
                    Optional<ItemModel> im = item.getComponent(ComponentTypes.ITEM_MODEL);
                    itemModel = im.isPresent() && im.get().getModelLocation() != null
                            ? normId(im.get().getModelLocation().toString()) : null;
                }
                if (itemModel == null || !itemModel.equals(r.itemModel())) continue;
            }

            if (r.needsCustomData()) {
                if (!dataLoaded) {
                    dataLoaded = true;
                    customData = item.getComponent(ComponentTypes.CUSTOM_DATA).orElse(null);
                    if (customData != null) {
                        pbv = customData.getCompoundTagOrNull("PublicBukkitValues");
                    }
                }
                if (customData == null) continue;
                if (r.mmoitemsTier() != null && !matchesNbtUpper(customData, pbv, "MMOITEMS_TIER", "mmoitems:mmoitems_tier", r.mmoitemsTier())) {
                    continue;
                }
                if (r.mmoitemsType() != null && !matchesNbtUpper(customData, pbv, "MMOITEMS_ITEM_TYPE", "mmoitems:mmoitems_item_type", r.mmoitemsType())) {
                    continue;
                }
                if (r.mmoitemsId() != null && !matchesNbtUpper(customData, pbv, "MMOITEMS_ITEM_ID", "mmoitems:mmoitems_item_id", r.mmoitemsId())) {
                    continue;
                }
                if (r.nbtKey() != null) {
                    String found = readStringTag(customData, pbv, r.nbtKey(), null);
                    if (found == null) continue;
                    if (r.nbtValue() != null && !found.equalsIgnoreCase(r.nbtValue())) continue;
                }
            }

            if (r.needsLore()) {
                if (!loreLoaded) {
                    loreLoaded = true;
                    if (lore != null && !lore.isEmpty()) {
                        StringBuilder sb = new StringBuilder();
                        for (Component c : lore) {
                            sb.append(PlainTextComponentSerializer.plainText().serialize(c)).append('\n');
                        }
                        plainLore = sb.toString().toLowerCase(Locale.ROOT);
                    } else {
                        plainLore = "";
                    }
                }
                if (!plainLore.contains(r.loreContains())) continue;
            }

            return r;
        }
        return null;
    }

    private static boolean matchesNbtUpper(NBTCompound root, NBTCompound pbv, String key, String altPbvKey, String expectedUpper) {
        String val = readStringTag(root, pbv, key, altPbvKey);
        return val != null && val.trim().toUpperCase(Locale.ROOT).equals(expectedUpper);
    }

    private static String readStringTag(NBTCompound root, NBTCompound pbv, String key, String altPbvKey) {
        if (key != null && key.indexOf('|') > 0) {
            for (String candidate : key.split("\\|")) {
                String c = candidate.trim();
                if (c.isEmpty()) continue;
                String hit = readStringTag(root, pbv, c, null);
                if (hit != null) return hit;
            }
            return null;
        }
        if (root != null) {
            String direct = root.getStringTagValueOrNull(key);
            if (direct != null) return direct;
            if (key != null && key.indexOf('.') > 0) {
                String[] parts = key.split("\\.");
                NBTCompound cur = root;
                for (int i = 0; i < parts.length - 1 && cur != null; i++) {
                    cur = cur.getCompoundTagOrNull(parts[i]);
                }
                if (cur != null) {
                    String nested = cur.getStringTagValueOrNull(parts[parts.length - 1]);
                    if (nested != null) return nested;
                }
            }
        }
        if (pbv != null) {
            String v = pbv.getStringTagValueOrNull(key);
            if (v != null) return v;
            if (altPbvKey != null) {
                String v2 = pbv.getStringTagValueOrNull(altPbvKey);
                if (v2 != null) return v2;
            }
        }
        return null;
    }

    private static RpgCardConfig parseRpgCard(Object obj) {
        if (!(obj instanceof Map<?, ?> m)) return null;
        String style = normId(strObj(m.get("style")));
        String accent = strObj(m.get("accent"));
        if (accent == null) accent = "#ffaa00";
        int stars = 0;
        if (m.get("stars") instanceof Number n) stars = n.intValue();
        else if (m.get("stars") != null) {
            try { stars = Integer.parseInt(String.valueOf(m.get("stars")).trim()); } catch (Exception ignored) {}
        }
        List<String> stats = new ArrayList<>();
        if (m.get("stats") instanceof List<?> list) {
            for (Object s : list) {
                String v = strObj(s);
                if (v != null) stats.add(v);
            }
        }
        String badgeLeft = strObj(m.get("badge-left"));
        String badgeRight = strObj(m.get("badge-right"));
        boolean preserveLore = boolObj(m.get("preserve-lore"), true);
        return new RpgCardConfig(style, accent, stars, List.copyOf(stats), badgeLeft, badgeRight, preserveLore);
    }

    private static String strObj(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }

    private static boolean boolObj(Object o, boolean def) {
        if (o instanceof Boolean b) return b;
        if (o == null) return def;
        return Boolean.parseBoolean(String.valueOf(o).trim());
    }

    private static String normUpper(String s) {
        return s == null ? null : s.toUpperCase(Locale.ROOT);
    }

    private static String normLower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }

    private static String normId(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }

    private static String normMat(String s) {
        if (s == null) return null;
        String low = s.toLowerCase(Locale.ROOT);
        return low.startsWith("minecraft:") ? low.substring("minecraft:".length()) : low;
    }
}
