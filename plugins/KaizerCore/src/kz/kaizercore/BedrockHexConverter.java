package kz.kaizercore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts Adventure Component trees and embedded Birdflop hex formats
 * ({@code §x§R§R§G§G§B§B}, {@code &x&R&R&G&G&B&B}, {@code &#RRGGBB}) into Bedrock-compatible
 * components using {@link BedrockHexEngine}.
 *
 * <p>Compatible with both Adventure 4 (Paper 1.21.x) and Adventure 5 (Paper 26.x).
 * Non-hex text and Private Use Area ({@code E000-F8FF}) emojis/GUIs are left untouched.</p>
 */
final class BedrockHexConverter {

    private final BedrockHexEngine engine;
    private final BedrockHexSmoother smoother;
    private volatile boolean parseLegacySectionHex = true;
    private volatile boolean parseAmpersandHex = true;

    BedrockHexConverter(BedrockHexEngine engine) {
        this.engine = engine;
        this.smoother = new BedrockHexSmoother(engine);
    }

    void setParseOptions(boolean parseLegacySectionHex, boolean parseAmpersandHex) {
        this.parseLegacySectionHex = parseLegacySectionHex;
        this.parseAmpersandHex = parseAmpersandHex;
    }

    record ConvertResult(Component component, boolean changed) {}

    /** Bedrock native DebugText (TEXT_DISPLAY hologram) truncates any single line past 128 UTF-8 bytes; keep 4B safety margin. */
    private static final int MAX_DEBUG_TEXT_LINE_BYTES = 124;

    private static final int NO_LIMIT = Integer.MAX_VALUE;
    private static final double CHEAPEST_SWITCH = 1.0e-5, DEAREST_SWITCH = 1.0;

    ConvertResult convert(Component root) {
        if (root == null) return new ConvertResult(null, false);
        // Fast flat run-coalesced path for pure text trees (Holograms, TextDisplays, Scoreboards,
        // Actionbars, Titles, Item Names/Lore): eliminates redundant §r§f§l prefixes between
        // MiniMessage per-character gradient children, cutting Bedrock UTF-8 length by 2-3x and
        // preventing Bedrock DebugText per-line truncation!
        if (canFlatten(root) && containsHexInTree(root, Style.empty())) {
            return encode(root, NO_LIMIT);
        }
        return walk(root, Style.empty(), planTree(root));
    }

    /**
     * Converts a {@code TEXT_DISPLAY} hologram Component while strictly respecting Bedrock's native
     * 128-byte per-line {@code DebugText} limit so long gradient/bold lines never get truncated.
     */
    ConvertResult convertForDebugText(Component root) {
        if (root == null) return new ConvertResult(null, false);
        if (!canFlatten(root) || !containsHexInTree(root, Style.empty())) {
            return walk(root, Style.empty(), planTree(root));
        }
        return encode(root, MAX_DEBUG_TEXT_LINE_BYTES);
    }

    /** Writes a pure text tree as one string with colour codes, each line at most {@code maxBytes} long if possible. */
    private ConvertResult encode(Component root, int maxBytes) {
        List<List<FlatAtom>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        collectAtoms(root, Style.empty(), lines);

        StringBuilder out = new StringBuilder(128);
        FlatState state = new FlatState();
        // Bedrock keeps bold after a colour code, so a line with a limit writes §l once; elsewhere it is repeated,
        // because the text may still pass a plugin that reads the codes the Java way.
        state.keepsStyle = maxBytes != NO_LIMIT;
        boolean glyphs = engine.getMode() == BedrockHexEngine.Mode.HYBRID_GLYPH;
        for (int li = 0; li < lines.size(); li++) {
            // The colour is not reset at a line break: Bedrock carries it over, so the next line writes its own code
            if (li > 0) out.append('\n');
            Encoded line = encodeLine(lines.get(li), state, glyphs, maxBytes);
            out.append(line.text());
            state = line.end();
        }
        return new ConvertResult(Component.text(out.toString()), true);
    }

    private record Encoded(String text, FlatState end, int bytes) {}

    /**
     * The best looking version of a line that fits: coloured letters (3 bytes each), without bold, then the client's
     * font (1 byte each) with Bedrock's own colours. In each, colour codes are only made as rare as needed.
     */
    private Encoded encodeLine(List<FlatAtom> line, FlatState state, boolean glyphsAllowed, int maxBytes) {
        Encoded shortest = null;
        for (int way = glyphsAllowed ? 0 : 2; way < 4; way++) {
            boolean glyphs = way < 2, bold = way % 2 == 0;
            Encoded full = encodeLine(line, state, glyphs, bold, 0);
            if (full.bytes() <= maxBytes) return full;
            Encoded fits = encodeLine(line, state, glyphs, bold, DEAREST_SWITCH);
            if (shortest == null || fits.bytes() < shortest.bytes()) shortest = fits;
            if (fits.bytes() > maxBytes) continue;
            double low = Math.log(CHEAPEST_SWITCH), high = Math.log(DEAREST_SWITCH);
            for (int i = 0; i < 6; i++) {
                double mid = (low + high) / 2;
                Encoded e = encodeLine(line, state, glyphs, bold, Math.exp(mid));
                if (e.bytes() <= maxBytes) { fits = e; high = mid; } else { low = mid; }
            }
            return fits;
        }
        return shortest;
    }

    private BedrockHexEngine.MatchResult[] planLine(List<FlatAtom> line, boolean glyphs, double switchCost) {
        int n = line.size();
        char[] chars = new char[n];
        int[] rgb = new int[n];
        boolean[] skip = new boolean[n];
        for (int i = 0; i < n; i++) {
            FlatAtom a = line.get(i);
            chars[i] = a.ch();
            skip[i] = isSpace(a.ch());
            rgb[i] = BedrockHexEngine.isPrivateUseChar(a.ch()) ? -1 : a.rgb();
        }
        return smoother.plan(chars, rgb, skip, glyphs, switchCost);
    }

    private static boolean isSpace(char c) { return c == ' ' || c == '\u00A0'; }

    /** Matches for every letter of a tree with click or hover parts, by the component it is in and its place there. */
    private Map<Component, BedrockHexEngine.MatchResult[]> planTree(Component root) {
        Map<Component, BedrockHexEngine.MatchResult[]> plan = new IdentityHashMap<>();
        if (!containsHexInTree(root, Style.empty())) return plan;
        List<List<FlatAtom>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        collectAtoms(root, Style.empty(), lines);
        boolean glyphs = engine.getMode() == BedrockHexEngine.Mode.HYBRID_GLYPH;
        for (List<FlatAtom> line : lines) {
            BedrockHexEngine.MatchResult[] m = planLine(line, glyphs, 0);
            for (int i = 0; i < m.length; i++) {
                if (m[i] == null) continue;
                FlatAtom a = line.get(i);
                plan.computeIfAbsent(a.owner(), k -> new BedrockHexEngine.MatchResult[((TextComponent) k).content().length()])[a.index()] = m[i];
            }
        }
        return plan;
    }

    private record FlatAtom(char ch, int rgb, char named, boolean bold, boolean italic, boolean obf, Component owner, int index) {}

    private void collectAtoms(Component comp, Style inheritedStyle, List<List<FlatAtom>> lines) {
        Style effective = comp.style().merge(inheritedStyle, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (comp instanceof TextComponent tc) {
            String content = tc.content();
            if (!content.isEmpty()) {
                TextColor tcColor = effective.color();
                int activeRgb = (tcColor != null && !(tcColor instanceof NamedTextColor)) ? tcColor.value() : -1;
                char activeNamed = (tcColor instanceof NamedTextColor n) ? legacyCodeForNamed(n) : 0;
                boolean curBold = effective.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE;
                boolean curItalic = effective.decoration(TextDecoration.ITALIC) == TextDecoration.State.TRUE;
                boolean curObf = effective.decoration(TextDecoration.OBFUSCATED) == TextDecoration.State.TRUE;

                int len = content.length();
                int i = 0;
                while (i < len) {
                    char c = content.charAt(i);
                    if (parseLegacySectionHex && c == '§' && i + 13 < len
                            && (content.charAt(i + 1) == 'x' || content.charAt(i + 1) == 'X')) {
                        int parsed = parseSpigotHex(content, i, '§');
                        if (parsed >= 0) { activeRgb = parsed; activeNamed = 0; i += 14; continue; }
                    }
                    if (parseAmpersandHex && c == '&' && i + 13 < len
                            && (content.charAt(i + 1) == 'x' || content.charAt(i + 1) == 'X')) {
                        int parsed = parseSpigotHex(content, i, '&');
                        if (parsed >= 0) { activeRgb = parsed; activeNamed = 0; i += 14; continue; }
                    }
                    if (parseAmpersandHex && c == '&' && i + 7 < len && content.charAt(i + 1) == '#') {
                        int parsed = parseSixHex(content, i + 2);
                        if (parsed >= 0) { activeRgb = parsed; activeNamed = 0; i += 8; continue; }
                    }
                    if ((c == '§' || (parseAmpersandHex && c == '&')) && i + 1 < len) {
                        char code = Character.toLowerCase(content.charAt(i + 1));
                        if (isStandardLegacyColorOrReset(code)) {
                            activeRgb = -1;
                            activeNamed = (code == 'r') ? 'f' : code;
                            if (code == 'r') { curBold = false; curItalic = false; curObf = false; }
                            i += 2;
                            continue;
                        } else if (code == 'l') { curBold = true; i += 2; continue; }
                        else if (code == 'o') { curItalic = true; i += 2; continue; }
                        else if (code == 'k') { curObf = true; i += 2; continue; }
                        else if (code == 'n' || code == 'm') { i += 2; continue; }
                    }
                    if (c == '\n') {
                        lines.add(new ArrayList<>());
                        i++;
                        continue;
                    }
                    lines.get(lines.size() - 1).add(new FlatAtom(c, activeRgb, activeNamed, curBold, curItalic, curObf, comp, i));
                    i++;
                }
            }
        }
        if (comp instanceof TranslatableComponent tc) {
            for (TranslationArgument arg : tc.arguments()) {
                if (arg.value() instanceof Component a) collectAtoms(a, effective, lines);
            }
        }
        for (Component child : comp.children()) {
            collectAtoms(child, effective, lines);
        }
    }

    private Encoded encodeLine(List<FlatAtom> atoms, FlatState start, boolean useGlyphs, boolean allowBold, double switchCost) {
        FlatState state = start.copy();
        BedrockHexEngine.MatchResult[] plan = planLine(atoms, useGlyphs, switchCost);
        StringBuilder sb = new StringBuilder(atoms.size() * 4);
        for (int i = 0; i < plan.length; i++) {
            FlatAtom a = atoms.get(i);
            char c = a.ch();
            boolean wantBold = allowBold && a.bold();
            if (isSpace(c)) {
                // Spaces show no colour: keep the current run instead of writing codes around every word gap
                if (state.bold != wantBold || state.italic != a.italic() || state.obf != a.obf()) {
                    state.transition(sb, state.color != 0 ? state.color : a.named(), wantBold, a.italic(), a.obf());
                }
                sb.append(c);
                continue;
            }
            BedrockHexEngine.MatchResult match = plan[i];
            if (match == null) {
                state.transition(sb, a.named(), wantBold, a.italic(), a.obf());
                sb.append(c);
                continue;
            }
            state.transition(sb, match.tint().code(), wantBold, a.italic(), a.obf());
            sb.append(match.usesGlyph() ? engine.toColoredGlyphChar(c, match.baseIndex()) : c);
        }
        String text = sb.toString();
        return new Encoded(text, state, utf8Length(text));
    }

    private static int utf8Length(CharSequence s) {
        int bytes = 0;
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            if (c < 0x80) bytes += 1;
            else if (c < 0x800) bytes += 2;
            else if (Character.isHighSurrogate(c) && i + 1 < n && Character.isLowSurrogate(s.charAt(i + 1))) {
                bytes += 4;
                i++;
            } else bytes += 3;
        }
        return bytes;
    }

    private boolean canFlatten(Component comp) {
        if (!(comp instanceof TextComponent)) return false;
        Style s = comp.style();
        if (s.clickEvent() != null || s.hoverEvent() != null || s.insertion() != null || s.font() != null) {
            return false;
        }
        for (Component child : comp.children()) {
            if (!canFlatten(child)) return false;
        }
        return true;
    }

    private boolean containsHexInTree(Component comp, Style inheritedStyle) {
        Style effective = comp.style().merge(inheritedStyle, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (comp instanceof TranslatableComponent tc) {
            for (TranslationArgument arg : tc.arguments()) {
                if (arg.value() instanceof Component a && containsHexInTree(a, effective)) return true;
            }
        }
        if (comp instanceof TextComponent tc) {
            String content = tc.content();
            if (!content.isEmpty()) {
                TextColor c = effective.color();
                if (c != null && !(c instanceof NamedTextColor)) return true;
                if (containsEmbeddedHex(content)) return true;
            }
        }
        for (Component child : comp.children()) {
            if (containsHexInTree(child, effective)) return true;
        }
        return false;
    }

    private static final class FlatState {
        char color = 0; // 0 = unset/white, '0'..'f', 'g'..'v'
        boolean bold;
        boolean italic;
        boolean obf;

        /** Bold and the like stay on after a colour code */
        boolean keepsStyle;

        FlatState copy() {
            FlatState c = new FlatState();
            c.color = this.color;
            c.bold = this.bold;
            c.italic = this.italic;
            c.obf = this.obf;
            c.keepsStyle = this.keepsStyle;
            return c;
        }

        void transition(StringBuilder out, char targetColor, boolean wantBold, boolean wantItalic, boolean wantObf) {
            boolean needReset = (bold && !wantBold) || (italic && !wantItalic) || (obf && !wantObf);
            if (needReset) {
                out.append("§r");
                color = 'f';
                bold = false;
                italic = false;
                obf = false;
            }
            char effectiveTarget = (targetColor == 0) ? 'f' : targetColor;
            if (effectiveTarget != color) {
                if (effectiveTarget == 'f') {
                    // Use §r instead of §f when returning to white so Geyser's TextDisplay
                    // convertNoColorMessage (which strips "§f") never loses white resets.
                    if (color != 0) {
                        out.append("§r");
                        bold = false;
                        italic = false;
                        obf = false;
                    }
                    color = 'f';
                } else {
                    out.append('§').append(effectiveTarget);
                    color = effectiveTarget;
                    if (!keepsStyle) {
                        bold = false;
                        italic = false;
                        obf = false;
                    }
                }
            }
            if (wantBold && !bold) {
                out.append("§l");
                bold = true;
            }
            if (wantItalic && !italic) {
                out.append("§o");
                italic = true;
            }
            if (wantObf && !obf) {
                out.append("§k");
                obf = true;
            }
        }
    }

    private static char legacyCodeForNamed(NamedTextColor named) {
        if (named == null) return 0;
        if (named == NamedTextColor.BLACK) return '0';
        if (named == NamedTextColor.DARK_BLUE) return '1';
        if (named == NamedTextColor.DARK_GREEN) return '2';
        if (named == NamedTextColor.DARK_AQUA) return '3';
        if (named == NamedTextColor.DARK_RED) return '4';
        if (named == NamedTextColor.DARK_PURPLE) return '5';
        if (named == NamedTextColor.GOLD) return '6';
        if (named == NamedTextColor.GRAY) return '7';
        if (named == NamedTextColor.DARK_GRAY) return '8';
        if (named == NamedTextColor.BLUE) return '9';
        if (named == NamedTextColor.GREEN) return 'a';
        if (named == NamedTextColor.AQUA) return 'b';
        if (named == NamedTextColor.RED) return 'c';
        if (named == NamedTextColor.LIGHT_PURPLE) return 'd';
        if (named == NamedTextColor.YELLOW) return 'e';
        if (named == NamedTextColor.WHITE) return 'f';
        return 0;
    }

    private ConvertResult walk(Component comp, Style inheritedStyle, Map<Component, BedrockHexEngine.MatchResult[]> plan) {
        Style ownStyle = comp.style();
        Style effectiveStyle = ownStyle.merge(inheritedStyle, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);

        boolean changed = false;

        List<Component> origChildren = comp.children();
        List<Component> newChildren = null;
        if (!origChildren.isEmpty()) {
            newChildren = new ArrayList<>(origChildren.size());
            for (Component child : origChildren) {
                ConvertResult childRes = walk(child, effectiveStyle, plan);
                newChildren.add(childRes.component());
                if (childRes.changed()) changed = true;
            }
        }

        // Convert translatable arguments safely (Adventure 4 & Adventure 5 compatible)
        if (comp instanceof TranslatableComponent tc) {
            List<TranslationArgument> origArgs = tc.arguments();
            List<TranslationArgument> newArgs = null;
            boolean argsChanged = false;
            if (!origArgs.isEmpty()) {
                newArgs = new ArrayList<>(origArgs.size());
                for (TranslationArgument arg : origArgs) {
                    if (arg.value() instanceof Component argComp) {
                        ConvertResult argRes = walk(argComp, effectiveStyle, plan);
                        if (argRes.changed()) {
                            newArgs.add(TranslationArgument.component(argRes.component()));
                            argsChanged = true;
                        } else {
                            newArgs.add(arg);
                        }
                    } else {
                        newArgs.add(arg);
                    }
                }
            }
            if (!changed && !argsChanged) {
                return new ConvertResult(comp, false);
            }
            TranslatableComponent updated = tc;
            if (argsChanged) updated = updated.arguments(newArgs);
            if (newChildren != null) updated = updated.children(newChildren);
            return new ConvertResult(updated, true);
        }

        if (!(comp instanceof TextComponent textComp)) {
            if (!changed) return new ConvertResult(comp, false);
            return new ConvertResult(comp.children(newChildren), true);
        }

        String content = textComp.content();
        TextColor effectiveColor = effectiveStyle.color();
        boolean isCustomRgb = (effectiveColor != null && !(effectiveColor instanceof NamedTextColor));
        boolean hasEmbeddedHex = containsEmbeddedHex(content);

        if (!isCustomRgb && !hasEmbeddedHex) {
            if (!changed) return new ConvertResult(comp, false);
            return new ConvertResult(textComp.children(newChildren), true);
        }

        List<Component> convertedParts = convertStringContent(content, effectiveStyle, isCustomRgb ? effectiveColor.value() : -1, plan.get(comp));

        TextComponent.Builder wrapper = Component.text();
        Style wrapperStyle = stripRgbColor(ownStyle);
        wrapper.style(wrapperStyle);
        for (Component part : convertedParts) {
            wrapper.append(part);
        }
        if (newChildren != null) {
            for (Component child : newChildren) {
                wrapper.append(child);
            }
        }
        return new ConvertResult(wrapper.build(), true);
    }

    private static Style stripRgbColor(Style style) {
        TextColor c = style.color();
        if (c != null && !(c instanceof NamedTextColor)) {
            return style.color(null);
        }
        return style;
    }

    private boolean containsEmbeddedHex(String s) {
        if (s == null || s.length() < 8) return false;
        if (parseLegacySectionHex && (s.contains("§x") || s.contains("§X"))) return true;
        if (parseAmpersandHex && (s.contains("&#") || s.contains("&x") || s.contains("&X"))) return true;
        return false;
    }

    private List<Component> convertStringContent(String content, Style baseStyle, int initialRgb, BedrockHexEngine.MatchResult[] plan) {
        List<Component> out = new ArrayList<>();
        if (content.isEmpty()) return out;

        int activeRgb = initialRgb;
        Style currentDeco = stripRgbColor(baseStyle);

        StringBuilder batchText = new StringBuilder();
        BedrockHexEngine.Tint batchTint = null;
        Style batchStyle = currentDeco;
        boolean batchActive = false;

        int len = content.length();
        int i = 0;
        while (i < len) {
            char c = content.charAt(i);

            // Format 1: §x§R§R§G§G§B§B
            if (parseLegacySectionHex && c == '§' && i + 13 < len && (content.charAt(i + 1) == 'x' || content.charAt(i + 1) == 'X')) {
                int parsed = parseSpigotHex(content, i, '§');
                if (parsed >= 0) {
                    activeRgb = parsed;
                    i += 14;
                    continue;
                }
            }

            // Format 2: &x&R&R&G&G&B&B
            if (parseAmpersandHex && c == '&' && i + 13 < len && (content.charAt(i + 1) == 'x' || content.charAt(i + 1) == 'X')) {
                int parsed = parseSpigotHex(content, i, '&');
                if (parsed >= 0) {
                    activeRgb = parsed;
                    i += 14;
                    continue;
                }
            }

            // Format 3: &#RRGGBB
            if (parseAmpersandHex && c == '&' && i + 7 < len && content.charAt(i + 1) == '#') {
                int parsed = parseSixHex(content, i + 2);
                if (parsed >= 0) {
                    activeRgb = parsed;
                    i += 8;
                    continue;
                }
            }

            // Legacy color / reset / decoration codes
            if ((c == '§' || (parseAmpersandHex && c == '&')) && i + 1 < len) {
                char code = Character.toLowerCase(content.charAt(i + 1));
                if (isStandardLegacyColorOrReset(code)) {
                    if (batchActive) {
                        flushBatch(out, batchText, batchTint, batchStyle);
                        batchActive = false;
                        batchTint = null;
                    }
                    activeRgb = -1;
                    out.add(Component.text("§" + code).style(currentDeco));
                    i += 2;
                    continue;
                } else if (code == 'l' || code == 'o' || code == 'k') {
                    if (batchActive) {
                        flushBatch(out, batchText, batchTint, batchStyle);
                        batchActive = false;
                        batchTint = null;
                    }
                    TextDecoration dec = switch (code) {
                        case 'l' -> TextDecoration.BOLD;
                        case 'o' -> TextDecoration.ITALIC;
                        default -> TextDecoration.OBFUSCATED;
                    };
                    currentDeco = currentDeco.decorate(dec);
                    i += 2;
                    continue;
                }
            }

            // Keep spaces, PUA emojis/GUIs, and non-RGB chars untouched
            if (activeRgb < 0 || c == ' ' || BedrockHexEngine.isPrivateUseChar(c)) {
                if (batchActive) {
                    flushBatch(out, batchText, batchTint, batchStyle);
                    batchActive = false;
                    batchTint = null;
                }
                if (c == ' ' && activeRgb >= 0) {
                    out.add(Component.text(" ").style(currentDeco));
                } else {
                    out.add(Component.text(String.valueOf(c)).style(currentDeco));
                }
                i++;
                continue;
            }

            BedrockHexEngine.MatchResult match = plan != null ? plan[i] : null;
            if (match == null) match = engine.match(activeRgb, c, engine.getMode() == BedrockHexEngine.Mode.HYBRID_GLYPH);
            BedrockHexEngine.Tint tint = match.tint();
            char outChar = match.usesGlyph() ? engine.toColoredGlyphChar(c, match.baseIndex()) : c;

            if (batchActive && batchTint == tint && batchStyle.equals(currentDeco)) {
                batchText.append(outChar);
            } else {
                if (batchActive) {
                    flushBatch(out, batchText, batchTint, batchStyle);
                }
                batchText.setLength(0);
                batchText.append(outChar);
                batchTint = tint;
                batchStyle = currentDeco;
                batchActive = true;
            }

            i++;
        }

        if (batchActive) {
            flushBatch(out, batchText, batchTint, batchStyle);
        }

        return out;
    }

    private static void flushBatch(List<Component> out, StringBuilder text, BedrockHexEngine.Tint tint, Style decoStyle) {
        if (text.isEmpty()) return;
        String str = text.toString();
        if (tint == null) {
            out.add(Component.text(str).style(decoStyle));
        } else if (tint.namedColor() != null) {
            out.add(Component.text(str).style(decoStyle.color(tint.namedColor())));
        } else {
            // Bedrock material tint (§g, §h, §i, §j, §p, §q, §s, §t, §u, §v):
            // Bedrock resets §l/§o/§k when a color code appears in text, so re-apply active decorations AFTER §<code>
            // and clear bold/italic/obfuscated/color from the Adventure style so Geyser does not prepend redundant §f§l!
            StringBuilder prefix = new StringBuilder(8);
            prefix.append('§').append(tint.code());
            if (decoStyle.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE) prefix.append("§l");
            if (decoStyle.decoration(TextDecoration.ITALIC) == TextDecoration.State.TRUE) prefix.append("§o");
            if (decoStyle.decoration(TextDecoration.OBFUSCATED) == TextDecoration.State.TRUE) prefix.append("§k");
            Style cleanStyle = decoStyle.color(null)
                    .decoration(TextDecoration.BOLD, TextDecoration.State.NOT_SET)
                    .decoration(TextDecoration.ITALIC, TextDecoration.State.NOT_SET)
                    .decoration(TextDecoration.OBFUSCATED, TextDecoration.State.NOT_SET);
            out.add(Component.text(prefix + str).style(cleanStyle));
        }
        text.setLength(0);
    }

    /** Parse Birdflop formats (§x, &x, &#) and legacy &0-&f codes into a native Adventure RGB Component. */
    static Component parseHexToAdventure(String s) {
        TextComponent.Builder root = Component.text();
        StringBuilder buf = new StringBuilder();
        Style style = Style.empty();

        int len = s.length();
        int i = 0;
        while (i < len) {
            char c = s.charAt(i);

            if ((c == '&' || c == '§') && i + 13 < len && (s.charAt(i + 1) == 'x' || s.charAt(i + 1) == 'X')) {
                int rgb = parseSpigotHex(s, i, c);
                if (rgb >= 0) {
                    flushAdv(root, buf, style);
                    style = Style.style(TextColor.color(rgb));
                    i += 14;
                    continue;
                }
            }

            if (c == '&' && i + 7 < len && s.charAt(i + 1) == '#') {
                int rgb = parseSixHex(s, i + 2);
                if (rgb >= 0) {
                    flushAdv(root, buf, style);
                    style = Style.style(TextColor.color(rgb));
                    i += 8;
                    continue;
                }
            }

            if ((c == '&' || c == '§') && i + 1 < len) {
                char code = Character.toLowerCase(s.charAt(i + 1));
                NamedTextColor named = namedFromCode(code);
                if (named != null) {
                    flushAdv(root, buf, style);
                    style = Style.style(named);
                    i += 2;
                    continue;
                } else if (code == 'r') {
                    flushAdv(root, buf, style);
                    style = Style.empty();
                    i += 2;
                    continue;
                } else if (code == 'l' || code == 'o' || code == 'n' || code == 'm' || code == 'k') {
                    flushAdv(root, buf, style);
                    TextDecoration dec = switch (code) {
                        case 'l' -> TextDecoration.BOLD;
                        case 'o' -> TextDecoration.ITALIC;
                        case 'n' -> TextDecoration.UNDERLINED;
                        case 'm' -> TextDecoration.STRIKETHROUGH;
                        default -> TextDecoration.OBFUSCATED;
                    };
                    style = style.decorate(dec);
                    i += 2;
                    continue;
                }
            }

            buf.append(c);
            i++;
        }
        flushAdv(root, buf, style);
        return root.build();
    }

    private static void flushAdv(TextComponent.Builder root, StringBuilder buf, Style style) {
        if (!buf.isEmpty()) {
            root.append(Component.text(buf.toString(), style));
            buf.setLength(0);
        }
    }

    private static NamedTextColor namedFromCode(char code) {
        return switch (code) {
            case '0' -> NamedTextColor.BLACK;
            case '1' -> NamedTextColor.DARK_BLUE;
            case '2' -> NamedTextColor.DARK_GREEN;
            case '3' -> NamedTextColor.DARK_AQUA;
            case '4' -> NamedTextColor.DARK_RED;
            case '5' -> NamedTextColor.DARK_PURPLE;
            case '6' -> NamedTextColor.GOLD;
            case '7' -> NamedTextColor.GRAY;
            case '8' -> NamedTextColor.DARK_GRAY;
            case '9' -> NamedTextColor.BLUE;
            case 'a' -> NamedTextColor.GREEN;
            case 'b' -> NamedTextColor.AQUA;
            case 'c' -> NamedTextColor.RED;
            case 'd' -> NamedTextColor.LIGHT_PURPLE;
            case 'e' -> NamedTextColor.YELLOW;
            case 'f' -> NamedTextColor.WHITE;
            default -> null;
        };
    }

    private static int parseSpigotHex(String s, int start, char prefix) {
        int rgb = 0;
        for (int n = 0; n < 6; n++) {
            int pIdx = start + 2 + n * 2;
            if (s.charAt(pIdx) != prefix) return -1;
            int d = hexDigit(s.charAt(pIdx + 1));
            if (d < 0) return -1;
            rgb = (rgb << 4) | d;
        }
        return rgb;
    }

    private static int parseSixHex(String s, int start) {
        int rgb = 0;
        for (int n = 0; n < 6; n++) {
            int d = hexDigit(s.charAt(start + n));
            if (d < 0) return -1;
            rgb = (rgb << 4) | d;
        }
        return rgb;
    }

    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    private static boolean isStandardLegacyColorOrReset(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || c == 'r';
    }
}
