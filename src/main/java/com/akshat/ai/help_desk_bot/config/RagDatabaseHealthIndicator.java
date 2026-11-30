package com.akshat.ai.help_desk_bot.config;

import com.akshat.ai.help_desk_bot.service.RagVectorStore;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

@Component("ragDatabase")
@ConditionalOnProperty(name = "app.rag.health.enabled", havingValue = "true", matchIfMissing = true)
public class RagDatabaseHealthIndicator implements HealthIndicator {

    private final RagVectorStore vectorStore;

    public RagDatabaseHealthIndicator(RagVectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public Health health() {
        try {
            vectorStore.checkConnection();
            return Health.up().build();
        } catch (DataAccessException failure) {
            return Health.down()
                    .withDetail("error", failure.getClass().getSimpleName())
                    .build();
        }
    }
}
