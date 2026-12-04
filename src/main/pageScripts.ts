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

export const LIMESTART_FIT_SCRIPT = `
(() => {
  if (window.__moyuLimestartFit) return
  if (!/(^|\\.)limestart\\.cn$/.test(location.hostname)) return
  window.__moyuLimestartFit = true

  const COMPACT_MAX = 240
  const HIDE = '__moyu_ls_hide'
  const CLOCK = '__moyu_ls_clock'
  const SEARCH = '__moyu_ls_search'
  const COMPACT = '__moyu_ls_compact'

  const style = document.createElement('style')
  style.textContent =
    'html.' + COMPACT + ' #root > footer{display:none!important;}' +
    'html.' + COMPACT + ' .' + HIDE + '{display:none!important;}' +
    'html.' + COMPACT + ' .' + CLOCK + ',html.' + COMPACT + ' .' + SEARCH +
    '{visibility:visible!important;opacity:1!important;}'
  document.documentElement.appendChild(style)

  let timer = 0
  const apply = () => {
    const root = document.getElementById('root')
    if (!root) return
    const search = root.querySelector('form')
    const clock = [...root.children].find(
      (el) => el.tagName === 'DIV' && /^\\d{1,2}:\\d{2}$/.test((el.innerText || '').trim())
    )
    if (search) search.classList.add(SEARCH)
    if (clock) clock.classList.add(CLOCK)
    for (const el of [...root.children]) {
      if (el === search || el === clock) continue
      if (el.tagName === 'DIV' && el.querySelector('a[href],button,[role="button"]')) {
        el.classList.add(HIDE)
      }
    }
    document.documentElement.classList.toggle(COMPACT, innerHeight < COMPACT_MAX)
  }

  const schedule = () => {
    if (timer) return
    timer = window.setTimeout(() => {
      timer = 0
      apply()
    }, 150)
  }

  const start = () => {
    if (!document.body) {
      setTimeout(start, 200)
      return
    }
    apply()
    window.addEventListener('resize', schedule)
    const observer = new MutationObserver(schedule)
    observer.observe(document.body, { childList: true })
    const root = document.getElementById('root')
    if (root) observer.observe(root, { childList: true })
  }

  start()
})()
`

export const FANQIE_READER_FONT_SCRIPT = `
(() => {
  if (window.__moyuReaderFont) return
  if (!/(^|\\.)fanqienovel\\.com$/.test(location.hostname)) return
  if (!location.pathname.includes('/reader/')) return
  window.__moyuReaderFont = true

  const MAX_INDEX = 5
  const fontClasses = (el) => [...el.classList].filter((name) => /^font_size_\\d+$/.test(name))

  const currentIndex = () => {
    const layout = document.querySelector('.reader-layout')
    if (layout) {
      const cls = fontClasses(layout)[0]
      if (cls) return Math.min(MAX_INDEX, Math.max(0, Number(cls.split('_')[2]) - 1))
    }
    try {
      const stored = Number(localStorage.getItem('muye_reader_font'))
      if (Number.isFinite(stored)) return Math.min(MAX_INDEX, Math.max(0, stored))
    } catch (error) {
      /* ignore */
    }
    return 3
  }

  const updateSiteSlider = (index) => {
    const range = document.querySelector('.font-setting-range')
    if (!range) return
    const line = range.querySelector('.range-line')
    const process = range.querySelector('.range-line-process')
    const thumb = range.querySelector('.range-thumb')
    const progress = index / MAX_INDEX
    if (process) process.style.width = progress * 100 + '%'
    if (thumb && line) {
      const width = line.getBoundingClientRect().width
      thumb.style.transform = 'translate(' + (progress * width - thumb.offsetWidth / 2) + 'px, -50%)'
    }
    const scales = [...range.querySelectorAll('.range-scale')]
    scales.forEach((scale, i) => scale.classList.toggle('active', i === index))
  }

  const applyIndex = (index) => {
    const layout = document.querySelector('.reader-layout')
    if (!layout) return
    layout.classList.remove(...fontClasses(layout))
    layout.classList.add('font_size_' + (index + 1))
    try {
      localStorage.setItem('muye_reader_font', String(index))
    } catch (error) {
      /* ignore */
    }
    updateSiteSlider(index)
  }

  const applyFromX = (range, clientX) => {
    const line = range.querySelector('.range-line')
    if (!line) return
    const rect = line.getBoundingClientRect()
    if (rect.width <= 0) return
    const progress = Math.min(1, Math.max(0, (clientX - rect.left) / rect.width))
    applyIndex(Math.round(progress * MAX_INDEX))
  }

  let dragging = null
  const onMove = (event) => {
    if (!dragging) return
    event.preventDefault()
    applyFromX(dragging, event.clientX)
  }
  const onUp = () => {
    dragging = null
    window.removeEventListener('mousemove', onMove, true)
    window.removeEventListener('mouseup', onUp, true)
  }

  document.addEventListener(
    'mousedown',
    (event) => {
      if (event.button !== 0) return
      const target = event.target instanceof Element ? event.target.closest('.font-setting-range') : null
      if (!target) return
      event.preventDefault()
      event.stopPropagation()
      dragging = target
      applyFromX(target, event.clientX)
      window.addEventListener('mousemove', onMove, true)
      window.addEventListener('mouseup', onUp, true)
    },
    true
  )

  const makeButton = (text, delta) => {
    const button = document.createElement('button')
    button.type = 'button'
    button.textContent = text
    button.title = delta < 0 ? '减小字号' : '增大字号'
    button.style.cssText =
      'width:28px;height:28px;border-radius:8px;border:none;background:rgba(28,32,40,0.5);color:#fff;font-size:13px;line-height:1;cursor:pointer;padding:0;'
    button.addEventListener('click', (event) => {
      event.preventDefault()
      event.stopPropagation()
      applyIndex(Math.min(MAX_INDEX, Math.max(0, currentIndex() + delta)))
    })
    return button
  }

  const ensureControls = () => {
    if (document.querySelector('.moyu-reader-font')) return
    if (!document.body) return
    const wrap = document.createElement('div')
    wrap.className = 'moyu-reader-font'
    wrap.style.cssText =
      'position:fixed;right:8px;top:50%;transform:translateY(-50%);display:flex;flex-direction:column;gap:6px;z-index:2147483000;'
    wrap.appendChild(makeButton('A−', -1))
    wrap.appendChild(makeButton('A+', 1))
    document.body.appendChild(wrap)
  }

  ensureControls()
  if (!document.querySelector('.moyu-reader-font')) setTimeout(ensureControls, 500)
})()
`
