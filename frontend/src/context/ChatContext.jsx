import { createContext, useContext, useReducer, useCallback, useEffect } from 'react'
import { v4 as uuidv4 } from 'uuid'
import { sendMessage, getHistory, clearSession, checkHealth } from '../services/api'

// ── Context & initial state ───────────────────────────────────────────────────

const ChatContext = createContext(null)

const SESSION_KEY = 'chatbot_session_id'

/** Generate or retrieve a persistent session ID from localStorage. */
const getOrCreateSessionId = () => {
  let id = localStorage.getItem(SESSION_KEY)
  if (!id) {
    id = `user-${uuidv4().slice(0, 8)}`
    localStorage.setItem(SESSION_KEY, id)
  }
  return id
}

const initialState = {
  messages:    [],       // { id, role, content, intent, entities, timestamp }
  sessionId:   getOrCreateSessionId(),
  isTyping:    false,    // bot typing indicator
  error:       null,
  isConnected: true,     // backend health status
}

// ── Reducer ───────────────────────────────────────────────────────────────────

const ACTION = {
  ADD_MESSAGE:      'ADD_MESSAGE',
  SET_TYPING:       'SET_TYPING',
  SET_ERROR:        'SET_ERROR',
  CLEAR_MESSAGES:   'CLEAR_MESSAGES',
  LOAD_HISTORY:     'LOAD_HISTORY',
  SET_CONNECTED:    'SET_CONNECTED',
  NEW_SESSION:      'NEW_SESSION',
}

function chatReducer(state, action) {
  switch (action.type) {
    case ACTION.ADD_MESSAGE:
      return { ...state, messages: [...state.messages, action.payload], error: null }

    case ACTION.SET_TYPING:
      return { ...state, isTyping: action.payload }

    case ACTION.SET_ERROR:
      return { ...state, error: action.payload, isTyping: false }

    case ACTION.CLEAR_MESSAGES:
      return { ...state, messages: [], error: null }

    case ACTION.LOAD_HISTORY:
      return { ...state, messages: action.payload, error: null }

    case ACTION.SET_CONNECTED:
      return { ...state, isConnected: action.payload }

    case ACTION.NEW_SESSION: {
      const newId = `user-${uuidv4().slice(0, 8)}`
      localStorage.setItem(SESSION_KEY, newId)
      return { ...state, sessionId: newId, messages: [], error: null }
    }

    default:
      return state
  }
}

// ── Provider ──────────────────────────────────────────────────────────────────

/** Converts a server ConversationMessage (snake_case) to our UI format. */
const toUiMessage = (serverMsg) => ({
  id:        serverMsg.id ?? uuidv4(),
  role:      serverMsg.role?.toLowerCase() ?? 'bot',
  content:   serverMsg.content,
  intent:    serverMsg.intent,
  entities:  serverMsg.entities ?? [],
  timestamp: serverMsg.createdAt ?? serverMsg.timestamp ?? new Date().toISOString(),
})

export function ChatProvider({ children }) {
  const [state, dispatch] = useReducer(chatReducer, initialState)

  // ── Check backend health on mount ─────────────────────────────────────────
  useEffect(() => {
    checkHealth()
      .then(() => dispatch({ type: ACTION.SET_CONNECTED, payload: true }))
      .catch(() => dispatch({ type: ACTION.SET_CONNECTED, payload: false }))
  }, [])

  // ── Load history for session on mount ─────────────────────────────────────
  useEffect(() => {
    getHistory(state.sessionId)
      .then((history) => {
        if (history.length > 0) {
          dispatch({ type: ACTION.LOAD_HISTORY, payload: history.map(toUiMessage) })
        }
      })
      .catch(() => { /* history load failure is non-critical */ })
  }, [state.sessionId])

  // ── Actions ───────────────────────────────────────────────────────────────

  const send = useCallback(async (text) => {
    if (!text.trim()) return

    // Optimistically add user message
    const userMsg = {
      id:        uuidv4(),
      role:      'user',
      content:   text.trim(),
      intent:    null,
      entities:  [],
      timestamp: new Date().toISOString(),
    }
    dispatch({ type: ACTION.ADD_MESSAGE, payload: userMsg })
    dispatch({ type: ACTION.SET_TYPING, payload: true })

    try {
      const response = await sendMessage(text.trim(), state.sessionId)
      const botMsg = {
        id:        uuidv4(),
        role:      'bot',
        content:   response.reply,
        intent:    response.intent,
        entities:  response.entities ?? [],
        timestamp: response.timestamp ?? new Date().toISOString(),
      }
      dispatch({ type: ACTION.SET_TYPING, payload: false })
      dispatch({ type: ACTION.ADD_MESSAGE, payload: botMsg })
    } catch (err) {
      dispatch({ type: ACTION.SET_TYPING, payload: false })
      dispatch({
        type:    ACTION.SET_ERROR,
        payload: err.message || 'Failed to send message. Please check your connection.',
      })
    }
  }, [state.sessionId])

  const startNewSession = useCallback(() => {
    dispatch({ type: ACTION.NEW_SESSION })
  }, [])

  const dismissError = useCallback(() => {
    dispatch({ type: ACTION.SET_ERROR, payload: null })
  }, [])

  const value = {
    ...state,
    send,
    startNewSession,
    dismissError,
  }

  return <ChatContext.Provider value={value}>{children}</ChatContext.Provider>
}

/** Hook to consume the ChatContext. Must be used inside <ChatProvider>. */
export function useChat() {
  const ctx = useContext(ChatContext)
  if (!ctx) throw new Error('useChat must be used inside <ChatProvider>')
  return ctx
}
