<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import type { ReaderData, ReaderProgress } from '@shared/types'
import { decodeTxt, splitChapters } from './txt'

interface DisplayChapter {
  title: string
  text?: string
  html?: string
}

const status = ref<'loading' | 'error' | 'ready'>('loading')
const errorText = ref('')
const bookPath = ref('')
const bookId = ref('')
const bookTitle = ref('')
const bookSyncTitle = ref('')
const bookKind = ref<'text' | 'epub'>('text')
const chapters = ref<DisplayChapter[]>([])
const chapterIndex = ref(0)
const turn = ref<'next' | 'prev' | null>(null)
const fontSize = ref(18)
const lineHeight = ref(1.8)
const immersive = ref(false)
const scrollRatio = ref(0)
const contentEl = ref<HTMLElement | null>(null)

let saveTimer: number | null = null
let restoring = false
let ignoreScrollSaveUntil = 0
let pendingRemoteProgress: { bookId: string; progress: ReaderProgress } | null = null

const currentChapter = computed(() => chapters.value[chapterIndex.value] ?? null)
const progressPercent = computed(() => {
  if (chapters.value.length === 0) return 0
  const value = ((chapterIndex.value + scrollRatio.value) / chapters.value.length) * 100
  return Math.min(100, Math.round(value))
})

function progressPayload(): ReaderProgress {
  return {
    chapter: chapterIndex.value,
    ratio: scrollRatio.value,
    chapterTitle: currentChapter.value?.title ?? '',
    totalChapters: chapters.value.length,
    title: bookSyncTitle.value
  }
}

function scheduleSave(): void {
  if (restoring || !bookId.value) return
  if (Date.now() < ignoreScrollSaveUntil) return
  if (saveTimer) window.clearTimeout(saveTimer)
  saveTimer = window.setTimeout(() => {
    saveTimer = null
    void window.readerApi.saveProgress(bookId.value, progressPayload())
  }, 500)
}

function onScroll(): void {
  const el = contentEl.value
  if (!el) return
  const max = el.scrollHeight - el.clientHeight
  scrollRatio.value = max > 0 ? Math.min(1, Math.max(0, el.scrollTop / max)) : 0
  scheduleSave()
}

function alignProgress(progress: ReaderProgress | null): ReaderProgress | null {
  if (!progress) return progress
  const title = progress.chapterTitle?.trim()
  if (!title) return progress
  const last = Math.max(0, chapters.value.length - 1)
  const current = Math.min(Math.max(0, progress.chapter), last)
  if ((chapters.value[current]?.title ?? '').trim() === title) return progress
  const matched = chapters.value.findIndex((chapter) => (chapter.title ?? '').trim() === title)
  return matched >= 0 ? { ...progress, chapter: matched } : progress
}

async function applyProgress(progress: ReaderProgress | null): Promise<void> {
  restoring = true
  if (saveTimer) {
    window.clearTimeout(saveTimer)
    saveTimer = null
  }
  const target = alignProgress(progress)
  const last = Math.max(0, chapters.value.length - 1)
  chapterIndex.value = Math.min(Math.max(0, target?.chapter ?? 0), last)
  await nextTick()
  const el = contentEl.value
  if (el) {
    const max = el.scrollHeight - el.clientHeight
    const ratio = Math.min(1, Math.max(0, target?.ratio ?? 0))
    el.scrollTop = Math.max(0, Math.round(ratio * max))
    scrollRatio.value = max > 0 ? el.scrollTop / max : 0
  }
  ignoreScrollSaveUntil = Date.now() + 200
  restoring = false
}

function applyRemoteProgress(incomingBookId: string, progress: ReaderProgress): void {
  if (!bookId.value || incomingBookId !== bookId.value) return
  if (status.value !== 'ready') {
    pendingRemoteProgress = { bookId: incomingBookId, progress }
    return
  }
  void applyProgress(progress)
}

