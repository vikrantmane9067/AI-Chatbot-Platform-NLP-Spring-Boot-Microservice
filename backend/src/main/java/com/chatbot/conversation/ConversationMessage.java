package com.chatbot.conversation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Persistent entity representing a single turn in a conversation.
 * One row == one message (either from the USER or the BOT).
 *
 * <p>The {@code entities} field is stored as a JSON string using a custom
 * {@link EntityListConverter}. This works in both H2 (tests) and MySQL (production).
 */
@Entity
@Table(
    name = "conversation_messages",
    indexes = {
        @Index(name = "idx_session_created", columnList = "session_id, created_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "entities")
public class ConversationMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Client-supplied session identifier. Groups messages into a conversation. */
    @Column(name = "session_id", nullable = false, length = 128)
    private String sessionId;

    /** Who sent the message. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /** Raw text of the message. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** NLP-detected intent (e.g. "greeting", "weather", "booking"). */
    @Column(length = 128)
    private String intent;

    /**
     * JSON array of extracted entities, stored as a TEXT column.
     * Serialised/deserialised via {@link EntityListConverter}.
     * Works identically in H2 (tests) and MySQL (production).
     */
    @Convert(converter = EntityListConverter.class)
    @Column(name = "entities", columnDefinition = "TEXT")
    private List<EntityItem> entities;

    /** Timestamp with millisecond precision. */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ── Inner type for entity items stored in JSON column ────────────────────

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class EntityItem {
        private String text;
        private String label;
        private Double score;
    }

    /** Enum matching the DB ENUM column. */
    public enum Role {
        USER, BOT
    }

    // ── JPA AttributeConverter: List<EntityItem> ↔ JSON TEXT ─────────────────

    @Converter
    public static class EntityListConverter
            implements AttributeConverter<List<EntityItem>, String> {

        private static final ObjectMapper MAPPER = new ObjectMapper();
        private static final TypeReference<List<EntityItem>> TYPE_REF =
                new TypeReference<>() {};

        @Override
        public String convertToDatabaseColumn(List<EntityItem> attribute) {
            if (attribute == null || attribute.isEmpty()) return "[]";
            try {
                return MAPPER.writeValueAsString(attribute);
            } catch (JsonProcessingException e) {
                return "[]";
            }
        }

        @Override
        public List<EntityItem> convertToEntityAttribute(String dbData) {
            if (dbData == null || dbData.isBlank()) return new ArrayList<>();
            try {
                return MAPPER.readValue(dbData, TYPE_REF);
            } catch (JsonProcessingException e) {
                return new ArrayList<>();
            }
        }
    }
}
