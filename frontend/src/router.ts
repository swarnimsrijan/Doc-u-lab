import { createRouter, createWebHistory } from 'vue-router'
import { session, setUser, signOut } from './auth/session'
import { refreshAccessToken } from './api/http'
import { users } from './api/client'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/documents' },
    { path: '/login', component: () => import('./views/LoginView.vue'), meta: { public: true } },
    { path: '/register', component: () => import('./views/RegisterView.vue'), meta: { public: true } },
    { path: '/documents', component: () => import('./views/DocumentsView.vue') },
    { path: '/documents/:id', component: () => import('./views/DocumentView.vue'), props: true },
    { path: '/:pathMatch(.*)*', redirect: '/documents' },
  ],
})

let restored = false

/** After a reload, try the refresh token once so the user stays signed in. */
async function restoreSession(): Promise<void> {
  if (restored) return
  restored = true
  if (!session.user && (await refreshAccessToken())) {
    try {
      setUser(await users.me())
    } catch {
      signOut()
    }
  }
}

router.beforeEach(async (to) => {
  await restoreSession()
  if (!to.meta.public && !session.user) {
    return { path: '/login', query: to.fullPath !== '/documents' ? { next: to.fullPath } : {} }
  }
  if (to.meta.public && session.user) {
    return '/documents'
  }
  return true
})
