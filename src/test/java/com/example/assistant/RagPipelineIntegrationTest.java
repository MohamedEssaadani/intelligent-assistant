package com.example.assistant;

import com.example.assistant.service.DocumentIngestionService;
import com.example.assistant.service.DocumentSearchService;
import com.example.assistant.service.IngestionResult;
import com.example.assistant.service.RagAnswer;
import com.example.assistant.service.RagChatService;
import com.example.assistant.service.SearchHit;
import com.example.assistant.service.SourceReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * End-to-end test of ingestion, replacement, search and RAG chat against a real
 * PostgreSQL/pgvector container. Embeddings and the chat model are deterministic
 * stand-ins, so the test needs Docker but not Ollama.
 */
@SpringBootTest(properties = "assistant.rag.similarity-threshold=0.1")
@Testcontainers(disabledWithoutDocker = true)
class RagPipelineIntegrationTest {
    private static final int DIMENSIONS = 768;
    static final String FAIL_MARKER = "FAIL_EMBEDDING";
    static final List<Prompt> PROMPTS = new CopyOnWriteArrayList<>();

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg18-bookworm").asCompatibleSubstituteFor("postgres"));

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    DocumentIngestionService ingestionService;
    @Autowired
    DocumentSearchService searchService;
    @Autowired
    RagChatService ragChatService;
    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanStore() {
        jdbcTemplate.execute("TRUNCATE TABLE vector_store");
        PROMPTS.clear();
    }

    @Test
    void ingestedDocumentIsFoundWithItsSourceMetadata() {
        IngestionResult result = ingestionService.ingest("policy-001", "Refund Policy",
                "Customers can request a refund within 30 days of purchase.");
        ingestionService.ingest("ship-001", "Shipping",
                "Orders leave our warehouse within two business days.");

        List<SearchHit> hits = searchService.search("What is the refund period?", 5);

        assertThat(result.chunks()).isEqualTo(1);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).externalId()).isEqualTo("policy-001");
        assertThat(hits.get(0).title()).isEqualTo("Refund Policy");
        assertThat(hits.get(0).content()).contains("refund within 30 days");
    }

    @Test
    void searchNeverReturnsMoreThanTopK() {
        for (int i = 0; i < 5; i++) {
            ingestionService.ingest("doc-" + i, "Refund note " + i, "Refund rules apply to purchase " + i + ".");
        }

        assertThat(searchService.search("refund", 2)).hasSize(2);
    }

    @Test
    void reIngestingTheSameDocumentReplacesItsChunks() {
        ingestionService.ingest("policy-001", "Refund Policy", "Refunds are possible within thirty days.");

        IngestionResult second = ingestionService.ingest("policy-001", "Refund Policy v2",
                "Warranty claims require the original invoice.");

        assertThat(countChunks("policy-001")).isEqualTo(second.chunks());
        assertThat(searchService.search("refunds possible thirty days", 5)).isEmpty();
        List<SearchHit> hits = searchService.search("warranty invoice", 5);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).title()).isEqualTo("Refund Policy v2");
    }

    @Test
    void failedReIngestionKeepsThePreviousVersionVisible() {
        ingestionService.ingest("policy-001", "Refund Policy", "Refunds are possible within thirty days.");

        assertThatThrownBy(() -> ingestionService.ingest("policy-001", "Refund Policy",
                "New text that cannot be embedded " + FAIL_MARKER))
                .isInstanceOf(RuntimeException.class);

        assertThat(countChunks("policy-001")).isEqualTo(1);
        List<SearchHit> hits = searchService.search("refunds possible thirty days", 5);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).content()).contains("thirty days");
    }

    @Test
    void ragChatSendsRetrievedContextToTheModelAndReturnsSources() {
        ingestionService.ingest("policy-001", "Refund Policy",
                "Customers can request a refund within 30 days of purchase.");
        ingestionService.ingest("ship-001", "Shipping",
                "Orders leave our warehouse within two business days.");

        RagAnswer answer = ragChatService.answer("What is the refund period?");

        assertThat(answer.answer()).isEqualTo("Scripted answer.");
        assertThat(answer.sources()).containsExactly(new SourceReference("policy-001", "Refund Policy"));
        assertThat(PROMPTS).hasSize(1);
        assertThat(PROMPTS.get(0).getUserMessage().getText())
                .contains("refund within 30 days")
                .doesNotContain("warehouse");
    }

    @Test
    void ragChatWithNothingRelevantReturnsNoSources() {
        ingestionService.ingest("ship-001", "Shipping", "Orders leave our warehouse within two business days.");

        RagAnswer answer = ragChatService.answer("Tell me about quantum entanglement");

        assertThat(answer.sources()).isEmpty();
        assertThat(PROMPTS.get(0).getUserMessage().getText()).contains("No relevant documents were found.");
    }

    private int countChunks(String externalId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM vector_store WHERE metadata->>'externalId' = ?", Integer.class, externalId);
        return count == null ? 0 : count;
    }

    @TestConfiguration
    static class StubModels {

        @Bean
        @Primary
        EmbeddingModel deterministicEmbeddingModel() {
            return new DeterministicEmbeddingModel();
        }

        @Bean
        @Primary
        ChatModel scriptedChatModel() {
            return (Prompt prompt) -> {
                PROMPTS.add(prompt);
                return new ChatResponse(List.of(new Generation(new AssistantMessage("Scripted answer."))));
            };
        }
    }

    /** Bag-of-words embedding: texts sharing words get a high cosine similarity. */
    static class DeterministicEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            List<String> inputs = request.getInstructions();
            for (int i = 0; i < inputs.size(); i++) {
                embeddings.add(new Embedding(embed(inputs.get(i)), i));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embed(document.getText());
        }

        @Override
        public float[] embed(String text) {
            if (text.contains(FAIL_MARKER)) {
                throw new IllegalStateException("embedding service unavailable");
            }
            float[] vector = new float[DIMENSIONS];
            for (String word : text.toLowerCase(Locale.ROOT).split("[^a-z]+")) {
                if (!word.isBlank()) {
                    vector[Math.floorMod(word.hashCode(), DIMENSIONS)] += 1f;
                }
            }
            double norm = 0;
            for (float value : vector) {
                norm += value * value;
            }
            if (norm == 0) {
                vector[0] = 1f;
                return vector;
            }
            float scale = (float) (1.0 / Math.sqrt(norm));
            for (int i = 0; i < vector.length; i++) {
                vector[i] *= scale;
            }
            return vector;
        }

        @Override
        public int dimensions() {
            return DIMENSIONS;
        }
    }
}
