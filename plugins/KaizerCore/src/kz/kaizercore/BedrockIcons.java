package kz.kaizercore;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import org.bukkit.plugin.Plugin;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Characters of a Java pack that Bedrock cannot take as they are, listed in the pack's {@code kaizer_icons.json}.
 * <p>
 * Icons on a letter of a language (ItemsAdder goes on with U+4E00.. when the private characters are used up): the
 * Bedrock pack has them on a private character, so text for Bedrock gets that one. Sent as it is, one such letter
 * makes Bedrock draw the whole line with its other font.
 * <p>
 * Characters that only move the text on Java: Bedrock draws a box for each, so they are left out.
 */
final class BedrockIcons {

    private static final String FILE = "kaizer_icons.json";
    /** The same list, for item text only, in packs J2B made before KaizerCore 1.1.9 */
    private static final String OLD_FILE = "kaizer_tooltips.json";

    /** In place of a character: leave it out */
    static final int NOTHING = 0;
    static final BedrockIcons NONE = new BedrockIcons(Map.of(), Map.of());

    /** Java character -> the pack's character, or {@link #NOTHING} */
    private final Map<Integer, Integer> swaps;
    /** The same for the title of a menu, where some pictures belong elsewhere on the screen */
    private final Map<Integer, Integer> menuSwaps;

    BedrockIcons(Map<Integer, Integer> swaps, Map<Integer, Integer> menuSwaps) {
        this.swaps = Map.copyOf(swaps);
        this.menuSwaps = Map.copyOf(menuSwaps);
    }

    boolean isEmpty() { return swaps.isEmpty() && menuSwaps.isEmpty(); }

    int size() { return swaps.size(); }

    BedrockIcons without(java.util.function.IntPredicate java) {
        Map<Integer, Integer> text = new HashMap<>(swaps), menu = new HashMap<>(menuSwaps);
        boolean some = text.keySet().removeIf(java::test) | menu.keySet().removeIf(java::test);
        return some ? new BedrockIcons(text, menu) : this;
    }

    static BedrockIcons load(Plugin plugin) {
        Map<Integer, Integer> out = new HashMap<>(), menu = new HashMap<>();
        for (Path dir : PackDirs.all(plugin)) {
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : files.sorted().toList()) {
                    String n = f.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                    if ((n.endsWith(".mcpack") || n.endsWith(".zip")) && Files.isRegularFile(f)) read(f, out, menu);
                }
            } catch (Exception ignored) {}
        }
        return of(out, menu);
    }

    static BedrockIcons of(Map<Integer, Integer> text, Map<Integer, Integer> onlyMenus) {
        Map<Integer, Integer> menu = new HashMap<>(text);
        menu.putAll(onlyMenus);
        return menu.isEmpty() ? NONE : new BedrockIcons(text, menu);
    }

    private static void read(Path pack, Map<Integer, Integer> out, Map<Integer, Integer> menu) {
        try (ZipFile zip = new ZipFile(pack.toFile())) {
            ZipEntry e = zip.getEntry(FILE);
            if (e == null) e = zip.getEntry(OLD_FILE);
            if (e != null) parse(new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8), out, menu);
        } catch (Exception ignored) {}   // not a pack, or being written right now
    }

    /** Adds what is not there yet: the first pack wins. */
    static void parse(String json, Map<Integer, Integer> out, Map<Integer, Integer> menu) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (o.has("remap") && o.get("remap").isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray("remap")) {
                JsonObject r = e.getAsJsonObject();
                int from = r.get("from").getAsInt(), to = r.get("to").getAsInt();
                if (from > 0x7F && to > 0x7F && Character.isValidCodePoint(from) && Character.isValidCodePoint(to)) out.putIfAbsent(from, to);
            }
        }
        dropped(o, "drop", out);
        dropped(o, "dropInMenus", menu);
    }

    private static void dropped(JsonObject o, String name, Map<Integer, Integer> out) {
        if (!o.has(name) || !o.get(name).isJsonArray()) return;
        for (JsonElement e : o.getAsJsonArray(name)) {
            int from = Math.max(0x80, e.getAsJsonArray().get(0).getAsInt()), to = Math.min(Character.MAX_CODE_POINT, e.getAsJsonArray().get(1).getAsInt());
            for (int cp = from; cp <= to; cp++) out.putIfAbsent(cp, NOTHING);
        }
    }

    /** The same string when there is nothing to swap. */
    String swap(String s) {
        return swap(s, swaps, false);
    }

    /**
     * {@code sameLength}: only characters whose replacement takes as many UTF-8 bytes. KaizerCore's own HUD lines
     * have fields of a fixed number of bytes.
     */
    private static String swap(String s, Map<Integer, Integer> swaps, boolean sameLength) {
        if (s == null || swaps.isEmpty()) return s;
        StringBuilder out = null;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i), len = Character.charCount(cp);
            Integer to = cp > 0x7F ? swaps.get(cp) : null;
            if (to != null && sameLength && bytes(to) != bytes(cp)) to = null;
            if (to != null && out == null) out = new StringBuilder(s.length()).append(s, 0, i);
            if (out != null && (to == null || to != NOTHING)) out.appendCodePoint(to != null ? to : cp);
            i += len;
        }
        return out == null ? s : out.toString();
    }

    private static int bytes(int cp) {
        return cp == NOTHING ? 0 : cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
    }

    /** The same component when there is nothing to swap. */
    Component swap(Component c) {
        return swap(c, swaps, false);
    }

    /** For KaizerCore's own HUD lines, see {@link #swap(String, Map, boolean)} */
    Component swapSameLength(Component c) {
        return swap(c, swaps, true);
    }

    Component swapMenuTitle(Component c) {
        return swap(c, menuSwaps, false);
    }

    private static Component swap(Component c, Map<Integer, Integer> swaps, boolean sameLength) {
        if (c == null || swaps.isEmpty()) return c;
        Component out = c;
        if (c instanceof TextComponent t) {
            String s = swap(t.content(), swaps, sameLength);
            if (s != t.content()) out = t.content(s);
        } else if (c instanceof TranslatableComponent t) {
            List<TranslationArgument> args = null;
            for (int i = 0; i < t.arguments().size(); i++) {
                if (!(t.arguments().get(i).value() instanceof Component arg)) continue;
                Component a = swap(arg, swaps, sameLength);
                if (a == arg) continue;
                if (args == null) args = new ArrayList<>(t.arguments());
                args.set(i, TranslationArgument.component(a));
            }
            if (args != null) out = t.arguments(args);
        }
        List<Component> kids = null;
        for (int i = 0; i < c.children().size(); i++) {
            Component kid = c.children().get(i), k = swap(kid, swaps, sameLength);
            if (k == kid) continue;
            if (kids == null) kids = new ArrayList<>(c.children());
            kids.set(i, k);
        }
        return kids == null ? out : out.children(kids);
    }
}
