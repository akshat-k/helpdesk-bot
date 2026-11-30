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
public class DocumentIngestionRecoveryJob {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionRecoveryJob.class);

    private final SharedDocumentRepository documents;
    private final SharedDocumentStatusService statusService;
    private final int maxAttempts;
    private final long staleMinutes;

    public DocumentIngestionRecoveryJob(
            SharedDocumentRepository documents,
            SharedDocumentStatusService statusService,
            @Value("${app.documents.recovery-max-attempts:3}") int maxAttempts,
            @Value("${app.documents.recovery-stale-minutes:30}") long staleMinutes
    ) {
        this.documents = documents;
        this.statusService = statusService;
        this.maxAttempts = maxAttempts;
        this.staleMinutes = staleMinutes;
    }

    @Scheduled(
            fixedDelayString = "${app.documents.recovery-poll-interval-ms:60000}",
            initialDelayString = "${app.documents.recovery-initial-delay-ms:60000}"
    )
    public void recoverStaleDocuments() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minusMinutes(staleMinutes);
        List<SharedDocument> queuedDocuments = documents.findAllByStatusAndUpdatedAtBefore(
                DocumentStatus.QUEUED,
                staleBefore
        );
        for (SharedDocument document : queuedDocuments) {
            if (statusService.republishIfQueuedTooLong(document.getId(), staleBefore)) {
                log.warn("Republished queued shared document id={}", document.getId());
            }
        }
        List<SharedDocument> staleDocuments = documents.findAllByStatusAndProcessingStartedAtBefore(
                DocumentStatus.PROCESSING,
                staleBefore
        );
        for (SharedDocument document : staleDocuments) {
            if (document.getIngestionAttempts() >= maxAttempts) {
                statusService.markFailedIfStale(
                        document.getId(),
                        staleBefore,
                        "Document processing worker stopped unexpectedly"
                );
            } else if (statusService.requeueIfStale(document.getId(), staleBefore)) {
                log.warn("Requeued stale shared document id={} attempt={}",
                        document.getId(), document.getIngestionAttempts());
            }
        }
    }
}
