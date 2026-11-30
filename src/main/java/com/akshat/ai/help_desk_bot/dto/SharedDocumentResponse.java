package com.akshat.ai.help_desk_bot.dto;

import com.akshat.ai.help_desk_bot.entity.SharedDocument;

import java.time.LocalDateTime;

public record SharedDocumentResponse(
        String id,
        String fileName,
        long sizeBytes,
        SharedDocument.DocumentStatus status,
        String failureReason,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static SharedDocumentResponse from(SharedDocument document) {
        return new SharedDocumentResponse(
                document.getId(),
                document.getFileName(),
                document.getSizeBytes(),
                document.getStatus(),
                document.getFailureReason(),
                document.getCreatedAt(),
                document.getUpdatedAt()
        );
    }
}
