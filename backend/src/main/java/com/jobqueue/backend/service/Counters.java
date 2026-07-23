package com.jobqueue.backend.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
public class Counters {
    public final AtomicLong enqueued = new AtomicLong();
    public final AtomicLong completed = new AtomicLong();
    public final AtomicLong failedTransient = new AtomicLong();
    public final AtomicLong deadLettered = new AtomicLong();
    public final AtomicLong crashRequeues = new AtomicLong();
    public final AtomicLong duplicateEffectsPrevented = new AtomicLong();
    public final AtomicLong manualRetries = new AtomicLong();
    public final AtomicLong workerCrashesTotal = new AtomicLong();

    public CountersSnapshot snapshot() {
        return new CountersSnapshot(
                enqueued.get(),
                completed.get(),
                failedTransient.get(),
                deadLettered.get(),
                crashRequeues.get(),
                duplicateEffectsPrevented.get(),
                manualRetries.get(),
                workerCrashesTotal.get()
        );
    }

    public record CountersSnapshot(
            long enqueued,
            long completed,
            long failedTransient,
            long deadLettered,
            long crashRequeues,
            long duplicateEffectsPrevented,
            long manualRetries,
            long workerCrashesTotal
    ) {}
}
