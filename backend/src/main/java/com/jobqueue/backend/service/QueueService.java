package com.jobqueue.backend.service;

import com.jobqueue.backend.dto.EffectResult;
import com.jobqueue.backend.dto.EnqueueResult;
import com.jobqueue.backend.dto.StatsResponse;
import com.jobqueue.backend.model.Job;
import com.jobqueue.backend.model.JobStatus;
import com.jobqueue.backend.model.JobTypeConfig;
import com.jobqueue.backend.model.WorkerRecord;
import com.jobqueue.backend.model.WorkerStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Core queue logic. Node's version got claim atomicity for free from the
// single-threaded event loop; here workers are real OS threads, so the same
// guarantee - two workers can never claim the same job - is made explicit
// with a single lock guarding every read-then-write across the job map.
// At this demo's scale (a handful of workers, dozens of jobs) a single
// coarse lock is simpler and just as correct as fine-grained per-job
// locking or CAS loops, and it's the direct analogue of
// `SELECT ... FOR UPDATE SKIP LOCKED` / `UPDATE ... WHERE status='pending'`
// in a real database-backed queue.
@Service
public class QueueService {

    private static final long BASE_BACKOFF_MS = 800;
    private static final long MAX_BACKOFF_MS = 20_000;
    private static final int DEFAULT_MAX_ATTEMPTS = 5;

    private final Object lock = new Object();
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final Map<String, String> idempotencyIndex = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> effectsLedger = new ConcurrentHashMap<>();
    private final Counters counters;

    private final JobTypeRegistry jobTypeRegistry;
    private final EventService eventService;
    private final WorkerRegistry workerRegistry;

    public QueueService(JobTypeRegistry jobTypeRegistry, EventService eventService,
                         WorkerRegistry workerRegistry, Counters counters) {
        this.jobTypeRegistry = jobTypeRegistry;
        this.eventService = eventService;
        this.workerRegistry = workerRegistry;
        this.counters = counters;
    }

    public static long backoffDelay(int attempt) {
        long capped = Math.min(MAX_BACKOFF_MS, (long) (BASE_BACKOFF_MS * Math.pow(2, attempt)));
        return Math.round(Math.random() * capped);
    }

    public EnqueueResult enqueue(String type, Map<String, Object> payload, String idempotencyKey, Integer maxAttempts) {
        if (!jobTypeRegistry.exists(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown job type \"" + type + "\"");
        }
        synchronized (lock) {
            if (idempotencyKey != null && idempotencyIndex.containsKey(idempotencyKey)) {
                Job existing = jobs.get(idempotencyIndex.get(idempotencyKey));
                eventService.append("enqueue_deduped", existing.getId(), null,
                        "Duplicate submission with idempotency key \"" + idempotencyKey + "\" — returned existing job instead of creating a new one");
                return new EnqueueResult(existing, true);
            }

            long now = System.currentTimeMillis();
            Job job = new Job(UUID.randomUUID().toString(), idempotencyKey, type,
                    payload != null ? payload : Map.of(),
                    maxAttempts != null ? maxAttempts : DEFAULT_MAX_ATTEMPTS, now);
            job.addHistory("enqueued", Map.of("idempotencyKey", idempotencyKey != null ? idempotencyKey : ""));

            jobs.put(job.getId(), job);
            if (idempotencyKey != null) idempotencyIndex.put(idempotencyKey, job.getId());
            counters.enqueued.incrementAndGet();

            eventService.append("enqueued", job.getId(), null, "Enqueued " + type + " (" + job.getId().substring(0, 8) + ")");
            return new EnqueueResult(job, false);
        }
    }

    public Job claimNext(String workerId) {
        long now = System.currentTimeMillis();
        synchronized (lock) {
            for (Job job : jobs.values()) {
                if (job.getStatus() == JobStatus.PENDING && job.getNextRunAt() <= now) {
                    job.setStatus(JobStatus.PROCESSING);
                    job.setLockedBy(workerId);
                    job.setLockedAt(now);
                    job.setUpdatedAt(now);
                    job.addHistory("claimed", Map.of("workerId", workerId));
                    eventService.append("claimed", job.getId(), workerId,
                            "Worker " + workerId.substring(0, 8) + " claimed " + job.getType());
                    return job;
                }
            }
            return null;
        }
    }

