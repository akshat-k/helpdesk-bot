package com.akshat.ai.help_desk_bot.controller;

import com.akshat.ai.help_desk_bot.dto.CompleteDocumentUploadRequest;
import com.akshat.ai.help_desk_bot.dto.DocumentPartUrlResponse;
import com.akshat.ai.help_desk_bot.dto.DocumentUploadRequest;
import com.akshat.ai.help_desk_bot.dto.DocumentUploadResponse;
import com.akshat.ai.help_desk_bot.dto.SharedDocumentResponse;
import com.akshat.ai.help_desk_bot.dto.SharedDocumentsPageResponse;
import com.akshat.ai.help_desk_bot.security.JwtUserContext;
import com.akshat.ai.help_desk_bot.service.DocumentUploadService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
@RestController
@RequestMapping("/v1/documents")
@SecurityRequirement(name = "bearerAuth")
@Validated
public class SharedDocumentController {

    private final DocumentUploadService uploadService;
    private final JwtUserContext jwtUserContext;

    public SharedDocumentController(DocumentUploadService uploadService, JwtUserContext jwtUserContext) {
        this.uploadService = uploadService;
        this.jwtUserContext = jwtUserContext;
    }

    @PostMapping("/uploads")
    public DocumentUploadResponse startUpload(
            @Valid @RequestBody DocumentUploadRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return uploadService.startUpload(request, jwtUserContext.getGoogleSubject(jwt));
    }

    @PostMapping("/uploads/{documentId}/parts/{partNumber}/url")
    public DocumentPartUrlResponse createPartUrl(
            @PathVariable String documentId,
            @PathVariable int partNumber,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return uploadService.createPartUrl(
                documentId,
                partNumber,
                jwtUserContext.getGoogleSubject(jwt)
        );
    }

    @PostMapping("/uploads/{documentId}/complete")
    public SharedDocumentResponse completeUpload(
            @PathVariable String documentId,
            @Valid @RequestBody CompleteDocumentUploadRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) throws IOException {
        return uploadService.completeUpload(
                documentId,
                request,
                jwtUserContext.getGoogleSubject(jwt)
        );
    }

    @GetMapping
    public SharedDocumentsPageResponse listDocuments(
            @Min(0) @RequestParam(defaultValue = "0") int page,
            @Min(1) @Max(100) @RequestParam(defaultValue = "20") int size
    ) {
        return uploadService.listDocuments(page, size);
    }

    @GetMapping("/{documentId}")
    public SharedDocumentResponse getDocument(@PathVariable String documentId) {
        return uploadService.getDocument(documentId);
    }
}
