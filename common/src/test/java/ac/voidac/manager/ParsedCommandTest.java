package ac.voidac.manager;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParsedCommandTest {

    @Test
    void runsAtTheThresholdAndThenEveryIntervalFlags() {
        ParsedCommand command = new ParsedCommand(100, 40, "[alert]");
        List<Integer> runs = new ArrayList<>();
        for (int count = 1; count <= 200; count++) {
            if (command.recordFlag(count)) runs.add(count);
        }
        assertEquals(List.of(100, 140, 180), runs);
    }

    @Test
    void keepsRunningWhileTheViolationCountIsSteadyOrFalling() {
        ParsedCommand command = new ParsedCommand(100, 40, "[alert]");
        for (int count = 1; count <= 300; count++) command.recordFlag(count);

        int steady = 0;
        for (int flag = 0; flag < 400; flag++) if (command.recordFlag(300)) steady++;
        assertEquals(10, steady);

        int falling = 0;
        for (int count = 300; count > 100; count--) if (command.recordFlag(count)) falling++;
        assertEquals(5, falling);
    }

    @Test
    void doesNotRepeatWhenTheCountHoversAroundTheThreshold() {
        ParsedCommand command = new ParsedCommand(100, 40, "[alert]");
        for (int count = 1; count <= 100; count++) command.recordFlag(count);

        int runs = 0;
        for (int flag = 0; flag < 80; flag++) if (command.recordFlag(flag % 2 == 0 ? 99 : 100)) runs++;
        assertEquals(2, runs);
    }

    @Test
    void intervalOneRunsOnEveryFlag() {
        ParsedCommand command = new ParsedCommand(3, 1, "[log]");
        assertFalse(command.recordFlag(2));
        for (int flag = 0; flag < 5; flag++) assertTrue(command.recordFlag(3));
    }

    @Test
    void intervalZeroRunsOnlyOnce() {
        ParsedCommand command = new ParsedCommand(2, 0, "kick %player%");
        assertFalse(command.recordFlag(1));
        assertTrue(command.recordFlag(2));
        assertFalse(command.recordFlag(3));
        assertFalse(command.recordFlag(1));
        assertFalse(command.recordFlag(2));
    }

    @Test
    void startsOverOnceTheWindowHasEmptied() {
        ParsedCommand command = new ParsedCommand(1, 5, "[alert]");
        assertTrue(command.recordFlag(1));
        assertFalse(command.recordFlag(2));
        assertTrue(command.recordFlag(1));
    }
}
