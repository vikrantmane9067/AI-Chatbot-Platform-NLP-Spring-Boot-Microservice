package com.chatbot.conversation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Incoming HTTP request body for the chat endpoint.
 *
 * <pre>
 * POST /api/chat
 * {
 *   "message":   "Book a flight to Paris",
 *   "sessionId": "user-abc123"
 * }
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {

    /** The user's message text. */
    @NotBlank(message = "message must not be blank")
    @Size(max = 2000, message = "message must be 2000 characters or fewer")
    private String message;

    /**
     * Client-generated session identifier.
     * All messages sharing the same sessionId form one conversation thread.
     */
    @NotBlank(message = "sessionId must not be blank")
    @Size(max = 128, message = "sessionId must be 128 characters or fewer")
    private String sessionId;
}
