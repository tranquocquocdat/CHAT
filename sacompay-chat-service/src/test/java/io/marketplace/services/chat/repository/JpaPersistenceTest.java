package io.marketplace.services.chat.repository;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.ChatSessionEntity;
import io.marketplace.services.chat.entity.ChatTurnEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.mapper.ChatResponses;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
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
import java.util.Map;
import java.util.concurrent.*;

@SpringBootTest(
        properties =
                "spring.datasource.url=jdbc:h2:mem:jpa-persistence;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@ActiveProfiles("local")
class JpaPersistenceTest {
    @MockitoBean TransactionResultClient transactionResultClient;

    @Autowired ChatSessionJpaRepository sessions;
    @Autowired ChatMessageJpaRepository messages;
    @Autowired ChatTurnJpaRepository turns;
    @Autowired PlatformTransactionManager manager;
    @Autowired TaskDraftJpaRepository drafts;
    @Autowired ChatRepository repository;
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
        String chat = repository.open("owner").getChatId();
        var started = repository.start(chat, "owner", text("read-only", "transfer"), "read-hash");
        var response =
                repository.finish(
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
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean enabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            var history = repository.history(chat, "owner", 20, null);
            assertThat(history.getItems().getLast()).isEqualTo(response.getMessages().getLast());
            assertThat(
                            statistics
                                    .getEntityStatistics(TaskDraftEntity.class.getName())
                                    .getLoadCount())
                    .as("current draft loads while reading history")
                    .isZero();

            statistics.clear();
            assertThat(repository.replay(chat, "owner", "read-only", "read-hash"))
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
        String chat = repository.open("owner").getChatId();
        var first = repository.start(chat, "owner", text("first", "transfer"), "first-hash");
        var draft = TransferDraftState.builder().draftId(Json.id()).amount(500000L).build();
        var response =
                repository.finish(
                        chat,
                        "owner",
                        first,
                        ProcessedTurn.builder().draft(draft).text("Review").build());
        var snapshot = response.getMessages().getLast().getDraft();
        assertThat(ChatResponses.version(snapshot)).isEqualTo(1);
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId())
                .isEqualTo(draft.draftId());

        var failure = repository.start(chat, "owner", text("failure", "error"), "error-hash");
        var retained =
                repository.finish(
                        chat,
                        "owner",
                        failure,
                        ProcessedTurn.builder().draft(null).text("Try again").build());
        assertThat(retained.getMessages().getLast().getDraft()).isEqualTo(snapshot);
        assertThat(drafts.findById(draft.draftId()).orElseThrow().getVersion()).isEqualTo(1);

        var close = repository.start(chat, "owner", text("close", "cancel"), "close-hash");
        var closed =
                repository.finish(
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
        assertThat(repository.replay(chat, "owner", "close", "close-hash")).isEqualTo(closed);
        assertThat(repository.history(chat, "owner", 20, null).getItems().getLast().getDraft())
                .isNull();
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId()).isNull();
        var storedDraft = drafts.findById(draft.draftId()).orElseThrow();
        assertThat(storedDraft.getVersion()).isEqualTo(2);
        assertThat(json.node(storedDraft.getBodyJson()).path("status").asText())
                .isEqualTo("CLOSED");
    }

    @Test
    void expiredAttemptIsReclaimedOnceAndALateWorkerCannotWriteOrDuplicateHistory() {
        String chat = repository.open("owner").getChatId();
        var payload = text("retry", "transfer");
        var old = repository.start(chat, "owner", payload, "hash");
        jdbc.update("UPDATE chat_turn SET deadline=0 WHERE turn_id=?", old.turn());
        var reclaimed = repository.start(chat, "owner", payload, "hash");
        var result =
                ProcessedTurn.builder()
                        .draft(TransferDraftState.builder().draftId(Json.id()).build())
                        .text("Review")
                        .build();
        assertThatThrownBy(() -> repository.finish(chat, "owner", old, result))
                .isInstanceOf(ApiException.class);
        var response = repository.finish(chat, "owner", reclaimed, result);
        assertThat(repository.replay(chat, "owner", "retry", "hash")).isEqualTo(response);
        assertThat(repository.start(chat, "owner", payload, "hash").replay()).isEqualTo(response);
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
        String chat = repository.open("owner").getChatId();
        var first = repository.start(chat, "owner", text("first", "transfer"), "first-hash");
        repository.finish(
                chat,
                "owner",
                first,
                ProcessedTurn.builder()
                        .draft(TransferDraftState.builder().draftId(Json.id()).build())
                        .text("Review")
                        .build());
        var payload = text("stale", "500k");
        var stale = repository.start(chat, "owner", payload, "stale-hash");
        var replacement = TransferDraftState.builder().draftId(Json.id()).build();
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
                                repository.finish(
                                        chat,
                                        "owner",
                                        stale,
                                        ProcessedTurn.builder()
                                                .draft(stale.draft())
                                                .text("Late")
                                                .build()))
                .isInstanceOf(ApiException.class);
        jdbc.update("UPDATE chat_turn SET deadline=0 WHERE turn_id=?", stale.turn());
        assertThatThrownBy(() -> repository.start(chat, "owner", payload, "stale-hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.05"));
        assertThat(sessions.findById(chat).orElseThrow().getCurrentDraftId())
                .isEqualTo(replacement.draftId());
    }

    @Test
    void failedTurnCannotBeReclaimedAndPayloadReuseCannotChangeACompletedTurn() {
        String chat = repository.open("owner").getChatId();
        var payload = text("failed", "transfer");
        var started = repository.start(chat, "owner", payload, "hash");
        jdbc.update(
                "UPDATE chat_turn SET state='FAILED',deadline=0 WHERE turn_id=?", started.turn());
        assertThatThrownBy(() -> repository.start(chat, "owner", payload, "hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.04"));
        assertThatThrownBy(() -> repository.replay(chat, "owner", "failed", "hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.04"));
        var complete = repository.start(chat, "owner", text("complete", "hello"), "complete-hash");
        repository.finish(
                chat, "owner", complete, ProcessedTurn.builder().draft(null).text("Hello").build());
        assertThatThrownBy(() -> repository.replay(chat, "owner", "complete", "different-hash"))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("013.S01.409.01"));
    }

    @Test
    void legacyHistoryAndReplayOmitEmbeddedBankCatalogWithoutRewritingStoredMessages() {
        String chat = Json.id(), message = Json.id(), turn = Json.id();
        String legacy =
                """
                {"blocks":[{"type":"transfer_draft","draft":{
                  "draft_id":"legacy-draft","version":1,
                  "target_bank":{"code":"970436","name":"Vietcombank"},
                  "bank_options":[{"code":"970436","name":"Vietcombank"}]
                }}]}
                """;
        String legacyReplay =
                json.write(
                        Map.of(
                                "blocks", json.node(legacy).get("blocks"),
                                "assistant_message", json.node(legacy),
                                "active_draft", Map.of("draft_id", "legacy-draft", "version", 1),
                                "draft_status", "PENDING_INPUT"));
        new TransactionTemplate(manager)
                .executeWithoutResult(
                        status -> {
                            sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
                            messages.saveAndFlush(
                                    new ChatMessageEntity(message, chat, 123, legacy));
                            turns.saveAndFlush(
                                    ChatTurnEntity.builder()
                                            .turnId(turn)
                                            .chatId(chat)
                                            .clientMessageId("legacy-client")
                                            .payloadHash("hash")
                                            .attemptToken("attempt")
                                            .deadline(Long.MAX_VALUE)
                                            .baseVersion(0)
                                            .userMessageId(message)
                                            .build());
                            turns.complete(turn, "attempt", legacyReplay);
                        });
        assertThat(json.write(repository.history(chat, "owner", 20, null)))
                .doesNotContain("\"bank_options\"")
                .contains("Vietcombank");
        var projected = repository.replay(chat, "owner", "legacy-client", "hash");
        assertThat(json.node(json.write(projected)).has("blocks")).isFalse();
        assertThat(projected.getMessages()).hasSize(1);
        assertThat(ChatResponses.draftId(projected.getMessages().getFirst().getDraft()))
                .isEqualTo("legacy-draft");
        assertThat(ChatResponses.version(projected.getMessages().getFirst().getDraft()))
                .isEqualTo(1);
        assertThat(json.write(projected))
                .doesNotContain("\"bank_options\"")
                .contains("Vietcombank");
        var replay =
                repository.start(
                        chat,
                        "owner",
                        new MessageRequest("legacy-client", null)
                                .text(null)
                                .language(null)
                                .image(null),
                        "hash");
        assertThat(json.write(replay.replay())).doesNotContain("\"bank_options\"");
        assertThat(messages.findByMessageIdAndChatId(message, chat).orElseThrow().getBodyJson())
                .isEqualTo(legacy);
        assertThat(turns.findById(turn).orElseThrow().getReplayJson()).isEqualTo(legacyReplay);
    }

    @Test
    void aNewEntityWithAnExistingIdCannotOverwriteMessagesOrTheCurrentDraft() {
        String chat = Json.id(), message = Json.id(), draft = Json.id();
        sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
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
        sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
        sessions.saveAndFlush(new ChatSessionEntity(otherChat, "other-owner"));
        drafts.saveAndFlush(new TaskDraftEntity(draft, chat, 1, "original", "transfer.domestic"));
        assertThat(drafts.updateDraft(draft, otherChat, 1, 2, "foreign")).isZero();
        assertThat(drafts.updateDraft(draft, chat, 2, 3, "stale")).isZero();
        assertThat(drafts.updateDraft(draft, chat, 1, 2, "updated")).isEqualTo(1);
        assertThat(drafts.updateDraft(draft, chat, 1, 2, "overwrite")).isZero();
        var current = drafts.findByDraftIdAndChatId(draft, chat).orElseThrow();
        assertThat(current.getVersion()).isEqualTo(2);
        assertThat(current.getBodyJson()).isEqualTo("updated");
        assertThat(drafts.findByDraftIdAndChatId(draft, otherChat)).isEmpty();
        assertThat(drafts.findAll().stream().filter(d -> d.getDraftId().equals(draft))).hasSize(1);
    }

    @Test
    void largeUnicodeClobRoundTripsAndConstraintFailureRollsBackTheWholeTransaction() {
        String chat = Json.id(), body = "Tiếng Việt: chuyển mẹ 500k 🏦".repeat(3000);
        var tx = new TransactionTemplate(manager);
        tx.executeWithoutResult(
                status -> {
                    sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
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
    void oldUserIdsNormalizeWithoutRewritingRowsAndCursorKeepsThePhysicalKey() {
        String chat = repository.open("owner").getChatId();
        String client = Json.id();
        String physical = Json.id();
        long time = System.currentTimeMillis() + 10000;
        String legacy =
                "{\"messageId\":\""
                        + physical
                        + "\",\"role\":\"USER\",\"clientMessageId\":\""
                        + client
                        + "\",\"text\":\"hello\",\"draft\":null}";
        messages.saveAndFlush(new ChatMessageEntity(physical, chat, time, legacy));
        messages.saveAndFlush(
                new ChatMessageEntity(
                        Json.id(),
                        chat,
                        time + 1,
                        "{\"role\":\"SAMI\",\"text\":\"reply\",\"draft\":null}"));
        var page = repository.history(chat, "owner", 2, null);
        assertThat(page.getItems().getFirst().getMessageId()).isEqualTo(client);
        assertThat(page.getHasMore()).isTrue();
        assertThat(repository.history(chat, "owner", 2, page.getNextCursor()).getItems())
                .hasSize(1);
        assertThat(messages.findByMessageIdAndChatId(physical, chat).orElseThrow().getBodyJson())
                .isEqualTo(legacy);
    }

    @Test
    void userIdIsClientUuidAndIsScopedToTheChat() {
        String client = Json.id();
        String first = repository.open("owner").getChatId();
        String second = repository.open("other-owner").getChatId();
        var a = repository.start(first, "owner", text(client, "hello"), "hash");
        var b = repository.start(second, "other-owner", text(client, "hello"), "hash");
        assertThat(a.user().getMessageId()).isEqualTo(client);
        assertThat(b.user().getMessageId()).isEqualTo(client);
        assertThat(messages.findByMessageIdAndChatId(client, first)).isPresent();
        assertThat(messages.findByMessageIdAndChatId(client, second)).isPresent();
        assertThat(a.turn()).isNotEqualTo(b.turn());
    }

    @Test
    void databaseSessionLockSerializesSeparateTransactions() throws Exception {
        String chat = Json.id();
        sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var waiting = new CountDownLatch(1);
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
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
                                                            if (!release.await(5, TimeUnit.SECONDS))
                                                                throw new IllegalStateException(
                                                                        "test lock expired");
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
        sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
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
        String chat = repository.open("owner").getChatId();
        long future = System.currentTimeMillis() + 60_000;
        jdbc.update("UPDATE chat_message SET created_at=? WHERE chat_id=?", future, chat);
        var started = repository.start(chat, "owner", text("time", "hello"), "time-hash");
        var response =
                repository.finish(
                        chat,
                        "owner",
                        started,
                        ProcessedTurn.builder().draft(null).text("reply").build());
        assertThat(Instant.parse(response.getMessages().getFirst().getCreatedAt()).toEpochMilli())
                .isEqualTo(future + 1);
        assertThat(Instant.parse(response.getMessages().getLast().getCreatedAt()).toEpochMilli())
                .isEqualTo(future + 2);
        assertThat(repository.replay(chat, "owner", "time", "time-hash")).isEqualTo(response);
        assertThat(repository.history(chat, "owner", 20, null).getItems())
                .endsWith(response.getMessages().toArray(ChatMessage[]::new));
    }
}
