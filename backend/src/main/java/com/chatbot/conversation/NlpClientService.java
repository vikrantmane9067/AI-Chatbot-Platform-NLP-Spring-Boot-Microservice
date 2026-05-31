package com.chatbot.conversation;

import com.chatbot.config.CacheConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * HTTP client that calls the Python FastAPI NLP microservice.
 *
 * <p>The {@link #analyze(String)} method is annotated with
 * {@code @Cacheable("intent-cache")} so that identical messages are only
 * sent to the NLP service once per cache window (default 10 minutes).
 * This avoids redundant network calls for common phrases like "hello" or "help".
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class NlpClientService {

    @Qualifier("nlpRestClient")
    private final RestClient restClient;

    /**
     * Sends {@code text} to the NLP service and returns the analysis result.
     *
     * <p>The result is cached in {@link CacheConfig#INTENT_CACHE} using the
     * normalised text as key. If the NLP service is down, a fallback
     * {@link NlpResponse} is returned so the chatbot degrades gracefully.
     *
     * @param text the user message to analyse
     * @return {@link NlpResponse} from the NLP service or a fallback
     */
    /** Typed request body — ensures Jackson serialises to {"text":"..."} JSON. */
    private record NlpRequest(String text) {}

    @Cacheable(value = CacheConfig.INTENT_CACHE, key = "#text.toLowerCase().trim()")
    public NlpResponse analyze(String text) {
        log.debug("Calling NLP service for: '{}'", text);
        try {
            NlpResponse response = restClient.post()
                    .uri("/analyze")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new NlpRequest(text))
                    .retrieve()
                    .body(NlpResponse.class);

            if (response == null) {
                log.warn("NLP service returned null for text: '{}'", text);
                return NlpResponse.fallback();
            }

            log.debug("NLP result — intent={}, confidence={}, entities={}",
                    response.getIntent(), response.getConfidence(), response.getEntities());
            return response;

        } catch (RestClientException ex) {
            log.error("NLP service unavailable: {}. Using fallback.", ex.getMessage());
            return NlpResponse.fallback();
        }
    }
}
