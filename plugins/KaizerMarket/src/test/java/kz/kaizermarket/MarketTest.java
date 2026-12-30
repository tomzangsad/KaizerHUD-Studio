package kz.kaizermarket;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MarketTest {

    private static final long T0 = 1_800_000_000_000L;

    private static Market market(double spread, double mood) {
        return new Market(new Market.Rules(spread, 12, mood, 2304), T0, new Random(1));
    }

    private static Market.Good diamond() { return new Market.Good("diamond", "Diamond", "minecraft:diamond", "ores", 100, 25, 400, 640); }

    @Test
    void buyingRaisesAndSellingLowersThePrice() {
        Market m = market(0.08, 0);
        Market.Good g = diamond();
        m.add(g);
        assertEquals(100, g.price(), 1e-9);
        m.bought(g, 640, T0);
        assertEquals(200, g.price(), 1e-6);
        m.sold(g, 1280, T0);
        assertEquals(50, g.price(), 1e-6);
    }

    @Test
    void oneBigOrderCostsAsMuchAsManySmallOnes() {
        Market a = market(0.08, 0), b = market(0.08, 0);
        Market.Good ga = diamond(), gb = diamond();
        a.add(ga);
        b.add(gb);
        double big = a.cost(ga, 640), small = 0;
        for (int i = 0; i < 640; i++) { small += b.cost(gb, 1); b.bought(gb, 1, T0); }
        assertTrue(small >= big - 1e-6, small + " < " + big);
        assertEquals(big, small, 640 * 0.01 + 1e-6);   // only the rounding up to a cent, in the market's favour
    }

    /** no order of buying and selling without waiting may leave a player with more money */
    @Test
    void nobodyMakesMoneyByTurningGoodsAround() {
        for (long seed = 0; seed < 400; seed++) {
            Random r = new Random(seed);
            Market m = market(0.01 + r.nextDouble() * 0.2, r.nextDouble() * 0.05);
            Market.Good g = diamond();
            m.add(g);
            if (r.nextBoolean()) m.bought(g, r.nextInt(3000), T0); else m.sold(g, r.nextInt(3000), T0);
            m.tick(T0);
            double money = 0;
            int have = 0;
            for (int i = 0; i < 60; i++) {
                int n = 1 + r.nextInt(2000);
                if (have == 0 || r.nextBoolean()) { money -= m.cost(g, n); m.bought(g, n, T0); have += n; }
                else { n = Math.min(n, have); money += m.gain(g, n); m.sold(g, n, T0); have -= n; }
            }
            money += m.gain(g, have);
            assertTrue(money < 0, "seed " + seed + " made " + money);
        }
    }

    /** sell first (own stock), buy the same number back: never cheaper than what was paid out */
    @Test
    void nobodyMakesMoneyBySellingFirst() {
        for (int n : new int[]{1, 7, 64, 640, 2304, 9000}) {
            for (int start : new int[]{-5000, -900, 0, 900, 5000}) {
                Market m = market(0.01, 0);
                Market.Good g = diamond();
                m.add(g);
                if (start >= 0) m.bought(g, start, T0); else m.sold(g, -start, T0);
                double got = m.gain(g, n);
                m.sold(g, n, T0);
                assertTrue(m.cost(g, n) >= got, "n " + n + " start " + start);
            }
        }
    }

    @Test
    void thePriceStaysInsideItsLimits() {
        Market m = market(0.08, 0.03);
        Market.Good g = diamond();
        m.add(g);
        m.bought(g, 1_000_000, T0);
        assertEquals(400, g.price(), 1e-6);
        assertEquals(400 * 10, m.cost(g, 10), 0.011);
        m.sold(g, 2_000_000, T0);
        assertEquals(25, g.price(), 1e-6);
        for (int i = 1; i < 500; i++) { m.tick(T0 + i * Market.MINUTE); assertTrue(g.price() >= 25 && g.price() <= 400); }
    }

    @Test
    void theQuietMarketGoesBackToItsBasePrice() {
        Market m = market(0.08, 0);
        Market.Good g = diamond();
        m.add(g);
        m.bought(g, 640, T0);
        m.tick(T0 + 12 * Market.HOUR);
        assertEquals(100 * Math.sqrt(2), g.price(), 1e-6);   // half the pressure after the half-life
        m.tick(T0 + 240 * Market.HOUR);
        assertEquals(100, g.price(), 0.01);
    }

    /** the small wave of a quiet market is never worth waiting for */
    @Test
    void theMoodIsSmallerThanTheSpread() {
        Market m = market(0.08, 0.5);   // asked for 50 %, kept under the spread
        Market.Good g = diamond();
        m.add(g);
        double lowestBuy = 1e9, highestSell = 0;
        for (int i = 1; i < 20000; i++) { m.tick(T0 + i * Market.MINUTE); lowestBuy = Math.min(lowestBuy, m.buyPrice(g)); highestSell = Math.max(highestSell, m.sellPrice(g)); }
        assertTrue(highestSell < lowestBuy, highestSell + " >= " + lowestBuy);
        assertNotEquals(100.0, g.price());
    }

    @Test
    void theHistoryKeepsWhatItShouldAndNoMore() {
        Market m = market(0.08, 0.03);
        Market.Good g = diamond();
        m.add(g);
        for (int i = 0; i < 60 * 24 * 9; i++) m.tick(T0 + i * Market.MINUTE);
        assertEquals(180 + 1, m.history(g, Market.Range.HOUR_1).size());
        assertEquals(720 + 1, m.history(g, Market.Range.DAY).size());
        assertEquals(672 + 1, m.history(g, Market.Range.WEEK).size());
    }

    @Test
    void theVolumeIsTheLastDay() {
        Market m = market(0.08, 0);
        Market.Good g = diamond();
        m.add(g);
        m.bought(g, 10, T0);
        m.sold(g, 4, T0 + 5 * Market.HOUR);
        assertEquals(14, g.volume());
        m.tick(T0 + 24 * Market.HOUR);
        assertEquals(4, g.volume());
        m.tick(T0 + 80 * Market.HOUR);
        assertEquals(0, g.volume());
    }

    @Test
    void badGoodsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Market.Good("x", "X", "x", "", 0, 1, 2, 64));
        assertThrows(IllegalArgumentException.class, () -> new Market.Good("x", "X", "x", "", 10, 20, 30, 64));
        assertThrows(IllegalArgumentException.class, () -> new Market.Good("x", "X", "x", "", 10, 5, 8, 64));
        assertThrows(IllegalArgumentException.class, () -> new Market.Good("x", "X", "x", "", 10, 5, 20, Double.NaN));
    }
}
