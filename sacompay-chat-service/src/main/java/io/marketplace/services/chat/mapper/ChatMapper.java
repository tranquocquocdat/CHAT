package io.marketplace.services.chat.mapper;

import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.feature.transfer.support.BeneficiaryOptions;
import io.marketplace.services.chat.model.api.*;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import tools.jackson.databind.DeserializationFeature;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ChatMapper {
    private final Json json;

    public ChatMessageEntity messageEntity(String chatId, ChatMessage message) {
        return ChatMessageEntity.builder()
                .chatId(chatId)
                .messageId(message.getMessageId())
                .createdAt(Instant.parse(message.getCreatedAt()).toEpochMilli())
                .bodyJson(json.write(message))
                .build();
    }

    public TaskDraftEntity draftEntity(String chatId, TaskDraft draft) {
        return TaskDraftEntity.builder()
                .draftId(draft.draftId())
                .chatId(chatId)
                .version(draft.version())
                .taskType(draft.taskType().code())
                .bodyJson(json.write(draft))
                .build();
    }

    public TaskDraft readDraft(TaskDraftEntity row) {
        if (row == null) {
            return null;
        }
        return switch (row.getTaskType()) {
            case AiContract.INTENT_TRANSFER -> read(row.getBodyJson(), TransferDraftState.class);
            case AiContract.INTENT_TOPUP -> read(row.getBodyJson(), TopupDraftState.class);
            default -> throw new IllegalStateException("Unknown stored draft task type");
        };
    }

    public ChatMessage message(ChatMessageEntity row) {
        ChatMessage result = message(row.getBodyJson());
        result.setMessageId(row.getMessageId());
        result.setCreatedAt(Instant.ofEpochMilli(row.getCreatedAt()).toString());
        return result;
    }

    public ChatMessage message(String stored) {
        return normalize(read(stored, ChatMessage.class));
    }

    public SendResponse replay(String stored) {
        SendResponse result = read(stored, SendResponse.class);
        result.getMessages().forEach(ChatMapper::normalize);
        return result;
    }

    private static ChatMessage normalize(ChatMessage message) {
        if (message.getRole() == ChatMessage.RoleEnum.USER) {
            message.setDraft(null);
        } else if (message.getDraft() instanceof TransferDraft draft) {
            if (draft.getMissingFields() == null) {
                draft.setMissingFields(List.of());
            }
            if (draft.getBeneficiaryOptions() == null) {
                draft.setBeneficiaryOptions(List.of());
            }
        } else if (message.getDraft() instanceof TopupDraft draft) {
            if (draft.getMissingFields() == null) {
                draft.setMissingFields(List.of());
            }
            if (draft.getFee() == null) {
                draft.setFee(0L);
            }
            if (draft.getAmountOptions() == null) {
                draft.setAmountOptions(List.of());
            }
            if (draft.getDefaultAmount() != null
                    && !draft.getAmountOptions().contains(draft.getDefaultAmount())) {
                draft.setDefaultAmount(null);
            }
        }
        return message;
    }

    private <T> T read(String stored, Class<T> type) {
        try {
            return json.mapper
                    .readerFor(type)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(stored);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid stored chat JSON", e);
        }
    }

    public static ChatMessage message(
            String id,
            ChatMessage.RoleEnum role,
            String createdAt,
            String text,
            Attachment attachment,
            DraftView draft,
            TransactionReceipt transaction) {
        return new ChatMessage(id, role, createdAt, draft)
                .text(text)
                .attachment(attachment)
                .transaction(transaction);
    }

    public static DraftView draft(TaskDraft value) {
        if (value instanceof TransferDraftState d) {
            return new TransferDraft(
                            d.draftId(),
                            d.version(),
                            d.status(),
                            d.taskType().code(),
                            List.copyOf(d.progress().missingFields()))
                    .sourceAccount(source(d.sourceAccount()))
                    .targetBank(bank(d.bank()))
                    .targetAccount(d.account())
                    .beneficiaryName(d.beneficiaryName())
                    .amount(d.amount())
                    .transferContent(d.reference())
                    .beneficiaryOptions(BeneficiaryOptions.copy(d.beneficiaryOptions()));
        }
        var d = (TopupDraftState) value;
        List<Long> options = d.amountOptions() == null ? List.of() : List.copyOf(d.amountOptions());
        Long defaultAmount =
                d.defaultAmount() != null && options.contains(d.defaultAmount())
                        ? d.defaultAmount()
                        : null;
        return new TopupDraft(
                        d.draftId(),
                        d.version(),
                        d.status(),
                        d.taskType().code(),
                        d.fee(),
                        List.copyOf(d.progress().missingFields()))
                .phoneNumber(d.phoneNumber())
                .providerCode(d.providerCode())
                .providerName(d.providerName())
                .amount(d.amount())
                .sourceAccount(source(d.sourceAccount()))
                .totalAmount(d.totalAmount())
                .amountOptions(options)
                .defaultAmount(defaultAmount);
    }

    public static TaskDraft fromSnapshot(DraftView view) {
        if (view instanceof TransferDraft d) {
            return TransferDraftState.builder()
                    .draftId(d.getDraftId())
                    .version(d.getVersion())
                    .status(d.getStatus())
                    .sourceAccount(storedSource(d.getSourceAccount()))
                    .bank(
                            d.getTargetBank() == null
                                    ? null
                                    : new BankInfo(
                                            d.getTargetBank().getCode(),
                                            d.getTargetBank().getName()))
                    .account(d.getTargetAccount())
                    .beneficiaryName(d.getBeneficiaryName())
                    .amount(d.getAmount())
                    .reference(d.getTransferContent())
                    .build();
        }
        var d = (TopupDraft) view;
        return TopupDraftState.builder()
                .draftId(d.getDraftId())
                .version(d.getVersion())
                .status(d.getStatus())
                .sourceAccount(storedSource(d.getSourceAccount()))
                .phoneNumber(d.getPhoneNumber())
                .providerCode(d.getProviderCode())
                .providerName(d.getProviderName())
                .amount(d.getAmount())
                .fee(d.getFee())
                .totalAmount(d.getTotalAmount())
                .build();
    }

    public static TransactionReceipt transaction(
            DraftView approved, VerifiedTransactionResult result) {
        Long amount =
                approved instanceof TransferDraft transfer
                        ? transfer.getAmount()
                        : ((TopupDraft) approved).getAmount();
        return new TransactionReceipt(
                draftId(approved),
                version(approved),
                TransactionReceipt.TaskTypeEnum.fromValue(approved.getTaskType()),
                result.transactionId(),
                TransactionReceipt.StatusEnum.fromValue(result.status()),
                amount,
                result.completedAt() == null
                        ? null
                        : OffsetDateTime.parse(result.completedAt())
                                .withOffsetSameInstant(ZoneOffset.UTC));
    }

    public static SourceAccount source(FundingAccount source) {
        return source == null ? null : new SourceAccount(source.ref(), source.display());
    }

    public static Bank bank(BankInfo bank) {
        return bank == null ? null : new Bank(bank.code(), bank.name());
    }

    public static FundingAccount storedSource(SourceAccount source) {
        return source == null ? null : new FundingAccount(source.getRef(), source.getDisplay());
    }

    public static String draftId(DraftView draft) {
        return draft instanceof TransferDraft d
                ? d.getDraftId()
                : ((TopupDraft) draft).getDraftId();
    }

    public static int version(DraftView draft) {
        return draft instanceof TransferDraft d
                ? d.getVersion()
                : ((TopupDraft) draft).getVersion();
    }

    public static String status(DraftView draft) {
        return draft instanceof TransferDraft d ? d.getStatus() : ((TopupDraft) draft).getStatus();
    }
}
