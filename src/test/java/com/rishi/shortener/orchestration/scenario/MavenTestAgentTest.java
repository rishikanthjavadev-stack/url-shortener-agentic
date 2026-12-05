package com.rishi.shortener.orchestration.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MavenTestAgentTest {

    @Test
    void reportsTheTotalsNotThePerClassCounts() {
        String report = MavenTestAgent.report(0, List.of(
                "[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1 s",
                "[INFO] Tests run: 49, Failures: 0, Errors: 0, Skipped: 0"));

        assertEquals("Test report\ntests run: 49\nfailed: 0\n", report);
    }

    @Test
    void countsFailuresAndErrorsTogether() {
        String report = MavenTestAgent.report(1,
                List.of("[ERROR] Tests run: 49, Failures: 2, Errors: 1, Skipped: 0"));

        assertEquals("Test report\ntests run: 49\nfailed: 3\n", report);
    }

    @Test
    void refusesABuildItCannotTrust() {
        assertThrows(IllegalStateException.class,
                () -> MavenTestAgent.report(0, List.of("BUILD SUCCESS")));
        assertThrows(IllegalStateException.class, () -> MavenTestAgent.report(1,
                List.of("[INFO] Tests run: 49, Failures: 0, Errors: 0, Skipped: 0")));
    }

    @Test
    void stopsACommandThatRunsTooLong() {
        MavenTestAgent agent = new MavenTestAgent(List.of("sleep", "30"), Path.of("."),
                Duration.ofMillis(200));

        assertThrows(IllegalStateException.class, () -> agent.run(Map.of()));
    }
}
