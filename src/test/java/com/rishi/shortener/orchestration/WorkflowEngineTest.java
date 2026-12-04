package com.rishi.shortener.orchestration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class WorkflowEngineTest {

    private final WorkflowEngine engine = new WorkflowEngine();

    @Test
    void passesOutputsToDependentStages() {
        Workflow workflow = new Workflow(List.of(
                Stage.of("design", Set.of("requirements"), in -> "design for " + in.get("requirements")),
                Stage.of("requirements", Set.of(), in -> in.get("requirement") + " clarified")));

        Map<String, StageResult> results = engine.run(workflow, "aliases");

        assertEquals("design for aliases clarified", results.get("design").output());
    }

    @Test
    void runsIndependentStagesInParallel() {
        // Each agent waits for the other, so this only passes if both are running at once.
        CyclicBarrier barrier = new CyclicBarrier(2);
        Agent waiting = in -> {
            barrier.await(2, TimeUnit.SECONDS);
            return "done";
        };
        Workflow workflow = new Workflow(List.of(
                Stage.of("code", Set.of(), waiting),
                Stage.of("docs", Set.of(), waiting)));

        Map<String, StageResult> results = engine.run(workflow, "x");

        assertEquals(StageStatus.SUCCEEDED, results.get("code").status());
        assertEquals(StageStatus.SUCCEEDED, results.get("docs").status());
    }

    @Test
    void failedGateBlocksDownstreamStages() {
        Stage tests = new Stage("test", Set.of(), Gate.open(), in -> "2 failures",
                output -> Optional.of("tests are failing"));
        Workflow workflow = new Workflow(List.of(
                tests,
                Stage.of("release", Set.of("test"), in -> "released")));

        Map<String, StageResult> results = engine.run(workflow, "x");

        assertEquals(StageStatus.FAILED, results.get("test").status());
        assertEquals(StageStatus.BLOCKED, results.get("release").status());
    }

    @Test
    void rejectsCycles() {
        assertThrows(IllegalArgumentException.class, () -> new Workflow(List.of(
                Stage.of("a", Set.of("b"), in -> "a"),
                Stage.of("b", Set.of("a"), in -> "b"))));
    }

    @Test
    void rejectsUnknownDependency() {
        assertThrows(IllegalArgumentException.class, () -> new Workflow(List.of(
                Stage.of("a", Set.of("missing"), in -> "a"))));
    }
}
