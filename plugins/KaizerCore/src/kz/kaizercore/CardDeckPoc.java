package kz.kaizercore;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-RP interactive Card-Deck UI proof-of-concept using rotated elements, parent grouping,
 * box primitives, hover actions, and keyboard bindings (WASD / Space / Q / F / 1-6).
 */
final class CardDeckPoc {

    private record SkillDef(String name, String item, String line1, String line2, int dmg, double cd, int mana) {}

    private record TomeDef(String name, String item, int tier, String rarity, String hex, String bonus, String shortNote) {}

    private static final String[] CLASSES = {"WARRIOR", "MAGE", "ROGUE", "PALADIN", "RANGER"};
    private static final String[] CLASS_COLORS = {"#ef4444", "#38bdf8", "#a855f7", "#facc15", "#22c55e"};

    private static final SkillDef[][] SKILLS = {
            {
                    new SkillDef("LEAPING SLASH", "minecraft:iron_sword", "Leap forward and", "cleave nearby foes.", 140, 6.0, 20),
                    new SkillDef("HELLBLADE", "minecraft:blaze_powder", "Ignite a molten arc", "across all enemies.", 195, 9.0, 35),
                    new SkillDef("RAGE", "minecraft:crimson_fungus", "Enter frenzy for", "explosive strikes.", 165, 8.0, 25),
                    new SkillDef("FURIOUS SLASH", "minecraft:netherite_axe", "Sweep in a brutal", "wide crescent arc.", 180, 7.5, 30),
                    new SkillDef("FURIOUS STRIKE", "minecraft:diamond_sword", "Crush armor with", "a heavy strike.", 220, 10.0, 40)
            },
            {
                    new SkillDef("ARCANE BOLT", "minecraft:amethyst_shard", "Launch a piercing", "bolt of pure mana.", 135, 3.0, 15),
                    new SkillDef("METEOR SHOWER", "minecraft:fire_charge", "Call down blazing", "shards from above.", 260, 12.0, 55),
                    new SkillDef("FROST NOVA", "minecraft:blue_ice", "Freeze all targets", "in bitter frost.", 150, 7.0, 30),
                    new SkillDef("CHAIN SPARK", "minecraft:lightning_rod", "Shock enemies with", "arcing lightning.", 175, 6.5, 32),
                    new SkillDef("VOID PULSE", "minecraft:ender_pearl", "Pull and implode", "nearby enemies.", 210, 9.5, 45)
            },
            {
                    new SkillDef("SHADOW STEP", "minecraft:ender_eye", "Blink behind the", "targeted enemy.", 120, 5.0, 20),
                    new SkillDef("VENOM EDGE", "minecraft:spider_eye", "Coat blades in a", "corrosive toxin.", 160, 6.0, 25),
                    new SkillDef("FAN OF KNIVES", "minecraft:prismarine_shard", "Throw daggers in a", "broad steel cone.", 170, 5.5, 28),
                    new SkillDef("BACKSTAB", "minecraft:shears", "Strike weak points", "for critical dmg.", 235, 8.0, 35),
                    new SkillDef("SMOKE BOMB", "minecraft:gunpowder", "Vanish inside a", "blinding shroud.", 110, 10.0, 30)
            },
            {
                    new SkillDef("HOLY SMITE", "minecraft:golden_sword", "Strike foes with", "radiant light.", 155, 5.5, 22),
                    new SkillDef("AEGIS WARD", "minecraft:shield", "Raise a barrier", "absorbing damage.", 90, 9.0, 30),
                    new SkillDef("SANCTUARY", "minecraft:beacon", "Bless ground to", "heal your allies.", 110, 12.0, 45),
                    new SkillDef("JUDGMENT", "minecraft:golden_apple", "Mark enemy to take", "bonus damage.", 195, 8.5, 35),
                    new SkillDef("DAWNBREAKER", "minecraft:totem_of_undying", "Unleash a golden", "shockwave burst.", 240, 11.0, 50)
            },
            {
                    new SkillDef("POWER SHOT", "minecraft:bow", "Draw a piercing", "velocity arrow.", 150, 4.0, 18),
                    new SkillDef("HAIL OF ARROWS", "minecraft:arrow", "Rain arrows across", "the target zone.", 185, 8.0, 32),
                    new SkillDef("GALE DASH", "minecraft:feather", "Vault backward on", "swift wind gusts.", 105, 6.0, 20),
                    new SkillDef("SNARE TRAP", "minecraft:tripwire_hook", "Root enemies that", "step on the trap.", 130, 9.0, 25),
                    new SkillDef("PIERCING VOLLEY", "minecraft:crossbow", "Fire three heavy", "piercing bolts.", 225, 9.5, 42)
            }
    };

