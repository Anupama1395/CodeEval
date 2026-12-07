# CodeEval: Use Cases

Diagram: [uml/01-use-case.png](uml/01-use-case.png)

## UC1: Submit a repository for evaluation
**Actor:** Developer. **Precondition:** services and Kafka are running.

Main flow:
1. The user enters `https://github.com/psf/requests` (or `psf/requests`) and clicks **Evaluate**.
2. submission-service runs the URL rule chain and gets owner `psf` and repository `requests`.
3. It saves the evaluation as PENDING, publishes `EvaluationRequested` and marks it QUEUED.
4. It answers **202 Accepted** with a `Location` header; the UI starts showing the status.

Alternative flows:
- **2a. Invalid input:** answer 400 with every error message; nothing is saved or published.
- **3a. The same repository is already in progress:** answer 200 with the existing evaluation (no duplicate work).
- **3b. Kafka is down:** the evaluation is marked FAILED (stage SUBMISSION) and the API answers 503.

## UC2: Track evaluation status
1. The UI polls `GET /api/evaluations/{id}` every 2 seconds.
2. The status moves QUEUED → ANALYZING (fetcher finished) → COMPLETED (analyzer finished).

Alternative flows:
- **2a. Repository not found or private:** the fetcher publishes `EvaluationFailed(FETCH)`; the UI shows the reason.
- **2b. GitHub rate limit reached:** same, with advice to set `GITHUB_TOKEN`.
- **2c. Events arrive out of order or twice:** the status machine ignores backward moves; consumers skip duplicates.

Watching the pipeline itself:
3. The report page shows a **Message trace**: each Kafka message for this evaluation, which service sent
   it, which services consumed it, and the time since submission.
4. The **Live pipeline** page shows every message across all evaluations as it happens. It polls
   `GET /api/evaluations/activity?afterId=…` every 1.5 seconds. The topic that carried a new message lights up in the
   flow diagram, its count goes up, and the message is added to the top of the feed (filterable by topic).
   A submit box on the page starts a new evaluation without leaving it.
- **4a. A message is delivered twice:** it is shown once, because the feed row is written in the same
  transaction as the consumer's work and the idempotent consumer skips the duplicate.

## UC3: View the quality report
1. The user selects an evaluation.
2. The UI shows the grade, overall score, rule suite, language, stars, fetch and total time, six
   category bars with findings (green) and recommendations (amber), and suite notes.

## UC4: Compare repositories
1. The leaderboard shows the best score per repository; the stats bar shows counts per status and the average score.
2. On **Compare** the user picks two to four repositories (or clicks *Compare with…* on a report).
   Each gets a fixed colour; the page shows a dot per repository on every category's 0–100 scale,
   a score table with the single best score in each row marked, how many categories each one
   leads, and each repository's first recommendations, weakest category first.
3. On **Insights** the user sees the whole portfolio: the score trend over the last evaluations,
   the grade spread, every category's average with its best and weakest repository, the average
   per language, and the recommendations given to the most repositories.

Alternative flows:
- **2a. Fewer than two completed evaluations:** the page asks for another evaluation first.
- **2b. Only one repository picked:** the page asks for one more.
- **3a. No completed evaluation yet:** Insights shows an empty state with a link to submit one.

## UC5: Re-evaluate a repository
Extends UC1 for a repository evaluated before.
1. The fetcher's cache answers within its 10-minute lifetime without calling GitHub; the report says "(cache)".
2. After the cache expires, fresh data is fetched (for example, to see the effect of adding CI).

## UC6: Inspect health, cache and quota (operator)
1. `GET :809x/actuator/health` on each service.
2. `GET :8091/api/github/cache` shows hits, misses and size; `GET :8091/api/github/rate-limit` shows the remaining quota.
3. `GET :8092/api/rubric` shows the weights; `GET :8092/api/analyses` lists the analyzer's own history.
4. Unprocessable messages can be inspected on the `*.DLT` topics.

## UC7: Subscribe to notifications
**Actor:** Team lead. **Precondition:** notification-service is running (port 8093).
1. The user opens `http://localhost:8093` (or calls `POST /api/subscriptions`), enters a webhook URL,
   a repository filter (for example `acme/*`), a format (Slack) and when to be notified (low grades).
2. The service validates every field and saves the subscription (201 Created).
3. The user clicks **Send test**; the webhook receives a sample message and the page shows `SENT · HTTP 200`.

Alternative flows:
- **2a. Invalid input** (not http/https, bad filter, unknown format): 400 with every error; nothing saved.
- **3a. The webhook is unreachable:** the page shows `FAILED` with the reason.

## UC8: Be notified of an outcome
**Actor:** Team lead (receives), system (sends).
1. An evaluation completes (or fails) and the analyzer (or fetcher) publishes its event.
2. notification-service receives its own copy of the event (its own consumer group) and builds a
   notification: "acme/app scored D (52.3/100). Weakest area: CI/CD. Tip: add a workflow".
3. It keeps the subscriptions whose rule the notification satisfies and sends it to each, in that
   subscription's format, plus a line in its log.
4. It records SENT or FAILED for every destination; the history appears at `/api/notifications`.

Alternative flows:
- **3a. A webhook answers 5xx or times out:** it is retried up to 3 times; the others are not affected.
- **3b. The same event is delivered twice by Kafka:** the idempotent consumer ignores the duplicate; no one is notified twice.
- **2a. A failure arrives before the service has seen the request:** the notification names the evaluation id instead of the repository.

