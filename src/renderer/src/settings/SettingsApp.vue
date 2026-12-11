<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { AppState, FanqieFormat, SearchEngine, ThemeMode } from '@shared/types'
import { SEARCH_ENGINES, isValidSearchTemplate } from '@shared/search'

const api = window.api
const state = ref<AppState | null>(null)
let unsubscribe: (() => void) | null = null

const engine = ref<SearchEngine>('bing')
const customName = ref('')
const customUrl = ref('')
const startPage = ref('')
const searchError = ref('')
const startError = ref('')

function sync(next: AppState): void {
  state.value = next
  document.documentElement.dataset.theme = next.theme
}

onMounted(async () => {
  const initial = await api.getState()
  sync(initial)
  engine.value = initial.searchEngine
  customName.value = initial.customSearchName
  customUrl.value = initial.customSearchUrl
  startPage.value = initial.startPageUrl
  unsubscribe = api.onStateChanged(sync)
})

onBeforeUnmount(() => {
  unsubscribe?.()
})

const opacityPercent = computed(() => Math.round((state.value?.opacity ?? 1) * 100))
const audioOutputs = computed(() => state.value?.audioOutputs ?? [])
const audioSafeDevice = computed(() => state.value?.audioSafeDeviceLabel ?? '')
const audioOutputLabel = computed(() => state.value?.audioOutputLabel ?? '')
const audioAllowed = computed(() => state.value?.audioAllowed ?? false)
const audioMuted = computed(() => state.value?.audioMuted ?? true)
const audioSelectionMissing = computed(
  () =>
    !!audioSafeDevice.value &&
    !audioOutputs.value.some((output) => output.label === audioSafeDevice.value)
)
const fanqieDownloader = computed(() => state.value?.fanqieDownloaderPath ?? '')
const fanqieSaveDir = computed(() => state.value?.fanqieSaveDir ?? '')
const fanqieFormat = computed(() => state.value?.fanqieFormat ?? 'epub')
const fanqieProbing = ref(false)
const fanqieProbeState = ref<{ ok: boolean; message: string } | null>(null)

function setTheme(theme: ThemeMode): void {
  void api.setTheme(theme)
}

function onOpacityInput(event: Event): void {
  const value = Number((event.target as HTMLInputElement).value)
  void api.setOpacity(value / 100)
}

function toggleAlwaysOnTop(event: Event): void {
  const checked = (event.target as HTMLInputElement).checked
  void api.setAlwaysOnTop(checked)
}

function toggleStealth(event: Event): void {
  const checked = (event.target as HTMLInputElement).checked
  void api.setStealthEnabled(checked)
}

function toggleWindowBorder(event: Event): void {
  const checked = (event.target as HTMLInputElement).checked
  void api.setWindowBorder(checked)
}

function setAudioSafeDevice(event: Event): void {
  if (typeof api.setAudioSafeDevice !== 'function') return
  void api.setAudioSafeDevice((event.target as HTMLSelectElement).value)
}

async function pickFanqieDownloader(): Promise<void> {
  fanqieProbeState.value = null
  await api.fanqiePickDownloader()
}

async function pickFanqieSaveDir(): Promise<void> {
  fanqieProbeState.value = null
  await api.fanqiePickSaveDir()
}

function setFanqieFormat(event: Event): void {
  void api.setFanqieFormat((event.target as HTMLSelectElement).value as FanqieFormat)
}

async function probeFanqie(): Promise<void> {
  fanqieProbing.value = true
  try {
    fanqieProbeState.value = await api.fanqieProbe()
  } finally {
    fanqieProbing.value = false
  }
}

async function applySearch(): Promise<void> {
  const template = customUrl.value.trim()
  if (engine.value === 'custom' && !isValidSearchTemplate(template)) {
    searchError.value = '自定义地址必须是 http(s) 链接，并包含 %s'
    return
  }
  searchError.value = ''
  await api.setSearchEngine(engine.value, customName.value.trim(), template)
}

function onEngineChange(event: Event): void {
  engine.value = (event.target as HTMLSelectElement).value as SearchEngine
  if (engine.value !== 'custom' || isValidSearchTemplate(customUrl.value)) {
    void applySearch()
  }
}

function saveStartPage(): void {
  const value = startPage.value.trim()
  if (value) {
    try {
      const url = new URL(value)
      if (url.protocol !== 'http:' && url.protocol !== 'https:') throw new Error('protocol')
    } catch {
      startError.value = '起始页需要是 http(s) 链接，留空使用内置页'
      return
    }
  }
  startError.value = ''
  void api.setStartPage(value)
}

function useBuiltinStart(): void {
  startPage.value = ''
  startError.value = ''
  void api.setStartPage('')
}

function onRestoreChange(event: Event): void {
  const checked = (event.target as HTMLInputElement).checked
  void api.setRestoreTabsOnLaunch(checked)
}

function openTutorial(): void {
  void api.openTutorial()
}
</script>

