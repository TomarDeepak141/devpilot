package com.devpilot.task.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class CodingTaskLifecycleTest {
    @Test
    void taskMustPassThroughReviewBeforeCompletion() {
        CodingTask task = new CodingTask(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "Add feature", "Implement the requested feature");

        assertEquals(TaskStatus.PLANNING, task.getStatus());
        task.setPlan("{\"steps\":[]}");
        assertEquals(TaskStatus.PENDING, task.getStatus());
        task.start();
        assertEquals(TaskStatus.IN_PROGRESS, task.getStatus());
        task.requireReview();
        assertEquals(TaskStatus.REVIEW_REQUIRED, task.getStatus());
        task.complete();
        assertEquals(TaskStatus.COMPLETED, task.getStatus());
        assertThrows(IllegalStateException.class, task::cancel);
    }

    @Test
    void pendingTaskCanBeCancelledButCannotBeCompleted() {
        CodingTask task = new CodingTask(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "Fix bug", "Fix the reported bug");
        task.setPlan("{\"steps\":[]}");
        assertThrows(IllegalStateException.class, task::complete);
        task.cancel();
        assertEquals(TaskStatus.CANCELLED, task.getStatus());
    }
}
