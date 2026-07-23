package com.jobqueue.backend.service;

import com.jobqueue.backend.model.Job;
import com.jobqueue.backend.model.JobStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

// Visibility timeout: how long a job may sit "processing" before we assume
// its worker died and give the job back to the pool. Must be comfortably
// longer than the slowest simulated job duration or we'd requeue healthy
// in-flight work.
@Service
public class ReaperService {

    private static final long VISIBILITY_TIMEOUT_MS = 3500;

    private final QueueService queueService;

    public ReaperService(QueueService queueService) {
        this.queueService = queueService;
    }

    @Scheduled(fixedRate = 500)
    public void sweep() {
        long now = System.currentTimeMillis();
        for (Job job : queueService.listJobs(null, Integer.MAX_VALUE)) {
            if (job.getStatus() == JobStatus.PROCESSING && job.getLockedAt() != null
                    && now - job.getLockedAt() > VISIBILITY_TIMEOUT_MS) {
                queueService.releaseCrashed(job.getId());
            }
        }
    }
}
