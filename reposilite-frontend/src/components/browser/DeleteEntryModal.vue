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
import { useSession } from '../../store/session'
import { createErrorToast, errorMessage } from '../../helpers/toast'
import { computed, useId } from 'vue'
import useQualifier from '../../store/qualifier'
import MdButton from '../md/MdButton.vue'
import MdDialog from '../md/MdDialog.vue'
import MdDialogActions from '../md/MdDialogActions.vue'

// The entry the modal asks about: its repository path, its name and whether it is a folder.
interface DeleteTarget {
  path: string
  file: string
  directory: boolean
}

const props = defineProps<{
  value?: DeleteTarget
  close: () => void
}>()

const { client } = useSession()
const { refreshQualifier } = useQualifier()

const titleId = useId()
const bodyId = useId()

const deleteEntry = ({ path, file }: DeleteTarget) => {
  client.value.maven.delete(path + '/' + file)
    .then(() => refreshQualifier())
    .catch(error => createErrorToast(`Cannot delete file: ${errorMessage(error)}`))
}

const deleteAndClose = () => {
  // The button is only shown while the modal is open, so there is a target to delete.
  deleteEntry(props.value as DeleteTarget)
  props.close()
}

const isOpen = computed(() => props.value != undefined)

const kind = computed(() => (props.value?.directory ? 'folder' : 'file'))
const title = computed(() => `Delete this ${kind.value}?`)
const fullPath = computed(() => `/${props.value?.path}/${props.value?.file}`)

// Says what the delete removes and that nothing brings it back, since the repository has
// no trash. A folder goes with everything inside it, so that is spelled out.
const scope = computed(() =>
  props.value?.directory
    ? 'This permanently removes the folder and every file inside it. It cannot be undone.'
    : 'This permanently removes the file from the repository. It cannot be undone.'
)
</script>

<template>
  <div
    id="delete-modal"
    data-ingot-component="delete-entry-modal"
  >
    <MdDialog
      v-if="isOpen"
      :model-value="isOpen"
      role="alertdialog"
      :labelledby="titleId"
      :describedby="bodyId"
      @update:model-value="(open) => { if (!open) close() }"
    >
      <h2
        :id="titleId"
        class="md-headline-small"
      >
        {{ title }}
      </h2>
      <div
        :id="bodyId"
        class="mt-4 md-body-medium text-on-surface-variant"
      >
        <p class="break-all md-code-medium text-on-surface">
          {{ fullPath }}
        </p>
        <p class="mt-2">
          {{ scope }}
        </p>
      </div>
      <template #actions>
        <MdDialogActions>
          <MdButton
            variant="text"
            @click="close()"
          >
            Cancel
          </MdButton>
          <MdButton
            variant="error"
            @click="deleteAndClose()"
          >
            Delete
          </MdButton>
        </MdDialogActions>
      </template>
    </MdDialog>
  </div>
</template>
