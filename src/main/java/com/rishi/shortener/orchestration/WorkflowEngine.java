package com.rishi.shortener.orchestration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Runs a workflow in waves. Every stage whose dependencies have succeeded runs in
 * parallel, and the wave is joined before the next one is chosen.
 */
public class WorkflowEngine {

    public Map<String, StageResult> run(Workflow workflow, String requirement) {
        Map<String, StageResult> results = new LinkedHashMap<>();
        List<Stage> pending = new ArrayList<>(workflow.stages());

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            while (!pending.isEmpty()) {
                List<Stage> ready = pending.stream()
                        .filter(stage -> results.keySet().containsAll(stage.dependsOn()))
                        .toList();
                Map<Stage, Future<StageResult>> running = new LinkedHashMap<>();
                for (Stage stage : ready) {
                    if (stage.dependsOn().stream()
                            .allMatch(id -> results.get(id).status() == StageStatus.SUCCEEDED)) {
                        Map<String, String> inputs = inputsFor(stage, requirement, results);
                        running.put(stage, executor.submit(() -> execute(stage, inputs)));
                    } else {
                        results.put(stage.id(), StageResult.blocked("Upstream stage did not succeed"));
                    }
                }
                running.forEach((stage, future) -> results.put(stage.id(), await(future)));
                pending.removeAll(ready);
            }
        }
        return results;
    }

    private Map<String, String> inputsFor(Stage stage, String requirement,
            Map<String, StageResult> results) {
        Map<String, String> inputs = new LinkedHashMap<>();
        inputs.put("requirement", requirement);
        stage.dependsOn().forEach(id -> inputs.put(id, results.get(id).output()));
        return Map.copyOf(inputs);
    }

    private StageResult execute(Stage stage, Map<String, String> inputs) {
        try {
            Optional<String> refused = stage.entryGate().check(inputs);
            if (refused.isPresent()) {
                return StageResult.failed("Entry gate: " + refused.get());
            }
            String output = stage.agent().run(inputs);
            if (output == null) {
                return StageResult.failed("Agent returned no output");
            }
            return stage.exitGate().check(output)
                    .map(reason -> StageResult.failed("Exit gate: " + reason))
                    .orElseGet(() -> StageResult.succeeded(output));
        } catch (Exception e) {
            return StageResult.failed("Error: " + e.getMessage());
        }
    }

    private StageResult await(Future<StageResult> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return StageResult.failed("Interrupted");
        } catch (ExecutionException e) {
            return StageResult.failed("Error: " + e.getCause().getMessage());
        }
    }
}
