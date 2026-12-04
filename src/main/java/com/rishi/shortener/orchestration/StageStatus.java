package com.rishi.shortener.orchestration;

public enum StageStatus {
    SUCCEEDED,
    FAILED,
    /** Not run because something upstream did not succeed. */
    BLOCKED
}
