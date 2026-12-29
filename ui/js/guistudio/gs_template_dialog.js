/* ========================================
   GUI Studio — "Menu from Template" window
   Supports two modes:
   1. Complete Sets: Ready-made multi-page linked server suites (with shared dynamic Confirm & Input)
   2. Single Page & Kits: Procedural layouts paired with color kits
   ======================================== */
(function () {
    'use strict';

    const GS = window.GS = window.GS || {};
    const T = () => GS.Templates;
    const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

    const SETS = [
        {
            id: 'kaizer_hive',
            name: 'Honey Hive',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Seven cells fill with honey at their own speed; press a full one and sell it. Needs EssentialsX (eco give). Open with /hive'
        },
        {
            id: 'kaizer_events',
            name: 'Pixel Palace',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Four film posters for the events of the week, each counting down. Days and hours stand in the texts of the page, the commands are the variables ev_go_1 to ev_go_4. Needs EssentialsX (warp). Open with /events'
        },
        {
            id: 'kaizer_spooky',
            name: 'Trick Street',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Knock at four doors on a Halloween night, fill your bag with sweets and trade them. Needs nothing else. Open with /spooky'
        },
        {
            id: 'kaizer_robot',
            name: 'Robot Lab',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Put a robot together from three heads, bodies and legs, give it a name and send it to work. Needs EssentialsX (eco give). Open with /robot'
        },
        {
            id: 'kaizer_runes',
            name: 'Rune Door',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'A riddle a day in the forest: press four stones in the right order. Needs EssentialsX (eco give). Open with /runes'
        },
        {
            id: 'kaizer_plots',
            name: 'Blueprint',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'A drawing board for plots: new plot, home, visit, trust, claim, clear. The commands are variables of the page plots_home (pl_auto = plot auto …). Needs PlotSquared. Open with /plots'
        },
        {
            id: 'kaizer_love',
            name: 'Rose Chapel',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Ask somebody, answer, go to them, give a gift. The commands are variables of the page love_home (lo_ask = marry …): write the ones of your marriage plugin. Needs a marriage plugin. Open with /love'
        },
        {
            id: 'kaizer_case',
            name: 'Night Detective',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'A report to the staff on a rainy night: what kind, who, what happened. Needs EssentialsX (helpop). Open with /case'
        },
        {
            id: 'kaizer_tank',
            name: 'Little Reef',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'An aquarium of your own: buy six fish, see them swim, feed them for money. Needs Vault + economy, EssentialsX (eco give). Open with /tank'
        },
        {
            id: 'kaizer_hangar',
            name: 'Wing Hangar',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Rockets, wings and a runway. TO THE RUNWAY runs the variable hg_race of the page hangar_home (now: warp race). Needs Vault + economy, PlaceholderAPI (Statistic, Vault). Open with /hangar'
        },
        {
            id: 'kaizer_climb',
            name: 'Thirty Steps',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'One step up a mountain every day, six camps with gifts, your own face on the path. Needs EssentialsX (eco give). Open with /climb'
        },
        {
            id: 'kaizer_capsule',
            name: 'Time Capsule',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'A letter to yourself, buried for a week. Needs EssentialsX (eco give). Open with /capsule'
        },
        {
            id: 'kaizer_piano',
            name: 'Moonlight Piano',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'Two octaves that really play, in six voices, only for the player. Needs nothing else. Open with /piano'
        },
        {
            id: 'kaizer_lights',
            name: 'Light Board',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Sixty lamps to draw with; the picture stays. Needs nothing else. Open with /lights'
        },
        {
            id: 'kaizer_alchemy',
            name: 'Witch\'s Kettle',
            pages: 2,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 2 Pages',
            desc: 'Eight brews in a bubbling kettle that takes their colour, drunk on the spot, and eighteen ingredients in jars. Needs Vault + economy. Open with /alchemy'
        },
        {
            id: 'kaizer_garden',
            name: 'Moon Garden',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Four pots under the moon: plant, water every two hours, pick the flower and sell it. It grows while the player is away. Needs Vault + economy, EssentialsX (eco give). Open with /garden'
        },
        {
            id: 'kaizer_bakery',
            name: 'Golden Oven',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'A small game inside the menu: press the cookie, buy helpers, sell a thousand cookies up to three times a day. Needs EssentialsX (eco give). Open with /bakery'
        },
        {
            id: 'kaizer_skyclock',
            name: 'Sky Clock',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Your own time and weather: the whole picture changes with dawn, day, dusk, night and rain. Needs nothing else. Open with /sky'
        },
        {
            id: 'kaizer_orbit',
            name: 'Star Dock',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Six planets as places to go. Where each leads is a variable of the page orbit_home (orb_go_1 = warp survival …); behind a proxy write the command that changes the server. Needs EssentialsX (warp). Open with /orbit'
        },
        {
            id: 'kaizer_ramen',
            name: 'Ramen Bar',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'Six bowls that fill you and do something good for some minutes. Needs Vault + economy. Open with /ramen'
        },
        {
            id: 'kaizer_bank',
            name: 'Iron Bank',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Savings behind a round door: put in, take out, 1 % interest a day up to $1,000. Needs Vault + economy, EssentialsX (eco give). Open with /bank'
        },
        {
            id: 'kaizer_code',
            name: 'Pharaoh\'s Gate',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Gift codes: the player writes a word and the gate opens, each code once for each player. Change the codes in the variables code_1 to code_3 of the page code_home and the rewards in the buttons before you use it. Needs EssentialsX (eco give). Open with /code'
        },
        {
            id: 'kaizer_advent',
            name: 'Snow Calendar',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Twenty-four doors in a snowed-in house, one a day, each with its own gift. Needs EssentialsX (eco give). Open with /advent'
        },
        {
            id: 'kaizer_dojo',
            name: 'Sakura Dojo',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Six belts for the hours a player spends, and a quiet minute every day that heals and brings XP. Needs EssentialsX (eco give), PlaceholderAPI (Statistic). Open with /dojo'
        },
        {
            id: 'kaizer_pocket',
            name: 'Pocket Machine',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'Four switches on a hand console: night eyes, always day, no rain, quiet music. Needs nothing else. Open with /pocket'
        },
        {
            id: 'kaizer_news',
            name: 'Daily Block',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'The paper of your server, printed in black dots. Head line, story, adverts and the button are variables of the page news_home (nw_head, nw_l1, nw_go …). Needs PlaceholderAPI (Server). Open with /news'
        },
        {
            id: 'kaizer_library',
            name: 'Star Library',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Money into levels and levels into money under a window full of stars. Needs Vault + economy, EssentialsX (eco give), PlaceholderAPI (Player). Open with /library'
        },
        {
            id: 'kaizer_mines',
            name: 'Deep Lift',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'A cage goes down to five mines, each with its level and its price. The commands are variables of the page lift_home (lift_go_1 = warp mine_1 …). Needs Vault + economy, EssentialsX (warp), PlaceholderAPI (Player). Open with /mines'
        },
        {
            id: 'kaizer_tarot',
            name: 'Madame Luna',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Three cards, one a day, six fortunes that come true for a while. Needs nothing else. Open with /tarot'
        },
        {
            id: 'kaizer_voyage',
            name: 'Salt & Sails',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Send your ship away for 2, 6 or 12 hours and unload what it brings. Needs Vault + economy, EssentialsX (eco give). Open with /voyage'
        },
        {
            id: 'kaizer_snacks',
            name: 'Snack-O-Mat',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'A vending machine with fifteen boxes. Needs Vault + economy. Open with /snacks'
        },
        {
            id: 'kaizer_museum',
            name: 'Grand Museum',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Give one of twelve rare things, get paid, and see it stand behind glass with your name. Needs Vault + economy. Open with /museum'
        },
        {
            id: 'kaizer_castle',
            name: 'Crown & Stone',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Build from a tent to a royal castle in six steps and collect the tax every day. Needs Vault + economy, EssentialsX (eco give). Open with /castle'
        },
        {
            id: 'kaizer_clinic',
            name: 'Mint Clinic',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'Six ways to get well: heal, soup, cleanse, syrup, a shot and a rest. Needs Vault + economy, PlaceholderAPI (Player). Open with /clinic'
        },
        {
            id: 'kaizer_shout',
            name: 'Town Crier',
            pages: 1,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 1 Page',
            desc: 'Words of a player for the whole server, in three sizes, every 30 minutes. Needs Vault + economy, EssentialsX (broadcast). Open with /shout'
        },
        {
            id: 'kaizer_smith',
            name: 'Blacksmith',
            pages: 3,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 3 Pages',
            desc: 'A forge with a real fire: armour, weapons and tools in iron, diamond and netherite, eight ores into money, and a repair of what you hold every 30 minutes. Mace and wind charges need Minecraft 1.21. Needs Vault + economy, PlaceholderAPI (Vault), EssentialsX with the permission essentials.repair for the repair. Open with /smith'
        },
        {
            id: 'kaizer_arena',
            name: 'Grand Arena',
            pages: 3,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 3 Pages',
            desc: 'A colosseum at sunset: challenge a player by name, four fighter kits in one press, and four statues for your wins. The duel commands are variables of the page arena_home (ar_cmd_duel = duel, ar_cmd_yes = duel accept, ar_cmd_no = duel deny, ar_cmd_arena = warp arena): write the ones of your duel plugin. Needs a duel plugin, Vault + economy, EssentialsX (warp, eco give), PlaceholderAPI (Statistic, Vault). Open with /arena'
        },
        {
            id: 'kaizer_harvest',
            name: 'Harvest Market',
            pages: 4,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 4 Pages',
            desc: 'A farm stall: sell eight crops by 64 or all at once, buy seeds, saplings and animals, and take money for the animals you bred. Needs Vault + economy, EssentialsX (eco give), PlaceholderAPI (Statistic). Open with /harvest'
        },
        {
            id: 'kaizer_season',
            name: 'Season Express',
            pages: 3,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 3 Pages',
            desc: 'A season pass as a train: ten blue wagons for everybody, ten golden ones with the ticket. XP comes from mining, fighting, fishing, breeding and trading since the player got on. Variables of the page season_home: rail_season (write 2 for the next season, everybody starts again), rail_name, rail_end (the date of the last stop), rail_price. Needs Vault + economy, EssentialsX (eco give), PlaceholderAPI (Statistic, Vault). Open with /express'
        },
        {
            id: 'kaizer_tavern',
            name: 'Adventurer\'s Tavern',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'The first menu of a new player: a warm tavern with six first steps and rewards, the rules in an open book, help (spawn, back, home, a question to the staff) and your links. Name, start command and links are variables of the page tavern_home (tav_server, tav_start, tav_discord …); the rules are texts of the page tavern_rules. Needs Vault + economy, EssentialsX (spawn, back, home, helpop, eco give), PlaceholderAPI (Player, Statistic). Open with /welcome'
        },
        {
            id: 'kaizer_lucky',
            name: 'Lucky Arcade',
            pages: 3,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · Spinning machines · 3 Pages',
            desc: 'Two machines that really spin, a slot machine and a treasure row, with all chances shown, and a free coin every 20 hours. Game money only. Prices: luck_p1 and luck_p2 of the page lucky_home; prizes and chances are in the crate element of each machine (change the list beside it too). Needs Vault + economy, PlaceholderAPI (Vault). Open with /lucky'
        },
        {
            id: 'kaizer_hero',
            name: 'Hero Sheet',
            pages: 3,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 3 Pages',
            desc: 'Your figure on a banner, five ranks with coats of arms, all your numbers, twelve medals with money, and a day of training against yourself. Needs Vault + economy, EssentialsX (eco give), PlaceholderAPI (Player, Statistic, Vault). Open with /hero'
        },
        {
            id: 'kaizer_jukebox',
            name: 'Record Shop',
            pages: 1,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 1 Page',
            desc: 'Fifteen records of the game on an old jukebox, only for the ears of the player, with loudness and stop. The last ones need Minecraft 1.21. Needs nothing else. Open with /jukebox'
        },
        {
            id: 'kaizer_control',
            name: 'Control Room',
            pages: 3,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · Staff · 3 Pages',
            desc: 'An old machine with a green screen for your staff: server numbers, time, weather, a message to all; go to, bring, bag, heal, mute, kick and ban with reason and length; vanish, fly, god, game mode. Every button runs as the player, so the permissions of EssentialsX decide. Needs EssentialsX, PlaceholderAPI (Player, Server). Open with /control'
        },
        {
            id: 'kaizer_dungeon',
            name: 'Dungeon Gate',
            pages: 6,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 6 Pages',
            desc: 'Five halls under a graveyard, one boss in each: pick a room and it lights up. Boss pages, team calls, supplies, a soul altar (one soul for five monsters) and trophies. ENTER takes the fee and runs the variable dg_go_1 … dg_go_5 of the page dungeon_home with the difficulty behind it (now: warp cellar_normal, warp cellar_hard, warp cellar_nightmare …): make these warps or write the command of your dungeon plugin. Levels and fees: dg_lv_1, dg_fee_1 …. What a boss drops is shown only, your dungeon plugin gives it. Needs Vault + economy, EssentialsX (warp, tpa, eco give), PlaceholderAPI (Player, Statistic, Vault). Open with /dungeons'
        },
        {
            id: 'kaizer_isle',
            name: 'Cloud Isle',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'A skyblock menu. Twelve missions climb four beanstalks and bring stars; the island on the first page grows with them, from one tree to a castle. Crew, visits with three kept names, and a shop of things that never fall from the sky. All island commands are variables of the page isle_home (isle_cmd_home = is, isle_cmd_invite = is invite …): write the ones of your skyblock plugin. Needs a skyblock plugin, Vault + economy, EssentialsX (eco give), PlaceholderAPI (Statistic, Vault). Open with /isle'
        },
        {
            id: 'kaizer_fishing',
            name: 'Deep Line',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'The sea cut open: every depth lights up as your catch grows. A book of twelve fish in portholes, a market for fish, bait (luck and water effects), gear, and a fishing day of your own with three medals. GO FISHING runs the variable fish_go of the page fish_home (now: warp fishing). Needs Vault + economy, EssentialsX (warp, eco give), PlaceholderAPI (Statistic, Vault). Open with /fishing'
        },
        {
            id: 'kaizer_worldmap',
            name: 'World Map',
            pages: 2,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · live map · 2 Pages',
            desc: 'The live map of your world in a midnight observatory: pull it with the mouse or a finger, zoom, three worlds in crystal balls, and your homes with GO, delete and set. Needs minimap.enabled: true in the config of KaizerCore, EssentialsX (home, sethome, delhome, spawn), PlaceholderAPI (Player). Only places somebody has walked past show. Open with /worldmap and /homesmap'
        },
        {
            id: 'kaizer_land',
            name: 'Land Office',
            pages: 4,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 4 Pages',
            desc: 'Claims of GriefPrevention with a model of your plot: buy the tool, three keys for friends (build, chests, doors), buy and sell claim blocks, a drawn guide. The price in the variable land_price of the page land_home must be the one in the config of GriefPrevention. Needs GriefPrevention with its PlaceholderAPI expansion, Vault + economy. Open with /land'
        },
        {
            id: 'kaizer_mail',
            name: 'Post Office',
            pages: 4,
            ownMotion: true,
            badge: 'Real mouse · Java + Bedrock · 4 Pages',
            desc: 'Letters and money for friends: read, write a postcard, send a money order, keep four friends, collect a stamp a day for the album. Needs EssentialsX (mail, pay, eco give), Vault + economy, PlaceholderAPI (Vault). Open with /mails'
        },
        {
            id: 'kaizer_rally',
            name: 'Team Rally',
            pages: 4,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 4 Pages',
            desc: 'A season event with three teams: join one, five new tasks a day for seven days, five ranks with gifts, invite friends and play. Full-screen block worlds, your own figure large on the stage, slanted plates, sticker mascots and chunky gold buttons. Needs Vault + economy, EssentialsX (warp, tpa, eco give), PlaceholderAPI (Player, Statistic). PLAY runs the variable rally_go of the first page (now: warp arena); team totals are the variables rally_total_... of the page rally_teams. Open with /rally'
        },
        {
            id: 'kaizer_servershop',
            name: 'Server Shop',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Server shop: 90 goods in 6 kinds, three deals a day, fast selling, and a bank with 1 % interest a day. Prices are variables of the page shop_list (shop_ores_14_buy, shop_ores_14_sell …); fast selling has its own on shop_sell (shop_fast_1 …): keep both at or under the buying price. The most interest per day is shop_most on shop_bank. OreUI in white: light slabs, black title and counter bars, emerald for buying, coral for selling, block-built market pictures. Needs Vault + economy with /eco give (EssentialsX), PlaceholderAPI (Vault). Open with /shop'
        },
        {
            id: 'kaizer_jobs',
            name: 'Job Center',
            pages: 4,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 4 Pages',
            desc: 'Six jobs that count the game\'s own statistics: take two, collect the pay, reach level 20 and use the perks of your jobs. OreUI in grey-brown clay with a black title bar, yellow main buttons and six drawn workers in the dock. Needs Vault + economy, EssentialsX (eco give), PlaceholderAPI (Player, Statistic). Open with /jobs'
        },
        {
            id: 'kaizer_hub',
            name: 'Sandstone Plaza',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Main menu of a server. Ten picture tiles open the other menus by command. All these commands are variables of the page hub_home: hub_go_play = play, hub_go_shop = shop, hub_go_warps = travel, hub_go_quests = quests, hub_go_rewards = daily, hub_go_wardrobe = wardrobe, hub_go_friends = social, hub_go_crates = crates, hub_go_ranks = ranks, hub_go_pets = pets, hub_go_news = warp event. Server name and news: hub_name, hub_news, hub_news_line; the time of the event stands in the text "Countdown". Addresses: variables of the page hub_links. Also: own time, weather, night vision, jukebox, rules, commands, reports to the staff. OreUI in warm sand and light stone with deep teal bars: a mosaic of unequal picture tiles, grass green for the main action. Needs EssentialsX (helpop, spawn, home, kit), Vault + economy, PlaceholderAPI (Player, Server, Statistic, Vault). The tiles need the menus or plugins behind their commands. Open with /menu'
        },
        {
            id: 'kaizer_crate',
            name: 'Crate Vault',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Crates and keys: honest chances, open at once, a top reward within 10 opens, keys for game money, a free key every 20 hours, 5 keys into a better one, the last five rewards. OreUI in steel blue-grey with amber slabs; a wooden box, an iron chest, a crystal case and a golden vault in square frames. Needs Vault + economy, EssentialsX (eco give), PlaceholderAPI (Player, Vault, Statistic). Open with /crates'
        },
        {
            id: 'kaizer_play',
            name: 'Match Day',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Game selector: 7 games with JOIN on the first page, lobbies, leaderboards and your own record. Where each game leads is one variable on the page play_home: play_go_survival = "warp survival" (any player command), its player count is play_n_survival. Behind a proxy set play_proxy to yes: JOIN then sends to the servers survival, skyblock, bedwars and so on (action server:<name>). OreUI in sports colours: cobalt and navy slabs, orange JOIN, block dioramas of every game on diagonal stripes. Needs EssentialsX (warps, spawn) or a BungeeCord / Velocity proxy. PlaceholderAPI (Player, Server, Statistic, Vault). Leaderboards: ajLeaderboards with the boards vault_eco_balance, statistic_player_kills, statistic_hours_played, player_level. VIP lobby: permission play.vip. Open with /play'
        },
        {
            id: 'kaizer_party',
            name: 'Campfire',
            pages: 6,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 6 Pages',
            desc: 'Friends, party and guild in one menu: invite in one press, answer invitations, visit, message and pay friends. Commands: open the page "Camp" (party_camp), Variables. Every command is a party_cmd_ line there, without the slash; the typed name or text is put behind it. No party plugin? Write tpahere, tpaccept and tpdeny for invite, yes and no. With a friends plugin set party_use_friends to yes. OreUI in cream, forest green and warm orange: page list on the left, square slabs, a camp at dusk with the players in frames. Needs EssentialsX (msg, pay, tpa, ignore, list), Vault + economy, PlaceholderAPI (Player, Server, Vault). Party and guild buttons need a party / guild plugin of your choice. Open with /social'
        },
        {
            id: 'kaizer_ranks',
            name: 'Rank Store',
            pages: 6,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 6 Pages',
            desc: 'Five ranks for in-game money, one after the other, each with a new perk, daily pay and a weekly kit; coin packs with your shop link and voucher codes. Award stage in crimson, gold and cream; five drawn coats of arms, plaques with scooped corners, perks as hanging shields. Needs Vault + economy, PlaceholderAPI (Player, Vault); LuckPerms and EssentialsX (/fly) if you want them. Open with /ranks'
        },
        {
            id: 'kaizer_quest',
            name: 'Quest Board',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Daily quests in three difficulties, weekly quests, a story of 12 steps and a shop for quest points; progress comes from the game\'s own statistics. OreUI in light lilac stone with a dark page list, violet slabs and green claims. Needs Vault + economy, EssentialsX (eco give), PlaceholderAPI (Player, Statistic). Open with /quests'
        },
        {
            id: 'kaizer_ward',
            name: 'Wardrobe',
            pages: 7,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 7 Pages',
            desc: 'Dressing room: hats, dyed outfits, trimmed armour looks, name colours, effects and 3 saved looks, all on your own 3D model. A bright boutique with a fitting stage: mint, coral, lemon, stitched labels and a clothes rail. Needs Vault + economy, PlaceholderAPI (Player). Open with /wardrobe'
        },
        {
            id: 'kaizer_travel',
            name: 'Signpost',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Warps with pictures, homes, teleport requests, random teleport and back. An adventure park: big landscape pictures, a white signpost, arrow-shaped signs in sun yellow and coral. Needs EssentialsX (warps, homes, tpa, tpr, back), Vault + economy, PlaceholderAPI (Player, Vault, Statistic). Open with /travel'
        },
        {
            id: 'kaizer_daily',
            name: 'Present Shop',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Daily login presents (7 days), milestones for level, playtime, mining and mobs, six kits with their own waiting times, vote links with a party crate, red marks for what waits. Teal wrapping paper, coral satin ribbons and real presents on a stair: bright, clean, everything waits to be opened. Needs PlaceholderAPI with Player and Statistic. VIP kit: permission kit.vip. Votes: your own vote plugin pays; put your addresses in the variables daily_link1 to daily_link3 of the page daily_vote. Open with /daily'
        },
        {
            id: 'kaizer_pets',
            name: 'Pet Stable',
            pages: 6,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 6 Pages',
            desc: 'Collect 12 pets, name them, feed them, take one along for a small bonus, open a gift every day. Sunny yellow and green, big animal stickers, buttons with two ears and a thick foot. Needs Vault + economy, PlaceholderAPI (Player). Open with /pets'
        },
        {
            id: 'kaizer_atlas',
            name: 'Cartographer\'s Desk',
            pages: 5,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 5 Pages',
            desc: 'Travel: a large chart with 14 warps, homes on luggage tags, a logbook of visited places, letters to friends and travel goods. A hand-drawn sea chart on a leather desk by a north window: ink, vellum, brass and red wax. Needs EssentialsX (spawn, warp, home, tpa), Vault + economy, PlaceholderAPI (Player, Vault). Open with /atlas'
        },
        {
            id: 'kaizer_oredeck',
            name: 'Ore Deck',
            pages: 12,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 12 Pages',
            desc: 'Charcoal and sharp, like the newer Bedrock screens; pages at the top. Sign in (AuthMe), home, season with missions and tiers, 16 talents, store with 60 goods, account. Needs Vault + economy and PlaceholderAPI. Open with /deck'
        },
        {
            id: 'kaizer_candy',
            name: 'Candy Arcade',
            pages: 12,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 12 Pages',
            desc: 'Purple, pink and gold with thick round buttons; pages at the bottom. Sign in (AuthMe), home, season with missions and tiers, 16 talents, store with 60 goods, account. Needs Vault + economy and PlaceholderAPI. Open with /arcade'
        },
        {
            id: 'kaizer_skyclub',
            name: 'Sky Club',
            pages: 12,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · 12 Pages',
            desc: 'Light blue and white, pictures for the pages at the left; as wide as a phone. Sign in (AuthMe), home, season with missions and tiers, 16 talents, store with 60 goods, account. Needs Vault + economy and PlaceholderAPI. Open with /skyclub'
        },
        {
            id: 'kaizer_lantern',
            name: 'Lantern Harbour',
            pages: 12,
            ownMotion: true,
            badge: 'Full screen · Java + Bedrock · Works right away · 12 Pages',
            desc: 'A whole server menu at dusk: sign in (AuthMe), main page, 16 perks, season with missions and tiers, bazaar with 60 goods. Needs Vault + economy and PlaceholderAPI. Open with /harbour'
        },
        {
            id: 'skill_card_deck',
            name: 'Skill Card Deck (FOV-Lock + Curved Fan)',
            pages: 2,
            badge: 'Card Deck · FOV-Lock · Keybinds · 2 Pages',
            desc: 'Tilted 5-card skill carousel, curved bottom tome fan with hover lift & live stat preview, WASD/Space/Q/F keybinds, plus an independent Floating Window page — each page locks FOV cleanly.'
        },
        {
            id: 'kaizer_shop',
            name: 'Kaizer Shop + Settings',
            pages: 7,
            badge: 'Real mouse · Works right away · 7 Pages',
            desc: 'A working shop in the game window: 6 categories, 120 items, amount, Buy and Sell with Vault money, plus a settings page that remembers each player (night vision, own time and weather, minimap). Open with /kshop and /ksettings'
        },
        {
            id: 'kaizer_market',
            name: 'Kaizer Market (zAuctionHouse)',
            pages: 1,
            badge: 'Real mouse · zAuctionHouse · 1 Page',
            desc: 'Live player auction market powered by zAuctionHouse v4: 20 dynamic listings, 8 categories, search, sort, paging, + SELL hand item, MY ITEMS, EXPIRED, seller head, full item lore tooltips and instant Buy/Cancel/Claim. Open with /market'
        },
        {
            id: 'auraskills_rpg_suite',
            name: 'AuraSkills Suite',
            pages: 8,
            badge: 'AuraSkills · Sunforge Pixel · 8 Pages',
            desc: 'AuraSkills menus from PlaceholderAPI: Skills (/skills), Skill details, Abilities & Mana Ability, Level road 1-100, Stats & Traits (/stats), Top 10 and Profile'
        },
        {
            id: 'release_qa_suite',
            name: 'Kaizer Release QA Suite',
            pages: 8,
            badge: 'QA Test · 8 Pages',
            desc: 'All-in-one pre-release test suite: Items/3D, Persistent & PAPI Toggles, Visibility, Require, Inputs, Economy, Scroll/Pan2D & 4 Roulettes'
        },
        {
            id: 'modern_realm_suite',
            name: 'Modern Realm Suite',
            pages: 11,
            badge: 'Modern Glass · 11 Pages',
            desc: 'Dark glass Hub, Shop, 2D Skill Tree, Quests, 4 Crate Gachas, 3D Profile, Warps & Confirm'
        },
        {
            id: 'network_rpg_suite',
            name: 'Network RPG Suite (OreUI)',
            pages: 7,
            badge: 'OreUI RPG · 7 Pages',
            desc: 'Sidebar dashboard, 3D Character + RPG Stat Tables, OreUI Settings Toggles, Node-Graph Skill Tree, Shop & Warps'
        },
        {
            id: 'modern_vanilla',
            name: 'Modern Vanilla Suite',
            pages: 6,
            badge: 'Vanilla UI · 6 Pages',
            desc: 'Hub, Shop + Qty Input, Warps, Daily Rewards, Profile (3D Armor) & Shared Confirm'
        },
        {
            id: 'royal_guild_shop',
            name: 'Royal Guild Shop',
            pages: 5,
            badge: 'Multi-Shop · 5 Pages',
            desc: 'General, Armory, Ores & Supplies tabs + Shared Confirm with Qty Input'
        },
        {
            id: 'kaizer_server_core',
            name: 'Kaizer Server Core',
            pages: 8,
            badge: 'RPG Core · 8 Pages',
            desc: 'Hub, Profile, Warps, Daily, Quests, Ranks, Settings & Shared Confirm'
        }
    ];

    const setCache = new Map();

    async function loadSet(id) {
        if (setCache.has(id)) return setCache.get(id);
        const resp = await fetch(`templates/sets/${id}.json`);
        if (!resp.ok) throw new Error(`Could not load template set "${id}" (${resp.status})`);
        const data = await resp.json();
        setCache.set(id, data);
        return data;
    }

    /** Page size for a template: the wanted size (default 640×360), never smaller than the template */
    function place(m, pg, w, h) {
        m.width = Math.max(pg.width, w || pg.width);
        m.height = Math.max(pg.height, h || pg.height);
    }
    /** The template keeps its pixel size and sits in the middle of the page */
    function center(m, pg) {
        const dx = Math.round((m.width - pg.width) / 2), dy = Math.round((m.height - pg.height) / 2);
        if (dx || dy) m.elements.forEach(e => { e.x += dx; e.y += dy; });
    }

    const state = {
        tab: 'sets',
        setId: 'skill_card_deck',
        setPageIndex: 0,
        setMode: 'replace',
        layout: 'hub',
        kit: 'royal',
        mode: 'new',
        linked: false,
        title: '',
        fullscreen: true,
        motion: true
    };
    let page = null, hover = -1, renderToken = 0;

    function kitSwatch(k) {
        return `<button class="gs-kit ${k.id === state.kit ? 'active' : ''}" data-kit="${k.id}" title="${esc(k.name)}">
            <span style="background:${k.plate[3]};border-color:${k.metal[3]}"><i style="background:${k.metal[4]}"></i><i style="background:${k.inset[3]}"></i></span>
            <em>${esc(k.name)}</em></button>`;
    }

    function body() {
        const groups = [...new Set(T().KITS.map(k => k.group))];
        const isSets = state.tab === 'sets';
        return `<div class="gs-tpl-wrap">
          <div class="gs-tpl-tabs">
            <button type="button" class="${isSets ? 'active' : ''}" data-tpl-tab="sets">Complete Sets (Multi-page Linked)</button>
            <button type="button" class="${!isSets ? 'active' : ''}" data-tpl-tab="kits">Single Page &amp; Colour Kits</button>
          </div>
          <div class="gs-tpl ${isSets ? 'mode-sets' : 'mode-kits'}">
            <div class="gs-tpl-left">
              <div class="gs-sec-head">${isSets ? 'Server Template Sets' : 'Layout'}</div>
              <ul class="gs-tpl-list">${isSets
                ? SETS.map(s => `
                  <li class="${s.id === state.setId ? 'active' : ''}" data-set="${s.id}">
                    <canvas data-set-thumb="${s.id}" width="160" height="90"></canvas>
                    <span><b>${esc(s.name)}</b><em class="gs-set-meta">${esc(s.badge)}</em><em>${esc(s.desc)}</em></span>
                  </li>`).join('')
                : T().LAYOUTS.map(l => `
                  <li class="${l.id === state.layout ? 'active' : ''}" data-layout="${l.id}">
                    <canvas data-thumb="${l.id}" width="160" height="90"></canvas>
                    <span><b>${esc(l.name)}</b><em>${esc(l.th)}</em></span>
                  </li>`).join('')
              }</ul>
            </div>
            <div class="gs-tpl-main">
              <div class="gs-tpl-stage"><canvas id="gs-tpl-big"></canvas></div>
              <div class="gs-tpl-pages" id="gs-tpl-pages" style="${isSets ? '' : 'display:none'}"></div>
              <div class="gs-tpl-hint">Move the mouse over the preview to see hover effects.${GS.Items && !GS.Items.count() ? ' Items show as dashed boxes until you <button class="link-btn" data-tpl-assets>download Minecraft assets</button>.' : ''}</div>
              ${!isSets ? `
                <div class="gs-sec-head">Colours</div>
                <div class="gs-kits">${groups.map(g => `<div class="gs-kit-group"><span>${esc(g)}</span>${T().KITS.filter(k => k.group === g).map(kitSwatch).join('')}</div>`).join('')}</div>
                <div class="gs-tpl-opts">
                  <div class="gs-field"><label for="gs-tpl-title">Title</label><input type="text" id="gs-tpl-title" spellcheck="false" placeholder="(layout name)"></div>
                  <div class="gs-tpl-radio">
                    <label class="gs-check"><input type="radio" name="gs-tpl-mode" value="new" ${state.mode === 'new' ? 'checked' : ''}> <span>Add as a new page</span></label>
                    <label class="gs-check"><input type="radio" name="gs-tpl-mode" value="replace" ${state.mode === 'replace' ? 'checked' : ''}> <span>Replace the current page</span></label>
                  </div>
                  <label class="gs-check gs-tpl-linked"><input type="checkbox" id="gs-tpl-fullscreen" ${state.fullscreen ? 'checked' : ''}>
                    <span><b>Full screen on Java</b> — menu scales up with dimmed view background</span></label>
                  <label class="gs-check gs-tpl-linked"><input type="checkbox" id="gs-tpl-motion" ${state.motion ? 'checked' : ''}>
                    <span><b>Animated</b> — opening pop animation, staggered cascade, and button hover motion</span></label>
                  <label class="gs-check gs-tpl-linked"><input type="checkbox" id="gs-tpl-linked" ${state.linked ? 'checked' : ''}>
                    <span><b>Make the full linked set</b> — Main Menu + Shop + Warps + Servers + Profile + Daily Rewards</span></label>
                </div>` : `
                <div class="gs-tpl-opts">
                  <div class="gs-tpl-radio" style="padding-top:0">
                    <label class="gs-check"><input type="radio" name="gs-tpl-set-mode" value="replace" ${state.setMode === 'replace' ? 'checked' : ''}> <span><b>Replace project menus</b> (recommended for new project)</span></label>
                    <label class="gs-check"><input type="radio" name="gs-tpl-set-mode" value="append" ${state.setMode === 'append' ? 'checked' : ''}> <span>Append pages &amp; auto-relink menu IDs</span></label>
                  </div>
                  <div>
                    <label class="gs-check"><input type="checkbox" id="gs-tpl-fullscreen" ${state.fullscreen ? 'checked' : ''}> <span><b>Full screen on Java</b></span></label>
                    <label class="gs-check"><input type="checkbox" id="gs-tpl-motion" ${state.motion ? 'checked' : ''}> <span><b>Animated</b> (entrance &amp; cascade)</span></label>
                  </div>
                </div>`}
            </div>
          </div>
        </div>`;
    }

    /** A saved page ready for the picture: its {variables} filled in, its controls drawn as pictures */
    function pagePicture(m, images) {
        const vars = Object.assign({}, m.vars || {});
        m.elements.forEach(e => {
            if (e.type === 'input' && e.varName && !(e.varName in vars)) vars[e.varName] = e.defaultValue == null ? '1' : String(e.defaultValue);
            if (e.type === 'control' && e.varName && !(e.varName in vars) && GS.Controls) vars[e.varName] = GS.Controls.resolveValue(e);
        });
        const fill = (s) => String(s || '')
            .replace(/\{([\w.-]+)\*([\w.-]+)\}/g, (all, a, b) => { const n = Number(vars[a]) * Number(vars[b]); return Number.isFinite(n) ? String(n) : all; })
            .replace(/\{([\w.-]+)\}/g, (all, k) => (k in vars ? vars[k] : all));
        const pics = Object.assign({}, images);
        const elements = m.elements.map(e => {
            if (e.type === 'text') return Object.assign({}, e, { text: fill(e.text) });
            if (e.type === 'button') return Object.assign({}, e, { label: fill(e.label) });
            if (e.type === 'item') return Object.assign({}, e, { item: fill(e.item) });
            if (e.type !== 'control' || !GS.Controls || e.hidden) return e;
            const val = GS.Controls.resolveValue(e, vars[e.varName]);
            if (e.controlKind === 'picture') return Object.assign({}, e, { type: 'item', item: val, look: 'flat' });
            const cv = document.createElement('canvas');
            cv.width = e.w * 2; cv.height = e.h * 2;
            const g = cv.getContext('2d');
            g.scale(2, 2);
            GS.Controls.drawControl(g, e, val, e.w, e.h);
            const id = '__control_' + e.id;
            pics[id] = { id, name: id, data: cv.toDataURL('image/png'), w: cv.width, h: cv.height };
            return Object.assign({}, e, { type: 'image', image: id, detail: 2 });
        });
        return { width: m.width, height: m.height, elements, images: pics };
    }

    async function drawBig(root) {
        const my = ++renderToken;
        const big = root.querySelector('#gs-tpl-big');
        const pagesBar = root.querySelector('#gs-tpl-pages');
        if (state.tab === 'sets') {
            const setData = await loadSet(state.setId);
            if (my !== renderToken) return;
            const menus = setData.menus || [];
            const idx = Math.max(0, Math.min(state.setPageIndex, menus.length - 1));
            state.setPageIndex = idx;
            const m = menus[idx];
            page = pagePicture(m, setData.images || {});
            if (pagesBar) {
                pagesBar.innerHTML = menus.map((mm, i) =>
                    `<button type="button" class="gs-page-pill ${i === idx ? 'active' : ''}" data-set-page="${i}">${esc(mm.id)}${mm.command ? ` <em>/${esc(mm.command)}</em>` : ''}</button>`
                ).join('');
            }
            const c = await T().renderPreview(page, 2, hover);
            if (my !== renderToken) return;
            big.width = c.width; big.height = c.height;
            big.getContext('2d').drawImage(c, 0, 0);
            big.style.aspectRatio = `${page.width} / ${page.height}`;
            big.style.imageRendering = 'auto';
            return;
        }
        const k = T().KITS.find(x => x.id === state.kit);
        page = T().build(state.layout, state.kit, { title: state.title || undefined, links: state.linked ? linkPreview() : null });
        const c = await T().renderPreview(page, 2, hover);
        if (my !== renderToken) return;
        big.width = c.width; big.height = c.height;
        big.getContext('2d').drawImage(c, 0, 0);
        big.style.aspectRatio = `${page.width} / ${page.height}`;
        big.style.imageRendering = k && k.hiRes ? 'auto' : 'pixelated';
    }

    async function drawThumbs(root) {
        if (state.tab === 'sets') {
            for (const s of SETS) {
                const cv = root.querySelector(`[data-set-thumb="${s.id}"]`);
                if (!cv) continue;
                try {
                    const setData = await loadSet(s.id);
                    const m = (setData.menus && setData.menus[0]) || null;
                    if (!m || !document.body.contains(cv)) continue;
                    const pg = pagePicture(m, setData.images || {});
                    const c = await T().renderPreview(pg, 1, -1);
                    const g = cv.getContext('2d');
                    g.imageSmoothingEnabled = true;
                    cv.style.imageRendering = 'auto';
                    g.clearRect(0, 0, cv.width, cv.height);
                    const sc = Math.min(cv.width / pg.width, cv.height / pg.height);
                    const w = pg.width * sc, h = pg.height * sc;
                    g.drawImage(c, (cv.width - w) / 2, (cv.height - h) / 2, w, h);
                } catch (err) { /* skip broken preview */ }
            }
            return;
        }
        const my = renderToken;
        const k = T().KITS.find(x => x.id === state.kit);
        for (const l of T().LAYOUTS) {
            const cv = root.querySelector(`[data-thumb="${l.id}"]`);
            if (!cv) continue;
            const p = T().build(l.id, state.kit, {});
            const c = await T().renderPreview(p, 1, -1);
            if (my !== renderToken && my + 1 !== renderToken) { /* keep drawing */ }
            const g = cv.getContext('2d');
            g.imageSmoothingEnabled = !!(k && k.hiRes);
            cv.style.imageRendering = k && k.hiRes ? 'auto' : 'pixelated';
            g.clearRect(0, 0, cv.width, cv.height);
            const s = Math.min(cv.width / p.width, cv.height / p.height);
            const w = p.width * s, h = p.height * s;
            g.drawImage(c, (cv.width - w) / 2, (cv.height - h) / 2, w, h);
        }
    }

    function linkPreview() {
        const o = {};
        T().SET.forEach(k => { o[k] = k === 'hub' ? 'main' : k; });
        return o;
    }

    /* ───────────── putting pages into the project ───────────── */

    function toElements(page, menuId) {
        const M = GS.Model, p = GS.Editor.project;
        const img = (name, data, w, h, res) => M.addImage(p, { name: `${menuId}_${M.slug(name, 'img')}.png`, data, w: w * (res || 1), h: h * (res || 1), res: res || 1 });
        // a template's show / hide conditions, and "__self__" in actions = this page
        const finish = (src, el) => {
            if (Array.isArray(src.visibility) && src.visibility.length) el.visibility = M.normVisibility(src.visibility);
            if (Array.isArray(el.actions)) el.actions = el.actions.map(a => String(a).replace(/__self__/g, menuId));
            return el;
        };
        return page.elements.map(e => finish(e, toElement(e)));
        function toElement(e) {
            const base = { id: M.uid(e.type[0]), type: e.type, name: e.name, x: e.x, y: e.y, w: e.w, h: e.h, hidden: false };
            if (e.type === 'map') {
                const el = Object.assign(M.newElement('map'), base);
                ['mapMode', 'mapViewCells', 'mapCenter', 'mapWorld', 'mapX', 'mapZ', 'mapBlocksPerCell', 'mapShape', 'mapBgColor', 'mapBgAlpha', 'mapBorder', 'mapBorderColor', 'mapJavaTiles', 'tooltip']
                    .forEach(k => { if (e[k] !== undefined) el[k] = e[k]; });
                return el;
            }
            const d = e.detail || 1;
            if (e.type === 'image') return Object.assign(base, { detail: d, image: img(e.name, e.png, e.w, e.h, d) });
            if (e.type === 'button') {
                return Object.assign(base, {
                    detail: d,
                    image: img(e.name, e.png, e.w, e.h, d),
                    hoverImage: e.hoverPng ? img(e.name + '_hover', e.hoverPng, e.w, e.h, d) : null,
                    label: e.label || '', labelColor: e.labelColor || '#ffffff', labelScale: e.labelScale || 1, labelShadow: true,
                    actions: (e.actions || []).slice(), closeOnClick: !!e.closeOnClick, hoverSound: '',
                    tooltip: e.tooltip || ''
                });
            }
            if (M.isPlayer(e)) {
                Object.assign(base, { player: e.player || '%player_name%', hat: true, dollSize: null, dollOffset: null, tooltip: e.tooltip || '' });
                if (e.type === 'player_model') Object.assign(base, { java3d: true, outfit: 'own', pose: 'standing', turn: e.turn || 'none', angle: e.angle != null ? e.angle : 20, spinSpeed: e.spinSpeed || 45, bedrockRenderer: 'auto' });
                return base;
            }
            if (e.type === 'item') return Object.assign(base, { item: e.item, glint: !!e.glint, look: e.look || 'flat', spin: !!e.spin, bedrockTexture: '', tooltip: e.tooltip || '' });
            return Object.assign(base, { text: e.text, color: e.color || '#ffffff', scale: e.scale || 1, shadow: e.shadow !== false, align: e.align || 'center' });
        }
    }

    function freeId(base, taken, replaceAll) {
        const M = GS.Model;
        let id = M.slug(base, 'menu'), n = 2;
        const used = (x) => taken.has(x) || (!replaceAll && GS.Editor.project.menus.some(m => m.id === x));
        while (used(id)) id = `${M.slug(base, 'menu')}_${n++}`;
        taken.add(id);
        return id;
    }

    async function applySet() {
        const E = GS.Editor, M = GS.Model, p = E.project;
        const meta = SETS.find(s => s.id === state.setId) || SETS[0];
        const rawSet = await loadSet(meta.id);
        const set = M.normalize(JSON.parse(JSON.stringify(rawSet)));
        E.checkpoint();

        const replaceAll = state.setMode === 'replace' || (p.menus.length === 1 && !p.menus[0].elements.length);
        const imgMap = {};
        for (const [oldId, im] of Object.entries(set.images || {})) {
            if (!im || !im.data) continue;
            imgMap[oldId] = M.addImage(p, im);
        }
        if (replaceAll) {
            p.menus = [];
            if (p.namespace === 'kaizerui' && set.namespace) {
                p.namespace = set.namespace;
                if (Number.isInteger(set.settings.bedrockFormSlot)) p.settings.bedrockFormSlot = set.settings.bedrockFormSlot;
            }
            if (set.cursor && set.cursor.image && imgMap[set.cursor.image]) {
                p.cursor = Object.assign({}, set.cursor, { image: imgMap[set.cursor.image] });
            }
        }

        // lists to pull, dropdowns that open by themselves and typing in the page need it
        if (set.settings.bedrockSmooth) p.settings.bedrockSmooth = true;

        const taken = new Set();
        const idMap = {};
        set.menus.forEach(m => { idMap[m.id] = freeId(m.id, taken, replaceAll); });

        const rewriteAction = (act) => {
            const s = String(act || '');
            const au = /^(auth:[^>]*>\s*)(\S+)\s*$/i.exec(s.trim());
            if (au) return au[1] + (idMap[au[2]] || au[2]);
            const m2 = /^open:([^?]+)(\?.*)?$/i.exec(s.trim());
            if (!m2) return act;
            const orig = m2[1].trim();
            const mapped = idMap[orig] || orig;
            return 'open:' + mapped + (m2[2] || '');
        };

        const mixedFs = set.menus.some(x => x.fullscreen) && set.menus.some(x => !x.fullscreen);
        const firstIdx = p.menus.length;
        set.menus.forEach(m => {
            m.id = idMap[m.id] || m.id;
            if (m.prevPage && idMap[m.prevPage]) m.prevPage = idMap[m.prevPage];
            if (m.nextPage && idMap[m.nextPage]) m.nextPage = idMap[m.nextPage];
            if (!mixedFs) m.fullscreen = !!state.fullscreen;
            if (meta.ownMotion && state.motion) {
                /* as the set was made */
            } else if (state.motion) {
                if (!m.motion || (m.motion.open === 'none' && m.motion.cascade === 'none')) {
                    m.motion = { open: 'pop', openMs: 0, cascade: 'rise', cascadeMs: 0, cascadeGap: 25 };
                }
            } else {
                m.motion = { open: 'none', openMs: 0, cascade: 'none', cascadeMs: 0, cascadeGap: 35 };
            }
            m.elements.forEach(el => {
                if (el.image && imgMap[el.image]) el.image = imgMap[el.image];
                ['hoverImage', 'offImage', 'offHoverImage'].forEach(k => { if (el[k] && imgMap[el[k]]) el[k] = imgMap[el[k]]; });
                if (el.gen) ['pic', 'hoverPic', 'offPic', 'offHoverPic'].forEach(k => { if (el.gen[k] && imgMap[el.gen[k]]) el.gen[k] = imgMap[el.gen[k]]; });
                if (Array.isArray(el.frames)) el.frames = el.frames.map(f => imgMap[f] || f);
                if (el.stateImages) Object.keys(el.stateImages).forEach(k => { el.stateImages[k] = imgMap[el.stateImages[k]] || el.stateImages[k]; });
                if (Array.isArray(el.actions)) el.actions = el.actions.map(rewriteAction);
            });
            p.menus.push(m);
        });

        M.pruneImages(p);
        E.menuIndex = firstIdx;
        E.selected = null;
        E.propsMode = null;
        E.changed();
        E.zoomFit();
        GS.toast(`Loaded "${meta.name}" (${set.menus.length} linked pages)`, 'ok');
    }

    async function apply() {
        if (state.tab === 'sets') {
            await applySet();
            return;
        }
        const E = GS.Editor, M = GS.Model, p = E.project;
        E.checkpoint();
        if (state.linked) {
            const taken = new Set();
            const links = {};
            T().SET.forEach(k => { links[k] = freeId(k === 'hub' ? 'main' : k, taken, false); });
            const cur = E.menu();
            if (p.menus.length === 1 && !cur.elements.length) { p.menus = []; links.hub = 'main'; }
            let first = -1;
            T().SET.forEach(k => {
                const L = T().LAYOUTS.find(l => l.id === k);
                const pg = T().build(k, state.kit, { links });
                const m = M.newMenu(links[k], L.title);
                place(m, pg, M.DEFAULT_W, M.DEFAULT_H);
                if (k === 'shop') m.command = p.menus.some(x => x.command === 'shop') ? '' : 'shop';
                if (k === 'hub') m.command = p.menus.some(x => x.command === 'menu') ? '' : 'menu';
                m.elements = toElements(pg, m.id);
                center(m, pg);
                m.fullscreen = !!state.fullscreen || !!pg.fullscreen;
                if (state.motion) m.motion = { open: 'pop', openMs: 0, cascade: 'rise', cascadeMs: 0, cascadeGap: 25 };
                p.menus.push(m);
                if (first < 0) first = p.menus.length - 1;
            });
            E.menuIndex = first;
        } else {
            const L = T().LAYOUTS.find(l => l.id === state.layout);
            const pg = T().build(state.layout, state.kit, { title: state.title || undefined });
            if (state.mode === 'replace') {
                const m = E.menu();
                place(m, pg, m.width, m.height);
                if (!m.title || m.title === 'Main Menu' || m.title === 'New Menu') m.title = state.title || L.title;
                m.elements = toElements(pg, m.id);
                center(m, pg);
                m.fullscreen = !!state.fullscreen || !!pg.fullscreen;
                if (state.motion) m.motion = { open: 'pop', openMs: 0, cascade: 'rise', cascadeMs: 0, cascadeGap: 25 };
            } else {
                const cur = E.menu();
                const m = M.newMenu(freeId(state.layout, new Set(), false), state.title || L.title);
                place(m, pg, M.DEFAULT_W, M.DEFAULT_H);
                m.elements = toElements(pg, m.id);
                center(m, pg);
                m.fullscreen = !!state.fullscreen || !!pg.fullscreen;
                if (state.motion) m.motion = { open: 'pop', openMs: 0, cascade: 'rise', cascadeMs: 0, cascadeGap: 25 };
                if (p.menus.length === 1 && !cur.elements.length && cur.id === 'main') {
                    // buttons that open this page itself (a template's __self__) follow the new id
                    const oldId = m.id;
                    m.elements.forEach(el => {
                        if (Array.isArray(el.actions)) el.actions = el.actions.map(a => String(a).replace(new RegExp('^open:' + oldId + '(?=$|\\?)'), 'open:main'));
                    });
                    m.id = 'main';
                    p.menus = [m];
                    E.menuIndex = 0;
                } else {
                    p.menus.push(m);
                    E.menuIndex = p.menus.length - 1;
                }
            }
        }
        E.selected = null;
        E.propsMode = null;
        E.changed();
        E.zoomFit();
        GS.toast(state.linked ? `Added ${T().SET.length} linked menu pages` : 'Template added', 'ok');
    }

    function wireControls(root) {
        const big = root.querySelector('#gs-tpl-big');
        const tplBox = root.querySelector('.gs-tpl');
        if (tplBox) tplBox.classList.toggle('linked', state.tab === 'kits' && state.linked);

        const titleIn = root.querySelector('#gs-tpl-title');
        if (titleIn) {
            const L = T().LAYOUTS.find(l => l.id === state.layout);
            titleIn.placeholder = L ? L.title : '';
            titleIn.value = state.title;
            titleIn.addEventListener('input', (e) => { state.title = e.target.value.trim(); drawBig(root); });
        }
        root.querySelectorAll('[name="gs-tpl-mode"]').forEach(x => x.addEventListener('change', () => { state.mode = x.value; }));
        root.querySelectorAll('[name="gs-tpl-set-mode"]').forEach(x => x.addEventListener('change', () => { state.setMode = x.value; }));
        const fsIn = root.querySelector('#gs-tpl-fullscreen');
        if (fsIn) fsIn.addEventListener('change', (e) => { state.fullscreen = e.target.checked; });
        const moIn = root.querySelector('#gs-tpl-motion');
        if (moIn) moIn.addEventListener('change', (e) => { state.motion = e.target.checked; });
        const lnkIn = root.querySelector('#gs-tpl-linked');
        if (lnkIn) lnkIn.addEventListener('change', (e) => {
            state.linked = e.target.checked;
            if (tplBox) tplBox.classList.toggle('linked', state.linked);
            drawBig(root);
        });
        if (big) {
            big.addEventListener('mousemove', (e) => {
                if (!page) return;
                const rc = big.getBoundingClientRect();
                const x = (e.clientX - rc.left) / rc.width * page.width, y = (e.clientY - rc.top) / rc.height * page.height;
                let idx = -1, bi = -1;
                (page.elements || []).forEach(el => {
                    if (el.hidden || el.type !== 'button') return;
                    bi++;
                    if (x >= el.x && y >= el.y && x < el.x + el.w && y < el.y + el.h) idx = bi;
                });
                if (idx !== hover) { hover = idx; drawBig(root); }
            });
            big.addEventListener('mouseleave', () => { if (hover !== -1) { hover = -1; drawBig(root); } });
        }
    }

    async function open() {
        state.title = '';
        hover = -1;
        let unsubItems = null;
        const r = await GS.modal('Menu from Template', body(), [['cancel', 'Cancel'], ['create', 'Create', 'primary']], {
            cls: 'xwide',
            onOpen: (root) => {
                const redrawModal = () => {
                    const wrap = root.querySelector('.gs-tpl-wrap');
                    if (wrap) wrap.outerHTML = body();
                    wireControls(root);
                    drawBig(root);
                    drawThumbs(root);
                };
                // item pictures downloaded while this window is open (automatic download): draw them
                if (GS.Items && GS.Items.onUpdate) unsubItems = GS.Items.onUpdate(() => { if (document.body.contains(root)) redrawModal(); });
                root.addEventListener('click', (e) => {
                    const tabBtn = e.target.closest('[data-tpl-tab]');
                    if (tabBtn) {
                        const nt = tabBtn.dataset.tplTab;
                        if (nt !== state.tab) {
                            state.tab = nt;
                            hover = -1;
                            redrawModal();
                        }
                        return;
                    }
                    if (e.target.closest('[data-tpl-assets]')) {
                        GS.Items.downloadDialog().then(n => {
                            if (n) {
                                e.target.closest('.gs-tpl-hint').textContent = `${n} item pictures loaded.`;
                                drawBig(root); drawThumbs(root);
                            }
                        });
                        return;
                    }
                    const sBtn = e.target.closest('[data-set]');
                    if (sBtn) {
                        state.setId = sBtn.dataset.set;
                        state.setPageIndex = 0;
                        root.querySelectorAll('[data-set]').forEach(x => x.classList.toggle('active', x === sBtn));
                        hover = -1;
                        drawBig(root);
                        return;
                    }
                    const pBtn = e.target.closest('[data-set-page]');
                    if (pBtn) {
                        state.setPageIndex = Number(pBtn.dataset.setPage) || 0;
                        hover = -1;
                        drawBig(root);
                        return;
                    }
                    const li = e.target.closest('[data-layout]');
                    if (li) {
                        state.layout = li.dataset.layout;
                        root.querySelectorAll('[data-layout]').forEach(x => x.classList.toggle('active', x === li));
                        const titleIn = root.querySelector('#gs-tpl-title');
                        if (titleIn) titleIn.placeholder = T().LAYOUTS.find(l => l.id === state.layout).title;
                        hover = -1; drawBig(root);
                        return;
                    }
                    const k = e.target.closest('[data-kit]');
                    if (k) {
                        state.kit = k.dataset.kit;
                        root.querySelectorAll('[data-kit]').forEach(x => x.classList.toggle('active', x === k));
                        drawBig(root); drawThumbs(root);
                    }
                });
                wireControls(root);
                drawBig(root);
                drawThumbs(root);
            }
        });
        if (unsubItems) unsubItems();
        if (r && r.button === 'create') await apply();
    }

    GS.TemplateDialog = { open, state, SETS };
})();
