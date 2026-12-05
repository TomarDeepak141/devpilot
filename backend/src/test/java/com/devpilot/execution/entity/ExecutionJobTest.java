package com.devpilot.execution.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class ExecutionJobTest {
    @Test
    void executionMustMoveFromQueuedToRunningToTerminal() {
        ExecutionJob job = new ExecutionJob(UUID.randomUUID(), "mvn test", "mvn test");
        assertEquals(ExecutionStatus.QUEUED, job.getStatus());
        job.start("runner-1");
        assertEquals(ExecutionStatus.RUNNING, job.getStatus());
        job.finish(ExecutionStatus.SUCCEEDED, "ok", "", 0, false, 125L, null);
        assertEquals(ExecutionStatus.SUCCEEDED, job.getStatus());
        assertEquals(125L, job.getDurationMs());
        assertThrows(IllegalStateException.class,
                () -> job.finish(ExecutionStatus.FAILED, "", "failed", 1, false, 10L, "failed"));
    }

    @Test
    void executionOutputIsBounded() {
        ExecutionJob job = new ExecutionJob(UUID.randomUUID(), null, null);
        job.start("runner-2");
        job.finish(ExecutionStatus.FAILED, "x".repeat(250_000), "stderr", 1, false, 5L, "failure");
        assertEquals(200_012, job.getStdout().length());
    }
}
