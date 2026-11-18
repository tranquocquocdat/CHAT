package vn.sacompay.chat.persistence;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Pageable;

@Transactional(readOnly = true)
public interface ChatMessageJpaRepository extends JpaRepository<ChatMessageEntity, String> {

    boolean existsByChatIdAndSeq(String chatId, long seq);

    List<ChatMessageEntity> findByChatIdAndSeqLessThanOrderBySeqDesc(
            String chatId, long seq, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("update ChatMessageEntity m set m.bodyJson=:body where m.messageId=:id")
    int updateBody(@Param("id") String id, @Param("body") String body);
}
