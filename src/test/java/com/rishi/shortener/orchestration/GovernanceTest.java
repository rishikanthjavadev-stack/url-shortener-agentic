package com.rishi.shortener.orchestration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class GovernanceTest {

    private final WorkflowEngine engine = new WorkflowEngine();

    private static StagePolicy approval() {
        return new StagePolicy(true, 1, null, null);
    }

    @Test
    void pausesForApprovalAndResumesWithoutRepeatingWork() {
        AtomicInteger designRuns = new AtomicInteger();
        Workflow workflow = new Workflow(List.of(
                Stage.of("design", Set.of(), in -> "v" + designRuns.incrementAndGet()),
                Stage.of("release", Set.of("design"), in -> "released").with(approval())));
        RunState state = new RunState("x");

        engine.resume(workflow, state);
        assertEquals(StageStatus.AWAITING_APPROVAL, state.results().get("release").status());

        state.approve("release", "reviewer");
        engine.resume(workflow, state);

        assertEquals(StageStatus.SUCCEEDED, state.results().get("release").status());
        assertEquals(1, designRuns.get());
    }

    @Test
    void rejectionFailsTheStage() {
        Workflow workflow = new Workflow(List.of(
                Stage.of("release", Set.of(), in -> "released").with(approval())));
        RunState state = new RunState("x");
        engine.resume(workflow, state);

        state.reject("release", "reviewer");
        engine.resume(workflow, state);

        assertEquals(StageStatus.FAILED, state.results().get("release").status());
    }

    @Test
    void retriesUntilTheAgentSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        Agent flaky = in -> {
            if (calls.incrementAndGet() < 3) {
                throw new IllegalStateException("timeout");
            }
            return "ok";
        };
        Workflow workflow = new Workflow(List.of(
                Stage.of("code", Set.of(), flaky).with(new StagePolicy(false, 3, null, null))));

        StageResult result = engine.run(workflow, "x").get("code");

        assertEquals(StageStatus.SUCCEEDED, result.status());
        assertEquals(3, result.attempts());
    }

    @Test
    void usesFallbackAfterAttemptsAreExhausted() {
        Agent broken = in -> {
            throw new IllegalStateException("down");
        };
        Workflow workflow = new Workflow(List.of(Stage.of("docs", Set.of(), broken)
                .with(new StagePolicy(false, 2, in -> "template docs", null))));

        StageResult result = engine.run(workflow, "x").get("docs");

        assertEquals("template docs", result.output());
        assertEquals(3, result.attempts());
    }

    @Test
    void rollsBackCompletedStagesNewestFirst() {
        List<String> undone = new ArrayList<>();
        Workflow workflow = new Workflow(List.of(
                Stage.of("schema", Set.of(), in -> "migrated")
                        .with(new StagePolicy(false, 1, null, () -> undone.add("schema"))),
                Stage.of("code", Set.of("schema"), in -> "built")
                        .with(new StagePolicy(false, 1, null, () -> undone.add("code"))),
                Stage.of("test", Set.of("code"), in -> null)));

        var results = engine.run(workflow, "x");

        assertEquals(List.of("code", "schema"), undone);
        assertEquals(StageStatus.ROLLED_BACK, results.get("schema").status());
        assertEquals(StageStatus.FAILED, results.get("test").status());
    }

    @Test
    void safeStopPreventsFurtherStages() {
        RunState state = new RunState("x");
        Workflow workflow = new Workflow(List.of(
                Stage.of("design", Set.of(), in -> {
                    state.requestStop("operator");
                    return "designed";
                }),
                Stage.of("code", Set.of("design"), in -> "built")));

        engine.resume(workflow, state);

        assertEquals(StageStatus.SUCCEEDED, state.results().get("design").status());
        assertEquals(StageStatus.STOPPED, state.results().get("code").status());
    }

    @Test
    void entryGateRefusesBeforeAnyoneIsAskedToApprove() {
        Stage release = new Stage("release", Set.of(), in -> Optional.of("not ready"),
                in -> "released", Gate.open(), new StagePolicy(true, 1, null, null));

        var results = new WorkflowEngine().run(new Workflow(List.of(release)), "r");

        assertEquals(StageStatus.FAILED, results.get("release").status());
        assertEquals("Entry gate: not ready", results.get("release").detail());
    }
}
