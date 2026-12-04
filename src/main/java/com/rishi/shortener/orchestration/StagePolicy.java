package com.rishi.shortener.orchestration;

/**
 * Controls for one stage. The fallback runs once if every attempt fails, and may be null.
 * The undo action runs if a later stage fails, and may be null.
 */
public record StagePolicy(boolean requiresApproval, int maxAttempts, Agent fallback, Runnable undo) {

    public static final StagePolicy DEFAULT = new StagePolicy(false, 1, null, null);

    public StagePolicy {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
    }
}
