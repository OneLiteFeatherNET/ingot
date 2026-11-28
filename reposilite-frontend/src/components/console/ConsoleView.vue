<!--
  - Copyright (c) 2023 dzikoysk
  -
  - Licensed under the Apache License, Version 2.0 (the "License");
  - you may not use this file except in compliance with the License.
  - You may obtain a copy of the License at
  -
  -     http://www.apache.org/licenses/LICENSE-2.0
  -
  - Unless required by applicable law or agreed to in writing, software
  - distributed under the License is distributed on an "AS IS" BASIS,
  - WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  - See the License for the specific language governing permissions and
  - limitations under the License.
  -->

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useSession } from '../../store/session'
import useLog, { levelNames } from '../../store/console/log'
import useConsole from '../../store/console/connection'
import { openLogin } from '../../store/login'
import { isNearBottom } from './scroll'
import { enabledFromLevelParam, levelParam } from '../../router/url-state'
import MdButton from '../md/MdButton.vue'
import MdChip from '../md/MdChip.vue'
import MdIconButton from '../md/MdIconButton.vue'
import MdStatePanel from '../md/MdStatePanel.vue'
import MdTextField from '../md/MdTextField.vue'
import ConfirmActionDialog from '../access/ConfirmActionDialog.vue'

const props = withDefaults(defineProps<{
  /**
   * The levels the address shows, as a comma list. Absent means every level is shown.
   */
  level?: string
  /**
   * The text the output is filtered by.
   */
  search?: string
}>(), {
  level: undefined,
  search: ''
})

const emit = defineEmits<{
  'update:level': [level: string | undefined]
  'update:search': [search: string]
}>()

const { levels, log, hasLines, logMessage, filter, addSeparator, addTable } = useLog()

// The address and the switches agree. Whenever the address changes, the switches and the
// filter take its values; whenever a switch or the filter changes, the address is told.
const applyAddress = () => {
  const shown = enabledFromLevelParam(props.level, levelNames)
  levelNames.forEach(name => {
    levels[name].enabled = shown.includes(name)
  })
  filter.value = props.search
}
watch(() => [props.level, props.search], applyAddress, { immediate: true })

const shownLevels = () => levelNames.filter(name => levels[name].enabled)

watch(
  () => [levelNames.map(name => levels[name].enabled).join(), filter.value],
  () => {
    const level = levelParam(shownLevels(), levelNames)
    if (level !== props.level) emit('update:level', level)
    if (filter.value !== props.search) emit('update:search', filter.value)
  }
)

const {
  onOpen, onMessage, onData,
  open,
  close,
  status,
  failure,
  sessionExpired,
  command,
  execute,
  complete,
  confirmation,
  answerConfirmation,
  previousCommand,
  nextCommand
} = useConsole()

// A dangerous command waits on the server until it is answered. Run accepts it. Cancel, Escape and a click on the scrim
// all decline it, and the focus starts on Cancel, so a stray Enter never runs it.
const confirmationOpen = computed({
  get: () => confirmation.value !== null,
  set: (open: boolean) => {
    if (!open) answerConfirmation(false)
  }
})

const scrollToEnd = () => {
  const console = document.getElementById('console')
  if (console) console.scrollTop = console.scrollHeight
}

// Whether the reader is at the end of the output. New lines are only pulled into view while
// they are, so somebody reading earlier output is not dragged down by every line that arrives.
const atBottom = ref(true)

const updateFollowing = (event: Event) => {
  atBottom.value = isNearBottom(event.currentTarget as HTMLElement)
}

const jumpToLatest = () => {
  scrollToEnd()
  atBottom.value = true
}

const setupConnection = () => {
  // A reconnect keeps what was already printed. The gap is marked rather than hidden, so the
  // reader can tell output that came before the drop from output after it.
  onOpen.value = () => {
    if (hasLines.value) addSeparator('Reconnected')
  }
  onMessage.value = (message, level, node) => {
    // Decided before the line lands: the scroll event for the new line has not fired yet, so
    // the flag still says where the reader was.
    const following = atBottom.value
    logMessage(message, level, node)
    nextTick(() => {
      if (following) scrollToEnd()
    })
  }
  onData.value = table => {
    const following = atBottom.value
    addTable(table)
    nextTick(() => {
      if (following) scrollToEnd()
    })
  }
  const { token } = useSession()
  open(token.value)
}

