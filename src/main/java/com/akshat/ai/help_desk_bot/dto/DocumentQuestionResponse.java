package com.akshat.ai.help_desk_bot.dto;

import java.util.List;

public record DocumentQuestionResponse(
        String questionId,
        String answer,
        List<DocumentSource> sources
) {
}
