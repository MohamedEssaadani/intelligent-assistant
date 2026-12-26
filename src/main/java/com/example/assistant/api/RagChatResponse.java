package com.example.assistant.api;

import com.example.assistant.service.SourceReference;

import java.util.List;

public record RagChatResponse(String answer, List<SourceReference> sources) {
}
