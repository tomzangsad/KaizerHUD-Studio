package kz.kaizercore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Lays out the text of a dialog the way the Java client does (bitmap fonts, negative spaces, wrapping, every line
 * centred) and turns it into pictures, texts and areas to click in GUI pixels. Fonts come from
 * {@code kaizer_dialogs.json} of the J2B pack.
 * <p>
 * Same rules as {@code fontset.rs} / {@code dialog.rs} in the Studio.
 */
final class DialogLayout {

    static final int LINE = 9;
    /** Tall pictures come in strips of this height (GUI px), so a long dialog can scroll. */
    static final int STRIP = 36;
    private static final String TEX = "textures/kz_dlg/";

    /**
     * {@code tex}: names of the picture's strips from top to bottom ("" = nothing to draw), null for no picture.
     * {@code overlap}: GUI px every strip but the last reaches into the next one (0 in packs made before that).
     */
    record Glyph(double advance, String[] tex, double w, int h, int ascent, boolean text, double overlap) {}

    record Fonts(Map<String, Map<Integer, Glyph>> byId) {
        Glyph get(String font, int cp) {
            Map<Integer, Glyph> f = of(font);
            return f == null ? null : f.get(cp);
        }

        /** A dropdown's list page names a font of its own for the dialog behind it: the dialog's font holds it. */
        Map<Integer, Glyph> of(String font) {
            Map<Integer, Glyph> f = byId.get(font);
            int list = font.indexOf(".main-");
            return f != null || list < 0 ? f : byId.get(font.substring(0, list));
        }
    }

    /** {@code over}: drawn this much taller to cover the seam to the next strip, which starts at {@code y + h}. */
    record Pic(String tex, double x, double y, double w, double h, double over) {}

    /** {@code center}: a line of its own, centred in {@code w}; otherwise it starts at {@code x}. */
    record Text(Component text, double x, double y, double w, double scale, boolean center) {}

    static final class Zone {
        double x0, y0, x1, y1;
        final ClickEvent click;
        final Component hover;

        Zone(double x0, double y0, double x1, double y1, ClickEvent click, Component hover) {
            this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1; this.click = click; this.hover = hover;
        }

        boolean same(Zone o) { return Objects.equals(click, o.click) && Objects.equals(hover, o.hover); }

        void join(Zone o) {
            x0 = Math.min(x0, o.x0); y0 = Math.min(y0, o.y0); x1 = Math.max(x1, o.x1); y1 = Math.max(y1, o.y1);
        }
    }

    private record Run(String text, String font, Style style) {}

    final List<Pic> pics = new ArrayList<>();
    final List<Text> texts = new ArrayList<>();
    private final List<Zone> rawZones = new ArrayList<>();
    private final Fonts fonts;
    private final BedrockLang lang;
    private final Locale locale;
    private final int width;
    double height;

    DialogLayout(Fonts fonts, BedrockLang lang, Locale locale, int width) {
        this.fonts = fonts;
        this.lang = lang;
        this.locale = locale;
        this.width = width;
    }

    /** Reads {@code kaizer_dialogs.json}; null when it is not one. */
    static Fonts parse(List<String> docs) {
        Map<String, Map<Integer, Glyph>> byId = new HashMap<>();
        for (String doc : docs) {
            try {
                JsonObject o = JsonParser.parseString(doc).getAsJsonObject();
                if (!o.has("fonts")) continue;
                for (Map.Entry<String, JsonElement> f : o.getAsJsonObject("fonts").entrySet()) {
                    if (byId.containsKey(f.getKey())) continue;
                    Map<Integer, Glyph> m = new HashMap<>();
                    for (Map.Entry<String, JsonElement> g : f.getValue().getAsJsonObject().entrySet()) {
                        m.put(Integer.parseInt(g.getKey()), glyph(g.getValue().getAsJsonArray()));
                    }
                    byId.put(f.getKey(), m);
                }
            } catch (RuntimeException ignored) {
                // a manifest of a newer or broken pack
            }
        }
        return byId.isEmpty() ? null : new Fonts(byId);
    }

