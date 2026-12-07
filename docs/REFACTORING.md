# CodeEval: Refactoring Summary

| | |
|---|---|
| Before | tag `v1-generated`: the first working version. Three services, Kafka and GitHub, about 350 lines, no tests. |
| After | tag `v2-refactored`: same features and topics' purpose, plus reliability. 11 patterns, 83 tests. |
| See the diff | `git diff v1-generated v2-refactored` |

v1 worked end to end: spring-petclinic was graded A through all three services. It was kept
deliberately simple so the refactoring targets real smells, not invented ones. The method was to
first list every smell, then fix each one with the smallest structure that removes it, and to
verify the result with tests and a real run.

## Short summary

| # | Smell in v1 | Refactoring | Result |
|---|---|---|---|
| R1 | Topic names and message shapes copied into every service as strings and `Map`s | Extract a shared contract module | `common-events`: `Topics`, event records, `EventMapper` |
| R2 | Listener calls GitHub inline and passes raw maps around | Extract Class + Adapter | `GitHubClient`, `GitHubRepositoryAdapter`, `RepositorySnapshot` |
| R3 | `catch (Exception)` swallows errors; failures are lost | Replace with specific exceptions; failure events; DLT | Clear reasons in the UI; poison messages go to `*.DLT` |
| R4 | No retries; every evaluation calls GitHub again | Command + invoker; Proxy | Retries temporary errors only; 10-minute cache |
| R5 | One 80-line scoring method with language `if` chains | Replace Conditional with Polymorphism: Strategy, Factory Method, Template Method, Builder | 6 analyzers, 4 suites, one report builder |
| R6 | Fat controller: inline regex, repository and Kafka calls; entity with public fields | Chain of Responsibility + Facade + encapsulation + DTO | Thin controller; 7 accepted URL forms; problem details |
| R7 | No idempotency; any event overwrites the status; messages without key | Idempotent consumer + forward-only state machine + optimistic lock + key | Correct under duplicates and out-of-order delivery |
| R8 | Fire-and-forget `send`; broker failure invisible | Publisher that waits for the acknowledgement | 503 + FAILED instead of a request stuck in QUEUED |
| R9 | Hardcoded URL, no timeouts, new HTTP client for each message | Externalize configuration; one configured client bean | `codeeval.github.*`, environment variables, 10 s timeouts |
| R10 | No automated tests | Add unit, slice and acceptance tests | 83 tests; end-to-end without network |

---

## R1. Shared contracts instead of duplicated strings and maps
**Before:** each service typed the topic names and built or read anonymous maps:
```java
// submission-service EvaluationController
Map<String, Object> event = new HashMap<>();
event.put("evaluationId", e.id);
event.put("owner", e.owner);
event.put("repo", e.repo);
kafka.send("evaluation-requested", json.writeValueAsString(event));

// repo-fetcher-service FetchListener
@KafkaListener(topics = "evaluation-requested", groupId = "repo-fetcher")
...
String repo = (String) request.get("repo");
```
A typo in a topic or key ("repo" vs "repository") compiles fine and silently breaks the system.

**After:** `common-events` defines `Topics.EVALUATION_REQUESTED` and typed records, and all JSON goes
through the `EventMapper` singleton:
```java
publisher.publish(Topics.EVALUATION_REQUESTED,
        EvaluationRequested.of(evaluation.getId(), url.owner(), url.repository(), clock.instant()));

@KafkaListener(topics = Topics.EVALUATION_REQUESTED, groupId = "repo-fetcher-service")
```
**Benefit:** the compiler checks the contracts, and there is one documented format. The module
contains no business logic and no database access, so the services stay independent.

## R2. Extract the GitHub adapter
**Before:** 40 lines inside the Kafka listener: a new `RestClient` per message, string-concatenated
URLs, casts like `((Map<?, ?>) info.get("license")).get("spdx_id")`, and an untyped map as the result.

**After:**
- `GitHubClient`: HTTP only (timeouts, headers, optional token, error translation).
- `GitHubRepositoryAdapter implements RepositorySource`: maps GitHub's JSON to `RepositorySnapshot`.
- The listener only says `executor.execute(new FetchRepositoryCommand(repositories, repository))`.

**Benefit:** GitHub knowledge lives in two classes. The mapping is tested against a mock server
(`GitHubRepositoryAdapterTest`), including the empty-repository (409) case that v1 crashed on.

