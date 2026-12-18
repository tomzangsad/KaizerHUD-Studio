package kz.kaizercore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generates a lightweight vanilla Resource Pack containing FOV-Lock Core Shaders.
 *
 * <p>Only vertices belonging to 3D perspective displays marked with {@code Brightness(15, 14)}
 * ({@code UV2 == ivec2(240, 224)}) have their clip-space XY rescaled to a fixed 70 deg vertical FOV
 * ({@code cot(35 deg) = 1.428148}). World entities, signs, nametags, 2D HUD, and menus with
 * {@code fov-lock: false} remain completely untouched.</p>
 */
final class FovLockPack {

    // Capped at max_format 96 (MC 26.2) because MC 26.3+ (pack format 97+) switched to ShaderC (#include + explicit layout locations)
    private static final String PACK_MCMETA =
            "{\"pack\":{\"pack_format\":46,\"min_format\":34,\"max_format\":96,\"description\":\"KaizerCore FOV-Lock UI Core Shaders\"}}\n";

    // Minecraft 26.2+ (resource pack format 88+)
    private static final String TEXT_VSH_262 = """
            #version 330

            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
            #moj_import <minecraft:fog.glsl>
            #moj_import <minecraft:sample_lightmap.glsl>
            #endif

            #moj_import <minecraft:dynamictransforms.glsl>
            #moj_import <minecraft:projection.glsl>

            in vec3 Position;
            in vec4 Color;
            in vec2 UV0;
            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
            in ivec2 UV2;
            #endif

            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
            uniform sampler2D Sampler2;
            out float sphericalVertexDistance;
            out float cylindricalVertexDistance;
            #endif

            out vec4 vertexColor;
            out vec2 texCoord0;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

            #if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
                if (ProjMat[3][3] == 0.0 && UV2 == ivec2(240, 224) && abs(ProjMat[1][1]) > 0.001) {
                    gl_Position.xy *= (1.428148 / ProjMat[1][1]);
                    sphericalVertexDistance = 0.0;
                    cylindricalVertexDistance = 0.0;
                    vertexColor = Color * sample_lightmap(Sampler2, ivec2(240, 240));
                } else {
                    sphericalVertexDistance = fog_spherical_distance(Position);
                    cylindricalVertexDistance = fog_cylindrical_distance(Position);
                    vertexColor = Color * sample_lightmap(Sampler2, UV2);
                }
            #else
                vertexColor = Color;
            #endif
                texCoord0 = UV0;
            }
            """;

    private static final String TEXT_BG_VSH_262 = """
            #version 330

            #ifndef IS_SEE_THROUGH
            #moj_import <minecraft:fog.glsl>
            #moj_import <minecraft:sample_lightmap.glsl>
            #endif

            #moj_import <minecraft:dynamictransforms.glsl>
            #moj_import <minecraft:projection.glsl>

            in vec3 Position;
            in vec4 Color;
            #ifndef IS_SEE_THROUGH
            in ivec2 UV2;
            uniform sampler2D Sampler2;
            out float sphericalVertexDistance;
            out float cylindricalVertexDistance;
            #endif

            out vec4 vertexColor;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

            #ifndef IS_SEE_THROUGH
                if (ProjMat[3][3] == 0.0 && UV2 == ivec2(240, 224) && abs(ProjMat[1][1]) > 0.001) {
                    gl_Position.xy *= (1.428148 / ProjMat[1][1]);
                    sphericalVertexDistance = 0.0;
                    cylindricalVertexDistance = 0.0;
                    vertexColor = Color * sample_lightmap(Sampler2, ivec2(240, 240));
                } else {
                    sphericalVertexDistance = fog_spherical_distance(Position);
                    cylindricalVertexDistance = fog_cylindrical_distance(Position);
                    vertexColor = Color * sample_lightmap(Sampler2, UV2);
                }
            #else
                vertexColor = Color;
            #endif
            }
            """;

    // Minecraft 26.1+ (resource pack format 84+)
    private static final String ITEM_VSH = """
            #version 330

            #moj_import <minecraft:light.glsl>
            #moj_import <minecraft:fog.glsl>
            #moj_import <minecraft:dynamictransforms.glsl>
            #moj_import <minecraft:projection.glsl>
            #moj_import <minecraft:sample_lightmap.glsl>

            in vec3 Position;
            in vec4 Color;
            in vec2 UV0;
            in ivec2 UV1;
            in ivec2 UV2;
            in vec3 Normal;

            uniform sampler2D Sampler1;
            uniform sampler2D Sampler2;

            out float sphericalVertexDistance;
            out float cylindricalVertexDistance;
            out vec4 vertexColor;
            out vec4 lightMapColor;
            out vec4 overlayColor;

            out vec2 texCoord0;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

                bool fovLock = ProjMat[3][3] == 0.0 && UV2 == ivec2(240, 224) && abs(ProjMat[1][1]) > 0.001;
                if (fovLock) {
                    gl_Position.xy *= (1.428148 / ProjMat[1][1]);
                    sphericalVertexDistance = 0.0;
                    cylindricalVertexDistance = 0.0;
                } else {
                    sphericalVertexDistance = fog_spherical_distance(Position);
                    cylindricalVertexDistance = fog_cylindrical_distance(Position);
                }

                vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
                lightMapColor = sample_lightmap(Sampler2, fovLock ? ivec2(240, 240) : UV2);
                overlayColor = texelFetch(Sampler1, UV1, 0);

                texCoord0 = UV0;
            }
            """;

