# CodeEval: Architecture

Diagrams:
- [Service boundaries and communication](uml/02-components.png)
- [Message flow, happy path](uml/03-sequence-happy-path.png)
- [Failures, retries, duplicates, dead letters](uml/04-sequence-failures.png)
- [Status machine](uml/09-state-evaluation.png)
- [Deployment](uml/10-deployment.png)
- [Data ownership](uml/11-data-ownership.png)
- [Notification service classes](uml/12-class-notification.png)
- [Notification flow](uml/13-sequence-notification.png)

## 1. Style: event-driven microservices
CodeEval has four services that never call each other directly. They communicate only by
publishing and subscribing to **events on Kafka topics**. Each service has its own process, its own
port, its own database and its own build artifact, so each can be deployed, restarted and scaled
on its own.

## 2. Service boundaries
Each boundary follows one responsibility and one reason to change.

| Service | Responsibility (one sentence) | Changes when… | Talks to |
|---|---|---|---|
| **submission-service** | Accept requests from people and show them the status and the results | The UI or the public API changes | Users (HTTP), Kafka |
| **repo-fetcher-service** | Turn "evaluate owner/repo" into a complete snapshot of the repository | GitHub's API, limits or authentication change | Kafka, GitHub REST API |
| **analyzer-service** | Turn a snapshot into a scored, explained report | The scoring rules change | Kafka only |
| **notification-service** | Tell subscribers about outcomes, through webhooks (Slack, Discord, JSON) | Who is told, how, or in which format changes | Kafka, subscribers' webhooks (HTTP out) |
| common-events (library) | Define the shared message contracts | A message format changes | — |

Consequences of these boundaries:
- **Only the fetcher knows GitHub.** If GitHub changes its API, or the project moves to GitLab, only one service changes.
- **The analyzer is pure computation.** It needs no network access, so it is easy to test and to scale.
- **The submission service is the only public entry point** for evaluations. Validation happens at the edge, so bad input never travels through the system.
- **The notification service only listens.** It publishes nothing, so adding or removing it cannot change how an evaluation is processed.

## 3. Communication flow
| # | Topic | Producer | Consumers | Event | Meaning |
|---|---|---|---|---|---|
| 1 | `codeeval.evaluation.requested` | submission | fetcher **and** notification | `EvaluationRequested` | Please evaluate owner/repo |
| 2 | `codeeval.repository.fetched` | fetcher | analyzer **and** submission | `RepositoryFetched` | Here is the snapshot |
| 3 | `codeeval.evaluation.completed` | analyzer | submission **and** notification | `EvaluationCompleted` | Here is the report |
| 4 | `codeeval.evaluation.failed` | fetcher, analyzer | submission **and** notification | `EvaluationFailed` | It cannot finish, and why |
| – | `<topic>.DLT` (×4) | Kafka error handler | operator | original message | Could not be processed |

Topic 2 has **two independent subscribers** (two consumer groups): the analyzer uses the snapshot
to score it, and the submission service uses it to show "Fetched from GitHub" with the description,
language and stars. Neither knows about the other. This is the Observer pattern at system level.
Topics 1, 3 and 4 gained a subscriber in the same way when the notification service was added
(its own consumer group, `notification-service`); the producers did not change.

Rules applied to every message:
- **Key = evaluation id.** All events about one evaluation go to the same partition of a topic, so they stay in order.
- **JSON, written and read by one `EventMapper`.** Unknown fields are ignored, so a newer producer does not break an older consumer.
- **Deterministic event ids** (`<evaluationId>:fetched`, `:completed`, `:failed-fetch`). A retried step produces the same id, so consumers recognize duplicates.
- **Acknowledged sends** (`acks=all`, wait up to 5 s). A failed publish is reported, never silently lost.

Synchronous HTTP is used only at the edges:
- Browser → submission-service (REST API).
- repo-fetcher-service → GitHub (public API).
- notification-service → subscribers' webhooks (outgoing POST).
- Operator → read-only status APIs.

