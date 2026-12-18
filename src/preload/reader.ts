import type { IpcRendererEvent } from 'electron'
import { contextBridge, ipcRenderer } from 'electron'
import { IPC } from '../shared/ipc'
import type { ReaderApi, ReaderData, ReaderProgress, ReaderState } from '../shared/types'

const api: ReaderApi = {
  getData: () => ipcRenderer.invoke(IPC.readerGetData) as Promise<ReaderData | null>,
  getState: (path: string) =>
    ipcRenderer.invoke(IPC.readerGetState, path) as Promise<ReaderState>,
  saveProgress: (path: string, progress: ReaderProgress) =>
    ipcRenderer.invoke(IPC.readerSaveProgress, path, progress),
  setTypography: (fontSize: number, lineHeight: number) =>
    ipcRenderer.invoke(IPC.readerSetTypography, fontSize, lineHeight),
  setImmersive: (immersive: boolean) =>
    ipcRenderer.invoke(IPC.readerSetImmersive, immersive),
  onDataChanged: (callback: () => void) => {
    const handler = (): void => callback()
    ipcRenderer.on(IPC.readerDataChanged, handler)
    return () => ipcRenderer.removeListener(IPC.readerDataChanged, handler)
  },
  onImmersiveChanged: (callback) => {
    const handler = (_event: IpcRendererEvent, immersive: boolean): void => callback(immersive)
    ipcRenderer.on(IPC.readerImmersiveChanged, handler)
    return () => ipcRenderer.removeListener(IPC.readerImmersiveChanged, handler)
  }
}

contextBridge.exposeInMainWorld('readerApi', api)
