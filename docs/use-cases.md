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

## UC3: View the quality report
1. The user selects an evaluation.
2. The UI shows the grade, overall score, rule suite, language, stars, fetch and total time, six
   category bars with findings (green) and recommendations (amber), and suite notes.

## UC4: Compare repositories
1. The leaderboard shows the best score per repository; the stats bar shows counts per status and the average score.

## UC5: Re-evaluate a repository
Extends UC1 for a repository evaluated before.
1. The fetcher's cache answers within its 10-minute lifetime without calling GitHub; the report says "(cache)".
2. After the cache expires, fresh data is fetched (for example, to see the effect of adding CI).

## UC6: Inspect health, cache and quota (operator)
1. `GET :809x/actuator/health` on each service.
2. `GET :8091/api/github/cache` shows hits, misses and size; `GET :8091/api/github/rate-limit` shows the remaining quota.
3. `GET :8092/api/rubric` shows the weights; `GET :8092/api/analyses` lists the analyzer's own history.
4. Unprocessable messages can be inspected on the `*.DLT` topics.
