package com.example.assistant.service;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits a document into token-bounded chunks and tags every chunk with the
 * metadata needed to trace it back to its source document.
 */
@Component
public class DocumentChunker {
    static final String EXTERNAL_ID = "externalId";
    static final String TITLE = "title";
    static final String CHUNK_INDEX = "chunkIndex";

    private final TokenTextSplitter splitter;

    public DocumentChunker(TokenTextSplitter splitter) {
        this.splitter = splitter;
    }

    public List<Document> chunk(String externalId, String title, String content) {
        Document source = new Document(content, Map.of(EXTERNAL_ID, externalId, TITLE, title));
        List<Document> pieces = splitter.split(source);

        List<Document> chunks = new ArrayList<>(pieces.size());
        for (int index = 0; index < pieces.size(); index++) {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put(EXTERNAL_ID, externalId);
            metadata.put(TITLE, title);
            metadata.put(CHUNK_INDEX, index);
            chunks.add(new Document(pieces.get(index).getText(), metadata));
        }
        return chunks;
    }
}
