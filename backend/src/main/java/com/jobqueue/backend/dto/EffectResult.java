package com.jobqueue.backend.dto;

import java.util.Map;

public record EffectResult(boolean alreadyApplied, Map<String, Object> result) {}
