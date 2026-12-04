package com.rishi.shortener.orchestration;

public enum EventType {
    ATTEMPT_STARTED,
    ATTEMPT_FAILED,
    FALLBACK_STARTED,
    SUCCEEDED,
    FAILED,
    AWAITING_APPROVAL,
    APPROVED,
    REJECTED,
    ROLLED_BACK,
    BLOCKED,
    STOP_REQUESTED,
    STOPPED,
    REQUIREMENT_CHANGED,
    INVALIDATED
}
