# url-shortener-agentic

A URL shortener, plus a small orchestrator that takes a requirement through
requirements, planning, design, implementation, documentation, testing and release, with
quality gates and human approval.

- [Requirements and assumptions](REQUIREMENTS.md)
- [Architecture and design decisions](docs/ARCHITECTURE.md)
- [API definition](docs/openapi.yaml)
- [Testing](docs/TESTING.md)
- [Engineering summary](docs/SUMMARY.md)

## What is real and what is simulated

| Part | State |
|---|---|
| URL shortener API | Working service with tests |
| Orchestrator (dependencies, gates, approvals, retries, rollback, audit, metrics) | Working, with tests |
| Testing stage | Runs `mvn test` on this project |
| Requirements, planning, design, implementation, documentation, release stages | Rule-based stand-ins. No model is called and no code is generated |
| Rollback actions in the delivery pipeline | Print what would be undone |

## Setup

Needs Java 21 and Maven 3.9 or later. All commands run from the project root.

    mvn clean test

## Run the service

    export SHORTENER_API_KEY=choose-a-local-key
    mvn spring-boot:run

Create a link:

    curl -i -X POST localhost:8080/api/links \
      -H "X-API-Key: $SHORTENER_API_KEY" \
      -H "Content-Type: application/json" \
      -d '{"url":"https://example.com"}'

Optionally add `"expiresAt":"2030-01-01T00:00:00Z"`, or `"alias":"my-docs"` (3 to 16 letters, digits, `-` or `_`;
409 if taken). Links expire after 30 days by default.

Follow it, then read its click count (replace CODE):

    curl -i localhost:8080/CODE
    curl -H "X-API-Key: $SHORTENER_API_KEY" localhost:8080/api/links/CODE/stats

| Method | Path | Responses |
|---|---|---|
| POST | /api/links | 201, 400, 401, 409, 429 |
| GET | /api/links/{code}/stats | 200, 401, 404, 429 |
| GET | /{code} | 302, 404, 410 |

Without `SHORTENER_API_KEY`, every `/api` request is refused. Data is kept in `./data`.

## Run the scenarios

    mvn compile
    java -cp target/classes com.rishi.shortener.orchestration.scenario.ScenarioRunner greenfield

| Scenario | Requirement | What to look at |
|---|---|---|
| `greenfield` | Build a URL shortener with create, redirect and click analytics | The full flow, with approval at design and release |
| `brownfield` | Add custom aliases to existing short links | The task list, then a design listing impacted files and the routing change. The pipeline plans the change but does not write it. Custom aliases were then added in a separate pull request, not by the pipeline |
| `ambiguous` | Make links safer | The requirements stage flags the ambiguity and proposes a reading for a person to approve |

At each approval prompt:

- `y` approves, `n` rejects and ends the run
- `c` changes the requirement; affected stages run again and need approval again
- `s` stops the run safely

Add `--fail-tests` to see a failing test stage, retry and rollback. It substitutes a
failing report instead of breaking real tests.

Add `--fail-docs` to see retries and the documentation fallback.

To see the compliance rule, answer `c` at the design prompt, enter
`Store the IP address of every click`, then approve the new design. It is refused.

Each run writes its audit log to `runs/<scenario>-audit.log` and prints reliability
figures.
