package kz.kaizercore;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBossBar;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zero-MiniMessage native BossBar accelerator for the Java BetterHud minimap.
 *
 * <p>BetterHud normally re-parses ~75,000 characters of MiniMessage across 76+ map rows on every tick,
 * causing its async HUD worker to fall behind (~3-5 FPS choppy map updates). When PacketEvents and
 * BetterHud's generated font JSONs are present, this class reads the exact row/pin/frame/arrow font keys
 * and space glyphs once on startup, builds native Adventure {@link Component} layers directly in &lt;0.3 ms
 * with zero MiniMessage parsing, and appends them atomically to BetterHud's invisible YELLOW BossBar packet
 * in exact draw order: {@code bg (BetterHud) -> map rows -> home pins -> Retina bezel frame -> Retina arrow}.</p>
 */
final class JavaDirectHud {

    private static final Pattern KZM_ENTRY = Pattern.compile(
            "\"file\"\\s*:\\s*\"[^\"]*:glyph_kzm(\\d+)\\.png\"[^}]*?\"ascent\"\\s*:\\s*(-?\\d+)[^}]*?\"height\"\\s*:\\s*(-?\\d+)[^}]*?\"chars\"\\s*:\\s*\\[\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern SINGLE_GLYPH = Pattern.compile(
            "\"file\"\\s*:\\s*\"[^\"]*:glyph_([a-z0-9_]+)\\.png\"[^}]*?\"ascent\"\\s*:\\s*(-?\\d+)[^}]*?\"height\"\\s*:\\s*(-?\\d+)[^}]*?\"chars\"\\s*:\\s*\\[\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern SPACE_ADV = Pattern.compile(
            "\"((?:\\\\.|[^\"\\\\])*)\"\\s*:\\s*(-?\\d+)");
    private static final Pattern LAYOUT_MAP = Pattern.compile(
            "pattern:\\s*\"?\\[papi:kaizercore_minimap_(\\d+)_([cs])_(\\d+)_(\\d+)_0\\]\"?");
    private static final Pattern LAYOUT_PINS = Pattern.compile(
            "pattern:\\s*\"?\\[papi:kaizercore_minimap_pins\\]\"?");
    private static final Pattern LAYOUT_FRAME = Pattern.compile(
            "pattern:\\s*\"?<image:kzframe>\"?");
    private static final Pattern LAYOUT_ARROW = Pattern.compile(
            "pattern:\\s*\"?\\[papi:kaizercore_minimap_arrow\\]\"?");
    private static final Pattern LAYOUT_X = Pattern.compile("(?m)^\\s*x:\\s*(-?\\d+)");

    private static final class BarState {
        volatile UUID barId;
        volatile Component baseTitle;
    }

    private final KaizerCorePlugin plugin;
    private final JavaHudMap hudMap;
    private final Map<UUID, BarState> bars = new ConcurrentHashMap<>();
    private PacketListenerAbstract listener;

    private volatile boolean ready;
    private Key spaceFont;
    private Map<Integer, String> spaces = Map.of();
    private Key[] rowFonts = new Key[0];
    private String[][] rowKzmChars = new String[0][];
    private int expectedN;
    private int expectedPx = 1;
    private int rowX0;

    // Overlay layers drawn directly AFTER map rows (exact 0 net horizontal advance each)
    private Key pinsFont;
    private String[] pinChars = new String[0];
    private int pinsX0;
    private int pinH;

    private Key frameFont;
    private String frameChar;
    private int frameX0;
    private int frameH;
    private Component frameComp = Component.empty();

    private Key arrowFont;
    private final Component[] arrowComps = new Component[16];

    JavaDirectHud(KaizerCorePlugin plugin, JavaHudMap hudMap) {
        this.plugin = plugin;
        this.hudMap = hudMap;
    }

    boolean isReady() { return ready; }

    int expectedN() { return expectedN; }

    int expectedPx() { return expectedPx; }

    void forget(UUID id) { bars.remove(id); }

    void stop() {
        ready = false;
        bars.clear();
        if (listener != null) {
            try {
                PacketEvents.getAPI().getEventManager().unregisterListener(listener);
            } catch (Throwable ignored) {
            }
            listener = null;
        }
    }

