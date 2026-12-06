# CodeEval: Distributed GitHub Repository Evaluator

CS5800 Advanced Software Engineering, Final Project, **Part 2: Distributed Application**
Author: Anupama Singh, Cal Poly Pomona

CodeEval grades the engineering quality of any public GitHub repository. You paste a repository
URL; three independent services, connected only by **Apache Kafka**, fetch the repository through
the **public GitHub REST API**, analyze it with rules for its language, and return a 0–100 score
and letter grade. The score is built from six categories, each with findings and concrete
recommendations:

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
| Architecture | 3 microservices + Kafka (event-driven), database per service |
| Public API | GitHub REST API (`api.github.com`): repository, tree, README, languages, commits, rate limit |
| Custom REST API | `submission-service` `/api/evaluations` (+ read APIs on the other two services) |
| Message broker | Apache Kafka 4 (KRaft), 4 topics + 4 dead-letter topics |
| Stack | Java 26, Spring Boot 4.2, Spring for Apache Kafka 4.2, Spring Data JPA, H2, Gradle multi-module |
| Design patterns | 11 GoF patterns (see [docs/PATTERNS.md](docs/PATTERNS.md)) |
| Tests | 83 automated tests, including 7 end-to-end acceptance tests with embedded Kafka |
| Refactoring | `git diff v1-generated v2-refactored` (see [docs/REFACTORING.md](docs/REFACTORING.md)) |

## Services

| Service | Port | Responsibility | Owns (data) |
|---|---|---|---|
| `submission-service` | 8090 | Web UI and custom REST API; validates URLs; tracks status | `evaluations` table |
| `repo-fetcher-service` | 8091 | The only service that calls GitHub; caching and retries | in-memory cache, `processed_events` |
| `analyzer-service` | 8092 | Scores a repository snapshot with language-specific rule suites | `analysis_records` table |
| `common-events` | n/a | Shared library: event records, topic names, JSON mapper, consumer template | no data |

```
User → submission-service ──evaluation.requested──▶ repo-fetcher-service ──▶ GitHub API
             ▲                                              │
             │                                     repository.fetched
             │                     ┌────────────────────────┴───────────┐
             └──── (status ANALYZING) ◀──────────┘                      ▼
             ◀────────────── evaluation.completed ─────────────── analyzer-service
             ◀────────────── evaluation.failed (fetcher or analyzer)
```

## Documentation

| Document | Contents |
|---|---|
| [docs/requirements.md](docs/requirements.md) | Context, functional and non-functional requirements |
| [docs/use-cases.md](docs/use-cases.md) | Six use cases with main and alternative flows |
| [docs/architecture.md](docs/architecture.md) | Service boundaries, communication flow, data ownership, reliability, why this architecture |
| [docs/api.md](docs/api.md) | REST API reference with curl examples, and the event contracts |
| [docs/PATTERNS.md](docs/PATTERNS.md) | All 11 patterns: problem, location, reason |
| [docs/REFACTORING.md](docs/REFACTORING.md) | v1 → v2: smells, before/after code, benefits |
| [docs/PROMPTS.md](docs/PROMPTS.md) | AI prompts used and how the output was checked |
| [docs/uml/](docs/uml) | 11 UML diagrams (PlantUML + PNG) |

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
./scripts/run-services.sh       # builds and starts all three services (logs in ./logs)
```
Open **http://localhost:8090** and click one of the example repositories.

Stop everything:
```bash
./scripts/stop-services.sh
./scripts/stop-kafka.sh         # or: docker compose down
```

Run one service in development mode instead: `./gradlew :analyzer-service:bootRun`.

Everything in Docker (Kafka plus the three services): `docker compose --profile apps up --build`.
(The Docker files are provided for graders. The demo itself was run with Homebrew Kafka.)

### Test
```bash
./gradlew test       # all 83 tests; no Kafka or internet needed (embedded Kafka + stub GitHub)
```

| Module | Tests | What they cover |
|---|---|---|
| common-events | 8 | JSON round trip, unknown fields, deterministic ids, idempotent consumer |
| repo-fetcher-service | 14 | GitHub adapter against a mock server (200/404/403/409, truncation), cache proxy, retry command, consumer |
| analyzer-service | 26 | Each of the six analyzers, suite selection, weighted score and grades, consumer |
| submission-service | 28 | URL validation chain, status machine, facade with a real database, REST contract |
| acceptance-tests | 7 | All three services + embedded Kafka + stub GitHub, driven through the REST API |

## Quick demo (2 minutes)
1. Open http://localhost:8090 and submit `spring-projects/spring-petclinic`. The status moves
   QUEUED → ANALYZING → COMPLETED in about 5 seconds. Click the row to see the report.
2. Submit `psf/requests` (Python rules) and `golang/example` (generic rules); compare them on the leaderboard.
3. Submit `https://gitlab.com/a/b`: rejected with 400 before anything reaches Kafka.
4. Submit `someone/does-not-exist`: the fetcher publishes `EvaluationFailed`; the UI shows *Failed during FETCH*.
5. Submit `psf/requests` again: "GitHub fetch … (cache)". Check `curl localhost:8091/api/github/cache`.
6. Show the topics: `kafka-topics --bootstrap-server localhost:9092 --list | grep codeeval`.

## Git history
| Tag | Meaning |
|---|---|
| `v1-generated` | First working distributed version (three services, Kafka, GitHub), deliberately unrefined |
| `v2-refactored` | Refactored design: shared contracts, 11 patterns, idempotency, DLT, tests, docs |
