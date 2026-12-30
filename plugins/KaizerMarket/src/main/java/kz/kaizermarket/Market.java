package kz.kaizermarket;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The prices. Nothing of Minecraft in here, so it can be tested on its own.
 *
 * <p>Every good has a <b>pressure</b>: units bought minus units sold, fading away with time. Its price is
 * {@code base * 2 ^ (pressure / depth)}: {@code depth} units bought in a row double it, the same number sold halve it.
 * An order pays the sum along that curve, unit by unit, so splitting it up changes nothing and buying to sell again
 * always loses the spread.</p>
 */
final class Market {

    private static final double LN2 = Math.log(2);
    static final long MINUTE = 60_000L, HOUR = 60 * MINUTE;
    /** How often {@link #tick} is meant to run */
    static final long TICK = 20_000L;

    /** Range of the chart: how often a price is kept, and how many */
    enum Range {
        HOUR_1("1h", TICK, 180), DAY("24h", 2 * MINUTE, 720), WEEK("7d", 15 * MINUTE, 672);

        final String id;
        final long step;
        final int keep;

        Range(String id, long step, int keep) { this.id = id; this.step = step; this.keep = keep; }

        static Range of(String id) {
            for (Range r : values()) if (r.id.equalsIgnoreCase(id)) return r;
            return DAY;
        }
    }

    static final class Good {
        final String id, name, item, group;
        final double base, min, max, depth;

        double pressure;
        /** the market's own mood: a small wave around 0 so a quiet server's prices are not a flat line */
        double mood;
        final Map<Range, Deque<Double>> history = new LinkedHashMap<>();
        final long[] lastKept = new long[Range.values().length];
        /** units bought and sold per hour of the last day */
        final long[] bought = new long[24], sold = new long[24];
        long hour;

        Good(String id, String name, String item, String group, double base, double min, double max, double depth) {
            if (!(base > 0) || !(min > 0) || !(max >= base) || !(min <= base) || !(depth > 0)) throw new IllegalArgumentException(id + ": needs 0 < min <= base <= max and depth > 0");
            this.id = id;
            this.name = name;
            this.item = item;
            this.group = group;
            this.base = base;
            this.min = min;
            this.max = max;
            this.depth = depth;
            for (Range r : Range.values()) history.put(r, new ArrayDeque<>());
        }

        private double lowest() { return depth * Math.log(min / base) / LN2; }
        private double highest() { return depth * Math.log(max / base) / LN2; }
        /** where on the curve the price is: pressure and mood together, inside min and max */
        private double at() { return Math.max(lowest(), Math.min(highest(), pressure + mood)); }

        double price() { return base * Math.exp(at() * LN2 / depth); }

        /** money for n units from the current place on the curve, upwards (n > 0) or downwards (n < 0) */
        double along(double n) {
            double from = at(), to = from + n, lo = lowest(), hi = highest();
            if (n >= 0) {
                double inside = Math.max(0, Math.min(to, hi) - from), over = n - inside;
                return area(from, from + inside) + over * max;
            }
            double inside = Math.max(0, from - Math.max(to, lo)), under = -n - inside;
            return area(from - inside, from) + under * min;
        }

        private double area(double a, double b) {
            double k = LN2 / depth;
            return base / k * (Math.exp(b * k) - Math.exp(a * k));
        }

        private void push(double n) {
            // never further than the ends of the curve: what lies beyond would only have to be worn off again
            pressure = Math.max(lowest() - mood, Math.min(highest() - mood, pressure + n));
        }

        long volume() {
            long v = 0;
            for (int i = 0; i < 24; i++) v += bought[i] + sold[i];
            return v;
        }

        long bought() { long v = 0; for (long b : bought) v += b; return v; }
        long sold() { long v = 0; for (long s : sold) v += s; return v; }

        private void count(long now, long b, long s) {
            roll(now);
            int i = (int) Math.floorMod(hour, 24);
            bought[i] += b;
            sold[i] += s;
        }

