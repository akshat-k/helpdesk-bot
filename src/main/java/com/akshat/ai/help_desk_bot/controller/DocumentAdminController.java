package com.akshat.ai.help_desk_bot.controller;

import com.akshat.ai.help_desk_bot.dto.SharedDocumentResponse;
import com.akshat.ai.help_desk_bot.service.DocumentIngestionOperationsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/admin/documents")
@Tag(name = "Operations", description = "Shared document ingestion operations")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("@opsAuthorization.isAdmin(authentication)")
public class DocumentAdminController {

    private final DocumentIngestionOperationsService operationsService;

    public DocumentAdminController(DocumentIngestionOperationsService operationsService) {
        this.operationsService = operationsService;
    }

    @PostMapping("/{documentId}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Retry ingestion for a failed shared document")
    public SharedDocumentResponse retry(@PathVariable String documentId) {
        return operationsService.retry(documentId);
    }
}
