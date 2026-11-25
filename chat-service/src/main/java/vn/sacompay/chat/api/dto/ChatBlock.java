package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.model.TaskDraft;

import java.util.List;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.EXISTING_PROPERTY,
        property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = ChatBlock.Text.class, name = "text"),
    @JsonSubTypes.Type(value = ChatBlock.Notice.class, name = "notice"),
    @JsonSubTypes.Type(value = ChatBlock.TransferSlip.class, name = "transfer_draft"),
    @JsonSubTypes.Type(value = ChatBlock.TopupSlip.class, name = "topup_draft"),
    @JsonSubTypes.Type(value = ChatBlock.Options.class, name = "option_list"),
    @JsonSubTypes.Type(value = ChatBlock.AmountSuggestions.class, name = "amount_suggestions")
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
            return "text";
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
            return "notice";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TransferSlip(TransferDraftView draft) implements ChatBlock {
        public String type() {
            return "transfer_draft";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TopupSlip(TopupDraftView draft) implements ChatBlock {
        public String type() {
            return "topup_draft";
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
            return "option_list";
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    record AmountSuggestions(String draftId, int version, List<Long> values, Long defaultValue)
            implements ChatBlock {
        public String type() {
            return "amount_suggestions";
        }
    }
}
