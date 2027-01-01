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
    private static final int PIN_V1 = 306;
    private static final int TOTAL_V1 = PIN_V1 + PINS.length;
    private static final int PIN = 632;
    private static final int TOTAL_V2 = PIN + PINS.length; // 640
    private static final int[] EXTRAS_V2 = {
            0x0E1014, 0x141418, 0x262626, 0x3A3A3A, 0xF2F4F8, 0xDCDCDC, 0xB8B8B8, 0xD83828,
            0xF1A5A8, 0xE58B90, 0xC96C72, 0x443626, 0x6B543D, 0x9C8368, 0xE8E4DC, 0xD2CCC0,
            0x4AB344, 0x348E30, 0x4B7540, 0x3B5E32, 0xF2C224, 0xD89E14, 0xE07A28, 0xDFC0A8,
            0xBD8B72, 0xA07058, 0xCC33FF, 0x8F1AD6, 0xC8C8C8, 0x625042,
            0x76B041, 0x699E3A, 0x5B8C34, 0x4F7C2E, 0x446E2A, 0x396025, 0x89BC4A, 0x98C554,
            0x5A8F4A, 0x4D7F44, 0x3F6C3A, 0x628A38, 0x7A9C3E, 0x92A842, 0xE5D89B, 0xD4C584,
            0xC0B070, 0x4B96E8, 0x3D84D8, 0x3272C4, 0x2960AE, 0x224E96, 0x1C3F7E, 0x3496B8,
            0x2B7E9E
    };
    private static final String[] SHAPE = {".kkk.", "kcwck", "kccck", ".kck.", "..k.."};
    private static final short[] TERRAIN_CACHE = new short[1 << 15];
    private static final short[] FACE_CACHE = new short[1 << 15];
    private static final short[] RGB640_CACHE = new short[1 << 15];
    private static volatile int[] paletteTable;
    private static final int[] PALETTE_V2 = buildPaletteV2();

    private BedrockMapText() {}

    /** {@link MapRenderer#lookRgb} number (map colour * 5 + shade) → colour number of the pack */
    static int colour(int look) { return look < MapRenderer.SHADES || look >= 62 * MapRenderer.SHADES ? 0 : look - MapRenderer.SHADES + 1; }

    /** Maps a 24-bit RGB terrain colour to the nearest legacy v1 Bedrock palette colour (1..305), or 0 if negative. */
    static short matchTerrainRgb(int rgb) {
        if (rgb < 0) return 0;
        int key = ((rgb >> 19 & 31) << 10) | ((rgb >> 11 & 31) << 5) | (rgb >> 3 & 31);
        short cached = TERRAIN_CACHE[key];
        if (cached != 0) return cached;
        short found = findNearest(palette(), rgb, 1, PIN_V1);
        TERRAIN_CACHE[key] = found;
        return found;
    }

    /** Maps a 24-bit RGB sprite pixel to the nearest legacy v1 Bedrock palette colour (1..313). */
    static short matchFaceRgb(int rgb) {
        int key = ((rgb >> 19 & 31) << 10) | ((rgb >> 11 & 31) << 5) | (rgb >> 3 & 31);
        short cached = FACE_CACHE[key];
        if (cached != 0) return cached;
        short found = findNearest(palette(), rgb, 1, TOTAL_V1);
        FACE_CACHE[key] = found;
        return found;
    }

    /** Maps any 24-bit RGB colour (terrain or mob face) to the 640-colour v2 True-RGB palette (1..639), or 0 if negative. */
    static short matchRgb640(int rgb) {
        if (rgb < 0) return 0;
        int key = ((rgb >> 19 & 31) << 10) | ((rgb >> 11 & 31) << 5) | (rgb >> 3 & 31);
        short cached = RGB640_CACHE[key];
        if (cached != 0) return cached;
        short found = findNearest(PALETTE_V2, rgb, 1, TOTAL_V2);
        RGB640_CACHE[key] = found;
        return found;
    }

    private static short findNearest(int[] pal, int rgb, int from, int to) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int best = from;
        long bestDist = Long.MAX_VALUE;
        for (int i = from; i < to; i++) {
            int prgb = pal[i];
            if (prgb < 0) continue;
            long dr = r - ((prgb >> 16) & 255);
            long dg = g - ((prgb >> 8) & 255);
            long db = b - (prgb & 255);
            long d = 3 * dr * dr + 6 * dg * dg + 2 * db * db;
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return (short) best;
    }

    private static int[] palette() {
        int[] p = paletteTable;
        if (p != null) return p;
        p = new int[TOTAL_V1];
        p[0] = -1;
        for (int i = 1; i < PIN_V1; i++) {
            p[i] = MapRenderer.lookRgb(i + MapRenderer.SHADES - 1);
        }
        for (int i = 0; i < PINS.length; i++) {
            p[PIN_V1 + i] = PINS[i];
        }
        paletteTable = p;
        return p;
    }

    private static int[] buildPaletteV2() {
        int[] p = new int[TOTAL_V2];
        p[0] = -1;
        int idx = 1;
        for (int ri = 0; ri < 8; ri++) {
            int r = (int) Math.round(ri * 255.0 / 7.0);
            for (int gi = 0; gi < 9; gi++) {
                int g = (int) Math.round(gi * 255.0 / 8.0);
                for (int bi = 0; bi < 8; bi++) {
                    int b = (int) Math.round(bi * 255.0 / 7.0);
                    p[idx++] = (r << 16) | (g << 8) | b;
                }
            }
        }
        for (int c : EXTRAS_V2) {
            if (idx < PIN) p[idx++] = c;
        }
        for (int i = 0; i < PINS.length; i++) {
            p[PIN + i] = PINS[i];
        }
        return p;
    }

    /** Stamps an ARGB pixel-art face grid centred on (cx, cy) into the Bedrock map grid (v1 or v2 palette). */
    static void stamp(short[][] g, int cx, int cy, int[][] argb) {
        stamp(g, cx, cy, argb, false);
    }

    static void stamp(short[][] g, int cx, int cy, int[][] argb, boolean v2) {
        if (argb == null || argb.length == 0 || g.length == 0) return;
        int h = argb.length, w = argb[0].length;
        int top = cy - h / 2, left = cx - w / 2;
        for (int r = 0; r < h; r++) {
            int gr = top + r;
            if (gr < 0 || gr >= g.length) continue;
            short[] dst = g[gr];
            int[] src = argb[r];
            for (int c = 0; c < w; c++) {
                int gc = left + c;
                if (gc < 0 || gc >= dst.length) continue;
                int px = src[c];
                if ((px >>> 24) < 128) continue;
                dst[gc] = v2 ? matchRgb640(px & 0xFFFFFF) : matchFaceRgb(px & 0xFFFFFF);
            }
        }
    }

    /** Crisp 3x5 bitmap glyphs (each row is 3 bits, MSB = left) for readable pin names on Bedrock maps. */
    private static int glyph3x5(char ch) {
        return switch (Character.toUpperCase(ch)) {
            case 'A' -> 0b010_101_111_101_101;
            case 'B' -> 0b110_101_110_101_110;
            case 'C' -> 0b011_100_100_100_011;
            case 'D' -> 0b110_101_101_101_110;
            case 'E' -> 0b111_100_110_100_111;
            case 'F' -> 0b111_100_110_100_100;
            case 'G' -> 0b011_100_101_101_011;
            case 'H' -> 0b101_101_111_101_101;
            case 'I' -> 0b111_010_010_010_111;
            case 'J' -> 0b001_001_001_101_010;
            case 'K' -> 0b101_101_110_101_101;
            case 'L' -> 0b100_100_100_100_111;
            case 'M' -> 0b101_111_111_101_101;
            case 'N' -> 0b110_101_101_101_101;
            case 'O' -> 0b010_101_101_101_010;
            case 'P' -> 0b110_101_110_100_100;
            case 'Q' -> 0b010_101_101_011_001;
            case 'R' -> 0b110_101_110_101_101;
            case 'S' -> 0b011_100_010_001_110;
            case 'T' -> 0b111_010_010_010_010;
            case 'U' -> 0b101_101_101_101_111;
            case 'V' -> 0b101_101_101_101_010;
            case 'W' -> 0b101_101_111_111_101;
            case 'X' -> 0b101_101_010_101_101;
            case 'Y' -> 0b101_101_010_010_010;
            case 'Z' -> 0b111_001_010_100_111;
            case '0' -> 0b111_101_101_101_111;
            case '1' -> 0b010_110_010_010_111;
            case '2' -> 0b110_001_010_100_111;
            case '3' -> 0b110_001_010_001_110;
            case '4' -> 0b101_101_111_001_001;
            case '5' -> 0b111_100_110_001_110;
            case '6' -> 0b011_100_111_101_111;
            case '7' -> 0b111_001_010_010_010;
            case '8' -> 0b111_101_111_101_111;
            case '9' -> 0b111_101_111_001_110;
            case '-' -> 0b000_000_111_000_000;
            case '_' -> 0b000_000_000_000_111;
            case '.' -> 0b000_000_000_000_010;
            case ':' -> 0b000_010_000_010_000;
            case ' ' -> 0;
            default -> 0b110_001_010_000_010; // '?'
        };
    }

    /** Sleek 4-neighbor outline + 1 px drop shadow so 3x5 letters stay crisp and never clump into thick blobs. */
    private static final int[][] LABEL_OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {1, 1}};

    /** Draws a white pixel-font label centred horizontally on cx, bottom at by (no collision tracking). */
    static void label(short[][] g, int cx, int by, String raw) {
        label(g, cx, by + 2, by + 6, raw, null);
    }

    /**
     * Draws a crisp white 3x5 pixel-font label with sleek dark outline near a pin while avoiding every box in
     * {@code occupied} (pins and previously placed labels). Records its own bounding box into {@code occupied}.
     */
    static void label(short[][] g, int cx, int pinTopY, int pinTipY, String raw, java.util.List<int[]> occupied) {
        label(g, cx, pinTopY, pinTipY, raw, occupied, false);
    }

    static void label(short[][] g, int cx, int pinTopY, int pinTipY, String raw, java.util.List<int[]> occupied, boolean v2) {
        if (raw == null || raw.isBlank() || g.length == 0 || g[0].length == 0) return;
        String clean = raw.replaceAll("§.", "").replaceAll("&[0-9a-fk-orA-FK-OR]", "").trim();
        if (clean.isEmpty()) return;
        if (clean.length() > 14) clean = clean.substring(0, 14);
        int len = clean.length();
        int[] xs = new int[len];
        int totalW = 0;
        for (int i = 0; i < len; i++) {
            xs[i] = totalW;
            totalW += glyphAdvance(clean.charAt(i));
        }
        if (totalW > 0) totalW -= 1; // remove trailing 1 px kerning
        int h = 5;
        int gw = g[0].length, gh = g.length;

        // Candidate (left, top) placements: above pin -> slightly higher -> below pin -> right/left -> further
        int midLeft = cx - totalW / 2;
        int[][] candidates = {
                {midLeft, pinTopY - h - 2},
                {midLeft, pinTipY + 3},
                {cx + 5, pinTopY - 1},
                {cx - totalW - 5, pinTopY - 1},
                {midLeft, pinTopY - h - 9},
                {midLeft, pinTipY + 10},
                {cx + 5, pinTopY - h - 3},
                {cx - totalW - 5, pinTopY - h - 3},
                {midLeft, pinTopY - h - 16}
        };

        int chosenLeft = Integer.MIN_VALUE, chosenTop = Integer.MIN_VALUE;
        for (int[] cand : candidates) {
            int l = Math.max(2, Math.min(gw - totalW - 2, cand[0]));
            int t = cand[1];
            if (t < 2 || t + h >= gh - 1 || l < 2 || l + totalW >= gw - 1) continue;
            int bx0 = l - 1, by0 = t - 1, bx1 = l + totalW, by1 = t + h;
            if (occupied != null && overlaps(occupied, bx0, by0, bx1, by1)) continue;
            chosenLeft = l;
            chosenTop = t;
            break;
        }
        if (chosenLeft == Integer.MIN_VALUE) return; // too crowded here; skip instead of clobbering another label
        if (occupied != null) {
            occupied.add(new int[]{chosenLeft - 1, chosenTop - 1, chosenLeft + totalW, chosenTop + h});
        }

        // Pass 1: sleek dark outline + subtle drop shadow
        for (int i = 0; i < len; i++) {
            char ch = clean.charAt(i);
            int bits = glyph3x5(ch);
            if (bits == 0) continue;
            int gx = chosenLeft + xs[i];
            int c0 = glyphTrimLeft(ch), c1 = glyphTrimRight(ch);
            for (int r = 0; r < 5; r++) {
                for (int c = c0; c <= c1; c++) {
                    if (((bits >> ((4 - r) * 3 + (2 - c))) & 1) == 0) continue;
                    int px = gx + (c - c0), py = chosenTop + r;
                    for (int[] d : LABEL_OUTLINE) {
                        set(g, px + d[0], py + d[1], 0, v2);
                    }
                }
            }
        }
        // Pass 2: crisp white glyph foreground
        for (int i = 0; i < len; i++) {
            char ch = clean.charAt(i);
            int bits = glyph3x5(ch);
            if (bits == 0) continue;
            int gx = chosenLeft + xs[i];
            int c0 = glyphTrimLeft(ch), c1 = glyphTrimRight(ch);
            for (int r = 0; r < 5; r++) {
                for (int c = c0; c <= c1; c++) {
                    if (((bits >> ((4 - r) * 3 + (2 - c))) & 1) != 0) {
                        set(g, gx + (c - c0), chosenTop + r, 1, v2);
                    }
                }
            }
        }
    }

    private static int glyphTrimLeft(char ch) {
        return switch (Character.toUpperCase(ch)) {
            case '.', ':' -> 1;
            default -> 0;
        };
    }

    private static int glyphTrimRight(char ch) {
        return switch (Character.toUpperCase(ch)) {
            case '.', ':' -> 1;
            default -> 2;
        };
    }

    private static int glyphAdvance(char ch) {
        if (ch == ' ') return 3;
        return (glyphTrimRight(ch) - glyphTrimLeft(ch) + 1) + 1;
    }

    private static boolean overlaps(java.util.List<int[]> boxes, int x0, int y0, int x1, int y1) {
        for (int[] b : boxes) {
            if (x0 <= b[2] && x1 >= b[0] && y0 <= b[3] && y1 >= b[1]) return true;
        }
        return false;
    }

    /**
     * A row with fewer, longer strips: a cell that is only one shade off the one before it takes that shade, unless a
     * longer stretch of its own begins there. Nobody sees it, and a wooded row is a third shorter.
     */
    static void calm(short[] cells) {
        for (int c = 1; c < cells.length; c++) {
            int a = cells[c - 1], b = cells[c];
            if (a == b || a <= 0 || b <= 0 || a >= PIN_V1 || b >= PIN_V1 || (a - 1) / MapRenderer.SHADES != (b - 1) / MapRenderer.SHADES || Math.abs(a - b) > 1) continue;
            if (c + 2 < cells.length && cells[c + 1] == b && cells[c + 2] == b) continue;
            cells[c] = (short) a;
        }
    }

    static String row(short[] cells, int page) {
        return row(cells, page, false);
    }

    static String row(short[] cells, int page, boolean v2) {
        StringBuilder sb = new StringBuilder(cells.length / 2);
        int c = 0, first = page << 8;
        if (v2) {
            while (c < cells.length) {
                int colour = cells[c], end = c + 1;
                while (end < cells.length && cells[end] == colour) end++;
                int len = end - c;
                char ch4 = (char) (first + colour * 2 + 1);
                char ch1 = (char) (first + colour * 2);
                for (; len >= 4; len -= 4) sb.append(ch4);
                for (; len > 0; len--) sb.append(ch1);
                c = end;
            }
            return sb.toString();
        }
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
        pin(g, c, r, rgb, false);
    }

    static void pin(short[][] g, int c, int r, int rgb, boolean v2) {
        int colour = nearest(rgb);
        for (int y = 0; y < SHAPE.length; y++) for (int x = 0; x < SHAPE[y].length(); x++) {
            char ch = SHAPE[y].charAt(x);
            if (ch != '.') set(g, c - 2 + x, r - SHAPE.length + 1 + y, ch == 'k' ? 0 : ch == 'w' ? 1 : colour, v2);
        }
    }

    /** the player away from the middle: a white dot with a dark edge */
    static void dot(short[][] g, int c, int r) {
        dot(g, c, r, false);
    }

    static void dot(short[][] g, int c, int r, boolean v2) {
        for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) {
            int d = Math.abs(x) + Math.abs(y);
            if (d <= 2) set(g, c + x, r + y, d == 2 ? 0 : d == 1 ? 1 : 3, v2);
        }
    }

    private static void set(short[][] g, int c, int r, int pin, boolean v2) {
        if (r >= 0 && r < g.length && c >= 0 && c < g[r].length) g[r][c] = (short) ((v2 ? PIN : PIN_V1) + pin);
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
