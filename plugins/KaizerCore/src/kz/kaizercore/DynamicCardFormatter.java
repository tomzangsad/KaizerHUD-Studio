package kz.kaizercore;

import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemAttributeModifiers;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemLore;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemTooltipStyle;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.nbt.NBTCompound;
import com.github.retrooper.packetevents.protocol.nbt.NBTNumber;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Mode C — Dynamic RPG Stat Card Formatter for Java &amp; Bedrock.
 *
 * <p>Reads live MMOItems / custom NBT stats directly from PacketEvents {@link ItemStack}
 * ({@code ComponentTypes.CUSTOM_DATA} + {@code PublicBukkitValues}, zero compile-time dependency on MMOItems)
 * and builds an identical structured RPG stat card layout (title + upgrade level, rarity/type subtitle,
 * star bar, up to 3 live stat columns, badge bar, and preserved skill/lore lines) on both Java and Bedrock.</p>
 */
final class DynamicCardFormatter {

    private static final DecimalFormat NUM_FMT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private record StatMeta(String nbtKey, String label, String suffix) {}

    private static final Map<String, StatMeta> KNOWN_STATS = new LinkedHashMap<>();

    static {
        reg("ATTACK_DAMAGE", "MMOITEMS_ATTACK_DAMAGE", "Damage", "");
        reg("CRITICAL_STRIKE_CHANCE", "MMOITEMS_CRITICAL_STRIKE_CHANCE", "Crit", "%");
        reg("CRITICAL_STRIKE_POWER", "MMOITEMS_CRITICAL_STRIKE_POWER", "Crit Power", "%");
        reg("ATTACK_SPEED", "MMOITEMS_ATTACK_SPEED", "Atk Spd", "");
        reg("MAGIC_DAMAGE", "MMOITEMS_MAGIC_DAMAGE", "Magic", "");
        reg("SKILL_DAMAGE", "MMOITEMS_SKILL_DAMAGE", "Skill", "%");
        reg("PHYSICAL_DAMAGE", "MMOITEMS_PHYSICAL_DAMAGE", "Phys", "%");
        reg("MAX_HEALTH", "MMOITEMS_MAX_HEALTH", "Health", "");
        reg("DEFENSE", "MMOITEMS_DEFENSE", "Defense", "");
        reg("ARMOR", "MMOITEMS_ARMOR", "Armor", "");
        reg("ARMOR_TOUGHNESS", "MMOITEMS_ARMOR_TOUGHNESS", "Tough", "");
        reg("MAX_MANA", "MMOITEMS_MAX_MANA", "Mana", "");
        reg("MOVEMENT_SPEED", "MMOITEMS_MOVEMENT_SPEED", "Speed", "");
        reg("BLOCK_POWER", "MMOITEMS_BLOCK_POWER", "Block", "%");
        reg("DODGE_RATING", "MMOITEMS_DODGE_RATING", "Dodge", "%");
        reg("LIFESTEAL", "MMOITEMS_LIFESTEAL", "Lifesteal", "%");
    }

    private static void reg(String key, String nbtKey, String label, String suffix) {
        KNOWN_STATS.put(key, new StatMeta(nbtKey, label, suffix));
    }

    private record StatReading(String valueText, String label) {}

    private DynamicCardFormatter() {}

