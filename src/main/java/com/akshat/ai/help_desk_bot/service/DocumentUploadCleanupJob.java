package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.entity.SharedDocument;
import com.akshat.ai.help_desk_bot.entity.SharedDocument.DocumentStatus;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class DocumentUploadCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(DocumentUploadCleanupJob.class);

    private final SharedDocumentRepository documents;
    private final SharedDocumentStatusService statusService;
    private final DocumentObjectStorage objectStorage;
    private final long expirationHours;

    public DocumentUploadCleanupJob(
            SharedDocumentRepository documents,
            SharedDocumentStatusService statusService,
            DocumentObjectStorage objectStorage,
            @Value("${app.documents.upload-expiration-hours:24}") long expirationHours
    ) {
        this.documents = documents;
        this.statusService = statusService;
        this.objectStorage = objectStorage;
        this.expirationHours = expirationHours;
    }

    @Scheduled(
            fixedDelayString = "${app.documents.upload-cleanup-interval-ms:3600000}",
            initialDelayString = "${app.documents.upload-cleanup-initial-delay-ms:3600000}"
    )
    public void abortExpiredUploads() {
        LocalDateTime expiredBefore = LocalDateTime.now().minusHours(expirationHours);
        List<SharedDocument> expiredUploads = documents.findAllByStatusAndUpdatedAtBefore(
                DocumentStatus.UPLOADING,
                expiredBefore
        );
        for (SharedDocument document : expiredUploads) {
            if (!statusService.expireUploadIfStale(document.getId(), expiredBefore)) {
                continue;
            }
            try {
                objectStorage.abortMultipartUpload(document.getObjectKey(), document.getUploadId());
            } catch (RuntimeException failure) {
                log.error("Failed to abort expired multipart upload documentId={}", document.getId(), failure);
            }
        }
    }
}
