package com.jobqueue.backend.service;

import com.jobqueue.backend.dto.EffectResult;
import com.jobqueue.backend.model.Job;
import com.jobqueue.backend.model.JobTypeConfig;
import com.jobqueue.backend.model.WorkerRecord;
import com.jobqueue.backend.model.WorkerStatus;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

// Manages real worker threads. Unlike the original Node prototype (where a
// "worker" was just an object polling on a JS timer), each worker here is an
// actual OS thread pulled from a cached pool - closer to how a real worker
// fleet behaves, including genuine concurrent claim attempts against
// QueueService's shared lock.
@Service
public class WorkerPoolService {

    private static final long POLL_INTERVAL_MS = 350;
    // Small independent chance a worker dies mid-job with no warning, on top
    // of the manual "crash" endpoint - keeps the dashboard showing real
    // recovery activity even if nobody is clicking anything.
    private static final double CHAOS_CRASH_RATE = 0.05;

    private final QueueService queueService;
    private final JobTypeRegistry jobTypeRegistry;
    private final EventService eventService;
    private final WorkerRegistry workerRegistry;
    private final Counters counters;

    private final AtomicInteger threadCounter = new AtomicInteger();
    private final ExecutorService executor = Executors.newCachedThreadPool(daemonThreadFactory());

    // Target pool size the supervisor tries to maintain. Explicit spawns and
    // graceful stops move this number; crashes do not - a crash is exactly
    // the gap between "desired" and "actually alive" that the supervisor
    // exists to close.
    private final AtomicInteger desiredCount = new AtomicInteger(0);

    // Guards every read-modify-spawn sequence that touches desiredCount
    // together with the actual worker count. Without this, scaleUp() raising
    // the target and autoHeal()'s scheduled tick reading it can interleave:
    // autoHeal sees the bumped target before scaleUp's own spawn loop has
    // finished creating workers, computes a deficit against a pool that's
    // still mid-creation, and spawns duplicates on top. Serializing the two
    // closes that window.
    private final Object scaleLock = new Object();

    public WorkerPoolService(QueueService queueService, JobTypeRegistry jobTypeRegistry,
                              EventService eventService, WorkerRegistry workerRegistry, Counters counters) {
        this.queueService = queueService;
        this.jobTypeRegistry = jobTypeRegistry;
        this.eventService = eventService;
        this.workerRegistry = workerRegistry;
        this.counters = counters;
    }

