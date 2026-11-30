package com.akshat.ai.help_desk_bot.dto;

import java.time.Instant;

public record DocumentPartUrlResponse(
        String documentId,
        int partNumber,
        String method,
        String url,
        Instant expiresAt
) {
}
