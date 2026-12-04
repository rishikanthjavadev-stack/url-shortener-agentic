package com.rishi.shortener.orchestration;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A set of stages whose dependencies form a directed acyclic graph. */
public record Workflow(List<Stage> stages) {

    public Workflow {
        stages = List.copyOf(stages);
        validate(stages);
    }

    private static void validate(List<Stage> stages) {
        Set<String> ids = new HashSet<>();
        for (Stage stage : stages) {
            if (!ids.add(stage.id())) {
                throw new IllegalArgumentException("Duplicate stage: " + stage.id());
            }
        }
        for (Stage stage : stages) {
            if (!ids.containsAll(stage.dependsOn())) {
                throw new IllegalArgumentException("Unknown dependency in stage: " + stage.id());
            }
        }
        // Keep removing stages whose dependencies are met. Anything left over is a cycle.
        Set<String> resolved = new HashSet<>();
        boolean progressed = true;
        while (progressed) {
            progressed = false;
            for (Stage stage : stages) {
                if (!resolved.contains(stage.id()) && resolved.containsAll(stage.dependsOn())) {
                    resolved.add(stage.id());
                    progressed = true;
                }
            }
        }
        if (resolved.size() != stages.size()) {
            throw new IllegalArgumentException("Dependency cycle in workflow");
        }
    }
}
