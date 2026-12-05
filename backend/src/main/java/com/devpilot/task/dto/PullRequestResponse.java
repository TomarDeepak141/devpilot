package com.devpilot.task.dto;

import java.time.Instant;
import java.util.UUID;

import com.devpilot.task.entity.PullRequestRecord;

public record PullRequestResponse(
        UUID id,
        UUID taskId,
        String repositoryFullName,
        Long number,
        String url,
        String branchName,
        String baseBranch,
        String headCommitSha,
        String state,
        Instant createdAt
) {
    public static PullRequestResponse from(PullRequestRecord pullRequest) {
        return new PullRequestResponse(pullRequest.getId(), pullRequest.getTaskId(),
                pullRequest.getRepositoryFullName(), pullRequest.getPullRequestNumber(),
                pullRequest.getHtmlUrl(), pullRequest.getBranchName(), pullRequest.getBaseBranch(),
                pullRequest.getHeadCommitSha(), pullRequest.getState(), pullRequest.getCreatedAt());
    }
}
