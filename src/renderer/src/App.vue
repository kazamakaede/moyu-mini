<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import type { AppState } from '@shared/types'
import TabStrip from './components/TabStrip.vue'
import Toolbar from './components/Toolbar.vue'

const state = ref<AppState | null>(null)
const api = window.api
let unsubscribe: (() => void) | null = null

watch(
  () => state.value?.theme,
  (theme) => {
    document.documentElement.dataset.theme = theme === 'light' ? 'light' : 'dark'
  },
  { immediate: true }
)

onMounted(async () => {
  state.value = await api.getState()
  unsubscribe = api.onStateChanged((next) => {
    state.value = next
  })
})

onUnmounted(() => {
  unsubscribe?.()
})
</script>

<template>
  <div v-if="state" class="app">
    <TabStrip :tabs="state.tabs" :active-id="state.activeTabId" />
    <Toolbar :state="state" />
  </div>
</template>
