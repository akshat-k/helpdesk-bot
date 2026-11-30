package com.akshat.ai.help_desk_bot.repository;

import com.akshat.ai.help_desk_bot.entity.SharedDocument;
import com.akshat.ai.help_desk_bot.entity.SharedDocument.DocumentStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;

public interface SharedDocumentRepository extends JpaRepository<SharedDocument, String> {

    Page<SharedDocument> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<SharedDocument> findAllByStatusAndUpdatedAtBefore(DocumentStatus status, LocalDateTime updatedAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from SharedDocument d where d.id = :id and d.uploadedBy = :uploadedBy")
    Optional<SharedDocument> findByIdAndUploadedByForUpdate(
            @Param("id") String id,
            @Param("uploadedBy") String uploadedBy
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from SharedDocument d where d.id = :id")
    Optional<SharedDocument> findByIdForUpdate(@Param("id") String id);

    List<SharedDocument> findAllByStatusAndProcessingStartedAtBefore(
            DocumentStatus status,
            LocalDateTime processingStartedAt
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.status = :processing, d.processingStartedAt = :now,
                d.ingestionAttempts = d.ingestionAttempts + 1, d.failureReason = null,
                d.updatedAt = :now
            where d.id = :id and d.status = :queued
            """)
    int claimForProcessing(
            @Param("id") String id,
            @Param("queued") DocumentStatus queued,
            @Param("processing") DocumentStatus processing,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.status = :status, d.processingStartedAt = null, d.failureReason = null,
                d.updatedAt = :now
            where d.id = :id
            """)
    int markReady(
            @Param("id") String id,
            @Param("status") DocumentStatus status,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.status = :status, d.processingStartedAt = null, d.failureReason = :reason,
                d.updatedAt = :now
            where d.id = :id
            """)
    int markFailed(
            @Param("id") String id,
            @Param("status") DocumentStatus status,
            @Param("reason") String reason,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.status = :status, d.processingStartedAt = null, d.failureReason = :reason,
                d.updatedAt = :now
            where d.id = :id and d.status = :processing and d.processingStartedAt < :staleBefore
            """)
    int markFailedIfStale(
            @Param("id") String id,
            @Param("processing") DocumentStatus processing,
            @Param("status") DocumentStatus status,
            @Param("reason") String reason,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.status = :failed, d.failureReason = :reason, d.updatedAt = :now
            where d.id = :id and d.status = :uploading and d.updatedAt < :staleBefore
            """)
    int expireUpload(
            @Param("id") String id,
            @Param("uploading") DocumentStatus uploading,
            @Param("failed") DocumentStatus failed,
            @Param("reason") String reason,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.status = :queued, d.processingStartedAt = null, d.failureReason = null,
                d.updatedAt = :now
            where d.id = :id and d.status = :failed
            """)
    int requeueFailed(
            @Param("id") String id,
            @Param("failed") DocumentStatus failed,
            @Param("queued") DocumentStatus queued,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.status = :queued, d.processingStartedAt = null,
                d.failureReason = null, d.updatedAt = :now
            where d.id = :id and d.status = :processing and d.processingStartedAt < :staleBefore
            """)
    int requeueStaleProcessing(
            @Param("id") String id,
            @Param("processing") DocumentStatus processing,
            @Param("queued") DocumentStatus queued,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.updatedAt = :now
            where d.id = :id and d.status = :queued and d.updatedAt < :staleBefore
            """)
    int refreshStaleQueued(
            @Param("id") String id,
            @Param("queued") DocumentStatus queued,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("now") LocalDateTime now
    );

    @Modifying
    @Query("""
            update SharedDocument d
            set d.processingStartedAt = :now, d.updatedAt = :now
            where d.id = :id and d.status = :processing
            """)
    int touchProcessing(
            @Param("id") String id,
            @Param("processing") DocumentStatus processing,
            @Param("now") LocalDateTime now
    );
}
