package com.devmatch.domain.chat.dto;

import jakarta.validation.constraints.NotNull;

public record ChatReadEvent(@NotNull Long messageId) {
}