    // Minecraft 1.21.9+ / 26.1+ / 26.2+
    private static final String ENTITY_VSH = """
            #version 330

            #if defined(PER_FACE_LIGHTING) || !defined(NO_CARDINAL_LIGHTING)
            #moj_import <minecraft:light.glsl>
            #endif
            #moj_import <minecraft:fog.glsl>
            #moj_import <minecraft:dynamictransforms.glsl>
            #moj_import <minecraft:projection.glsl>
            #moj_import <minecraft:sample_lightmap.glsl>

            in vec3 Position;
            in vec4 Color;
            in vec2 UV0;
            in ivec2 UV1;
            in ivec2 UV2;
            in vec3 Normal;

            #ifndef NO_OVERLAY
            uniform sampler2D Sampler1;
            #endif

            #ifndef EMISSIVE
            uniform sampler2D Sampler2;
            #endif

            out float sphericalVertexDistance;
            out float cylindricalVertexDistance;

            #ifdef PER_FACE_LIGHTING
            out vec4 vertexPerFaceColorBack;
            out vec4 vertexPerFaceColorFront;
            #else
            out vec4 vertexColor;
            #endif

            #ifndef EMISSIVE
            out vec4 lightMapColor;
            #endif

            #ifndef NO_OVERLAY
            out vec4 overlayColor;
            #endif

            out vec2 texCoord0;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

                bool fovLock = ProjMat[3][3] == 0.0 && UV2 == ivec2(240, 224) && abs(ProjMat[1][1]) > 0.001;
                if (fovLock) {
                    gl_Position.xy *= (1.428148 / ProjMat[1][1]);
                    sphericalVertexDistance = 0.0;
                    cylindricalVertexDistance = 0.0;
                } else {
                    sphericalVertexDistance = fog_spherical_distance(Position);
                    cylindricalVertexDistance = fog_cylindrical_distance(Position);
                }

            #ifdef PER_FACE_LIGHTING
                vec2 light = minecraft_compute_light(Light0_Direction, Light1_Direction, Normal);
                vertexPerFaceColorBack = minecraft_mix_light_separate(-light, Color);
                vertexPerFaceColorFront = minecraft_mix_light_separate(light, Color);
            #elif defined(NO_CARDINAL_LIGHTING)
                vertexColor = Color;
            #else
                vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
            #endif

            #ifndef EMISSIVE
                lightMapColor = sample_lightmap(Sampler2, fovLock ? ivec2(240, 240) : UV2);
            #endif

            #ifndef NO_OVERLAY
                overlayColor = texelFetch(Sampler1, UV1, 0);
            #endif

                texCoord0 = UV0;

            #ifdef APPLY_TEXTURE_MATRIX
                texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
            #endif
            }
            """;

    // Minecraft 1.21.6 - 26.1
    private static final String RENDERTYPE_TEXT_VSH = """
            #version 330

            #moj_import <minecraft:fog.glsl>
            #moj_import <minecraft:dynamictransforms.glsl>
            #moj_import <minecraft:projection.glsl>
            #moj_import <minecraft:sample_lightmap.glsl>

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
                    vertexColor = Color * sample_lightmap(Sampler2, ivec2(240, 240));
                } else {
                    sphericalVertexDistance = fog_spherical_distance(Position);
                    cylindricalVertexDistance = fog_cylindrical_distance(Position);
                    vertexColor = Color * sample_lightmap(Sampler2, UV2);
                }
                texCoord0 = UV0;
            }
            """;

    private static final String RENDERTYPE_TEXT_BG_VSH = """
            #version 330

            #moj_import <minecraft:fog.glsl>
            #moj_import <minecraft:dynamictransforms.glsl>
            #moj_import <minecraft:projection.glsl>
            #moj_import <minecraft:sample_lightmap.glsl>

            in vec3 Position;
            in vec4 Color;
            in ivec2 UV2;

            uniform sampler2D Sampler2;

            out float sphericalVertexDistance;
            out float cylindricalVertexDistance;
            out vec4 vertexColor;

            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

                if (ProjMat[3][3] == 0.0 && UV2 == ivec2(240, 224) && abs(ProjMat[1][1]) > 0.001) {
                    gl_Position.xy *= (1.428148 / ProjMat[1][1]);
                    sphericalVertexDistance = 0.0;
                    cylindricalVertexDistance = 0.0;
                    vertexColor = Color * sample_lightmap(Sampler2, ivec2(240, 240));
                } else {
                    sphericalVertexDistance = fog_spherical_distance(Position);
                    cylindricalVertexDistance = fog_cylindrical_distance(Position);
                    vertexColor = Color * sample_lightmap(Sampler2, UV2);
                }
            }
            """;

    private FovLockPack() {}

    static Map<String, String> files() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("pack.mcmeta", PACK_MCMETA);
        m.put("assets/minecraft/shaders/core/text.vsh", TEXT_VSH_262);
        m.put("assets/minecraft/shaders/core/text_background.vsh", TEXT_BG_VSH_262);
        m.put("assets/minecraft/shaders/core/item.vsh", ITEM_VSH);
        m.put("assets/minecraft/shaders/core/entity.vsh", ENTITY_VSH);
        m.put("assets/minecraft/shaders/core/rendertype_text.vsh", RENDERTYPE_TEXT_VSH);
        m.put("assets/minecraft/shaders/core/rendertype_text_background.vsh", RENDERTYPE_TEXT_BG_VSH);
        return m;
    }

    static void writePack(Path targetDir) throws IOException {
        for (Map.Entry<String, String> en : files().entrySet()) {
            Path p = targetDir.resolve(en.getKey());
            Files.createDirectories(p.getParent());
            Files.writeString(p, en.getValue(), StandardCharsets.UTF_8);
        }
    }
}
