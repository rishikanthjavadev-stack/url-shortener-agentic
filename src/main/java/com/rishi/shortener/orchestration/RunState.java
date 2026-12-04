package com.rishi.shortener.orchestration;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Everything kept between pauses of one run. */
public class RunState {

    private final String requirement;
    final Map<String, StageResult> results = new LinkedHashMap<>();
    private final Set<String> approved = ConcurrentHashMap.newKeySet();
    private final Set<String> rejected = ConcurrentHashMap.newKeySet();
    private volatile boolean stopRequested;

    public RunState(String requirement) {
        this.requirement = requirement;
    }

    public void approve(String stageId) {
        approved.add(stageId);
    }

    public void reject(String stageId) {
        rejected.add(stageId);
    }

    /** Stages already running are allowed to finish; no new ones start. */
    public void requestStop() {
        stopRequested = true;
    }

    public String requirement() {
        return requirement;
    }

    public Map<String, StageResult> results() {
        return Collections.unmodifiableMap(results);
    }

    boolean isApproved(String stageId) {
        return approved.contains(stageId);
    }

    boolean isRejected(String stageId) {
        return rejected.contains(stageId);
    }

    boolean stopRequested() {
        return stopRequested;
    }
}
