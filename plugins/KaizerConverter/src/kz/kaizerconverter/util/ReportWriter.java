package kz.kaizerconverter.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What one conversion did, for {@code report.txt}: errors with the step, the item and the place in the code, skipped
 * items with the file that is missing, and the versions of everything involved. It must be enough to find a problem
 * on a server nobody here can look at.
 */
public final class ReportWriter {

    /** A feature of another plugin the converted pack relies on. */
    public record Needs(String plugin, String version, String why) {}

    /** Stack traces written out; later ones are only named */
    private static final int MAX_TRACES = 8;
    private static final int TRACE_LINES = 14;
    /** Dates in file names, so that names sort by age */
    public static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault());

    private final String title;
    private final List<String> info = new ArrayList<>();
    /** Line -> how often it came up */
    private final Map<String, Integer> warnings = new LinkedHashMap<>();
    private final Map<String, String> hints = new LinkedHashMap<>();
    private final List<String> errors = new ArrayList<>();
    private final List<String> environment = new ArrayList<>();
    /** Heading -> lines, for details.txt */
    private final Map<String, List<String>> details = new LinkedHashMap<>();
    private final Set<String> traces = new HashSet<>();
    private final Set<Needs> needs = new LinkedHashSet<>();
    private final long startedMs = System.currentTimeMillis();
    private String stage = "";
    private String item = "";
    private boolean aborted;

    public ReportWriter(String title) {
        this.title = title;
    }

    public synchronized void info(String line) {
        info.add(line);
    }

    public synchronized void warn(String line) {
        warnings.merge(line, 1, Integer::sum);
    }

    /** {@code hint}: what the server owner can do about it. The same hint is printed once. */
    public synchronized void warn(String line, String hint) {
        warn(line);
        hints.put(line, hint);
    }

    public synchronized void error(String line) {
        errors.add(line);
    }

    /** One line about the server: versions, settings, packs. */
    public synchronized void environment(String line) {
        environment.add(line);
    }

    /** What became of one thing: too much for the report, but it shows what was passed over. */
    public synchronized void detail(String heading, String line) {
        details.computeIfAbsent(heading, k -> new ArrayList<>()).add(line);
    }

    synchronized String renderDetails() {
        StringBuilder sb = new StringBuilder(title).append(", ").append(Instant.ofEpochMilli(startedMs)).append("\n\n");
        details.forEach((k, v) -> section(sb, k + ": " + v.size(), "-", v));
        return sb.toString();
    }

    public synchronized void needs(String plugin, String version, String why) {
        needs.add(new Needs(plugin, version, why));
    }

    public synchronized List<Needs> needs() {
        return List.copyOf(needs);
    }

    /** The step that runs now; an error names it. */
    public synchronized void stage(String name) {
        stage = name;
        item = "";
    }

    /** The item (or file) that is converted now. */
    public synchronized void item(String id) {
        item = id;
    }

    /** "Items, my:sword", or "start" before the first step */
    public synchronized String where() {
        return stage.isEmpty() ? "start" : item.isEmpty() ? stage : stage + ", " + item;
    }

    /** Something broke, but the conversion goes on without it. */
    public synchronized void failure(Throwable t) {
        failure("Left out (" + where() + ")", t);
    }

    /** The conversion stopped here. */
    public synchronized void abort(Throwable t) {
        aborted = true;
        failure("Conversion stopped (" + where() + ")", t);
    }

    public synchronized void failure(String what, Throwable t) {
        StringBuilder sb = new StringBuilder(what).append(": ").append(describe(t));
        String trace = trace(t);
        if (!traces.add(trace)) sb.append("\n      (same place in the code as above)");
        else if (traces.size() <= MAX_TRACES) sb.append(trace);
        errors.add(sb.toString());
    }

    /** Never just "null": many exceptions have no message. */
    public static String describe(Throwable t) {
        String name = t.getClass().getSimpleName(), m = t.getMessage();
        return m == null || m.isBlank() ? name : name + ": " + m.strip();
    }

    private static String trace(Throwable t) {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        for (Throwable c = t; c != null && depth < 4; c = c.getCause(), depth++) {
            if (depth > 0) sb.append("\n      caused by ").append(describe(c));
            StackTraceElement[] st = c.getStackTrace();
            for (int i = 0; i < Math.min(st.length, depth == 0 ? TRACE_LINES : 6); i++) {
                StackTraceElement e = st[i];
                sb.append("\n      at ").append(e.getClassName()).append('.').append(e.getMethodName())
                        .append('(').append(e.getFileName()).append(':').append(e.getLineNumber()).append(')');
            }
        }
        return sb.toString();
    }

    /** The first line of the first error, or null */
    public synchronized String firstError() {
        return errors.isEmpty() ? null : errors.get(0).lines().findFirst().orElse("");
    }

    /** Different warnings: the same one twice counts once. */
    public synchronized int warningCount() {
        return warnings.size();
    }

    public synchronized int errorCount() {
        return errors.size();
    }

    public long elapsedMs() {
        return System.currentTimeMillis() - startedMs;
    }

    public synchronized String render() {
        StringBuilder sb = new StringBuilder();
        String line = "================================================================\n";
        sb.append(line).append(' ').append(title).append('\n');
        sb.append(" Generated: ").append(Instant.now()).append(" (").append(elapsedMs()).append(" ms)\n");
        sb.append(" Result: ").append(aborted ? "STOPPED at " + where()
                : errors.isEmpty() ? "OK" : "DONE, but " + errors.size() + " thing(s) broke and were left out").append('\n');
        sb.append(" Summary: ").append(info.size()).append(" info, ")
                .append(warnings.size()).append(" warnings, ")
                .append(errors.size()).append(" errors\n");
        if (!errors.isEmpty()) sb.append(" Need help? Run /kconvert support and send the .zip it makes.\n");
        sb.append(line).append('\n');

        section(sb, "ERRORS", "X", errors);
        if (!warnings.isEmpty()) {
            sb.append("[WARNINGS]\n");
            Set<String> told = new HashSet<>();
            warnings.forEach((w, n) -> {
                sb.append("  ! ").append(w).append(n > 1 ? " (" + n + " times)" : "").append('\n');
                String hint = hints.get(w);
                if (hint != null && told.add(hint)) sb.append("      -> ").append(hint).append('\n');
            });
            sb.append('\n');
        }
        section(sb, "INFO", "-", info);
        section(sb, "SERVER", "-", environment);
        return sb.toString();
    }

    private static void section(StringBuilder sb, String name, String mark, List<String> lines) {
        if (lines.isEmpty()) return;
        sb.append('[').append(name).append("]\n");
        for (String s : lines) sb.append("  ").append(mark).append(' ').append(s).append('\n');
        sb.append('\n');
    }

    /** Writes {@code file} and a dated copy in {@code history}, where the newest {@code keep} stay. */
    public void writeTo(Path file, Path history, int keep) throws IOException {
        Files.createDirectories(history);
        Files.writeString(file, render(), StandardCharsets.UTF_8);
        Files.copy(file, history.resolve("report-" + STAMP.format(Instant.ofEpochMilli(startedMs)) + ".txt"), StandardCopyOption.REPLACE_EXISTING);
        prune(history, "report-", ".txt", keep);
        // a run that had nothing to convert leaves the details of the one before
        if (!details.isEmpty()) Files.writeString(file.resolveSibling("details.txt"), renderDetails(), StandardCharsets.UTF_8);
    }

    /** Deletes the oldest files called start + date + end, and nothing else. */
    public static void prune(Path dir, String start, String end, int keep) throws IOException {
        Pattern ours = Pattern.compile(Pattern.quote(start) + "\\d{8}-\\d{6}" + Pattern.quote(end));
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> ours.matcher(p.getFileName().toString()).matches())
                    .sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
        }
        for (int i = 0; i < files.size() - keep; i++) Files.deleteIfExists(files.get(i));
    }
}
