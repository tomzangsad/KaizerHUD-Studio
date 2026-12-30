package kz.kaizermarket;

import java.util.ArrayList;
import java.util.List;

/**
 * The candle chart: an add-on piece (kzpieces/candles.json), so KaizerCore only knows it as a grid of pictures.
 * Every cell is four steps high, and a step holds nothing, the thin line or the body. A picture's code is "u" (rose) or
 * "d" (fell) and its number in {@link #SHAPES}, from the 36th on "v" or "e"; tools/make-pieces.mjs draws the pictures in
 * the same order.
 */
final class Candles {

    private Candles() {}

    static final int COLUMNS = 40, ROWS = 12, STEPS = 4;

    /** nothing, line, body, line, nothing: every way a candle can cross a cell, read from the top */
    static final List<String> SHAPES = shapes();

    record Candle(double open, double close, double high, double low) {}

    private static List<String> shapes() {
        List<String> out = new ArrayList<>();
        int all = (int) Math.pow(3, STEPS);
        for (int i = 0; i < all; i++) {
            StringBuilder s = new StringBuilder();
            for (int k = i, n = 0; n < STEPS; n++, k /= 3) s.append(".|#".charAt(k % 3));
            if (s.toString().matches("\\.*\\|*#*\\|*\\.*")) out.add(s.toString());
        }
        return List.copyOf(out);
    }

    /** Prices, oldest first, as n candles: each opens where the one before it closed */
    static List<Candle> candles(List<Double> prices, int n) {
        List<Candle> out = new ArrayList<>();
        int steps = prices.size() - 1;
        if (steps < 1) return out;
        int count = Math.min(n, steps);
        for (int c = 0; c < count; c++) {
            int from = c * steps / count, to = (c + 1) * steps / count;
            double hi = -Double.MAX_VALUE, lo = Double.MAX_VALUE;
            for (int i = from; i <= to; i++) {
                hi = Math.max(hi, prices.get(i));
                lo = Math.min(lo, prices.get(i));
            }
            out.add(new Candle(prices.get(from), prices.get(to), hi, lo));
        }
        return out;
    }

    /** The text of the piece: one code per cell, row by row from the top left; the newest candle is at the right */
    static String codes(List<Double> prices) {
        List<Candle> list = candles(prices, COLUMNS);
        int height = ROWS * STEPS;
        double hi = list.stream().mapToDouble(Candle::high).max().orElse(1), lo = list.stream().mapToDouble(Candle::low).min().orElse(0);
        String[][] cells = new String[ROWS][COLUMNS];
        for (int c = 0; c < COLUMNS; c++) {
            int at = c - (COLUMNS - list.size());
            Candle k = at < 0 ? null : list.get(at);
            char[] line = new char[height];
            java.util.Arrays.fill(line, '.');
            if (k != null) {
                fill(line, step(k.high(), hi, lo, height), step(k.low(), hi, lo, height), '|');
                fill(line, step(Math.max(k.open(), k.close()), hi, lo, height), step(Math.min(k.open(), k.close()), hi, lo, height), '#');
            }
            for (int r = 0; r < ROWS; r++) {
                int shape = SHAPES.indexOf(new String(line, r * STEPS, STEPS));
                cells[r][c] = code(k == null || k.close() >= k.open(), shape);
            }
        }
        StringBuilder sb = new StringBuilder(ROWS * COLUMNS * 2);
        for (String[] row : cells) for (String s : row) sb.append(s);
        return sb.toString();
    }

    static String code(boolean rose, int shape) {
        if (shape == 0) return "u0";
        return (char) ((rose ? 'u' : 'd') + shape / 36) + Integer.toString(shape % 36, 36);
    }

    private static int step(double price, double hi, double lo, int height) {
        return hi - lo < 1e-9 ? height / 2 : (int) Math.round((hi - price) / (hi - lo) * (height - 1));
    }

    private static void fill(char[] line, int from, int to, char c) {
        for (int i = from; i <= to; i++) line[i] = c;
    }
}
