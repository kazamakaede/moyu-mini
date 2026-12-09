export interface Chapter {
  title: string
  content: string
}

export function decodeTxt(bytes: Uint8Array): string {
  const data =
    bytes instanceof Uint8Array
      ? bytes
      : new Uint8Array((bytes as unknown as ArrayLike<number>) ?? [])
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(data)
  } catch {
    try {
      return new TextDecoder('gb18030').decode(data)
    } catch {
      try {
        return new TextDecoder('gbk').decode(data)
      } catch {
        return new TextDecoder('utf-8').decode(data)
      }
    }
  }
}

const CHAPTER_PATTERN =
  /^\s*(?:第[0-9零〇一二三四五六七八九十百千万两]+[章节回卷集部篇]|(?:序章|序言|楔子|前言|引子|后记|尾声|终章|番外)|Chapter\s+\d+)/i

export function splitChapters(text: string): Chapter[] {
  const normalized = text.replace(/\r\n?/g, '\n')
  const lines = normalized.split('\n')
  const starts: number[] = []
  const titles: string[] = []

  for (let index = 0; index < lines.length; index++) {
    const line = lines[index].trim()
    if (line && line.length <= 80 && CHAPTER_PATTERN.test(line)) {
      starts.push(index)
      titles.push(line)
    }
  }

  if (starts.length === 0) {
    return [{ title: '全文', content: normalized.trim() || '（空文件）' }]
  }

  const chapters: Chapter[] = []
  const preface = lines.slice(0, starts[0]).join('\n').trim()
  if (preface) chapters.push({ title: '前言', content: preface })

  for (let index = 0; index < starts.length; index++) {
    const start = starts[index]
    const end = index + 1 < starts.length ? starts[index + 1] : lines.length
    const content = lines.slice(start + 1, end).join('\n').trim()
    chapters.push({
      title: titles[index].slice(0, 60),
      content: content || '（本章为空）'
    })
  }

  return chapters
}
