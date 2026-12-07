# CodeEval: Context and Requirements

## 1. Context
Teams that review code, choose open-source dependencies, or grade student and candidate projects
repeatedly ask the same questions about a repository: *Is it documented? Is it tested? Is it
built automatically? Is anyone maintaining it? Can I legally use it?* Answering by hand takes 10–20
minutes per repository and different reviewers answer differently.

CodeEval automates this first-pass review. It collects data from the GitHub REST API and applies
the same transparent, explainable rules to every repository, adjusted for its language ecosystem
(a Python project is not penalized for lacking `src/test/java`). The result is a score, a grade
and a list of specific recommendations.

The same idea is used in AI research operations, where engineers evaluate many code samples or
model-generated repositories consistently and at scale.

**Why distributed?** The steps have different needs:

| Step | Need |
|---|---|
| Accepting requests | Must answer instantly and stay up |
| Fetching from GitHub | Slow (about 1 s), rate-limited, can fail; needs caching and retries |
| Analyzing | CPU work that should scale with demand |
| Notifying people | Calls third-party webhooks that may be slow or down; must never slow down or break an evaluation |

Separating them lets each fail, scale and change on its own (see [architecture.md](architecture.md)).

## 2. Stakeholders
- **Developer / reviewer:** submits repositories and reads reports.
- **Operator:** runs the services, watches health, cache and GitHub quota.
- **Team lead / subscriber:** wants to be told in Slack, Discord or another tool when an evaluation finishes, fails or scores badly.
- **Course grader:** checks the architecture, patterns, tests and refactoring.

## 3. Functional requirements

| ID | Requirement | Where |
|---|---|---|
| FR1 | Accept a repository as a full URL, `github.com/owner/repo`, a git SSH URL or `owner/repo` | `GitHubUrlRule` |
| FR2 | Reject invalid input (blank, too long, non-GitHub host, bad names, GitHub pages) with all reasons | URL rule chain, HTTP 400 |
| FR3 | Return immediately (202 Accepted) and process asynchronously | `EvaluationController` |
| FR4 | Do not start a second evaluation of a repository that is already being evaluated | `EvaluationFacade.submit` |
| FR5 | Fetch metadata, file tree, README, languages and recent commits from the GitHub API | `GitHubRepositoryAdapter` |
| FR6 | Score six categories (0–100) with findings and recommendations | `analyzers/*` |
| FR7 | Apply ecosystem-specific rules for JVM, Python and JavaScript/TypeScript, with generic rules otherwise | `AnalyzerSuite` subclasses |
| FR8 | Compute a weighted overall score and an A–F grade | `EvaluationReport.Builder`, `Grade` |
| FR9 | Show live status: PENDING → QUEUED → ANALYZING → COMPLETED / FAILED | `EvaluationStatus`, UI polling |
| FR10 | Report failures with the stage (SUBMISSION, FETCH, ANALYSIS) and a readable reason | `EvaluationFailed` |
| FR11 | Provide a leaderboard (best score per repository) and statistics | `/leaderboard`, `/stats` |
| FR11a | Show portfolio insights: score trend, grade spread, category averages with best and weakest repository, languages, most common recommendations | `/insights`, `InsightsCalculator`, Insights page |
| FR11b | Compare two to four repositories category by category, with the winner of each category and each one's top recommendations | Compare page (`#/compare?ids=…`) |
| FR11c | Show the Kafka messages flowing between the services live (sender, consumers, topic, details, transit time, counts per topic), and the messages of one evaluation on its report | `/activity`, `/{id}/trace`, `PipelineActivity`, Live pipeline page |
| FR12 | Expose the analyzer's rubric and stored reports, and the fetcher's cache and quota | `AnalysisController`, `GitHubStatusController` |
| FR13 | Let users subscribe webhooks with a repository filter (`*`, `owner/*`, `owner/name`) and a choice of outcomes (all, failures, low grades) | `POST /api/subscriptions`, `NotificationRule` |
| FR14 | Send each outcome to every matching subscriber in the format it asked for (Slack, Discord, JSON), with the grade, score, weakest area and a tip | `CompositeChannel`, `WebhookChannel`, `MessageFormat` |
| FR15 | Keep a history of notifications with the result of every delivery, and let users send a test message | `GET /api/notifications`, `POST /api/subscriptions/{id}/test` |

## 4. Non-functional requirements

| ID | Quality | Requirement and how it is met |
|---|---|---|
| NFR1 | Responsiveness | POST answers in milliseconds; the work happens in other services |
| NFR2 | Reliability | Each consumer is idempotent (processed-events table, deterministic event ids); retries with backoff; dead-letter topics |
| NFR3 | Consistency | Status only moves forward; `@Version` optimistic locking; events keyed by evaluation id keep per-evaluation order |
| NFR4 | Fault isolation | If GitHub or the analyzer is down, submissions are still accepted and queued in Kafka |
| NFR5 | Rate-limit friendliness | 10-minute cache (Proxy); no retry on rate limit; optional token |
| NFR6 | Performance | A typical evaluation completes in 3–6 s (measured on real repositories) |
| NFR7 | Security | Only GitHub URLs; names validated before any API call; token only from the environment; no repository code is downloaded or executed |
| NFR8 | Maintainability | Patterns isolate change: a new language is one suite class, a new check is one analyzer |
| NFR9 | Testability | 120 automated tests; end-to-end tests need no network |
| NFR11 | Extensibility | A new consumer service can be added without changing the others (shown by the notification service) |
| NFR12 | Isolation from third parties | A failing webhook is retried on its own and recorded; it never blocks a partition or re-notifies other subscribers |
| NFR13 | Usability | One consistent web UI for both services: sidebar navigation, search, filters and paging on lists, live progress, clear empty, loading and error states |
| NFR10 | Portability | Runs with Homebrew Kafka or Docker Compose; all ports and URLs configurable via environment |

## 5. Scope limits
- Public repositories only (private ones need a token with access).
- Static analysis of file names and metadata; source code is not compiled or executed.
- Large repositories: the first 3,000 paths are analyzed (a note is added to the report).
