package io.marketplace.services.chat.orchestrator;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.ai.response.component.AiResponseBankResolution;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidateFields;
import io.marketplace.services.chat.client.ai.response.component.AiResponseImage;
import io.marketplace.services.chat.client.ai.response.component.AiResponseQrTransfer;
import io.marketplace.services.chat.common.constant.*;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

class ConversationDecisionResolverTest {
    private final ConversationDecisionResolver resolver = new ConversationDecisionResolver();

    @ParameterizedTest
    @CsvSource({
        "new,fill,CREATE_DRAFT,CREATE_DRAFT,CREATE_DRAFT",
        "new,correction,CREATE_DRAFT,UPDATE_DRAFT,CREATE_DRAFT",
        "new,new_recipient,CREATE_DRAFT,CREATE_DRAFT,CREATE_DRAFT",
        "new,cancel,KEEP_DRAFT,CANCEL_DRAFT,KEEP_DRAFT",
        "new,none,KEEP_DRAFT,KEEP_DRAFT,KEEP_DRAFT",
        "continue,fill,CREATE_DRAFT,UPDATE_DRAFT,CREATE_DRAFT",
        "continue,correction,CREATE_DRAFT,UPDATE_DRAFT,CREATE_DRAFT",
        "continue,new_recipient,CREATE_DRAFT,CREATE_DRAFT,CREATE_DRAFT",
        "continue,cancel,KEEP_DRAFT,CANCEL_DRAFT,KEEP_DRAFT",
        "continue,none,KEEP_DRAFT,KEEP_DRAFT,KEEP_DRAFT",
        "other,fill,KEEP_DRAFT,KEEP_DRAFT,CREATE_DRAFT",
        "other,correction,KEEP_DRAFT,KEEP_DRAFT,CREATE_DRAFT",
        "other,new_recipient,KEEP_DRAFT,KEEP_DRAFT,CREATE_DRAFT",
        "other,cancel,KEEP_DRAFT,CANCEL_DRAFT,KEEP_DRAFT",
        "other,none,KEEP_DRAFT,KEEP_DRAFT,KEEP_DRAFT"
    })
    void matchesDecisionTableForMissingSameDifferentAndTerminalDrafts(
            String relation,
            String change,
            ConversationAction missing,
            ConversationAction same,
            ConversationAction different) {
        assertDecision(null, relation, change, missing);
        for (String status : List.of("PENDING_INPUT", "PENDING_CONFIRM")) {
            assertDecision(
                    TransferDraftState.builder().draftId("a").status(status).build(),
                    relation,
                    change,
                    same);
            assertDecision(
                    TopupDraftState.builder().draftId("a").status(status).build(),
                    relation,
                    change,
                    different);
        }
        for (String status : List.of("CLOSED", "CANCELLED", "SUCCEEDED", "FAILED", "RISK")) {
            assertDecision(
                    TransferDraftState.builder().draftId("a").status(status).build(),
                    relation,
                    change,
                    missing);
        }
    }

    @Test
    void continuationWithoutDraftOrAnyNewDataAsksForClarification() {
        UnderstandResponse analysis =
                UnderstandResponse.builder()
                        .intent("transfer.domestic")
                        .relation("continue")
                        .change_type("correction")
                        .build();
        ConversationDecision decision =
                resolver.resolve(
                        TaskType.TRANSFER, IntentContext.builder().analysis(analysis).build());
        assertThat(decision.action()).isEqualTo(ConversationAction.KEEP_DRAFT);
        assertThat(decision.replyKey()).isEqualTo("validation.missing_info");
    }

