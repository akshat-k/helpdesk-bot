package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.dto.CompleteDocumentUploadRequest;
import com.akshat.ai.help_desk_bot.dto.DocumentPartUrlResponse;
import com.akshat.ai.help_desk_bot.dto.DocumentUploadRequest;
import com.akshat.ai.help_desk_bot.dto.DocumentUploadResponse;
import com.akshat.ai.help_desk_bot.dto.SharedDocumentResponse;
import com.akshat.ai.help_desk_bot.dto.SharedDocumentsPageResponse;
import com.akshat.ai.help_desk_bot.entity.SharedDocument;
import com.akshat.ai.help_desk_bot.entity.SharedDocument.DocumentStatus;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentUploadService {

    private final SharedDocumentRepository documents;
    private final DocumentObjectStorage objectStorage;
    private final DocumentIngestionOutboxService outbox;
    private final long maxSizeBytes;

    public DocumentUploadService(
            SharedDocumentRepository documents,
            DocumentObjectStorage objectStorage,
            DocumentIngestionOutboxService outbox,
            @Value("${app.documents.max-size-bytes:2147483648}") long maxSizeBytes
    ) {
        this.documents = documents;
        this.objectStorage = objectStorage;
        this.outbox = outbox;
        this.maxSizeBytes = maxSizeBytes;
    }

    @Transactional
    public DocumentUploadResponse startUpload(DocumentUploadRequest request, String uploadedBy) {
        if (request.sizeBytes() <= 0 || request.sizeBytes() > maxSizeBytes) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "Document must be between 1 byte and " + maxSizeBytes + " bytes"
            );
        }
        String fileName = sanitizeFileName(request.fileName());
        String id = UUID.randomUUID().toString();
        String objectKey = "shared-documents/" + id + ".pdf";
        String uploadId = objectStorage.beginMultipartUpload(id, objectKey, fileName);

        SharedDocument document = new SharedDocument();
        document.setId(id);
        document.setFileName(fileName);
        document.setObjectKey(objectKey);
        document.setUploadId(uploadId);
        document.setSizeBytes(request.sizeBytes());
        document.setStatus(DocumentStatus.UPLOADING);
        document.setUploadedBy(uploadedBy);
        try {
            return DocumentUploadResponse.from(documents.save(document), Math.toIntExact(objectStorage.getPartSizeBytes()));
        } catch (RuntimeException failure) {
            try {
                objectStorage.abortMultipartUpload(objectKey, uploadId);
            } catch (RuntimeException abortFailure) {
                failure.addSuppressed(abortFailure);
            }
            throw failure;
        }
    }

    public DocumentPartUrlResponse createPartUrl(
            String documentId,
            int partNumber,
            String currentUser
    ) {
        SharedDocument document = requireUploader(documentId, currentUser);
        if (document.getStatus() != DocumentStatus.UPLOADING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Document upload is not active");
        }
        int partCount = expectedPartCount(document);
        if (partNumber < 1 || partNumber > partCount) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid multipart upload part number");
        }
        DocumentObjectStorage.PresignedPart part =
                objectStorage.presignPart(document.getObjectKey(), document.getUploadId(), partNumber);
        return new DocumentPartUrlResponse(documentId, partNumber, "PUT", part.url(), part.expiresAt());
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public SharedDocumentResponse completeUpload(
            String documentId,
            CompleteDocumentUploadRequest request,
            String currentUser
    ) throws IOException {
        SharedDocument document = documents.findByIdAndUploadedByForUpdate(documentId, currentUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document upload not found"));
        if (document.getStatus() != DocumentStatus.UPLOADING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Document upload is not active");
        }
        List<DocumentObjectStorage.UploadedPart> parts = validateParts(document, request.parts());
        objectStorage.completeMultipartUpload(document.getObjectKey(), document.getUploadId(), parts);
        if (!objectStorage.objectExistsWithExpectedSize(document.getObjectKey(), document.getSizeBytes())) {
            objectStorage.deleteObject(document.getObjectKey());
            markFailed(document, "Uploaded file size does not match the declared size");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded file size does not match");
        }
        if (!objectStorage.hasPdfHeader(document.getObjectKey())) {
            objectStorage.deleteObject(document.getObjectKey());
            markFailed(document, "File is not a valid PDF");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PDF documents are supported");
        }

        document.setStatus(DocumentStatus.QUEUED);
        document.setFailureReason(null);
        documents.save(document);
        outbox.enqueue(documentId);
        return SharedDocumentResponse.from(document);
    }

    @Transactional(readOnly = true)
    public SharedDocumentsPageResponse listDocuments(int page, int size) {
        return SharedDocumentsPageResponse.from(documents.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size))
                .map(SharedDocumentResponse::from));
    }

    @Transactional(readOnly = true)
    public SharedDocumentResponse getDocument(String documentId) {
        return SharedDocumentResponse.from(documents.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")));
    }

    private SharedDocument requireUploader(String documentId, String currentUser) {
        SharedDocument document = documents.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        if (!document.getUploadedBy().equals(currentUser)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document upload not found");
        }
        return document;
    }

    private List<DocumentObjectStorage.UploadedPart> validateParts(
            SharedDocument document,
            List<CompleteDocumentUploadRequest.Part> submittedParts
    ) {
        int expectedCount = expectedPartCount(document);
        if (submittedParts.size() != expectedCount) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every upload part must be provided");
        }
        Set<Integer> seen = new HashSet<>();
        List<DocumentObjectStorage.UploadedPart> parts = new ArrayList<>(expectedCount);
        for (CompleteDocumentUploadRequest.Part part : submittedParts) {
            if (part.partNumber() < 1 || part.partNumber() > expectedCount
                    || part.eTag().isBlank() || !seen.add(part.partNumber())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid multipart upload part list");
            }
            parts.add(new DocumentObjectStorage.UploadedPart(part.partNumber(), part.eTag()));
        }
        parts.sort(java.util.Comparator.comparingInt(DocumentObjectStorage.UploadedPart::partNumber));
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).partNumber() != i + 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Multipart upload parts must be contiguous");
            }
        }
        return parts;
    }

    private int expectedPartCount(SharedDocument document) {
        return Math.toIntExact((document.getSizeBytes() + objectStorage.getPartSizeBytes() - 1)
                / objectStorage.getPartSizeBytes());
    }

    private String sanitizeFileName(String input) {
        String filename = input.replace('\\', '/');
        filename = filename.substring(filename.lastIndexOf('/') + 1).trim();
        if (filename.length() > 255 || filename.chars().anyMatch(Character::isISOControl)
                || !filename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid PDF filename is required");
        }
        return filename;
    }

    private void markFailed(SharedDocument document, String reason) {
        document.setStatus(DocumentStatus.FAILED);
        document.setFailureReason(reason);
        documents.save(document);
    }
}
