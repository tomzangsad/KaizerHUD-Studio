package kz.kaizercore;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Live text with Thai letters on a Java tooltip card. The game does not shape text: every mark is drawn at one fixed
 * height, so a tone mark on a vowel would land on that vowel. Such marks come from a second font that is drawn higher,
 * and marks on the tall letters move a little to the left. The fonts and widths are written by Tooltip Studio
 * (tooltip.rs, {@code insert_thai_fonts}).
 */
final class ThaiText {

    static final char FIRST = '\u0E01', LAST = '\u0E5B';
    /** From the first to the second line of wrapped text with Thai in it */
    static final int LINE = 12;

    private static final char SARA_AM = '\u0E33';
    private static final Locale THAI = Locale.forLanguageTag("th");

    private ThaiText() {}

    /** A Thai font of the pack: widths of U+0E01..U+0E5B in GUI pixels at text scale 1 and 2 */
    record Font(String name, float[] one, float[] two) {
        float width(char c, int scale) {
            return (scale == 2 ? two : one)[c - FIRST];
        }
    }

    /** Null when the pack has no such font or its widths are not complete. */
    static Font read(JsonObject fonts, String name) {
        if (fonts == null || !name.matches("[a-z0-9_]{1,32}") || !fonts.has(name)) return null;
        JsonObject f = fonts.getAsJsonObject(name);
        float[] one = widths(f, "1"), two = widths(f, "2");
        return one == null || two == null ? null : new Font(name, one, two);
    }

    private static float[] widths(JsonObject f, String scale) {
        if (!f.has(scale) || !f.get(scale).isJsonArray()) return null;
        JsonArray a = f.getAsJsonArray(scale);
        if (a.size() != LAST - FIRST + 1) return null;
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsFloat();
        return out;
    }

    static boolean isThai(int c) {
        return c >= FIRST && c <= LAST && (c <= 0x0E3A || c >= 0x0E3F);
    }

    static boolean in(String s) {
        for (int i = 0; i < s.length(); i++) if (isThai(s.charAt(i))) return true;
        return false;
    }

    private static boolean isMarkAbove(char c) {
        return c == '\u0E31' || c >= '\u0E34' && c <= '\u0E37' || c >= '\u0E47' && c <= '\u0E4E';
    }

    /** True for a mark that stands on another one: a tone mark or karan after an upper vowel or before sara am */
    static boolean isRaised(String s, int i) {
        char c = s.charAt(i);
        if (c < '\u0E48' || c > '\u0E4C' || i == 0) return false;
        char before = s.charAt(i - 1);
        return i + 1 < s.length() && s.charAt(i + 1) == SARA_AM
                || before == '\u0E31' || before >= '\u0E34' && before <= '\u0E37' || before == '\u0E47' || before == '\u0E4D';
    }

    private static boolean isTall(char c) {
        return c == '\u0E1B' || c == '\u0E1D' || c == '\u0E1F' || c == '\u0E2C';
    }

    /** Thai is never drawn bold: the game would push every mark one pixel to the right. */
    static float width(Font f, String s, int scale, boolean bold) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            w += isThai(c) ? f.width(c, scale) : BedrockTooltipBridge.asciiCharWidth(c, scale) + (bold ? 1 : 0);
        }
        return w;
    }

    /** As much of the text as fits, never cut between a letter and its marks */
    static String trim(Font f, String s, float room, int scale, boolean bold) {
        if (width(f, s, scale, bold) <= room) return s;
        BreakIterator letters = BreakIterator.getCharacterInstance(THAI);
        letters.setText(s);
        int cut = 0;
        for (int end = letters.next(); end != BreakIterator.DONE; end = letters.next()) {
            if (end < s.length() && s.charAt(end) == SARA_AM) continue;
            if (width(f, s.substring(0, end), scale, bold) > room) break;
            cut = end;
        }
        return s.substring(0, cut).trim();
    }

    /** One line, or two when it is too long; words are told apart by Java's Thai dictionary */
    static List<String> twoLines(Font f, String s, float room, int scale, boolean bold) {
        if (width(f, s, scale, bold) <= room) return List.of(s);
        BreakIterator words = BreakIterator.getLineInstance(THAI);
        words.setText(s);
        int cut = 0;
        for (int end = words.next(); end != BreakIterator.DONE; end = words.next()) {
            if (width(f, s.substring(0, end).trim(), scale, bold) > room) break;
            cut = end;
        }
        String first = cut > 0 ? s.substring(0, cut).trim() : trim(f, s, room, scale, bold);
        String second = trim(f, s.substring(cut > 0 ? cut : first.length()).trim(), room, scale, bold);
        List<String> out = new ArrayList<>(2);
        if (!first.isEmpty()) out.add(first);
        if (!second.isEmpty()) out.add(second);
        return out;
    }

    /** Draws one line at height y of the card. The cursor is back at its start afterwards. */
    static Component draw(Font f, String s, int y, int scale, TextColor color, boolean bold) {
        Key ascii = Key.key("kaizer_tt:ov_" + y + "_" + scale), space = Key.key("kaizer_tt:space");
        Key thai = Key.key("kaizer_tt:th_" + f.name() + "_" + y + "_" + scale), raised = Key.key(thai.asString() + "_up");
        List<Component> parts = new ArrayList<>();
        StringBuilder run = new StringBuilder();
        Key font = null;
        char letter = 0;            // the consonant the marks stand on
        boolean moved = false;      // marks of a tall letter
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean above = isMarkAbove(c);
            if (!above && !(c >= '\u0E38' && c <= '\u0E3A')) letter = c;
            Key want = !isThai(c) ? ascii : isRaised(s, i) ? raised : thai;
            boolean move = above && isTall(letter);
            if (run.length() > 0 && (want != font || move != moved)) {
                parts.add(text(run, font, color, bold && font == ascii));
            }
            if (move != moved) parts.add(shift(space, move ? -scale : scale));
            moved = move;
            font = want;
            run.append(c);
        }
        if (run.length() > 0) parts.add(text(run, font, color, bold && font == ascii));
        if (moved) parts.add(shift(space, scale));

        // back: every letter again, in fonts where it is as wide but the other way
        Key asciiBack = Key.key("kaizer_tt:back" + scale), thaiBack = Key.key("kaizer_tt:th_" + f.name() + "_back" + scale);
        int plain = 0;
        font = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            Key want = isThai(c) ? thaiBack : asciiBack;
            if (want == asciiBack) plain++;
            if (run.length() > 0 && want != font) parts.add(text(run, font, null, false));
            font = want;
            run.append(c);
        }
        if (run.length() > 0) parts.add(text(run, font, null, false));
        if (bold && plain > 0) parts.add(shift(space, -plain));
        return Component.empty().decoration(TextDecoration.ITALIC, false).children(parts);
    }

    private static Component text(StringBuilder run, Key font, TextColor color, boolean bold) {
        Component c = Component.text(run.toString()).font(font)
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, bold);
        run.setLength(0);
        return color == null ? c : c.color(color);
    }

    private static Component shift(Key space, int px) {
        return Component.text(BedrockTooltipBridge.encodeSpaceShift(px)).font(space).decoration(TextDecoration.ITALIC, false);
    }
}
