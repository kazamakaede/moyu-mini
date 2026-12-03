import { session } from 'electron'

const DESKTOP_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36'
const MOBILE_UA =
  'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1'

const FANQIE_HOST = /(^|\.)fanqienovel\.com$/i
const READER_PATH = /fanqienovel\.com\/reader\//i

export function installFanqieUserAgent(): void {
  const fanqieSession = session.fromPartition('persist:moyu')
  fanqieSession.webRequest.onBeforeSendHeaders((details, callback) => {
    try {
      const isReader = READER_PATH.test(details.url) || READER_PATH.test(details.referrer || '')
      const host = new URL(details.url).hostname
      if (!FANQIE_HOST.test(host) && !isReader) {
        callback({ requestHeaders: details.requestHeaders })
        return
      }
      callback({
        requestHeaders: {
          ...details.requestHeaders,
          'User-Agent': isReader ? MOBILE_UA : DESKTOP_UA
        }
      })
    } catch {
      callback({ requestHeaders: details.requestHeaders })
    }
  })
}

/** 番茄会把桌面容器误判成手机端；首页/书架补 force_mobile=0 强制桌面版 */
export function fixFanqieUrl(url: string): string {
  if (!/^https:\/\/fanqienovel\.com\/(bookshelf)?\/?(?:[?#].*)?$/i.test(url)) return url
  if (/[?&]force_mobile=0(?:&|$)/.test(url)) return url
  try {
    const parsed = new URL(url)
    parsed.searchParams.set('force_mobile', '0')
    return parsed.toString()
  } catch {
    return url
  }
}