function goChapter(index: number): void {
  if (chapters.value.length === 0) return
  const next = Math.min(Math.max(0, index), chapters.value.length - 1)
  if (next === chapterIndex.value) return
  turn.value = next > chapterIndex.value ? 'next' : 'prev'
  chapterIndex.value = next
  scrollRatio.value = 0
  void nextTick(() => {
    if (contentEl.value) contentEl.value.scrollTop = 0
  })
  scheduleSave()
}

function onChapterSelect(event: Event): void {
  goChapter(Number((event.target as HTMLSelectElement).value))
}

function adjustFont(delta: number): void {
  const next = Math.min(32, Math.max(12, fontSize.value + delta))
  if (next === fontSize.value) return
  fontSize.value = next
  void window.readerApi.setTypography(fontSize.value, lineHeight.value)
}

function setImmersive(value: boolean): void {
  if (immersive.value === value) return
  immersive.value = value
  void window.readerApi.setImmersive(value)
}

function exitImmersive(): void {
  setImmersive(false)
}

function onLineHeightChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!Number.isFinite(value)) return
  lineHeight.value = value
  void window.readerApi.setTypography(fontSize.value, lineHeight.value)
}

function onKeydown(event: KeyboardEvent): void {
  if (event.altKey || event.ctrlKey || event.metaKey) return
  if (event.key === 'Escape') {
    if (immersive.value) {
      event.preventDefault()
      setImmersive(false)
    }
    return
  }
  if (event.key === 'ArrowLeft' || event.key === 'PageUp') {
    event.preventDefault()
    goChapter(chapterIndex.value - 1)
  } else if (event.key === 'ArrowRight' || event.key === 'PageDown') {
    event.preventDefault()
    goChapter(chapterIndex.value + 1)
  }
}

async function applyData(data: ReaderData | null): Promise<void> {
  if (!data) {
    status.value = 'error'
    errorText.value = '没有可读取的文件'
    return
  }
  bookPath.value = data.path
  bookId.value = data.bookId
  bookTitle.value = data.author ? `${data.title} · ${data.author}` : data.title
  bookSyncTitle.value = data.title
  bookKind.value = data.kind
  document.title = data.title
  if (data.pending) {
    status.value = 'loading'
    return
  }
  if (data.kind === 'epub') {
    chapters.value = (data.chapters ?? []).map((chapter) => ({
      title: chapter.title,
      html: chapter.html
    }))
  } else {
    chapters.value = splitChapters(decodeTxt(data.bytes ?? new Uint8Array())).map((chapter) => ({
      title: chapter.title,
      text: chapter.content
    }))
  }
  if (chapters.value.length === 0) throw new Error('没有找到可读章节')
  const state = await window.readerApi.getState(data.bookId, data.path)
  fontSize.value = state.fontSize
  lineHeight.value = state.lineHeight
  const remote = pendingRemoteProgress
  pendingRemoteProgress = null
  status.value = 'ready'
  await applyProgress(
    remote && remote.bookId === data.bookId ? remote.progress : state.progress
  )
}

async function load(): Promise<void> {
  try {
    await applyData(await window.readerApi.getData())
  } catch (error) {
    status.value = 'error'
    errorText.value = error instanceof Error ? error.message : String(error)
  }
}

let unsubscribeData: (() => void) | null = null
let unsubscribeImmersive: (() => void) | null = null
let unsubscribeProgress: (() => void) | null = null

onMounted(async () => {
  window.addEventListener('keydown', onKeydown)
  unsubscribeData = window.readerApi.onDataChanged(() => {
    void load()
  })
  unsubscribeImmersive = window.readerApi.onImmersiveChanged((value) => {
    immersive.value = value
  })
  unsubscribeProgress = window.readerApi.onProgressChanged((incomingBookId, progress) => {
    applyRemoteProgress(incomingBookId, progress)
  })
  await load()
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  unsubscribeData?.()
  unsubscribeImmersive?.()
  unsubscribeProgress?.()
  if (saveTimer) window.clearTimeout(saveTimer)
  if (bookId.value) {
    void window.readerApi.saveProgress(bookId.value, progressPayload())
  }
})
</script>

