package com.akshat.ai.help_desk_bot.event.producer;

import com.akshat.ai.help_desk_bot.event.DocumentIngestionEvent;
import com.akshat.ai.help_desk_bot.service.DocumentIngestionOutboxService;
import com.akshat.ai.help_desk_bot.service.DocumentIngestionOutboxService.OutboxMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class DocumentIngestionOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionOutboxPublisher.class);

    private final DocumentIngestionOutboxService outbox;
    private final ObjectMapper objectMapper;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;
    private final long sendTimeoutMillis;

    public DocumentIngestionOutboxPublisher(
            DocumentIngestionOutboxService outbox,
            ObjectMapper objectMapper,
            @org.springframework.beans.factory.annotation.Qualifier("documentKafkaTemplate")
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${app.kafka.topics.document-ingestion:shared-document-ingestion}") String topic,
            @Value("${app.documents.outbox.send-timeout-ms:10000}") long sendTimeoutMillis
    ) {
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.sendTimeoutMillis = sendTimeoutMillis;
    }

    @Scheduled(
            fixedDelayString = "${app.documents.outbox.poll-interval-ms:1000}",
            initialDelayString = "${app.documents.outbox.initial-delay-ms:1000}"
    )
    public void publishDueEvents() {
        List<OutboxMessage> messages = outbox.claimDueMessages();
        for (OutboxMessage message : messages) {
            try {
                String payload = objectMapper.writeValueAsString(
                        new DocumentIngestionEvent(message.id(), message.documentId())
                );
                SendResult<String, String> result = kafkaTemplate.send(topic, message.documentId(), payload)
                        .get(sendTimeoutMillis, TimeUnit.MILLISECONDS);
                outbox.markPublished(message.id());
                log.info("Published document ingestion event id={} documentId={} partition={} offset={}",
                        message.id(),
                        message.documentId(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } catch (Exception failure) {
                outbox.recordFailure(message, failure);
                log.error("Could not publish document ingestion event id={} documentId={}",
                        message.id(), message.documentId(), failure);
            }
        }
    }
}
