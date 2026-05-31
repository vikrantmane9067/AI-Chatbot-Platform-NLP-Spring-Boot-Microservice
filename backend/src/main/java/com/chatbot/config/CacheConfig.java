package com.chatbot.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * Caffeine-based in-memory cache configuration.
 *
 * <p>Two named caches are defined:
 * <ul>
 *   <li><b>intent-cache</b>  – caches NLP intent analysis results keyed by
 *       normalized message text; expires after 10 minutes.</li>
 *   <li><b>session-cache</b> – caches the last N messages for a session to
 *       avoid repeated DB queries; expires after 30 minutes.</li>
 * </ul>
 */
@Configuration
public class CacheConfig {

    /** Cache name for NLP intent results. */
    public static final String INTENT_CACHE = "intent-cache";

    /** Cache name for recent session context. */
    public static final String SESSION_CACHE = "session-cache";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager(INTENT_CACHE, SESSION_CACHE);
        manager.setCaffeine(caffeineSpec());
        return manager;
    }

    /**
     * Default Caffeine spec used for all caches.
     * Individual caches can override via named specs if needed.
     */
    private Caffeine<Object, Object> caffeineSpec() {
        return Caffeine.newBuilder()
                .maximumSize(1_000)
                .expireAfterWrite(10, TimeUnit.MINUTES)
                .recordStats(); // enables cache hit/miss metrics
    }
}
