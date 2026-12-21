import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { defineComponent, ref } from 'vue'
import { UiAlert, UiButton, UiTabs } from '.'

describe('UiTabs', () => {
  const Host = defineComponent({
    components: { UiTabs },
    setup: () => ({ tab: ref('a'), tabs: [{ id: 'a', label: 'A' }, { id: 'b', label: 'B' }, { id: 'c', label: 'C' }] }),
    template: '<UiTabs v-model="tab" :tabs="tabs" label="Panels" /><p>{{ tab }}</p>',
  })

  it('selects on click and with arrow keys, wrapping around', async () => {
    const w = mount(Host, { attachTo: document.body })
    expect(w.get('[role=tablist]').attributes('aria-label')).toBe('Panels')
    await w.get('[data-test=tab-b]').trigger('click')
    expect(w.get('p').text()).toBe('b')
    expect(w.get('[data-test=tab-b]').attributes('aria-selected')).toBe('true')
    expect(w.get('[data-test=tab-a]').attributes('tabindex')).toBe('-1')
    await w.get('[data-test=tab-b]').trigger('keydown', { key: 'ArrowRight' })
    expect(w.get('p').text()).toBe('c')
    await w.get('[data-test=tab-c]').trigger('keydown', { key: 'ArrowRight' })
    expect(w.get('p').text()).toBe('a')
    await w.get('[data-test=tab-a]').trigger('keydown', { key: 'ArrowLeft' })
    expect(w.get('p').text()).toBe('c')
    w.unmount()
  })
})

describe('UiButton and UiAlert', () => {
  it('disables a busy button and defaults to type=button', () => {
    const w = mount(UiButton, { props: { busy: true }, slots: { default: 'Save' } })
    expect(w.attributes('type')).toBe('button')
    expect(w.attributes('disabled')).toBeDefined()
    expect(w.attributes('aria-busy')).toBe('true')
  })

  it('announces errors as alerts and notices as status, and can be dismissed', async () => {
    expect(mount(UiAlert, { slots: { default: 'x' } }).attributes('role')).toBe('alert')
    const notice = mount(UiAlert, { props: { kind: 'notice', dismissible: true }, slots: { default: 'y' } })
    expect(notice.attributes('role')).toBe('status')
    await notice.get('button').trigger('click')
    expect(notice.emitted('dismiss')).toHaveLength(1)
  })
})
