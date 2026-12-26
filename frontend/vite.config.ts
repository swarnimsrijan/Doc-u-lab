import { loadEnv, type Plugin, type ProxyOptions } from 'vite'
import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
import { contentSecurityPolicy } from './src/observability/csp'

const env = process.env
const users = env.USER_SERVICE_URL ?? 'http://127.0.0.1:8081'
const documents = env.DOCUMENT_SERVICE_URL ?? 'http://127.0.0.1:8082'
const comments = env.COMMENT_SERVICE_URL ?? 'http://127.0.0.1:8083'
const collab = env.COLLAB_SERVICE_URL ?? 'http://127.0.0.1:8084'
const notifications = env.NOTIFICATION_SERVICE_URL ?? 'http://127.0.0.1:8085'
const auditTrail = env.AUDIT_SERVICE_URL ?? 'http://127.0.0.1:8086'

/**
 * REST calls go through this dev server, so the browser only ever talks to one origin. The Origin
 * header is dropped on the way to the services: the request is same-origin from the browser's
 * point of view, and the services authenticate with bearer tokens, not cookies.
 */
function rest(target: string): ProxyOptions {
  return {
    target,
    configure: (proxy) => proxy.on('proxyReq', (req) => req.removeHeader('origin')),
  }
}

/** Adds the CSP to index.html; it allows the error server's origin only when a DSN is set. */
function csp(dsn: string | undefined): Plugin {
  return {
    name: 'doculab-csp',
    transformIndexHtml: () => [
      {
        tag: 'meta',
        attrs: { 'http-equiv': 'Content-Security-Policy', content: contentSecurityPolicy(dsn) },
        injectTo: 'head-prepend',
      },
    ],
  }
}

export default defineConfig(({ mode }) => ({
  plugins: [vue(), csp(loadEnv(mode, process.cwd(), 'VITE_').VITE_SENTRY_DSN)],
  server: {
    // Private by default: only this machine can open the UI.
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    proxy: {
      '^/api/v1/documents/[^/]+/comments': rest(comments),
      '/api/v1/documents': rest(documents),
      '/api/v1/auth': rest(users),
      '/api/v1/users': rest(users),
      '/api/v1/admin': rest(users),
      '/api/v1/notifications': rest(notifications),
      '/api/v1/audit': rest(auditTrail),
      // collaboration-service checks the Origin on the WebSocket handshake, so it's kept.
      '/ws': { target: collab, ws: true },
    },
  },
  build: {
    // The editor page bundles CodeMirror, four languages and Yjs (~255 kB gzipped); it's lazy-loaded.
    chunkSizeWarningLimit: 800,
  },
  preview: { host: '127.0.0.1', port: 4173, strictPort: true },
  test: {
    environment: 'happy-dom',
    include: ['src/**/*.test.ts'],
  },
}))
