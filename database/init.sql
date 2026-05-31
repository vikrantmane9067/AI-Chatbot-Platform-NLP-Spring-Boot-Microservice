-- ============================================================
--  AI Chatbot Platform — Database Initialization Script
--  MySQL 8.0
-- ============================================================

CREATE DATABASE IF NOT EXISTS chatbot_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE chatbot_db;

-- ── conversation_messages ──────────────────────────────────
CREATE TABLE IF NOT EXISTS conversation_messages (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    session_id    VARCHAR(128)   NOT NULL COMMENT 'Client session / user identifier',
    role          ENUM('USER','BOT') NOT NULL COMMENT 'Who sent the message',
    content       TEXT           NOT NULL COMMENT 'Raw message text',
    intent        VARCHAR(128)   NULL     COMMENT 'NLP-detected intent (e.g. greeting, weather)',
    entities      LONGTEXT       NULL     COMMENT 'Extracted entities as JSON array',
    created_at    DATETIME(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    INDEX idx_session_created (session_id, created_at)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Stores all chatbot conversation turns';

-- ── conversation_sessions (optional summary table) ─────────
CREATE TABLE IF NOT EXISTS conversation_sessions (
    session_id    VARCHAR(128)   NOT NULL,
    created_at    DATETIME(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    last_active   DATETIME(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
                                          ON UPDATE CURRENT_TIMESTAMP(3),
    message_count INT UNSIGNED   NOT NULL DEFAULT 0,
    PRIMARY KEY (session_id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Session metadata for each chat session';

-- ── Seed data (optional smoke-test rows) ──────────────────
INSERT INTO conversation_sessions (session_id, message_count) VALUES
    ('demo-session-001', 0),
    ('demo-session-002', 0);
