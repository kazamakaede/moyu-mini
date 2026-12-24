const nav = document.querySelector('.nav')

async function syncAndroidDownload() {
  try {
    const response = await fetch('https://moyu.liaoym.cloud/android/latest.json', { cache: 'no-store' })
    if (!response.ok) return
    const data = await response.json()
    if (!data?.url || !data?.versionName) return
    if (!String(data.url).startsWith('https://moyu.liaoym.cloud/android/')) return
    const link = document.querySelector('[data-download="android"]')
    if (link) {
      link.href = data.url
      link.setAttribute('download', `MOYU-Reader-${data.versionName}.apk`)
    }
    if (Number.isFinite(data.size)) {
      const size = document.querySelector('[data-size="android"]')
      if (size) {
        const mb = data.size / 1024 / 1024
        size.textContent = `${mb >= 100 ? Math.round(mb) : mb.toFixed(1)} MB`
      }
    }
    if (typeof data.sha256 === 'string' && data.sha256) {
      const sha = document.querySelector('[data-sha="android"]')
      if (sha) sha.textContent = data.sha256
      const copy = document.querySelector('[data-copy-sha="android"]')
      if (copy) copy.setAttribute('data-copy', data.sha256)
    }
  } catch {
    // 保留静态兜底链接
  }
}

syncAndroidDownload()

function syncNav() {
  nav?.classList.toggle('scrolled', window.scrollY > 8)
}

syncNav()
addEventListener('scroll', syncNav, { passive: true })

const revealTargets = document.querySelectorAll('.reveal')
if ('IntersectionObserver' in window) {
  const observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue
        entry.target.classList.add('in')
        observer.unobserve(entry.target)
      }
    },
    { threshold: 0.12, rootMargin: '0px 0px -40px 0px' }
  )
  for (const target of revealTargets) observer.observe(target)
} else {
  for (const target of revealTargets) target.classList.add('in')
}

for (const button of document.querySelectorAll('.copy-btn')) {
  button.addEventListener('click', async () => {
    const text = button.dataset.copy
    if (!text) return
    try {
      await navigator.clipboard.writeText(text)
    } catch {
      const scratch = document.createElement('textarea')
      scratch.value = text
      scratch.setAttribute('readonly', '')
      scratch.style.position = 'fixed'
      scratch.style.opacity = '0'
      document.body.appendChild(scratch)
      scratch.select()
      document.execCommand('copy')
      scratch.remove()
    }
    const label = button.lastChild
    const previous = label.textContent
    button.classList.add('copied')
    label.textContent = ' 已复制'
    setTimeout(() => {
      button.classList.remove('copied')
      label.textContent = previous
    }, 1600)
  })
}

const scrollbar = document.getElementById('sb')
const scrollThumb = document.getElementById('sb-thumb')

if (scrollbar && scrollThumb) {
  const doc = document.documentElement
  let hideTimer = null
  let dragging = false
  let grabOffset = 0

  const metrics = () => {
    const viewport = doc.clientHeight
    const total = doc.scrollHeight
    return {
      viewport,
      max: Math.max(0, total - viewport),
      height: Math.max(32, Math.round(viewport * Math.min(1, viewport / total)))
    }
  }

  const paint = () => {
    const m = metrics()
    if (m.max <= 0) {
      scrollbar.classList.remove('on')
      return
    }
    scrollThumb.style.height = `${m.height}px`
    scrollThumb.style.transform = `translateY(${(doc.scrollTop / m.max) * (m.viewport - m.height)}px)`
  }

  const show = () => {
    scrollbar.classList.add('on')
    clearTimeout(hideTimer)
  }

  const fade = () => {
    clearTimeout(hideTimer)
    hideTimer = setTimeout(() => {
      if (!dragging) scrollbar.classList.remove('on')
    }, 900)
  }

  addEventListener('scroll', () => {
    paint()
    show()
    fade()
  }, { passive: true })
  addEventListener('resize', paint)
  if (window.ResizeObserver) new ResizeObserver(paint).observe(document.body)

  scrollThumb.addEventListener('pointerdown', (event) => {
    event.preventDefault()
    dragging = true
    scrollThumb.setPointerCapture(event.pointerId)
    grabOffset = event.clientY - scrollThumb.getBoundingClientRect().top
    show()
  })

  scrollThumb.addEventListener('pointermove', (event) => {
    if (!dragging) return
    const m = metrics()
    const track = m.viewport - m.height
    if (track <= 0) return
    const percent = Math.min(1, Math.max(0, (event.clientY - grabOffset) / track))
    doc.scrollTop = percent * m.max
  })

  const endDrag = (event) => {
    if (!dragging) return
    dragging = false
    try {
      scrollThumb.releasePointerCapture(event.pointerId)
    } catch {
      // 指针捕获可能已经释放
    }
    fade()
  }

  scrollThumb.addEventListener('pointerup', endDrag)
  scrollThumb.addEventListener('pointercancel', endDrag)

  paint()
}
