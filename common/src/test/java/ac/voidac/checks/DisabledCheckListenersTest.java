package ac.voidac.checks;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisabledCheckListenersTest {
    private static final Path CHECKS = Path.of("src/main/java/ac/voidac/checks/impl");
    private static final Pattern OPT_IN = Pattern.compile("experimental = true|killauraDedicated = true|attributeSwap = true");
    private static final Pattern SHARED_STATE = Pattern.compile("player\\.compensated\\w+\\.[\\w.]*(clear|remove\\w*|update\\w*|add\\w*)\\(");

    @Test
    void checksWithLongLivedStateKeepRunningWhileDisabled() throws IOException {
        Set<String> running = new TreeSet<>();
        for (Path source : sources()) {
            if (Files.readString(source).contains("runsWhileDisabled = true")) running.add(source.getFileName().toString().replace(".java", ""));
        }
        assertEquals(Set.of("BadPacketsH", "BadPacketsM", "BadPacketsR", "NegativeTimer", "SprintD"), running);
    }

    @Test
    void optInChecksThatMaintainSharedStateKeepRunningWhileDisabled() throws IOException {
        for (Path source : sources()) {
            String code = Files.readString(source);
            if (!OPT_IN.matcher(code).find() || !SHARED_STATE.matcher(code).find()) continue;
            assertTrue(code.contains("runsWhileDisabled = true"), source.toString());
        }
    }

    private static Iterable<Path> sources() throws IOException {
        try (Stream<Path> files = Files.walk(CHECKS)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList();
        }
    }
}
