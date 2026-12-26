package com.example.assistant.service;

import com.example.assistant.config.RagProperties;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DocumentSearchService {
    private final VectorStore vectorStore;
    private final RagProperties properties;

    public DocumentSearchService(VectorStore vectorStore, RagProperties properties) {
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    /**
     * Semantic similarity search. The {@code topK} bound is enforced here, not only in the
     * controller, so every caller (search endpoint, RAG chat) is bounded.
     */
    public List<SearchHit> search(String query, int topK) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query must not be blank");
        }
        if (topK < 1 || topK > properties.maxTopK()) {
            throw new IllegalArgumentException("topK must be between 1 and " + properties.maxTopK());
        }

        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThreshold(properties.similarityThreshold())
                .build();

        return vectorStore.similaritySearch(request).stream()
                .map(DocumentSearchService::toHit)
                .toList();
    }

    private static SearchHit toHit(Document document) {
        return new SearchHit(
                String.valueOf(document.getMetadata().get(DocumentChunker.EXTERNAL_ID)),
                String.valueOf(document.getMetadata().get(DocumentChunker.TITLE)),
                document.getText(),
                document.getScore());
    }
}
