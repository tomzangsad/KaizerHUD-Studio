package kz.kaizerconverter.util;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * {@code /kconvert support}: one small .zip to send when a conversion goes wrong. It stays on the server until the
 * owner sends it. It holds text only: many packs are bought, so no picture, model or pack goes in, and addresses,
 * passwords, player names and chat are taken out.
 */
public final class SupportBundle {

    private static final int LOG_BYTES = 4 * 1024 * 1024, LOG_ENTRIES = 1500, TRACE_LINES = 40, OTHERS = 150, OLD_LOGS = 2, KEEP = 3;
    private static final String README = """
            KaizerConverter support file

            note.txt               what you wrote after /kconvert support
            report.txt, reports/   what the last conversions did
            details.txt            every item, menu and icon with what became of it (names only)
            server.txt             versions of the server and its plugins
            config/                settings of KaizerConverter, and the Bedrock part of KaizerCore's
            files.txt              names, sizes and dates of the converted packs and mappings
            log.txt                what Kaizer plugins and Geyser wrote, also before the last restarts
            other-errors.txt       warnings and errors of other plugins, each kind once

            Something looks wrong in the game? Send with this file:
              1. a screenshot from Bedrock, and one from Java of the same thing
              2. its name: the item id, the menu's command, or the icon
              3. phone, console or PC, and the Minecraft version

            There are no pictures, models or packs in here. Addresses, links, passwords, player names and chat were
            taken out automatically. Have a look yourself before you send it.
            """;

    /** {@code [12:00:00] [Server thread/INFO]: } */
    private static final Pattern ENTRY = Pattern.compile("^\\[\\d[^]]*] \\[[^]]*]: ");
    private static final Pattern TRACE = Pattern.compile("^(?:\\s+at |\\s*Caused by: |\\s*Suppressed: |\\s*\\.\\.\\. \\d+ more)");
    /** Written by us or Geyser, or with our code in the stack trace. A server folder called Kaizer does not count. */
    private static final Pattern OURS = Pattern.compile("]: \\[(?:Kaizer\\w*|Geyser[\\w-]*)]|\\bkz\\.kaizer|\\[kaizerextension]|\\[KaizerExtension");
    private static final Pattern PROBLEM = Pattern.compile("^\\[[^]]*] \\[[^]]*/(?:WARN|ERROR|FATAL)]");
    /** Who came, went or said something */
    private static final Pattern PEOPLE = Pattern.compile("(?i)logged in|logged out|connected|joined|left the game|lost connection|issued server command|\\[Not Secure]|UUID of player|Async Chat Thread");

    /** The names in such lines, so that they can be taken out of the others */
    private static final Pattern NAMES = Pattern.compile("]: (\\S{3,20}?)(?: joined the game| left the game| \\(logged in as| issued server command|\\[/| lost connection)|UUID of player (\\S{3,20}) is|Floodgate player logged in as (\\S{3,20}) ");
    /** Says how well the server is protected, and nothing about converting */
    private static final Pattern PROTECTION = Pattern.compile("INSECURE MODE|no attempt to authenticate|possible to play without internet|\"online-mode\"");

