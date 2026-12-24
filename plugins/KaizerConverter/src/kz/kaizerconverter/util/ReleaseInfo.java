package kz.kaizerconverter.util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The plugin jars of the newest GitHub release. Only reads the list: nothing is downloaded or installed, and no
 * data about the server is sent. KaizerCore, KaizerConverter, KaizerProxy and KaizerExtension each have a copy of
 * this file (they share no library): keep them the same.
 */
public final class ReleaseInfo {

    public static final String PAGE = "https://github.com/tomzangsad/KaizerHUD-Studio/releases/latest";
    /** Hours between two checks */
    public static final long EVERY_HOURS = 6;

    private static final String API = "https://api.github.com/repos/tomzangsad/KaizerHUD-Studio/releases/latest";
    private static final Pattern JAR = Pattern.compile("\"name\"\\s*:\\s*\"(Kaizer[A-Za-z]+)-(\\d{1,6}(?:\\.\\d{1,6}){0,3})\\.jar\"");
    private static final Pattern VERSION = Pattern.compile("^(\\d{1,6}(?:\\.\\d{1,6}){0,3})(?:[^0-9.].*)?$");

    private ReleaseInfo() {}

    /** Plugin name -> newest version; empty when GitHub cannot be reached (the next check tries again) */
    public static Map<String, String> fetch(String userAgent) {
        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(API))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", userAgent)
                    .GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            return res.statusCode() == 200 ? parse(res.body()) : Map.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of();
        } catch (Exception e) {
            return Map.of();
        }
    }

    public static Map<String, String> parse(String json) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = JAR.matcher(json);
        while (m.find()) out.putIfAbsent(m.group(1), m.group(2));
        return out;
    }

    /** 1.2.10 is newer than 1.2.9; false when either one is missing or not a version */
    public static boolean newer(String latest, String mine) {
        if (latest == null || mine == null) return false;
        Matcher a = VERSION.matcher(latest), b = VERSION.matcher(mine);
        if (!a.matches() || !b.matches()) return false;
        String[] x = a.group(1).split("\\."), y = b.group(1).split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? Integer.parseInt(x[i]) : 0;
            int q = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }
}
