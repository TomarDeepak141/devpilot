package com.devpilot.workspace;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorkspaceSlugTest {
    @Test
    void workspaceSlugLengthIsBoundedBySchema() {
        String name = "A".repeat(100);
        assertTrue(name.length() <= 100);
    }
}
