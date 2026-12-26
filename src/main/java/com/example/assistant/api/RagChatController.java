package com.example.assistant.api;

import com.example.assistant.service.RagAnswer;
import com.example.assistant.service.RagChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chat")
public class RagChatController {
    private final RagChatService ragChatService;

    public RagChatController(RagChatService ragChatService) {
        this.ragChatService = ragChatService;
    }

    @PostMapping
    public ResponseEntity<RagChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        RagAnswer result = ragChatService.answer(request.message());
        return ResponseEntity.ok(new RagChatResponse(result.answer(), result.sources()));
    }
}
