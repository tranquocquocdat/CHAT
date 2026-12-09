package io.marketplace.services.chat.client.ai;

import io.marketplace.services.chat.client.ai.mapper.UnderstandRequestMapper;
import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AiClient {
    public record Answer(UnderstandResponse body, String error) {
        public boolean failed() {
            return error != null;
        }
    }

    private final AiHttpClient aiHttpClient;
    private final UnderstandRequestMapper requestMapper;

    public AiClient(Json json, String url, String key, long timeout) {
        this(new AiHttpClient(json, url, key, timeout), new UnderstandRequestMapper());
    }

    public Answer understand(String turn, MessageRequest input, TaskDraft draft) {
        return understand(turn, input, draft, List.of());
    }

    public Answer understand(
            String turn, MessageRequest input, TaskDraft draft, List<ChatMessage> history) {
        UnderstandRequest request = requestMapper.map(turn, input, draft, history);
        try {
            return new Answer(aiHttpClient.understand(request), null);
        } catch (AiHttpClient.Failure e) {
            log.warn("AI understand failed: request_id={}, code={}", request.requestId(), e.code);
            return new Answer(null, e.code);
        } catch (Exception e) {
            log.warn(
                    "AI understand failed: request_id={}, code={}",
                    request.requestId(),
                    ErrorCode.AI_UNAVAILABLE);
            return new Answer(null, ErrorCode.AI_UNAVAILABLE);
        }
    }
}
