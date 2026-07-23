package com.jobqueue.backend.model;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;

public class Job {
    private static final int MAX_HISTORY = 25;

    private final String id;
    private final String idempotencyKey;
    private final String type;
    private final Map<String, Object> payload;
    private JobStatus status;
    private int attempts;
    private final int maxAttempts;
    private final long createdAt;
    private long updatedAt;
    private long nextRunAt;
    private String lockedBy;
    private Long lockedAt;
    private String lastError;
    private Long completedAt;
    private Map<String, Object> result;
    private final List<HistoryEntry> history = new LinkedList<>();

    public Job(String id, String idempotencyKey, String type, Map<String, Object> payload, int maxAttempts, long now) {
        this.id = id;
        this.idempotencyKey = idempotencyKey;
        this.type = type;
        this.payload = payload;
        this.maxAttempts = maxAttempts;
        this.createdAt = now;
        this.updatedAt = now;
        this.nextRunAt = now;
        this.status = JobStatus.PENDING;
    }

    public void addHistory(String event, Map<String, Object> detail) {
        history.add(new HistoryEntry(System.currentTimeMillis(), event, detail));
        if (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
    }

    // --- getters ---
    public String getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getType() { return type; }
    public Map<String, Object> getPayload() { return payload; }
    public JobStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public long getCreatedAt() { return createdAt; }
    public long getUpdatedAt() { return updatedAt; }
    public long getNextRunAt() { return nextRunAt; }
    public String getLockedBy() { return lockedBy; }
    public Long getLockedAt() { return lockedAt; }
    public String getLastError() { return lastError; }
    public Long getCompletedAt() { return completedAt; }
    public Map<String, Object> getResult() { return result; }
    public List<HistoryEntry> getHistory() { return history; }

    // --- setters (mutated only under QueueService's lock) ---
    public void setStatus(JobStatus status) { this.status = status; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public void setUpdatedAt(long updatedAt) { this.updatedAt = updatedAt; }
    public void setNextRunAt(long nextRunAt) { this.nextRunAt = nextRunAt; }
    public void setLockedBy(String lockedBy) { this.lockedBy = lockedBy; }
    public void setLockedAt(Long lockedAt) { this.lockedAt = lockedAt; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public void setCompletedAt(Long completedAt) { this.completedAt = completedAt; }
    public void setResult(Map<String, Object> result) { this.result = result; }
}
