package vn.sacompay.chat.ai;

import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.dto.UnderstandRequest;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.api.dto.MessageRequest;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.model.DraftProgress;
import vn.sacompay.chat.model.FieldStates;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.DraftStatus;
import vn.sacompay.chat.support.ErrorCode;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.transfer.TransferDraft;

import java.util.List;
import java.util.Objects;

@Component
public class AiClient {
    public record Answer(UnderstandResponse body, String error) {
        public boolean failed() {
            return error != null;
        }
    }

    private final UnderstandModel model;
    private final Fixtures fixtures;

    @org.springframework.beans.factory.annotation.Autowired
    public AiClient(Fixtures fixtures, UnderstandModel model) {
        this.fixtures = fixtures;
        this.model = model;
    }

    public AiClient(Json json, Fixtures fixtures, String url, String key, long timeout) {
        this(fixtures, new UnderstandModel(json, url, key, timeout));
    }

    public AiClient(
            Json json,
            Fixtures fixtures,
            String url,
            String key,
            String provider,
            String model,
            long timeout) {
        this(fixtures, new UnderstandModel(json, url, key, timeout, provider, model));
    }

    public Answer understand(
            String turn, MessageRequest input, TaskDraft draft, VietQrDecoder.Decoded qr) {
        UnderstandRequest.Image image = null;
        if (input.image() != null) {
            List<UnderstandRequest.Qr> codes =
                    qr == null
                            ? List.of()
                            : List.of(
                                    new UnderstandRequest.Qr(
                                            AiContract.QR_TRANSFER,
                                            true,
                                            AiContract.QR_VERSION,
                                            !qr.dynamic(),
                                            AiContract.QR_ACCOUNT,
                                            new UnderstandRequest.ParsedQr(
                                                    qr.bank(),
                                                    fixtures.bankName(qr.bank()),
                                                    qr.account(),
                                                    qr.amount(),
                                                    qr.reference())));
            image =
                    new UnderstandRequest.Image(
                            Json.id(),
                            input.image().mediaType(),
                            input.image().dataBase64(),
                            codes);
        }
        var request =
                new UnderstandRequest(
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
        try {
            return new Answer(
                    model.call(new UnderstandModel.Request(request)).getResult().getOutput(), null);
        } catch (UnderstandModel.Failure e) {
            return new Answer(null, e.code);
        } catch (Exception e) {
            return new Answer(null, ErrorCode.AI_UNAVAILABLE);
        }
    }

    private static UnderstandRequest.TaskState taskState(TaskDraft draft) {
        if (draft == null) return null;
        String phase =
                DraftStatus.PENDING_CONFIRM.name().equals(draft.status())
                        ? AiContract.PHASE_CONFIRMATION
                        : draft instanceof TransferDraft transfer
                                        && transfer.options() != null
                                        && !transfer.options().isEmpty()
                                ? AiContract.PHASE_BENEFICIARY
                                : AiContract.PHASE_INFORMATION;
        var progress = draft.progress() == null ? new DraftProgress() : draft.progress();
        List<String> missing =
                progress.missingFields() == null ? List.of() : progress.missingFields();
        List<String> asked =
                progress.policyField() != null
                        ? List.of(progress.policyField())
                        : phase.equals(AiContract.PHASE_BENEFICIARY) || missing.isEmpty()
                                ? List.of()
                                : List.of(missing.getFirst());
        var states = progress.fieldStates() == null ? FieldStates.empty() : progress.fieldStates();
        var fields =
                new UnderstandRequest.TaskFields(
                        state(states.bank()),
                        state(states.accountNo()),
                        state(states.amount()),
                        state(states.reference()),
                        state(states.phoneNumber()));
        return new UnderstandRequest.TaskState(
                draft.taskType().code(),
                draft.version(),
                draft.status(),
                phase,
                fields,
                missing,
                new UnderstandRequest.LastQuestion(
                        asked, Objects.toString(progress.lastQuestion(), ""), List.of()));
    }

    private static UnderstandRequest.FieldState state(String value) {
        return value == null ? null : new UnderstandRequest.FieldState(value);
    }
}