<template>
  <div class="settings">
    <header class="head">
      <h1>设置</h1>
      <span class="muted">MOYU-MINI</span>
    </header>

    <section class="section">
      <h2>外观</h2>
      <div class="row">
        <span class="label">主题</span>
        <div class="segmented">
          <button
            :class="{ active: state?.themeMode === 'light' }"
            @click="setTheme('light')"
          >
            浅色
          </button>
          <button
            :class="{ active: state?.themeMode === 'dark' }"
            @click="setTheme('dark')"
          >
            深色
          </button>
          <button
            :class="{ active: state?.themeMode === 'system' }"
            @click="setTheme('system')"
          >
            跟随系统
          </button>
        </div>
      </div>
      <div class="row">
        <span class="label">透明度</span>
        <input
          class="range"
          type="range"
          min="5"
          max="100"
          step="5"
          :value="opacityPercent"
          @input="onOpacityInput"
        />
        <span class="value">{{ opacityPercent }}%</span>
      </div>
      <div class="row">
        <span class="label">窗口</span>
        <label class="check">
          <input
            type="checkbox"
            :checked="state?.alwaysOnTop ?? true"
            @change="toggleAlwaysOnTop"
          />
          置顶
        </label>
        <label class="check">
          <input
            type="checkbox"
            :checked="state?.stealthEnabled ?? false"
            @change="toggleStealth"
          />
          隐身
        </label>
      </div>
      <div class="row">
        <span class="label">窗口边框</span>
        <label class="check">
          <input
            type="checkbox"
            :checked="state?.windowBorderEnabled ?? false"
            @change="toggleWindowBorder"
          />
          显示窗口灰边
        </label>
      </div>
      <p class="hint">关闭后保留 Windows 原生圆角，但去掉系统绘制的灰边。</p>
    </section>

    <section class="section">
      <h2>音频</h2>
      <div class="row">
        <span class="label">允许发声</span>
        <select class="select" :value="audioSafeDevice" @change="setAudioSafeDevice">
          <option value="">自动识别耳机</option>
          <option
            v-for="output in audioOutputs"
            :key="output.id"
            :value="output.label"
          >
            {{ output.label }}
          </option>
          <option v-if="audioSelectionMissing" :value="audioSafeDevice">
            {{ audioSafeDevice }}（当前不可用）
          </option>
        </select>
      </div>
      <p class="hint">
        未连接耳机或当前默认输出不是选中设备时，小窗强制静音。若耳机被 Windows 识别成扬声器，在这里选中它；它成为默认输出后可用工具栏按钮开启声音，且每次连接默认静音。
      </p>
      <p class="hint">
        当前默认输出：{{ audioOutputLabel || '未检测到' }}；{{ audioAllowed ? (audioMuted ? '已允许，当前静音' : '声音已开启') : '已自动静音' }}
      </p>
    </section>

    <section class="section">
      <h2>番茄下载</h2>
      <div class="row">
        <span class="label">下载器</span>
        <span class="path" :title="fanqieDownloader">{{ fanqieDownloader || '未选择' }}</span>
        <button class="btn ghost" @click="pickFanqieDownloader">选择 exe</button>
      </div>
      <div class="row">
        <span class="label">保存目录</span>
        <span class="path" :title="fanqieSaveDir">{{ fanqieSaveDir || '默认（用户数据目录）' }}</span>
        <button class="btn ghost" @click="pickFanqieSaveDir">选择目录</button>
      </div>
      <div class="row">
        <span class="label">默认格式</span>
        <select class="select" :value="fanqieFormat" @change="setFanqieFormat">
          <option value="epub">EPUB</option>
          <option value="txt">TXT</option>
          <option value="both">两种都要</option>
        </select>
        <button
          class="btn"
          :disabled="!fanqieDownloader || fanqieProbing"
          @click="probeFanqie"
        >
          {{ fanqieProbing ? '检测中…' : '检测下载器' }}
        </button>
      </div>
      <p class="hint">
        在番茄书籍页点工具栏的下载按钮。下载器缓存放在应用数据目录，保存目录只放最终书籍；退出应用时下载器会自动关闭。
      </p>
      <p v-if="fanqieProbeState?.ok" class="hint">{{ fanqieProbeState.message }}</p>
      <p v-else-if="fanqieProbeState" class="error">{{ fanqieProbeState.message }}</p>
    </section>

    <section class="section">
      <h2>搜索</h2>
      <div class="row">
        <span class="label">搜索引擎</span>
        <select v-model="engine" class="select" @change="onEngineChange">
          <option v-for="item in SEARCH_ENGINES" :key="item.id" :value="item.id">
            {{ item.label }}
          </option>
        </select>
      </div>
      <template v-if="engine === 'custom'">
        <div class="row">
          <span class="label">名称</span>
          <input v-model="customName" class="input" placeholder="例如：百度" />
        </div>
        <div class="row">
          <span class="label">地址</span>
          <input
            v-model="customUrl"
            class="input"
            placeholder="https://www.baidu.com/s?wd=%s"
          />
        </div>
        <p class="hint">
          地址必须是 http(s) 链接并包含 %s，搜索时 %s 会替换为关键词；无效配置回退 Bing。
        </p>
        <p v-if="searchError" class="error">{{ searchError }}</p>
        <div class="row actions">
          <button class="btn" @click="applySearch">保存搜索设置</button>
        </div>
      </template>
    </section>

    <section class="section">
      <h2>起始页</h2>
      <div class="row">
        <span class="label">网址</span>
        <input
          v-model="startPage"
          class="input"
          placeholder="留空使用内置空白页"
        />
      </div>
      <p class="hint">新标签页会打开这个地址；留空则使用内置起始页。</p>
      <p v-if="startError" class="error">{{ startError }}</p>
      <div class="row actions">
        <button class="btn" @click="saveStartPage">保存</button>
        <button class="btn ghost" @click="useBuiltinStart">使用内置起始页</button>
      </div>
    </section>

    <section class="section">
      <h2>启动</h2>
      <label class="check block">
        <input
          type="checkbox"
          :checked="state?.restoreTabsOnLaunch ?? true"
          @change="onRestoreChange"
        />
        启动时恢复上次标签
      </label>
      <p class="hint">关闭后，启动时直接打开起始页；新标签仍会打开起始页。</p>
    </section>

    <section class="section">
      <h2>帮助</h2>
      <div class="row">
        <span class="label">使用说明</span>
        <span class="path">重新查看首次启动的使用教程</span>
        <button class="btn ghost" @click="openTutorial">打开</button>
      </div>
    </section>
  </div>
</template>
