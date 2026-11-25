package vn.sacompay.chat.api;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.api.dto.*;

import java.util.List;

class ChatBlockTest {
    @Test
    void committedVersionRebuildsSnapshotsAndInteractiveBlocksWithoutMutatingTheProcessorOutcome() {
        var transfer =
                new ChatBlock.TransferSlip(
                        new TransferDraftView(
                                "transfer",
                                1,
                                "PENDING_INPUT",
                                null,
                                null,
                                null,
                                null,
                                500000L,
                                null,
                                List.of("bank")));
        var topup =
                new ChatBlock.TopupSlip(
                        new TopupDraftView(
                                "topup",
                                1,
                                "PENDING_INPUT",
                                "mobile.topup",
                                "0981234567",
                                null,
                                null,
                                50000L,
                                null,
                                0,
                                50000L,
                                List.of()));
        var options =
                new ChatBlock.Options(
                        "transfer", 1, "bank", List.of(new ChatBlock.Option("ref", "VCB", "bank")));
        var suggestions = new ChatBlock.AmountSuggestions("topup", 1, List.of(50000L), 50000L);
        assertThat(((ChatBlock.TransferSlip) transfer.withVersion(3)).draft().version())
                .isEqualTo(3);
        assertThat(((ChatBlock.TopupSlip) topup.withVersion(3)).draft().version()).isEqualTo(3);
        assertThat(((ChatBlock.Options) options.withVersion(3)).version()).isEqualTo(3);
        assertThat(((ChatBlock.AmountSuggestions) suggestions.withVersion(3)).version())
                .isEqualTo(3);
        assertThat(transfer.draft().version()).isEqualTo(1);
        assertThat(topup.draft().version()).isEqualTo(1);
        assertThat(options.version()).isEqualTo(1);
        assertThat(suggestions.version()).isEqualTo(1);
    }
}
