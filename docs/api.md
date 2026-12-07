# CodeEval: API Reference

## Custom REST API: submission-service (port 8090)

### POST /api/evaluations
Start an evaluation.
```bash
curl -i -X POST localhost:8090/api/evaluations \
     -H 'Content-Type: application/json' \
     -d '{"repositoryUrl":"https://github.com/psf/requests"}'
```

| Response | When |
|---|---|
| `202 Accepted` + `Location: /api/evaluations/{id}` | New evaluation queued |
| `200 OK` | The repository is already being evaluated; returns that evaluation |
| `400 Bad Request` (problem detail with `errors` array) | Invalid URL |
| `503 Service Unavailable` | Kafka did not accept the request |

Example 400:
```json
{"title":"Invalid repository URL","status":400,
 "detail":"Only repositories on github.com are supported (got 'gitlab.com')",
 "errors":["Only repositories on github.com are supported (got 'gitlab.com')"]}
```

### GET /api/evaluations[?status=COMPLETED]
The 50 most recent evaluations (summaries without the report).

### GET /api/evaluations/{id}
One evaluation with its report. `404` if unknown.
```json
{"id":"…","repository":"psf/requests","status":"COMPLETED","primaryLanguage":"Python","stars":54878,
 "suite":"Python","overallScore":92.2,"grade":"A","fetchMillis":912,"fromCache":false,"durationMillis":3312,
 "categories":[{"category":"Documentation","score":85,"weight":0.2,
                "findings":["README present","README is detailed (2894 characters)", "…"],
                "recommendations":["Add a Usage section with an example"]}, "…"],
 "notes":[]}
```

### GET /api/evaluations/leaderboard[?size=10]
The best completed score per repository, highest first.

### GET /api/evaluations/insights
Portfolio-wide insights. Each repository counts once, by its latest completed evaluation; the
trend lists the last 60 completed evaluations, oldest first.
```json
{"repositories":7,"evaluations":14,"averageScore":77.3,"medianScore":80.0,
 "grades":{"A":3,"B":2,"C":1,"D":1,"F":0},
 "categories":[{"category":"Activity","average":91.4,"bestRepository":"spring-projects/spring-petclinic","bestScore":100,
                "weakestRepository":"golang/example","weakestScore":60}, "…"],
 "languages":[{"language":"Python","repositories":3,"averageScore":78.9}, "…"],
 "trend":[{"completedAt":"2026-12-06T09:51:16.261919Z","score":86.7,"repository":"spring-projects/spring-petclinic","evaluationId":"…"}, "…"],
 "recommendations":[{"text":"Add CODE_OF_CONDUCT.md","repositories":6,"category":"Community"}, "…"]}
```

### GET /api/evaluations/activity[?limit=50&afterId=…]
The Kafka messages that went through the pipeline, newest first (`limit` 1–200). With `afterId`, only
newer messages, which is how the Live pipeline page polls. `counts` is the number of messages per topic.
`transitMillis` is the time between the event being created and the submission-service consuming it.
```json
{"counts":{"REQUESTED":2,"FETCHED":1,"COMPLETED":1,"FAILED":1},
 "events":[{"id":5,"type":"FAILED","topic":"codeeval.evaluation.failed","from":"repo-fetcher-service",
            "to":["submission-service","notification-service"],"evaluationId":"38f1…","repository":"acme-nobody-xyz/missing-repo-2",
            "detail":"FETCH: Repository acme-nobody-xyz/missing-repo-2 was not found on GitHub (it may be private or misspelled)",
            "occurredAt":"2026-12-07T05:12:30.490Z","recordedAt":"2026-12-07T05:12:30.660Z","transitMillis":169}, "…"]}
```

### GET /api/evaluations/{id}/trace
The messages of one evaluation, oldest first (same entry shape as above). `404` if the evaluation is unknown.

### GET /api/evaluations/stats
`{"byStatus":{"PENDING":0,"QUEUED":0,"ANALYZING":0,"COMPLETED":4,"FAILED":1},"averageScore":79.8}`

## Custom REST API: notification-service (port 8093)

### POST /api/subscriptions
Subscribe a webhook. Only `targetUrl` is required.
```bash
curl -i -X POST localhost:8093/api/subscriptions -H 'Content-Type: application/json' \
     -d '{"name":"Team Slack","targetUrl":"https://hooks.slack.com/services/T/B/X",
          "format":"SLACK","repositoryFilter":"acme/*","notifyOn":"LOW_GRADES"}'
```
| Field | Values | Default |
|---|---|---|
| `targetUrl` | `http://` or `https://` URL | required |
| `format` | `SLACK` (`{"text":…}`), `DISCORD` (`{"content":…}`), `JSON` (the whole notification) | `JSON` |
| `repositoryFilter` | `*`, `owner/*` or `owner/name` | `*` |
| `notifyOn` | `ALL`, `FAILURES`, `LOW_GRADES` (failed, or grade D/F) | `ALL` |
| `name` | free text, ≤ 80 characters | "Webhook to <host>" |

