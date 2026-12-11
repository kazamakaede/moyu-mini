<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import iconUrl from '../assets/icon.png'

type Scene = 'welcome' | 'stealth' | 'tabs' | 'reader' | 'tray'

interface Step {
  eyebrow: string
  title: string
  body: string
  tip: string
  scene: Scene
}

const steps: Step[] = [
  {
    eyebrow: '欢迎',
    title: '这是 MOYU-MINI',
    body: '一个贴在桌面角落的透明小窗浏览器。网页、B 站、番茄小说和本地小说都能放进来，工作时顺手看一眼。',
    tip: '这份说明只在首次启动出现，之后可以在 设置 → 使用说明 重新打开。',
    scene: 'welcome'
  },
  {
    eyebrow: '隐身',
    title: '鼠标移开，窗口就消失',
    body: '在 设置 → 外观 打开「隐身」后，鼠标移出窗口 100ms，整窗透明度归零并让鼠标穿透；移回原来的位置，它立刻恢复。隐身时网页媒体会自动暂停。',
    tip: '隐身默认关闭，避免第一次使用就找不到窗口；想用时在设置里打开。',
    scene: 'stealth'
  },
  {
    eyebrow: '标签与导航',
    title: '顶部是标签和地址栏',
    body: '每个标签是独立的浏览会话；网页里弹出的新窗口会变成应用内标签。地址栏可以直接输入网址或搜索词，后退 / 前进 / 刷新都在左边。',
    tip: '工具栏右侧有番茄小说、B 站等快捷入口。',
    scene: 'tabs'
  },
  {
    eyebrow: '阅读',
    title: '本地书和番茄离线',
    body: '支持 TXT / MD / LOG / EPUB，自动分章并记住阅读进度，字号和行距可调。番茄书籍页可以一键下载 TXT 或 EPUB，离线用内置阅读器读。',
    tip: '番茄下载需要先在 设置 → 番茄下载 选择 TomatoNovelDownloader.exe。',
    scene: 'reader'
  },
  {
    eyebrow: '托盘与设置',
    title: '关闭只是回到托盘',
    body: '点 × 或 Alt+F4 只是隐藏到托盘，程序仍在后台；双击托盘图标就能叫回来。任务栏不会显示图标，右键托盘菜单可以真正退出。透明度、置顶、隐身、主题和耳机静音都在设置里。',
    tip: '没有耳机时默认静音，避免小窗突然外放。',
    scene: 'tray'
  }
]

const current = ref(0)
const finished = ref(false)
const panel = ref<HTMLElement | null>(null)
const step = computed(() => steps[current.value])
const isLast = computed(() => current.value === steps.length - 1)

watch(
  current,
  () => {
    panel.value?.scrollTo({ top: 0 })
  },
  { flush: 'post' }
)

function goTo(index: number): void {
  current.value = Math.min(steps.length - 1, Math.max(0, index))
}

function next(): void {
  if (isLast.value) finish()
  else current.value += 1
}

function prev(): void {
  if (current.value > 0) current.value -= 1
}

function skip(): void {
  finish()
}

function finish(): void {
  if (finished.value) return
  finished.value = true
  window.tutorialApi.finish()
}

function onKey(event: KeyboardEvent): void {
  if (event.key === 'ArrowRight') {
    event.preventDefault()
    next()
  } else if (event.key === 'ArrowLeft') {
    event.preventDefault()
    prev()
  } else if (event.key === 'Escape') {
    event.preventDefault()
    skip()
  }
}

onMounted(() => window.addEventListener('keydown', onKey))
onBeforeUnmount(() => window.removeEventListener('keydown', onKey))
</script>

