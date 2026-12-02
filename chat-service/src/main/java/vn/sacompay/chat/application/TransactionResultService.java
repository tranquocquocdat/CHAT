package vn.sacompay.chat.application;

import vn.sacompay.chat.generated.model.SendResponse;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.generated.model.UpdateDraftResultRequest;
import vn.sacompay.chat.api.request.*;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transaction.TransactionResultClient;

@Service
@RequiredArgsConstructor
public class TransactionResultService {
    private final ChatRepository repository;
    private final TransactionResultClient client;
    private final Json json;

    @org.springframework.beans.factory.annotation.Value("${chat.transaction.demo-enabled:false}")
    private boolean demoEnabled;

    public SendResponse sync(
            String chat, String draft, String customerId, UpdateDraftResultRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getExecutedVersion());
        if (request.getTransactionId() == null
                || request.getTransactionId().isBlank()
                || request.getTransactionId().length() > 128)
            throw ApiException.bad("transactionId is required (max 128 characters).");
        String hash = LifecycleRequests.hash(json, "UPDATE_RESULT", chat, draft, request);
        var replay = repository.resultReplay(chat, customerId, request.getRequestId(), hash);
        if (replay != null) return replay;
        var approved =
                repository.executedSnapshot(chat, customerId, draft, request.getExecutedVersion());
        var type =
                java.util.Arrays.stream(TaskType.values())
                        .filter(t -> t.code().equals(approved.getTaskType()))
                        .findFirst()
                        .orElseThrow();
        var linked =
                repository.linkedResult(
                        chat,
                        draft,
                        request.getExecutedVersion(),
                        type.code() + ":" + request.getTransactionId());
        if (linked != null) return linked;
        vn.sacompay.chat.transaction.VerifiedTransactionResult verified;
        try {
            if (demoEnabled
                    && request.getTransactionId()
                            .matches(
                                    "DEMO-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                verified =
                        new vn.sacompay.chat.transaction.VerifiedTransactionResult(
                                customerId,
                                request.getTransactionId(),
                                vn.sacompay.chat.transaction.TransactionDetails.from(approved),
                                "SUCCEEDED",
                                java.time.Instant.now().toString(),
                                true);
            } else verified = client.lookup(type, request.getTransactionId());
        } catch (ApiException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new ApiException(
                    503,
                    "RESULT_LOOKUP_UNAVAILABLE",
                    "Unable to verify the transaction result.",
                    true);
        }
        try {
            return repository.commitResult(chat, customerId, draft, request, hash, verified);
        } catch (org.springframework.dao.DataIntegrityViolationException conflict) {
            linked =
                    repository.linkedResult(
                            chat,
                            draft,
                            request.getExecutedVersion(),
                            type.code() + ":" + request.getTransactionId());
            if (linked != null) return linked;
            throw conflict;
        }
    }
}
