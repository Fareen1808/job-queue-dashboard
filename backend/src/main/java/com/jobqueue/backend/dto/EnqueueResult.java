package com.jobqueue.backend.dto;

import com.jobqueue.backend.model.Job;

public record EnqueueResult(Job job, boolean deduped) {}