        private void roll(long now) {
            long h = now / HOUR;
            if (hour == 0 || h - hour >= 24 || h < hour) { java.util.Arrays.fill(bought, 0); java.util.Arrays.fill(sold, 0); }
            else for (long x = hour + 1; x <= h; x++) { bought[(int) Math.floorMod(x, 24)] = 0; sold[(int) Math.floorMod(x, 24)] = 0; }
            hour = h;
        }
    }

    /** Settings that hold for every good */
    record Rules(double spread, double halfLifeHours, double mood, int maxOrder) {
        Rules {
            spread = Math.max(0.01, Math.min(0.9, spread));
            halfLifeHours = Math.max(0.1, halfLifeHours);
            // the wave must stay smaller than the spread, or waiting for it would be free money
            mood = Math.max(0, Math.min(mood, spread * 0.4));
            maxOrder = Math.max(1, maxOrder);
        }
    }

    private final Map<String, Good> goods = new LinkedHashMap<>();
    private final Random random;
    private Rules rules;
    private long last;

    Market(Rules rules, long now, Random random) {
        this.rules = rules;
        this.last = now;
        this.random = random;
    }

    synchronized void rules(Rules r) { rules = r; }
    synchronized Rules rules() { return rules; }
    synchronized void add(Good g) { goods.put(g.id, g); }
    synchronized Good good(String id) { return id == null ? null : goods.get(id); }
    synchronized List<Good> all() { return new ArrayList<>(goods.values()); }
    synchronized long last() { return last; }

    /** What n units cost, rounded up to a cent */
    synchronized double cost(Good g, int n) { return n < 1 ? 0 : up(g.along(n)); }

    /** What n units bring, after the spread, rounded down to a cent */
    synchronized double gain(Good g, int n) { return n < 1 ? 0 : down(g.along(-n) * (1 - rules.spread())); }

    synchronized double buyPrice(Good g) { return up(g.price()); }
    synchronized double sellPrice(Good g) { return down(g.price() * (1 - rules.spread())); }

    /** The deal is done: the price moves */
    synchronized void bought(Good g, int n, long now) { g.push(n); g.count(now, n, 0); }
    synchronized void sold(Good g, int n, long now) { g.push(-n); g.count(now, 0, n); }

    /** Every {@link #TICK}, and once after a restart: pressure fades, the mood walks, prices are kept for the chart */
    synchronized void tick(long now) {
        double hours = Math.max(0, now - last) / (double) HOUR;
        last = now;
        double left = Math.pow(0.5, hours / rules.halfLifeHours());
        double minutes = Math.min(1, hours * 60);   // the mood walks as far in a minute however often this runs
        for (Good g : goods.values()) {
            g.pressure *= left;
            // mood is kept in units of pressure; rules.mood is the share of the price it may move
            double most = g.depth * Math.log(1 + rules.mood()) / LN2;
            g.mood = most <= 0 ? 0 : Math.max(-most, Math.min(most, g.mood * Math.pow(0.97, minutes) + random.nextGaussian() * most * 0.12 * Math.sqrt(minutes)));
            g.roll(now);
            keep(g, now);
        }
    }

    private static void keep(Good g, long now) {
        for (Range r : Range.values()) {
            long slot = now / r.step;
            if (slot == g.lastKept[r.ordinal()]) continue;
            g.lastKept[r.ordinal()] = slot;
            Deque<Double> d = g.history.get(r);
            d.addLast(round(g.price()));
            while (d.size() > r.keep) d.removeFirst();
        }
    }

    /** Prices of a range, oldest first, the current one last */
    synchronized List<Double> history(Good g, Range r) {
        List<Double> out = new ArrayList<>(g.history.get(r));
        out.add(round(g.price()));
        return out;
    }

    /** Change over the range as a share: 0.042 = +4.2 % */
    synchronized double change(Good g, Range r) {
        Collection<Double> h = g.history.get(r);
        if (h.isEmpty()) return 0;
        double first = h.iterator().next();
        return first <= 0 ? 0 : g.price() / first - 1;
    }

    static double up(double v) { return Math.ceil(v * 100 - 1e-6) / 100; }
    static double down(double v) { return Math.floor(v * 100 + 1e-6) / 100; }
    static double round(double v) { return Math.round(v * 100) / 100.0; }
}
