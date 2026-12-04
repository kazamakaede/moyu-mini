import type { SearchEngine } from './types'

export const SEARCH_ENGINES: ReadonlyArray<{ id: SearchEngine; label: string }> = [
  { id: 'bing', label: 'Bing' },
  { id: 'google', label: 'Google' },
  { id: 'custom', label: '自定义' }
]

export const SEARCH_TEMPLATES: Record<Exclude<SearchEngine, 'custom'>, string> = {
  bing: 'https://www.bing.com/search?q=%s',
  google: 'https://www.google.com/search?q=%s'
}

export type AddressTarget =
  | { kind: 'blank' }
  | { kind: 'url'; url: string }
  | { kind: 'search'; query: string }

export function classifyAddress(input: string): AddressTarget {
  const value = input.trim()
  if (!value) return { kind: 'blank' }
  if (/^about:blank$/i.test(value)) return { kind: 'blank' }
  if (/^https?:\/\//i.test(value)) {
    try {
      const url = new URL(value)
      if (url.protocol === 'http:' || url.protocol === 'https:') return { kind: 'url', url: value }
    } catch {
      /* fall through to search */
    }
    return { kind: 'search', query: value }
  }
  if (/\s/.test(value)) return { kind: 'search', query: value }
  try {
    new URL('https://' + value)
  } catch {
    return { kind: 'search', query: value }
  }
  const host = extractHost(value)
  if (host && isLikelyHost(host)) {
    const scheme = isLocalOrIpHost(host) ? 'http' : 'https'
    return { kind: 'url', url: scheme + '://' + value }
  }
  return { kind: 'search', query: value }
}

function extractHost(value: string): string {
  let host = value.split(/[/?#]/, 1)[0]
  host = host.slice(host.lastIndexOf('@') + 1)
  if (host.startsWith('[')) {
    const end = host.indexOf(']')
    if (end !== -1) return host.slice(0, end + 1)
  }
  return host.replace(/:\d+$/, '').replace(/\.$/, '')
}

export function isValidSearchTemplate(template: string): boolean {
  const value = template.trim()
  if (!value.includes('%s')) return false
  try {
    const url = new URL(value.replace(/%s/g, 'test'))
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

export function isValidStartPageUrl(value: string): boolean {
  const text = value.trim()
  if (!text) return true
  try {
    const url = new URL(text)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

export function buildSearchUrl(
  query: string,
  engine: SearchEngine,
  customTemplate = ''
): string {
  const encoded = encodeURIComponent(query)
  if (engine === 'custom' && isValidSearchTemplate(customTemplate)) {
    return customTemplate.split('%s').join(encoded)
  }
  const template = engine === 'google' ? SEARCH_TEMPLATES.google : SEARCH_TEMPLATES.bing
  return template.replace('%s', encoded)
}

function isLocalOrIpHost(hostname: string): boolean {
  const host = hostname.replace(/^\[|\]$/g, '')
  return (
    host === 'localhost' ||
    host.endsWith('.localhost') ||
    /^(\d{1,3}\.){3}\d{1,3}$/.test(host) ||
    host.includes(':')
  )
}

function isLikelyHost(hostname: string): boolean {
  const host = hostname.replace(/^\[|\]$/g, '')
  if (isLocalOrIpHost(host)) return true
  if (!host.includes('.')) return false
  const labels = host.split('.')
  const tld = labels[labels.length - 1]
  if (!tld) return false
  if (/^xn--[a-z0-9-]+$/i.test(tld)) return true
  return /^[a-z¡-￿]{2,}$/i.test(tld)
}
