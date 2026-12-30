/* ========================================
   GUI Studio — Visual Action Builder + PAPI / Variable Picker
   Makes configuring Open Menu, Vault Shop Trade, Multi-Currency, PAPI Requirements,
   External Commands, Sounds, Spin, Scroll, and Messages point-and-click.
   ======================================== */
(function () {
    'use strict';

    const GS = window.GS = window.GS || {};
    const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

    const PAPI_GROUPS = [
        ['Session & Dynamic', [
            ['{qty}', 'Quantity Variable'],
            ['{price}', 'Unit Price'],
            ['{qty*price}', 'Total Price'],
            ['{item_id}', 'Dynamic Item ID'],
            ['{item_name}', 'Dynamic Item Name'],
            ['{mode}', 'Trade Mode (BUY/SELL)'],
            ['{cmd}', 'Dynamic Command'],
        ]],
        ['Player & Server', [
            ['%player_name%', 'Player Name'],
            ['%player_level%', 'XP Level'],
            ['%player_health_rounded%', 'Current Health'],
            ['%player_max_health_rounded%', 'Max Health'],
            ['%player_armor%', 'Armor Points'],
            ['%player_ping%', 'Latency (ms)'],
            ['%server_online%/%server_max_players%', 'Online / Max'],
            ['%statistic_player_kills%', 'Player Kills'],
            ['%statistic_mob_kills%', 'Mob Kills'],
            ['%statistic_hours_played%', 'Hours Played'],
        ]],
        ['Economy & Currencies', [
            ['$%vault_eco_balance_formatted%', 'Vault Money'],
            ['%playerpoints_points%', 'PlayerPoints'],
            ['%coinsengine_balance_gems%', 'CoinsEngine Gems'],
            ['%coinsengine_balance_tokens%', 'CoinsEngine Tokens'],
        ]],
        ['MMOCore & RPG', [
            ['%mmocore_class%', 'MMOCore Class'],
            ['%mmocore_level%', 'MMOCore Level'],
            ['%mmocore_experience%', 'MMOCore EXP'],
            ['%mmocore_next_level_experience%', 'Next Level EXP'],
            ['%mmocore_mana%', 'Current Mana'],
            ['%mmocore_max_mana%', 'Max Mana'],
            ['%mmocore_stamina%', 'Stamina'],
            ['%mmocore_skill_points%', 'Skill Points'],
            ['%mmocore_attribute_points%', 'Attribute Points'],
            ['%mmocore_stat_attack_damage%', 'Attack Damage'],
            ['%mmocore_stat_critical_strike_chance%', 'Crit Chance'],
        ]],
        ['AuraSkills & EcoSkills', [
            ['%auraskills_power%', 'AuraSkills Power'],
            ['%auraskills_mana%', 'AuraSkills Mana'],
            ['%auraskills_mana_max%', 'AuraSkills Max Mana'],
            ['%auraskills_fighting%', 'Fighting Level'],
            ['%auraskills_mining%', 'Mining Level'],
            ['%ecoskills_average_skill_level%', 'EcoSkills Avg'],
        ]],
        ['Permissions & Ranks', [
            ['%luckperms_prefix%', 'LuckPerms Prefix'],
            ['%luckperms_primary_group_name%', 'Primary Rank'],
            ['%luckperms_in_group_vip%', 'In VIP Group'],
        ]],
    ];

    const SOUND_PRESETS = [
        ['minecraft:ui.button.click', 'UI Click'],
        ['minecraft:entity.player.levelup', 'Level Up / Fanfare'],
        ['minecraft:ui.toast.challenge_complete', 'Challenge Complete'],
        ['minecraft:block.anvil.use', 'Anvil Craft / Forge'],
        ['minecraft:entity.experience_orb.pickup', 'XP Orb Pickup'],
        ['minecraft:entity.enderman.teleport', 'Warp / Teleport'],
        ['minecraft:entity.villager.no', 'Error / Denied'],
        ['__custom__', 'Custom Sound ID...'],
    ];

    const CMD_PRESETS = [
        ['', '-- Insert Preset Command --'],
        ['console:mmocore admin give-sp %player_name% 1', 'MMOCore: Give Skill Point'],
        ['console:mmocore admin reset-skills %player_name%', 'MMOCore: Reset Skill Tree'],
        ['console:skills xp add %player_name% fighting 100', 'AuraSkills: Add Fighting XP'],
        ['console:points take %player_name% {price}', 'PlayerPoints: Take Points'],
        ['console:coinsengine take %player_name% gems {price}', 'CoinsEngine: Take Gems'],
        ['console:give %player_name% {item_id} {qty}', 'Give Item (Vanilla Console)'],
        ['console:iagive %player_name% {item_id} {qty}', 'Give Custom Item (ItemsAdder)'],
        ['console:nexo give %player_name% {item_id} {qty}', 'Give Custom Item (Nexo)'],
        ['console:ce item give %player_name% {item_id} {qty}', 'Give Custom Item (CraftEngine)'],
        ['console:eco take %player_name% {qty*price}', 'Take Money (Essentials Eco)'],
        ['console:lp user %player_name% parent add vip', 'Add Rank (LuckPerms)'],
        ['player:shop', 'Open External Shop (/shop)'],
        ['player:warp spawn', 'Teleport Warp (/warp spawn)'],
    ];

    const REQ_OPS = ['>=', '<=', '==', '!=', '>', '<', 'contains', '!contains', 'perm'];

    function dec(s) {
        try { return decodeURIComponent(String(s || '')); }
        catch (e) { return String(s || ''); }
    }

    function encVal(s) {
        return encodeURIComponent(String(s == null ? '' : s)).replace(/%20/g, '%20');
    }

    function rightSplit3(rest) {
        const i2 = rest.lastIndexOf(':');
        if (i2 <= 0) return [rest, '1', '100'];
        const i1 = rest.lastIndexOf(':', i2 - 1);
        if (i1 <= 0) return [rest.slice(0, i2), '1', rest.slice(i2 + 1)];
        return [rest.slice(0, i1), rest.slice(i1 + 1, i2), rest.slice(i2 + 1)];
    }

    /** The | before the message: not one inside a token such as {saved:xp|0} (same as KaizerCore) */
    function barOf(s) {
        let depth = 0;
        for (let i = 0; i < s.length; i++) {
            if (s[i] === '{') depth++;
            else if (s[i] === '}') depth = Math.max(0, depth - 1);
            else if (s[i] === '|' && !depth) return i;
        }
        return -1;
    }

    function parseRequire(rest) {
        const bar = barOf(rest);
        const expr = (bar >= 0 ? rest.slice(0, bar) : rest).trim();
        const failMsg = bar >= 0 ? rest.slice(bar + 1).trim() : '';
        if (/^perm:/i.test(expr)) {
            return { kind: 'require', op: 'perm', left: expr.slice(5).trim(), right: '', failMsg };
        }
        const m = /^(.*?)\s*(>=|<=|==|!=|!contains|contains|>|<|=)\s*(.*)$/i.exec(expr);
        if (m) {
            return { kind: 'require', op: m[2] === '=' ? '==' : m[2].toLowerCase(), left: m[1].trim(), right: m[3].trim(), failMsg };
        }
        return { kind: 'require', op: '>=', left: expr, right: '1', failMsg };
    }

    // playertime: / playerweather: what only this player sees
    const DAY_TIMES = [['day', 'Morning'], ['noon', 'Noon'], ['sunset', 'Sunset'], ['night', 'Night'], ['midnight', 'Midnight'], ['reset', 'Back to the real time']];
    const WEATHERS = [['clear', 'Clear sky'], ['rain', 'Rain'], ['reset', 'Back to the real weather']];
    // ah:<what>[:<value>]: [what, label, choices of the value | placeholder of a text box | nothing]
    const AH_ACTIONS = [
        ['tab', 'Open a tab', [['market', 'Market'], ['my', 'My items'], ['expired', 'Expired']]],
        ['cat', 'Show a category', [['all', 'All'], ['weapons', 'Weapons & armor'], ['tools', 'Tools'], ['ores', 'Ores'], ['blocks', 'Blocks'], ['food', 'Food'], ['potions', 'Potions'], ['misc', 'Other']]],
        ['sort', 'Change the order', [['next', 'Next order'], ['newest', 'Newest first'], ['price_asc', 'Cheapest first'], ['price_desc', 'Most expensive first'], ['expiring', 'Ending soon first']]],
        ['page', 'Turn the page', [['next', 'Next page'], ['prev', 'Previous page'], ['1', 'First page']]],
        ['search', 'Search', '{search}'],
        ['clearsearch', 'Clear the search'],
        ['select', 'Choose a listing (slot)', '1'],
        ['action', 'Buy / cancel / claim the chosen listing'],
        ['confirm_buy', 'Buy without asking again'],
        ['sellprompt', 'Ask for a price, then sell the held item'],
        ['sell', 'Sell the held item for', '{price}'],
        ['claimmoney', 'Collect the money of sold items'],
    ];
    /** first : that is not inside a {token:…} */
    function colonOf(s) {
        let depth = 0;
        for (let i = 0; i < s.length; i++) {
            if (s[i] === '{') depth++;
            else if (s[i] === '}') depth = Math.max(0, depth - 1);
            else if (s[i] === ':' && !depth) return i;
        }
        return -1;
    }
    /** the value a freshly chosen ah: action starts with */
    const ahFirst = (what) => { const d = AH_ACTIONS.find(x => x[0] === what); return d && d[2] ? (Array.isArray(d[2]) ? d[2][0][0] : d[2]) : ''; };
    const split2 = (s) => { const c = colonOf(s); return c < 0 ? [s.trim(), ''] : [s.slice(0, c).trim(), s.slice(c + 1).trim()]; };

    function parseLine(raw) {
        const s = String(raw || '').trim();
        if (!s) return null;
        if (/^(back|close|next|prev)$/i.test(s)) {
            return { kind: 'nav', nav: s.toLowerCase() };
        }
        let m;
        if ((m = /^require:(.*)$/i.exec(s))) {
            return parseRequire(m[1]);
        }
        if ((m = /^cooldown:\s*(\d+(?:\.\d+)?)\s*([smhdw]?)\s*(?:@\s*([A-Za-z0-9_.\-]+))?\s*(?:\|(.*))?$/i.exec(s))) {
            return { kind: 'cooldown', amount: m[1], unit: (m[2] || 's').toLowerCase(), key: m[3] || '', failMsg: (m[4] || '').trim() };
        }
        if ((m = /^limit:\s*(\d+)\s*(?:\/\s*([a-z]+))?\s*(?:@\s*([A-Za-z0-9_.\-]+))?\s*(?:\|(.*))?$/i.exec(s))) {
            const per = String(m[2] || 'ever').toLowerCase();
            return { kind: 'limit', max: m[1], period: /^d/.test(per) ? 'day' : /^w/.test(per) ? 'week' : /^m/.test(per) ? 'month' : 'ever', key: m[3] || '', failMsg: (m[4] || '').trim() };
        }
        if ((m = /^points:(take|give):(.*)$/i.exec(s))) {
            return { kind: 'currency', cMode: 'points_' + m[1].toLowerCase(), currencyId: 'points', amount: m[2].trim() || '1' };
        }
        if ((m = /^currency:([^:]+):(take|give):(.*)$/i.exec(s))) {
            return { kind: 'currency', cMode: 'ce_' + m[2].toLowerCase(), currencyId: m[1].trim(), amount: m[3].trim() || '1' };
        }
        if ((m = /^toggle:(.*)$/i.exec(s))) {
            const spec = m[1].trim();
            const c = spec.indexOf(':');
            return { kind: 'toggle', varName: (c >= 0 ? spec.slice(0, c) : spec).trim(), mode: c >= 0 ? spec.slice(c + 1).trim().toLowerCase() : 'flip' };
        }
        if ((m = /^open:([^?]+)(?:\?(.*))?$/i.exec(s))) {
            const params = [];
            if (m[2]) {
                m[2].split('&').forEach(pair => {
                    const eq = pair.indexOf('=');
                    if (eq > 0) params.push({ k: dec(pair.slice(0, eq).trim()), v: dec(pair.slice(eq + 1).trim()) });
                });
            }
            return { kind: 'open', target: m[1].trim(), params };
        }
        if ((m = /^trade:([^:]+):(.+)$/i.exec(s))) {
            const [item, qty, price] = rightSplit3(m[2]);
            return { kind: 'economy', mode: 'trade', tradeMode: m[1].trim(), item, qty, price };
        }
        if ((m = /^(buy|sell):(.+)$/i.exec(s))) {
            const [item, qty, price] = rightSplit3(m[2]);
            return { kind: 'economy', mode: m[1].toLowerCase(), tradeMode: '{mode}', item, qty, price };
        }
        if ((m = /^sellhand:(.*)$/i.exec(s))) {
            return { kind: 'economy', mode: 'sellhand', tradeMode: 'SELL HAND', item: '', qty: '1', price: m[1].trim() || '25' };
        }
        if ((m = /^pay:(.*)$/i.exec(s))) {
            return { kind: 'economy', mode: 'pay', tradeMode: 'PAY', item: '', qty: '1', price: m[1].trim() || '{price}' };
        }
        if ((m = /^(player|cmd|command|console):(.*)$/i.exec(s))) {
            return { kind: 'command', runner: m[1].toLowerCase() === 'console' ? 'console' : 'player', cmd: m[2].trim() };
        }
        if ((m = /^sound:(.*)$/i.exec(s))) {
            return { kind: 'sound', sound: m[1].trim() };
        }
        if ((m = /^(?:message|msg):(.*)$/i.exec(s))) {
            return { kind: 'message', text: m[1].trim() };
        }
        if ((m = /^spin(?::(.*))?$/i.exec(s))) {
            return { kind: 'spin', target: (m[1] || '').trim() };
        }
        if ((m = /^event:(.*)$/i.exec(s))) {
            return { kind: 'event', key: m[1].trim() };
        }
        if ((m = /^map:(.*)$/i.exec(s))) {
            return { kind: 'map', move: m[1].trim().toLowerCase() };
        }
        if ((m = /^scroll:([^:]+):(.*)$/i.exec(s))) {
            return { kind: 'scroll', target: m[1].trim(), arg: m[2].trim() };
        }
        if ((m = /^(set|add|mul):([^=]+)=(.*)$/i.exec(s))) {
            return { kind: 'var', op: m[1].toLowerCase(), varName: m[2].trim(), val: m[3].trim() };
        }
        if ((m = /^save:\s*([^=]+?)\s*(\+=|-=|=)\s*(.*)$/i.exec(s))) {
            return { kind: 'save', key: m[1], saveOp: m[2], val: m[3].trim() };
        }
        if ((m = /^server:(.*)$/i.exec(s))) {
            return { kind: 'server', server: m[1].trim() };
        }
        if ((m = /^playertime:(.*)$/i.exec(s))) {
            return { kind: 'ptime', when: m[1].trim() || 'reset' };
        }
        if ((m = /^playerweather:(.*)$/i.exec(s))) {
            return { kind: 'pweather', weather: m[1].trim() || 'reset' };
        }
        if ((m = /^input:(.*)$/i.exec(s))) {
            return { kind: 'input', target: m[1].trim() };
        }
        if ((m = /^ah:(.*)$/i.exec(s))) {
            const [what, val] = split2(m[1]);
            return { kind: 'ah', what: AH_ACTIONS.some(x => x[0] === what.toLowerCase()) ? what.toLowerCase() : what, val };
        }
        if ((m = /^sk:(.*)$/i.exec(s))) {
            const [name, arg] = split2(m[1]);
            return { kind: 'sk', name, arg };
        }
        return { kind: 'other', raw: s };
    }

    function serializeAction(a) {
        if (!a) return '';
        if (a.kind === 'nav') return a.nav || 'back';
        if (a.kind === 'require') {
            const expr = a.op === 'perm'
                ? `perm:${String(a.left || '').trim()}`
                : `${String(a.left || '%player_level%').trim()} ${a.op || '>='} ${String(a.right || '1').trim()}`;
            return a.failMsg && String(a.failMsg).trim() ? `require:${expr} | ${String(a.failMsg).trim()}` : `require:${expr}`;
        }
        if (a.kind === 'cooldown' || a.kind === 'limit') {
            const key = String(a.key || '').trim().replace(/[^A-Za-z0-9_.-]/g, '_');
            const head = a.kind === 'cooldown'
                ? `cooldown:${Math.max(0, Number(a.amount) || 1)}${['s', 'm', 'h', 'd', 'w'].includes(a.unit) ? (a.unit === 's' ? '' : a.unit) : ''}`
                : `limit:${Math.max(1, parseInt(a.max, 10) || 1)}/${a.period || 'ever'}`;
            const msg = String(a.failMsg || '').trim();
            return `${head}${key ? '@' + key : ''}${msg ? ' | ' + msg : ''}`;
        }
        if (a.kind === 'currency') {
            const amt = String(a.amount || '1').trim();
            if (a.cMode === 'points_take') return `points:take:${amt}`;
            if (a.cMode === 'points_give') return `points:give:${amt}`;
            const cid = String(a.currencyId || 'gems').trim() || 'gems';
            const op = a.cMode === 'ce_give' ? 'give' : 'take';
            return `currency:${cid}:${op}:${amt}`;
        }
        if (a.kind === 'toggle') {
            const vn = String(a.varName || 'flag').trim();
            return a.mode && a.mode !== 'flip' ? `toggle:${vn}:${a.mode}` : `toggle:${vn}`;
        }
        if (a.kind === 'open') {
            const base = 'open:' + (a.target || 'main').trim();
            const qs = (a.params || [])
                .filter(p => String(p.k || '').trim())
                .map(p => `${encodeURIComponent(String(p.k).trim())}=${encVal(p.v)}`)
                .join('&');
            return qs ? `${base}?${qs}` : base;
        }
        if (a.kind === 'economy') {
            if (a.mode === 'pay') return `pay:${String(a.price || '0').trim()}`;
            if (a.mode === 'sellhand') return `sellhand:${String(a.price || '25').trim()}`;
            if (a.mode === 'trade') return `trade:${a.tradeMode || '{mode}'}:${a.item || '{item_id}'}:${a.qty || '{qty}'}:${a.price || '{qty*price}'}`;
            return `${a.mode}:${a.item || 'minecraft:diamond'}:${a.qty || '1'}:${a.price || '100'}`;
        }
        if (a.kind === 'command') {
            return `${a.runner === 'console' ? 'console' : 'player'}:${String(a.cmd || '').trim()}`;
        }
        if (a.kind === 'sound') return `sound:${String(a.sound || 'minecraft:ui.button.click').trim()}`;
        if (a.kind === 'message') return `message:${String(a.text || '')}`;
        if (a.kind === 'spin') return `spin:${String(a.target || '').trim()}`;
        if (a.kind === 'scroll') return `scroll:${String(a.target || '').trim()}:${String(a.arg || '0:28').trim()}`;
        if (a.kind === 'map') return `map:${String(a.move || 'home').trim()}`;
        if (a.kind === 'event') return `event:${String(a.key || '').trim() || 'my_event'}`;
        if (a.kind === 'save') return `save:${String(a.key || '').trim() || 'my_value'}${a.saveOp || '='}${String(a.val == null ? '' : a.val).trim()}`;
        if (a.kind === 'server') return `server:${String(a.server || '').trim()}`;
        if (a.kind === 'ptime') return `playertime:${String(a.when || 'reset').trim()}`;
        if (a.kind === 'pweather') return `playerweather:${String(a.weather || 'reset').trim()}`;
        if (a.kind === 'input') return `input:${String(a.target || '').trim()}`;
        if (a.kind === 'ah') {
            const val = String(a.val == null ? '' : a.val).trim();
            return `ah:${a.what || 'tab'}${val ? ':' + val : ''}`;
        }
        if (a.kind === 'sk') {
            const arg = String(a.arg || '').trim();
            return `sk:${String(a.name || 'my_action').trim()}${arg ? ':' + arg : ''}`;
        }
        if (a.kind === 'var') return `${a.op || 'set'}:${String(a.varName || 'qty').trim()}=${String(a.val || '1').trim()}`;
        return String(a.raw || '').trim();
    }

    function serializeList(list) {
        return list.map(serializeAction).filter(Boolean);
    }

    let activeVarMenu = null;
    function closeVarMenu() {
        if (activeVarMenu) { activeVarMenu.remove(); activeVarMenu = null; }
    }

    function renderVarList(filterText) {
        const q = String(filterText || '').trim().toLowerCase();
        const parts = [];
        for (const [grp, items] of PAPI_GROUPS) {
            const matched = items.filter(([code, desc]) => !q || code.toLowerCase().includes(q) || desc.toLowerCase().includes(q) || grp.toLowerCase().includes(q));
            if (!matched.length) continue;
            parts.push(`<div class="gs-var-group">${esc(grp)}</div>`);
            matched.forEach(([code, desc]) => {
                parts.push(`<button type="button" class="gs-var-item" data-val="${esc(code)}"><code>${esc(code)}</code><span>${esc(desc)}</span></button>`);
            });
        }
        return parts.length ? parts.join('') : `<div class="gs-ab-empty">No matching placeholder</div>`;
    }

    // What KaizerCore fills in by itself, in menu texts, conditions and actions (Saved, UseLimits, TextTokens, Homes, AuctionHook)
    const BUILT_IN = 'Built into KaizerCore, no other plugin needed.';
    const GUI_VARS_GROUPS = [
        {
            name: '⚡ GUI Variables',
            install: BUILT_IN + ' They live while menus are open: a typing box, a slider or "set:" fills them, or open:page?name=value.',
            items: [
                { p: '{<variable>}', d: 'Any variable: the name of a typing box, slider, dropdown or switch, or from set: / open:page?name=value' },
                { p: '{qty}', d: 'Quantity variable from Input or URL param' },
                { p: '{price}', d: 'Unit price parameter' },
                { p: '{qty*price}', d: 'Calculated total price (two variables with + - * /)' },
                { p: '{item_id}', d: 'Dynamic item id passed to confirm menu' },
                { p: '{item_name}', d: 'Dynamic item display name' },
                { p: '{mode}', d: 'Trade mode (Buy / Sell)' },
                { p: '{cmd}', d: 'Dynamic command string' },
            ],
        },
        {
            name: '⚡ Saved & Limits',
            install: BUILT_IN + ' Kept on the player, also after a restart.',
            items: [
                { p: '{saved:<key>|0}', d: 'Value kept with save:key=…, save:key+=1 or save:key-=1. Behind the | stands what to show when there is none' },
                { p: '{toggle:<key>}', d: 'true or false: an on / off kept with toggle:key' },
                { p: '{cooldown:<key>}', d: 'Time left of a Cooldown with this key, such as 4m 5s. Empty when it is over' },
                { p: '{ready:<key>}', d: 'true when the Cooldown or Usage Limit with this key lets the player click again' },
                { p: '{uses:<key>}', d: 'How many uses of a Usage Limit with this key are left' },
                { p: '{account:state}', d: 'AuthMe: in (signed in), out (has an account), new (no account yet)' },
                { p: '{account:min}', d: 'AuthMe: shortest password allowed' },
            ],
        },
        {
            name: '⚡ Sums, Bars & Time',
            install: BUILT_IN + ' PlaceholderAPI placeholders work inside them.',
            items: [
                { p: '{calc:<%player_level%*10+5>}', d: 'A sum: + - * / ( ) and floor( ) ceil( ) round( ) min( , ) max( , )' },
                { p: '{calc:floor(<%player_exp%/100>)}', d: 'A sum rounded down' },
                { p: '{bar:<%player_health%>/20:10:&c■:&8■}', d: 'Progress bar as text: value / max : cells : full cell : empty cell' },
                { p: '{countdown:<2027-01-01 00:00>|Started!}', d: 'Time left to a date (server time). Behind the | stands the text once it is over' },
                { p: '{countdown:daily <20:00>}', d: 'Time left to this hour every day' },
                { p: '{countdown:weekly <sat 20:00>}', d: 'Time left to this day and hour every week (mon tue wed thu fri sat sun)' },
            ],
        },
        {
            name: '⚡ Homes & Worlds',
            install: BUILT_IN + ' Homes come from the homes plugin of the server (such as EssentialsX or HuskHomes). Numbers start at 1.',
            items: [
                { p: '{home_count}', d: 'How many homes the player has' },
                { p: '{home_1}', d: 'Name of home 1 (2, 3, … for the next ones)' },
                { p: '{home_1_world}', d: 'World of home 1' },
                { p: '{home_1_x}', d: 'X of home 1 (also _y and _z)' },
                { p: '{homes_plugin}', d: 'The plugin the homes come from' },
                { p: '{world}', d: 'World the player is in, or the one given with open:page?world=name' },
                { p: '{world_count}', d: 'How many worlds are loaded' },
                { p: '{world_1}', d: 'Name of loaded world 1 (2, 3, …)' },
            ],
        },
        {
            name: '⚡ Auction House',
            install: 'Built into KaizerCore, needs zAuctionHouse. Slots start at 1.',
            items: [
                { p: '{ah_installed}', d: 'true when zAuctionHouse is there' },
                { p: '{ah_total}', d: 'How many listings there are' },
                { p: '{ah_page_text}', d: 'Page such as 1 / 4 (also {ah_page} and {ah_pages})' },
                { p: '{ah_tab}', d: 'Open tab: market, my or expired ({ah_tab_label} = its name)' },
                { p: '{ah_cat}', d: 'Chosen category' },
                { p: '{ah_sort_label}', d: 'Name of the chosen order ({ah_sort} = its id)' },
                { p: '{ah_search_display}', d: 'What is searched for ({ah_search} = empty when nothing)' },
                { p: '{ah_s1_present}', d: 'Slot 1: true when there is a listing' },
                { p: '{ah_s1_selected}', d: 'Slot 1: true when it is the chosen one' },
                { p: '{ah_s1_name}', d: 'Slot 1: item name' },
                { p: '{ah_s1_price}', d: 'Slot 1: price' },
                { p: '{ah_s1_qty}', d: 'Slot 1: amount, empty for one' },
                { p: '{ah_s1_time}', d: 'Slot 1: time left' },
                { p: '{ah_s1_seller}', d: 'Slot 1: seller' },
                { p: '{ah_s1_badge}', d: 'Slot 1: BID for a bid' },
                { p: '{ah_s1_tip}', d: 'Slot 1: everything in one line' },
                { p: '{ah_sel_has}', d: 'true when a listing is chosen' },
                { p: '{ah_sel_name}', d: 'Chosen listing: item name' },
                { p: '{ah_sel_price}', d: 'Chosen listing: price' },
                { p: '{ah_sel_unit_price}', d: 'Chosen listing: price for one' },
                { p: '{ah_sel_qty}', d: 'Chosen listing: amount' },
                { p: '{ah_sel_seller}', d: 'Chosen listing: seller' },
                { p: '{ah_sel_time}', d: 'Chosen listing: time left' },
                { p: '{ah_sel_listed}', d: 'Chosen listing: when it was put up' },
                { p: '{ah_sel_tag}', d: 'Chosen listing: MARKET, BID, MY ITEM or EXPIRED' },
                { p: '{ah_sel_btn}', d: 'Chosen listing: text for the buy button' },
            ],
        },
        {
            name: '⚡ KaizerCore for PAPI',
            install: 'For other plugins (scoreboard, chat, holograms): the same values through PlaceholderAPI.',
            items: [
                { p: '%kaizercore_saved_<key>%', d: 'The same as {saved:key}' },
                { p: '%kaizercore_toggle_<key>%', d: 'The same as {toggle:key}' },
                { p: '%kaizercore_account_state%', d: 'The same as {account:state}' },
                { p: '%kaizercore_minimap_on%', d: 'true when the player has the HUD minimap on' },
            ],
        },
    ];

    /** the names this project really uses, ready to click: {saved:…}, {toggle:…}, {cooldown:…}, {ready:…}, {uses:…} and variables */
    function usedInProject() {
        const P = GS.Editor && GS.Editor.project;
        if (!P || !P.menus) return null;
        const found = new Map(), add = (p, d) => { if (!found.has(p)) found.set(p, d); };
        const text = [], vars = [];
        const walk = (v, k) => {
            if (typeof v === 'string') {
                if (k === 'varName' && v.trim()) vars.push(v.trim());
                else if (v.length < 4000 && !v.startsWith('data:')) text.push(v);
            } else if (Array.isArray(v)) v.forEach(x => walk(x, k));
            else if (v && typeof v === 'object') Object.keys(v).forEach(q => walk(v[q], q));
        };
        walk(P.menus, '');
        const N = '([A-Za-z0-9_.\\-]+)', all = (re, fn) => text.forEach(s => { for (const m of s.matchAll(re)) fn(m); });
        // as written in texts first: they carry their own value behind the |
        all(new RegExp('\\{(saved|toggle|cooldown|ready|uses):' + N + '(?:\\|[^{}]*)?\\}', 'g'), m => { if (![...found.keys()].some(p => p.startsWith('{' + m[1] + ':' + m[2]) && /[|}]/.test(p[m[1].length + m[2].length + 2]))) add(m[0], { saved: 'Kept value', toggle: 'Kept on / off', cooldown: 'Time left', ready: 'true when it can be used again', uses: 'Uses left' }[m[1]]); });
        const has = (kind, key) => [...found.keys()].some(p => p.startsWith('{' + kind + ':' + key + '}') || p.startsWith('{' + kind + ':' + key + '|'));
        all(/^\s*save:\s*([A-Za-z0-9_.\-]+?)\s*(?:\+=|-=|=)/g, m => { if (!has('saved', m[1])) add('{saved:' + m[1] + '|0}', 'Kept value'); });
        all(new RegExp('^\\s*toggle:' + N, 'g'), m => { if (!has('toggle', m[1])) add('{toggle:' + m[1] + '}', 'Kept on / off'); });
        all(new RegExp('^\\s*(cooldown|limit):[^@|]*@' + N, 'g'), m => { const k = m[1] === 'limit' ? 'uses' : 'cooldown'; if (!has(k, m[2])) add('{' + k + ':' + m[2] + '}', k === 'uses' ? 'Uses left' : 'Time left'); if (!has('ready', m[2])) add('{ready:' + m[2] + '}', 'true when it can be used again'); });
        all(new RegExp('^\\s*(?:set|add):' + N + '\\s*=', 'g'), m => vars.push(m[1]));
        vars.filter(v => /^[A-Za-z0-9_.\-]+$/.test(v)).forEach(v => add('{' + v + '}', 'Variable'));
        if (!found.size) return null;
        const rank = { v: 0, s: 1, t: 2, c: 3, r: 4, u: 5 }, of = (p) => { const m = p.match(/^\{(saved|toggle|cooldown|ready|uses):/); return m ? rank[m[1][0]] : 0; };
        return { name: '⚡ Used in this project', install: 'Names your pages already use.', items: [...found].map(([p, d]) => ({ p, d })).sort((a, b) => of(a.p) - of(b.p) || a.p.localeCompare(b.p)) };
    }

    /** the KaizerCore groups of the placeholder window: the project's own names first */
    function varGroups() {
        const used = usedInProject();
        return used ? [used].concat(GUI_VARS_GROUPS) : GUI_VARS_GROUPS;
    }

    function openVarMenu(anchor, onPick, opts) {
        if (window.PapiPicker && typeof window.PapiPicker.pick === 'function') {
            window.PapiPicker.pick({
                label: (opts && opts.label) || 'GUI',
                extraGroups: varGroups(),
                onPick: (item) => { if (onPick) onPick(item.p, item); },
            });
            return;
        }
        closeVarMenu();
        const r = anchor.getBoundingClientRect();
        const pop = document.createElement('div');
        pop.className = 'gs-var-pop';
        pop.innerHTML = `<div class="gs-var-head">Insert Placeholder / Variable</div>`
            + `<input type="text" class="gs-var-search" placeholder="Search placeholder (e.g. mmocore, points)..." />`
            + `<div class="gs-var-list">${renderVarList('')}</div>`;
        pop.style.left = Math.max(8, Math.min(window.innerWidth - 300, r.left - 210)) + 'px';
        pop.style.top = Math.min(window.innerHeight - 348, r.bottom + 4) + 'px';
        const search = pop.querySelector('.gs-var-search');
        const listEl = pop.querySelector('.gs-var-list');
        search.addEventListener('input', () => { listEl.innerHTML = renderVarList(search.value); });
        pop.addEventListener('click', (ev) => {
            const btn = ev.target.closest('[data-val]');
            if (!btn) return;
            onPick(btn.dataset.val);
            closeVarMenu();
        });
        document.body.appendChild(pop);
        activeVarMenu = pop;
        setTimeout(() => search.focus(), 0);
        const dismiss = (ev) => {
            if (pop.contains(ev.target) || anchor.contains(ev.target)) return;
            closeVarMenu();
            document.removeEventListener('mousedown', dismiss, true);
        };
        setTimeout(() => document.addEventListener('mousedown', dismiss, true), 0);
    }

    let rawMode = false;

    function renderHtml(el, editor) {
        const menus = editor.project.menus || [];
        const roulettes = editor.menu().elements.filter(x => x.type === 'roulette');
        const scrolls = editor.menu().elements.filter(x => x.type === 'scroll_area');
        const parsed = (el.actions || []).map(parseLine).filter(Boolean);

        let topBar = `<div class="gs-ab-bar">
            <select class="gs-ab-add" id="gs-ab-add">
              <option value="">+ Add Action...</option>
              <optgroup label="Requirements (PAPI Gate)">
                <option value="req">Require Placeholder Condition</option>
                <option value="req:perm">Require Permission Node</option>
                <option value="gate:cooldown">Cooldown (wait between uses)</option>
                <option value="gate:limit">Usage Limit (times per day / week / ever)</option>
              </optgroup>
              <optgroup label="Navigation &amp; Windows">
                <option value="open">Open Menu Page</option>
                <option value="nav:back">Go Back (Previous Menu)</option>
                <option value="nav:close">Close Menu</option>
                <option value="nav:next">Next Page</option>
                <option value="nav:prev">Previous Page</option>
                <option value="server">Send to Another Server (proxy)</option>
              </optgroup>
              <optgroup label="Multi-Currency (PlayerPoints / CoinsEngine)">
                <option value="cur:points_take">PlayerPoints: Take Points</option>
                <option value="cur:points_give">PlayerPoints: Give Points</option>
                <option value="cur:ce_take">CoinsEngine: Take Currency</option>
                <option value="cur:ce_give">CoinsEngine: Give Currency</option>
              </optgroup>
              <optgroup label="Vault Economy (Optional Built-in)">
                <option value="eco:buy">Buy Item (Vault)</option>
                <option value="eco:sell">Sell Item (Vault)</option>
                <option value="eco:sellhand">Sell Held Item (Vault)</option>
                <option value="eco:pay">Pay Money Before Command (Vault)</option>
                <option value="eco:trade">Dynamic Trade ({mode} Confirm)</option>
              </optgroup>
              <optgroup label="External Plugins (Any Plugin)">
                <option value="cmd:player">Run Player Command (/cmd)</option>
                <option value="cmd:console">Run Console Command</option>
              </optgroup>
              <optgroup label="Interactive &amp; Feedback">
                <option value="sound">Play Sound</option>
                <option value="message">Send Chat Message</option>
                <option value="toggle">Toggle Variable (ON / OFF)</option>
                <option value="var:add">Add to Variable (+ / -)</option>
                <option value="var:mul">Multiply Variable (×)</option>
                <option value="var:set">Set Variable (=)</option>
                <option value="save">Keep a Value on the Player (saved)</option>
                <option value="input">Ask for Input (typing box)</option>
                <option value="ptime">Player Time (only they see it)</option>
                <option value="pweather">Player Weather (only they see it)</option>
                <option value="raw:login">AuthMe: Sign In</option>
                <option value="raw:register">AuthMe: Create Account</option>
                <option value="raw:logout">AuthMe: Sign Out</option>
                <option value="spin">Spin Crate Roulette</option>
                <option value="scroll">Scroll Viewport</option>
                <option value="map">Move World Map</option>
              </optgroup>
              <optgroup label="Auction House (zAuctionHouse)">
                <option value="ah:tab">Open a Tab</option>
                <option value="ah:cat">Show a Category</option>
                <option value="ah:sort">Change the Order</option>
                <option value="ah:page">Turn the Page</option>
                <option value="ah:search">Search</option>
                <option value="ah:select">Choose a Listing</option>
                <option value="ah:action">Buy / Cancel / Claim</option>
                <option value="ah:sellprompt">Sell the Held Item</option>
                <option value="ah:claimmoney">Collect Money</option>
              </optgroup>
              <optgroup label="Scripts">
                <option value="sk">Call a Skript / Addon Action</option>
                <option value="event">Tell a Plugin (event key)</option>
              </optgroup>
            </select>
            <button type="button" class="ghost-btn small ${rawMode ? 'active' : ''}" id="gs-ab-raw" title="Toggle Raw Action Code">&lt;/&gt; Raw</button>
        </div>`;

        if (rawMode) {
            return topBar + editor.field('Actions (one per line)', 'actions', (el.actions || []).join('\n'), {
                type: 'textarea', rows: 6,
                hint: 'Supported: <code>require:</code> · <code>cooldown:24h@key</code> · <code>limit:3/day@key</code> · <code>points:</code> · <code>currency:</code> · <code>open:</code> · <code>buy/sell/trade:</code> · <code>player/console:</code> · <code>toggle:</code> · <code>save:key+=1</code> · <code>auth:</code> · <code>input:</code> · <code>server:</code> · <code>playertime:</code> · <code>playerweather:</code> · <code>ah:</code> · <code>sk:</code> · <code>sound:</code> · <code>message:</code>'
            });
        }

        if (!parsed.length) {
            return topBar + `<div class="gs-ab-empty">No actions yet. Pick an action from <b>+ Add Action...</b> above (or use <b>+ Ask Confirm</b>).</div>`;
        }

        const cards = parsed.map((a, idx) => {
            const headBtns = `<span class="gs-ab-tools">
                ${idx > 0 ? `<button type="button" class="icon-btn small" data-ab-move="${idx}:-1" title="Move Up">▲</button>` : ''}
                ${idx < parsed.length - 1 ? `<button type="button" class="icon-btn small" data-ab-move="${idx}:1" title="Move Down">▼</button>` : ''}
                <button type="button" class="icon-btn small danger" data-ab-del="${idx}" title="Remove">×</button>
            </span>`;

            if (a.kind === 'require') {
                const opSel = REQ_OPS.map(o => `<option value="${esc(o)}" ${o === a.op ? 'selected' : ''}>${esc(o)}</option>`).join('');
                return `<div class="gs-ab-card kind-req">
                    <div class="gs-ab-head"><b>Require Condition (Gate)</b>${headBtns}</div>
                    <div class="gs-ab-rowitem">
                        <input type="text" data-ab-set="${idx}:left" value="${esc(a.left)}" placeholder="${a.op === 'perm' ? 'permission.node' : '%mmocore_skill_points%'}" />
                        <button type="button" class="ghost-btn small" data-ab-var="${idx}:left" title="Insert Variable">{ }</button>
                    </div>
                    <div class="gs-grid2">
                        <select data-ab-set="${idx}:op">${opSel}</select>
                        ${a.op === 'perm' ? '<div></div>' : `<input type="text" data-ab-set="${idx}:right" value="${esc(a.right)}" placeholder="1" />`}
                    </div>
                    <input type="text" data-ab-set="${idx}:failMsg" value="${esc(a.failMsg || '')}" placeholder="Denied msg (e.g. &cNeed 1 Skill Point!)" />
                </div>`;
            }

            if (a.kind === 'cooldown' || a.kind === 'limit') {
                const isCd = a.kind === 'cooldown';
                const key = String(a.key || '').trim();
                const units = [['s', 'seconds'], ['m', 'minutes'], ['h', 'hours'], ['d', 'days'], ['w', 'weeks']];
                const pers = [['day', 'per day'], ['week', 'per week'], ['month', 'per month'], ['ever', 'ever (once only)']];
                return `<div class="gs-ab-card kind-req">
                    <div class="gs-ab-head"><b>${isCd ? 'Cooldown' : 'Usage Limit'}</b>${headBtns}</div>
                    <div class="gs-grid2">
                        ${isCd
                            ? `<input type="number" min="1" step="1" data-ab-set="${idx}:amount" value="${esc(a.amount || '1')}" title="Wait time" />
                               <select data-ab-set="${idx}:unit">${units.map(([v, l]) => `<option value="${v}" ${v === (a.unit || 's') ? 'selected' : ''}>${l}</option>`).join('')}</select>`
                            : `<input type="number" min="1" step="1" data-ab-set="${idx}:max" value="${esc(a.max || '1')}" title="Times" />
                               <select data-ab-set="${idx}:period">${pers.map(([v, l]) => `<option value="${v}" ${v === (a.period || 'ever') ? 'selected' : ''}>${l}</option>`).join('')}</select>`}
                    </div>
                    <input type="text" data-ab-set="${idx}:key" value="${esc(key)}" placeholder="Key (buttons with the same key share it)" title="Key: buttons with the same key share one ${isCd ? 'cooldown' : 'counter'}" />
                    <input type="text" data-ab-set="${idx}:failMsg" value="${esc(a.failMsg || '')}" placeholder="${isCd ? 'Denied msg (default: You can use this again in …)' : 'Denied msg (default: No uses left)'}" />
                    <div class="gs-hint">Per player, kept after restarts. Counted only when the other actions work (a failed purchase is not counted).${key ? ` Show it in text: <code>{${isCd ? 'cooldown' : 'uses'}:${esc(key)}}</code> · <code>{ready:${esc(key)}}</code>` : ' Set a key to show it in text.'}</div>
                </div>`;
            }

            if (a.kind === 'currency') {
                const cOpts = [
                    ['points_take', 'PlayerPoints: Take'],
                    ['points_give', 'PlayerPoints: Give'],
                    ['ce_take', 'CoinsEngine: Take'],
                    ['ce_give', 'CoinsEngine: Give'],
                ];
                const isCe = a.cMode && a.cMode.startsWith('ce_');
                return `<div class="gs-ab-card kind-cur">
                    <div class="gs-ab-head"><b>Multi-Currency</b>${headBtns}</div>
                    <select data-ab-set="${idx}:cMode">${cOpts.map(([v, l]) => `<option value="${v}" ${v === a.cMode ? 'selected' : ''}>${l}</option>`).join('')}</select>
                    <div class="gs-grid2">
                        ${isCe ? `<input type="text" data-ab-set="${idx}:currencyId" value="${esc(a.currencyId)}" placeholder="gems" />` : '<div></div>'}
                        <input type="text" data-ab-set="${idx}:amount" value="${esc(a.amount)}" placeholder="100" />
                    </div>
                </div>`;
            }

            if (a.kind === 'toggle') {
                const tModes = [['flip', 'Flip'], ['on', 'Force ON'], ['off', 'Force OFF']];
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Toggle Variable</b>${headBtns}</div>
                    <div class="gs-grid2">
                        <input type="text" data-ab-set="${idx}:varName" value="${esc(a.varName)}" placeholder="setting_tpa" />
                        <select data-ab-set="${idx}:mode">${tModes.map(([v, l]) => `<option value="${v}" ${v === a.mode ? 'selected' : ''}>${l}</option>`).join('')}</select>
                    </div>
                </div>`;
            }

            if (a.kind === 'open') {
                const mOpts = menus.map(m => `<option value="${esc(m.id)}" ${m.id === a.target ? 'selected' : ''}>${esc(m.title || m.id)} (${esc(m.id)})</option>`).join('')
                    + (menus.some(m => m.id === a.target) ? '' : `<option value="${esc(a.target)}" selected>${esc(a.target)} (missing)</option>`);
                const pRows = (a.params || []).map((pr, pi) => {
                    const isItem = /item/i.test(pr.k);
                    return `<div class="gs-ab-prow">
                        <input type="text" class="gs-ab-pk" data-ab-pk="${idx}:${pi}" value="${esc(pr.k)}" placeholder="key" />
                        <span class="gs-ab-eq">=</span>
                        <input type="text" class="gs-ab-pv" data-ab-pv="${idx}:${pi}" value="${esc(pr.v)}" placeholder="value" />
                        ${isItem ? `<button type="button" class="icon-btn small" data-ab-pickitem="${idx}:${pi}" title="Pick Item">Item</button>` : ''}
                        <button type="button" class="icon-btn small danger" data-ab-delp="${idx}:${pi}" title="Remove param">×</button>
                    </div>`;
                }).join('');
                return `<div class="gs-ab-card kind-open">
                    <div class="gs-ab-head"><b>Open Menu</b>${headBtns}</div>
                    <select class="gs-ab-in" data-ab-set="${idx}:target">${mOpts}</select>
                    <div class="gs-ab-params">${pRows}</div>
                    <button type="button" class="ghost-btn small" data-ab-addp="${idx}">+ Parameter (pass variable)</button>
                </div>`;
            }

            if (a.kind === 'economy') {
                const modes = [
                    ['buy', 'Buy Item (Vault)'],
                    ['sell', 'Sell Item (Vault)'],
                    ['sellhand', 'Sell Held Item (Vault)'],
                    ['pay', 'Pay Money Only (Vault)'],
                    ['trade', 'Auto Trade ({mode} Confirm)'],
                ];
                const mSel = `<select class="gs-ab-in" data-ab-set="${idx}:mode">${modes.map(([v, l]) => `<option value="${v}" ${v === a.mode ? 'selected' : ''}>${l}</option>`).join('')}</select>`;
                let body = '';
                if (a.mode === 'pay') {
                    body = `<div class="gs-grid2">
                        <label class="gs-field"><span>Amount ($)</span><input type="text" data-ab-set="${idx}:price" value="${esc(a.price)}" placeholder="{price}" /></label>
                        <div></div>
                    </div>`;
                } else if (a.mode === 'sellhand') {
                    body = `<label class="gs-field"><span>Unit Price ($ per item)</span><input type="text" data-ab-set="${idx}:price" value="${esc(a.price)}" placeholder="25" /></label>`;
                } else {
                    body = `${a.mode === 'trade' ? `<label class="gs-field"><span>Mode Var</span><input type="text" data-ab-set="${idx}:tradeMode" value="${esc(a.tradeMode)}" /></label>` : ''}
                    <div class="gs-ab-rowitem">
                        <label class="gs-field"><span>Item ID</span><input type="text" data-ab-set="${idx}:item" value="${esc(a.item)}" placeholder="minecraft:diamond or {item_id}" /></label>
                        <button type="button" class="ghost-btn small" data-ab-pickeco="${idx}">Pick</button>
                    </div>
                    <div class="gs-grid2">
                        <label class="gs-field"><span>Qty</span><input type="text" data-ab-set="${idx}:qty" value="${esc(a.qty)}" placeholder="1 or {qty}" /></label>
                        <label class="gs-field"><span>Total Price ($)</span><input type="text" data-ab-set="${idx}:price" value="${esc(a.price)}" placeholder="{qty*price}" /></label>
                    </div>`;
                }
                return `<div class="gs-ab-card kind-eco">
                    <div class="gs-ab-head"><b>Vault Economy (Built-in)</b>${headBtns}</div>
                    ${mSel}${body}
                </div>`;
            }

            if (a.kind === 'command') {
                return `<div class="gs-ab-card kind-cmd">
                    <div class="gs-ab-head"><b>Run Command (Any Plugin)</b>${headBtns}</div>
                    <div class="gs-grid2">
                        <select data-ab-set="${idx}:runner">
                            <option value="player" ${a.runner === 'player' ? 'selected' : ''}>Run as Player</option>
                            <option value="console" ${a.runner === 'console' ? 'selected' : ''}>Run as Console</option>
                        </select>
                        <select data-ab-preset="${idx}">
                            ${CMD_PRESETS.map(([cmdVal, lbl]) => `<option value="${esc(cmdVal)}">${esc(lbl)}</option>`).join('')}
                        </select>
                    </div>
                    <div class="gs-ab-rowitem">
                        <input type="text" data-ab-set="${idx}:cmd" value="${esc(a.cmd)}" placeholder="Command without slash..." />
                        <button type="button" class="ghost-btn small" data-ab-var="${idx}:cmd" title="Insert Variable">{ }</button>
                    </div>
                </div>`;
            }

            if (a.kind === 'sound') {
                const baseKey = a.sound.split(';')[0].trim();
                const isKnown = SOUND_PRESETS.some(([k]) => k === a.sound || k === baseKey);
                const opts = SOUND_PRESETS.map(([k, l]) => `<option value="${esc(k)}" ${(a.sound === k || baseKey === k) ? 'selected' : ''}>${esc(l)}</option>`).join('');
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Play Sound</b>${headBtns}</div>
                    <select data-ab-soundpick="${idx}">${opts}</select>
                    ${!isKnown ? `<input type="text" data-ab-set="${idx}:sound" value="${esc(a.sound)}" placeholder="minecraft:ui.button.click" />` : ''}
                </div>`;
            }

            if (a.kind === 'nav') {
                const navOpts = [['back', '← Go Back (Previous Menu)'], ['close', '✕ Close Menu'], ['next', '▶ Next Page'], ['prev', '◀ Previous Page']];
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Menu Navigation</b>${headBtns}</div>
                    <select data-ab-set="${idx}:nav">${navOpts.map(([v, l]) => `<option value="${v}" ${v === a.nav ? 'selected' : ''}>${l}</option>`).join('')}</select>
                </div>`;
            }

            if (a.kind === 'message') {
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Send Chat Message</b>${headBtns}</div>
                    <div class="gs-ab-rowitem">
                        <input type="text" data-ab-set="${idx}:text" value="${esc(a.text)}" placeholder="&aHello %player_name%!" />
                        <button type="button" class="ghost-btn small" data-ab-var="${idx}:text" title="Insert Variable">{ }</button>
                    </div>
                </div>`;
            }

            if (a.kind === 'var') {
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Session Variable</b>${headBtns}</div>
                    <div class="gs-grid3">
                        <input type="text" data-ab-set="${idx}:varName" value="${esc(a.varName)}" placeholder="qty" />
                        <select data-ab-set="${idx}:op">
                            <option value="add" ${a.op === 'add' ? 'selected' : ''}>Add (+)</option>
                            <option value="set" ${a.op === 'set' ? 'selected' : ''}>Set (=)</option>
                            <option value="mul" ${a.op === 'mul' ? 'selected' : ''}>Multiply (×)</option>
                        </select>
                        <input type="text" data-ab-set="${idx}:val" value="${esc(a.val)}" placeholder="1" />
                    </div>
                </div>`;
            }

            if (a.kind === 'spin') {
                const rOpts = roulettes.length
                    ? roulettes.map(r => `<option value="${esc(r.id)}" ${r.id === a.target ? 'selected' : ''}>${esc(r.name || r.id)}</option>`).join('')
                    : `<option value="${esc(a.target || '')}">${esc(a.target || '(no roulette on page)')}</option>`;
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Spin Crate Roulette</b>${headBtns}</div>
                    <select data-ab-set="${idx}:target">${rOpts}</select>
                </div>`;
            }

            if (a.kind === 'scroll') {
                const sOpts = scrolls.length
                    ? scrolls.map(sc => `<option value="${esc(sc.id)}" ${sc.id === a.target ? 'selected' : ''}>${esc(sc.name || sc.id)}</option>`).join('')
                    : `<option value="${esc(a.target || '')}">${esc(a.target || '(no scroll area on page)')}</option>`;
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Scroll Viewport</b>${headBtns}</div>
                    <div class="gs-grid2">
                        <select data-ab-set="${idx}:target">${sOpts}</select>
                        <input type="text" data-ab-set="${idx}:arg" value="${esc(a.arg)}" placeholder="0:28 or reset" />
                    </div>
                </div>`;
            }

            if (a.kind === 'event') {
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Tell a Plugin</b>${headBtns}</div>
                    <input type="text" data-ab-set="${idx}:key" value="${esc(a.key)}" placeholder="my_event" spellcheck="false" />
                    <div class="gs-hint">KaizerCore passes this key to other plugins (MenuClickEvent). By itself it does nothing.</div>
                </div>`;
            }

            if (a.kind === 'map') {
                const mOpts = [['up', '▲ Move up (north)'], ['down', '▼ Move down (south)'], ['left', '◀ Move left (west)'], ['right', '▶ Move right (east)'],
                    ['in', '+ Zoom in (closer)'], ['out', '− Zoom out (see more)'], ['home', '● Back to the player'],
                    ['to', '⌖ Show a place (X Z)'], ['markers', 'Pins on / off'], ['names', 'Names of the pins on / off']];
                const place = /^to\b/i.test(a.move || '') ? String(a.move).slice(2).trim() : null;
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Move World Map</b>${headBtns}</div>
                    <select data-ab-set="${idx}:move">${mOpts.map(([v, l]) => `<option value="${v}" ${v === (place === null ? a.move : 'to') ? 'selected' : ''}>${l}</option>`).join('')}</select>
                    ${place === null ? '' : `<input type="text" data-ab-set="${idx}:mapPlace" value="${esc(place)}" placeholder="{home_1_x} {home_1_z}" />`}
                    <div class="gs-hint">Moves the page's big maps. Bedrock: the page opens again around the new spot. Java: at once.</div>
                </div>`;
            }

            // a value that is none of the choices (another spelling, a {variable}) stays as it is
            const choice = (field, list, cur) => `<select data-ab-set="${idx}:${field}">${list.map(([v, l]) => `<option value="${esc(v)}" ${v === cur ? 'selected' : ''}>${esc(l)}</option>`).join('')}${list.some(([v]) => v === cur) ? '' : `<option value="${esc(cur)}" selected>${esc(cur || '(choose)')}</option>`}</select>`;
            const textRow = (field, val, ph) => `<div class="gs-ab-rowitem">
                        <input type="text" data-ab-set="${idx}:${field}" value="${esc(val)}" placeholder="${esc(ph)}" />
                        <button type="button" class="ghost-btn small" data-ab-var="${idx}:${field}" title="Insert Variable">{ }</button>
                    </div>`;

            if (a.kind === 'save') {
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Keep a Value on the Player</b>${headBtns}</div>
                    <div class="gs-grid3">
                        <input type="text" data-ab-set="${idx}:key" value="${esc(a.key)}" placeholder="points" title="Name of the value" />
                        ${choice('saveOp', [['=', 'Set (=)'], ['+=', 'Add (+)'], ['-=', 'Take (−)']], a.saveOp)}
                        <input type="text" data-ab-set="${idx}:val" value="${esc(a.val)}" placeholder="${a.saveOp === '=' ? 'empty = forget it' : '1'}" />
                    </div>
                    <div class="gs-hint">Kept after a restart. Show it with <code>{saved:${esc(a.key)}|0}</code></div>
                </div>`;
            }

            if (a.kind === 'server') {
                return `<div class="gs-ab-card kind-cmd">
                    <div class="gs-ab-head"><b>Send to Another Server</b>${headBtns}</div>
                    ${textRow('server', a.server, 'lobby')}
                    <div class="gs-hint">The server's name in the config of your proxy (Velocity / BungeeCord).</div>
                </div>`;
            }

            if (a.kind === 'ptime') {
                const known = DAY_TIMES.some(([v]) => v === a.when);
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Player Time</b>${headBtns}</div>
                    <select data-ab-set="${idx}:when">${DAY_TIMES.map(([v, l]) => `<option value="${v}" ${v === a.when ? 'selected' : ''}>${l}</option>`).join('')}<option value="${known ? '13000' : esc(a.when)}" ${known ? '' : 'selected'}>Exact time (0 to 24000)…</option></select>
                    ${known ? '' : textRow('when', a.when, '13000')}
                    <div class="gs-hint">Only this player sees it. It stays until "Back to the real time" or until they leave.</div>
                </div>`;
            }

            if (a.kind === 'pweather') {
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Player Weather</b>${headBtns}</div>
                    ${choice('weather', WEATHERS, a.weather)}
                    <div class="gs-hint">Only this player sees it. It stays until "Back to the real weather" or until they leave.</div>
                </div>`;
            }

            if (a.kind === 'input') {
                const boxes = editor.menu().elements.filter(x => x.type === 'input');
                const cur = (boxes.find(x => x.id === a.target) || boxes.find(x => String(x.varName).toLowerCase() === String(a.target).toLowerCase()) || { id: a.target }).id;
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Ask for Input</b>${headBtns}</div>
                    ${boxes.length ? choice('target', boxes.map(x => [x.id, `${x.name || x.id} {${x.varName}}`]), cur) : `<input type="text" data-ab-set="${idx}:target" value="${esc(a.target)}" placeholder="(no typing box on this page)" />`}
                    <div class="gs-hint">Opens the typing window of this box, as if the player had clicked the box.</div>
                </div>`;
            }

            if (a.kind === 'ah') {
                const def = AH_ACTIONS.find(x => x[0] === a.what), arg = def && def[2];
                return `<div class="gs-ab-card">
                    <div class="gs-ab-head"><b>Auction House</b>${headBtns}</div>
                    ${choice('what', AH_ACTIONS.map(([v, l]) => [v, l]), a.what)}
                    ${Array.isArray(arg) ? choice('val', arg, a.val || (a.what === 'sort' ? 'next' : a.what === 'cat' ? 'all' : a.val)) : arg || a.val ? textRow('val', a.val, arg || '') : ''}
                    <div class="gs-hint">Needs zAuctionHouse. Show listings with <code>{ah_s1_name}</code>, <code>{ah_sel_price}</code>, … (the { } list has them all).</div>
                </div>`;
            }

            if (a.kind === 'sk') {
                return `<div class="gs-ab-card kind-cmd">
                    <div class="gs-ab-head"><b>Call a Skript / Addon Action</b>${headBtns}</div>
                    <input type="text" data-ab-set="${idx}:name" value="${esc(a.name)}" placeholder="my_action" title="Name of the action" />
                    ${textRow('arg', a.arg, 'Value to send along (optional)')}
                    <div class="gs-hint">In Skript: <code>on kaizer action "${esc(a.name)}":</code></div>
                </div>`;
            }

            return `<div class="gs-ab-card">
                <div class="gs-ab-head"><b>Custom Action</b>${headBtns}</div>
                <input type="text" data-ab-set="${idx}:raw" value="${esc(a.raw)}" />
            </div>`;
        }).join('');

        return topBar + `<div class="gs-ab-list">${cards}</div>`;
    }

    function bind(root, el, editor) {
        if (!el || !root) return;
        const parsed = (el.actions || []).map(parseLine).filter(Boolean);

        // Typing keeps the panel as it is: drawing it again would take the cursor out of the field after every letter.
        // One field typed in is one Undo step.
        let typing = null;
        const commit = (rerender = true, field = null) => {
            if (rerender || !field || field !== typing) editor.checkpoint();
            typing = rerender ? null : field;
            el.actions = serializeList(parsed);
            editor.changed(!rerender);
        };

        const rawBtn = root.querySelector('#gs-ab-raw');
        if (rawBtn) rawBtn.addEventListener('click', () => {
            rawMode = !rawMode;
            editor.renderProps();
        });

        const addSel = root.querySelector('#gs-ab-add');
        if (addSel) addSel.addEventListener('change', () => {
            const v = addSel.value;
            if (!v) return;
            const menus = editor.project.menus || [];
            if (v === 'req') parsed.unshift({ kind: 'require', left: '%mmocore_skill_points%', op: '>=', right: '1', failMsg: '&cNeed 1 Skill Point!' });
            else if (v === 'req:perm') parsed.unshift({ kind: 'require', left: 'kaizer.vip', op: 'perm', right: '', failMsg: '&cRequires VIP rank!' });
            else if (v === 'gate:cooldown') parsed.unshift({ kind: 'cooldown', amount: '24', unit: 'h', key: String(el.id || ''), failMsg: '' });
            else if (v === 'gate:limit') parsed.unshift({ kind: 'limit', max: '3', period: 'day', key: String(el.id || ''), failMsg: '' });
            else if (v === 'cur:points_take') parsed.push({ kind: 'currency', cMode: 'points_take', currencyId: 'points', amount: '100' });
            else if (v === 'cur:points_give') parsed.push({ kind: 'currency', cMode: 'points_give', currencyId: 'points', amount: '50' });
            else if (v === 'cur:ce_take') parsed.push({ kind: 'currency', cMode: 'ce_take', currencyId: 'gems', amount: '10' });
            else if (v === 'cur:ce_give') parsed.push({ kind: 'currency', cMode: 'ce_give', currencyId: 'gems', amount: '5' });
            else if (v === 'toggle') parsed.push({ kind: 'toggle', varName: 'setting_tpa', mode: 'flip' });
            else if (v === 'open') parsed.push({ kind: 'open', target: (menus.find(m => m !== editor.menu()) || menus[0] || { id: 'main' }).id, params: [] });
            else if (v.startsWith('nav:')) parsed.push({ kind: 'nav', nav: v.slice(4) });
            else if (v === 'eco:buy') parsed.push({ kind: 'economy', mode: 'buy', tradeMode: 'BUY', item: 'minecraft:diamond_sword', qty: '1', price: '500' });
            else if (v === 'eco:sell') parsed.push({ kind: 'economy', mode: 'sell', tradeMode: 'SELL', item: 'minecraft:diamond', qty: '1', price: '100' });
            else if (v === 'eco:sellhand') parsed.push({ kind: 'economy', mode: 'sellhand', tradeMode: 'SELL HAND', item: '', qty: '1', price: '25' });
            else if (v === 'eco:pay') parsed.push({ kind: 'economy', mode: 'pay', tradeMode: 'PAY', item: '', qty: '1', price: '{price}' });
            else if (v === 'eco:trade') parsed.push({ kind: 'economy', mode: 'trade', tradeMode: '{mode}', item: '{item_id}', qty: '{qty}', price: '{qty*price}' });
            else if (v === 'cmd:player') parsed.push({ kind: 'command', runner: 'player', cmd: 'warp spawn' });
            else if (v === 'cmd:console') parsed.push({ kind: 'command', runner: 'console', cmd: 'give %player_name% diamond 1' });
            else if (v === 'sound') parsed.push({ kind: 'sound', sound: 'minecraft:ui.button.click' });
            else if (v === 'message') parsed.push({ kind: 'message', text: '&aAction completed!' });
            else if (v === 'var:add') parsed.push({ kind: 'var', op: 'add', varName: 'qty', val: '1' });
            else if (v === 'var:mul') parsed.push({ kind: 'var', op: 'mul', varName: 'qty', val: '2' });
            else if (v === 'save') parsed.push({ kind: 'save', key: 'points', saveOp: '+=', val: '1' });
            else if (v === 'server') parsed.push({ kind: 'server', server: 'lobby' });
            else if (v === 'ptime') parsed.push({ kind: 'ptime', when: 'day' });
            else if (v === 'pweather') parsed.push({ kind: 'pweather', weather: 'clear' });
            else if (v === 'event') parsed.push({ kind: 'event', key: 'my_event' });
            else if (v === 'sk') parsed.push({ kind: 'sk', name: 'my_action', arg: '' });
            else if (v === 'input') { const box = editor.menu().elements.find(x => x.type === 'input'); parsed.push({ kind: 'input', target: box ? box.id : '' }); }
            else if (v.startsWith('ah:')) { const what = v.slice(3); parsed.push({ kind: 'ah', what, val: ahFirst(what) }); }
            else if (v.startsWith('raw:')) parsed.push({ kind: 'other', raw: { login: 'auth:login:pw > main', register: 'auth:register:pw:pw2 > main', logout: 'auth:logout' }[v.slice(4)] });
        else if (v === 'var:set') parsed.push({ kind: 'var', op: 'set', varName: 'qty', val: '1' });
            else if (v === 'spin') {
                const r = editor.menu().elements.find(x => x.type === 'roulette');
                parsed.push({ kind: 'spin', target: r ? r.id : 'crate' });
            } else if (v === 'scroll') {
                const sc = editor.menu().elements.find(x => x.type === 'scroll_area');
                parsed.push({ kind: 'scroll', target: sc ? sc.id : 'scroll', arg: '0:28' });
            } else if (v === 'map') parsed.push({ kind: 'map', move: 'up' });
            commit(true);
        });

        root.querySelectorAll('[data-ab-del]').forEach(b => b.addEventListener('click', () => {
            parsed.splice(Number(b.dataset.abDel), 1);
            commit(true);
        }));

        root.querySelectorAll('[data-ab-move]').forEach(b => b.addEventListener('click', () => {
            const [i, dir] = b.dataset.abMove.split(':').map(Number);
            const j = i + dir;
            if (j < 0 || j >= parsed.length) return;
            [parsed[i], parsed[j]] = [parsed[j], parsed[i]];
            commit(true);
        }));

        root.querySelectorAll('[data-ab-set]').forEach(inp => {
            const evName = inp.tagName === 'SELECT' ? 'change' : 'input';
            inp.addEventListener(evName, () => {
                const [iS, field] = inp.dataset.abSet.split(':');
                const a = parsed[Number(iS)];
                if (!a) return;
                if (field === 'mapPlace') a.move = 'to ' + inp.value; else a[field] = inp.value;
                if (a.kind === 'ah' && field === 'what') a.val = ahFirst(a.what);
                commit(inp.tagName === 'SELECT', inp);
            });
        });

        root.querySelectorAll('[data-ab-pk]').forEach(inp => inp.addEventListener('input', () => {
            const [iS, piS] = inp.dataset.abPk.split(':').map(Number);
            if (parsed[iS] && parsed[iS].params[piS]) {
                parsed[iS].params[piS].k = inp.value;
                commit(false, inp);
            }
        }));
        root.querySelectorAll('[data-ab-pv]').forEach(inp => inp.addEventListener('input', () => {
            const [iS, piS] = inp.dataset.abPv.split(':').map(Number);
            if (parsed[iS] && parsed[iS].params[piS]) {
                parsed[iS].params[piS].v = inp.value;
                commit(false, inp);
            }
        }));
        root.querySelectorAll('[data-ab-addp]').forEach(b => b.addEventListener('click', () => {
            const a = parsed[Number(b.dataset.abAddp)];
            if (a) { a.params.push({ k: 'param', v: 'value' }); commit(true); }
        }));
        root.querySelectorAll('[data-ab-delp]').forEach(b => b.addEventListener('click', () => {
            const [iS, piS] = b.dataset.abDelp.split(':').map(Number);
            if (parsed[iS] && parsed[iS].params) { parsed[iS].params.splice(piS, 1); commit(true); }
        }));

        root.querySelectorAll('[data-ab-pickitem]').forEach(b => b.addEventListener('click', () => {
            if (!GS.Items) return;
            const [iS, piS] = b.dataset.abPickitem.split(':').map(Number);
            const cur = parsed[iS] && parsed[iS].params[piS] ? parsed[iS].params[piS].v : '';
            GS.Items.pick(cur).then(id => {
                if (!id || !parsed[iS] || !parsed[iS].params[piS]) return;
                parsed[iS].params[piS].v = id;
                commit(true);
            });
        }));

        root.querySelectorAll('[data-ab-pickeco]').forEach(b => b.addEventListener('click', () => {
            if (!GS.Items) return;
            const iS = Number(b.dataset.abPickeco);
            const cur = parsed[iS] ? parsed[iS].item : '';
            GS.Items.pick(cur).then(id => {
                if (!id || !parsed[iS]) return;
                parsed[iS].item = id;
                commit(true);
            });
        }));

        root.querySelectorAll('[data-ab-preset]').forEach(sel => sel.addEventListener('change', () => {
            const v = sel.value;
            if (!v) return;
            const a = parsed[Number(sel.dataset.abPreset)];
            if (!a) return;
            const c = v.indexOf(':');
            a.runner = v.slice(0, c);
            a.cmd = v.slice(c + 1);
            commit(true);
        }));

        root.querySelectorAll('[data-ab-soundpick]').forEach(sel => sel.addEventListener('change', () => {
            const a = parsed[Number(sel.dataset.abSoundpick)];
            if (!a) return;
            a.sound = sel.value === '__custom__' ? 'minecraft:block.note_block.pling' : sel.value;
            commit(true);
        }));

        root.querySelectorAll('[data-ab-var]').forEach(btn => btn.addEventListener('click', () => {
            const [iS, field] = btn.dataset.abVar.split(':');
            const inp = root.querySelector(`[data-ab-set="${iS}:${field}"]`);
            if (!inp) return;
            const kind = parsed[Number(iS)] && parsed[Number(iS)].kind;
            const label = kind === 'require' ? 'Requirement' : kind === 'command' ? 'Command' : kind === 'message' ? 'Chat Message' : 'Action';
            openVarMenu(btn, (token) => {
                const start = inp.selectionStart != null ? inp.selectionStart : inp.value.length;
                const end = inp.selectionEnd != null ? inp.selectionEnd : start;
                if (kind === 'require' && field === 'left') {
                    inp.value = token;
                } else {
                    inp.value = inp.value.slice(0, start) + token + inp.value.slice(end);
                }
                parsed[Number(iS)][field] = inp.value;
                commit(false);
                setTimeout(() => {
                    if (window.PapiPicker && window.PapiPicker.selectParamInInput) {
                        window.PapiPicker.selectParamInInput(inp, kind === 'require' ? 0 : start, token.length);
                    }
                }, 0);
            }, { label });
        }));
    }

    GS.ActionBuilder = { renderHtml, bind, openVarMenu, varGroups, PAPI_GROUPS, parseLine, serializeAction };
})();
