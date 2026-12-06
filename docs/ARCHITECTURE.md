# Architecture

## Components

One Maven module with two independent parts.

| Package | Responsibility |
|---|---|
| `link` | Create, redirect, expiry, click counts, URL policy |
| `common` | API key and rate limit checks on `/api/**` |
| `orchestration` | Generic workflow engine. Knows nothing about URL shortening |
| `orchestration.scenario` | The delivery pipeline, its agents and guardrails, the console runner |

The service uses Spring Boot, JPA and an H2 file database. The orchestrator is plain
Java with no framework, so it can be tested without starting the application.

## Request flow

    POST /api/links  -> rate limit -> API key -> validation -> URL policy -> save
    GET  /{code}     -> look up -> check expiry -> count the click -> 302

## Delivery pipeline

```mermaid
flowchart LR
    R[requirements] --> P[planning<br/>task list]
    P --> D[design<br/>compliance check, approval]
    R --> D
    D --> I[implementation<br/>secret check]
    D --> W[documentation<br/>secret check, fallback]
    I --> T[testing<br/>real mvn test]
    W --> T
    T --> L[release<br/>entry gate, approval]
    W --> L
```

## Orchestration model

A workflow is a set of stages whose dependencies form a directed acyclic graph.
Duplicate ids, unknown dependencies and cycles are rejected when it is built.

Each stage has an agent (does the work), an entry gate and an exit gate (checks), and
a policy: approval needed, maximum attempts, fallback agent and undo action.

### Control flow

1. Pick every stage whose upstream stages have all succeeded.
2. Stages that need approval pause. The rest run in parallel on virtual threads.
3. Wait for the whole wave, record results, and repeat.
4. A failed or rejected stage ends the run: completed stages are undone newest first,
   and the remaining ones are marked blocked.
5. When only approvals are left, the engine returns. `resume` continues the same run.

| Concern | How it is handled |
|---|---|
| Retries | Bounded by `maxAttempts`. An optional backoff waits before the next attempt and doubles each time |
| Timeouts | An optional timeout per attempt. A late agent is abandoned and the attempt fails; one that ignores interruption keeps running in the background |
| Fallback | Runs once after the last attempt, through the same exit gate |
| Safe stop | Checked between waves, so running stages finish |
| Context and lineage | Stage outputs are kept in run state; the audit log records input and output hashes |
| Re-planning | Each stage stores a hash of its inputs. On resume, a stage whose inputs changed runs again |
| Approval scope | An approval stage hashes everything upstream, so any upstream change voids it |
| Audit | Append-only entries, each hashing the one before it |
| Metrics | Success rate, retries, fallbacks, rollbacks, mean time to recovery and end-to-end time, derived from the audit log |

Release has an entry gate: it needs a passing test report and documentation. Entry gates
are checked before anyone is asked to approve. If the documentation agent fails twice, a
basic template is used and marked for review.

### Guardrails

| Area | Control |
|---|---|
| Security | Implementation and documentation output is refused if it looks like it holds a secret |
| Quality | Release cannot start unless the test run reports no failures |
| Compliance | A design that collects personal data such as IP addresses is refused (keyword check) |
| Change control | A person approves the design and the release |

## Decisions and trade-offs

| Decision | Why | Cost |
|---|---|---|
| Own small engine, not a workflow product | The orchestration rules are the point of the exercise and stay readable | No persistence, scheduling or UI |
| Run in waves | Simple to follow and test | A fast stage waits for the slowest one in its wave |
| Run state in memory | Enough for a single console session | A run is lost if the process exits |
| Rule-based agents | Repeatable runs, no API key | Little real reasoning; no generated code |
| 302, not 301 | Browsers return each time, so clicks are counted | More load on the service |
| Random 7-character codes | Hard to guess, no counter to coordinate | Needs a uniqueness check |
| Custom aliases share the code column (3 to 16 characters) | One lookup path and no data migration | Aliases and generated codes share a namespace; a few names are reserved |
| Click count updated in the database | Concurrent clicks are not lost | A write on every redirect |
| H2 file database | No setup for the reviewer | Not suitable for several instances |

## Security notes and known gaps

- One shared API key. There are no users or per-link ownership.
- The URL policy blocks local and private targets but does not resolve DNS, so a public
  name pointing to a private address gets through. Single-word hosts such as `intranet` are refused.
- The short URL in a create response is built from the request's host header, so it is only as trustworthy as the proxy in front of the service.
- Two requests generating the same random code at the same moment would make one fail with a server error. The unique column prevents a duplicate; a retry is not implemented. Custom aliases return 409 in that case.
- The rate limit is per client address, in memory, and covers `/api/**` only. Redirects
  are not limited.
- The hash chain shows edits to past entries. It does not stop someone who can rewrite
  the whole log, or notice entries removed from the end.
- Timeouts are set on implementation and documentation only, and cannot stop an agent that ignores interruption. Planning, design, release and the test stage have none (the test command has its own).

## Next steps toward production

Persist run state, start stages as soon as their own dependencies finish, add stage
timeouts on every stage, use PostgreSQL with Flyway, cache redirects and batch click
updates, and replace the stand-in agents with model-backed ones behind the same
`Agent` interface and gates.
