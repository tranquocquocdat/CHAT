package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.client.ai.mapper.UnderstandRequestMapper;
import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.util.List;

class UnderstandRequestMapperTest {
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
                .doesNotContain("private-", "123456789", "Authorization", "beneficiary_ref");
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
