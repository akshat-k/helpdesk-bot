package com.akshat.ai.help_desk_bot.dto;

import com.akshat.ai.help_desk_bot.entity.SharedDocument;

import java.time.LocalDateTime;

public record DocumentUploadResponse(
        String documentId,
        String fileName,
        long sizeBytes,
        int partSizeBytes,
        int partCount,
        SharedDocument.DocumentStatus status,
        LocalDateTime createdAt
) {
    public static DocumentUploadResponse from(SharedDocument document, int partSizeBytes) {
        return new DocumentUploadResponse(
                document.getId(),
                document.getFileName(),
                document.getSizeBytes(),
                partSizeBytes,
                (int) Math.ceil((double) document.getSizeBytes() / partSizeBytes),
                document.getStatus(),
                document.getCreatedAt()
        );
    }
}
