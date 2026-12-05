package com.devpilot.task.dto;

import java.time.Instant;
import java.util.UUID;

import com.devpilot.task.entity.TaskEvent;

public record TaskEventResponse(UUID id, String eventType, String message,
                                String metadataJson, Instant createdAt) {
    public static TaskEventResponse from(TaskEvent event) {
        return new TaskEventResponse(event.getId(), event.getEventType(), event.getMessage(),
                event.getMetadataJson(), event.getCreatedAt());
    }
}
