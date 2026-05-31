package com.chatbot.conversation;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * HTTP response body returned by the chat endpoint.
 *
 * <pre>
 * {
 *   "sessionId": "user-abc123",
 *   "reply":     "Sure! I can help with flight bookings...",
 *   "intent":    "booking",
 *   "entities":  [{"text":"Paris","label":"GPE"}],
 *   "timestamp": "2024-01-15T10:30:00"
 * }
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {

    /** Echo of the session identifier. */
    private String sessionId;

    /** The bot's generated reply. */
    private String reply;

    /** NLP-detected intent for the user's message. */
    private String intent;

    /** Named entities extracted from the user's message. */
    private List<ConversationMessage.EntityItem> entities;

    /** Server-side timestamp of the bot reply. */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    /** Convenience factory for a simple text reply without NLP data. */
    public static ChatResponse simple(String sessionId, String reply) {
        return ChatResponse.builder()
                .sessionId(sessionId)
                .reply(reply)
                .timestamp(LocalDateTime.now())
                .build();
    }
}
