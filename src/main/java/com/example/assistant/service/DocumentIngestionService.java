package com.example.assistant.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DocumentIngestionService {
    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final DocumentChunker chunker;
    private final VectorStore vectorStore;

    public DocumentIngestionService(DocumentChunker chunker, VectorStore vectorStore) {
        this.chunker = chunker;
        this.vectorStore = vectorStore;
    }

    /**
     * Stores a document, replacing any previous version with the same {@code externalId}.
     *
     * <p>Deleting the old chunks and inserting the new ones happen in one database
     * transaction. Embeddings are computed while inserting, so a failure (for example an
     * unreachable embedding model) rolls the deletion back and the previous version stays
     * visible.
     */
    @Transactional
    public IngestionResult ingest(String externalId, String title, String content) {
        requireText(externalId, "externalId");
        requireText(title, "title");
        requireText(content, "content");

        List<Document> chunks = chunker.chunk(externalId, title, content);
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException("content must contain indexable text");
        }

        vectorStore.delete(new FilterExpressionBuilder().eq(DocumentChunker.EXTERNAL_ID, externalId).build());
        vectorStore.add(chunks);

        log.info("Ingested document externalId={} chunks={}", externalId, chunks.size());
        return new IngestionResult(externalId, chunks.size());
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