    static boolean apply(
            ItemStack item,
            TooltipRuleConfig.RpgCardConfig cfg,
            boolean bedrock,
            String bedrockMarker,
            boolean applyJavaStyle
    ) {
        if (item == null || item.isEmpty() || cfg == null) return false;

        var ctCustom = ComponentTypes.CUSTOM_NAME;
        var ctItem = ComponentTypes.ITEM_NAME;
        var ctLore = ComponentTypes.LORE;

        Optional<Component> custom = item.getComponent(ctCustom);
        Optional<Component> origName = custom.isPresent() ? custom : item.getComponent(ctItem);
        var loreOpt = item.getComponent(ctLore);
        List<Component> origLore = loreOpt.isPresent() && loreOpt.get().getLines() != null
                ? loreOpt.get().getLines() : List.of();

        NBTCompound customData = item.getComponent(ComponentTypes.CUSTOM_DATA).orElse(null);
        NBTCompound pbv = customData != null ? customData.getCompoundTagOrNull("PublicBukkitValues") : null;

        String tier = readStr(customData, pbv, "MMOITEMS_TIER", "mmoitems:mmoitems_tier");
        String itemType = readStr(customData, pbv, "MMOITEMS_ITEM_TYPE", "mmoitems:mmoitems_item_type");
        String itemId = readStr(customData, pbv, "MMOITEMS_ITEM_ID", "mmoitems:mmoitems_item_id");
        int upgradeLvl = readInt(customData, pbv, "MMOITEMS_UPGRADE_LEVEL", "MMOITEMS_UPGRADE");
        int reqLevel = readInt(customData, pbv, "MMOITEMS_REQUIRED_LEVEL", null);

        List<StatReading> stats = collectStats(customData, pbv, cfg.stats());

        TextColor accent = parseHexColor(cfg.accent(), TextColor.color(0xFFAA00));
        TextColor muted = TextColor.color(0xA8A8B8);
        TextColor dividerCol = TextColor.color(0x5A4E6A);

        // Build structured RPG card lore lines (shared identically between Java & Bedrock!)
        List<Component> cardLore = new ArrayList<>();

        // 1. Subtitle: Tier · Type (+Upgrade if not already in title)
        String subTier = prettyWord(tier);
        String subType = prettyWord(itemType);
        String subtitle = "";
        if (!subTier.isEmpty() && !subType.isEmpty()) subtitle = subTier + " · " + subType;
        else if (!subTier.isEmpty()) subtitle = subTier;
        else if (!subType.isEmpty()) subtitle = subType;
        if (upgradeLvl > 0) subtitle = subtitle.isEmpty() ? ("+" + upgradeLvl) : (subtitle + " · +" + upgradeLvl);
        if (!subtitle.isEmpty()) {
            cardLore.add(plain(subtitle, muted, false));
        }

        // 2. Stars bar
        int stars = Math.max(0, Math.min(5, cfg.stars()));
        if (stars > 0) {
            cardLore.add(plain("★".repeat(stars) + (stars < 5 ? "☆".repeat(5 - stars) : ""), accent, false));
        }

        // 3. Live 3-column RPG Stats row
        if (!stats.isEmpty()) {
            cardLore.add(Component.empty());
            Component valRow = Component.empty().decoration(TextDecoration.ITALIC, false);
            Component lblRow = Component.empty().decoration(TextDecoration.ITALIC, false);
            for (int i = 0; i < stats.size(); i++) {
                StatReading sr = stats.get(i);
                if (i > 0) {
                    valRow = valRow.append(plain("   ", dividerCol, false));
                    lblRow = lblRow.append(plain("   ", dividerCol, false));
                }
                int colW = Math.max(sr.valueText().length(), sr.label().length());
                TextColor valCol = (i == 1) ? accent : NamedTextColor.WHITE;
                valRow = valRow.append(plain(padRight(sr.valueText(), colW), valCol, true));
                lblRow = lblRow.append(plain(padRight(sr.label(), colW), muted, false));
            }
            cardLore.add(valRow);
            cardLore.add(lblRow);
        }

        // 4. Optional Badge Bar (e.g. "Level 60 Raid   Boss Drop")
        String badgeLeft = applyPlaceholders(cfg.badgeLeft(), tier, itemType, itemId, reqLevel, upgradeLvl, pbv);
        String rightBadge = applyPlaceholders(cfg.badgeRight(), tier, itemType, itemId, reqLevel, upgradeLvl, pbv);
        String leftBadge = badgeLeft;
        if (!leftBadge.isEmpty() || !rightBadge.isEmpty()) {
            cardLore.add(plain("────────────────────────", dividerCol, false));
            Component bar = Component.empty().decoration(TextDecoration.ITALIC, false);
            if (!leftBadge.isEmpty()) bar = bar.append(plain(leftBadge, accent, false));
            if (!leftBadge.isEmpty() && !rightBadge.isEmpty()) bar = bar.append(plain("   ·   ", dividerCol, false));
            if (!rightBadge.isEmpty()) bar = bar.append(plain(rightBadge, TextColor.color(0xE0C98A), false));
            cardLore.add(bar);
        }

        // 5. Preserve original item lore (abilities, gems, flavor text) below a subtle divider
        if (cfg.preserveLore() && !origLore.isEmpty()) {
            boolean hasNonBlank = false;
            for (Component l : origLore) {
                if (!PlainTextComponentSerializer.plainText().serialize(l).trim().isEmpty()) {
                    hasNonBlank = true;
                    break;
                }
            }
            if (hasNonBlank) {
                cardLore.add(plain("────────────────────────", dividerCol, false));
                cardLore.addAll(origLore);
            }
        }

        boolean isFilledMap = item.getType() != null && item.getType().getName() != null
                && "minecraft:filled_map".equalsIgnoreCase(item.getType().getName().toString());

        if (bedrock) {
            Component tag = Component.text(bedrockMarker, NamedTextColor.WHITE)
                    .decoration(TextDecoration.ITALIC, false)
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.OBFUSCATED, false);
            if (origName.isPresent() && !isFilledMap) {
                Component newName = Component.empty().style(origName.get().style()).append(tag).append(origName.get());
                if (custom.isPresent()) item.setComponent(ctCustom, newName);
                else item.setComponent(ctItem, newName);
            } else if (!cardLore.isEmpty()) {
                cardLore.set(0, cardLore.get(0).append(tag));
            } else {
                cardLore.add(Component.text(bedrockMarker + " ", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
            }
            item.setComponent(ctLore, new ItemLore(cardLore));
            item.setComponent(ComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            return true;
        } else {
            if (applyJavaStyle && cfg.style() != null && !cfg.style().isBlank()
                    && item.getComponent(ComponentTypes.TOOLTIP_STYLE).isEmpty()) {
                item.setComponent(ComponentTypes.TOOLTIP_STYLE, new ItemTooltipStyle(new ResourceLocation(cfg.style())));
            }
            if (!cardLore.isEmpty()) {
                item.setComponent(ctLore, new ItemLore(cardLore));
            }
            return true;
        }
    }

    private static List<StatReading> collectStats(NBTCompound root, NBTCompound pbv, List<String> configuredStats) {
        List<StatReading> out = new ArrayList<>(3);
        if (root == null) return out;
        if (configuredStats != null && !configuredStats.isEmpty()) {
            for (String rawKey : configuredStats) {
                if (out.size() >= 3) break;
                String k = rawKey.trim().toUpperCase(Locale.ROOT);
                StatMeta meta = KNOWN_STATS.get(k);
                String nbtKey = meta != null ? meta.nbtKey() : (k.startsWith("MMOITEMS_") ? k : "MMOITEMS_" + k);
                String label = meta != null ? meta.label() : prettyWord(k);
                String suffix = meta != null ? meta.suffix() : "";
                // Check per-item /kcore tooltip <key> <value> override in PDC first, then MMOItems NBT!
                String customStr = readStr(null, pbv, "kaizercore:tt_" + k.toLowerCase(Locale.ROOT), null);
                if (customStr != null && !customStr.isBlank()) {
                    out.add(new StatReading(customStr.trim() + (customStr.endsWith(suffix) ? "" : suffix), label));
                    continue;
                }
                Double val = readNum(root, pbv, nbtKey);
                if (val != null && Math.abs(val) > 1e-6) {
                    out.add(new StatReading(NUM_FMT.format(val) + suffix, label));
                }
            }
        }
        // Auto-fill up to 3 non-zero stats if none configured or fewer than 3 found
        if (out.isEmpty()) {
            for (StatMeta meta : KNOWN_STATS.values()) {
                if (out.size() >= 3) break;
                Double val = readNum(root, pbv, meta.nbtKey());
                if (val != null && Math.abs(val) > 1e-6) {
                    out.add(new StatReading(NUM_FMT.format(val) + meta.suffix(), meta.label()));
                }
            }
        }
        return out;
    }

    private static String applyPlaceholders(String tpl, String tier, String type, String id, int reqLvl, int upg, NBTCompound pbv) {
        if (tpl == null || tpl.isBlank()) return "";
        String s = tpl
                .replace("{tier}", prettyWord(tier))
                .replace("{type}", prettyWord(type))
                .replace("{id}", prettyWord(id))
                .replace("{req_level}", reqLvl > 0 ? String.valueOf(reqLvl) : "1")
                .replace("{upgrade}", upg > 0 ? ("+" + upg) : "");
        // Resolve any custom {key} tags written via /kcore tooltip <key> <value>
        if (pbv != null && s.contains("{")) {
            for (String tagKey : pbv.getTagNames()) {
                if (tagKey.startsWith("kaizercore:tt_")) {
                    String k = tagKey.substring("kaizercore:tt_".length());
                    String v = pbv.getStringTagValueOrNull(tagKey);
                    if (v != null) s = s.replace("{" + k + "}", v);
                }
            }
        }
        return s.replaceAll("\\s{2,}", " ").trim();
    }

    private static Component plain(String text, TextColor color, boolean bold) {
        Component c = Component.text(text, color).decoration(TextDecoration.ITALIC, false);
        return bold ? c.decoration(TextDecoration.BOLD, true) : c;
    }

    private static String padRight(String s, int width) {
        if (s.length() >= width) return s;
        return s + " ".repeat(width - s.length());
    }

    private static TextColor parseHexColor(String hex, TextColor fallback) {
        if (hex == null || hex.isBlank()) return fallback;
        String clean = hex.trim();
        if (!clean.startsWith("#")) clean = "#" + clean;
        TextColor c = TextColor.fromHexString(clean);
        return c != null ? c : fallback;
    }

    private static String prettyWord(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String[] parts = raw.trim().toLowerCase(Locale.ROOT).split("[_\\-]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static String readStr(NBTCompound root, NBTCompound pbv, String key, String altPbv) {
        if (root != null) {
            String v = root.getStringTagValueOrNull(key);
            if (v != null && !v.isBlank()) return v;
        }
        if (pbv != null) {
            String v = pbv.getStringTagValueOrNull(key);
            if (v != null && !v.isBlank()) return v;
            if (altPbv != null) {
                String v2 = pbv.getStringTagValueOrNull(altPbv);
                if (v2 != null && !v2.isBlank()) return v2;
            }
        }
        return null;
    }

    private static Double readNum(NBTCompound root, NBTCompound pbv, String key) {
        if (root != null) {
            NBTNumber n = root.getNumberTagOrNull(key);
            if (n != null) return n.getAsDouble();
        }
        if (pbv != null) {
            NBTNumber n = pbv.getNumberTagOrNull(key);
            if (n != null) return n.getAsDouble();
            NBTNumber n2 = pbv.getNumberTagOrNull("mmoitems:" + key.toLowerCase(Locale.ROOT));
            if (n2 != null) return n2.getAsDouble();
        }
        return null;
    }

    private static int readInt(NBTCompound root, NBTCompound pbv, String key, String altKey) {
        Double d = readNum(root, pbv, key);
        if (d == null && altKey != null) d = readNum(root, pbv, altKey);
        return d != null ? (int) Math.round(d) : 0;
    }
}
