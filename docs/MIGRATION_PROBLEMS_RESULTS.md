# Migration notes: `problemroutes.js` and `resultRoutes.js` to Spring Boot

Status: **written but not compiled and not run.** Maven Central is still unreachable from the environment this was written in
(and it only has JDK 21), so `mvn clean test` could not be executed. A `javac` syntax check found no syntax errors; the only
errors it reported are Lombok getters (`Problem::getId`, ...) that plain `javac` cannot see.

## What the Node code really does (phase 1 findings)

- Neither route file touches Redis, Flask, Celery or Docker. They only read and write the database.
  The leaderboard rows read by `GET /result` are written by the Node webhook (`WebhookController.updateDatabase`) after the Flask
  worker has judged a submission. That flow is unchanged and stays in Node.
- `problemroutes.js` imports `authMiddleware` **twice** and names one of them `adminAuthenticate`. So in Node *every* route, including
  create, update and delete, only needs a valid token of any kind.
- `deleteSample` exists in the controller but has no route (not migrated).

## Endpoint mapping

| Express | Spring Boot | Access in Spring | Success | Errors |
|---|---|---|---|---|
| `POST /problems/create` | `ProblemController.createProblem` | **admin** | 201 `{message, problem}` | 400 `{error}` |
| `GET /problems` and `/problems/` | `getAllProblems` | any token | 200 `[problem + samples]` for the token's event and group | 500 `Failed to fetch problems` (token without event) |
| `GET /problems/accuracy` | `getAllProblemsAccuracy` | any token | 200 `[{problem_id, total_submissions, accepted_submissions, accuracy}]` | 500 |
| `GET /problems/{id}` | `getProblemById` | any token | 200 problem + samples | 404 `Problem not found`, 400 if id is not a number |
| `PUT /problems/{id}` | `updateProblem` | **admin** | 200 `{message, problem}` | 404, 400 |
| `POST /problems/{id}/samples` | `addSample` | **admin** | 201 `{message, sample}` | 404, 400 |
| `DELETE /problems/{id}` | `deleteProblem` | **admin** | 200 `{message}` | 404, 409 |
| `PUT /problems/{id}/samples` | `updateSample` (**`{id}` is the sample id**, as in Node) | **admin** | 200 `{message, sample}` | 404 |
| `GET /result` and `/result/` | `ResultController.getTeamResult` | any token | 200 `{teamname, isjunior, rank, total_score, total_submissions, problems_solved, accuracy}` | 400, 404 (these use `{message}`) |

Token errors on these URLs are the same as for the other user routes: no token 403 `Access denied`, expired 401, invalid 403.
A valid token without the admin role on an admin-only route gives 403 `Access only For Admins`.

## Request flow

`GET /result`: `JwtAuthFilter` reads the token, `SecurityConfig` lets any valid token through, `ResultController` hands the
`JwtUser` (event, group and team all come from the token, nothing from the request) to `ResultService`. The service loads the
leaderboard rows of that event and group sorted by score, finds the team's position (the rank), counts the team's accepted
submissions on the event's problems, and builds the response.

`POST /problems/create` (admin): `SecurityConfig` requires the `admin` role, `ProblemController` passes the body to
`ProblemService`, which validates it, checks the event exists, then saves the problem and its samples in **one transaction**
(`ProblemRepository`, `ProblemSampleRepository`).

## New and changed files

New: `entity/ProblemSample`, `entity/Leaderboard`, `repository/ProblemSampleRepository`, `repository/LeaderboardRepository`,
`service/ProblemService`, `service/ResultService`, `controller/ProblemController`, `controller/ResultController`,
DTOs `ProblemRequest`, `ProblemDetailResponse`, `SampleRequest`, `SampleResponse`, `ProblemAccuracyResponse`, `ResultResponse`,
tests `ProblemApiTest`, `ResultApiTest`.

Changed: `ProblemRepository` and `SubmissionRepository` (new query methods only), `JwtUser` (+ `eventId`, `junior`),
`JwtService` (reads the `event_id` and `isjunior` claims), `SecurityConfig` (admin-only rule for POST/PUT/DELETE on `/problems/**`),
`ApiTestBase`, `NodeCompatibilityTest`, `JwtServiceTest` (extra helpers and assertions), `docs/postman_collection.json`.
`AdminController`, `UserController` and their services are untouched.

