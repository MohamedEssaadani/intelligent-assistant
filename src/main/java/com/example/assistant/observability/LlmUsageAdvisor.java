package com.example.assistant.observability;

import com.example.assistant.config.LlmPricingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.core.Ordered;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.TimeUnit;

/**
 * Logs tokens, latency and estimated cost of model calls. Only numbers and the model id
 * are logged, never prompt or answer text.
 */
public class LlmUsageAdvisor implements CallAdvisor {
    private static final Logger log = LoggerFactory.getLogger(LlmUsageAdvisor.class);
    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    private final LlmPricingProperties properties;

    public LlmUsageAdvisor(LlmPricingProperties properties) {
        this.properties = properties;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        long start = System.nanoTime();
        ChatClientResponse response;
        try {
            response = chain.nextCall(request);
        } catch (RuntimeException e) {
            log.warn("operation=llm_call outcome=error latency_ms={}", elapsedMillis(start));
            throw e;
        }
        long latency = elapsedMillis(start);

        ChatResponse chatResponse = response.chatResponse();
        if (chatResponse != null) {
            String model = chatResponse.getMetadata().getModel();
            Usage usage = chatResponse.getMetadata().getUsage();
            int input = count(usage.getPromptTokens());
            int output = count(usage.getCompletionTokens());
            log.info("operation=llm_call outcome=ok model={} input_tokens={} output_tokens={} latency_ms={} cost_usd={}",
                    model, input, output, latency, cost(model, input, output));
        }
        return response;
    }

    /** Returns "unknown" when no price is configured for the model. */
    String cost(String model, int inputTokens, int outputTokens) {
        LlmPricingProperties.Price price = model == null ? null : properties.pricing().get(model);
        if (price == null) {
            return "unknown";
        }
        return price.inputPerMillion().multiply(BigDecimal.valueOf(inputTokens))
                .add(price.outputPerMillion().multiply(BigDecimal.valueOf(outputTokens)))
                .divide(MILLION, 8, RoundingMode.HALF_UP)
                .toPlainString();
    }

    private static int count(Integer tokens) {
        return tokens == null ? 0 : tokens;
    }

    private static long elapsedMillis(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    @Override
    public String getName() {
        return "llmUsage";
    }

    /** Close to the model, so each model call inside a tool loop is measured. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }
}
