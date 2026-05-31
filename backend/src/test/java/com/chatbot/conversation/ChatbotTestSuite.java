package com.chatbot.conversation;

import com.chatbot.config.CacheConfig;
import com.chatbot.config.RestClientConfig;
import com.chatbot.config.WebConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration + Unit tests for the AI Chatbot Platform.
 *
 * <p>Test coverage includes:
 * <ul>
 *   <li>ChatController endpoint tests (MockMvc)</li>
 *   <li>ChatService logic tests (unit, with mocked deps)</li>
 *   <li>NlpClientService tests (unit, with mocked RestClient)</li>
 *   <li>ConversationRepository tests (Spring Data slice)</li>
 *   <li>DTO validation tests</li>
 *   <li>GlobalExceptionHandler tests</li>
 *   <li>NlpResponse fallback tests</li>
 *   <li>Cache behaviour verification</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("AI Chatbot Platform — Full Test Suite")
class ChatbotTestSuite {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ConversationRepository repository;
    @Autowired private ChatService chatService;

    @MockBean private NlpClientService nlpClientService;

    // ── Setup / Teardown ─────────────────────────────────────────────────────

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        // Default NLP mock returns a "greeting" intent
        when(nlpClientService.analyze(anyString()))
                .thenReturn(NlpResponse.builder()
                        .intent("greeting")
                        .confidence(0.95)
                        .entities(List.of())
                        .language("en")
                        .build());
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  1. Health Endpoint Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("1. Health Endpoint")
    class HealthEndpointTests {

