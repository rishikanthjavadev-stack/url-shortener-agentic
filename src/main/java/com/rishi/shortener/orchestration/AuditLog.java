package com.rishi.shortener.orchestration;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Append-only, hash-chained record of a run, so that edits to past entries are detectable. */
public class AuditLog {

    private final Clock clock;
    private final List<AuditEvent> events = new ArrayList<>();

    AuditLog(Clock clock) {
        this.clock = clock;
    }

    synchronized void record(String stage, EventType type, String actor, String detail) {
        long sequence = events.size() + 1;
        Instant at = clock.instant();
        String previous = events.isEmpty() ? "" : events.getLast().hash();
        String hash = hashOf(previous, sequence, at, stage, type, actor, detail);
        events.add(new AuditEvent(sequence, at, stage, type, actor, detail, hash));
    }

    public synchronized List<AuditEvent> events() {
        return List.copyOf(events);
    }

    public static boolean isIntact(List<AuditEvent> events) {
        String previous = "";
        long expected = 1;
        for (AuditEvent e : events) {
            String hash = hashOf(previous, e.sequence(), e.at(), e.stage(), e.type(),
                    e.actor(), e.detail());
            if (e.sequence() != expected++ || !hash.equals(e.hash())) {
                return false;
            }
            previous = e.hash();
        }
        return true;
    }

    private static String hashOf(String previous, long sequence, Instant at, String stage,
            EventType type, String actor, String detail) {
        return Hashes.sha256(previous, Long.toString(sequence), at.toString(), stage,
                type.name(), actor, detail);
    }
}
