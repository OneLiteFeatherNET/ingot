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

import { describe, it, expect, vi, afterEach, beforeEach } from 'vitest'
import { mount, flushPromises, RouterLinkStub, type VueWrapper } from '@vue/test-utils'
import download from 'downloadjs'
import FileList from './FileList.vue'
import { useAdjustments } from '../../store/adjustments'
import type { Component, Ref } from 'vue'
import MdStatePanel from '../md/MdStatePanel.vue'
import * as session from '../../store/session'

// The mock above also exports the state the tests set. The real session module does not, so the type says what the mock holds.
type SessionStateMock = { client: Ref<unknown>; token: Ref<{ name: string; secret: string }> }
const { sessionState } = session as unknown as { sessionState: SessionStateMock }

const { routerPush } = vi.hoisted(() => ({ routerPush: vi.fn() }))

vi.mock('vue-router', async (importOriginal) => ({
  // The shared list row renders the router's own link, which the router-link stub replaces.
  RouterLink: (await importOriginal<typeof import('vue-router')>()).RouterLink,
  useRoute: () => ({ path: '/releases/net/example' }),
  useRouter: () => ({ push: routerPush })
}))

vi.mock('downloadjs', () => ({
  default: vi.fn()
}))

// The session is replaced per file. Each test sets the client and the token it needs.
vi.mock('../../store/session', async () => {
  const { ref } = await import('vue')
  const state = {
    client: ref(null),
    token: ref({ name: '', secret: '' })
  }
  return {
    sessionState: state,
    useSession: () => ({
      client: state.client,
      hasPermissionTo: () => false,
      token: state.token
    })
  }
})

vi.mock('../../store/qualifier', () => ({
  default: () => ({ refreshQualifier: () => {} })
}))

const jar = { name: 'example-1.0.jar', type: 'FILE', contentLength: 2048 }

const mountList = (props: Record<string, unknown> = {}) =>
  mount(FileList, {
    props: {
      qualifier: { path: 'releases/net/example' },
      compactMode: false,
      loading: false,
      files: { list: [], error: false },
      hiddenCount: 0,
      ...props
    },
    global: { stubs: { 'router-link': RouterLinkStub } }
  })

const buttonWithText = (wrapper: VueWrapper<InstanceType<typeof FileList>>, text: string) =>
  wrapper.findAll('button').find(button => button.text() === text)

describe('FileList missing directory', () => {
  beforeEach(() => {
    routerPush.mockClear()
  })

  it('leaves out the empty list when the directory does not exist', () => {
    const wrapper = mountList({ files: { list: [], error: 'not-found' } })

    expect(wrapper.find('ul').exists(), 'no grey box may sit above the not-found message').toBe(false)
  })

  it('offers to go to the parent directory', async () => {
    const wrapper = mountList({ files: { list: [], error: 'not-found' } })

    await buttonWithText(wrapper, 'Go to parent')!.trigger('click')

    expect(routerPush, 'the parent is the browse route of the directory above').toHaveBeenCalledWith({ name: 'browse', params: { qualifier: ['releases', 'net'] } })
  })

  it('offers to go to the repository root', async () => {
    const wrapper = mountList({ files: { list: [], error: 'not-found' } })

    await buttonWithText(wrapper, 'Go to repository root')!.trigger('click')

    expect(routerPush, 'the root is the first segment of the browsed path').toHaveBeenCalledWith({ name: 'browse', params: { qualifier: ['releases'] } })
  })

  it('draws the failure as the shared state panel, marked with the list-failure anchor', () => {
    const wrapper = mountList({ files: { list: [], error: 'forbidden' } })

    const panel = wrapper.find('[data-test="list-failure"]')

    expect(panel.attributes('data-ingot-state'), 'the anchor sits on the error state panel').toBe('error')
    expect(panel.attributes('data-ingot-component'), 'the anchor is drawn by the shared state panel').toBe('md-state-panel')
  })

  it('offers no navigation for a failure that is not a missing directory', () => {
    const wrapper = mountList({ files: { list: [], error: 'forbidden' } })

    expect(buttonWithText(wrapper, 'Go to parent'), 'a forbidden directory is not a navigation problem').toBeUndefined()
  })
})

