package com.rishi.shortener.orchestration;

import java.time.Duration;

/**
 * Controls for one stage. The fallback runs once if every attempt fails, and may be null.
 * The undo action runs if a later stage fails, and may be null. A timeout (null for none)
 * limits each attempt. The backoff is the wait after the first failed attempt and doubles
 * after each further one.
 */
public record StagePolicy(boolean requiresApproval, int maxAttempts, Agent fallback,
        Runnable undo, Duration timeout, Duration backoff) {

    public static final StagePolicy DEFAULT = new StagePolicy(false, 1, null, null);

    public StagePolicy {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
        if (timeout != null && (timeout.isZero() || timeout.isNegative())) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        backoff = backoff == null ? Duration.ZERO : backoff;
        if (backoff.isNegative()) {
            throw new IllegalArgumentException("backoff must not be negative");
        }
    }

    public StagePolicy(boolean requiresApproval, int maxAttempts, Agent fallback, Runnable undo) {
        this(requiresApproval, maxAttempts, fallback, undo, null, Duration.ZERO);
    }

    public StagePolicy withRetryTiming(Duration newTimeout, Duration newBackoff) {
        return new StagePolicy(requiresApproval, maxAttempts, fallback, undo, newTimeout, newBackoff);
    }
}
