import { dialog } from 'electron'
import type { BrowserWindow, OpenDialogOptions } from 'electron'
import { createHash } from 'node:crypto'
import { readFile, stat } from 'node:fs/promises'
import { basename, extname } from 'node:path'
import type { ReaderData } from '../shared/types'
import { READER_EPUB_MAX_BYTES, READER_MAX_BYTES } from '../shared/constants'
import { parseEpub } from './fanqie/epubParser'
import { getConfig } from './store'

export interface PickedTxtFile {
  path: string
  title: string
  bytes: Buffer
}

export interface PickedBookPath {
  path: string
  title: string
}

export async function pickBookPath(win: BrowserWindow | null): Promise<PickedBookPath | null> {
  const options: OpenDialogOptions = {
    title: '打开本地小说',
    properties: ['openFile'],
    filters: [
      { name: '电子书', extensions: ['txt', 'md', 'log', 'epub'] },
      { name: '文本文件', extensions: ['txt', 'md', 'log'] },
      { name: 'EPUB', extensions: ['epub'] }
    ]
  }
  const result = win
    ? await dialog.showOpenDialog(win, options)
    : await dialog.showOpenDialog(options)
  if (result.canceled || result.filePaths.length === 0) return null
  const path = result.filePaths[0]
  return { path, title: basename(path) }
}

export async function readTxtFile(path: string): Promise<PickedTxtFile> {
  const info = await stat(path)
  if (!info.isFile()) throw new Error('不是有效文件')
  if (info.size > READER_MAX_BYTES) {
    throw new Error(`文件超过 ${Math.round(READER_MAX_BYTES / 1024 / 1024)}MB`)
  }
  const bytes = await readFile(path)
  return { path, title: basename(path), bytes }
}

export function bookIdForBytes(bytes: Uint8Array): string {
  return `sha256:${createHash('sha256').update(bytes).digest('hex')}`
}

export async function readBookFile(path: string): Promise<ReaderData> {
  const displayTitle = getConfig().readerTitles[path]
  if (extname(path).toLowerCase() !== '.epub') {
    const picked = await readTxtFile(path)
    return {
      path: picked.path,
      bookId: bookIdForBytes(picked.bytes),
      title: displayTitle || picked.title,
      kind: 'text',
      bytes: new Uint8Array(picked.bytes)
    }
  }
  const info = await stat(path)
  if (!info.isFile()) throw new Error('不是有效文件')
  if (info.size > READER_EPUB_MAX_BYTES) {
    throw new Error(`EPUB 超过 ${Math.round(READER_EPUB_MAX_BYTES / 1024 / 1024)}MB`)
  }
  const bytes = await readFile(path)
  const title = basename(path, extname(path))
  const book = await parseEpub(bytes, title)
  return {
    path,
    bookId: bookIdForBytes(bytes),
    title: displayTitle || book.title || title,
    author: book.author,
    kind: 'epub',
    chapters: book.chapters
  }
}
