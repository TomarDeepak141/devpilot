package com.devpilot.workspace.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.devpilot.workspace.dto.AddWorkspaceMemberRequest;
import com.devpilot.workspace.dto.CreateWorkspaceRequest;
import com.devpilot.workspace.dto.RenameWorkspaceRequest;
import com.devpilot.workspace.dto.WorkspaceMemberResponse;
import com.devpilot.workspace.dto.WorkspaceResponse;
import com.devpilot.workspace.service.WorkspaceService;

@RestController
@RequestMapping("/api/v1/workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceResponse create(@Valid @RequestBody CreateWorkspaceRequest request, Authentication authentication) {
        return workspaceService.create(currentUserId(authentication), request);
    }

    @GetMapping
    public List<WorkspaceResponse> list(Authentication authentication) {
        return workspaceService.list(currentUserId(authentication));
    }

    @GetMapping("/{workspaceId}")
    public WorkspaceResponse get(@PathVariable UUID workspaceId, Authentication authentication) {
        return workspaceService.get(currentUserId(authentication), workspaceId);
    }

    @PutMapping("/{workspaceId}")
    public WorkspaceResponse rename(@PathVariable UUID workspaceId,
                                    @Valid @RequestBody RenameWorkspaceRequest request,
                                    Authentication authentication) {
        return workspaceService.rename(currentUserId(authentication), workspaceId, request);
    }

    @GetMapping("/{workspaceId}/members")
    public List<WorkspaceMemberResponse> members(@PathVariable UUID workspaceId, Authentication authentication) {
        return workspaceService.members(currentUserId(authentication), workspaceId);
    }

    @PostMapping("/{workspaceId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceMemberResponse addMember(@PathVariable UUID workspaceId,
                                             @Valid @RequestBody AddWorkspaceMemberRequest request,
                                             Authentication authentication) {
        return workspaceService.addMember(currentUserId(authentication), workspaceId, request.email());
    }

    @DeleteMapping("/{workspaceId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable UUID workspaceId, @PathVariable UUID memberId,
                             Authentication authentication) {
        workspaceService.removeMember(currentUserId(authentication), workspaceId, memberId);
    }

    private UUID currentUserId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
