package com.akshat.ai.help_desk_bot.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedUploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class DocumentObjectStorage {

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final String bucket;
    private final long partSizeBytes;
    private final Duration urlTtl;

    public DocumentObjectStorage(
            S3Client s3Client,
            S3Presigner presigner,
            @Value("${app.documents.bucket}") String bucket,
            @Value("${app.documents.multipart-part-size-bytes:16777216}") long partSizeBytes,
            @Value("${app.documents.multipart-url-ttl-minutes:15}") long urlTtlMinutes
    ) {
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.bucket = bucket;
        this.partSizeBytes = partSizeBytes;
        this.urlTtl = Duration.ofMinutes(urlTtlMinutes);
        if (partSizeBytes < 5L * 1024 * 1024) {
            throw new IllegalArgumentException("Multipart part size must be at least 5 MiB");
        }
    }

    public String beginMultipartUpload(String documentId, String objectKey, String fileName) {
        return s3Client.createMultipartUpload(CreateMultipartUploadRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .contentType("application/pdf")
                        .metadata(java.util.Map.of("document-id", documentId, "file-name", fileName))
                        .build())
                .uploadId();
    }

    public PresignedPart presignPart(String objectKey, String uploadId, int partNumber) {
        UploadPartRequest uploadPartRequest = UploadPartRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .uploadId(uploadId)
                .partNumber(partNumber)
                .build();
        PresignedUploadPartRequest presigned = presigner.presignUploadPart(
                UploadPartPresignRequest.builder()
                        .signatureDuration(urlTtl)
                        .uploadPartRequest(uploadPartRequest)
                        .build()
        );
        return new PresignedPart(presigned.url().toString(), Instant.now().plus(urlTtl));
    }

    public void completeMultipartUpload(String objectKey, String uploadId, List<UploadedPart> parts) {
        List<CompletedPart> completedParts = parts.stream()
                .map(part -> CompletedPart.builder()
                        .partNumber(part.partNumber())
                        .eTag(part.eTag())
                        .build())
                .toList();
        try {
            s3Client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .uploadId(uploadId)
                    .multipartUpload(CompletedMultipartUpload.builder().parts(completedParts).build())
                    .build());
        } catch (S3Exception failure) {
            if (!objectExistsWithExpectedSize(objectKey, -1)) {
                throw failure;
            }
        }
    }

    public boolean objectExistsWithExpectedSize(String objectKey, long expectedSize) {
        try {
            long actualSize = s3Client.headObject(HeadObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .build())
                    .contentLength();
            return expectedSize < 0 || actualSize == expectedSize;
        } catch (S3Exception missingOrUnavailable) {
            String errorCode = missingOrUnavailable.awsErrorDetails() == null
                    ? null
                    : missingOrUnavailable.awsErrorDetails().errorCode();
            if (missingOrUnavailable.statusCode() == 404 || "NotFound".equals(errorCode)) {
                return false;
            }
            throw missingOrUnavailable;
        }
    }

    public boolean hasPdfHeader(String objectKey) throws IOException {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .range("bytes=0-1023")
                .build();
        try (ResponseInputStream<GetObjectResponse> input = s3Client.getObject(request)) {
            byte[] header = input.readNBytes(1024);
            return new String(header, java.nio.charset.StandardCharsets.ISO_8859_1).contains("%PDF-");
        }
    }

    public void downloadToFile(String objectKey, Path destination) {
        s3Client.getObject(GetObjectRequest.builder().bucket(bucket).key(objectKey).build(),
                ResponseTransformer.toFile(destination));
    }

    public void deleteObject(String objectKey) {
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(objectKey).build());
    }

    public void abortMultipartUpload(String objectKey, String uploadId) {
        try {
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .uploadId(uploadId)
                    .build());
        } catch (S3Exception failure) {
            if (failure.statusCode() != 404) {
                throw failure;
            }
        }
    }

    public long getPartSizeBytes() {
        return partSizeBytes;
    }

    public record PresignedPart(String url, Instant expiresAt) {
    }

    public record UploadedPart(int partNumber, String eTag) {
    }
}
