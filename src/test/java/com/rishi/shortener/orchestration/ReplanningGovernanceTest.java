package com.rishi.shortener.orchestration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReplanningGovernanceTest {

    private final WorkflowEngine engine = new WorkflowEngine();
    private static final StagePolicy APPROVAL = new StagePolicy(true, 1, null, null);

    // The test report is the same text for any design, as a passing report often is.
    private final Workflow workflow = new Workflow(List.of(
            Stage.of("design", Set.of(), in -> "design of " + in.get("requirement")).with(APPROVAL),
            Stage.of("build", Set.of("design"), in -> "built " + in.get("design")),
            Stage.of("test", Set.of("build"), in -> "failed: 0"),
            Stage.of("release", Set.of("test"), in -> "released").with(APPROVAL)));

    private RunState waitingForRelease() {
        RunState state = new RunState("a");
        engine.resume(workflow, state);
        state.approve("design", "reviewer");
        engine.resume(workflow, state);
        return state;
    }

    @Test
    void releaseCannotBeApprovedWhileAnEarlierStageIsPending() {
        RunState state = waitingForRelease();

        state.changeRequirement("b", "owner");
        engine.resume(workflow, state);

        assertEquals(StageStatus.AWAITING_APPROVAL, state.results().get("design").status());
        assertEquals(false, state.results().containsKey("release"));
    }

    @Test
    void completedReleaseNeedsApprovalAgainAfterAnUpstreamChange() {
        RunState state = waitingForRelease();
        state.approve("release", "reviewer");
        engine.resume(workflow, state);

        state.changeRequirement("b", "owner");
        engine.resume(workflow, state);
        state.approve("design", "reviewer");
        engine.resume(workflow, state);

        assertEquals(StageStatus.AWAITING_APPROVAL, state.results().get("release").status());
    }
}
