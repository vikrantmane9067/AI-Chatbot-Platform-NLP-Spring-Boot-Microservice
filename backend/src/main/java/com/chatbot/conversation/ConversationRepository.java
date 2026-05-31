package com.chatbot.conversation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Spring Data JPA repository for {@link ConversationMessage}.
 *
 * <p>All queries are ordered by {@code createdAt} so that context windows
 * are always chronological.
 */
@Repository
public interface ConversationRepository extends JpaRepository<ConversationMessage, Long> {

    /**
     * Returns all messages for a session, oldest-first.
     */
    List<ConversationMessage> findBySessionIdOrderByCreatedAtAsc(String sessionId);

    /**
     * Returns the most recent {@code limit} messages for a session (newest first).
     * Used to build the context window without loading the entire history.
     */
    List<ConversationMessage> findTop10BySessionIdOrderByCreatedAtDesc(String sessionId);

    /**
     * Count total messages in a session.
     */
    long countBySessionId(String sessionId);

    /**
     * Delete all messages older than a cutoff timestamp (for data-retention jobs).
     */
    void deleteByCreatedAtBefore(LocalDateTime cutoff);

    /**
     * Find all distinct session IDs (for admin / analytics).
     */
    @Query("SELECT DISTINCT m.sessionId FROM ConversationMessage m ORDER BY m.sessionId")
    List<String> findDistinctSessionIds();

    /**
     * Find messages matching a specific intent across all sessions.
     */
    @Query("SELECT m FROM ConversationMessage m WHERE m.intent = :intent ORDER BY m.createdAt DESC")
    List<ConversationMessage> findByIntent(@Param("intent") String intent);
}
