package ac.voidac.manager;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerStallTest {
    private static final long START = Long.MAX_VALUE - TimeUnit.SECONDS.toNanos(1);

    private static long after(long millis) {
        return START + TimeUnit.MILLISECONDS.toNanos(millis);
    }

    @Test
    void steadyBeatsAreNotAStall() {
        ServerStall.Beat beat = new ServerStall.Beat(START);
        for (int millis = 50; millis <= 2000; millis += 50) beat.tick(after(millis));
        assertFalse(beat.hasStalledSince(START, after(2040)));
    }

    @Test
    void detectsAStallInProgress() {
        ServerStall.Beat beat = new ServerStall.Beat(START);
        assertFalse(beat.hasStalledSince(START, after(249)));
        assertTrue(beat.hasStalledSince(START, after(250)));
    }

    @Test
    void remembersAStallOnlyForEarlierTimes() {
        ServerStall.Beat beat = new ServerStall.Beat(START);
        beat.tick(after(1500));
        beat.tick(after(1550));
        assertTrue(beat.hasStalledSince(after(1000), after(1560)));
        assertFalse(beat.hasStalledSince(after(1500), after(1560)));
    }
}
