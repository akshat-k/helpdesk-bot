package com.akshat.ai.help_desk_bot.dto;

public record DocumentSource(
        String documentId,
        String fileName,
        int pageNumber
) {
}
