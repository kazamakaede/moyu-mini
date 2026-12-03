export const LOGIN_FIT_SCRIPT = `
(() => {
  if (window.__moyuLoginFit || !/(^|\\.)bilibili\\.com$/.test(location.hostname)) return
  window.__moyuLoginFit = true
  const fitElement = (el) => {
    const rect = el.getBoundingClientRect()
    if (rect.width < 50 || rect.height < 50) return
    if (!el.dataset.moyuNaturalWidth) {
      el.dataset.moyuNaturalWidth = String(rect.width)
      el.dataset.moyuNaturalHeight = String(rect.height)
    }
    const width = Number(el.dataset.moyuNaturalWidth)
    const height = Number(el.dataset.moyuNaturalHeight)
    const scale = Math.min(1, (innerWidth - 16) / width, (innerHeight - 16) / height)
    el.style.setProperty('transform', 'scale(' + scale + ')', 'important')
    el.style.setProperty('transform-origin', 'center center', 'important')
  }
  const apply = () => {
    const dialog = document.querySelector('.bili-mini-mask .bili-mini-content-wp')
    if (dialog) fitElement(dialog)
    const panel = document.querySelector('.login-panel-popover')
    if (panel) {
      const popover = panel.closest('.v-popover')
      if (popover) {
        const rect = popover.getBoundingClientRect()
        if (rect.width >= 50 && rect.height >= 50) {
          if (!popover.dataset.moyuNaturalWidth) {
            popover.dataset.moyuNaturalWidth = String(rect.width)
            popover.dataset.moyuNaturalHeight = String(rect.height)
          }
          const width = Number(popover.dataset.moyuNaturalWidth)
          const height = Number(popover.dataset.moyuNaturalHeight)
          const scale = Math.min(1, (innerWidth - 16) / width, (innerHeight - 16) / height)
          popover.style.setProperty('position', 'fixed', 'important')
          popover.style.setProperty('left', '50%', 'important')
          popover.style.setProperty('top', '50%', 'important')
          popover.style.setProperty('right', 'auto', 'important')
          popover.style.setProperty('bottom', 'auto', 'important')
          popover.style.setProperty('transform', 'translate(-50%, -50%) scale(' + scale + ')', 'important')
          popover.style.setProperty('transform-origin', 'center', 'important')
          popover.style.setProperty('z-index', '2147483000', 'important')
        }
      }
    }
  }
  const start = () => {
    if (!document.body) { setTimeout(start, 200); return }
    new MutationObserver(apply).observe(document.body, { childList: true, subtree: true })
    apply()
  }
  start()
  window.addEventListener('resize', apply)
})()
`

export const FANQIE_FIT_SCRIPT = `
(() => {
  if (window.__moyuFanqieFit || !/(^|\\.)fanqienovel\\.com$/.test(location.hostname)) return
  window.__moyuFanqieFit = true
  const apply = () => {
    const body = document.body
    if (!body) return
    // 阅读页本身响应式，不缩放
    if (location.pathname.includes('/reader/')) {
      body.style.zoom = '1'
      return
    }
    body.style.zoom = '1'
    const width = innerWidth
    const scrollWidth = Math.max(document.documentElement.scrollWidth, body.scrollWidth || 0)
    if (scrollWidth > width + 8) {
      const minZoom = /bookshelf/.test(location.pathname) ? 0.05 : 0.45
      body.style.zoom = String(Math.max(minZoom, Math.min(1, width / scrollWidth)))
    }
  }
  let tries = 0
  const tick = () => {
    apply()
    tries += 1
    if (tries < 8) setTimeout(tick, 700)
  }
  const start = () => {
    if (!document.body) { setTimeout(start, 200); return }
    tick()
    window.addEventListener('resize', apply)
  }
  start()
})()
`
