package com.rishi.shortener.orchestration;

import java.util.Optional;

/** A check on entering or leaving a stage. An empty result means the check passed. */
@FunctionalInterface
public interface Gate<T> {

    Optional<String> check(T value);

    static <T> Gate<T> open() {
        return value -> Optional.empty();
    }
}
