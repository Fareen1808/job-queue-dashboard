# jobq — a job queue with retries, backoff, DLQ, and idempotent workers

A small but real implementation of the pattern behind SQS/Sidekiq/Celery-style
job processing: workers pull from a queue, transient failures retry with
exponential backoff, permanently-failed jobs land in a dead-letter queue, and
a crashed worker never loses a job or double-applies its side effect. A
dashboard shows the whole thing live: pending/processing/completed/DLQ
counts, worker health, and a running event feed.

Backend: **Java 17 + Spring Boot** (in-memory queue, real worker threads).
Frontend: **React + Vite**, custom dark "ops console" UI (no component
library, no default theme).

##Live Demo

### Frontend
https://job-queue-dashboard-chi.vercel.app

### Backend API
https://jobq.up.railway.app

### GitHub Repository
https://github.com/Fareen1808/job-queue-dashboard


## Why this exists

"How do you guarantee exactly-once processing?" is a question you can answer
by memorizing "at-least-once delivery + idempotent consumers," or you can
answer it by pointing at code that does exactly that and demonstrates it
under real concurrency. This project is built to make the second kind of
answer possible.

## The core idea: at-least-once + idempotency = effectively-once

True exactly-once delivery doesn't exist in a distributed system — a worker
can always die between "did the work" and "told the queue it's done." What
you *can* build is:

1. **At-least-once delivery.** A job is never marked done until a worker
   explicitly acknowledges it. If the worker dies first, the job gets
   redelivered. See [`ReaperService`](backend/src/main/java/com/jobqueue/backend/service/ReaperService.java) —
   it sweeps for jobs stuck in `PROCESSING` past a visibility timeout
   (their owning worker went silent) and puts them back in the queue.

2. **Idempotent side effects.** Since redelivery is possible, the *effect*
   of processing a job (charging a card, sending an email) must be safe to
   run twice. See [`QueueService.applyEffectIfAbsent`](backend/src/main/java/com/jobqueue/backend/service/QueueService.java) —
   it records external effects in a ledger keyed by idempotency key, so a
   retry that reaches the same effect again just finds it already applied
   and skips straight to acknowledging.

Put together: delivery can duplicate, but effects can't — which is the only
kind of "exactly once" that's actually achievable, and it's what every real
payment/queue system (Stripe, SQS + a dedup table, Sidekiq + idempotency
keys) actually does.

The `charge_payment` job type is deliberately built to hit the worst-case
timing: there's a configured chance the worker crashes **right after**
recording the effect but **before** acknowledging the job. Watch the event
feed for `duplicate_effect_prevented` — that's the ledger catching a retry of
a job whose side effect already happened.

## What happens when a worker dies

- `WorkerPoolService.crash()` kills a worker (manually, via the dashboard's
  Crash button, or randomly via a small built-in chaos rate) while it may be
  holding a job. The job is left `PROCESSING` — exactly what happens when a
  real process dies without a chance to clean up.
