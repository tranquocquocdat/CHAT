package vn.sacompay.chat.api.dto;

public sealed interface DraftView permits TransferDraftView, TopupDraftView {
    String draftId();

    int version();
}
