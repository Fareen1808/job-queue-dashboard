package com.jobqueue.backend.dto;

import com.jobqueue.backend.service.Counters;

public record StatsResponse(
        JobCounts counts,
        long totalJobs,
        WorkerCounts workers,
        long throughputPerMinute,
        Counters.CountersSnapshot counters
) {
    public record JobCounts(long pending, long processing, long completed, long dead_letter) {}

    public record WorkerCounts(long total, long idle, long busy, long crashed, long stopped) {}
}
