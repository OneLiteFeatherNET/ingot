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
import { flushPromises, type VueWrapper } from '@vue/test-utils'
import type { Router } from 'vue-router'
import { createErrorToast, createSuccessToast } from '../../helpers/toast'
import {
  NODES,
  TEAM,
  answer,
  confirm,
  confirmDialog,
  failure,
  installClient,
  makeNodesApi,
  makeTeamsApi,
  mountTeamDetail,
  typeInto
} from './teamTestKit'
import MdCard from '../md/MdCard.vue'

type Fake = Mock<(...args: string[]) => Promise<unknown>>
type TeamsFake = Record<'get' | 'update' | 'remove' | 'setMembers' | 'grantInstanceAdmin' | 'revokeInstanceAdmin' | 'parents' | 'setParents', Fake>
type NodesFake = Record<'get' | 'set', Fake>
type TreeFixture = Record<string, { parents: string[]; nodes: { node: string; allowed: boolean }[] }>

const holder = vi.hoisted(() => ({ session: null as { client: { value: { maven?: unknown } } } | null }))

vi.mock('../../store/session', () => ({ useSession: () => holder.session }))

vi.mock('../../helpers/toast', () => ({
  createSuccessToast: vi.fn(),
  createErrorToast: vi.fn(),
  errorMessage: (error: unknown) => {
    const failure = error as { response?: { data?: { message?: string } }; message?: string } | null | undefined
    return failure?.response?.data?.message ?? failure?.message ?? String(error)
  }
}))

