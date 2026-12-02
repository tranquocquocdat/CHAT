package io.marketplace.services.chat.model;

/** Persistable outcome shared by all chat tasks. */
public record ProcessedTurn(TaskDraft draft, String text, boolean closeDraft) {
    public ProcessedTurn(TaskDraft draft, String text) {
        this(draft, text, false);
    }

    public ProcessedTurn closingPrevious() {
        return new ProcessedTurn(draft, text, true);
    }
}
