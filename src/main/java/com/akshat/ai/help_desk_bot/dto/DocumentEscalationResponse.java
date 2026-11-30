package com.akshat.ai.help_desk_bot.dto;

public record DocumentEscalationResponse(
        long ticketId,
        String status
) {
}