`ProblemSample` and `Leaderboard` are new entities because the two tables (`problemsamples`, `leaderboards`) had no entity yet;
they map the existing tables and columns exactly. No table or column was added or changed. Both are mapped without `@ManyToOne`
(plain number columns), like the other entities, and without extra unique constraints, so `ddl-auto=update` cannot pile up
duplicate indexes on your existing tables.

## Decisions you should check

1. **Problem create/update/delete are admin-only.** Node accepted any logged-in user (see findings), which looks like a copy-paste
   slip, and you asked to preserve admin-only restrictions. This changes the contract: a team token that used to work on these
   URLs now gets 403. To restore the Node behaviour, delete the three `/problems/**` lines in `SecurityConfig`.
2. **Deleting a problem with samples or submissions gives 409.** Your Sequelize models and `postgres.sql` declare these foreign
   keys `ON DELETE RESTRICT`, so Node failed with a 500 in that case, even though a code comment says samples are deleted by
   CASCADE. Spring does the same check in code (so it also works on a schema created by Hibernate, which has no foreign keys).
   If you actually want "delete the problem and its samples", it is a two-line change in `ProblemService.deleteProblem`.
3. **`GET /problems/{id}` lets any logged-in user read any problem**, including a senior problem as a junior team, or a problem of
   an event that has not started. Kept from Node. A check against the token's event and group would be easy to add.
4. **`problems_solved` (result) counts accepted submissions, not different problems.** The Node SQL is `COUNT(s.problem_id)` over
   joined submission rows, so two accepted answers to the same problem count as 2 (and resubmitting after "accepted" is allowed).
   Kept exactly, covered by a test. The accuracy percentage is built on that number.
5. **Counts are sent as text** (`"3"`, `problems_solved: "2"`) because the PostgreSQL driver returns SQL `COUNT` as a string and
   your frontend receives them that way now. Say so if you want real numbers.
6. **Ranking** is `total_score` descending, then `last_submission_time` ascending, as in Node. Teams that tie on both still get
   different ranks. I added `id` as a last sort key so the order is repeatable (Node left it to the database). Null handling is
   forced to the PostgreSQL rules (null times last), because MySQL would sort them first.
7. Tokens without `event_id`/`isjunior` (admin tokens) on `GET /problems` and `/problems/accuracy` give 500 like Node. On `GET /result`
   Node returned 400 for a missing event or team, and so does Spring.

## Small differences from Node

- Create/update validate input (400) where Node failed with a database error (500): `title`, `description`, `event_id` are required on
  create; the event must exist; every sample needs `input` and `output` (empty text is fine). Create and update are transactional, so a
  bad sample no longer leaves a half-saved problem (and update no longer deletes the old samples first).
- Update keeps the Node "`||`" rule: a missing, empty or `0` field keeps its old value. A sample's `explanation` set to JSON `null`
  keeps the old value (Node set it to null); send an empty text to clear it.
- Unexpected errors answer `{"error":"Internal server error"}` instead of `{..., details: error.message}`.
- A non-numeric `{id}` gives 400 (Node: 500 from the database).
- Trailing slash: only `/problems/` and `/result/` are mapped in both forms; other URLs need to match exactly (Spring 6+).

## Database changes

None. Existing tables and data are only read or written through the existing columns.

## Tests

`ProblemApiTest` (about 40 tests: list filtering by event and group, samples, accuracy, create/update/delete/sample endpoints,
validation, 404/409, admin versus user versus no token) and `ResultApiTest` (ranking, tie-breaks, null times, event and group
isolation, solved count, accuracy rounding, missing data, tokens, team taken from the token only), plus new token tests.
They run on in-memory H2, so no MySQL, Flask or Redis is needed. **None of them has been executed.**
Possible first-run snags to tell me about: H2 comparing the `TEXT` column `submissions.result` (used by the accuracy and solved
counts), and API details of Spring Boot 4.1 / Jackson 3.

```bash
export DB_PASSWORD=your_mysql_password
export JWT_SECRET=the_same_secret_as_the_node_backend   # 32+ characters
mvn clean test
```
