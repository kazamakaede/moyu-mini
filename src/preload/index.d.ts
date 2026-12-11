import type { ReaderApi, RendererApi, TutorialApi } from '../shared/types'

declare global {
  interface Window {
    api: RendererApi
    readerApi: ReaderApi
    tutorialApi: TutorialApi
  }
}

export {}
