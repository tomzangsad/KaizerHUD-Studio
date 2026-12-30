package kz.kaizercore;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;

import java.util.ArrayList;
import java.util.List;

/**
 * The Chart element: a list of numbers ("12;12.5;13", oldest first) as columns.
 * <pre>
 *   Bedrock  "kzc1|" + one code per column: a (rising) or b (falling) + the height 00..48; the form shows picture "a07"
 *   Java     font &lt;ns&gt;:kz_chart, U+E000 + height (area) or U+E080 + height (bars), 48 px high, every column 4 px wide
 * </pre>
 * Written by GUI Studio's gs_chart.js, which does the same sums for the canvas: change both.
 */
final class ChartData {

    private ChartData() {}

    static final int LEVELS = 48;
    static final String HEAD = "kzc1|";
    /** Width of one column and height of the picture in the Java font */
    static final int COLUMN_PX = 4, HEIGHT_PX = LEVELS;

    record Column(boolean up, int level) {}

    static List<Double> numbers(String text) {
        List<Double> out = new ArrayList<>();
        if (text == null) return out;
        for (String s : text.split("[;|\\s]+")) {
            if (s.isEmpty()) continue;
            try {
                double v = Double.parseDouble(s.replace(",", ""));
                if (Double.isFinite(v)) out.add(v);
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    static List<Column> columns(List<Double> values, int n) {
        List<Column> out = new ArrayList<>(n);
        if (values.isEmpty() || n < 1) return out;
        double[] v = new double[n];
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            v[i] = values.get(values.size() == 1 ? 0 : (int) Math.round(i * (values.size() - 1) / (double) Math.max(1, n - 1)));
            lo = Math.min(lo, v[i]);
            hi = Math.max(hi, v[i]);
        }
        double span = hi - lo;
        boolean up = true;
        for (int i = 1; i < n; i++) {
            if (v[i] != v[0]) { up = v[i] > v[0]; break; }
        }
        for (int i = 0; i < n; i++) {
            if (i > 0 && v[i] != v[i - 1]) up = v[i] > v[i - 1];
            // the lowest value still shows a little column, the highest leaves some air
            out.add(new Column(up, span <= 0 ? LEVELS / 2 : (int) Math.max(1, Math.round((0.08 + 0.86 * (v[i] - lo) / span) * LEVELS))));
        }
        return out;
    }

    /** What the Bedrock form gets; no numbers = every column empty */
    static String bedrock(String text, int n) {
        StringBuilder sb = new StringBuilder(HEAD);
        List<Column> cols = columns(numbers(text), n);
        for (int i = 0; i < n; i++) {
            Column c = i < cols.size() ? cols.get(i) : new Column(true, 0);
            sb.append(c.up() ? 'a' : 'b').append(c.level() < 10 ? "0" : "").append(c.level());
        }
        return sb.toString();
    }

    static Component java(String text, int n, boolean bars, String up, String down, Key font) {
        TextComponent.Builder all = Component.text().font(font);
        TextColor cu = color(up, 0x3FAE5A), cd = color(down, 0xD84A4A);
        StringBuilder run = new StringBuilder();
        Boolean dir = null;
        for (Column c : columns(numbers(text), n)) {
            if (dir != null && dir != c.up()) {
                all.append(Component.text(run.toString(), dir ? cu : cd));
                run.setLength(0);
            }
            dir = c.up();
            // a picture's own width + 1: the area's 4 px need 1 px back, a bar (3 px) is 4 already
            run.append((char) (0xE000 + (bars ? 0x80 : 0) + c.level()));
            if (!bars) run.append('\uE100');
        }
        if (dir != null) all.append(Component.text(run.toString(), dir ? cu : cd));
        return all.build();
    }

    private static TextColor color(String hex, int def) {
        TextColor c = hex == null ? null : TextColor.fromHexString(hex.trim());
        return c == null ? TextColor.color(def) : c;
    }
}
