package com.jobqueue.backend.service;

import com.jobqueue.backend.model.EventRecord;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class EventService {
    private static final int MAX_EVENTS = 300;
    private final List<EventRecord> events = new ArrayList<>();

    public synchronized EventRecord append(String type, String jobId, String workerId, String message) {
        EventRecord event = new EventRecord(UUID.randomUUID().toString(), System.currentTimeMillis(), type, jobId, workerId, message);
        events.add(event);
        if (events.size() > MAX_EVENTS) {
            events.remove(0);
        }
        return event;
    }

    public synchronized List<EventRecord> recent(int limit) {
        int from = Math.max(0, events.size() - limit);
        List<EventRecord> slice = new ArrayList<>(events.subList(from, events.size()));
        java.util.Collections.reverse(slice);
        return slice;
    }
}
