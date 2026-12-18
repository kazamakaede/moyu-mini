<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import type { AppState } from '@shared/types'
import TabStrip from './components/TabStrip.vue'
import Toolbar from './components/Toolbar.vue'
import FanqieDownloadPanel from './components/FanqieDownloadPanel.vue'
import SettingsApp from './settings/SettingsApp.vue'
import TutorialApp from './tutorial/TutorialApp.vue'
import './settings/settings.css'
import './tutorial/tutorial.css'

interface WebviewElement extends HTMLElement {
  getWebContentsId(): number
}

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

function onAttach(event: Event, tabId: number): void {
  const webview = event.target as WebviewElement
  let webContentsId = 0
  try {
    webContentsId = webview.getWebContentsId()
  } catch {
    return
  }
  if (webContentsId) api.registerTabView(tabId, webContentsId)
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape') return
  if (state.value?.settingsOpen && !state.value.tutorialOpen) {
    void api.openSettings()
  }
}

watch(
  () => state.value?.theme,
  (theme) => {
    document.documentElement.dataset.theme = theme === 'light' ? 'light' : 'dark'
  },
  { immediate: true }
)

// 宿主页面画完后再让主进程显示窗口；这是单 webContents 上可靠的 paint barrier。
watch(state, () => {
  void nextTick(() => {
    requestAnimationFrame(() => requestAnimationFrame(() => api.uiReady()))
  })
})

onMounted(async () => {
  // 先订阅再取快照，避免主进程启动广播落在两者之间被丢掉。
  unsubscribe = api.onStateChanged((next) => {
    state.value = next
  })
  state.value = await api.getState()
  startAudioWatch()
  window.addEventListener('keydown', onKeydown)
})

onUnmounted(() => {
  stopAudioWatch()
  window.removeEventListener('keydown', onKeydown)
  unsubscribe?.()
})
</script>

<template>
  <div v-if="state" class="app" :class="{ immersive: state.readerImmersive }">
    <TabStrip :tabs="state.tabs" :active-id="state.activeTabId" />
    <Toolbar :state="state" />
    <FanqieDownloadPanel :state="state" />
  </div>

  <div v-if="state" class="content" :class="{ immersive: state.readerImmersive }">
    <webview
      v-for="tab in state.tabs"
      :key="tab.id"
      class="tab-view"
      :class="{ active: tab.id === state.activeTabId }"
      :partition="tab.kind === 'web' ? 'persist:moyu' : undefined"
      :preload="tab.kind === 'reader' ? state.readerPreloadUrl : undefined"
      :webpreferences="
        tab.kind === 'reader'
          ? 'sandbox=no,contextIsolation=yes'
          : 'sandbox=yes,contextIsolation=yes'
      "
      src="about:blank"
      allowpopups
      @dom-ready="onAttach($event, tab.id)"
    />
  </div>

  <div v-if="state?.readerImmersive" class="immersive-drag-strip" aria-hidden="true"></div>

  <div v-if="state?.settingsOpen" class="settings-page">
    <SettingsApp />
  </div>
  <div v-if="state?.tutorialOpen" class="tutorial-page">
    <TutorialApp />
  </div>
</template>
