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

import { describe, it, expect, afterEach } from 'vitest'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import AdjustmentsModal from './AdjustmentsModal.vue'

let wrapper: VueWrapper | undefined

// The dialog is teleported to the body, so the tests look for it there.
const openModal = async () => {
  wrapper = mount(AdjustmentsModal, { attachTo: document.body })
  await wrapper.find('[aria-label="File browser adjustments"]').trigger('click')
  await flushPromises()
}

// The shared frame (MdDialog) marks its shell with this attribute and gives the modal root the dialog role.
const frame = () => document.querySelector<HTMLElement>('[data-ingot-component="dialog-shell"]')
const dialog = () => document.querySelector<HTMLElement>('[role="dialog"]')

describe('AdjustmentsModal', () => {
  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    document.querySelectorAll('.vfm').forEach(element => element.remove())
  })

  it('is drawn by the shared dialog frame, named by its heading', async () => {
    await openModal()

    expect(frame(), 'the dialog is drawn by MdDialog').not.toBeNull()
    const name = document.getElementById(dialog()?.getAttribute('aria-labelledby') ?? '')
    expect(name?.textContent?.trim(), 'the accessible name is the heading').toBe('File browser adjustments')
  })

  it('closes on Escape', async () => {
    await openModal()

    frame()!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
    await flushPromises()

    expect(frame(), 'Escape closes the dialog').toBeNull()
  })
})
