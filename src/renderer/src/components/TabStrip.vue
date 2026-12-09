<script setup lang="ts">
import { nextTick, watch } from 'vue'
import type { TabInfo } from '@shared/types'

const props = defineProps<{ tabs: TabInfo[]; activeId: number | null }>()

watch(
  () => props.activeId,
  async () => {
    await nextTick()
    document.querySelector('.tab.active')?.scrollIntoView({ block: 'nearest', inline: 'nearest' })
  }
)

function activate(id: number): void {
  void window.api.activateTab(id)
}

function onTabsWheel(event: Event): void {
  const e = event as WheelEvent
  const el = e.currentTarget as HTMLElement | null
  if (!el) return
  const delta = Math.abs(e.deltaX) > Math.abs(e.deltaY) ? e.deltaX : e.deltaY
  if (delta === 0 || el.scrollWidth <= el.clientWidth) return
  e.preventDefault()
  el.scrollLeft += delta
}

function closeTab(id: number): void {
  void window.api.closeTab(id)
}

function newTab(): void {
  void window.api.newTab()
}

function closeWindow(): void {
  void window.api.closeWindow()
}
</script>

<template>
  <div class="tabstrip">
    <div class="drag-layer"></div>
    <div class="tabs" @wheel="onTabsWheel">
      <button
        v-for="tab in tabs"
        :key="tab.id"
        class="tab"
        :class="{ active: tab.id === activeId }"
        :title="tab.url || tab.title"
        @click="activate(tab.id)"
      >
        <span v-if="tab.loading" class="dot"></span>
        <span class="title">{{ tab.title }}</span>
        <span class="close" @click.stop="closeTab(tab.id)">×</span>
      </button>
    </div>
    <button class="tab-new" title="新标签页" @click="newTab">＋</button>
    <div class="spacer"></div>
    <button class="icon" title="关闭" aria-label="关闭" @click="closeWindow">×</button>
  </div>
</template>
