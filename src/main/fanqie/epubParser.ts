import JSZip from 'jszip'
import { parseHTML } from 'linkedom'
import sanitizeHtml from 'sanitize-html'
import type { ReaderChapter } from '../../shared/types'

export interface ParsedEpubBook {
  title: string
  author: string
  chapters: ReaderChapter[]
}

const MAX_ENTRIES = 5000
const MAX_TOTAL_CHARS = 60 * 1024 * 1024
const MAX_ITEM_CHARS = 8 * 1024 * 1024
const MAX_CHAPTERS = 2000
const nonStoryTitles = new Set(['简介', '内容简介', '作品简介', '目录', '版权', '版权信息', '封面'])

const ALLOWED_TAGS = [
  'p',
  'div',
  'br',
  'h1',
  'h2',
  'h3',
  'h4',
  'h5',
  'h6',
  'b',
  'strong',
  'i',
  'em',
  'blockquote',
  'ul',
  'ol',
  'li',
  'hr'
]

export async function parseEpub(
  bytes: Uint8Array,
  fallbackTitle: string
): Promise<ParsedEpubBook> {
  const zip = await JSZip.loadAsync(bytes)
  const entries = Object.values(zip.files)
  if (entries.length > MAX_ENTRIES) throw new Error('EPUB 文件条目过多')

  let totalChars = 0
  const readText = async (path: string): Promise<string> => {
    const file = findFile(zip, path)
    if (!file) throw new Error(`EPUB 缺少文件：${path}`)
    const data = await file.async('uint8array')
    if (data.length > MAX_ITEM_CHARS) throw new Error('EPUB 单个文件过大')
    totalChars += data.length
    if (totalChars > MAX_TOTAL_CHARS) throw new Error('EPUB 解压后内容过大')
    return decodeBytes(data)
  }

  const containerPath = 'META-INF/container.xml'
  const container = await readText(containerPath)
  const rootfile = attr(container.match(/<rootfile\b[^>]*>/i)?.[0] ?? '', 'full-path')
  if (!rootfile) throw new Error('EPUB 缺少 OPF 路径')

  const opfPath = normalizePath(rootfile)
  const opf = await readText(opfPath)
  const baseDir = opfPath.includes('/') ? opfPath.slice(0, opfPath.lastIndexOf('/') + 1) : ''

  const manifest = new Map<string, string>()
  const manifestOrder: string[] = []
  const skipPaths = new Set<string>()
  const manifestPath = (href: string): string =>
    normalizePath(baseDir + decodeURIComponent(href.split('#')[0]))
  for (const tag of opf.match(/<item\b[^>]*>/gi) ?? []) {
    const id = attr(tag, 'id')
    const href = attr(tag, 'href')
    const media = attr(tag, 'media-type')
    if (!id || !href) continue
    if (attr(tag, 'properties').toLowerCase().split(/\s+/).includes('nav')) {
      skipPaths.add(manifestPath(href))
    }
    if (media && !/xhtml|html|xml/i.test(media)) continue
    manifest.set(id, href)
    manifestOrder.push(id)
  }
  for (const tag of opf.match(/<reference\b[^>]*>/gi) ?? []) {
    const type = attr(tag, 'type').toLowerCase()
    const href = attr(tag, 'href')
    if (!href) continue
    const title = attr(tag, 'title').replace(/\s+/g, '')
    if (
      type === 'toc' ||
      type === 'cover' ||
      type === 'copyright' ||
      type === 'title-page' ||
      nonStoryTitles.has(title)
    ) {
      skipPaths.add(manifestPath(href))
    }
  }

  const spine: string[] = []
  for (const tag of opf.match(/<itemref\b[^>]*>/gi) ?? []) {
    const idref = attr(tag, 'idref')
    if (idref && manifest.has(idref)) spine.push(idref)
  }
  const order = spine.length > 0 ? spine : manifestOrder

  const title = decodeEntities(
    opf.match(/<dc:title[^>]*>([\s\S]*?)<\/dc:title>/i)?.[1]?.trim() || fallbackTitle
  )
  const author = decodeEntities(
    opf.match(/<dc:creator[^>]*>([\s\S]*?)<\/dc:creator>/i)?.[1]?.trim() || ''
  )

  const isAuxiliaryChapter = (title: string): boolean =>
    nonStoryTitles.has(title.replace(/\s+/g, ''))

  const chapters: ReaderChapter[] = []
  for (const id of order) {
    if (chapters.length >= MAX_CHAPTERS) break
    const href = manifest.get(id)
    if (!href) continue
    const path = manifestPath(href)
    if (skipPaths.has(path)) continue
    const xhtml = await readText(path)
    const chapter = toChapter(xhtml, chapters.length + 1)
    if (!chapter || isAuxiliaryChapter(chapter.title)) continue
    chapters.push(chapter)
  }

  if (chapters.length === 0) {
    // OPF 结构异常时退回扫描 zip 里的 XHTML，按文件名顺序读。
    const names = Object.values(zip.files)
      .filter((file) => !file.dir && /\.x?html?$/i.test(file.name))
      .map((file) => file.name)
      .sort((a, b) => a.localeCompare(b, 'en'))
    for (const name of names) {
      if (chapters.length >= MAX_CHAPTERS) break
      if (skipPaths.has(normalizePath(name))) continue
      const xhtml = await readText(name)
      const chapter = toChapter(xhtml, chapters.length + 1)
      if (!chapter || isAuxiliaryChapter(chapter.title)) continue
      chapters.push(chapter)
    }
  }

  if (chapters.length === 0) throw new Error('EPUB 里没有找到可读章节')
  return { title: title || fallbackTitle, author, chapters }
}

