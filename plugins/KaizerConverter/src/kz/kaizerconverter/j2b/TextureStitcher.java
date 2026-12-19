package kz.kaizerconverter.j2b;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Packs multiple Minecraft item/block/bbmodel textures into a single power-of-2 Bedrock atlas PNG
 * (or a sequence of synchronized animation frames {@code f0..fN} when animated strip textures are present).
 */
public final class TextureStitcher {

    public record SpriteRect(String key, int x, int y, int width, int height) {}

    public record StitchedAtlas(
            BufferedImage image,
            int width,
            int height,
            Map<String, SpriteRect> sprites,
            List<BufferedImage> frames,
            int frametimeTicks
    ) {
        public StitchedAtlas(BufferedImage image, int width, int height, Map<String, SpriteRect> sprites) {
            this(image, width, height, sprites, List.of(image), 2);
        }

        public int frameCount() {
            return frames == null || frames.isEmpty() ? 1 : frames.size();
        }

        public boolean isAnimated() {
            return frameCount() > 1;
        }

        public byte[] toPngBytes() throws IOException {
            return toPngBytes(image);
        }

        public byte[] framePngBytes(int idx) throws IOException {
            return toPngBytes(frames.get(idx));
        }

        private static byte[] toPngBytes(BufferedImage img) throws IOException {
            return CompactPngEncoder.encode(img);
        }
    }

    private record InputTex(BufferedImage raw, int frameW, int frameH, int frameCount, int frametime) {
        BufferedImage frame(int idx) {
            if (frameCount <= 1) return raw;
            int f = idx % frameCount;
            return raw.getSubimage(0, f * frameH, frameW, frameH);
        }
    }

    private static final int MAX_ANIM_FRAMES = 10;
    private final Map<String, InputTex> inputs = new LinkedHashMap<>();

    public void add(String key, BufferedImage img) {
        add(key, img, 2);
    }

    public void add(String key, BufferedImage img, int frametimeTicks) {
        if (key == null || img == null) return;
        if (inputs.containsKey(key)) return;
        int w = Math.max(1, img.getWidth());
        int h = Math.max(1, img.getHeight());
        int count = (h > w && (h % w == 0)) ? (h / w) : 1;
        int fh = count > 1 ? w : h;
        inputs.put(key, new InputTex(img, w, fh, count, Math.max(1, frametimeTicks)));
    }

    public boolean isEmpty() { return inputs.isEmpty(); }
    public int size() { return inputs.size(); }

    public StitchedAtlas stitch() {
        return stitch(true);
    }

    public StitchedAtlas stitch(boolean keepAnimationFrames) {
        if (inputs.isEmpty()) {
            BufferedImage empty = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            return new StitchedAtlas(empty, 16, 16, Map.of());
        }

        int rawMaxFrames = 1;
        int chosenFrametime = 2;
        if (keepAnimationFrames) {
            for (InputTex it : inputs.values()) {
                if (it.frameCount() > rawMaxFrames) {
                    rawMaxFrames = it.frameCount();
                    chosenFrametime = it.frametime();
                }
            }
        }
        int maxFrames;
        int effectiveFrametime;
        if (rawMaxFrames <= MAX_ANIM_FRAMES) {
            maxFrames = rawMaxFrames;
            effectiveFrametime = chosenFrametime;
        } else {
            // Evenly sample across the FULL animation cycle in <= MAX_ANIM_FRAMES frames (matches Desktop Rust atlas.rs!)
            int totalTicks = rawMaxFrames * Math.max(1, chosenFrametime);
            effectiveFrametime = Math.max(1, (int) Math.ceil((double) totalTicks / MAX_ANIM_FRAMES));
            maxFrames = Math.max(2, Math.min(MAX_ANIM_FRAMES, (totalTicks + effectiveFrametime - 1) / effectiveFrametime));
        }

        if (inputs.size() == 1) {
            Map.Entry<String, InputTex> only = inputs.entrySet().iterator().next();
            InputTex it = only.getValue();
            List<BufferedImage> fList = new ArrayList<>(maxFrames);
            for (int f = 0; f < maxFrames; f++) {
                int srcIdx = (rawMaxFrames <= MAX_ANIM_FRAMES)
                        ? f
                        : ((f * effectiveFrametime) / Math.max(1, it.frametime()));
                fList.add(it.frame(srcIdx));
            }
            return new StitchedAtlas(
                    fList.get(0),
                    it.frameW(),
                    it.frameH(),
                    Map.of(only.getKey(), new SpriteRect(only.getKey(), 0, 0, it.frameW(), it.frameH())),
                    fList,
                    effectiveFrametime
            );
        }

        List<Map.Entry<String, InputTex>> sorted = new ArrayList<>(inputs.entrySet());
        sorted.sort(Comparator.comparingInt((Map.Entry<String, InputTex> e) -> e.getValue().frameH()).reversed()
                .thenComparingInt(e -> -e.getValue().frameW()));

        long totalArea = 0;
        int maxW = 16;
        for (var e : sorted) {
            int w = e.getValue().frameW();
            int h = e.getValue().frameH();
            totalArea += (long) w * h;
            if (w > maxW) maxW = w;
        }
        int targetW = Math.min(2048, Math.max(maxW, (int) Math.ceil(Math.sqrt(totalArea * 1.15))));

        Map<String, SpriteRect> placed = new LinkedHashMap<>();
        int curX = 0, curY = 0, shelfH = 0, usedW = 0;
        for (var e : sorted) {
            int w = e.getValue().frameW();
            int h = e.getValue().frameH();
            if (curX > 0 && curX + w > targetW) {
                curX = 0;
                curY += shelfH;
                shelfH = 0;
            }
            if (w > targetW) targetW = w;
            placed.put(e.getKey(), new SpriteRect(e.getKey(), curX, curY, w, h));
            curX += w;
            if (curX > usedW) usedW = curX;
            if (h > shelfH) shelfH = h;
        }
        int atlasW = align4(Math.max(4, usedW));
        int atlasH = align4(Math.max(4, curY + shelfH));

        List<BufferedImage> frames = new ArrayList<>(maxFrames);
        for (int f = 0; f < maxFrames; f++) {
            BufferedImage out = new BufferedImage(atlasW, atlasH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            for (var e : placed.entrySet()) {
                SpriteRect r = e.getValue();
                InputTex it = inputs.get(e.getKey());
                int srcIdx = (rawMaxFrames <= MAX_ANIM_FRAMES)
                        ? f
                        : ((f * effectiveFrametime) / Math.max(1, it.frametime()));
                g.drawImage(it.frame(srcIdx), r.x(), r.y(), null);
            }
            g.dispose();
            frames.add(out);
        }
        return new StitchedAtlas(frames.get(0), atlasW, atlasH, placed, frames, effectiveFrametime);
    }

    private static int align4(int v) {
        int a = (v + 3) & ~3;
        return Math.max(4, a);
    }
}
