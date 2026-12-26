package com.example.assistant.service;

import java.util.List;

public record RagAnswer(String answer, List<SourceReference> sources) {
}
