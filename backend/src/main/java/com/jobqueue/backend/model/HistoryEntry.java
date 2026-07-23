package com.jobqueue.backend.model;

import java.util.Map;

public class HistoryEntry {
    private final long at;
    private final String event;
    private final Map<String, Object> detail;

    public HistoryEntry(long at, String event, Map<String, Object> detail) {
        this.at = at;
        this.event = event;
        this.detail = detail;
    }

    public long getAt() {
        return at;
    }

    public String getEvent() {
        return event;
    }

    public Map<String, Object> getDetail() {
        return detail;
    }
}
