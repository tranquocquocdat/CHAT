package vn.sacompay.chat.api.dto;

import org.springframework.stereotype.Component;
import vn.sacompay.chat.support.*;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Converts between DTOs and Map<String, Object> for backward compatibility.
 */
@Component
public class DtoConverter {

    /**
     * Convert SendMessageRequest DTO to Map for internal processing.
     */
    public Map<String, Object> toMap(SendMessageRequest request) {
        Map<String, Object> map = new HashMap<>();
        map.put("client_msg_id", request.clientMsgId());
        map.put("type", request.type().name());
        
        if (request.text() != null) {
            map.put("text", request.text());
        }
        if (request.language() != null) {
            map.put("language", request.language());
        }
        if (request.image() != null) {
            Map<String, Object> imageMap = new HashMap<>();
            imageMap.put("media_type", request.image().mediaType());
            imageMap.put("data_base64", request.image().dataBase64());
            map.put("image", imageMap);
        }
        if (request.action() != null) {
            Map<String, Object> actionMap = new HashMap<>();
            actionMap.put("draft_id", request.action().draftId());
            actionMap.put("version", request.action().version());
            actionMap.put("type", request.action().type().name());
            if (request.action().changes() != null) {
                actionMap.put("changes", request.action().changes());
            }
            if (request.action().optionRef() != null) {
                actionMap.put("option_ref", request.action().optionRef());
            }
            map.put("action", actionMap);
        }
        
        return map;
    }

    /**
     * Convert Map response to TurnCompleteResponse DTO.
     */
    public TurnCompleteResponse toTurnCompleteResponse(Map<String, Object> map) {
        return TurnCompleteResponse.builder()
            .chatId((String) map.get("chat_id"))
            .turnId((String) map.get("turn_id"))
            .phase(parsePhase(map.get("phase")))
            .draftStatus(parseDraftStatus(map.get("draft_status")))
            .blocks(parseBlocks((List<?>) map.get("blocks")))
            .userMessage(parseMessage((Map<?, ?>) map.get("user_message")))
            .assistantMessage(parseMessage((Map<?, ?>) map.get("assistant_message")))
            .activeDraft(parseActiveDraft((Map<?, ?>) map.get("active_draft")))
            .imageEnabled(Boolean.TRUE.equals(map.get("image_enabled")))
            .build();
    }

    /**
     * Convert Map response to MessageDto for history.
     */
    public MessageDto toMessageDto(Map<String, Object> map) {
        return parseMessage(map);
    }

    private ChatPhase parsePhase(Object obj) {
        if (obj == null) return null;
        return ChatPhase.valueOf(obj.toString().toUpperCase());
    }

    private DraftStatus parseDraftStatus(Object obj) {
        if (obj == null) return null;
        return DraftStatus.valueOf(obj.toString().toUpperCase());
    }

    @SuppressWarnings("unchecked")
    private List<BlockDto> parseBlocks(List<?> blocks) {
        if (blocks == null) return List.of();
        
        return blocks.stream()
            .filter(b -> b instanceof Map)
            .map(b -> (Map<String, Object>) b)
            .map(this::parseBlock)
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
    }

    @SuppressWarnings("unchecked")
    private BlockDto parseBlock(Map<String, Object> block) {
        String type = (String) block.get("type");
        if (type == null) return null;
        
        return switch (type) {
            case "text" -> TextBlockDto.builder()
                .content((String) block.get("content"))
                .build();
                
            case "transfer_draft" -> TransferDraftBlockDto.builder()
                .draft(parseDraft((Map<String, Object>) block.get("draft")))
                .missingFields((List<String>) block.get("missing_fields"))
                .fieldStates((Map<String, String>) block.get("field_states"))
                .build();
                
            case "notice" -> NoticeBlockDto.builder()
                .code((String) block.get("code"))
                .message((String) block.get("message"))
                .severity((String) block.get("severity"))
                .build();
                
            case "option_list" -> OptionListBlockDto.builder()
                .question((String) block.get("question"))
                .options(parseOptions((List<?>) block.get("options")))
                .build();
                
            default -> null;
        };
    }

    @SuppressWarnings("unchecked")
    private DraftDto parseDraft(Map<String, Object> draft) {
        if (draft == null) return null;
        
        return DraftDto.builder()
            .draftId((String) draft.get("draft_id"))
            .version(((Number) draft.getOrDefault("version", 0)).intValue())
            .status((String) draft.get("status"))
            .beneficiaryName((String) draft.get("beneficiary_name"))
            .bankCode((String) draft.get("bank_code"))
            .accountNumber((String) draft.get("account_number"))
            .amount(draft.get("amount") instanceof Number n ? n.longValue() : null)
            .note((String) draft.get("note"))
            .build();
    }

    @SuppressWarnings("unchecked")
    private List<OptionDto> parseOptions(List<?> options) {
        if (options == null) return List.of();
        
        return options.stream()
            .filter(o -> o instanceof Map)
            .map(o -> (Map<String, Object>) o)
            .map(o -> OptionDto.builder()
                .ref((String) o.get("ref"))
                .label((String) o.get("label"))
                .description((String) o.get("description"))
                .build())
            .collect(Collectors.toList());
    }

    @SuppressWarnings("unchecked")
    private MessageDto parseMessage(Map<?, ?> msg) {
        if (msg == null) return null;
        
        Map<String, Object> message = (Map<String, Object>) msg;
        
        return MessageDto.builder()
            .messageId((String) message.get("message_id"))
            .sequence(message.get("sequence") instanceof Number n ? n.longValue() : 0)
            .role(parseRole(message.get("role")))
            .createdAt(parseInstant(message.get("created_at")))
            .clientMsgId((String) message.get("client_msg_id"))
            .text((String) message.get("text"))
            .attachment(parseAttachment((Map<String, Object>) message.get("attachment")))
            .blocks(parseBlocks((List<?>) message.get("blocks")))
            .build();
    }

    private MessageRole parseRole(Object obj) {
        if (obj == null) return null;
        return MessageRole.valueOf(obj.toString().toUpperCase());
    }

    private Instant parseInstant(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Instant i) return i;
        if (obj instanceof String s) return Instant.parse(s);
        return null;
    }

    private AttachmentDto parseAttachment(Map<String, Object> att) {
        if (att == null) return null;
        
        return new AttachmentDto(
            (String) att.get("type"),
            (String) att.get("media_type")
        );
    }

    private ActiveDraftDto parseActiveDraft(Map<?, ?> draft) {
        if (draft == null) return null;
        
        @SuppressWarnings("unchecked")
        Map<String, Object> d = (Map<String, Object>) draft;
        
        return ActiveDraftDto.builder()
            .draftId((String) d.get("draft_id"))
            .version(d.get("version") instanceof Number n ? n.intValue() : 0)
            .status((String) d.get("status"))
            .content((Map<String, Object>) d.get("content"))
            .missingFields((List<String>) d.get("missing_fields"))
            .build();
    }
}