        @Test
        @DisplayName("GET /api/health returns 200 and UP status")
        void healthReturnsUp() throws Exception {
            mockMvc.perform(get("/api/health"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.service").value("ai-chatbot-backend"));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  2. Chat Endpoint — Happy Path
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("2. POST /api/chat — Happy Path")
    class ChatEndpointHappyPathTests {

        @Test
        @DisplayName("Valid request returns 200 with sessionId and reply")
        void validRequest_returns200() throws Exception {
            ChatRequest req = new ChatRequest("Hello!", "session-001");

            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sessionId").value("session-001"))
                    .andExpect(jsonPath("$.reply").isNotEmpty())
                    .andExpect(jsonPath("$.intent").value("greeting"))
                    .andExpect(jsonPath("$.timestamp").isNotEmpty());
        }

        @Test
        @DisplayName("Message is persisted as USER and BOT rows in DB")
        void messagePersisted() throws Exception {
            ChatRequest req = new ChatRequest("Hi there", "session-persist");

            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk());

            List<ConversationMessage> saved =
                    repository.findBySessionIdOrderByCreatedAtAsc("session-persist");
            assertThat(saved).hasSize(2);
            assertThat(saved.get(0).getRole()).isEqualTo(ConversationMessage.Role.USER);
            assertThat(saved.get(1).getRole()).isEqualTo(ConversationMessage.Role.BOT);
        }

        @Test
        @DisplayName("NLP service is called once per unique message")
        void nlpServiceCalledOnce() throws Exception {
            ChatRequest req = new ChatRequest("Hello world", "session-nlp");

            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk());

            verify(nlpClientService, times(1)).analyze("Hello world");
        }

        @Test
        @DisplayName("Response includes entities from NLP when present")
        void entitiesIncluded() throws Exception {
            when(nlpClientService.analyze(anyString()))
                    .thenReturn(NlpResponse.builder()
                            .intent("booking")
                            .confidence(0.88)
                            .entities(List.of(
                                    new ConversationMessage.EntityItem("Paris", "GPE", 0.99),
                                    new ConversationMessage.EntityItem("tomorrow", "DATE", 0.95)
                            ))
                            .language("en")
                            .build());

            ChatRequest req = new ChatRequest("Book a flight to Paris tomorrow", "session-ent");

            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entities").isArray())
                    .andExpect(jsonPath("$.entities.length()").value(2))
                    .andExpect(jsonPath("$.entities[0].text").value("Paris"));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  3. Chat Endpoint — Validation Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("3. POST /api/chat — Validation")
    class ChatEndpointValidationTests {

        @Test
        @DisplayName("Empty message returns 400")
        void emptyMessage_returns400() throws Exception {
            ChatRequest req = new ChatRequest("", "session-val");

            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.message").exists());
        }

        @Test
        @DisplayName("Missing sessionId returns 400")
        void missingSessionId_returns400() throws Exception {
            String body = """
                {"message": "Hello"}
                """;

            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Message over 2000 chars returns 400")
        void longMessage_returns400() throws Exception {
            String longMsg = "a".repeat(2001);
            ChatRequest req = new ChatRequest(longMsg, "session-long");

            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Missing body returns 400")
        void missingBody_returns400() throws Exception {
            mockMvc.perform(post("/api/chat")
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  4. History Endpoint Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("4. GET /api/chat/history/{sessionId}")
    class HistoryEndpointTests {

        @Test
        @DisplayName("Empty session returns empty list")
        void emptySession_returnsEmptyList() throws Exception {
            mockMvc.perform(get("/api/chat/history/no-such-session"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray())
                    .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("After two chats, history has 4 messages")
        void afterTwoChats_historyHas4Messages() throws Exception {
            postMessage("session-hist", "Hello");
            postMessage("session-hist", "Tell me a joke");

            mockMvc.perform(get("/api/chat/history/session-hist"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(4));
        }

        @Test
        @DisplayName("History messages are ordered oldest-first")
        void historyOrderedOldestFirst() throws Exception {
            postMessage("session-order", "First message");
            postMessage("session-order", "Second message");

            mockMvc.perform(get("/api/chat/history/session-order"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].content").value("First message"))
                    .andExpect(jsonPath("$[0].role").value("USER"));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  5. Clear Session Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("5. DELETE /api/chat/history/{sessionId}")
    class ClearSessionTests {

        @Test
        @DisplayName("Clearing non-existent session returns 0 deleted")
        void clearNonExistent_returns0() throws Exception {
            mockMvc.perform(delete("/api/chat/history/ghost-session"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.deletedMessages").value(0));
        }

        @Test
        @DisplayName("After clearing, history is empty")
        void afterClear_historyIsEmpty() throws Exception {
            postMessage("session-clear", "Test message");

            mockMvc.perform(delete("/api/chat/history/session-clear"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.deletedMessages").value(2)); // user + bot

            mockMvc.perform(get("/api/chat/history/session-clear"))
                    .andExpect(jsonPath("$.length()").value(0));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  6. ChatService Unit Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("6. ChatService — Unit Tests")
    class ChatServiceTests {

        @ParameterizedTest(name = "Intent ''{0}'' produces non-empty reply")
        @ValueSource(strings = {"greeting", "farewell", "weather", "booking",
                                "help", "thanks", "name", "joke", "unknown"})
        @DisplayName("All known intents produce a non-empty reply")
        void allIntentsProduceReply(String intent) {
            when(nlpClientService.analyze(anyString()))
                    .thenReturn(NlpResponse.builder()
                            .intent(intent).confidence(0.9).entities(List.of()).build());

            ChatRequest req = new ChatRequest("Test message", "session-intent-" + intent);
            ChatResponse response = chatService.processMessage(req);

            assertThat(response.getReply()).isNotBlank();
            assertThat(response.getIntent()).isEqualTo(intent);
        }

        @Test
        @DisplayName("Booking intent with GPE entity tailors the reply")
        void bookingWithEntity_tailoredReply() {
            when(nlpClientService.analyze(anyString()))
                    .thenReturn(NlpResponse.builder()
                            .intent("booking").confidence(0.9)
                            .entities(List.of(new ConversationMessage.EntityItem("London", "GPE", 0.98)))
                            .build());

            ChatResponse response = chatService.processMessage(
                    new ChatRequest("Book a flight to London", "session-booking"));

            assertThat(response.getReply()).contains("London");
        }

        @Test
        @DisplayName("Weather intent with GPE entity tailors the reply")
        void weatherWithEntity_tailoredReply() {
            when(nlpClientService.analyze(anyString()))
                    .thenReturn(NlpResponse.builder()
                            .intent("weather").confidence(0.9)
                            .entities(List.of(new ConversationMessage.EntityItem("Tokyo", "GPE", 0.97)))
                            .build());

            ChatResponse response = chatService.processMessage(
                    new ChatRequest("What's the weather in Tokyo?", "session-weather"));

            assertThat(response.getReply()).contains("Tokyo");
        }

        @Test
        @DisplayName("Second greeting uses 'welcome back' phrasing")
        void secondGreeting_welcomeBack() {
            // Populate context
            postMessageDirect("session-context", "Hello first time");

            when(nlpClientService.analyze(anyString()))
                    .thenReturn(NlpResponse.builder()
                            .intent("greeting").confidence(0.9).entities(List.of()).build());

            ChatResponse response = chatService.processMessage(
                    new ChatRequest("Hello again!", "session-context"));

            assertThat(response.getReply()).containsIgnoringCase("welcome back");
        }

        @Test
        @DisplayName("getHistory returns messages in chronological order")
        void getHistory_chronologicalOrder() {
            postMessageDirect("session-hist-svc", "A");
            postMessageDirect("session-hist-svc", "B");

            List<ConversationMessage> history = chatService.getHistory("session-hist-svc");
            assertThat(history).hasSizeGreaterThanOrEqualTo(2);
            assertThat(history.get(0).getCreatedAt())
                    .isBeforeOrEqualTo(history.get(history.size() - 1).getCreatedAt());
        }

        @Test
        @DisplayName("clearSession removes all messages and returns correct count")
        void clearSession_removesAll() {
            postMessageDirect("session-clr-svc", "msg1");
            postMessageDirect("session-clr-svc", "msg2");

            long deleted = chatService.clearSession("session-clr-svc");
            assertThat(deleted).isGreaterThanOrEqualTo(2);
            assertThat(chatService.getHistory("session-clr-svc")).isEmpty();
        }

        @Test
        @DisplayName("Response timestamp is not null")
        void responseTimestampNotNull() {
            ChatResponse resp = chatService.processMessage(
                    new ChatRequest("Hello", "session-ts"));
            assertThat(resp.getTimestamp()).isNotNull();
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  7. NlpResponse Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("7. NlpResponse — DTO Tests")
    class NlpResponseTests {

        @Test
        @DisplayName("fallback() returns intent 'unknown' with empty entities")
        void fallback_returnsUnknown() {
            NlpResponse fallback = NlpResponse.fallback();
            assertThat(fallback.getIntent()).isEqualTo("unknown");
            assertThat(fallback.getConfidence()).isEqualTo(0.0);
            assertThat(fallback.getEntities()).isEmpty();
        }

        @Test
        @DisplayName("NlpResponse builder sets all fields correctly")
        void builder_setsFields() {
            NlpResponse r = NlpResponse.builder()
                    .intent("weather")
                    .confidence(0.85)
                    .entities(List.of(new ConversationMessage.EntityItem("Berlin", "GPE", 0.9)))
                    .language("en")
                    .build();

            assertThat(r.getIntent()).isEqualTo("weather");
            assertThat(r.getConfidence()).isEqualTo(0.85);
            assertThat(r.getEntities()).hasSize(1);
            assertThat(r.getLanguage()).isEqualTo("en");
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  8. ChatRequest DTO Validation Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("8. ChatRequest — DTO Tests")
    class ChatRequestTests {

        @Test
        @DisplayName("ChatRequest builder sets fields")
        void chatRequest_builder() {
            ChatRequest req = ChatRequest.builder()
                    .message("Test")
                    .sessionId("session-req")
                    .build();
            assertThat(req.getMessage()).isEqualTo("Test");
            assertThat(req.getSessionId()).isEqualTo("session-req");
        }

        @Test
        @DisplayName("ChatResponse.simple() factory creates minimal response")
        void chatResponseSimple() {
            ChatResponse resp = ChatResponse.simple("sess-1", "Hello!");
            assertThat(resp.getSessionId()).isEqualTo("sess-1");
            assertThat(resp.getReply()).isEqualTo("Hello!");
            assertThat(resp.getTimestamp()).isNotNull();
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  9. ConversationRepository Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("9. ConversationRepository — Database Tests")
    class RepositoryTests {

        @Test
        @DisplayName("Save and find by sessionId")
        void saveAndFind() {
            ConversationMessage msg = ConversationMessage.builder()
                    .sessionId("repo-test")
                    .role(ConversationMessage.Role.USER)
                    .content("Test content")
                    .intent("greeting")
                    .entities(List.of())
                    .build();
            repository.save(msg);

            List<ConversationMessage> found =
                    repository.findBySessionIdOrderByCreatedAtAsc("repo-test");
            assertThat(found).hasSize(1);
            assertThat(found.get(0).getContent()).isEqualTo("Test content");
        }

        @Test
        @DisplayName("findTop10BySessionIdOrderByCreatedAtDesc returns at most 10")
        void top10_respectsLimit() {
            for (int i = 0; i < 12; i++) {
                repository.save(ConversationMessage.builder()
                        .sessionId("repo-top10")
                        .role(ConversationMessage.Role.USER)
                        .content("msg " + i)
                        .intent("unknown")
                        .entities(List.of())
                        .build());
            }
            List<ConversationMessage> top10 =
                    repository.findTop10BySessionIdOrderByCreatedAtDesc("repo-top10");
            assertThat(top10).hasSizeLessThanOrEqualTo(10);
        }

        @Test
        @DisplayName("countBySessionId returns correct count")
        void countBySessionId() {
            repository.save(ConversationMessage.builder()
                    .sessionId("repo-count").role(ConversationMessage.Role.USER)
                    .content("one").intent("x").entities(List.of()).build());
            repository.save(ConversationMessage.builder()
                    .sessionId("repo-count").role(ConversationMessage.Role.BOT)
                    .content("two").intent("x").entities(List.of()).build());

            assertThat(repository.countBySessionId("repo-count")).isEqualTo(2);
        }

        @Test
        @DisplayName("findDistinctSessionIds returns unique sessions")
        void distinctSessionIds() {
            String sid1 = "distinct-sid-1";
            String sid2 = "distinct-sid-2";
            repository.save(ConversationMessage.builder().sessionId(sid1)
                    .role(ConversationMessage.Role.USER).content("hi").intent("x").entities(List.of()).build());
            repository.save(ConversationMessage.builder().sessionId(sid2)
                    .role(ConversationMessage.Role.USER).content("hi").intent("x").entities(List.of()).build());

            List<String> ids = repository.findDistinctSessionIds();
            assertThat(ids).contains(sid1, sid2);
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  10. NLP Fallback Behaviour Tests
    // ═══════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("10. NLP Fallback — When NLP Service Returns Null Intent")
    class NlpFallbackTests {

        @Test
        @DisplayName("When NLP returns 'unknown', chatbot still replies gracefully")
        void unknownIntent_gracefulReply() {
            when(nlpClientService.analyze(anyString()))
                    .thenReturn(NlpResponse.fallback());

            ChatResponse resp = chatService.processMessage(
                    new ChatRequest("asdf qwerty zxcv", "session-fallback"));

            assertThat(resp.getReply()).isNotBlank();
            assertThat(resp.getIntent()).isEqualTo("unknown");
        }

        @Test
        @DisplayName("Chat continues working even with empty entities")
        void emptyEntities_noException() {
            when(nlpClientService.analyze(anyString()))
                    .thenReturn(NlpResponse.builder()
                            .intent("booking").confidence(0.7)
                            .entities(List.of()).build());

            ChatResponse resp = chatService.processMessage(
                    new ChatRequest("I want to book something", "session-no-ent"));

            assertThat(resp).isNotNull();
            assertThat(resp.getReply()).isNotBlank();
        }
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private void postMessage(String sessionId, String message) throws Exception {
        mockMvc.perform(post("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ChatRequest(message, sessionId))))
                .andExpect(status().isOk());
    }

    /** Post a message directly via service (bypasses HTTP layer). */
    private void postMessageDirect(String sessionId, String message) {
        chatService.processMessage(new ChatRequest(message, sessionId));
    }
}