    void reload() {
        stop();
        if (!plugin.getConfig().getBoolean("minimap.java.direct-bossbar", true)) return;
        if (Bukkit.getPluginManager().getPlugin("packetevents") == null
                && Bukkit.getPluginManager().getPlugin("PacketEvents") == null) {
            return;
        }
        try {
            if (!discoverBetterHudFonts()) return;
            registerPacketHook();
            ready = true;
            plugin.getLogger().info("[JavaHudMap] Direct native BossBar accelerator active: "
                    + expectedN + " rows (x=" + rowX0 + ", px=" + expectedPx
                    + ", frame=" + (frameFont != null) + ", arrow=" + (arrowFont != null)
                    + ", pins=" + (pinsFont != null) + "), zero MiniMessage overhead.");
        } catch (Throwable t) {
            ready = false;
            plugin.getLogger().warning("[JavaHudMap] Direct BossBar init skipped (using PAPI fallback): " + t.getMessage());
        }
    }

    /** Builds one native Adventure Component row with exact net horizontal advance = 0 px. */
    Component buildRow(int r, int[] line) {
        if (!ready || r < 0 || r >= rowFonts.length) return Component.empty();
        Key rf = rowFonts[r];
        String[] kChars = rowKzmChars[r];
        int n = line.length;
        int px = expectedPx;
        TextComponent.Builder b = Component.text();
        appendSpace(b, rowX0);
        String neg1 = spaceGlyph(-1);
        int i = 0;
        while (i < n) {
            int c = line[i], j = i + 1;
            while (j < n && line[j] == c) j++;
            int len = j - i;
            if (c < 0) {
                appendSpace(b, len * px);
            } else if (len < kChars.length && kChars[len] != null) {
                b.append(Component.text(kChars[len], TextColor.color(c)).font(rf));
                if (neg1 != null) b.append(Component.text(neg1).font(spaceFont));
            } else {
                appendSpace(b, len * px);
            }
            i = j;
        }
        appendSpace(b, -(rowX0 + n * px));
        return b.build();
    }

    /** Builds the home pins overlay component with exact net horizontal advance = 0 px. */
    Component buildPins(List<int[]> cells, int n, int px) {
        if (!ready || pinsFont == null || cells == null || cells.isEmpty()) return Component.empty();
        int ps = pinH > 0 ? pinH : JavaHudMap.pinPx(px);
        TextComponent.Builder b = Component.text();
        appendSpace(b, pinsX0);
        String neg1 = spaceGlyph(-1);
        int cursor = 0;
        for (int[] c : cells) {
            if (c[0] >= n || c[1] < 0 || c[1] >= pinChars.length) continue;
            String ch = pinChars[c[1]];
            if (ch == null) continue;
            int x = c[0] * px + px / 2 - ps / 2;
            if (x != cursor) appendSpace(b, x - cursor);
            b.append(Component.text(ch).font(pinsFont));
            if (neg1 != null) b.append(Component.text(neg1).font(spaceFont));
            cursor = x + ps;
        }
        appendSpace(b, -(pinsX0 + cursor));
        return b.build();
    }

    /** Combines map rows + pins + metallic bezel frame + directional player arrow in strict layer order. */
    Component composeOverlay(Component rowsComp, Component pinsComp, char dir) {
        TextComponent.Builder b = Component.text();
        if (rowsComp != null && rowsComp != Component.empty()) b.append(rowsComp);
        if (pinsComp != null && pinsComp != Component.empty()) b.append(pinsComp);
        if (frameComp != null && frameComp != Component.empty()) b.append(frameComp);
        int idx = dir - 'a';
        if (idx >= 0 && idx < 16 && arrowComps[idx] != null) b.append(arrowComps[idx]);
        return b.build();
    }

    /** Sends an immediate BossBar UPDATE_TITLE packet safely via CameraHook's BossBar state lock & Netty EventLoop. */
    void push(Player p, Component directMap) {
        if (!ready || p == null || !p.isOnline()) return;
        BarState st = bars.get(p.getUniqueId());
        if (st == null || st.barId == null || st.baseTitle == null) return;
        Component title = (directMap == null || directMap == Component.empty())
                ? st.baseTitle
                : Component.empty().append(st.baseTitle).append(directMap);
        CameraHook.safeUpdateBossBarTitle(p, st.barId, title);
    }

    private void appendSpace(TextComponent.Builder b, int px) {
        if (px == 0) return;
        String exact = spaceGlyph(px);
        if (exact != null) {
            b.append(Component.text(exact).font(spaceFont));
            return;
        }
        int rem = px;
        StringBuilder sb = new StringBuilder();
        while (rem != 0) {
            int step = Math.max(-4096, Math.min(4096, rem));
            String g = spaceGlyph(step);
            if (g == null) break;
            sb.append(g);
            rem -= step;
        }
        if (sb.length() > 0) b.append(Component.text(sb.toString()).font(spaceFont));
    }

