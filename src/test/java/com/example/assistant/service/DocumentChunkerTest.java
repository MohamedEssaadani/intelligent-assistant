package com.example.assistant.service;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentChunkerTest {
    private final DocumentChunker chunker = new DocumentChunker(
            TokenTextSplitter.builder().withChunkSize(50).withMinChunkLengthToEmbed(1).build());

    @Test
    void shortDocumentBecomesOneChunkWithMetadata() {
        List<Document> chunks = chunker.chunk("policy-001", "Refund Policy",
                "Customers can request a refund within 30 days of purchase.");

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getText()).contains("refund within 30 days");
        assertThat(chunks.get(0).getMetadata())
                .containsEntry("externalId", "policy-001")
                .containsEntry("title", "Refund Policy")
                .containsEntry("chunkIndex", 0);
    }

    @Test
    void longDocumentIsSplitAndEveryChunkKeepsItsSource() {
        String sentence = "The warehouse ships every order within two business days after payment. ";
        String content = sentence.repeat(60);

        List<Document> chunks = chunker.chunk("ship-001", "Shipping", content);

        assertThat(chunks.size()).isGreaterThan(1);
        for (int index = 0; index < chunks.size(); index++) {
            assertThat(chunks.get(index).getMetadata())
                    .containsEntry("externalId", "ship-001")
                    .containsEntry("title", "Shipping")
                    .containsEntry("chunkIndex", index);
        }
    }

    @Test
    void whitespaceOnlyContentProducesNoChunks() {
        assertThat(chunker.chunk("blank-001", "Blank", "   \n  ")).isEmpty();
    }
}
