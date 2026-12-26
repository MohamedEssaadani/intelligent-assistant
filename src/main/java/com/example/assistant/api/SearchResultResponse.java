package com.example.assistant.api;

import com.example.assistant.service.SearchHit;
import com.fasterxml.jackson.annotation.JsonInclude;

/** {@code content} is only present when the caller asks for it, for example for evaluation. */
public record SearchResultResponse(String externalId, String title, String excerpt, Double score,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) String content) {

    static SearchResultResponse from(SearchHit hit, boolean fullContent) {
        return new SearchResultResponse(hit.externalId(), hit.title(), hit.excerpt(), hit.score(),
                fullContent ? hit.content() : null);
    }
}
