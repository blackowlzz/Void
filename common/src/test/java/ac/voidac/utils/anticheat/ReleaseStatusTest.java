package ac.voidac.utils.anticheat;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReleaseStatusTest {
    private static final List<String> RELEASES = List.of("2.8.0", "2.7.1", "2.7.0", "2.6.9", "2.6.4");

    @Test
    void reportsUpToDateOnTheLatestRelease() {
        ReleaseStatus status = ReleaseStatus.evaluate("2.8.0", RELEASES);
        assertEquals(ReleaseStatus.Kind.UP_TO_DATE, status.kind());
        assertEquals(0, status.versionsBehind());
    }

    @Test
    void countsEveryNewerRelease() {
        ReleaseStatus status = ReleaseStatus.evaluate("2.7.0", RELEASES);
        assertEquals(ReleaseStatus.Kind.BEHIND, status.kind());
        assertEquals(2, status.versionsBehind());
        assertEquals("2.8.0", status.latest());
    }

    @Test
    void reportsDevelopmentBuildsAsAhead() {
        assertEquals(ReleaseStatus.Kind.AHEAD, ReleaseStatus.evaluate("2.9.0-SNAPSHOT", RELEASES).kind());
    }

    @Test
    void reportsUnknownWhenNothingCanBeCompared() {
        assertEquals(ReleaseStatus.Kind.UNKNOWN, ReleaseStatus.evaluate("2.8.0", List.of()).kind());
        assertEquals(ReleaseStatus.Kind.UNKNOWN, ReleaseStatus.evaluate("unknown", RELEASES).kind());
    }

    @Test
    void comparesVersionsNumerically() {
        assertEquals(OptionalInt.of(-1), SemanticVersion.compare("2.9.0", "2.10.0"));
        assertEquals(OptionalInt.of(0), SemanticVersion.compare("2.8", "2.8.0+build.5"));
        assertEquals(OptionalInt.empty(), SemanticVersion.compare("abc", "2.8.0"));
    }

    @Test
    void ordersPreReleasesBeforeTheirFinalVersion() {
        assertEquals(OptionalInt.of(-1), SemanticVersion.compare("3.0.0-beta1", "3.0.0"));
        assertEquals(OptionalInt.of(1), SemanticVersion.compare("3.0.0-beta1", "2.9.0"));
        assertEquals(OptionalInt.of(-1), SemanticVersion.compare("3.0.0-beta2", "3.0.0-beta10"));
        assertEquals(OptionalInt.of(-1), SemanticVersion.compare("3.0.0-beta2", "3.0.0-rc1"));
        assertEquals(OptionalInt.of(0), SemanticVersion.compare("3.0.0-beta1", "3.0.0-beta1+lite"));
    }

    @Test
    void offersPreReleasesOnlyToPreReleaseBuilds() {
        List<String> beta = List.of("3.0.0-beta2", "3.0.0-beta1", "2.9.0");
        assertEquals(ReleaseStatus.Kind.UP_TO_DATE, ReleaseStatus.evaluate("2.9.0", beta).kind());
        assertEquals(new ReleaseStatus(ReleaseStatus.Kind.BEHIND, 1, "3.0.0-beta2"), ReleaseStatus.evaluate("3.0.0-beta1", beta));
        assertEquals(ReleaseStatus.Kind.UP_TO_DATE, ReleaseStatus.evaluate("3.0.0-beta2", beta).kind());
        assertEquals(new ReleaseStatus(ReleaseStatus.Kind.BEHIND, 1, "3.0.0"),
                ReleaseStatus.evaluate("3.0.0-beta1", List.of("3.0.0", "3.0.0-beta1", "2.9.0")));
    }

    @Test
    void skipsProxyBridgeReleasesAndDuplicates() {
        String response = """
                [
                  {"version_number": "2.8.4", "loaders": ["velocity", "bungeecord", "waterfall"]},
                  {"version_number": "2.8.35", "loaders": ["bukkit", "paper", "folia"]},
                  {"version_number": "2.8.2", "loaders": ["velocity"]},
                  {"version_number": "2.8.2", "loaders": ["paper"]},
                  {"version_number": "2.8.2", "loaders": ["spigot"]}
                ]
                """;
        assertEquals(List.of("2.8.35", "2.8.2"), ReleaseChecker.pluginVersions(JsonParser.parseString(response).getAsJsonArray()));
    }
}