    private static final Map<Pattern, String> SECRETS = new LinkedHashMap<>();
    static {
        SECRETS.put(Pattern.compile("(?im)([\\w.-]*(?:password|passwd|secret|token|api[-_]?key|private[-_]?key|webhook|license)[\\w.-]*[\"']?\\s*[:=]\\s*)\\S.*$"), "$1<removed>");
        SECRETS.put(Pattern.compile("(?i)\\b[a-z][a-z0-9+.-]*://[^\\s\"'<>|]+"), "<link>");
        SECRETS.put(Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+"), "<mail>");
        SECRETS.put(Pattern.compile("(?i)([a-z]:[\\\\/]+Users[\\\\/]+|/home/|/Users/)[^\\\\/\\s\"']+"), "$1<user>");
        SECRETS.put(Pattern.compile("(?i)\\b[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\\b"), "<uuid>");
        SECRETS.put(Pattern.compile("(?<![\\w.-])(?:\\d{2,3}(?:\\.\\d{1,3}){3}|\\d(?:\\.\\d{1,3}){3}(?=:\\d))(?![\\w.-])"), "<ip>");
        SECRETS.put(Pattern.compile("(?i)(?<![\\w:])(?:[0-9a-f]{1,4}:){4,7}[0-9a-f]{1,4}(?![\\w:])"), "<ip>");
        SECRETS.put(Pattern.compile("(?<![\\w/.-])(?:[0-9a-fA-F]{32,}|(?=[\\w-]*\\d)(?=[\\w-]*[a-z])(?=[\\w-]*[A-Z])[\\w-]{32,})(?![\\w/.-])"), "<removed>");
    }

    private SupportBundle() {}

    /** {@code texts}: name in the zip -> text; {@code folders}: listed in files.txt; {@code players}: names to take out. */
    public static Path create(Path dataDir, Path serverLog, Map<String, String> texts, List<Path> folders, Collection<String> players) throws IOException {
        Path dir = Files.createDirectories(dataDir.resolve("support"));
        Path zip = dir.resolve("kaizer-support-" + ReportWriter.STAMP.format(Instant.now()) + ".zip");
        Map<String, String> all = new LinkedHashMap<>(texts);
        read(dataDir.resolve("report.txt"), "report.txt", all);
        read(dataDir.resolve("details.txt"), "details.txt", all);
        if (Files.isDirectory(dataDir.resolve("reports"))) {
            try (Stream<Path> s = Files.list(dataDir.resolve("reports"))) {
                for (Path p : s.sorted().toList()) read(p, "reports/" + p.getFileName(), all);
            }
        }
        all.put("files.txt", files(folders));
        Set<String> names = new HashSet<>(players);
        logs(serverLog, all, names);
        Pattern people = names.isEmpty() ? null : Pattern.compile("(?i)(?<!\\w)(?:" + String.join("|", names.stream().filter(n -> n.length() > 2).map(Pattern::quote).toList()) + ")(?!\\w)");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            z.putNextEntry(new ZipEntry("README.txt"));
            z.write(README.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            for (Map.Entry<String, String> e : all.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(clean(e.getValue(), people).getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(zip);
            throw e;
        }
        ReportWriter.prune(dir, "kaizer-support-", ".zip", KEEP);
        return zip;
    }

    private static void read(Path file, String name, Map<String, String> out) throws IOException {
        if (Files.isRegularFile(file) && Files.size(file) < LOG_BYTES) out.put(name, Files.readString(file, StandardCharsets.UTF_8));
    }

    static String clean(String text, Pattern people) {
        String s = text;
        for (Map.Entry<Pattern, String> e : SECRETS.entrySet()) s = e.getKey().matcher(s).replaceAll(e.getValue());
        return people == null ? s : people.matcher(s).replaceAll("<player>");
    }

    private static String files(List<Path> folders) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (Path dir : folders) {
            sb.append(dir.toString().replace('\\', '/')).append(Files.isDirectory(dir) ? "\n" : "  (not there)\n");
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> s = Files.list(dir)) {
                for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                    sb.append(String.format("  %-52s %12d  %s%n", p.getFileName(), Files.size(p), Files.getLastModifiedTime(p)));
                }
            }
        }
        return sb.toString();
    }

    /** What a log says about us, and one line for each kind of problem elsewhere. */
    private static final class Log {
        final Deque<String> ours = new ArrayDeque<>();
        final Map<String, Integer> others = new LinkedHashMap<>();
        private final Set<String> names;
        private final StringBuilder entry = new StringBuilder();
        private int lines;

        Log(Set<String> names) {
            this.names = names;
        }

