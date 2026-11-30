package com.akshat.ai.help_desk_bot.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "shared_document_questions")
@Getter
@Setter
@NoArgsConstructor
public class SharedDocumentQuestion {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "owner_subject", nullable = false)
    private String ownerSubject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer;

    @Column(name = "sources_json", nullable = false, columnDefinition = "TEXT")
    private String sourcesJson;

    @Column(name = "escalated_ticket_id")
    private Long escalatedTicketId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        createdAt = LocalDateTime.now();
    }
}
