package kz.kaizerconverter.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

final class SupportBundleTest {

    private static final String LOG = """
            [12:00:00] [Server thread/INFO]: [KaizerConverter] ready in C:\\Users\\Somchai\\server\\plugins
            [12:00:01] [Server thread/INFO]: [Geyser-Spigot] Steve_99 (logged in as: Steve_99) has connected to the Java server
            [12:00:02] [Async Chat Thread - #1/INFO]: [Not Secure] <Steve_99> my Geyser password is hunter2
            [12:00:03] [Server thread/INFO]: [Essentials] nothing to see
            [12:00:03] [Server thread/INFO]: .Alex77 joined the game
            [12:00:03] [Server thread/INFO]: Mia_x[/203.0.113.9:51000] logged in with entity id 9
            [12:00:03] [Server thread/INFO]: [KaizerCore] [Debug] SET_SLOT -> .Alex77 and mia_x
            [12:00:03] [Server thread/WARN]: **** SERVER IS RUNNING IN OFFLINE/INSECURE MODE!
            [12:00:04] [Server thread/ERROR]: [KaizerConverter] Conversion failed (Items, my:sword)
            java.lang.IllegalStateException: Not a JSON Array: 7
            \tat com.google.gson.JsonElement.getAsJsonArray(JsonElement.java:100)
            [12:00:05] [Server thread/INFO]: [Other] line after the trace
            [12:00:05] [Server thread/WARN]: [Pets] no file C:\\KaizerMC\\plugins\\pet1.yml
            [12:00:05] [Server thread/WARN]: \tat org.other.Pets.load(Pets.java:3)
            [12:00:05] [Server thread/WARN]: [Pets] no file C:\\KaizerMC\\plugins\\pet2.yml
            [12:00:05] [Server thread/ERROR]: Could not pass event X to Shop
            java.lang.NullPointerException
            \tat kz.kaizercore.BedrockHex.text(BedrockHex.java:200)
            [12:00:06] [Server thread/INFO]: [Geyser-Spigot] Started Geyser on 203.0.113.7:19132 for steve_99, see https://example.com/x?token=1
            """;

    @Test
    void holdsWhatIsNeededAndNothingPrivate(@TempDir Path temp) throws Exception {
        Path data = Files.createDirectories(temp.resolve("KaizerConverter")), log = temp.resolve("latest.log");
        Files.writeString(log, LOG);
        try (var gz = new java.util.zip.GZIPOutputStream(Files.newOutputStream(temp.resolve("2026-12-25-1.log.gz")))) {
            gz.write("[11:00:00] [Server thread/INFO]: [KaizerConverter] Done before the restart\n".getBytes(StandardCharsets.UTF_8));
        }
        ReportWriter report = new ReportWriter("KaizerConverter v1 Run Report");
        report.stage("Items");
        report.item("my:sword");
        report.abort(new NullPointerException());
        report.detail("Items", "my:sword on minecraft:paper -> 2D");
        report.detail("Items", "parchment_v4_anvil_repair_preview_x aB3aB3aB3aB3aB3aB3aB3aB3aB3aB3aB3 0123456789abcdef0123456789abcdef");
        report.writeTo(data.resolve("report.txt"), data.resolve("reports"), 5);
        String config = "extra-packs:\n- D:\\Users\\Somchai\\packs\nwebhook-url: abc\nlive:\n  secret: 'k3y'\n  id: 0f8fad5b-d9cb-469f-a165-70867728950e\nicon-size: 128\n";
        Path zip = SupportBundle.create(data, log, Map.of("config/KaizerConverter.yml", config, "server.txt", "KaizerCore 1.1.9, zAuctionHouse 4.0.1.6\nmail a.b@example.org\n"),
                List.of(data, temp.resolve("nowhere")), List.of("Steve_99"));

        StringBuilder all = new StringBuilder();
        try (ZipFile z = new ZipFile(zip.toFile())) {
            List<String> names = z.stream().map(e -> e.getName()).sorted().toList();
            assertTrue(names.containsAll(List.of("README.txt", "report.txt", "files.txt", "log.txt", "server.txt", "config/KaizerConverter.yml")), names.toString());
            assertEquals(1, names.stream().filter(n -> n.startsWith("reports/report-")).count());
            for (String n : names) all.append(new String(z.getInputStream(z.getEntry(n)).readAllBytes(), StandardCharsets.UTF_8));
        }
        String s = all.toString();
        for (String secret : List.of("Somchai", "teve_99", "hunter2", "203.0.113.7", "example", "k3y", "abc", "0f8fad5b", "nothing to see", "Alex77", "ia_x", "INSECURE", "line after", "org.other", "aB3aB3", "0123456789abcdef"))
            assertFalse(s.contains(secret), secret + " in:\n" + s);
        for (String need : List.of("Conversion failed (Items, my:sword)", "\tat com.google.gson", "Conversion stopped (Items, my:sword): NullPointerException", "STOPPED at Items, my:sword",
                "KaizerCore 1.1.9, zAuctionHouse 4.0.1.6", "[Items: 2]", "parchment_v4_anvil_repair_preview_x", "my:sword on minecraft:paper", "Done before the restart",
                "2x [Server thread/WARN]: [Pets] no file", "kz.kaizercore.BedrockHex.text", "icon-size: 128", "report.txt ", "(not there)")) assertTrue(s.contains(need), need + " not in:\n" + s);
    }

    @Test
    void keepsTheNewestAndOnlyItsOwnFiles(@TempDir Path temp) throws Exception {
        for (int i = 1; i <= 7; i++) Files.writeString(temp.resolve("report-2026010" + i + "-120000.txt"), "x");
        Files.writeString(temp.resolve("report-mine.txt"), "x");
        ReportWriter.prune(temp, "report-", ".txt", 5);
        try (Stream<Path> s = Files.list(temp)) {
            assertEquals(List.of("report-20260103-120000.txt", "report-20260104-120000.txt", "report-20260105-120000.txt", "report-20260106-120000.txt", "report-20260107-120000.txt", "report-mine.txt"),
                    s.map(p -> p.getFileName().toString()).sorted().toList());
        }
    }

    @Test
    void readsOnlyTheEndOfALongLog(@TempDir Path temp) throws Exception {
        Path log = temp.resolve("latest.log");
        String line = "[12:00:00] [Server thread/WARN]: [KaizerCore] line %07d\n";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 120_000; i++) sb.append(line.formatted(i));
        Files.writeString(log, sb);
        Map<String, String> out = new java.util.LinkedHashMap<>();
        SupportBundle.logs(log, out, new java.util.HashSet<>());
        assertEquals(1501, out.get("log.txt").lines().count(), "with the name of the log");
        assertTrue(out.get("log.txt").endsWith("0119999\n"));
        SupportBundle.logs(temp.resolve("no.log"), out, new java.util.HashSet<>());
        assertEquals("nothing from Kaizer plugins or Geyser\n", out.get("log.txt"));
    }
}
