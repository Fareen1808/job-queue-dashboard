package com.jobqueue.backend.web;

import com.jobqueue.backend.dto.BurstResponse;
import com.jobqueue.backend.dto.CountRequest;
import com.jobqueue.backend.dto.EnqueueRequest;
import com.jobqueue.backend.dto.EnqueueResult;
import com.jobqueue.backend.dto.JobTypeInfo;
import com.jobqueue.backend.model.Job;
import com.jobqueue.backend.model.JobTypeConfig;
import com.jobqueue.backend.service.JobTypeRegistry;
import com.jobqueue.backend.service.QueueService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class JobController {

    private final QueueService queueService;
    private final JobTypeRegistry jobTypeRegistry;

    public JobController(QueueService queueService, JobTypeRegistry jobTypeRegistry) {
        this.queueService = queueService;
        this.jobTypeRegistry = jobTypeRegistry;
    }

    @GetMapping("/job-types")
    public List<JobTypeInfo> jobTypes() {
        return jobTypeRegistry.all().values().stream()
                .map(cfg -> new JobTypeInfo(cfg.getKey(), cfg.getLabel(), cfg.isHasExternalEffect(), cfg.getFailureRate()))
                .toList();
    }

    @GetMapping("/jobs")
    public List<Job> listJobs(@RequestParam(required = false) String status,
                               @RequestParam(required = false) Integer limit) {
        return queueService.listJobs(status, limit != null ? limit : 100);
    }

    @GetMapping("/jobs/{id}")
    public Job getJob(@PathVariable String id) {
        Job job = queueService.getJob(id);
        if (job == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
        return job;
    }

    @PostMapping("/jobs")
    public ResponseEntity<Map<String, Object>> enqueue(@RequestBody EnqueueRequest req) {
        if (req.type == null || req.type.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "type is required");
        }
        EnqueueResult result = queueService.enqueue(req.type, req.payload, req.idempotencyKey, req.maxAttempts);
        HttpStatus status = result.deduped() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(Map.of("job", result.job(), "deduped", result.deduped()));
    }

    // Convenience: fire off a batch of random jobs for demo purposes.
    @PostMapping("/jobs/burst")
    public ResponseEntity<BurstResponse> burst(@RequestBody(required = false) CountRequest req) {
        int count = Math.min(req != null && req.count != null ? req.count : 10, 200);
        List<JobTypeConfig> types = jobTypeRegistry.all().values().stream()
                .filter(cfg -> !cfg.getKey().equals("always_fails"))
                .toList();
        int created = 0;
        for (int i = 0; i < count; i++) {
            JobTypeConfig type = types.get((int) (Math.random() * types.size()));
            queueService.enqueue(type.getKey(), Map.of("batch", true), null, null);
            created++;
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(new BurstResponse(created));
    }

    @PostMapping("/jobs/{id}/retry")
    public Job retry(@PathVariable String id) {
        return queueService.retryFromDlq(id);
    }
}
