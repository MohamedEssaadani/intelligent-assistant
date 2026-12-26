package com.example.assistant.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Tunable RAG settings, bound from {@code assistant.rag.*}.
 *
 * @param chunkSizeTokens     target chunk size, in tokens, used when splitting documents
 * @param similarityThreshold minimum cosine similarity (0..1) for a chunk to be returned
 * @param defaultTopK         number of chunks retrieved to answer a chat question
 * @param maxTopK             upper bound accepted for the search {@code topK} parameter
 */
@Validated
@ConfigurationProperties(prefix = "assistant.rag")
public record RagProperties(
        @DefaultValue("500") @Min(50) int chunkSizeTokens,
        @DefaultValue("0.5") @DecimalMin("0.0") @DecimalMax("1.0") double similarityThreshold,
        @DefaultValue("4") @Min(1) int defaultTopK,
        @DefaultValue("20") @Min(1) int maxTopK) {
}
