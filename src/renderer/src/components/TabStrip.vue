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

let dragStart: { x: number; y: number } | null = null
let dragging = false
let suppressClick = false

function activate(id: number): void {
  if (suppressClick) {
    suppressClick = false
    return
  }
  void window.api.activateTab(id)
}

function onTabMouseDown(event: Event): void {
  const e = event as MouseEvent
  if (e.button !== 0) return
  const target = e.target as HTMLElement | null
  if (target?.closest('.close')) return
  e.preventDefault()
  dragStart = { x: e.screenX, y: e.screenY }
  dragging = false
  window.addEventListener('mousemove', onDragMove)
  window.addEventListener('mouseup', onDragUp, { once: true })
}

function onDragMove(event: MouseEvent): void {
  if (!dragStart || dragging) return
  if (Math.hypot(event.screenX - dragStart.x, event.screenY - dragStart.y) < 4) return
  dragging = true
  window.api.startWindowDrag()
}

function onDragUp(): void {
  window.removeEventListener('mousemove', onDragMove)
  if (dragging) {
    window.api.endWindowDrag()
    suppressClick = true
    setTimeout(() => {
      suppressClick = false
    }, 0)
  }
  dragStart = null
  dragging = false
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

function minimize(): void {
  void window.api.minimize()
}

function closeWindow(): void {
  void window.api.closeWindow()
}
</script>

<template>
  <div class="tabstrip">
    <div class="tabs" @wheel="onTabsWheel">
      <button
        v-for="tab in tabs"
        :key="tab.id"
        class="tab"
        :class="{ active: tab.id === activeId }"
        :title="tab.url || tab.title"
        @mousedown="onTabMouseDown($event)"
        @click="activate(tab.id)"
      >
        <span v-if="tab.loading" class="dot"></span>
        <span class="title">{{ tab.title }}</span>
        <span class="close" @click.stop="closeTab(tab.id)">×</span>
      </button>
    </div>
    <button class="tab-new" title="新标签页" @click="newTab">＋</button>
    <div class="spacer"></div>
    <button class="icon" title="最小化" aria-label="最小化" @click="minimize">
      —
    </button>
    <button class="icon" title="关闭" aria-label="关闭" @click="closeWindow">×</button>
  </div>
</template>