    @Test
    void continuationCanStartFromPhoneQrOrBankResolutionWithoutAnAmount() {
        UnderstandResponse phone =
                UnderstandResponse.builder()
                        .intent("mobile.topup")
                        .relation("continue")
                        .change_type("fill")
                        .fields(
                                AiResponseCandidateFields.builder()
                                        .phoneNumber(
                                                List.of(
                                                        new AiResponseCandidate<>(
                                                                "0981234567",
                                                                "0981234567",
                                                                "text")))
                                        .build())
                        .build();
        assertThat(
                        resolver.resolve(
                                        TaskType.TOPUP,
                                        IntentContext.builder().analysis(phone).build())
                                .action())
                .isEqualTo(ConversationAction.CREATE_DRAFT);

        AiResponseImage image =
                AiResponseImage.builder()
                        .status("OK")
                        .qrStatus("qr_decoded")
                        .qrTransfer(AiResponseQrTransfer.builder().accountNo("0123456789").build())
                        .build();
        UnderstandResponse qr =
                UnderstandResponse.builder()
                        .intent("transfer.domestic")
                        .relation("continue")
                        .change_type("fill")
                        .image(image)
                        .build();
        MessageRequest input =
                new MessageRequest("id", MessageRequest.TypeEnum.IMAGE)
                        .image(new ImageInput(ImageInput.MediaTypeEnum.IMAGE_PNG, "image"));
        assertThat(
                        resolver.resolve(
                                        TaskType.TRANSFER,
                                        IntentContext.builder().analysis(qr).message(input).build())
                                .action())
                .isEqualTo(ConversationAction.CREATE_DRAFT);
        assertThat(
                        resolver.resolve(
                                        TaskType.TRANSFER,
                                        IntentContext.builder().analysis(qr).build())
                                .action())
                .isEqualTo(ConversationAction.KEEP_DRAFT);

        AiResponseBankResolution resolved =
                AiResponseBankResolution.builder()
                        .status("resolved")
                        .bankCode("970436")
                        .account_no("0123456789")
                        .build();
        UnderstandResponse bank =
                UnderstandResponse.builder()
                        .intent("transfer.domestic")
                        .relation("continue")
                        .change_type("fill")
                        .bank_resolutions(List.of(resolved))
                        .build();
        assertThat(
                        resolver.resolve(
                                        TaskType.TRANSFER,
                                        IntentContext.builder().analysis(bank).build())
                                .action())
                .isEqualTo(ConversationAction.CREATE_DRAFT);
        UnderstandResponse empty =
                UnderstandResponse.builder()
                        .intent("transfer.domestic")
                        .relation("continue")
                        .change_type("fill")
                        .bank_resolutions(
                                List.of(
                                        AiResponseBankResolution.builder()
                                                .status("no_match")
                                                .build()))
                        .build();
        assertThat(
                        resolver.resolve(
                                        TaskType.TRANSFER,
                                        IntentContext.builder().analysis(empty).build())
                                .action())
                .isEqualTo(ConversationAction.KEEP_DRAFT);
    }

    @Test
    void cancellationWithoutDraftDoesNotClaimThatItCancelledOne() {
        UnderstandResponse analysis =
                UnderstandResponse.builder()
                        .intent("transfer.domestic")
                        .relation("continue")
                        .change_type("cancel")
                        .build();
        ConversationDecision decision =
                resolver.resolve(
                        TaskType.TRANSFER, IntentContext.builder().analysis(analysis).build());
        assertThat(decision.action()).isEqualTo(ConversationAction.KEEP_DRAFT);
        assertThat(decision.replyKey()).isEqualTo("draft.no_active_draft");
    }

    private void assertDecision(
            TaskDraft draft, String relation, String change, ConversationAction expected) {
        UnderstandResponse analysis =
                UnderstandResponse.builder()
                        .intent("transfer.domestic")
                        .relation(relation)
                        .change_type(change)
                        .fields(
                                AiResponseCandidateFields.builder()
                                        .amount(
                                                List.of(
                                                        new AiResponseCandidate<>(
                                                                500000L, "500k", "text")))
                                        .build())
                        .build();
        ConversationDecision decision =
                resolver.resolve(
                        TaskType.TRANSFER,
                        IntentContext.builder().previousDraft(draft).analysis(analysis).build());
        assertThat(decision.action())
                .as("draft=%s relation=%s change=%s", draft, relation, change)
                .isEqualTo(expected);
    }
}
