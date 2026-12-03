<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { AppState } from '@shared/types'

const props = defineProps<{ state: AppState }>()

const api = window.api
const address = ref('')
const focused = ref(false)
const settingsOpen = ref(false)

const activeTab = computed(
  () => props.state.tabs.find((tab) => tab.id === props.state.activeTabId) ?? null
)

watch(
  () => activeTab.value?.url,
  (url) => {
    if (focused.value) return
    address.value = url && url !== 'about:blank' ? url : ''
  },
  { immediate: true }
)

const opacityPercent = computed(() => Math.round(props.state.opacity * 100))

function submit(): void {
  void api.navigate(address.value)
  ;(document.activeElement as HTMLElement | null)?.blur()
}

function onBlur(): void {
  focused.value = false
  const url = activeTab.value?.url
  address.value = url && url !== 'about:blank' ? url : ''
}

function onOpacityInput(event: Event): void {
  const value = Number((event.target as HTMLInputElement).value)
  void api.setOpacity(value / 100)
}

function toggleStealth(): void {
  void api.setStealthEnabled(!props.state.stealthEnabled)
}

function toggleAlwaysOnTop(): void {
  void api.setAlwaysOnTop(!props.state.alwaysOnTop)
}

function setTheme(theme: 'dark' | 'light'): void {
  void api.setTheme(theme)
}

function toggleSettings(): void {
  settingsOpen.value = !settingsOpen.value
}

function openLocalFile(): void {
  void api.openLocalFile()
}

function openFanqie(): void {
  void api.openFanqie()
}
</script>

<template>
  <div class="toolbar">
    <button class="icon" title="后退" :disabled="!state.canGoBack" @click="api.back()">
      ←
    </button>
    <button class="icon" title="前进" :disabled="!state.canGoForward" @click="api.forward()">
      →
    </button>
    <button class="icon" title="刷新" @click="api.reload()">⟳</button>
    <input
      v-model="address"
      class="address"
      placeholder="输入网址或搜索内容，回车打开"
      spellcheck="false"
      :disabled="activeTab?.kind === 'reader'"
      @focus="focused = true"
      @blur="onBlur"
      @keydown.enter="submit"
    />
    <button class="icon" title="番茄小说" aria-label="番茄小说" @click="openFanqie">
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
        <circle cx="12" cy="14" r="8" />
        <path d="M12 6c-2.2 0-3.4-1.2-3.4-3.2 1.7 0 2.7.8 3.4 2.2.7-1.4 1.7-2.2 3.4-2.2 0 2-1.2 3.2-3.4 3.2z" />
      </svg>
    </button>
    <button class="icon" title="打开本地小说" aria-label="打开本地小说" @click="openLocalFile">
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
        <path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z" />
        <path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z" />
      </svg>
    </button>
    <button
      class="icon"
      :class="{ on: settingsOpen }"
      title="设置"
      aria-label="设置"
      @click="toggleSettings"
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
    <div v-if="settingsOpen" class="settings-panel">
      <div class="settings-head">
        <span>设置</span>
        <div class="theme-switch">
          <button :class="{ on: state.theme === 'light' }" @click="setTheme('light')">浅色</button>
          <button :class="{ on: state.theme === 'dark' }" @click="setTheme('dark')">深色</button>
        </div>
        <button
          class="icon"
          title="关闭设置"
          aria-label="关闭设置"
          @click="settingsOpen = false"
        >
          ×
        </button>
      </div>
      <label class="settings-row">
        <span>透明度</span>
        <input
          type="range"
          min="5"
          max="100"
          step="5"
          :value="opacityPercent"
          @input="onOpacityInput"
        />
        <span class="value">{{ opacityPercent }}%</span>
      </label>
    </div>
  </div>
</template>
