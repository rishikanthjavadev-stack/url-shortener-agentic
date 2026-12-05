package com.rishi.shortener.orchestration.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.rishi.shortener.orchestration.RunState;
import com.rishi.shortener.orchestration.StageStatus;
import com.rishi.shortener.orchestration.Workflow;
import com.rishi.shortener.orchestration.WorkflowEngine;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScenarioTest {

    private static final Path SOURCES = Path.of("src/main/java");
    private final WorkflowEngine engine = new WorkflowEngine();

    private RunState runApproving(Workflow workflow, String requirement) {
        RunState state = new RunState(requirement);
        engine.resume(workflow, state);
        for (String stage : List.of("design", "release")) {
            if (state.results().containsKey(stage)
                    && state.results().get(stage).status() == StageStatus.AWAITING_APPROVAL) {
                state.approve(stage, "reviewer");
                engine.resume(workflow, state);
            }
        }
        return state;
    }

    @Test
    void allScenariosReachRelease() {
        for (Scenario scenario : Scenario.values()) {
            Workflow workflow = DeliveryPipeline.build(SOURCES,
                    SimulatedAgents.passingTests(), SimulatedAgents.documentation(), stage -> { });

            RunState state = runApproving(workflow, scenario.requirement());

            assertEquals(StageStatus.SUCCEEDED, state.results().get("release").status());
        }
    }

    @Test
    void failingTestsRollBackEarlierWork() {
        List<String> undone = new ArrayList<>();
        Workflow workflow = DeliveryPipeline.build(SOURCES,
                SimulatedAgents.failingTests(), SimulatedAgents.documentation(), undone::add);

        RunState state = runApproving(workflow, Scenario.GREENFIELD.requirement());

        assertEquals(StageStatus.FAILED, state.results().get("testing").status());
        assertEquals(StageStatus.BLOCKED, state.results().get("release").status());
        assertEquals(2, undone.size());
    }

    @Test
    void documentationFallsBackAndIsFlagged() {
        Workflow workflow = DeliveryPipeline.build(SOURCES, SimulatedAgents.passingTests(),
                SimulatedAgents.failingDocumentation(), stage -> { });

        RunState state = runApproving(workflow, Scenario.GREENFIELD.requirement());

        assertEquals(3, state.results().get("documentation").attempts());
        assertEquals(true, state.results().get("release").output().contains("follow up"));
    }

    @Test
    void designThatCollectsPersonalDataIsRefused() {
        Workflow workflow = DeliveryPipeline.build(SOURCES, SimulatedAgents.passingTests(),
                SimulatedAgents.documentation(), stage -> { });

        RunState state = runApproving(workflow, "Store the IP address of every click");

        assertEquals(StageStatus.FAILED, state.results().get("design").status());
        assertEquals(false, Guardrails.noPersonalData().check("Do not store IP addresses.").isPresent());
    }

    @Test
    void everyScenarioIsBrokenIntoDependentTasks() {
        for (Scenario scenario : Scenario.values()) {
            Workflow workflow = DeliveryPipeline.build(SOURCES, SimulatedAgents.passingTests(),
                    SimulatedAgents.documentation(), stage -> { });

            RunState state = runApproving(workflow, scenario.requirement());
            String plan = state.results().get("planning").output();

            assertEquals(true, plan.startsWith("T1 ") && plan.contains("(after: T"));
        }
    }

    @Test
    void secretsInOutputAreRefused() {
        assertEquals(true, Guardrails.noSecrets().check("password = hunter2hunter2").isPresent());
        assertEquals(false, Guardrails.noSecrets().check("the API key header is required").isPresent());
    }

    @Test
    void impactAnalysisReadsTheRealCodebase() {
        assertEquals(true, ImpactAnalyzer.impactedFiles(SOURCES).contains("LinkService.java"));
    }
}
