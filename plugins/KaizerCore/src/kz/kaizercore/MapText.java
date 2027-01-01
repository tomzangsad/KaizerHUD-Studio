package kz.kaizercore;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A Java menu map as text in the map font GUI Studio exports (gs_export.js MAP_FONT, same code points):
 * <ul>
 *   <li>row r, a run of w pixels (w = 1, 2, 4, 8 → i = 0..3): U+E000 + i * 64 + r, then -1 (a glyph moves on one
 *       px more than it is wide);</li>
 *   <li>spaces: U+E100 -1, U+E101 -8, U+E102 -16, U+E103 +1, U+E104 +8, U+E105 -32;</li>
 *   <li>the player arrow, 7 rows tall with its top on row t (0..57), turned d (0..15, a = north, clockwise):
 *       U+E200 + t * 16 + d — drawn last, so it lies on the map.</li>
 * </ul>
 * The text ends where the picture's right edge is, so the display centres the picture.
 */
final class MapText {

    static final int ROWS = 64;
    static final int ARROW_H = 7;
    private static final int[] RUNS = {8, 4, 2, 1};
    private static final char BACK1 = '', BACK8 = '', BACK16 = '', FWD1 = '', FWD8 = '', BACK32 = '';
    private static final Map<Integer, TextColor> COLOR_CACHE = new ConcurrentHashMap<>();

    private MapText() {}

    static Component text(HudMap.JavaPic pic, Key font) {
        int[][] g = pic.g();
        int rows = Math.min(ROWS, g.length), w = g[0].length;
        return build(g, 0, 0, rows, w, pic.dir(), pic.pr(), pic.pc(), font);
    }

    /** Zero-copy tile builder reading a {@code tc x tc} slice directly from the full map grid {@code g}. */
    static Component textTile(int[][] g, int rowOff, int colOff, int tc, Key font) {
        int rows = Math.min(ROWS, Math.min(tc, g.length - rowOff));
        int w = rows > 0 ? Math.min(tc, g[rowOff].length - colOff) : 0;
        if (rows <= 0 || w <= 0) return Component.empty();
        return build(g, rowOff, colOff, rows, w, -1, 0, 0, font);
    }

    private static Component build(int[][] g, int rowOff, int colOff, int rows, int w, int dir, int pr, int pc, Key font) {
        TextComponent.Builder out = Component.text().font(font).color(NamedTextColor.WHITE);
        StringBuilder run = new StringBuilder(Math.max(64, rows * w));
        int runColor = -1;
        for (int r = 0; r < rows; r++) {
            int[] rowArr = g[rowOff + r];
            int c = 0;
            while (c < w) {
                int argb = rowArr[colOff + c];
                int col = (argb >>> 24) == 0 ? -1 : argb & 0xFFFFFF;
                int end = c + 1;
                while (end < w) {
                    int a2 = rowArr[colOff + end];
                    int col2 = (a2 >>> 24) == 0 ? -1 : a2 & 0xFFFFFF;
                    if (col2 != col) break;
                    end++;
                }
                int len = end - c;
                if (col < 0) {
                    // Space glyphs render no pixels, so their text colour is invisible: keep in the active run
                    // instead of splitting into extra Adventure/NBT Component nodes.
                    forward(run, len);
                } else {
                    if (col != runColor && run.length() > 0) flush(out, run, runColor);
                    runColor = col;
                    for (int i = 0; i < RUNS.length; i++) {
                        int step = RUNS[i];
                        if (len >= step) {
                            char glyph = (char) (0xE000 + (RUNS.length - 1 - i) * ROWS + r);
                            while (len >= step) {
                                run.append(glyph).append(BACK1);
                                len -= step;
                            }
                        }
                    }
                }
                c = end;
            }
            if (r < rows - 1) {
                // Row rewind uses space glyphs only: append directly to the current run to avoid an extra
                // Component child per row (cuts NBT serialization size by ~30-50%).
                back(run, w);
            }
        }
        if (run.length() > 0) flush(out, run, runColor);
        // the arrow over the player's cell, then on to the right edge again
        int top = pr - ARROW_H / 2, left = pc - ARROW_H / 2;
        if (dir >= 0 && top >= 0 && top <= ROWS - ARROW_H && left >= 0 && left + ARROW_H <= w) {
            StringBuilder a = new StringBuilder(32);
            back(a, w - left);
            a.append((char) (0xE200 + top * 16 + (dir & 15))).append(BACK1);
            forward(a, w - (left + ARROW_H));
            out.append(Component.text(a.toString()));
        }
        return out.build();
    }

    static final int PIN_W = 7, PIN_H = 8;
    /** a map pin: k = dark edge, c = its colour, w = white middle; the place is under its tip */
    private static final String[] PIN = {"..kkk..", ".kccck.", "kccwcck", "kcwwwck", "kccwcck", ".kccck.", "..kck..", "...k..."};

