package com.rishi.shortener.orchestration;

import java.time.Instant;

/** One entry in the audit log. The hash covers this entry and the hash before it. */
public record AuditEvent(
        long sequence,
        Instant at,
        String stage,
        EventType type,
        String actor,
        String detail,
        String hash) {
}
