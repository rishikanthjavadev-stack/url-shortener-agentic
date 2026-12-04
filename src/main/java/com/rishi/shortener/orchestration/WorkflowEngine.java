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
 * parallel, and the wave is joined before the next one is chosen. The run pauses at
 * stages needing approval, and a failure rolls back completed work and ends the run.
 */
public class WorkflowEngine {

    public Map<String, StageResult> run(Workflow workflow, String requirement) {
        return resume(workflow, new RunState(requirement));
    }

    /** Starts or continues a run. Stages that already succeeded are not repeated. */
    public Map<String, StageResult> resume(Workflow workflow, RunState state) {
        Map<String, StageResult> results = state.results;
        if (results.values().stream().anyMatch(this::endsRun)) {
            return state.results();
        }
        results.values().removeIf(result -> result.status() == StageStatus.AWAITING_APPROVAL);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            while (true) {
                if (state.stopRequested()) {
                    markRemaining(workflow, state, StageStatus.STOPPED, "Safe stop requested");
                    break;
                }
                Map<Stage, Future<StageResult>> running = new LinkedHashMap<>();
                boolean rejected = false;
                for (Stage stage : ready(workflow, results)) {
                    if (stage.policy().requiresApproval() && state.isRejected(stage.id())) {
                        results.put(stage.id(), StageResult.failed("Rejected by approver", 0));
                        rejected = true;
                    } else if (stage.policy().requiresApproval() && !state.isApproved(stage.id())) {
                        results.put(stage.id(), StageResult.notRun(
                                StageStatus.AWAITING_APPROVAL, "Waiting for approval"));
                    } else {
                        Map<String, String> inputs = inputsFor(stage, state);
                        running.put(stage, executor.submit(() -> execute(stage, inputs)));
                    }
                }
                running.forEach((stage, future) -> results.put(stage.id(), await(future)));

                if (results.values().stream().anyMatch(r -> r.status() == StageStatus.FAILED)) {
                    rollBack(workflow, results);
                    markRemaining(workflow, state, StageStatus.BLOCKED, "Run ended after a failure");
                    break;
                }
                if (running.isEmpty() && !rejected) {
                    break; // finished, or waiting for a person
                }
            }
        }
        return state.results();
    }

    private boolean endsRun(StageResult result) {
        return result.status() == StageStatus.FAILED || result.status() == StageStatus.STOPPED;
    }

    private List<Stage> ready(Workflow workflow, Map<String, StageResult> results) {
        return workflow.stages().stream()
                .filter(stage -> !results.containsKey(stage.id()))
                .filter(stage -> stage.dependsOn().stream().allMatch(id ->
                        results.containsKey(id) && results.get(id).status() == StageStatus.SUCCEEDED))
                .toList();
    }

    private void markRemaining(Workflow workflow, RunState state, StageStatus status, String detail) {
        workflow.stages().forEach(stage ->
                state.results.putIfAbsent(stage.id(), StageResult.notRun(status, detail)));
    }

    // Newest work is undone first.
    private void rollBack(Workflow workflow, Map<String, StageResult> results) {
        Map<String, Stage> byId = new LinkedHashMap<>();
        workflow.stages().forEach(stage -> byId.put(stage.id(), stage));
        List<String> completed = new ArrayList<>(results.keySet());
        for (String id : completed.reversed()) {
            StageResult result = results.get(id);
            Runnable undo = byId.get(id).policy().undo();
            if (result.status() != StageStatus.SUCCEEDED || undo == null) {
                continue;
            }
            try {
                undo.run();
                results.put(id, new StageResult(StageStatus.ROLLED_BACK, result.output(),
                        "Undone after a later failure", result.attempts()));
            } catch (RuntimeException e) {
                results.put(id, StageResult.failed("Rollback failed: " + e.getMessage(),
                        result.attempts()));
            }
        }
    }

    private Map<String, String> inputsFor(Stage stage, RunState state) {
        Map<String, String> inputs = new LinkedHashMap<>();
        inputs.put("requirement", state.requirement());
        stage.dependsOn().forEach(id -> inputs.put(id, state.results.get(id).output()));
        return Map.copyOf(inputs);
    }

    private StageResult execute(Stage stage, Map<String, String> inputs) {
        try {
            Optional<String> refused = stage.entryGate().check(inputs);
            if (refused.isPresent()) {
                return StageResult.failed("Entry gate: " + refused.get(), 0);
            }
        } catch (RuntimeException e) {
            return StageResult.failed("Entry gate error: " + e.getMessage(), 0);
        }
        int attempts = 0;
        StageResult last = null;
        while (attempts < stage.policy().maxAttempts()) {
            last = attempt(stage, stage.agent(), inputs, ++attempts);
            if (last.status() == StageStatus.SUCCEEDED) {
                return last;
            }
        }
        if (stage.policy().fallback() != null) {
            return attempt(stage, stage.policy().fallback(), inputs, ++attempts);
        }
        return last;
    }

    // Fallback output goes through the same exit gate as the main agent.
    private StageResult attempt(Stage stage, Agent agent, Map<String, String> inputs, int number) {
        try {
            String output = agent.run(inputs);
            if (output == null) {
                return StageResult.failed("Agent returned no output", number);
            }
            return stage.exitGate().check(output)
                    .map(reason -> StageResult.failed("Exit gate: " + reason, number))
                    .orElseGet(() -> StageResult.succeeded(output, number));
        } catch (Exception e) {
            return StageResult.failed("Error: " + e.getMessage(), number);
        }
    }

    private StageResult await(Future<StageResult> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return StageResult.failed("Interrupted", 0);
        } catch (ExecutionException e) {
            return StageResult.failed("Error: " + e.getCause().getMessage(), 0);
        }
    }
}
