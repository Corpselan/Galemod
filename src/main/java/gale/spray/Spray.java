package gale.spray;

import net.minecraft.block.Block;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * One photo on blocks, thrown straight onto them like a slide: it starts in the plane of the face it was sprayed on, and
 * where the ground or wall steps up or down (up to depth blocks) that part lies on the higher or lower face. Where there
 * is nothing within depth (the wall ends, a hole goes through) there is no photo.
 *
 * <p>In the plane, positions are (a, b): (x, z) on floors and ceilings, (z, y) on east and west walls, (x, y) on north
 * and south ones.</p>
 */
public final class Spray {
    /** how far in front of the blocks it is drawn */
    private static final double LIFT = 0.002;
    private static final double SAME = 0.003;

    final SprayImages.Photo photo;
    final long born = System.currentTimeMillis();
    final Vec3 center;
    private final EnumFacing face;
    private final BlockPos block;
    private final double plane, depth;
    // the photo's corners: a, b, u, v each
    private final double[][] corners = new double[4][];
    private List<Piece> pieces = new ArrayList<>();

    /** The part of the photo on one block: x, y, z (from the centre), u, v for each corner, and the light there. */
    private static final class Piece {
        final double[][] points;
        final int skyLight, blockLight;

        Piece(double[][] points, int light) {
            this.points = points;
            this.skyLight = light >> 16 & 0xFFFF;
            this.blockLight = light & 0xFFFF;
        }
    }

    /**
     * @param hit  where the player aims, on that face of that block
     * @param yaw  where the player looks: on floors and ceilings the photo is upright for them
     * @param size the photo's longest side, in blocks
     * @param grid line it up with the blocks
     * @param depth how many blocks higher or lower it may lie than where it was sprayed
     */
    Spray(SprayImages.Photo photo, BlockPos block, EnumFacing face, Vec3 hit, float yaw, double size, boolean grid, double depth) {
        this.photo = photo;
        this.block = block;
        this.face = face;
        this.depth = depth;
        double aspect = photo.aspect();
        double w = aspect >= 1 ? size : size * aspect, h = aspect >= 1 ? size / aspect : size;

        // the photo's right and up in the plane
        double ra, rb, ua, ub;
        if (face.getAxis() == EnumFacing.Axis.Y) {
            double rad = Math.toRadians(grid ? Math.round(yaw / 90f) * 90f : yaw);
            double fx = -Math.sin(rad), fz = Math.cos(rad), s = face == EnumFacing.UP ? 1 : -1;
            ra = -fz;
            rb = fx;
            ua = fx * s;
            ub = fz * s;
            plane = hit.yCoord;
        } else {
            boolean x = face.getAxis() == EnumFacing.Axis.X;
            ra = x ? -face.getFrontOffsetX() : face.getFrontOffsetZ();
            rb = 0;
            ua = 0;
            ub = 1;
            plane = x ? hit.xCoord : hit.zCoord;
        }
        double a = a(hit), b = b(hit);
        if (grid) {
            a = snap(a, Math.abs(ra) * w + Math.abs(ua) * h);
            b = snap(b, Math.abs(rb) * w + Math.abs(ub) * h);
        }
        center = at(a, b, plane);
        for (int i = 0; i < 4; i++) {
            double u = i == 1 || i == 2 ? 1 : 0, v = i >= 2 ? 1 : 0;
            double right = (u - 0.5) * w, up = (0.5 - v) * h;
            corners[i] = new double[]{ a + ra * right + ua * up, b + rb * right + ub * up, u, v };
        }
    }

    /** The middle of a block when the photo covers an odd number of them, else the line between two. */
    private static double snap(double v, double extent) {
        return Math.max(1, Math.round(extent)) % 2 == 1 ? Math.floor(v) + 0.5 : Math.round(v);
    }

    private double a(Vec3 v) { return face.getAxis() == EnumFacing.Axis.X ? v.zCoord : v.xCoord; }

    private double b(Vec3 v) { return face.getAxis() == EnumFacing.Axis.Y ? v.zCoord : v.yCoord; }

    private Vec3 at(double a, double b, double side) {
        switch (face.getAxis()) {
            case X: return new Vec3(side, b, a);
            case Y: return new Vec3(a, side, b);
            default: return new Vec3(a, b, side);
        }
    }

    private BlockPos cell(int a, int b) {
        switch (face.getAxis()) {
            case X: return new BlockPos(block.getX(), b, a);
            case Y: return new BlockPos(a, block.getY(), b);
            default: return new BlockPos(a, b, block.getZ());
        }
    }

    /** How many block faces it lies on now. */
    public int pieces() { return pieces.size(); }

    public EnumFacing face() { return face; }

