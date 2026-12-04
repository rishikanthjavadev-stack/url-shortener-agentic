package com.rishi.shortener.orchestration;

public enum StageStatus {
    SUCCEEDED,
    FAILED,
    /** Not run because something else in the run failed. */
    BLOCKED,
    /** Paused until a person approves or rejects it. */
    AWAITING_APPROVAL,
    /** Succeeded, then undone because a later stage failed. */
    ROLLED_BACK,
    /** Not run because a safe stop was requested. */
    STOPPED
}
