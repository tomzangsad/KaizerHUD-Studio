/* ========================================
   KaizerHUD Studio - Tooltip Studio: data and layout
   Templates, block defaults, placeholders, RPG items, text widths and the size of a card. Nothing here touches the
   page, so the MCP server runs this same file (mcp-server/tt_bridge.mjs) and edits tooltips the way the app does.
   ======================================== */
(function (root) {
    'use strict';

    const deepClone = (v) => JSON.parse(JSON.stringify(v));

    const MC_COLORS = {
        '0': '#000000', '1': '#0000AA', '2': '#00AA00', '3': '#00AAAA', '4': '#AA0000', '5': '#AA00AA',
        '6': '#FFAA00', '7': '#AAAAAA', '8': '#555555', '9': '#5555FF', a: '#55FF55', b: '#55FFFF',
        c: '#FF5555', d: '#FF55FF', e: '#FFFF55', f: '#FFFFFF',
    };

    /* ══════════ 1-Bit Authentic Minecraft 8-Row Pixel Bitmap Font (Zero Blur, Exact Shared Baseline!) ══════════
       Every glyph is an array of 8 rows (rows 0..6 = 7px cap height sharing baseline row 6; row 7 = descenders g/j/p/q/y).
       Capitals A-Z, digits 0-9, and lowercase a-z all rest on the EXACT same baseline row 6 just like vanilla ascii.png! */
    const PIXEL_FONT = {
        ' ': ['...','...','...','...','...','...','...','...'],
        '!': ['#','#','#','#','#','.','#','.'],
        '"': ['#.#','#.#','#.#','...','...','...','...','...'],
        '#': ['.....','.#.#.','#####','.#.#.','#####','.#.#.','.....','.....'],
        '$': ['..#..','.####','#.#..','.###.','..#.#','####.','..#..','.....'],
        '%': ['##..#','##.#.','..#..','.#...','#.##.','..##.','.....','.....'],
        '&': ['.##..','#..#.','#..#.','.##..','#.#.#','#..#.','.###.','.....'],
        "'": ['#','#','.','.','.','.','.','.'],
        '(': ['..#','.#.','#..','#..','#..','.#.','..#','...'],
        ')': ['#..','.#.','..#','..#','..#','.#.','#..','...'],
        '*': ['.....','..#..','#.#.#','.###.','#.#.#','..#..','.....','.....'],
        '+': ['.....','..#..','..#..','#####','..#..','..#..','.....','.....'],
        ',': ['..','..','..','..','..','.#','.#','#.'],
        '-': ['.....','.....','.....','#####','.....','.....','.....','.....'],
        '.': ['.','.','.','.','.','.','#','.'],
        '/': ['....#','...#.','...#.','..#..','.#...','.#...','#....','.....'],
        '0': ['.###.','#...#','#..##','#.#.#','##..#','#...#','.###.','.....'],
        '1': ['.#.','##.','.#.','.#.','.#.','.#.','###','...'],
        '2': ['.###.','#...#','....#','..##.','.#...','#....','#####','.....'],
        '3': ['.###.','#...#','....#','..##.','....#','#...#','.###.','.....'],
        '4': ['...#.','..##.','.#.#.','#..#.','#####','...#.','...#.','.....'],
        '5': ['#####','#....','####.','....#','....#','#...#','.###.','.....'],
        '6': ['.###.','#....','####.','#...#','#...#','#...#','.###.','.....'],
        '7': ['#####','....#','...#.','..#..','.#...','.#...','.#...','.....'],
        '8': ['.###.','#...#','#...#','.###.','#...#','#...#','.###.','.....'],
        '9': ['.###.','#...#','#...#','.####','....#','#...#','.###.','.....'],
        ':': ['.','.','#','.','.','.','#','.'],
        ';': ['..','..','.#','..','..','.#','.#','#.'],
        '<': ['...#.','..#..','.#...','#....','.#...','..#..','...#.','.....'],
        '=': ['.....','.....','#####','.....','#####','.....','.....','.....'],
        '>': ['#....','.#...','..#..','...#.','..#..','.#...','#....','.....'],
        '?': ['.###.','#...#','....#','..##.','..#..','.....','..#..','.....'],
        '@': ['.###.','#...#','#.###','#.#.#','#.###','#....','.####','.....'],
        'A': ['.###.','#...#','#...#','#####','#...#','#...#','#...#','.....'],
        'B': ['####.','#...#','#...#','####.','#...#','#...#','####.','.....'],
        'C': ['.###.','#...#','#....','#....','#....','#...#','.###.','.....'],
        'D': ['####.','#...#','#...#','#...#','#...#','#...#','####.','.....'],
        'E': ['#####','#....','#....','####.','#....','#....','#####','.....'],
        'F': ['#####','#....','#....','####.','#....','#....','#....','.....'],
        'G': ['.###.','#...#','#....','#..##','#...#','#...#','.###.','.....'],
        'H': ['#...#','#...#','#...#','#####','#...#','#...#','#...#','.....'],
        'I': ['###','.#.','.#.','.#.','.#.','.#.','###','...'],
        'J': ['..###','...#.','...#.','...#.','...#.','#..#.','.###.','.....'],
        'K': ['#...#','#..#.','#.#..','##...','#.#..','#..#.','#...#','.....'],
        'L': ['#....','#....','#....','#....','#....','#....','#####','.....'],
        'M': ['#...#','##.##','#.#.#','#...#','#...#','#...#','#...#','.....'],
        'N': ['#...#','##..#','#.#.#','#..##','#...#','#...#','#...#','.....'],
        'O': ['.###.','#...#','#...#','#...#','#...#','#...#','.###.','.....'],
        'P': ['####.','#...#','#...#','####.','#....','#....','#....','.....'],
        'Q': ['.###.','#...#','#...#','#...#','#.#.#','#..#.','.##.#','.....'],
        'R': ['####.','#...#','#...#','####.','#.#..','#..#.','#...#','.....'],
        'S': ['.####','#....','#....','.###.','....#','....#','####.','.....'],
        'T': ['#####','..#..','..#..','..#..','..#..','..#..','..#..','.....'],
        'U': ['#...#','#...#','#...#','#...#','#...#','#...#','.###.','.....'],
        'V': ['#...#','#...#','#...#','#...#','#...#','.#.#.','..#..','.....'],
        'W': ['#...#','#...#','#...#','#...#','#.#.#','##.##','#...#','.....'],
        'X': ['#...#','#...#','.#.#.','..#..','.#.#.','#...#','#...#','.....'],
        'Y': ['#...#','#...#','.#.#.','..#..','..#..','..#..','..#..','.....'],
        'Z': ['#####','....#','...#.','..#..','.#...','#....','#####','.....'],
        '[': ['###','#..','#..','#..','#..','#..','###','...'],
        '\\': ['#....','.#...','.#...','..#..','...#.','...#.','....#','.....'],
        ']': ['###','..#','..#','..#','..#','..#','###','...'],
        '^': ['..#..','.#.#.','#...#','.....','.....','.....','.....','.....'],
        '_': ['.....','.....','.....','.....','.....','.....','#####','.....'],
        'a': ['.....','.....','.###.','....#','.####','#...#','.####','.....'],
        'b': ['#....','#....','####.','#...#','#...#','#...#','####.','.....'],
        'c': ['.....','.....','.###.','#....','#....','#...#','.###.','.....'],
        'd': ['....#','....#','.####','#...#','#...#','#...#','.####','.....'],
        'e': ['.....','.....','.###.','#...#','#####','#....','.###.','.....'],
        'f': ['..##.','.#...','####.','.#...','.#...','.#...','.#...','.....'],
        'g': ['.....','.....','.####','#...#','#...#','.####','....#','.###.'],
        'h': ['#....','#....','####.','#...#','#...#','#...#','#...#','.....'],
        'i': ['#','.','#','#','#','#','#','.'],
        'j': ['..#','...','..#','..#','..#','..#','#.#','.#.'],
        'k': ['#...','#...','#..#','#.#.','##..','#.#.','#..#','....'],
        'l': ['##','.#','.#','.#','.#','.#','.#','..'],
        'm': ['.....','.....','##.#.','#.#.#','#.#.#','#.#.#','#.#.#','.....'],
        'n': ['.....','.....','####.','#...#','#...#','#...#','#...#','.....'],
        'o': ['.....','.....','.###.','#...#','#...#','#...#','.###.','.....'],
        'p': ['.....','.....','####.','#...#','#...#','####.','#....','#....'],
        'q': ['.....','.....','.####','#...#','#...#','.####','....#','....#'],
        'r': ['....','....','#.##','##..','#...','#...','#...','....'],
        's': ['.....','.....','.####','#....','.###.','....#','####.','.....'],
        't': ['.#..','.#..','####','.#..','.#..','.#..','..##','....'],
        'u': ['.....','.....','#...#','#...#','#...#','#...#','.####','.....'],
        'v': ['.....','.....','#...#','#...#','#...#','.#.#.','..#..','.....'],
        'w': ['.....','.....','#...#','#...#','#.#.#','#.#.#','.#.#.','.....'],
        'x': ['.....','.....','#...#','.#.#.','..#..','.#.#.','#...#','.....'],
        'y': ['.....','.....','#...#','#...#','#...#','.####','....#','.###.'],
        'z': ['.....','.....','#####','...#.','..#..','.#...','#####','.....'],
        '{': ['..#','.#.','.#.','#..','.#.','.#.','..#','...'],
        '|': ['#','#','#','#','#','#','#','.'],
        '}': ['#..','.#.','.#.','..#','.#.','.#.','#..','...'],
        '~': ['.....','.#.#.','#.#.#','.....','.....','.....','.....','.....'],
        '·': ['..','..','..','.#','..','..','..','..'],
        '•': ['....','....','.##.','####','####','.##.','....','....'],
        '★': ['..#..','..#..','#####','.###.','.#.#.','#...#','.....','.....'],
        '☆': ['..#..','.#.#.','##.##','.#.#.','.#.#.','#...#','.....','.....'],
        '◆': ['..#..','.#.#.','#####','.#.#.','..#..','.....','.....','.....'],
        '—': ['.....','.....','.....','#####','.....','.....','.....','.....'],
    };

    const PANEL_PRESETS = [
        { id: 'none',          name: 'Classic Color Frame', border: 4 },
        { id: 'ore_dark',      name: 'OreUI Slate Bevel',   border: 5 },
        { id: 'gold_ornate',   name: 'Ornate Gold Corners', border: 6 },
        { id: 'parchment',     name: 'Medieval Parchment',  border: 6 },
        { id: 'cyber_neon',    name: 'Cyber Neon Tech',     border: 6 },
        { id: 'frost_crystal', name: 'Frost Crystal Edge',  border: 6 },
        { id: 'crimson_rivet', name: 'Crimson Iron Rivets', border: 6 },
        { id: 'emerald_vine',  name: 'Emerald Grove Trim',  border: 6 },
        { id: 'obsidian_rune', name: 'Obsidian Rune Frame', border: 6 },
        { id: 'tavern_wood',   name: 'Tavern Oak Frame',    border: 6 },
    ];

    const THEMES = [
        { id: 'mythic',    name: 'Mythic Gold',    bg: '#14101c', rim: '#3e2f54', accent: '#ffaa22', text: '#ffffff', label: '#a8a8b8', card: '#1b1526', frame: 'band' },
        { id: 'baker',     name: 'Baker Warm',     bg: '#23160d', rim: '#6b4728', accent: '#f0b65c', text: '#f6eadb', label: '#c9ac87', card: '#2e1d11', frame: 'band' },
        { id: 'crimson',   name: 'Crimson Raid',   bg: '#1a0d12', rim: '#6b2638', accent: '#ff4d63', text: '#ffffff', label: '#c9a0aa', card: '#241219', frame: 'band' },
        { id: 'frost',     name: 'Frost Relic',    bg: '#0d1722', rim: '#2b5575', accent: '#55e8ff', text: '#eefaff', label: '#97bed1', card: '#132233', frame: 'rim' },
        { id: 'emerald',   name: 'Emerald Grove',  bg: '#0d1b15', rim: '#266146', accent: '#4ef095', text: '#f0fff6', label: '#96c9ad', card: '#13261d', frame: 'band' },
        { id: 'void',      name: 'Void Artifact',  bg: '#150d22', rim: '#58308c', accent: '#c97dff', text: '#f7f0ff', label: '#b49ed1', card: '#1f1333', frame: 'rim' },
        { id: 'minecraft', name: 'Vanilla Purple', bg: '#100010', rim: '#5000ff', accent: '#ffaa00', text: '#ffffff', label: '#aaaaaa', card: '#1a0624', frame: 'minecraft' },
    ];

    const TEMPLATES = [
        { key: 'blank',              cat: 'freeform',   tag: 'FREE',     icon: '+',  name: 'Blank Freeform Canvas',   desc: 'Empty canvas sized for dragging any blocks, images & boxes freely' },
        { key: 'freeform_hero',      cat: 'freeform',   tag: 'FREEFORM', icon: '⚔',  name: 'Hero Showcase (XY)',      desc: '48px pedestal showcase, floating tier pills & 3 stat cards placed freely' },
        { key: 'freeform_cyber',     cat: 'freeform',   tag: 'LIVE XY',  icon: '◈',  name: 'Cyber HUD Relic (XY)',    desc: 'Neon sci-fi freeform HUD with live Ping, HP, Level & World telemetry' },
        { key: 'freeform_bounty',    cat: 'freeform',   tag: 'FREEFORM', icon: '☠',  name: 'Wanted Bounty Poster',    desc: 'Parchment poster with 2× WANTED header, portrait medallion & side boxes' },
        { key: 'mmo_live',           cat: 'mmo',        tag: 'MMO YAML', icon: '★',  name: 'MMOItems Legendary Blade', desc: 'Full SWORD:SOLARIS_EDGE with live stats, ability, lore & exportable YAML' },
        { key: 'mmo_godslayer_full', cat: 'mmo',        tag: 'MMO TALL', icon: '👑', name: 'MMOItems Godslayer Codex', desc: 'Tall ultra-detailed card: 2 stat rows, gems, 2 skill cards, set, lore & YAML' },
        { key: 'mmo_freeform_mythic',cat: 'mmo',        tag: 'MMO XY',   icon: '⚔',  name: 'MMOItems Mythical Relic (XY)', desc: 'Freeform XY 48px showcase with live MMO stats, MYTHICAL tier, Arcane Rift & YAML' },
        { key: 'mmo_assassin_dagger',cat: 'mmo',        tag: 'MMO YAML', icon: '🗡', name: 'MMOItems Assassin Dagger', desc: 'DAGGER:SHADOWFANG — Icon-Right, Crit, Move Speed, Lifesteal & Shadow Veil' },
        { key: 'mmo_ranger_bow',     cat: 'mmo',        tag: 'MMO YAML', icon: '🏹', name: 'MMOItems Ranger Bow',      desc: 'BOW:STORMWEAVER_BOW — Emerald frame, centered stats, gems & Lightning Beam' },
        { key: 'mmo_berserker_axe',  cat: 'mmo',        tag: 'MMO YAML', icon: '🪓', name: 'MMOItems Berserker Axe',   desc: 'AXE:DOOMBRINGER_AXE — Top-Center 2× boss title, Lifesteal, Earthquake & Soulbound' },
        { key: 'mmo_arcane_staff',   cat: 'mmo',        tag: 'MMO YAML', icon: '✦',  name: 'MMOItems Arcane Staff',   desc: 'STAFF:ASTRAL_SCEPTER — Top-Center icon, Magic Dmg, Max Mana, CDR & Arcane Rift' },
        { key: 'mmo_armor_set',      cat: 'mmo',        tag: 'MMO YAML', icon: '❄',  name: 'MMOItems Raid Armor (Set)',desc: 'ARMOR:VALKYRIE_CHESTPLATE — Defense, HP, Armor, Item Set, Frozen Aura & Durability' },
        { key: 'mmo_paladin_shield', cat: 'mmo',        tag: 'MMO YAML', icon: '🛡',  name: 'MMOItems Tank Bastion',   desc: 'SHIELD:AEGIS_BASTION — 4-column stats (DEF/HP/ARM/KB), durability & Human Shield' },
        { key: 'mmo_ring_accessory', cat: 'mmo',        tag: 'MMO YAML', icon: '💍', name: 'MMOItems Ring Accessory',  desc: 'ACCESSORY:RING_OF_ETERNITY — Skill Dmg, CDR, Mana, Speed & Magical Shield' },
        { key: 'mmo_mining_tool',    cat: 'mmo',        tag: 'MMO YAML', icon: '⛏', name: 'MMOItems Relic Pickaxe',   desc: 'TOOL:TITAN_PICKAXE — OreUI frame, Upgrade Level, Durability & Shockwave skill' },
        { key: 'mmo_consumable_scroll',cat:'mmo',       tag: 'MMO YAML', icon: '📜', name: 'MMOItems Dungeon Scroll',  desc: 'CONSUMABLE:SCROLL_OF_REBIRTH — Parchment frame, Top-Center icon & Grand Heal' },
        { key: 'papi_mmocore_hero',  cat: 'papi',       tag: 'MMOCORE',  icon: '⚔',  name: 'MMOCore Character Sheet',  desc: 'Live Class, Level %, Health, Mana, Stamina, Skill/Attr Points & Guild' },
        { key: 'papi_full_dossier',  cat: 'papi',       tag: 'LIVE TALL',icon: '📋', name: 'Live RPG Full Dossier',    desc: 'Tall all-in-one live PAPI card: MMOCore, MythicLib, Economy, Guild, Lands & PvP' },
        { key: 'papi_mmocore_guild', cat: 'papi',       tag: 'MMOCORE',  icon: '🏰', name: 'MMOCore Guild & Quest',    desc: 'Live Guild Tag/Name, Online Members, Party Count & Active Quest Tracker' },
        { key: 'papi_mmocore_prof',  cat: 'papi',       tag: 'MMOCORE XY',icon:'⚒', name: 'MMOCore Professions (XY)', desc: 'Freeform XY live Mining, Fishing, Alchemy, Smithing & Bound Skill Slots' },
        { key: 'papi_mythiclib',     cat: 'papi',       tag: 'MYTHICLIB',icon: '🔥', name: 'MythicLib Combat Stats',   desc: 'Live Attack Dmg, Crit %, Defense, Damage Reduction, Mana & Combat state' },
        { key: 'papi_auraskills',    cat: 'papi',       tag: 'AURASKILLS',icon:'🌿', name: 'AuraSkills Power Card',    desc: 'Live Power Level, Rank, Fighting/Mining/Farming/Archery, HP, Mana & Mult' },
        { key: 'papi_economy_vip',   cat: 'papi',       tag: 'ECONOMY',  icon: '💰', name: 'VIP Rank & Multi-Wallet',  desc: 'Live LuckPerms Rank, Vault Money, PlayerPoints, CoinsEngine Gems & Baltop' },
        { key: 'papi_lands_kingdom', cat: 'papi',       tag: 'LANDS',    icon: '🗺', name: 'Lands / Kingdom Claim',    desc: 'Live Land Name, Role, Level, Chunks, Bank Balance, Nation & War State' },
        { key: 'papi_pvp_voter',     cat: 'papi',       tag: 'PVP / VOTE',icon:'🏆', name: 'PvP Stats & Vote Streak',  desc: 'Live Player Kills, Deaths, Mob Kills, Playtime Hours & VotingPlugin Streak' },
        { key: 'live_player_badge',  cat: 'papi',       tag: 'LIVE PAPI',icon: '⚡', name: 'Live Player Profile',     desc: 'Real-time 1s PlaceholderAPI card: Name, Ping, HP, XP, Vault Money & World' },
        { key: 'mythic_sword',       cat: 'rpg',        tag: 'RPG',      icon: '⚔',  name: 'Starfall Greatsword',     desc: 'Classic Mythic weapon — Ornate Gold frame, 3 Big Stats, Raid Banner & Skill' },
        { key: 'frost_armor',        cat: 'rpg',        tag: 'ARMOR',    icon: '❄',  name: 'Glacier Crown (Set)',     desc: 'Frost Crystal frame, Sparkle FX, Defense stats, Ice Runes & Set Bonus' },
        { key: 'crimson_boss_axe',   cat: 'rpg',        tag: 'BOSS',     icon: '🔥', name: 'Bloodmoon Greataxe',      desc: 'Crimson Rivets frame, Centered 2× Title, Flicker FX & Berserk Rage card' },
        { key: 'emerald_bow',        cat: 'rpg',        tag: 'RANGER',   icon: '🏹', name: 'Sylvan Windbow',          desc: 'Emerald Grove frame, Icon-Right header, centered stats & Gale Volley' },
        { key: 'daily_quest',        cat: 'quest',      tag: 'QUEST',    icon: '🍞', name: "Baker's Daily Quest",     desc: 'Tavern Oak frame, quote, segmented progress bar, reward card & reset band' },
        { key: 'shop_crate',         cat: 'quest',      tag: 'SHOP',     icon: '✦',  name: 'Void Crate Key (Gacha)',  desc: 'Obsidian Rune frame, Rainbow Orb FX, drop rate, pity bar & season tag' },
        { key: 'alchemy_potion',     cat: 'consumable', tag: 'POTION',   icon: '🧪', name: 'Elixir of Phoenix',       desc: 'Parchment alchemy vial — Top-Center icon, effect potency & cooldown band' },
        { key: 'pet_companion',      cat: 'consumable', tag: 'PET',      icon: '🐾', name: 'Ember Dragon Pet',        desc: 'Companion card with Pet XP bar, 3 centered buff stats & live owner tag' },
    ];

    const BLOCK_CATALOG = [
        { type: 'header',    icon: 'H', name: 'Header',              desc: 'Item icon with FX, title, subtitle & star rating' },
        { type: 'big_stats', icon: '#', name: 'Big Stats',           desc: '1 to 4 RPG numbers over labels side by side' },
        { type: 'text',      icon: 'T', name: 'Words / Lore',        desc: 'Wrapped text (1× or 2×) with colors & {vars}' },
        { type: 'image',     icon: '✦', name: 'Custom Image / Icon', desc: 'Free-draggable item, custom asset, Pixel Studio or PNG' },
        { type: 'box',       icon: '▢', name: 'Custom Box / Panel',  desc: 'Free-draggable colored panel, badge or 9-slice frame' },
        { type: 'bar',       icon: '▰', name: 'Progress Bar',        desc: 'Segmented progress bar with value / max readout' },
        { type: 'card',      icon: '▣', name: 'Ability Card',        desc: 'Highlighted sub-card with icon, title, CD & text' },
        { type: 'banner',    icon: '▭', name: 'Banner',              desc: 'Tinted bar with left & right labels' },
        { type: 'stats',     icon: '≡', name: 'Key-Value Row',       desc: 'Left label and right-aligned value on one row' },
        { type: 'gems',      icon: '◆', name: 'Gem Sockets',         desc: 'Row of colored gem / rune sockets' },
        { type: 'divider',   icon: '—', name: 'Divider',             desc: 'Clean horizontal separator line' },
        { type: 'spacer',    icon: '↕', name: 'Space',               desc: 'Empty vertical breathing room' },
    ];

    const FX_OPTIONS = [
        { id: 'none', label: 'Still' }, { id: 'shimmer', label: 'Shimmer' }, { id: 'pulse', label: 'Pulse' },
        { id: 'sparkle', label: 'Sparkle' }, { id: 'hue', label: 'Rainbow' }, { id: 'flicker', label: 'Flicker' },
    ];

    const ICON_PRESETS = ['sword', 'orb', 'flame', 'bolt', 'frost', 'shield', 'skull', 'heart', 'star', 'hammer', 'wing', 'pickaxe', 'hourglass', 'helm', 'staff', 'bow', 'potion', 'coin', 'bread', 'scroll'];

    const QUICK_PRESET_GROUPS = [
        {
            group: 'PlaceholderAPI (Live)',
            items: [
                { label: '%player_name% (Player)', source: '%player_name%', preview: 'Steve' },
                { label: '%player_ping% (Ping)', source: '%player_ping%', preview: '24' },
                { label: '%player_level% (XP Lv)', source: '%player_level%', preview: '60' },
                { label: '%player_health_rounded% (HP)', source: '%player_health_rounded%', preview: '20' },
                { label: '%vault_eco_balance_formatted% (Money)', source: '%vault_eco_balance_formatted%', preview: '12.5k' },
                { label: '%player_world% (World)', source: '%player_world%', preview: 'world' },
            ],
        },
        {
            group: 'MMOItems Info, Lore & Ability',
            items: [
                { label: 'MMO:NAME (Item Name)', source: 'MMO:NAME', preview: 'Solaris Edge' },
                { label: 'MMO:TIER (Rarity/Tier)', source: 'MMO:TIER', preview: 'Legendary' },
                { label: 'MMO:ITEM_TYPE (Type)', source: 'MMO:ITEM_TYPE', preview: 'Sword' },
                { label: 'MMO:UPGRADE_LEVEL (+Lv)', source: 'MMO:UPGRADE_LEVEL', preview: '5' },
                { label: 'MMO:REQUIRED_LEVEL (Req Lv)', source: 'MMO:REQUIRED_LEVEL', preview: '60' },
                { label: 'MMO:REQUIRED_CLASS (Class)', source: 'MMO:REQUIRED_CLASS', preview: 'Warrior' },
                { label: 'MMO:LORE_1 (Lore Line 1)', source: 'MMO:LORE_1', preview: 'Forged in a dying star.' },
                { label: 'MMO:LORE_2 (Lore Line 2)', source: 'MMO:LORE_2', preview: 'Burns targets on hit.' },
                { label: 'MMO:LORE_3 (Lore Line 3)', source: 'MMO:LORE_3', preview: 'Bound to the champion.' },
                { label: 'MMO:LORE_4 (Lore Line 4)', source: 'MMO:LORE_4', preview: 'Season 4 Raid Drop' },
                { label: 'MMO:RAW_LORE_1 (Rendered Lore 1)', source: 'MMO:RAW_LORE_1', preview: 'Right-click to cast.' },
                { label: 'MMO:RAW_LORE_2 (Rendered Lore 2)', source: 'MMO:RAW_LORE_2', preview: 'Deals 220% weapon dmg.' },
                { label: 'MMO:ABILITY_1 (Ability 1 Name)', source: 'MMO:ABILITY_1', preview: 'Firebolt' },
                { label: 'MMO:ABILITY_1_MODE (Ability 1 Mode)', source: 'MMO:ABILITY_1_MODE', preview: 'Right-click' },
                { label: 'MMO:ABILITY_1_CD (Ability 1 CD)', source: 'MMO:ABILITY_1_CD', preview: '16s' },
                { label: 'MMO:ABILITY_1_MANA (Ability 1 Mana)', source: 'MMO:ABILITY_1_MANA', preview: '40' },
                { label: 'MMO:ABILITY_1_DMG (Ability 1 Dmg)', source: 'MMO:ABILITY_1_DMG', preview: '22' },
                { label: 'MMO:ABILITY_2 (Ability 2 Name)', source: 'MMO:ABILITY_2', preview: 'Shockwave' },
                { label: 'MMO:ABILITY_2_MODE (Ability 2 Mode)', source: 'MMO:ABILITY_2_MODE', preview: 'Shift-right-click' },
                { label: 'MMO:ABILITY_2_CD (Ability 2 CD)', source: 'MMO:ABILITY_2_CD', preview: '24s' },
                { label: 'MMO:ABILITY_2_MANA (Ability 2 Mana)', source: 'MMO:ABILITY_2_MANA', preview: '35' },
                { label: 'MMO:ABILITY_2_DMG (Ability 2 Dmg)', source: 'MMO:ABILITY_2_DMG', preview: '140' },
                { label: 'MMO:ITEM_SET (Set Name)', source: 'MMO:ITEM_SET', preview: 'Solaris Set' },
                { label: 'MMO:SOULBOUND (Soulbound)', source: 'MMO:SOULBOUND', preview: 'Soulbound' },
                { label: 'MMO:DURABILITY (Durability)', source: 'MMO:DURABILITY', preview: '500' },
            ],
        },
        {
            group: 'MMOItems Combat Stats',
            items: [
                { label: 'MMO:ATTACK_DAMAGE', source: 'MMO:ATTACK_DAMAGE', preview: '148' },
                { label: 'MMO:ATTACK_SPEED', source: 'MMO:ATTACK_SPEED', preview: '1.4' },
                { label: 'MMO:CRITICAL_STRIKE_CHANCE', source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '18' },
                { label: 'MMO:CRITICAL_STRIKE_POWER', source: 'MMO:CRITICAL_STRIKE_POWER', preview: '165' },
                { label: 'MMO:MAGIC_DAMAGE', source: 'MMO:MAGIC_DAMAGE', preview: '92' },
                { label: 'MMO:SKILL_DAMAGE', source: 'MMO:SKILL_DAMAGE', preview: '25' },
                { label: 'MMO:PHYSICAL_DAMAGE', source: 'MMO:PHYSICAL_DAMAGE', preview: '30' },
                { label: 'MMO:WEAPON_DAMAGE', source: 'MMO:WEAPON_DAMAGE', preview: '18' },
                { label: 'MMO:LIFESTEAL', source: 'MMO:LIFESTEAL', preview: '6' },
                { label: 'MMO:SPELL_VAMPIRISM', source: 'MMO:SPELL_VAMPIRISM', preview: '4' },
            ],
        },
        {
            group: 'MMOItems Defense & Resource',
            items: [
                { label: 'MMO:MAX_HEALTH', source: 'MMO:MAX_HEALTH', preview: '180' },
                { label: 'MMO:DEFENSE', source: 'MMO:DEFENSE', preview: '42' },
                { label: 'MMO:ARMOR', source: 'MMO:ARMOR', preview: '14' },
                { label: 'MMO:ARMOR_TOUGHNESS', source: 'MMO:ARMOR_TOUGHNESS', preview: '8' },
                { label: 'MMO:DODGE_RATING', source: 'MMO:DODGE_RATING', preview: '10' },
                { label: 'MMO:BLOCK_RATING', source: 'MMO:BLOCK_RATING', preview: '12' },
                { label: 'MMO:PARRY_RATING', source: 'MMO:PARRY_RATING', preview: '8' },
                { label: 'MMO:MAX_MANA', source: 'MMO:MAX_MANA', preview: '120' },
                { label: 'MMO:MANA_REGENERATION', source: 'MMO:MANA_REGENERATION', preview: '4.5' },
                { label: 'MMO:MAX_STAMINA', source: 'MMO:MAX_STAMINA', preview: '60' },
                { label: 'MMO:COOLDOWN_REDUCTION', source: 'MMO:COOLDOWN_REDUCTION', preview: '15' },
                { label: 'MMO:MOVEMENT_SPEED', source: 'MMO:MOVEMENT_SPEED', preview: '0.12' },
            ],
        },
    ];
    const QUICK_PAPI_PRESETS = QUICK_PRESET_GROUPS.flatMap(g => g.items);

    // Verified real built-in skills / mechanics / effects per RPG plugin (0 made-up IDs).
    // MMOItems list extracted directly from MythicLib 1.7.1 SkillHandler classes.
    const MYTHICLIB_REAL_SKILLS = [
        'ARCANE_HAIL', 'ARCANE_RIFT', 'BACKSTAB', 'BLACK_HOLE', 'BLIND', 'BLINK', 'BLIZZARD', 'BLOODBATH',
        'BOUNCY_FIREBALL', 'BUNNY_MODE', 'BURN', 'BURNING_HANDS', 'CHICKEN_WRAITH', 'CIRCULAR_SLASH',
        'COMBO_ATTACK', 'CONFUSE', 'CONTAMINATION', 'CONTROL', 'CORROSION', 'CORRUPT', 'CORRUPTED_FANGS',
        'CURSED_BEAM', 'DEATH_MARK', 'DEEP_WOUND', 'EARTHQUAKE', 'EMPOWERED_ATTACK', 'EVADE',
        'EXPLOSIVE_TURKEY', 'FIRE_BERSERKER', 'FIRE_METEOR', 'FIRE_RAGE', 'FIRE_STORM', 'FIREBALL',
        'FIREBOLT', 'FIREFLY', 'FREEZE', 'FREEZING_CURSE', 'FROG_MODE', 'FROZEN_AURA', 'FURTIVE_STRIKE',
        'GRAND_HEAL', 'GREATER_HEALINGS', 'HEAL', 'HEAVY_CHARGE', 'HOEARTHQUAKE', 'HOLY_MISSILE',
        'HUMAN_SHIELD', 'ICE_CRYSTAL', 'ICE_SPIKES', 'IGNITE', 'ITEM_BOMB', 'ITEM_THROW', 'LEAP',
        'LIFE_ENDER', 'LIGHT_DASH', 'LIGHTNING_BEAM', 'MAGICAL_PATH', 'MAGICAL_SHIELD', 'MAGMA_FISSURE',
        'MINOR_EXPLOSION', 'MINOR_HEALINGS', 'OVERLOAD', 'POISON', 'POWER_MARK', 'PRESENT_THROW',
        'REGEN_ALLY', 'SHADOW_VEIL', 'SHOCK', 'SHOCKWAVE', 'SHULKER_MISSILE', 'SKY_SMASH', 'SLOW',
        'SMITE', 'SNOWMAN_TURRET', 'SPARKLE', 'STARFALL', 'STUN', 'SWIFTNESS', 'TACTICAL_GRENADE',
        'TARGETED_FIREBALL', 'TELEKINESY', 'THROW_UP', 'THRUST', 'TNT_THROW', 'VAMPIRISM',
        'VOID_ZAPPER', 'WARP', 'WEAKEN', 'WEAKEN_TARGET', 'WITHER',
    ];
    const RPG_PLUGINS = {
        mmoitems: {
            label: 'MMOItems',
            short: 'MMO',
            yamlPath: 'MMOItems/item/<type>.yml',
            ruleLabel: 'Match Existing MMOItems (Tier or Type:ID)',
            rulePlaceholder: 'LEGENDARY or SWORD:MYTHRIL_SWORD',
            abilityHeading: 'Abilities (MythicLib)',
            showType: true,
            showTier: true,
            showReqLvl: true,
            triggers: ['RIGHT_CLICK', 'SHIFT_RIGHT_CLICK', 'LEFT_CLICK', 'SHIFT_LEFT_CLICK', 'ATTACK', 'ON_HIT', 'SNEAK'],
            skills: MYTHICLIB_REAL_SKILLS,
            giveHint: '/mi give',
        },
        crucible: {
            label: 'MythicCrucible',
            short: 'Crucible',
            yamlPath: 'MythicMobs/Items/<id>.yml',
            ruleLabel: 'Match Existing MythicCrucible Item ID',
            rulePlaceholder: 'SOLARIS_EDGE (matches MYTHIC_TYPE)',
            abilityHeading: 'Skills / Mechanics',
            showType: false,
            showTier: false,
            showReqLvl: false,
            triggers: ['~onUse', '~onSwing', '~onAttack', '~onDamaged', '~onCrouch', '~onKill', '~onBlockBreak'],
            skills: ['damage', 'ignite', 'lightning', 'heal', 'leap', 'lunge', 'potion', 'pull', 'push', 'teleport', 'explosion', 'shootfireball', 'projectile', 'throw', 'forcepull', 'shieldpercent'],
            giveHint: '/mm items give',
        },
        executableitems: {
            label: 'ExecutableItems',
            short: 'EI',
            yamlPath: 'ExecutableItems/items/<id>.yml',
            ruleLabel: 'Match Existing ExecutableItems ID',
            rulePlaceholder: 'solaris_edge (matches executableitems:ei-id)',
            abilityHeading: 'Activators',
            showType: false,
            showTier: false,
            showReqLvl: false,
            triggers: ['PLAYER_RIGHT_CLICK', 'PLAYER_SHIFT_RIGHT_CLICK', 'PLAYER_LEFT_CLICK', 'PLAYER_SHIFT_LEFT_CLICK', 'PLAYER_HIT_ENTITY', 'PLAYER_KILL_ENTITY', 'PLAYER_BLOCK_BREAK', 'PLAYER_SNEAK'],
            skills: ['DAMAGE', 'BURN', 'LIGHTNING', 'HEAL', 'LAUNCH', 'TELEPORT', 'JUMP', 'DASH', 'EXPLOSION', 'FIREBALL', 'POTION_EFFECT', 'SMELT', 'VEIN_BREAKER', 'AROUND', 'PARTICLE', 'STRIKE_LIGHTNING', 'STEAL_HEALTH', 'KNOCKBACK', 'GLOWING', 'FREEZE'],
            giveHint: '/ei give',
        },
        ecoitems: {
            label: 'EcoItems',
            short: 'EcoItems',
            yamlPath: 'EcoItems/items/<id>.yml',
            ruleLabel: 'Match Existing EcoItems ID',
            rulePlaceholder: 'solaris_edge (matches ecoitems:item)',
            abilityHeading: 'Effects (libreforge)',
            showType: false,
            showTier: false,
            showReqLvl: false,
            triggers: ['alt_click', 'swing', 'melee_attack', 'take_damage', 'kill', 'mine_block', 'toggle_sneak'],
            skills: ['bonus_damage', 'damage_multiplier', 'crit_multiplier', 'lifesteal', 'give_health', 'potion_effect', 'ignite', 'strike_lightning', 'launch', 'pull_in', 'knockback_multiplier', 'aoe', 'drill', 'vein_mine', 'auto_smelt', 'telekinesis', 'give_xp', 'run_player_command', 'play_sound', 'spawn_particle'],
            giveHint: '/ecoitems give',
        },
        myitems: {
            label: 'MyItems',
            short: 'MyItems',
            yamlPath: 'MyItems/Items/<id>.yml',
            ruleLabel: 'Match Existing MyItems ID',
            rulePlaceholder: 'solaris_edge (matches kaizer_myitems_id)',
            abilityHeading: 'Abilities',
            showType: false,
            showTier: false,
            showReqLvl: true,
            triggers: ['RIGHT_CLICK', 'SHIFT_RIGHT_CLICK', 'LEFT_CLICK', 'ATTACK', 'ON_HIT', 'SNEAK'],
            skills: ['AIR_SHOCK', 'BLIND', 'BUBBLE_DEFLECT', 'CANNIBALISM', 'CONFUSE', 'CURSE', 'DARK_FLAME', 'DARK_IMPACT', 'FISSURE', 'FLAME', 'FLAME_WHEEL', 'FREEZE', 'HARM', 'HEAL', 'HUNGER', 'ICE_SPIKES', 'LIGHTNING', 'POISON', 'ROOTS', 'SLOW', 'VENOM_BLAST', 'VENOM_SPREAD', 'WEAK', 'WITHER'],
            giveHint: '/myitems load',
        },
    };
    function getRpgPluginMeta(mi) {
        const key = String((mi && mi.plugin) || 'mmoitems').toLowerCase();
        return RPG_PLUGINS[key] || RPG_PLUGINS.mmoitems;
    }

    function ensureMmoItem(d) {
        if (!d.mmoItem || typeof d.mmoItem !== 'object') {
            const slugUp = String(d.id || 'CUSTOM_ITEM').toUpperCase().replace(/[^A-Z0-9_]/g, '_') || 'CUSTOM_ITEM';
            d.mmoItem = {
                enabled: false,
                plugin: 'mmoitems',
                itemType: 'SWORD',
                itemId: slugUp,
                tier: '',
                requiredLevel: '',
                attackDamage: '',
                critChance: '',
                attackSpeed: '',
                maxHealth: '',
                abilities: [],
                loreText: '',
            };
        }
        const mi = d.mmoItem;
        if (!mi.plugin || !RPG_PLUGINS[mi.plugin]) mi.plugin = 'mmoitems';
        if (!Array.isArray(mi.abilities)) {
            mi.abilities = [];
            if (mi.abilityType && String(mi.abilityType).trim()) {
                mi.abilities.push({
                    type: String(mi.abilityType || '').trim(),
                    mode: String(mi.abilityMode || 'RIGHT_CLICK').trim(),
                    cooldown: mi.abilityCooldown ?? '',
                    mana: mi.abilityMana ?? '',
                    damage: mi.abilityDamage ?? '',
                });
            }
        }
        return mi;
    }

    function guessPreviewSample(key, source, d) {
        const src = String(source || '').trim();
        const low = (src + ' ' + String(key || '')).toLowerCase();
        // Live-sync preview directly from the MMOItems Custom Item form when configured!
        if (d && d.mmoItem && d.mmoItem.enabled) {
            const mi = ensureMmoItem(d);
            const loreLines = String(mi.loreText || '').split('\n').map(s => s.trim()).filter(Boolean);
            const loreMatch = (src || key || '').match(/lore_?(\d+)/i);
            if (loreMatch && loreLines[Number(loreMatch[1]) - 1]) return loreLines[Number(loreMatch[1]) - 1];
            if (low.includes('mmo:name') || low === 'item_name') return d.name || 'Solaris Edge';
            if (low.includes('mmo:tier') && mi.tier) return mi.tier;
            if (low.includes('mmo:item_type') && mi.itemType) return String(mi.itemType).replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, c => c.toUpperCase());
            if (low.includes('attack_damage') && mi.attackDamage !== '') return String(mi.attackDamage);
            if (low.includes('critical_strike_chance') && mi.critChance !== '') return String(mi.critChance);
            if (low.includes('attack_speed') && mi.attackSpeed !== '') return String(mi.attackSpeed);
            if (low.includes('max_health') && mi.maxHealth !== '') return String(mi.maxHealth);
            if (low.includes('required_level') && mi.requiredLevel !== '') return String(mi.requiredLevel);
            const abMatch = (src || key || '').match(/ability_?(\d+)(?:_(cd|cooldown|mana|dmg|damage|mode))?/i);
            if (abMatch) {
                const abIdx = Number(abMatch[1]);
                const ab = mi.abilities[abIdx - 1];
                if (ab) {
                    const prop = (abMatch[2] || '').toLowerCase();
                    if (prop === 'cd' || prop === 'cooldown') return (ab.cooldown !== '' && ab.cooldown != null) ? `${ab.cooldown}s` : '12s';
                    if (prop === 'mana') return (ab.mana !== '' && ab.mana != null) ? String(ab.mana) : '25';
                    if (prop === 'dmg' || prop === 'damage') return (ab.damage !== '' && ab.damage != null) ? String(ab.damage) : '80';
                    if (prop === 'mode') return ab.mode ? String(ab.mode).replace(/_/g, '-').toLowerCase().replace(/^./, c => c.toUpperCase()) : 'Right-click';
                    if (!prop) return ab.type ? String(ab.type).replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, c => c.toUpperCase()) : `Ability ${abIdx}`;
                }
            }
        }
        if (src && !src.includes('%') && !/^mmo:/i.test(src) && !/\{[^}]+\}/.test(src)) return src;
        if (low.includes('lore_1') || low.includes('lore1')) return 'Forged in a dying star.';
        if (low.includes('lore_2') || low.includes('lore2')) return 'Burns enemies on hit.';
        if (low.includes('lore_3') || low.includes('lore3')) return 'Bound to its wielder.';
        if (low.includes('lore')) return 'Ancient MMOItems lore.';
        if (/ability_?\d+_cd|cooldown/.test(low)) return '16s';
        if (/ability_?\d+_mana|mana/.test(low)) return '40';
        if (/ability_?\d+_dmg|ability_?\d+_damage/.test(low)) return '80';
        if (/ability_?\d+_mode/.test(low)) return 'Right-click';
        if (low.includes('ability')) return 'Firebolt';
        if (low.includes('soulbound')) return 'Soulbound';
        if (low.includes('set')) return 'Solaris Set';
        if (low.includes('class')) return 'Warrior';
        if (low.includes('durability')) return '500';
        if (low.includes('ping')) return '24';
        if (low.includes('mmo:name') || low === 'item_name') return (d && d.name) || 'Solaris Edge';
        if (low.includes('name') || low.includes('owner')) return 'Steve';
        if (low.includes('crit')) return '18';
        if (low.includes('speed') || low.includes('spd')) return '1.4';
        if (low.includes('damage') || low.includes('atk')) return '148';
        if (low.includes('health') || low.includes('hp')) return '180';
        if (low.includes('def') || low.includes('armor')) return '42';
        if (low.includes('eco') || low.includes('balance') || low.includes('money') || low.includes('coin')) return '12.5k';
        if (low.includes('level') || low.includes('lvl') || low.includes('upgrade')) return '5';
        if (low.includes('tier') || low.includes('rarity')) return 'Legendary';
        if (low.includes('type')) return 'Sword';
        return '100';
    }

    function ensurePlaceholders(d) {
        if (!d.placeholders || typeof d.placeholders !== 'object') d.placeholders = {};
        return d.placeholders;
    }

    function extractPlaceholderKeys(d) {
        const keys = [];
        const addKey = (k) => { if (k && !keys.includes(k)) keys.push(k); };
        const addFrom = (s) => {
            const str = String(s || '');
            let m;
            const re = /\{([a-zA-Z0-9_]+)\}/g;
            while ((m = re.exec(str)) !== null) addKey(m[1]);
        };
        if (d && Array.isArray(d.blocks)) {
            for (const b of d.blocks) {
                if (b.type === 'header') { addFrom(b.title); addFrom(b.subtitle); }
                else if (b.type === 'big_stats' && Array.isArray(b.cols)) { b.cols.forEach(c => { addFrom(c.val); addFrom(c.label); }); }
                else if (b.type === 'text') addFrom(b.text);
                else if (b.type === 'bar') addFrom(b.label);
                else if (b.type === 'banner') { addFrom(b.left); addFrom(b.right); }
                else if (b.type === 'stats') { addFrom(b.left); addFrom(b.right); }
                else if (b.type === 'card') { addFrom(b.title); addFrom(b.subtitle); addFrom(b.rightTag); addFrom(b.body); }
            }
        }
        // Also keep any user-added custom placeholders even before they type {key} in a block
        if (d && d.placeholders && typeof d.placeholders === 'object') {
            Object.keys(d.placeholders).forEach(addKey);
        }
        return keys;
    }

    function hasDynamicToken(s) {
        const str = String(s || '');
        return /\{[a-zA-Z0-9_]+\}/.test(str) || /%[a-zA-Z0-9_.:-]+%/.test(str);
    }

    function resolvePreviewText(rawText, d) {
        const ph = ensurePlaceholders(d);
        let out = String(rawText || '').replace(/\{([a-zA-Z0-9_]+)\}/g, (_, k) => {
            const entry = ph[k];
            if (entry && typeof entry === 'object') {
                if (entry.preview != null && String(entry.preview).trim() !== '') return String(entry.preview);
                return guessPreviewSample(k, entry.source, d);
            }
            if (typeof entry === 'string' && entry.trim() !== '') return guessPreviewSample(k, entry, d);
            return guessPreviewSample(k, '', d);
        });
        out = out.replace(/%([a-zA-Z0-9_.:-]+)%/g, (full, k) => guessPreviewSample(k, full, d));
        return out;
    }

    function buildOverlayDefaults(rawText, d) {
        const ph = ensurePlaceholders(d);
        const defs = {};
        const re = /\{([a-zA-Z0-9_]+)\}/g;
        let m;
        while ((m = re.exec(String(rawText || ''))) !== null) {
            const k = m[1];
            const entry = ph[k];
            const src = (entry && typeof entry === 'object') ? (entry.source || '') : (typeof entry === 'string' ? entry : '');
            defs[k] = src || guessPreviewSample(k, '');
        }
        return defs;
    }

    function docHasPlaceholders(d) {
        if (!d || !Array.isArray(d.blocks)) return false;
        for (const b of d.blocks) {
            if (b.type === 'header' && (hasDynamicToken(b.title) || hasDynamicToken(b.subtitle))) return true;
            if (b.type === 'big_stats' && Array.isArray(b.cols) && b.cols.some(c => hasDynamicToken(c.val) || hasDynamicToken(c.label))) return true;
            if (b.type === 'text' && hasDynamicToken(b.text)) return true;
            if (b.type === 'banner' && (hasDynamicToken(b.left) || hasDynamicToken(b.right))) return true;
            if (b.type === 'stats' && (hasDynamicToken(b.left) || hasDynamicToken(b.right))) return true;
            if (b.type === 'card' && (hasDynamicToken(b.title) || hasDynamicToken(b.subtitle) || hasDynamicToken(b.body) || hasDynamicToken(b.rightTag))) return true;
        }
        return false;
    }

    function syncMmoPlaceholdersAndBlocks(d, changedKey) {
        if (!d || !d.mmoItem || !d.mmoItem.enabled) return;
        const mi = ensureMmoItem(d);
        const ph = ensurePlaceholders(d);
        const ensurePh = (k, src) => { if (!ph[k]) ph[k] = { source: src, preview: '' }; };

        // Sync Match Existing RPG Item rule automatically when Plugin/Type/ID changes
        if (changedKey === 'enabled' || changedKey === 'plugin' || changedKey === 'itemType' || changedKey === 'itemId') {
            const curRule = String(d.mmoRule || '').trim();
            const prevAuto = mi._lastAutoRule || '';
            if (mi.itemId && (!curRule || curRule === prevAuto)) {
                const plug = mi.plugin || 'mmoitems';
                if (plug === 'mmoitems' && mi.itemType) {
                    d.mmoRule = `${String(mi.itemType).trim().toUpperCase()}:${String(mi.itemId).trim().toUpperCase()}`;
                } else if (plug === 'crucible') {
                    d.mmoRule = String(mi.itemId).trim().toUpperCase().replace(/[^A-Z0-9_]/g, '_');
                } else {
                    d.mmoRule = String(mi.itemId).trim().toLowerCase().replace(/[^a-z0-9_]/g, '_');
                }
                mi._lastAutoRule = d.mmoRule;
            }
        }

        // Ensure core MMOItems placeholder definitions exist when relevant values are used
        if (changedKey === 'tier' || mi.tier) ensurePh('tier', 'MMO:TIER');
        if (changedKey === 'itemType' || mi.itemType) ensurePh('type', 'MMO:ITEM_TYPE');
        if (changedKey === 'requiredLevel' || (mi.requiredLevel !== '' && mi.requiredLevel != null)) ensurePh('reqlvl', 'MMO:REQUIRED_LEVEL');
        if (changedKey === 'attackDamage' || mi.attackDamage !== '') ensurePh('damage', 'MMO:ATTACK_DAMAGE');
        if (changedKey === 'critChance' || mi.critChance !== '') ensurePh('crit', 'MMO:CRITICAL_STRIKE_CHANCE');
        if (changedKey === 'attackSpeed' || mi.attackSpeed !== '') ensurePh('speed', 'MMO:ATTACK_SPEED');
        if (changedKey === 'maxHealth' || mi.maxHealth !== '') ensurePh('hp', 'MMO:MAX_HEALTH');

        const loreLines = String(mi.loreText || '').split('\n').map(s => s.trim()).filter(Boolean);
        for (let i = 0; i < Math.min(4, loreLines.length); i++) {
            ensurePh(`lore${i + 1}`, `MMO:LORE_${i + 1}`);
        }

        // Auto-bind static default blocks on the card so typing MMOItems values updates the preview live!
        for (const b of (d.blocks || [])) {
            if (b.type === 'big_stats' && Array.isArray(b.cols)) {
                let hasHpCol = false;
                for (const col of b.cols) {
                    const lbl = String(col.label || '').toLowerCase();
                    const isStatic = !hasDynamicToken(col.val);
                    if (/health|hp/.test(lbl)) {
                        hasHpCol = true;
                        if (isStatic && (changedKey === 'maxHealth' || mi.maxHealth !== '')) {
                            ensurePh('hp', 'MMO:MAX_HEALTH');
                            col.val = '+{hp}';
                        }
                    } else if (/speed|spd/.test(lbl)) {
                        if (isStatic && (changedKey === 'enabled' || changedKey === 'attackSpeed' || mi.attackSpeed !== '')) {
                            ensurePh('speed', 'MMO:ATTACK_SPEED');
                            col.val = '{speed}';
                        }
                    } else if (/crit/.test(lbl)) {
                        if (isStatic && (changedKey === 'enabled' || changedKey === 'critChance' || mi.critChance !== '')) {
                            ensurePh('crit', 'MMO:CRITICAL_STRIKE_CHANCE');
                            col.val = '{crit}%';
                        }
                    } else if (/damage|dmg|atk|attack/.test(lbl)) {
                        if (isStatic && (changedKey === 'enabled' || changedKey === 'attackDamage' || mi.attackDamage !== '')) {
                            ensurePh('damage', 'MMO:ATTACK_DAMAGE');
                            col.val = '{damage}';
                        }
                    }
                }
                if (changedKey === 'maxHealth' && mi.maxHealth !== '' && !hasHpCol && !mi._autoAddedHp && b.cols.length < 4) {
                    ensurePh('hp', 'MMO:MAX_HEALTH');
                    b.cols.push({ val: '+{hp}', label: 'Health', color: '#4ef095' });
                    mi._autoAddedHp = true;
                }
            } else if (b.type === 'header') {
                if (!hasDynamicToken(b.subtitle) && (b.subtitle === 'Legendary · Weapon' || b.subtitle === 'Custom · Freeform')) {
                    ensurePh('tier', 'MMO:TIER');
                    ensurePh('type', 'MMO:ITEM_TYPE');
                    b.subtitle = '{tier} · {type}';
                }
                if (b.title === 'New Item' && d.name && d.name !== 'New Tooltip') {
                    b.title = d.name;
                }
            } else if (b.type === 'text' && changedKey === 'loreText' && loreLines.length) {
                if (!hasDynamicToken(b.text) && b.text.startsWith('Forged in a dying star.')) {
                    b.text = loreLines.slice(0, 4).map((_, i) => `{lore${i + 1}}`).join('\n');
                }
            }
        }
    }

    function defaultBlock(type, accent, d) {
        const ac = accent || '#ffaa22';
        const mmoOn = !!(d && d.mmoItem && d.mmoItem.enabled);
        switch (type) {
            case 'header':
                if (mmoOn) {
                    const ph = ensurePlaceholders(d);
                    if (!ph.tier) ph.tier = { source: 'MMO:TIER', preview: '' };
                    if (!ph.type) ph.type = { source: 'MMO:ITEM_TYPE', preview: '' };
                    return { type: 'header', icon: 'sword', iconDataUrl: '', iconPos: 'left', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: (d.name && d.name !== 'New Tooltip') ? d.name : 'New Item', titleColor: ac, titleLarge: false, titleBold: false, subtitle: '{tier} · {type}', subColor: '#a8a8b8', stars: 5 };
                }
                return { type: 'header', icon: 'sword', iconDataUrl: '', iconPos: 'left', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'New Item', titleColor: ac, titleLarge: false, titleBold: false, subtitle: 'Legendary · Weapon', subColor: '#a8a8b8', stars: 5 };
            case 'big_stats':
                if (mmoOn) {
                    const ph = ensurePlaceholders(d);
                    if (!ph.damage) ph.damage = { source: 'MMO:ATTACK_DAMAGE', preview: '' };
                    if (!ph.crit) ph.crit = { source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '' };
                    if (!ph.speed) ph.speed = { source: 'MMO:ATTACK_SPEED', preview: '' };
                    const cols = [{ val: '{damage}', label: 'Damage', color: '#ffffff' }, { val: '{crit}%', label: 'Crit Chance', color: ac }, { val: '{speed}', label: 'Atk Speed', color: '#ffffff' }];
                    if (d.mmoItem.maxHealth !== '' && d.mmoItem.maxHealth != null) {
                        if (!ph.hp) ph.hp = { source: 'MMO:MAX_HEALTH', preview: '' };
                        cols.push({ val: '+{hp}', label: 'Health', color: '#4ef095' });
                    }
                    return { type: 'big_stats', align: 'left', valScale: 2, cols };
                }
                return { type: 'big_stats', align: 'left', valScale: 2, cols: [{ val: '148', label: 'Damage', color: '#ffffff' }, { val: '18%', label: 'Crit Chance', color: ac }, { val: '0.8', label: 'Atk Speed', color: '#ffffff' }] };
            case 'text':
                if (mmoOn && d.mmoItem.loreText && d.mmoItem.loreText.trim()) {
                    const ph = ensurePlaceholders(d);
                    const lines = d.mmoItem.loreText.split('\n').map(s => s.trim()).filter(Boolean).slice(0, 4);
                    lines.forEach((_, i) => { if (!ph[`lore${i + 1}`]) ph[`lore${i + 1}`] = { source: `MMO:LORE_${i + 1}`, preview: '' }; });
                    return { type: 'text', text: lines.map((_, i) => `{lore${i + 1}}`).join('\n'), color: '#a8a8b8', align: 'left', scale: 1, bold: false };
                }
                return { type: 'text', text: 'Forged in a dying star.\nIts black edge still holds the heat.', color: '#a8a8b8', align: 'left', scale: 1, bold: false };
            case 'image':
                return { type: 'image', icon: 'sword', iconDataUrl: '', iconUseSprite: false, iconSize: 32, iconFrame: false, iconFx: 'shimmer', free: true, fx: 16, fy: 16 };
            case 'box':
                return { type: 'box', w: 96, h: 32, bgColor: '#1b1526', bgAlpha: 0.78, borderColor: ac, borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 12, fy: 12 };
            case 'bar':
                return { type: 'bar', label: 'Progress', value: 7, max: 12, segments: 18, fillColor: ac, showNumbers: true };
            case 'card':
                return { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: 'Dying Star', titleColor: ac, rightTag: 'CD 16s', subtitle: 'Right-click · 40 mana', body: 'Slam foes within 4 blocks for &f&l220%&r weapon damage.', edgeColor: ac, bgColor: '' };
            case 'banner':
                return { type: 'banner', left: 'Level 60 Raid', right: 'Boss Drop', textColor: ac, bgColor: ac, height: 15, bgAlpha: 0.18, bordered: false };
            case 'stats':
                return { type: 'stats', left: 'Dropped by', right: 'The Last Sun', leftColor: '#ffffff', rightColor: ac };
            case 'gems':
                return { type: 'gems', items: '#ff4d63:Ruby, #55e8ff:Sapphire, #5e5970:Empty' };
            case 'divider':
                return { type: 'divider', color: '#3e2f54' };
            case 'spacer':
                return { type: 'spacer', height: 6 };
            default:
                return { type: 'text', text: 'Text block', color: '#ffffff', align: 'left', scale: 1, bold: false };
        }
    }

    function makeTemplate(key) {
        if (key === 'blank') {
            return {
                id: 'custom_tooltip', name: 'New Tooltip', material: 'paper', itemModel: '', mmoRule: '', glint: false, export9Slice: false,
                box: { width: 220, minHeight: 120, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'ore_dark', sliceBorder: 5, bg: '#14101c', rim: '#3e2f54', accent: '#ffaa22', text: '#ffffff', label: '#a8a8b8', card: '#1b1526', shadow: true },
                placeholders: {},
                blocks: [],
            };
        }
        if (key === 'freeform_hero') {
            return {
                id: 'aurelia_showcase', name: 'Aurelia Showcase', material: 'golden_sword', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 244, minHeight: 162, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#161021', rim: '#5e4326', accent: '#ffaa22', text: '#ffffff', label: '#b9acc9', card: '#1f1630', shadow: true },
                placeholders: {},
                blocks: [
                    { type: 'box', w: 62, h: 62, bgColor: '#1f1630', bgAlpha: 0.92, borderColor: '#ffaa22', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 10, fy: 12 },
                    { type: 'image', icon: 'sword', iconDataUrl: '', iconUseSprite: false, iconSize: 48, iconFrame: false, iconFx: 'shimmer', free: true, fx: 17, fy: 19 },
                    { type: 'text', text: 'AURELIA', color: '#ffd257', align: 'left', scale: 2, bold: true, free: true, fx: 80, fy: 13, fw: 154 },
                    { type: 'text', text: 'Celestial Blade · Mythic', color: '#d4c3e8', align: 'left', scale: 1, bold: false, free: true, fx: 80, fy: 32, fw: 154 },
                    { type: 'text', text: '★★★★★', color: '#ffaa22', align: 'left', scale: 1, bold: false, free: true, fx: 80, fy: 44, fw: 154 },
                    { type: 'box', w: 68, h: 15, bgColor: '#ffaa22', bgAlpha: 0.22, borderColor: '#ffaa22', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 80, fy: 58 },
                    { type: 'text', text: 'TIER S+', color: '#ffd257', align: 'center', scale: 1, bold: true, free: true, fx: 82, fy: 62, fw: 64 },
                    { type: 'box', w: 80, h: 15, bgColor: '#55e8ff', bgAlpha: 0.16, borderColor: '#55e8ff', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 154, fy: 58 },
                    { type: 'text', text: 'LV 80 RAID', color: '#8cf2ff', align: 'center', scale: 1, bold: false, free: true, fx: 156, fy: 62, fw: 76 },
                    { type: 'box', w: 72, h: 30, bgColor: '#1f1630', bgAlpha: 0.88, borderColor: '#4c3869', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 10, fy: 82 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '240', label: 'Attack', color: '#ffffff' }], free: true, fx: 12, fy: 85, fw: 68 },
                    { type: 'box', w: 72, h: 30, bgColor: '#1f1630', bgAlpha: 0.88, borderColor: '#4c3869', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 86, fy: 82 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '32%', label: 'Crit', color: '#ffd257' }], free: true, fx: 88, fy: 85, fw: 68 },
                    { type: 'box', w: 72, h: 30, bgColor: '#1f1630', bgAlpha: 0.88, borderColor: '#4c3869', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 162, fy: 82 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '1.6', label: 'Speed', color: '#8cf2ff' }], free: true, fx: 164, fy: 85, fw: 68 },
                    { type: 'banner', left: 'Solar Nova (Right-Click)', right: 'CD 12s', textColor: '#ffd257', bgColor: '#ffaa22', height: 16, bgAlpha: 0.18, bordered: true, free: true, fx: 10, fy: 118, fw: 224 },
                    { type: 'text', text: '"Light that cleaves the eclipse."', color: '#b4a8c8', align: 'center', scale: 1, bold: false, free: true, fx: 10, fy: 141, fw: 224 },
                ],
            };
        }
        if (key === 'freeform_cyber') {
            return {
                id: 'cyber_hud_visor', name: 'Cyber HUD Relic', material: 'iron_helmet', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 244, minHeight: 148, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'cyber_neon', sliceBorder: 6, bg: '#08121c', rim: '#1f5a7a', accent: '#55e8ff', text: '#eefaff', label: '#7eb7cc', card: '#0d1d2b', shadow: true },
                placeholders: {
                    owner: { source: '%player_name%', preview: 'Steve' },
                    ping: { source: '%player_ping%', preview: '18' },
                    hp: { source: '%player_health_rounded%', preview: '20' },
                    xp: { source: '%player_level%', preview: '64' },
                    world: { source: '%player_world%', preview: 'world' },
                },
                blocks: [
                    { type: 'text', text: 'CYBER VISOR', color: '#55e8ff', align: 'left', scale: 2, bold: true, free: true, fx: 12, fy: 12, fw: 164 },
                    { type: 'text', text: 'Tactical HUD · Live Telemetry', color: '#7eb7cc', align: 'left', scale: 1, bold: false, free: true, fx: 12, fy: 31, fw: 164 },
                    { type: 'box', w: 48, h: 48, bgColor: '#091826', bgAlpha: 0.92, borderColor: '#55e8ff', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 184, fy: 12 },
                    { type: 'image', icon: 'helm', iconDataUrl: '', iconUseSprite: false, iconSize: 32, iconFrame: false, iconFx: 'pulse', free: true, fx: 192, fy: 20 },
                    { type: 'box', w: 56, h: 15, bgColor: '#4ef095', bgAlpha: 0.18, borderColor: '#4ef095', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 12, fy: 45 },
                    { type: 'text', text: 'ONLINE', color: '#4ef095', align: 'center', scale: 1, bold: true, free: true, fx: 14, fy: 49, fw: 52 },
                    { type: 'text', text: 'ID: {owner}', color: '#eefaff', align: 'left', scale: 1, bold: false, free: true, fx: 74, fy: 49, fw: 104 },
                    { type: 'box', w: 220, h: 34, bgColor: '#0a1622', bgAlpha: 0.9, borderColor: '#256082', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 12, fy: 68 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{ping}ms', label: 'Ping', color: '#4ef095' }, { val: '{hp}', label: 'Health', color: '#ff6b81' }, { val: 'Lv.{xp}', label: 'Level', color: '#55e8ff' }], free: true, fx: 16, fy: 72, fw: 212 },
                    { type: 'bar', label: 'Shield', value: 88, max: 100, segments: 20, fillColor: '#55e8ff', showNumbers: true, free: true, fx: 12, fy: 110, fw: 220 },
                    { type: 'stats', left: 'Sector: {world}', right: 'Live 1s Sync', leftColor: '#7eb7cc', rightColor: '#4ef095', free: true, fx: 12, fy: 128, fw: 220 },
                ],
            };
        }
        if (key === 'freeform_bounty') {
            return {
                id: 'wanted_bounty_poster', name: 'Wanted Bounty Poster', material: 'paper', itemModel: '', mmoRule: '', glint: false, export9Slice: false,
                box: { width: 228, minHeight: 166, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'parchment', sliceBorder: 6, bg: '#23160d', rim: '#784c26', accent: '#e6b16a', text: '#f6eadb', label: '#c9ac87', card: '#2e1d11', shadow: true },
                placeholders: {},
                blocks: [
                    { type: 'box', w: 204, h: 22, bgColor: '#8c2222', bgAlpha: 0.86, borderColor: '#e6b16a', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 12, fy: 10 },
                    { type: 'text', text: 'WANTED', color: '#fff2cc', align: 'center', scale: 2, bold: true, free: true, fx: 14, fy: 14, fw: 200 },
                    { type: 'box', w: 56, h: 56, bgColor: '#1f130a', bgAlpha: 0.95, borderColor: '#e6b16a', borderWidth: 2, iconDataUrl: '', sliceBorder: 4, free: true, fx: 86, fy: 38 },
                    { type: 'image', icon: 'helm', iconDataUrl: '', iconUseSprite: true, iconSize: 40, iconFrame: false, iconFx: 'flicker', free: true, fx: 94, fy: 46 },
                    { type: 'box', w: 66, h: 38, bgColor: '#2e1b0f', bgAlpha: 0.85, borderColor: '#8a5d34', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 12, fy: 47 },
                    { type: 'text', text: 'RANK S\nBOSS', color: '#ff8a65', align: 'center', scale: 1, bold: true, free: true, fx: 14, fy: 56, fw: 62 },
                    { type: 'box', w: 66, h: 38, bgColor: '#2e1b0f', bgAlpha: 0.85, borderColor: '#8a5d34', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 150, fy: 47 },
                    { type: 'text', text: 'Nether\nCitadel', color: '#f6eadb', align: 'center', scale: 1, bold: false, free: true, fx: 152, fy: 56, fw: 62 },
                    { type: 'text', text: 'IGNIS THE ASHEN KING', color: '#ffd257', align: 'center', scale: 1, bold: true, free: true, fx: 12, fy: 100, fw: 204 },
                    { type: 'text', text: 'Bring his crown to the Guild Hall.', color: '#d4b48c', align: 'center', scale: 1, bold: false, free: true, fx: 12, fy: 112, fw: 204 },
                    { type: 'banner', left: 'Reward: 25,000g', right: '500 Guild XP', textColor: '#ffd257', bgColor: '#e6b16a', height: 16, bgAlpha: 0.2, bordered: true, free: true, fx: 12, fy: 128, fw: 204 },
                    { type: 'text', text: 'Expires Sunday · Party Allowed', color: '#a8845c', align: 'center', scale: 1, bold: false, free: true, fx: 12, fy: 149, fw: 204 },
                ],
            };
        }
        if (key === 'mmo_live') {
            return {
                id: 'mmo_legendary_blade', name: 'Solaris Edge', material: 'netherite_sword', itemModel: '', mmoRule: 'SWORD:SOLARIS_EDGE', glint: true, export9Slice: false,
                box: { width: 224, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#14101c', rim: '#3e2f54', accent: '#ffaa22', text: '#ffffff', label: '#a8a8b8', card: '#1b1526', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'SWORD', itemId: 'SOLARIS_EDGE', tier: 'LEGENDARY', requiredLevel: '60',
                    attackDamage: '184', critChance: '24', attackSpeed: '1.4', maxHealth: '',
                    abilityType: 'FIREBOLT', abilityMode: 'RIGHT_CLICK', abilityCooldown: '16', abilityMana: '40', abilityDamage: '22',
                    loreText: 'Forged in a dying star.\nBurns enemies for 18 dmg/s.',
                },
                placeholders: {
                    level: { source: 'MMO:UPGRADE_LEVEL', preview: '' },
                    tier: { source: 'MMO:TIER', preview: '' },
                    damage: { source: 'MMO:ATTACK_DAMAGE', preview: '' },
                    crit: { source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '' },
                    speed: { source: 'MMO:ATTACK_SPEED', preview: '' },
                    owner: { source: '%player_name%', preview: 'Steve' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: '' },
                    ab_mode: { source: 'MMO:ABILITY_1_MODE', preview: '' },
                    ab_mana: { source: 'MMO:ABILITY_1_MANA', preview: '' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                    lore2: { source: 'MMO:LORE_2', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'Solaris Edge +{level}', titleColor: '#ffaa22', titleLarge: false, titleBold: true, subtitle: '{tier} · MMOItems', subColor: '#a8a8b8', stars: 5 },
                    { type: 'big_stats', align: 'left', valScale: 2, cols: [{ val: '{damage}', label: 'Damage', color: '#ffffff' }, { val: '{crit}%', label: 'Crit Chance', color: '#ffaa22' }, { val: '{speed}', label: 'Atk Speed', color: '#ffffff' }] },
                    { type: 'banner', left: 'Owner: {owner}', right: 'Soulbound', textColor: '#ffaa22', bgColor: '#ffaa22', height: 15, bgAlpha: 0.18, bordered: false },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#ffaa22', subtitle: '{ab_mode} · {ab_mana} mana', rightTag: 'CD {ab_cd}', body: '{lore1}\n{lore2}', edgeColor: '#d98a22', bgColor: '' },
                ],
            };
        }
        if (key === 'mmo_godslayer_full') {
            return {
                id: 'mmo_godslayer_codex', name: 'Godslayer Codex', material: 'netherite_sword', itemModel: '', mmoRule: 'SWORD:GODSLAYER_GREATSWORD', glint: true, export9Slice: false,
                box: { width: 236, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#130e1c', rim: '#5e4326', accent: '#ffaa22', text: '#ffffff', label: '#bfb2cf', card: '#1d152b', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'SWORD', itemId: 'GODSLAYER_GREATSWORD', tier: 'MYTHICAL', requiredLevel: '90',
                    attackDamage: '360', critChance: '38', attackSpeed: '1.5', maxHealth: '160',
                    abilities: [
                        { type: 'FIRE_METEOR', mode: 'RIGHT_CLICK', cooldown: '18', mana: '65', damage: '420' },
                        { type: 'STARFALL', mode: 'SHIFT_RIGHT_CLICK', cooldown: '24', mana: '40', damage: '180' },
                    ],
                    loreText: 'Calls down 5 solar pillars for 420 AoE dmg.\nShreds 25% boss armor for 6s.',
                },
                placeholders: {
                    level: { source: 'MMO:UPGRADE_LEVEL', preview: '12' },
                    tier: { source: 'MMO:TIER', preview: 'MYTHICAL' },
                    reqlvl: { source: 'MMO:REQUIRED_LEVEL', preview: '90' },
                    set: { source: 'MMO:ITEM_SET', preview: 'Godslayer Set' },
                    damage: { source: 'MMO:ATTACK_DAMAGE', preview: '360' },
                    crit: { source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '38' },
                    speed: { source: 'MMO:ATTACK_SPEED', preview: '1.5' },
                    hp: { source: 'MMO:MAX_HEALTH', preview: '160' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Fire Meteor' },
                    ab_mode: { source: 'MMO:ABILITY_1_MODE', preview: 'Right-Click' },
                    ab_mana: { source: 'MMO:ABILITY_1_MANA', preview: '65' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '18s' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                    owner: { source: '%player_name%', preview: 'Steve' },
                    soul: { source: 'MMO:SOULBOUND', preview: 'Soulbound' },
                },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'left', iconDataUrl: '', iconSize: 40, iconFrame: true, iconFx: 'shimmer', title: 'Godslayer +{level}', titleColor: '#ffd257', titleLarge: false, titleBold: true, subtitle: '{tier} · Lv.{reqlvl} · {set}', subColor: '#bfb2cf', stars: 5 },
                    { type: 'divider', color: '#5e4326' },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{damage}', label: 'Attack Dmg', color: '#ffffff' }, { val: '{crit}%', label: 'Crit Chance', color: '#ffd257' }, { val: '{speed}', label: 'Atk Speed', color: '#8cf2ff' }] },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: '+{hp}', label: 'Max HP', color: '#4ef095' }, { val: '18%', label: 'Lifesteal', color: '#ff6b81' }, { val: '+45%', label: 'Crit Power', color: '#ffd257' }, { val: '+28', label: 'Armor Pen', color: '#d99bff' }] },
                    { type: 'gems', items: '#ffaa22:Solar Ruby, #55e8ff:Astral Prism, #c97dff:Void Star' },
                    { type: 'card', icon: 'flame', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#ffd257', rightTag: 'Active', subtitle: '{ab_mode} · {ab_mana} Mana · CD {ab_cd}', body: '{lore1}', edgeColor: '#d98a22', bgColor: '', mmoAbilityIdx: 1 },
                    { type: 'card', icon: 'star', iconPos: 'left', iconDataUrl: '', title: 'Dawnbreaker Aura', titleColor: '#55e8ff', rightTag: 'Passive', subtitle: 'Set Bonus (2/4) · Always Active', body: 'Every 3rd hit deals &e+140% True Damage&r and restores &b15 Mana&r.', edgeColor: '#3ea8d9', bgColor: '#131d2b' },
                    { type: 'banner', left: 'Owner: {owner} · {soul}', right: 'Mythic Raid', textColor: '#ffd257', bgColor: '#ffaa22', height: 16, bgAlpha: 0.18, bordered: true },
                    { type: 'stats', left: 'Dropped By', right: 'Celestial Spire World Boss', leftColor: '#bfb2cf', rightColor: '#ffd257' },
                    { type: 'stats', left: 'Reforge Quality', right: 'Masterwork (100%)', leftColor: '#bfb2cf', rightColor: '#4ef095' },
                    { type: 'text', text: '"Forged from the crown of a fallen sun.\nOnly the worthy may bear its weight."', color: '#a89bbd', align: 'center', scale: 1, bold: false },
                ],
            };
        }
        if (key === 'mmo_freeform_mythic') {
            return {
                id: 'mmo_chrono_breaker', name: 'Chrono Breaker', material: 'netherite_sword', itemModel: '', mmoRule: 'SWORD:CHRONO_BREAKER', glint: true, export9Slice: false,
                box: { width: 244, minHeight: 168, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#141020', rim: '#5e4326', accent: '#ffaa22', text: '#ffffff', label: '#b9acc9', card: '#1f1630', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'SWORD', itemId: 'CHRONO_BREAKER', tier: 'MYTHICAL', requiredLevel: '80',
                    attackDamage: '245', critChance: '30', attackSpeed: '1.6', maxHealth: '40',
                    abilityType: 'ARCANE_RIFT', abilityMode: 'RIGHT_CLICK', abilityCooldown: '14', abilityMana: '45', abilityDamage: '190',
                    loreText: 'Shatters time on 3rd strike.\nSlows all foes in 5 blocks.',
                },
                placeholders: {
                    level: { source: 'MMO:UPGRADE_LEVEL', preview: '9' },
                    tier: { source: 'MMO:TIER', preview: 'MYTHICAL' },
                    reqlvl: { source: 'MMO:REQUIRED_LEVEL', preview: '80' },
                    damage: { source: 'MMO:ATTACK_DAMAGE', preview: '245' },
                    crit: { source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '30' },
                    speed: { source: 'MMO:ATTACK_SPEED', preview: '1.6' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Arcane Rift' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '14s' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                },
                blocks: [
                    { type: 'box', w: 62, h: 62, bgColor: '#1f1630', bgAlpha: 0.92, borderColor: '#ffaa22', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 10, fy: 12 },
                    { type: 'image', icon: 'sword', iconDataUrl: '', iconUseSprite: false, iconSize: 48, iconFrame: false, iconFx: 'shimmer', free: true, fx: 17, fy: 19 },
                    { type: 'text', text: 'CHRONO +{level}', color: '#ffd257', align: 'left', scale: 2, bold: true, free: true, fx: 80, fy: 13, fw: 154 },
                    { type: 'text', text: 'MMOItems · Mythic Greatsword', color: '#d4c3e8', align: 'left', scale: 1, bold: false, free: true, fx: 80, fy: 32, fw: 154 },
                    { type: 'text', text: '★★★★★', color: '#ffaa22', align: 'left', scale: 1, bold: false, free: true, fx: 80, fy: 44, fw: 154 },
                    { type: 'box', w: 72, h: 15, bgColor: '#ffaa22', bgAlpha: 0.22, borderColor: '#ffaa22', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 80, fy: 58 },
                    { type: 'text', text: '{tier}', color: '#ffd257', align: 'center', scale: 1, bold: true, free: true, fx: 82, fy: 62, fw: 68 },
                    { type: 'box', w: 76, h: 15, bgColor: '#55e8ff', bgAlpha: 0.16, borderColor: '#55e8ff', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 158, fy: 58 },
                    { type: 'text', text: 'REQ LV {reqlvl}', color: '#8cf2ff', align: 'center', scale: 1, bold: false, free: true, fx: 160, fy: 62, fw: 72 },
                    { type: 'box', w: 72, h: 30, bgColor: '#1f1630', bgAlpha: 0.88, borderColor: '#4c3869', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 10, fy: 82 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{damage}', label: 'Attack', color: '#ffffff' }], free: true, fx: 12, fy: 85, fw: 68 },
                    { type: 'box', w: 72, h: 30, bgColor: '#1f1630', bgAlpha: 0.88, borderColor: '#4c3869', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 86, fy: 82 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{crit}%', label: 'Crit', color: '#ffd257' }], free: true, fx: 88, fy: 85, fw: 68 },
                    { type: 'box', w: 72, h: 30, bgColor: '#1f1630', bgAlpha: 0.88, borderColor: '#4c3869', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 162, fy: 82 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{speed}', label: 'Speed', color: '#8cf2ff' }], free: true, fx: 164, fy: 85, fw: 68 },
                    { type: 'banner', left: 'Skill: {ab_name}', right: 'CD {ab_cd}', textColor: '#ffd257', bgColor: '#ffaa22', height: 16, bgAlpha: 0.18, bordered: true, free: true, fx: 10, fy: 118, fw: 224 },
                    { type: 'text', text: '{lore1}', color: '#b4a8c8', align: 'center', scale: 1, bold: false, free: true, fx: 10, fy: 142, fw: 224 },
                ],
            };
        }
        if (key === 'mmo_assassin_dagger') {
            return {
                id: 'mmo_shadowfang_dagger', name: 'Shadowfang', material: 'iron_sword', itemModel: '', mmoRule: 'DAGGER:SHADOWFANG', glint: true, export9Slice: false,
                box: { width: 222, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'obsidian_rune', sliceBorder: 6, bg: '#110a1c', rim: '#58308c', accent: '#d97dff', text: '#f7f0ff', label: '#b49ed1', card: '#1b102b', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'DAGGER', itemId: 'SHADOWFANG', tier: 'EPIC', requiredLevel: '55',
                    attackDamage: '112', critChance: '42', attackSpeed: '2.4', maxHealth: '',
                    abilityType: 'SHADOW_VEIL', abilityMode: 'SHIFT_RIGHT_CLICK', abilityCooldown: '9', abilityMana: '25', abilityDamage: '145',
                    loreText: 'Blink behind target & backstab.\nGrants 3s stealth on kill.',
                },
                placeholders: {
                    level: { source: 'MMO:UPGRADE_LEVEL', preview: '6' },
                    damage: { source: 'MMO:ATTACK_DAMAGE', preview: '112' },
                    crit: { source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '42' },
                    move: { source: 'MMO:MOVEMENT_SPEED', preview: '+15%' },
                    life: { source: 'MMO:LIFESTEAL', preview: '12%' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Shadow Veil' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '9s' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                    lore2: { source: 'MMO:LORE_2', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'right', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'Shadowfang +{level}', titleColor: '#e099ff', titleLarge: false, titleBold: true, subtitle: 'Epic · Assassin Dagger', subColor: '#b49ed1', stars: 4 },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: '{damage}', label: 'Damage', color: '#ffffff' }, { val: '{crit}%', label: 'Crit %', color: '#e099ff' }, { val: '{move}', label: 'Speed', color: '#55e8ff' }, { val: '{life}', label: 'Leech', color: '#ff6b81' }] },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#e099ff', rightTag: 'CD {ab_cd}', subtitle: 'Shift + Right-Click · 25 Mana', body: '{lore1}\n{lore2}', edgeColor: '#8d4cd9', bgColor: '' },
                    { type: 'banner', left: 'Class: Assassin', right: 'Backstab ×1.8', textColor: '#e5bfff', bgColor: '#7a3ec4', height: 15, bgAlpha: 0.2, bordered: false },
                ],
            };
        }
        if (key === 'mmo_ranger_bow') {
            return {
                id: 'mmo_stormweaver_bow', name: 'Stormweaver Bow', material: 'bow', itemModel: '', mmoRule: 'BOW:STORMWEAVER_BOW', glint: true, export9Slice: false,
                box: { width: 222, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'emerald_vine', sliceBorder: 6, bg: '#0c1a14', rim: '#266146', accent: '#4ef095', text: '#f0fff6', label: '#96c9ad', card: '#12261d', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'BOW', itemId: 'STORMWEAVER_BOW', tier: 'LEGENDARY', requiredLevel: '65',
                    attackDamage: '156', critChance: '36', attackSpeed: '1.7', maxHealth: '',
                    abilityType: 'LIGHTNING_BEAM', abilityMode: 'RIGHT_CLICK', abilityCooldown: '12', abilityMana: '35', abilityDamage: '120',
                    loreText: 'Arrows arc lightning to 3 foes.\nBonus +20% damage in rain.',
                },
                placeholders: {
                    tier: { source: 'MMO:TIER', preview: 'LEGENDARY' },
                    damage: { source: 'MMO:ATTACK_DAMAGE', preview: '156' },
                    crit: { source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '36' },
                    speed: { source: 'MMO:ATTACK_SPEED', preview: '1.7' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Lightning Beam' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '12s' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                    lore2: { source: 'MMO:LORE_2', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'bow', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: 'Stormweaver Bow', titleColor: '#4ef095', titleLarge: false, titleBold: true, subtitle: '{tier} · Ranger Longbow', subColor: '#96c9ad', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{damage}', label: 'Bow Dmg', color: '#ffffff' }, { val: '{crit}%', label: 'Crit', color: '#4ef095' }, { val: '{speed}', label: 'Draw Spd', color: '#8cf2ff' }] },
                    { type: 'gems', items: '#4ef095:Storm Jade, #55e8ff:Volt Crystal, #4c6356:Empty' },
                    { type: 'card', icon: 'bow', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#4ef095', rightTag: 'CD {ab_cd}', subtitle: 'Right-Click · 35 Mana', body: '{lore1}\n{lore2}', edgeColor: '#34a867', bgColor: '' },
                ],
            };
        }
        if (key === 'mmo_berserker_axe') {
            return {
                id: 'mmo_doombringer_axe', name: 'Doombringer Axe', material: 'netherite_axe', itemModel: '', mmoRule: 'AXE:DOOMBRINGER_AXE', glint: true, export9Slice: false,
                box: { width: 222, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'crimson_rivet', sliceBorder: 6, bg: '#1a0b10', rim: '#6b2638', accent: '#ff4d63', text: '#ffffff', label: '#cfa3ab', card: '#261118', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'AXE', itemId: 'DOOMBRINGER_AXE', tier: 'MYTHICAL', requiredLevel: '70',
                    attackDamage: '290', critChance: '22', attackSpeed: '0.9', maxHealth: '80',
                    abilityType: 'EARTHQUAKE', abilityMode: 'RIGHT_CLICK', abilityCooldown: '14', abilityMana: '30', abilityDamage: '210',
                    loreText: 'Shatters ground in 5-block AoE.\nHeals 20% of cleave damage.',
                },
                placeholders: {
                    damage: { source: 'MMO:ATTACK_DAMAGE', preview: '290' },
                    life: { source: 'MMO:LIFESTEAL', preview: '20%' },
                    crit: { source: 'MMO:CRITICAL_STRIKE_CHANCE', preview: '22' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Earthquake' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '14s' },
                    soul: { source: 'MMO:SOULBOUND', preview: 'Soulbound' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'top', iconDataUrl: '', iconSize: 40, iconFrame: true, iconFx: 'flicker', title: 'Doombringer', titleColor: '#ff4d63', titleLarge: true, titleBold: true, subtitle: 'Mythic · Berserker Greataxe', subColor: '#cfa3ab', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{damage}', label: 'Cleave', color: '#ff4d63' }, { val: '{life}', label: 'Lifesteal', color: '#ffffff' }, { val: '{crit}%', label: 'Crit', color: '#ffd257' }] },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#ff6b81', rightTag: 'CD {ab_cd}', subtitle: 'Right-Click · 30 Mana', body: '{lore1}', edgeColor: '#d93850', bgColor: '' },
                    { type: 'banner', left: 'Berserker Raid Weapon', right: '{soul}', textColor: '#ff99a6', bgColor: '#ff4d63', height: 15, bgAlpha: 0.2, bordered: true },
                ],
            };
        }
        if (key === 'mmo_armor_set') {
            return {
                id: 'mmo_valkyrie_plate', name: 'Valkyrie Chestplate', material: 'diamond_chestplate', itemModel: '', mmoRule: 'ARMOR:VALKYRIE_CHESTPLATE', glint: true, export9Slice: false,
                box: { width: 224, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'frost_crystal', sliceBorder: 6, bg: '#0c1724', rim: '#2b5575', accent: '#55e8ff', text: '#eefaff', label: '#97bed1', card: '#122233', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'ARMOR', itemId: 'VALKYRIE_CHESTPLATE', tier: 'LEGENDARY', requiredLevel: '60',
                    attackDamage: '', critChance: '', attackSpeed: '', maxHealth: '320',
                    abilityType: 'FROZEN_AURA', abilityMode: 'ON_HIT', abilityCooldown: '18', abilityMana: '20', abilityDamage: '65',
                    loreText: 'Freezes attackers below 40% HP.\nPart of the Valkyrie Raid Set.',
                },
                placeholders: {
                    def: { source: 'MMO:DEFENSE', preview: '+58' },
                    hp: { source: 'MMO:MAX_HEALTH', preview: '+320' },
                    armor: { source: 'MMO:ARMOR', preview: '16' },
                    set: { source: 'MMO:ITEM_SET', preview: 'Valkyrie Set' },
                    dur: { source: 'MMO:DURABILITY', preview: '680/800' },
                    reqlvl: { source: 'MMO:REQUIRED_LEVEL', preview: '60' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Frozen Aura' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'helm', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: 'Valkyrie Plate', titleColor: '#55e8ff', titleLarge: false, titleBold: true, subtitle: 'Legendary · Lv.{reqlvl} Armor', subColor: '#97bed1', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{def}', label: 'Defense', color: '#ffffff' }, { val: '{hp}', label: 'Health', color: '#4ef095' }, { val: '{armor}', label: 'Armor', color: '#55e8ff' }] },
                    { type: 'gems', items: '#55e8ff:Glacier Core, #4ef095:Vitality Gem, #4c6475:Empty' },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#55e8ff', rightTag: 'On Hit', subtitle: 'Passive Guard · CD 18s', body: '{lore1}', edgeColor: '#3ea8d9', bgColor: '' },
                    { type: 'stats', left: 'Set: {set}', right: 'Dur: {dur}', leftColor: '#8cf2ff', rightColor: '#97bed1' },
                ],
            };
        }
        if (key === 'mmo_ring_accessory') {
            return {
                id: 'mmo_ring_eternity', name: 'Ring of Eternity', material: 'gold_nugget', itemModel: '', mmoRule: 'ACCESSORY:RING_OF_ETERNITY', glint: true, export9Slice: false,
                box: { width: 218, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#181122', rim: '#5e4326', accent: '#ffd257', text: '#ffffff', label: '#c4b4d4', card: '#221830', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'ACCESSORY', itemId: 'RING_OF_ETERNITY', tier: 'MYTHICAL', requiredLevel: '75',
                    attackDamage: '', critChance: '12', attackSpeed: '', maxHealth: '100',
                    abilityType: 'MAGICAL_SHIELD', abilityMode: 'SNEAK', abilityCooldown: '30', abilityMana: '40', abilityDamage: '0',
                    loreText: 'Reduces all skill cooldowns globally.\nEquippable in Ring / Trinket slot.',
                },
                placeholders: {
                    skill: { source: 'MMO:SKILL_DAMAGE', preview: '+18%' },
                    cdr: { source: 'MMO:COOLDOWN_REDUCTION', preview: '14%' },
                    mana: { source: 'MMO:MAX_MANA', preview: '+90' },
                    move: { source: 'MMO:MOVEMENT_SPEED', preview: '+8%' },
                    soul: { source: 'MMO:SOULBOUND', preview: 'Soulbound' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                    lore2: { source: 'MMO:LORE_2', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'coin', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'Ring of Eternity', titleColor: '#ffd257', titleLarge: false, titleBold: true, subtitle: 'Mythic · Ring Accessory', subColor: '#c4b4d4', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: '{skill}', label: 'Skill Dmg', color: '#ffd257' }, { val: '{cdr}', label: 'CDR', color: '#55e8ff' }, { val: '{mana}', label: 'Mana', color: '#c97dff' }, { val: '{move}', label: 'Speed', color: '#4ef095' }] },
                    { type: 'divider', color: '#5e4326' },
                    { type: 'text', text: '{lore1}\n{lore2}', color: '#e6daf2', align: 'left', scale: 1, bold: false },
                    { type: 'banner', left: 'Slot: Ring / Trinket', right: '{soul}', textColor: '#ffd257', bgColor: '#ffaa22', height: 15, bgAlpha: 0.18, bordered: true },
                ],
            };
        }
        if (key === 'mmo_mining_tool') {
            return {
                id: 'mmo_titan_pickaxe', name: 'Titan Relic Pickaxe', material: 'netherite_pickaxe', itemModel: '', mmoRule: 'TOOL:TITAN_PICKAXE', glint: true, export9Slice: false,
                box: { width: 222, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'ore_dark', sliceBorder: 5, bg: '#181a1f', rim: '#454a54', accent: '#55e8ff', text: '#ffffff', label: '#a8b0bf', card: '#22252c', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'TOOL', itemId: 'TITAN_PICKAXE', tier: 'EPIC', requiredLevel: '40',
                    attackDamage: '42', critChance: '', attackSpeed: '1.2', maxHealth: '',
                    abilityType: 'SHOCKWAVE', abilityMode: 'RIGHT_CLICK', abilityCooldown: '20', abilityMana: '15', abilityDamage: '0',
                    loreText: 'Mines 3x3 stone & entire ore veins.\nAuto-smelts iron and gold ores.',
                },
                placeholders: {
                    level: { source: 'MMO:UPGRADE_LEVEL', preview: '8' },
                    dur: { source: 'MMO:DURABILITY', preview: '1850/2000' },
                    reqlvl: { source: 'MMO:REQUIRED_LEVEL', preview: '40' },
                    owner: { source: '%player_name%', preview: 'Steve' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Shockwave' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '20s' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                    lore2: { source: 'MMO:LORE_2', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'Titan Pickaxe +{level}', titleColor: '#55e8ff', titleLarge: false, titleBold: true, subtitle: 'Epic · Relic Mining Tool', subColor: '#a8b0bf', stars: 4 },
                    { type: 'stats', left: 'Durability', right: '{dur}', leftColor: '#a8b0bf', rightColor: '#4ef095' },
                    { type: 'stats', left: 'Required Level', right: 'Lv.{reqlvl}', leftColor: '#a8b0bf', rightColor: '#ffd257' },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#55e8ff', rightTag: 'CD {ab_cd}', subtitle: 'Right-Click · 15 Mana', body: '{lore1}\n{lore2}', edgeColor: '#4ca6cc', bgColor: '' },
                    { type: 'banner', left: 'Miner: {owner}', right: 'Auto-Smelt', textColor: '#8cf2ff', bgColor: '#55e8ff', height: 15, bgAlpha: 0.16, bordered: false },
                ],
            };
        }
        if (key === 'mmo_consumable_scroll') {
            return {
                id: 'mmo_scroll_rebirth', name: 'Scroll of Rebirth', material: 'paper', itemModel: '', mmoRule: 'CONSUMABLE:SCROLL_OF_REBIRTH', glint: true, export9Slice: false,
                box: { width: 214, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'parchment', sliceBorder: 6, bg: '#23160d', rim: '#784c26', accent: '#f0b65c', text: '#fff2e6', label: '#d4b48c', card: '#2e1b10', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'CONSUMABLE', itemId: 'SCROLL_OF_REBIRTH', tier: 'RARE', requiredLevel: '25',
                    attackDamage: '', critChance: '', attackSpeed: '', maxHealth: '',
                    abilityType: 'GRAND_HEAL', abilityMode: 'RIGHT_CLICK', abilityCooldown: '60', abilityMana: '10', abilityDamage: '0',
                    loreText: 'Restores 100% HP to nearby party.\nConsumed upon activation.',
                },
                placeholders: {
                    tier: { source: 'MMO:TIER', preview: 'RARE' },
                    reqlvl: { source: 'MMO:REQUIRED_LEVEL', preview: '25' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Grand Heal' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '60s' },
                    ab_mana: { source: 'MMO:ABILITY_1_MANA', preview: '10' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                    lore2: { source: 'MMO:LORE_2', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'potion', iconPos: 'top', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: 'Scroll of Rebirth', titleColor: '#ffd257', titleLarge: false, titleBold: true, subtitle: '{tier} · Dungeon Consumable', subColor: '#d4b48c', stars: 3 },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#4ef095', rightTag: 'CD {ab_cd}', subtitle: 'Right-Click · {ab_mana} Mana', body: '{lore1}\n{lore2}', edgeColor: '#c98a38', bgColor: '' },
                    { type: 'banner', left: 'Req Level: {reqlvl}', right: 'Single Use', textColor: '#f6d299', bgColor: '#b8742a', height: 15, bgAlpha: 0.22, bordered: true },
                ],
            };
        }
        if (key === 'mmo_arcane_staff') {
            return {
                id: 'mmo_astral_scepter', name: 'Astral Scepter', material: 'blaze_rod', itemModel: '', mmoRule: 'STAFF:ASTRAL_SCEPTER', glint: true, export9Slice: false,
                box: { width: 222, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'obsidian_rune', sliceBorder: 6, bg: '#140c21', rim: '#58308c', accent: '#c97dff', text: '#f7f0ff', label: '#b49ed1', card: '#1f1333', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'STAFF', itemId: 'ASTRAL_SCEPTER', tier: 'MYTHICAL', requiredLevel: '75',
                    attackDamage: '96', critChance: '18', attackSpeed: '1.1', maxHealth: '',
                    abilityType: 'ARCANE_RIFT', abilityMode: 'RIGHT_CLICK', abilityCooldown: '10', abilityMana: '55', abilityDamage: '140',
                    loreText: 'Channels the void between stars.\nRestores 12 mana on critical hit.',
                },
                placeholders: {
                    magic: { source: 'MMO:MAGIC_DAMAGE', preview: '140' },
                    mana: { source: 'MMO:MAX_MANA', preview: '+120' },
                    cdr: { source: 'MMO:COOLDOWN_REDUCTION', preview: '15%' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Arcane Rift' },
                    ab_cd: { source: 'MMO:ABILITY_1_CD', preview: '10s' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'staff', iconPos: 'top', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: 'Astral Scepter', titleColor: '#d99bff', titleLarge: false, titleBold: true, subtitle: 'Mythic · Arcane Staff', subColor: '#b49ed1', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{magic}', label: 'Magic Dmg', color: '#d99bff' }, { val: '{mana}', label: 'Max Mana', color: '#55e8ff' }, { val: '{cdr}', label: 'Cooldown', color: '#ffffff' }] },
                    { type: 'gems', items: '#c97dff:Void Star, #55e8ff:Mana Gem, #5e5970:Empty' },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: '{ab_name}', titleColor: '#d99bff', rightTag: 'CD {ab_cd}', subtitle: 'Right-Click · 55 Mana', body: '{lore1}', edgeColor: '#9c54e8', bgColor: '' },
                ],
            };
        }
        if (key === 'mmo_paladin_shield') {
            return {
                id: 'mmo_aegis_bastion', name: 'Aegis Bastion', material: 'shield', itemModel: '', mmoRule: 'SHIELD:AEGIS_BASTION', glint: true, export9Slice: false,
                box: { width: 228, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'crimson_rivet', sliceBorder: 6, bg: '#1a0b10', rim: '#6b2638', accent: '#ff5c73', text: '#fff0f2', label: '#cfa3ab', card: '#261118', shadow: true },
                mmoItem: {
                    enabled: true, itemType: 'SHIELD', itemId: 'AEGIS_BASTION', tier: 'LEGENDARY', requiredLevel: '65',
                    attackDamage: '', critChance: '', attackSpeed: '', maxHealth: '240',
                    abilityType: 'HUMAN_SHIELD', abilityMode: 'SHIFT_RIGHT_CLICK', abilityCooldown: '22', abilityMana: '35', abilityDamage: '0',
                    loreText: 'Absorbs 40% incoming raid damage.\nGrants allies knockback immunity.',
                },
                placeholders: {
                    def: { source: 'MMO:DEFENSE', preview: '+68' },
                    hp: { source: 'MMO:MAX_HEALTH', preview: '+240' },
                    armor: { source: 'MMO:ARMOR', preview: '18' },
                    dur: { source: 'MMO:DURABILITY', preview: '420/500' },
                    ab_name: { source: 'MMO:ABILITY_1', preview: 'Human Shield' },
                    lore1: { source: 'MMO:LORE_1', preview: '' },
                },
                blocks: [
                    { type: 'header', icon: 'helm', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'pulse', title: 'Aegis Bastion', titleColor: '#ff6b81', titleLarge: false, titleBold: true, subtitle: 'Legendary · Vanguard Shield', subColor: '#cfa3ab', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: '{def}', label: 'Defense', color: '#ffffff' }, { val: '{hp}', label: 'Health', color: '#ff6b81' }, { val: '{armor}', label: 'Armor', color: '#ffd257' }, { val: '85%', label: 'KB Res', color: '#8cf2ff' }] },
                    { type: 'card', icon: 'orb', iconPos: 'right', iconDataUrl: '', title: '{ab_name}', titleColor: '#ff6b81', rightTag: 'CD 22s', subtitle: 'Shift + Right-Click', body: '{lore1}', edgeColor: '#b8324b', bgColor: '' },
                    { type: 'stats', left: 'Durability', right: '{dur}', leftColor: '#cfa3ab', rightColor: '#ffffff' },
                ],
            };
        }
        if (key === 'papi_full_dossier') {
            return {
                id: 'papi_adventurer_dossier', name: 'Live RPG Full Dossier', material: 'nether_star', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 236, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'obsidian_rune', sliceBorder: 6, bg: '#120a1f', rim: '#58308c', accent: '#c97dff', text: '#f7f0ff', label: '#b8a3d4', card: '#1c1030', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    rank: { source: '%luckperms_primary_group_name%', preview: 'MVP+' },
                    cls: { source: '%mmocore_class%', preview: 'Paladin' },
                    lvl: { source: '%mmocore_level%', preview: '72' },
                    pct: { source: '%mmocore_level_percent%', preview: '81' },
                    hp: { source: '%mmocore_health%', preview: '480' },
                    mana: { source: '%mmocore_mana%', preview: '210' },
                    stam: { source: '%mmocore_stamina%', preview: '100' },
                    dmg: { source: '%mythiclib_stat_ATTACK_DAMAGE%', preview: '215' },
                    def: { source: '%mythiclib_stat_DEFENSE%', preview: '74' },
                    ping: { source: '%player_ping%', preview: '19' },
                    guild: { source: '%mmocore_guild_name%', preview: 'Kaizer' },
                    land: { source: '%lands_land_name%', preview: 'Frosthold' },
                    money: { source: '%vault_eco_balance_formatted%', preview: '64.5k' },
                    pts: { source: '%playerpoints_points_formatted%', preview: '1,400' },
                    kills: { source: '%statistic_player_kills%', preview: '188' },
                },
                blocks: [
                    { type: 'header', icon: 'orb', iconPos: 'left', iconDataUrl: '', iconSize: 40, iconFrame: true, iconFx: 'hue', title: '{name}', titleColor: '#e0a6ff', titleLarge: false, titleBold: true, subtitle: '[{rank}] {cls} · Lv.{lvl} ({pct}%)', subColor: '#b8a3d4', stars: 5 },
                    { type: 'divider', color: '#58308c' },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{hp}', label: 'Health', color: '#ff6b81' }, { val: '{mana}', label: 'Mana', color: '#55e8ff' }, { val: '{stam}', label: 'Stamina', color: '#4ef095' }] },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: '{dmg}', label: 'Attack', color: '#ffffff' }, { val: '{def}', label: 'Defense', color: '#ffd257' }, { val: '{ping}ms', label: 'Ping', color: '#4ef095' }] },
                    { type: 'banner', left: 'Guild: {guild} · Land: {land}', right: 'Live 1s', textColor: '#e5bfff', bgColor: '#7a3ec4', height: 16, bgAlpha: 0.22, bordered: true },
                    { type: 'bar', label: 'Season Pass', value: 19, max: 25, segments: 20, fillColor: '#c97dff', showNumbers: true },
                    { type: 'card', icon: 'coin', iconPos: 'left', iconDataUrl: '', title: 'Adventurer Ledger', titleColor: '#ffd257', rightTag: 'PAPI Live', subtitle: 'Economy · Points · PvP Record', body: '${money} · {pts} Pts · {kills} Kills', edgeColor: '#9c54e8', bgColor: '' },
                    { type: 'card', icon: 'helm', iconPos: 'left', iconDataUrl: '', title: 'Cross-Platform Status', titleColor: '#55e8ff', rightTag: 'Synced', subtitle: 'Java 1.21+ & Bedrock Geyser', body: 'All stats refresh automatically every &a1 second&r in inventory.', edgeColor: '#3ea8d9', bgColor: '#121c2e' },
                    { type: 'divider', color: '#58308c' },
                    { type: 'stats', left: 'Powered By', right: 'MMOCore · MythicLib · Vault', leftColor: '#b8a3d4', rightColor: '#e0a6ff' },
                    { type: 'stats', left: 'Realm Network', right: 'KaizerMC Survival RPG', leftColor: '#b8a3d4', rightColor: '#ffd257' },
                    { type: 'text', text: 'Hover this relic anytime to inspect your full\nlive RPG sheet across Java & Bedrock.', color: '#9f8ab8', align: 'center', scale: 1, bold: false },
                ],
            };
        }
        if (key === 'papi_mmocore_hero') {
            return {
                id: 'papi_mmocore_character', name: 'MMOCore Character Sheet', material: 'nether_star', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 228, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#151020', rim: '#5e4326', accent: '#ffaa22', text: '#ffffff', label: '#bfb2cf', card: '#1f172e', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    cls: { source: '%mmocore_class%', preview: 'Paladin' },
                    lvl: { source: '%mmocore_level%', preview: '68' },
                    pct: { source: '%mmocore_level_percent%', preview: '74' },
                    hp: { source: '%mmocore_health%', preview: '420' },
                    mana: { source: '%mmocore_mana%', preview: '185' },
                    stam: { source: '%mmocore_stamina%', preview: '100' },
                    sp: { source: '%mmocore_skill_points%', preview: '4' },
                    ap: { source: '%mmocore_attribute_points%', preview: '7' },
                    guild: { source: '%mmocore_guild_name%', preview: 'Sunbreakers' },
                },
                blocks: [
                    { type: 'header', icon: 'helm', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: '{name}', titleColor: '#ffd257', titleLarge: false, titleBold: true, subtitle: '{cls} · Lv.{lvl} ({pct}%)', subColor: '#bfb2cf', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{hp}', label: 'Health', color: '#ff6b81' }, { val: '{mana}', label: 'Mana', color: '#55e8ff' }, { val: '{stam}', label: 'Stamina', color: '#4ef095' }] },
                    { type: 'divider', color: '#5e4326' },
                    { type: 'stats', left: 'Skill Points', right: '{sp} pts', leftColor: '#bfb2cf', rightColor: '#ffd257' },
                    { type: 'stats', left: 'Attribute Points', right: '{ap} pts', leftColor: '#bfb2cf', rightColor: '#8cf2ff' },
                    { type: 'banner', left: 'Guild: {guild}', right: 'MMOCore Live', textColor: '#ffd257', bgColor: '#ffaa22', height: 15, bgAlpha: 0.18, bordered: true },
                ],
            };
        }
        if (key === 'papi_mmocore_guild') {
            return {
                id: 'papi_mmocore_guild_card', name: 'MMOCore Guild & Quest', material: 'white_banner', itemModel: '', mmoRule: '', glint: false, export9Slice: false,
                box: { width: 226, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'obsidian_rune', sliceBorder: 6, bg: '#130b21', rim: '#58308c', accent: '#c97dff', text: '#f7f0ff', label: '#b49ed1', card: '#1e1233', shadow: true },
                placeholders: {
                    tag: { source: '%mmocore_guild_tag%', preview: 'KZR' },
                    guild: { source: '%mmocore_guild_name%', preview: 'Kaizer Order' },
                    leader: { source: '%mmocore_guild_leader%', preview: 'ToMZanG' },
                    online: { source: '%mmocore_guild_online_members%', preview: '9' },
                    members: { source: '%mmocore_guild_members%', preview: '24' },
                    party: { source: '%mmocore_party_count%', preview: '4' },
                    friends: { source: '%mmocore_online_friends%', preview: '6' },
                    quest: { source: '%mmocore_quest%', preview: 'Dragon Hunt' },
                    qprog: { source: '%mmocore_quest_progress%', preview: '7/10' },
                    qobj: { source: '%mmocore_quest_objective%', preview: 'Slay 10 Obsidian Wyverns' },
                },
                blocks: [
                    { type: 'header', icon: 'orb', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'pulse', title: '[{tag}] {guild}', titleColor: '#d99bff', titleLarge: false, titleBold: true, subtitle: 'Leader: {leader}', subColor: '#b49ed1', stars: 0 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{online}/{members}', label: 'Guild On', color: '#4ef095' }, { val: '{party}', label: 'Party', color: '#55e8ff' }, { val: '{friends}', label: 'Friends', color: '#ffd257' }] },
                    { type: 'card', icon: 'sword', iconPos: 'left', iconDataUrl: '', title: 'Quest: {quest}', titleColor: '#d99bff', rightTag: '{qprog}', subtitle: 'Active MMOCore Objective', body: '{qobj}', edgeColor: '#8d4cd9', bgColor: '' },
                ],
            };
        }
        if (key === 'papi_mmocore_prof') {
            return {
                id: 'papi_mmocore_professions', name: 'MMOCore Professions (XY)', material: 'anvil', itemModel: '', mmoRule: '', glint: false, export9Slice: false,
                box: { width: 244, minHeight: 158, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'tavern_wood', sliceBorder: 6, bg: '#21140b', rim: '#784c26', accent: '#f0b65c', text: '#fff2e0', label: '#cfa982', card: '#2d1c10', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    cls: { source: '%mmocore_class%', preview: 'Blacksmith' },
                    lvl: { source: '%mmocore_level%', preview: '54' },
                    mine: { source: '%mmocore_profession_mining%', preview: '42' },
                    fish: { source: '%mmocore_profession_fishing%', preview: '28' },
                    alch: { source: '%mmocore_profession_alchemy%', preview: '35' },
                    smith: { source: '%mmocore_profession_smithing%', preview: '60' },
                    sk1: { source: '%mmocore_bound_1%', preview: 'Fireball' },
                    sk2: { source: '%mmocore_bound_2%', preview: 'Leap' },
                },
                blocks: [
                    { type: 'box', w: 42, h: 42, bgColor: '#2d1c10', bgAlpha: 0.95, borderColor: '#f0b65c', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 10, fy: 10 },
                    { type: 'image', icon: 'coin', iconDataUrl: '', iconUseSprite: true, iconSize: 32, iconFrame: false, iconFx: 'shimmer', free: true, fx: 15, fy: 15 },
                    { type: 'text', text: '{name}', color: '#ffd27a', align: 'left', scale: 2, bold: true, free: true, fx: 60, fy: 12, fw: 172 },
                    { type: 'text', text: '{cls} · Lv.{lvl}', color: '#cfa982', align: 'left', scale: 1, bold: false, free: true, fx: 60, fy: 32, fw: 172 },
                    { type: 'box', w: 108, h: 28, bgColor: '#2d1c10', bgAlpha: 0.9, borderColor: '#784c26', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 10, fy: 60 },
                    { type: 'stats', left: 'Mining', right: 'Lv.{mine}', leftColor: '#cfa982', rightColor: '#55e8ff', free: true, fx: 16, fy: 69, fw: 96 },
                    { type: 'box', w: 108, h: 28, bgColor: '#2d1c10', bgAlpha: 0.9, borderColor: '#784c26', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 126, fy: 60 },
                    { type: 'stats', left: 'Fishing', right: 'Lv.{fish}', leftColor: '#cfa982', rightColor: '#4ef095', free: true, fx: 132, fy: 69, fw: 96 },
                    { type: 'box', w: 108, h: 28, bgColor: '#2d1c10', bgAlpha: 0.9, borderColor: '#784c26', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 10, fy: 94 },
                    { type: 'stats', left: 'Alchemy', right: 'Lv.{alch}', leftColor: '#cfa982', rightColor: '#d99bff', free: true, fx: 16, fy: 103, fw: 96 },
                    { type: 'box', w: 108, h: 28, bgColor: '#2d1c10', bgAlpha: 0.9, borderColor: '#784c26', borderWidth: 1, iconDataUrl: '', sliceBorder: 4, free: true, fx: 126, fy: 94 },
                    { type: 'stats', left: 'Smithing', right: 'Lv.{smith}', leftColor: '#cfa982', rightColor: '#ffaa22', free: true, fx: 132, fy: 103, fw: 96 },
                    { type: 'banner', left: 'Slot 1: {sk1}', right: 'Slot 2: {sk2}', textColor: '#ffd27a', bgColor: '#b8742a', height: 16, bgAlpha: 0.24, bordered: true, free: true, fx: 10, fy: 130, fw: 224 },
                ],
            };
        }
        if (key === 'papi_mythiclib') {
            return {
                id: 'papi_mythiclib_combat', name: 'MythicLib Combat Stats', material: 'blaze_powder', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 224, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'crimson_rivet', sliceBorder: 6, bg: '#1a0b10', rim: '#6b2638', accent: '#ff5c73', text: '#fff0f2', label: '#cfa3ab', card: '#261118', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    dmg: { source: '%mythiclib_stat_ATTACK_DAMAGE%', preview: '184' },
                    crit: { source: '%mythiclib_stat_CRITICAL_STRIKE_CHANCE%', preview: '28' },
                    def: { source: '%mythiclib_stat_DEFENSE%', preview: '64' },
                    dr: { source: '%mythiclib_defense_damage_reduction%', preview: '39' },
                    mana: { source: '%mythiclib_mana%', preview: '140' },
                    stam: { source: '%mythiclib_stamina%', preview: '85' },
                    combat: { source: '%mmocore_in_combat%', preview: 'Safe' },
                },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'flicker', title: '{name}', titleColor: '#ff6b81', titleLarge: false, titleBold: true, subtitle: 'MythicLib Live Combat Sheet', subColor: '#cfa3ab', stars: 0 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{dmg}', label: 'Attack', color: '#ffffff' }, { val: '{crit}%', label: 'Crit %', color: '#ffd257' }, { val: '{def}', label: 'Defense', color: '#55e8ff' }] },
                    { type: 'divider', color: '#6b2638' },
                    { type: 'stats', left: 'Damage Reduction', right: '{dr}%', leftColor: '#cfa3ab', rightColor: '#4ef095' },
                    { type: 'stats', left: 'Current Mana', right: '{mana}', leftColor: '#cfa3ab', rightColor: '#55e8ff' },
                    { type: 'stats', left: 'Current Stamina', right: '{stam}', leftColor: '#cfa3ab', rightColor: '#ffd257' },
                    { type: 'banner', left: 'MythicLib Engine', right: 'Combat: {combat}', textColor: '#ff99a6', bgColor: '#ff4d63', height: 15, bgAlpha: 0.2, bordered: true },
                ],
            };
        }
        if (key === 'papi_auraskills') {
            return {
                id: 'papi_auraskills_card', name: 'AuraSkills Power Card', material: 'experience_bottle', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 226, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'emerald_vine', sliceBorder: 6, bg: '#0c1a14', rim: '#266146', accent: '#4ef095', text: '#f0fff6', label: '#96c9ad', card: '#12261d', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    power: { source: '%auraskills_power%', preview: '312' },
                    rank: { source: '%auraskills_rank%', preview: '14' },
                    fight: { source: '%auraskills_fighting%', preview: '48' },
                    mine: { source: '%auraskills_mining%', preview: '55' },
                    farm: { source: '%auraskills_farming%', preview: '39' },
                    arch: { source: '%auraskills_archery%', preview: '41' },
                    hp: { source: '%auraskills_hp%', preview: '46' },
                    mana: { source: '%auraskills_mana_int%', preview: '120' },
                    mult: { source: '%auraskills_multiplier%', preview: '1.5' },
                },
                blocks: [
                    { type: 'header', icon: 'potion', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: '{name}', titleColor: '#4ef095', titleLarge: false, titleBold: true, subtitle: 'Power {power} · Rank #{rank}', subColor: '#96c9ad', stars: 4 },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: 'Lv.{fight}', label: 'Fighting', color: '#ff6b81' }, { val: 'Lv.{mine}', label: 'Mining', color: '#55e8ff' }, { val: 'Lv.{farm}', label: 'Farming', color: '#ffd257' }, { val: 'Lv.{arch}', label: 'Archery', color: '#4ef095' }] },
                    { type: 'banner', left: 'HP {hp} · Mana {mana}', right: 'XP ×{mult}', textColor: '#b7f5c2', bgColor: '#34a867', height: 15, bgAlpha: 0.22, bordered: true },
                ],
            };
        }
        if (key === 'papi_economy_vip') {
            return {
                id: 'papi_economy_wallet', name: 'VIP Rank & Multi-Wallet', material: 'gold_ingot', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 226, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#16101e', rim: '#6b4e24', accent: '#ffd257', text: '#ffffff', label: '#c9bed9', card: '#21182d', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    rank: { source: '%luckperms_primary_group_name%', preview: 'MVP+' },
                    money: { source: '%vault_eco_balance_formatted%', preview: '48.2k' },
                    points: { source: '%playerpoints_points_formatted%', preview: '1,250' },
                    gems: { source: '%coinsengine_balance_short_gems%', preview: '860' },
                    baltop: { source: '%essentials_baltop_rank%', preview: '7' },
                    jobs: { source: '%jobsr_user_totallevels%', preview: '92' },
                    world: { source: '%player_world%', preview: 'spawn' },
                },
                blocks: [
                    { type: 'header', icon: 'coin', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: '{name}', titleColor: '#ffd257', titleLarge: false, titleBold: true, subtitle: 'Rank: {rank}', subColor: '#c9bed9', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '${money}', label: 'Money', color: '#4ef095' }, { val: '{points}', label: 'Points', color: '#55e8ff' }, { val: '{gems}', label: 'Gems', color: '#d99bff' }] },
                    { type: 'divider', color: '#6b4e24' },
                    { type: 'stats', left: 'Baltop Rank', right: '#{baltop}', leftColor: '#c9bed9', rightColor: '#ffd257' },
                    { type: 'stats', left: 'Total Job Levels', right: 'Lv.{jobs}', leftColor: '#c9bed9', rightColor: '#8cf2ff' },
                    { type: 'banner', left: 'Multi-Currency Wallet', right: '{world}', textColor: '#ffd257', bgColor: '#ffaa22', height: 15, bgAlpha: 0.18, bordered: false },
                ],
            };
        }
        if (key === 'papi_lands_kingdom') {
            return {
                id: 'papi_lands_claim', name: 'Lands / Kingdom Claim', material: 'filled_map', itemModel: '', mmoRule: '', glint: false, export9Slice: false,
                box: { width: 226, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'frost_crystal', sliceBorder: 6, bg: '#0c1724', rim: '#2b5575', accent: '#55e8ff', text: '#eefaff', label: '#97bed1', card: '#122233', shadow: true },
                placeholders: {
                    land: { source: '%lands_land_name%', preview: 'Frosthold' },
                    role: { source: '%lands_land_role_name%', preview: 'King' },
                    lvl: { source: '%lands_land_level%', preview: '12' },
                    chunks: { source: '%lands_land_chunks%', preview: '48' },
                    maxc: { source: '%lands_land_chunks_max%', preview: '64' },
                    bank: { source: '%lands_land_balance_short%', preview: '120k' },
                    war: { source: '%lands_war_state%', preview: 'Peace' },
                    here: { source: '%lands_land_name_here%', preview: 'Frosthold' },
                    nation: { source: '%lands_nation_name%', preview: 'Northern Pact' },
                    owner: { source: '%lands_land_owner%', preview: 'Steve' },
                },
                blocks: [
                    { type: 'header', icon: 'helm', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: '{land}', titleColor: '#55e8ff', titleLarge: false, titleBold: true, subtitle: 'Role: {role} · Lv.{lvl}', subColor: '#97bed1', stars: 4 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{chunks}/{maxc}', label: 'Chunks', color: '#ffffff' }, { val: '${bank}', label: 'Treasury', color: '#ffd257' }, { val: '{war}', label: 'Status', color: '#4ef095' }] },
                    { type: 'divider', color: '#2b5575' },
                    { type: 'stats', left: 'Standing In', right: '{here}', leftColor: '#97bed1', rightColor: '#55e8ff' },
                    { type: 'stats', left: 'Nation', right: '{nation}', leftColor: '#97bed1', rightColor: '#eefaff' },
                    { type: 'banner', left: 'Lands Territory', right: 'Owner: {owner}', textColor: '#8cf2ff', bgColor: '#55e8ff', height: 15, bgAlpha: 0.16, bordered: true },
                ],
            };
        }
        if (key === 'papi_pvp_voter') {
            return {
                id: 'papi_pvp_stats_card', name: 'PvP Stats & Vote Streak', material: 'diamond_sword', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 224, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'ore_dark', sliceBorder: 5, bg: '#181a1f', rim: '#454a54', accent: '#4ef095', text: '#ffffff', label: '#a8b0bf', card: '#22252c', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    kills: { source: '%statistic_player_kills%', preview: '142' },
                    deaths: { source: '%statistic_deaths%', preview: '31' },
                    mobs: { source: '%statistic_mob_kills%', preview: '4.8k' },
                    hours: { source: '%statistic_hours_played%', preview: '126' },
                    streak: { source: '%VotingPlugin_DailyVoteStreak%', preview: '14' },
                    votes: { source: '%VotingPlugin_total%', preview: '89' },
                    vparty: { source: '%VotingPlugin_VotePartyVotesNeeded%', preview: '12' },
                },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: '{name}', titleColor: '#4ef095', titleLarge: false, titleBold: true, subtitle: 'Live Combat & Server Stats', subColor: '#a8b0bf', stars: 0 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{kills}', label: 'PvP Kills', color: '#ff6b81' }, { val: '{deaths}', label: 'Deaths', color: '#a8b0bf' }, { val: '{mobs}', label: 'Mob Kills', color: '#ffd257' }] },
                    { type: 'divider', color: '#454a54' },
                    { type: 'stats', left: 'Total Playtime', right: '{hours}h', leftColor: '#a8b0bf', rightColor: '#55e8ff' },
                    { type: 'stats', left: 'Daily Vote Streak', right: '{streak} days', leftColor: '#a8b0bf', rightColor: '#4ef095' },
                    { type: 'stats', left: 'Total Votes', right: '{votes}', leftColor: '#a8b0bf', rightColor: '#ffd257' },
                    { type: 'banner', left: 'VoteParty Countdown', right: '{vparty} left', textColor: '#b7f5c2', bgColor: '#4ef095', height: 15, bgAlpha: 0.16, bordered: true },
                ],
            };
        }
        if (key === 'live_player_badge') {
            return {
                id: 'live_player_card', name: 'Live Player Profile', material: 'nether_star', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 224, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'cyber_neon', sliceBorder: 6, bg: '#0c1824', rim: '#265c7a', accent: '#55e8ff', text: '#eefaff', label: '#8db8cc', card: '#112233', shadow: true },
                placeholders: {
                    name: { source: '%player_name%', preview: 'Steve' },
                    ping: { source: '%player_ping%', preview: '24' },
                    hp: { source: '%player_health_rounded%', preview: '20' },
                    xp: { source: '%player_level%', preview: '60' },
                    money: { source: '%vault_eco_balance_formatted%', preview: '12.5k' },
                    world: { source: '%player_world%', preview: 'world' },
                },
                blocks: [
                    { type: 'header', icon: 'orb', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'hue', title: '{name}', titleColor: '#55e8ff', titleLarge: false, titleBold: true, subtitle: 'Live PAPI Profile · 1s Sync', subColor: '#8db8cc', stars: 0 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '{ping}ms', label: 'Ping', color: '#4ef095' }, { val: '{hp}', label: 'Health', color: '#ff6b81' }, { val: '{xp}', label: 'XP Lv', color: '#ffd257' }] },
                    { type: 'divider', color: '#265c7a' },
                    { type: 'stats', left: 'Balance', right: '${money}', leftColor: '#8db8cc', rightColor: '#4ef095' },
                    { type: 'stats', left: 'Current World', right: '{world}', leftColor: '#8db8cc', rightColor: '#55e8ff' },
                    { type: 'banner', left: 'Java + Bedrock Live', right: 'KaizerCore', textColor: '#8cf2ff', bgColor: '#55e8ff', height: 15, bgAlpha: 0.16, bordered: true },
                ],
            };
        }
        if (key === 'frost_armor') {
            return {
                id: 'glacier_crown', name: 'Glacier Crown', material: 'diamond_helmet', itemModel: '', mmoRule: 'EPIC', glint: true, export9Slice: false,
                box: { width: 218, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'frost_crystal', sliceBorder: 6, bg: '#0d1722', rim: '#2b5575', accent: '#55e8ff', text: '#eefaff', label: '#97bed1', card: '#132233', shadow: true },
                blocks: [
                    { type: 'header', icon: 'helm', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: 'Glacier Crown', titleColor: '#55e8ff', titleLarge: false, titleBold: true, subtitle: 'Mythic · Frost Plate', subColor: '#97bed1', stars: 4 },
                    { type: 'big_stats', align: 'left', valScale: 2, cols: [{ val: '+42', label: 'Defense', color: '#ffffff' }, { val: '+180', label: 'Health', color: '#55e8ff' }, { val: '25%', label: 'Frost Res', color: '#ffffff' }] },
                    { type: 'gems', items: '#55e8ff:Ice Rune, #55e8ff:Ice Rune, #4c6475:Empty' },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: 'Permafrost Aura', titleColor: '#55e8ff', rightTag: 'Passive', subtitle: '4 block radius', body: 'Slows nearby enemies by &b35%&r and grants chill shield.', edgeColor: '#55e8ff', bgColor: '' },
                    { type: 'stats', left: 'Set Bonus (2/4)', right: '+15% Ice Damage', leftColor: '#97bed1', rightColor: '#55e8ff' },
                ],
            };
        }
        if (key === 'crimson_boss_axe') {
            return {
                id: 'bloodmoon_greataxe', name: 'Bloodmoon Greataxe', material: 'netherite_axe', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 222, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'crimson_rivet', sliceBorder: 6, bg: '#1a0b10', rim: '#6b2638', accent: '#ff4d63', text: '#ffffff', label: '#c9a0aa', card: '#241016', shadow: true },
                blocks: [
                    { type: 'header', icon: 'sword', iconPos: 'top', iconDataUrl: '', iconSize: 40, iconFrame: true, iconFx: 'flicker', title: 'Bloodmoon Axe', titleColor: '#ff4d63', titleLarge: true, titleBold: true, subtitle: 'World Boss Drop · Cursed', subColor: '#c9a0aa', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '310', label: 'Cleave Dmg', color: '#ff4d63' }, { val: '+22%', label: 'Lifesteal', color: '#ffffff' }] },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: 'Berserk Frenzy', titleColor: '#ff4d63', rightTag: 'CD 18s', subtitle: 'On Kill · Stacks 5×', body: 'Gain &c+15% Attack Speed&r and bleed nearby targets.', edgeColor: '#ff4d63', bgColor: '' },
                    { type: 'banner', left: 'Bloodmoon Citadel', right: 'Soulbound', textColor: '#ff8a99', bgColor: '#ff4d63', height: 15, bgAlpha: 0.2, bordered: true },
                ],
            };
        }
        if (key === 'emerald_bow') {
            return {
                id: 'sylvan_windbow', name: 'Sylvan Windbow', material: 'bow', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 220, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'emerald_vine', sliceBorder: 6, bg: '#0d1b15', rim: '#266146', accent: '#4ef095', text: '#f0fff6', label: '#96c9ad', card: '#13261d', shadow: true },
                blocks: [
                    { type: 'header', icon: 'bow', iconPos: 'right', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'Sylvan Windbow', titleColor: '#4ef095', titleLarge: false, titleBold: true, subtitle: 'Legendary · Ranger Longbow', subColor: '#96c9ad', stars: 5 },
                    { type: 'big_stats', align: 'center', valScale: 2, cols: [{ val: '128', label: 'Arrow Dmg', color: '#ffffff' }, { val: '34%', label: 'Crit', color: '#4ef095' }, { val: '1.8', label: 'Draw Spd', color: '#ffffff' }] },
                    { type: 'gems', items: '#4ef095:Wind Jade, #ffd257:Sun Amber, #4c6356:Empty' },
                    { type: 'card', icon: 'bow', iconPos: 'left', iconDataUrl: '', title: 'Gale Volley', titleColor: '#4ef095', rightTag: 'CD 8s', subtitle: 'Shift + Shoot', body: 'Fires &a3 piercing arrows&r that knock back enemies.', edgeColor: '#34a867', bgColor: '' },
                    { type: 'text', text: 'Carved from the Whispering Worldtree.', color: '#96c9ad', align: 'left', scale: 1, bold: false },
                ],
            };
        }
        if (key === 'daily_quest') {
            return {
                id: 'bakers_daily_card', name: "Baker's Daily Card", material: 'bread', itemModel: '', mmoRule: '', glint: false, export9Slice: false,
                box: { width: 214, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'tavern_wood', sliceBorder: 6, bg: '#23160d', rim: '#6b4728', accent: '#f0b65c', text: '#f6eadb', label: '#c9ac87', card: '#2e1d11', shadow: true },
                blocks: [
                    { type: 'header', icon: 'bread', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'Bake 12 loaves', titleColor: '#efbd78', titleLarge: false, titleBold: true, subtitle: 'Village Baker · Daily', subColor: '#c9ac87', stars: 0 },
                    { type: 'text', text: '"A warm loaf for every table."\n- Mabel, village baker', color: '#f6eadb', align: 'left', scale: 1, bold: false },
                    { type: 'bar', label: 'Baked', value: 7, max: 12, segments: 20, fillColor: '#e89b44', showNumbers: true },
                    { type: 'card', icon: 'coin', iconPos: 'left', iconDataUrl: '', title: 'Your reward', titleColor: '#f0b65c', rightTag: '', subtitle: 'Collect when complete', body: '&f&l60 coins &7· &f&l120 XP', edgeColor: '#8a5d34', bgColor: '' },
                    { type: 'banner', left: '5 more to bake', right: 'Resets daily', textColor: '#f0c992', bgColor: '#6b4728', height: 15, bgAlpha: 0.25, bordered: false },
                ],
            };
        }
        if (key === 'shop_crate') {
            return {
                id: 'void_crate_key', name: 'Void Crate Key', material: 'tripwire_hook', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 214, pad: 8, gap: 6, frame: 'rim', resScale: 2, panelPreset: 'obsidian_rune', sliceBorder: 6, bg: '#150d22', rim: '#58308c', accent: '#c97dff', text: '#f7f0ff', label: '#b49ed1', card: '#1f1333', shadow: true },
                blocks: [
                    { type: 'header', icon: 'orb', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'hue', title: 'Void Crate Key', titleColor: '#d99bff', titleLarge: false, titleBold: true, subtitle: 'Seasonal Crate · Limited', subColor: '#b49ed1', stars: 5 },
                    { type: 'text', text: 'Right-click the &dVoid Chest&r at /warp crates to unlock mythic cosmetics & weapons.', color: '#f0e6ff', align: 'left', scale: 1, bold: false },
                    { type: 'bar', label: 'Pity', value: 14, max: 20, segments: 16, fillColor: '#c97dff', showNumbers: true },
                    { type: 'divider', color: '#58308c' },
                    { type: 'stats', left: 'Mythic Drop Rate', right: '12.5%', leftColor: '#b49ed1', rightColor: '#d99bff' },
                    { type: 'banner', left: 'Tradeable', right: 'Season 4', textColor: '#e5bfff', bgColor: '#7a3ec4', height: 15, bgAlpha: 0.22, bordered: true },
                ],
            };
        }
        if (key === 'alchemy_potion') {
            return {
                id: 'elixir_of_phoenix', name: 'Elixir of Phoenix', material: 'potion', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 208, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'parchment', sliceBorder: 6, bg: '#23160d', rim: '#784c26', accent: '#ff8a3d', text: '#fff2e6', label: '#d4b48c', card: '#2e1b10', shadow: true },
                blocks: [
                    { type: 'header', icon: 'potion', iconPos: 'top', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'sparkle', title: 'Elixir of Phoenix', titleColor: '#ff9e4a', titleLarge: false, titleBold: true, subtitle: 'Mythic · Alchemical Brew', subColor: '#d4b48c', stars: 4 },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: '+100%', label: 'Instant HP', color: '#ff6b81' }, { val: '45s', label: 'Fire Proof', color: '#ffaa22' }, { val: '3 Uses', label: 'Charges', color: '#fff2e6' }] },
                    { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: 'Rebirth Flame', titleColor: '#ffaa22', rightTag: 'Consume', subtitle: 'Drink in combat', body: 'Clears all debuffs and shields &e80 HP&r for 10s.', edgeColor: '#c96f28', bgColor: '' },
                    { type: 'banner', left: 'Cooldown: 90s', right: 'Stackable', textColor: '#ffd299', bgColor: '#b85a1c', height: 15, bgAlpha: 0.22, bordered: false },
                ],
            };
        }
        if (key === 'pet_companion') {
            return {
                id: 'ember_dragon_pet', name: 'Ember Dragon Pet', material: 'dragon_egg', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
                box: { width: 222, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#18101c', rim: '#6b4226', accent: '#ff9933', text: '#ffffff', label: '#c4b0c9', card: '#221629', shadow: true },
                placeholders: {
                    owner: { source: '%player_name%', preview: 'Steve' },
                },
                blocks: [
                    { type: 'header', icon: 'orb', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'flicker', title: 'Ember Dragon [Lv.42]', titleColor: '#ffaa33', titleLarge: false, titleBold: true, subtitle: 'Legendary · Combat Pet', subColor: '#c4b0c9', stars: 5 },
                    { type: 'bar', label: 'Pet XP', value: 18, max: 25, segments: 18, fillColor: '#ff9933', showNumbers: true },
                    { type: 'big_stats', align: 'center', valScale: 1, cols: [{ val: '+12%', label: 'Melee Dmg', color: '#ff6b81' }, { val: '+8%', label: 'Move Spd', color: '#55e8ff' }, { val: '+15%', label: 'Mob XP', color: '#4ef095' }] },
                    { type: 'card', icon: 'coin', iconPos: 'left', iconDataUrl: '', title: 'Dragon Hoard', titleColor: '#ffd257', rightTag: 'Passive', subtitle: 'Active while summoned', body: 'Auto-collects nearby drops and boosts gold by &6+10%&r.', edgeColor: '#c48622', bgColor: '' },
                    { type: 'banner', left: 'Bonded to {owner}', right: 'Right-Click Summon', textColor: '#ffd285', bgColor: '#ff9933', height: 15, bgAlpha: 0.18, bordered: false },
                ],
            };
        }
        return {
            id: 'starfall_greatsword', name: 'Starfall Greatsword', material: 'netherite_sword', itemModel: '', mmoRule: '', glint: true, export9Slice: false,
            box: { width: 222, pad: 8, gap: 6, frame: 'band', resScale: 2, panelPreset: 'gold_ornate', sliceBorder: 6, bg: '#14101c', rim: '#3e2f54', accent: '#ffaa22', text: '#ffffff', label: '#a8a8b8', card: '#1b1526', shadow: true },
            blocks: [
                { type: 'header', icon: 'sword', iconPos: 'left', iconDataUrl: '', iconSize: 32, iconFrame: true, iconFx: 'shimmer', title: 'Starfall Greatsword', titleColor: '#ffaa22', titleLarge: false, titleBold: false, subtitle: 'Legendary · Obsidian', subColor: '#a8a8b8', stars: 5 },
                { type: 'big_stats', align: 'left', valScale: 2, cols: [{ val: '148', label: 'Damage', color: '#ffffff' }, { val: '18%', label: 'Crit Chance', color: '#ffaa22' }, { val: '0.8', label: 'Atk Speed', color: '#ffffff' }] },
                { type: 'banner', left: 'Level 60 Raid', right: 'Boss Drop', textColor: '#ffaa22', bgColor: '#ffaa22', height: 15, bgAlpha: 0.18, bordered: false },
                { type: 'card', icon: 'orb', iconPos: 'left', iconDataUrl: '', title: 'Dying Star', titleColor: '#ffaa22', rightTag: 'CD 16s', subtitle: 'Right-click · 40 mana', body: 'Slam foes within 4 blocks for &f&l220%&r weapon damage.\nBurns for 18 damage/s for 3s.', edgeColor: '#d98a22', bgColor: '' },
                { type: 'stats', left: 'Dropped by', right: 'The Last Sun', leftColor: '#ffffff', rightColor: '#ffaa22' },
                { type: 'text', text: 'Forged in a dying star.\nIts black edge still holds the heat.', color: '#a8a8b8', align: 'left', scale: 1, bold: false },
            ],
        };
    }

    /** Reads project JSON: one tooltip, a saved project file ({ name, data }) or several tooltips ({ docs: [...] }) */
    function readTooltips(raw, fallbackName) {
        const isObj = (v) => !!v && typeof v === 'object' && !Array.isArray(v);
        const wrapped = isObj(raw) && isObj(raw.data) ? raw : null;
        const src = wrapped ? wrapped.data : raw;
        const list = Array.isArray(src) ? src : (isObj(src) && Array.isArray(src.docs) ? src.docs : [src]);
        if (!list.length || !list.every(d => isObj(d) && Array.isArray(d.blocks))) {
            throw new Error('This JSON file does not look like a Tooltip Studio project (missing "blocks")');
        }
        const known = new Set(BLOCK_CATALOG.map(b => b.type));
        const str = (v, def) => (v == null ? def : String(v));
        return list.map((s) => {
            const base = makeTemplate('blank');
            const d = { ...base, ...deepClone(s), mode: 'card' };
            delete d._uid; delete d.kind;
            d.id = str(s.id, '').trim() || str((wrapped && wrapped.name) || fallbackName, '').trim().replace(/\s+/g, '_') || 'imported_tooltip';
            d.name = str(s.name, d.id);
            for (const k of ['material', 'itemModel', 'mmoRule']) d[k] = str(s[k], base[k]);
            d.box = { ...base.box, minHeight: 0, ...(isObj(s.box) ? d.box : {}) };
            for (const k of ['bg', 'rim', 'accent', 'text', 'label', 'card']) if (!/^#[0-9a-f]{6}$/i.test(d.box[k])) d.box[k] = base.box[k];
            for (const k of ['width', 'pad', 'gap']) if (!(Number(d.box[k]) > 0)) d.box[k] = base.box[k];
            d.blocks = d.blocks.filter(b => isObj(b) && known.has(b.type));
            for (const b of d.blocks) if (b.type === 'big_stats') b.cols = Array.isArray(b.cols) ? b.cols.filter(isObj) : [];
            if (!isObj(d.placeholders)) d.placeholders = {};
            if (!isObj(d.mmoItem)) delete d.mmoItem;
            else if (Array.isArray(d.mmoItem.abilities)) d.mmoItem.abilities = d.mmoItem.abilities.filter(isObj);
            return d;
        });
    }

    /* ---------- Colours, text runs and the size of text ---------- */

    function hexToRgb(h) {
        const clean = String(h || '#ffffff').replace('#', '');
        const v = parseInt(clean.length === 6 ? clean : 'ffffff', 16);
        return [(v >> 16) & 255, (v >> 8) & 255, v & 255];
    }

    function rgbToHex(c) { return '#' + c.map(v => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join(''); }

    function shadowOf(hex) { const [r, g, b] = hexToRgb(hex); return rgbToHex([(r & 0xFC) >> 2, (g & 0xFC) >> 2, (b & 0xFC) >> 2]); }

    function rgbaStr(hex, a) { const [r, g, b] = hexToRgb(hex); return `rgba(${r},${g},${b},${a})`; }

    /* Thai: marks belong to the letter before them, words have no spaces between them, and the letters come from a font
       of their own (ui/fonts). The widths are what Minecraft's ttf provider gives at size 9 and 18, oversample 4,
       U+0E01..U+0E5B: the card, the live text in game and the MCP server all use them. */
    const THAI_FONTS = {
        noto: {
            name: 'Noto Sans Thai', css: '"KzThai"',
            advances: {
                1: [
                5.25, 5, 5, 5.5, 5.5, 5.5, 4.75, 4.75, 5.5, 5, 5.25, 8, 8, 5.25, 5.25, 4.75, 5.75, 8, 8, 5.5, 5.75, 5.25, 5.5,
                5, 5.5, 5.5, 5.5, 5.75, 5.75, 6.25, 6.25, 5.25, 5.5, 5.5, 4.5, 5.25, 5.25, 5.25, 4.25, 5.75, 5.75, 5.25, 5.25, 6, 5, 5,
                4.75, 3, 0, 3.75, 3.5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 5.25, 2.5, 5, 3, 2.75, 2.75, 3.75,
                5.5, 0, 0, 0, 0, 0, 0, 0, 0, 5.25, 5, 5, 5.5, 5, 4.75, 4.75, 4.5, 6.5, 5.25, 4.75, 7, 8,
                ],
                2: [
                10.75, 10, 9.75, 11, 11.25, 10.75, 9.5, 9.75, 11, 10, 10, 16.25, 16.5, 11, 11, 10, 11.25, 16.5, 16.5, 11, 11.5, 11, 11,
                10, 11, 11, 11, 11.75, 11.75, 12.5, 12.25, 11, 11, 10.75, 8.75, 11, 10.5, 11, 9, 11.25, 11.5, 10.5, 10.5, 12, 10.25, 10,
                9.25, 6, 0, 7.25, 7.25, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 10.5, 5.25, 10.25, 5.75, 5.25, 5.5, 7.25,
                10.75, 0, 0, 0, 0, 0, 0, 0, 0, 10.75, 10.25, 10, 11, 10, 9.75, 9.75, 9.5, 13, 10.25, 9.25, 13.75, 15.75,
                ],
            },
        },
        mitr: {
            name: 'Mitr', css: '"KzMitr"',
            advances: {
                1: [
                5.75, 5.25, 5.25, 5.5, 5.5, 5.5, 5.5, 5.25, 5.25, 5.25, 5.25, 8.5, 8.75, 5.75, 5.75, 5.25, 5.5, 8.75, 8.5, 5.75, 5.75, 5.75, 5.5,
                5, 5.5, 5.75, 5.75, 5.75, 5.75, 6.25, 6.25, 5.75, 5.5, 5.5, 4.75, 5.75, 5.5, 5.75, 4.75, 5.5, 5.75, 5.5, 5.25, 6, 5.25, 5.25,
                4.75, 3, 0, 4, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 6, 2.75, 5.25, 3.25, 3.5, 3, 4,
                5, 0, 0, 0, 0, 0, 0, 0, 0, 5.5, 5.75, 5.75, 6.25, 5.75, 5.75, 5.75, 5.75, 7.25, 5.5, 5.75, 7.5, 10.5,
                ],
                2: [
                11.25, 10.25, 10.5, 11.25, 11.25, 10.75, 11, 10.5, 10.75, 10.5, 10.5, 17.25, 17.25, 11.5, 11.5, 10.75, 10.75, 17.75, 17.25, 11.75, 11.75, 11.25, 11,
                10, 11, 11.25, 11.25, 11.25, 11.25, 12.5, 12.5, 11.5, 11, 11, 9.5, 11.25, 11, 11.5, 9.75, 11.25, 11.5, 11, 10.75, 12, 10.5, 10.5,
                9.5, 6, 0, 7.75, 7.75, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 11.75, 5.5, 10.25, 6.25, 7, 6.25, 7.75,
                10.25, 0, 0, 0, 0, 0, 0, 0, 0, 10.75, 11.5, 11.25, 12.75, 11.75, 11.75, 11.75, 11.5, 14.75, 11, 11.75, 14.75, 20.75,
                ],
            },
        },
    };
    const THAI = /[\u0E01-\u0E5B]/;
    const JOINS = /^[\u0E31\u0E33-\u0E3A\u0E47-\u0E4E]$/;     // drawn on the letter before it
    let thaiFont = 'noto';
    /** The Thai font of the card that is measured or drawn next */
    function useThaiFont(box) { thaiFont = box && THAI_FONTS[box.thaiFont] ? box.thaiFont : 'noto'; return THAI_FONTS[thaiFont]; }
    const isThai = (text) => THAI.test(String(text || ''));
    /** Height of one line: Thai has vowels and tone marks above and below its letters */
    const lineStep = (text, scale) => (isThai(text) ? 12 * scale : (scale === 2 ? 16 : 10));
    let words = null;
    try { words = new Intl.Segmenter('th', { granularity: 'word' }); } catch (e) { /* old engine: Thai wraps between letters */ }

    function parseRuns(text, baseColor, baseBold) {
        const out = [];
        let color = baseColor || '#ffffff', bold = !!baseBold;
        const chars = Array.from(String(text || ''));
        for (let i = 0; i < chars.length; i++) {
            const c = chars[i], n = chars[i + 1];
            if ((c === '&' || c === '§') && n) {
                if (n === '#' && /^[0-9a-fA-F]{6}$/.test(chars.slice(i + 2, i + 8).join(''))) {
                    color = '#' + chars.slice(i + 2, i + 8).join(''); i += 7; continue;
                }
                const k = n.toLowerCase();
                if (MC_COLORS[k]) { color = MC_COLORS[k]; bold = false; i++; continue; }
                if (k === 'l') { bold = true; i++; continue; }
                if (k === 'r') { color = baseColor || '#ffffff'; bold = !!baseBold; i++; continue; }
                if (/[k-o]/.test(k)) { i++; continue; }
            }
            if (out.length && JOINS.test(c)) { out[out.length - 1].ch += c; continue; }
            out.push({ ch: c, color, bold });
        }
        return out;
    }

    /** Width of a character that is neither in PIXEL_FONT nor Thai: the app measures it, elsewhere (MCP server) it is a guess. */
    let fallbackWidth = (ch, scale) => (/\p{M}/u.test(ch) ? 0 : (ch.codePointAt(0) >= 0x2E80 ? 8 : 5) * scale);
    let fallbackIsGuess = true;
    function setFallbackWidth(f) { fallbackWidth = f; fallbackIsGuess = false; }

    function glyphWidthPx(ch, bold, scale) {
        const g = PIXEL_FONT[ch];
        const s = scale || 1;
        if (g) return (g[0].length + 1 + (bold ? 1 : 0)) * s;
        return Math.max(4 * s, fallbackWidth(ch, s) + (bold ? s : 0));
    }

    /** Runs as they are drawn: letter by letter, but Thai of one look in one piece (its letters shape each other) */
    function runParts(runs, scale) {
        const s = scale || 1, out = [];
        for (const r of runs) {
            const last = out[out.length - 1];
            const thai = THAI.test(r.ch);
            if (thai && last && last.thai && last.color === r.color && last.bold === r.bold) last.text += r.ch;
            else out.push({ text: r.ch, color: r.color, bold: r.bold, glyph: PIXEL_FONT[r.ch] || null, thai, w: thai ? 0 : glyphWidthPx(r.ch, r.bold, s) });
        }
        const adv = THAI_FONTS[thaiFont].advances[s === 2 ? 2 : 1];
        for (const p of out) {
            if (!p.thai) continue;
            let w = 0;
            for (const c of p.text) w += adv[c.codePointAt(0) - 0x0E01] || 0;
            p.w = Math.ceil(w) + (p.bold ? s : 0) + s;
        }
        return out;
    }

    function measureRuns(runs, scale) {
        const s = scale || 1;
        let w = 0;
        for (const p of runParts(runs, s)) w += p.w;
        return w > 0 ? w - s : 0;
    }

    function wrapLines(rawText, maxW, baseColor, scale, baseBold) {
        const s = scale || 1;
        const limit = Math.max(16, maxW || 200);
        const lines = [];
        for (const para of String(rawText || '').split('\n')) {
            const allRuns = parseRuns(para, baseColor, baseBold);
            if (!allRuns.length) { lines.push([]); continue; }
            // Split runs into word chunks separated by spaces while preserving exact colors & bold across wraps
            const tokens = [];
            let buf = [];
            const plain = allRuns.map(r => r.ch).join('');
            if (words && THAI.test(plain)) {
                let i = 0, pos = 0;
                for (const seg of words.segment(plain)) {
                    const tok = [];
                    while (i < allRuns.length && pos < seg.index + seg.segment.length) { tok.push(allRuns[i]); pos += allRuns[i].ch.length; i++; }
                    // signs stay with the word before them
                    const prev = tokens[tokens.length - 1];
                    if (tok.length && !seg.isWordLike && seg.segment !== ' ' && prev && !(prev.length === 1 && prev[0].ch === ' ')) prev.push(...tok);
                    else if (tok.length) tokens.push(tok);
                }
            } else for (const r of allRuns) {
                if (r.ch === ' ') {
                    if (buf.length) { tokens.push(buf); buf = []; }
                    tokens.push([r]);
                } else {
                    buf.push(r);
                }
            }
            if (buf.length) tokens.push(buf);

            let line = [];
            const flushLine = () => {
                while (line.length && line[line.length - 1].ch === ' ') line.pop();
                lines.push(line);
                line = [];
            };

            for (const tok of tokens) {
                const isSpace = tok.length === 1 && tok[0].ch === ' ';
                if (isSpace) {
                    if (!line.length) continue;
                    const withSp = line.concat(tok);
                    if (measureRuns(withSp, s) <= limit) line = withSp;
                    else flushLine();
                    continue;
                }
                const cand = line.concat(tok);
                if (measureRuns(cand, s) <= limit) {
                    line = cand;
                    continue;
                }
                if (line.length) flushLine();
                // If this single unbroken word fits on an empty line, place it; otherwise break character-by-character!
                if (measureRuns(tok, s) <= limit) {
                    line = tok.slice();
                } else {
                    for (const chRun of tok) {
                        const next = line.concat([chRun]);
                        if (line.length && measureRuns(next, s) > limit) {
                            flushLine();
                        }
                        line.push(chRun);
                    }
                }
            }
            if (line.length) flushLine();
        }
        return lines;
    }

    function guessAbilityIcon(typeName, idx) {
        const up = String(typeName || '').toUpperCase();
        if (/LIFE_ENDER|EXECUTE|REAPER|SHADOW|DARK|CURSE|SKULL|DEATH|DOOM|CORRUPT|FANG|BACKSTAB|NECRO/.test(up)) return 'skull';
        if (/ARCANE|VOID|MAGIC|MANA|SPELL|MYSTIC|ORB/.test(up)) return 'orb';
        if (/VEIN|MINE|PICK|ORE|DRILL/.test(up)) return 'pickaxe';
        if (/LEAP|DASH|JUMP|WIND|GALE|WING|FLIGHT|SPEED/.test(up)) return 'wing';
        if (/QUAKE|SHOCKWAVE|SMASH|SLAM|HAMMER|STOMP|CRUSH/.test(up)) return 'hammer';
        if (/TIME|CHRONO|STASIS|CHANCE|FATE|LUCK|DICTATOR/.test(up)) return 'hourglass';
        if (/FIRE|FLAME|METEOR|SOLAR|BURN|IGNITE|LAVA|PYRO|PHOENIX/.test(up)) return 'flame';
        if (/LIGHTNING|BOLT|THUNDER|STORM|VOLT|SPARK|ZAP/.test(up)) return 'bolt';
        if (/FROST|ICE|FREEZE|GLACIER|CHILL|BLIZZARD|SNOW/.test(up)) return 'frost';
        if (/HEAL|REGEN|REBIRTH|CURE|VAMP|BLOOD|RESTORE/.test(up)) return 'heart';
        if (/SHIELD|AEGIS|GUARD|BARRIER|WARD|HOLY|ARMOR|DEF/.test(up)) return 'shield';
        if (/STAR|AURA|CELESTIAL|DAWN|LIGHT|SUN|NOVA/.test(up)) return 'star';
        if (/VOLLEY|ARROW|SHOT|BOW|SNIPE/.test(up)) return 'bow';
        if (/CLEAVE|SLASH|STRIKE|BLADE|SWORD/.test(up)) return 'sword';
        const cycle = ['flame', 'bolt', 'frost', 'star', 'orb', 'hammer', 'wing', 'shield'];
        return cycle[(Math.max(1, idx || 1) - 1) % cycle.length];
    }

    /* ---------- Size and place of every block ---------- */

    function resolveBlockWidth(b, innerW) {
        if (b.type === 'image') {
            const sz = Math.max(8, Math.min(96, Number(b.iconSize) || 32));
            return b.iconFrame ? sz + 4 : sz;
        }
        if (b.type === 'box') {
            return Math.max(8, Math.min(280, Number(b.w) || 96));
        }
        if (b.free && Number(b.fw) >= 16) return Math.min(280, Math.round(Number(b.fw)));
        return innerW;
    }

    /** From the title down to the subtitle of a header, and of an ability card */
    const headerStep = (b) => (b.titleLarge ? 16 : 10) + (isThai(b.title) || isThai(b.subtitle) ? 2 : 0);
    const cardStep = (b) => 10 + (isThai(b.title) || isThai(b.subtitle) ? 2 : 0);

    function measureBlockHeight(b, bw, d) {
        switch (b.type) {
            case 'header': {
                const pos = b.iconPos || 'left';
                const sz = [16, 32, 40, 48].includes(Number(b.iconSize)) ? Number(b.iconSize) : 32;
                const iconBox = pos === 'none' ? 0 : (b.iconFrame ? sz + 4 : sz);
                let textH = b.titleLarge ? 16 : 9;
                if (b.subtitle) textH += headerStep(b) - (b.titleLarge ? 6 : 0);
                if (b.stars > 0) textH += 10;
                if (pos === 'top') return iconBox + 4 + textH;
                return Math.max(iconBox, textH);
            }
            case 'big_stats': return Number(b.valScale) === 1 ? 18 : 26;
            case 'text': {
                const sc = Number(b.scale) === 2 ? 2 : 1;
                const resolved = d ? resolvePreviewText(b.text, d) : b.text;
                const lineH = lineStep(resolved, sc);
                const lines = wrapLines(resolved, bw, b.color, sc, !!b.bold);
                return Math.max(sc === 2 ? 15 : 9, lines.length * lineH - 1);
            }
            case 'image': {
                const sz = Math.max(8, Math.min(96, Number(b.iconSize) || 32));
                return b.iconFrame ? sz + 4 : sz;
            }
            case 'box': return Math.max(6, Math.min(240, Number(b.h) || 32));
            case 'bar': return 11;
            case 'card': {
                const cPos = b.iconPos || 'left';
                const hasIc = cPos !== 'none' && ((typeof b.iconDataUrl === 'string' && b.iconDataUrl.startsWith('data:')) || (b.icon && b.icon !== 'none'));
                const leftPad = (hasIc && cPos === 'left') ? 26 : 6;
                const rightPad = (hasIc && cPos === 'right') ? 26 : 6;
                const availW = Math.max(32, bw - leftPad - rightPad);
                const resolvedBody = b.body ? (d ? resolvePreviewText(b.body, d) : b.body) : '';
                const bodyLines = resolvedBody ? wrapLines(resolvedBody, availW, '#ffffff', 1) : [];
                let h = 10;
                if (b.subtitle) h += cardStep(b);
                if (bodyLines.length) h += 2 + bodyLines.length * lineStep(resolvedBody, 1);
                return Math.max(28, h + 12);
            }
            case 'banner': return Math.max(12, Math.min(36, Number(b.height) || 15));
            case 'stats': return 9;
            case 'gems': {
                const parts = String(b.items || '').split(',').map(s => s.trim()).filter(Boolean);
                let gx = 0, rows = 1;
                for (const part of parts) {
                    const lbl = part.includes(':') ? part.split(':').slice(1).join(':').trim() : part;
                    const itemW = 9 + (lbl ? measureRuns(parseRuns(lbl, '#ffffff'), 1) + 8 : 4);
                    if (gx > 0 && gx + itemW > bw) { rows++; gx = 0; }
                    gx += itemW;
                }
                return rows * 11;
            }
            case 'divider': return 3;
            case 'spacer': return Math.max(2, Number(b.height) || 6);
            default: return 10;
        }
    }

    /** A card that is one finished picture (imported from a pack): its size in GUI pixels is the size of the card. Otherwise null. */
    function cardPicture(box) {
        const m = box && box.bgMeta;
        if (!m || m.picture !== true || typeof box.bgDataUrl !== 'string' || !box.bgDataUrl.startsWith('data:')) return null;
        const side = (v) => Math.max(40, Math.min(1024, Math.round(Number(v)) || 0));
        return { w: side(m.w), h: side(m.h) };
    }

    /** The size of the card and of every block on it, in GUI pixels */
    function layoutCard(d) {
        const box = d.box;
        useThaiFont(box);
        const pic = cardPicture(box);
        const W = pic ? pic.w : Math.max(150, Math.min(280, Number(box.width) || 222));
        const pad = Math.max(4, Math.min(24, Number(box.pad) || 8));
        const gap = Math.max(2, Math.min(14, Number(box.gap) || 6));
        const innerW = W - pad * 2;
        const topInset = box.frame === 'band' ? 3 : 2;

        const layouts = [];
        let curY = pad + topInset;
        let hasStacked = false;
        let maxFreeBottom = 0;
        d.blocks.forEach((b, idx) => {
            const bw = resolveBlockWidth(b, innerW);
            const h = measureBlockHeight(b, bw, d);
            if (b.free) {
                const fx = Math.max(0, Math.min(W - 4, Math.round(Number(b.fx) || 0)));
                const fy = Math.max(0, Math.round(Number(b.fy) || 0));
                layouts.push({ idx, x: fx, y: fy, w: bw, h, b, free: true });
                if (fy + h + pad > maxFreeBottom) maxFreeBottom = fy + h + pad;
            } else {
                layouts.push({ idx, x: pad, y: curY, w: bw, h, b, free: false });
                curY += h + gap;
                hasStacked = true;
            }
        });
        const stackedH = hasStacked ? (curY - gap + pad + 1) : (pad * 2 + 28);
        const minH = Math.max(44, Number(box.minHeight) || 0);
        const H = pic ? pic.h : Math.max(minH, stackedH, maxFreeBottom);
        return { W, H, pad, gap, innerW, layouts };
    }

    /** Adds the Ability Card of ability abNum (1 = first) with its placeholders; returns its place in the list */

    function insertAbilityCard(d, abNum) {
        const ph = ensurePlaceholders(d);
        const p = `ab${abNum}`;
        if (!ph[`${p}_name`]) ph[`${p}_name`] = { source: `MMO:ABILITY_${abNum}`, preview: '' };
        if (!ph[`${p}_mode`]) ph[`${p}_mode`] = { source: `MMO:ABILITY_${abNum}_MODE`, preview: '' };
        if (!ph[`${p}_cd`])   ph[`${p}_cd`]   = { source: `MMO:ABILITY_${abNum}_CD`, preview: '' };
        if (!ph[`${p}_mana`]) ph[`${p}_mana`] = { source: `MMO:ABILITY_${abNum}_MANA`, preview: '' };
        if (!ph[`${p}_dmg`])  ph[`${p}_dmg`]  = { source: `MMO:ABILITY_${abNum}_DMG`, preview: '' };

        const mi = ensureMmoItem(d);
        const abObj = mi.abilities && mi.abilities[abNum - 1];
        const palette = [d.box.accent || '#ffaa22', '#55e8ff', '#d99bff', '#4ef095', '#ff6b81'];
        const col = palette[(abNum - 1) % palette.length];
        const cardBlock = {
            type: 'card',
            icon: guessAbilityIcon(abObj ? abObj.type : '', abNum),
            iconPos: 'left',
            iconDataUrl: '',
            title: `{${p}_name}`,
            titleColor: col,
            rightTag: `CD {${p}_cd}`,
            subtitle: `{${p}_mode} · {${p}_mana} Mana`,
            body: `Deals {${p}_dmg} ability damage.`,
            edgeColor: col,
            bgColor: '',
            mmoAbilityIdx: abNum,
        };
        let insertAt = -1;
        for (let i = d.blocks.length - 1; i >= 0; i--) {
            if (d.blocks[i].type === 'card') { insertAt = i + 1; break; }
        }
        if (insertAt < 0) {
            for (let i = d.blocks.length - 1; i >= 0; i--) {
                if (['gems', 'big_stats', 'header'].includes(d.blocks[i].type)) { insertAt = i + 1; break; }
            }
        }
        if (insertAt < 0) insertAt = d.blocks.length;
        d.blocks.splice(insertAt, 0, cardBlock);
        return insertAt;
    }

    root.KzTooltipModel = {
        MC_COLORS, PIXEL_FONT, PANEL_PRESETS, THEMES, TEMPLATES, BLOCK_CATALOG, FX_OPTIONS, ICON_PRESETS,
        QUICK_PRESET_GROUPS, QUICK_PAPI_PRESETS, MYTHICLIB_REAL_SKILLS, RPG_PLUGINS, getRpgPluginMeta, ensureMmoItem,
        guessPreviewSample, ensurePlaceholders, extractPlaceholderKeys, hasDynamicToken, resolvePreviewText,
        buildOverlayDefaults, docHasPlaceholders, syncMmoPlaceholdersAndBlocks, defaultBlock, makeTemplate,
        readTooltips, hexToRgb, rgbToHex, shadowOf, rgbaStr, parseRuns, glyphWidthPx, measureRuns, wrapLines,
        guessAbilityIcon, cardPicture, resolveBlockWidth, measureBlockHeight, layoutCard, insertAbilityCard, setFallbackWidth,
        THAI_FONTS, useThaiFont, isThai, lineStep, headerStep, cardStep, runParts,
        fallbackIsGuess: () => fallbackIsGuess,
    };
})(typeof window !== 'undefined' ? window : globalThis);
