package vn.sacompay.chat.persistence;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface ChatTurnJpaRepository extends JpaRepository<ChatTurnEntity, String> {

    Optional<ChatTurnEntity> findByChatIdAndClientMessageId(String chatId, String clientMessageId);

    boolean existsByChatIdAndState(String chatId, String state);

    @Query(
            "select count(t) from ChatTurnEntity t where t.turnId=:id and t.attemptToken=:attempt and t.state='PROCESSING' and t.deadline>=:now and t.baseVersion=:version")
    long countValidCompletion(
            @Param("id") String id,
            @Param("attempt") String attempt,
            @Param("now") long now,
            @Param("version") int version);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update ChatTurnEntity t set t.attemptToken=:attempt,t.deadline=:deadline where t.turnId=:id and t.state='PROCESSING' and t.deadline<:now")
    int takeOver(
            @Param("id") String id,
            @Param("attempt") String attempt,
            @Param("deadline") long deadline,
            @Param("now") long now);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update ChatTurnEntity t set t.state='COMPLETE',t.replayJson=:body where t.turnId=:id and t.attemptToken=:attempt and t.state='PROCESSING'")
    int complete(
            @Param("id") String id, @Param("attempt") String attempt, @Param("body") String body);
}
