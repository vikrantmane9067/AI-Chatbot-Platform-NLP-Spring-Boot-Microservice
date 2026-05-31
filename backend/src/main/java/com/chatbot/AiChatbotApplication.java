package com.chatbot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Entry point for the AI Chatbot Backend.
 *
 * <p>Enabled features:
 * <ul>
 *   <li>{@code @EnableCaching}  – activates Caffeine-backed Spring Cache</li>
 *   <li>{@code @EnableAsync}    – allows non-blocking NLP calls if desired</li>
 * </ul>
 */
@SpringBootApplication
@EnableCaching
@EnableAsync
public class AiChatbotApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiChatbotApplication.class, args);
    }
}
