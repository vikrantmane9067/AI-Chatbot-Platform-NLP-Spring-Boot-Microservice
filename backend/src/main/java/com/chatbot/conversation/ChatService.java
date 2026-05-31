package com.chatbot.conversation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Core service orchestrating multi-turn conversation logic.
 *
 * <p>Each intent has a dedicated handler method that produces rich,
 * context-aware responses. The booking flow is a full multi-step
 * state machine: destination → date → passengers → confirmation.
 *
 * <p>Supported intents:
 * <ul>
 *   <li>greeting  — personalised welcome based on conversation history</li>
 *   <li>farewell  — warm goodbye with session summary</li>
 *   <li>booking   — full multi-turn flight booking (4 steps)</li>
 *   <li>weather   — location-aware weather guidance</li>
 *   <li>help      — full capability listing</li>
 *   <li>thanks    — context-sensitive thank-you</li>
 *   <li>name      — self-introduction with tech stack</li>
 *   <li>joke      — rotating developer jokes</li>
 *   <li>time      — live server date/time</li>
 *   <li>location  — place info + booking offer</li>
 *   <li>calculation — live math evaluation</li>
 *   <li>news      — category-aware news sources</li>
 *   <li>unknown   — general-info KB + casual fallback</li>
 * </ul>
 */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional
public class ChatService {

    private final ConversationRepository repository;
    private final NlpClientService nlpClientService;

    @Value("${app.chat.context-window-size:10}")
    private int contextWindowSize;

    @Value("${app.chat.max-response-length:2000}")
    private int maxResponseLength;

    // ═══════════════════════════════════════════════════════════════════════
    //  Constant data
    // ═══════════════════════════════════════════════════════════════════════

    /** Rotating pool of developer jokes (randomly selected on each request). */
    private static final List<String> JOKES = List.of(
        "Why do Java developers wear glasses? Because they don't C#! 😄",
        "How many programmers does it take to change a light bulb? None — that's a hardware problem! 💡",
        "Why do programmers prefer dark mode? Because light attracts bugs! 🐛",
        "A SQL query walks into a bar and asks two tables: *'Can I JOIN you?'* 🍺",
        "Why was the JavaScript developer sad? Because he didn't know how to null his feelings! 😢",
        "What's a programmer's favourite hangout? The Foo Bar! 🍻",
        "Why do Python devs prefer snake_case? Because they're always hissing about readability! 🐍",
        "I would tell you a UDP joke, but you might not get it. 📡",
        "Debugging: being the detective in a crime movie where you are also the murderer. 🔍",
        "There are 10 kinds of people: those who understand binary, and those who don't. 01 😂"
    );

    /** General-knowledge knowledge base keyed by topic keywords. */
    private static final Map<String, String> KNOWLEDGE_BASE = Map.ofEntries(
        Map.entry("java",
            "☕ **Java** is a strongly-typed, object-oriented language created by Sun Microsystems in 1995. "
            + "Its *write once, run anywhere* principle works through the JVM. It is used in enterprise backends, Android, and big data pipelines."),
        Map.entry("spring",
            "🍃 **Spring Boot** simplifies building production-ready microservices and REST APIs in Java. "
            + "It provides auto-configuration, embedded Tomcat, HikariCP pooling, and seamless JPA integration."),
        Map.entry("python",
            "🐍 **Python** is a versatile, high-level language celebrated for readability and simplicity. "
            + "It dominates AI/ML, data science, scripting, and web development (Django, FastAPI)."),
        Map.entry("ai",
            "🤖 **Artificial Intelligence** simulates human cognition in machines. "
            + "It encompasses machine learning, deep learning, NLP, computer vision, and robotics."),
        Map.entry("nlp",
            "🧠 **Natural Language Processing** enables computers to understand human language. "
            + "spaCy, Hugging Face Transformers, and BERT are leading NLP tools powering chatbots, translators, and search engines."),
        Map.entry("cloud",
            "☁️ **Cloud Computing** delivers on-demand computing resources over the internet. "
            + "AWS, Google Cloud, and Azure offer servers, databases, storage, and AI services at any scale."),
        Map.entry("api",
            "🔌 **API (Application Programming Interface)** is a contract that lets different software systems communicate. "
            + "REST APIs (like this chatbot!) use HTTP methods and JSON to transfer data."),
        Map.entry("docker",
            "🐋 **Docker** packages applications into portable containers that run identically everywhere. "
            + "It eliminates 'works on my machine' problems and is the foundation of modern DevOps."),
        Map.entry("git",
            "🌿 **Git** is the world's most popular distributed version-control system. "
            + "GitHub, GitLab, and Bitbucket host billions of lines of open-source code tracked by Git."),
        Map.entry("microservice",
            "⚙️ **Microservices** is an architecture where an application is split into small, independent services "
            + "(like this platform: Spring Boot API + Python NLP service). Each service deploys and scales independently."),
        Map.entry("database",
            "🗄️ **Databases** store and retrieve structured data. SQL databases (MySQL, PostgreSQL) use tables and relations. "
            + "NoSQL options (MongoDB, Redis) offer flexible schemas and high throughput."),
        Map.entry("react",
            "⚛️ **React** is Meta's JavaScript library for building dynamic user interfaces. "
            + "Its virtual DOM and component model make it the most popular front-end framework today.")
    );

