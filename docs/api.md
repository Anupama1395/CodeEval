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

### GET /api/evaluations/stats
`{"byStatus":{"PENDING":0,"QUEUED":0,"ANALYZING":0,"COMPLETED":4,"FAILED":1},"averageScore":79.8}`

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
