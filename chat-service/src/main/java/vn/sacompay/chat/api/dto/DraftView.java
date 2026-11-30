package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.EXISTING_PROPERTY,
        property = "taskType",
        visible = true)
@JsonSubTypes({
    @JsonSubTypes.Type(value = TransferDraftView.class, name = "transfer.domestic"),
    @JsonSubTypes.Type(value = TopupDraftView.class, name = "mobile.topup")
})
public sealed interface DraftView permits TransferDraftView, TopupDraftView {
    @JsonProperty("draftId")
    String draftId();

    int version();

    @JsonProperty("taskType")
    String taskType();
}