    private static Glyph glyph(JsonArray a) {
        double adv = a.get(0).getAsDouble();
        if (a.size() < 5) return new Glyph(adv, null, 0, 8, 7, false, 0);
        JsonElement t = a.get(1);
        int h = a.get(3).getAsInt(), ascent = a.get(4).getAsInt();
        if (t.isJsonPrimitive() && t.getAsString().isEmpty()) return new Glyph(adv, null, 0, h, ascent, true, 0);
        String[] tex;
        if (t.isJsonArray()) {
            tex = new String[t.getAsJsonArray().size()];
            for (int i = 0; i < tex.length; i++) tex[i] = t.getAsJsonArray().get(i).getAsString();
        } else {
            tex = new String[]{t.getAsString()};
        }
        double overlap = a.size() > 5 ? Math.max(0, a.get(5).getAsDouble()) : 0;
        return new Glyph(adv, tex, a.get(2).getAsDouble(), h, ascent, false, overlap);
    }

    /** True when the text draws at least one picture of the manifest: only those dialogs need us. */
    static boolean hasPictures(Component c, Fonts fonts, BedrockLang lang, Locale locale) {
        List<Run> runs = new ArrayList<>();
        new DialogLayout(fonts, lang, locale, 1).flatten(c, Style.empty(), runs, 0);
        for (Run r : runs) {
            Map<Integer, Glyph> f = fonts.of(r.font());
            if (f == null) continue;
            if (r.text().codePoints().anyMatch(cp -> { Glyph g = f.get(cp); return g != null && g.tex() != null; })) return true;
        }
        return false;
    }

