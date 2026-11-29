package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import vn.sacompay.chat.support.ActionType;

public record ActionInput(
        ActionType type,
        @JsonProperty("draft_id") String draftId,
        Integer version,
        DraftChanges changes) {
    public ActionType effectiveType() {
        return type == null ? ActionType.EDIT_DRAFT : type;
    }
}
