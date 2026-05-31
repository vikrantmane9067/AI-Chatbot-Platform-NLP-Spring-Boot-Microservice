# 🤖 AI Chatbot Platform — NLP + Spring Boot Microservice

A **production-ready AI Chatbot Platform** built as a full-stack monorepo using Spring Boot 3.3, FastAPI (Python), React 18, and MySQL 8.

---

## 🏗️ Architecture Overview

```
┌─────────────────────────────────────────────────────────┐
│                    Browser (React 18)                    │
│                  Port 3000 (Nginx)                       │
└───────────────────────┬─────────────────────────────────┘
                        │ REST API
┌───────────────────────▼─────────────────────────────────┐
│              Spring Boot Backend (Java 21)               │
│                      Port 8080                          │
│   ┌──────────────┐  ┌──────────────┐  ┌─────────────┐  │
│   │  ChatService │  │ NlpClient    │  │   Cache     │  │
│   │  (Context)   │  │ (RestClient) │  │ (Caffeine)  │  │
│   └──────┬───────┘  └──────┬───────┘  └─────────────┘  │
└──────────│────────────────│─────────────────────────────┘
           │                │ REST
    ┌──────▼───────┐ ┌──────▼────────┐
    │   MySQL 8    │ │  FastAPI NLP  │
    │   Port 3306  │ │   Port 8000   │
    │   HikariCP   │ │    spaCy      │
    └──────────────┘ └───────────────┘
```

## 📁 Project Structure

```
ai-chatbot-platform/
├── docker-compose.yml
├── README.md
├── database/
│   └── init.sql
├── backend/                     # Spring Boot 3.3 / Java 21
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/chatbot/
│       ├── AiChatbotApplication.java
│       ├── config/
│       │   ├── CacheConfig.java
│       │   ├── RestClientConfig.java
│       │   └── WebConfig.java
│       ├── conversation/
│       │   ├── ConversationMessage.java
│       │   ├── ConversationRepository.java
│       │   ├── ChatRequest.java
│       │   ├── ChatResponse.java
│       │   ├── NlpResponse.java
│       │   ├── NlpClientService.java
│       │   ├── ChatService.java
│       │   └── ChatController.java
│       └── exception/
│           └── GlobalExceptionHandler.java
├── nlp-service/                 # Python FastAPI + spaCy
│   ├── Dockerfile
│   ├── requirements.txt
│   └── main.py
└── frontend/                    # React 18 + Vite + Tailwind
    ├── Dockerfile
    ├── nginx.conf
    ├── package.json
    ├── vite.config.js
    ├── tailwind.config.js
    ├── postcss.config.js
    ├── index.html
    └── src/
        ├── main.jsx
        ├── App.jsx
        ├── context/ChatContext.jsx
        ├── services/api.js
        └── components/
            ├── ChatWindow.jsx
            ├── MessageBubble.jsx
            └── InputBar.jsx
```

---

## 🚀 Quick Start

### Prerequisites
- Docker 24+ and Docker Compose v2
- (Optional for local dev) Java 21, Node 20, Python 3.11

### Run with Docker Compose

```bash
# Clone / enter repo
cd ai-chatbot-platform

# Build & start ALL services
docker compose up --build -d

# Watch logs
docker compose logs -f

# Open browser
open http://localhost:3000
```

> First run downloads ~1.5 GB of images and the spaCy model. Allow 3–5 minutes.

---

## 🧪 Test the API Directly

```bash
# Health check
curl http://localhost:8080/api/health

# Start a conversation
curl -X POST http://localhost:8080/api/chat \
  -H "Content-Type: application/json" \
  -d '{"message": "Hello, what is your name?", "sessionId": "user-123"}'

# Follow-up (same sessionId keeps context)
curl -X POST http://localhost:8080/api/chat \
  -H "Content-Type: application/json" \
  -d '{"message": "Can you tell me the weather?", "sessionId": "user-123"}'

# Get conversation history
curl http://localhost:8080/api/chat/history/user-123

# Test NLP directly
curl -X POST http://localhost:8000/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "Book a flight to New York tomorrow"}'
```

---

## ⚙️ Configuration

| Service   | Port | Config File                  |
|-----------|------|------------------------------|
| Frontend  | 3000 | `frontend/.env`              |
| Backend   | 8080 | `backend/src/.../application.yml` |
| NLP       | 8000 | Environment variables        |
| MySQL     | 3306 | docker-compose.yml env vars  |

---

## 🏎️ Performance Features

- **HikariCP**: Tuned pool (min=5, max=20, timeout=30s)
- **Spring Cache (Caffeine)**: Intent results cached for 10 minutes
- **Context Window**: Last 10 messages per session for multi-turn awareness
- **Connection Reuse**: RestClient with keep-alive for NLP calls

---

## 🧪 Running Tests

```bash
cd backend
./mvnw test
# or
mvn test -pl backend
```

---

## 🛑 Stop Services

```bash
docker compose down           # stop
docker compose down -v        # stop + remove volumes (wipes DB)
```
