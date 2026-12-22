import { contextBridge, ipcRenderer } from 'electron'
import type { IpcRendererEvent } from 'electron'
import { IPC } from '../shared/ipc'
import type {
  AppState,
  AudioOutput,
  FanqieFormat,
  RendererApi,
  SearchEngine,
  TutorialApi
} from '../shared/types'

const api: RendererApi = {
  getState: () => ipcRenderer.invoke(IPC.getState) as Promise<AppState>,
  onStateChanged: (callback) => {
    const listener = (_event: IpcRendererEvent, state: AppState): void => callback(state)
    ipcRenderer.on(IPC.stateChanged, listener)
    return () => {
      ipcRenderer.removeListener(IPC.stateChanged, listener)
    }
  },
  navigate: (url: string) => ipcRenderer.invoke(IPC.navigate, url),
  back: () => ipcRenderer.invoke(IPC.back),
  forward: () => ipcRenderer.invoke(IPC.forward),
  reload: () => ipcRenderer.invoke(IPC.reload),
  newTab: () => ipcRenderer.invoke(IPC.newTab),
  closeTab: (id: number) => ipcRenderer.invoke(IPC.closeTab, id),
  activateTab: (id: number) => ipcRenderer.invoke(IPC.activateTab, id),
  setOpacity: (value: number) => ipcRenderer.invoke(IPC.setOpacity, value),
  setAlwaysOnTop: (value: boolean) => ipcRenderer.invoke(IPC.setAlwaysOnTop, value),
  setStealthEnabled: (value: boolean) => ipcRenderer.invoke(IPC.setStealthEnabled, value),
  setWindowBorder: (value: boolean) => ipcRenderer.invoke(IPC.setWindowBorder, value),
  setTheme: (value) => ipcRenderer.invoke(IPC.setTheme, value),
  openLocalFile: (path?: string) => ipcRenderer.invoke(IPC.openLocalFile, path),
  openFanqie: () => ipcRenderer.invoke(IPC.openFanqie),
  openBilibili: () => ipcRenderer.invoke(IPC.openBilibili),
  openSettings: () => ipcRenderer.invoke(IPC.openSettings),
  openTutorial: () => ipcRenderer.invoke(IPC.tutorialOpen),
  setReaderImmersive: (value: boolean) =>
    ipcRenderer.invoke(IPC.readerSetImmersive, value),
  checkForUpdates: () => ipcRenderer.invoke(IPC.updateCheck),
  downloadUpdate: () => ipcRenderer.invoke(IPC.updateDownload),
  installUpdate: () => ipcRenderer.send(IPC.updateInstall),
  setAutoUpdate: (value: boolean) => ipcRenderer.invoke(IPC.updateSetAuto, value),
  openUpdatePage: () => ipcRenderer.invoke(IPC.updateOpenPage),
  setSearchEngine: (engine: SearchEngine, name: string, url: string) =>
    ipcRenderer.invoke(IPC.setSearchEngine, engine, name, url),
  setStartPage: (url: string) => ipcRenderer.invoke(IPC.setStartPage, url),
  setRestoreTabsOnLaunch: (value: boolean) => ipcRenderer.invoke(IPC.setRestoreTabs, value),
  reportAudioOutput: (defaultLabel: string, outputs: AudioOutput[]) =>
    ipcRenderer.send(IPC.audioReportOutput, defaultLabel, outputs),
  setAudioMuted: (value: boolean) => ipcRenderer.invoke(IPC.audioSetMuted, value),
  setAudioSafeDevice: (label: string) => ipcRenderer.invoke(IPC.audioSetSafeDevice, label),
  fanqieResolve: () => ipcRenderer.invoke(IPC.fanqieResolve),
  fanqieStart: (format: FanqieFormat) => ipcRenderer.invoke(IPC.fanqieStart, format),
  fanqieCancel: () => ipcRenderer.invoke(IPC.fanqieCancel),
  fanqiePickDownloader: () => ipcRenderer.invoke(IPC.fanqiePickDownloader),
  fanqiePickSaveDir: () => ipcRenderer.invoke(IPC.fanqiePickSaveDir),
  fanqieProbe: () => ipcRenderer.invoke(IPC.fanqieProbe),
  setFanqieFormat: (format: FanqieFormat) =>
    ipcRenderer.invoke(IPC.fanqieSetFormat, format),
  fanqieShowError: () => ipcRenderer.invoke(IPC.fanqieShowError),
  startWindowDrag: () => ipcRenderer.send(IPC.startWindowDrag),
  endWindowDrag: () => ipcRenderer.send(IPC.endWindowDrag),
  closeWindow: () => ipcRenderer.invoke(IPC.close),
  registerTabView: (tabId: number, webContentsId: number) =>
    ipcRenderer.send(IPC.tabRegisterView, tabId, webContentsId),
  uiReady: () => ipcRenderer.send(IPC.appUiReady),
  setSyncSettings: (serverUrl: string, deviceName: string, syncCode?: string) =>
    ipcRenderer.invoke(IPC.syncSetSettings, serverUrl, deviceName, syncCode),
  createSyncSpace: (serverUrl: string) =>
    ipcRenderer.invoke(IPC.syncCreateSpace, serverUrl),
  getSyncCode: () => ipcRenderer.invoke(IPC.syncGetCode) as Promise<string>,
  syncNow: () => ipcRenderer.invoke(IPC.syncNow)
}

const tutorialApi: TutorialApi = {
  finish: () => ipcRenderer.send(IPC.tutorialFinish)
}

contextBridge.exposeInMainWorld('api', api)
contextBridge.exposeInMainWorld('tutorialApi', tutorialApi)