describe('FileList failed load', () => {
  it('shows a failed load in the state panel in its error state', () => {
    const wrapper = mountList({ files: { list: [], error: 'network' } })

    const panel = wrapper.findComponent(MdStatePanel as Component)
    expect(panel.exists(), 'the failure is the shared state panel, not a paragraph with a button').toBe(true)
    expect(panel.props('state'), 'the panel is in its error state').toBe('error')
    expect(panel.text(), 'the failure message is in the panel').toContain('Cannot reach the repository')
  })

  it('offers exactly one Retry for a failed load', () => {
    const wrapper = mountList({ files: { list: [], error: 'network' } })

    const retries = wrapper.findAll('button').filter(button => button.text() === 'Retry')
    expect(retries, 'one Retry, drawn by the panel').toHaveLength(1)
  })

  it('emits retry once when Retry is pressed', async () => {
    const wrapper = mountList({ files: { list: [], error: 'network' } })

    await buttonWithText(wrapper, 'Retry')!.trigger('click')

    expect(wrapper.emitted('retry'), 'the parent reloads the listing').toHaveLength(1)
  })

  it('offers no Retry for a missing directory, which retrying cannot fix', () => {
    const wrapper = mountList({ files: { list: [], error: 'not-found' } })

    expect(buttonWithText(wrapper, 'Retry'), 'a missing directory has no retry').toBeUndefined()
  })
})

describe('FileList empty state', () => {
  afterEach(() => {
    useAdjustments().displayHashFiles.value = false
  })

  it('says the directory is empty when it has no files to show', () => {
    const wrapper = mountList({ files: { list: [], error: false } })

    expect(wrapper.text(), 'an empty directory says so').toContain('Directory is empty')
  })

  it('does not call a directory empty while it still lists files', () => {
    const wrapper = mountList({ files: { list: [jar], error: false } })

    expect(wrapper.text(), 'a listed file means the directory is not empty').not.toContain('Directory is empty')
  })

  it('names the hidden utility files instead of calling the directory empty', () => {
    const wrapper = mountList({ files: { list: [], error: false }, hiddenCount: 2 })

    expect(wrapper.text(), 'the hidden count is stated').toContain('2 utility files')
    expect(wrapper.text(), 'the hidden files are said to be hidden').toContain('hidden')
    expect(wrapper.text(), 'the directory is not reported as empty').not.toContain('Directory is empty')
  })

  it('shows the utility files when the hidden-files action is pressed', async () => {
    const wrapper = mountList({ files: { list: [], error: false }, hiddenCount: 2 })

    await buttonWithText(wrapper, 'Show utility files')!.trigger('click')

    expect(useAdjustments().displayHashFiles.value, 'the adjustment is switched on').toBe(true)
  })

  it('does not show the empty state while the listing is loading', () => {
    const wrapper = mountList({ loading: true, files: { list: [], error: false } })

    expect(wrapper.text(), 'a loading listing is not empty').not.toContain('Directory is empty')
  })
})

const signedInAs = (name: string, secret: string) => {
  sessionState.token.value = { name, secret }
}

// A download that stays pending until the test settles it.
const pendingDownload = () => {
  let settle!: { resolve: (value: unknown) => void; reject: (reason: unknown) => void }
  const promise = new Promise((resolve, reject) => {
    settle = { resolve, reject }
  })
  return { promise, settle }
}

const fileLink = (wrapper: VueWrapper<InstanceType<typeof FileList>>) =>
  wrapper.find('a[href$="example-1.0.jar"]')

describe('FileList downloads', () => {
  let wrapper: VueWrapper<InstanceType<typeof FileList>> | undefined

  beforeEach(() => {
    vi.mocked(download).mockClear()
    sessionState.token.value = { name: '', secret: '' }
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
  })

  it('lets anonymous visitors follow the file link directly', () => {
    const maven = { download: vi.fn(() => new Promise(() => {})) }
    sessionState.client.value = { maven }
    wrapper = mountList({ files: { list: [jar], error: false } })

    void fileLink(wrapper).trigger('click')

    expect(maven.download, 'no request is made by the page, the browser follows the link').not.toHaveBeenCalled()
    expect(fileLink(wrapper).attributes('href'), 'the link points at the file').toContain('example-1.0.jar')
  })

  it('downloads through the client for signed-in visitors', async () => {
    const maven = { download: vi.fn(() => Promise.resolve({ data: 'bytes', headers: {} })) }
    sessionState.client.value = { maven }
    signedInAs('me', 'secret')
    wrapper = mountList({ files: { list: [jar], error: false } })

    void fileLink(wrapper).trigger('click')
    await flushPromises()

    expect(maven.download, 'the request carries the signed-in credentials').toHaveBeenCalledWith('releases/net/example/example-1.0.jar')
    expect(download, 'the bytes are saved under the file name').toHaveBeenCalledWith('bytes', 'example-1.0.jar', undefined)
  })

  it('shows progress on the row while a signed-in download runs', async () => {
    const pending = pendingDownload()
    sessionState.client.value = { maven: { download: () => pending.promise } }
    signedInAs('me', 'secret')
    wrapper = mountList({ files: { list: [jar], error: false } })

    void fileLink(wrapper).trigger('click')
    await flushPromises()

    expect(wrapper.find('[role="progressbar"]').exists(), 'the row reports that it is downloading').toBe(true)
  })

  it('removes the progress once the download has finished', async () => {
    const pending = pendingDownload()
    sessionState.client.value = { maven: { download: () => pending.promise } }
    signedInAs('me', 'secret')
    wrapper = mountList({ files: { list: [jar], error: false } })

    void fileLink(wrapper).trigger('click')
    pending.settle.resolve({ data: 'bytes', headers: {} })
    await flushPromises()

    expect(wrapper.find('[role="progressbar"]').exists(), 'a finished download leaves no progress behind').toBe(false)
  })
})