<template>
  <div class="tutorial">
    <aside class="rail">
      <div class="brand">
        <img :src="iconUrl" alt="" />
        <div>
          <strong>MOYU-MINI</strong>
          <span>使用说明</span>
        </div>
      </div>
      <nav class="rail-nav" aria-label="教程步骤">
        <button
          v-for="(item, index) in steps"
          :key="item.scene"
          class="rail-step"
          :class="{ active: index === current, done: index < current }"
          type="button"
          @click="goTo(index)"
        >
          <span class="rail-num">{{ index + 1 }}</span>
          <span>{{ item.eyebrow }}</span>
        </button>
      </nav>
      <p class="rail-note">首次启动使用说明<br />之后可在设置里重看</p>
    </aside>

    <main ref="panel" class="panel">
      <header class="panel-head">
        <span class="step-count">第 {{ current + 1 }} / {{ steps.length }} 步</span>
        <button class="skip" type="button" :disabled="finished" @click="skip">跳过</button>
      </header>

      <div class="step" :key="step.scene">
        <div class="scene" :class="`scene-${step.scene}`" aria-hidden="true">
          <template v-if="step.scene === 'welcome'">
            <img class="scene-icon" :src="iconUrl" alt="" />
            <div class="mock-window welcome-window">
              <div class="mock-tabs"><i class="mock-dot"></i><span>阅读器</span><span>番茄小说</span></div>
              <div class="mock-address">fanqienovel.com</div>
              <div class="mock-lines"><i></i><i></i><i></i><i class="short"></i></div>
            </div>
          </template>

          <template v-else-if="step.scene === 'stealth'">
            <div class="mock-window stealth-window">
              <div class="mock-tabs"><i class="mock-dot"></i><span>阅读器</span></div>
              <div class="mock-lines"><i></i><i></i><i class="short"></i></div>
            </div>
            <span class="stealth-label">100ms</span>
            <svg class="cursor" viewBox="0 0 24 24"><path d="M5 3l14 8-6 1.5L10 19z" /></svg>
            <span class="stealth-note">透明 + 鼠标穿透</span>
          </template>

          <template v-else-if="step.scene === 'tabs'">
            <div class="mock-window tabs-window">
              <div class="mock-tabbar">
                <span class="mock-tab active"><i></i>阅读器</span>
                <span class="mock-tab">番茄小说</span>
                <span class="mock-tab">起始页</span>
                <span class="mock-plus">+</span>
              </div>
              <div class="mock-toolbar">
                <span class="mock-nav">←</span><span class="mock-nav">→</span><span class="mock-nav">⟳</span>
                <span class="mock-address">fanqienovel.com</span>
              </div>
              <div class="mock-lines"><i></i><i></i><i class="short"></i></div>
            </div>
          </template>

          <template v-else-if="step.scene === 'reader'">
            <div class="mock-book">
              <span class="book-kicker">第 12 章</span>
              <strong>雨夜</strong>
              <i></i><i></i><i></i><i class="short"></i>
            </div>
            <div class="format-row">
              <span>TXT</span><span>MD</span><span>EPUB</span><span class="format-accent">番茄离线</span>
            </div>
          </template>

          <template v-else-if="step.scene === 'tray'">
            <div class="mock-window tray-window">
              <div class="mock-lines"><i></i><i></i><i class="short"></i></div>
            </div>
            <div class="tray-bar">
              <span class="tray-app"><img :src="iconUrl" alt="" /> MOYU-MINI</span>
              <span class="tray-hint">双击恢复 · 右键退出</span>
            </div>
            <span class="tray-chip">设置：透明度 / 置顶 / 隐身 / 主题</span>
          </template>
        </div>

        <section class="copy">
          <p class="eyebrow">{{ step.eyebrow }}</p>
          <h1>{{ step.title }}</h1>
          <p class="body">{{ step.body }}</p>
          <p class="tip">{{ step.tip }}</p>
        </section>
      </div>

      <footer class="actions">
        <button
          class="btn ghost"
          type="button"
          :disabled="current === 0 || finished"
          @click="prev"
        >
          上一步
        </button>
        <div class="dots" aria-label="步骤">
          <button
            v-for="(item, index) in steps"
            :key="item.scene"
            class="dot"
            :class="{ on: index === current }"
            type="button"
            :aria-label="`第 ${index + 1} 步`"
            @click="goTo(index)"
          ></button>
        </div>
        <button class="btn primary" type="button" :disabled="finished" @click="next">
          {{ isLast ? '开始使用' : '下一步' }}
        </button>
      </footer>
    </main>
  </div>
</template>
