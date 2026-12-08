package io.marketplace.services.chat.feature.shared;

import lombok.Builder;

@Builder(toBuilder = true)
public record ProcessedTurn(TaskDraft draft, String text, boolean closeDraft) {
    public ProcessedTurn closingPrevious() {
        return toBuilder().closeDraft(true).build();
    }
}