    private void flatten(Component c, Style parent, List<Run> out, int depth) {
        if (depth > 60) return;
        Style st = c.style().merge(parent, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        String font = st.font() == null ? "minecraft:default" : st.font().asString();
        if (c instanceof TextComponent t) {
            if (!t.content().isEmpty()) out.add(new Run(t.content(), font, st));
        } else if (c instanceof TranslatableComponent t) {
            for (Object part : lang.parts(t, locale)) {
                if (part instanceof Component a) flatten(a, st, out, depth + 1);
                else out.add(new Run((String) part, font, st));
            }
        }
        for (Component ch : c.children()) flatten(ch, st, out, depth + 1);
    }

    /** Adds a block of text {@code w} px wide, centred in the dialog, below what is already there. */
    void add(Component contents, int w) {
        List<Run> runs = new ArrayList<>();
        flatten(contents, Style.empty(), runs, 0);
        int n = 0;
        for (Run r : runs) n += r.text().codePointCount(0, r.text().length());
        int[] cps = new int[n];
        int[] run = new int[n];
        Glyph[] gl = new Glyph[n];
        double[] adv = new double[n];
        int i = 0;
        for (int ri = 0; ri < runs.size(); ri++) {
            Run r = runs.get(ri);
            boolean bold = r.style().decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE;
            for (int cp : r.text().codePoints().toArray()) {
                cps[i] = cp;
                run[i] = ri;
                gl[i] = fonts.get(r.font(), cp);
                adv[i] = gl[i] != null ? gl[i].advance() + (bold && gl[i].text() ? 1 : 0) : plainWidth(cp, bold);
                i++;
            }
        }
        double top = height == 0 ? 0 : height + 10;
        boolean first = height == 0;
        double ox = (width - w) / 2.0;
        int line = 0, start = 0;
        while (start <= n) {
            double lw = 0;
            int space = -1, end = n, next = n + 1;
            boolean any = false;
            for (int k = start; k < n; k++) {
                if (cps[k] == '\n') { end = k; next = k + 1; break; }
                if (cps[k] == ' ') space = k;
                lw += adv[k];
                if (any && lw > w) {
                    end = space >= 0 ? space : k;
                    next = space >= 0 ? end + 1 : end;
                    break;
                }
                any |= adv[k] != 0;
            }
            placeLine(runs, cps, run, gl, adv, start, end, top + line * LINE, ox, w);
            line++;
            start = next;
        }
        height = top + line * LINE;
        if (first) moveBelowTop();
        for (Pic p : pics) height = Math.max(height, p.y() + p.h());
    }

    /**
     * Tall ascents paint above the first line. The page moves down to hold it: a scrolled dialog only draws what is
     * inside the view, and its strips are cut from the top of the picture.
     */
    private void moveBelowTop() {
        double min = 0;
        for (Pic p : pics) min = Math.min(min, p.y());
        if (min >= 0) return;
        double d = -min;
        pics.replaceAll(p -> new Pic(p.tex(), p.x(), p.y() + d, p.w(), p.h(), p.over()));
        texts.replaceAll(t -> new Text(t.text(), t.x(), t.y() + d, t.w(), t.scale(), t.center()));
        for (Zone z : rawZones) {
            z.y0 += d;
            z.y1 += d;
        }
        height += d;
    }

    private void placeLine(List<Run> runs, int[] cps, int[] run, Glyph[] gl, double[] adv, int a, int b, double y, double ox, int w) {
        double total = 0;
        boolean onlyText = true, anyText = false;
        for (int k = a; k < b; k++) {
            total += adv[k];
            boolean letter = gl[k] == null || gl[k].text();
            anyText |= letter && cps[k] != ' ';
            if (!letter && cps[k] != ' ') onlyText = false;
        }
        double x = ox + w / 2 - (int) Math.ceil(total) / 2;
        Component whole = Component.empty();
        StringBuilder piece = new StringBuilder();
        double pieceX = x;
        for (int k = a; k < b; k++) {
            Run r = runs.get(run[k]);
            Glyph g = gl[k];
            if (adv[k] > 0 && (r.style().clickEvent() != null || hover(r.style()) != null)) {
                rawZones.add(new Zone(x, y, x + adv[k], y + LINE, r.style().clickEvent(), hover(r.style())));
            }
            if (g != null && g.tex() != null) {
                double py = y + 7 - g.ascent();
                int parts = g.tex().length;
                for (int s = 0; s < parts; s++) {
                    double sh = parts == 1 ? g.h() : Math.min(STRIP, g.h() - s * STRIP);
                    // the strip's picture also holds the top of the next one: draw it that much taller
                    double over = s + 1 < parts ? Math.max(0, Math.min(g.overlap(), g.h() - s * STRIP - sh)) : 0;
                    if (!g.tex()[s].isEmpty()) pics.add(new Pic(TEX + g.tex()[s], x, py + s * STRIP, g.w(), sh, over));
                }
            }
            boolean letter = g == null || g.text() || cps[k] == ' ';
            boolean last = k == b - 1 || run[k + 1] != run[k];
            if (letter) {
                if (piece.isEmpty()) pieceX = x;
                piece.appendCodePoint(cps[k]);
            }
            x += adv[k];
            if ((last || !letter) && !piece.isEmpty()) {
                Component t = Component.text(piece.toString(), plain(r.style()));
                if (onlyText) whole = whole.append(t);
                else if (!piece.toString().isBlank()) {
                    texts.add(new Text(t, pieceX, y + top(gl, run, k), x - pieceX, scale(g), false));
                }
                piece.setLength(0);
            }
        }
        if (onlyText && anyText) texts.add(new Text(whole, ox, y, w, scale(b > a ? gl[a] : null), true));
    }

    private static double top(Glyph[] gl, int[] run, int k) {
        Glyph g = gl[k];
        return g != null && g.text() ? 7 - g.ascent() : 0;
    }

    private static double scale(Glyph g) { return g != null && g.text() ? g.h() / 8.0 : 1.0; }

    /** Only what Bedrock text can show: colour and the decorations. */
    private static Style plain(Style s) {
        Style.Builder b = Style.style();
        if (s.color() != null) b.color(s.color());
        for (TextDecoration d : TextDecoration.values()) b.decoration(d, s.decoration(d));
        return b.build();
    }

    private static Component hover(Style s) {
        HoverEvent<?> h = s.hoverEvent();
        return h != null && h.value() instanceof Component c ? c : null;
    }

    private static double plainWidth(int cp, boolean bold) {
        double w = cp <= 0xFFFF ? TextWidth.charWidth((char) cp, bold) : -1;
        if (cp == 0x200C || cp == '\n') return 0;
        return w >= 0 ? w : cp >= 0x2E80 ? 9 : 6;
    }

    /** Areas with the same action and tooltip become one: side by side on a line, then line under line. */
    List<Zone> zones() {
        List<Zone> lines = new ArrayList<>();
        for (Zone z : rawZones) {
            Zone l = lines.isEmpty() ? null : lines.get(lines.size() - 1);
            if (l != null && l.same(z) && l.y0 == z.y0 && Math.abs(l.x1 - z.x0) < 1.5) l.join(z);
            else lines.add(new Zone(z.x0, z.y0, z.x1, z.y1, z.click, z.hover));
        }
        List<Zone> out = new ArrayList<>();
        for (Zone z : lines) {
            Zone hit = null;
            for (Zone m : out) {
                if (m.same(z) && Math.abs(m.y1 - z.y0) < 0.5 && Math.abs(m.x0 - z.x0) <= 5 && Math.abs(m.x1 - z.x1) <= 5) {
                    hit = m;
                    break;
                }
            }
            if (hit != null) hit.join(z);
            else out.add(z);
        }
        return out;
    }
}
