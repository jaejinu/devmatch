package com.devmatch.domain.chat.dto;

public record ChatFileUploadResponse(
    String key,
    String uploadUrl,
    String downloadUrl,
    long expiresInSeconds
) {
}
