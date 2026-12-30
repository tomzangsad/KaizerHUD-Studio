package kz.kaizermarket;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CandlesTest {

    private static List<Double> walk(long seed, int n) {
        Random r = new Random(seed);
        List<Double> out = new ArrayList<>();
        double v = 100;
        for (int i = 0; i < n; i++) out.add(v = Math.max(5, v + r.nextGaussian() * 3));
        return out;
    }

    /** every code the addon sends has a picture in the piece GUI Studio exports */
    @Test
    void everyCodeHasAPicture() throws Exception {
        String candles = piece("candles"), curve = piece("curve");
        for (long seed = 0; seed < 200; seed++) {
            List<Double> prices = walk(seed, 2 + (int) (seed * 7 % 720));
            check(candles, Candles.codes(prices), Candles.COLUMNS * Candles.ROWS);
            check(curve, Curve.codes(prices), Curve.COLUMNS);
        }
    }

    private static String piece(String name) throws Exception {
        try (InputStream in = CandlesTest.class.getResourceAsStream("/kzpieces/" + name + ".json")) {
            assertNotNull(in, "node tools/make-pieces.mjs");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void check(String piece, String codes, int cells) {
        assertEquals(cells * 2, codes.length());
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < codes.length(); i += 2) seen.add(codes.substring(i, i + 2));
        for (String code : seen) assertTrue(piece.contains("\"" + code + "\": \"iVBOR"), code);
    }

    @Test
    void theLineGoesFromTheLowestToTheHighestPrice() {
        String codes = Curve.codes(List.of(10.0, 20.0));
        assertEquals(Curve.code(true, 5), codes.substring(0, 2));
        assertEquals(Curve.code(true, 85), codes.substring(codes.length() - 2));
        assertEquals("", Curve.codes(List.of()));
        assertEquals(Curve.code(true, 45).repeat(Curve.COLUMNS), Curve.codes(List.of(7.0, 7.0)));
    }

    @Test
    void candlesFollowThePrices() {
        List<Candles.Candle> list = Candles.candles(List.of(10.0, 12.0, 9.0, 11.0, 8.0), 2);
        assertEquals(List.of(new Candles.Candle(10, 9, 12, 9), new Candles.Candle(9, 8, 11, 8)), list);
    }

    @Test
    void fewOrFlatPricesDoNotBreakIt() {
        assertEquals("u0".repeat(Candles.COLUMNS * Candles.ROWS), Candles.codes(List.of()));
        assertEquals("u0".repeat(Candles.COLUMNS * Candles.ROWS), Candles.codes(List.of(5.0)));
        assertNotEquals("u0".repeat(Candles.COLUMNS * Candles.ROWS), Candles.codes(List.of(5.0, 5.0)));
    }
}
