package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.ChatPhase;
import vn.sacompay.chat.support.Json;

import java.util.*;

class ResponseMappingTest {
    final Json json = new Json(new ObjectMapper());
    final Fixtures fixtures = new Fixtures("legacy");
    final TransferProcessor processor = new TransferProcessor(fixtures, null);

    TransferDraft draft() {
        return processor.newDraft();
    }

    ChatBlock.Text text(ProcessedTurn result) {
        return text(result.blocks());
    }

    ChatBlock.Text text(TestTransferProcessor.Result result) {
        return text(result.blocks());
    }

    ChatBlock.Text text(List<ChatBlock> blocks) {
        return blocks.stream()
                .filter(ChatBlock.Text.class::isInstance)
                .map(ChatBlock.Text.class::cast)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void draftDoesNotEmbedBankCatalogEvenWhenResumingLegacyState() {
        var legacy = json.mapper.valueToTree(draft());
        ((com.fasterxml.jackson.databind.node.ObjectNode) legacy)
                .putArray("bank_options")
                .addObject()
                .put("code", "970436")
                .put("name", "Vietcombank");
        var d = json.mapper.convertValue(legacy, TransferDraft.class);
        var result = processor.render(d, new ArrayList<>());
        assertThat(json.mapper.valueToTree(result.draft()).has("bank_options")).isFalse();
        var block =
                result.blocks().stream()
                        .filter(b -> "transfer_draft".equals(b.type()))
                        .findFirst()
                        .orElseThrow();
        assertThat(json.mapper.valueToTree(block).path("draft").has("bank_options")).isFalse();
    }

    @Test
    void asksBankThenAccountThenAmountWithStableCopyCodesAndDefaultContent() {
        var d = draft();
        assertThat(text(processor.render(d, new ArrayList<>())).tbCode()).isEqualTo("TB-08");
        d.bank(processor.bank("970436"));
        assertThat(text(processor.render(d, new ArrayList<>())).tbCode())
                .isEqualTo("DEMO-ASK-ACCOUNT");
        d.account("0123456789");
        d.beneficiaryName("NGUYEN THI LAN");
        var result = processor.render(d, new ArrayList<>());
        assertThat(text(result).tbCode()).isEqualTo("DEMO-ASK-AMOUNT");
        assertThat(((TransferDraft) result.draft()).reference()).isEqualTo("Chuyen tien Sami");
        assertThat(result.draft().progress().fieldStates().amount()).isEqualTo("missing");
        assertThat(result.blocks()).anyMatch(b -> "amount_suggestions".equals(b.type()));
    }

    @Test
    void neverMarksReadyWithoutOfficialNameOrSourceAndUsesLookupRecoveryCopy() {
        var d = draft();
        d.bank(processor.bank("970436"));
        d.account("0999999999");
        d.amount(500000L);
        var result = processor.render(d, new ArrayList<>());
        assertThat(result.phase()).isEqualTo(ChatPhase.NEED_INFO);
        assertThat(text(result).tbCode()).isEqualTo("DEMO-LOOKUP-NOT-FOUND");
        assertThat(result.draft().progress().fieldStates().accountNo()).isEqualTo("error");
        processor.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        d.sourceAccount(null);
        assertThat(processor.render(d, new ArrayList<>()).phase()).isEqualTo(ChatPhase.NEED_INFO);
    }

    @Test
    void readyIncludesReviewGateAndNewRecipientWarningWithoutRetiredNotice() {
        var d = draft();
        processor.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        d.amount(500000L);
        d.recipientInContacts(false);
        var result = processor.render(d, new ArrayList<>());
        assertThat(result.phase()).isEqualTo(ChatPhase.ENOUGH_INFO);
        assertThat(result.draft().status()).isEqualTo("PENDING_CONFIRM");
        assertThat(result.draft().progress().missingFields()).isEmpty();
        assertThat(text(result).tbCode()).isEqualTo("TB-36");
        assertThat(result.blocks()).noneMatch(b -> "TB-30".equals(DraftPresenter.code(b)));
        assertThat(result.blocks())
                .anyMatch(
                        b ->
                                "TB-NEW-ACC-1".equals(DraftPresenter.code(b))
                                        && "warning".equals(((ChatBlock.Notice) b).level()));
        assertThat(json.mapper.valueToTree(result.blocks()).toString())
                .doesNotContain("action_button");
    }

    @Test
    void allSevenMissingCombinationsAskOnlyTheFirstMissingField() {
        for (int mask = 0; mask < 7; mask++) {
            var d = draft();
            if ((mask & 1) != 0) d.bank(processor.bank("970436"));
            if ((mask & 2) != 0) {
                d.account("0123456789");
                if ((mask & 1) != 0) d.beneficiaryName("NGUYEN THI LAN");
            }
            if ((mask & 4) != 0) d.amount(500000L);
            String expected =
                    (mask & 1) == 0
                            ? "TB-08"
                            : (mask & 2) == 0 ? "DEMO-ASK-ACCOUNT" : "DEMO-ASK-AMOUNT";
            var result = processor.render(d, new ArrayList<>());
            assertThat(text(result).tbCode()).as("mask %s", mask).isEqualTo(expected);
            assertThat(result.phase()).isEqualTo(ChatPhase.NEED_INFO);
            assertThat(result.blocks()).anyMatch(b -> "transfer_draft".equals(b.type()));
        }
    }

    TestTransferProcessor stub(Map<String, Object> fields) {
        AiClient ai =
                new AiClient(json, fixtures, "http://127.0.0.1:1", "demo", 100) {
                    @Override
                    public Answer understand(
                            String turn,
                            MessageRequest input,
                            TaskDraft previous,
                            VietQrDecoder.Decoded qr) {
                        return new Answer(
                                json.mapper.convertValue(
                                        json.node(
                                                json.write(
                                                        Map.of(
                                                                "intent",
                                                                "transfer.domestic",
                                                                "relation",
                                                                previous == null
                                                                        ? "new"
                                                                        : "continue",
                                                                "change_type",
                                                                "fill",
                                                                "fields",
                                                                fields))),
                                        vn.sacompay.chat.ai.dto.UnderstandResponse.class),
                                null);
                    }
                };
        return new TestTransferProcessor(fixtures, ai);
    }

    Map<String, Object> candidate(Object value, String evidence) {
        return Map.of("value", value, "evidence", evidence, "from", "text");
    }

    @Test
    void noContactMatchKeepsMoneyAndExplainsHowToEnterNewRecipient() {
        var p = stub(Map.of("amount", List.of(candidate(500000, "500k"))));
        var result =
                p.process(
                        "demo-empty",
                        "turn",
                        Map.of("type", "TEXT", "text", "Chuyển mẹ 500k"),
                        null,
                        null);
        assertThat(result.draft().amount()).isEqualTo(500000L);
        assertThat(text(result).tbCode()).isEqualTo("TB-08");
        assertThat(result.blocks())
                .anyMatch(b -> "DEMO-CONTACT-NOT-FOUND".equals(DraftPresenter.code(b)));
    }

    @Test
    void amountAmbiguityUsesScopedSelectionAndAcceptsOnlyChosenVerifiedValue() {
        var d = draft();
        processor.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        d.amount(100000L);
        var p =
                stub(
                        Map.of(
                                "amount",
                                List.of(candidate(500000, "500k"), candidate(600000, "600k"))));
        var ambiguous =
                p.process(
                        "demo-alice",
                        "turn",
                        Map.of("type", "TEXT", "text", "500k hoặc 600k"),
                        d,
                        null);
        assertThat(ambiguous.phase()).isEqualTo(ChatPhase.NEED_SELECTION);
        assertThat(ambiguous.draft().amount()).isNull();
        var block =
                ambiguous.blocks().stream()
                        .filter(ChatBlock.Options.class::isInstance)
                        .map(ChatBlock.Options.class::cast)
                        .findFirst()
                        .orElseThrow();
        var chosen = block.options().get(1);
        var action = Map.of("draft_id", d.draftId(), "version", 1, "option_ref", chosen.ref());
        var result =
                p.process(
                        "demo-alice",
                        "turn2",
                        Map.of("type", "ACTION", "action", action),
                        ambiguous.draft(),
                        null);
        assertThat(result.phase()).isEqualTo(ChatPhase.ENOUGH_INFO);
        assertThat(result.draft().amount()).isEqualTo(600000L);
        assertThat(result.blocks()).noneMatch(b -> "option_list".equals(b.type()));
    }

    @Test
    void qrAndContactReadyDraftsUseDocumentedOriginMessages() {
        var p = stub(Map.of("amount", List.of(candidate(500000, "500k"))));
        var fromContact =
                p.process(
                        "demo-alice",
                        "turn",
                        Map.of("type", "TEXT", "text", "Chuyển mẹ 500k"),
                        null,
                        null);
        assertThat(text(fromContact).tbCode()).isEqualTo("TB-03");
        var fromQr =
                p.process(
                        "demo-empty",
                        "qr",
                        Map.of("type", "IMAGE"),
                        null,
                        new VietQrDecoder.Decoded(
                                "970436", "0123456789", 500000L, "TIEN CHO", true));
        assertThat(text(fromQr).tbCode()).isEqualTo("TB-02");
        assertThat(fromQr.blocks()).anyMatch(b -> "TB-NEW-ACC-1".equals(DraftPresenter.code(b)));
        assertThat(fromQr.draft().origin()).isEqualTo("qr");
    }

    @Test
    void beneficiarySelectionCanInterruptAmountSelectionAndResumeItAfterward() {
        var amounts =
                stub(
                        Map.of(
                                "amount",
                                List.of(candidate(500000, "500k"), candidate(600000, "600k"))));
        var first =
                amounts.process(
                        "demo-duplicate",
                        "a",
                        Map.of("type", "TEXT", "text", "Chuyển 500k hoặc 600k"),
                        null,
                        null);
        var contacts = stub(Map.of());
        var second =
                contacts.process(
                        "demo-duplicate",
                        "b",
                        Map.of("type", "TEXT", "text", "mẹ"),
                        first.draft(),
                        null);
        assertThat(second.draft().optionField()).isNull();
        var options =
                second.blocks().stream()
                        .filter(ChatBlock.Options.class::isInstance)
                        .map(ChatBlock.Options.class::cast)
                        .findFirst()
                        .orElseThrow();
        var option = options.options().getFirst();
        var action =
                Map.of(
                        "draft_id",
                        second.draft().draftId(),
                        "version",
                        1,
                        "option_ref",
                        option.ref());
        var selected =
                contacts.process(
                        "demo-duplicate",
                        "c",
                        Map.of("type", "ACTION", "action", action),
                        second.draft(),
                        null);
        assertThat(selected.draft().beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(selected.draft().optionField()).isEqualTo("amount");
        assertThat(selected.phase()).isEqualTo(ChatPhase.NEED_SELECTION);
    }

    @Test
    void explicitDestinationCorrectionDoesNotClaimItCameFromContacts() {
        var previous = draft();
        processor.setRecipient(previous, fixtures.lookup("970436", "0123456789"));
        previous.origin("beneficiary");
        var p =
                stub(
                        Map.of(
                                "bank",
                                List.of(candidate("MB", "MB")),
                                "account_no",
                                List.of(candidate("0000123456", "0000123456")),
                                "amount",
                                List.of(candidate(500000, "500k"))));
        var result =
                p.process(
                        "demo-alice",
                        "c",
                        Map.of("type", "TEXT", "text", "đổi mẹ sang MB STK 0000123456 500k"),
                        previous,
                        null);
        assertThat(text(result).tbCode()).isEqualTo("TB-36");
        assertThat(result.blocks()).anyMatch(b -> "TB-NEW-ACC-1".equals(DraftPresenter.code(b)));
    }
}