    private String spaceGlyph(int px) {
        return spaces.get(px);
    }

    private void registerPacketHook() {
        // LOW priority runs BEFORE CameraHook's NORMAL BossBar hide/cache listener,
        // so CameraHook always sees the composed title and cancels it cleanly while a GUI menu (/map) is open.
        listener = new PacketListenerAbstract(PacketListenerPriority.LOW) {
            @Override
            public void onPacketSend(PacketSendEvent event) {
                if (!ready || event.isCancelled() || event.getPacketType() != PacketType.Play.Server.BOSS_BAR) return;
                Object obj = event.getPlayer();
                if (!(obj instanceof Player p)) return;
                if (plugin.isBedrock(p)) return;

                WrapperPlayServerBossBar w = new WrapperPlayServerBossBar(event);
                WrapperPlayServerBossBar.Action act = w.getAction();
                UUID id = w.getUUID();
                if (id == null) return;

                if (act == WrapperPlayServerBossBar.Action.REMOVE) {
                    BarState st = bars.get(p.getUniqueId());
                    if (st != null && id.equals(st.barId)) {
                        st.barId = null;
                        st.baseTitle = null;
                    }
                    return;
                }

                if (act != WrapperPlayServerBossBar.Action.ADD
                        && act != WrapperPlayServerBossBar.Action.UPDATE_TITLE) {
                    return;
                }

                BarState st = bars.computeIfAbsent(p.getUniqueId(), k -> new BarState());
                boolean isBetterHudBar = id.equals(st.barId)
                        || (act == WrapperPlayServerBossBar.Action.ADD && w.getColor() == BossBar.Color.YELLOW)
                        || containsBetterHudFont(w.getTitle());
                if (!isBetterHudBar) return;

                Component base = w.getTitle();
                if (base == null) return;
                st.barId = id;
                st.baseTitle = base;

                Component direct = hudMap.directComponent(p.getUniqueId());
                if (direct != null && direct != Component.empty()) {
                    w.setTitle(Component.empty().append(base).append(direct));
                    event.markForReEncode(true);
                }
            }
        };
        PacketEvents.getAPI().getEventManager().registerListener(listener);
    }

    private boolean containsBetterHudFont(Component c) {
        if (c == null) return false;
        Key f = c.font();
        if (f != null && spaceFont != null && f.namespace().equals(spaceFont.namespace())) return true;
        for (Component child : c.children()) {
            if (containsBetterHudFont(child)) return true;
        }
        return false;
    }

    private static Integer findLayoutX(String txt, Pattern pat) {
        Matcher m = pat.matcher(txt);
        if (!m.find()) return null;
        String tail = txt.substring(m.end(), Math.min(txt.length(), m.end() + 180));
        Matcher xm = LAYOUT_X.matcher(tail);
        return xm.find() ? Integer.parseInt(xm.group(1)) : null;
    }

