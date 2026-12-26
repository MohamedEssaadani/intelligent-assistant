package com.example.assistant.tool;

import java.util.List;

/** Explicit allowlist of the tool objects offered to the model. */
public record AssistantTools(List<Object> tools) {

    public AssistantTools {
        tools = List.copyOf(tools);
    }

    public Object[] asArray() {
        return tools.toArray();
    }
}