        void read(BufferedReader in) throws IOException {
            for (String line; (line = in.readLine()) != null; ) {
                Matcher m = ENTRY.matcher(line);
                // Paper gives every line of a printed stack trace a time of its own
                boolean goesOn = !m.find() || TRACE.matcher(line.substring(m.end())).find();
                if (!goesOn) finish();
                if (goesOn && entry.isEmpty()) continue;
                if (++lines <= TRACE_LINES) entry.append(line).append('\n');
            }
            finish();
        }

        private void finish() {
            String e = entry.toString();
            entry.setLength(0);
            lines = 0;
            if (e.isEmpty() || PROTECTION.matcher(e).find()) return;
            if (PEOPLE.matcher(e).find()) {
                for (Matcher m = NAMES.matcher(e); m.find() && names.size() < 5000; ) {
                    for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) names.add(m.group(g).replaceFirst("^\\.", ""));
                }
                return;
            }
            if (OURS.matcher(e).find()) {
                ours.add(e);
                if (ours.size() > LOG_ENTRIES) ours.removeFirst();
            } else if (PROBLEM.matcher(e).find()) {
                String first = e.lines().findFirst().orElse("");
                String kind = first.replaceFirst("^\\[[^]]*] ", "").replaceAll("\\d+", "#");
                if (others.containsKey(kind) || others.size() < OTHERS) others.merge(kind, 1, Integer::sum);
            }
        }
    }

    /** {@code log.txt} and {@code other-errors.txt}. Converting is followed by a restart, so the logs before count too. */
    static void logs(Path latest, Map<String, String> out, Set<String> names) throws IOException {
        StringBuilder ours = new StringBuilder();
        Log now = new Log(names);
        if (latest != null && Files.isRegularFile(latest)) {
            List<Path> old;
            try (Stream<Path> s = Files.list(latest.toAbsolutePath().getParent())) {
                old = s.filter(p -> p.getFileName().toString().matches("\\d{4}-\\d\\d-\\d\\d-\\d+\\.log\\.gz"))
                        .sorted(Comparator.comparing(SupportBundle::changed).reversed()).limit(OLD_LOGS).toList();
            }
            for (int i = old.size() - 1; i >= 0; i--) {
                Log l = new Log(names);
                try (InputStream in = Files.newInputStream(old.get(i)); GZIPInputStream gz = new GZIPInputStream(in)) {
                    l.read(new BufferedReader(new InputStreamReader(gz, StandardCharsets.UTF_8)));
                } catch (IOException e) {
                    ours.append("(").append(old.get(i).getFileName()).append(" could not be read: ").append(e.getMessage()).append(")\n");
                }
                ours.append("===== ").append(old.get(i).getFileName()).append(" =====\n").append(String.join("", l.ours)).append('\n');
            }
            ours.append("===== latest.log =====\n");
            now.read(tail(latest));
        }
        out.put("log.txt", ours + (now.ours.isEmpty() ? "nothing from Kaizer plugins or Geyser\n" : String.join("", now.ours)));
        StringBuilder others = new StringBuilder();
        now.others.forEach((kind, n) -> others.append(n > 1 ? n + "x " : "").append(kind).append('\n'));
        if (!others.isEmpty()) out.put("other-errors.txt", others.toString());
    }

    private static java.nio.file.attribute.FileTime changed(Path p) {
        try {
            return Files.getLastModifiedTime(p);
        } catch (IOException e) {
            return java.nio.file.attribute.FileTime.fromMillis(0);
        }
    }

    /** The end of a log. It can be huge, so only its last part is read. */
    private static BufferedReader tail(Path file) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
            long from = Math.max(0, f.length() - LOG_BYTES);
            f.seek(from);
            byte[] end = new byte[(int) (f.length() - from)];
            int n = 0;
            for (int r; n < end.length && (r = f.read(end, n, end.length - n)) > 0; ) n += r;
            BufferedReader in = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(end, 0, n), StandardCharsets.UTF_8));
            if (from > 0) in.readLine();
            return in;
        }
    }
}
