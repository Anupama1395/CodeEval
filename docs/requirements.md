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

**Why distributed?** The three steps have different needs:

| Step | Need |
|---|---|
| Accepting requests | Must answer instantly and stay up |
| Fetching from GitHub | Slow (about 1 s), rate-limited, can fail; needs caching and retries |
| Analyzing | CPU work that should scale with demand |

Separating them lets each fail, scale and change on its own (see [architecture.md](architecture.md)).

## 2. Stakeholders
- **Developer / reviewer:** submits repositories and reads reports.
- **Operator:** runs the services, watches health, cache and GitHub quota.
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
| FR12 | Expose the analyzer's rubric and stored reports, and the fetcher's cache and quota | `AnalysisController`, `GitHubStatusController` |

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
| NFR9 | Testability | 83 automated tests; end-to-end tests need no network |
| NFR10 | Portability | Runs with Homebrew Kafka or Docker Compose; all ports and URLs configurable via environment |

## 5. Scope limits
- Public repositories only (private ones need a token with access).
- Static analysis of file names and metadata; source code is not compiled or executed.
- Large repositories: the first 3,000 paths are analyzed (a note is added to the report).
