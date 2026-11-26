package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.support.ActionType;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record ActionInput(ActionType type, String draftId, Integer version, DraftChanges changes) {
    public ActionType effectiveType() {
        return type == null ? ActionType.EDIT_DRAFT : type;
    }
}
