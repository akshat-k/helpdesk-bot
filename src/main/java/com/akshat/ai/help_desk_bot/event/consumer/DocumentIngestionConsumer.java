package com.akshat.ai.help_desk_bot.event.consumer;

import com.akshat.ai.help_desk_bot.event.DocumentIngestionEvent;
import com.akshat.ai.help_desk_bot.service.DocumentIngestionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class DocumentIngestionConsumer {

    private final ObjectMapper objectMapper;
    private final DocumentIngestionService ingestionService;

    public DocumentIngestionConsumer(ObjectMapper objectMapper, DocumentIngestionService ingestionService) {
        this.objectMapper = objectMapper;
        this.ingestionService = ingestionService;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.document-ingestion:shared-document-ingestion}",
            groupId = "${app.kafka.document-consumer-group:shared-document-ingestion-workers}",
            containerFactory = "documentKafkaListenerContainerFactory"
    )
    public void onDocumentUploaded(String payload) throws Exception {
        DocumentIngestionEvent event = objectMapper.readValue(payload, DocumentIngestionEvent.class);
        if (event.documentId() == null || event.documentId().isBlank()) {
            throw new IllegalArgumentException("Document ingestion event has no document id");
        }
        ingestionService.processAsync(event.documentId());
    }
}
