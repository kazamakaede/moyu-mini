<script setup lang="ts">
import type { TabInfo } from '@shared/types'

defineProps<{ tabs: TabInfo[]; activeId: number | null }>()

function activate(id: number): void {
  void window.api.activateTab(id)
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
    <div class="tabs">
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
    <button class="icon" title="最小化" aria-label="最小化" @click="minimize">
      —
    </button>
    <button class="icon" title="关闭" aria-label="关闭" @click="closeWindow">×</button>
  </div>
</template>
