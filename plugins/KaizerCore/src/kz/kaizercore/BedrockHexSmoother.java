package kz.kaizercore;

import kz.kaizercore.BedrockHexEngine.ColorEntry;
import kz.kaizercore.BedrockHexEngine.MatchResult;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chooses the colours of a whole line together. Bedrock only has a fixed set of shades, so taking the nearest one
 * for every letter on its own makes a gradient stand still for a few letters and then jump. Here a shade also costs
 * something when it is off in another direction than its neighbour, so the steps between letters stay even.
 */
final class BedrockHexSmoother {

    /** How much an uneven step counts compared with a wrong colour */
    private static final double STEP_WEIGHT = 2.0;
    /** Neighbours whose own colours are further apart than this (OKLab) hardly need an even step */
    private static final double STEP_RANGE = 0.05;
    private static final int CACHE_LIMIT = 2048;

    private final BedrockHexEngine engine;
    private final Map<String, MatchResult[]> cache = new ConcurrentHashMap<>();
    private volatile Object cachedFor;

    BedrockHexSmoother(BedrockHexEngine engine) {
        this.engine = engine;
    }

    /**
     * @param chars      the letters of one line
     * @param rgb        wanted colour per letter, -1 = not ours (named colour, icon)
     * @param skip       letters that show no colour (spaces)
     * @param glyphs     false = client font with the plain colour codes only
     * @param switchCost cost of one colour code; raise it to make the line shorter
     * @return a match per letter, null where {@code rgb} is -1 or the letter is skipped
     */
    MatchResult[] plan(char[] chars, int[] rgb, boolean[] skip, boolean glyphs, double switchCost) {
        int n = chars.length;
        boolean even = true;
        int first = -1;
        for (int i = 0; i < n; i++) {
            if (skip[i] || rgb[i] < 0) continue;
            if (first < 0) first = rgb[i];
            else if (rgb[i] != first) { even = false; break; }
        }
        MatchResult[] out = new MatchResult[n];
        if (first < 0) return out;
        if (even && switchCost <= 0) {
            for (int i = 0; i < n; i++) {
                if (!skip[i] && rgb[i] >= 0) out[i] = engine.match(rgb[i], chars[i], glyphs);
            }
            return out;
        }

        Object version = engine.paletteVersion();
        if (cachedFor != version) {
            cache.clear();
            cachedFor = version;
        }
        StringBuilder kb = new StringBuilder(n * 3 + 24);
        kb.append(glyphs).append(switchCost).append('|');
        for (int i = 0; i < n; i++) {
            int c = skip[i] ? -2 : rgb[i];
            kb.append(chars[i]).append((char) (c >> 12)).append((char) (c & 0xFFF));
        }
        String key = kb.toString();
        MatchResult[] known = cache.get(key);
        if (known != null) return known;

        solve(chars, rgb, skip, glyphs, switchCost, out);
        if (cache.size() >= CACHE_LIMIT) cache.clear();
        cache.put(key, out);
        return out;
    }

    /** Cheapest path through the candidates of every letter. */
    private void solve(char[] chars, int[] rgb, boolean[] skip, boolean glyphs, double switchCost, MatchResult[] out) {
        int n = chars.length;
        double wL = engine.luminanceWeight();
        ColorEntry[][] cand = new ColorEntry[n][];
        int[][] from = new int[n][];
        double[] cost = null;
        double[][] off = null;
        double[] want = null;
        int prev = -1;

        for (int i = 0; i < n; i++) {
            if (skip[i]) continue;
            if (rgb[i] < 0) {
                want = null; // a word in another colour ends the gradient
                continue;
            }
            ColorEntry[] list = engine.candidates(rgb[i], chars[i], glyphs);
            double[] lab = BedrockHexEngine.rgbToLab(rgb[i] >> 16 & 0xFF, rgb[i] >> 8 & 0xFF, rgb[i] & 0xFF);
            double[] target = {lab[0] * wL, lab[1], lab[2]};
            double[] now = new double[list.length];
            double[][] offNow = new double[list.length][];
            int[] back = new int[list.length];
            double step = 0;
            if (want != null) {
                double far = sq(target[0] - want[0]) + sq(target[1] - want[1]) + sq(target[2] - want[2]);
                step = STEP_WEIGHT / (1 + far / (STEP_RANGE * STEP_RANGE));
            }
            for (int k = 0; k < list.length; k++) {
                ColorEntry e = list[k];
                double[] o = {e.l() * wL - target[0], e.a() - target[1], e.b() - target[2]};
                offNow[k] = o;
                double own = sq(o[0]) + sq(o[1]) + sq(o[2]);
                double best = 0;
                if (cost != null) {
                    best = Double.MAX_VALUE;
                    ColorEntry[] before = cand[prev];
                    for (int j = 0; j < before.length; j++) {
                        double c = cost[j];
                        if (c >= best) continue;
                        if (step > 0) c += step * (sq(o[0] - off[j][0]) + sq(o[1] - off[j][1]) + sq(o[2] - off[j][2]));
                        if (before[j].tint() != e.tint()) c += switchCost;
                        if (c < best) {
                            best = c;
                            back[k] = j;
                        }
                    }
                }
                now[k] = own + best;
            }
            cand[i] = list;
            from[i] = back;
            cost = now;
            off = offNow;
            want = target;
            prev = i;
        }

        int at = 0;
        for (int k = 1; k < cost.length; k++) if (cost[k] < cost[at]) at = k;
        for (int i = prev; i >= 0; i--) {
            if (cand[i] == null) continue;
            ColorEntry e = cand[i][at];
            out[i] = new MatchResult(e.baseIndex(), e.tint());
            at = from[i][at];
        }
    }

    private static double sq(double v) { return v * v; }
}
