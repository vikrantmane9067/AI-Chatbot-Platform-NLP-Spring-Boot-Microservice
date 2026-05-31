import { useEffect, useRef } from 'react'
import { useChat } from '../context/ChatContext'
import MessageBubble from './MessageBubble'

/**
 * ChatWindow — the scrollable message list + typing indicator.
 *
 * Auto-scrolls to the bottom whenever new messages arrive or typing starts.
 */
export default function ChatWindow() {
  const { messages, isTyping, error, dismissError } = useChat()
  const bottomRef = useRef(null)

  // Auto-scroll on new messages / typing
  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, isTyping])

  return (
    <div className="flex-1 overflow-y-auto px-4 py-6 space-y-6">

      {/* ── Empty state ──────────────────────────────────────── */}
      {messages.length === 0 && !isTyping && (
        <div className="empty-state flex flex-col items-center justify-center h-full text-center px-8 py-16">
          <div className="w-24 h-24 rounded-full bg-gradient-to-br from-brand-600 to-violet-700
                          flex items-center justify-center text-5xl mb-6 glow-brand animate-pulse">
            🤖
          </div>
          <h2 className="text-2xl font-bold gradient-text mb-3">
            Meet JARVIS
          </h2>
          <p className="text-gray-400 text-sm max-w-sm leading-relaxed mb-8">
            Your AI-powered chatbot with real-time NLP. Ask me anything — bookings,
            weather, general knowledge, or just say hello!
          </p>

          {/* Suggestion chips */}
          <div className="flex flex-wrap justify-center gap-2">
            {[
              '👋 Say hello',
              '✈️ Book a flight to Paris',
              '🌤️ How is the weather?',
              '😄 Tell me a joke',
              '❓ What can you do?',
            ].map((suggestion) => (
              <SuggestionChip key={suggestion} text={suggestion} />
            ))}
          </div>
        </div>
      )}

      {/* ── Messages ─────────────────────────────────────────── */}
      {messages.map((msg) => (
        <MessageBubble key={msg.id} message={msg} />
      ))}

      {/* ── Typing indicator ─────────────────────────────────── */}
      {isTyping && (
        <div className="flex items-end gap-3 animate-fade-in">
          {/* Bot avatar */}
          <div className="flex-shrink-0 w-8 h-8 rounded-full bg-gradient-to-br from-brand-700 to-brand-900
                          flex items-center justify-center text-sm border border-brand-500/30">
            🤖
          </div>
          <div className="bubble-bot px-4 py-3 rounded-2xl rounded-bl-sm flex items-center gap-1.5">
            <div className="typing-dot" />
            <div className="typing-dot" />
            <div className="typing-dot" />
          </div>
        </div>
      )}

      {/* ── Error toast ───────────────────────────────────────── */}
      {error && (
        <div className="animate-slide-up mx-4 px-4 py-3 rounded-xl
                        bg-red-900/30 border border-red-500/30 text-red-300 text-sm
                        flex items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <span>⚠️</span>
            <span>{error}</span>
          </div>
          <button
            onClick={dismissError}
            className="text-red-400 hover:text-red-200 transition-colors text-lg leading-none"
            aria-label="Dismiss error"
          >
            ×
          </button>
        </div>
      )}

      {/* Scroll anchor */}
      <div ref={bottomRef} />
    </div>
  )
}

/**
 * SuggestionChip — clickable prompt chip in the empty state.
 */
function SuggestionChip({ text }) {
  const { send } = useChat()
  // Strip the emoji prefix for the actual message
  const message = text.replace(/^[\u{1F300}-\u{1FFFF}\u{2600}-\u{27BF}\s]+/u, '').trim()

  return (
    <button
      onClick={() => send(message || text)}
      className="glass px-4 py-2 rounded-full text-sm text-gray-300
                 hover:text-white hover:border-brand-500/50 hover:bg-brand-900/30
                 transition-all duration-200 cursor-pointer"
    >
      {text}
    </button>
  )
}