## 4. Data responsibilities (database per service)
| Data | Owner | Others get it how |
|---|---|---|
| Evaluation status, timestamps, final report (read model for the UI) | submission | From events 2–4 |
| Raw repository snapshot | fetcher (memory cache, 10 min) | Inside event 2 |
| Analysis history (one record per evaluation) | analyzer (`analysis_records`) | Event 3, or `GET :8092/api/analyses/{id}` |
| Subscriptions, notification history and delivery results | notification (`subscriptions`, `notifications`, `notification_deliveries`) | `GET :8093/api/subscriptions`, `/api/notifications` |
| Evaluation id → repository name (a private copy) | notification (`tracked_evaluations`) | Built from event 1; never shared |
| Processed event ids | each consumer, in its own database | Never shared |

No service reads another service's tables. Each one could switch to a different database with no
effect on the others. Storing the report twice (in the analyzer as history and in the submission
read model) is intentional: the UI keeps working when the analyzer is down. Likewise,
`EvaluationFailed` carries only the evaluation id, so the notification service keeps its own small
id → repository table from `EvaluationRequested` (event-carried state transfer) instead of asking
the submission service.

## 5. Reliability design
Kafka gives **at-least-once** delivery, so the design assumes every message may arrive late,
twice, or out of order.

| Problem | Solution | Where |
|---|---|---|
| Duplicate delivery after a rebalance or retry | Idempotent consumer: skip if `(consumer, eventId)` is in `processed_events`; mark it in the same DB transaction as the change | `AbstractEventConsumer`, `JdbcProcessedEventStore` |
| Out-of-order events across topics (completed before fetched) | Forward-only status machine; final states never change | `EvaluationStatus.canMoveTo` |
| Two listeners updating the same row at once | `@Version` optimistic lock; the loser's message is retried and sees the new state | `Evaluation` |
| GitHub 5xx or network error | Retry the command up to 3 times with growing pauses (1 s, 2 s) | `RetryingCommandExecutor` |
| GitHub 404 or rate limit | Do not retry; publish `EvaluationFailed` with the reason | `EvaluationRequestedConsumer` |
| Poison message (invalid JSON) | Not retryable: sent straight to `<topic>.DLT` | `CodeEvalMessagingConfiguration` |
| Unexpected handler exception | Retry 2× (1 s apart), then DLT, so the partition keeps moving | `DefaultErrorHandler` |
| Kafka down when a user submits | Fail fast (5 s); mark the evaluation FAILED; answer 503 | `EvaluationFacade` |
| A bug in an analyzer | Publish `EvaluationFailed(ANALYSIS)` so the evaluation does not stay stuck | `RepositoryFetchedConsumer` |
| A service restarts mid-evaluation | Kafka keeps the message; the consumer group resumes from the last committed offset | Kafka |
| The Live pipeline feed showing a message twice, or one that was rolled back | The feed row is written in the same transaction as the consumer's status change, so it is skipped and rolled back together with it | `PipelineActivity`, submission listeners |
| A webhook is slow or down | Retry that one destination (3 attempts, growing pause) and record SENT/FAILED per destination; never throw, so Kafka does not redeliver and the other subscribers are not notified twice | `RetryingSender`, `CompositeChannel` |
| A failure arrives before the request (topics are read independently) | Notify anyway, with the evaluation id instead of the repository name | `EvaluationFailedConsumer` |

Known trade-off: the database write and the Kafka publish in `submit` are not one atomic
transaction. The row is saved first, so a crash in between leaves a visible PENDING row instead
of a lost request. A production system would use the **transactional outbox** pattern.
The notification service delivers **at least once**: if it crashed after sending a webhook but
before committing, Kafka would redeliver and the webhook could receive the message twice.
Subscribers that cannot accept a duplicate can de-duplicate on the evaluation id.

## 6. Why this architecture (and not the alternatives)

| Alternative | Why not |
|---|---|
| **Monolith** (like Part 1) | GitHub calls are slow and rate-limited. In a monolith a GitHub outage or a burst of requests affects the whole app. Scoring could not scale separately from the web layer. |
| **Services calling each other over REST** | Creates a chain of synchronous dependencies: if the analyzer is down, the fetcher's call fails and the user's request fails. Each service would need to know the others' addresses. With Kafka, requests wait safely in a topic. |
| **RabbitMQ instead of Kafka** | Would also work. Kafka was chosen because its log keeps messages after they are consumed (replay, a second subscriber on `repository.fetched` without extra setup), it orders messages per key, and consumer groups make scaling a service as simple as starting another instance. |
| **One shared database** | Couples the services through the schema, so one team's migration could break another service. Database per service keeps them independent. |

