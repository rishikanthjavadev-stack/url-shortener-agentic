# Testing

    mvn clean test

65 tests, also run by GitHub Actions on each pull request. They use in-memory databases, so they do not touch `./data`.

## What is covered

| Test class | Tests | Covers |
|---|---|---|
| LinkApiTest | 12 | Create, redirect, statistics, API key, bad and private URLs, unknown and expired links, custom aliases (create, taken, reserved, malformed) |
| UrlPolicyTest | 17 | Allowed targets; blocked schemes, hosts, address ranges and numeric IP forms |
| RateLimitInterceptorTest | 1 | Limit reached, then reset in the next window |
| ShortenerApplicationTest | 1 | The application starts |
| WorkflowEngineTest | 5 | Output passing, parallel stages, failed gates, cycles, unknown dependencies |
| GovernanceTest | 7 | Approval pause and resume, rejection, retries, fallback, rollback order, safe stop, entry gate |
| ObservabilityTest | 5 | Audit tampering, retry metrics, selective re-runs, fresh approval after a change |
| ReplanningGovernanceTest | 2 | No approval or release while something upstream is unfinished |
| ScenarioTest | 7 | Three scenarios reach release with task lists, rollback, documentation fallback, compliance and secret checks, impact scan |
| MavenTestAgentTest | 4 | Reading test totals, untrustworthy builds, timeout |
| StageControlsTest | 4 | Attempt timeout, growing retry waits, invalid timing, approval wait cancelled when another stage fails |

Link tests run through Spring and MockMvc. Orchestrator tests are plain JUnit with
small in-line agents. The scenario tests use a stand-in test agent, because running
the real one inside `mvn test` would call itself without end.

## Manual checks

- Create, redirect and statistics with `curl`.
- Each scenario from the console, including approval, requirement change,
  `--fail-tests` and `--fail-docs`.

## A defect found by running it

Changing the requirement at the release prompt allowed release to be approved while the
new design was still waiting for approval. Only direct dependencies were being checked.
The engine now checks everything upstream, and `ReplanningGovernanceTest` covers it.

## Not tested

- Simultaneous clicks on one link
- Two requests claiming the same alias at once (the unique column is the guard)
- Rate limiting through HTTP, and refusal when no API key is configured
- The console runner itself
- Load, performance and any database other than H2
- Code coverage is not measured
