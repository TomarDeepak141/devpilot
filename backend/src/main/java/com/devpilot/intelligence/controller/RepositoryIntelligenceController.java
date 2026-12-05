package com.devpilot.intelligence.controller;

import java.util.List;
import java.util.UUID;

import com.devpilot.intelligence.dto.RepositoryAnalysisResponse;
import com.devpilot.intelligence.dto.RepositoryFileResponse;
import com.devpilot.intelligence.service.RepositoryIntelligenceService;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/repositories/{repositoryId}/intelligence")
public class RepositoryIntelligenceController {
    private final RepositoryIntelligenceService intelligenceService;

    public RepositoryIntelligenceController(RepositoryIntelligenceService intelligenceService) {
        this.intelligenceService = intelligenceService;
    }

    @PostMapping("/index")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RepositoryAnalysisResponse index(@PathVariable UUID workspaceId,
            @PathVariable UUID repositoryId, Authentication authentication) {
        return intelligenceService.index(currentUserId(authentication), workspaceId, repositoryId);
    }

    @GetMapping
    public RepositoryAnalysisResponse analysis(@PathVariable UUID workspaceId,
            @PathVariable UUID repositoryId, Authentication authentication) {
        return intelligenceService.getAnalysis(currentUserId(authentication), workspaceId, repositoryId);
    }

    @GetMapping("/files")
    public List<RepositoryFileResponse> files(@PathVariable UUID workspaceId,
            @PathVariable UUID repositoryId, @RequestParam(required = false) String q,
            Authentication authentication) {
        return intelligenceService.listFiles(currentUserId(authentication), workspaceId, repositoryId, q);
    }

    private UUID currentUserId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
