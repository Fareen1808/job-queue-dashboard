package com.jobqueue.backend.model;

public enum JobStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    DEAD_LETTER
}
