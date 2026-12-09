<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import type { AppState } from '@shared/types'
import TabStrip from './components/TabStrip.vue'
import Toolbar from './components/Toolbar.vue'
import FanqieDownloadPanel from './components/FanqieDownloadPanel.vue'

const state = ref<AppState | null>(null)
const api = window.api
let unsubscribe: (() => void) | null = null
let audioTimer: ReturnType<typeof setInterval> | null = null
let audioListener: (() => void) | null = null
let audioBusy = false

function reportAudio(): void {
  if (typeof api.reportAudioOutput !== 'function') return
  const media = navigator.mediaDevices
  if (!media?.enumerateDevices) {
    api.reportAudioOutput('', [])
    return
  }
  if (audioBusy) return
  audioBusy = true
  void media
    .enumerateDevices()
    .then((devices) => {
      const outputs = devices.filter((device) => device.kind === 'audiooutput')
      const defaultOutput =
        outputs.find((device) => device.deviceId === 'default') ??
        outputs.find((device) => device.label.toLowerCase().startsWith('default')) ??
        null
      const specific = outputs
        .filter(
          (device) =>
            device.deviceId !== 'default' && device.deviceId !== 'communications'
        )
        .map((device) => ({ id: device.deviceId, label: device.label }))
      api.reportAudioOutput(defaultOutput?.label ?? '', specific)
    })
    .catch(() => api.reportAudioOutput('', []))
    .finally(() => {
      audioBusy = false
    })
}

function startAudioWatch(): void {
  reportAudio()
  const media = navigator.mediaDevices
  if (media?.addEventListener) {
    audioListener = () => reportAudio()
    media.addEventListener('devicechange', audioListener)
  }
  audioTimer = window.setInterval(reportAudio, 1000)
}

function stopAudioWatch(): void {
  if (audioTimer !== null) {
    clearInterval(audioTimer)
    audioTimer = null
  }
  if (audioListener && navigator.mediaDevices) {
    navigator.mediaDevices.removeEventListener('devicechange', audioListener)
    audioListener = null
  }
}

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
  startAudioWatch()
})

onUnmounted(() => {
  stopAudioWatch()
  unsubscribe?.()
})
</script>

<template>
  <div v-if="state" class="app">
    <TabStrip :tabs="state.tabs" :active-id="state.activeTabId" />
    <Toolbar :state="state" />
    <FanqieDownloadPanel :state="state" />
  </div>
</template>
