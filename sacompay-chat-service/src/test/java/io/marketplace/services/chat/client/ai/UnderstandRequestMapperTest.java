package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.client.ai.mapper.UnderstandRequestMapper;
import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.util.List;

class UnderstandRequestMapperTest {
    @Test
    void fullSendsAmountOptionsOnlyUntilAnAmountIsSelectedAndSkipsResultCards() {
        var full = new UnderstandRequestMapper(List.of("mobile.topup", "unknown"));
        var topup = TopupDraftState.builder().amountOptions(List.of(100000L, 200000L)).build();
        topup.progress().missingFields(List.of("amount"));
        var state = full.map("t", text(), topup).taskState();
        assertThat(state.lastQuestion().options()).hasSize(2);
        assertThat(state.lastQuestion().options().getFirst().index()).isEqualTo(1);
        assertThat(state.lastQuestion().options().getFirst().ref()).isEqualTo("100000");
        topup.amount(200000L);
        assertThat(full.map("t", text(), topup).taskState().lastQuestion().options()).isEmpty();
        var result =
                new ChatMessage(
                                "result",
                                ChatMessage.RoleEnum.TRANSFER_SYSTEM,
                                "2026-12-08T00:00:00Z",
                                null)
                        .text("private-transaction");
        assertThat(full.map("t", text(), null, List.of(result)).history().turns()).isEmpty();
        var imageInput =
                new MessageRequest("i", MessageRequest.TypeEnum.IMAGE)
                        .image(new ImageInput(ImageInput.MediaTypeEnum.IMAGE_PNG, "aW1hZ2U="));
        assertThat(full.map("t", imageInput, topup).message().image().dataBase64())
                .isEqualTo("aW1hZ2U=");
    }

    @Test
    void fullSendsTypedAmountReferenceAndHistoryWithoutSavedBeneficiaryValues() {
        var full = new UnderstandRequestMapper(List.of("transfer.domestic", "unknown"));
        var draft =
                TransferDraftState.builder()
                        .draftId("private-draft")
                        .bank(new BankInfo("private-bank", "private-bank-name"))
                        .account("private-account")
                        .beneficiaryName("private-recipient")
                        .sourceAccount(new FundingAccount("private-source", "private-display"))
                        .amount(100000L)
                        .reference("groceries")
                        .build();
        draft.progress().lastQuestion("Check private-account for private-recipient");
        var previous =
                List.of(
                        new ChatMessage(
                                        "u",
                                        ChatMessage.RoleEnum.USER,
                                        "2026-12-08T00:00:00Z",
                                        null)
                                .text("transfer 100k"),
                        new ChatMessage(
                                        "s",
                                        ChatMessage.RoleEnum.SAMI,
                                        "2026-12-08T00:00:01Z",
                                        ChatMapper.draft(draft))
                                .text("private-recipient private-account"));
        var request = full.map("turn", text(), draft, previous);
        var tree = new ObjectMapper().valueToTree(request);
        assertThat(tree.at("/task_state/fields/amount/value").asLong()).isEqualTo(100000);
        assertThat(tree.at("/task_state/fields/reference/value").asString()).isEqualTo("groceries");
        assertThat(tree.at("/task_state/fields/bank/value").isMissingNode()).isTrue();
        assertThat(request.history().turns()).hasSize(2);
        assertThat(request.history().turns().getFirst().role()).isEqualTo("user");
        assertThat(request.history().turns().getLast().draftSummary())
                .contains("100000", "PENDING_INPUT");
        assertThat(tree.toString())
                .doesNotContain("private-", "beneficiaryOptions", "source_accounts");
    }

    @Test
    void defaultMapperAlwaysIncludesHistoryPhoneAndNumericAmount() {
        var topup = TopupDraftState.builder().phoneNumber("0901234567").amount(100000L).build();
        var previous =
                List.of(
                        new ChatMessage(
                                        "u",
                                        ChatMessage.RoleEnum.USER,
                                        "2026-12-08T00:00:00Z",
                                        null)
                                .text("topup"));
        var request = mapper.map("t", text(), topup, previous);
        assertThat(request.history().turns()).hasSize(1);
        assertThat(
                        new ObjectMapper()
                                .valueToTree(request)
                                .at("/task_state/fields/amount/value")
                                .isMissingNode())
                .isFalse();
        var full = new UnderstandRequestMapper(List.of("mobile.topup", "unknown"));
        var result = new ObjectMapper().valueToTree(full.map("t", text(), topup, previous));
        assertThat(result.at("/task_state/fields/phone_number/value").asString())
                .isEqualTo("0901234567");
        assertThat(result.at("/task_state/fields/amount/value").isIntegralNumber()).isTrue();
        assertThat(full.map("t", text(), null, previous).taskState()).isNull();
        assertThat(full.map("t", text(), null, previous).history().turns()).hasSize(1);
    }