describe('FileList container', () => {
  it('gives the list the medium corner radius so it matches the repository details card', () => {
    const wrapper = mountList({ files: { list: [jar], error: false } })

    const list = wrapper.find('ul')
    expect(list.classes(), 'the list uses the card radius').toContain('rounded-corner-medium')
    expect(list.classes(), 'the list no longer uses the 28px radius').not.toContain('rounded-corner-extra-large')
  })
})

describe('FileList rows follow the md3 list spec', () => {
  const folder = { name: 'releases', type: 'DIRECTORY' }

  it('separates the rows with the divided list of the design system, inset 16px', () => {
    const wrapper = mountList({ files: { list: [jar, folder], error: false } })
    const list = wrapper.find('ul')
    const rules = wrapper.findAll('[data-test="item-rule"]')

    expect(list.attributes('data-ingot-component'), 'the listing is an MdList').toBe('md-list')
    expect(list.attributes('data-divided'), 'the list draws a rule between its rows').toBe('true')
    expect(rules, 'every row carries its own rule, the first one hidden by the item').toHaveLength(2)
    expect(rules[0].classes(), 'the rule starts at the 16px inset').toContain('start-md-inset-16')
    expect(list.classes().join(' '), 'no arbitrary divider chain is left on the list').not.toMatch(/li\+li/)
  })

  it('gives skeleton rows the same minimum height as the one-line rows they stand in for', () => {
    const wrapper = mountList({ loading: true, compactMode: true, files: { list: [], error: false } })
    const skeleton = wrapper.find('ul').find('[data-test="list-item-row"]')

    expect(skeleton.classes(), 'a placeholder one-line row is 56px tall').toContain('min-h-14')
  })
})

describe('FileList includes section', () => {
  it('lists the referenced repositories as links to their browse pages, in order', () => {
    const wrapper = mountList({ files: { list: [], error: false }, members: ['releases', 'snapshots'] })

    const targets = wrapper.findAllComponents(RouterLinkStub).map(link => link.props('to'))

    expect(targets, 'the links follow the order of the references').toEqual([
      { name: 'browse', params: { qualifier: ['releases'] } },
      { name: 'browse', params: { qualifier: ['snapshots'] } }
    ])
  })

  it('builds the references from the shared list, one row per repository', () => {
    const wrapper = mountList({ files: { list: [], error: false }, members: ['releases', 'snapshots'] })

    expect(wrapper.find('#browser-includes').exists(), 'the includes block is shown').toBe(true)
    expect(wrapper.findAllComponents({ name: 'MdList' }), 'the references are one shared list').toHaveLength(1)
    const rows = wrapper.findAllComponents({ name: 'MdListItem' })
    expect(rows.map(row => row.text()), 'each reference is a shared list row, in order').toEqual(['releases', 'snapshots'])
    expect(rows.every(row => row.findComponent(RouterLinkStub).exists()), 'each row is a link').toBe(true)
  })

  it('titles the references as Includes', () => {
    const wrapper = mountList({ files: { list: [], error: false }, members: ['releases'] })

    expect(wrapper.text(), 'the section is named').toContain('Includes')
  })

  it('draws the Includes heading through the shared section at level 2', () => {
    const wrapper = mountList({ files: { list: [], error: false }, members: ['releases'] })

    const section = wrapper.findComponent({ name: 'MdSection' })
    expect(section.exists(), 'the references sit in an MdSection').toBe(true)
    expect(section.props('title'), 'the section keeps its title').toBe('Includes')
    expect(section.props('level'), 'the section stays a level 2 heading').toBe(2)
    expect(section.find('h2').text(), 'the heading is the section title').toBe('Includes')
  })

  it('shows the references in place of the empty-directory text', () => {
    const wrapper = mountList({ files: { list: [], error: false }, members: ['releases'] })

    expect(wrapper.text(), 'a group with references is not called empty').not.toContain('Directory is empty')
  })

  it('shows the references after the files of a group that holds files', () => {
    const wrapper = mountList({ files: { list: [jar], error: false }, members: ['releases'] })

    const text = wrapper.text()
    expect(text.indexOf(jar.name), 'the own file comes first').toBeGreaterThanOrEqual(0)
    expect(text.indexOf('Includes'), 'the references follow the files').toBeGreaterThan(text.indexOf(jar.name))
  })

  it('does not show the references while the listing loads', () => {
    const wrapper = mountList({ loading: true, files: { list: [], error: false }, members: ['releases'] })

    expect(wrapper.text(), 'a loading listing shows no references').not.toContain('Includes')
  })

  it('shows the empty-directory text as plain text with no icon beside it', () => {
    const wrapper = mountList({ files: { list: [], error: false } })

    const empty = wrapper.findAll('p').find(paragraph => paragraph.text() === 'Directory is empty')
    expect(empty, 'the empty state is still stated').toBeDefined()
    expect(wrapper.find('#browser-list').findAll('svg'), 'no icon is drawn in the empty state').toHaveLength(0)
    expect(empty!.text(), 'the text has no glyph outside printable ASCII').toMatch(/^[ -~]*$/)
  })
})

