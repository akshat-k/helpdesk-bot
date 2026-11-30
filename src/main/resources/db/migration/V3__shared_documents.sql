CREATE TABLE shared_documents (
    id VARCHAR(36) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    upload_id VARCHAR(1024) NOT NULL,
    size_bytes BIGINT NOT NULL,
    status ENUM('UPLOADING', 'QUEUED', 'PROCESSING', 'READY', 'FAILED') NOT NULL,
    uploaded_by VARCHAR(255) NOT NULL,
    failure_reason VARCHAR(1000),
    processing_started_at DATETIME(6),
    ingestion_attempts INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shared_documents_object_key (object_key),
    INDEX idx_shared_documents_status_updated (status, updated_at),
    INDEX idx_shared_documents_created_at (created_at)
);

CREATE TABLE document_ingestion_outbox (
    id VARCHAR(36) NOT NULL,
    document_id CHAR(36) NOT NULL,
    status ENUM('PENDING', 'PROCESSING', 'PUBLISHED', 'DEAD') NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    available_at DATETIME(6) NOT NULL,
    lock_until DATETIME(6),
    last_error VARCHAR(1000),
    created_at DATETIME(6) NOT NULL,
    published_at DATETIME(6),
    PRIMARY KEY (id),
    INDEX idx_document_ingestion_outbox_due (status, available_at, created_at),
    CONSTRAINT fk_document_ingestion_outbox_document
        FOREIGN KEY (document_id) REFERENCES shared_documents (id)
);

CREATE TABLE shared_document_questions (
    id VARCHAR(36) NOT NULL,
    owner_subject VARCHAR(255) NOT NULL,
    question TEXT NOT NULL,
    answer TEXT NOT NULL,
    sources_json TEXT NOT NULL,
    escalated_ticket_id BIGINT,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_shared_document_questions_owner_created (owner_subject, created_at),
    CONSTRAINT fk_shared_document_questions_ticket
        FOREIGN KEY (escalated_ticket_id) REFERENCES tickets (id)
);
