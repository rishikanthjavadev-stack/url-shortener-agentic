# URL Shortener: Requirements and Plan

## Problem
Build a service that turns long URLs into short ones and counts their use, plus a
workflow that takes a requirement through design, code, test and release with
human approval at the risky points.

## Open questions and working assumptions

| Question | Assumption |
|---|---|
| Who can create links? | Anyone with an API key |
| How long do links live? | 30 days unless the request sets another expiry |
| Custom aliases? | Added later as an optional 3 to 16 character alias; 409 if taken. Generated codes are unchanged |
| Same URL submitted twice? | A new code each time, so click counts stay separate |
| What do analytics include? | Total clicks and last accessed time, no IP addresses |
| Which URLs are blocked? | Non-http(s), localhost and private network addresses |
| Expected load? | Single instance, prototype scale |

## API

| Method | Path | Result |
|---|---|---|
| POST | /api/links | 201 with short code; 400 bad URL or alias; 401 no key; 409 alias taken; 429 rate limit |
| GET | /{code} | 302 redirect; 404 unknown; 410 expired |
| GET | /api/links/{code}/stats | 200 with click count and last access |

## Tasks

| ID | Task | Depends on |
|---|---|---|
| T1 | Project skeleton (Java 21, Spring Boot, H2) | none |
| T2 | Create and redirect | T1 |
| T3 | URL validation and rate limit | T2 |
| T4 | Click analytics | T2 |
| T5 | Orchestrator: stages, dependencies, gates | T1 |
| T6 | Approvals, retries, rollback, safe stop | T5 |
| T7 | Audit log, metrics, re-planning | T5 |
| T8 | Three scenarios | T3, T4, T6, T7 |
| T9 | Documentation and final summary | T8 |
| T10 | Stage timeouts and retry backoff | T6 |
| T11 | Custom aliases (the brownfield change) | T2, T8 |

T3 and T4 can run in parallel, as can the shortener (T2 to T4) and the orchestrator (T5 to T7).

## Not covered
Custom domains, user accounts, multi-instance deployment.
