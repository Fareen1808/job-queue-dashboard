package com.jobqueue.backend.dto;

import java.util.Map;

// Plain mutable POJO (not a record) so Jackson can populate it via public
// fields without depending on the -parameters compiler flag for record
// deserialization.
public class EnqueueRequest {
    public String type;
    public Map<String, Object> payload;
    public String idempotencyKey;
    public Integer maxAttempts;
}
