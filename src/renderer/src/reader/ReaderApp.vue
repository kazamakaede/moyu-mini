<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import type { ReaderProgress } from '@shared/types'
import { decodeTxt, splitChapters } from './txt'

interface DisplayChapter {
  title: string
  text?: string
  html?: string
}

const status = ref<'loading' | 'error' | 'ready'>('loading')
const errorText = ref('')
const bookPath = ref('')
const bookTitle = ref('')
const bookKind = ref<'text' | 'epub'>('text')
const chapters = ref<DisplayChapter[]>([])
const chapterIndex = ref(0)
const fontSize = ref(18)
const lineHeight = ref(1.8)
const scrollRatio = ref(0)
const contentEl = ref<HTMLElement | null>(null)

let saveTimer: number | null = null
let restoring = false

const currentChapter = computed(() => chapters.value[chapterIndex.value] ?? null)
const progressPercent = computed(() => {
  if (chapters.value.length === 0) return 0
  const value = ((chapterIndex.value + scrollRatio.value) / chapters.value.length) * 100
  return Math.min(100, Math.round(value))
})

function scheduleSave(): void {
  if (restoring || !bookPath.value) return
  if (saveTimer) window.clearTimeout(saveTimer)
  saveTimer = window.setTimeout(() => {
    saveTimer = null
    void window.readerApi.saveProgress(bookPath.value, {
      chapter: chapterIndex.value,
      ratio: scrollRatio.value
    })
  }, 500)
}

function onScroll(): void {
  const el = contentEl.value
  if (!el) return
  const max = el.scrollHeight - el.clientHeight
  scrollRatio.value = max > 0 ? Math.min(1, Math.max(0, el.scrollTop / max)) : 0
  scheduleSave()
}

async function applyProgress(progress: ReaderProgress | null): Promise<void> {
  restoring = true
  const last = Math.max(0, chapters.value.length - 1)
  chapterIndex.value = Math.min(Math.max(0, progress?.chapter ?? 0), last)
  await nextTick()
  const el = contentEl.value
  if (el) {
    const max = el.scrollHeight - el.clientHeight
    const ratio = Math.min(1, Math.max(0, progress?.ratio ?? 0))
    el.scrollTop = Math.max(0, Math.round(ratio * max))
    scrollRatio.value = max > 0 ? el.scrollTop / max : 0
  }
  restoring = false
}

function goChapter(index: number): void {
  if (chapters.value.length === 0) return
  const next = Math.min(Math.max(0, index), chapters.value.length - 1)
  if (next === chapterIndex.value) return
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

function onLineHeightChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!Number.isFinite(value)) return
  lineHeight.value = value
  void window.readerApi.setTypography(fontSize.value, lineHeight.value)
}

function onKeydown(event: KeyboardEvent): void {
  if (event.altKey || event.ctrlKey || event.metaKey) return
  if (event.key === 'ArrowLeft' || event.key === 'PageUp') {
    event.preventDefault()
    goChapter(chapterIndex.value - 1)
  } else if (event.key === 'ArrowRight' || event.key === 'PageDown') {
    event.preventDefault()
    goChapter(chapterIndex.value + 1)
  }
}

onMounted(async () => {
  window.addEventListener('keydown', onKeydown)
  try {
    const data = await window.readerApi.getData()
    if (!data) {
      status.value = 'error'
      errorText.value = '没有可读取的文件'
      return
    }
    bookPath.value = data.path
    bookTitle.value = data.author ? `${data.title} · ${data.author}` : data.title
    bookKind.value = data.kind
    document.title = data.title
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
    const state = await window.readerApi.getState(data.path)
    fontSize.value = state.fontSize
    lineHeight.value = state.lineHeight
    status.value = 'ready'
    await applyProgress(state.progress)
  } catch (error) {
    status.value = 'error'
    errorText.value = error instanceof Error ? error.message : String(error)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  if (saveTimer) window.clearTimeout(saveTimer)
  if (bookPath.value) {
    void window.readerApi.saveProgress(bookPath.value, {
      chapter: chapterIndex.value,
      ratio: scrollRatio.value
    })
  }
})
</script>

<template>
  <div class="reader">
    <header class="bar">
      <div class="book" :title="bookPath">{{ bookTitle || '本地小说' }}</div>
      <div class="controls">
        <button class="nav" :disabled="chapterIndex <= 0" @click="goChapter(chapterIndex - 1)">
          上一章
        </button>
        <select class="chapter-select" :value="chapterIndex" @change="onChapterSelect">
          <option v-for="(chapter, index) in chapters" :key="index" :value="index">
            {{ chapter.title }}
          </option>
        </select>
        <button
          class="nav"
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
      <article class="paper" :style="{ fontSize: `${fontSize}px`, lineHeight }">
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
  </div>
</template>

<style scoped>
.reader {
  display: flex;
  flex-direction: column;
  height: 100%;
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
}

.book {
  flex: 0 1 auto;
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
  justify-content: flex-end;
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
  min-width: 60px;
  max-width: 200px;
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

.content {
  flex: 1;
  overflow-y: auto;
  padding: 0 16px 60px;
}

.paper {
  max-width: 860px;
  margin: 0 auto;
  padding: 24px 16px 40px;
  color: var(--reader-content);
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

.content::-webkit-scrollbar {
  width: 8px;
}

.content::-webkit-scrollbar-thumb {
  background: var(--reader-scroll);
  border-radius: 4px;
}
</style>
