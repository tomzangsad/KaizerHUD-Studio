package kz.kaizercore;

import org.bukkit.util.Vector;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resource pack part for typing in a menu (see {@link JavaTyping}): the game window that takes the keys is there, but not
 * drawn.
 *
 * <p>How the shaders know that a player types:</p>
 * <ul>
 *   <li>1.21.11 and newer: they get the camera's position. The camera of the menu stands on a spot whose three coordinates,
 *   in 512ths of a block, end in fixed fractions ({@link #mark}). It is less than 1/512 of a block away, which nobody
 *   sees, and next to impossible to stand on by chance.</li>
 *   <li>1.21 to 1.21.10: they only get the game's time. The player's client is told a time below 0, which no world has. It
 *   counts on by itself, so without the server it is over after {@link #TICKS} ticks: a player whose connection breaks
 *   while typing sees the game's screens again.</li>
 * </ul>
 *
 * <p>Shaders are written differently in nearly every game version, so each way has its own folder (overlay) that no other
 * version reads: a shader that does not fit makes a client drop the whole pack. A version without one uses the chat line.</p>
 *
 * <p>26.4 has none on purpose: it draws with Vulkan, and there the AMD driver ends the game when it meets a shader of the
 * screen that is not the game's own (tried with the game's own shader and one number changed).</p>
 */
final class TypingPack {

    /** The time a typing player's client is told, below 0 */
    static final long TICKS = 40;

    /** One way the game's shaders are written. min / max: resource pack formats, from / to: protocol versions, text: shader for texts */
    enum Style {
        V1_21("kz_typing_1_21", 34, 41, 767, 767, "rendertype_text"),
        V1_21_2("kz_typing_1_21_2", 42, 54, 768, 769, "rendertype_text"),
        V1_21_5("kz_typing_1_21_5", 55, 55, 770, 770, "rendertype_text"),
        V1_21_6("kz_typing_1_21_6", 56, 68, 771, 772, "rendertype_text"),
        V1_21_9("kz_typing_1_21_9", 69, 74, 773, 773, "rendertype_text"),
        V1_21_11("kz_typing_1_21_11", 75, 83, 774, 774, "rendertype_text"),
        V26_1("kz_typing_26_1", 84, 87, 775, 775, "rendertype_text"),
        V26_2("kz_typing_26_2", 88, 96, 776, 776, "text"),
        V26_3("kz_typing_26_3", 97, 99, 777, 777, "text");

        final String dir, text;
        final int min, max, from, to;

        Style(String dir, int min, int max, int from, int to, String text) {
            this.dir = dir; this.min = min; this.max = max; this.from = from; this.to = to; this.text = text;
        }

        private boolean since(Style s) { return compareTo(s) >= 0; }

        /** Values come one by one ("uniform float GameTime"), not in blocks */
        boolean loose() { return !since(V1_21_6); }
        /** Each shader has a list of its values beside it */
        boolean listed() { return !since(V1_21_5); }
        /** The camera's spot is the sign, not the time */
        boolean camera() { return since(V1_21_11); }
        /** Attributes with numbers, #include */
        boolean modern() { return since(V26_3); }
        /** Items in a window are drawn on their own, not as part of a picture: the one in the window needs an empty model */
        boolean itemShows() { return !since(V1_21_6); }

        /** Null for a version without shaders */
        static Style of(int protocol) {
            for (Style s : values()) if (protocol >= s.from && protocol <= s.to) return s;
            return null;
        }
    }

    /* ───────────── the sign ───────────── */

    private static final double STEPS = 512;
    private static final double[] ENDS = {0.3141, 0.2718, 0.5772};

    /** The nearest marked spot below v */
    static Vector mark(Vector v) {
        // the shader sees (block - position): the fraction counts from the other side
        return new Vector(end(v.getX(), ENDS[0]), end(v.getY(), ENDS[1]), end(v.getZ(), ENDS[2]));
    }

    private static double end(double v, double e) { return (Math.floor(v * STEPS) + 1 - e) / STEPS; }

    /** GameTime is 0 without a world: a player who is thrown off the server while typing still sees the game's message */
    private static String sign(Style v) {
        return v.camera() ? """
                bool kz_typing() {
                    vec3 f = abs(fract(CameraOffset * 512.0) - vec3(0.3141, 0.2718, 0.5772));
                    return GameTime > 0.0 && max(f.x, max(f.y, f.z)) < 0.004;
                }
                """ : """
                bool kz_typing() {
                    return GameTime < 0.0;
                }
                """;
    }

    /* ───────────── shaders of the screen ───────────── */

    private static String version(Style v) { return v.since(Style.V1_21_9) ? "#version 330\n" : "#version 150\n"; }

    /** The values the screen's shaders use, as this version hands them over */
    private static String values(Style v) {
        if (v.loose()) return "uniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\nuniform float GameTime;\n\n";
        String transforms = v.modern() ? "    mat4 ModelViewMat;\n    mat4 TextureMat;\n    vec4 ColorModulator;\n    vec3 ModelOffset;\n"
                : "    mat4 ModelViewMat;\n    vec4 ColorModulator;\n    vec3 ModelOffset;\n    mat4 TextureMat;\n" + (v.camera() ? "" : "    float LineWidth;\n");
        String globals = v.modern() ? "    ivec3 CameraBlockPos;\n    float GlintAlpha;\n    vec3 CameraOffset;\n    float GameTime;\n    vec2 ScreenSize;\n    int MenuBlurRadius;\n    int UseRgss;\n"
                : v.camera() ? "    ivec3 CameraBlockPos;\n    vec3 CameraOffset;\n    vec2 ScreenSize;\n    float GlintAlpha;\n    float GameTime;\n    int MenuBlurRadius;\n    int UseRgss;\n"
                : "    vec2 ScreenSize;\n    float GlintAlpha;\n    float GameTime;\n    int MenuBlurRadius;\n";
        return "layout(std140) uniform DynamicTransforms {\n" + transforms + "};\nlayout(std140) uniform Projection {\n    mat4 ProjMat;\n};\nlayout(std140) uniform Globals {\n" + globals + "};\n\n";
    }

    /** Outside of the view, all corners on one spot: nothing is drawn */
    private static final String GONE = "vec4(2.0, 2.0, 2.0, 1.0)";

    /** A shader for plain areas (Position, Color) or pictures (Position, UV0, Color). flat: also used in the world, where nothing changes */
    private static String screen(Style v, boolean flat, String... in) {
        StringBuilder b = new StringBuilder(version(v));
        if (v.modern()) b.append("#extension GL_ARB_separate_shader_objects : require\n");
        b.append('\n').append(values(v)).append(sign(v)).append('\n');
        String outs = "", sets = "";
        int o = 0;
        for (int i = 0; i < in.length; i++) {
            b.append(v.modern() ? "layout(location = " + i + ") " : "").append("in ").append(in[i]).append(";\n");
            if (in[i].endsWith("Position")) continue;
            boolean uv = in[i].endsWith("UV0");
            outs += (v.modern() ? "layout(location = " + o++ + ") " : "") + "out " + (uv ? "vec2 texCoord0" : "vec4 vertexColor") + ";\n";
            sets += uv ? "    texCoord0 = UV0;\n" : "    vertexColor = Color;\n";
        }
        return b.append('\n').append(outs).append("\nvoid main() {\n    gl_Position = ").append(flat ? "ProjMat[3][3] == 1.0 && " : "")
                .append("kz_typing() ? ").append(GONE).append(" : ProjMat * ModelViewMat * vec4(Position, 1.0);\n").append(sets).append("}\n").toString();
    }

    private static final String UNIT = "[ 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0 ]";
    private static final String TIME = "{ \"name\": \"GameTime\", \"type\": \"float\", \"count\": 1, \"values\": [ 0.0 ] }";

    /** Up to 1.21.4: the list of values beside a shader, with the time in it */
    private static String list(Style v, String shader, int samplers, String more) {
        String name = (v == Style.V1_21 ? "" : "minecraft:core/") + shader;
        StringBuilder b = new StringBuilder("{\n    \"vertex\": \"" + name + "\",\n    \"fragment\": \"" + name + "\",\n    \"samplers\": [");
        for (int i = 0; i < samplers; i++) b.append(i == 0 ? "\n" : ",\n").append("        { \"name\": \"Sampler").append(i * 2).append("\" }");
        return b.append("\n    ],\n    \"uniforms\": [\n        { \"name\": \"ModelViewMat\", \"type\": \"matrix4x4\", \"count\": 16, \"values\": ").append(UNIT)
                .append(" },\n        { \"name\": \"ProjMat\", \"type\": \"matrix4x4\", \"count\": 16, \"values\": ").append(UNIT)
                .append(" },\n        { \"name\": \"ColorModulator\", \"type\": \"float\", \"count\": 4, \"values\": [ 1.0, 1.0, 1.0, 1.0 ] },\n")
                .append(more).append("        ").append(TIME).append("\n    ]\n}\n").toString();
    }

    private static final String FOG = """
                    { "name": "FogStart", "type": "float", "count": 1, "values": [ 0.0 ] },
                    { "name": "FogEnd", "type": "float", "count": 1, "values": [ 1.0 ] },
                    { "name": "FogColor", "type": "float", "count": 4, "values": [ 0.0, 0.0, 0.0, 0.0 ] },
                    { "name": "FogShape", "type": "int", "count": 1, "values": [ 0 ] },
            """;

    /* ───────────── texts ───────────── */

    /**
     * The game's text shader (or another pack's version of it, which then keeps what it does) with texts of the screen
     * left out while the player types. Those are known by their flat projection.
     */
    static String text(Style v, String shader) {
        int at = shader.lastIndexOf('}');
        String s = shader.substring(0, at) + "\nif (ProjMat[3][3] == 1.0 && kz_typing()) gl_Position = " + GONE + ";\n}\n";
        int main = s.indexOf("void main()");
        int line = Math.max(s.lastIndexOf('\n', main) + 1, 0);
        // written on one line with its declarations: put it right before main
        int before = s.substring(line, main).isBlank() ? line : main;
        String has = s.substring(0, before);
        String time = v.loose() ? has.contains("uniform float GameTime") ? "" : "uniform float GameTime;\n"
                : has.contains("globals.glsl") ? "" : (v.modern() ? "#include" : "#moj_import") + " <minecraft:globals.glsl>\n";
        return has + "\n" + time + sign(v) + s.substring(before);
    }

    /** The text shaders of the game, one for each style; with the locked field of view of {@link FovLockPack} where it has one */
    static Map<Style, String> ownTexts() {
        Map<Style, String> m = new EnumMap<>(Style.class);
        for (Style v : Style.values()) m.put(v, v.loose() ? TEXT_LOOSE.replace("FOG_FILE", v == Style.V1_21 ? "fog.glsl" : "minecraft:fog.glsl") : version(v) + TEXT_BLOCKS);
        m.put(Style.V26_1, FovLockPack.RENDERTYPE_TEXT_VSH);
        m.put(Style.V26_2, FovLockPack.TEXT_VSH_262);
        m.put(Style.V26_3, TEXT_MODERN);
        return m;
    }

    private static final String TEXT_LOOSE = """
            #version 150

            #moj_import <FOG_FILE>

            in vec3 Position;
            in vec4 Color;
            in vec2 UV0;
            in ivec2 UV2;

            uniform sampler2D Sampler2;

            uniform mat4 ModelViewMat;
            uniform mat4 ProjMat;
            uniform int FogShape;

            out float vertexDistance;
            out vec4 vertexColor;
            out vec2 texCoord0;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

                vertexDistance = fog_distance(Position, FogShape);
                vertexColor = Color * texelFetch(Sampler2, UV2 / 16, 0);
                texCoord0 = UV0;
            }
            """;

    /** 1.21.6 to 1.21.11 */
    private static final String TEXT_BLOCKS = """

            #moj_import <minecraft:fog.glsl>
            #moj_import <minecraft:dynamictransforms.glsl>
            #moj_import <minecraft:projection.glsl>

            in vec3 Position;
            in vec4 Color;
            in vec2 UV0;
            in ivec2 UV2;

            uniform sampler2D Sampler2;

            out float sphericalVertexDistance;
            out float cylindricalVertexDistance;
            out vec4 vertexColor;
            out vec2 texCoord0;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

                if (ProjMat[3][3] == 0.0 && UV2 == ivec2(240, 224) && abs(ProjMat[1][1]) > 0.001) {
                    gl_Position.xy *= (1.428148 / ProjMat[1][1]);
                    sphericalVertexDistance = 0.0;
                    cylindricalVertexDistance = 0.0;
                    vertexColor = Color * texelFetch(Sampler2, ivec2(15, 15), 0);
                } else {
                    sphericalVertexDistance = fog_spherical_distance(Position);
                    cylindricalVertexDistance = fog_cylindrical_distance(Position);
                    vertexColor = Color * texelFetch(Sampler2, UV2 / 16, 0);
                }
                texCoord0 = UV0;
            }
            """;

    private static final String TEXT_MODERN = """
            #version 330
            #extension GL_ARB_separate_shader_objects : require

            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
            #include <minecraft:fog.glsl>
            #include <minecraft:sample_lightmap.glsl>
            #endif

            #include <minecraft:dynamictransforms.glsl>
            #include <minecraft:projection.glsl>

            layout(location = 0) in vec3 Position;
            layout(location = 1) in vec4 Color;
            layout(location = 2) in vec2 UV0;
            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
            layout(location = 3) in ivec2 UV2;
            #endif

            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
            uniform sampler2D Sampler2;
            layout(location = 0) out float sphericalVertexDistance;
            layout(location = 1) out float cylindricalVertexDistance;
            #endif

            layout(location = 2) out vec4 vertexColor;
            layout(location = 3) out vec2 texCoord0;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
                sphericalVertexDistance = fog_spherical_distance(Position);
                cylindricalVertexDistance = fog_cylindrical_distance(Position);
                vertexColor = Color * sample_lightmap(Sampler2, UV2);
            #else
                vertexColor = Color;
            #endif
                texCoord0 = UV0;
            }
            """;

    /* ───────────── the item in the window ───────────── */

    /** Item model without anything to see (1.21.2 and newer), and the number that gives it to a disc fragment in 1.21 */
    static final String NO_MODEL = "kaizercore:none";
    static final int NO_MODEL_DATA = 7341;

    private static void item(Style v, Map<String, String> m) {
        String a = v.dir + "/assets/";
        m.put(a + "kaizercore/models/item/none.json", "{\"textures\":{},\"elements\":[]}\n");
        if (v == Style.V1_21) {
            m.put(a + "minecraft/models/item/disc_fragment_5.json", "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"minecraft:item/disc_fragment_5\"},"
                    + "\"overrides\":[{\"predicate\":{\"custom_model_data\":" + NO_MODEL_DATA + "},\"model\":\"kaizercore:item/none\"}]}\n");
        } else {
            m.put(a + "kaizercore/items/none.json", "{\"model\":{\"type\":\"minecraft:empty\"}}\n");
        }
    }

    /* ───────────── files ───────────── */

    static Map<String, String> files(Map<Style, String> texts) {
        Map<String, String> m = new LinkedHashMap<>();
        StringBuilder entries = new StringBuilder();
        for (Style v : Style.values()) {
            entries.append(entries.isEmpty() ? "" : ",").append("{\"directory\":\"").append(v.dir).append("\",\"formats\":[").append(v.min).append(',').append(v.max)
                    .append("],\"min_format\":").append(v.min).append(",\"max_format\":").append(v.max).append('}');
            String core = v.dir + "/assets/minecraft/shaders/core/";
            String area = screen(v, false, "vec3 Position", "vec4 Color");
            if (v == Style.V1_21) {
                for (String n : new String[]{"rendertype_gui", "rendertype_gui_overlay", "rendertype_gui_text_highlight"}) {
                    m.put(core + n + ".vsh", area);
                    m.put(core + n + ".json", list(v, n, 0, ""));
                }
                m.put(core + "position_tex.vsh", screen(v, true, "vec3 Position", "vec2 UV0"));
                m.put(core + "position_tex.json", list(v, "position_tex", 1, ""));
            } else {
                m.put(core + "gui.vsh", area);
                if (v.listed()) {
                    for (String n : new String[]{"rendertype_gui", "rendertype_gui_overlay", "rendertype_gui_text_highlight"}) m.put(core + n + ".json", list(v, "gui", 0, ""));
                }
            }
            m.put(core + "position_tex_color.vsh", screen(v, v.loose(), "vec3 Position", "vec2 UV0", "vec4 Color"));
            if (v.listed()) {
                m.put(core + "position_tex_color.json", list(v, "position_tex_color", 1, ""));
                m.put(core + "rendertype_text.json", list(v, "rendertype_text", 2, FOG));
            }
            m.put(core + v.text + ".vsh", text(v, texts.get(v)));
            if (v.itemShows()) item(v, m);
        }
        m.put("pack.mcmeta", "{\"pack\":{\"pack_format\":88,\"min_format\":34,\"max_format\":104,\"supported_formats\":[34,104],\"description\":\"KaizerCore: typing in menus\"},"
                + "\"overlays\":{\"entries\":[" + entries + "]}}\n");
        return m;
    }

    static void write(Path dir, Map<Style, String> texts) throws IOException {
        for (Map.Entry<String, String> en : files(texts).entrySet()) {
            Path p = dir.resolve(en.getKey());
            Files.createDirectories(p.getParent());
            Files.writeString(p, en.getValue(), StandardCharsets.UTF_8);
        }
    }
}
