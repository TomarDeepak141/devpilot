package com.devpilot.workspace.service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.devpilot.identity.entity.User;
import com.devpilot.identity.repository.UserRepository;
import com.devpilot.workspace.dto.CreateWorkspaceRequest;
import com.devpilot.workspace.dto.RenameWorkspaceRequest;
import com.devpilot.workspace.dto.WorkspaceMemberResponse;
import com.devpilot.workspace.dto.WorkspaceResponse;
import com.devpilot.workspace.entity.Workspace;
import com.devpilot.workspace.entity.WorkspaceMembership;
import com.devpilot.workspace.entity.WorkspaceRole;
import com.devpilot.workspace.repository.WorkspaceMembershipRepository;
import com.devpilot.workspace.repository.WorkspaceRepository;

@Service
public class WorkspaceService {

    private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMembershipRepository membershipRepository;
    private final UserRepository userRepository;

    public WorkspaceService(WorkspaceRepository workspaceRepository,
                            WorkspaceMembershipRepository membershipRepository,
                            UserRepository userRepository) {
        this.workspaceRepository = workspaceRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public WorkspaceResponse create(UUID userId, CreateWorkspaceRequest request) {
        String name = request.name().trim();
        String baseSlug = slugify(name);
        if (baseSlug.length() > 60) {
            baseSlug = baseSlug.substring(0, 60).replaceAll("-$", "");
        }
        if (baseSlug.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Workspace name must contain letters or numbers.");
        }

        String slug = baseSlug;
        int suffix = 2;
        while (workspaceRepository.existsBySlug(slug)) {
            String ending = "-" + suffix++;
            slug = baseSlug.substring(0, Math.min(baseSlug.length(), 60 - ending.length())) + ending;
        }

        Workspace workspace = workspaceRepository.saveAndFlush(new Workspace(name, slug, userId));
        membershipRepository.save(new WorkspaceMembership(workspace.getId(), userId, WorkspaceRole.OWNER));
        return WorkspaceResponse.from(workspace);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceResponse> list(UUID userId) {
        return membershipRepository.findAllByUserIdOrderByJoinedAtAsc(userId).stream()
                .map(membership -> workspaceRepository.findById(membership.getWorkspaceId()).orElseThrow())
                .map(WorkspaceResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public WorkspaceResponse get(UUID userId, UUID workspaceId) {
        requireMembership(workspaceId, userId);
        return WorkspaceResponse.from(findWorkspace(workspaceId));
    }

    @Transactional
    public WorkspaceResponse rename(UUID userId, UUID workspaceId, RenameWorkspaceRequest request) {
        WorkspaceMembership membership = requireMembership(workspaceId, userId);
        requireAdmin(membership);
        Workspace workspace = findWorkspace(workspaceId);
        workspace.rename(request.name().trim());
        return WorkspaceResponse.from(workspaceRepository.save(workspace));
    }

    @Transactional(readOnly = true)
    public List<WorkspaceMemberResponse> members(UUID userId, UUID workspaceId) {
        requireMembership(workspaceId, userId);
        return membershipRepository.findAllByWorkspaceIdOrderByJoinedAtAsc(workspaceId).stream()
                .map(membership -> {
                    User user = userRepository.findById(membership.getUserId()).orElseThrow();
                    return WorkspaceMemberResponse.from(membership, user);
                }).toList();
    }

    @Transactional
    public WorkspaceMemberResponse addMember(UUID actorId, UUID workspaceId, String email) {
        WorkspaceMembership actor = requireMembership(workspaceId, actorId);
        requireAdmin(actor);
        User user = userRepository.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No registered DevPilot user exists with that email."));
        if (membershipRepository.existsByWorkspaceIdAndUserId(workspaceId, user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User is already a workspace member.");
        }
        WorkspaceMembership membership = membershipRepository.save(
                new WorkspaceMembership(workspaceId, user.getId(), WorkspaceRole.MEMBER));
        return WorkspaceMemberResponse.from(membership, user);
    }

    @Transactional
    public void removeMember(UUID actorId, UUID workspaceId, UUID memberId) {
        WorkspaceMembership actor = requireMembership(workspaceId, actorId);
        requireAdmin(actor);
        WorkspaceMembership target = requireMembership(workspaceId, memberId);
        if (target.getRole() == WorkspaceRole.OWNER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The workspace owner cannot be removed.");
        }
        membershipRepository.delete(target);
    }

    private Workspace findWorkspace(UUID workspaceId) {
        return workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found."));
    }

    private WorkspaceMembership requireMembership(UUID workspaceId, UUID userId) {
        return membershipRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found."));
    }

    private void requireAdmin(WorkspaceMembership membership) {
        if (membership.getRole() != WorkspaceRole.OWNER && membership.getRole() != WorkspaceRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Workspace administrator access is required.");
        }
    }

    private String slugify(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return NON_SLUG.matcher(normalized).replaceAll("-").replaceAll("^-|-$", "");
    }
}