    private static final TomeDef[] TOMES = {
            new TomeDef("MIGHT", "minecraft:redstone", 1, "COMMON", "#9ca3af", "+12% DAMAGE", "DMG +12%"),
            new TomeDef("REACH", "minecraft:spyglass", 3, "RARE", "#38bdf8", "+10% AREA", "AREA +10%"),
            new TomeDef("HASTE", "minecraft:sugar", 2, "UNCOMMON", "#4ade80", "-12% COOLDOWN", "CD -12%"),
            new TomeDef("LINGER", "minecraft:clock", 3, "RARE", "#38bdf8", "+1.5s DURATION", "DUR +1.5s"),
            new TomeDef("LEECH", "minecraft:glistering_melon_slice", 4, "EPIC", "#c084fc", "+8% LIFESTEAL", "LEECH 8%"),
            new TomeDef("BLOODRAGE", "minecraft:crimson_fungus", 5, "LEGENDARY", "#fbbf24", "+25% CRIT DMG", "CRIT +25%"),
            new TomeDef("ZENITH", "minecraft:nether_star", 6, "MYTHIC", "#f43f5e", "+18% ALL STATS", "ALL +18%")
    };

    private static final String[] RARITY_NAMES = {"ALL", "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
    private static final String[] RARITY_COLORS = {"#e5e7eb", "#9ca3af", "#4ade80", "#38bdf8", "#c084fc", "#fbbf24", "#f43f5e"};

    private static final class State {
        int classIdx = 0;
        int skillIdx = 2; // start centered on middle skill
        int loadoutIdx = 0;
        int rarityFilter = 0; // 0 = show all, 1..6 = specific tier
        final int[][] ranks = new int[5][5];
        final String[][][] slotted = new String[5][5][3];
        boolean cleanHud = false;
        boolean windowed = false;
        int slideDir = 0;

        State() {
            for (int c = 0; c < 5; c++) {
                for (int s = 0; s < 5; s++) {
                    ranks[c][s] = 1;
                }
            }
        }
    }

    private final KaizerCorePlugin plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    CardDeckPoc(KaizerCorePlugin plugin) {
        this.plugin = plugin;
    }

    void open(Player p, boolean cleanHud, boolean windowed) {
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        st.cleanHud = cleanHud;
        st.windowed = windowed;
        st.slideDir = 0;
        resetHoverVars(p);
        MenuDef menu = buildMenu(st);
        plugin.open(p, menu, false);
    }

    void handleAction(Player p, String rawArg) {
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        String arg = rawArg == null ? "" : rawArg.trim();
        st.slideDir = 0;
        if (arg.startsWith("skill:")) {
            int delta = parseInt(arg.substring(6), 0);
            if (delta != 0) {
                st.skillIdx = Math.floorMod(st.skillIdx + delta, 5);
                st.slideDir = delta > 0 ? 1 : -1;
                Actions.playSound(p, "minecraft:ui.button.click;0.8;1.2");
            }
        } else if (arg.startsWith("selectskill:")) {
            int target = parseInt(arg.substring(12), st.skillIdx);
            if (target >= 0 && target < 5 && target != st.skillIdx) {
                st.slideDir = target > st.skillIdx ? 1 : -1;
                st.skillIdx = target;
                Actions.playSound(p, "minecraft:ui.button.click;0.8;1.2");
            }
        } else if (arg.startsWith("class:")) {
            String sub = arg.substring(6).trim();
            if ("prev".equalsIgnoreCase(sub)) st.classIdx = Math.floorMod(st.classIdx - 1, CLASSES.length);
            else if ("next".equalsIgnoreCase(sub)) st.classIdx = Math.floorMod(st.classIdx + 1, CLASSES.length);
            else st.classIdx = Math.floorMod(parseInt(sub, st.classIdx), CLASSES.length);
            Actions.playSound(p, "minecraft:block.note_block.pling;0.7;1.4");
        } else if (arg.startsWith("loadout:")) {
            String sub = arg.substring(8).trim();
            if ("cycle".equalsIgnoreCase(sub)) st.loadoutIdx = (st.loadoutIdx + 1) % 3;
            else st.loadoutIdx = Math.floorMod(parseInt(sub, st.loadoutIdx), 3);
            Actions.playSound(p, "minecraft:item.book.page_turn;0.9;1.1");
        } else if (arg.startsWith("filter:")) {
            int f = parseInt(arg.substring(7), 0);
            st.rarityFilter = (st.rarityFilter == f) ? 0 : Math.max(0, Math.min(6, f));
            Actions.playSound(p, "minecraft:ui.button.click;0.7;1.5");
        } else if ("rankup".equalsIgnoreCase(arg)) {
            int cur = st.ranks[st.classIdx][st.skillIdx];
            if (cur < 3) {
                st.ranks[st.classIdx][st.skillIdx] = cur + 1;
                Actions.playSound(p, "minecraft:entity.player.levelup;0.7;1.5");
            } else {
                Actions.playSound(p, "minecraft:entity.villager.no;0.7;1.0");
            }
        } else if (arg.startsWith("slot:")) {
            int tomeIdx = parseInt(arg.substring(5), -1);
            if (tomeIdx >= 0 && tomeIdx < TOMES.length) {
                int rank = st.ranks[st.classIdx][st.skillIdx];
                String[] slots = st.slotted[st.classIdx][st.skillIdx];
                String tomeName = TOMES[tomeIdx].name;
                int placed = -1;
                for (int i = 0; i < rank; i++) {
                    if (slots[i] == null) {
                        slots[i] = tomeName;
                        placed = i;
                        break;
                    }
                }
                if (placed < 0) {
                    // Replace last unlocked slot if all unlocked slots are filled
                    slots[rank - 1] = tomeName;
                }
                Actions.playSound(p, "minecraft:block.enchantment_table.use;0.7;1.3");
            }
        } else if ("reset".equalsIgnoreCase(arg)) {
            for (int s = 0; s < 5; s++) {
                st.ranks[st.classIdx][s] = 1;
                for (int k = 0; k < 3; k++) st.slotted[st.classIdx][s][k] = null;
            }
            Actions.playSound(p, "minecraft:entity.item.break;0.6;1.2");
        }

        resetHoverVars(p);
        MenuDef next = buildMenu(st);
        JavaSession session = plugin.java() != null ? plugin.java().session(p) : null;
        if (session != null && !session.closed) {
            if (st.slideDir != 0) session.switchTo(next);
            else session.refresh(next);
        } else {
            plugin.open(p, next, false);
        }
    }

    private void resetHoverVars(Player p) {
        plugin.setSessionVar(p.getUniqueId(), "hover_bonus", "&8Hover a tome below to preview");
        plugin.setSessionVar(p.getUniqueId(), "hover_hint", "&7A/D SKILL  ·  SPACE LOADOUT  ·  1-6 FILTER  ·  HOLD SNEAK EXIT");
    }

    private MenuDef buildMenu(State st) {
        StringBuilder y = new StringBuilder(8192);
        y.append("id: card_poc\n");
        y.append("title: \"Skill Deck\"\n");
        y.append("width: 480\n");
        y.append("height: 270\n");
        y.append("refresh-ticks: 0\n");
        y.append("fullscreen: ").append(!st.windowed).append('\n');
        y.append("fov-lock: true\n");
        y.append("hide-vanilla-hud: ").append(st.cleanHud).append('\n');
        y.append("backdrop: \"#070912\"\n");
        y.append("backdrop-alpha: 0.96\n");
        y.append("vars:\n");
        y.append("  hover_bonus: \"&8Hover a tome below to preview\"\n");
        y.append("  hover_hint: \"&7A/D SKILL  ·  SPACE LOADOUT  ·  1-6 FILTER  ·  HOLD SNEAK EXIT\"\n");
        y.append("keybinds:\n");
        y.append("  a: [\"cardpoc:skill:-1\"]\n");
        y.append("  d: [\"cardpoc:skill:1\"]\n");
        y.append("  space: [\"cardpoc:loadout:cycle\"]\n");
        y.append("  q: [\"cardpoc:class:prev\"]\n");
        y.append("  f: [\"cardpoc:class:next\"]\n");
        for (int i = 1; i <= 6; i++) {
            y.append("  \"").append(i).append("\": [\"cardpoc:filter:").append(i).append("\"]\n");
        }
        y.append("elements:\n");

        // 1. Top Bar: [Q] Classes [F]
        String clsColor = CLASS_COLORS[st.classIdx];
        appendButton(y, "btn_q", 110, 6, 20, 14, "&e[Q]", "#141926", "#334155", "#fbbf24", 0, 1.0, null,
                List.of("cardpoc:class:prev"), List.of(), List.of(), false, null);
        for (int c = 0; c < CLASSES.length; c++) {
            boolean active = (c == st.classIdx);
            int tx = 136 + c * 42;
            appendButton(y, "cls_" + c, tx, 6, 40, 14,
                    (active ? "&f&l" : "&7") + CLASSES[c],
                    active ? "#1f293d" : "#111622",
                    active ? CLASS_COLORS[c] : "#293245",
                    "#fbbf24", 0, active ? 1.0 : 0.72, null,
                    List.of("cardpoc:class:" + c), List.of(), List.of(), false, null);
        }
        appendButton(y, "btn_f", 350, 6, 20, 14, "&e[F]", "#141926", "#334155", "#fbbf24", 0, 1.0, null,
                List.of("cardpoc:class:next"), List.of(), List.of(), false, null);

        // Close button (top-right)
        appendButton(y, "btn_close", 434, 6, 38, 14, "&c✕ EXIT", "#231218", "#ef4444", "#fca5a5", 0, 1.0, null,
                List.of("close"), List.of(), List.of(), false, null);

        // 2. Top-Left Panel: LOADOUT [SPACE]
        appendBox(y, "panel_loadout", 8, 22, 74, 72, "#0d121d", "#263147", 0, 0.92, null);
        appendText(y, "lbl_loadout", 12, 26, 66, 10, "&f&lLOADOUT &8[SPC]", "#e2e8f0", 0.65, "left", 0, 1.0, null);
        String[] numerals = {"I", "II", "III"};
        for (int i = 0; i < 3; i++) {
            boolean cur = (i == st.loadoutIdx);
            appendButton(y, "lo_" + i, 12, 39 + i * 13, 66, 11,
                    (cur ? "&a&l▶ SET " : "&7  SET ") + numerals[i],
                    cur ? "#143326" : "#141a28",
                    cur ? "#22c55e" : "#2d3748",
                    "#4ade80", 0, 1.0, null,
                    List.of("cardpoc:loadout:" + i), List.of(), List.of(), false, null);
        }
        appendButton(y, "btn_reset", 12, 79, 66, 11, "&c↺ RESET", "#241318", "#7f1d1d", "#ef4444", 0, 1.0, null,
                List.of("cardpoc:reset"), List.of(), List.of(), false, null);

        // 3. Bottom-Left Panel: SHOW ONLY (Rarity filters 1-6)
        appendBox(y, "panel_filter", 8, 112, 74, 92, "#0d121d", "#263147", 0, 0.92, null);
        appendText(y, "lbl_filter", 12, 116, 66, 10, "&f&lSHOW ONLY", "#e2e8f0", 0.65, "left", 0, 1.0, null);
        for (int r = 1; r <= 6; r++) {
            boolean on = (st.rarityFilter == r);
            String mark = on ? "&a[x] " : "&8[ ] ";
            appendButton(y, "flt_" + r, 12, 128 + (r - 1) * 12, 66, 10,
                    mark + r + " " + RARITY_NAMES[r],
                    on ? "#192638" : "#111622",
                    on ? RARITY_COLORS[r] : "#242c3d",
                    RARITY_COLORS[r], 0, (st.rarityFilter == 0 || on) ? 1.0 : 0.62, null,
                    List.of("cardpoc:filter:" + r), List.of(), List.of(), false, null);
        }

        // 4. Center 5-Card Carousel (-2, -1, +2, +1, then 0 last so center draws on top!)
        int[] renderOrder = {-2, 2, -1, 1, 0};
        for (int offset : renderOrder) {
            int sIdx = Math.floorMod(st.skillIdx + offset, 5);
            SkillDef sk = SKILLS[st.classIdx][sIdx];
            int rank = st.ranks[st.classIdx][sIdx];
            String[] slots = st.slotted[st.classIdx][sIdx];
            boolean isCenter = (offset == 0);

            if (!isCenter) {
                int cw = Math.abs(offset) == 1 ? 66 : 56;
                int ch = Math.abs(offset) == 1 ? 104 : 88;
                int cxPos = switch (offset) {
                    case -2 -> 90;
                    case -1 -> 144;
                    case 1 -> 290;
                    default -> 352;
                };
                boolean inner = Math.abs(offset) == 1;
                int cyPos = inner ? 64 : 76;
                double rot = offset * 6.5;
                String fillCol = inner ? "#0d111c" : "#090c14";
                String brCol = rank >= 3 ? (inner ? "#85580a" : "#523606") : (inner ? "#2b3854" : "#1c2538");
                String titleCol = inner ? "#94a3b8" : "#64748b";
                String subCol = inner ? "#64748b" : "#475569";
                String cardId = "side_card_" + (offset + 2);
                appendButton(y, cardId, cxPos, cyPos, cw, ch, "",
                        fillCol, brCol, "#fbbf24",
                        rot, 1.0, null,
                        List.of("cardpoc:selectskill:" + sIdx),
                        List.of("set:hover_hint=&eCLICK TO FOCUS " + sk.name),
                        List.of("set:hover_hint=&7A/D SKILL  ·  SPACE LOADOUT  ·  1-6 FILTER  ·  HOLD SNEAK EXIT"),
                        true, null);
                appendText(y, cardId + "_t", cxPos + 3, cyPos + 5, cw - 6, 10,
                        sk.name, titleCol, 0.54, "center", 0, 1.0, cardId);
                appendItem(y, cardId + "_ic", cxPos + cw / 2 - 11, cyPos + 22, 22, 22, sk.item, cardId);
                appendText(y, cardId + "_rk", cxPos + 3, cyPos + ch - 24, cw - 6, 10,
                        "RANK " + numerals[rank - 1], subCol, 0.52, "center", 0, 1.0, cardId);
                int filled = countFilled(slots, rank);
                appendText(y, cardId + "_sl", cxPos + 3, cyPos + ch - 14, cw - 6, 10,
                        filled + " OF " + rank + " TOMES", subCol, 0.45, "center", 0, 1.0, cardId);
            } else {
                // Active center card (drawn last in carousel, larger, crisp border, live preview stats, 3 tome slots)
                int cxPos = 190, cyPos = 32, cw = 112, ch = 154;
                String borderCol = rank >= 3 ? "#f59e0b" : (rank == 2 ? "#38bdf8" : clsColor);
                String slideIntro = st.slideDir != 0
                        ? "{ length: 0.14, delay: 0, loop: false, pivot: [0.5, 0.5], tracks: { x: [[0, " + (st.slideDir * 24) + ", out], [0.14, 0, out]], scale: [[0, 94, out], [0.14, 100, out]] } }"
                        : null;
                appendBox(y, "center_card", cxPos, cyPos, cw, ch, "#121826", borderCol, 0, 0.97, slideIntro);
                appendText(y, "cc_title", cxPos + 6, cyPos + 6, cw - 12, 12, "&f&l" + sk.name, "#ffffff", 0.85, "center", 0, 1.0, "center_card");
                appendBox(y, "cc_ic_frame", cxPos + 10, cyPos + 24, 30, 30, "#1c2436", borderCol, 0, 0.95, "center_card");
                appendItem(y, "cc_ic", cxPos + 14, cyPos + 28, 22, 22, sk.item, "center_card");
                appendText(y, "cc_rank", cxPos + 45, cyPos + 24, 42, 11,
                        "&bRANK " + numerals[rank - 1], "#facc15", 0.72, "left", 0, 1.0, "center_card");
                if (rank < 3) {
                    appendButton(y, "cc_rankup", cxPos + 90, cyPos + 23, 14, 12, "&a&l+", "#143326", "#22c55e", "#86efac",
                            0, 1.0, "center_card", List.of("cardpoc:rankup"),
                            List.of("set:hover_hint=&aCLICK TO UPGRADE RANK & UNLOCK TOME SLOT"),
                            List.of("set:hover_hint=&7A/D SKILL  ·  SPACE LOADOUT  ·  1-6 FILTER  ·  HOLD SNEAK EXIT"),
                            false, null);
                }
                appendText(y, "cc_desc_1", cxPos + 45, cyPos + 36, 61, 8, sk.line1, "#cbd5e1", 0.44, "left", 0, 1.0, "center_card");
                appendText(y, "cc_desc_2", cxPos + 45, cyPos + 44, 61, 8, sk.line2, "#cbd5e1", 0.44, "left", 0, 1.0, "center_card");

                // Stat Box inside Center Card (includes live {hover_bonus} line)
                int multPct = computeBonusPct(slots, rank);
                int adjDmg = (int) Math.round(sk.dmg * (1.0 + multPct / 100.0));
                appendBox(y, "cc_stats_bg", cxPos + 8, cyPos + 60, cw - 16, 48, "#0b0f18", "#273248", 0, 0.95, "center_card");
                appendText(y, "cc_stat_1", cxPos + 12, cyPos + 63, cw - 24, 10, "&fDAMAGE: &a" + adjDmg, "#e2e8f0", 0.58, "left", 0, 1.0, "center_card");
                appendText(y, "cc_stat_2", cxPos + 12, cyPos + 74, cw - 24, 10, "&fCOOLDOWN: &b" + sk.cd + "s  &7MANA: &3" + sk.mana, "#cbd5e1", 0.52, "left", 0, 1.0, "center_card");
                appendText(y, "cc_stat_prev", cxPos + 12, cyPos + 90, cw - 24, 12, "{hover_bonus}", "#4ade80", 0.56, "left", 0, 1.0, "center_card");

                // 3 Tome Slots at bottom of Center Card
                for (int sl = 0; sl < 3; sl++) {
                    int sx = cxPos + 14 + sl * 30;
                    int sy = cyPos + 114;
                    boolean unlocked = sl < rank;
                    String tomeName = slots[sl];
                    String sBg = unlocked ? (tomeName != null ? "#1d283d" : "#151d2e") : "#10141f";
                    String sBr = unlocked ? (tomeName != null ? "#38bdf8" : "#475569") : "#78350f";
                    appendBox(y, "cc_slot_" + sl, sx, sy, 24, 24, sBg, sBr, 0, 1.0, "center_card");
                    if (!unlocked) {
                        appendText(y, "cc_slot_tx_" + sl, sx, sy + 7, 24, 10, "&6LOCK", "#f59e0b", 0.5, "center", 0, 1.0, "center_card");
                    } else if (tomeName != null) {
                        TomeDef td = findTome(tomeName);
                        if (td != null) appendItem(y, "cc_slot_ic_" + sl, sx + 4, sy + 4, 16, 16, td.item, "center_card");
                    } else {
                        appendText(y, "cc_slot_tx_" + sl, sx, sy + 7, 24, 10, "&7+", "#64748b", 0.7, "center", 0, 1.0, "center_card");
                    }
                }
            }
        }

        // 5. Bottom Curved Fan of Tomes (filtered by rarityFilter)
        List<Integer> visibleTomes = new ArrayList<>();
        for (int i = 0; i < TOMES.length; i++) {
            if (st.rarityFilter == 0 || TOMES[i].tier == st.rarityFilter) visibleTomes.add(i);
        }
        int nTomes = visibleTomes.size();
        if (nTomes > 0) {
            int spacing = 46;
            int totalW = (nTomes - 1) * spacing + 42;
            int startX = 246 - totalW / 2;
            double mid = (nTomes - 1) / 2.0;
            for (int vi = 0; vi < nTomes; vi++) {
                int tIdx = visibleTomes.get(vi);
                TomeDef tm = TOMES[tIdx];
                double rel = vi - mid;
                int tx = startX + vi * spacing;
                int arcDip = (int) Math.round(rel * rel * 1.6);
                int ty = 198 + arcDip;
                double rot = rel * 3.2;
                String id = "tome_" + tIdx;
                String hoverAnim = "{ length: 0.10, state: { y: -12, scale: 112, rot: " + String.format(java.util.Locale.ROOT, "%.2f", -rot) + " } }";
                appendButton(y, id, tx, ty, 42, 48, "",
                        "#131926", tm.hex, "#fde047", rot, 1.0, null,
                        List.of("cardpoc:slot:" + tIdx),
                        List.of("set:hover_bonus=&a" + tm.bonus + " &8(" + tm.rarity + ")",
                                "set:hover_hint=&eCLICK TO SLOT " + tm.name + " &7(" + tm.bonus + ")"),
                        List.of("set:hover_bonus=&8Hover a tome below to preview",
                                "set:hover_hint=&7A/D SKILL  ·  SPACE LOADOUT  ·  1-6 FILTER  ·  HOLD SNEAK EXIT"),
                        false, hoverAnim);
                appendText(y, id + "_nm", tx + 2, ty + 3, 38, 9, "&f&l" + tm.name, "#ffffff", 0.50, "center", 0, 1.0, id);
                appendItem(y, id + "_ic", tx + 13, ty + 14, 16, 16, tm.item, id);
                appendText(y, id + "_stat", tx + 2, ty + 32, 38, 8, "&a" + tm.shortNote, "#86efac", 0.44, "center", 0, 1.0, id);
                appendText(y, id + "_rar", tx + 2, ty + 40, 38, 7, tm.rarity, tm.hex, 0.38, "center", 0, 1.0, id);
            }
        } else {
            appendText(y, "tome_empty", 150, 214, 190, 16, "&7No tomes match this rarity filter — press &f" + st.rarityFilter + " &7to clear", "#94a3b8", 0.65, "center", 0, 1.0, null);
        }

        // 6. Bottom Hint Bar
        appendBox(y, "hint_bg", 88, 254, 384, 13, "#0b0e17", "#1e293b", 0, 0.85, null);
        appendText(y, "hint_tx", 92, 255, 376, 11, "{hover_hint}", "#e2e8f0", 0.55, "center", 0, 1.0, null);

        try {
            MenuDef def = MenuDef.fromYaml(y.toString(), "card_poc");
            def.studio = plugin.studio() != null ? plugin.studio() : new MenuDef.Studio(new YamlConfiguration());
            return def;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build CardDeckPoc menu", ex);
        }
    }

    private static int countFilled(String[] slots, int rank) {
        int n = 0;
        for (int i = 0; i < rank && i < slots.length; i++) if (slots[i] != null) n++;
        return n;
    }

    private static int computeBonusPct(String[] slots, int rank) {
        int pct = (rank - 1) * 15;
        for (int i = 0; i < rank && i < slots.length; i++) {
            if ("MIGHT".equals(slots[i])) pct += 12;
            else if ("ZENITH".equals(slots[i])) pct += 18;
            else if (slots[i] != null) pct += 5;
        }
        return pct;
    }

    private static TomeDef findTome(String name) {
        for (TomeDef t : TOMES) if (t.name.equals(name)) return t;
        return null;
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static void appendBox(StringBuilder y, String id, int x, int yPos, int w, int h,
                                  String bg, String border, double rot, double op, String parentOrIntro) {
        y.append("  - id: ").append(id).append('\n');
        y.append("    type: image\n");
        y.append("    x: ").append(x).append('\n');
        y.append("    y: ").append(yPos).append('\n');
        y.append("    w: ").append(w).append('\n');
        y.append("    h: ").append(h).append('\n');
        y.append("    box-bg: \"").append(bg).append("\"\n");
        y.append("    box-bg-alpha: 0.94\n");
        if (border != null && !border.isEmpty()) {
            y.append("    box-border: \"").append(border).append("\"\n");
            y.append("    box-border-width: 1.5\n");
        }
        if (Math.abs(rot) > 1e-4) y.append("    rotation: ").append(String.format(java.util.Locale.ROOT, "%.2f", rot)).append('\n');
        if (op < 0.999) y.append("    opacity: ").append(String.format(java.util.Locale.ROOT, "%.2f", op)).append('\n');
        if (parentOrIntro != null) {
            if (parentOrIntro.startsWith("{")) {
                y.append("    motion:\n      intro: ").append(parentOrIntro).append('\n');
            } else {
                y.append("    parent: ").append(parentOrIntro).append('\n');
            }
        }
    }

    private static void appendButton(StringBuilder y, String id, int x, int yPos, int w, int h,
                                     String label, String bg, String border, String hoverBorder,
                                     double rot, double op, String parent,
                                     List<String> actions, List<String> hoverActions, List<String> unhoverActions,
                                     boolean subtleHover, String customHoverYaml) {
        y.append("  - id: ").append(id).append('\n');
        y.append("    type: button\n");
        y.append("    x: ").append(x).append('\n');
        y.append("    y: ").append(yPos).append('\n');
        y.append("    w: ").append(w).append('\n');
        y.append("    h: ").append(h).append('\n');
        if (label != null && !label.isEmpty()) {
            y.append("    label: \"").append(esc(label)).append("\"\n");
            y.append("    label-scale: 0.56\n");
        }
        y.append("    box-bg: \"").append(bg).append("\"\n");
        y.append("    box-bg-alpha: 0.94\n");
        y.append("    box-border: \"").append(border).append("\"\n");
        if (hoverBorder != null && !hoverBorder.isEmpty()) y.append("    hover-border: \"").append(hoverBorder).append("\"\n");
        y.append("    box-border-width: 1.4\n");
        if (Math.abs(rot) > 1e-4) y.append("    rotation: ").append(String.format(java.util.Locale.ROOT, "%.2f", rot)).append('\n');
        if (op < 0.999) y.append("    opacity: ").append(String.format(java.util.Locale.ROOT, "%.2f", op)).append('\n');
        if (parent != null && !parent.isEmpty()) y.append("    parent: ").append(parent).append('\n');
        if (!actions.isEmpty()) {
            y.append("    actions:\n");
            for (String a : actions) y.append("      - \"").append(esc(a)).append("\"\n");
        }
        if (!hoverActions.isEmpty()) {
            y.append("    hover-actions:\n");
            for (String a : hoverActions) y.append("      - \"").append(esc(a)).append("\"\n");
        }
        if (!unhoverActions.isEmpty()) {
            y.append("    unhover-actions:\n");
            for (String a : unhoverActions) y.append("      - \"").append(esc(a)).append("\"\n");
        }
        if (customHoverYaml != null) {
            y.append("    motion:\n      hover: ").append(customHoverYaml).append('\n');
        } else if (subtleHover) {
            y.append("    motion:\n      hover: { length: 0.10, state: { scale: 105 } }\n");
        } else {
            y.append("    motion:\n      hover: { length: 0.08, state: { scale: 104 } }\n");
        }
    }

    private static void appendText(StringBuilder y, String id, int x, int yPos, int w, int h,
                                   String text, String color, double scale, String align,
                                   double rot, double op, String parent) {
        y.append("  - id: ").append(id).append('\n');
        y.append("    type: text\n");
        y.append("    x: ").append(x).append('\n');
        y.append("    y: ").append(yPos).append('\n');
        y.append("    w: ").append(w).append('\n');
        y.append("    h: ").append(h).append('\n');
        y.append("    text: \"").append(esc(text)).append("\"\n");
        y.append("    color: \"").append(color).append("\"\n");
        y.append("    scale: ").append(String.format(java.util.Locale.ROOT, "%.2f", scale)).append('\n');
        y.append("    align: ").append(align).append('\n');
        y.append("    shadow: true\n");
        if (Math.abs(rot) > 1e-4) y.append("    rotation: ").append(String.format(java.util.Locale.ROOT, "%.2f", rot)).append('\n');
        if (op < 0.999) y.append("    opacity: ").append(String.format(java.util.Locale.ROOT, "%.2f", op)).append('\n');
        if (parent != null && !parent.isEmpty()) y.append("    parent: ").append(parent).append('\n');
    }

    private static void appendItem(StringBuilder y, String id, int x, int yPos, int w, int h, String item, String parent) {
        y.append("  - id: ").append(id).append('\n');
        y.append("    type: item\n");
        y.append("    x: ").append(x).append('\n');
        y.append("    y: ").append(yPos).append('\n');
        y.append("    w: ").append(w).append('\n');
        y.append("    h: ").append(h).append('\n');
        y.append("    item: \"").append(item).append("\"\n");
        y.append("    look: flat\n");
        if (parent != null && !parent.isEmpty()) y.append("    parent: ").append(parent).append('\n');
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
