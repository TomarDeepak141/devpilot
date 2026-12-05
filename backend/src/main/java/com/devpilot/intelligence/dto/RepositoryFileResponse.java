package com.devpilot.intelligence.dto;

import java.util.UUID;
import com.devpilot.intelligence.entity.RepositoryFile;

public record RepositoryFileResponse(UUID id, String path, String blobSha, long sizeBytes,
                                     String extension, String language) {
    public static RepositoryFileResponse from(RepositoryFile f) {
        return new RepositoryFileResponse(f.getId(), f.getPath(), f.getBlobSha(),
                f.getSizeBytes(), f.getExtension(), f.getLanguage());
    }
}