    static Component pin(int rgb, Key font) {
        int[][] g = new int[PIN_H][PIN_W];
        for (int r = 0; r < PIN_H; r++) for (int c = 0; c < PIN_W; c++) {
            char ch = PIN[r].charAt(c);
            g[r][c] = ch == '.' ? 0 : 0xFF000000 | (ch == 'k' ? 0x1C1C1C : ch == 'w' ? 0xFFFFFF : rgb & 0xFFFFFF);
        }
        return build(g, 0, 0, PIN_H, PIN_W, -1, 0, 0, font);
    }

    /** Renders any small ARGB pixel-art sprite (mob face, player head) using the map font. */
    static Component sprite(int[][] argb, Key font) {
        if (argb == null || argb.length == 0 || argb[0].length == 0) return Component.empty();
        return build(argb, 0, 0, Math.min(ROWS, argb.length), argb[0].length, -1, 0, 0, font);
    }

    /** One tile of the big map (size x size colours, row by row); only columns c0..c1 and rows r0..r1 are drawn */
    static Component tile(int[] px, int size, int c0, int c1, int r0, int r1, Key font) {
        // one part of the text per colour, not one per strip: a letter knows its row, so only the column has to be
        // reached, and a tile needs about a dozen parts instead of hundreds
        Map<Integer, StringBuilder> parts = new java.util.LinkedHashMap<>();
        Map<Integer, int[]> pens = new java.util.HashMap<>();   // colour → {column, rows it was in}
        int[] starts = new int[size], ends = new int[size];
        for (int r = r0; r < r1; r++) {
            int n = 0;
            for (int c = c0; c < c1; ) {
                int col = px[r * size + c], end = c + 1;
                while (end < c1 && px[r * size + end] == col) end++;
                if (col != 0) { starts[n] = c; ends[n++] = end; }
                c = end;
            }
            // each colour takes its strips of this row from the side it is at
            for (int i = 0; i < n; i++) {
                int col = px[r * size + starts[i]];
                boolean first = true;
                for (int k = 0; k < i && first; k++) first = px[r * size + starts[k]] != col;
                if (!first) continue;
                StringBuilder sb = parts.computeIfAbsent(col, k -> new StringBuilder());
                int[] pen = pens.computeIfAbsent(col, k -> new int[1]);
                int last = i;
                for (int k = i + 1; k < n; k++) if (px[r * size + starts[k]] == col) last = k;
                boolean back = Math.abs(pen[0] - ends[last]) < Math.abs(pen[0] - starts[i]);
                for (int k = back ? last : i; k >= i && k <= last; k += back ? -1 : 1) {
                    if (px[r * size + starts[k]] != col) continue;
                    move(sb, starts[k] - pen[0]);
                    int len = ends[k] - starts[k];
                    for (int q = 0; q < RUNS.length; q++) for (; len >= RUNS[q]; len -= RUNS[q]) {
                        sb.append((char) (0xE000 + (RUNS.length - 1 - q) * ROWS + r)).append(BACK1);
                    }
                    pen[0] = ends[k];
                }
            }
        }
        if (parts.isEmpty()) return Component.empty();
        TextComponent.Builder out = Component.text().font(font).color(NamedTextColor.WHITE);
        int left = parts.size();
        for (Map.Entry<Integer, StringBuilder> e : parts.entrySet()) {
            // on to the first column for the next colour, to the right edge after the last one
            move(e.getValue(), (--left == 0 ? size : 0) - pens.get(e.getKey())[0]);
            out.append(Component.text(e.getValue().toString(), COLOR_CACHE.computeIfAbsent(e.getKey() & 0xFFFFFF, TextColor::color)));
        }
        return out.build();
    }

    private static void move(StringBuilder sb, int n) {
        // a strip ends with -1: "-1 +1" is nothing
        while (n > 0 && sb.length() > 0 && sb.charAt(sb.length() - 1) == BACK1) { sb.setLength(sb.length() - 1); n--; }
        // 6 back, for example, is 8 back and 2 on
        if (n < 0 && -n % 8 > 5) { back(sb, -n + 8 - (-n % 8)); forward(sb, 8 - (-n % 8)); }
        else if (n < 0) back(sb, -n);
        else if (n % 8 > 5) { forward(sb, n + 8 - n % 8); back(sb, 8 - n % 8); }
        else forward(sb, n);
    }

    /** the player arrow alone (top row 0 of its display), turned d of 16 */
    static Component arrow(int d, Key font) {
        return Component.text(String.valueOf((char) (0xE200 + (d & 15))) + BACK1).font(font).color(NamedTextColor.WHITE);
    }

    private static void back(StringBuilder sb, int n) {
        while (n >= 32) { sb.append(BACK32); n -= 32; }
        while (n >= 16) { sb.append(BACK16); n -= 16; }
        while (n >= 8) { sb.append(BACK8); n -= 8; }
        while (n-- > 0) sb.append(BACK1);
    }

    private static void forward(StringBuilder sb, int n) {
        while (n >= 8) { sb.append(FWD8); n -= 8; }
        while (n-- > 0) sb.append(FWD1);
    }

    private static void flush(TextComponent.Builder out, StringBuilder run, int color) {
        out.append(color < 0
                ? Component.text(run.toString())
                : Component.text(run.toString(), COLOR_CACHE.computeIfAbsent(color, TextColor::color)));
        run.setLength(0);
    }
}
