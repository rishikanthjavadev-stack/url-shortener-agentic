package com.rishi.shortener.link;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LinkService {

    private static final Duration DEFAULT_TTL = Duration.ofDays(30);
    private static final int MAX_CODE_ATTEMPTS = 5;
    // Names the application itself answers on, so an alias must not shadow them.
    private static final Set<String> RESERVED = Set.of("api", "error", "static", "actuator");

    private final LinkRepository repository;
    private final ShortCodeGenerator generator;

    private final UrlPolicy urlPolicy;

    public LinkService(LinkRepository repository, ShortCodeGenerator generator, UrlPolicy urlPolicy) {
        this.repository = repository;
        this.generator = generator;
        this.urlPolicy = urlPolicy;
    }

    /** Creates a link. A null alias means a generated code. */
    public Link create(String targetUrl, Instant expiresAt, String alias) {
        if (!urlPolicy.isAllowed(targetUrl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL is not allowed");
        }
        Instant now = Instant.now();
        Instant expiry = expiresAt != null ? expiresAt : now.plus(DEFAULT_TTL);
        if (alias == null) {
            return repository.save(new Link(unusedCode(), targetUrl, now, expiry));
        }
        if (RESERVED.contains(alias.toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Alias is reserved");
        }
        if (repository.existsByCode(alias)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Alias is already taken");
        }
        try {
            return repository.save(new Link(alias, targetUrl, now, expiry));
        } catch (DataIntegrityViolationException e) {
            // Someone took it between the check and the save.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Alias is already taken");
        }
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
