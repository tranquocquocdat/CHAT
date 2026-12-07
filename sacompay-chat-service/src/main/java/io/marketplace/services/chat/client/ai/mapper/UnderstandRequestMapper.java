package io.marketplace.services.chat.client.ai.mapper;

import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.request.component.AiRequestFieldState;
import io.marketplace.services.chat.client.ai.request.component.AiRequestHistory;
import io.marketplace.services.chat.client.ai.request.component.AiRequestImage;
import io.marketplace.services.chat.client.ai.request.component.AiRequestLastQuestion;
import io.marketplace.services.chat.client.ai.request.component.AiRequestMessage;
import io.marketplace.services.chat.client.ai.request.component.AiRequestTaskFields;
import io.marketplace.services.chat.client.ai.request.component.AiRequestTaskState;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.feature.shared.DraftProgress;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import java.util.*;

/** Minimal stateless context. Images are forwarded as-is; no local QR processing. */
public final class UnderstandRequestMapper {
    private final List<String> enabledIntents;

    public UnderstandRequestMapper() {
        this(
                List.of(
                        AiContract.INTENT_TRANSFER,
                        AiContract.INTENT_TOPUP,
                        AiContract.INTENT_UNKNOWN));
    }

    public UnderstandRequestMapper(List<String> enabledIntents) {
        this.enabledIntents = List.copyOf(enabledIntents);
    }

    public UnderstandRequest map(String turn, MessageRequest input, TaskDraft draft) {
        var image =
                input.getImage() == null
                        ? null
                        : new AiRequestImage(
                                Json.id(),
                                input.getImage().getMediaType().getValue(),
                                input.getImage().getDataBase64());
        return UnderstandRequest.builder()
                .schemaVersion(AiContract.SCHEMA_VERSION)
                .requestId(Json.id())
                .turnId(turn)
                .language(
                        input.getLanguage() == null
                                ? ChatProtocol.LANGUAGE_VI
                                : input.getLanguage())
                .intentsEnabled(enabledIntents)
                .message(new AiRequestMessage(Objects.toString(input.getText(), ""), image))
                .taskState(taskState(draft))
                .history(new AiRequestHistory("", List.of()))
                .build();
    }

    private static AiRequestTaskState taskState(TaskDraft draft) {
        if (draft == null) return null;
        var progress = draft.progress() == null ? new DraftProgress() : draft.progress();
        var missing =
                progress.missingFields() == null ? List.<String>of() : progress.missingFields();
        TransferDraftState transfer = draft instanceof TransferDraftState d ? d : null;
        TopupDraftState topup = draft instanceof TopupDraftState d ? d : null;
        var fields =
                AiRequestTaskFields.builder()
                        .bank(transfer == null ? null : state(transfer.bank() != null))
                        .accountNo(transfer == null ? null : state(transfer.account() != null))
                        .amount(state(draft.amount() != null))
                        .reference(transfer == null ? null : state(transfer.reference() != null))
                        .phoneNumber(topup == null ? null : state(topup.phoneNumber() != null))
                        .build();
        return AiRequestTaskState.builder()
                .taskType(draft.taskType().code())
                .draftVersion(draft.version())
                .status(draft.status())
                .phase(
                        DraftStatus.PENDING_CONFIRM.name().equals(draft.status())
                                ? AiContract.PHASE_CONFIRMATION
                                : AiContract.PHASE_INFORMATION)
                .fields(fields)
                .missing(missing)
                .lastQuestion(
                        new AiRequestLastQuestion(
                                transfer != null
                                                && TransferDraftState.missingAllTransferDetails(
                                                        missing)
                                        ? List.of(
                                                DraftField.AMOUNT,
                                                DraftField.ACCOUNT_NO,
                                                DraftField.BANK)
                                        : missing.isEmpty()
                                                ? List.of()
                                                : List.of(missing.getFirst()),
                                Objects.toString(progress.lastQuestion(), ""),
                                List.of()))
                .build();
    }

    private static AiRequestFieldState state(boolean present) {
        return new AiRequestFieldState(
                present ? ChatProtocol.STATE_FILLED : ChatProtocol.STATE_MISSING);
    }
}
