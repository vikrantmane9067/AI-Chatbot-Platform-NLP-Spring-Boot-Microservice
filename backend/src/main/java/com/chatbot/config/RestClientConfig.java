package com.chatbot.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestClient;

/**
 * Configures the {@link RestClient} used by {@code NlpClientService}
 * to communicate with the Python FastAPI NLP microservice.
 *
 * <p>Uses the Spring-managed {@code RestClient.Builder} (auto-configured
 * with Jackson converters) to ensure JSON serialisation of request bodies.
 */
@Configuration
public class RestClientConfig {

    @Value("${app.nlp.base-url}")
    private String nlpBaseUrl;

    /**
     * NLP-specific {@link RestClient} built from Spring's auto-configured builder
     * which already has all HttpMessageConverters (including Jackson) registered.
     * Named "nlpRestClient" to avoid conflicts with other RestClient beans.
     */
    @Bean("nlpRestClient")
    public RestClient nlpRestClient(RestClient.Builder builder, ObjectMapper objectMapper) {
        return builder
                .baseUrl(nlpBaseUrl)
                .messageConverters(converters -> {
                    converters.clear();
                    converters.add(new MappingJackson2HttpMessageConverter(objectMapper));
                })
                .build();
    }
}
