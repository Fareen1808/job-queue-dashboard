package com.jobqueue.backend.web;

import com.jobqueue.backend.model.EventRecord;
import com.jobqueue.backend.service.EventService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping("/api/events")
    public List<EventRecord> events(@RequestParam(required = false) Integer limit) {
        return eventService.recent(limit != null ? limit : 50);
    }
}
