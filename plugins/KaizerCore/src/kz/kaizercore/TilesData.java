package kz.kaizercore;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Add-on piece element: a grid of pictures, and a text that says which picture is in which cell.
 * KaizerCore does not know what it shows (a candle chart, a calendar, a board), so a new kind of piece needs an addon
 * and the menu pack only. The text is one code per cell, row by row from the top left; every code of a piece has the
 * same length and starts with a letter. Spaces, commas and line breaks between codes do not matter.
 * <pre>
 *   Bedrock  "kzt1|" + the codes, in one or more form buttons; the form shows picture "&lt;code&gt;" in each cell
 *   Java     font &lt;ns&gt;:kz_tiles, one character per picture, one text line per row (10 px high)
 * </pre>
 * Written by GUI Studio's gs_tiles.js.
 */
final class TilesData {

    private TilesData() {}

    static final String HEAD = "kzt1|";
    /** Height of a row of text on Java */
    static final int ROW_PX = 10;
    private static final char BACK = '\uF8FF';

    /** Exactly columns x rows codes: what is missing or unknown is the empty picture */
    static List<String> cells(String text, int count, String empty, Map<String, Character> glyphs) {
        List<String> out = new ArrayList<>(count);
        int len = Math.max(1, empty.length());
        StringBuilder code = new StringBuilder(len);
        for (int i = 0; text != null && i < text.length() && out.size() < count; i++) {
            char c = text.charAt(i);
            if (c >= 'A' && c <= 'Z') c += 32;
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9')) continue;
            code.append(c);
            if (code.length() < len) continue;
            String s = code.toString();
            out.add(glyphs.containsKey(s) ? s : empty);
            code.setLength(0);
        }
        while (out.size() < count) out.add(empty);
        return out;
    }

    /** The text of every form button of the piece: whole rows each, as evenly as gs_tiles.js cuts them */
    static String[] bedrock(String text, MenuDef.Element e) {
        List<String> all = cells(text, e.tilesColumns * e.tilesRows, e.tilesEmpty, e.tilesGlyphs);
        String[] out = new String[e.bedrockParts];
        int rows = (e.tilesRows + e.bedrockParts - 1) / e.bedrockParts;
        for (int i = 0; i < out.length; i++) {
            int from = Math.min(all.size(), i * rows * e.tilesColumns), to = Math.min(all.size(), (i + 1) * rows * e.tilesColumns);
            out[i] = HEAD + String.join("", all.subList(from, to));
        }
        return out;
    }

    static Component java(String text, MenuDef.Element e, Key font) {
        List<String> cells = cells(text, e.tilesColumns * e.tilesRows, e.tilesEmpty, e.tilesGlyphs);
        StringBuilder sb = new StringBuilder(cells.size() * 2 + e.tilesRows);
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0 && i % e.tilesColumns == 0) sb.append('\n');
            Character c = e.tilesGlyphs.get(cells.get(i));
            // a picture is followed by 1 px of space: one step back, so cells touch
            if (c != null) sb.append(c.charValue()).append(BACK);
        }
        return Component.text(sb.toString()).font(font);
    }
}
