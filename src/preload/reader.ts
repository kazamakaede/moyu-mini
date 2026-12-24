import type { IpcRendererEvent } from 'electron'
import { contextBridge, ipcRenderer } from 'electron'
import { IPC } from '../shared/ipc'
import type { ReaderApi, ReaderData, ReaderProgress, ReaderState } from '../shared/types'

const api: ReaderApi = {
  getData: () => ipcRenderer.invoke(IPC.readerGetData) as Promise<ReaderData | null>,
  getState: (bookId: string, fallbackPath?: string) =>
    ipcRenderer.invoke(IPC.readerGetState, bookId, fallbackPath) as Promise<ReaderState>,
  saveProgress: (bookId: string, progress: ReaderProgress) =>
    ipcRenderer.invoke(IPC.readerSaveProgress, bookId, progress),
  setTypography: (fontSize: number, lineHeight: number) =>
    ipcRenderer.invoke(IPC.readerSetTypography, fontSize, lineHeight),
  setImmersive: (immersive: boolean) =>
    ipcRenderer.invoke(IPC.readerSetImmersive, immersive),
  onDataChanged: (callback: () => void) => {
    const handler = (): void => callback()
    ipcRenderer.on(IPC.readerDataChanged, handler)
    return () => ipcRenderer.removeListener(IPC.readerDataChanged, handler)
  },
  onProgressChanged: (callback: (bookId: string, progress: ReaderProgress) => void) => {
    const handler = (_event: IpcRendererEvent, bookId: string, progress: ReaderProgress): void =>
      callback(bookId, progress)
    ipcRenderer.on(IPC.readerProgressChanged, handler)
    return () => ipcRenderer.removeListener(IPC.readerProgressChanged, handler)
  },
  onImmersiveChanged: (callback) => {
    const handler = (_event: IpcRendererEvent, immersive: boolean): void => callback(immersive)
    ipcRenderer.on(IPC.readerImmersiveChanged, handler)
    return () => ipcRenderer.removeListener(IPC.readerImmersiveChanged, handler)
  }
}

contextBridge.exposeInMainWorld('readerApi', api)
