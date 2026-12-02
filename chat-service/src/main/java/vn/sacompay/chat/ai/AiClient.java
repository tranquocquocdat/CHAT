package vn.sacompay.chat.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.generated.model.MessageRequest;

import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.ErrorCode;
import vn.sacompay.chat.support.Json;

@Component
@Slf4j
public class AiClient {
    public record Answer(UnderstandResponse body, String error) {
        public boolean failed() {
            return error != null;
        }
    }

    private UnderstandModel model;
    private UnderstandRequestMapper requestMapper;

    @Autowired
    public AiClient(UnderstandModel model) {
        this.requestMapper = new UnderstandRequestMapper();
        this.model = model;
    }

    public AiClient(Json json, String url, String key, long timeout) {
        this(new UnderstandModel(json, url, key, timeout));
    }

    public AiClient(
            Json json, String url, String key, String provider, String model, long timeout) {
        this(new UnderstandModel(json, url, key, timeout, provider, model));
    }

    public Answer understand(String turn, MessageRequest input, TaskDraft draft) {
        var request = requestMapper.map(turn, input, draft);
        try {
            return new Answer(
                    model.call(new UnderstandModel.Request(request)).getResult().getOutput(), null);
        } catch (UnderstandModel.Failure e) {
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
