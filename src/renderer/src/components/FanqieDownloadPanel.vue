<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { AppState, FanqieFormat } from '@shared/types'

const props = defineProps<{ state: AppState }>()
const api = window.api
const dismissed = ref(false)

const download = computed(() => props.state.fanqieDownload)
const busy = computed(
  () => download.value.phase === 'downloading' || download.value.phase === 'parsing'
)
const visible = computed(() => !dismissed.value && download.value.phase !== 'idle')

watch(
  () => download.value.phase,
  (phase) => {
    if (phase === 'resolving' || phase === 'ready') dismissed.value = false
  }
)

function start(format: FanqieFormat): void {
  void api.fanqieStart(format)
}

function cancel(): void {
  void api.fanqieCancel()
}

function retry(): void {
  void api.fanqieResolve()
}

function openSettings(): void {
  // 主进程的 openSettings 是开关；这里只负责打开，避免把已打开的设置关掉。
  if (props.state.settingsOpen) return
  void api.openSettings()
}

function showError(): void {
  void api.fanqieShowError()
}

function close(): void {
  dismissed.value = true
  if (busy.value) void api.fanqieCancel()
}
</script>

<template>
  <div v-if="visible" class="fanqie-panel">
    <div class="info">
      <strong :title="download.title">{{ download.title || '番茄小说' }}</strong>
      <span v-if="download.author" :title="download.author">{{ download.author }}</span>
    </div>

    <template v-if="download.phase === 'resolving'">
      <span class="status">正在读取当前书籍…</span>
      <button class="link" @click="close">关闭</button>
    </template>

    <template v-else-if="download.phase === 'ready'">
      <div class="formats">
        <button @click="start('txt')">TXT</button>
        <button @click="start('epub')">EPUB</button>
        <button @click="start('both')">两种都要</button>
      </div>
      <span class="status" :title="download.message">{{ download.message }}</span>
      <button class="link" @click="close">关闭</button>
    </template>

    <template v-else-if="busy">
      <div class="bar">
        <i :style="{ width: `${download.progress}%` }"></i>
      </div>
      <span class="percent">{{ download.progress }}%</span>
      <span class="status" :title="download.message">{{ download.message }}</span>
      <button class="link" @click="cancel">取消</button>
    </template>

    <template v-else-if="download.phase === 'done'">
      <span class="status">{{ download.message }}</span>
      <button class="link" @click="close">关闭</button>
    </template>

    <template v-else-if="download.phase === 'error'">
      <span class="status error" :title="download.error">{{ download.error }}</span>
      <button class="link" @click="showError">详情</button>
      <button class="link" @click="retry">重试</button>
      <button class="link" @click="openSettings">设置</button>
      <button class="link" @click="close">关闭</button>
    </template>
  </div>
</template>

<style scoped>
.fanqie-panel {
  position: fixed;
  top: 4px;
  right: 8px;
  z-index: 60;
  max-width: min(640px, calc(100vw - 16px));
  height: 60px;
  box-sizing: border-box;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 10px;
  border-radius: 10px;
  background: var(--chrome-bg-strong);
  border: 1px solid var(--chrome-border-soft);
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.28);
  color: var(--chrome-text);
  -webkit-app-region: no-drag;
}

.info {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  max-width: 180px;
  flex: 0 1 auto;
}

.info strong,
.info span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.info strong {
  font-size: 12px;
  font-weight: 600;
}

.info span {
  color: var(--chrome-muted);
  font-size: 10px;
}

.status {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--chrome-muted);
  font-size: 11px;
}

.status.error {
  color: #e06c75;
}

.formats {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 0 0 auto;
}

.formats button,
.link {
  height: 26px;
  padding: 0 9px;
  border-radius: 6px;
  border: 1px solid var(--chrome-border);
  background: var(--chrome-field);
  color: var(--chrome-text);
  font-size: 11px;
  cursor: pointer;
  white-space: nowrap;
}

.formats button:hover,
.link:hover {
  background: var(--chrome-hover);
}

.link {
  flex: 0 0 auto;
  border-color: transparent;
  background: transparent;
  color: var(--chrome-muted);
}

.bar {
  flex: 1 1 auto;
  min-width: 60px;
  height: 6px;
  border-radius: 999px;
  background: var(--chrome-field);
  overflow: hidden;
}

.bar i {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #f08a4b, #f5b942);
  transition: width 0.3s ease;
}

.percent {
  flex: 0 0 auto;
  min-width: 32px;
  text-align: right;
  font-size: 11px;
  color: var(--chrome-muted);
}
</style>
