package vn.sacompay.chat.application;

import java.util.List;
import java.util.Map;

/** Persistable outcome shared by all chat tasks. */
public record ProcessedTurn(
        Map<String, Object> draft,
        String phase,
        List<Map<String, Object>> blocks,
        boolean closeDraft,
        boolean imageFailure) {
    public ProcessedTurn(
            Map<String, Object> draft, String phase, List<Map<String, Object>> blocks) {
        this(draft, phase, blocks, false, false);
    }

    public ProcessedTurn(
            Map<String, Object> draft,
            String phase,
            List<Map<String, Object>> blocks,
            boolean closeDraft) {
        this(draft, phase, blocks, closeDraft, false);
    }

    public ProcessedTurn closingPrevious() {
        return new ProcessedTurn(draft, phase, blocks, true, imageFailure);
    }

    public ProcessedTurn withImageFailure(boolean failed) {
        return new ProcessedTurn(draft, phase, blocks, closeDraft, failed);
    }
}
