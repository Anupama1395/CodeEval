# CodeEval: AI-Assisted Development Log (Prompts)

The assignment allows an LLM to do the implementation, as long as I understand and can explain
the code. This log records the instructions I gave and how each result was checked.

**Tool:** Claude Code (Claude Opus 5.5) in the Claude desktop app, working directly in this repository.

## Phase 0: Choosing the application
**Prompt (summary):** "For Part 2, I need a different application from Part 1 (EvalStudio). It must
use a public API, a custom REST API and Kafka or RabbitMQ, with at least seven design patterns.
It should be relevant to an AI research-operations / code role."

**Decision:** CodeEval, which evaluates GitHub repositories with the GitHub REST API (public API)
and Kafka. Homebrew Kafka for the demo, plus a docker-compose file for graders. Commits stay
local; I push to GitHub myself.

## Phase 1: First working version (tag `v1-generated`)
**Prompt (summary):** "Create a Gradle multi-module project with three Spring Boot 4 services:
submission (REST API + simple page, H2), repo fetcher (calls the GitHub API) and analyzer (scores
documentation, tests, structure, CI, activity, community). Connect them with Kafka topics. Keep it
minimal: it should work end to end."

**My check:** built the jars, started Kafka and the services, submitted spring-petclinic, and saw it
go QUEUED → COMPLETED with grade A.

## Phase 2: Smell review
**Prompt:** "Review v1 as a senior engineer. List the code smells and distributed-systems risks
(duplication, error handling, ordering, idempotency, retries, configuration, testing)."

**Outcome:** the ten smells R1–R10 in REFACTORING.md.

## Phase 3: Refactoring (tag `v2-refactored`)
**Instructions (summary):**
1. "Extract the event contracts and topic names into a `common-events` library with a single JSON mapper (Singleton) and a Template Method consumer that skips duplicate event ids."
2. "Add retries with backoff and dead-letter topics; unreadable JSON goes to the DLT immediately."
3. "In the fetcher, separate the HTTP client from the mapping (Adapter), add a TTL cache with the same interface (Proxy), and retry temporary GitHub errors through a Command executor. No retry for 404 or rate limits."
4. "In the analyzer, one Strategy class per category, language suites created by a Factory Method, a final template `analyze()`, and a Builder that computes the weighted score."
5. "In the submission service, validate URLs with a Chain of Responsibility, put the use case in a Facade, make status changes forward-only with optimistic locking, and return problem details."
6. "Write unit tests for each part and acceptance tests that start all three services with embedded Kafka and a stub GitHub."

**My checks:**
- `./gradlew test`: 83/83 pass.
- A real run against GitHub with 4 repositories, a missing repository and an invalid URL (results in REFACTORING.md).
- Read the logs to confirm the duplicate, cache and dead-letter paths ran in the acceptance tests.

**Problems found and fixed:**
- Spring Boot 4 moved `RestClient.Builder` auto-configuration into `spring-boot-starter-restclient`.
- Three services in one test JVM would all read `application.properties`, so each service has its
  own config name (`submission`, `fetcher`, `analyzer`).
- GitHub returns 409 for empty repositories; the client treats this as "no files".
- The test-to-source ratio double-counted test files (found by reading a real report); fixed with a regression test.
- Large trees were cut alphabetically, which dropped root files such as `gradlew` (found on spring-boot); the adapter now always keeps root, first-level and `.github/` entries. (A first attempt that sorted all paths by depth dropped deep test folders and lowered spring-boot from B to C, so it was replaced.)
- The first version of the run script wrote PID files to the wrong folder; fixed and re-run.

## Phase 4: Documentation
**Instruction:** "Write the README with setup, then requirements, use cases, architecture (service
boundaries, communication flow, data ownership, why this architecture), API, patterns,
refactoring, and 11 UML diagrams in PlantUML."

## Phase 5: Extension (v3, notification service)
**Instruction:** "Add a fourth service that notifies webhook subscribers (Slack, Discord, JSON) of
evaluation outcomes. It must not change the other services. Use Specification for subscription
rules, Composite for fan-out to many destinations, Decorator for per-webhook retries and Bridge for
channel × message format. Add unit tests for each pattern, a REST contract test, and an acceptance
scenario with stub webhooks."

**My checks:**
- `git diff v2-refactored v3-notifications -- submission-service repo-fetcher-service analyzer-service common-events` shows only the UI link; no Java code changed.
- `./gradlew test`: 108/108.
- Real run: subscriptions in Slack and Discord format to the built-in demo receiver; golang/example (D) reached both, a missing repository only the "all outcomes" one; an invalid subscription got 400 with both errors.

**Problems found and fixed:**
- The DLT acceptance test expected one dead-lettered copy; with two consumer groups there are two. The expectation was corrected (this is the intended behaviour).
- During the first start the service replayed old events and a failure arrived before its request, giving the title "Evaluation of evaluation <id> failed". The title now falls back to "Evaluation <id> failed" (tested).

## What I verified myself
- I can explain every message in the flow and why each service owns its data (architecture.md §2–4).
- Each pattern in PATTERNS.md exists at the stated class.
- I ran the tests and the real system, and checked the UI.
