package com.jobqueue.backend.service;

import com.jobqueue.backend.model.JobTypeConfig;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

// Simulated job handlers. Each type models a real-world job with a duration
// range and a chance of transient failure. charge_payment also models an
// external side effect (e.g. a payment gateway call) with a chance the
// worker "crashes" right after performing it but before it can record
// completion - the classic case idempotency has to cover.
@Component
public class JobTypeRegistry {

    private final Map<String, JobTypeConfig> types = new LinkedHashMap<>();

    public JobTypeRegistry() {
        types.put("send_email", new JobTypeConfig("send_email", "Send Email", 250, 700, 0.12, false, 0));
        types.put("charge_payment", new JobTypeConfig("charge_payment", "Charge Payment", 400, 1100, 0.18, true, 0.14));
        types.put("generate_report", new JobTypeConfig("generate_report", "Generate Report", 600, 1600, 0.10, false, 0));
        types.put("resize_image", new JobTypeConfig("resize_image", "Resize Image", 200, 500, 0.08, false, 0));
        types.put("always_fails", new JobTypeConfig("always_fails", "Always Fails (demo)", 150, 300, 1.0, false, 0));
    }

    public JobTypeConfig get(String key) {
        return types.get(key);
    }

    public boolean exists(String key) {
        return types.containsKey(key);
    }

    public Map<String, JobTypeConfig> all() {
        return types;
    }

    public int randomDuration(JobTypeConfig config) {
        return config.getMinDurationMs() + (int) Math.round(Math.random() * (config.getMaxDurationMs() - config.getMinDurationMs()));
    }
}
