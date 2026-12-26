package com.example.assistant.service;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocumentIngestionServiceTest {
    private final DocumentChunker chunker = mock(DocumentChunker.class);
    private final VectorStore vectorStore = mock(VectorStore.class);
    private final DocumentIngestionService service = new DocumentIngestionService(chunker, vectorStore);

    @Test
    void replacesPreviousChunksThenStoresNewOnes() {
        List<Document> chunks = List.of(
                new Document("one", Map.of("externalId", "policy-001")),
                new Document("two", Map.of("externalId", "policy-001")));
        when(chunker.chunk("policy-001", "Refund Policy", "content")).thenReturn(chunks);

        IngestionResult result = service.ingest("policy-001", "Refund Policy", "content");

        assertThat(result).isEqualTo(new IngestionResult("policy-001", 2));
        InOrder order = inOrder(vectorStore);
        order.verify(vectorStore).delete(any(Filter.Expression.class));
        order.verify(vectorStore).add(chunks);
    }

    @Test
    void rejectsBlankFieldsWithoutTouchingTheStore() {
        assertThatThrownBy(() -> service.ingest(" ", "title", "content"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("externalId");
        assertThatThrownBy(() -> service.ingest("id", null, "content"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("title");
        assertThatThrownBy(() -> service.ingest("id", "title", ""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("content");

        verifyNoInteractions(vectorStore);
    }

    @Test
    void rejectsContentThatProducesNoChunksAndKeepsExistingData() {
        when(chunker.chunk("id", "title", "   ")).thenReturn(List.of());

        assertThatThrownBy(() -> service.ingest("id", "title", "   "))
                .isInstanceOf(IllegalArgumentException.class);

        verify(vectorStore, never()).delete(any(Filter.Expression.class));
        verify(vectorStore, never()).add(any());
    }
}
