package io.marketplace.services.chat.mapper;

import io.marketplace.services.chat.model.ai.request.component.AiRequestTaskState;
import io.marketplace.services.chat.model.ai.request.component.AiRequestTaskFields;
import io.marketplace.services.chat.model.ai.request.component.AiRequestMessage;
import io.marketplace.services.chat.model.ai.request.component.AiRequestLastQuestion;
import io.marketplace.services.chat.model.ai.request.component.AiRequestImage;
import io.marketplace.services.chat.model.ai.request.component.AiRequestHistory;
import io.marketplace.services.chat.model.ai.request.component.AiRequestFieldState;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.model.DraftProgress;
import io.marketplace.services.chat.model.TaskDraft;
import io.marketplace.services.chat.model.ai.request.UnderstandRequest;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.topup.MobileTopupDraft;
import io.marketplace.services.chat.model.transfer.TransferDraftState;
import io.marketplace.services.chat.model.transfer.TransferForm;
import io.marketplace.services.chat.utils.Json;
import java.util.*;

/** Minimal stateless context. Images are forwarded as-is; no local QR processing. */
public final class UnderstandRequestMapper {
    public UnderstandRequest map(String turn, MessageRequest input, TaskDraft draft) {
        var image =
                input.getImage() == null
                        ? null
                        : new AiRequestImage(
                                Json.id(),
                                input.getImage().getMediaType().getValue(),
                                input.getImage().getDataBase64());
        return new UnderstandRequest(
                AiContract.SCHEMA_VERSION,
                Json.id(),
                turn,
                input.getLanguage() == null ? ChatProtocol.LANGUAGE_VI : input.getLanguage(),
                List.of(
                        AiContract.INTENT_TRANSFER,
                        AiContract.INTENT_TOPUP,
                        AiContract.INTENT_UNKNOWN),
                new AiRequestMessage(Objects.toString(input.getText(), ""), image),
                taskState(draft),
                new AiRequestHistory("", List.of()));
    }

    private static AiRequestTaskState taskState(TaskDraft draft) {
        if (draft == null) return null;
        var progress = draft.progress() == null ? new DraftProgress() : draft.progress();
        var missing =
                progress.missingFields() == null ? List.<String>of() : progress.missingFields();
        TransferDraftState transfer = draft instanceof TransferDraftState d ? d : null;
        MobileTopupDraft topup = draft instanceof MobileTopupDraft d ? d : null;
        var fields =
                new AiRequestTaskFields(
                        transfer == null ? null : state(transfer.bank() != null),
                        transfer == null ? null : state(transfer.account() != null),
                        state(draft.amount() != null),
                        transfer == null ? null : state(transfer.reference() != null),
                        topup == null ? null : state(topup.phoneNumber() != null));
        return new AiRequestTaskState(
                draft.taskType().code(),
                draft.version(),
                draft.status(),
                DraftStatus.PENDING_CONFIRM.name().equals(draft.status())
                        ? AiContract.PHASE_CONFIRMATION
                        : AiContract.PHASE_INFORMATION,
                fields,
                missing,
                new AiRequestLastQuestion(
                        transfer != null && TransferForm.missingAllTransferDetails(missing)
                                ? List.of(DraftField.AMOUNT, DraftField.ACCOUNT_NO, DraftField.BANK)
                                : missing.isEmpty() ? List.of() : List.of(missing.getFirst()),
                        Objects.toString(progress.lastQuestion(), ""),
                        List.of()));
    }

    private static AiRequestFieldState state(boolean present) {
        return new AiRequestFieldState(
                present ? ChatProtocol.STATE_FILLED : ChatProtocol.STATE_MISSING);
    }
}
