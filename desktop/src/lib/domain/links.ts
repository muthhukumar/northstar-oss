/** Tasks whose whole title is a web link (port of domain/Links.kt). */
const BARE = /^(?:https?:\/\/|www\.)\S+$/i

export function titleLink(title: string): string | null {
  const t = title.trim()
  if (!BARE.test(t)) return null
  return /^www\./i.test(t) ? `https://${t}` : t
}

export function cleanTitle(raw: string | null | undefined): string | null {
  const t = (raw ?? '').replace(/\s+/g, ' ').trim()
  if (!t || titleLink(t) != null) return null
  return t.length <= 200 ? t : t.slice(0, 199).trimEnd() + '…'
}

export function notesWithLink(url: string, notes: string): string {
  return notes.includes(url) ? notes : notes.trim() ? `${url}\n\n${notes}` : url
}

/** First http(s) link anywhere in the text. */
export function firstLink(text: string): string | null {
  return /https?:\/\/[^\s<>"')]+/i.exec(text)?.[0] ?? null
}

const GENERIC = new Set([
  'x', 'twitter', 'youtube', 'instagram', 'facebook', 'linkedin', 'reddit', 'tiktok', 'log in', 'login', 'sign in',
  'just a moment...', 'attention required!', 'access denied', '403 forbidden', '404 not found', 'page not found',
  'check out this chat', 'chatgpt', 'before you continue', 'before you continue to youtube',
])

/** A site's name or a login wall says nothing about the link. */
export function genericTitle(title: string, url: string): boolean {
  const t = title.toLowerCase().trim()
  let host = ''
  try {
    host = new URL(url).hostname.toLowerCase().replace(/^www\./, '').replace(/^m\./, '')
  } catch {}
  return t.length < 3 || t === host || t === host.split('.')[0] || GENERIC.has(t)
}

export function decodeEntities(s: string): string {
  const el = document.createElement('textarea')
  el.innerHTML = s.replace(/<[^>]+>/g, ' ')
  return el.value
}

/** Candidates in order: og:title, twitter:title, <title>. */
export function parseTitles(html: string): string[] {
  const metas = html.match(/<meta\s[^>]*>/gi) ?? []
  const meta = (key: string) => {
    const esc = key.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    const tag = metas.find((m) => new RegExp(`(?:property|name)\\s*=\\s*["']${esc}["']`, 'i').test(m))
    const m = tag && /content\s*=\s*("([^"]*)"|'([^']*)')/i.exec(tag)
    const v = m ? m[2] || m[3] : ''
    return v?.trim() ? v : null
  }
  const title = /<title[^>]*>([\s\S]*?)<\/title>/i.exec(html)?.[1] ?? null
  return [meta('og:title'), meta('twitter:title'), title].filter((x): x is string => !!x)
}
