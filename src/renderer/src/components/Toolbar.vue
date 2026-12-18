<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import type { AppState } from '@shared/types'
import { smoothScrollBy } from '../utils/smoothScroll'

const props = defineProps<{ state: AppState }>()

const api = window.api
const address = ref('')
const focused = ref(false)
const extraEl = ref<HTMLElement | null>(null)

function onWheel(event: WheelEvent): void {
  const el = extraEl.value
  if (!el || el.scrollWidth <= el.clientWidth) return
  const delta =
    Math.abs(event.deltaX) > Math.abs(event.deltaY) ? event.deltaX : event.deltaY
  if (!delta) return
  event.preventDefault()
  smoothScrollBy(el, delta)
}

const activeTab = computed(
  () => props.state.tabs.find((tab) => tab.id === props.state.activeTabId) ?? null
)

const isReaderActive = computed(() => activeTab.value?.kind === 'reader')

const fanqieActive = computed(() => {
  const url = activeTab.value?.url
  if (!url) return false
  try {
    return /(^|\.)fanqienovel\.com$/i.test(new URL(url).hostname)
  } catch {
    return false
  }
})

const fanqieBusy = computed(
  () =>
    props.state.fanqieDownload.phase === 'downloading' ||
    props.state.fanqieDownload.phase === 'parsing'
)

const hasUpdate = computed(() => {
  const status = props.state.update.status
  return status === 'available' || status === 'downloading' || status === 'downloaded'
})

const fanqieTitle = computed(() => {
  if (fanqieBusy.value) {
    return `正在下载 ${props.state.fanqieDownload.progress}%`
  }
  return '下载当前番茄书'
})

function startFanqieDownload(): void {
  if (fanqieBusy.value) return
  void api.fanqieResolve()
}

function enterImmersive(): void {
  void api.setReaderImmersive(true)
}

watch(
  () => activeTab.value?.url,
  (url) => {
    if (focused.value) return
    address.value = url && url !== 'about:blank' ? url : ''
  },
  { immediate: true }
)

function submit(): void {
  void api.navigate(address.value)
  ;(document.activeElement as HTMLElement | null)?.blur()
}

function onBlur(): void {
  focused.value = false
  const url = activeTab.value?.url
  address.value = url && url !== 'about:blank' ? url : ''
}

function toggleStealth(): void {
  void api.setStealthEnabled(!props.state.stealthEnabled)
}

function toggleAlwaysOnTop(): void {
  void api.setAlwaysOnTop(!props.state.alwaysOnTop)
}

const audioTitle = computed(() => {
  if (!props.state.audioAllowed) {
    if (props.state.audioSafeDeviceLabel) {
      return props.state.audioOutputLabel
        ? `已选设备不是当前默认输出（当前：${props.state.audioOutputLabel}），已自动静音`
        : '已选设备未连接，已自动静音'
    }
    return props.state.audioOutputLabel
      ? `未连接耳机（当前输出：${props.state.audioOutputLabel}），已自动静音`
      : '未连接耳机，已自动静音'
  }
  return props.state.audioMuted ? '已静音，点击开启声音' : '声音已开启，点击静音'
})

function toggleAudio(): void {
  if (typeof api.setAudioMuted !== 'function') return
  void api.setAudioMuted(!props.state.audioMuted)
}

const drawerOpen = ref(false)

function closeDrawer(): void {
  drawerOpen.value = false
}

function toggleDrawer(): void {
  drawerOpen.value = !drawerOpen.value
}

function onDrawerPointerDown(event: PointerEvent): void {
  const target = event.target as HTMLElement | null
  if (target?.closest('.drawer-panel') || target?.closest('[data-drawer-toggle]')) return
  closeDrawer()
}

function onDrawerKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') closeDrawer()
}

function removeDrawerListeners(): void {
  document.removeEventListener('pointerdown', onDrawerPointerDown, true)
  document.removeEventListener('keydown', onDrawerKeydown)
}

watch(drawerOpen, (open) => {
  if (open) {
    document.addEventListener('pointerdown', onDrawerPointerDown, true)
    document.addEventListener('keydown', onDrawerKeydown)
  } else {
    removeDrawerListeners()
  }
})

onBeforeUnmount(removeDrawerListeners)

function openLocalFile(): void {
  closeDrawer()
  void api.openLocalFile()
}

function openFanqie(): void {
  closeDrawer()
  void api.openFanqie()
}

function openBilibili(): void {
  closeDrawer()
  void api.openBilibili()
}
</script>