    private final UnderstandRequestMapper mapper = new UnderstandRequestMapper();

    private MessageRequest text() {
        return new MessageRequest("client", MessageRequest.TypeEnum.TEXT)
                .text("500k")
                .language(null)
                .image(null);
    }

    @Test
    void requestContainsOnlyPermittedDraftContextAndNoBankingValues() throws Exception {
        var draft =
                TransferDraftState.builder()
                        .draftId("private-draft-id")
                        .sourceAccount(new FundingAccount("private-source", "private-display"))
                        .bank(new BankInfo("private-bank", "private-bank-name"))
                        .account("private-account")
                        .beneficiaryName("private-recipient")
                        .amount(123456789L)
                        .build();
        draft.progress().missingFields(List.of("amount")).lastQuestion("How much?");
        var request = mapper.map("turn-1", text(), draft);
        assertThat(request.requestId()).isNotBlank();
        assertThat(request.turnId()).isEqualTo("turn-1");
        assertThat(request.language()).isEqualTo("vi");
        assertThat(request.intentsEnabled())
                .containsExactly("transfer.domestic", "mobile.topup", "unknown");
        assertThat(request.taskState().lastQuestion().askedFields()).containsExactly("amount");
        assertThat(request.taskState().fields().amount().state()).isEqualTo("filled");
        assertThat(request.history().turns()).isEmpty();
        assertThat(new ObjectMapper().writeValueAsString(request))
                .doesNotContain("private-", "Authorization", "beneficiary_ref");
        assertThat(request.taskState().fields().amount().value()).isEqualTo(123456789L);
    }

    @Test
    void statusAndAskedFieldsProvideMinimalContinuationContext() {
        var draft = TransferDraftState.builder().status("PENDING_CONFIRM").version(3).build();
        draft.progress().missingFields(List.of("bank", "account_no", "amount"));
        var state = mapper.map("t", text(), draft).taskState();
        assertThat(state.phase()).isEqualTo("NEED_CONFIRMATION");
        assertThat(state.draftVersion()).isEqualTo(3);
        assertThat(state.lastQuestion().askedFields())
                .containsExactly("amount", "account_no", "bank");
        assertThat(state.lastQuestion().options()).isEmpty();
        draft.status("PENDING_INPUT");
        state = mapper.map("t", text(), draft).taskState();
        assertThat(state.phase()).isEqualTo("NEED_INFORMATION");
        assertThat(state.fields().bank().state()).isEqualTo("missing");
        assertThat(state.missing()).containsExactly("bank", "account_no", "amount");
    }

    @Test
    void imageIsForwardedAsIsWithoutLocalQrDataOrInventedContext() throws Exception {
        var input =
                new MessageRequest("i", MessageRequest.TypeEnum.IMAGE)
                        .text(null)
                        .language("en")
                        .image(
                                new ImageInput(
                                        ImageInput.MediaTypeEnum.fromValue("image/png"),
                                        "aW1hZ2U="));
        var request = mapper.map("t", input, null);
        assertThat(request.taskState()).isNull();
        assertThat(request.language()).isEqualTo("en");
        assertThat(request.message().text()).isEmpty();
        assertThat(request.message().image().imageId()).isNotBlank();
        assertThat(request.message().image().mediaType()).isEqualTo("image/png");
        assertThat(request.message().image().dataBase64()).isEqualTo("aW1hZ2U=");
        var image = new ObjectMapper().valueToTree(request).path("message").path("image");
        assertThat(image.has("qr")).isFalse();
        assertThat(image.propertyNames().iterator())
                .toIterable()
                .containsExactlyInAnyOrder("image_id", "media_type", "data_base64");
    }
}
