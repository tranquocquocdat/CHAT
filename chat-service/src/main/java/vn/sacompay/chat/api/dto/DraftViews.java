package vn.sacompay.chat.api.dto;

import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.topup.MobileTopupDraft;
import vn.sacompay.chat.transfer.TransferDraft;

public final class DraftViews {
    private DraftViews() {}

    public static DraftView from(TaskDraft value) {
        return switch (value) {
            case TransferDraft transfer -> TransferDraftView.from(transfer);
            case MobileTopupDraft topup -> TopupDraftView.from(topup);
            default -> throw new IllegalArgumentException("Unsupported draft type");
        };
    }
}
