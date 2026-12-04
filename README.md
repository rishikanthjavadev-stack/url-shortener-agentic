# url-shortener-agentic

URL shortener with an orchestrated delivery workflow. Work in progress.

## Run

Needs Java 21 and Maven.

    mvn test
    export SHORTENER_API_KEY=choose-a-local-key
    mvn spring-boot:run

Create a link:

    curl -i -X POST localhost:8080/api/links \
      -H "X-API-Key: $SHORTENER_API_KEY" \
      -H "Content-Type: application/json" \
      -d '{"url":"https://example.com"}'

Click counts for a link:

    curl -H "X-API-Key: $SHORTENER_API_KEY" localhost:8080/api/links/CODE/stats

Without SHORTENER_API_KEY set, all /api requests are refused.

See REQUIREMENTS.md for scope and assumptions.
