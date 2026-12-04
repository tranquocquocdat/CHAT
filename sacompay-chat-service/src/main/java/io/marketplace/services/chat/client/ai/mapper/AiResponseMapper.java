package io.marketplace.services.chat.client.ai.mapper;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.ai.response.component.*;
import io.marketplace.services.chat.common.constant.*;
import io.marketplace.services.chat.feature.topup.dto.TopupAiFields;
import io.marketplace.services.chat.feature.transfer.dto.TransferAiFields;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.PhoneNumbers;

import java.util.*;

/**
 * Mapping of the consumed AI response fields. No banking calls, draft mutation or workflow actions.
 */
public final class AiResponseMapper {
    private AiResponseMapper() {}

    public record Control(
            String intent,
            AiRelation relation,
            AiChangeType changeType,
            boolean promptAttack,
            AiImageStatus imageStatus) {}

    public static Control control(UnderstandResponse response) {
        return new Control(
                response.intent(),
                AiRelation.fromValue(response.relation()),
                AiChangeType.fromValue(response.change_type()),
                response.promptAttack(),
                AiImageStatus.fromValue(response.imageStatus()));
    }

    public static TransferAiFields transfer(UnderstandResponse response) {
        var fields = response.fields();
        return TransferAiFields.builder()
                .bank(fields.bank())
                .accountNo(fields.accountNo())
                .amount(fields.amount())
                .reference(fields.reference())
                .build();
    }

    public static TopupAiFields topup(UnderstandResponse response) {
        var fields = response.fields();
        return new TopupAiFields(fields.phoneNumber(), fields.amount());
    }

    /** Only the successfully decoded QR from this turn's original image can supply values. */
    public static AiResponseQrTransfer qr(UnderstandResponse response, MessageRequest input) {
        var image = response.image();
        return input != null
                        && input.getImage() != null
                        && image != null
                        && AiImageStatus.fromValue(image.status()) == AiImageStatus.OK
                        && AiContract.QR_DECODED.equals(image.qrStatus())
                ? image.qrTransfer()
                : null;
    }

    public static List<AiResponseBankResolution> bankResolutions(UnderstandResponse response) {
        return response.bank_resolutions();
    }

    /** An empty no_match contains no explicit recipient choice. */
    public static boolean recipientUnspecified(UnderstandResponse response) {
        if (!response.fields().bank().isEmpty()
                || !response.fields().accountNo().isEmpty()
                || (response.image() != null && response.image().qrTransfer() != null))
            return false;
        var banks = bankResolutions(response);
        if (banks.isEmpty()) return true;
        if (banks.size() != 1) return false;
        var bank = banks.getFirst();
        return AiContract.BANK_NO_MATCH.equals(bank.status())
                && bank.bankCode() == null
                && bank.account_no() == null
                && (bank.evidence() == null || bank.evidence().isEmpty());
    }

    /**
     * Data presence only; validity, recipient matching and policy remain in business processors.
     */
    public static boolean hasNewData(
            TaskType target, UnderstandResponse response, MessageRequest input) {
        var fields = response.fields();
        if (!fields.amount().isEmpty()) return true;
        if (target == TaskType.TOPUP) return !fields.phoneNumber().isEmpty();
        return !fields.bank().isEmpty()
                || !fields.accountNo().isEmpty()
                || !fields.reference().isEmpty()
                || qr(response, input) != null
                || bankResolutions(response).stream()
                        .anyMatch(bank -> bank.bankCode() != null || bank.account_no() != null);
    }

    private static <T> T one(List<AiResponseCandidate<T>> candidates) {
        var values =
                candidates.stream()
                        .map(AiResponseCandidate::value)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        return values.size() == 1 ? values.getFirst() : null;
    }

    public static String account(List<AiResponseCandidate<String>> candidates) {
        var value = one(candidates);
        return value == null ? null : value.replaceAll("[\\s-]", "");
    }

    public static Long amount(List<AiResponseCandidate<Long>> candidates) {
        return one(candidates);
    }

    public static String phone(List<AiResponseCandidate<String>> candidates) {
        return PhoneNumbers.normalize(one(candidates));
    }

    public static String reference(List<AiResponseCandidate<String>> candidates) {
        return one(candidates);
    }
}
