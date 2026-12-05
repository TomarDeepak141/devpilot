package com.devpilot.github.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.devpilot.github.dto.ConnectRepositoryRequest;
import com.devpilot.github.dto.ConnectedRepositoryResponse;
import com.devpilot.github.dto.GitHubAuthorizeResponse;
import com.devpilot.github.dto.GitHubConnectionResponse;
import com.devpilot.github.dto.GitHubRepositoryResponse;
import com.devpilot.github.service.GitHubService;

@RestController
@RequestMapping("/api/v1/integrations/github")
public class GitHubController {
    private final GitHubService githubService;
    public GitHubController(GitHubService githubService) { this.githubService = githubService; }

    @GetMapping("/authorize")
    public GitHubAuthorizeResponse authorize(Authentication authentication) {
        return githubService.authorize(currentUserId(authentication));
    }

    @GetMapping("/callback")
    public GitHubConnectionResponse callback(@RequestParam(required = false) String code,
            @RequestParam(required = false) String state, @RequestParam(required = false) String error) {
        if (error != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "GitHub authorization was not completed.");
        }
        return githubService.callback(code, state);
    }

    @GetMapping("/connection")
    public GitHubConnectionResponse connection(Authentication authentication) {
        return githubService.connection(currentUserId(authentication));
    }

    @DeleteMapping("/connection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnect(Authentication authentication) {
        githubService.disconnect(currentUserId(authentication));
    }

    @GetMapping("/repositories")
    public List<GitHubRepositoryResponse> repositories(Authentication authentication) {
        return githubService.repositories(currentUserId(authentication));
    }

    @PostMapping("/workspaces/{workspaceId}/repositories")
    @ResponseStatus(HttpStatus.CREATED)
    public ConnectedRepositoryResponse connectRepository(@PathVariable UUID workspaceId,
            @Valid @RequestBody ConnectRepositoryRequest request, Authentication authentication) {
        return githubService.connectRepository(currentUserId(authentication), workspaceId, request);
    }

    @GetMapping("/workspaces/{workspaceId}/repositories")
    public List<ConnectedRepositoryResponse> connectedRepositories(@PathVariable UUID workspaceId,
            Authentication authentication) {
        return githubService.connectedRepositories(currentUserId(authentication), workspaceId);
    }

    @DeleteMapping("/workspaces/{workspaceId}/repositories/{repositoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnectRepository(@PathVariable UUID workspaceId, @PathVariable UUID repositoryId,
            Authentication authentication) {
        githubService.disconnectRepository(currentUserId(authentication), workspaceId, repositoryId);
    }

    private UUID currentUserId(Authentication authentication) { return (UUID) authentication.getPrincipal(); }
}
