package com.rishi.shortener.orchestration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class StageControlsTest {

    private final WorkflowEngine engine = new WorkflowEngine();

    @Test
    void anAttemptThatRunsTooLongFails() {
        Stage slow = Stage.of("slow", Set.of(), in -> {
            Thread.sleep(5_000);
            return "late";
        }).with(StagePolicy.DEFAULT.withRetryTiming(Duration.ofMillis(100), Duration.ZERO));

        long started = System.nanoTime();
        var result = engine.run(new Workflow(List.of(slow)), "r").get("slow");

        assertEquals(StageStatus.FAILED, result.status());
        assertTrue(result.detail().contains("timed out"));
        assertTrue(Duration.ofNanos(System.nanoTime() - started).toMillis() < 3_000);
    }

    @Test
    void retriesWaitLongerEachTime() {
        AtomicInteger calls = new AtomicInteger();
        Stage flaky = Stage.of("flaky", Set.of(), in -> {
            if (calls.incrementAndGet() < 3) {
                throw new IllegalStateException("not yet");
            }
            return "ok";
        }).with(new StagePolicy(false, 3, null, null)
                .withRetryTiming(null, Duration.ofMillis(100)));

        long started = System.nanoTime();
        var result = engine.run(new Workflow(List.of(flaky)), "r").get("flaky");

        assertEquals(StageStatus.SUCCEEDED, result.status());
        // 100 ms after the first failure and 200 ms after the second.
        assertTrue(Duration.ofNanos(System.nanoTime() - started).toMillis() >= 300);
    }

    @Test
    void invalidTimingIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> StagePolicy.DEFAULT.withRetryTiming(Duration.ZERO, Duration.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> StagePolicy.DEFAULT.withRetryTiming(null, Duration.ofMillis(-1)));
    }

    @Test
    void aStageWaitingForApprovalIsBlockedWhenAnotherFails() {
        Stage review = Stage.of("review", Set.of(), in -> "ok")
                .with(new StagePolicy(true, 1, null, null));
        Stage broken = Stage.of("broken", Set.of(), in -> {
            throw new IllegalStateException("boom");
        });
        RunState state = new RunState("r");

        engine.resume(new Workflow(List.of(review, broken)), state);

        assertEquals(StageStatus.FAILED, state.results().get("broken").status());
        assertEquals(StageStatus.BLOCKED, state.results().get("review").status());
        assertThrows(IllegalStateException.class, () -> state.approve("review", "someone"));
    }
}