| Response | When |
|---|---|
| `201 Created` + `Location: /api/subscriptions/{id}` | Saved |
| `400 Bad Request` (problem detail with `errors` array listing every problem) | Invalid URL, filter, name, or unknown enum value |

### GET /api/subscriptions · DELETE /api/subscriptions/{id} (204, or 404)
### POST /api/subscriptions/{id}/test
Sends a sample notification to that subscription only and returns the delivery result:
`{"channel":"webhook/slack","target":"https://…","status":"SENT","detail":"HTTP 200"}`.

### GET /api/notifications[?evaluationId=…]
The 30 most recent notifications (or those of one evaluation), each with its deliveries:
```json
[{"kind":"COMPLETED","repository":"golang/example","title":"golang/example scored D (52.3/100)",
  "message":"Weakest area: CI/CD (0/100). Tip: Add a GitHub Actions workflow …","grade":"D","score":52.3,
  "deliveries":[{"channel":"log","status":"SENT"},{"channel":"webhook/slack","status":"SENT","detail":"HTTP 200"},
                {"channel":"webhook/discord","status":"SENT","detail":"HTTP 200"}]}]
```

### Demo receiver: POST / GET / DELETE /api/demo-webhook
A built-in webhook receiver for demos and tests: subscribe `http://localhost:8093/api/demo-webhook`
and `GET` it to see exactly what Slack or Discord would receive (last 20 payloads, in memory).

Optional: `NOTIFY_WEBHOOK_URL=… NOTIFY_WEBHOOK_FORMAT=SLACK` subscribes one webhook at startup.

## analyzer-service (port 8092)
| Endpoint | Returns |
|---|---|
| `GET /api/rubric` | Category weights, suites, grade thresholds |
| `GET /api/analyses` | The analyzer's 20 most recent reports |
| `GET /api/analyses/{evaluationId}` | The stored report (`EvaluationCompleted`) |

## repo-fetcher-service (port 8091)
| Endpoint | Returns |
|---|---|
| `GET /api/github/cache` | `{"hits":1,"misses":5,"size":4,"ttlSeconds":600}` |
| `GET /api/github/rate-limit` | Remaining GitHub quota (this call does not use quota) |

All services: `GET /actuator/health`.

## Public API used: GitHub REST API
| Call | Used for |
|---|---|
| `GET /repos/{owner}/{repo}` | Description, language, stars, forks, license, topics, archived, dates, default branch |
| `GET /repos/{owner}/{repo}/git/trees/{branch}?recursive=1` | Every file path (structure, tests, CI, community files) |
| `GET /repos/{owner}/{repo}/readme` (raw media type) | README text |
| `GET /repos/{owner}/{repo}/languages` | Bytes per language |
| `GET /repos/{owner}/{repo}/commits?per_page=30` | Recent activity and authors |
| `GET /rate_limit` | Quota (operator endpoint) |

Outgoing webhooks (notification-service): `POST <targetUrl>` with a JSON body, 5 s timeout,
up to 3 attempts for network errors, 5xx and 429; other 4xx are not retried.

Errors are translated: 404 → not found (no retry); 403/429 → rate limit (no retry); 409 → empty
repository (treated as no files); 5xx/network → retried.

## Event contracts (Kafka, JSON)
Defined once in `common-events`:

```
EvaluationRequested { eventId, evaluationId, owner, repository, occurredAt }
RepositoryFetched   { eventId, evaluationId, snapshot: RepositorySnapshot, fetchMillis, fromCache, occurredAt }
EvaluationCompleted { eventId, evaluationId, fullName, suite, primaryLanguage, overallScore, grade,
                      categories: [CategoryResult], notes, occurredAt }
EvaluationFailed    { eventId, evaluationId, stage: SUBMISSION|FETCH|ANALYSIS, reason, occurredAt }
RepositorySnapshot  { owner, name, fullName, description, htmlUrl, defaultBranch, primaryLanguage,
                      languages, stars, forks, openIssues, license, topics, archived, createdAt,
                      pushedAt, paths, treeTruncated, readme, recentCommits: [CommitInfo] }
```
