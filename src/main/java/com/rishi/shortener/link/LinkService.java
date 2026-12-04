package com.rishi.shortener.link;

import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LinkService {

    private static final Duration DEFAULT_TTL = Duration.ofDays(30);
    private static final int MAX_CODE_ATTEMPTS = 5;

    private final LinkRepository repository;
    private final ShortCodeGenerator generator;

    private final UrlPolicy urlPolicy;

    public LinkService(LinkRepository repository, ShortCodeGenerator generator, UrlPolicy urlPolicy) {
        this.repository = repository;
        this.generator = generator;
        this.urlPolicy = urlPolicy;
    }

    public Link create(String targetUrl, Instant expiresAt) {
        if (!urlPolicy.isAllowed(targetUrl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL is not allowed");
        }
        Instant now = Instant.now();
        Instant expiry = expiresAt != null ? expiresAt : now.plus(DEFAULT_TTL);
        return repository.save(new Link(unusedCode(), targetUrl, now, expiry));
    }

    /** Looks up a link for redirecting and counts the visit. */
    public Link visit(String code) {
        Link link = find(code);
        if (link.isExpiredAt(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Link has expired");
        }
        repository.recordClick(code, Instant.now());
        return link;
    }

    public LinkStats stats(String code) {
        Link link = find(code);
        return new LinkStats(link.getCode(), link.getClickCount(),
                link.getLastAccessedAt(), link.getExpiresAt());
    }

    private Link find(String code) {
        return repository.findByCode(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown link"));
    }

    // The unique constraint on the column is the final guard if two requests race.
    private String unusedCode() {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String code = generator.next();
            if (!repository.existsByCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate an unused short code");
    }
}
