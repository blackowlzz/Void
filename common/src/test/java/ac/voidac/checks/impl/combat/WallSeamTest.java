package ac.voidac.checks.impl.combat;

import ac.voidac.utils.collisions.datatypes.SimpleCollisionBox;
import ac.voidac.utils.math.Vector3dm;
import ac.voidac.utils.nmsutil.ReachUtils;
import com.github.retrooper.packetevents.util.Vector3i;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WallSeamTest {
    private static final double MARGIN = 0.03;

    @Test
    void neverHidesATargetVisibleFromAnyNearbyEyePosition() {
        Random random = new Random(Long.getLong("seam.seed", 20261224));
        int covered = 0;
        int blocked = 0;
        for (int round = 0; round < Integer.getInteger("seam.rounds", 60_000); round++) {
            Set<Vector3i> wall = new HashSet<>();
            int density = 2 + random.nextInt(6);
            for (int x = -2; x <= 2; x++) {
                for (int y = -2; y <= 2; y++) {
                    for (int z = -2; z <= 2; z++) {
                        if (x + z >= -1 && x + z <= 1 && random.nextInt(8) < density) wall.add(new Vector3i(x, y, z));
                    }
                }
            }
            wall.add(new Vector3i(-1, 0, 0));
            wall.add(new Vector3i(0, 0, -1));
            WallSeam.FullBlocks blocks = (x, y, z) -> wall.contains(new Vector3i(x, y, z));
            Vector3dm eyes = new Vector3dm(-0.2 - random.nextDouble(), random.nextDouble() * 2 - 0.5, -0.2 - random.nextDouble());
            double x = 0.05 + random.nextDouble();
            double y = random.nextDouble() * 2 - 1.5;
            double z = 0.05 + random.nextDouble();
            SimpleCollisionBox target = new SimpleCollisionBox(x, y, z, x + 0.6, y + 1.8, z + 0.6);
            Vector3dm center = new Vector3dm(x + 0.3, y + 0.9, z + 0.3);

            for (WallSeam seam : WallSeam.find(blocks, new Vector3i(-1, 0, 0), eyes, center, MARGIN)) {
                if (seam.intercept(eyes, center) != null) {
                    blocked++;
                    assertBlocked(wall, eyes, center, random, round);
                }
                if (!seam.covers(eyes, target, 6)) continue;
                covered++;
                for (int sample = 0; sample < 20; sample++) {
                    Vector3dm point = new Vector3dm(target.minX + random.nextDouble() * 0.6,
                            target.minY + random.nextDouble() * 1.8, target.minZ + random.nextDouble() * 0.6);
                    assertBlocked(wall, eyes, point, random, round);
                }
            }
        }
        assertTrue(covered > 500, "covered=" + covered);
        assertTrue(blocked > 5_000, "blocked=" + blocked);
    }

    @Test
    void doesNotCoverATargetVisibleOverTheShorterWall() {
        Vector3dm eyes = new Vector3dm(-0.7, 1.6, -0.7);
        SimpleCollisionBox target = new SimpleCollisionBox(0.3, 0, 0.3, 0.9, 1.8, 0.9);
        assertTrue(covers((x, y, z) -> y >= -1 && y <= 3 && isWall(x, z), eyes, target));
        assertFalse(covers((x, y, z) -> y >= -1 && y <= (z == 0 ? 3 : 0) && isWall(x, z), eyes, target));
    }

    private static boolean isWall(int x, int z) {
        return z == 0 && x < 0 || x == 0 && z < 0;
    }

    private static boolean covers(WallSeam.FullBlocks blocks, Vector3dm eyes, SimpleCollisionBox target) {
        Vector3dm center = new Vector3dm((target.minX + target.maxX) / 2, (target.minY + target.maxY) / 2, (target.minZ + target.maxZ) / 2);
        return WallSeam.find(blocks, new Vector3i(-1, 0, 0), eyes, center, MARGIN).stream().anyMatch(seam -> seam.covers(eyes, target, 6));
    }

    private static void assertBlocked(Set<Vector3i> wall, Vector3dm eyes, Vector3dm point, Random random, int round) {
        double shiftX = (random.nextDouble() * 2 - 1) * MARGIN;
        double shiftY = (random.nextDouble() * 2 - 1) * MARGIN;
        double shiftZ = (random.nextDouble() * 2 - 1) * MARGIN;
        Vector3dm from = new Vector3dm(eyes.getX() + shiftX, eyes.getY() + shiftY, eyes.getZ() + shiftZ);
        Vector3dm to = new Vector3dm(point.getX() + shiftX, point.getY() + shiftY, point.getZ() + shiftZ);
        boolean hit = wall.stream().anyMatch(block -> ReachUtils.calculateIntercept(
                new SimpleCollisionBox(block.x, block.y, block.z, block.x + 1, block.y + 1, block.z + 1), from, to).first() != null);
        assertTrue(hit, () -> "round " + round + " eyes=" + from + " point=" + to);
    }
}
