/**
 * Quick Add language — a port of android/core/nlp/QuickAddParser.kt, checked against
 * shared/nlp-cases.json (`npm run test:parser`).
 *
 * e.g. `Pay rent every 1st at 9am #home !p1`
 */
import { addDays, addMonths, dayOfWeek, isDate } from './dates.js'
import type { Recurrence } from './model.js'

export type TokenKind = 'date' | 'time' | 'start' | 'deadline' | 'repeat' | 'priority' | 'destination' | 'tag'

export interface Token {
  start: number
  /** exclusive */
  end: number
  kind: TokenKind
  text: string
}

export interface Parsed {
  title: string
  due: string | null
  dueTime: string | null
  start: string | null
  deadline: string | null
  evening: boolean
  someday: boolean
  priority: number | null
  recurrence: Recurrence | null
  destination: string | null
  tags: string[]
  tokens: Token[]
}

const WEEKDAYS: Record<string, number> = {
  mon: 1, monday: 1, tue: 2, tues: 2, tuesday: 2, wed: 3, wednesday: 3, thu: 4, thur: 4, thurs: 4,
  thursday: 4, fri: 5, friday: 5, sat: 6, saturday: 6, sun: 7, sunday: 7,
}
const MONTH_NAMES = ['january', 'february', 'march', 'april', 'may', 'june', 'july', 'august', 'september', 'october', 'november', 'december']
const MONTHS: Record<string, number> = {}
MONTH_NAMES.forEach((m, i) => {
  MONTHS[m] = i + 1
  MONTHS[m.slice(0, 3)] = i + 1
})
MONTHS.sept = 9

const byLen = (keys: string[]) => [...keys].sort((a, b) => b.length - a.length).join('|')
const wd = byLen(Object.keys(WEEKDAYS))
const mo = byLen(Object.keys(MONTHS))
const dateExpr = String.raw`today|tonight|tomorrow|tmrw|tmr|this\s+weekend|next\s+week|next\s+month|(?:next\s+)?(?:${wd})|in\s+\d{1,3}\s+(?:days?|weeks?|months?)|\d{1,2}(?:st|nd|rd|th)?\s+(?:${mo})(?:\s+\d{4})?|(?:${mo})\s+\d{1,2}(?:st|nd|rd|th)?(?:\s+\d{4})?|\d{1,2}/\d{1,2}(?:/\d{2,4})?`
const timeExpr = String.raw`(?:at\s+)?(?:noon|midnight|\d{1,2}(?::\d{2})?\s*(?:am|pm)|\d{1,2}:\d{2})`
const ordinal = String.raw`\d{1,2}(?:st|nd|rd|th)`
const repeatExpr = String.raw`every\s+(?:other\s+)?(?:day|weekday|weekend|week|month|year|\d{1,3}\s+(?:days?|weeks?|months?|years?)|(?:${wd})(?:\s*(?:,|and|&)\s*(?:${wd}))*|${ordinal}(?:\s+of\s+the\s+month)?|last\s+day(?:\s+of\s+the\s+month)?)(?:\s+after\s+(?:done|completion|completed))?`

const rx = (s: string) => new RegExp(String.raw`(?<![\w#@!])(?:${s})(?!\w)`, 'gi')

