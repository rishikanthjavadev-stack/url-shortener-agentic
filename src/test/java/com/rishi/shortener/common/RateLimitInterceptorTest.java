package com.rishi.shortener.common;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RateLimitInterceptorTest {

    @Test
    void blocksAboveLimitAndResetsInNextWindow() {
        RateLimitInterceptor limiter = new RateLimitInterceptor(2);

        assertTrue(limiter.tryAcquire("a", 1));
        assertTrue(limiter.tryAcquire("a", 1));
        assertFalse(limiter.tryAcquire("a", 1));
        assertTrue(limiter.tryAcquire("b", 1));
        assertTrue(limiter.tryAcquire("a", 2));
    }
}
