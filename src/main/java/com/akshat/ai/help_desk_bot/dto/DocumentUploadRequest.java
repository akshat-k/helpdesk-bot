package com.akshat.ai.help_desk_bot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record DocumentUploadRequest(
        @NotBlank String fileName,
        @Positive long sizeBytes
) {
}
