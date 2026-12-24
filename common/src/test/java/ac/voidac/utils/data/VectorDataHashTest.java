package ac.voidac.utils.data;

import ac.voidac.utils.math.Vector3dm;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VectorDataHashTest {
    private static int referenceHash(VectorData data) {
        return Objects.hash(data.vectorType, data.lastVector, data.preUncertainty, data.vector, data.isKnockback(), data.isFirstBreadKb(),
                data.isExplosion(), data.isFirstBreadExplosion(), data.isTrident(), data.isZeroPointZeroThree(), data.isSwimHop(),
                data.isFlipSneaking(), data.isFlipItem(), data.isJump(), data.isAttackSlow());
    }

    @Test
    void matchesObjectsHashForEveryVectorType() {
        VectorData previous = new VectorData(new Vector3dm(0.1, -0.0784, 3), VectorData.VectorType.Normal);
        for (VectorData.VectorType type : VectorData.VectorType.values()) {
            VectorData data = new VectorData(new Vector3dm(type.ordinal(), 0.42, -1.5), previous, type);
            assertEquals(referenceHash(data), data.hashCode(), type.name());
            previous = data;
        }
        previous.preUncertainty = new VectorData(new Vector3dm(1, 2, 3), VectorData.VectorType.Jump);
        assertEquals(referenceHash(previous), previous.hashCode());
    }
}
