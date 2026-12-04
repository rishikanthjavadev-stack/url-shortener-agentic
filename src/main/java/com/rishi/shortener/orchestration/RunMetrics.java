package com.rishi.shortener.orchestration;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reliability figures for one run, derived from its audit log. Mean time to recovery
 * covers stages that failed an attempt and later succeeded. End-to-end latency includes
 * time spent waiting for approval.
 */
public record RunMetrics(
        long succeeded,
        long failed,
        double successRate,
        long retries,
        long fallbacks,
        long rollbacks,
        Duration meanTimeToRecovery,
        Duration endToEnd) {

    public static RunMetrics from(List<AuditEvent> events) {
        long succeeded = count(events, EventType.SUCCEEDED);
        long failed = count(events, EventType.FAILED);
        long finished = succeeded + failed;

        Map<String, AuditEvent> firstFailure = new HashMap<>();
        long retries = 0;
        long recoveries = 0;
        Duration recoveryTime = Duration.ZERO;
        for (AuditEvent e : events) {
            if (e.type() == EventType.ATTEMPT_STARTED && !e.detail().equals("attempt 1")) {
                retries++;
            } else if (e.type() == EventType.ATTEMPT_FAILED) {
                firstFailure.putIfAbsent(e.stage(), e);
            } else if (e.type() == EventType.SUCCEEDED && firstFailure.containsKey(e.stage())) {
                recoveryTime = recoveryTime.plus(
                        Duration.between(firstFailure.remove(e.stage()).at(), e.at()));
                recoveries++;
            }
        }
        return new RunMetrics(
                succeeded,
                failed,
                finished == 0 ? 0 : (double) succeeded / finished,
                retries,
                count(events, EventType.FALLBACK_STARTED),
                count(events, EventType.ROLLED_BACK),
                recoveries == 0 ? Duration.ZERO : recoveryTime.dividedBy(recoveries),
                events.isEmpty() ? Duration.ZERO
                        : Duration.between(events.getFirst().at(), events.getLast().at()));
    }

    private static long count(List<AuditEvent> events, EventType type) {
        return events.stream().filter(e -> e.type() == type).count();
    }
}
