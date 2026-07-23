package com.jobqueue.backend.model;

import java.util.concurrent.atomic.AtomicBoolean;

public class WorkerRecord {
    private final String id;
    private volatile WorkerStatus status;
    private volatile String currentJobId;
    private volatile int jobsProcessed;
    private volatile int crashes;
    private final long createdAt;
    private volatile long lastHeartbeat;
    private volatile Long crashedAt;
    private final AtomicBoolean alive = new AtomicBoolean(true);

    public WorkerRecord(String id, long now) {
        this.id = id;
        this.createdAt = now;
        this.lastHeartbeat = now;
        this.status = WorkerStatus.IDLE;
    }

    public boolean isAlive() { return alive.get(); }
    public void kill() { alive.set(false); }

    public String getId() { return id; }
    public WorkerStatus getStatus() { return status; }
    public void setStatus(WorkerStatus status) { this.status = status; }
    public String getCurrentJobId() { return currentJobId; }
    public void setCurrentJobId(String currentJobId) { this.currentJobId = currentJobId; }
    public int getJobsProcessed() { return jobsProcessed; }
    public void incrementJobsProcessed() { this.jobsProcessed++; }
    public int getCrashes() { return crashes; }
    public void incrementCrashes() { this.crashes++; }
    public long getCreatedAt() { return createdAt; }
    public long getLastHeartbeat() { return lastHeartbeat; }
    public void setLastHeartbeat(long lastHeartbeat) { this.lastHeartbeat = lastHeartbeat; }
    public Long getCrashedAt() { return crashedAt; }
    public void setCrashedAt(Long crashedAt) { this.crashedAt = crashedAt; }
}
