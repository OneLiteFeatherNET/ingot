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

import { describe, it, expect, vi, beforeEach, afterEach, type Mock } from 'vitest'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import PasswordCard from './PasswordCard.vue'
import { useSession } from '../../store/session'
import { expectPrimitiveControls } from '../../helpers/primitiveControls'
import MdAlert from '../md/MdAlert.vue'
import type { Component } from 'vue'

const toast = vi.hoisted(() => ({ success: vi.fn() }))

vi.mock('../../helpers/toast', () => ({
  createSuccessToast: toast.success,
  errorMessage: (error: { response?: { data?: { message?: string } }; message?: string } | undefined) =>
    error?.response?.data?.message ?? error?.message ?? JSON.stringify(error)
}))

describe('PasswordCard', () => {
  let wrapper: VueWrapper
  let api: { changePassword: Mock }

  const mountCard = (props: { available?: boolean } = {}) => {
    wrapper = mount(PasswordCard, { props: { api, available: true, ...props }, attachTo: document.body }) as VueWrapper
    return wrapper
  }

  const fill = async (current: string, next: string, confirm = next) => {
    await wrapper.find('#account-current-password').setValue(current)
    await wrapper.find('#account-new-password').setValue(next)
    await wrapper.find('#account-confirm-password').setValue(confirm)
  }

  const submit = async () => {
    await wrapper.find('form').trigger('submit')
    await flushPromises()
  }

  beforeEach(() => {
    toast.success.mockClear()
    api = { changePassword: vi.fn().mockResolvedValue({ status: 204 }) }
  })

  afterEach(() => {
    wrapper?.unmount()
    document.body.innerHTML = ''
    useSession().passwordMinLength.value = 12
  })

  it('sends the exact payload to change the password', async () => {
    mountCard()

    await fill('old-password-12', 'new-password-123')
    await submit()

    expect(api.changePassword).toHaveBeenCalledWith({
      currentPassword: 'old-password-12',
      newPassword: 'new-password-123'
    })
  })

  it('clears the form and shows a snackbar once the password is changed', async () => {
    mountCard()

    await fill('old-password-12', 'new-password-123')
    await submit()

    expect(wrapper.find<HTMLInputElement>('#account-current-password').element.value, 'a password must not linger in the form').toBe('')
    expect(wrapper.find<HTMLInputElement>('#account-new-password').element.value).toBe('')
    expect(wrapper.find<HTMLInputElement>('#account-confirm-password').element.value).toBe('')
    expect(toast.success).toHaveBeenCalledTimes(1)
    expect(wrapper.emitted('changed')).toHaveLength(1)
  })

  it('hints that the new password needs at least 12 characters', () => {
    mountCard()

    expect(wrapper.text()).toContain('At least 12 characters')
  })

  it('sends nothing for a new password under 12 characters', async () => {
    mountCard()

    await fill('old-password-12', 'short')
    await submit()

    expect(api.changePassword, 'the length is checked before the request').not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Use at least 12 characters')
  })

  it('names the configured minimum in the hint and in the error', async () => {
    useSession().passwordMinLength.value = 16
    mountCard()

    expect(wrapper.text()).toContain('At least 16 characters')
    await fill('old-password-12', 'a'.repeat(12))
    await submit()

    expect(api.changePassword).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Use at least 16 characters')
  })

  it('accepts 8 characters when the configured minimum is 8', async () => {
    useSession().passwordMinLength.value = 8
    mountCard()

    await fill('old-password-12', 'eight-08')
    await submit()

    expect(api.changePassword).toHaveBeenCalled()
  })

  it('sends nothing when the confirmation differs', async () => {
    mountCard()

    await fill('old-password-12', 'new-password-123', 'new-password-124')
    await submit()

    expect(api.changePassword).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Passwords do not match')
  })

  it('asks for the current password', async () => {
    mountCard()

    await fill('', 'new-password-123')
    await submit()

    expect(api.changePassword).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Enter your current password')
  })

  it('shows a wrong current password as an inline error and keeps what was typed', async () => {
    api.changePassword.mockRejectedValue(Object.assign(new Error('failed'), {
      response: { status: 400, data: { message: 'The current password is wrong' } }
    }))
    mountCard()

    await fill('wrong-password-1', 'new-password-123')
    await submit()

    expect(wrapper.find('[role="alert"]').text()).toContain('The current password is wrong')
    expect(wrapper.findComponent(MdAlert as Component).attributes('data-tone'), 'the wrong password is drawn with the error tone').toBe('error')
    expect(wrapper.findComponent(MdAlert as Component).props('tone'), 'the error alert carries the error tone').toBe('error')
    expect(toast.success).not.toHaveBeenCalled()
    expect(wrapper.find<HTMLInputElement>('#account-new-password').element.value, 'the new password stays for another try').toBe('new-password-123')
  })

  it('hides the form in token mode and says why', () => {
    mountCard({ available: false })

    expect(wrapper.find('form').exists(), 'a token session has no password to change').toBe(false)
    expect(wrapper.text()).toContain('signed in with an access token')
  })

  it('draws the card through MdCard in the low variant', () => {
    mountCard()

    const card = wrapper.find('[data-variant="low"]')
    expect(card.exists(), 'the password card is drawn by MdCard in the low variant').toBe(true)
    expect(card.classes(), 'a flat tinted panel on the page').toContain('bg-surface-container-low')
    expect(card.find('form').exists(), 'the form sits inside the card').toBe(true)
  })

  it('takes the default padding and the medium corner of MdCard', () => {
    mountCard()

    const card = wrapper.find('[data-variant="low"]')
    expect(card.classes(), 'the inset is the card padding').toContain('p-4')
    expect(card.classes(), 'the corner is the medium one').toContain('rounded-corner-medium')
    expect(card.classes()).not.toContain('rounded-corner-large')
  })

  it('draws the card with the 1 pixel outline edge of the surface table', () => {
    mountCard()

    const card = wrapper.find('[data-variant="low"]')
    expect(card.classes(), 'the card has the outline edge').toEqual(expect.arrayContaining(['border', 'border-outline']))
  })

  it('draws the card through MdCard holding a level 3 MdSection titled Change password', () => {
    mountCard()

    const section = wrapper.findComponent({ name: 'MdCard' }).findComponent({ name: 'MdSection' })
    expect(section.exists(), 'the heading belongs to an MdSection inside the card').toBe(true)
    expect(section.props('level'), 'a section inside the account page is level 3').toBe(3)
    expect(section.find('h3').text()).toBe('Change password')
  })

  it('builds its text fields from primitives', () => {
    mountCard()

    expectPrimitiveControls(wrapper)
  })

  it('keeps the password card labelled by its section heading', () => {
    mountCard()

    const id = wrapper.attributes('aria-labelledby')
    expect(wrapper.findComponent({ name: 'MdSection' }).find('h3').attributes('id'), 'the label points at the section heading').toBe(id)
  })
})
