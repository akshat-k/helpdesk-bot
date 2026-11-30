package com.akshat.ai.help_desk_bot.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class DocumentIngestionOutboxService {

    private final JdbcTemplate jdbcTemplate;
    private final int batchSize;
    private final int maxAttempts;
    private final long leaseSeconds;

    public DocumentIngestionOutboxService(
            JdbcTemplate jdbcTemplate,
            @Value("${app.documents.outbox.batch-size:10}") int batchSize,
            @Value("${app.documents.outbox.max-attempts:8}") int maxAttempts,
            @Value("${app.documents.outbox.lease-seconds:60}") long leaseSeconds
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.leaseSeconds = leaseSeconds;
    }

    @Transactional
    public void enqueue(String documentId) {
        jdbcTemplate.update("""
                INSERT INTO document_ingestion_outbox
                    (id, document_id, status, attempts, available_at, created_at)
                VALUES (?, ?, 'PENDING', 0, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                """, UUID.randomUUID().toString(), documentId);
    }

    @Transactional
    public List<OutboxMessage> claimDueMessages() {
        List<OutboxMessage> messages = jdbcTemplate.query("""
                SELECT id, document_id, attempts
                FROM document_ingestion_outbox
                WHERE (status = 'PENDING' AND available_at <= CURRENT_TIMESTAMP(6))
                   OR (status = 'PROCESSING' AND lock_until < CURRENT_TIMESTAMP(6))
                ORDER BY available_at, created_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """, (rs, rowNum) -> new OutboxMessage(
                rs.getString("id"),
                rs.getString("document_id"),
                rs.getInt("attempts") + 1
        ), batchSize);
        for (OutboxMessage message : messages) {
            jdbcTemplate.update("""
                    UPDATE document_ingestion_outbox
                    SET status = 'PROCESSING', attempts = attempts + 1,
                        lock_until = TIMESTAMPADD(SECOND, ?, CURRENT_TIMESTAMP(6))
                    WHERE id = ?
                    """, leaseSeconds, message.id());
        }
        return messages;
    }

    @Transactional
    public void markPublished(String outboxId) {
        jdbcTemplate.update("""
                UPDATE document_ingestion_outbox
                SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP(6),
                    lock_until = NULL, last_error = NULL
                WHERE id = ? AND status = 'PROCESSING'
                """, outboxId);
    }

    @Transactional
    public void recordFailure(OutboxMessage message, Exception failure) {
        String safeMessage = failure.getClass().getSimpleName() + ": " + failure.getMessage();
        if (safeMessage.length() > 1000) {
            safeMessage = safeMessage.substring(0, 1000);
        }
        if (message.attempts() >= maxAttempts) {
            jdbcTemplate.update("""
                    UPDATE document_ingestion_outbox
                    SET status = 'DEAD', lock_until = NULL, last_error = ?
                    WHERE id = ? AND status = 'PROCESSING'
                    """, safeMessage, message.id());
            jdbcTemplate.update("""
                    UPDATE shared_documents
                    SET status = 'FAILED', failure_reason = 'Could not queue document for processing',
                        updated_at = CURRENT_TIMESTAMP(6)
                    WHERE id = ? AND status = 'QUEUED'
                    """, message.documentId());
            return;
        }
        long backoffSeconds = Math.min(300L, 1L << Math.min(message.attempts(), 8));
        jdbcTemplate.update("""
                UPDATE document_ingestion_outbox
                SET status = 'PENDING', available_at = TIMESTAMPADD(SECOND, ?, CURRENT_TIMESTAMP(6)),
                    lock_until = NULL, last_error = ?
                WHERE id = ? AND status = 'PROCESSING'
                """, backoffSeconds, safeMessage, message.id());
    }

    public record OutboxMessage(String id, String documentId, int attempts) {
    }
}
