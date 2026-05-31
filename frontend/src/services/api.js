import axios from 'axios'

/**
 * Axios instance configured to call the Spring Boot backend.
 *
 * In development (Vite dev server), requests to /api/* are proxied
 * to http://localhost:8080 via vite.config.js proxy settings.
 *
 * In production (Docker), the React app is served by Nginx which
 * proxies /api/* to the backend service.
 */
const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
    'Accept': 'application/json',
  },
})

// ── Request interceptor (add auth token if needed in the future) ─────────────
apiClient.interceptors.request.use(
  (config) => {
    // Future: config.headers.Authorization = `Bearer ${getToken()}`
    return config
  },
  (error) => Promise.reject(error)
)

// ── Response interceptor (normalise errors) ───────────────────────────────────
apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const message = error.response?.data?.detail
      || error.response?.data?.message
      || error.message
      || 'An unexpected error occurred'
    return Promise.reject(new Error(message))
  }
)

// ── API functions ─────────────────────────────────────────────────────────────

/**
 * Send a chat message to the backend.
 *
 * @param {string} message   - The user's message text
 * @param {string} sessionId - The current session ID
 * @returns {Promise<ChatResponse>}
 */
export const sendMessage = async (message, sessionId) => {
  const { data } = await apiClient.post('/api/chat', { message, sessionId })
  return data
}

/**
 * Fetch the full conversation history for a session.
 *
 * @param {string} sessionId
 * @returns {Promise<ConversationMessage[]>}
 */
export const getHistory = async (sessionId) => {
  const { data } = await apiClient.get(`/api/chat/history/${sessionId}`)
  return data
}

/**
 * Clear / reset a session.
 *
 * @param {string} sessionId
 * @returns {Promise<{deletedMessages: number}>}
 */
export const clearSession = async (sessionId) => {
  const { data } = await apiClient.delete(`/api/chat/history/${sessionId}`)
  return data
}

/**
 * Check backend health.
 *
 * @returns {Promise<{status: string}>}
 */
export const checkHealth = async () => {
  const { data } = await apiClient.get('/api/health')
  return data
}

export default apiClient
