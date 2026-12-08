package io.marketplace.services.chat.client.ai.mapper;

import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.request.component.AiRequestFieldState;
import io.marketplace.services.chat.client.ai.request.component.AiRequestHistory;
import io.marketplace.services.chat.client.ai.request.component.AiRequestHistoryTurn;
import io.marketplace.services.chat.client.ai.request.component.AiRequestImage;
import io.marketplace.services.chat.client.ai.request.component.AiRequestLastQuestion;
import io.marketplace.services.chat.client.ai.request.component.AiRequestMessage;
import io.marketplace.services.chat.client.ai.request.component.AiRequestQuestionOption;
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
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransferDraft;
import io.marketplace.services.chat.utils.Json;

import java.util.*;

/** Available contract-permitted context, with bounded history supplied by Chat. */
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
        return map(turn, input, draft, List.of());
    }

    public UnderstandRequest map(
            String turn, MessageRequest input, TaskDraft draft, List<ChatMessage> history) {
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
                .history(new AiRequestHistory("", history(history)))
                .build();
    }

    private AiRequestTaskState taskState(TaskDraft draft) {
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
                        .amount(field(draft.amount()))
                        .reference(transfer == null ? null : field(transfer.reference()))
                        .phoneNumber(topup == null ? null : field(topup.phoneNumber()))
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
                                question(draft),
                                questionOptions(topup)))
                .build();
    }

    private <T> AiRequestFieldState<T> field(T value) {
        return new AiRequestFieldState<>(
                value != null ? ChatProtocol.STATE_FILLED : ChatProtocol.STATE_MISSING,
                value,
                value != null ? AiContract.SOURCE_CONTEXT : null);
    }

    private static <T> AiRequestFieldState<T> state(boolean present) {
        return new AiRequestFieldState<>(
                present ? ChatProtocol.STATE_FILLED : ChatProtocol.STATE_MISSING, null, null);
    }

    private List<AiRequestQuestionOption> questionOptions(TopupDraftState topup) {
        if (topup == null || topup.amount() != null || topup.amountOptions() == null)
            return List.of();
        List<AiRequestQuestionOption> options = new ArrayList<>();
        for (Long amount : topup.amountOptions()) {
            options.add(
                    new AiRequestQuestionOption(
                            options.size() + 1, amount.toString(), amount.toString()));
        }
        return List.copyOf(options);
    }

    private static String question(TaskDraft draft) {
        String text =
                Objects.toString(
                        draft.progress() == null ? null : draft.progress().lastQuestion(), "");
        if (draft instanceof TransferDraftState d) {
            for (String privateValue :
                    Arrays.asList(
                            d.account(),
                            d.beneficiaryName(),
                            d.bank() == null ? null : d.bank().name())) {
                if (privateValue != null && !privateValue.isBlank())
                    text = text.replace(privateValue, "[recipient]");
            }
        }
        return text;
    }

    private static List<AiRequestHistoryTurn> history(List<ChatMessage> messages) {
        return messages.stream()
                .filter(
                        m ->
                                m.getRole() == ChatMessage.RoleEnum.USER
                                        || m.getRole() == ChatMessage.RoleEnum.SAMI)
                .filter(m -> m.getTransaction() == null)
                .map(
                        m ->
                                new AiRequestHistoryTurn(
                                        m.getRole() == ChatMessage.RoleEnum.USER
                                                ? AiContract.ROLE_USER
                                                : AiContract.ROLE_ASSISTANT,
                                        m.getRole() == ChatMessage.RoleEnum.SAMI
                                                        && m.getDraft() != null
                                                ? ""
                                                : Objects.toString(m.getText(), ""),
                                        null,
                                        m.getRole() == ChatMessage.RoleEnum.SAMI
                                                        && m.getDraft() != null
                                                ? summary(m.getDraft())
                                                : null))
                .toList();
    }

    private static String summary(DraftView draft) {
        return switch (draft) {
            case TransferDraft d ->
                    "task=%s; version=%s; status=%s; amount=%s; missing=%s"
                            .formatted(
                                    d.getTaskType(),
                                    d.getVersion(),
                                    d.getStatus(),
                                    d.getAmount(),
                                    d.getMissingFields());
            case TopupDraft d ->
                    "task=%s; version=%s; status=%s; amount=%s; missing=%s"
                            .formatted(
                                    d.getTaskType(),
                                    d.getVersion(),
                                    d.getStatus(),
                                    d.getAmount(),
                                    d.getMissingFields());
            default -> throw new IllegalArgumentException("Unsupported draft summary");
        };
    }
}