## R3. Stop swallowing exceptions
**Before:**
```java
} catch (Exception e) {                          // fetcher: every error looks the same
    failed.put("reason", "Fetch failed");
}
} catch (Exception e) { e.printStackTrace(); }    // analyzer: evaluation stays ANALYZING forever
} catch (Exception ex) { System.out.println("could not update: " + ex.getMessage()); }  // submission
```
**After:**
- `RepositoryNotFoundException` and `GitHubUnavailableException(rateLimited)` say what happened.
- The fetcher publishes `EvaluationFailed(FETCH, "Repository x/y was not found on GitHub (it may be private or misspelled)")`.
- The analyzer publishes `EvaluationFailed(ANALYSIS, …)` if a rule throws.
- Unexpected consumer errors are retried and then moved to `<topic>.DLT` by `DefaultErrorHandler`.
- Invalid JSON goes straight to the DLT.

**Benefit:** the user sees why an evaluation failed; no evaluation is left stuck; no message blocks a partition.

## R4. Retries and caching
**Before:** one attempt per call; repeating an evaluation always made 5 new GitHub calls (60 allowed per hour).

**After:** `RetryingCommandExecutor` runs `FetchRepositoryCommand` up to 3 times with 1 s and 2 s
pauses, but never for a 404 or a rate limit. `CachingRepositorySource` (Proxy) serves repeated
requests for 10 minutes.

**Benefit:** temporary GitHub errors no longer fail evaluations, and repeated evaluations are
instant and free. Both behaviors are proven by tests (`RetryingCommandExecutorTest`,
`secondEvaluationUsesTheCache`).

## R5. Break up the scoring method
**Before:** `AnalyzeListener.onFetched` computed every category in one method:
```java
for (Object p : paths) {
    String s = ((String) p).toLowerCase();
    if ("Java".equals(lang) && s.contains("src/test/")) testFiles++;
    else if ("Python".equals(lang) && (s.contains("test_") || s.startsWith("tests/"))) testFiles++;
    else if ("JavaScript".equals(lang) && (s.contains(".test.") || s.contains(".spec."))) testFiles++;
    else if (s.contains("test")) testFiles++;    // bug: also counts any Java file whose path contains "test"
}
...
double score = doc * 0.2 + tests * 0.25 + structure * 0.15 + ci * 0.15 + activity * 0.15 + community * 0.1;
```
There were no explanations, and nothing could be tested on its own.

**After:**
- **Strategy:** six `RepositoryAnalyzer` classes, each returning a `CategoryResult` with findings and recommendations.
- **Factory Method:** `JvmSuite`, `PythonSuite`, `JavaScriptSuite` and `GenericSuite` create analyzers configured with their `TestConvention` and `BuildConvention`.
- **Template Method:** `AnalyzerSuite.analyze()` fixes the order of steps.
- **Builder:** `EvaluationReport.Builder` computes the weighted score and grade; weights live in the `Category` enum.

**Benefit:** every rule is tested separately (26 analyzer tests). Reports explain themselves
("Add a Usage section"). Adding a language or category is one class.

## R6. Thin controller, real validation
**Before:**
```java
Matcher m = Pattern.compile("https?://github\\.com/([\\w.-]+)/([\\w.-]+)").matcher(url.trim());
...
e.repo = m.group(2).replace(".git", "");   // bug: "my.github.io" becomes "myhub.io"
repository.save(e);
kafka.send(...);
return ResponseEntity.accepted().body(e);  // exposes the JPA entity with public fields
```
v1 rejected `owner/repo` and `git@github.com:…`, accepted `github.com/orgs/x`, and returned
`{"error": …}` with no list of problems.

**After:**
- A chain of 5 `UrlRule`s (`NotBlankRule` → `LengthRule` → `GitHubUrlRule` → `NameFormatRule` → `ReservedPathRule`).
- `EvaluationFacade` orchestrates the use case.
- `Evaluation` is encapsulated, with `moveTo()`.
- The API returns an `EvaluationView` DTO, and errors are RFC 9457 problem details with an `errors` array.

**Benefit:** the controller is 10 lines of HTTP. Validation accepts 7 real-world forms (parameterized
test) and only strips `.git` as a suffix.

