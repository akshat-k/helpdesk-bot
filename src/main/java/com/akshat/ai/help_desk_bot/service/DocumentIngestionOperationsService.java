package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.dto.SharedDocumentResponse;
import com.akshat.ai.help_desk_bot.entity.SharedDocument;
import com.akshat.ai.help_desk_bot.entity.SharedDocument.DocumentStatus;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DocumentIngestionOperationsService {

    private final SharedDocumentRepository documents;
    private final SharedDocumentStatusService statusService;
    private final DocumentObjectStorage objectStorage;

    public DocumentIngestionOperationsService(
            SharedDocumentRepository documents,
            SharedDocumentStatusService statusService,
            DocumentObjectStorage objectStorage
    ) {
        this.documents = documents;
        this.statusService = statusService;
        this.objectStorage = objectStorage;
    }

    @Transactional
    public SharedDocumentResponse retry(String documentId) {
        SharedDocument document = documents.findByIdForUpdate(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        if (document.getStatus() != DocumentStatus.FAILED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed documents can be retried");
        }
        if (!objectStorage.objectExistsWithExpectedSize(document.getObjectKey(), document.getSizeBytes())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The original PDF is no longer available");
        }
        if (!statusService.requeueFailed(documentId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Document status changed before retry");
        }
        document.setStatus(DocumentStatus.QUEUED);
        document.setFailureReason(null);
        return SharedDocumentResponse.from(document);
    }
}