    private boolean discoverBetterHudFonts() throws Exception {
        File pluginsDir = plugin.getDataFolder().getParentFile();
        if (pluginsDir == null) return false;
        File bhDir = new File(pluginsDir, "BetterHud");
        File bhCfg = new File(bhDir, "config.yml");
        if (!bhCfg.isFile()) return false;

        String cfgText = Files.readString(bhCfg.toPath(), StandardCharsets.UTF_8);
        String ns = readYamlScalar(cfgText, "namespace", "betterhud");
        String buildLoc = readYamlScalar(cfgText, "build-folder-location", "BetterHud/build");

        // 1. Find minimap row 0 + pins + frame + arrow x offsets in BetterHud/layouts/*.yml
        File layoutsDir = new File(bhDir, "layouts");
        if (!layoutsDir.isDirectory()) return false;
        int foundN = 0, foundPx = 1, foundX0 = 0;
        Integer foundPinsX = null, foundFrameX = null, foundArrowX = null;
        boolean foundLayout = false;
        File[] layoutFiles = layoutsDir.listFiles((d, name) -> name.endsWith(".yml"));
        if (layoutFiles != null) {
            for (File lf : layoutFiles) {
                String txt = Files.readString(lf.toPath(), StandardCharsets.UTF_8);
                Matcher m = LAYOUT_MAP.matcher(txt);
                if (m.find()) {
                    foundN = Integer.parseInt(m.group(1));
                    foundPx = Integer.parseInt(m.group(4));
                    String tail = txt.substring(m.end(), Math.min(txt.length(), m.end() + 180));
                    Matcher xm = LAYOUT_X.matcher(tail);
                    if (xm.find()) {
                        foundX0 = Integer.parseInt(xm.group(1));
                        foundPinsX = findLayoutX(txt, LAYOUT_PINS);
                        foundFrameX = findLayoutX(txt, LAYOUT_FRAME);
                        foundArrowX = findLayoutX(txt, LAYOUT_ARROW);
                        foundLayout = true;
                        break;
                    }
                }
            }
        }
        if (!foundLayout || foundN < 16 || foundN > 96) return false;

        // 2. Locate BetterHud generated font folder
        Path fontDir = pluginsDir.toPath().resolve(buildLoc).resolve("assets").resolve(ns).resolve("font");
        if (!Files.isDirectory(fontDir)) {
            fontDir = bhDir.toPath().resolve("build").resolve("assets").resolve(ns).resolve("font");
        }
        if (!Files.isDirectory(fontDir)) return false;

        // 3. Parse space.json
        Path spaceFile = fontDir.resolve("space.json");
        if (!Files.isRegularFile(spaceFile)) return false;
        String spaceRaw = Files.readString(spaceFile, StandardCharsets.UTF_8);
        int advIdx = spaceRaw.indexOf("\"advances\"");
        if (advIdx < 0) return false;
        int braceStart = spaceRaw.indexOf('{', advIdx);
        int braceEnd = spaceRaw.indexOf('}', braceStart);
        if (braceStart < 0 || braceEnd < 0) return false;
        Map<Integer, String> spaceMap = new HashMap<>(4096);
        Matcher sm = SPACE_ADV.matcher(spaceRaw.substring(braceStart + 1, braceEnd));
        while (sm.find()) {
            String ch = unescapeJson(sm.group(1));
            int adv = Integer.parseInt(sm.group(2));
            spaceMap.putIfAbsent(adv, ch);
        }
        if (!spaceMap.containsKey(-1) || !spaceMap.containsKey(foundX0)) return false;

        // 4. Scan all minimap font JSONs: rows (layer+1), pins (layer+2), frame (layer+3), arrow (layer+4)
        record FontRow(Key key, int ascent, String[] glyphs) {}
        record ExtraFont(Key key, int bucket, Map<String, String> chars, Map<String, Integer> heights) {}
        Map<Integer, List<FontRow>> buckets = new HashMap<>();
        List<ExtraFont> extras = new ArrayList<>();
        try (var stream = Files.list(fontDir)) {
            for (Path p : stream.toList()) {
                String fn = p.getFileName().toString();
                if (!fn.endsWith(".json") || "space.json".equals(fn) || "default.json".equals(fn)) continue;
                String raw = Files.readString(p, StandardCharsets.UTF_8);
                if (!raw.contains("glyph_kzm1.png") && !raw.contains("glyph_kzframe.png") && !raw.contains("glyph_kza_a.png")) {
                    continue;
                }
                String fontId = fn.substring(0, fn.length() - 5);
                Key fKey = Key.key(ns, fontId);

                String[] glyphs = new String[foundN + 1];
                int kzm1Ascent = Integer.MIN_VALUE;
                int kzm1Height = -1;
                Matcher km = KZM_ENTRY.matcher(raw);
                while (km.find()) {
                    int len = Integer.parseInt(km.group(1));
                    int asc = Integer.parseInt(km.group(2));
                    int h = Integer.parseInt(km.group(3));
                    String ch = unescapeJson(km.group(4));
                    if (len >= 1 && len <= foundN) glyphs[len] = ch;
                    if (len == 1) {
                        kzm1Ascent = asc;
                        kzm1Height = h;
                    }
                }
                if (kzm1Ascent != Integer.MIN_VALUE && kzm1Height == foundPx) {
                    int bucket = Math.floorDiv(kzm1Ascent, 8192);
                    buckets.computeIfAbsent(bucket, k -> new ArrayList<>())
                            .add(new FontRow(fKey, kzm1Ascent, glyphs));
                }

                // Also collect special glyphs (kzframe, kza_a..p, kzpin_0..n-1) for higher layers
                Map<String, String> cMap = new HashMap<>();
                Map<String, Integer> hMap = new HashMap<>();
                int anyAsc = Integer.MIN_VALUE;
                Matcher gm = SINGLE_GLYPH.matcher(raw);
                while (gm.find()) {
                    String gName = gm.group(1);
                    if (gName.startsWith("kzm")) continue;
                    int asc = Integer.parseInt(gm.group(2));
                    int h = Integer.parseInt(gm.group(3));
                    cMap.put(gName, unescapeJson(gm.group(4)));
                    hMap.put(gName, h);
                    if (anyAsc == Integer.MIN_VALUE) anyAsc = asc;
                }
                if (anyAsc != Integer.MIN_VALUE) {
                    extras.add(new ExtraFont(fKey, Math.floorDiv(anyAsc, 8192), cMap, hMap));
                }
            }
        }

        List<FontRow> matched = null;
        int mapBucket = Integer.MIN_VALUE;
        for (Map.Entry<Integer, List<FontRow>> en : buckets.entrySet()) {
            if (en.getValue().size() == foundN) {
                mapBucket = en.getKey();
                matched = en.getValue();
                break;
            }
        }
        if (matched == null) return false;
        matched.sort(Comparator.comparingInt(FontRow::ascent).reversed());

        Key[] rFonts = new Key[foundN];
        String[][] rChars = new String[foundN][];
        for (int r = 0; r < foundN; r++) {
            FontRow fr = matched.get(r);
            rFonts[r] = fr.key();
            rChars[r] = fr.glyphs();
            for (int len = 1; len <= foundN; len++) {
                if (rChars[r][len] == null) return false;
            }
        }

        this.spaceFont = Key.key(ns, "space");
        this.spaces = spaceMap;
        this.rowFonts = rFonts;
        this.rowKzmChars = rChars;
        this.expectedN = foundN;
        this.expectedPx = foundPx;
        this.rowX0 = foundX0;

        // Discover pins (mapBucket - 1), frame (mapBucket - 2), arrow (mapBucket - 3)
        // Higher BetterHud layer = more negative ascent = smaller bucket (layer + 1 => bucket - 1)
        this.pinsFont = null;
        this.pinChars = new String[0];
        this.frameFont = null;
        this.frameChar = null;
        this.frameComp = Component.empty();
        this.arrowFont = null;
        for (int i = 0; i < 16; i++) this.arrowComps[i] = null;

        for (ExtraFont ef : extras) {
            int delta = mapBucket - ef.bucket(); // +1 = pins, +2 = frame, +3 = arrow
            if (delta == 1 && ef.chars().containsKey("kzpin_0")) {
                this.pinsFont = ef.key();
                this.pinsX0 = foundPinsX != null ? foundPinsX : foundX0;
                this.pinH = ef.heights().getOrDefault("kzpin_0", JavaHudMap.pinPx(foundPx));
                String[] pc = new String[foundN];
                for (int r = 0; r < foundN; r++) pc[r] = ef.chars().get("kzpin_" + r);
                this.pinChars = pc;
            } else if (delta == 2 && ef.chars().containsKey("kzframe")) {
                this.frameFont = ef.key();
                this.frameChar = ef.chars().get("kzframe");
                this.frameX0 = foundFrameX != null ? foundFrameX : (foundX0 - 5);
                this.frameH = ef.heights().getOrDefault("kzframe", foundN * foundPx + 10);
                // Bitmap glyph advance in Minecraft Java is (height + 1)
                TextComponent.Builder fb = Component.text();
                appendSpace(fb, this.frameX0);
                fb.append(Component.text(this.frameChar).font(this.frameFont));
                appendSpace(fb, -(this.frameX0 + this.frameH + 1));
                this.frameComp = fb.build();
            } else if (delta == 3 && ef.chars().containsKey("kza_a")) {
                this.arrowFont = ef.key();
                int ax = foundArrowX != null ? foundArrowX : (foundX0 + (foundN * foundPx) / 2 - 5);
                int ah = ef.heights().getOrDefault("kza_a", 11);
                for (int d = 0; d < 16; d++) {
                    String ch = ef.chars().get("kza_" + (char) ('a' + d));
                    if (ch == null) continue;
                    TextComponent.Builder ab = Component.text();
                    appendSpace(ab, ax);
                    ab.append(Component.text(ch).font(this.arrowFont));
                    appendSpace(ab, -(ax + ah + 1));
                    this.arrowComps[d] = ab.build();
                }
            }
        }

        return true;
    }

    private static String readYamlScalar(String text, String key, String def) {
        Matcher m = Pattern.compile("(?m)^" + Pattern.quote(key) + ":\\s*['\"]?([^'\"\\r\\n#]+?)['\"]?\\s*$").matcher(text);
        return m.find() ? m.group(1).trim() : def;
    }

    private static String unescapeJson(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '/' -> out.append('/');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        if (i + 4 < s.length()) {
                            out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                            i += 4;
                        }
                    }
                    default -> out.append(n);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