    /** Casual small-talk responses (randomly rotated). */
    private static final List<String> CASUAL_RESPONSES = List.of(
        "That's interesting! Tell me more — I love a good conversation. 😊",
        "Ha! You're fun to talk to! 😄 What else is on your mind?",
        "I see what you mean! Is there something specific I can help you with? 🌟",
        "Great point! Want to explore that topic further, or can I help with something practical? ✨",
        "Absolutely! 😎 What would you like to do next?",
        "Noted! I'm always here to chat or help. What's on your agenda? 💬"
    );

    private static final Random RNG = new Random();

    // ═══════════════════════════════════════════════════════════════════════
    //  Booking flow — state machine
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Represents which step of the booking flow the bot is currently waiting on.
     * Derived by inspecting the last bot message in the conversation history.
     */
    private enum BookingState {
        NONE,      // Not in a booking flow (or just starting)
        ASK_DEST,  // Bot asked "Where would you like to go?"
        ASK_DATE,  // Bot asked "What date would you like to travel?"
        ASK_PAX    // Bot asked "How many passengers?"
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Public API
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Processes the user's chat message end-to-end.
     *
     * @param request validated incoming request
     * @return populated {@link ChatResponse}
     */
    public ChatResponse processMessage(ChatRequest request) {
        String sessionId = request.getSessionId();
        String userText  = request.getMessage().trim();

        log.info("Processing message for session={}, text='{}'", sessionId, userText);

        // 1. Load context (last N messages, chronological)
        List<ConversationMessage> context = fetchContext(sessionId);

        // 2. Detect booking flow state from last bot message
        BookingState bookingState = detectBookingState(context);

        // 3. Run NLP intent detection
        NlpResponse nlp    = nlpClientService.analyze(userText);
        String intent      = nlp.getIntent();
        List<ConversationMessage.EntityItem> entities = nlp.getEntities();

        // 4. If we're mid-booking-flow, keep the booking intent active
        //    (unless the user explicitly says goodbye or asks for help)
        if (bookingState != BookingState.NONE
                && !intent.equals("farewell")
                && !intent.equals("help")) {
            intent = "booking";
        }

        // 5. Generate contextual reply
        String botReply = generateReply(intent, entities, userText, context, bookingState);

        // 6. Persist both messages
        persistMessage(sessionId, ConversationMessage.Role.USER,  userText,  intent, entities);
        persistMessage(sessionId, ConversationMessage.Role.BOT,   botReply,  intent, List.of());

        log.info("Reply generated for session={}, intent={}", sessionId, intent);

        return ChatResponse.builder()
                .sessionId(sessionId)
                .reply(botReply)
                .intent(intent)
                .entities(entities)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /** Returns full conversation history for a session (oldest-first). */
    @Transactional(readOnly = true)
    public List<ConversationMessage> getHistory(String sessionId) {
        return repository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }

    /** Deletes all messages for a session (e.g., "New Chat" button). */
    public long clearSession(String sessionId) {
        List<ConversationMessage> messages = repository.findBySessionIdOrderByCreatedAtAsc(sessionId);
        long count = messages.size();
        repository.deleteAll(messages);
        log.info("Cleared {} messages for session={}", count, sessionId);
        return count;
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Core routing
    // ═══════════════════════════════════════════════════════════════════════

    private String generateReply(String intent,
                                  List<ConversationMessage.EntityItem> entities,
                                  String userText,
                                  List<ConversationMessage> context,
                                  BookingState bookingState) {
        String reply = switch (intent) {
            case "greeting"    -> handleGreeting(context);
            case "farewell"    -> handleFarewell(context);
            case "booking"     -> handleBooking(entities, userText, context, bookingState);
            case "weather"     -> handleWeather(entities);
            case "help"        -> handleHelp();
            case "thanks"      -> handleThanks(context);
            case "name"        -> handleName();
            case "joke"        -> handleJoke();
            case "time"        -> handleTime();
            case "location"    -> handleLocation(entities, userText);
            case "calculation" -> handleCalculation(userText);
            case "news"        -> handleNews(userText);
            default            -> handleUnknown(userText, context);
        };

        return reply.length() > maxResponseLength
               ? reply.substring(0, maxResponseLength - 3) + "..."
               : reply;
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Intent handlers
    // ═══════════════════════════════════════════════════════════════════════

    // ── Greeting ───────────────────────────────────────────────────────────
    private String handleGreeting(List<ConversationMessage> context) {
        boolean isFirstMessage = context.isEmpty();
        if (isFirstMessage) {
            return "Hello! 👋 I'm **JARVIS** — your AI assistant powered by Spring Boot & NLP.\n\n"
                 + "Here's what I can do for you:\n"
                 + "✈️ **Book Flights** — full start-to-finish process\n"
                 + "🌤️ **Weather Info** — for any city worldwide\n"
                 + "⏰ **Current Time** — live date & time\n"
                 + "🧮 **Calculations** — instant math evaluation\n"
                 + "😄 **Jokes** — rotating developer humour\n"
                 + "📰 **News** — category-based source recommendations\n"
                 + "📍 **Locations** — place info + booking offer\n"
                 + "ℹ️ **General Info** — tech topics, programming, cloud\n"
                 + "💬 **Casual Chat** — I'm always here!\n\n"
                 + "What would you like to do today? 😊";
        }
        return "Welcome back! 😊 Great to hear from you again. How can I help you today?";
    }

    // ── Farewell ───────────────────────────────────────────────────────────
    private String handleFarewell(List<ConversationMessage> context) {
        long userTurns = context.stream()
                .filter(m -> m.getRole() == ConversationMessage.Role.USER)
                .count();
        if (userTurns == 0) {
            return "Goodbye! It was great to meet you! Come back anytime. 👋";
        }
        return String.format(
            "Goodbye! 👋 We had a great conversation (%d exchanges)!\n\n"
          + "Come back anytime — I'm always here to help. Have a wonderful day! 🌟",
            userTurns
        );
    }

    // ── Booking (multi-turn state machine) ─────────────────────────────────
    /**
     * Handles the complete flight booking flow across multiple turns:
     * <ol>
     *   <li>Ask for destination (or accept from initial message)</li>
     *   <li>Ask for travel date</li>
     *   <li>Ask for passenger count</li>
     *   <li>Generate booking confirmation with reference number</li>
     * </ol>
     */
    private String handleBooking(List<ConversationMessage.EntityItem> entities,
                                  String userText,
                                  List<ConversationMessage> context,
                                  BookingState bookingState) {

        // Collect all known booking details from history + current message
        Map<String, String> known = collectBookingDetails(context, entities, userText);

        String dest = known.get("destination");
        String date = known.get("date");
        String pax  = known.get("passengers");

        // ── Smart flow: skip steps if user already provided the info ─────
        // If we have everything → confirm
        if (dest != null && date != null && pax != null) {
            return generateBookingConfirmation(dest, date, pax);
        }

        // Otherwise step through based on what's missing
        return switch (bookingState) {

            case NONE, ASK_DEST -> {
                if (dest == null) {
                    yield "✈️ I'd love to help you book a flight!\n\n"
                        + "**Where would you like to go?**\n"
                        + "*(e.g., Paris, Tokyo, New York, London)*";
                }
                // Have destination — move to date
                yield String.format(
                    "✈️ Great choice! **%s** is a wonderful destination!\n\n"
                  + "📅 What date would you like to travel?\n"
                  + "*(e.g., June 15th, next Monday, 2024-12-25)*",
                    dest
                );
            }

            case ASK_DATE -> {
                if (date == null) {
                    yield "📅 Could you share the travel date?\n"
                        + "*(e.g., June 15, next Friday, 25th December)*";
                }
                yield String.format(
                    "📅 Perfect! **%s** on **%s** — noted!\n\n"
                  + "👥 How many passengers will be travelling?\n"
                  + "*(e.g., 1 adult, 2 passengers, family of 4)*",
                    dest != null ? dest : "your destination", date
                );
            }

            case ASK_PAX -> {
                // Try to extract a number from raw text if NLP didn't catch CARDINAL
                String extracted = pax != null ? pax : extractNumber(userText);
                if (extracted != null) {
                    yield generateBookingConfirmation(
                            dest != null ? dest : "your destination",
                            date != null ? date : "your selected date",
                            extracted
                    );
                }
                yield "👥 Almost there! How many passengers will be travelling?\n"
                    + "*(e.g., 1, 2 adults, family of 3)*";
            }
        };
    }

    /** Builds the final booking confirmation card. */
    private String generateBookingConfirmation(String dest, String date, String pax) {
        String ref = "JRV" + (10000 + RNG.nextInt(89999));
        return String.format(
            "🎉 **Booking Summary**\n\n"
          + "━━━━━━━━━━━━━━━━━━━━━━━━━\n"
          + "✈️  **Destination :** %s\n"
          + "📅  **Travel Date :** %s\n"
          + "👥  **Passengers  :** %s\n"
          + "🎫  **Booking Ref  :** #%s\n"
          + "━━━━━━━━━━━━━━━━━━━━━━━━━\n\n"
          + "✅ **Booking Confirmed!**\n"
          + "A confirmation would typically be sent to your registered email. 📧\n\n"
          + "Is there anything else I can help you with? 😊",
            dest, date, pax, ref
        );
    }

    // ── Weather ────────────────────────────────────────────────────────────
    private String handleWeather(List<ConversationMessage.EntityItem> entities) {
        List<String> places = entities.stream()
                .filter(e -> "GPE".equals(e.getLabel()) || "LOC".equals(e.getLabel()))
                .map(ConversationMessage.EntityItem::getText)
                .collect(Collectors.toList());

        if (places.isEmpty()) {
            return "🌤️ I'd love to give you weather info!\n\n"
                 + "I don't have a live weather feed yet, but here are the best free options:\n\n"
                 + "🔍 **Google** — type `[city] weather` for instant results\n"
                 + "🌐 **weather.com** — detailed hourly forecasts\n"
                 + "📱 **Your phone's Weather app** — always up to date\n"
                 + "🌍 **AccuWeather** — 15-day forecasts\n\n"
                 + "Which city did you want to check? Just ask again with the city name! 😊";
        }

        String location = String.join(" & ", places);
        return String.format(
            "🌤️ **Weather for %s**\n\n"
          + "Here's how to get the latest forecast instantly:\n\n"
          + "1. 🔍 Google: type **\"%s weather\"**\n"
          + "2. 🌐 Visit **weather.com** → search %s\n"
          + "3. 📱 Open **AccuWeather** → search %s\n\n"
          + "💡 *Tip: Google weather shows radar, hourly & 10-day forecasts for free!*\n\n"
          + "Would you like to **book a flight to %s**, or help with anything else? 😊",
            location, location, location, location, places.get(0)
        );
    }

    // ── Help ───────────────────────────────────────────────────────────────
    private String handleHelp() {
        return "🤖 **JARVIS — Full Capabilities**\n\n"
             + "━━━━━━━━━━━━━━━━━━━━━━━━━\n"
             + "✈️ **Flight Booking** *(multi-step flow)*\n"
             + "   Say: *'Book a flight to Paris'*\n"
             + "   → destination → date → passengers → confirmation\n\n"
             + "🌤️ **Weather Info**\n"
             + "   Say: *'What's the weather in Tokyo?'*\n"
             + "   → location-aware weather guidance\n\n"
             + "⏰ **Date & Time**\n"
             + "   Say: *'What time is it?'*\n"
             + "   → live server date, time & timezone\n\n"
             + "🧮 **Math Calculations**\n"
             + "   Say: *'What is 25 × 4 + 10?'*\n"
             + "   → evaluates any arithmetic expression\n\n"
             + "😄 **Jokes**\n"
             + "   Say: *'Tell me a joke'*\n"
             + "   → rotating pool of developer humour\n\n"
             + "📰 **News Topics**\n"
             + "   Say: *'Any tech news?'* or *'Business news'*\n"
             + "   → category-aware source recommendations\n\n"
             + "📍 **Location Info**\n"
             + "   Say: *'Tell me about London'*\n"
             + "   → place info + direct booking offer\n\n"
             + "ℹ️ **General Knowledge**\n"
             + "   Topics: Java, Python, AI, NLP, Docker, Cloud, Git, APIs…\n\n"
             + "💬 **Casual Conversation**\n"
             + "   Just chat — I'm always here! 😊\n"
             + "━━━━━━━━━━━━━━━━━━━━━━━━━\n\n"
             + "What would you like to do?";
    }

    // ── Thanks ─────────────────────────────────────────────────────────────
    private String handleThanks(List<ConversationMessage> context) {
        long interactions = context.stream()
                .filter(m -> m.getRole() == ConversationMessage.Role.USER)
                .count();
        if (interactions > 5) {
            return "You're very welcome! 😊 It's been a real pleasure helping you today!\n\n"
                 + "Is there anything else I can assist you with? I'm always here! 🌟";
        }
        return "You're very welcome! 😊 Happy to help!\n\n"
             + "Is there anything else you'd like to do? ✨";
    }

    // ── Name ───────────────────────────────────────────────────────────────
    private String handleName() {
        return "👋 I'm **JARVIS** — *Just A Rather Very Intelligent System!* 🤖\n\n"
             + "**Built with:**\n"
             + "☕ Spring Boot 3.3 · Java 21 (backend REST API)\n"
             + "🐍 Python FastAPI + spaCy NLP (intent & entity detection)\n"
             + "⚛️ React 18 + Vite + Tailwind CSS (frontend)\n"
             + "🗄️ H2 / MySQL + HikariCP (conversation storage)\n"
             + "⚡ Caffeine Cache (intent caching)\n\n"
             + "I can detect **13 intents**, extract named entities\n"
             + "(cities, dates, people, organisations) and maintain\n"
             + "**multi-turn conversations** — like your full booking flow!\n\n"
             + "What would you like to explore? 😊";
    }

    // ── Joke ───────────────────────────────────────────────────────────────
    private String handleJoke() {
        String joke = JOKES.get(RNG.nextInt(JOKES.size()));
        return "😄 Here's one for you:\n\n"
             + "> " + joke + "\n\n"
             + "*Want another one? Just say 'tell me a joke'!* 🎭";
    }

    // ── Time ───────────────────────────────────────────────────────────────
    private String handleTime() {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String time = now.format(DateTimeFormatter.ofPattern("hh:mm:ss a"));
        String date = now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy"));
        String zone = ZoneId.systemDefault().toString();
        return String.format(
            "⏰ **Current Date & Time**\n\n"
          + "🕐 **Time :** %s\n"
          + "📅 **Date :** %s\n"
          + "🌍 **Zone :** %s\n\n"
          + "Need anything else? 😊",
            time, date, zone
        );
    }

    // ── Location ───────────────────────────────────────────────────────────
    private String handleLocation(List<ConversationMessage.EntityItem> entities, String userText) {
        List<String> places = entities.stream()
                .filter(e -> "GPE".equals(e.getLabel()) || "LOC".equals(e.getLabel())
                          || "FAC".equals(e.getLabel()) || "ORG".equals(e.getLabel()))
                .map(ConversationMessage.EntityItem::getText)
                .collect(Collectors.toList());

        if (places.isEmpty()) {
            return "📍 You mentioned a location — could you be more specific?\n\n"
                 + "Try: *'Tell me about Paris'* or *'What's Tokyo like?'*";
        }

        String place = places.get(0);
        return String.format(
            "📍 **About %s**\n\n"
          + "Here's how to explore **%s** right now:\n\n"
          + "🌐 **Wikipedia** — Search '%s' for history & culture\n"
          + "🗺️ **Google Maps** — Navigate streets & landmarks\n"
          + "🏨 **Booking.com** — Hotels & accommodation\n"
          + "🍽️ **TripAdvisor** — Top restaurants & attractions\n\n"
          + "✈️ **Want to visit %s?**\n"
          + "Just say *'Book a flight to %s'* and I'll guide you through the booking! 😊",
            place, place, place, place, place
        );
    }

    // ── Calculation ────────────────────────────────────────────────────────
    /**
     * Evaluates arithmetic expressions using a recursive-descent parser.
     * Supported: +  −  *  /  %  ^  parentheses.
     * Text aliases: plus, minus, times, divided by, mod, power.
     */
    private String handleCalculation(String userText) {
        // Normalise text to a mathematical expression
        String expr = userText
                .replaceAll("(?i)what(?:'s| is| are)|calculate|compute|solve|evaluate|find|=|\\?", "")
                .replaceAll("(?i)\\bplus\\b",           "+")
                .replaceAll("(?i)\\bminus\\b",          "-")
                .replaceAll("(?i)\\btimes\\b|\\bmultiplied by\\b", "*")
                .replaceAll("(?i)\\bdivided by\\b|\\bover\\b",    "/")
                .replaceAll("(?i)\\bmod\\b|\\bmodulo\\b",         "%")
                .replaceAll("(?i)\\bto the power of\\b|\\bpow\\b|\\^", "^")
                .replaceAll("×", "*")   // unicode multiply sign
                .replaceAll("÷", "/")   // unicode divide sign
                .trim();

        try {
            double result = new MathEvaluator(expr).evaluate();
            String resultStr = (result == Math.floor(result) && !Double.isInfinite(result))
                    ? String.valueOf((long) result)
                    : String.format("%.4f", result).replaceAll("0+$", "").replaceAll("\\.$", "");
            return String.format(
                "🧮 **Result**\n\n`%s = %s`\n\nNeed another calculation? Just ask! 😊",
                expr.trim(), resultStr
            );
        } catch (Exception e) {
            return "🧮 I can handle arithmetic like:\n\n"
                 + "• `25 + 75` → **100**\n"
                 + "• `100 - 37` → **63**\n"
                 + "• `12 * 8` or `12 times 8` → **96**\n"
                 + "• `144 / 12` → **12**\n"
                 + "• `2 ^ 10` → **1024**\n"
                 + "• `(15 + 5) * 3` → **60**\n\n"
                 + "Try rephrasing! 😊";
        }
    }

    // ── News ───────────────────────────────────────────────────────────────
    private String handleNews(String userText) {
        String lower = userText.toLowerCase();

        String category, sources;
        if (lower.matches(".*\\b(tech|technology|software|ai|robot|startup|coding|programming).*")) {
            category = "Technology";
            sources  = "🖥️ **TechCrunch** — techcrunch.com\n"
                     + "💻 **The Verge** — theverge.com\n"
                     + "🤖 **Wired** — wired.com\n"
                     + "📱 **Ars Technica** — arstechnica.com";
        } else if (lower.matches(".*\\b(sport|football|cricket|soccer|basketball|tennis|rugby).*")) {
            category = "Sports";
            sources  = "⚽ **ESPN** — espn.com\n"
                     + "🏏 **BBC Sport** — bbc.com/sport\n"
                     + "🏀 **Sky Sports** — skysports.com\n"
                     + "🎾 **Eurosport** — eurosport.com";
        } else if (lower.matches(".*\\b(business|finance|market|stock|economy|invest|trade).*")) {
            category = "Business & Finance";
            sources  = "📈 **Bloomberg** — bloomberg.com\n"
                     + "💰 **Reuters** — reuters.com/business\n"
                     + "📊 **Financial Times** — ft.com\n"
                     + "🏦 **CNBC** — cnbc.com";
        } else if (lower.matches(".*\\b(health|medical|covid|virus|medicine|fitness|wellness).*")) {
            category = "Health & Science";
            sources  = "🏥 **WebMD** — webmd.com\n"
                     + "🔬 **ScienceDaily** — sciencedaily.com\n"
                     + "🩺 **WHO** — who.int\n"
                     + "🧬 **NIH News** — nih.gov/news";
        } else if (lower.matches(".*\\b(politi|government|election|world|international).*")) {
            category = "World & Politics";
            sources  = "🌐 **BBC World** — bbc.com/news/world\n"
                     + "📰 **Reuters** — reuters.com\n"
                     + "🗞️ **Al Jazeera** — aljazeera.com\n"
                     + "📺 **Guardian** — theguardian.com";
        } else {
            category = "General News";
            sources  = "🌐 **BBC News** — bbc.com/news\n"
                     + "📰 **Reuters** — reuters.com\n"
                     + "🗞️ **AP News** — apnews.com\n"
                     + "📺 **Google News** — news.google.com";
        }

        return String.format(
            "📰 **%s News**\n\n"
          + "I don't have a live news feed, but here are the best sources:\n\n"
          + "%s\n\n"
          + "💡 *Tip: Google News personalises your feed based on your reading habits!*\n\n"
          + "Want to explore a specific topic or category? 😊",
            category, sources
        );
    }

    // ── Unknown / Fallback ─────────────────────────────────────────────────
    private String handleUnknown(String userText, List<ConversationMessage> context) {
        String lower = userText.toLowerCase();

        // ── Check common conversational patterns ──────────────────────────
        if (lower.matches(".*\\b(how are you|how.?s it going|what.?s up|you ok|are you ok).*")) {
            return "I'm doing fantastic, thanks for asking! 😊 Always ready to help.\n\n"
                 + "What can I do for you today? ✨";
        }
        if (lower.matches(".*\\b(who made you|who created|who built|who developed|your creator).*")) {
            return handleName();
        }
        if (lower.matches(".*\\b(what can you do|capabilities|features|abilities).*")) {
            return handleHelp();
        }
        if (lower.matches(".*\\b(yes|yep|sure|ok|okay|alright|go ahead|proceed).*")
                && !context.isEmpty()) {
            // If user says "yes" after being asked something, give contextual response
            return "Great! Let's continue. 😊 What's the next detail you'd like to share?\n\n"
                 + "*(If you'd like to start fresh, just say 'help' to see all options!)*";
        }

        // ── Check general knowledge base ─────────────────────────────────
        for (Map.Entry<String, String> entry : KNOWLEDGE_BASE.entrySet()) {
            if (lower.contains(entry.getKey())) {
                return "ℹ️ **About " + capitalise(entry.getKey()) + "**\n\n"
                     + entry.getValue() + "\n\n"
                     + "Want to dive deeper into any specific aspect? 😊";
            }
        }

        // ── Casual fallback ───────────────────────────────────────────────
        String casual = CASUAL_RESPONSES.get(RNG.nextInt(CASUAL_RESPONSES.size()));
        return casual + "\n\n"
             + "💡 *Try asking me to: book a flight, check the time, solve a math problem, "
             + "tell a joke, or say 'help' for the full list!* 😊";
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Booking helper methods
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Determines the current booking flow state by inspecting the last
     * bot message in the conversation history.
     */
    private BookingState detectBookingState(List<ConversationMessage> context) {
        for (int i = context.size() - 1; i >= 0; i--) {
            ConversationMessage msg = context.get(i);
            if (msg.getRole() != ConversationMessage.Role.BOT) continue;

            String c = msg.getContent().toLowerCase();
            if (c.contains("how many passengers") || c.contains("how many people")
                    || c.contains("how many travellers") || c.contains("number of passenger")) {
                return BookingState.ASK_PAX;
            }
            if (c.contains("what date") || c.contains("which date")
                    || c.contains("travel date") || c.contains("departure date")
                    || c.contains("when would you like to travel")
                    || c.contains("like to travel?")) {
                return BookingState.ASK_DATE;
            }
            if (c.contains("where would you like to go") || c.contains("where are you heading")
                    || c.contains("where would you like") || c.contains("destination?")) {
                return BookingState.ASK_DEST;
            }
            // If last bot message is a confirmed booking, flow is complete
            if (c.contains("booking confirmed") || c.contains("booking ref")) {
                return BookingState.NONE;
            }
            break; // Only check the last bot message
        }
        return BookingState.NONE;
    }

    /**
     * Collects all known booking details (destination, date, passengers)
     * by scanning the full conversation history and the current message's entities.
     */
    private Map<String, String> collectBookingDetails(
            List<ConversationMessage> context,
            List<ConversationMessage.EntityItem> currentEntities,
            String userText) {

        Map<String, String> details = new LinkedHashMap<>();

        // Scan history for entities from USER messages
        for (ConversationMessage msg : context) {
            if (msg.getRole() != ConversationMessage.Role.USER) continue;
            if (msg.getEntities() == null) continue;
            for (ConversationMessage.EntityItem e : msg.getEntities()) {
                addEntityToDetails(details, e);
            }
        }

        // Add current message entities (may override if more specific)
        for (ConversationMessage.EntityItem e : currentEntities) {
            addEntityToDetails(details, e);
        }

        // Fallback: extract a number for passengers from raw text
        if (!details.containsKey("passengers")) {
            String num = extractNumber(userText);
            if (num != null) details.put("passengers", num + " passenger(s)");
        }

        return details;
    }

    private void addEntityToDetails(Map<String, String> details, ConversationMessage.EntityItem e) {
        String label = e.getLabel();
        String text  = e.getText();
        if ("GPE".equals(label) || "LOC".equals(label)) {
            details.putIfAbsent("destination", text);
        } else if ("DATE".equals(label) || "TIME".equals(label)) {
            details.putIfAbsent("date", text);
        } else if ("CARDINAL".equals(label) || "QUANTITY".equals(label)) {
            details.putIfAbsent("passengers", text);
        }
    }

    /** Extracts the first standalone integer from text (e.g., "2 adults" → "2"). */
    private String extractNumber(String text) {
        Matcher m = Pattern.compile("\\b([1-9]\\d?)\\b").matcher(text);
        return m.find() ? m.group(1) : null;
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Repository helper
    // ═══════════════════════════════════════════════════════════════════════

    private void persistMessage(String sessionId, ConversationMessage.Role role,
                                String content, String intent,
                                List<ConversationMessage.EntityItem> entities) {
        repository.save(ConversationMessage.builder()
                .sessionId(sessionId)
                .role(role)
                .content(content)
                .intent(intent)
                .entities(entities)
                .createdAt(LocalDateTime.now())
                .build());
    }

    private List<ConversationMessage> fetchContext(String sessionId) {
        List<ConversationMessage> recent =
                repository.findTop10BySessionIdOrderByCreatedAtDesc(sessionId);
        List<ConversationMessage> chronological = new ArrayList<>(recent);
        Collections.reverse(chronological);
        return chronological;
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Utility
    // ═══════════════════════════════════════════════════════════════════════

    private String capitalise(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ═══════════════════════════════════════════════════════════════════════
    //  Arithmetic expression evaluator (recursive-descent, no reflection)
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Evaluates arithmetic expressions supporting: + − * / % ^ ( ).
     * Built as an inner class to keep it self-contained and testable.
     */
    private static final class MathEvaluator {

        private final String expr;
        private int pos = -1;
        private int ch;

        MathEvaluator(String expr) {
            this.expr = expr.replaceAll("\\s+", "");
        }

        double evaluate() {
            advance();
            double result = parseExpr();
            if (pos < expr.length()) {
                throw new IllegalArgumentException("Unexpected char: " + (char) ch);
            }
            return result;
        }

        private void advance() {
            ch = (++pos < expr.length()) ? expr.charAt(pos) : -1;
        }

        private boolean consume(int expected) {
            if (ch == expected) { advance(); return true; }
            return false;
        }

        /** expr = term (('+' | '-') term)* */
        private double parseExpr() {
            double x = parseTerm();
            while (true) {
                if      (consume('+')) x += parseTerm();
                else if (consume('-')) x -= parseTerm();
                else return x;
            }
        }

        /** term = factor (('*' | '/' | '%') factor)* */
        private double parseTerm() {
            double x = parsePower();
            while (true) {
                if      (consume('*')) x *= parsePower();
                else if (consume('/')) x /= parsePower();
                else if (consume('%')) x %= parsePower();
                else return x;
            }
        }

        /** power = factor ('^' factor)? */
        private double parsePower() {
            double base = parseFactor();
            if (consume('^')) base = Math.pow(base, parseFactor());
            return base;
        }

        /** factor = ['-'] ( '(' expr ')' | number ) */
        private double parseFactor() {
            if (consume('+')) return parseFactor();
            if (consume('-')) return -parseFactor();

            if (consume('(')) {
                double x = parseExpr();
                consume(')');
                return x;
            }

            // Parse numeric literal
            int start = pos;
            while ((ch >= '0' && ch <= '9') || ch == '.') advance();
            if (pos == start) throw new IllegalArgumentException("Expected number at pos " + pos);
            return Double.parseDouble(expr.substring(start, pos));
        }
    }
}
