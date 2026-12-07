# CodeEval: Distributed GitHub Repository Evaluator

CS5800 Advanced Software Engineering, Final Project, **Part 2: Distributed Application**
Author: Anupama Singh, Cal Poly Pomona

CodeEval grades the engineering quality of any public GitHub repository. You paste a repository
URL; independent services, connected only by **Apache Kafka**, fetch the repository through
the **public GitHub REST API**, analyze it with rules for its language, and return a 0–100 score
and letter grade. The score is built from six categories, each with findings and concrete
recommendations. A fourth service then notifies subscribers (Slack, Discord or any webhook) of
the outcomes they care about.

| Category | Weight | Examples of what is checked |
|---|---|---|
| Documentation | 20% | README length, install and usage sections, code examples, docs folder |
| Testing | 25% | Test files found with the language's conventions, test-to-source ratio, test setup, coverage |
| Structure | 15% | Build manifest, .gitignore, conventional source folders, lint config, tidy root |
| CI/CD | 15% | GitHub Actions or other CI, Dependabot/Renovate, Docker |
| Activity | 15% | Days since last push, recent commits, number of authors, archived flag |
| Community | 10% | License, contributing guide, code of conduct, templates, topics, stars |

| | |
|---|---|
| Architecture | 4 microservices + Kafka (event-driven), database per service |
| Public API | GitHub REST API (`api.github.com`): repository, tree, README, languages, commits, rate limit |
| Custom REST API | `submission-service` `/api/evaluations`, `notification-service` `/api/subscriptions` and `/api/notifications` (+ read APIs on the other services) |
| Message broker | Apache Kafka 4 (KRaft), 4 topics + 4 dead-letter topics |
| Stack | Java 26, Spring Boot 4.2, Spring for Apache Kafka 4.2, Spring Data JPA, H2, Gradle multi-module |
| Design patterns | 15 patterns: 14 GoF + Specification (see [docs/PATTERNS.md](docs/PATTERNS.md)) |
| Web UI | One product UI across two services: shared sidebar, design system and page shell kept once in `ui/` and copied into each service at build time |
| Tests | 120 automated tests, including 8 end-to-end acceptance tests with embedded Kafka |
| Refactoring | `git diff v1-generated v2-refactored` (see [docs/REFACTORING.md](docs/REFACTORING.md)) |

## Services

| Service | Port | Responsibility | Owns (data) |
|---|---|---|---|
| `submission-service` | 8090 | Web UI and custom REST API; validates URLs; tracks status | `evaluations` table |
| `repo-fetcher-service` | 8091 | The only service that calls GitHub; caching and retries | in-memory cache, `processed_events` |
| `analyzer-service` | 8092 | Scores a repository snapshot with language-specific rule suites | `analysis_records` table |
| `notification-service` | 8093 | Notifies webhook subscribers (Slack, Discord, JSON) of outcomes matching their rules; added later without changing the other services | `subscriptions`, `notifications`, `tracked_evaluations` |
| `common-events` | n/a | Shared library: event records, topic names, JSON mapper, consumer template | no data |

```
User → submission-service ──evaluation.requested──▶ repo-fetcher-service ──▶ GitHub API
             ▲                                              │
             │                                     repository.fetched
             │                     ┌────────────────────────┴───────────┐
             └──── (status ANALYZING) ◀──────────┘                      ▼
             ◀────────────── evaluation.completed ─────────────── analyzer-service
             ◀────────────── evaluation.failed (fetcher or analyzer)

evaluation.requested / .completed / .failed ──▶ notification-service ──▶ Slack · Discord · any webhook
                                               (own consumer group: a second, independent subscriber)
```

## Documentation

| Document | Contents |
|---|---|
| [docs/requirements.md](docs/requirements.md) | Context, functional and non-functional requirements |
| [docs/use-cases.md](docs/use-cases.md) | Eight use cases with main and alternative flows |
| [docs/architecture.md](docs/architecture.md) | Service boundaries, communication flow, data ownership, reliability, why this architecture |
| [docs/api.md](docs/api.md) | REST API reference with curl examples, and the event contracts |
| [docs/PATTERNS.md](docs/PATTERNS.md) | All 15 patterns: problem, location, reason |
| [docs/REFACTORING.md](docs/REFACTORING.md) | v1 → v2: smells, before/after code, benefits; v3: extension without modification |
| [docs/PROMPTS.md](docs/PROMPTS.md) | AI prompts used and how the output was checked |
| [docs/uml/](docs/uml) | 13 UML diagrams (PlantUML + PNG) |

## Setup

### Requirements
- Java 26 (the Gradle toolchain is set to 26)
- Apache Kafka 4.x on `localhost:9092`, using **one** of:
  - Homebrew (macOS): `brew install kafka`, then `./scripts/start-kafka.sh`
  - Docker: `docker compose up -d kafka`
- Internet access to `api.github.com`
- Optional: a GitHub token for 5,000 instead of 60 requests per hour (one evaluation needs 5):
  `export GITHUB_TOKEN=<token>`. The token is read from the environment only and is never stored.

