package io.marketplace.services.chat.repository;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.ChatSessionEntity;
import io.marketplace.services.chat.entity.ChatTurnEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.HistoryPage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.repository.ChatTurnRepository.StartedTurn;
import io.marketplace.services.chat.service.ConversationHistoryService;
import io.marketplace.services.chat.utils.Json;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;

@SpringBootTest(
        properties =
                "spring.datasource.url=jdbc:h2:mem:jpa-persistence;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"local", "h2"})
class JpaPersistenceTest {
    @Test
    void aiHistoryContainsTwoPreviousTurnsInOrderAndExcludesCurrentAndOtherOwners() {
        String chat = repository.open("history-owner", "0901234567").getChatId();
        for (int i = 0; i < 3; i++) {
            StartedTurn start =
                    chatTurnRepository.start(
                            chat, "history-owner", text("history-" + i, "user-" + i), "h" + i);
            chatTurnRepository.finish(
                    chat,
                    "history-owner",
                    start,
                    ProcessedTurn.builder().text("sami-" + i).build());
        }
        StartedTurn current =
                chatTurnRepository.start(
                        chat, "history-owner", text("current", "current-text"), "current-hash");
        List<ChatMessage> history = historyService.load(chat, "history-owner", current.user());
        assertThat(history)
                .extracting(ChatMessage::getText)
                .containsExactly("user-1", "sami-1", "user-2", "sami-2");
        assertThatThrownBy(() -> historyService.load(chat, "another-owner", current.user()))
                .isInstanceOf(ApiException.class);
    }

    @MockitoBean TransactionResultClient transactionResultClient;

    @Autowired ChatSessionJpaRepository sessions;
    @Autowired ChatMessageJpaRepository messages;
    @Autowired ChatTurnJpaRepository turns;
    @Autowired PlatformTransactionManager manager;
    @Autowired TaskDraftJpaRepository drafts;
    @Autowired ChatRepository repository;
    @Autowired ChatTurnRepository chatTurnRepository;
    @Autowired ConversationHistoryService historyService;
    @Autowired Json json;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory entityManagerFactory;

    private MessageRequest text(String client, String value) {
        return new MessageRequest(client, MessageRequest.TypeEnum.TEXT)
                .text(value)
                .language(null)
                .image(null);
    }

    @Test
    void historyAndReplayDoNotLoadTheCurrentDraft() {
        String chat = repository.open("owner", "0901234567").getChatId();
        StartedTurn started =
                chatTurnRepository.start(chat, "owner", text("read-only", "transfer"), "read-hash");
        SendResponse response =
                chatTurnRepository.finish(
                        chat,
                        "owner",
                        started,
                        ProcessedTurn.builder()
                                .draft(
                                        TransferDraftState.builder()
                                                .draftId(Json.id())
                                                .amount(500000L)
                                                .build())
                                .text("Review")
                                .build());
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean enabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            HistoryPage history = repository.history(chat, "owner", 20, null);
            assertThat(history.getItems().getLast()).isEqualTo(response.getMessages().getLast());
            assertThat(
                            statistics
                                    .getEntityStatistics(TaskDraftEntity.class.getName())
                                    .getLoadCount())
                    .as("current draft loads while reading history")
                    .isZero();

            statistics.clear();
            assertThat(chatTurnRepository.replay(chat, "owner", "read-only", "read-hash"))
                    .isEqualTo(response);
            assertThat(
                            statistics
                                    .getEntityStatistics(TaskDraftEntity.class.getName())
                                    .getLoadCount())
                    .as("current draft loads while replaying a completed turn")
                    .isZero();
        } finally {
            statistics.setStatisticsEnabled(enabled);
        }
    }

    @Test
    void everySamiSnapshotReflectsThePersistedCurrentDraftIncludingFailureAndClosure() {
        String chat = repository.open("owner", "0901234567").getChatId();
        StartedTurn first =
                chatTurnRepository.start(chat, "owner", text("first", "transfer"), "first-hash");
        TransferDraftState draft =
                TransferDraftState.builder().draftId(Json.id()).amount(500000L).build();
        SendResponse response =
                chatTurnRepository.finish(
                        chat,
                        "owner",
                        first,
                        ProcessedTurn.builder().draft(draft).text("Review").build());
        DraftView snapshot = response.getMessages().getLast().getDraft();
        assertThat(ChatMapper.version(snapshot)).isEqualTo(1);
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId())
                .isEqualTo(draft.draftId());

        StartedTurn failure =
                chatTurnRepository.start(chat, "owner", text("failure", "error"), "error-hash");
        SendResponse retained =
                chatTurnRepository.finish(
                        chat,
                        "owner",
                        failure,
                        ProcessedTurn.builder().draft(null).text("Try again").build());
        assertThat(retained.getMessages().getLast().getDraft()).isEqualTo(snapshot);
        assertThat(drafts.findById(draft.draftId()).orElseThrow().getVersion()).isEqualTo(1);

        StartedTurn close =
                chatTurnRepository.start(chat, "owner", text("close", "cancel"), "close-hash");
        SendResponse closed =
                chatTurnRepository.finish(
                        chat,
                        "owner",
                        close,
                        ProcessedTurn.builder()
                                .draft(null)
                                .text("Cancelled")
                                .closeDraft(true)
                                .build());
        assertThat(closed.getMessages().getLast().getDraft()).isNull();
        assertThat(json.node(json.write(closed)).path("messages").get(1).has("draft")).isTrue();
        assertThat(chatTurnRepository.replay(chat, "owner", "close", "close-hash"))
                .isEqualTo(closed);
        assertThat(repository.history(chat, "owner", 20, null).getItems().getLast().getDraft())
                .isNull();
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId()).isNull();
        TaskDraftEntity storedDraft = drafts.findById(draft.draftId()).orElseThrow();
        assertThat(storedDraft.getVersion()).isEqualTo(2);
        assertThat(json.node(storedDraft.getBodyJson()).path("status").asString())
                .isEqualTo("CLOSED");
    }

    @Test
    void expiredAttemptIsReclaimedOnceAndALateWorkerCannotWriteOrDuplicateHistory() {
        String chat = repository.open("owner", "0901234567").getChatId();
        MessageRequest payload = text("retry", "transfer");
        StartedTurn old = chatTurnRepository.start(chat, "owner", payload, "hash");
        jdbc.update("UPDATE chat_turn SET deadline=0 WHERE turn_id=?", old.turnId());
        StartedTurn reclaimed = chatTurnRepository.start(chat, "owner", payload, "hash");
        ProcessedTurn result =
                ProcessedTurn.builder()
                        .draft(TransferDraftState.builder().draftId(Json.id()).build())
                        .text("Review")
                        .build();
        assertThatThrownBy(() -> chatTurnRepository.finish(chat, "owner", old, result))
                .isInstanceOf(ApiException.class);
        SendResponse response = chatTurnRepository.finish(chat, "owner", reclaimed, result);
        assertThat(chatTurnRepository.replay(chat, "owner", "retry", "hash")).isEqualTo(response);
        assertThat(chatTurnRepository.start(chat, "owner", payload, "hash").replay())
                .isEqualTo(response);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_turn WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=?",
                                Integer.class,
                                chat))
                .isEqualTo(3);
    }

    @Test
    void replacementDraftWithSameVersionFencesBothCompletionAndTakeover() {
        String chat = repository.open("owner", "0901234567").getChatId();
        StartedTurn first =
                chatTurnRepository.start(chat, "owner", text("first", "transfer"), "first-hash");
        chatTurnRepository.finish(
                chat,
                "owner",
                first,
                ProcessedTurn.builder()
                        .draft(TransferDraftState.builder().draftId(Json.id()).build())
                        .text("Review")
                        .build());
        MessageRequest payload = text("stale", "500k");
        StartedTurn stale = chatTurnRepository.start(chat, "owner", payload, "stale-hash");
        TransferDraftState replacement = TransferDraftState.builder().draftId(Json.id()).build();
        drafts.saveAndFlush(
                new TaskDraftEntity(
                        replacement.draftId(),
                        chat,
                        1,
                        json.write(replacement),
                        "transfer.domestic"));
        sessions.pointToDraft(chat, replacement.draftId());
        assertThatThrownBy(
                        () ->
                                chatTurnRepository.finish(
                                        chat,
                                        "owner",
                                        stale,
                                        ProcessedTurn.builder()
                                                .draft(stale.draft())
                                                .text("Late")
                                                .build()))
                .isInstanceOf(ApiException.class);
        jdbc.update("UPDATE chat_turn SET deadline=0 WHERE turn_id=?", stale.turnId());
        assertThatThrownBy(() -> chatTurnRepository.start(chat, "owner", payload, "stale-hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.05"));
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId())
                .isEqualTo(replacement.draftId());
    }

    @Test
    void failedTurnCannotBeReclaimedAndPayloadReuseCannotChangeACompletedTurn() {
        String chat = repository.open("owner", "0901234567").getChatId();
        MessageRequest payload = text("failed", "transfer");
        StartedTurn started = chatTurnRepository.start(chat, "owner", payload, "hash");
        jdbc.update(
                "UPDATE chat_turn SET state='FAILED',deadline=0 WHERE turn_id=?", started.turnId());
        assertThatThrownBy(() -> chatTurnRepository.start(chat, "owner", payload, "hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.04"));
        assertThatThrownBy(() -> chatTurnRepository.replay(chat, "owner", "failed", "hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.04"));
        StartedTurn complete =
                chatTurnRepository.start(chat, "owner", text("complete", "hello"), "complete-hash");
        chatTurnRepository.finish(
                chat, "owner", complete, ProcessedTurn.builder().draft(null).text("Hello").build());
        assertThatThrownBy(
                        () ->
                                chatTurnRepository.replay(
                                        chat, "owner", "complete", "different-hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.01"));
    }

    @Test
    void historyAndReplayReadTheSameTypedSnapshotWithoutRewritingStoredJson() {
        String chat = repository.open("owner", "0901234567").getChatId();
        String client = Json.id();
        StartedTurn start =
                chatTurnRepository.start(chat, "owner", text(client, "transfer"), "hash");
        TransferDraftState draft =
                TransferDraftState.builder().draftId(Json.id()).amount(100000L).build();
        SendResponse response =
                chatTurnRepository.finish(
                        chat,
                        "owner",
                        start,
                        ProcessedTurn.builder().draft(draft).text("Review").build());
        ChatMessageEntity row =
                messages.findByMessageIdAndChatId(
                                response.getMessages().getLast().getMessageId(), chat)
                        .orElseThrow();
        String saved = row.getBodyJson();
        HistoryPage history = repository.history(chat, "owner", 2, null);
        assertThat(history.getItems()).containsExactlyElementsOf(response.getMessages());
        assertThat(history.getHasMore()).isTrue();
        assertThat(repository.history(chat, "owner", 2, history.getNextCursor()).getItems())
                .hasSize(1);
        assertThat(chatTurnRepository.replay(chat, "owner", client, "hash")).isEqualTo(response);
        assertThat(
                        messages.findByMessageIdAndChatId(row.getMessageId(), chat)
                                .orElseThrow()
                                .getBodyJson())
                .isEqualTo(saved);
    }

    @Test
    void aNewEntityWithAnExistingIdCannotOverwriteMessagesOrTheCurrentDraft() {
        String chat = Json.id(), message = Json.id(), draft = Json.id();
        sessions.saveAndFlush(ChatSessionEntity.builder().chatId(chat).customerId("owner").build());
        messages.saveAndFlush(new ChatMessageEntity(message, chat, 123, "original"));
        drafts.saveAndFlush(new TaskDraftEntity(draft, chat, 1, "original", "transfer.domestic"));
        assertThatThrownBy(
                        () ->
                                messages.saveAndFlush(
                                        new ChatMessageEntity(message, chat, 124, "overwrite")))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                drafts.saveAndFlush(
                                        new TaskDraftEntity(
                                                draft, chat, 1, "overwrite", "transfer.domestic")))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(messages.findByMessageIdAndChatId(message, chat).orElseThrow().getBodyJson())
                .isEqualTo("original");
        assertThat(drafts.findById(draft).orElseThrow().getBodyJson()).isEqualTo("original");
    }

    @Test
    void draftUpdatesRequireTheOwningChatAndExpectedVersion() {
        String chat = Json.id(), otherChat = Json.id(), draft = Json.id();
        sessions.saveAndFlush(ChatSessionEntity.builder().chatId(chat).customerId("owner").build());
        sessions.saveAndFlush(
                ChatSessionEntity.builder().chatId(otherChat).customerId("other-owner").build());
        drafts.saveAndFlush(new TaskDraftEntity(draft, chat, 1, "original", "transfer.domestic"));
        assertThat(drafts.updateDraft(draft, otherChat, 1, 2, "foreign")).isZero();
        assertThat(drafts.updateDraft(draft, chat, 2, 3, "stale")).isZero();
        assertThat(drafts.updateDraft(draft, chat, 1, 2, "updated")).isEqualTo(1);
        assertThat(drafts.updateDraft(draft, chat, 1, 2, "overwrite")).isZero();
        TaskDraftEntity current = drafts.findByDraftIdAndChatId(draft, chat).orElseThrow();
        assertThat(current.getVersion()).isEqualTo(2);
        assertThat(current.getBodyJson()).isEqualTo("updated");
        assertThat(drafts.findByDraftIdAndChatId(draft, otherChat)).isEmpty();
        assertThat(drafts.findAll().stream().filter(d -> d.getDraftId().equals(draft))).hasSize(1);
    }

    @Test
    void largeUnicodeClobRoundTripsAndConstraintFailureRollsBackTheWholeTransaction() {
        String chat = Json.id(), body = "Tiếng Việt: chuyển mẹ 500k 🏦".repeat(3000);
        TransactionTemplate tx = new TransactionTemplate(manager);
        tx.executeWithoutResult(
                status -> {
                    sessions.saveAndFlush(
                            ChatSessionEntity.builder().chatId(chat).customerId("owner").build());
                    messages.saveAndFlush(new ChatMessageEntity("m-" + chat, chat, 123, body));
                });
        assertThat(messages.findByMessageIdAndChatId("m-" + chat, chat).orElseThrow().getBodyJson())
                .isEqualTo(body);
        assertThatThrownBy(
                        () ->
                                tx.executeWithoutResult(
                                        status -> {
                                            sessions.closeSession(chat);
                                            messages.saveAndFlush(
                                                    new ChatMessageEntity(
                                                            "m-" + chat, chat, 124, "duplicate"));
                                        }))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(sessions.findById(chat).orElseThrow().getState()).isEqualTo("ACTIVE");
        assertThat(messages.findByMessageIdAndChatId("dup-" + chat, chat)).isEmpty();
    }

    @Test
    void userIdIsClientUuidAndIsScopedToTheChat() {
        String client = Json.id();
        String first = repository.open("owner", "0901234567").getChatId();
        String second = repository.open("other-owner", "0901234567").getChatId();
        StartedTurn a = chatTurnRepository.start(first, "owner", text(client, "hello"), "hash");
        StartedTurn b =
                chatTurnRepository.start(second, "other-owner", text(client, "hello"), "hash");
        assertThat(a.user().getMessageId()).isEqualTo(client);
        assertThat(b.user().getMessageId()).isEqualTo(client);
        assertThat(messages.findByMessageIdAndChatId(client, first)).isPresent();
        assertThat(messages.findByMessageIdAndChatId(client, second)).isPresent();
        assertThat(a.turnId()).isNotEqualTo(b.turnId());
    }

    @Test
    void databaseSessionLockSerializesSeparateTransactions() throws Exception {
        String chat = Json.id();
        sessions.saveAndFlush(ChatSessionEntity.builder().chatId(chat).customerId("owner").build());
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch waiting = new CountDownLatch(1);
        try (ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> first =
                    workers.submit(
                            () ->
                                    new TransactionTemplate(manager)
                                            .executeWithoutResult(
                                                    status -> {
                                                        sessions.findByIdForUpdate(chat)
                                                                .orElseThrow();
                                                        locked.countDown();
                                                        try {
                                                            if (!release.await(
                                                                    5, TimeUnit.SECONDS)) {
                                                                throw new IllegalStateException(
                                                                        "test lock expired");
                                                            }
                                                        } catch (InterruptedException e) {
                                                            Thread.currentThread().interrupt();
                                                            throw new IllegalStateException(e);
                                                        }
                                                    }));
            try {
                assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
                Future<?> second =
                        workers.submit(
                                () ->
                                        new TransactionTemplate(manager)
                                                .executeWithoutResult(
                                                        status -> {
                                                            waiting.countDown();
                                                            sessions.findByIdForUpdate(chat)
                                                                    .orElseThrow();
                                                            sessions.closeSession(chat);
                                                        }));
                assertThat(waiting.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> second.get(200, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                release.countDown();
                first.get(5, TimeUnit.SECONDS);
                second.get(5, TimeUnit.SECONDS);
                assertThat(sessions.findById(chat).orElseThrow().getState()).isEqualTo("CLOSED");
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void takeoverAndCompletionAreFencedByAttemptOwnership() {
        String chat = Json.id(), turn = Json.id(), user = Json.id();
        sessions.saveAndFlush(ChatSessionEntity.builder().chatId(chat).customerId("owner").build());
        messages.saveAndFlush(new ChatMessageEntity(user, chat, 123, "{}"));
        turns.saveAndFlush(
                ChatTurnEntity.builder()
                        .turnId(turn)
                        .chatId(chat)
                        .clientMessageId("client")
                        .payloadHash("hash")
                        .attemptToken("old")
                        .deadline(0)
                        .baseVersion(0)
                        .userMessageId(user)
                        .build());
        assertThat(turns.takeOver(turn, "new", 1000, 1, null, 0)).isEqualTo(1);
        assertThat(turns.takeOver(turn, "other", 1000, 1, null, 0)).isZero();
        assertThat(turns.complete(turn, "old", "{}")).isZero();
        assertThat(turns.complete(turn, "new", "{\"done\":true}")).isEqualTo(1);
        assertThat(turns.complete(turn, "new", "{}")).isZero();
        assertThat(turns.findById(turn).orElseThrow().getReplayJson()).isEqualTo("{\"done\":true}");
    }

    @Test
    void timestampsStayCausalIfTheWallClockIsBehindPersistedMessages() {
        String chat = repository.open("owner", "0901234567").getChatId();
        long future = System.currentTimeMillis() + 60_000;
        jdbc.update("UPDATE chat_message SET created_at=? WHERE chat_id=?", future, chat);
        StartedTurn started =
                chatTurnRepository.start(chat, "owner", text("time", "hello"), "time-hash");
        SendResponse response =
                chatTurnRepository.finish(
                        chat,
                        "owner",
                        started,
                        ProcessedTurn.builder().draft(null).text("reply").build());
        assertThat(Instant.parse(response.getMessages().getFirst().getCreatedAt()).toEpochMilli())
                .isEqualTo(future + 1);
        assertThat(Instant.parse(response.getMessages().getLast().getCreatedAt()).toEpochMilli())
                .isEqualTo(future + 2);
        assertThat(chatTurnRepository.replay(chat, "owner", "time", "time-hash"))
                .isEqualTo(response);
        assertThat(repository.history(chat, "owner", 20, null).getItems())
                .endsWith(response.getMessages().toArray(ChatMessage[]::new));
    }
}
