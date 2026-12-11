import { contextBridge, ipcRenderer } from 'electron'
import { IPC } from '../shared/ipc'
import type { TutorialApi } from '../shared/types'

const api: TutorialApi = {
  finish: () => ipcRenderer.send(IPC.tutorialFinish)
}

contextBridge.exposeInMainWorld('tutorialApi', api)
