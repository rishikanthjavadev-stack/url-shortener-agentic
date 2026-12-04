package com.rishi.shortener.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Fixed one-minute window per client address. Counts are held in memory, per instance. */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final int limit;
    private final Map<String, Integer> counts = new HashMap<>();
    private long window;

    public RateLimitInterceptor(@Value("${shortener.rate-limit-per-minute}") int limit) {
        this.limit = limit;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (tryAcquire(request.getRemoteAddr(), System.currentTimeMillis() / 60_000)) {
            return true;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", "60");
        return false;
    }

    synchronized boolean tryAcquire(String client, long currentWindow) {
        if (currentWindow != window) {
            window = currentWindow;
            counts.clear();
        }
        return counts.merge(client, 1, Integer::sum) <= limit;
    }
}
