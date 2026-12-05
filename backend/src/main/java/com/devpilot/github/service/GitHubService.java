package com.devpilot.github.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.util.UriComponentsBuilder;

import com.devpilot.github.dto.ConnectRepositoryRequest;
import com.devpilot.github.dto.ConnectedRepositoryResponse;
import com.devpilot.github.dto.GitHubAuthorizeResponse;
import com.devpilot.github.dto.GitHubConnectionResponse;
import com.devpilot.github.dto.GitHubRepositoryResponse;
import com.devpilot.github.entity.GitHubConnection;
import com.devpilot.github.entity.GitHubOAuthState;
import com.devpilot.github.entity.WorkspaceRepository;
import com.devpilot.github.repository.GitHubConnectionRepository;
import com.devpilot.github.repository.GitHubOAuthStateRepository;
import com.devpilot.github.repository.WorkspaceRepositoryRepository;
import com.devpilot.workspace.entity.WorkspaceMembership;
import com.devpilot.workspace.entity.WorkspaceRole;
import com.devpilot.workspace.repository.WorkspaceMembershipRepository;

@Service
public class GitHubService {
    private static final String GITHUB_API = "https://api.github.com";
    private static final String GITHUB_AUTHORIZE = "https://github.com/login/oauth/authorize";
    private final GitHubConnectionRepository connectionRepository;
    private final GitHubOAuthStateRepository stateRepository;
    private final WorkspaceRepositoryRepository workspaceRepositoryRepository;
    private final WorkspaceMembershipRepository membershipRepository;
    private final GitHubTokenCipher tokenCipher;
    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final String callbackUrl;
    private final SecureRandom random = new SecureRandom();

    public GitHubService(GitHubConnectionRepository connectionRepository,
                         GitHubOAuthStateRepository stateRepository,
                         WorkspaceRepositoryRepository workspaceRepositoryRepository,
                         WorkspaceMembershipRepository membershipRepository,
                         GitHubTokenCipher tokenCipher,
                         RestClient.Builder restClientBuilder,
                         @Value("${GITHUB_CLIENT_ID:}") String clientId,
                         @Value("${GITHUB_CLIENT_SECRET:}") String clientSecret,
                         @Value("${GITHUB_CALLBACK_URL:http://localhost:8080/api/v1/integrations/github/callback}") String callbackUrl) {
        this.connectionRepository = connectionRepository;
        this.stateRepository = stateRepository;
        this.workspaceRepositoryRepository = workspaceRepositoryRepository;
        this.membershipRepository = membershipRepository;
        this.tokenCipher = tokenCipher;
        this.restClient = restClientBuilder.build();
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.callbackUrl = callbackUrl;
    }

    @Transactional
    public GitHubAuthorizeResponse authorize(UUID userId) {
        requireOAuthConfiguration();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        stateRepository.save(new GitHubOAuthState(userId, sha256(state), Instant.now().plus(10, ChronoUnit.MINUTES)));
        String url = UriComponentsBuilder.fromUriString(GITHUB_AUTHORIZE)
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", callbackUrl)
                .queryParam("scope", "repo read:user")
                .queryParam("state", state)
                .build().encode().toUriString();
        return new GitHubAuthorizeResponse(url);
    }