describe('TeamDetail', () => {
  let wrapper: VueWrapper | undefined
  let teams: TeamsFake
  let nodes: NodesFake

  const mountDetail = async (name?: string) => {
    wrapper = await mountTeamDetail(name)
  }

  const routeOf = (host: VueWrapper) => (host.vm as unknown as { $router: Router }).$router.currentRoute.value

  const valueOf = (label: string) =>
    wrapper!.findAll('[data-test="key-value-row"]').find(row => row.find('dt').text() === label)?.find('dd').text()

  const conflictDialog = () => document.querySelector<HTMLElement>('[role="alertdialog"]')

  beforeEach(() => {
    vi.mocked(createSuccessToast).mockClear()
    vi.mocked(createErrorToast).mockClear()
    teams = makeTeamsApi() as unknown as TeamsFake
    nodes = makeNodesApi()
    installClient(holder, teams, nodes)
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    document.body.innerHTML = ''
  })

  describe('card', () => {
    it('draws the detail card with the outline edge', async () => {
      await mountDetail('developers')

      const heading = wrapper!.get('h2').element
      const card = wrapper!.findAllComponents(MdCard).filter(candidate => (candidate.element as Element).contains(heading)).at(-1)!
      expect(card.classes(), 'detail card should carry the outline edge').toContain('border-outline')
    })

    it('draws the detail header on the shared outlined card', async () => {
      await mountDetail('developers')

      const heading = wrapper!.get('h2').element
      const card = wrapper!.findAllComponents(MdCard).filter(candidate => (candidate.element as Element).contains(heading)).at(-1)
      expect(card, 'the header card is the card primitive, not a hand-built container').toBeDefined()
      expect(card!.props('variant'), 'the header card keeps the outlined filled surface').toBe('filled')
    })
  })

  describe('loading', () => {
    it('shows the loading of the team as a busy state panel', async () => {
      teams.get.mockReturnValue(new Promise(() => {}))
      await mountDetail('developers')

      expect(wrapper!.find('[aria-busy="true"]').exists(), 'the loading panel is busy').toBe(true)
      expect(wrapper!.text(), 'the loading panel has no plain loading line').not.toContain('Loading...')
    })

    it('shows skeleton bars and a status line on the first load, without a pulse', async () => {
      teams.get.mockReturnValue(new Promise(() => {}))
      await mountDetail('developers')

      const loading = wrapper!.find('[aria-busy="true"]')
      expect(loading.findAll('[data-shape="bar"]').length, 'the skeleton is drawn').toBeGreaterThan(0)
      expect(loading.attributes('role'), 'the loading line is a status').toBe('status')
      expect(wrapper!.find('.animate-pulse').exists(), 'nothing pulses on its own').toBe(false)
    })

    it('reads the team named by the address', async () => {
      await mountDetail('developers')

      expect(teams.get).toHaveBeenCalledWith('developers')
      expect(valueOf('Description'), 'the description row holds the team description').toBe('Everyone who writes code')
    })

    it('lays out the team values as a shared key and value list', async () => {
      await mountDetail('developers')

      const list = wrapper!.get('dl')
      expect(list.attributes('data-ingot-component'), 'the team values sit in an md-key-value-list').toBe('md-key-value-list')
      expect(list.findAll('dt').map(term => term.text()), 'one term per value, in the order of the card')
        .toEqual(['Description', 'External reference', 'Members'])
      expect(list.findAll('dd').map(detail => detail.text()), 'each term keeps its value, with None for a missing reference')
        .toEqual(['Everyone who writes code', 'None', '3 (2 added by hand)'])
    })

    it('draws the team name through the shared section at level 2', async () => {
      await mountDetail('developers')

      const section = wrapper!.findAllComponents({ name: 'MdSection' }).find(candidate => candidate.props('title') === 'developers')
      expect(section, 'the team name is the title of an MdSection').toBeDefined()
      expect(section!.props('level'), 'the section stays a level 2 heading').toBe(2)
    })

    it('names the team in the second level heading of the detail', async () => {
      await mountDetail('developers')

      expect(wrapper!.find('h2').text(), 'the first heading of the detail is the team name').toBe('developers')
    })

    it('starts the headings of the detail at the second level, under the page heading', async () => {
      await mountDetail('developers')

      const levels = wrapper!.findAll('h1, h2, h3, h4, h5, h6').map(heading => Number(heading.element.tagName.slice(1)))
      expect(levels.length, 'the detail has section headings').toBeGreaterThan(0)
      expect(Math.min(...levels), 'no level one heading in the detail').toBeGreaterThanOrEqual(2)
      expect(levels[0], 'the first heading is the second level').toBe(2)
    })

    it('draws no back button of its own, the page frame carries the way back', async () => {
      await mountDetail('developers')

      expect(wrapper!.find('[data-test="back"]').exists()).toBe(false)
      expect(wrapper!.findAll('button').map(button => button.text()).filter(text => text.startsWith('Back to'))).toEqual([])
    })

    it('says so when the team does not exist', async () => {
      teams.get.mockRejectedValue(failure(404, 'No such team'))
      await mountDetail('ghosts')

      expect(wrapper!.find('[data-test="missing"]').text()).toContain('ghosts does not exist')
      expect(wrapper!.find('[data-test="missing"]').attributes('role'), 'the missing notice is an alert').toBe('alert')
    })

    it('shows no instance admin chip for a team without the role', async () => {
      await mountDetail()

      expect(wrapper!.find('[data-test="admin-badge"]').exists()).toBe(false)
    })

    it('shows the instance admin chip for a team with the role', async () => {
      teams.get.mockResolvedValue({ data: { ...TEAM, instanceRole: true }, headers: { etag: '"5"' } })
      await mountDetail()

      expect(wrapper!.find('[data-test="admin-badge"]').text()).toBe('Instance admin')
    })
  })

  describe('permission nodes', () => {
    it('shows a Permission nodes card with the node editor', async () => {
      await mountDetail()

      const card = wrapper!.find('[data-test="permission-nodes"]')

      expect(card.find('h2').text()).toBe('Permission nodes')
      expect(card.find('[data-test="node-editor"]').exists()).toBe(true)
    })

    it('loads the nodes of the team from the teams collection', async () => {
      await mountDetail()

      expect(nodes.get).toHaveBeenCalledWith('teams', 'developers')
      expect(wrapper!.findAll('[data-test="node-row"]')).toHaveLength(NODES.length)
    })

    it('saves the nodes with their own entity tag, not the one of the team', async () => {
      await mountDetail()

      await wrapper!.find('button[aria-label="Remove ingot.repository.private.read"]').trigger('click')
      await wrapper!.find('[data-test="permission-nodes"]').findAll('button').find(button => button.text() === 'Save')!.trigger('click')
      await flushPromises()

      expect(nodes.set).toHaveBeenCalledWith(
        'teams',
        'developers',
        [{ node: 'ingot.repository.releases.read', allowed: true }],
        '"n1"'
      )
      expect(teams.setMembers, 'the members are not written').not.toHaveBeenCalled()
    })

    it('reads the team again after the nodes were saved', async () => {
      await mountDetail()
      teams.get.mockClear()

      await wrapper!.find('button[aria-label="Remove ingot.repository.private.read"]').trigger('click')
      await wrapper!.find('[data-test="permission-nodes"]').findAll('button').find(button => button.text() === 'Save')!.trigger('click')
      await flushPromises()

      expect(teams.get).toHaveBeenCalledTimes(1)
      expect(wrapper!.emitted('changed')).toHaveLength(1)
    })

    it('keeps the members card', async () => {
      await mountDetail()

      expect(wrapper!.find('[data-test="add-member"]').exists()).toBe(true)
    })

    it('has no grant editor any more', async () => {
      await mountDetail()

      for (const selector of ['grants', 'add-grant', 'edit-grant', 'remove-grant', 'save-grants', 'discard-grants']) {
        expect(wrapper!.find(`[data-test="${selector}"]`).exists(), selector).toBe(false)
      }
      expect(document.querySelector('[data-test="save-grant"]')).toBeNull()
    })

    it('does not read the repositories any more', async () => {
      await mountDetail()

      expect(holder.session!.client.value.maven).toBeUndefined()
    })

    it('keeps the details save tonal so the node editor save is the filled button', async () => {
      await mountDetail()
      await wrapper!.find('[data-test="edit-details"]').trigger('click')

      expect(wrapper!.find('[data-test="save-details"]').attributes('data-variant')).toBe('tonal')
    })
  })

  describe('inheritance', () => {
    const TREE: TreeFixture = {
      ops: { parents: ['developers'], nodes: [{ node: 'ingot.admin.maintenance', allowed: true }] },
      developers: { parents: ['staff'], nodes: [{ node: 'ingot.repository.releases.read', allowed: true }] },
      staff: { parents: [], nodes: [{ node: 'ingot.admin.dashboard', allowed: false }] }
    }

    const arrangeOps = (tree = TREE) => {
      teams.get.mockResolvedValue({
        data: { ...TEAM, name: 'ops', parents: tree.ops.parents },
        headers: { etag: '"5"' }
      })
      teams.parents.mockImplementation((name) => Promise.resolve(answer({ parents: [...tree[name].parents] }, '"p1"')))
      nodes.get.mockImplementation((kind, name) => Promise.resolve(answer({ nodes: tree[name].nodes.map(entry => ({ ...entry })) }, '"n1"')))
    }

    const openOps = async () => {
      arrangeOps()
      await mountDetail('ops')
    }

    const inheritedRows = () => wrapper!.findAll('[data-test="inherited-row"]').map(row => ({
      node: row.attributes('data-node'),
      source: row.find('[data-test="inherited-source"]').text()
    }))

    it('shows the nodes of the parent as one level up and of the grandparent as two levels up', async () => {
      await openOps()

      expect(inheritedRows()).toEqual([
        { node: 'ingot.repository.releases.read', source: 'from team developers, 1 level up' },
        { node: 'ingot.admin.dashboard', source: 'from team staff, 2 levels up' }
      ])
    })

    it('does not list the nodes of the team itself as inherited', async () => {
      await openOps()

      expect(inheritedRows().map(row => row.node)).not.toContain('ingot.admin.maintenance')
      expect(wrapper!.findAll('[data-test="node-row"]')).toHaveLength(1)
    })

    it('shows no inherited section for a team without parents', async () => {
      await mountDetail()

      expect(wrapper!.find('[data-test="inherited-section"]').exists()).toBe(false)
    })

    it('warns about an ancestor that cannot be read and still shows the page', async () => {
      arrangeOps()
      nodes.get.mockImplementation((kind, name) => {
        if (name === 'staff') return Promise.reject(failure(500, 'Store unavailable'))
        return Promise.resolve(answer({ nodes: TREE[name].nodes }, '"n1"'))
      })
      await mountDetail('ops')

      expect(wrapper!.find('[data-test="inherited-warning"]').text())
        .toBe('Could not read the nodes of team staff: Store unavailable')
      expect(inheritedRows().map(row => row.source)).toEqual(['from team developers, 1 level up'])
    })

    it('shows the parents card with the parents of the team', async () => {
      await openOps()

      const card = wrapper!.find('[data-test="team-parents"]')

      expect(card.find('h2').text()).toBe('Inherits from')
      expect(card.findAll('[data-test="parent"]').map(chip => chip.text())).toEqual(['developers'])
    })

    it('reads the team again and tells the page after the parents were saved', async () => {
      await openOps()
      teams.get.mockClear()

      await wrapper!.find('button[aria-label="Remove developers"]').trigger('click')
      await wrapper!.find('[data-test="save-parents"]').trigger('click')
      await flushPromises()

      expect(teams.setParents).toHaveBeenCalledWith('ops', [], '"p1"')
      expect(teams.get).toHaveBeenCalledTimes(1)
      expect(wrapper!.emitted('changed')).toHaveLength(1)
    })

    it('keeps the parents save tonal so the node editor save is the filled button', async () => {
      await mountDetail()

      expect(wrapper!.find('[data-test="save-parents"]').attributes('data-variant')).toBe('tonal')
    })
  })

  describe('legacy grants', () => {
    it('lists the old role grants in a collapsed section', async () => {
      await mountDetail()

      const section = wrapper!.find('[data-test="legacy-team-grants"]')

      expect(section.find('summary').text()).toBe('Legacy grants (2)')
      expect(section.attributes('open')).toBeUndefined()
      expect(section.findAll('[data-test="legacy-team-grant"]')).toHaveLength(2)
    })

    it('has no control to edit or remove a legacy grant', async () => {
      await mountDetail()

      expect(wrapper!.find('[data-test="legacy-team-grants"]').findAll('input, button, textarea, select')).toHaveLength(0)
    })

    it('shows no section for a team without legacy grants', async () => {
      teams.get.mockResolvedValue({ data: { ...TEAM, grants: [] }, headers: { etag: '"5"' } })
      await mountDetail()

      expect(wrapper!.find('[data-test="legacy-team-grants"]').exists()).toBe(false)
    })
  })

  describe('description and external reference', () => {
    const edit = async (description: string, externalRef: string) => {
      await wrapper!.find('[data-test="edit-details"]').trigger('click')
      await wrapper!.find('#team-description').setValue(description)
      await wrapper!.find('#team-external-ref').setValue(externalRef)
      await wrapper!.find('[data-test="edit-form"]').trigger('submit')
      await flushPromises()
    }

    it('explains the external reference for the OIDC and the LDAP sync while it is edited', async () => {
      await mountDetail()
      await wrapper!.find('[data-test="edit-details"]').trigger('click')

      const describedBy = wrapper!.find('#team-external-ref').attributes('aria-describedby')
      const helper = wrapper!.find(`[id="${describedBy}"]`).text()

      expect(helper, 'the field names both formats the sync reads').toContain('oidc:<provider id>:<group>')
      expect(helper).toContain('ldap:<group>')
    })

    it('patches the description and the external reference with the entity tag it loaded', async () => {
      await mountDetail()

      await edit('Writes code', 'idp:devs')

      expect(teams.update).toHaveBeenCalledWith(
        'developers',
        { description: 'Writes code', externalRef: 'idp:devs' },
        '"5"'
      )
    })

    it('sends a blank external reference as null', async () => {
      await mountDetail()

      await edit('Writes code', '  ')

      expect(teams.update.mock.calls[0][1]).toEqual({ description: 'Writes code', externalRef: null })
    })

    it('shows the new description after the save', async () => {
      await mountDetail()

      await edit('Writes code', '')

      expect(valueOf('Description'), 'the description row shows the saved description').toBe('Writes code')
    })

    it('uses the entity tag of the last answer for the next write', async () => {
      await mountDetail()

      await edit('First', '')
      await edit('Second', '')

      expect(teams.update.mock.calls.map(call => call[2])).toEqual(['"5"', '"6"'])
    })

    it('opens the conflict dialog when the server answers 412', async () => {
      teams.update.mockRejectedValue(failure(412, 'Precondition failed'))
      await mountDetail()

      await edit('Writes code', '')

      expect(conflictDialog()!.textContent).toContain('Team changed elsewhere')
      expect(conflictDialog()!.textContent).toContain('developers')
    })

    it('reads the team again when the conflict is reloaded', async () => {
      teams.update.mockRejectedValue(failure(412, 'Precondition failed'))
      await mountDetail()
      await edit('Writes code', '')
      teams.get.mockClear()

      const reload = [...conflictDialog()!.querySelectorAll('button')]
        .find(button => button.textContent.trim() === 'Reload and discard my changes')
      reload!.click()
      await flushPromises()

      expect(teams.get).toHaveBeenCalledTimes(1)
    })
  })

  describe('instance admin', () => {
    const toggle = async () => {
      await wrapper!.find('[data-test="instance-admin"]').trigger('click')
      await flushPromises()
    }

    it('asks before it grants and says what the role means', async () => {
      await mountDetail()

      await toggle()

      expect(confirmDialog()!.textContent).toContain('every action on every repository')
      expect(teams.grantInstanceAdmin, 'nothing is sent before the confirmation').not.toHaveBeenCalled()
    })

    it('grants with a PUT and the entity tag after the confirmation', async () => {
      await mountDetail()

      await toggle()
      await confirm()

      expect(teams.grantInstanceAdmin).toHaveBeenCalledWith('developers', '"5"')
      expect(wrapper!.find('[data-test="admin-badge"]').exists()).toBe(true)
    })

    it('does not grant when the dialog is cancelled', async () => {
      await mountDetail()

      await toggle()
      const cancel = [...confirmDialog()!.querySelectorAll('button')].find(button => button.textContent.trim() === 'Cancel')
      cancel!.click()
      await flushPromises()

      expect(teams.grantInstanceAdmin).not.toHaveBeenCalled()
    })

    it('revokes with a DELETE and the entity tag after the confirmation', async () => {
      teams.get.mockResolvedValue({ data: { ...TEAM, instanceRole: true }, headers: { etag: '"5"' } })
      await mountDetail()

      await toggle()
      await confirm()

      expect(teams.revokeInstanceAdmin).toHaveBeenCalledWith('developers', '"5"')
      expect(wrapper!.find('[data-test="admin-badge"]').exists()).toBe(false)
    })

    it('shows the server message in the dialog when the last instance admin is revoked', async () => {
      teams.get.mockResolvedValue({ data: { ...TEAM, instanceRole: true }, headers: { etag: '"5"' } })
      teams.revokeInstanceAdmin.mockRejectedValue(failure(409, 'The last instance admin cannot be removed'))
      await mountDetail()

      await toggle()
      await confirm()

      expect(confirmDialog()!.querySelector<HTMLElement>('[data-test="confirm-failure"]')!.textContent)
        .toBe('The last instance admin cannot be removed')
      expect(wrapper!.find('[data-test="admin-badge"]').exists(), 'the role is still shown').toBe(true)
    })

    it('opens the conflict dialog on a 412 and closes the confirmation', async () => {
      teams.grantInstanceAdmin.mockRejectedValue(failure(412, 'Precondition failed'))
      await mountDetail()

      await toggle()
      await confirm()

      expect(conflictDialog()).not.toBeNull()
      expect(document.querySelector('[data-test="confirm-button"]'), 'only the conflict dialog stays').toBeNull()
    })
  })

  describe('the check permission action', () => {
    it('links the team to the permission check with the team in the query', async () => {
      await mountDetail('developers')

      expect(wrapper!.find('[data-test="check-permission"]').attributes('href')).toBe('/access/check?principal=developers')
    })

    it('navigates to the permission check with the team as principal', async () => {
      await mountDetail('developers')

      await wrapper!.find('[data-test="check-permission"]').trigger('click')
      await flushPromises()

      const route = routeOf(wrapper!)
      expect(route.name).toBe('access-check')
      expect(route.query).toEqual({ principal: 'developers' })
    })

    it('is a tonal button', async () => {
      await mountDetail('developers')

      expect(wrapper!.find('[data-test="check-permission"]').attributes('data-variant')).toBe('tonal')
    })

    it('sits in the header next to the delete action', async () => {
      await mountDetail('developers')

      const deleteButton = wrapper!.find('[data-test="delete-team"]').element
      expect(deleteButton.parentElement!.contains(wrapper!.find('[data-test="check-permission"]').element), 'the check is in the same header row as the delete action').toBe(true)
    })
  })

  describe('deleting', () => {
    const askDelete = async () => {
      await wrapper!.find('[data-test="delete-team"]').trigger('click')
      await flushPromises()
    }

    it('keeps the button disabled until the team name is typed', async () => {
      await mountDetail()

      await askDelete()
      typeInto('[data-test="confirm-typed"]', 'develop')
      await flushPromises()

      expect(confirmDialog()!.querySelector<HTMLButtonElement>('[data-test="confirm-button"]')!.disabled).toBe(true)
    })

    it('deletes the team once the exact name is typed', async () => {
      await mountDetail()

      await askDelete()
      typeInto('[data-test="confirm-typed"]', 'developers')
      await flushPromises()
      await confirm()

      expect(teams.remove).toHaveBeenCalledWith('developers')
    })

    it('tells the page that the team is gone and shows a snackbar', async () => {
      await mountDetail()

      await askDelete()
      typeInto('[data-test="confirm-typed"]', 'developers')
      await flushPromises()
      await confirm()

      expect(wrapper!.emitted('deleted')).toEqual([['developers']])
      expect(createSuccessToast).toHaveBeenCalledWith('Team developers deleted')
    })

    it('shows the server message in the dialog when the last instance admin team is deleted', async () => {
      teams.remove.mockRejectedValue(failure(409, 'The last instance admin cannot be removed'))
      await mountDetail()

      await askDelete()
      typeInto('[data-test="confirm-typed"]', 'developers')
      await flushPromises()
      await confirm()

      expect(confirmDialog()!.querySelector<HTMLElement>('[data-test="confirm-failure"]')!.textContent)
        .toBe('The last instance admin cannot be removed')
      expect(wrapper!.emitted('deleted')).toBeUndefined()
    })
  })
})
