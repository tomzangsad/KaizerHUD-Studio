package kz.kaizercore;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.ConfigurationSection;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A dialogue arranged freely in Dialogue Studio ({@code layout:} in its yml, written by the app's dialogue.rs).
 * <ul>
 *   <li><b>Java:</b> every picture is a glyph of the dialogue's own font at its own height; x is GUI px from the middle
 *       of the screen. Each piece ends where it began, so the ActionBar is 0 px wide and the game centres it on x = 0.</li>
 *   <li><b>Bedrock:</b> the pack knows all positions. The ActionBar only carries values in fields of a fixed byte length
 *       ({@link #bedrock}); the HUD pack cuts them out by position.</li>
 * </ul>
 */
final class DialogueLayout {

    /** Field lengths of the Bedrock ActionBar; dialogue.rs has the same numbers (LAYOUT_*_BYTES). */
    static final int NAME_BYTES = 100, TOKEN_BYTES = 10, CHOICE_BYTES = 150;
    /** Fills a field up to its length; the pack takes it out again (spaces would make the label end in "...") */
    static final char FILL = '`';

    /** A picture: the glyphs it is made of (wide ones are cut into pieces), each at x with its advance. */
    private record Pic(char[] glyph, int[] x, int[] advance) {
        static final Pic NONE = new Pic(new char[0], new int[0], new int[0]);
    }

    private record Text(int x, int width, boolean center, boolean shadow, Key font) {}

    private record Slot(Text text, Pic idle, Pic selected, Pic hand, Map<String, Pic> icons) {}

    final int textWidth, textRows, maxChoices;
    private final Key font;
    private final Pic[] back, front, panel;
    private final Text name;
    private final Text[] lines;
    private final Slot[] slots;
    /** Widths of U+0E01..U+0E5B in the dialogue's Thai font, or null */
    final float[] thai;

    private DialogueLayout(ConfigurationSection c) {
        font = Key.key(c.getString("font", "kzdlg:overlay"));
        back = pics(c.getStringList("back"));
        front = pics(c.getStringList("front"));
        ConfigurationSection n = c.getConfigurationSection("name");
        name = n == null ? null : text(n, n.getString("font", ""));
        ConfigurationSection t = c.getConfigurationSection("text");
        if (t == null) throw new IllegalArgumentException("layout.text is missing");
        List<String> fonts = t.getStringList("fonts");
        textWidth = Math.max(20, t.getInt("w", 180));
        textRows = Math.max(1, fonts.size());
        lines = new Text[fonts.size()];
        for (int i = 0; i < lines.length; i++) lines[i] = text(t, fonts.get(i));
        ConfigurationSection ch = c.getConfigurationSection("choices");
        panel = ch == null ? new Pic[0] : pics(ch.getStringList("panel"));
        List<Slot> list = new ArrayList<>();
        ConfigurationSection rows = ch == null ? null : ch.getConfigurationSection("slots");
        if (rows != null) {
            for (String k : rows.getKeys(false)) {
                ConfigurationSection s = rows.getConfigurationSection(k);
                if (s == null) continue;
                Map<String, Pic> icons = new HashMap<>();
                ConfigurationSection ic = s.getConfigurationSection("icons");
                if (ic != null) for (String i : ic.getKeys(false)) icons.put(i, pic(ic.getString(i)));
                list.add(new Slot(text(s, s.getString("font", "")), pic(s.getString("idle")), pic(s.getString("selected")),
                        pic(s.getString("hand")), icons));
            }
        }
        slots = list.toArray(new Slot[0]);
        maxChoices = slots.length;
        List<Double> w = c.getDoubleList("thai");
        float[] widths = null;
        if (w.size() == ThaiText.LAST - ThaiText.FIRST + 1) {
            widths = new float[w.size()];
            for (int i = 0; i < widths.length; i++) widths[i] = w.get(i).floatValue();
        }
        thai = widths;
    }

    /** Null when the dialogue has no layout of its own, or one this version cannot read. */
    static DialogueLayout read(ConfigurationSection c) {
        if (c == null) return null;
        try {
            return new DialogueLayout(c);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Text text(ConfigurationSection c, String font) {
        return new Text(c.getInt("x"), Math.max(8, c.getInt("w", 100)), "center".equalsIgnoreCase(c.getString("align")),
                c.getBoolean("shadow", true), Key.key(font));
    }

    /** "e200 -112 225; e201 144 81": glyph, x, advance of every piece */
    private static Pic pic(String s) {
        if (s == null || s.isBlank()) return Pic.NONE;
        String[] parts = s.split(";");
        char[] g = new char[parts.length];
        int[] x = new int[parts.length], a = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String[] p = parts[i].trim().split("\\s+");
            g[i] = (char) Integer.parseInt(p[0], 16);
            x[i] = Integer.parseInt(p[1]);
            a[i] = Integer.parseInt(p[2]);
        }
        return new Pic(g, x, a);
    }

    private static Pic[] pics(List<String> l) {
        return l.stream().map(DialogueLayout::pic).toArray(Pic[]::new);
    }

    /** First choice shown when there are more than fit: the selected one stays in view. */
    int firstChoice(int count, int selected) {
        return Math.max(0, Math.min(selected - maxChoices + 1, count - maxChoices));
    }

    /* ───────────── Java ───────────── */

    /**
     * @param full    the lines as they will be once typed out (centred text does not move while it is typed)
     * @param choices null while there is nothing to choose
     */
    Component java(DialogueDef def, String speaker, List<String> typed, List<String> full, List<String> choices,
                   List<String> icons, int selected) {
        TextComponent.Builder b = Component.text();
        for (Pic p : back) draw(b, p);
        if (name != null) {
            List<DialogueText.Glyph> g = DialogueText.trim(DialogueText.parse(speaker), name.width, thai);
            draw(b, name, g, DialogueText.width(g, thai), color(def.colorName, 0xFFEA9F));
        }
        TextColor body = color(def.colorDialogue, 0xFFF5D6);
        for (int i = 0; i < Math.min(lines.length, typed.size()); i++) {
            double w = lines[i].center ? DialogueText.width(DialogueText.parse(full.get(i)), thai) : 0;
            draw(b, lines[i], DialogueText.parse(typed.get(i)), w, body);
        }
        if (choices != null && slots.length > 0) {
            for (Pic p : panel) draw(b, p);
            int first = firstChoice(choices.size(), selected);
            for (int i = 0; i < slots.length && first + i < choices.size(); i++) {
                Slot s = slots[i];
                boolean on = first + i == selected;
                draw(b, on && s.selected != Pic.NONE ? s.selected : s.idle);
                if (on) draw(b, s.hand);
                draw(b, s.icons.getOrDefault(icons.get(first + i), Pic.NONE));
                List<DialogueText.Glyph> g = DialogueText.trim(DialogueText.parse(choices.get(first + i)), s.text.width, thai);
                draw(b, s.text, g, DialogueText.width(g, thai), on ? color(def.colorSelected, 0xF5C542) : color(def.colorAnswer, 0xFFF5D6));
            }
        }
        for (Pic p : front) draw(b, p);
        return b.build();
    }

    private void draw(TextComponent.Builder b, Pic p) {
        for (int i = 0; i < p.glyph.length; i++) {
            String s = shift(p.x[i]) + p.glyph[i] + shift(-p.x[i] - p.advance[i]);
            b.append(Component.text(s, NamedTextColor.WHITE).font(font).shadowColor(ShadowColor.none()));
        }
    }

    /** One line of text at its place; the cursor is back in the middle of the screen afterwards. */
    private void draw(TextComponent.Builder b, Text t, List<DialogueText.Glyph> glyphs, double fullWidth, TextColor color) {
        if (glyphs.isEmpty()) return;
        int x = t.center ? t.x + (int) Math.round((t.width - fullWidth) / 2) : t.x;
        b.append(space(x));
        double moved = x;
        StringBuilder run = new StringBuilder();
        String plain = DialogueText.plain(glyphs);
        Key up = Key.key(t.font.asString() + "_up");
        DialogueText.Glyph look = null;
        Key lookFont = null;
        char letter = 0; // the consonant the marks stand on
        for (int i = 0; i < glyphs.size(); i++) {
            DialogueText.Glyph g = glyphs.get(i);
            boolean th = thai != null && ThaiText.isThai(g.ch());
            // Thai is never bold: the game would push every mark one pixel to the right
            if (th) g = new DialogueText.Glyph(g.ch(), g.rgb(), g.deco() & ~DialogueText.BOLD);
            Key f = th && ThaiText.isRaised(plain, i) ? up : t.font;
            if (look != null && (look.rgb() != g.rgb() || look.deco() != g.deco() || !f.equals(lookFont))) {
                b.append(run(run, look, lookFont, t.shadow, color));
            }
            look = g;
            lookFont = f;
            // marks move a little to the left on letters with a tall tail
            boolean above = th && ThaiText.isMarkAbove(g.ch());
            if (!above) letter = g.ch();
            if (above && ThaiText.isTall(letter)) run.append(shift(-1)).append(g.ch()).append(shift(1));
            else run.append(g.ch());
            moved += DialogueText.advance(g, thai);
        }
        b.append(run(run, look, lookFont, t.shadow, color));
        b.append(space(-(int) Math.round(moved)));
    }

    private static Component run(StringBuilder s, DialogueText.Glyph look, Key font, boolean shadow, TextColor color) {
        Component c = Component.text(s.toString(), look.rgb() == DialogueText.DEFAULT_RGB ? color : TextColor.color(look.rgb())).font(font)
                .decoration(TextDecoration.BOLD, (look.deco() & DialogueText.BOLD) != 0)
                .decoration(TextDecoration.ITALIC, (look.deco() & DialogueText.ITALIC) != 0)
                .decoration(TextDecoration.UNDERLINED, (look.deco() & DialogueText.UNDERLINE) != 0)
                .decoration(TextDecoration.STRIKETHROUGH, (look.deco() & DialogueText.STRIKE) != 0);
        s.setLength(0);
        return shadow ? c : c.shadowColor(ShadowColor.none());
    }

    private Component space(int px) {
        return px == 0 ? Component.empty() : Component.text(shift(px)).font(font);
    }

    /** The spaces every dialogue font has: U+E100.. = -1, -2, -4 .. -512, U+E110.. = 1, 2, 4 .. 512 */
    static String shift(int px) {
        StringBuilder sb = new StringBuilder();
        int base = px < 0 ? 0xE100 : 0xE110, rem = Math.abs(px);
        for (int bit = 9; bit >= 0; bit--) {
            for (int step = 1 << bit; rem >= step; rem -= step) sb.append((char) (base + bit));
        }
        return sb.toString();
    }

    private static TextColor color(String hex, int fallback) {
        int rgb = DialogueText.parseHexString(hex);
        return TextColor.color(rgb < 0 ? fallback : rgb);
    }

    /* ───────────── Bedrock ───────────── */

    /**
     * The whole ActionBar: {@code §rkzdlg|60L1|a00|}, 20 spaces, {@code |}, name (100), choices (3 + 10 per slot:
     * {@code cA~}, then {@code c0S~i0aa~}), choice texts (150 per slot), text. The pack finds a choice's state and icon by its
     * token. Geyser puts a reset in front of the message and of every colour that does not follow one, which would move
     * the fields: with {@link #reset} everything already looks the way Geyser leaves it.
     */
    String bedrock(KaizerCorePlugin plugin, DialogueDef def, String speaker, List<String> typed, List<String> choices,
                   List<String> icons, int selected) {
        StringBuilder sb = new StringBuilder(String.format("§rkzdlg|%02dL1|a%02d|", def.bedrockThemeIndex, def.bedrockAvatarIndex));
        sb.append(" ".repeat(20)).append('|');
        sb.append(pad(name == null ? "" : text(plugin, speaker, def.colorName), NAME_BYTES));
        StringBuilder tokens = new StringBuilder(choices == null ? "   " : "cA~"), texts = new StringBuilder();
        int first = choices == null ? 0 : firstChoice(choices.size(), selected);
        for (int i = 0; i < slots.length; i++) {
            boolean there = choices != null && first + i < choices.size();
            boolean on = there && first + i == selected;
            String icon = there ? icons.get(first + i) : "";
            tokens.append(pad(!there ? "" : "c" + i + (on ? "S~" : "I~") + (icon.isEmpty() ? "" : "i" + i + icon + "~"), TOKEN_BYTES));
            texts.append(pad(!there ? "" : text(plugin, choices.get(first + i), on ? def.colorSelected : def.colorAnswer), CHOICE_BYTES));
        }
        sb.append(tokens).append(texts);
        for (int i = 0; i < typed.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(text(plugin, typed.get(i), def.colorDialogue));
        }
        return sb.toString();
    }

    private static String text(KaizerCorePlugin plugin, String s, String color) {
        return reset(DialogueText.bedrock(plugin, s, color).replace(FILL, '\''));
    }

    /** {@code §7} -> {@code §r§7}, unless a reset is in front of it already (what Geyser's MessageTranslator does) */
    static String reset(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        boolean fresh = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '§' || i + 1 >= s.length()) {
                sb.append(c);
                fresh = false;
                continue;
            }
            char code = s.charAt(++i);
            if (!fresh && "klmnor".indexOf(Character.toLowerCase(code)) < 0) sb.append("§r");
            sb.append(c).append(code);
            fresh = code == 'r' || code == 'R';
        }
        return sb.toString();
    }

    /** Exactly {@code bytes} long in UTF-8: cut between characters (never inside a colour code), filled with {@link #FILL}. */
    static String pad(String s, int bytes) {
        int used = 0, end = 0;
        while (end < s.length()) {
            int step = s.charAt(end) == '§' && end + 1 < s.length() ? 2 : Character.charCount(s.codePointAt(end));
            int b = s.substring(end, end + step).getBytes(StandardCharsets.UTF_8).length;
            if (used + b > bytes) break;
            used += b;
            end += step;
        }
        return s.substring(0, end) + String.valueOf(FILL).repeat(bytes - used);
    }
}
