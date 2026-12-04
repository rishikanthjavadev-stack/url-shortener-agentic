package com.rishi.shortener.orchestration;

/** Output is set on success; detail explains a failure or block. */
public record StageResult(StageStatus status, String output, String detail) {

    static StageResult succeeded(String output) {
        return new StageResult(StageStatus.SUCCEEDED, output, null);
    }

    static StageResult failed(String detail) {
        return new StageResult(StageStatus.FAILED, null, detail);
    }

    static StageResult blocked(String detail) {
        return new StageResult(StageStatus.BLOCKED, null, detail);
    }
}
