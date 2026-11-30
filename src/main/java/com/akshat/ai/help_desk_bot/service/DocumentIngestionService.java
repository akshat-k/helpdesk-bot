package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.entity.SharedDocument;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);
    private final SharedDocumentRepository documents;
    private final SharedDocumentStatusService statusService;
    private final DocumentObjectStorage objectStorage;
    private final DocumentChunker chunker;
    private final RagVectorStore vectorStore;
    private final EmbeddingModel embeddingModel;
    private final Path tempDirectory;
    private final int embeddingBatchSize;
    private final int tempSpaceMultiplier;

    public DocumentIngestionService(
            SharedDocumentRepository documents,
            SharedDocumentStatusService statusService,
            DocumentObjectStorage objectStorage,
            DocumentChunker chunker,
            RagVectorStore vectorStore,
            EmbeddingModel embeddingModel,
            @Value("${java.io.tmpdir}") String tempDirectory,
            @Value("${app.rag.embedding-batch-size:32}") int embeddingBatchSize,
            @Value("${app.documents.temp-space-multiplier:2}") int tempSpaceMultiplier
    ) {
        this.documents = documents;
        this.statusService = statusService;
        this.objectStorage = objectStorage;
        this.chunker = chunker;
        this.vectorStore = vectorStore;
        this.embeddingModel = embeddingModel;
        this.tempDirectory = Path.of(tempDirectory);
        if (embeddingBatchSize < 1 || tempSpaceMultiplier < 1) {
            throw new IllegalArgumentException("Document ingestion batch and disk-space settings must be positive");
        }
        this.embeddingBatchSize = embeddingBatchSize;
        this.tempSpaceMultiplier = tempSpaceMultiplier;
    }

    @Async("documentIngestionExecutor")
    public CompletableFuture<Void> processAsync(String documentId) {
        if (!statusService.claimForProcessing(documentId)) {
            return CompletableFuture.completedFuture(null);
        }

        Path sourceFile = null;
        try {
            SharedDocument document = documents.findById(documentId)
                    .orElseThrow(() -> new IllegalStateException("Queued document record no longer exists"));
            Files.createDirectories(tempDirectory);
            FileStore fileStore = Files.getFileStore(tempDirectory);
            long requiredSpace = Math.multiplyExact(document.getSizeBytes(), tempSpaceMultiplier);
            if (fileStore.getUsableSpace() < requiredSpace) {
                throw new IOException("Insufficient temporary disk space to process this document");
            }
            sourceFile = Files.createTempFile(tempDirectory, "shared-pdf-", ".pdf");
            objectStorage.downloadToFile(document.getObjectKey(), sourceFile);
            vectorStore.deleteDocument(documentId);

            long chunkCount;
            try (PDDocument pdf = Loader.loadPDF(sourceFile.toFile(), IOUtils.createTempFileOnlyStreamCache())) {
                if (pdf.isEncrypted()) {
                    throw new IllegalArgumentException("Password-protected PDFs are not supported");
                }
                chunkCount = indexPdf(documentId, pdf);
            }
            if (chunkCount == 0) {
                throw new IllegalArgumentException(
                        "PDF contains no extractable text; scanned PDFs require OCR before they can be searched"
                );
            }
            vectorStore.markDocumentIndexed(documentId);
            statusService.markReady(documentId);
            log.info("Indexed shared document id={} chunks={}", documentId, chunkCount);
        } catch (Exception failure) {
            try {
                vectorStore.deleteDocument(documentId);
            } catch (Exception cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            String reason = failure instanceof IllegalArgumentException || failure instanceof InvalidPasswordException
                    ? failure.getMessage()
                    : "Document processing failed; an operator can retry ingestion";
            try {
                statusService.markFailed(documentId, reason);
            } catch (Exception statusFailure) {
                failure.addSuppressed(statusFailure);
            }
            log.error("Shared document ingestion failed id={} reason={}", documentId, reason, failure);
        } finally {
            if (sourceFile != null) {
                try {
                    Files.deleteIfExists(sourceFile);
                } catch (IOException cleanupFailure) {
                    log.warn("Could not remove temporary PDF file for document id={}", documentId, cleanupFailure);
                }
            }
        }
        return CompletableFuture.completedFuture(null);
    }

    private long indexPdf(String documentId, PDDocument pdf) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        long totalChunks = 0;
        List<RagVectorStore.ChunkEmbedding> pending = new ArrayList<>(embeddingBatchSize);
        for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
            statusService.touchProcessing(documentId);
            stripper.setStartPage(page);
            stripper.setEndPage(page);
            List<String> pageChunks = chunker.split(stripper.getText(pdf));
            for (int index = 0; index < pageChunks.size(); index++) {
                pending.add(new RagVectorStore.ChunkEmbedding(page, index, pageChunks.get(index), null));
                if (pending.size() == embeddingBatchSize) {
                    totalChunks += embedAndStore(documentId, pending);
                    pending.clear();
                }
            }
        }
        if (!pending.isEmpty()) {
            totalChunks += embedAndStore(documentId, pending);
        }
        return totalChunks;
    }

    private int embedAndStore(String documentId, List<RagVectorStore.ChunkEmbedding> chunks) {
        List<String> content = chunks.stream().map(RagVectorStore.ChunkEmbedding::content).toList();
        List<float[]> embeddings = embeddingModel.embed(content);
        if (embeddings.size() != chunks.size()) {
            throw new IllegalStateException("Embedding provider returned an incomplete batch");
        }
        List<RagVectorStore.ChunkEmbedding> embeddedChunks = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            RagVectorStore.ChunkEmbedding chunk = chunks.get(i);
            embeddedChunks.add(new RagVectorStore.ChunkEmbedding(
                    chunk.pageNumber(),
                    chunk.chunkIndex(),
                    chunk.content(),
                    embeddings.get(i)
            ));
        }
        vectorStore.insertBatch(documentId, embeddedChunks);
        return embeddedChunks.size();
    }

}
