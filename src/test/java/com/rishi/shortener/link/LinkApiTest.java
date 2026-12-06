package com.rishi.shortener.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:links",
        "shortener.api-key=test-key"
})
@AutoConfigureMockMvc
class LinkApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private LinkRepository repository;

    @Test
    void createsLinkAndRedirectsToTarget() throws Exception {
        String body = mvc.perform(post("/api/links")
                        .header("X-API-Key", "test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com/page\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = json.readTree(body).get("code").asText();

        mvc.perform(get("/" + code))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/page"));
    }

    private ResultActions createWithAlias(String alias)
            throws Exception {
        return mvc.perform(post("/api/links")
                .header("X-API-Key", "test-key")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://example.com/docs\",\"alias\":\"" + alias + "\"}"));
    }

    @Test
    void createsLinkWithCustomAliasAndRedirects() throws Exception {
        createWithAlias("my-docs")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("my-docs"));

        mvc.perform(get("/my-docs"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/docs"));
    }

    @Test
    void takenAliasIsRefusedWithConflict() throws Exception {
        createWithAlias("taken-one").andExpect(status().isCreated());

        createWithAlias("taken-one").andExpect(status().isConflict());
    }

    @Test
    void reservedAndMalformedAliasesAreRefused() throws Exception {
        createWithAlias("api").andExpect(status().isBadRequest());
        createWithAlias("ab").andExpect(status().isBadRequest());
        createWithAlias("has space").andExpect(status().isBadRequest());
        createWithAlias("far-too-long-for-the-column").andExpect(status().isBadRequest());
    }

    @Test
    void generatedCodesStillWorkWithoutAnAlias() throws Exception {
        String body = mvc.perform(post("/api/links")
                        .header("X-API-Key", "test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertEquals(7, json.readTree(body).get("code").asText().length());
    }

    @Test
    void rejectsNonHttpUrl() throws Exception {
        mvc.perform(post("/api/links")
                        .header("X-API-Key", "test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"javascript:alert(1)\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsCreateWithoutApiKey() throws Exception {
        mvc.perform(post("/api/links")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsPrivateTarget() throws Exception {
        mvc.perform(post("/api/links")
                        .header("X-API-Key", "test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://192.168.1.10/admin\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void countsClicksAndReportsStats() throws Exception {
        Instant now = Instant.now();
        repository.save(new Link("counted", "https://example.com", now, now.plusSeconds(60)));

        mvc.perform(get("/counted")).andExpect(status().isFound());
        mvc.perform(get("/counted")).andExpect(status().isFound());

        mvc.perform(get("/api/links/counted/stats").header("X-API-Key", "test-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clicks").value(2))
                .andExpect(jsonPath("$.lastAccessedAt").isNotEmpty());
    }

    @Test
    void statsRequireApiKey() throws Exception {
        mvc.perform(get("/api/links/counted/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    void returnsNotFoundForUnknownCode() throws Exception {
        mvc.perform(get("/zzzzzzz")).andExpect(status().isNotFound());
    }

    @Test
    void returnsGoneForExpiredLink() throws Exception {
        Instant past = Instant.now().minusSeconds(60);
        repository.save(new Link("expired", "https://example.com", past.minusSeconds(60), past));

        mvc.perform(get("/expired")).andExpect(status().isGone());
    }
}
