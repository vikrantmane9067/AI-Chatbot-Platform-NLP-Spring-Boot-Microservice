package com.chatbot.conversation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO representing the response from the Python NLP microservice.
 *
 * <p>Maps to the JSON returned by {@code POST /analyze}:
 * <pre>
 * {
 *   "intent":     "booking",
 *   "confidence": 0.91,
 *   "entities":   [{"text":"Paris","label":"GPE","score":0.99}],
 *   "language":   "en"
 * }
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NlpResponse {

    /** Detected intent label. */
    private String intent;

    /** Confidence score [0.0 – 1.0] for the detected intent. */
    private double confidence;

    /** Named entities extracted by spaCy. */
    private List<ConversationMessage.EntityItem> entities;

    /** Detected language code (e.g. "en"). */
    private String language;

    /**
     * Returns a fallback {@link NlpResponse} used when the NLP service
     * is unavailable.
     */
    public static NlpResponse fallback() {
        return NlpResponse.builder()
                .intent("unknown")
                .confidence(0.0)
                .entities(List.of())
                .language("en")
                .build();
    }
}
