package com.akshat.ai.help_desk_bot.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record SharedDocumentsPageResponse(
        List<SharedDocumentResponse> content,
        int page,
        int size,
        int totalPages,
        long totalElements
) {

    public static SharedDocumentsPageResponse from(Page<SharedDocumentResponse> documents) {
        return new SharedDocumentsPageResponse(
                documents.getContent(),
                documents.getNumber(),
                documents.getSize(),
                documents.getTotalPages(),
                documents.getTotalElements()
        );
    }
}
