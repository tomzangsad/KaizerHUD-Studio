package kz.kaizerconverter.util;

import com.google.gson.JsonArray;

/**
 * Version of a converted Bedrock pack. The packs have the same UUID on every server and a Bedrock client keeps them by
 * UUID + version, so a counter per server would make it reuse another server's pack. The number is the minute the pack
 * was made, written as {@code [1, n / 1000, n % 1000]}.
 */
public final class PackVersion {
    private static final long START = 1_735_689_600_000L; // 2025-01-01 UTC

    private PackVersion() {}

    /** Newer than {@code existing}, and than what any other server made before this minute. */
    public static int next(int existing, long nowMillis) {
        return Math.max(existing + 1, (int) ((nowMillis - START) / 60_000L));
    }

    public static JsonArray json(int number) {
        int n = Math.max(1, number);
        JsonArray v = new JsonArray();
        v.add(1);
        v.add(n / 1000);
        v.add(n % 1000);
        return v;
    }

    /** The number in a manifest's version, 0 when it is not one of ours. */
    public static int read(JsonArray v) {
        if (v == null || v.size() < 3 || v.get(0).getAsInt() != 1) return 0;
        return v.get(1).getAsInt() * 1000 + v.get(2).getAsInt();
    }
}
