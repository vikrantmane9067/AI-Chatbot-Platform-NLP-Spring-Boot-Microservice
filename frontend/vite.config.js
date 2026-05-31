import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

/**
 * Vite configuration for the AI Chatbot Frontend.
 *
 * Key points:
 * - React plugin for JSX transform + Fast Refresh
 * - Dev server proxy to avoid CORS during local development
 *   (requests to /api/* are forwarded to the Spring Boot backend)
 */
export default defineConfig({
  plugins: [react()],

  server: {
    port: 5173,
    proxy: {
      // Forward /api calls to Spring Boot backend in dev mode
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        secure: false,
      },
    },
  },

  build: {
    // Chunk size warning at 500 KB
    chunkSizeWarningLimit: 500,
    rollupOptions: {
      output: {
        // Separate vendor chunk for better caching
        manualChunks: {
          vendor: ['react', 'react-dom'],
          http:   ['axios'],
        },
      },
    },
  },
})
