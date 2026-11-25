package vn.sacompay.chat.persistence;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import vn.sacompay.chat.support.Json;

import java.util.concurrent.*;

@SpringBootTest(
        properties =
                "spring.datasource.url=jdbc:h2:mem:jpa-persistence;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@ActiveProfiles("local")
class JpaPersistenceTest {
    @Autowired ChatSessionJpaRepository sessions;
    @Autowired ChatMessageJpaRepository messages;
    @Autowired ChatTurnJpaRepository turns;
    @Autowired PlatformTransactionManager manager;
    @Autowired TaskDraftJpaRepository drafts;
    @Autowired ChatRepository repository;
    @Autowired Json json;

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
                        java.util.Map.of(
                                "blocks", json.node(legacy).get("blocks"),
                                "assistant_message", json.node(legacy),
                                "active_draft",
                                        java.util.Map.of("draft_id", "legacy-draft", "version", 1),
                                "draft_status", "PENDING_INPUT"));
        new TransactionTemplate(manager)
                .executeWithoutResult(
                        status -> {
                            sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
                            messages.saveAndFlush(
                                    new ChatMessageEntity(message, chat, 1, 123, legacy));
                            turns.saveAndFlush(
                                    new ChatTurnEntity(
                                            turn,
                                            chat,
                                            "legacy-client",
                                            "hash",
                                            "attempt",
                                            Long.MAX_VALUE,
                                            0,
                                            message));
                            turns.complete(turn, "attempt", legacyReplay);
                        });
        assertThat(json.write(repository.history(chat, "owner", 20, null)))
                .doesNotContain("\"bank_options\"")
                .contains("Vietcombank");
        var projected = repository.replay(chat, "owner", "legacy-client", "hash");
        assertThat(json.node(json.write(projected)).has("blocks")).isFalse();
        assertThat(projected.assistantMessage().blocks()).isNotEmpty();
        assertThat(projected.assistantMessage().activeDraft().draftId()).isEqualTo("legacy-draft");
        assertThat(json.write(projected))
                .doesNotContain("\"bank_options\"")
                .contains("Vietcombank");
        var replay =
                repository.start(
                        chat,
                        "owner",
                        new vn.sacompay.chat.api.dto.MessageRequest(
                                "legacy-client", null, null, null, null, null),
                        "hash");
        assertThat(json.write(replay.replay())).doesNotContain("\"bank_options\"");
        assertThat(messages.findById(message).orElseThrow().getBodyJson()).isEqualTo(legacy);
        assertThat(turns.findById(turn).orElseThrow().getReplayJson()).isEqualTo(legacyReplay);
    }

    @Test
    void aNewEntityWithAnExistingIdCannotOverwriteMessagesOrTheCurrentDraft() {
        String chat = Json.id(), message = Json.id(), draft = Json.id();
        sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
        messages.saveAndFlush(new ChatMessageEntity(message, chat, 1, 123, "original"));
        drafts.saveAndFlush(new TaskDraftEntity(draft, chat, 1, "original", "transfer.domestic"));
        assertThatThrownBy(
                        () ->
                                messages.saveAndFlush(
                                        new ChatMessageEntity(message, chat, 1, 124, "overwrite")))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                drafts.saveAndFlush(
                                        new TaskDraftEntity(
                                                draft, chat, 1, "overwrite", "transfer.domestic")))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(messages.findById(message).orElseThrow().getBodyJson()).isEqualTo("original");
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
                    messages.saveAndFlush(new ChatMessageEntity("m-" + chat, chat, 1, 123, body));
                });
        assertThat(messages.findById("m-" + chat).orElseThrow().getBodyJson()).isEqualTo(body);
        assertThatThrownBy(
                        () ->
                                tx.executeWithoutResult(
                                        status -> {
                                            sessions.updateNextSequence(chat, 999);
                                            messages.saveAndFlush(
                                                    new ChatMessageEntity(
                                                            "dup-" + chat,
                                                            chat,
                                                            1,
                                                            124,
                                                            "duplicate"));
                                        }))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(sessions.findById(chat).orElseThrow().getNextSeq()).isEqualTo(2);
        assertThat(messages.findById("dup-" + chat)).isEmpty();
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
                                                            sessions.updateNextSequence(chat, 3);
                                                        }));
                assertThat(waiting.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> second.get(200, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                release.countDown();
                first.get(5, TimeUnit.SECONDS);
                second.get(5, TimeUnit.SECONDS);
                assertThat(sessions.findById(chat).orElseThrow().getNextSeq()).isEqualTo(3);
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void takeoverAndCompletionAreFencedByAttemptOwnership() {
        String chat = Json.id(), turn = Json.id(), user = Json.id();
        sessions.saveAndFlush(new ChatSessionEntity(chat, "owner"));
        messages.saveAndFlush(new ChatMessageEntity(user, chat, 1, 123, "{}"));
        turns.saveAndFlush(new ChatTurnEntity(turn, chat, "client", "hash", "old", 0, 0, user));
        assertThat(turns.takeOver(turn, "new", 1000, 1, null, 0)).isEqualTo(1);
        assertThat(turns.takeOver(turn, "other", 1000, 1, null, 0)).isZero();
        assertThat(turns.complete(turn, "old", "{}")).isZero();
        assertThat(turns.complete(turn, "new", "{\"done\":true}")).isEqualTo(1);
        assertThat(turns.complete(turn, "new", "{}")).isZero();
        assertThat(turns.findById(turn).orElseThrow().getReplayJson()).isEqualTo("{\"done\":true}");
    }
}
