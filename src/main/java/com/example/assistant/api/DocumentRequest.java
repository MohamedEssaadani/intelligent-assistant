package com.example.assistant.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentRequest(
        @NotBlank(message = "externalId must not be blank")
        @Size(max = 128, message = "externalId must be at most 128 characters")
        String externalId,

        @NotBlank(message = "title must not be blank")
        @Size(max = 256, message = "title must be at most 256 characters")
        String title,

        @NotBlank(message = "content must not be blank")
        @Size(max = 100_000, message = "content must be at most 100000 characters")
        String content) {
}
