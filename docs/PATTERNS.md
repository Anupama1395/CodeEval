# CodeEval: Design Patterns

CodeEval uses **15 design patterns** (at least 7 are required): 14 from the Gang of Four book
plus Specification, and several distributed-systems patterns. Patterns 12–15 were added with the
fourth service, `notification-service`. Class diagrams:
- [common-events](uml/05-class-common-events.png)
- [fetcher](uml/06-class-fetcher.png)
- [analyzer](uml/07-class-analyzer.png)
- [submission](uml/08-class-submission.png)
- [notification](uml/12-class-notification.png)

| # | Pattern | Category | Service | Main classes |
|---|---|---|---|---|
| 1 | Singleton | Creational | common-events | `EventMapper` |
| 2 | Factory Method | Creational | analyzer | `AnalyzerSuite.createAnalyzers()` + 4 suites |
| 3 | Builder | Creational | analyzer | `EvaluationReport.Builder` |
| 4 | Adapter | Structural | fetcher | `GitHubRepositoryAdapter` → `RepositorySource` |
| 5 | Proxy | Structural | fetcher | `CachingRepositorySource` |
| 6 | Facade | Structural | submission | `EvaluationFacade` |
| 7 | Strategy | Behavioral | analyzer | `RepositoryAnalyzer` + 6 analyzers |
| 8 | Template Method | Behavioral | analyzer, common | `AnalyzerSuite.analyze()`, `AbstractEventConsumer.consume()` |
| 9 | Command | Behavioral | fetcher | `Command`, `FetchRepositoryCommand`, `RetryingCommandExecutor` |
| 10 | Chain of Responsibility | Behavioral | submission | `UrlRule` + 5 rules |
| 11 | Observer | Behavioral | all | Kafka publish/subscribe (`EventPublisher`, `@KafkaListener` consumers) |
| 12 | Specification | Behavioral (DDD) | notification | `NotificationRule`, `NotificationRules`, `NotifyOn` |
| 13 | Composite | Structural | notification | `NotificationChannel`, `CompositeChannel` |
| 14 | Decorator | Structural | notification | `MessageSender`, `RetryingSender` wrapping `HttpMessageSender` |
| 15 | Bridge | Structural | notification | `WebhookChannel` × `MessageFormat` (Slack, Discord, JSON, text) |

---

## 1. Singleton: `EventMapper`
**Problem.** Every service writes and reads the same JSON messages. If each class built its own
JSON mapper with its own settings, one service could write dates or unknown fields differently
from how another reads them, and messages would break.

**Where.** `common-events/.../EventMapper.java`
```java
public enum EventMapper {
    INSTANCE;
    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    public String write(Object event) { ... }
    public <T> T read(String json, Class<T> type) { ... }   // throws EventSerializationException
}
```
**Why.** There is one serialization format for the whole system. An enum singleton is thread-safe,
created once (mappers are costly), and cannot be duplicated by reflection. It also turns Jackson
errors into one exception type, `EventSerializationException`, which the error handler sends
straight to the dead-letter topic.

## 2. Factory Method: `AnalyzerSuite.createAnalyzers()`
**Problem.** Python, Java and JavaScript projects follow different conventions (where tests live,
what the build file is). The analysis algorithm must not contain `if (language == ...)` checks.

**Where.** `analyzer-service/.../suite/AnalyzerSuite.java` declares
`protected abstract List<RepositoryAnalyzer> createAnalyzers();`. Each subclass decides which
analyzer objects to create:
```java
// PythonSuite
protected List<RepositoryAnalyzer> createAnalyzers() {
    return standardAnalyzers(TestConvention.PYTHON, BuildConvention.PYTHON);
}
```
`JvmSuite`, `JavaScriptSuite` and `GenericSuite` do the same with their own conventions.
`AnalyzerSuites.forLanguage(...)` picks the suite from GitHub's primary language.

**Why.** Supporting a new ecosystem (for example Go) means adding one subclass; the base algorithm
and the analyzers do not change (Open/Closed). The test
`theSameRepositoryIsJudgedByItsOwnEcosystemRules` shows the same files getting a different
testing score under Python rules than under JVM rules.