export function epubToText(book: ParsedEpubBook): string {
  const parts = [book.title, book.author ? `作者：${book.author}` : ''].filter(Boolean)
  for (const chapter of book.chapters) {
    parts.push(chapter.title)
    parts.push(htmlToText(chapter.html))
  }
  return `${parts.join('\n\n').trim()}\n`
}

function toChapter(xhtml: string, index: number): ReaderChapter | null {
  let document: Document
  try {
    document = parseHTML(xhtml).document as unknown as Document
  } catch {
    return null
  }

  const heading =
    document.querySelector('h1, h2, h3')?.textContent?.trim() ||
    document.querySelector('title')?.textContent?.trim() ||
    ''
  const body = document.body?.innerHTML ?? document.documentElement?.innerHTML ?? xhtml
  const clean = sanitizeHtml(body, {
    allowedTags: ALLOWED_TAGS,
    allowedAttributes: {},
    disallowedTagsMode: 'discard',
    nonTextTags: ['style', 'script', 'textarea', 'option', 'noscript']
  }).trim()
  // 章节标题已经由阅读器头部显示，去掉正文开头的同名标题，避免双标题。
  const content = clean.replace(/^<h[1-6][^>]*>[\s\S]*?<\/h[1-6]>/i, '').trim() || clean

  if (!htmlToText(content)) return null
  return {
    title: (heading || `第 ${index} 章`).slice(0, 120),
    html: content
  }
}

function htmlToText(html: string): string {
  const withBreaks = html
    .replace(/<\/(p|div|h[1-6]|blockquote|li|tr)>/gi, '\n')
    .replace(/<br\s*\/?>/gi, '\n')
  try {
    // linkedom 解析裸片段时只保留第一个根元素，套一层容器才能拿到全部段落。
    const { document } = parseHTML(`<div data-moyu-text-root="1">${withBreaks}</div>`)
    const root = document.querySelector('[data-moyu-text-root]')
    return (root?.textContent ?? '')
      .replace(/ /g, ' ')
      .replace(/[ \t]+\n/g, '\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim()
  } catch {
    return withBreaks.replace(/<[^>]+>/g, '').trim()
  }
}

function decodeBytes(bytes: Uint8Array): string {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes)
  } catch {
    try {
      return new TextDecoder('gb18030').decode(bytes)
    } catch {
      return new TextDecoder('utf-8').decode(bytes)
    }
  }
}

function findFile(zip: JSZip, path: string): JSZip.JSZipObject | null {
  const direct = zip.file(path)
  if (direct) return direct
  const lower = path.toLowerCase()
  for (const file of Object.values(zip.files)) {
    if (!file.dir && file.name.toLowerCase() === lower) return file
  }
  return null
}

function normalizePath(path: string): string {
  const parts = path.replace(/\\/g, '/').split('/')
  const out: string[] = []
  for (const part of parts) {
    if (!part || part === '.') continue
    if (part === '..') {
      out.pop()
      continue
    }
    out.push(part)
  }
  return out.join('/')
}

function attr(tag: string, name: string): string {
  const match = tag.match(new RegExp(`${name}\\s*=\\s*("([^"]*)"|'([^']*)')`, 'i'))
  return decodeEntities(match?.[2] ?? match?.[3] ?? '')
}

function decodeEntities(value: string): string {
  return value
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, '&')
    .replace(/\s+/g, ' ')
    .trim()
}
