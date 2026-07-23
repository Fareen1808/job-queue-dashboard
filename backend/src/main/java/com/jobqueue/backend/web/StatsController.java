package com.jobqueue.backend.web;

import com.jobqueue.backend.dto.StatsResponse;
import com.jobqueue.backend.service.QueueService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StatsController {

    private final QueueService queueService;

    public StatsController(QueueService queueService) {
        this.queueService = queueService;
    }

    @GetMapping("/api/stats")
    public StatsResponse stats() {
        return queueService.computeStats();
    }

    @GetMapping("/")
    public java.util.Map<String, Object> health() {
        return java.util.Map.of("ok", true, "service", "job-queue-backend");
    }
}
