import type { ReaderApi, RendererApi } from '../shared/types'

declare global {
  interface Window {
    api: RendererApi
    readerApi: ReaderApi
  }
}

export {}
