package com.rishi.shortener.link;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UrlPolicyTest {

    private final UrlPolicy policy = new UrlPolicy();

    @ParameterizedTest
    @ValueSource(strings = {"https://example.com/a?b=1", "http://8.8.8.8/"})
    void allowsPublicTargets(String url) {
        assertTrue(policy.isAllowed(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ftp://example.com", "http://localhost:8080", "http://LOCALHOST./",
        "http://127.0.0.1", "http://127.1", "http://2130706433", "http://0x7f000001", "http://0177.0.0.1", "http://10.0.0.5",
        "http://169.254.169.254/latest", "http://[::1]/", "http://[fd00::1]/",
        "http://printer.local", "http://intranet/wiki", "http://user:pw@example.com", "https://example.com/a|b"
    })
    void blocksUnsafeTargets(String url) {
        assertFalse(policy.isAllowed(url));
    }
}
