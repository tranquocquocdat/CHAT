package vn.sacompay.chat.persistence;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.LockModeType;

@Transactional(readOnly = true)
public interface ChatSessionJpaRepository extends JpaRepository<ChatSessionEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ChatSessionEntity s where s.chatId=:id")
    Optional<ChatSessionEntity> findByIdForUpdate(@Param("id") String id);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update ChatSessionEntity s set s.state='CLOSED' where s.chatId=:id")
    int closeSession(@Param("id") String id);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update ChatSessionEntity s set s.nextSeq=:seq where s.chatId=:id")
    int updateNextSequence(@Param("id") String id, @Param("seq") long seq);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update ChatSessionEntity s set s.imageFailures=:failures where s.chatId=:id")
    int updateImageFailures(@Param("id") String id, @Param("failures") int failures);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query(
            "update ChatSessionEntity s set s.draftVersion=:version,s.draftJson=:body where s.chatId=:id and s.draftVersion=:expected")
    int updateDraft(
            @Param("id") String id,
            @Param("version") int version,
            @Param("body") String body,
            @Param("expected") int expected);
}