<template>
  <div class="toolbar">
    <div class="toolbar-main">
      <button
        class="icon nav"
        title="后退"
        :disabled="!state.canGoBack || state.settingsOpen"
        @click="api.back()"
      >
        ←
      </button>
      <button
        class="icon nav"
        title="前进"
        :disabled="!state.canGoForward || state.settingsOpen"
        @click="api.forward()"
      >
        →
      </button>
      <button class="icon" title="刷新" :disabled="state.settingsOpen" @click="api.reload()">
        ⟳
      </button>
      <input
        v-model="address"
        class="address"
        placeholder="输入网址或搜索内容，回车打开"
        spellcheck="false"
        :disabled="activeTab?.kind !== 'web' || state.settingsOpen"
        @focus="focused = true"
        @blur="onBlur"
        @keydown.enter="submit"
      />
    </div>
    <div ref="extraEl" class="toolbar-extra" @wheel="onWheel">
    <button
      v-if="isReaderActive"
      class="icon"
      title="沉浸阅读"
      aria-label="沉浸阅读"
      @click="enterImmersive"
    >
      <svg
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M8 3H5a2 2 0 0 0-2 2v3" />
        <path d="M21 8V5a2 2 0 0 0-2-2h-3" />
        <path d="M3 16v3a2 2 0 0 0 2 2h3" />
        <path d="M16 21h3a2 2 0 0 0 2-2v-3" />
      </svg>
    </button>
    <button
      class="icon"
      :disabled="!state.audioAllowed"
      :class="{ on: state.audioAllowed && !state.audioMuted }"
      :title="audioTitle"
      aria-label="声音"
      @click="toggleAudio"
    >
      <svg
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M11 5 6 9H2v6h4l5 4z" />
        <template v-if="state.audioMuted || !state.audioAllowed">
          <line x1="1" y1="1" x2="23" y2="23" />
        </template>
        <template v-else>
          <path d="M15.54 8.46a5 5 0 0 1 0 7.07" />
          <path d="M19.07 4.93a10 10 0 0 1 0 14.14" />
        </template>
      </svg>
    </button>
    <button
      v-if="fanqieActive"
      class="icon"
      :class="{ on: fanqieBusy }"
      :title="fanqieTitle"
      aria-label="下载当前番茄书"
      @click="startFanqieDownload"
    >
      <svg
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M12 3v12" />
        <path d="M7 10l5 5 5-5" />
        <path d="M5 21h14" />
      </svg>
    </button>
    <button
      class="icon"
      :class="{ on: drawerOpen }"
      title="快捷入口"
      aria-label="快捷入口"
      data-drawer-toggle
      @click="toggleDrawer"
    >
      <svg
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <rect x="3" y="3" width="7" height="7" rx="1.5" />
        <rect x="14" y="3" width="7" height="7" rx="1.5" />
        <rect x="3" y="14" width="7" height="7" rx="1.5" />
        <rect x="14" y="14" width="7" height="7" rx="1.5" />
      </svg>
    </button>
    <div v-if="drawerOpen" class="drawer-panel">
      <button class="drawer-item" title="打开 B 站" @click="openBilibili">
        <svg
          viewBox="0 0 24 24"
          width="20"
          height="20"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <rect x="3" y="7" width="18" height="13" rx="3" />
          <path d="M8 3l3 4M16 3l-3 4" />
          <path d="M10 11l4 2.5-4 2.5z" fill="currentColor" stroke="none" />
        </svg>
        <span>B站</span>
      </button>
      <button class="drawer-item" title="打开番茄小说" @click="openFanqie">
        <svg
          viewBox="0 0 24 24"
          width="20"
          height="20"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <circle cx="12" cy="14" r="8" />
          <path d="M12 6c-2.2 0-3.4-1.2-3.4-3.2 1.7 0 2.7.8 3.4 2.2.7-1.4 1.7-2.2 3.4-2.2 0 2-1.2 3.2-3.4 3.2z" />
        </svg>
        <span>番茄小说</span>
      </button>
      <button class="drawer-item" title="打开本地电子书" @click="openLocalFile">
        <svg
          viewBox="0 0 24 24"
          width="20"
          height="20"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z" />
          <path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z" />
        </svg>
        <span>本地电子书</span>
      </button>
      <button class="drawer-item cancel" title="取消" @click="closeDrawer">
        <svg
          viewBox="0 0 24 24"
          width="20"
          height="20"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <line x1="6" y1="6" x2="18" y2="18" />
          <line x1="18" y1="6" x2="6" y2="18" />
        </svg>
        <span>取消</span>
      </button>
    </div>
    <button
      class="icon"
      :class="{ on: state.settingsOpen, 'has-update': hasUpdate }"
      :title="state.settingsOpen ? '关闭设置' : hasUpdate ? '设置（有新版本）' : '设置'"
      aria-label="设置"
      @click="api.openSettings()"
    >
      <svg
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z" />
        <circle cx="12" cy="12" r="3" />
      </svg>
      <span v-if="hasUpdate" class="update-dot" />
    </button>
    <button
      class="icon"
      :class="{ on: state.stealthEnabled }"
      title="隐身开关"
      aria-label="隐身开关"
      @click="toggleStealth"
    >
      <svg
        v-if="state.stealthEnabled"
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94" />
        <path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19" />
        <path d="M14.12 14.12a3 3 0 1 1-4.24-4.24" />
        <line x1="1" y1="1" x2="23" y2="23" />
      </svg>
      <svg
        v-else
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8S1 12 1 12z" />
        <circle cx="12" cy="12" r="3" />
      </svg>
    </button>
    <button
      class="icon"
      :class="{ on: state.alwaysOnTop }"
      title="置顶"
      aria-label="置顶"
      @click="toggleAlwaysOnTop"
    >
      <svg
        viewBox="0 0 24 24"
        width="16"
        height="16"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M12 17v5" />
        <path d="M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z" />
      </svg>
    </button>
    </div>
  </div>
</template>
