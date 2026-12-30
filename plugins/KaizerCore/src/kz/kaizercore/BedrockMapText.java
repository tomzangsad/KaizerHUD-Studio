package kz.kaizercore;

/**
 * Bedrock's big map as text: a row of the map is one label, its letters are strips of one colour, 1, 2, 4 or 8 cells
 * long, from five glyph pages in the pack GUI Studio exports (gs_worldmap.js draws them, same numbers).
 * <pre>letter = page * 256 + colour * 4 + length (0 = 1 cell, 1 = 2, 2 = 4, 3 = 8)</pre>
 * Colours: 0 = not explored; 1..305 = (map colour - 1) * 5 + shade + 1; 306..313 = the pins ({@link #PINS}).
 */
final class BedrockMapText {

    /** dark edge, white, orange, red, yellow, green, blue, purple */
    static final int[] PINS = {0x1C1C1C, 0xFFFFFF, 0xFF961E, 0xFF3C3C, 0xFFD83C, 0x46D25A, 0x3CA0FF, 0xBE6EFF};
    private static final int PIN = 306;
    private static final String[] SHAPE = {".kkk.", "kcwck", "kccck", ".kck.", "..k.."};

    private BedrockMapText() {}

    /** {@link MapRenderer#lookRgb} number (map colour * 5 + shade) → colour number of the pack */
    static int colour(int look) { return look < MapRenderer.SHADES || look >= 62 * MapRenderer.SHADES ? 0 : look - MapRenderer.SHADES + 1; }

    /**
     * A row with fewer, longer strips: a cell that is only one shade off the one before it takes that shade, unless a
     * longer stretch of its own begins there. Nobody sees it, and a wooded row is a third shorter.
     */
    static void calm(short[] cells) {
        for (int c = 1; c < cells.length; c++) {
            int a = cells[c - 1], b = cells[c];
            if (a == b || a <= 0 || b <= 0 || a >= PIN || b >= PIN || (a - 1) / MapRenderer.SHADES != (b - 1) / MapRenderer.SHADES || Math.abs(a - b) > 1) continue;
            if (c + 2 < cells.length && cells[c + 1] == b && cells[c + 2] == b) continue;
            cells[c] = (short) a;
        }
    }

    static String row(short[] cells, int page) {
        StringBuilder sb = new StringBuilder(cells.length / 2);
        int c = 0, first = page << 8;
        while (c < cells.length) {
            int colour = cells[c], end = c + 1;
            while (end < cells.length && cells[end] == cells[c]) end++;
            int len = end - c;
            for (int k = 3; k >= 0; k--) {
                char ch = (char) (first + colour * 4 + k);
                for (; len >= 1 << k; len -= 1 << k) sb.append(ch);
            }
            c = end;
        }
        return sb.toString();
    }

    /** a small pin with its tip on (c, r) */
    static void pin(short[][] g, int c, int r, int rgb) {
        int colour = nearest(rgb);
        for (int y = 0; y < SHAPE.length; y++) for (int x = 0; x < SHAPE[y].length(); x++) {
            char ch = SHAPE[y].charAt(x);
            if (ch != '.') set(g, c - 2 + x, r - SHAPE.length + 1 + y, ch == 'k' ? 0 : ch == 'w' ? 1 : colour);
        }
    }

    /** the player away from the middle: a white dot with a dark edge */
    static void dot(short[][] g, int c, int r) {
        for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) {
            int d = Math.abs(x) + Math.abs(y);
            if (d <= 2) set(g, c + x, r + y, d == 2 ? 0 : d == 1 ? 1 : 3);
        }
    }

    private static void set(short[][] g, int c, int r, int pin) {
        if (r >= 0 && r < g.length && c >= 0 && c < g[r].length) g[r][c] = (short) (PIN + pin);
    }

    static int nearest(int rgb) {
        int best = 2;
        long near = Long.MAX_VALUE;
        for (int i = 2; i < PINS.length; i++) {
            long dr = (rgb >> 16 & 255) - (PINS[i] >> 16 & 255), dg = (rgb >> 8 & 255) - (PINS[i] >> 8 & 255), db = (rgb & 255) - (PINS[i] & 255);
            long d = dr * dr + dg * dg + db * db;
            if (d < near) { near = d; best = i; }
        }
        return best;
    }
}
