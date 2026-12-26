package com.example.assistant.service;

import com.example.assistant.config.LlmPricingProperties;
import com.example.assistant.config.RagProperties;
import com.example.assistant.observability.LlmUsageAdvisor;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import com.example.assistant.domain.OrderLookup;
import com.example.assistant.domain.ShippingCostCalculator;
import com.example.assistant.tool.AssistantTools;
import com.example.assistant.tool.OrderStatusTool;
import com.example.assistant.tool.ShippingCostTool;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Tool wiring of the chat flow, with a scripted model that asks for a tool and then answers. */
class RagChatToolsTest {
    private final List<Prompt> prompts = new ArrayList<>();

    private RagChatService serviceWhereModelRequests(String toolName, String arguments) {
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);
                AssistantMessage reply = prompts.size() == 1
                        ? AssistantMessage.builder()
                                .toolCalls(List.of(new AssistantMessage.ToolCall("1", "function", toolName, arguments)))
                                .build()
                        : new AssistantMessage("Final answer.");
                return new ChatResponse(List.of(new Generation(reply)));
            }

            @Override
            public ChatOptions getOptions() {
                return ToolCallingChatOptions.builder().build();
            }

            @Override
            public ChatOptions getDefaultOptions() {
                return getOptions();
            }
        };
        DocumentSearchService searchService = mock(DocumentSearchService.class);
        when(searchService.search(anyString(), anyInt())).thenReturn(List.of());
        AssistantTools tools = new AssistantTools(List.of(new OrderStatusTool(new OrderLookup()),
                new ShippingCostTool(new ShippingCostCalculator(Map.of(), BigDecimal.TEN))));
        ChatClient client = ChatClient.builder(model)
                .defaultAdvisors(new LlmUsageAdvisor(new LlmPricingProperties(Map.of())))
                .build();
        return new RagChatService(searchService, client,
                new RagProperties(500, 0.5, 4, 20), tools);
    }

    @Test
    void offersOnlyTheAllowlistedToolsAndFeedsTheResultBack() {
        RagAnswer answer = serviceWhereModelRequests("getOrderStatus", "{\"orderId\":\"ORD-1001\"}")
                .answer("Where is order ORD-1001?");

        assertThat(answer.answer()).isEqualTo("Final answer.");
        ToolCallingChatOptions options = (ToolCallingChatOptions) prompts.get(0).getOptions();
        assertThat(options.getToolCallbacks())
                .extracting((ToolCallback callback) -> callback.getToolDefinition().name())
                .containsExactlyInAnyOrder("getOrderStatus", "calculateShippingCost");
        ToolResponseMessage toolResult = (ToolResponseMessage) prompts.get(1).getInstructions().getLast();
        assertThat(toolResult.getResponses().getFirst().responseData()).contains("SHIPPED", "2026-11-25");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void eachModelCallOfAToolExchangeIsLogged(CapturedOutput output) {
        serviceWhereModelRequests("getOrderStatus", "{\"orderId\":\"ORD-1001\"}").answer("Where is order ORD-1001?");

        assertThat(output.getOut().split("operation=llm_call", -1)).hasSize(3);
    }

    @Test
    void anUnregisteredToolCannotBeInvoked() {
        RagChatService service = serviceWhereModelRequests("deleteOrder", "{\"orderId\":\"ORD-1001\"}");

        assertThatThrownBy(() -> service.answer("Delete order ORD-1001"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("deleteOrder");
        assertThat(prompts).hasSize(1);
    }
}
