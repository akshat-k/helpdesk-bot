package com.akshat.ai.help_desk_bot.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record CompleteDocumentUploadRequest(
        @NotEmpty List<@Valid Part> parts
) {
    public record Part(
            @Positive int partNumber,
            @NotNull String eTag
    ) {
    }
}
