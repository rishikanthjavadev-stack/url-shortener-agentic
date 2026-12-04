package com.rishi.shortener.link;

import java.time.Instant;

public record LinkStats(String code, long clicks, Instant lastAccessedAt, Instant expiresAt) {
}
