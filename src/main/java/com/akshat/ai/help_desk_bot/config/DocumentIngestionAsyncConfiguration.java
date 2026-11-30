package com.akshat.ai.help_desk_bot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class DocumentIngestionAsyncConfiguration {

    @Bean("documentIngestionExecutor")
    Executor documentIngestionExecutor(
            @Value("${DOCUMENT_INGESTION_WORKERS:1}") int workers,
            @Value("${DOCUMENT_INGESTION_QUEUE_CAPACITY:100}") int queueCapacity
    ) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(workers);
        executor.setMaxPoolSize(workers);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("document-ingestion-");
        executor.initialize();
        return executor;
    }
}