- `ReaperService` (a `@Scheduled` sweep, effectively a visibility-timeout
  check like SQS's) notices the job has been `PROCESSING` too long with no
  live owner and calls `releaseCrashed()`, which requeues it with backoff.
- A lightweight **supervisor** (`WorkerPoolService.autoHeal`, also
  `@Scheduled`) maintains a target pool size and spawns replacement workers
  automatically. The "workers crashed" counter keeps climbing (nothing here
  erases history) but throughput recovers within about a second without a
  human clicking anything — the dashboard's "+4 Workers" and per-worker
  "Crash" button exist so you can trigger this by hand and watch it recover.

## Retry, backoff, and the DLQ

- Every job has `attempts` / `maxAttempts`. A transient failure schedules a
  retry at `now + backoff(attempts)`.
- Backoff is exponential with full jitter (`min(cap, base * 2^attempt) *
  random()`), same shape AWS recommends for SQS/Lambda retries — it avoids a
  thundering herd of retries landing on the same tick.
- Once `attempts >= maxAttempts`, the job moves to `DEAD_LETTER` instead of
  retrying forever. The dashboard's DLQ tab lists these with the last error,
  and each has a **Retry** button that resets attempts and requeues it —
  simulating an on-call engineer replaying a poison message after fixing
  whatever was wrong.

## Concurrency model (the part worth explaining in an interview)

Workers are real OS threads (`ExecutorService`, one per worker), not
cooperative timers — so claims genuinely race. The one invariant that must
hold no matter what: **two workers can never claim the same job.**
`QueueService.claimNext()` guards the scan-then-mutate with a single
`synchronized` lock, so the check ("is this job pending?") and the mutation
("mark it processing, owned by me") happen atomically. This is the same
guarantee a real queue gets from `SELECT ... FOR UPDATE SKIP LOCKED` or
`UPDATE ... WHERE status = 'pending' RETURNING *` against a database — here
it's just made explicit with a lock instead of a transaction.

**A real bug this caught:** the worker-pool supervisor almost shipped with a
race between `scaleUp()` (raising the target pool size and spawning workers)
and `autoHeal()`'s scheduled tick (topping the pool back up to that target).
`scaleUp()` bumped the target *before* finishing its spawn loop; if
`autoHeal()`'s tick landed in that window, it read the new target against a
pool that hadn't finished growing yet and spawned duplicates to cover the
gap. Restarting the app a few times surfaced 7 workers instead of 4 — both
paths now share a single lock (`scaleLock`) so pool-size changes are
serialized. Left in the git history / diff on purpose as an example of a
concurrency bug that only shows up under real threads, not under Node-style
cooperative scheduling.

## Running it

**Backend** (Java 17, Maven — port 4000):
```
cd backend
mvn spring-boot:run
```

**Frontend** (Vite dev server, port 5173, proxies `/api` to :4000):
```
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Four workers start automatically. Use **Fire
burst** to load jobs, the per-worker **Crash** button (or just wait — there's
a small chaos crash rate) to see recovery, and **Always Fails (demo)** as the
job type to populate the DLQ quickly.

## API

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/stats` | counts by status, worker health, cumulative counters |
| GET | `/api/jobs?status=&limit=` | list jobs |
| GET | `/api/jobs/:id` | job detail incl. history |
| POST | `/api/jobs` | enqueue `{type, payload, idempotencyKey, maxAttempts}` |
| POST | `/api/jobs/burst` | enqueue `{count}` random jobs |
| POST | `/api/jobs/:id/retry` | replay a DLQ job |
| GET | `/api/workers` | list workers |
| POST | `/api/workers` | scale up `{count}` |
| POST | `/api/workers/:id/crash` | kill a worker mid-flight |
| DELETE | `/api/workers/:id` | graceful stop (only when idle) |
| GET | `/api/events?limit=` | recent event feed |
| GET | `/api/job-types` | available simulated job types |

## Project layout

```
backend/   Spring Boot app — model/ service/ web/ dto/
  service/QueueService.java     enqueue, claim, complete, fail, backoff, DLQ, idempotency ledger
  service/WorkerPoolService.java real worker threads, chaos crashes, autoHeal supervisor
  service/ReaperService.java     visibility-timeout sweep
frontend/  Vite + React — components/ lib/
  lib/api.js        fetch wrapper for the REST API
  App.jsx           polls /api/* every 1.5s, wires everything together
```

## Why in-memory instead of Postgres/Redis

The atomicity guarantee (no double-claim) comes from the lock in
`QueueService`, not from a storage engine — so an in-memory store is enough
to demonstrate the real mechanism without needing infra to stand up. The
comments in `QueueService` and `ReaperService` call out the direct database
equivalent (`SELECT ... FOR UPDATE SKIP LOCKED`, visibility timeouts) at each
point, so the mapping to "how would this work with Postgres/SQS" is explicit
if asked.
