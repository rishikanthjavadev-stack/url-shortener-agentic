package com.rishi.shortener.orchestration;

import java.time.Clock;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Everything kept between pauses of one run. */
public class RunState {

    private volatile String requirement;
    private final AuditLog audit;
    final Map<String, StageResult> results = new LinkedHashMap<>();
    /** Hash of the inputs each stage last ran with, or was last put up for approval with. */
    final Map<String, String> inputHashes = new ConcurrentHashMap<>();
    final Set<String> awaiting = ConcurrentHashMap.newKeySet();
    final Set<String> approved = ConcurrentHashMap.newKeySet();
    final Set<String> rejected = ConcurrentHashMap.newKeySet();
    private volatile boolean stopRequested;

    public RunState(String requirement) {
        this(requirement, Clock.systemUTC());
    }

    public RunState(String requirement, Clock clock) {
        this.requirement = requirement;
        this.audit = new AuditLog(clock);
    }

    public void approve(String stageId, String approver) {
        requireWaiting(stageId);
        approved.add(stageId);
        audit.record(stageId, EventType.APPROVED, approver, "");
    }

    public void reject(String stageId, String approver) {
        requireWaiting(stageId);
        rejected.add(stageId);
        audit.record(stageId, EventType.REJECTED, approver, "");
    }

    /** Stages already running are allowed to finish; no new ones start. */
    public void requestStop(String actor) {
        stopRequested = true;
        audit.record("-", EventType.STOP_REQUESTED, actor, "");
    }

    /** Takes effect on the next resume, which re-runs whatever the change affects. */
    public void changeRequirement(String newRequirement, String actor) {
        requirement = newRequirement;
        audit.record("-", EventType.REQUIREMENT_CHANGED, actor, newRequirement);
    }

    public String requirement() {
        return requirement;
    }

    public Map<String, StageResult> results() {
        return Collections.unmodifiableMap(results);
    }

    public AuditLog audit() {
        return audit;
    }

    boolean stopRequested() {
        return stopRequested;
    }

    private void requireWaiting(String stageId) {
        if (!awaiting.contains(stageId)) {
            throw new IllegalStateException("Stage is not waiting for approval: " + stageId);
        }
    }
}
