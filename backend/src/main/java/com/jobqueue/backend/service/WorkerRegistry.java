package com.jobqueue.backend.service;

import com.jobqueue.backend.model.WorkerRecord;
import com.jobqueue.backend.model.WorkerStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Plain data holder for worker records, separate from WorkerPoolService so
// QueueService (which needs worker counts for /api/stats) doesn't have to
// depend on the service that manages worker threads.
@Component
public class WorkerRegistry {
    private final Map<String, WorkerRecord> workers = new ConcurrentHashMap<>();

    public void put(WorkerRecord record) {
        workers.put(record.getId(), record);
    }

    public WorkerRecord get(String id) {
        return workers.get(id);
    }

    public List<WorkerRecord> list() {
        List<WorkerRecord> all = new ArrayList<>(workers.values());
        all.sort(Comparator.comparingLong(WorkerRecord::getCreatedAt).reversed());
        return all;
    }

    // Keeps the dashboard's worker list from growing forever across a long
    // demo session. Only trims CRASHED/STOPPED records - anything currently
    // IDLE or BUSY is left alone regardless of count.
    public synchronized void pruneDead(int keepMostRecent) {
        List<WorkerRecord> dead = new ArrayList<>(workers.values().stream()
                .filter(w -> w.getStatus() == WorkerStatus.CRASHED || w.getStatus() == WorkerStatus.STOPPED)
                .toList());
        if (dead.size() <= keepMostRecent) return;
        dead.sort(Comparator.comparingLong(WorkerRecord::getCreatedAt));
        int toRemove = dead.size() - keepMostRecent;
        for (int i = 0; i < toRemove; i++) {
            workers.remove(dead.get(i).getId());
        }
    }
}