    public void completeJob(String jobId, Map<String, Object> result) {
        synchronized (lock) {
            Job job = jobs.get(jobId);
            if (job == null) return;
            job.setStatus(JobStatus.COMPLETED);
            long now = System.currentTimeMillis();
            job.setUpdatedAt(now);
            job.setCompletedAt(now);
            job.setLockedBy(null);
            job.setLockedAt(null);
            job.setResult(result);
            job.addHistory("completed", result);
            counters.completed.incrementAndGet();
            eventService.append("completed", job.getId(), null,
                    "Completed " + job.getType() + " (" + job.getId().substring(0, 8) + ") after " + (job.getAttempts() + 1) + " attempt(s)");
        }
    }

    public void failJob(String jobId, String errorMessage) {
        synchronized (lock) {
            Job job = jobs.get(jobId);
            if (job == null) return;
            job.setAttempts(job.getAttempts() + 1);
            job.setLastError(errorMessage);
            job.setLockedBy(null);
            job.setLockedAt(null);

            if (job.getAttempts() >= job.getMaxAttempts()) {
                deadLetter(job, errorMessage);
            } else {
                long delay = backoffDelay(job.getAttempts());
                job.setStatus(JobStatus.PENDING);
                job.setNextRunAt(System.currentTimeMillis() + delay);
                job.setUpdatedAt(System.currentTimeMillis());
                job.addHistory("retry_scheduled", Map.of("error", errorMessage, "delayMs", delay, "attempt", job.getAttempts()));
                counters.failedTransient.incrementAndGet();
                eventService.append("retry_scheduled", job.getId(), null,
                        job.getType() + " (" + job.getId().substring(0, 8) + ") failed (attempt " + job.getAttempts() + "/" + job.getMaxAttempts()
                                + ") — retrying in " + String.format("%.1f", delay / 1000.0) + "s");
            }
        }
    }

    // Called by the reaper when a job's visibility timeout expires while
    // still "processing" - its worker died and never ack'd. This is what
    // makes the system at-least-once: losing a worker never loses a job.
    public void releaseCrashed(String jobId) {
        synchronized (lock) {
            Job job = jobs.get(jobId);
            if (job == null || job.getStatus() != JobStatus.PROCESSING) return;

            String crashedWorker = job.getLockedBy();
            job.setAttempts(job.getAttempts() + 1);
            job.setLastError("worker crashed while processing (visibility timeout expired)");
            job.setLockedBy(null);
            job.setLockedAt(null);
            counters.crashRequeues.incrementAndGet();

            if (job.getAttempts() >= job.getMaxAttempts()) {
                deadLetter(job, job.getLastError());
                return;
            }

            long delay = backoffDelay(job.getAttempts());
            job.setStatus(JobStatus.PENDING);
            job.setNextRunAt(System.currentTimeMillis() + delay);
            job.setUpdatedAt(System.currentTimeMillis());
            job.addHistory("requeued_after_crash", Map.of("crashedWorker", crashedWorker != null ? crashedWorker : "", "delayMs", delay));
            eventService.append("requeued_after_crash", job.getId(), crashedWorker,
                    "Worker " + (crashedWorker != null ? crashedWorker.substring(0, 8) : "?") + " vanished mid-job — "
                            + job.getType() + " (" + job.getId().substring(0, 8) + ") requeued");
        }
    }

    private void deadLetter(Job job, String error) {
        job.setStatus(JobStatus.DEAD_LETTER);
        job.setUpdatedAt(System.currentTimeMillis());
        job.addHistory("dead_lettered", Map.of("error", error != null ? error : ""));
        counters.deadLettered.incrementAndGet();
        eventService.append("dead_lettered", job.getId(), null,
                job.getType() + " (" + job.getId().substring(0, 8) + ") exhausted " + job.getMaxAttempts() + " attempts — moved to DLQ");
    }

