package com.example.assistant.api;

import com.example.assistant.config.RagProperties;
import com.example.assistant.service.DocumentIngestionService;
import com.example.assistant.service.DocumentSearchService;
import com.example.assistant.service.IngestionResult;
import com.example.assistant.service.RagAnswer;
import com.example.assistant.service.RagChatService;
import com.example.assistant.service.SearchHit;
import com.example.assistant.service.SourceReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({DocumentController.class, RagChatController.class})
@EnableConfigurationProperties(RagProperties.class)
class RagApiControllersTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocumentIngestionService ingestionService;

    @MockitoBean
    private DocumentSearchService searchService;

    @MockitoBean
    private RagChatService ragChatService;

    @Test
    void ingestReturnsIdentifierAndChunkCount() throws Exception {
        when(ingestionService.ingest("policy-001", "Refund Policy", "Refunds within 30 days."))
                .thenReturn(new IngestionResult("policy-001", 1));

        mockMvc.perform(post("/api/v1/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalId\":\"policy-001\",\"title\":\"Refund Policy\","
                                + "\"content\":\"Refunds within 30 days.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.externalId").value("policy-001"))
                .andExpect(jsonPath("$.chunks").value(1));
    }

    @Test
    void ingestRejectsMissingAndBlankFields() throws Exception {
        mockMvc.perform(post("/api/v1/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Refund Policy\",\"content\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2));

        verifyNoInteractions(ingestionService);
    }

    @Test
    void ingestRejectsUnreadableJson() throws Exception {
        mockMvc.perform(post("/api/v1/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void searchReturnsFullContentOnlyWhenAskedFor() throws Exception {
        String longText = "a".repeat(400);
        when(searchService.search("long", 4)).thenReturn(List.of(new SearchHit("doc-1", "Long", longText, 0.9)));

        mockMvc.perform(get("/api/v1/documents/search").param("query", "long"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").doesNotExist());

        mockMvc.perform(get("/api/v1/documents/search").param("query", "long").param("fullContent", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value(longText));
    }

    @Test
    void searchReturnsExcerptsAndSources() throws Exception {
        when(searchService.search("refund", 5)).thenReturn(List.of(
                new SearchHit("policy-001", "Refund Policy", "Refunds within 30 days.", 0.91)));

        mockMvc.perform(get("/api/v1/documents/search").param("query", "refund").param("topK", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].externalId").value("policy-001"))
                .andExpect(jsonPath("$[0].title").value("Refund Policy"))
                .andExpect(jsonPath("$[0].excerpt").value("Refunds within 30 days."));
    }

    @Test
    void searchUsesTheDefaultTopKWhenOmitted() throws Exception {
        when(searchService.search("refund", 4)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/documents/search").param("query", "refund"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void searchMapsInvalidTopKToBadRequest() throws Exception {
        when(searchService.search(anyString(), anyInt()))
                .thenThrow(new IllegalArgumentException("topK must be between 1 and 20"));

        mockMvc.perform(get("/api/v1/documents/search").param("query", "refund").param("topK", "99"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("topK must be between 1 and 20"));
    }

    @Test
    void searchRejectsNonNumericTopK() throws Exception {
        mockMvc.perform(get("/api/v1/documents/search").param("query", "refund").param("topK", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void chatReturnsAnswerWithSources() throws Exception {
        when(ragChatService.answer("What is the refund period?")).thenReturn(new RagAnswer(
                "Customers can request a refund within 30 days.",
                List.of(new SourceReference("policy-001", "Refund Policy"))));

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"What is the refund period?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Customers can request a refund within 30 days."))
                .andExpect(jsonPath("$.sources[0].externalId").value("policy-001"))
                .andExpect(jsonPath("$.sources[0].title").value("Refund Policy"));
    }

    @Test
    void chatRejectsBlankMessage() throws Exception {
        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void databaseFailureIsReportedAsServiceUnavailableWithoutDetails() throws Exception {
        when(ragChatService.answer(anyString()))
                .thenThrow(new DataAccessResourceFailureException("jdbc:postgresql://secret-host:5432 refused"));

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("secret-host"))));
    }

    @Test
    void modelServiceFailureIsReportedAsServiceUnavailableWithoutDetails() throws Exception {
        when(ragChatService.answer(anyString()))
                .thenThrow(new ResourceAccessException("I/O error on POST http://internal-ollama:11434"));

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("internal-ollama"))));
    }

    @Test
    void unexpectedFailureIsReportedAsInternalErrorWithoutDetails() throws Exception {
        when(ragChatService.answer(anyString())).thenThrow(new IllegalStateException("boom with internals"));

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("internals"))));
    }
}
