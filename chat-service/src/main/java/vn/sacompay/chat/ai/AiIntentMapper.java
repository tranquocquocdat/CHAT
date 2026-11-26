package vn.sacompay.chat.ai;

import vn.sacompay.chat.ai.dto.TopupAiFields;
import vn.sacompay.chat.ai.dto.TransferAiFields;
import vn.sacompay.chat.ai.dto.UnderstandResponse;

/**
 * Explicit candidate projection after ChatTurnProcessor routes on response.intent(). This mapper
 * preserves evidence/from; processors must verify candidates before updating a form. It does not
 * route, choose a candidate, resolve a recipient, or mutate a draft.
 */
public final class AiIntentMapper {
    private AiIntentMapper() {}

    /** transfer.domestic -> transfer candidate DTO. */
    public static TransferAiFields transfer(UnderstandResponse response) {
        var fields = response.fields();
        return new TransferAiFields(
                fields.bank(), fields.accountNo(), fields.amount(), fields.reference());
    }

    /** mobile.topup -> topup candidate DTO; transfer-only fields have no destination. */
    public static TopupAiFields topup(UnderstandResponse response) {
        var fields = response.fields();
        return new TopupAiFields(fields.phoneNumber(), fields.amount());
    }
}
