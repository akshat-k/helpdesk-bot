package com.akshat.ai.help_desk_bot.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;

import java.util.List;
import java.util.UUID;

@Repository
public class RagVectorStore {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final int dimensions;
    private final HikariDataSource dataSource;

    public RagVectorStore(
            @Value("${app.rag.db.url}") String url,
            @Value("${app.rag.db.username}") String username,
            @Value("${app.rag.db.password}") String password,
            @Value("${app.rag.embedding-dimensions:768}") int dimensions,
            @Value("${app.rag.db.pool-max-size:5}") int poolSize
    ) {
        this.dataSource = createDataSource(url, username, password, poolSize);
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        this.transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        this.dimensions = dimensions;
    }

    private static HikariDataSource createDataSource(String url, String username, String password, int poolSize) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setJdbcUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        dataSource.setMaximumPoolSize(poolSize);
        dataSource.setMinimumIdle(1);
        dataSource.setPoolName("rag-postgres");
        return dataSource;
    }

    @PreDestroy
    void closeDataSource() {
        dataSource.close();
    }

    public void deleteDocument(String documentId) {
        jdbcTemplate.update("DELETE FROM document_chunks WHERE document_id = ?", UUID.fromString(documentId));
    }

    public void insertBatch(String documentId, List<ChunkEmbedding> chunks) {
        jdbcTemplate.batchUpdate("""
                INSERT INTO document_chunks
                    (id, document_id, page_number, chunk_index, content, embedding, indexed)
                VALUES (?, ?, ?, ?, ?, ?::vector, FALSE)
                ON CONFLICT (document_id, page_number, chunk_index)
                DO UPDATE SET content = EXCLUDED.content, embedding = EXCLUDED.embedding, indexed = FALSE
                """, chunks, chunks.size(), (statement, chunk) -> {
            float[] embedding = chunk.embedding();
            if (embedding.length != dimensions) {
                throw new IllegalStateException("Embedding model returned " + embedding.length
                        + " dimensions; configured for " + dimensions);
            }
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, UUID.fromString(documentId));
            statement.setInt(3, chunk.pageNumber());
            statement.setInt(4, chunk.chunkIndex());
            statement.setString(5, chunk.content());
            statement.setString(6, toVectorLiteral(embedding));
        });
    }

    public void markDocumentIndexed(String documentId) {
        transactionTemplate.executeWithoutResult(status -> jdbcTemplate.update(
                "UPDATE document_chunks SET indexed = TRUE WHERE document_id = ?",
                UUID.fromString(documentId)
        ));
    }

    public List<SearchResult> search(float[] queryEmbedding, int topK) {
        if (queryEmbedding.length != dimensions) {
            throw new IllegalStateException("Embedding model returned " + queryEmbedding.length
                    + " dimensions; configured for " + dimensions);
        }
        return jdbcTemplate.query("""
                SELECT document_id::text, page_number, content
                FROM document_chunks
                WHERE indexed = TRUE
                ORDER BY embedding <=> ?::vector
                LIMIT ?
                """, (rs, rowNum) -> new SearchResult(
                rs.getString("document_id"),
                rs.getInt("page_number"),
                rs.getString("content")
        ), toVectorLiteral(queryEmbedding), topK);
    }

    public void checkConnection() {
        jdbcTemplate.queryForObject("SELECT 1", Integer.class);
    }

    private static String toVectorLiteral(float[] vector) {
        StringBuilder value = new StringBuilder(vector.length * 12).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                value.append(',');
            }
            value.append(Float.toString(vector[i]));
        }
        return value.append(']').toString();
    }

    public record ChunkEmbedding(int pageNumber, int chunkIndex, String content, float[] embedding) {
    }

    public record SearchResult(String documentId, int pageNumber, String content) {
    }
}
