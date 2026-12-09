package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.Config;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.HistoryPage;
import io.marketplace.services.chat.model.api.OpenChatResponse;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransferDraft;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Arrays;
import java.util.List;

class GeneratedResponseContractTest {
    private final Json json = new Json(new ObjectMapper());

    @Test
    void generatedResponsesPreserveTheExistingJsonIncludingNullDraftAndMissingFields() {
        FundingAccount source = new FundingAccount("source-demo", "Demo source");
        BankInfo bank = new BankInfo("970436", "VCB");
        List<DraftView> drafts =
                Arrays.asList(
                        null,
                        new TransferDraft(
                                        "transfer",
                                        1,
                                        "PENDING_INPUT",
                                        "transfer.domestic",
                                        List.of("amount"))
                                .sourceAccount(ChatMapper.source(null))
                                .targetBank(ChatMapper.bank(null))
                                .targetAccount(null)
                                .beneficiaryName(null)
                                .amount(null)
                                .transferContent(null)
                                .beneficiaryOptions(List.of()),
                        new TransferDraft(
                                        "transfer",
                                        2,
                                        "PENDING_CONFIRM",
                                        "transfer.domestic",
                                        List.of())
                                .sourceAccount(ChatMapper.source(source))
                                .targetBank(ChatMapper.bank(bank))
                                .targetAccount("001234")
                                .beneficiaryName("DEMO NAME")
                                .amount(500000L)
                                .transferContent("Demo")
                                .beneficiaryOptions(List.of()),
                        new TopupDraft(
                                        "topup",
                                        1,
                                        "PENDING_INPUT",
                                        "mobile.topup",
                                        (long) (0),
                                        List.of("amount"))
                                .phoneNumber(null)
                                .providerCode(null)
                                .providerName(null)
                                .amount(null)
                                .sourceAccount(ChatMapper.source(null))
                                .totalAmount(null)
                                .amountOptions(List.of())
                                .defaultAmount(null),
                        new TopupDraft(
                                        "topup",
                                        2,
                                        "PENDING_CONFIRM",
                                        "mobile.topup",
                                        (long) (0),
                                        List.of())
                                .phoneNumber("0981234567")
                                .providerCode("VTT")
                                .providerName("Viettel")
                                .amount(50000L)
                                .sourceAccount(ChatMapper.source(source))
                                .totalAmount(50000L)
                                .amountOptions(List.of())
                                .defaultAmount(null));
        for (DraftView draft : drafts) {
            ChatMessage message =
                    ChatMapper.message(
                            "message",
                            RoleEnum.SAMI,
                            "2026-11-30T00:00:00Z",
                            "Demo",
                            null,
                            draft,
                            null);
            SendResponse response = new SendResponse("chat", List.of(message));
            assertThat(
                            json.node(
                                    json.write(
                                            json.mapper.readValue(
                                                    json.write(response), SendResponse.class))))
                    .isEqualTo(json.node(json.write(response)));
            HistoryPage history = new HistoryPage(List.of(message), null, false);
            assertThat(
                            json.node(
                                    json.write(
                                            json.mapper.readValue(
                                                    json.write(history), HistoryPage.class))))
                    .isEqualTo(json.node(json.write(history)));
        }
    }

    @Test
    void generatedOpeningPreservesConfigAndGreetingWithoutAddingOptionalNullKeys() {
        ChatMessage greeting =
                ChatMapper.message(
                        "greeting",
                        RoleEnum.SAMI,
                        "2026-11-30T00:00:00Z",
                        "Hello",
                        null,
                        null,
                        null);
        OpenChatResponse response =
                new OpenChatResponse("chat", List.of(greeting), new Config(true, 2097152, 500));
        JsonNode actual =
                json.node(
                        json.write(
                                json.mapper.readValue(
                                        json.write(response), OpenChatResponse.class)));
        assertThat(actual).isEqualTo(json.node(json.write(response)));
        assertThat(actual.path("messages").path(0).has("draft")).isTrue();
        assertThat(actual.path("messages").path(0).has("attachment")).isFalse();
    }
}