    /** Cuts the photo to the block faces as they are now. False when none is left (all broken): the spray is over. */
    boolean update(World world) {
        double minA = Double.MAX_VALUE, minB = Double.MAX_VALUE, maxA = -Double.MAX_VALUE, maxB = -Double.MAX_VALUE;
        for (double[] c : corners) {
            minA = Math.min(minA, c[0]);
            maxA = Math.max(maxA, c[0]);
            minB = Math.min(minB, c[1]);
            maxB = Math.max(maxB, c[1]);
        }
        List<Piece> out = new ArrayList<>();
        boolean loaded = true;
        for (int a = (int) Math.floor(minA); a < maxA; a++)
            for (int b = (int) Math.floor(minB); b < maxB; b++) loaded &= column(world, a, b, out);
        pieces = out;
        return !loaded || !out.isEmpty();
    }

    /**
     * Lays the photo on the blocks of one column (along the face's direction). From the spray's plane it goes out of the
     * blocks first when they are higher here, then in, until all of the column is covered. False when not loaded.
     */
    private boolean column(World world, int a, int b, List<Piece> out) {
        double[][] photoHere = cut(corners, a, a + 1, b, b + 1);
        if (photoHere.length < 3) return true;
        // the cell in front of the plane; for a face inside its block (a slab's top) that block itself
        int front = Math.abs(plane - Math.rint(plane)) < SAME ? 1 : 0, reach = (int) Math.ceil(depth), k = front;
        BlockPos cell = cell(a, b);
        if (!world.isBlockLoaded(cell, false)) return false;
        while (full(world, cell.offset(face, k))) if (++k > front + reach) return true;

        List<double[]> open = new ArrayList<>();
        open.add(new double[]{ a, a + 1, b, b + 1 });
        for (; k >= -1 - reach && !open.isEmpty(); k--) {
            BlockPos p = cell.offset(face, k);
            List<AxisAlignedBB> boxes = boxes(world, p);
            boxes.sort((x, y) -> Double.compare(height(y), height(x)));
            for (AxisAlignedBB box : boxes) {
                double side = side(box);
                Vec3 lo = new Vec3(box.minX, box.minY, box.minZ), hi = new Vec3(box.maxX, box.maxY, box.maxZ);
                double[] r = { a(lo), a(hi), b(lo), b(hi) };
                List<double[]> left = new ArrayList<>();
                for (double[] o : open) {
                    double[] on = { Math.max(o[0], r[0]), Math.min(o[1], r[1]), Math.max(o[2], r[2]), Math.min(o[3], r[3]) };
                    if (on[1] - on[0] < 1e-6 || on[3] - on[2] < 1e-6) {
                        left.add(o);
                        continue;
                    }
                    if (Math.abs(side - plane) < depth + SAME) piece(world, p, photoHere, on, side, out);
                    // what is still open around it
                    if (on[0] - o[0] > 1e-6) left.add(new double[]{ o[0], on[0], o[2], o[3] });
                    if (o[1] - on[1] > 1e-6) left.add(new double[]{ on[1], o[1], o[2], o[3] });
                    if (on[2] - o[2] > 1e-6) left.add(new double[]{ on[0], on[1], o[2], on[2] });
                    if (o[3] - on[3] > 1e-6) left.add(new double[]{ on[0], on[1], on[3], o[3] });
                }
                open = left;
            }
        }
        return true;
    }

    private void piece(World world, BlockPos p, double[][] photoHere, double[] on, double side, List<Piece> out) {
        double[][] poly = cut(photoHere, on[0], on[1], on[2], on[3]);
        if (poly.length < 3) return;
        double[][] points = new double[poly.length][];
        for (int i = 0; i < poly.length; i++) {
            Vec3 v = at(poly[i][0], poly[i][1], side);
            points[i] = new double[]{ v.xCoord - center.xCoord + face.getFrontOffsetX() * LIFT,
                v.yCoord - center.yCoord + face.getFrontOffsetY() * LIFT,
                v.zCoord - center.zCoord + face.getFrontOffsetZ() * LIFT, poly[i][2], poly[i][3] };
        }
        // a face on the block's edge is lit by the block in front, one inside the block (a slab's top) by its own
        boolean edge = Math.abs(side - Math.rint(side)) < SAME;
        out.add(new Piece(points, world.getCombinedLight(edge ? p.offset(face) : p, 0)));
    }

    /** Whether the block fills its cell: nothing inside it can be seen. */
    private static boolean full(World world, BlockPos p) {
        if (world.getBlockState(p).getBlock().isOpaqueCube()) return true;
        for (AxisAlignedBB b : boxes(world, p))
            if (b.minX - p.getX() < SAME && b.minY - p.getY() < SAME && b.minZ - p.getZ() < SAME
                && p.getX() + 1 - b.maxX < SAME && p.getY() + 1 - b.maxY < SAME && p.getZ() + 1 - b.maxZ < SAME) return true;
        return false;
    }