<template>
  <div class="reader" :class="{ immersive }">
    <header class="bar">
      <div class="book" :title="bookPath">{{ bookTitle || '本地小说' }}</div>
      <div class="controls">
        <button
          class="nav"
          data-nav="prev"
          :disabled="chapterIndex <= 0"
          @click="goChapter(chapterIndex - 1)"
        >
          上一章
        </button>
        <select class="chapter-select" :value="chapterIndex" @change="onChapterSelect">
          <option v-for="(chapter, index) in chapters" :key="index" :value="index">
            {{ chapter.title }}
          </option>
        </select>
        <button
          class="nav"
          data-nav="next"
          :disabled="chapterIndex >= chapters.length - 1"
          @click="goChapter(chapterIndex + 1)"
        >
          下一章
        </button>
        <span class="percent">{{ progressPercent }}%</span>
        <span class="divider"></span>
        <button class="font" title="减小字号" @click="adjustFont(-1)">A−</button>
        <button class="font" title="增大字号" @click="adjustFont(1)">A+</button>
        <select class="line" :value="lineHeight" title="行距" @change="onLineHeightChange">
          <option :value="1.4">行距 1.4</option>
          <option :value="1.6">行距 1.6</option>
          <option :value="1.8">行距 1.8</option>
          <option :value="2">行距 2.0</option>
        </select>
      </div>
    </header>

    <main v-if="status === 'ready'" ref="contentEl" class="content" @scroll.passive="onScroll">
      <article
        :key="chapterIndex"
        class="paper"
        :class="turn ? `turn-${turn}` : undefined"
        :style="{ fontSize: `${fontSize}px`, lineHeight }"
      >
        <h1>{{ currentChapter?.title }}</h1>
        <div
          v-if="bookKind === 'epub' && currentChapter?.html"
          class="text epub"
          v-html="currentChapter.html"
        ></div>
        <div v-else class="text">{{ currentChapter?.text }}</div>
      </article>
    </main>
    <div v-else class="state">
      <p v-if="status === 'loading'">正在打开…</p>
      <p v-else class="error">{{ errorText }}</p>
    </div>
    <button
      v-if="immersive"
      class="immersive-exit"
      title="退出沉浸阅读（Esc）"
      aria-label="退出沉浸阅读"
      @click="exitImmersive"
    >
      <svg
        viewBox="0 0 24 24"
        width="14"
        height="14"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <path d="M8 3v3a2 2 0 0 1-2 2H3" />
        <path d="M21 8h-3a2 2 0 0 1-2-2V3" />
        <path d="M3 16h3a2 2 0 0 1 2 2v3" />
        <path d="M16 21v-3a2 2 0 0 1 2-2h3" />
      </svg>
    </button>
  </div>
</template>

<style scoped>
.reader {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.reader.immersive .bar {
  padding-top: 8px;
}

.bar {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 40px;
  padding: 0 10px;
  background: var(--reader-bar);
  border-bottom: 1px solid var(--reader-border-soft);
  flex: 0 0 auto;
  overflow: hidden;
  transition: padding-top 200ms cubic-bezier(0.22, 1, 0.36, 1);
}

.book {
  flex: 1 1 auto;
  min-width: 0;
  max-width: 40%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--reader-text);
  font-size: 12px;
}

.controls {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1 1 auto;
  min-width: 0;
}

button,
select {
  font: inherit;
}

.nav,
.font,
.chapter-select,
.line {
  height: 26px;
  border-radius: 6px;
  border: 1px solid var(--reader-border);
  background: var(--reader-field);
  color: var(--reader-text);
  font-size: 12px;
  outline: none;
}

.nav,
.font {
  padding: 0 8px;
  cursor: pointer;
  white-space: nowrap;
  flex: 0 0 auto;
}

.nav:disabled {
  opacity: 0.4;
  cursor: default;
}

.chapter-select {
  flex: 1 1 auto;
  min-width: 56px;
  max-width: 320px;
}

.line {
  padding: 0 4px;
  flex: 0 0 auto;
}

