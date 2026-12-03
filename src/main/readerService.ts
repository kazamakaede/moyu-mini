import { dialog } from 'electron'
import type { BrowserWindow, OpenDialogOptions } from 'electron'
import { readFile, stat } from 'node:fs/promises'
import { basename } from 'node:path'
import { READER_MAX_BYTES } from '../shared/constants'

export interface PickedTxtFile {
  path: string
  title: string
  bytes: Buffer
}

export async function pickTxtFile(win: BrowserWindow | null): Promise<PickedTxtFile | null> {
  const options: OpenDialogOptions = {
    title: '打开本地小说',
    properties: ['openFile'],
    filters: [{ name: '文本文件', extensions: ['txt', 'md', 'log'] }]
  }
  const result = win
    ? await dialog.showOpenDialog(win, options)
    : await dialog.showOpenDialog(options)
  if (result.canceled || result.filePaths.length === 0) return null
  return readTxtFile(result.filePaths[0])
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