## 3. Builder: `EvaluationReport.Builder`
**Problem.** A report is assembled step by step: identity, suite, six categories added one at a
time, optional notes. Its overall score and grade must always match its categories.

**Where.** `analyzer-service/.../model/EvaluationReport.java`
```java
EvaluationReport.builder().evaluationId(id).repository(repo.fullName()).suite(name())
        .category(...)   // once per analyzer
        .note(...)
        .build();        // validates, computes the weighted score and the grade
```
**Why.** The report is immutable and can never be inconsistent, because `build()` is the only place
that computes the score. A report without categories cannot be built (tested).

## 4. Adapter: `GitHubRepositoryAdapter`
**Problem.** GitHub's API is five separate JSON documents with GitHub's own names
(`stargazers_count`, `license.spdx_id`, a tree of `blob`/`tree` entries, 409 for empty
repositories). The rest of CodeEval wants a single `RepositorySnapshot` from a
`RepositorySource`.

**Where.** `repo-fetcher-service/.../source/GitHubRepositoryAdapter.java` implements the target
interface `RepositorySource` and uses `GitHubClient` (the HTTP access to the adaptee, GitHub).
It maps fields, marks folders with `/`, shortens commit messages and limits README size.
`GitHubClient` translates HTTP codes into `RepositoryNotFoundException` or
`GitHubUnavailableException`.

**Why.** All knowledge of GitHub's format lives in two classes. Switching to GitLab would mean a new
adapter, with no change to the consumer, the cache or the analyzer. The adapter is tested against a
mock server for 200, 404, 403 and 409 responses.

## 5. Proxy: `CachingRepositorySource`
**Problem.** Unauthenticated GitHub allows 60 requests per hour and one evaluation needs 5.
Evaluating the same repository twice should not spend quota or time.

**Where.** `repo-fetcher-service/.../source/CachingRepositorySource.java` implements the same
`RepositorySource` interface and wraps the real adapter. It keeps snapshots for 10 minutes (TTL),
evicts the oldest entries beyond 200, and counts hits and misses.
```java
@Bean CachingRepositorySource repositorySource(GitHubClient client, GitHubProperties props, Clock clock) {
    return new CachingRepositorySource(new GitHubRepositoryAdapter(client, props), props.cacheTtl(), props.cacheMaxEntries(), clock);
}
```
**Why.** Callers cannot tell the proxy from the real source; they just get faster answers. Because
the adapter is not a Spring bean, nothing can bypass the cache. The acceptance test proves that the
second evaluation makes **zero** extra GitHub requests.

## 6. Facade: `EvaluationFacade`
**Problem.** Submitting involves the validation chain, a duplicate check, saving, publishing to
Kafka, failure handling and the status update. The controller should not know these subsystems.

**Where.** `submission-service/.../application/EvaluationFacade.java` offers use-case methods:
`submit`, `get`, `recent`, `leaderboard`, `insights`, `activity`, `trace`, `stats`. `EvaluationController` depends only on it.