// This view is mounted only while its tab is open, so the stream follows the same life.
// Previously nothing closed it and every visit left another one running.
onMounted(setupConnection)
onBeforeUnmount(close)

const connecting = computed(() => status.value === 'connecting')
const disconnected = computed(() => status.value === 'error' || status.value === 'closed')
// Two different emptinesses. Nothing has been printed yet, so waiting is right. Lines have
// arrived but the filter or the level switches hide all of them, and waiting would be wrong:
// the output exists, it is just not on show.
const awaitingFirstLine = computed(() => status.value === 'open' && !hasLines.value)
const noLinesMatch = computed(() =>
  status.value === 'open' && hasLines.value && !log.value.some(entry => entry.kind !== 'separator'))

const disconnectedReason = computed(() =>
  `${failure.value || 'The connection was closed.'} Log output stops until the connection is restored. Anything already printed stays visible below.`
)

const announcement = computed(() => {
  switch (status.value) {
    case 'connecting': return 'Connecting to the remote console.'
    case 'open': return 'Connected to the remote console.'
    case 'error':
    case 'closed': return 'Not connected to the remote console.'
    default: return ''
  }
})

/*
 * The panel used to be 36rem tall on every screen, which overflows a laptop and leaves a
 * tall monitor half empty.
 *
 * It measures where it actually starts rather than subtracting a constant for the chrome
 * above it. A constant would have to encode the height of the header, the tab bar and the
 * filter row, and would be wrong the moment any of them changes: the header lost 188px
 * only one commit ago. The floor keeps a phone, where that chrome is most of the screen,
 * from ending up with a two line console.
 */
const BOTTOM_GUTTER_PX = 48
const MIN_HEIGHT_PX = 320

const panel = ref<HTMLElement | null>(null)
const panelHeight = ref<string>(`${MIN_HEIGHT_PX}px`)

const measurePanel = () => {
  if (!panel.value) return
  const top = panel.value.getBoundingClientRect().top
  const available = window.innerHeight - top - BOTTOM_GUTTER_PX
  panelHeight.value = `${Math.max(MIN_HEIGHT_PX, Math.round(available))}px`
}

onMounted(() => {
  nextTick(measurePanel)
  window.addEventListener('resize', measurePanel)
})

onBeforeUnmount(() => window.removeEventListener('resize', measurePanel))

const SEND_ICON = 'M120-160v-640l760 320-760 320Zm80-120 474-200-474-200v140l240 60-240 60v140Z'
</script>


