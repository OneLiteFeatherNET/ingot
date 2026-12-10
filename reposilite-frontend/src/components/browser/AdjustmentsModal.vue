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
import { ref, useId } from 'vue'
import { useAdjustments } from '../../store/adjustments'
import BrowserIcon from './BrowserIcon.vue'
import MdButton from '../md/MdButton.vue'
import MdDialog from '../md/MdDialog.vue'
import MdDialogActions from '../md/MdDialogActions.vue'
import MdIconButton from '../md/MdIconButton.vue'
import MdSwitch from '../md/MdSwitch.vue'

const { reversedFileOrder, displayHashFiles } = useAdjustments()
const showAdjustments = ref(false)
const titleId = useId()
</script>

<template>
  <div data-ingot-component="adjustments-modal">
    <MdIconButton
      aria-label="File browser adjustments"
      title="File browser adjustments"
      @click="showAdjustments = true"
    >
      <BrowserIcon name="tune" />
    </MdIconButton>
    <MdDialog
      v-model="showAdjustments"
      :labelledby="titleId"
    >
      <h2
        :id="titleId"
        class="md-headline-small"
      >
        File browser adjustments
      </h2>

      <div class="mt-4 divide-y divide-outline-variant">
        <MdSwitch
          v-model="reversedFileOrder"
          class="min-h-16 justify-between py-3 flex-row-reverse"
        >
          <span>Sort files from newest to oldest</span>
        </MdSwitch>

        <MdSwitch
          v-model="displayHashFiles"
          class="min-h-16 justify-between py-3 flex-row-reverse"
        >
          <span>
            Display utility files such as
            <span class="font-mono text-on-surface-variant">.asc/.md5/.sha1/.sha256/.sha512</span>
          </span>
        </MdSwitch>
      </div>

      <template #actions>
        <MdDialogActions>
          <MdButton
            variant="text"
            @click="showAdjustments = false"
          >
            Done
          </MdButton>
        </MdDialogActions>
      </template>
    </MdDialog>
  </div>
</template>
