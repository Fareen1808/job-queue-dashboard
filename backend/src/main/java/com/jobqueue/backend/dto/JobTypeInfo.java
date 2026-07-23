package com.jobqueue.backend.dto;

public record JobTypeInfo(String key, String label, boolean hasExternalEffect, double failureRate) {}
