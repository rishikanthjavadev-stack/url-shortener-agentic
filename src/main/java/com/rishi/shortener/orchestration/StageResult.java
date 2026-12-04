package com.rishi.shortener.orchestration;

/** Output is set on success; detail explains anything else. Attempts counts agent calls. */
public record StageResult(StageStatus status, String output, String detail, int attempts) {

    static StageResult succeeded(String output, int attempts) {
        return new StageResult(StageStatus.SUCCEEDED, output, null, attempts);
    }

    static StageResult failed(String detail, int attempts) {
        return new StageResult(StageStatus.FAILED, null, detail, attempts);
    }

    static StageResult notRun(StageStatus status, String detail) {
        return new StageResult(status, null, detail, 0);
    }
}
