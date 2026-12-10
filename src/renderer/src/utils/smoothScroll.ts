interface SmoothState {
  target: number
  raf: number
  last: number
}

const states = new WeakMap<HTMLElement, SmoothState>()

function maxScroll(el: HTMLElement): number {
  return Math.max(0, el.scrollWidth - el.clientWidth)
}

/** 滚轮驱动的横向滚动：把增量累加到目标位置，用 rAF 缓动过去。 */
export function smoothScrollBy(el: HTMLElement, delta: number): void {
  let state = states.get(el)
  if (!state) {
    state = { target: el.scrollLeft, raf: 0, last: 0 }
    states.set(el, state)
  }
  state.target = Math.min(maxScroll(el), Math.max(0, state.target + delta))
  if (state.raf) return

  state.last = performance.now()
  const step = (now: number): void => {
    const current = states.get(el)
    if (!current) return
    const max = maxScroll(el)
    if (current.target > max) current.target = max

    const dt = Math.min(64, now - current.last)
    current.last = now
    const distance = current.target - el.scrollLeft
    if (Math.abs(distance) <= 2) {
      el.scrollLeft = current.target
      current.raf = 0
      return
    }
    const factor = 1 - Math.exp(-dt / 90)
    const maxStep = (4000 * dt) / 1000
    const stepPx = Math.min(
      Math.abs(distance),
      Math.max(Math.abs(distance * factor), 1),
      maxStep
    )
    el.scrollLeft += Math.sign(distance) * stepPx
    current.raf = requestAnimationFrame(step)
  }
  state.raf = requestAnimationFrame(step)
}

export function cancelSmoothScroll(el: HTMLElement): void {
  const state = states.get(el)
  if (!state) return
  if (state.raf) cancelAnimationFrame(state.raf)
  state.raf = 0
  state.target = el.scrollLeft
}