    private ThreadFactory daemonThreadFactory() {
        return runnable -> {
            Thread t = new Thread(runnable, "job-worker-" + threadCounter.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }

    // Explicit, user- or bootstrap-driven scale up: raises the target pool
    // size and immediately spawns that many workers.
    public List<WorkerRecord> scaleUp(int count) {
        synchronized (scaleLock) {
            desiredCount.addAndGet(count);
            List<WorkerRecord> spawned = new java.util.ArrayList<>();
            for (int i = 0; i < count; i++) spawned.add(spawn());
            return spawned;
        }
    }

    private WorkerRecord spawn() {
        String id = UUID.randomUUID().toString();
        WorkerRecord record = new WorkerRecord(id, System.currentTimeMillis());
        workerRegistry.put(record);
        eventService.append("worker_spawned", null, id, "Worker " + id.substring(0, 8) + " started");
        executor.submit(() -> runLoop(record));
        return record;
    }

    // Runs once a second: tops up the alive worker count back to
    // desiredCount whenever crashes have knocked it below target. This is
    // what makes worker death survivable without a human clicking "spawn" -
    // the crashed-worker counter still climbs (nothing here erases history),
    // but throughput recovers on its own within ~1s.
    @Scheduled(fixedRate = 1000)
    public void autoHeal() {
        synchronized (scaleLock) {
            long alive = workerRegistry.list().stream()
                    .filter(w -> w.getStatus() == WorkerStatus.IDLE || w.getStatus() == WorkerStatus.BUSY)
                    .count();
            int deficit = desiredCount.get() - (int) alive;
            for (int i = 0; i < deficit; i++) {
                WorkerRecord replacement = spawn();
                eventService.append("worker_auto_replaced", null, replacement.getId(),
                        "Supervisor spawned replacement worker " + replacement.getId().substring(0, 8) + " to restore pool size");
            }
        }
        workerRegistry.pruneDead(20);
    }

    private void runLoop(WorkerRecord record) {
        while (record.isAlive()) {
            record.setLastHeartbeat(System.currentTimeMillis());
            try {
                tick(record);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void tick(WorkerRecord record) throws InterruptedException {
        Job job = queueService.claimNext(record.getId());
        if (job == null) {
            record.setStatus(WorkerStatus.IDLE);
            record.setCurrentJobId(null);
            Thread.sleep(POLL_INTERVAL_MS);
            return;
        }

        record.setStatus(WorkerStatus.BUSY);
        record.setCurrentJobId(job.getId());

        JobTypeConfig config = jobTypeRegistry.get(job.getType());
        Thread.sleep(jobTypeRegistry.randomDuration(config));

        // The worker may have been crashed (manually or by chaos) while it
        // was "doing work" above. If so, stop here and leave the job locked
        // as "processing" - exactly what happens when a real process dies.
        // The reaper will notice the expired lock and requeue it.
        if (!record.isAlive()) return;

        if (Math.random() < CHAOS_CRASH_RATE) {
            crash(record.getId(), "chaos");
            return;
        }

        boolean willFail = Math.random() < config.getFailureRate();
        if (willFail) {
            queueService.failJob(job.getId(), "Simulated failure inside " + job.getType() + " handler");
            record.setStatus(WorkerStatus.IDLE);
            record.setCurrentJobId(null);
            return;
        }

        if (config.isHasExternalEffect()) {
            EffectResult effect = queueService.applyEffectIfAbsent(job);
            if (!effect.alreadyApplied() && Math.random() < config.getCrashAfterEffectRate()) {
                // Worst-case timing for exactly-once: the external side
                // effect (e.g. a payment charge) has already happened, but
                // the worker dies before it can mark the job complete. On
                // redelivery, applyEffectIfAbsent() will see the ledger
                // entry and skip re-charging - the retry just finishes the
                // ack.
                crash(record.getId(), "crash-after-effect");
                return;
            }
        }

        queueService.completeJob(job.getId(), Map.of("workerId", record.getId()));
        record.incrementJobsProcessed();
        record.setStatus(WorkerStatus.IDLE);
        record.setCurrentJobId(null);
    }

    public WorkerRecord crash(String id, String reason) {
        WorkerRecord record = workerRegistry.get(id);
        if (record == null || record.getStatus() == WorkerStatus.CRASHED || record.getStatus() == WorkerStatus.STOPPED) {
            return null;
        }
        record.kill();
        record.setStatus(WorkerStatus.CRASHED);
        record.incrementCrashes();
        record.setCrashedAt(System.currentTimeMillis());
        counters.workerCrashesTotal.incrementAndGet();

        String message = switch (reason) {
            case "chaos" -> "Worker " + id.substring(0, 8) + " crashed unexpectedly mid-job (chaos)";
            case "crash-after-effect" -> "Worker " + id.substring(0, 8) + " crashed right after an external effect but before ack";
            default -> "Worker " + id.substring(0, 8) + " was killed";
        };
        eventService.append("worker_crashed", null, id, message);
        return record;
    }

    public WorkerRecord stop(String id) {
        WorkerRecord record = workerRegistry.get(id);
        if (record == null) return null;
        if (record.getStatus() == WorkerStatus.BUSY) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Worker is mid-job — crash it instead of stopping gracefully");
        }
        record.kill();
        record.setStatus(WorkerStatus.STOPPED);
        desiredCount.updateAndGet(n -> Math.max(0, n - 1));
        eventService.append("worker_stopped", null, id, "Worker " + id.substring(0, 8) + " stopped gracefully");
        return record;
    }

    public java.util.List<WorkerRecord> list() {
        return workerRegistry.list();
    }
}
