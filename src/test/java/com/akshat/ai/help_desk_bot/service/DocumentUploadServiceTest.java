package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.dto.DocumentUploadRequest;
import com.akshat.ai.help_desk_bot.entity.SharedDocument;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocumentUploadServiceTest {

    private SharedDocumentRepository documents;
    private DocumentObjectStorage objectStorage;
    private DocumentIngestionOutboxService outbox;
    private DocumentUploadService uploadService;

    @BeforeEach
    void setUp() {
        documents = mock(SharedDocumentRepository.class);
        objectStorage = mock(DocumentObjectStorage.class);
        outbox = mock(DocumentIngestionOutboxService.class);
        uploadService = new DocumentUploadService(documents, objectStorage, outbox, 2048);
    }

    @Test
    void rejectsFilesAboveConfiguredLimitBeforeStartingStorageUpload() {
        ResponseStatusException failure = assertThrows(
                ResponseStatusException.class,
                () -> uploadService.startUpload(new DocumentUploadRequest("large.pdf", 2049), "user-1")
        );

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, failure.getStatusCode());
        verifyNoInteractions(objectStorage, documents, outbox);
    }

    @Test
    void doesNotAllowAnotherUserToRequestUploadParts() {
        SharedDocument document = new SharedDocument();
        document.setId("document-1");
        document.setUploadedBy("owner");
        document.setStatus(SharedDocument.DocumentStatus.UPLOADING);
        when(documents.findById("document-1")).thenReturn(Optional.of(document));

        ResponseStatusException failure = assertThrows(
                ResponseStatusException.class,
                () -> uploadService.createPartUrl("document-1", 1, "other-user")
        );

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
        verify(objectStorage, never()).presignPart(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyInt());
    }
}
