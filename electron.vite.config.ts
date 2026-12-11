import { resolve } from 'node:path'
import { defineConfig, externalizeDepsPlugin } from 'electron-vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  main: {
    plugins: [
      externalizeDepsPlugin({
        exclude: ['jszip', 'linkedom', 'sanitize-html', 'electron-updater']
      })
    ],
    resolve: {
      alias: { '@shared': resolve('src/shared') }
    }
  },
  preload: {
    plugins: [externalizeDepsPlugin()],
    resolve: {
      alias: { '@shared': resolve('src/shared') }
    },
    build: {
      rollupOptions: {
        input: {
          index: resolve('src/preload/index.ts'),
          reader: resolve('src/preload/reader.ts'),
          tutorial: resolve('src/preload/tutorial.ts')
        }
      }
    }
  },
  renderer: {
    plugins: [vue()],
    resolve: {
      alias: {
        '@shared': resolve('src/shared'),
        '@renderer': resolve('src/renderer/src')
      }
    },
    build: {
      rollupOptions: {
        input: {
          index: resolve('src/renderer/index.html'),
          reader: resolve('src/renderer/reader.html'),
          start: resolve('src/renderer/start.html'),
          settings: resolve('src/renderer/settings.html'),
          tutorial: resolve('src/renderer/tutorial.html')
        }
      }
    }
  }
})
