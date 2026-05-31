package com.chatbot.conversation;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST controller exposing the chatbot API.
 *
 * <p>Base path: {@code /api}
 *
 * <table>
 *   <tr><td>POST /api/chat</td><td>Send a message, get a bot reply</td></tr>
 *   <tr><td>GET  /api/chat/history/{sessionId}</td><td>Full conversation history</td></tr>
 *   <tr><td>DELETE /api/chat/history/{sessionId}</td><td>Clear a session</td></tr>
 *   <tr><td>GET  /api/health</td><td>Service health probe</td></tr>
 * </table>
 */
@RestController
@RequestMapping(value = "/api", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Slf4j
public class ChatController {

    private final ChatService chatService;

    // ── POST /api/chat ───────────────────────────────────────────────────────

    /**
     * Accepts a user message and returns the bot's reply.
     *
     * @param request validated chat request body
     * @return 200 OK with {@link ChatResponse}
     */
    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        log.info("Received chat request for session={}", request.getSessionId());
        ChatResponse response = chatService.processMessage(request);
        return ResponseEntity.ok(response);
    }

    // ── GET /api/chat/history/{sessionId} ─────────────────────────────────────

    /**
     * Returns the full conversation history for a session.
     *
     * @param sessionId the session identifier
     * @return 200 OK with list of messages (oldest-first)
     */
    @GetMapping("/chat/history/{sessionId}")
    public ResponseEntity<List<ConversationMessage>> getHistory(
            @PathVariable String sessionId) {
        List<ConversationMessage> history = chatService.getHistory(sessionId);
        return ResponseEntity.ok(history);
    }

    // ── DELETE /api/chat/history/{sessionId} ──────────────────────────────────

    /**
     * Clears all messages for a session ("New Chat" action).
     *
     * @param sessionId the session to clear
     * @return 200 OK with deletion summary
     */
    @DeleteMapping("/chat/history/{sessionId}")
    public ResponseEntity<Map<String, Object>> clearHistory(
            @PathVariable String sessionId) {
        long deleted = chatService.clearSession(sessionId);
        return ResponseEntity.ok(Map.of(
                "sessionId", sessionId,
                "deletedMessages", deleted,
                "message", "Session cleared successfully"
        ));
    }

    // ── GET /api/health ───────────────────────────────────────────────────────

    /**
     * Simple health probe — used by Docker Compose and load balancers.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "ai-chatbot-backend"
        ));
    }
}