## R7. Correctness under at-least-once delivery
**Before:** each listener set the status unconditionally (`e.status = "ANALYZING"`). Because
`repository.fetched` and `evaluation.completed` are different topics, a late `fetched` could turn a
COMPLETED evaluation back into ANALYZING. A redelivered message was processed again. Messages
had no key, so their partition was random.

**After:**
- `AbstractEventConsumer` skips already processed event ids (stored per consumer, in the same DB transaction as the change).
- Event ids are deterministic (`<id>:completed`).
- `EvaluationStatus.canMoveTo` only allows forward moves.
- `@Version` resolves concurrent updates.
- Every message is keyed by evaluation id.

**Benefit:** the result is correct regardless of duplicates or ordering. This is proven by
`eventsMoveTheEvaluationThroughItsLifecycleAndLateEventsAreIgnored` and the acceptance test that
re-sends a tampered duplicate.

## R8. Reliable publishing
**Before:** `kafka.send(...)` without looking at the result. If the broker was down, the user got
202 and the evaluation stayed QUEUED forever.

**After:**
- `KafkaEventPublisher` waits up to 5 s for the acknowledgement (`acks=all`, `max.block.ms=5000`).
- The facade saves first, publishes, and only then marks QUEUED.
- On failure it marks FAILED(SUBMISSION) and answers 503.

**Benefit:** failures are visible to the user and recorded; no silent loss.

## R9. Externalized configuration
**Before:** `"https://api.github.com"` in code, no timeouts (a hung GitHub call blocked the
consumer forever), a new client for every message, and fixed ports.

**After:**
- A `GitHubProperties` record (`codeeval.github.*`: base URL, token, timeout, limits, cache TTL, retries).
- `${PORT}`, `${KAFKA_BOOTSTRAP_SERVERS}` and `${GITHUB_TOKEN}` environment variables.
- One `GitHubClient` bean with connect and read timeouts.

**Benefit:** the same jar runs locally, in Docker Compose and in tests. The acceptance tests point
the fetcher at a stub GitHub just by setting `codeeval.github.base-url`.

## R10. Tests
**Before:** none.

**After:** 83 tests: 8 common, 14 fetcher, 26 analyzer, 28 submission, 7 acceptance. The acceptance
tests start the three real services with an embedded Kafka broker and a stub GitHub server and
check 7 scenarios (A grade, low grade, not found, invalid URL, cache, duplicate + DLT, leaderboard).

## R11. Extension without modification (v3: the notification service)
**Goal.** Prove that the refactored design is open for extension: add a feature that needs data from
every evaluation without touching the services that produce it.

**Before (v2):** the only way to learn about an outcome was to poll the submission service. Adding
e-mail or Slack alerts there would have mixed notification code (third-party HTTP calls, retries,
formats) into the service that serves users, and a slow webhook would have slowed down status updates.

**After (v3):** a new `notification-service` with its own consumer group on the existing topics, its
own database and its own REST API. The design reuses the v2 building blocks unchanged:
`AbstractEventConsumer` (Template Method: idempotency for free), `EventMapper`, `Topics`, the
retry + dead-letter error handler. Inside the service, four more patterns keep it small and
testable: Specification (who is notified), Composite (where), Bridge (in which format) and
Decorator (retries per webhook).

**What changed elsewhere:** nothing in submission, fetcher or analyzer. Only shared or build files:
`settings.gradle`, the run script and Docker Compose list the new service, and the submission UI
shows a link to it. One acceptance test expectation was updated *because the system behaved more
correctly*: an unreadable message on `evaluation.completed` is now dead-lettered once **per
consuming service** (two copies instead of one), which is exactly the independence of consumer
groups.

**Benefit:** 25 new tests (24 unit + 1 end-to-end scenario with two stub webhooks); the original
tests did not change apart from that expectation. A real run sent a Slack-formatted and a
Discord-formatted message for golang/example (grade D) and only the "all outcomes" message for a
missing repository. On its first start the new service replayed every earlier outcome from Kafka's
log, a benefit of choosing Kafka over a queue that deletes consumed messages.

## R12. One web UI across two services (duplicated code)
**Smell.** The submission and notification services each had their own `styles.css` and their own
copies of the same helpers (HTML escaping, fetch with error handling, time formatting). The two pages
looked different, a style fix had to be made twice, and each page was a single screen that mixed the
form, the list, the leaderboard and the report.

