package com.rishi.shortener.orchestration;

import java.util.Map;
import java.util.Set;

public record Stage(
        String id,
        Set<String> dependsOn,
        Gate<Map<String, String>> entryGate,
        Agent agent,
        Gate<String> exitGate,
        StagePolicy policy) {

    public Stage(String id, Set<String> dependsOn, Gate<Map<String, String>> entryGate,
            Agent agent, Gate<String> exitGate) {
        this(id, dependsOn, entryGate, agent, exitGate, StagePolicy.DEFAULT);
    }

    public static Stage of(String id, Set<String> dependsOn, Agent agent) {
        return new Stage(id, dependsOn, Gate.open(), agent, Gate.open());
    }

    public Stage with(StagePolicy newPolicy) {
        return new Stage(id, dependsOn, entryGate, agent, exitGate, newPolicy);
    }
}
