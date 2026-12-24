package ac.voidac.checks.impl.combat;

import ac.voidac.utils.collisions.datatypes.SimpleCollisionBox;
import ac.voidac.utils.math.Vector3dm;
import ac.voidac.utils.nmsutil.ReachUtils;
import com.github.retrooper.packetevents.util.Vector3i;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

record WallSeam(SimpleCollisionBox near, SimpleCollisionBox far, int firstAxis, int secondAxis, int seamAxis,
                double first, double second, double seamMin, double seamMax) {
    private static final int MAX_RUN = 4;

    @FunctionalInterface
    interface FullBlocks {
        boolean contains(int x, int y, int z);
    }

    static List<WallSeam> find(FullBlocks blocks, Vector3i cell, Vector3dm eyes, Vector3dm end, double margin) {
        List<WallSeam> seams = new ArrayList<>(1);
        double[] from = coordinates(eyes);
        double[] to = coordinates(end);
        for (int first = 0; first < 3; first++) {
            for (int second = 0; second < 3; second++) {
                if (first == second) continue;
                int firstSign = to[first] > from[first] ? 1 : -1;
                int secondSign = to[second] > from[second] ? 1 : -1;
                int[] start = {cell.x, cell.y, cell.z};
                int[] alongFirst = lastFull(blocks, start, first, firstSign);
                WallSeam seam = create(blocks, alongFirst, first, firstSign, second, secondSign, from, to, margin);
                if (seam == null) {
                    int[] alongSecond = lastFull(blocks, start, second, -secondSign);
                    seam = create(blocks, alongSecond, first, firstSign, second, secondSign, from, to, margin);
                }
                if (seam != null) seams.add(seam);
            }
        }
        return seams;
    }

    private static @Nullable WallSeam create(FullBlocks blocks, int[] cell, int first, int firstSign,
                                             int second, int secondSign, double[] from, double[] to, double margin) {
        int[] partner = cell.clone();
        partner[first] += firstSign;
        partner[second] -= secondSign;
        if (!isFull(blocks, cell) || !isFull(blocks, partner)) return null;

        double firstEdge = firstSign > 0 ? cell[first] + 1 : cell[first];
        double secondEdge = secondSign > 0 ? cell[second] : cell[second] + 1;
        if (firstSign * (firstEdge - from[first]) <= margin || secondSign * (secondEdge - from[second]) <= margin
                || firstSign * (to[first] - firstEdge) <= margin || secondSign * (to[second] - secondEdge) <= margin) return null;

        int[] cellEnd = wallEnd(blocks, cell, first, -firstSign, second, secondSign);
        int[] partnerEnd = wallEnd(blocks, partner, second, -secondSign, first, firstSign);
        int axis = 3 - first - second;
        int low = 0;
        int high = 0;
        while (low > -MAX_RUN && isRowFull(blocks, cell, cellEnd, axis, low - 1)
                && isRowFull(blocks, partner, partnerEnd, axis, low - 1)) low--;
        while (high < MAX_RUN && isRowFull(blocks, cell, cellEnd, axis, high + 1)
                && isRowFull(blocks, partner, partnerEnd, axis, high + 1)) high++;
        double drift = margin / (Math.min(Math.abs(firstEdge - from[first]), Math.abs(secondEdge - from[second])) - margin);
        if (drift >= 1) return null;
        double seamMin = cell[axis] + low;
        double seamMax = cell[axis] + high + 1;
        seamMin += (margin + drift * Math.abs(seamMin - from[axis])) / (1 - drift);
        seamMax -= (margin + drift * Math.abs(seamMax - from[axis])) / (1 - drift);
        if (seamMin >= seamMax) return null;

        return new WallSeam(wallBox(cell, cellEnd, first, firstSign, second, -secondSign, axis, seamMin, seamMax, margin),
                wallBox(partner, partnerEnd, first, -firstSign, second, secondSign, axis, seamMin, seamMax, margin),
                first, second, axis, firstEdge, secondEdge, seamMin, seamMax);
    }

    private static int[] lastFull(FullBlocks blocks, int[] start, int axis, int step) {
        int[] last = start.clone();
        for (int i = 0; i < MAX_RUN; i++) {
            last[axis] += step;
            if (!isFull(blocks, last)) {
                last[axis] -= step;
                break;
            }
        }
        return last;
    }

    private static int[] wallEnd(FullBlocks blocks, int[] start, int across, int acrossStep, int depth, int depthStep) {
        int[] end = lastFull(blocks, start, across, acrossStep);
        return end[across] == start[across] ? lastFull(blocks, start, depth, depthStep) : end;
    }

    private static boolean isRowFull(FullBlocks blocks, int[] start, int[] end, int axis, int row) {
        for (int x = Math.min(start[0], end[0]); x <= Math.max(start[0], end[0]); x++) {
            for (int y = Math.min(start[1], end[1]); y <= Math.max(start[1], end[1]); y++) {
                for (int z = Math.min(start[2], end[2]); z <= Math.max(start[2], end[2]); z++) {
                    int[] block = {x, y, z};
                    block[axis] += row;
                    if (!isFull(blocks, block)) return false;
                }
            }
        }
        return true;
    }

    private static SimpleCollisionBox wallBox(int[] start, int[] end, int first, int firstSeamSide, int second, int secondSeamSide,
                                              int axis, double seamMin, double seamMax, double margin) {
        double[] min = new double[3];
        double[] max = new double[3];
        min[axis] = seamMin;
        max[axis] = seamMax;
        min[first] = Math.min(start[first], end[first]) + (firstSeamSide > 0 ? margin : 0);
        max[first] = Math.max(start[first], end[first]) + 1 - (firstSeamSide > 0 ? 0 : margin);
        min[second] = Math.min(start[second], end[second]) + (secondSeamSide > 0 ? margin : 0);
        max[second] = Math.max(start[second], end[second]) + 1 - (secondSeamSide > 0 ? 0 : margin);
        return new SimpleCollisionBox(min[0], min[1], min[2], max[0], max[1], max[2], false);
    }

    @Nullable Vector3dm intercept(Vector3dm eyes, Vector3dm end) {
        Vector3dm nearHit = ReachUtils.calculateIntercept(near, eyes, end).first();
        Vector3dm farHit = ReachUtils.calculateIntercept(far, eyes, end).first();
        if (nearHit == null || farHit == null) return nearHit == null ? farHit : nearHit;
        return eyes.distanceSquared(nearHit) < eyes.distanceSquared(farHit) ? nearHit : farHit;
    }

    boolean covers(Vector3dm eyes, SimpleCollisionBox target, double range) {
        if (near.isIntersected(target) || far.isIntersected(target)) return false;
        List<Vector3dm> nearOnly = new ArrayList<>(8);
        List<Vector3dm> farOnly = new ArrayList<>(8);
        for (int corner = 0; corner < 8; corner++) {
            Vector3dm point = new Vector3dm((corner & 1) == 0 ? target.minX : target.maxX,
                    (corner & 2) == 0 ? target.minY : target.maxY,
                    (corner & 4) == 0 ? target.minZ : target.maxZ);
            boolean behindNear = isBehind(near, eyes, point, range);
            boolean behindFar = isBehind(far, eyes, point, range);
            if (!behindNear && !behindFar) return false;
            if (!behindFar) nearOnly.add(point);
            if (!behindNear) farOnly.add(point);
        }
        for (Vector3dm nearPoint : nearOnly) {
            for (Vector3dm farPoint : farOnly) {
                if (!crossesSeam(eyes, nearPoint, farPoint)) return false;
            }
        }
        return true;
    }

    private static boolean isBehind(SimpleCollisionBox wall, Vector3dm eyes, Vector3dm point, double range) {
        Vector3dm hit = ReachUtils.calculateIntercept(wall, eyes, point).first();
        return hit != null && eyes.distanceSquared(hit) < range * range;
    }

    private boolean crossesSeam(Vector3dm eyes, Vector3dm nearPoint, Vector3dm farPoint) {
        double[] eye = coordinates(eyes);
        double[] from = coordinates(nearPoint);
        double[] to = coordinates(farPoint);
        double seamFirst = first - eye[firstAxis];
        double seamSecond = second - eye[secondAxis];
        double fromSide = (from[firstAxis] - eye[firstAxis]) * seamSecond - (from[secondAxis] - eye[secondAxis]) * seamFirst;
        double toSide = (to[firstAxis] - eye[firstAxis]) * seamSecond - (to[secondAxis] - eye[secondAxis]) * seamFirst;
        if (fromSide * toSide >= 0) return false;

        double progress = fromSide / (fromSide - toSide);
        double crossFirst = from[firstAxis] + (to[firstAxis] - from[firstAxis]) * progress - eye[firstAxis];
        double crossSecond = from[secondAxis] + (to[secondAxis] - from[secondAxis]) * progress - eye[secondAxis];
        double crossAlong = from[seamAxis] + (to[seamAxis] - from[seamAxis]) * progress - eye[seamAxis];
        double depth = (seamFirst * crossFirst + seamSecond * crossSecond) / (crossFirst * crossFirst + crossSecond * crossSecond);
        double height = eye[seamAxis] + crossAlong * depth;
        return depth > 0 && depth < 1 && height >= seamMin && height <= seamMax;
    }

    private static boolean isFull(FullBlocks blocks, int[] cell) {
        return blocks.contains(cell[0], cell[1], cell[2]);
    }

    private static double[] coordinates(Vector3dm vector) {
        return new double[]{vector.getX(), vector.getY(), vector.getZ()};
    }
}
