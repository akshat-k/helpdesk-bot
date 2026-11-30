package com.akshat.ai.help_desk_bot.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentChunkerTest {

    @Test
    void splitsTextIntoBoundedChunksWithConfiguredOverlap() {
        DocumentChunker chunker = new DocumentChunker(10, 2);

        List<String> chunks = chunker.split("a".repeat(25));

        assertEquals(List.of("a".repeat(10), "a".repeat(10), "a".repeat(9)), chunks);
        assertTrue(chunks.stream().allMatch(chunk -> chunk.length() <= 10));
        assertEquals(chunks.get(0).substring(8), chunks.get(1).substring(0, 2));
    }

    @Test
    void returnsNoChunksForEmptyText() {
        assertEquals(List.of(), new DocumentChunker(10, 2).split(" \n\t "));
    }

    @Test
    void rejectsInvalidChunkConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new DocumentChunker(10, 10));
    }
}
