package com.jobqueue.backend.model;

public class JobTypeConfig {
    private final String key;
    private final String label;
    private final int minDurationMs;
    private final int maxDurationMs;
    private final double failureRate;
    private final boolean hasExternalEffect;
    private final double crashAfterEffectRate;

    public JobTypeConfig(String key, String label, int minDurationMs, int maxDurationMs,
                          double failureRate, boolean hasExternalEffect, double crashAfterEffectRate) {
        this.key = key;
        this.label = label;
        this.minDurationMs = minDurationMs;
        this.maxDurationMs = maxDurationMs;
        this.failureRate = failureRate;
        this.hasExternalEffect = hasExternalEffect;
        this.crashAfterEffectRate = crashAfterEffectRate;
    }

    public String getKey() { return key; }
    public String getLabel() { return label; }
    public int getMinDurationMs() { return minDurationMs; }
    public int getMaxDurationMs() { return maxDurationMs; }
    public double getFailureRate() { return failureRate; }
    public boolean isHasExternalEffect() { return hasExternalEffect; }
    public double getCrashAfterEffectRate() { return crashAfterEffectRate; }
}