Benefits demonstrated in the project:
1. **Fault isolation:** stop the analyzer, submit repositories; they wait in Kafka and finish when it restarts.
2. **Independent scaling:** start a second analyzer instance (same consumer group); Kafka divides the 3 partitions between the two:
   `java -jar analyzer-service/build/libs/analyzer-service-1.0.0.jar --server.port=8094 --spring.datasource.url=jdbc:h2:mem:analyzer2`
3. **Extensibility (proven):** `notification-service` was added as a fourth service after the other three were finished. It subscribes to existing topics with its own consumer group, and **no line of the other services changed**. On first start it replayed all past outcomes from Kafka's log.
4. **Responsiveness:** POST returns in milliseconds while the work continues in the background.

Costs accepted: more moving parts (a broker, four processes), eventual consistency (the status
updates a few seconds later) and harder debugging. These are reduced with idempotency, logging of
every handled event with its evaluation id, health endpoints and end-to-end tests.

## 7. Internal structure of each service
Each service uses a small layered structure:

| Service | Packages |
|---|---|
| submission | `web` → `application` (facade, service) → `domain` (entity, status); plus `validation` and `messaging` |
| fetcher | `messaging` → `command` → `source` (proxy, adapter) → `github` (HTTP client) |
| analyzer | `messaging` → `suite` → `analyzers` → `model`; plus `persistence` |
| notification | `messaging` → `application` (dispatcher) → `rules` (specifications) + `channel` (composite, bridge, formats, sender decorator) → `persistence`; plus `web` |

Class diagrams: [common-events](uml/05-class-common-events.png), [fetcher](uml/06-class-fetcher.png),
[analyzer](uml/07-class-analyzer.png), [submission](uml/08-class-submission.png),
[notification](uml/12-class-notification.png).

## 8. Request to response, step by step
1. `POST /api/evaluations {"repositoryUrl":"psf/requests"}` reaches `EvaluationController`, which calls `EvaluationFacade.submit`.
2. `RepositoryUrlValidator` runs NotBlank → Length → GitHubUrl → NameFormat → ReservedPath. The result is `psf` / `requests`.
3. No evaluation is in progress for that repository, so `EvaluationService.create` saves PENDING (committed).
4. `KafkaEventPublisher` sends `EvaluationRequested` (key = id) and waits for the broker's acknowledgement; the status becomes QUEUED; the API answers 202.
5. In the fetcher, `EvaluationRequestedConsumer.onMessage` → `AbstractEventConsumer.consume` reads the JSON and checks idempotency.
6. `handle` builds a `FetchRepositoryCommand` and runs it with `RetryingCommandExecutor`. The command calls `CachingRepositorySource`; on a miss, `GitHubRepositoryAdapter` makes 5 GitHub calls through `GitHubClient` and builds a `RepositorySnapshot`.
7. The fetcher publishes `RepositoryFetched`. The submission service sets ANALYZING.
8. In the analyzer, `AnalyzerSuites.forLanguage("Python")` returns `PythonSuite`. Its template method `analyze` creates six analyzers (factory method), runs each strategy, adds notes and builds the `EvaluationReport` (builder: weighted score 92.2, grade A).
9. The analyzer saves an `AnalysisRecord` and publishes `EvaluationCompleted`.
10. The submission service's `EvaluationCompletedListener` calls `EvaluationService.complete`, which moves the status to COMPLETED and stores the report. The UI's next poll shows the result.

11. At the same time, the notification service's `EvaluationCompletedConsumer` (its own consumer group) turns the event into a `Notification`, keeps the subscriptions whose `NotificationRule` it satisfies, and sends it through a `CompositeChannel` (log + one `WebhookChannel` per match, each with its own format and the retrying sender). It stores every delivery's result.

Measured on real repositories: 3–6 s end to end, of which about 1 s is GitHub.