**Why.** The controller stays a thin HTTP adapter (tested with a mocked facade), and the
orchestration (including "save first, then publish, then mark QUEUED, or mark FAILED if Kafka is
down") is in one place, tested against a real database.

## 7. Strategy: `RepositoryAnalyzer`
**Problem.** Each quality category is scored by a different algorithm, and the suite must run all
of them the same way.

**Where.** `analyzer-service/.../analyzers/`: the interface
`CategoryResult analyze(RepositorySnapshot repo, FileIndex files)` with `DocumentationAnalyzer`,
`TestingAnalyzer`, `StructureAnalyzer`, `CiAnalyzer`, `ActivityAnalyzer` and `CommunityAnalyzer`.
`TestingAnalyzer` and `StructureAnalyzer` are configured with ecosystem conventions.

**Why.** Each algorithm is small, separate and unit-tested on its own (`AnalyzersTest` has a group
per analyzer). Adding a category (for example Security) is one new class plus one line in
`standardAnalyzers`.

## 8. Template Method: `AnalyzerSuite.analyze()` and `AbstractEventConsumer.consume()`
**Problem 1.** Every suite must analyze in the same order: index files, run analyzers, add notes,
build the report. Only the analyzers and notes vary.

**Where 1.** `AnalyzerSuite.analyze` is `final`; subclasses fill in `createAnalyzers()` (required)
and `suiteNotes()` (an optional hook, for example "No lockfile" for JavaScript).

**Problem 2.** All six Kafka consumers must parse, skip duplicates, handle and record in exactly the
same way, or idempotency bugs appear in some services but not others.

**Where 2.** `common-events/.../consumer/AbstractEventConsumer.java`:
```java
public final void consume(String payload) {
    E event = EventMapper.INSTANCE.read(payload, eventType);
    if (processedEvents.isProcessed(consumerName(), event.eventId())) return;  // duplicate
    handle(event);                                                            // subclass step
    processedEvents.markProcessed(consumerName(), event.eventId());
}
```
**Why.** The invariant steps are written once and cannot be skipped by a subclass. Each consumer
only writes its business step (`handle`), usually one or two lines.

## 9. Command: `FetchRepositoryCommand` + `RetryingCommandExecutor`
**Problem.** A GitHub fetch may fail temporarily and should be repeated with growing pauses, but
only for temporary errors, and with timing logged.

**Where.** `repo-fetcher-service/.../command/`:
- `Command<T>` (`execute`, `description`)
- the concrete command `FetchRepositoryCommand` (receiver: a `RepositorySource`)
- the invoker `RetryingCommandExecutor` (retries `GitHubUnavailableException` up to 3 times with 1 s, 2 s pauses; never retries a rate limit or a 404)

**Why.** The request becomes an object that can be executed several times. The retry policy is
written once and works for any command. Waiting is behind a `Sleeper` interface, so the tests run
instantly.

## 10. Chain of Responsibility: URL validation
**Problem.** A submitted string must pass several checks in order, and some failures make later
checks pointless (there are no names to check if the URL cannot be parsed).

**Where.** `submission-service/.../validation/`: the handler `UrlRule` has a `next` link and a final
`validate()` that calls `check()` and continues only if `check()` returns true.
```java
chain = new NotBlankRule();
chain.then(new LengthRule()).then(new GitHubUrlRule()).then(new NameFormatRule()).then(new ReservedPathRule());
```
`GitHubUrlRule` also normalizes 7 input forms into owner and repository.

**Why.** Each rule is small and testable. Rules can stop the chain (blank input gives one clear
message) or continue and collect several errors (bad owner *and* bad repository name).

## 11. Observer: Kafka publish/subscribe
**Problem.** When something happens (a repository was fetched), several parts of the system must
react, but the producer must not know who they are.

**Where.**
- **Subjects:** the topics, written through `EventPublisher` / `KafkaEventPublisher`.
- **Observers:** `@KafkaListener` consumers in separate consumer groups.

`codeeval.repository.fetched` has two observers: `RepositoryFetchedConsumer` (analyzer) and
`RepositoryFetchedListener` (submission).

**Why.** Producers and consumers are decoupled in code, location and time (a consumer that is down
catches up later). A new observer can subscribe without changing any existing service, and this was
**proven** when `notification-service` was added: it is a new consumer group on
`evaluation.requested`, `evaluation.completed` and `evaluation.failed`, and no line of the other three
services changed. When it started for the first time it replayed every past outcome from Kafka's log.

## 12. Specification: `NotificationRule`
**Problem.** Each subscriber wants different outcomes: "everything", "only failures", "only
repositories of my organisation that got a D or F". Hard-coding these as `if` statements in the
dispatcher would grow with every new kind of filter.

**Where.** `notification-service/.../rules/`. `NotificationRule` has `isSatisfiedBy(Notification)` and
the combinators `and`, `or` and `negate`. `NotificationRules` holds the basic rules (`repository("acme/*")`,
`failed()`, `gradeAtOrBelow("D")`, `outcome()`), and `NotifyOn` names ready-made combinations:
```java
LOW_GRADES(NotificationRules.failed().or(NotificationRules.gradeAtOrBelow("D")));
// Subscription.rule():
return NotificationRules.repository(repositoryFilter).and(notifyOn.rule());
```
**Why.** Every rule is one small, separately tested predicate (`NotificationRulesTest`), and
subscriptions are built by combining them. The dispatcher only asks `rule().isSatisfiedBy(n)`.
A new filter (for example "only repositories in Python") is one new method, no other change.

## 13. Composite: `CompositeChannel`
**Problem.** One notification goes to the log plus any number of webhooks. The dispatcher should
not loop over destinations or care how many there are, and one broken destination must not stop
the others.

**Where.** `notification-service/.../channel/`. `NotificationChannel` (`deliver(Notification)`) is
implemented by the leaves `LogChannel` and `WebhookChannel` and by `CompositeChannel`, which holds
a list of channels (possibly other composites) and delivers to each, catching a child's failure and
recording it. `ChannelFactory.forSubscriptions(matching)` builds the tree for one notification.

**Why.** The dispatcher calls `channel.deliver(n)` once, whatever the size of the tree.
`CompositeChannelTest` shows that a throwing child is isolated and that composites nest.

## 14. Decorator: `RetryingSender`
**Problem.** Webhooks fail now and then (timeouts, 503). Retrying the whole Kafka message would
re-notify the destinations that already succeeded, so retries must happen per destination, without
complicating the HTTP code.

**Where.** `notification-service/.../channel/sender/`. `RetryingSender` implements `MessageSender`
and wraps another `MessageSender` (the real `HttpMessageSender`). It retries only retryable
failures (network errors, 5xx, 429) with a growing pause, and fails at once on a 404.
```java
@Bean MessageSender messageSender(NotificationProperties props) {
    return new RetryingSender(new HttpMessageSender(props.webhookTimeout()), props.retryAttempts(), props.retryBackoff(), Thread::sleep);
}
```
**Why.** The HTTP sender stays simple and the retry policy is reusable and tested on its own with a
fake sender and a fake clock (`RetryingSenderTest`). Callers only see a `MessageSender`.

## 15. Bridge: `WebhookChannel` × `MessageFormat`
**Problem.** There are several destinations (log, webhook) and several message formats (Slack,
Discord, plain JSON, a text line). One class per combination would multiply.

**Where.** The abstraction side is `NotificationChannel` (`LogChannel`, `WebhookChannel`); the
implementor side is `MessageFormat` (`SlackFormat`, `DiscordFormat`, `JsonFormat`, `PlainTextFormat`).
A channel is given its format when it is created; `WebhookChannel` also gets its transport
(`MessageSender`).

**Why.** The two dimensions vary independently: a Microsoft Teams format would be one new class that
works with every channel, and an e-mail channel would work with every format. `WebhookChannelTest`
sends the same notification through one channel class with three formats to a real HTTP server.

---

## Distributed-systems patterns also used
| Pattern | Where |
|---|---|
| Database per service | Three separate H2 databases ([diagram](uml/11-data-ownership.png)) |
| Idempotent consumer | `AbstractEventConsumer` + `processed_events` + deterministic event ids |
| Dead letter channel | `<topic>.DLT` topics via `DeadLetterPublishingRecoverer` |
| Retry with backoff | `RetryingCommandExecutor` (GitHub), `DefaultErrorHandler` (Kafka) |
| Published language / shared contracts | `common-events` records |
| Read model (CQRS-style) | The submission service keeps a denormalized view built from events |
| Event-carried state transfer | The notification service keeps its own `tracked_evaluations` (id → repository) from `EvaluationRequested`, instead of reading another service's database |
| Competing vs. independent consumer groups | Each service has its own group, so each gets every event; a group's instances would share partitions |
| API gateway (edge) | The submission service is the only public entry point |

## How the patterns were chosen
Each pattern answers a concrete problem found in v1 (see [REFACTORING.md](REFACTORING.md)):

| Problem in v1 | Pattern used |
|---|---|
| GitHub JSON handled with raw maps inside the listener | Adapter |
| Every evaluation called GitHub again | Proxy |
| No retries; errors swallowed | Command + invoker |
| One 80-line scoring method with `if (language)` | Strategy, Factory Method, Template Method |
| Report fields assembled ad hoc in a `HashMap` | Builder |
| Regex validation inside the controller | Chain of Responsibility, Facade |
| Duplicate mappers and copy-pasted listener code | Singleton, Template Method |
| New feature: subscribers want different filters | Specification |
| New feature: one notification, many destinations, failures isolated | Composite |
| New feature: retries per webhook, without re-sending to the others | Decorator |
| New feature: N destinations × M message formats | Bridge |
