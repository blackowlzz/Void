package ac.voidac.utils.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwapRoundTripDetectorTest {
    private SwapRoundTripDetector detector() {
        SwapRoundTripDetector detector = new SwapRoundTripDetector(3, 2);
        detector.onSlot(0, 0);
        return detector;
    }

    private boolean trip(SwapRoundTripDetector detector, long start, int attackDelay, int returnDelay) {
        detector.onSlot(start, 1);
        detector.onAttack(start + attackDelay);
        return detector.onSlot(start + attackDelay + returnDelay, 0);
    }

    @Test
    void identicalRoundTripsBuildAStreak() {
        SwapRoundTripDetector detector = detector();
        for (int i = 0; i < 12; i++) {
            assertTrue(trip(detector, 100 + i * 40L, 1, 1));
        }
        assertEquals(12, detector.streak());
        assertEquals(1, detector.attackDelay());
        assertEquals(1, detector.returnDelay());
    }

    @Test
    void varyingTimingRestartsTheStreak() {
        SwapRoundTripDetector detector = detector();
        trip(detector, 100, 1, 1);
        trip(detector, 140, 1, 1);
        trip(detector, 180, 2, 1);
        assertEquals(1, detector.streak());
    }

    @Test
    void slowReturnClearsTheStreak() {
        SwapRoundTripDetector detector = detector();
        trip(detector, 100, 1, 1);
        trip(detector, 140, 1, 1);
        assertFalse(trip(detector, 180, 1, 6));
        assertEquals(0, detector.streak());
    }

    @Test
    void sameTickReturnIsLeftToTheDeterministicCheck() {
        SwapRoundTripDetector detector = detector();
        trip(detector, 100, 1, 1);
        assertFalse(trip(detector, 140, 1, 0));
        assertEquals(1, detector.streak());
    }

    @Test
    void swapWithoutAttackIsNotATrip() {
        SwapRoundTripDetector detector = detector();
        detector.onSlot(100, 1);
        assertFalse(detector.onSlot(101, 0));
        assertEquals(0, detector.streak());
    }

    @Test
    void movingToAThirdSlotIsNotATrip() {
        SwapRoundTripDetector detector = detector();
        detector.onSlot(100, 1);
        detector.onAttack(101);
        assertFalse(detector.onSlot(102, 2));
        assertFalse(detector.onSlot(103, 1));
    }

    @Test
    void multipleAttacksMeasureFromFirstAndLast() {
        SwapRoundTripDetector detector = detector();
        detector.onSlot(100, 1);
        detector.onAttack(101);
        detector.onAttack(104);
        detector.onAttack(107);
        assertTrue(detector.onSlot(108, 0));
        assertEquals(1, detector.attackDelay());
        assertEquals(1, detector.returnDelay());
    }

    @Test
    void lateFirstAttackClearsTheStreak() {
        SwapRoundTripDetector detector = detector();
        trip(detector, 100, 1, 1);
        assertFalse(trip(detector, 140, 10, 1));
        assertEquals(0, detector.streak());
    }
}