describe('FileList edit members of a group', () => {
  beforeEach(() => {
    routerPush.mockClear()
  })

  it('offers a manager to edit the members, and opens the repository settings at the repository', async () => {
    const wrapper = mountList({ files: { list: [], error: false }, members: ['releases'], canEditMembers: true })

    const edit = wrapper.findAll('button').find(button => button.text() === 'Edit members')
    expect(edit, 'the group has an edit action for managers').toBeDefined()
    await edit!.trigger('click')

    expect(routerPush).toHaveBeenCalledWith({
      name: 'settings-repository',
      params: { id: 'releases' }
    })
  })

  it('does not offer the edit to a visitor who is not a manager', () => {
    const wrapper = mountList({ files: { list: [], error: false }, members: ['releases'], canEditMembers: false })

    expect(wrapper.findAll('button').find(button => button.text() === 'Edit members')).toBeUndefined()
  })

  it('does not offer the edit for a repository without members, which is not a group', () => {
    const wrapper = mountList({ files: { list: [jar], error: false }, members: [], canEditMembers: true })

    expect(wrapper.findAll('button').find(button => button.text() === 'Edit members')).toBeUndefined()
  })
})

describe('FileList action slot', () => {
  const xml = { name: 'maven-metadata.xml', type: 'FILE', contentType: 'application/xml', contentLength: 512 }

  it('gives every row no action room when no row of the listing has an action', () => {
    const wrapper = mountList({ files: { list: [jar], error: false } })
    const rows = wrapper.findAllComponents({ name: 'DetailedListEntry' })

    expect(rows.map(row => row.props('actionSlots') as number), 'a signed-out listing of jars reserves nothing').toEqual([0])
  })

  it('gives every row the room of the widest row, so the sizes line up', () => {
    const wrapper = mountList({ files: { list: [jar, xml], error: false } })
    const rows = wrapper.findAllComponents({ name: 'DetailedListEntry' })

    expect(rows.map(row => row.props('actionSlots') as number), 'the xml row offers one action, so each row reserves one').toEqual([1, 1])
  })
})

describe('FileList row fade', () => {
  const second = { name: 'example-2.0.jar', type: 'FILE' as const, contentLength: 4096 }
  const first = { ...jar, type: 'FILE' as const }
  const rowOf = (wrapper: VueWrapper<InstanceType<typeof FileList>>, name: string) =>
    wrapper.findAllComponents({ name: 'DetailedListEntry' }).find(row => row.text().includes(name))!

  it('does not fade the rows of the initial load', () => {
    const wrapper = mountList({ files: { list: [jar, second], error: false } })

    expect(wrapper.findAll('.motion-row-enter').length, 'no row of the initial load carries the fade').toBe(0)
  })

  it('fades a row that is added after the load', async () => {
    const wrapper = mountList({ files: { list: [jar], error: false } })

    await wrapper.setProps({ files: { list: [first, second], error: false } })

    expect(rowOf(wrapper, 'example-2.0.jar').classes(), 'the added row carries the fade').toContain('motion-row-enter')
    expect(rowOf(wrapper, 'example-1.0.jar').classes(), 'the row that was there stays plain').not.toContain('motion-row-enter')
  })

  it('does not fade the rows that arrive after a skeleton', async () => {
    const wrapper = mountList({ loading: true, files: { list: [], error: false } })

    await wrapper.setProps({ loading: false, files: { list: [first, second], error: false } })

    expect(wrapper.findAll('.motion-row-enter').length, 'a loaded listing does not fade').toBe(0)
  })

  it('leaves the other rows plain when a row is removed', async () => {
    const wrapper = mountList({ files: { list: [first, second], error: false } })

    await wrapper.setProps({ files: { list: [second], error: false } })

    expect(wrapper.findAll('.motion-row-enter').length, 'a removal animates nothing').toBe(0)
    expect(wrapper.text(), 'the removed row is gone at once').not.toContain('example-1.0.jar')
  })
})
