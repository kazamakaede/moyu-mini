import type { WebContents } from 'electron'

const FANQIE_HOST = /(^|\.)fanqienovel\.com$/i

export interface FanqieTarget {
  bookId: string
  previewKey: string
  titleHint: string
  url: string
}

const EXTRACT_SCRIPT = `
(() => {
  const ids = [];
  const push = (value) => {
    const text = String(value == null ? '' : value).trim();
    if (/^\\d{6,}$/.test(text)) ids.push(text);
  };
  const walk = (value, depth) => {
    if (!value || depth > 10) return;
    if (Array.isArray(value)) {
      for (const item of value) walk(item, depth + 1);
      return;
    }
    if (typeof value === 'object') {
      for (const [key, item] of Object.entries(value)) {
        if (/^book_?id$/i.test(key)) push(item);
        walk(item, depth + 1);
      }
    }
  };
  const next = document.getElementById('__NEXT_DATA__');
  if (next) {
    try {
      walk(JSON.parse(next.textContent || '{}'), 0);
    } catch {}
  }
  for (const el of document.querySelectorAll('[data-book-id]')) {
    push(el.getAttribute('data-book-id'));
  }
  for (const el of document.querySelectorAll('a[href*="/page/"]')) {
    const match = (el.getAttribute('href') || '').match(/\\/page\\/(\\d+)/);
    if (match) push(match[1]);
  }
  const og = document.querySelector('meta[property="og:url"]');
  const ogUrl = og ? og.getAttribute('content') || '' : '';
  const ogMatch = ogUrl.match(/\\/page\\/(\\d+)/);
  if (ogMatch) push(ogMatch[1]);
  const htmlMatch = document.documentElement.innerHTML.match(/"book_?id"\\s*:\\s*"?(\\d{6,})/i);
  if (htmlMatch) push(htmlMatch[1]);
  return { ids, title: document.title || '', ogUrl };
})()
`

export function isFanqieUrl(url: string): boolean {
  try {
    return FANQIE_HOST.test(new URL(url).hostname)
  } catch {
    return false
  }
}

export async function resolveFanqieTarget(webContents: WebContents): Promise<FanqieTarget> {
  const url = webContents.getURL()
  if (!isFanqieUrl(url) && !/(^|\.)(changdunovel|fqnovel)\.com$/i.test(hostOf(url))) {
    throw new Error('当前标签不是番茄小说页面')
  }

  const direct = idFromUrl(url)
  if (direct) {
    return { bookId: direct, previewKey: direct, titleHint: '', url }
  }

  if (isShortLink(url)) {
    return { bookId: '', previewKey: url, titleHint: '', url }
  }

  const extracted = (await webContents.executeJavaScript(EXTRACT_SCRIPT).catch(() => null)) as
    | { ids?: unknown; title?: unknown; ogUrl?: unknown }
    | null

  const ids = Array.isArray(extracted?.ids) ? extracted.ids : []
  for (const value of ids) {
    const text = String(value ?? '').trim()
    if (/^\d{6,}$/.test(text)) {
      return {
        bookId: text,
        previewKey: text,
        titleHint: typeof extracted?.title === 'string' ? extracted.title : '',
        url
      }
    }
  }

  const og = typeof extracted?.ogUrl === 'string' ? extracted.ogUrl : ''
  const ogId = idFromUrl(og)
  if (ogId) {
    return {
      bookId: ogId,
      previewKey: ogId,
      titleHint: typeof extracted?.title === 'string' ? extracted.title : '',
      url
    }
  }

  throw new Error('没有在这个页面找到书籍 ID，请先打开书籍详情页或目录页再试')
}

function hostOf(url: string): string {
  try {
    return new URL(url).hostname
  } catch {
    return ''
  }
}

function idFromUrl(url: string): string {
  try {
    const parsed = new URL(url)
    const page = parsed.pathname.match(/\/page\/(\d+)/)
    if (page) return page[1]
    for (const key of ['book_id', 'bookId', 'bookid']) {
      const value = parsed.searchParams.get(key) ?? ''
      if (/^\d{6,}$/.test(value)) return value
    }
  } catch {
    /* 忽略非法 URL */
  }
  return ''
}

function isShortLink(url: string): boolean {
  try {
    const parsed = new URL(url)
    return /^\/(t|share)\//.test(parsed.pathname)
  } catch {
    return false
  }
}
