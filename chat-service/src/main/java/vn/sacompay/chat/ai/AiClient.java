package vn.sacompay.chat.ai;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.support.DraftStatus;
import vn.sacompay.chat.support.Json;

import java.net.http.*;
import java.util.*;

@Component
@Slf4j
public class AiClient {
    public record Answer(UnderstandResponse body, String error) {
        public boolean failed() {
            return error != null;
        }
    }

    private final UnderstandModel model;
    private final Json json;
    private final Fixtures fixtures;

    @org.springframework.beans.factory.annotation.Autowired
    public AiClient(Json json, Fixtures fixtures, UnderstandModel model) {
        this.json = json;
        this.fixtures = fixtures;
        this.model = model;
    }

    /** Retains the existing contract-client constructor for callers and HTTP tests. */
    public AiClient(Json json, Fixtures fixtures, String url, String key, long timeout) {
        this(json, fixtures, url, key, "contract", "qwen2.5:7b", timeout);
    }

    public AiClient(
            Json json,
            Fixtures fixtures,
            @Value("${chat.ai-url}") String url,
            @Value("${chat.ai-key}") String key,
            @Value("${chat.ai-provider:contract}") String provider,
            @Value("${chat.ai-model:qwen2.5:1.5b}") String model,
            @Value("${chat.ai-timeout-ms}") long timeout) {
        this(json, fixtures, new UnderstandModel(json, url, key, timeout, provider, model));
    }

    public Answer understand(
            String turn,
            Map<String, Object> input,
            Map<String, Object> draft,
            VietQrDecoder.Decoded qr) {
        String requestId = Json.id();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("schema_version", 1);
        body.put("request_id", requestId);
        body.put("turn_id", turn);
        body.put("language", input.getOrDefault("language", "vi"));
        body.put("intents_enabled", List.of("transfer.domestic", "mobile.topup", "unknown"));
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("text", Objects.toString(input.get("text"), ""));
        message.put("image", null);
        if (input.get("image") != null) {
            Map<String, Object> image = new LinkedHashMap<>(Json.map(input.get("image")));
            image.put("image_id", Json.id());
            List<Object> codes = new ArrayList<>();
            if (qr != null) {
                Map<String, Object> parsed = new LinkedHashMap<>();
                parsed.put("bank_bin", qr.bank());
                parsed.put("bank_name", fixtures.bankName(qr.bank()));
                parsed.put("account_no", qr.account());
                if (qr.amount() != null) parsed.put("amount", qr.amount());
                if (qr.reference() != null) parsed.put("reference", qr.reference());
                codes.add(
                        Map.of(
                                "kind",
                                "VIETQR_TRANSFER",
                                "crc_valid",
                                true,
                                "index",
                                1,
                                "static",
                                !qr.dynamic(),
                                "account_type",
                                "account",
                                "parsed",
                                parsed));
            }
            image.put("qr", codes);
            message.put("image", image);
        }
        body.put("message", message);
        body.put("task_state", null);
        body.put("history", Map.of("summary", "", "turns", List.of()));
        if (draft != null) {
            String phase =
                    DraftStatus.PENDING_CONFIRM.name().equals(draft.get("status"))
                            ? "NEED_CONFIRMATION"
                            : draft.get("_options") instanceof List<?> l && !l.isEmpty()
                                    ? "NEED_BENEFICIARY"
                                    : "NEED_INFORMATION";
            Map<String, Object> task = new LinkedHashMap<>();
            task.put("task_type", draft.getOrDefault("_task_type", "transfer.domestic"));
            task.put("draft_version", draft.get("version"));
            task.put("status", draft.get("status"));
            task.put("phase", phase);
            task.put("missing", draft.getOrDefault("missing_fields", List.of()));
            List<?> missing =
                    draft.get("missing_fields") instanceof List<?> fields ? fields : List.of();
            List<?> asked =
                    draft.get("_policy_field") != null
                            ? List.of(draft.get("_policy_field"))
                            : phase.equals("NEED_BENEFICIARY") || missing.isEmpty()
                                    ? List.of()
                                    : List.of(missing.getFirst());
            Map<String, Object> states = new LinkedHashMap<>();
            for (String field :
                    List.of("bank", "account_no", "amount", "reference", "phone_number")) {
                Object state = Json.map(draft.get("field_states")).get(field);
                if (state != null) states.put(field, Map.of("state", state));
            }
            task.put("fields", states);
            task.put(
                    "last_question",
                    Map.of(
                            "asked_fields",
                            asked,
                            "text",
                            draft.getOrDefault("_last_question", ""),
                            "options",
                            List.of()));
            body.put("task_state", task);
        }
        try {
            var payload = json.mapper.convertValue(body, UnderstandModel.Payload.class);
            return new Answer(
                    model.call(new UnderstandModel.Request(payload)).getResult().getOutput(), null);
        } catch (UnderstandModel.Failure e) {
            return new Answer(null, e.code);
        } catch (Exception e) {
            return new Answer(null, "AI_UNAVAILABLE");
        }
    }
}
