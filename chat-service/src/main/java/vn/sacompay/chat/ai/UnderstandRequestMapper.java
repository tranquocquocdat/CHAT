package vn.sacompay.chat.ai;

import vn.sacompay.chat.ai.dto.UnderstandRequest;
import vn.sacompay.chat.api.dto.MessageRequest;
import vn.sacompay.chat.model.*;
import vn.sacompay.chat.transfer.TransferDraft;
import vn.sacompay.chat.topup.MobileTopupDraft;
import vn.sacompay.chat.support.*;
import java.util.*;

/** Minimal stateless context. Images are forwarded as-is; no local QR processing. */
public final class UnderstandRequestMapper {
    public UnderstandRequest map(String turn, MessageRequest input, TaskDraft draft) {
        var image =
                input.image() == null
                        ? null
                        : new UnderstandRequest.Image(
                                Json.id(), input.image().mediaType(), input.image().dataBase64());
        return new UnderstandRequest(
                AiContract.SCHEMA_VERSION,
                Json.id(),
                turn,
                input.language() == null ? ChatProtocol.LANGUAGE_VI : input.language(),
                List.of(
                        AiContract.INTENT_TRANSFER,
                        AiContract.INTENT_TOPUP,
                        AiContract.INTENT_UNKNOWN),
                new UnderstandRequest.Message(Objects.toString(input.text(), ""), image),
                taskState(draft),
                new UnderstandRequest.History("", List.of()));
    }

    private static UnderstandRequest.TaskState taskState(TaskDraft draft) {
        if (draft == null) return null;
        var progress = draft.progress() == null ? new DraftProgress() : draft.progress();
        var missing =
                progress.missingFields() == null ? List.<String>of() : progress.missingFields();
        TransferDraft transfer = draft instanceof TransferDraft d ? d : null;
        MobileTopupDraft topup = draft instanceof MobileTopupDraft d ? d : null;
        var fields =
                new UnderstandRequest.TaskFields(
                        transfer == null ? null : state(transfer.bank() != null),
                        transfer == null ? null : state(transfer.account() != null),
                        state(draft.amount() != null),
                        transfer == null ? null : state(transfer.reference() != null),
                        topup == null ? null : state(topup.phoneNumber() != null));
        return new UnderstandRequest.TaskState(
                draft.taskType().code(),
                draft.version(),
                draft.status(),
                DraftStatus.PENDING_CONFIRM.name().equals(draft.status())
                        ? AiContract.PHASE_CONFIRMATION
                        : AiContract.PHASE_INFORMATION,
                fields,
                missing,
                new UnderstandRequest.LastQuestion(
                        missing.isEmpty() ? List.of() : List.of(missing.getFirst()),
                        Objects.toString(progress.lastQuestion(), ""),
                        List.of()));
    }

    private static UnderstandRequest.FieldState state(boolean present) {
        return new UnderstandRequest.FieldState(
                present ? ChatProtocol.STATE_FILLED : ChatProtocol.STATE_MISSING);
    }
}
