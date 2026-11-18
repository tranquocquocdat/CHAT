package vn.sacompay.chat.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.Map;
import lombok.Builder;

/** Documented AI diagnostic metadata; dictionary keys are owned by the AI service. */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiResponseMeta(
        String prompt_version,
        Map<String, String> prompts,
        Map<String, String> models,
        Map<String, Long> latency_ms,
        Tokens tokens,
        BigDecimal cost_usd) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tokens(Long input, Long output) {}
}
