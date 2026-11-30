package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.entity.SharedDocument.DocumentStatus;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class SharedDocumentStatusService {

    private final SharedDocumentRepository documents;
    private final DocumentIngestionOutboxService outbox;

    public SharedDocumentStatusService(
            SharedDocumentRepository documents,
            DocumentIngestionOutboxService outbox
    ) {
        this.documents = documents;
        this.outbox = outbox;
    }

    @Transactional
    public boolean claimForProcessing(String documentId) {
        LocalDateTime now = LocalDateTime.now();
        return documents.claimForProcessing(
                documentId,
                DocumentStatus.QUEUED,
                DocumentStatus.PROCESSING,
                now
        ) == 1;
    }

    @Transactional
    public void markReady(String documentId) {
        documents.markReady(documentId, DocumentStatus.READY, LocalDateTime.now());
    }

    @Transactional
    public void markFailed(String documentId, String reason) {
        documents.markFailed(documentId, DocumentStatus.FAILED, reason, LocalDateTime.now());
    }

    @Transactional
    public boolean markFailedIfStale(String documentId, LocalDateTime staleBefore, String reason) {
        return documents.markFailedIfStale(
                documentId,
                DocumentStatus.PROCESSING,
                DocumentStatus.FAILED,
                reason,
                staleBefore,
                LocalDateTime.now()
        ) == 1;
    }

    @Transactional
    public boolean expireUploadIfStale(String documentId, LocalDateTime staleBefore) {
        return documents.expireUpload(
                documentId,
                DocumentStatus.UPLOADING,
                DocumentStatus.FAILED,
                "Multipart upload expired before completion",
                staleBefore,
                LocalDateTime.now()
        ) == 1;
    }

    @Transactional
    public boolean requeueFailed(String documentId) {
        boolean requeued = documents.requeueFailed(
                documentId,
                DocumentStatus.FAILED,
                DocumentStatus.QUEUED,
                LocalDateTime.now()
        ) == 1;
        if (requeued) {
            outbox.enqueue(documentId);
        }
        return requeued;
    }

    @Transactional
    public boolean requeueIfStale(String documentId, LocalDateTime staleBefore) {
        boolean requeued = documents.requeueStaleProcessing(
                documentId,
                DocumentStatus.PROCESSING,
                DocumentStatus.QUEUED,
                staleBefore,
                LocalDateTime.now()
        ) == 1;
        if (requeued) {
            outbox.enqueue(documentId);
        }
        return requeued;
    }

    @Transactional
    public boolean republishIfQueuedTooLong(String documentId, LocalDateTime staleBefore) {
        LocalDateTime now = LocalDateTime.now();
        boolean republished = documents.refreshStaleQueued(
                documentId,
                DocumentStatus.QUEUED,
                staleBefore,
                now
        ) == 1;
        if (republished) {
            outbox.enqueue(documentId);
        }
        return republished;
    }

    @Transactional
    public void touchProcessing(String documentId) {
        documents.touchProcessing(documentId, DocumentStatus.PROCESSING, LocalDateTime.now());
    }
}
