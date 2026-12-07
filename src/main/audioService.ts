import type { AppState, AudioOutput } from '../shared/types'
import {
  isHeadphoneLabel,
  normalizeAudioLabel,
  sanitizeAudioOutputs
} from '../shared/audio'
import { getConfig, updateConfig } from './store'
import type { TabManager } from './tabManager'

type AudioState = Pick<
  AppState,
  'audioAllowed' | 'audioMuted' | 'audioOutputLabel' | 'audioSafeDeviceLabel' | 'audioOutputs'
>

export class AudioController {
  private userMuted = true
  private allowed = false
  private defaultLabel = ''
  private outputs: AudioOutput[] = []
  private safeLabel = ''
  private appliedMuted = true

  constructor(
    private readonly tabs: TabManager,
    private readonly onChange: () => void
  ) {
    this.safeLabel = getConfig().audioSafeDeviceLabel
    this.tabs.setAudioMuted(true)
  }

  getState(): AudioState {
    return {
      audioAllowed: this.allowed,
      audioMuted: !this.allowed || this.userMuted,
      audioOutputLabel: this.defaultLabel,
      audioSafeDeviceLabel: this.safeLabel,
      audioOutputs: this.outputs
    }
  }

  report(rawLabel: unknown, rawOutputs: unknown): void {
    const before = this.snapshot()
    const label = normalizeAudioLabel(typeof rawLabel === 'string' ? rawLabel : '').slice(0, 200)
    const outputs = sanitizeAudioOutputs(rawOutputs)
    const allowed =
      label.length > 0 &&
      (this.safeLabel ? label === this.safeLabel : isHeadphoneLabel(label))
    const wasAllowed = this.allowed
    const outputChanged = label !== this.defaultLabel

    if (!allowed) {
      this.userMuted = true
    } else if (!wasAllowed || outputChanged) {
      // 每次连接到允许发声的设备都从静音开始
      this.userMuted = true
    }

    this.allowed = allowed
    this.defaultLabel = label
    this.outputs = outputs
    this.applyMuted()
    if (this.snapshot() !== before) this.onChange()
  }

  setMuted(muted: unknown): void {
    if (!this.allowed) return
    const next = muted === true
    if (next === this.userMuted) return
    this.userMuted = next
    this.applyMuted()
    this.onChange()
  }

  setSafeDevice(rawLabel: unknown): void {
    const label = normalizeAudioLabel(typeof rawLabel === 'string' ? rawLabel : '').slice(0, 200)
    if (label === this.safeLabel) return
    updateConfig({ audioSafeDeviceLabel: label })
    this.safeLabel = label
    this.allowed =
      this.defaultLabel.length > 0 &&
      (label ? this.defaultLabel === label : isHeadphoneLabel(this.defaultLabel))
    // 更换允许设备后从静音开始
    this.userMuted = true
    this.applyMuted()
    this.onChange()
  }

  private snapshot(): string {
    return JSON.stringify(this.getState())
  }

  private applyMuted(): void {
    const muted = !this.allowed || this.userMuted
    if (muted === this.appliedMuted) return
    this.appliedMuted = muted
    this.tabs.setAudioMuted(muted)
  }
}
