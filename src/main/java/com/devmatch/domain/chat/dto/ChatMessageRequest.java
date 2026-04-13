package com.devmatch.domain.chat.dto;

import com.devmatch.domain.chat.MessageType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatMessageRequest(
    @NotBlank @Size(max = 4000) String content,
    MessageType type
) {

    public MessageType typeOrDefault() {
        return type == null ? MessageType.TEXT : type;
    }
}
