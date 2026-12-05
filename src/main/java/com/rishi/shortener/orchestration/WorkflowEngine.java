package com.rishi.shortener.orchestration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Runs a workflow in waves. Every stage whose dependencies have succeeded runs in
 * parallel, and the wave is joined before the next one is chosen. The run pauses at
 * stages needing approval, and a failure rolls back completed work and ends the run.
 * On resume, a completed stage whose inputs have changed is run again. No stage starts
 * while anything upstream of it, however far back, is unfinished.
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
                invalidateStale(workflow, state);
                Map<Stage, Future<StageResult>> running = new LinkedHashMap<>();
                boolean gateFailed = false;
                for (Stage stage : ready(workflow, results)) {
                    String id = stage.id();
                    Map<String, String> inputs = inputsFor(stage, state);
                    String hash = fingerprint(workflow, stage, state);
                    // Checked first, so nobody is asked to approve a stage that cannot start.
                    Optional<String> refused = checkEntry(stage, inputs);
                    if (refused.isPresent()) {
                        results.put(id, StageResult.failed(refused.get(), 0));
                        state.audit().record(id, EventType.FAILED, "engine", refused.get());
                        gateFailed = true;
                        continue;
                    }
                    if (stage.policy().requiresApproval()) {
                        // A decision only counts for the inputs the approver was shown.
                        if (!hash.equals(state.inputHashes.get(id))) {
                            state.approved.remove(id);
                            state.rejected.remove(id);
                        }
                        if (state.rejected.contains(id)) {
                            results.put(id, StageResult.failed("Rejected by approver", 0));
                            state.audit().record(id, EventType.FAILED, "engine", "Rejected by approver");
                            gateFailed = true;
                            continue;
                        }
                        if (!state.approved.contains(id)) {
                            state.inputHashes.put(id, hash);
                            state.awaiting.add(id);
                            results.put(id, StageResult.notRun(
                                    StageStatus.AWAITING_APPROVAL, "Waiting for approval"));
                            state.audit().record(id, EventType.AWAITING_APPROVAL, "engine", "inputs " + hash);
                            continue;
                        }
                    }
                    state.awaiting.remove(id);
                    state.inputHashes.put(id, hash);
                    running.put(stage, executor.submit(() -> execute(stage, inputs, state.audit())));
                }
                running.forEach((stage, future) -> {
                    StageResult result = await(future);
                    results.put(stage.id(), result);
                    boolean ok = result.status() == StageStatus.SUCCEEDED;
                    state.audit().record(stage.id(), ok ? EventType.SUCCEEDED : EventType.FAILED, "engine",
                            ok ? "inputs " + state.inputHashes.get(stage.id())
                                    + " output " + Hashes.sha256(result.output())
                               : result.detail());
                });

                if (results.values().stream().anyMatch(r -> r.status() == StageStatus.FAILED)) {
                    rollBack(workflow, state);
                    markRemaining(workflow, state, StageStatus.BLOCKED, "Run ended after a failure");
                    break;
                }
                if (running.isEmpty() && !gateFailed) {
                    break; // finished, or waiting for a person
                }
            }
        }
        return state.results();
    }

    // A stage is stale when what it would receive now differs from what it ran with.
    private void invalidateStale(Workflow workflow, RunState state) {
        for (Stage stage : workflow.stages()) {
            StageResult result = state.results.get(stage.id());
            if (result == null || result.status() != StageStatus.SUCCEEDED
                    || !upstreamSucceeded(workflow, stage, state.results)) {
                continue;
            }
            if (!fingerprint(workflow, stage, state).equals(state.inputHashes.get(stage.id()))) {
                state.results.remove(stage.id());
                state.approved.remove(stage.id());
                state.audit().record(stage.id(), EventType.INVALIDATED, "engine", "Inputs changed");
            }
        }
    }

    // An approval covers everything upstream, so approval stages are fingerprinted on
    // all of it. Other stages only depend on what they are handed.
    private String fingerprint(Workflow workflow, Stage stage, RunState state) {
        TreeMap<String, String> seen = new TreeMap<>(inputsFor(stage, state));
        if (stage.policy().requiresApproval()) {
            upstreamOf(workflow, stage).forEach(id -> seen.put(id, state.results.get(id).output()));
        }
        return Hashes.sha256(seen.toString());
    }

    private Set<String> upstreamOf(Workflow workflow, Stage stage) {
        Set<String> found = new HashSet<>(stage.dependsOn());
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Stage other : workflow.stages()) {
                if (found.contains(other.id())) {
                    grew |= found.addAll(other.dependsOn());
                }
            }
        }
        return found;
    }

    private boolean upstreamSucceeded(Workflow workflow, Stage stage,
            Map<String, StageResult> results) {
        return upstreamOf(workflow, stage).stream().allMatch(id ->
                results.containsKey(id) && results.get(id).status() == StageStatus.SUCCEEDED);
    }

    private boolean endsRun(StageResult result) {
        return result.status() == StageStatus.FAILED || result.status() == StageStatus.STOPPED;
    }

    private List<Stage> ready(Workflow workflow, Map<String, StageResult> results) {
        return workflow.stages().stream()
                .filter(stage -> !results.containsKey(stage.id()))
                .filter(stage -> upstreamSucceeded(workflow, stage, results))
                .toList();
    }

    private void markRemaining(Workflow workflow, RunState state, StageStatus status, String detail) {
        EventType type = status == StageStatus.STOPPED ? EventType.STOPPED : EventType.BLOCKED;
        for (Stage stage : workflow.stages()) {
            if (state.results.putIfAbsent(stage.id(), StageResult.notRun(status, detail)) == null) {
                state.audit().record(stage.id(), type, "engine", detail);
            }
        }
    }

    // Newest work is undone first.
    private void rollBack(Workflow workflow, RunState state) {
        Map<String, StageResult> results = state.results;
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
                state.audit().record(id, EventType.ROLLED_BACK, "engine", "");
            } catch (RuntimeException e) {
                results.put(id, StageResult.failed("Rollback failed: " + e.getMessage(),
                        result.attempts()));
                state.audit().record(id, EventType.FAILED, "engine", "Rollback failed: " + e.getMessage());
            }
        }
    }

    private Map<String, String> inputsFor(Stage stage, RunState state) {
        Map<String, String> inputs = new LinkedHashMap<>();
        if (stage.dependsOn().isEmpty()) {
            inputs.put("requirement", state.requirement());
        }
        stage.dependsOn().forEach(id -> inputs.put(id, state.results.get(id).output()));
        return Map.copyOf(inputs);
    }

    private StageResult execute(Stage stage, Map<String, String> inputs, AuditLog audit) {
        int attempts = 0;
        StageResult last = null;
        while (attempts < stage.policy().maxAttempts()) {
            audit.record(stage.id(), EventType.ATTEMPT_STARTED, "engine", "attempt " + (attempts + 1));
            last = attempt(stage, stage.agent(), inputs, ++attempts);
            if (last.status() == StageStatus.SUCCEEDED) {
                return last;
            }
            audit.record(stage.id(), EventType.ATTEMPT_FAILED, "engine", last.detail());
        }
        if (stage.policy().fallback() != null) {
            audit.record(stage.id(), EventType.FALLBACK_STARTED, "engine", "");
            return attempt(stage, stage.policy().fallback(), inputs, ++attempts);
        }
        return last;
    }

    private Optional<String> checkEntry(Stage stage, Map<String, String> inputs) {
        try {
            return stage.entryGate().check(inputs).map(reason -> "Entry gate: " + reason);
        } catch (RuntimeException e) {
            return Optional.of("Entry gate error: " + e.getMessage());
        }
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
