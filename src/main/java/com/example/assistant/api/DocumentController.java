package com.example.assistant.api;

import com.example.assistant.config.RagProperties;
import com.example.assistant.service.DocumentIngestionService;
import com.example.assistant.service.DocumentSearchService;
import com.example.assistant.service.IngestionResult;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {
    private final DocumentIngestionService ingestionService;
    private final DocumentSearchService searchService;
    private final RagProperties properties;

    public DocumentController(DocumentIngestionService ingestionService,
                              DocumentSearchService searchService,
                              RagProperties properties) {
        this.ingestionService = ingestionService;
        this.searchService = searchService;
        this.properties = properties;
    }

    @PostMapping
    public ResponseEntity<DocumentResponse> ingest(@Valid @RequestBody DocumentRequest request) {
        IngestionResult result = ingestionService.ingest(request.externalId(), request.title(), request.content());
        return ResponseEntity.ok(new DocumentResponse(result.externalId(), result.chunks()));
    }

    @GetMapping("/search")
    public List<SearchResultResponse> search(@RequestParam String query,
                                             @RequestParam(required = false) Integer topK,
                                             @RequestParam(defaultValue = "false") boolean fullContent) {
        int effectiveTopK = topK != null ? topK : properties.defaultTopK();
        return searchService.search(query, effectiveTopK).stream()
                .map(hit -> SearchResultResponse.from(hit, fullContent))
                .toList();
    }
}