    public Job retryFromDlq(String jobId) {
        synchronized (lock) {
            Job job = jobs.get(jobId);
            if (job == null || job.getStatus() != JobStatus.DEAD_LETTER) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Job is not in the dead-letter queue");
            }
            job.setStatus(JobStatus.PENDING);
            job.setAttempts(0);
            job.setNextRunAt(System.currentTimeMillis());
            job.setUpdatedAt(System.currentTimeMillis());
            job.setLastError(null);
            job.addHistory("manual_retry", Map.of());
            counters.manualRetries.incrementAndGet();
            eventService.append("manual_retry", job.getId(), null,
                    "Manually replayed " + job.getType() + " (" + job.getId().substring(0, 8) + ") from DLQ");
            return job;
        }
    }

    // --- Idempotent side-effect ledger -----------------------------------
    // Models a call to an external system (payment gateway, email provider)
    // that itself supports idempotency keys. Before performing the effect
    // we check the ledger; if it's already there, a *previous* attempt
    // already did the real-world work and we must not repeat it - we just
    // resume toward "completed". This is the second half of exactly-once:
    // retries are safe because side effects are deduplicated independently
    // of job retry bookkeeping.
    public EffectResult applyEffectIfAbsent(Job job) {
        String key = job.getIdempotencyKey() != null ? job.getIdempotencyKey() : job.getId();
        synchronized (lock) {
            if (effectsLedger.containsKey(key)) {
                counters.duplicateEffectsPrevented.incrementAndGet();
                eventService.append("duplicate_effect_prevented", job.getId(), null,
                        "Retry of " + job.getType() + " (" + job.getId().substring(0, 8) + ") skipped re-executing external effect — already applied");
                return new EffectResult(true, effectsLedger.get(key));
            }
            Map<String, Object> result = Map.of("chargedAt", System.currentTimeMillis(), "ref", UUID.randomUUID().toString().substring(0, 8));
            effectsLedger.put(key, result);
            return new EffectResult(false, result);
        }
    }

    public List<Job> listJobs(String status, int limit) {
        List<Job> all = new ArrayList<>(jobs.values());
        if (status != null && !status.isBlank()) {
            JobStatus filter = JobStatus.valueOf(status.toUpperCase());
            all.removeIf(j -> j.getStatus() != filter);
        }
        all.sort(Comparator.comparingLong(Job::getUpdatedAt).reversed());
        return all.subList(0, Math.min(limit, all.size()));
    }

    public Job getJob(String id) {
        return jobs.get(id);
    }

    public Map<String, JobTypeConfig> jobTypes() {
        return jobTypeRegistry.all();
    }

    public StatsResponse computeStats() {
        long pending = 0, processing = 0, completed = 0, deadLetter = 0;
        long now = System.currentTimeMillis();
        long completedLastMinute = 0;
        for (Job job : jobs.values()) {
            switch (job.getStatus()) {
                case PENDING -> pending++;
                case PROCESSING -> processing++;
                case COMPLETED -> completed++;
                case DEAD_LETTER -> deadLetter++;
            }
            if (job.getCompletedAt() != null && now - job.getCompletedAt() <= 60_000) completedLastMinute++;
        }

        List<WorkerRecord> workers = workerRegistry.list();
        long idle = workers.stream().filter(w -> w.getStatus() == WorkerStatus.IDLE).count();
        long busy = workers.stream().filter(w -> w.getStatus() == WorkerStatus.BUSY).count();
        long crashed = workers.stream().filter(w -> w.getStatus() == WorkerStatus.CRASHED).count();
        long stopped = workers.stream().filter(w -> w.getStatus() == WorkerStatus.STOPPED).count();

        return new StatsResponse(
                new StatsResponse.JobCounts(pending, processing, completed, deadLetter),
                jobs.size(),
                new StatsResponse.WorkerCounts(workers.size(), idle, busy, crashed, stopped),
                completedLastMinute,
                counters.snapshot()
        );
    }
}