const RULES: { kind: TokenKind; re: RegExp }[] = [
  { kind: 'repeat', re: rx(repeatExpr) },
  { kind: 'start', re: rx(String.raw`(?:start|starts|starting|from)\s+(?:${dateExpr})`) },
  { kind: 'deadline', re: rx(String.raw`(?:by|deadline)\s+(?:${dateExpr})`) },
  { kind: 'date', re: rx(String.raw`(?:on\s+)?(?:${dateExpr}|someday|this\s+evening)`) },
  { kind: 'time', re: rx(timeExpr) },
  { kind: 'priority', re: /(?<!\S)!(?:p)?([1-4])(?!\S)/gi },
  { kind: 'destination', re: /(?<!\S)#([\p{L}\p{N}_-]+)/gu },
  { kind: 'tag', re: /(?<!\S)@([\p{L}\p{N}_-]+)/gu },
]

const pad = (n: number) => String(n).padStart(2, '0')
const iso = (y: number, m: number, d: number) => `${String(y).padStart(4, '0')}-${pad(m)}-${pad(d)}`

export class QuickAddParser {
  constructor(
    private readonly today: string,
    private readonly isDestination: (name: string) => boolean = () => false,
  ) {}

  parse(input: string): Parsed {
    const taken = new Array<boolean>(input.length).fill(false)
    const tokens: Token[] = []
    for (const rule of RULES) {
      rule.re.lastIndex = 0
      for (const m of input.matchAll(rule.re)) {
        const start = m.index!
        const end = start + m[0].length
        let clash = false
        for (let i = start; i < end; i++) if (taken[i]) clash = true
        if (clash) continue
        const kind: TokenKind = rule.kind === 'destination' && !this.isDestination(m[1]) ? 'tag' : rule.kind
        if (kind !== 'tag' && tokens.some((t) => t.kind === kind)) continue
        if (kind === 'date' && !this.validDate(m[0])) continue
        tokens.push({ start, end, kind, text: m[0] })
        for (let i = start; i < end; i++) taken[i] = true
      }
    }
    tokens.sort((a, b) => a.start - b.start)

    const out: Parsed = {
      title: '', due: null, dueTime: null, start: null, deadline: null, evening: false, someday: false,
      priority: null, recurrence: null, destination: null, tags: [], tokens,
    }
    for (const t of tokens) {
      const v = t.text.toLowerCase().replace(/\s+/g, ' ').trim()
      switch (t.kind) {
        case 'date': {
          const d = v.replace(/^on /, '')
          if (d === 'someday') out.someday = true
          else if (d === 'tonight' || d === 'this evening') {
            out.due = this.today
            out.evening = true
          } else out.due = this.date(d)
          break
        }
        case 'time':
          out.dueTime = this.time(v.replace(/^at /, '').replace(/ /g, ''))
          break
        case 'start':
          out.start = this.date(v.slice(v.indexOf(' ') + 1))
          break
        case 'deadline':
          out.deadline = this.date(v.slice(v.indexOf(' ') + 1))
          break
        case 'repeat':
          out.recurrence = this.repeat(v)
          break
        case 'priority':
          out.priority = Number(v.replace(/\D/g, ''))
          break
        case 'destination':
          out.destination = t.text.slice(1)
          break
        case 'tag': {
          const tag = t.text.slice(1)
          if (!out.tags.includes(tag)) out.tags.push(tag)
          break
        }
      }
    }
    if (out.recurrence && out.due == null) out.due = this.firstOccurrence(out.recurrence)
    if (out.dueTime && out.due == null && !out.someday) out.due = this.today
    if (out.dueTime && out.dueTime >= '18:00' && out.due === this.today) out.evening = true

    let title = ''
    let last = 0
    for (const t of tokens) {
      title += input.slice(last, t.start) + ' '
      last = t.end
    }
    title += input.slice(last)
    out.title = title.replace(/\s+/g, ' ').trim()
    return out
  }

  private validDate(raw: string): boolean {
    const d = raw.toLowerCase().replace(/\s+/g, ' ').trim().replace(/^on /, '')
    return d === 'someday' || d === 'tonight' || d === 'this evening' || this.date(d) != null
  }

  /** Next [weekday] strictly after [from]. */
  private next(from: string, weekday: number): string {
    const diff = (weekday - dayOfWeek(from) + 7) % 7 || 7
    return addDays(from, diff)
  }

  date(s: string): string | null {
    const today = this.today
    const d = s.trim().toLowerCase().replace(/\s+/g, ' ')
    switch (d) {
      case 'today':
      case 'tonight':
        return today
      case 'tomorrow':
      case 'tmr':
      case 'tmrw':
        return addDays(today, 1)
      case 'this weekend':
        return dayOfWeek(today) >= 6 ? today : this.next(today, 6)
      case 'next week':
        return this.next(today, 1)
      case 'next month':
        return `${addMonths(today, 1).slice(0, 7)}-01`
    }
    let m = /^in (\d+) (day|week|month)s?$/.exec(d)
    if (m) {
      const n = Number(m[1])
      return m[2] === 'day' ? addDays(today, n) : m[2] === 'week' ? addDays(today, n * 7) : addMonths(today, n)
    }
    m = /^(next )?(\w+)$/.exec(d)
    if (m && WEEKDAYS[m[2]]) {
      const w = WEEKDAYS[m[2]]
      if (!m[1]) return this.next(today, w)
      const monday = this.next(today, 1)
      return addDays(monday, (w - 1 + 7) % 7)
    }
    m = /^(\d{1,2})(?:st|nd|rd|th)? (\w+)(?: (\d{4}))?$/.exec(d)
    if (m && MONTHS[m[2]]) return this.dayMonth(Number(m[1]), MONTHS[m[2]], m[3] ? Number(m[3]) : null)
    m = /^(\w+) (\d{1,2})(?:st|nd|rd|th)?(?: (\d{4}))?$/.exec(d)
    if (m && MONTHS[m[1]]) return this.dayMonth(Number(m[2]), MONTHS[m[1]], m[3] ? Number(m[3]) : null)
    m = /^(\d{1,2})\/(\d{1,2})(?:\/(\d{2,4}))?$/.exec(d)
    if (m) {
      const month = Number(m[2])
      if (month < 1 || month > 12) return null
      const year = m[3] ? (Number(m[3]) < 100 ? 2000 + Number(m[3]) : Number(m[3])) : null
      return this.dayMonth(Number(m[1]), month, year)
    }
    return null
  }

  private dayMonth(day: number, month: number, year: number | null): string | null {
    const y = year ?? Number(this.today.slice(0, 4))
    const candidate = iso(y, month, day)
    if (!isDate(candidate)) return null
    if (year == null && candidate < this.today) {
      const nextYear = iso(y + 1, month, day)
      return isDate(nextYear) ? nextYear : null
    }
    return candidate
  }

  private time(s: string): string | null {
    if (s === 'noon') return '12:00'
    if (s === 'midnight') return '00:00'
    const m = /^(\d{1,2})(?::(\d{2}))?(am|pm)?$/.exec(s)
    if (!m) return null
    let h = Number(m[1])
    const min = Number(m[2] || '0')
    if (m[3] === 'am' && h === 12) h = 0
    if (m[3] === 'pm' && h < 12) h += 12
    return h <= 23 && min <= 59 ? `${pad(h)}:${pad(min)}` : null
  }

  private repeat(v: string): Recurrence | null {
    const afterRe = / after (done|completion|completed)$/
    const mode = afterRe.test(v) ? 'after' : 'schedule'
    let body = v.replace(/^every /, '').replace(afterRe, '')
    let interval = 1
    if (body.startsWith('other ')) {
      interval = 2
      body = body.slice(6)
    }
    const m = /^(\d+) (day|week|month|year)s?$/.exec(body)
    if (m) {
      interval = Math.max(1, Number(m[1]))
      body = m[2]
    }
    const rule = (freq: Recurrence['freq'], iv: number, extra: Partial<Recurrence> = {}): Recurrence => ({
      freq, interval: iv, mode, weekdays: [], monthDay: null, end: null, occurrences: 0, anchor: null, ...extra,
    })
    if (body === 'day') return rule('daily', interval)
    if (body === 'weekday') return rule('daily', 1, { weekdays: [1, 2, 3, 4, 5] })
    if (body === 'weekend') return rule('weekly', 1, { weekdays: [6, 7] })
    if (body === 'week') return rule('weekly', interval)
    if (body === 'month') return rule('monthly', interval)
    if (body === 'year') return rule('yearly', interval)
    if (body.startsWith('last day')) return rule('monthly', 1, { monthDay: { day: -1 } })
    if (/^\d/.test(body)) {
      const day = Math.min(31, Math.max(1, parseInt(body, 10)))
      return rule('monthly', 1, { monthDay: { day } })
    }
    const days = [...new Set(body.split(/\s*(?:,|and|&)\s*|\s+/).map((w) => WEEKDAYS[w]).filter(Boolean))].sort((a, b) => a - b)
    return days.length ? rule('weekly', interval, { weekdays: days }) : null
  }

  private firstOccurrence(r: Recurrence): string {
    if (r.weekdays.length) {
      let d = this.today
      while (!r.weekdays.includes(dayOfWeek(d))) d = addDays(d, 1)
      return d
    }
    if (r.freq === 'monthly' && r.monthDay && 'day' in r.monthDay) {
      const day = r.monthDay.day
      const inMonth = (anyDay: string) => {
        const [y, mo] = anyDay.split('-').map(Number)
        const len = new Date(Date.UTC(y, mo, 0)).getUTCDate()
        return iso(y, mo, day === -1 ? len : Math.min(day, len))
      }
      const here = inMonth(this.today)
      return here < this.today ? inMonth(addMonths(`${this.today.slice(0, 7)}-01`, 1)) : here
    }
    return this.today
  }
}
