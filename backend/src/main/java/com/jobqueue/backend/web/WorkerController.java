package com.jobqueue.backend.web;

import com.jobqueue.backend.dto.CountRequest;
import com.jobqueue.backend.model.WorkerRecord;
import com.jobqueue.backend.service.WorkerPoolService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/workers")
public class WorkerController {

    private final WorkerPoolService workerPoolService;

    public WorkerController(WorkerPoolService workerPoolService) {
        this.workerPoolService = workerPoolService;
    }

    @GetMapping
    public List<WorkerRecord> list() {
        return workerPoolService.list();
    }

    @PostMapping
    public ResponseEntity<List<WorkerRecord>> spawn(@RequestBody(required = false) CountRequest req) {
        int count = Math.min(req != null && req.count != null ? req.count : 1, 20);
        return ResponseEntity.status(HttpStatus.CREATED).body(workerPoolService.scaleUp(count));
    }

    @PostMapping("/{id}/crash")
    public WorkerRecord crash(@PathVariable String id) {
        WorkerRecord record = workerPoolService.crash(id, "manual");
        if (record == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Worker not found or already down");
        return record;
    }

    @DeleteMapping("/{id}")
    public WorkerRecord stop(@PathVariable String id) {
        WorkerRecord record = workerPoolService.stop(id);
        if (record == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Worker not found");
        return record;
    }
}
