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

import { describe, it, expect, vi, afterEach } from 'vitest'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { ref } from 'vue'
import DomainSettingsPanel from './DomainSettingsPanel.vue'
import { configurationStoreKey, createConfigurationStore } from '../../store/configuration'
import MdAlert from '../md/MdAlert.vue'
import type { Component } from 'vue'

vi.mock('../../store/session', () => ({
  useSession: () => ({ client: { value: null }, can: () => true })
}))

let wrapper: VueWrapper | undefined

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  document.body.innerHTML = ''
})

describe('DomainSettingsPanel', () => {
  it('draws a failed configuration load through MdAlert in the error state', async () => {
    // A client without settings endpoints makes the load fail, which leaves the store with its load error.
    const store = createConfigurationStore(ref({ settings: {} }) as never)
    await store.fetchConfiguration()

    wrapper = mount(DomainSettingsPanel, {
      props: { domain: 'cleanup', heading: 'Cleanup' },
      attachTo: document.body,
      global: { provide: { [configurationStoreKey as symbol]: store } }
    }) as VueWrapper
    await flushPromises()

    const alert = wrapper.findComponent(MdAlert as Component)
    expect(alert.text(), 'the load failure is explained').toContain('Cannot load configuration')
    expect(alert.attributes('data-tone'), 'the load failure is drawn with the error tone').toBe('error')
    expect(alert.props('tone'), 'the error alert carries the error tone').toBe('error')
    expect(alert.attributes('role'), 'the failure is announced once, on the alert root').toBe('alert')
  })
})
