package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.ChatProtocol;

import java.util.List;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.EXISTING_PROPERTY,
        property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = ChatBlock.Text.class, name = ChatProtocol.BLOCK_TEXT),
    @JsonSubTypes.Type(value = ChatBlock.Notice.class, name = ChatProtocol.BLOCK_NOTICE),
    @JsonSubTypes.Type(value = ChatBlock.TransferSlip.class, name = ChatProtocol.BLOCK_TRANSFER),
    @JsonSubTypes.Type(value = ChatBlock.TopupSlip.class, name = ChatProtocol.BLOCK_TOPUP),
    @JsonSubTypes.Type(value = ChatBlock.Options.class, name = ChatProtocol.BLOCK_OPTIONS),
    @JsonSubTypes.Type(value = ChatBlock.AmountSuggestions.class, name = ChatProtocol.BLOCK_AMOUNTS)
})
public sealed interface ChatBlock {
    @JsonProperty("type")
    String type();

    default ChatBlock withVersion(int version) {
        return switch (this) {
            case TransferSlip value -> new TransferSlip(value.draft.withVersion(version));
            case TopupSlip value -> new TopupSlip(value.draft.withVersion(version));
            case Options value -> new Options(value.draftId, version, value.field, value.options);
            case AmountSuggestions value ->
                    new AmountSuggestions(value.draftId, version, value.values, value.defaultValue);
            default -> this;
        };
    }

    static ChatBlock draft(TaskDraft value) {
        return switch (DraftViews.from(value)) {
            case TransferDraftView transfer -> new TransferSlip(transfer);
            case TopupDraftView topup -> new TopupSlip(topup);
        };
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Text(String content, String tbCode) implements ChatBlock {
        public String type() {
            return ChatProtocol.BLOCK_TEXT;
        }

        public Text(String content) {
            this(content, null);
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Notice(String content, String tbCode, String code, String level) implements ChatBlock {
        public String type() {
            return ChatProtocol.BLOCK_NOTICE;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TransferSlip(TransferDraftView draft) implements ChatBlock {
        public String type() {
            return ChatProtocol.BLOCK_TRANSFER;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TopupSlip(TopupDraftView draft) implements ChatBlock {
        public String type() {
            return ChatProtocol.BLOCK_TOPUP;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Option(String ref, String label, String detail) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Options(String draftId, int version, String field, List<Option> options)
            implements ChatBlock {
        public String type() {
            return ChatProtocol.BLOCK_OPTIONS;
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record AmountSuggestions(String draftId, int version, List<Long> values, Long defaultValue)
            implements ChatBlock {
        public String type() {
            return ChatProtocol.BLOCK_AMOUNTS;
        }
    }
}