    @Transactional
    public GitHubConnectionResponse callback(String code, String state) {
        requireOAuthConfiguration();
        if (code == null || code.isBlank() || state == null || state.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "GitHub authorization code and state are required.");
        }
        GitHubOAuthState oauthState = stateRepository.findByStateHashForUpdate(sha256(state))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired GitHub OAuth state."));
        if (oauthState.getConsumedAt() != null || oauthState.getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired GitHub OAuth state.");
        }
        oauthState.consume();

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("code", code);
        form.add("redirect_uri", callbackUrl);
        Map<?, ?> tokenResponse = restClient.post().uri("https://github.com/login/oauth/access_token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).accept(MediaType.APPLICATION_JSON)
                .body(form).retrieve().body(Map.class);
        if (tokenResponse == null || tokenResponse.get("access_token") == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub did not return an access token.");
        }
        String accessToken = tokenResponse.get("access_token").toString();
        Map<?, ?> profile = githubGet(accessToken, "/user");
        Long githubUserId = ((Number) profile.get("id")).longValue();
        String login = String.valueOf(profile.get("login"));
        String name = profile.get("name") == null ? null : profile.get("name").toString();
        String scopes = tokenResponse.get("scope") == null ? "" : tokenResponse.get("scope").toString();

        connectionRepository.findByGithubUserId(githubUserId)
                .filter(existing -> !existing.getUserId().equals(oauthState.getUserId()))
                .ifPresent(existing -> { throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This GitHub account is already connected to another DevPilot user."); });
        connectionRepository.findByUserId(oauthState.getUserId()).ifPresent(existing ->
                connectionRepository.delete(existing));
        GitHubConnection connection = connectionRepository.save(new GitHubConnection(
                oauthState.getUserId(), githubUserId, login, name, tokenCipher.encrypt(accessToken), null, scopes));
        return GitHubConnectionResponse.from(connection);
    }

    @Transactional(readOnly = true)
    public GitHubConnectionResponse connection(UUID userId) {
        return connectionRepository.findByUserId(userId).map(GitHubConnectionResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No GitHub account is connected."));
    }

    @Transactional
    public void disconnect(UUID userId) {
        connectionRepository.deleteByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<GitHubRepositoryResponse> repositories(UUID userId) {
        GitHubConnection connection = requireConnection(userId);
        String token = tokenCipher.decrypt(connection.getEncryptedAccessToken());
        List<?> remote = restClient.get().uri(GITHUB_API + "/user/repos?per_page=100&sort=updated&affiliation=owner,collaborator,organization_member")
                .headers(h -> { h.setBearerAuth(token); h.set("X-GitHub-Api-Version", "2022-11-28"); }).accept(MediaType.APPLICATION_JSON)
                .retrieve().body(List.class);
        if (remote == null) return List.of();
        List<GitHubRepositoryResponse> result = new ArrayList<>();
        for (Object item : remote) {
            if (!(item instanceof Map<?, ?> repo)) continue;
            String fullName = repo.get("full_name") == null ? "" : repo.get("full_name").toString();
            String htmlUrl = repo.get("html_url") == null ? "" : repo.get("html_url").toString();
            String defaultBranch = repo.get("default_branch") == null ? "main" : repo.get("default_branch").toString();
            result.add(new GitHubRepositoryResponse(((Number) repo.get("id")).longValue(), fullName,
                    htmlUrl, defaultBranch, Boolean.TRUE.equals(repo.get("private")),
                    repo.get("description") == null ? null : repo.get("description").toString(),
                    Boolean.TRUE.equals(repo.get("archived")), Boolean.TRUE.equals(repo.get("fork")),
                    repo.get("visibility") == null ? null : repo.get("visibility").toString()));
        }
        return result;
    }

    @Transactional
    public ConnectedRepositoryResponse connectRepository(UUID userId, UUID workspaceId, ConnectRepositoryRequest request) {
        WorkspaceMembership membership = requireMembership(workspaceId, userId);
        requireAdmin(membership);
        GitHubConnection connection = requireConnection(userId);
        String token = tokenCipher.decrypt(connection.getEncryptedAccessToken());
        Map<?, ?> repo = githubGet(token, "/repositories/" + request.githubRepositoryId());
        String htmlUrl = String.valueOf(repo.get("html_url"));
        if (!htmlUrl.startsWith("https://github.com/")) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an invalid repository URL.");
        }
        if (workspaceRepositoryRepository.findByWorkspaceIdAndGithubRepositoryId(workspaceId,
                ((Number) repo.get("id")).longValue()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Repository is already connected to this workspace.");
        }
        WorkspaceRepository saved = workspaceRepositoryRepository.save(new WorkspaceRepository(
                workspaceId, ((Number) repo.get("id")).longValue(), String.valueOf(repo.get("full_name")),
                htmlUrl, String.valueOf(repo.get("default_branch")),
                Boolean.TRUE.equals(repo.get("private")), userId));
        return ConnectedRepositoryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<ConnectedRepositoryResponse> connectedRepositories(UUID userId, UUID workspaceId) {
        requireMembership(workspaceId, userId);
        return workspaceRepositoryRepository.findAllByWorkspaceIdOrderByConnectedAtDesc(workspaceId).stream()
                .map(ConnectedRepositoryResponse::from).toList();
    }

    @Transactional
    public void disconnectRepository(UUID userId, UUID workspaceId, UUID repositoryId) {
        WorkspaceMembership membership = requireMembership(workspaceId, userId);
        requireAdmin(membership);
        WorkspaceRepository repository = workspaceRepositoryRepository.findById(repositoryId)
                .filter(r -> r.getWorkspaceId().equals(workspaceId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repository not found."));
        workspaceRepositoryRepository.delete(repository);
    }

    private GitHubConnection requireConnection(UUID userId) {
        return connectionRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "Connect a GitHub account first."));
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

    private Map<?, ?> githubGet(String token, String path) {
        Map<?, ?> response = restClient.get().uri(GITHUB_API + path)
                .headers(h -> { h.setBearerAuth(token); h.set("X-GitHub-Api-Version", "2022-11-28"); })
                .accept(MediaType.APPLICATION_JSON).retrieve().body(Map.class);
        if (response == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an empty response.");
        return response;
    }

    private void requireOAuthConfiguration() {
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "GitHub OAuth is not configured on this server.");
        }
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
