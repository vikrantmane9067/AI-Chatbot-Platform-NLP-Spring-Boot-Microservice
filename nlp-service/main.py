"""
AI Chatbot Platform — Python NLP Microservice
==============================================

FastAPI service that performs:
  - Named Entity Recognition (NER) using spaCy en_core_web_md
  - Rule-based Intent Classification with confidence scoring
  - Language detection fallback

Endpoints
---------
  POST /analyze   — main NLP analysis
  GET  /health    — liveness probe
  GET  /intents   — list all supported intents
"""

from __future__ import annotations

import logging
import re
import time
from contextlib import asynccontextmanager
from typing import Any

import spacy
from fastapi import FastAPI, HTTPException, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

# ── Logging ───────────────────────────────────────────────────────────────────

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s — %(message)s",
)
logger = logging.getLogger("nlp-service")

# ── spaCy model (loaded once at startup) ──────────────────────────────────────

nlp_model: spacy.Language | None = None


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Load spaCy model on startup, release on shutdown."""
    global nlp_model
    logger.info("Loading spaCy model en_core_web_md …")
    start = time.time()
    nlp_model = spacy.load("en_core_web_md")
    logger.info("spaCy model loaded in %.2f s", time.time() - start)
    yield
    logger.info("NLP service shutting down.")


# ── FastAPI app ───────────────────────────────────────────────────────────────

app = FastAPI(
    title="AI Chatbot NLP Service",
    description="Intent detection + Entity extraction using spaCy",
    version="1.0.0",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

# ── Request / Response schemas ────────────────────────────────────────────────


class AnalyzeRequest(BaseModel):
    """Input payload for the /analyze endpoint."""
    text: str = Field(..., min_length=1, max_length=2000,
                      description="The user's message to analyse")


class EntityItem(BaseModel):
    """A single named entity extracted by spaCy."""
    text: str
    label: str
    score: float = Field(default=1.0, ge=0.0, le=1.0)


class AnalyzeResponse(BaseModel):
    """Output payload from the /analyze endpoint."""
    intent: str
    confidence: float = Field(..., ge=0.0, le=1.0)
    entities: list[EntityItem]
    language: str = "en"


# ── Intent classification ─────────────────────────────────────────────────────

# Pattern → (intent_label, base_confidence)
# Patterns are evaluated in order; first match wins.
INTENT_PATTERNS: list[tuple[re.Pattern, str, float]] = [
    (re.compile(r"\b(hi|hello|hey|howdy|greetings|good\s*(morning|afternoon|evening))\b",
                re.IGNORECASE), "greeting", 0.95),
    (re.compile(r"\b(bye|goodbye|see\s+you|later|take\s+care|farewell|cya)\b",
                re.IGNORECASE), "farewell", 0.92),
    (re.compile(r"\b(weather|temperature|forecast|rain|snow|sunny|cloudy|humid)\b",
                re.IGNORECASE), "weather", 0.88),
    (re.compile(r"\b(book|reserve|reservation|flight|hotel|ticket|appointment|schedule)\b",
                re.IGNORECASE), "booking", 0.90),
    (re.compile(r"\b(help|assist|support|guide|how\s+do|what\s+can|capabilities)\b",
                re.IGNORECASE), "help", 0.85),
    (re.compile(r"\b(thanks|thank\s+you|thx|cheers|appreciate|grateful)\b",
                re.IGNORECASE), "thanks", 0.93),
    (re.compile(r"\b(your\s+name|who\s+are\s+you|what\s+are\s+you|identify)\b",
                re.IGNORECASE), "name", 0.89),
    (re.compile(r"\b(joke|funny|laugh|humor|entertain)\b",
                re.IGNORECASE), "joke", 0.82),
    (re.compile(r"\b(time|clock|hour|minute|what\s+time)\b",
                re.IGNORECASE), "time", 0.80),
    (re.compile(r"\b(news|headline|latest|update|current\s+events)\b",
                re.IGNORECASE), "news", 0.78),
    (re.compile(r"\b(calculat|math|add|subtract|multiply|divide|\d+\s*[\+\-\*\/]\s*\d+)\b",
                re.IGNORECASE), "calculation", 0.83),
]


def classify_intent(text: str) -> tuple[str, float]:
    """
    Classify the intent of the given text using rule-based pattern matching.

    Returns:
        Tuple of (intent_label, confidence_score).
        Falls back to ('unknown', 0.40) if no pattern matches.
    """
    for pattern, intent, confidence in INTENT_PATTERNS:
        if pattern.search(text):
            # Boost confidence slightly if pattern matches multiple times
            match_count = len(pattern.findall(text))
            boosted = min(confidence + (match_count - 1) * 0.02, 1.0)
            return intent, round(boosted, 4)
    return "unknown", 0.40


def extract_entities(doc: spacy.tokens.Doc) -> list[EntityItem]:
    """
    Extract named entities from a spaCy doc and convert to EntityItem list.

    Filters out entities with very short text (likely noise).
    """
    return [
        EntityItem(
            text=ent.text.strip(),
            label=ent.label_,
            score=round(ent._.get("score", 1.0) if ent.has_extension("score") else 1.0, 4),
        )
        for ent in doc.ents
        if len(ent.text.strip()) > 1
    ]


# ── Middleware: request timing ────────────────────────────────────────────────


@app.middleware("http")
async def add_process_time_header(request: Request, call_next):
    start = time.time()
    response = await call_next(request)
    duration_ms = round((time.time() - start) * 1000, 2)
    response.headers["X-Process-Time-Ms"] = str(duration_ms)
    return response


# ── Endpoints ─────────────────────────────────────────────────────────────────


@app.post(
    "/analyze",
    response_model=AnalyzeResponse,
    summary="Analyse text for intent + entities",
    description="Accepts a user message and returns the detected intent, "
                "confidence score, and named entities extracted by spaCy.",
)
async def analyze(request: AnalyzeRequest) -> AnalyzeResponse:
    """
    Main NLP endpoint.

    1. Run spaCy NER on the input text.
    2. Classify intent using rule-based patterns.
    3. Return intent, confidence, and entities.
    """
    if nlp_model is None:
        raise HTTPException(status_code=503, detail="NLP model not yet loaded")

    text = request.text.strip()
    logger.debug("Analysing: '%s'", text[:80])

    # spaCy processing
    doc = nlp_model(text)

    # Entity extraction
    entities = extract_entities(doc)

    # Intent classification
    intent, confidence = classify_intent(text)

    # If no intent found but we have location entities, lean toward "location"
    if intent == "unknown" and any(e.label in ("GPE", "LOC") for e in entities):
        intent = "location"
        confidence = 0.65

    logger.info("intent=%s conf=%.2f entities=%d", intent, confidence, len(entities))

    return AnalyzeResponse(
        intent=intent,
        confidence=confidence,
        entities=entities,
        language="en",
    )


@app.get(
    "/health",
    summary="Health probe",
    description="Returns UP when the service and model are ready.",
)
async def health() -> dict[str, Any]:
    model_ready = nlp_model is not None
    return {
        "status": "UP" if model_ready else "STARTING",
        "model": "en_core_web_md",
        "model_ready": model_ready,
        "service": "ai-chatbot-nlp",
    }


@app.get(
    "/intents",
    summary="List supported intents",
    description="Returns all intent labels the classifier can detect.",
)
async def list_intents() -> dict[str, Any]:
    intents = [intent for _, intent, _ in INTENT_PATTERNS] + ["unknown", "location"]
    return {"intents": sorted(set(intents)), "count": len(set(intents))}


# ── Exception handler ─────────────────────────────────────────────────────────


@app.exception_handler(Exception)
async def generic_exception_handler(request: Request, exc: Exception):
    logger.error("Unhandled exception: %s", exc, exc_info=True)
    return JSONResponse(
        status_code=500,
        content={"detail": "Internal server error", "service": "nlp"},
    )


# ── Dev entrypoint ────────────────────────────────────────────────────────────

if __name__ == "__main__":
    import uvicorn
    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=True, log_level="debug")
