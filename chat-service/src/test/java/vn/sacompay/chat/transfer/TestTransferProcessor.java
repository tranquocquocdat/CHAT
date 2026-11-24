package vn.sacompay.chat.transfer;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;

import java.util.Map;

/** Test-only bridge: production calls AI solely from ChatTurnProcessor. */
final class TestTransferProcessor extends TransferProcessor {
    private final AiClient ai;

    TestTransferProcessor(Fixtures fixtures, AiClient ai) {
        super(fixtures);
        this.ai = ai;
    }

    ProcessedTurn process(
            String owner,
            String turn,
            Map<String, Object> input,
            Map<String, Object> previous,
            VietQrDecoder.Decoded qr) {
        return super.process(
                owner,
                input,
                previous,
                qr,
                "ACTION".equals(input.get("type"))
                        ? null
                        : ai.understand(turn, input, previous, qr));
    }
}
