import { ChatProvider, useChat } from './context/ChatContext'
import ChatWindow from './components/ChatWindow'
import InputBar from './components/InputBar'

/**
 * App — root component.
 *
 * Wraps everything in <ChatProvider> so all children can access chat state.
 * Renders the full-viewport chat layout.
 */
export default function App() {
  return (
    <ChatProvider>
      <ChatLayout />
    </ChatProvider>
  )
}

/**
 * ChatLayout — the main shell: header + message area + input bar.
 */
function ChatLayout() {
  const { sessionId, messages, startNewSession, isConnected } = useChat()

  return (
    <div className="flex flex-col h-screen bg-surface">

      {/* ── Header ─────────────────────────────────────────────────── */}
      <header className="header-gradient flex items-center justify-between px-6 py-4 z-10">
        {/* Brand */}
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-brand-500 to-violet-600
                          flex items-center justify-center text-xl glow-brand-sm">
            🤖
          </div>
          <div>
            <h1 className="font-bold text-lg gradient-text leading-tight">JARVIS</h1>
            <p className="text-xs text-gray-400">AI Chatbot Platform</p>
          </div>
        </div>

        {/* Status + Controls */}
        <div className="flex items-center gap-4">
          {/* Connection indicator */}
          <div className="flex items-center gap-2">
            <div className={`w-2 h-2 rounded-full ${
              isConnected ? 'status-dot' : 'bg-red-500 shadow-red-500/50'
            }`} />
            <span className="text-xs text-gray-400 hidden sm:block">
              {isConnected ? 'Online' : 'Offline'}
            </span>
          </div>

          {/* Message count badge */}
          {messages.length > 0 && (
            <div className="hidden sm:flex items-center gap-1 px-2 py-1 rounded-lg
                            bg-brand-900/40 border border-brand-700/30">
              <span className="text-xs text-brand-300">{messages.length}</span>
              <span className="text-xs text-gray-500">msgs</span>
            </div>
          )}

          {/* Session ID */}
          <div className="hidden md:flex items-center gap-1 px-2 py-1 rounded-lg
                          bg-surface-elevated border border-surface-border">
            <span className="text-xs text-gray-500 font-mono">{sessionId}</span>
          </div>

          {/* New Chat button */}
          <button
            id="new-chat-button"
            onClick={startNewSession}
            className="flex items-center gap-2 px-3 py-2 rounded-xl
                       bg-brand-800/40 border border-brand-600/30 text-brand-300
                       hover:bg-brand-700/40 hover:text-white hover:border-brand-500/50
                       transition-all duration-200 text-sm font-medium"
            aria-label="Start new chat session"
          >
            <svg viewBox="0 0 24 24" fill="none" className="w-4 h-4"
                 stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M12 5v14M5 12h14" />
            </svg>
            <span className="hidden sm:block">New Chat</span>
          </button>
        </div>
      </header>

      {/* ── Main chat area ──────────────────────────────────────────── */}
      <main className="flex-1 flex flex-col overflow-hidden">
        {/* Subtle background grid */}
        <div className="absolute inset-0 opacity-[0.02] pointer-events-none"
             style={{ backgroundImage: 'radial-gradient(#6366f1 1px, transparent 1px)', backgroundSize: '24px 24px' }} />

        <ChatWindow />
        <InputBar />
      </main>

      {/* ── Footer ─────────────────────────────────────────────────── */}
      <footer className="text-center py-2 text-xs text-gray-600 border-t border-surface-border">
        Powered by Spring Boot 3.3 · FastAPI · spaCy · React 18
      </footer>
    </div>
  )
}
