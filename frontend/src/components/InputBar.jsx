import { useState, useRef, useCallback } from 'react'
import { useChat } from '../context/ChatContext'

/**
 * InputBar — the message composition bar at the bottom of the chat.
 *
 * Features:
 * - Auto-expanding textarea (up to 5 lines)
 * - Send on Enter (Shift+Enter for newline)
 * - Character counter approaching limit
 * - Disabled + spinner during bot typing
 */
const MAX_CHARS = 2000

export default function InputBar() {
  const [text, setText] = useState('')
  const { send, isTyping } = useChat()
  const textareaRef = useRef(null)

  const charsLeft = MAX_CHARS - text.length
  const canSend   = text.trim().length > 0 && !isTyping && charsLeft >= 0

  const handleSend = useCallback(async () => {
    if (!canSend) return
    const msg = text.trim()
    setText('')
    // Reset height
    if (textareaRef.current) {
      textareaRef.current.style.height = 'auto'
    }
    await send(msg)
  }, [canSend, text, send])

  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault()
      handleSend()
    }
  }

  const handleChange = (e) => {
    setText(e.target.value)
    // Auto-resize
    const ta = textareaRef.current
    if (ta) {
      ta.style.height = 'auto'
      ta.style.height = Math.min(ta.scrollHeight, 140) + 'px'
    }
  }

  return (
    <div className="px-4 pb-4 pt-2">
      {/* Character warning */}
      {charsLeft < 200 && (
        <div className={`text-right text-xs mb-1 transition-colors
          ${charsLeft < 50 ? 'text-red-400' : 'text-yellow-500'}`}>
          {charsLeft} characters remaining
        </div>
      )}

      <div className="glass rounded-2xl p-3 flex items-end gap-3">
        {/* Textarea */}
        <textarea
          id="chat-input"
          ref={textareaRef}
          value={text}
          onChange={handleChange}
          onKeyDown={handleKeyDown}
          placeholder="Type your message… (Enter to send, Shift+Enter for newline)"
          maxLength={MAX_CHARS}
          rows={1}
          disabled={isTyping}
          className="flex-1 bg-transparent resize-none outline-none text-gray-100
                     placeholder-gray-500 text-sm leading-relaxed
                     disabled:opacity-50 min-h-[36px] max-h-[140px]
                     input-ring rounded-lg px-3 py-2"
          aria-label="Chat message input"
          aria-multiline="true"
        />

        {/* Send button */}
        <button
          id="send-button"
          onClick={handleSend}
          disabled={!canSend}
          className="btn-send flex-shrink-0 w-10 h-10 rounded-xl
                     flex items-center justify-center text-white"
          aria-label="Send message"
        >
          {isTyping ? (
            /* Spinner when bot is typing */
            <svg className="animate-spin w-4 h-4" viewBox="0 0 24 24" fill="none">
              <circle className="opacity-25" cx="12" cy="12" r="10"
                      stroke="currentColor" strokeWidth="4" />
              <path className="opacity-75" fill="currentColor"
                    d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
            </svg>
          ) : (
            /* Send icon */
            <svg viewBox="0 0 24 24" fill="none" className="w-5 h-5"
                 stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <line x1="22" y1="2" x2="11" y2="13" />
              <polygon points="22 2 15 22 11 13 2 9 22 2" />
            </svg>
          )}
        </button>
      </div>

      {/* Keyboard hint */}
      <p className="text-center text-xs text-gray-600 mt-2">
        Press <kbd className="px-1 py-0.5 rounded bg-surface-elevated text-gray-500 text-xs font-mono">Enter</kbd> to send
        &nbsp;·&nbsp;
        <kbd className="px-1 py-0.5 rounded bg-surface-elevated text-gray-500 text-xs font-mono">Shift+Enter</kbd> for new line
      </p>
    </div>
  )
}
