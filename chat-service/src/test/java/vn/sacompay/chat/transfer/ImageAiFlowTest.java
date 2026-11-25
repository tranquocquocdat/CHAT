package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.ChatPhase;
import vn.sacompay.chat.support.Json;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

class ImageAiFlowTest {
    final Json json = new Json(new ObjectMapper());
    final Fixtures fixtures = new Fixtures("legacy");

    @Test
    void everyImageCallsAiIncludingQrOnlyAndQrWithText() {
        for (boolean hasQr : List.of(false, true)) {
            for (String text : List.of("", "500k")) {
                var calls = new AtomicInteger();
                var qr =
                        hasQr
                                ? new VietQrDecoder.Decoded(
                                        "970436", "0123456789", 500000L, null, false)
                                : null;
                var input =
                        TestTransferProcessor.request(
                                Map.<String, Object>of(
                                        "type",
                                        "IMAGE",
                                        "text",
                                        text,
                                        "image",
                                        Map.of(
                                                "media_type",
                                                "image/png",
                                                "data_base64",
                                                "fixture")));
                var ai =
                        new AiClient(json, fixtures, "http://localhost:1", "demo", 50) {
                            @Override
                            public Answer understand(
                                    String turn,
                                    MessageRequest message,
                                    TaskDraft draft,
                                    VietQrDecoder.Decoded decoded) {
                                calls.incrementAndGet();
                                assertThat(message).isSameAs(input);
                                assertThat(decoded).isSameAs(qr);
                                return new Answer(
                                        new UnderstandResponse(
                                                1,
                                                "r",
                                                "transfer.domestic",
                                                "new",
                                                "fill",
                                                "vi",
                                                UnderstandResponse.CandidateFields.empty(),
                                                null,
                                                new UnderstandResponse.Image("OK", ""),
                                                null,
                                                null),
                                        null);
                            }
                        };
                var result =
                        new vn.sacompay.chat.application.ChatTurnProcessor(
                                        fixtures,
                                        ai,
                                        new TransferProcessor(fixtures),
                                        new vn.sacompay.chat.topup.MobileTopupProcessor(fixtures))
                                .process("demo-alice", "t", input, null, qr);
                assertThat(calls).as("hasQr=%s text=%s", hasQr, text).hasValue(1);
                if (hasQr)
                    assertThat(((TransferDraft) result.draft()).account()).isEqualTo("0123456789");
            }
        }
    }

    @Test
    void qrFallbackIsUsedOnlyAfterAttemptingAi() {
        var calls = new AtomicInteger();
        var ai =
                new AiClient(json, fixtures, "http://localhost:1", "demo", 50) {
                    @Override
                    public Answer understand(
                            String turn,
                            MessageRequest message,
                            TaskDraft draft,
                            VietQrDecoder.Decoded qr) {
                        calls.incrementAndGet();
                        return new Answer(null, "AI_TIMEOUT");
                    }
                };
        var result =
                new vn.sacompay.chat.application.ChatTurnProcessor(
                                fixtures,
                                ai,
                                new TransferProcessor(fixtures),
                                new vn.sacompay.chat.topup.MobileTopupProcessor(fixtures))
                        .process(
                                "demo-alice",
                                "t",
                                new MessageRequest(
                                        null,
                                        vn.sacompay.chat.support.MessageType.IMAGE,
                                        null,
                                        null,
                                        new ImageInput("image/png", null),
                                        null),
                                null,
                                new VietQrDecoder.Decoded(
                                        "970436", "0123456789", 500000L, null, false));
        assertThat(calls).hasValue(1);
        assertThat(result.draft().amount()).isEqualTo(500000L);
        assertThat(result.phase()).isEqualTo(ChatPhase.ENOUGH_INFO);
        assertThat(result.blocks()).anyMatch(block -> "TB-12".equals(DraftPresenter.code(block)));
    }
}
