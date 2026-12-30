package kz.kaizermarket;

import java.util.List;

/**
 * The fine line chart: an add-on piece (kzpieces/curve.json) of one row, a tall thin picture per column. A code is a letter
 * and a digit: "a".."c" rose, "k".."m" fell, together with the digit (base 36) the height 0..{@link #LEVELS}.
 */
final class Curve {

    private Curve() {}

    static final int COLUMNS = 92, LEVELS = 90;

    static String codes(List<Double> prices) {
        if (prices.isEmpty()) return "";
        double lo = prices.stream().mapToDouble(d -> d).min().orElse(0), span = prices.stream().mapToDouble(d -> d).max().orElse(0) - lo;
        StringBuilder sb = new StringBuilder(COLUMNS * 2);
        double before = at(prices, 0);
        boolean rose = true;
        for (int i = 1; i < COLUMNS; i++) {
            if (at(prices, i) != before) { rose = at(prices, i) > before; break; }
        }
        for (int i = 0; i < COLUMNS; i++) {
            double v = at(prices, i);
            if (v != before) rose = v > before;
            before = v;
            // the lowest price still shows, the highest leaves some air
            sb.append(code(rose, span < 1e-9 ? LEVELS / 2 : (int) Math.round((0.06 + 0.88 * (v - lo) / span) * LEVELS)));
        }
        return sb.toString();
    }

    static String code(boolean rose, int level) { return (char) ((rose ? 'a' : 'k') + level / 36) + Integer.toString(level % 36, 36); }

    /** Price at a column; between two kept prices it lies on the way from one to the other */
    private static double at(List<Double> prices, int column) {
        double x = column * (prices.size() - 1) / (double) (COLUMNS - 1);
        int i = (int) Math.min(prices.size() - 1, Math.floor(x)), j = Math.min(prices.size() - 1, i + 1);
        return prices.get(i) + (prices.get(j) - prices.get(i)) * (x - i);
    }
}
