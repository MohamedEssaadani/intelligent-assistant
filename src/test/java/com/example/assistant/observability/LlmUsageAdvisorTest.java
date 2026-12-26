package com.example.assistant.observability;

import com.example.assistant.config.LlmPricingProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class LlmUsageAdvisorTest {
    private final LlmUsageAdvisor advisor = new LlmUsageAdvisor(new LlmPricingProperties(Map.of(
            "test-model", new LlmPricingProperties.Price(new BigDecimal("1.00"), new BigDecimal("5.00")))));

    @Test
    void logsTokensAndCostWithoutPromptOrAnswerText(CapturedOutput output) {
        ChatModel model = prompt -> new ChatResponse(
                List.of(new Generation(new AssistantMessage("secret answer"))),
                ChatResponseMetadata.builder().model("test-model").usage(new DefaultUsage(1000, 200)).build());

        ChatClient.builder(model).defaultAdvisors(advisor).build()
                .prompt().user("secret question").call().content();

        assertThat(output)
                .contains("model=test-model", "input_tokens=1000", "output_tokens=200", "cost_usd=0.00200000")
                .doesNotContain("secret answer", "secret question");
    }

    @Test
    void reportsUnknownCostForAModelWithoutAPrice() {
        assertThat(advisor.cost("other-model", 10, 10)).isEqualTo("unknown");
    }
}
