package com.akshat.ai.help_desk_bot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentQuestionRequest(
        @NotBlank @Size(max = 4000) String question
) {
}
