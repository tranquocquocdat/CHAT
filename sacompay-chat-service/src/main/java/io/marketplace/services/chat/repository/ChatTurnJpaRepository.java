package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.entity.ChatTurnEntity;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Transactional(readOnly = true)
public interface ChatTurnJpaRepository extends JpaRepository<ChatTurnEntity, String> {

    Optional<ChatTurnEntity> findByTransactionKey(String transactionKey);

    boolean existsByChatIdAndBaseDraftIdAndState(String chatId, String baseDraftId, String state);

    Optional<ChatTurnEntity> findByChatIdAndClientMessageId(String chatId, String clientMessageId);

    boolean existsByChatIdAndState(String chatId, String state);

    @Query(
            "select count(t) from ChatTurnEntity t where t.turnId=:id and t.attemptToken=:attempt and t.state='PENDING' and t.deadline>=:now and t.baseVersion=:version and ((:draft is null and t.baseDraftId is null) or t.baseDraftId=:draft)")
    long countValidCompletion(
            @Param("id") String turnId,
            @Param("attempt") String attemptToken,
            @Param("now") long now,
            @Param("version") int baseVersion,
            @Param("draft") String draftId);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update ChatTurnEntity t set t.attemptToken=:attempt,t.deadline=:deadline where t.turnId=:id and t.state='PENDING' and t.deadline<:now and t.baseVersion=:version and ((:draft is null and t.baseDraftId is null) or t.baseDraftId=:draft)")
    int takeOver(
            @Param("id") String turnId,
            @Param("attempt") String attemptToken,
            @Param("deadline") long deadline,
            @Param("now") long now,
            @Param("draft") String draftId,
            @Param("version") int baseVersion);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update ChatTurnEntity t set t.state='COMPLETE',t.replayJson=:body where t.turnId=:id and t.attemptToken=:attempt and t.state='PENDING'")
    int complete(
            @Param("id") String turnId,
            @Param("attempt") String attemptToken,
            @Param("body") String replayJson);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update ChatTurnEntity t set t.state='FAILED' where t.chatId=:chat and t.state='PENDING'")
    int failPending(@Param("chat") String chatId);
}
