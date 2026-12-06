# Engineering summary

## Plan and rationale

The work was split into small tasks with dependencies (see
[REQUIREMENTS.md](../REQUIREMENTS.md)) and merged through separate pull requests.

1. The shortener first, so the workflow has a real codebase to reason about.
2. URL policy, API key and rate limit, then click counts.
3. The engine: dependencies and gates, then approvals and recovery, then audit,
   metrics and re-planning.
4. The delivery pipeline and three scenarios on top.
5. The testing stage changed from a simulated report to a real `mvn test` run.
6. A check against the assignment found gaps, which were then closed: a release entry
   gate, a fallback, a compliance rule and a task breakdown for each scenario.

Most effort went into orchestration, which the assignment names as the main
differentiator.

## Delivered

- URL shortener API with tests
- Workflow engine with gates, approvals, bounded retries, fallback, rollback, safe
  stop, re-planning, audit log and run metrics
- Delivery pipeline with greenfield, brownfield and ambiguous scenarios, each broken
  into dependent tasks
- [API definition](openapi.yaml)
- Setup guide, [architecture](ARCHITECTURE.md) and [testing notes](TESTING.md)

## Where autonomy stops

Agents produce output on their own. Gates can refuse it (secrets, personal data,
failing tests, missing documentation), and a person must approve the design and the
release. A change upstream cancels earlier approvals. A person can
reject or stop a run at any approval prompt.

## Assumptions

Listed in [REQUIREMENTS.md](../REQUIREMENTS.md): single instance, prototype load, one
shared API key, 30-day default expiry, no personal data in analytics.

## Risks

| Risk | Current handling | Still needed |
|---|---|---|
| Shortener used to reach internal targets | URL policy blocks local and private addresses | Resolve DNS and check the result |
| Leaked or shared API key | Key from environment, constant-time comparison | Per-user keys and rotation |
| Abuse of the API | Per-address rate limit | Shared limiter; limit redirects too |
| Bad output accepted | Gates and human approval | Stronger checks once agents are model-backed |
| Lost or altered run history | Hash-chained log written at the end of a run | Durable, write-once storage |

## Limitations

- Apart from testing, the stage agents are rule-based. No code is generated.
- The brownfield scenario stops at impact analysis and a design. Custom aliases are
  not implemented.
- The ambiguous scenario and the compliance rule rely on keywords only.
- Task lists are fixed per scenario. They are shown to the approver but do not change
  which stages run.
- Re-planning re-runs affected stages; it does not add or remove stages.
- Rollback actions in the pipeline only report what would be undone.
- Run state is in memory. Timeouts cover only some stages and cannot kill an agent that ignores interruption.

## Use of AI

I used Claude to draft code, tests and documentation, in small steps. I ran the tests
and scenarios on my machine, reviewed the changes and merged them through pull
requests.

## With more time

Build custom aliases through the pipeline, add model-backed agents for requirements
and design, persist run state, put timeouts on every stage.