### Run
```bash
./scripts/start-kafka.sh        # or: docker compose up -d kafka
./scripts/run-services.sh       # builds and starts all four services (logs in ./logs)
```
Open **http://localhost:8090**. The sidebar has two sections:
- **Evaluate** (submission-service, 8090): Overview with the submit box and live stats, Evaluations
  (search, status and grade filters, paging), a report page per evaluation with its Kafka message
  trace, the **Live pipeline** (every Kafka message between the four services as it happens: a flow
  diagram whose topics light up, counts per topic, and a filterable feed), the Leaderboard,
  **Insights** (score trend, grade spread, category health with the best and weakest repository,
  languages, and the advice given to the most repositories) and **Compare** (two to four
  repositories side by side: a dot plot per category, a score table with the winner of each row,
  and what each one should fix first).
- **Notify** (notification-service, 8093): Subscriptions, Delivery log and a Test inbox.

The stylesheet, icons and page shell live once in `ui/`; Gradle copies them into both services'
`static/ui/` folder, so the two services look and behave as one application.
Optional: `export NOTIFY_WEBHOOK_URL=<Slack or Discord webhook URL> NOTIFY_WEBHOOK_FORMAT=SLACK` before
starting subscribes that webhook automatically.

Stop everything:
```bash
./scripts/stop-services.sh
./scripts/stop-kafka.sh         # or: docker compose down
```

Run one service in development mode instead: `./gradlew :analyzer-service:bootRun`.

Everything in Docker (Kafka plus the four services): `docker compose --profile apps up --build`.
(The Docker files are provided for graders. The demo itself was run with Homebrew Kafka.)

### Test
```bash
./gradlew test       # all 120 tests; no Kafka or internet needed (embedded Kafka + stub GitHub)
```

| Module | Tests | What they cover |
|---|---|---|
| common-events | 8 | JSON round trip, unknown fields, deterministic ids, idempotent consumer |
| repo-fetcher-service | 14 | GitHub adapter against a mock server (200/404/403/409, truncation), cache proxy, retry command, consumer |
| analyzer-service | 26 | Each of the six analyzers, suite selection, weighted score and grades, consumer |
| submission-service | 39 | URL validation chain, status machine, facade with a real database, REST contract, insights calculator, pipeline activity feed, packaged web UI |
| notification-service | 25 | Specification rules, Composite channel, Decorator retries, Bridge formats against a real HTTP server, consumers, REST contract, packaged web UI |
| acceptance-tests | 8 | All four services + embedded Kafka + stub GitHub + stub webhooks, driven through the REST API |

## Quick demo (2 minutes)
1. Open http://localhost:8090 and submit `spring-projects/spring-petclinic`. The report page opens and its
   progress tracker moves Submitted → Fetched → Analyzed → Completed in about 5 seconds.
2. Submit `psf/requests` (Python rules) and `golang/example` (generic rules); compare them on the leaderboard.
3. Submit `https://gitlab.com/a/b`: rejected with 400 before anything reaches Kafka.
4. Submit `someone/does-not-exist`: the fetcher publishes `EvaluationFailed`; the report shows the failed step and the reason.
5. Submit `psf/requests` again: "GitHub fetch … (cache)". Check `curl localhost:8091/api/github/cache`.
6. Show the topics: `kafka-topics --bootstrap-server localhost:9092 --list | grep codeeval`.
7. Open **Notify → Subscriptions**, add a subscription to the built-in test inbox (Slack format), press *Send test*, then
   evaluate a repository and watch the message arrive in **Test inbox** and the **Delivery log**.
8. Open **Insights**: the score trend (hover a point), the grade bar, the weakest category across all
   repositories and the most common advice. Then **Compare**: pick `psf/requests`, `spring-projects/spring-petclinic`
   and `golang/example` to see who leads in each category.
9. Open **Live pipeline** and submit `spring-projects/spring-petclinic` from that page: `evaluation.requested`,
   then `repository.fetched`, then `evaluation.completed` light up in the flow diagram, and each message appears in the
   feed with who sent it, who consumed it and how long it took. Submit `someone/does-not-exist` to see an
   `evaluation.failed` message. The report page shows the same messages as a *Message trace*.

## Git history
| Tag | Meaning |
|---|---|
| `v1-generated` | First working distributed version (three services, Kafka, GitHub), deliberately unrefined |
| `v2-refactored` | Refactored design: shared contracts, 11 patterns, idempotency, DLT, tests, docs |
| `v2-final` | v2 with the fixes found in real runs (the version before the notification service) |
| `v3-notifications` | Fourth service (notification-service) with 4 more patterns; no other service changed |
| `v4-ui` | One product web UI across both UI services, shared from `ui/` (R12); no API changed |
| `v5-insights` | Insights and Compare pages; new read-only endpoint `GET /api/evaluations/insights` (R13) |
| `v6-pipeline` | Live pipeline page and per-report message trace; `GET /api/evaluations/activity` and `/{id}/trace` (R14) |
| `part2-final` | **Final submission** (same commit as the latest version) |
