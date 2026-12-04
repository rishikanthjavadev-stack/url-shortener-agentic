package com.rishi.shortener.link;

import java.time.Instant;

public record LinkResponse(String code, String shortUrl, Instant expiresAt) {
}
