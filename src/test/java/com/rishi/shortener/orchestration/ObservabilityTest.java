package com.rishi.shortener.orchestration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ObservabilityTest {

    private final WorkflowEngine engine = new WorkflowEngine();

    @Test
    void auditChainDetectsAnEditedEntry() {
        RunState state = new RunState("x");
        engine.resume(new Workflow(List.of(Stage.of("design", Set.of(), in -> "done"))), state);
        List<AuditEvent> events = new ArrayList<>(state.audit().events());
        assertEquals(true, AuditLog.isIntact(events));

        AuditEvent e = events.get(0);
        events.set(0, new AuditEvent(e.sequence(), e.at(), e.stage(), e.type(),
                "someone else", e.detail(), e.hash()));

        assertEquals(false, AuditLog.isIntact(events));
    }

    @Test
    void cannotApproveAStageThatIsNotWaiting() {
        RunState state = new RunState("x");

        assertThrows(IllegalStateException.class, () -> state.approve("release", "reviewer"));
    }

    @Test
    void metricsCountRetries() {
        AtomicInteger calls = new AtomicInteger();
        Agent flaky = in -> calls.incrementAndGet() == 1 ? null : "ok";
        RunState state = new RunState("x");
        engine.resume(new Workflow(List.of(
                Stage.of("code", Set.of(), flaky).with(new StagePolicy(false, 2, null, null)))), state);

        RunMetrics metrics = RunMetrics.from(state.audit().events());

        assertEquals(1L, metrics.retries());
        assertEquals(1.0, metrics.successRate());
    }

    @Test
    void rerunsOnlyStagesWhoseInputsChanged() {
        AtomicInteger designRuns = new AtomicInteger();
        // The first stage keeps only the first word, so some changes do not reach design.
        Workflow workflow = new Workflow(List.of(
                Stage.of("requirements", Set.of(), in -> in.get("requirement").split(" ")[0]),
                Stage.of("design", Set.of("requirements"),
                        in -> in.get("requirements") + " v" + designRuns.incrementAndGet())));
        RunState state = new RunState("alias please");
        engine.resume(workflow, state);

        state.changeRequirement("alias now", "owner");
        engine.resume(workflow, state);
        assertEquals(1, designRuns.get());

        state.changeRequirement("expiry now", "owner");
        engine.resume(workflow, state);
        assertEquals(2, designRuns.get());
        assertEquals("expiry v2", state.results().get("design").output());
    }

    @Test
    void changedInputsNeedAFreshApproval() {
        Workflow workflow = new Workflow(List.of(
                Stage.of("release", Set.of(), in -> "released " + in.get("requirement"))
                        .with(new StagePolicy(true, 1, null, null))));
        RunState state = new RunState("a");
        engine.resume(workflow, state);
        state.approve("release", "reviewer");

        state.changeRequirement("b", "owner");
        engine.resume(workflow, state);

        assertEquals(StageStatus.AWAITING_APPROVAL, state.results().get("release").status());
    }
}
