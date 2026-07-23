package com.jobqueue.backend.model;

public class EventRecord {
    private final String id;
    private final long at;
    private final String type;
    private final String jobId;
    private final String workerId;
    private final String message;

    public EventRecord(String id, long at, String type, String jobId, String workerId, String message) {
        this.id = id;
        this.at = at;
        this.type = type;
        this.jobId = jobId;
        this.workerId = workerId;
        this.message = message;
    }

    public String getId() { return id; }
    public long getAt() { return at; }
    public String getType() { return type; }
    public String getJobId() { return jobId; }
    public String getWorkerId() { return workerId; }
    public String getMessage() { return message; }
}
