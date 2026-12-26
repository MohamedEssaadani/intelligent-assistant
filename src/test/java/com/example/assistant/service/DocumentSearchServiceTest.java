package com.example.assistant.service;

import com.example.assistant.config.RagProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DocumentSearchServiceTest {
    private final VectorStore vectorStore = mock(VectorStore.class);
    private final RagProperties properties = new RagProperties(500, 0.6, 4, 20);
    private final DocumentSearchService service = new DocumentSearchService(vectorStore, properties);

    @Test
    void passesTopKAndConfiguredThresholdToTheVectorStore() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        service.search("refund", 5);

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertThat(captor.getValue().getQuery()).isEqualTo("refund");
        assertThat(captor.getValue().getTopK()).isEqualTo(5);
        assertThat(captor.getValue().getSimilarityThreshold()).isEqualTo(0.6);
    }

    @Test
    void acceptsTheBoundaryValues() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        service.search("q", 1);
        service.search("q", 20);

        verify(vectorStore, org.mockito.Mockito.times(2)).similaritySearch(any(SearchRequest.class));
    }

    @Test
    void rejectsTopKOutsideTheBoundsAndBlankQueries() {
        assertThatThrownBy(() -> service.search("q", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search("q", 21)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(" ", 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(null, 5)).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void mapsChunksToHitsWithSourceMetadata() {
        Document chunk = Document.builder()
                .text("Customers can request a refund within 30 days.")
                .metadata(Map.of("externalId", "policy-001", "title", "Refund Policy"))
                .score(0.91)
                .build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(chunk));

        List<SearchHit> hits = service.search("refund", 5);

        assertThat(hits).containsExactly(new SearchHit(
                "policy-001", "Refund Policy", "Customers can request a refund within 30 days.", 0.91));
    }

    @Test
    void truncatesLongExcerpts() {
        SearchHit hit = new SearchHit("id", "title", "x".repeat(500), 0.9);

        assertThat(hit.excerpt()).hasSize(303).endsWith("...");
    }
}
