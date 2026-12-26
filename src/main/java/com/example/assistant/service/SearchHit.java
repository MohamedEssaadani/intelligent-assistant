package com.example.assistant.service;

/**
 * One retrieved chunk together with the document it comes from.
 */
public record SearchHit(String externalId, String title, String content, Double score) {
    private static final int EXCERPT_LENGTH = 300;

    public String excerpt() {
        if (content == null || content.length() <= EXCERPT_LENGTH) {
            return content;
        }
        return content.substring(0, EXCERPT_LENGTH) + "...";
    }
}