    /** What the block looks like, as boxes; none for plants, water and others without a solid side. */
    private static List<AxisAlignedBB> boxes(World world, BlockPos p) {
        List<AxisAlignedBB> out = new ArrayList<>(2);
        IBlockState state = world.getBlockState(p);
        Block block = state.getBlock();
        if (block.getCollisionBoundingBox(world, p, state) == null) return out;
        AxisAlignedBB cell = new AxisAlignedBB(p, p.add(1, 1, 1));
        List<AxisAlignedBB> boxes = new ArrayList<>(4);
        block.addCollisionBoxesToList(world, p, state, cell, boxes, null);
        if (boxes.size() > 1 || block instanceof BlockStairs) {
            // fences and walls are 1.5 high to walk into, but look 1 high
            for (AxisAlignedBB box : boxes) out.add(within(box, cell));
        } else {
            // some look bigger or smaller than they are to walk on (soul sand, snow, farmland): the box you aim at
            block.setBlockBoundsBasedOnState(world, p);
            out.add(within(new AxisAlignedBB(p.getX() + block.getBlockBoundsMinX(), p.getY() + block.getBlockBoundsMinY(), p.getZ() + block.getBlockBoundsMinZ(),
                p.getX() + block.getBlockBoundsMaxX(), p.getY() + block.getBlockBoundsMaxY(), p.getZ() + block.getBlockBoundsMaxZ()), cell));
        }
        return out;
    }

    private static AxisAlignedBB within(AxisAlignedBB b, AxisAlignedBB c) {
        return new AxisAlignedBB(Math.max(b.minX, c.minX), Math.max(b.minY, c.minY), Math.max(b.minZ, c.minZ),
            Math.min(b.maxX, c.maxX), Math.min(b.maxY, c.maxY), Math.min(b.maxZ, c.maxZ));
    }

    /** Where the box has its face of the spray's direction. */
    private double side(AxisAlignedBB b) {
        switch (face) {
            case UP: return b.maxY;
            case DOWN: return b.minY;
            case EAST: return b.maxX;
            case WEST: return b.minX;
            case SOUTH: return b.maxZ;
            default: return b.minZ;
        }
    }

    /** How far out that face is. */
    private double height(AxisAlignedBB b) { return side(b) * face.getAxisDirection().getOffset(); }

    /** The part of the polygon inside the rectangle. */
    private static double[][] cut(double[][] poly, double minA, double maxA, double minB, double maxB) {
        poly = half(poly, 0, 1, minA);
        poly = half(poly, 0, -1, maxA);
        poly = half(poly, 1, 1, minB);
        return half(poly, 1, -1, maxB);
    }

    private static double[][] half(double[][] poly, int axis, int sign, double limit) {
        List<double[]> out = new ArrayList<>(poly.length + 1);
        for (int i = 0; i < poly.length; i++) {
            double[] p = poly[i], q = poly[(i + 1) % poly.length];
            double dp = (p[axis] - limit) * sign, dq = (q[axis] - limit) * sign;
            if (dp >= 0) out.add(p);
            if (dp > 0 && dq < 0 || dp < 0 && dq > 0) {
                double t = dp / (dp - dq);
                double[] m = new double[p.length];
                for (int k = 0; k < m.length; k++) m[k] = p[k] + (q[k] - p[k]) * t;
                out.add(m);
            }
        }
        return out.toArray(new double[0][]);
    }

    /** Adds its triangles (position, texture, colour, light); camera: where the drawing starts from. */
    void draw(WorldRenderer w, Vec3 camera, float alpha, boolean fullBright) {
        double x = center.xCoord - camera.xCoord, y = center.yCoord - camera.yCoord, z = center.zCoord - camera.zCoord;
        // the game's own shading of block sides
        float c = fullBright || face == EnumFacing.UP ? 1f : face == EnumFacing.DOWN ? 0.5f : face.getAxis() == EnumFacing.Axis.Z ? 0.8f : 0.6f;
        for (Piece p : pieces) {
            int sky = fullBright ? 240 : p.skyLight, light = fullBright ? 240 : p.blockLight;
            for (int i = 1; i + 1 < p.points.length; i++) {
                for (int k = 0; k < 3; k++) {
                    double[] v = p.points[k == 0 ? 0 : i + k - 1];
                    w.pos(x + v[0], y + v[1], z + v[2]).tex(v[3], v[4]).color(c, c, c, alpha).lightmap(sky, light).endVertex();
                }
            }
        }
    }
}
