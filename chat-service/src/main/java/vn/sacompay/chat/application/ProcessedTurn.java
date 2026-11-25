package vn.sacompay.chat.application;

import vn.sacompay.chat.api.dto.ChatBlock;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.ChatPhase;

import java.util.List;

/** Persistable outcome shared by all chat tasks. */
public record ProcessedTurn(
        TaskDraft draft,
        ChatPhase phase,
        List<ChatBlock> blocks,
        boolean closeDraft,
        boolean imageFailure) {
    public ProcessedTurn(TaskDraft draft, ChatPhase phase, List<ChatBlock> blocks) {
        this(draft, phase, blocks, false, false);
    }

    public ProcessedTurn(
            TaskDraft draft, ChatPhase phase, List<ChatBlock> blocks, boolean closeDraft) {
        this(draft, phase, blocks, closeDraft, false);
    }

    public ProcessedTurn closingPrevious() {
        return new ProcessedTurn(draft, phase, blocks, true, imageFailure);
    }

    public ProcessedTurn withImageFailure(boolean failed) {
        return new ProcessedTurn(draft, phase, blocks, closeDraft, failed);
    }
}