<template>
  <div data-ingot-component="console-view">
    <div class="flex w-full flex-col gap-3 pb-3 large:flex-row large:items-start large:justify-between">
      <div class="w-full large:mr-5 large:w-1/2">
        <MdTextField
          v-model="filter"
          label="Filter log output"
          variant="outlined"
        />
      </div>
      <div
        role="group"
        aria-label="Log levels"
        class="flex w-full flex-row flex-wrap items-center gap-2 large:w-1/2 large:justify-end"
      >
        <MdChip
          v-for="entry in levels"
          :key="entry.name"
          variant="filter"
          :selected="entry.enabled"
          @click="entry.enabled = !entry.enabled"
        >
          {{ entry.name }}
          <span class="tabular-nums">{{ entry.count }}</span>
        </MdChip>
      </div>
    </div>

    <section
      ref="panel"
      aria-label="Remote console"
      class="flex flex-col overflow-hidden rounded-corner-medium bg-surface-container-highest"
      :style="{ height: panelHeight }"
    >
      <!--
        The one live region in the view, and it carries the connection state only. The log
        itself is not announced: a busy server would otherwise read out every line it prints.
      -->
      <p
        class="sr-only"
        role="status"
      >
        {{ announcement }}
      </p>

      <div
        v-if="connecting"
        class="flex flex-wrap items-center gap-3 px-4 py-3 md-body-medium bg-surface-container-high text-on-surface-variant"
      >
        <span>Connecting to the remote console...</span>
      </div>

      <MdStatePanel
        v-else-if="disconnected"
        state="error"
        title="Not connected to the remote console"
        :description="disconnectedReason"
        tone="container"
        :announce="false"
      >
        <template #actions>
          <MdButton
            v-if="sessionExpired"
            variant="filled"
            @click="openLogin()"
          >
            Sign in
          </MdButton>
          <MdButton
            variant="tonal"
            @click="setupConnection()"
          >
            Reconnect
          </MdButton>
        </template>
      </MdStatePanel>

      <div class="relative flex min-h-0 flex-1 flex-col">
        <!-- scrollToEnd() drives this element by id, so it has to stay the one that scrolls. -->
        <div
          id="console"
          role="region"
          aria-label="Console output"
          tabindex="0"
          class="min-h-0 flex-1 overflow-auto whitespace-pre-wrap px-4 py-2 md-code-small text-on-surface"
          @scroll="updateFollowing"
        >
          <template
            v-for="entry in log"
            :key="entry.id"
          >
            <div
              v-if="entry.kind === 'table'"
              class="overflow-x-auto whitespace-normal py-1 font-sans"
            >
              <table class="border-collapse text-left">
                <thead>
                  <tr>
                    <th
                      v-for="column in entry.columns"
                      :key="column"
                      scope="col"
                      class="px-3 py-1 md-label-medium text-on-surface-variant"
                    >
                      {{ column }}
                    </th>
                  </tr>
                </thead>
                <tbody>
                  <tr
                    v-for="(row, rowIndex) in entry.rows"
                    :key="rowIndex"
                  >
                    <td
                      v-for="(value, columnIndex) in row"
                      :key="columnIndex"
                      class="px-3 py-1 md-body-small text-on-surface"
                    >
                      {{ value }}
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <p
              v-else-if="entry.kind === 'separator'"
              class="whitespace-normal py-1 font-sans text-on-surface-variant"
            >
              {{ entry.message }}
            </p>
            <!--
              Log text is bound with interpolation only, never v-html: interpolation escapes
              the line, and the classes come from the fixed table in store/console/ansi.js.
              whitespace-pre keeps the spacing of the line and does not wrap it.
            -->
            <p
              v-else
              class="whitespace-pre"
            >
              <span
                v-if="entry.node"
                class="mr-2 md-label-small text-on-surface-variant"
              >{{ entry.node }}</span>
              <span
                v-for="(segment, index) in entry.segments"
                :key="index"
                :class="segment.classes"
              >{{ segment.text }}</span>
            </p>
          </template>

          <!--
          whitespace-normal on each of these: the panel around them keeps pre-wrap so log
          lines survive verbatim, and without resetting it the indentation of this template
          is rendered as part of the sentence.
        -->
          <MdStatePanel
            v-if="awaitingFirstLine"
            state="empty"
            description="Connected. Waiting for the first log line."
            class="whitespace-normal font-sans"
          />

          <MdStatePanel
            v-else-if="noLinesMatch"
            state="empty"
            description="No lines match the filter. Clear the filter or switch a level back on to see the output."
            class="whitespace-normal font-sans"
          />
        </div>

        <div
          v-if="!atBottom"
          class="pointer-events-none absolute inset-x-0 bottom-3 flex justify-center"
        >
          <MdButton
            variant="tonal"
            class="pointer-events-auto shadow-elevation-1"
            @click="jumpToLatest"
          >
            Jump to latest
          </MdButton>
        </div>
      </div>

      <div class="flex items-start gap-2 border-t border-outline-variant p-3">
        <MdTextField
          id="consoleInput"
          v-model="command"
          label="Console command"
          variant="outlined"
          class="min-w-0 flex-1"
          :disabled="disconnected || connecting"
          :supporting-text="disconnected ? 'Reconnect to run commands' : connecting ? 'Waiting for the connection' : `Type a command or \'?\' for help`"
          autocomplete="off"
          @keydown.tab.prevent="complete()"
          @keyup.enter="execute()"
          @keyup.up="previousCommand()"
          @keyup.down="nextCommand()"
        />
        <MdIconButton
          variant="filled"
          aria-label="Send command"
          class="mt-1"
          :disabled="disconnected || connecting || command.trim() === ''"
          @click="execute()"
        >
          <svg
            viewBox="0 -960 960 960"
            class="size-6"
            aria-hidden="true"
            focusable="false"
          >
            <path
              fill="currentColor"
              :d="SEND_ICON"
            />
          </svg>
        </MdIconButton>
      </div>
    </section>

    <ConfirmActionDialog
      v-model="confirmationOpen"
      :title="`Run ${confirmation?.command ?? 'this command'}?`"
      confirm-label="Run"
      danger
      @confirm="answerConfirmation(true)"
    >
      {{ confirmation?.reason || 'This command is hard to undo' }}. It runs only after you confirm it.
    </ConfirmActionDialog>
  </div>
</template>
