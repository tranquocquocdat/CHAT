package io.marketplace.services.chat.client.banking;

import static org.assertj.core.api.Assertions.assertThat;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidate;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidateFields;
import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.client.banking.response.Beneficiary;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.topup.TopupDraftUpdater;
import io.marketplace.services.chat.feature.topup.TopupProcessor;
import io.marketplace.services.chat.feature.topup.TopupReplyComposer;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftUpdater;
import io.marketplace.services.chat.feature.transfer.TransferProcessor;
import io.marketplace.services.chat.feature.transfer.TransferReplyComposer;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.service.validation.DraftActions;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

class DirectBankingClientsTest {
    @Test
    void matchingAndOptionsShareOneBeneficiarySnapshotPerTurn() {
        Fixtures directory = new Fixtures("legacy");
        AtomicInteger reads = new AtomicInteger();
        BankInfoClient accounts =
                customer -> List.of(new FundingAccountOption("source", "Account", 1000000));
        BeneClient bene =
                customer -> {
                    reads.incrementAndGet();
                    return List.of();
                };
        MessageService messages = TestServices.messages();
        TransferProcessor processor =
                new TransferProcessor(
                        directory,
                        accounts,
                        bene,
                        messages,
                        new DraftActions(messages),
                        new TransferDraftUpdater(directory),
                        new TransferReplyComposer(messages));
        UnderstandResponse response =
                UnderstandResponse.builder()
                        .fields(
                                AiResponseCandidateFields.builder()
                                        .amount(
                                                List.of(
                                                        new AiResponseCandidate<>(
                                                                500000L, "500k", "text")))
                                        .build())
                        .build();
        ProcessedTurn result =
                processor.process(
                        "customer",
                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                .text("transfer 500k"),
                        null,
                        response);
        assertThat(reads.get()).isEqualTo(1);
        assertThat(result.draft().progress().missingFields()).containsExactly("bank", "account_no");
    }

    @Test
    void transferConsumesAccountAndBeneDtosDirectlyWithTheAuthenticatedCustomer() {
        Fixtures directory = new Fixtures("legacy");
        AtomicReference<String> accountOwner = new AtomicReference<String>();
        AtomicReference<String> beneOwner = new AtomicReference<String>();
        BankInfoClient accounts =
                customer -> {
                    accountOwner.set(customer);
                    return List.of(
                            new FundingAccountOption(
                                    "external-source", "External account", 1000000));
                };
        BeneClient bene =
                customer -> {
                    beneOwner.set(customer);
                    return List.of(
                            new Beneficiary(
                                    "Chosen", new Recipient("970436", "0123456789", "Saved name")));
                };
        MessageService messages = TestServices.messages();
        TransferProcessor processor =
                new TransferProcessor(
                        directory,
                        accounts,
                        bene,
                        messages,
                        new DraftActions(messages),
                        new TransferDraftUpdater(directory),
                        new TransferReplyComposer(messages));
        UnderstandResponse response =
                UnderstandResponse.builder()
                        .fields(
                                AiResponseCandidateFields.builder()
                                        .amount(
                                                List.of(
                                                        new AiResponseCandidate<>(
                                                                500000L, "500k", "text")))
                                        .build())
                        .build();
        MessageRequest input =
                new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT).text("Chosen 500k");
        TransferDraftState draft =
                (TransferDraftState) processor.process("customer", input, null, response).draft();
        assertThat(accountOwner.get()).isEqualTo("customer");
        assertThat(beneOwner.get()).isEqualTo("customer");
        assertThat(draft.sourceAccount().ref()).isEqualTo("external-source");
        assertThat(draft.account()).isEqualTo("0123456789");
        assertThat(draft.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(draft.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void topupUsesTheDirectAccountBalanceInsteadOfAnAggregatedFixtureBalance() {
        Fixtures directory = new Fixtures("legacy");
        BankInfoClient accounts =
                customer -> List.of(new FundingAccountOption("external-source", "External", 0));
        MessageService messages = TestServices.messages();
        TopupProcessor processor =
                new TopupProcessor(
                        directory,
                        accounts,
                        messages,
                        new DraftActions(messages),
                        new TopupDraftUpdater(),
                        new TopupReplyComposer(messages));
        UnderstandResponse response =
                UnderstandResponse.builder()
                        .fields(
                                AiResponseCandidateFields.builder()
                                        .phoneNumber(
                                                List.of(
                                                        new AiResponseCandidate<>(
                                                                "0981234567",
                                                                "0981234567",
                                                                "text")))
                                        .amount(
                                                List.of(
                                                        new AiResponseCandidate<>(
                                                                100000L, "100k", "text")))
                                        .build())
                        .build();
        TopupDraftState draft =
                (TopupDraftState)
                        processor
                                .process(
                                        "customer",
                                        new MessageRequest(Json.id(), MessageRequest.TypeEnum.TEXT)
                                                .text("0981234567 100k"),
                                        null,
                                        response)
                                .draft();
        assertThat(draft.sourceAccount().ref()).isEqualTo("external-source");
        assertThat(draft.status()).isEqualTo("PENDING_INPUT");
        assertThat(draft.progress().missingFields()).isEmpty();
    }
}
