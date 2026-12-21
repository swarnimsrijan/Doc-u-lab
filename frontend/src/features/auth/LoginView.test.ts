import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import LoginView from './LoginView.vue'
import { session, signOut } from '../../auth/session'

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

async function mountAt(path: string) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: LoginView },
      { path: '/documents', component: { template: '<p>docs</p>' } },
      { path: '/documents/:id', component: { template: '<p>doc</p>' } },
      { path: '/register', component: { template: '<p>reg</p>' } },
    ],
  })
  await router.push(path)
  const wrapper = mount(LoginView, { global: { plugins: [router] } })
  return { wrapper, router }
}

beforeEach(() => {
  sessionStorage.clear()
  signOut()
})
afterEach(() => vi.unstubAllGlobals())

describe('LoginView', () => {
  it('signs in and goes to the requested page', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json(200, {
      data: { accessToken: 'a', refreshToken: 'r', tokenType: 'Bearer', expiresIn: 900,
        user: { userId: 'u1', email: 'a@example.test', username: 'alice', role: 'USER' } },
    })))
    const { wrapper, router } = await mountAt('/login?next=/documents/abc')
    await wrapper.find('input[name=identifier]').setValue('alice')
    await wrapper.find('input[name=password]').setValue('pw-123456')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(session.user?.username).toBe('alice')
    expect(router.currentRoute.value.fullPath).toBe('/documents/abc')
    expect((wrapper.find('input[name=password]').element as HTMLInputElement).value).toBe('')
  })

  it('ignores off-site "next" targets', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json(200, {
      data: { accessToken: 'a', refreshToken: 'r', tokenType: 'Bearer', expiresIn: 900,
        user: { userId: 'u1', email: 'a@example.test', username: 'alice', role: 'USER' } },
    })))
    const { wrapper, router } = await mountAt('/login?next=//evil.example/x')
    await wrapper.find('input[name=identifier]').setValue('alice')
    await wrapper.find('input[name=password]').setValue('pw-123456')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/documents')
  })

  it('shows the server message on bad credentials', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json(401, { errorCode: 'INVALID_CREDENTIALS', errorMessage: 'Invalid credentials.' })))
    const { wrapper } = await mountAt('/login')
    await wrapper.find('input[name=identifier]').setValue('alice')
    await wrapper.find('input[name=password]').setValue('wrong-pass')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(wrapper.find('[role=alert]').text()).toBe('Invalid credentials.')
    expect(session.user).toBeNull()
  })
})

describe('safeNextPath', () => {
  it('keeps same-app paths and rejects other sites', async () => {
    const { safeNextPath } = await import('./nextPath')
    expect(safeNextPath('/documents/abc')).toBe('/documents/abc')
    for (const bad of ['//evil.example', '/\\evil.example', 'https://evil.example', undefined, ['/x']]) {
      expect(safeNextPath(bad)).toBe('/documents')
    }
  })
})
