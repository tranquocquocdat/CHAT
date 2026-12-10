package io.marketplace.services.chat.client.ai.mapper;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.ai.response.component.*;
import io.marketplace.services.chat.client.ai.response.component.AiResponseBankResolution;
import io.marketplace.services.chat.client.ai.response.component.AiResponseCandidateFields;
import io.marketplace.services.chat.client.ai.response.component.AiResponseImage;
import io.marketplace.services.chat.common.constant.*;
import io.marketplace.services.chat.feature.topup.TopupAiFields;
import io.marketplace.services.chat.feature.transfer.TransferAiFields;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.AccountIdentifier;
import io.marketplace.services.chat.utils.PhoneNumbers;

import java.util.*;
import java.util.List;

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
                AiChangeType.fromValue(response.changeType()),
                response.promptAttack(),
                AiImageStatus.fromValue(response.imageStatus()));
    }

    public static TransferAiFields transfer(UnderstandResponse response) {
        AiResponseCandidateFields fields = response.fields();
        return TransferAiFields.builder()
                .bank(fields.bank())
                .accountNo(fields.accountNo())
                .amount(fields.amount())
                .reference(fields.reference())
                .build();
    }

    public static TopupAiFields topup(UnderstandResponse response) {
        AiResponseCandidateFields fields = response.fields();
        return new TopupAiFields(fields.phoneNumber(), fields.amount());
    }

    public static AiResponseQrTransfer qr(UnderstandResponse response, MessageRequest input) {
        AiResponseImage image = response.image();
        return input != null
                        && input.getImage() != null
                        && image != null
                        && AiImageStatus.fromValue(image.status()) == AiImageStatus.OK
                        && AiContract.QR_DECODED.equals(image.qrStatus())
                ? image.qrTransfer()
                : null;
    }

    public static List<AiResponseBankResolution> bankResolutions(UnderstandResponse response) {
        return response.bankResolutions();
    }

    public static boolean recipientUnspecified(UnderstandResponse response) {
        if (!response.fields().bank().isEmpty()
                || !response.fields().accountNo().isEmpty()
                || (response.image() != null && response.image().qrTransfer() != null)) {
            return false;
        }
        List<AiResponseBankResolution> banks = bankResolutions(response);
        if (banks.isEmpty()) {
            return true;
        }
        if (banks.size() != 1) {
            return false;
        }
        AiResponseBankResolution bank = banks.getFirst();
        return AiContract.BANK_NO_MATCH.equals(bank.status())
                && bank.bankCode() == null
                && bank.accountNo() == null
                && (bank.evidence() == null || bank.evidence().isEmpty());
    }

    public static boolean hasNewData(
            TaskType target, UnderstandResponse response, MessageRequest input) {
        AiResponseCandidateFields fields = response.fields();
        if (!fields.amount().isEmpty()) {
            return true;
        }
        if (target == TaskType.TOPUP) {
            return !fields.phoneNumber().isEmpty();
        }
        return !fields.bank().isEmpty()
                || !fields.accountNo().isEmpty()
                || !fields.reference().isEmpty()
                || qr(response, input) != null
                || bankResolutions(response).stream()
                        .anyMatch(bank -> bank.bankCode() != null || bank.accountNo() != null);
    }

    private static <T> T one(List<AiResponseCandidate<T>> candidates) {
        List<T> values =
                candidates.stream()
                        .map(AiResponseCandidate::value)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        return values.size() == 1 ? values.getFirst() : null;
    }

    public static String account(List<AiResponseCandidate<String>> candidates) {
        String value = one(candidates);
        return AccountIdentifier.normalize(value);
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