**After.** One design system and page shell live in the root `ui/` folder (`codeeval.css`,
`shell.js`, `favicon.svg`). The root `build.gradle` copies that folder into both services' `static/ui/`
at `processResources`, so each jar stays self-contained and Docker images need no change. `shell.js`
provides the shared sidebar (which links across the two services' ports), icons, toasts, the API
helper, empty states, client-side paging and a small hash router. Each service keeps only its own
pages in `app.js`: Overview, Evaluations, report and Leaderboard in submission-service; Subscriptions,
Delivery log and Test inbox in notification-service. The REST APIs did not change.

**Benefit.** No duplicated UI code; a style change is made once. Polled views redraw only when their
markup changed, so a click or a focused input is never lost to the refresh. Two tests
(`WebUiResourcesTest`) fail the build if a service stops packaging the shared files.

## R13. Insights without putting statistics in the controller or the page (v5)
**Smell to avoid.** The Insights page needs averages, a median, grade counts, "latest evaluation per
repository" and counts of repeated advice. Computed in JavaScript, every browser would download
every report; computed in the controller, the logic would be untestable without HTTP and a database.

**After.** `InsightsCalculator` is a pure function (`calculate(List<Sample>) → Insights`) over plain
records, with no Spring and no JPA. `EvaluationFacade.insights()` maps the entities to samples (one
query, `findTop500ByStatusOrderByCompletedAtDesc`) and the controller only exposes it at
`GET /api/evaluations/insights`. The Compare page needed no new endpoint: it reuses
`/leaderboard` and `/{id}`. No existing endpoint, event or service changed.

**Benefit.** Every number is unit tested (`InsightsCalculatorTest`, 4 tests); the controller test checks
that `/insights` is not taken for an evaluation id; `WebUiResourcesTest` checks the two routes and the
sidebar links.

## R14. A live view of the pipeline without a new consumer or a second source of truth (v6)
**Smell to avoid.** The obvious way to show Kafka traffic is a new consumer group that reads every
topic and stores what it sees. That would be a second copy of the pipeline's state: it could disagree
with the evaluations table, show a redelivered message twice, and add another moving part to run.

**After.** submission-service already consumes every topic except the one it publishes. Its three
listeners (`RepositoryFetchedListener`, `EvaluationCompletedListener`, `EvaluationFailedListener`) now
also call `PipelineActivity.received(event)`, **inside the same transaction** as the status change, so
a feed row exists exactly when the status changed: a redelivery is skipped by the idempotent consumer
(R7) and adds nothing; a rollback removes both. `EvaluationFacade.submit` records the
`evaluation.requested` message it publishes. The rows live in one new table, `pipeline_events`; the
Facade gains `activity(limit, afterId)` and `trace(id)`, and the controller only exposes them.
No event contract, topic or other service changed.

**Benefit.** The Live pipeline page and each report's message trace are fed by one query each.
Every number shown is tested: `EvaluationFacadeTest` (feed order, counts, details, transit times,
`afterId`, trace, failure entry), `EvaluationControllerTest` (the new routes are not taken for ids) and
`WebUiResourcesTest` (route, sidebar link, endpoints used).

---

## Verification
- `./gradlew test`: 83/83 pass on v2; 108/108 on v3 (with the notification service); **110/110** after the
  UI rebuild (two tests that check each service packages the shared UI); **116/116** with Insights and
  Compare (R13); **120/120** with the Live pipeline (R14).
- Real run against GitHub on the refactored version:

| Repository | Result | Total time |
|---|---|---|
| spring-petclinic | A (86.7) | 5.1 s |
| psf/requests | A (92.2) | 3.3 s |
| expressjs/express | A (85.3) | 4.7 s |
| golang/example | D (54.8) | 3.4 s |
| missing repository | FAILED (FETCH) with reason | |
| GitLab URL | 400 | |

- While checking a real report, the test-to-source ratio for psf/requests looked too high (2.14).
  The cause was that test files were subtracted from the source count twice. This was fixed before
  tagging, with a regression test (`testFilesAreNotCountedAsSourceFiles`); the correct ratio is 0.68.
- A real run on spring-projects/spring-boot (more than 3,000 files) reported "No Gradle wrapper",
  which was wrong. GitHub lists paths alphabetically, so cutting the list at 3,000 dropped root
  files such as `gradlew`. The adapter now always keeps root and first-level entries and `.github/`, then fills the
  remaining space in GitHub's order (`largeTreesKeepRootFilesWhenTruncated`).
