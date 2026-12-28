package ac.voidac.utils.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotemReactionDetectorTest {
    private final TotemReactionDetector detector = new TotemReactionDetector();

    @Test
    void detectsAnInstantSwapWithoutAnyEarlierSwap() {
        detector.onPop(500);
        assertTrue(detector.onSwap(500, 503));
    }

    @Test
    void ignoresASwapSentBeforeTheClientSawThePop() {
        detector.onPop(500);
        assertFalse(detector.onSwap(496, 501));
    }

    @Test
    void ignoresASwapAfterTheReactionWindow() {
        detector.onPop(500);
        assertFalse(detector.onSwap(501, 503));
    }

    @Test
    void ignoresAPlayerAlreadyMovingTotemsWhenThePopHappens() {
        assertFalse(detector.onSwap(489, 490));
        detector.onPop(500);
        assertFalse(detector.onSwap(500, 501));
    }

    @Test
    void armsAgainOnceTheEarlierSwapIsOld() {
        assertFalse(detector.onSwap(488, 489));
        detector.onPop(500);
        assertTrue(detector.onSwap(500, 501));
    }

    @Test
    void keepsDetectingPopsInQuickSuccession() {
        for (int pop = 500; pop < 550; pop += 5) {
            detector.onPop(pop);
            assertTrue(detector.onSwap(pop, pop + 1));
        }
    }

    @Test
    void reportsEachPopOnlyOnce() {
        detector.onPop(500);
        assertTrue(detector.onSwap(500, 501));
        assertFalse(detector.onSwap(500, 501));
    }

    @Test
    void ignoresSwapsWithoutAPop() {
        assertFalse(detector.onSwap(-1, -1));
        assertFalse(detector.onSwap(0, 0));
    }
}