.percent {
  color: var(--reader-muted);
  font-size: 11px;
  min-width: 32px;
  text-align: right;
  flex: 0 0 auto;
}

.divider {
  width: 1px;
  height: 18px;
  background: var(--reader-border);
  flex: 0 0 auto;
}

@media (max-width: 560px) {
  .book {
    display: none;
  }

  .bar {
    gap: 6px;
    padding: 0 8px;
  }
}

@media (max-width: 520px) {
  .percent,
  .divider {
    display: none;
  }
}

@media (max-width: 460px) {
  .nav {
    width: 30px;
    padding: 0;
    font-size: 0;
  }

  .nav[data-nav='prev']::before {
    content: '‹';
    font-size: 16px;
  }

  .nav[data-nav='next']::before {
    content: '›';
    font-size: 16px;
  }
}

.content {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 0 16px 60px;
}

.paper {
  max-width: 860px;
  margin: 0 auto;
  padding: 24px 16px 40px;
  color: var(--reader-content);
}

.paper.turn-next {
  animation: page-turn-next 0.22s ease-out;
}

.paper.turn-prev {
  animation: page-turn-prev 0.22s ease-out;
}

@keyframes page-turn-next {
  from {
    opacity: 0;
    transform: translateX(28px);
  }
  to {
    opacity: 1;
    transform: translateX(0);
  }
}

@keyframes page-turn-prev {
  from {
    opacity: 0;
    transform: translateX(-28px);
  }
  to {
    opacity: 1;
    transform: translateX(0);
  }
}

@media (prefers-reduced-motion: reduce) {
  .bar {
    transition: none;
  }

  .paper.turn-next,
  .paper.turn-prev,
  .immersive-exit {
    animation: none;
  }
}

.paper h1 {
  font-size: 1.25em;
  margin: 0 0 1em;
  font-weight: 600;
}

.text {
  white-space: pre-wrap;
  word-break: break-word;
}

.text.epub {
  white-space: normal;
}

.text.epub :deep(p),
.text.epub :deep(div) {
  margin: 0 0 0.9em;
}

.text.epub :deep(h1),
.text.epub :deep(h2),
.text.epub :deep(h3),
.text.epub :deep(h4) {
  margin: 1.2em 0 0.6em;
  font-weight: 600;
  line-height: 1.4;
}

.text.epub :deep(blockquote) {
  margin: 1em 0;
  padding-left: 0.9em;
  border-left: 2px solid var(--reader-border);
  color: var(--reader-muted);
}

.text.epub :deep(ul),
.text.epub :deep(ol) {
  margin: 0.6em 0;
  padding-left: 1.6em;
}

.text.epub :deep(li) {
  margin: 0.25em 0;
}

.text.epub :deep(hr) {
  border: 0;
  border-top: 1px solid var(--reader-border);
  margin: 1.5em 0;
}

.state {
  flex: 1;
  display: grid;
  place-items: center;
  color: var(--reader-muted);
  font-size: 13px;
  padding: 20px;
}

.error {
  color: var(--reader-error);
}

.immersive-exit {
  position: fixed;
  left: 3px;
  bottom: 16px;
  z-index: 5;
  width: 26px;
  height: 26px;
  padding: 0;
  display: grid;
  place-items: center;
  border-radius: 6px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--reader-muted);
  cursor: pointer;
  opacity: 0.75;
  animation: immersive-exit-in 180ms ease both;
  transition:
    color 150ms ease,
    border-color 150ms ease,
    background-color 150ms ease,
    opacity 150ms ease;
}

.immersive-exit:hover {
  color: var(--reader-accent);
  border-color: var(--reader-border);
  background: var(--reader-field);
  opacity: 1;
}

.immersive-exit svg {
  display: block;
}

@keyframes immersive-exit-in {
  from {
    opacity: 0;
    transform: translateY(4px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.content::-webkit-scrollbar {
  width: 8px;
}

.content::-webkit-scrollbar-thumb {
  background: var(--reader-scroll);
  border-radius: 4px;
}
</style>
