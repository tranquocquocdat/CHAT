package vn.sacompay.chat.application;

import vn.sacompay.chat.model.TaskDraft;

/** Persistable outcome shared by all chat tasks. */
public record ProcessedTurn(TaskDraft draft, String text, boolean closeDraft) {
    public ProcessedTurn(TaskDraft draft, String text) {
        this(draft, text, false);
    }

    public ProcessedTurn closingPrevious() {
        return new ProcessedTurn(draft, text, true);
    }
}
