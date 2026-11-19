package vn.sacompay.chat.validation;

import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.DraftActions;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * Validator for ACTION type messages.
 */
@Component
@RequiredArgsConstructor
public class ActionMessageValidator {
    private final MessageService messageService;

    public void validate(Map<String, Object> payload) {
        if (payload.get("image") != null
                || payload.get("text") != null
                || !(payload.get("action") instanceof Map)) {
            throw ApiException.bad(messageService.getMessage("error.action_required"));
        }

        Map<String, Object> action = Json.map(payload.get("action"));
        validateActionStructure(action);

        if (ActionType.EDIT_DRAFT.name().equals(action.get("type"))) {
            validateEditDraft(action);
        } else {
            validateSelectOption(action);
        }
    }

    private void validateActionStructure(Map<String, Object> action) {
        if (!(action.get("draft_id") instanceof String s) || s.isBlank()
                || !(action.get("version") instanceof Integer v) || v < 1) {
            throw ApiException.bad(messageService.getMessage("error.invalid_action"));
        }
    }

    private void validateEditDraft(Map<String, Object> action) {
        if (!action.keySet().equals(Set.of("type", "draft_id", "version", "changes"))
                || !(action.get("changes") instanceof Map)) {
            throw ApiException.bad(messageService.getMessage("error.invalid_action"));
        }
        DraftActions.validateChanges(Json.map(action.get("changes")));
    }

    private void validateSelectOption(Map<String, Object> action) {
        if (action.get("type") != null && !ActionType.SELECT_OPTION.name().equals(action.get("type"))
                || !Set.of("type", "draft_id", "version", "option_ref").containsAll(action.keySet())
                || !(action.get("option_ref") instanceof String ref)
                || ref.isBlank()) {
            throw ApiException.bad(messageService.getMessage("error.invalid_action"));
        }
    }
}
