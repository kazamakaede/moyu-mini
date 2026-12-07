import type { AudioOutput } from './types'

const LABEL_PREFIX = /^\s*(?:Default|Communications|默认|通信)\s*[-–—]\s*/i
const HEADPHONE_PATTERN = /headphone|headset|earphone|earbud|\bbuds?\b|耳机|耳麦|头戴/i

export function normalizeAudioLabel(label: string): string {
  return label.replace(LABEL_PREFIX, '').trim()
}

export function isHeadphoneLabel(label: string): boolean {
  return HEADPHONE_PATTERN.test(normalizeAudioLabel(label))
}

export function sanitizeAudioOutputs(value: unknown): AudioOutput[] {
  if (!Array.isArray(value)) return []
  const seen = new Set<string>()
  const outputs: AudioOutput[] = []
  for (const item of value.slice(0, 20)) {
    if (!item || typeof item !== 'object') continue
    const raw = item as { id?: unknown; label?: unknown }
    const id = typeof raw.id === 'string' ? raw.id.trim().slice(0, 200) : ''
    const label =
      typeof raw.label === 'string' ? normalizeAudioLabel(raw.label).slice(0, 200) : ''
    if (!id || !label || id === 'default' || id === 'communications' || seen.has(id)) continue
    seen.add(id)
    outputs.push({ id, label })
  }
  outputs.sort(
    (a, b) => a.label.localeCompare(b.label, 'zh-CN') || a.id.localeCompare(b.id)
  )
  return outputs
}
