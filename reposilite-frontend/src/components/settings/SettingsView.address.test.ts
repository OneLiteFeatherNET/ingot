/*
 * Copyright (c) 2026 OneLiteFeather
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { stubRoutes } from './fixtures/routes'
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import type { Component } from 'vue'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
// Loaded while the file is collected, not inside the first test: a fresh worker evaluates the
// view's whole module graph on first use, which under load can outlast the test timeout. Each
// test still loads its own copy below, after vi.resetModules().
import './SettingsView.vue'

// The configuration store is a module singleton, so each test loads a fresh copy. The server
// is replaced by a client that knows two domains with empty settings: the tests are about
// which domain the view shows and reports, not about the forms.
const session = vi.hoisted((): { client: unknown } => ({ client: null }))
vi.mock('../../store/session', () => ({
  useSession: () => ({ client: { get value() { return session.client } } })
}))

const serverWithDomains = (...domains: string[]) => ({
  settings: {
    domains: vi.fn(() => Promise.resolve({ data: domains })),
    schema: vi.fn(() => Promise.resolve({ data: { type: 'object', properties: {} } })),
    fetch: vi.fn(() => Promise.resolve({ data: {} })),
    update: vi.fn()
  }
})

// The router is imported after the module reset, like the view, so both share one copy of vue-router.
const mountSettings = async (props: { domain?: string }, path = '/settings') => {
  const { default: SettingsView } = await import('./SettingsView.vue') as { default: Component }
  const { createMemoryHistory, createRouter } = await import('vue-router')
  const router = createRouter({
    history: createMemoryHistory(),
    routes: stubRoutes()
  })
  await router.push(path)
  const wrapper = mount(SettingsView, {
    props: { selectedTab: 'Settings', ...props },
    global: { plugins: [router] }
  })
  return Object.assign(wrapper, { router })
}

describe('SettingsView address', () => {
  let wrapper: VueWrapper | undefined

  beforeEach(() => {
    vi.resetModules()
    session.client = serverWithDomains('maven', 'proxy')
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
  })

  it('shows the domain the address names', async () => {
    const { useConfiguration } = await import('../../store/configuration')
    wrapper = await mountSettings({ domain: 'proxy' })
    await flushPromises()

    expect(useConfiguration().store.selectedDomain.value).toBe('proxy')
  })

  it('reports a domain the user switches to, so the address can follow it', async () => {
    const { useConfiguration } = await import('../../store/configuration')
    wrapper = await mountSettings({ domain: 'maven' })
    await flushPromises()

    useConfiguration().store.selectedDomain.value = 'proxy'
    await flushPromises()

    expect(wrapper.emitted('update:domain')?.at(-1)).toEqual(['proxy'])
  })

  it('does not report back the domain the address already names', async () => {
    wrapper = await mountSettings({ domain: 'maven' })
    await flushPromises()

    expect(wrapper.emitted('update:domain')).toBeUndefined()
  })

  it('sends an address that names a domain the server does not have back to the settings page', async () => {
    const mounted = await mountSettings({ domain: 'javadoc' }, '/settings/javadoc')
    wrapper = mounted
    await flushPromises()

    expect(mounted.router.currentRoute.value.fullPath, 'the address leaves the unknown domain').toBe('/settings')
    expect(wrapper.emitted('update:domain'), 'the first domain is not reported in its place').toBeUndefined()
  })

  it('keeps the address of a domain the server has', async () => {
    const mounted = await mountSettings({ domain: 'proxy' }, '/settings/proxy')
    wrapper = mounted
    await flushPromises()

    expect(mounted.router.currentRoute.value.fullPath).toBe('/settings/proxy')
  })
})
