package kz.kaizercore;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translations of the Java resource packs ({@code kaizer_lang/<code>.json} in the J2B pack). The server does not know
 * them, so a text that is only a translation key has to be written out before it is drawn for Bedrock.
 */
final class BedrockLang {

    private static final Pattern ARG = Pattern.compile("%(?:(\\d+)\\$)?s|%%");

    private volatile Map<String, Map<String, String>> byCode = Map.of();

    /** {@code jsonByCode}: {@code en_us -> {"key":"text"}}; the first pack that has a key wins. */
    void load(Map<String, List<String>> jsonByCode) {
        Map<String, Map<String, String>> out = new HashMap<>();
        jsonByCode.forEach((code, docs) -> {
            Map<String, String> m = out.computeIfAbsent(code.toLowerCase(Locale.ROOT), k -> new HashMap<>());
            for (String doc : docs) {
                try {
                    JsonObject o = JsonParser.parseString(doc).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                        if (e.getValue().isJsonPrimitive()) m.putIfAbsent(e.getKey(), e.getValue().getAsString());
                    }
                } catch (RuntimeException ignored) {
                    // not a language file
                }
            }
        });
        byCode = out;
    }

    boolean isEmpty() { return byCode.isEmpty(); }

    /** Text of a custom key in the player's language, else in English, else null. */
    String get(Locale locale, String key) {
        Map<String, Map<String, String>> all = byCode;
        if (all.isEmpty() || key == null) return null;
        if (locale != null) {
            Map<String, String> own = all.get((locale.getLanguage() + "_" + locale.getCountry()).toLowerCase(Locale.ROOT));
            String v = own == null ? null : own.get(key);
            if (v != null) return v;
        }
        Map<String, String> en = all.get("en_us");
        return en == null ? null : en.get(key);
    }

    boolean hasCustom(Component c, Locale locale) {
        if (c instanceof TranslatableComponent t) {
            if (get(locale, t.key()) != null) return true;
            for (TranslationArgument a : t.arguments()) if (hasCustom(a.asComponent(), locale)) return true;
        }
        for (Component ch : c.children()) if (hasCustom(ch, locale)) return true;
        return false;
    }

    /** The same component with every translation written out as text (custom keys first, then the game's own). */
    Component render(Component c, Locale locale) {
        List<Component> kids = new ArrayList<>(c.children().size());
        for (Component ch : c.children()) kids.add(render(ch, locale));
        if (!(c instanceof TranslatableComponent t)) {
            return kids.isEmpty() ? c : c.children(kids);
        }
        TextComponent.Builder b = Component.text().style(c.style());
        for (Object part : parts(t, locale)) b.append(part instanceof Component a ? render(a, locale) : Component.text((String) part));
        for (Component k : kids) b.append(k);
        return b.build();
    }

    /** Text pieces (String) and arguments (Component) of a translation, in order. */
    List<Object> parts(TranslatableComponent t, Locale locale) {
        String fmt = get(locale, t.key());
        if (fmt == null) fmt = t.fallback();
        if (fmt == null) {
            // a key of the game: Paper's own serializer knows the English text
            return List.of(PlainTextComponentSerializer.plainText().serialize(t.children(List.of())));
        }
        List<Object> out = new ArrayList<>();
        List<TranslationArgument> args = t.arguments();
        Matcher m = ARG.matcher(fmt);
        int from = 0, next = 0;
        StringBuilder text = new StringBuilder();
        while (m.find()) {
            text.append(fmt, from, m.start());
            from = m.end();
            if (m.group().equals("%%")) {
                text.append('%');
                continue;
            }
            int i = m.group(1) != null ? Integer.parseInt(m.group(1)) - 1 : next++;
            if (!text.isEmpty()) {
                out.add(text.toString());
                text.setLength(0);
            }
            if (i >= 0 && i < args.size()) out.add(args.get(i).asComponent());
        }
        text.append(fmt, from, fmt.length());
        if (!text.isEmpty()) out.add(text.toString());
        return out;
    }
}
