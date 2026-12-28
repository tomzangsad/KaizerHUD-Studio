package kz.kaizercore;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * How much room there is in front of a hologram menu's camera. The menu is part of the world, so a block between
 * the camera and the menu covers it. A menu that is closer and smaller by the same factor looks the same on the
 * screen, so it can always be put in front of the nearest block.
 */
final class ViewSpace {

    private ViewSpace() {}

    /**
     * Distance along the view at which the first box enters the view, or {@code max} when none does before that.
     *
     * @param boxes {minX, minY, minZ, maxX, maxY, maxZ} in the world
     * @param fx    level view direction (length 1), as {@code fz}
     * @param halfW half the width of the view one block ahead, {@code halfH} half its height
     */
    static double free(List<double[]> boxes, double camX, double camY, double camZ, double fx, double fz,
                       double halfW, double halfH, double max) {
        double best = max;
        double[][] c = new double[8][];
        for (double[] b : boxes) {
            if (camX >= b[0] && camX <= b[3] && camY >= b[1] && camY <= b[4] && camZ >= b[2] && camZ <= b[5]) return 0;
            for (int i = 0; i < 8; i++) {
                double x = b[(i & 1) == 0 ? 0 : 3] - camX, y = b[(i & 2) == 0 ? 1 : 4] - camY, z = b[(i & 4) == 0 ? 2 : 5] - camZ;
                c[i] = new double[]{-x * fz + z * fx, y, x * fx + z * fz};   // right, up, ahead
            }
            // the nearest visible point of a box lies on one of its faces, at a corner of the part inside the view
            for (int[] face : FACES) {
                List<double[]> poly = new ArrayList<>(8);
                for (int i : face) poly.add(c[i]);
                for (int side = 0; side < 4 && !poly.isEmpty(); side++) poly = clip(poly, side, halfW, halfH);
                for (double[] p : poly) best = Math.min(best, Math.max(0, p[2]));
            }
        }
        return best;
    }

    private static final int[][] FACES = {{0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 5, 7, 6}};

    /** The part of a flat polygon on the inner side of one of the four planes around the view */
    private static List<double[]> clip(List<double[]> in, int side, double halfW, double halfH) {
        List<double[]> out = new ArrayList<>(in.size() + 1);
        double[] prev = in.get(in.size() - 1);
        double dp = inside(prev, side, halfW, halfH);
        for (double[] cur : in) {
            double dc = inside(cur, side, halfW, halfH);
            if (dc >= 0 != dp >= 0) {
                double t = dp / (dp - dc);
                out.add(new double[]{prev[0] + (cur[0] - prev[0]) * t, prev[1] + (cur[1] - prev[1]) * t, prev[2] + (cur[2] - prev[2]) * t});
            }
            if (dc >= 0) out.add(cur);
            prev = cur;
            dp = dc;
        }
        return out;
    }

    private static double inside(double[] p, int side, double halfW, double halfH) {
        return switch (side) {
            case 0 -> halfW * p[2] - p[0];
            case 1 -> halfW * p[2] + p[0];
            case 2 -> halfH * p[2] - p[1];
            default -> halfH * p[2] + p[1];
        };
    }

    /** The visible blocks around the view from {@code eye} up to {@code reach} blocks ahead, as boxes */
    static List<double[]> boxes(World world, Vector eye, Vector f, Vector r, double halfW, double halfH, double reach) {
        double sideX = Math.abs(r.getX()) * halfW * reach, sideZ = Math.abs(r.getZ()) * halfW * reach, up = halfH * reach;
        double endX = eye.getX() + f.getX() * reach, endZ = eye.getZ() + f.getZ() * reach;
        int x0 = floor(Math.min(eye.getX(), endX - sideX)), x1 = floor(Math.max(eye.getX(), endX + sideX));
        int z0 = floor(Math.min(eye.getZ(), endZ - sideZ)), z1 = floor(Math.max(eye.getZ(), endZ + sideZ));
        // the far edge reaches to both sides of its middle, also where the eye is the outermost point
        x0 = Math.min(x0, floor(endX - sideX)); x1 = Math.max(x1, floor(endX + sideX));
        z0 = Math.min(z0, floor(endZ - sideZ)); z1 = Math.max(z1, floor(endZ + sideZ));
        int y0 = Math.max(world.getMinHeight(), floor(eye.getY() - up)), y1 = Math.min(world.getMaxHeight() - 1, floor(eye.getY() + up));
        boolean diving = world.getBlockAt(floor(eye.getX()), floor(eye.getY()), floor(eye.getZ())).isLiquid();
        List<double[]> out = new ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            for (int y = y0; y <= y1; y++) add(out, world.getBlockAt(x, y, z), diving);
        }
        return out;
    }

    private static void add(List<double[]> out, Block b, boolean diving) {
        Material m = b.getType();
        if (m.isAir() || m == Material.BARRIER || m == Material.LIGHT || m == Material.STRUCTURE_VOID) return;
        int x = b.getX(), y = b.getY(), z = b.getZ();
        if (b.isLiquid()) {
            if (!diving) out.add(new double[]{x, y, z, x + 1, y + 1, z + 1});
            return;
        }
        // stairs, walls, …: their parts. A fence is 1.5 high to walk against but only 1 to look at.
        Collection<BoundingBox> parts = b.getCollisionShape().getBoundingBoxes();
        if (parts.size() > 1) {
            for (BoundingBox p : parts) {
                out.add(new double[]{x + p.getMinX(), y + p.getMinY(), z + p.getMinZ(), x + p.getMaxX(), y + Math.min(1, p.getMaxY()), z + p.getMaxZ()});
            }
            return;
        }
        BoundingBox o = b.getBoundingBox();
        if (o.getVolume() <= 0) return;
        // plants are drawn wider than their outline
        if (parts.isEmpty() && o.getWidthX() >= 0.5 && o.getWidthZ() >= 0.5) out.add(new double[]{x, y, z, x + 1, Math.max(y + 1, o.getMaxY()), z + 1});
        else out.add(new double[]{o.getMinX(), o.getMinY(), o.getMinZ(), o.getMaxX(), o.getMaxY(), o.getMaxZ()});
    }

    private static int floor(double v) { return (int) Math.floor(v); }
}
