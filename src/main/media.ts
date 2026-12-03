export const PAUSE_MEDIA_SCRIPT = `
(() => {
  document.querySelectorAll('video, audio').forEach((element) => {
    try {
      if (!element.paused) element.pause()
    } catch {
      /* 跨源或已销毁的元素，忽略 */
    }
  })
})()
`
