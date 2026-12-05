package com.rishi.shortener.orchestration.scenario;

import com.rishi.shortener.orchestration.Agent;
import com.rishi.shortener.orchestration.Gate;
import com.rishi.shortener.orchestration.Stage;
import com.rishi.shortener.orchestration.StagePolicy;
import com.rishi.shortener.orchestration.Workflow;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * requirements, planning, design, then implementation and documentation in parallel,
 * then testing, then release. Design and release need a person's approval.
 */
final class DeliveryPipeline {

    private DeliveryPipeline() {
    }

    static Workflow build(Path sourceRoot, Agent testing, Agent documentation,
            Consumer<String> undone) {
        StagePolicy approval = new StagePolicy(true, 1, null, null);
        return new Workflow(List.of(
                Stage.of("requirements", Set.of(), SimulatedAgents.requirements()),
                Stage.of("planning", Set.of("requirements"), SimulatedAgents.planning()),
                guarded("design", Set.of("requirements", "planning"),
                        SimulatedAgents.design(sourceRoot),
                        Guardrails.noPersonalData())
                        .with(approval),
                guarded("implementation", Set.of("design"), SimulatedAgents.implementation(),
                        Guardrails.noSecrets())
                        .with(new StagePolicy(false, 2, null, () -> undone.accept("implementation"))),
                guarded("documentation", Set.of("design"), documentation, Guardrails.noSecrets())
                        .with(new StagePolicy(false, 2, SimulatedAgents.basicDocumentation(),
                                () -> undone.accept("documentation"))),
                guarded("testing", Set.of("implementation", "documentation"), testing,
                        Guardrails.mustContain("failed: 0", "tests are failing"))
                        .with(new StagePolicy(false, 2, null, null)),
                new Stage("release", Set.of("testing", "documentation"), Guardrails.readyToRelease(),
                        SimulatedAgents.release(), Gate.open(), approval)));
    }

    private static Stage guarded(String id, Set<String> dependsOn, Agent agent, Gate<String> exit) {
        return new Stage(id, dependsOn, Gate.open(), agent, exit);
    }
}
