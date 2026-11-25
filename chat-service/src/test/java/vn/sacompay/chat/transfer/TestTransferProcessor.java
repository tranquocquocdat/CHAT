package vn.sacompay.chat.transfer;

import com.fasterxml.jackson.databind.ObjectMapper;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.support.ChatPhase;
import vn.sacompay.chat.support.MessageType;

import java.util.List;
import java.util.Map;

/** Test-only fixture decoding; production receives typed requests and task drafts. */
final class TestTransferProcessor extends TransferProcessor {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final AiClient ai;

    TestTransferProcessor(Fixtures fixtures, AiClient ai) {
        super(fixtures);
        this.ai = ai;
    }

    static MessageRequest request(Map<String, Object> input) {
        return MAPPER.convertValue(input, MessageRequest.class);
    }

    static TransferDraft draft(Object previous) {
        return previous == null
                ? null
                : previous instanceof TransferDraft typed
                        ? typed
                        : MAPPER.convertValue(previous, TransferDraft.class);
    }

    record Result(
            TransferDraft draft, ChatPhase phase, List<ChatBlock> blocks, boolean closeDraft) {}

    Result process(
            String owner,
            String turn,
            Map<String, Object> input,
            Object previous,
            VietQrDecoder.Decoded qr) {
        MessageRequest message = request(input);
        TransferDraft draft = draft(previous);
        var result =
                super.process(
                        owner,
                        message,
                        draft,
                        qr,
                        message.type() == MessageType.ACTION
                                ? null
                                : ai.understand(turn, message, draft, qr));
        return new Result(
                (TransferDraft) result.draft(),
                result.phase(),
                result.blocks(),
                result.closeDraft());
    }
}
