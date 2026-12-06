package com.rishi.shortener.link;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
public class LinkController {

    private final LinkService service;

    public LinkController(LinkService service) {
        this.service = service;
    }

    @PostMapping("/api/links")
    public ResponseEntity<LinkResponse> create(@Valid @RequestBody CreateLinkRequest request) {
        Link link = service.create(request.url(), request.expiresAt(), request.alias());
        URI shortUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/{code}")
                .build(link.getCode());
        return ResponseEntity.created(shortUrl)
                .body(new LinkResponse(link.getCode(), shortUrl.toString(), link.getExpiresAt()));
    }

    @GetMapping("/api/links/{code}/stats")
    public LinkStats stats(@PathVariable String code) {
        return service.stats(code);
    }

    // 302 rather than 301 so browsers keep coming back and clicks can be counted.
    // Matches generated codes (7 characters) and custom aliases (3 to 16).
    @GetMapping("/{code:[A-Za-z0-9_-]{3,16}}")
    public ResponseEntity<Void> redirect(@PathVariable String code) {
        Link link = service.visit(code);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(link.getTargetUrl()))
                .build();
    }
}
