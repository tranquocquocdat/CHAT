package vn.sacompay.chat.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import vn.sacompay.chat.support.ActionType;

import java.util.Map;

/**
 * Action data for ACTION type messages.
 */
public record ActionData(
    @NotBlank(message = "draft_id is required")
    String draftId,
    
    @Positive(message = "version must be positive")
    int version,
    
    @NotNull(message = "type is required")
    ActionType type,
    
    Map<String, Object> changes,
    
    String optionRef
) {}
