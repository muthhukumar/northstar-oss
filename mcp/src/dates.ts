/**
 * Date-only helpers. Northstar stores calendar dates as "yyyy-MM-dd" strings and instants as
 * ISO-8601 UTC timestamps. "Today" is always the user's local date, which is why the time zone is
 * explicit: a Docker container is UTC unless told otherwise.
 */

export function systemZone(): string {
  return (
    process.env.NORTHSTAR_TZ?.trim() ||
    Intl.DateTimeFormat().resolvedOptions().timeZone ||
    'UTC'
  )
}

const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})$/

export function isDate(value: unknown): value is string {
  if (typeof value !== 'string') return false
  const m = ISO_DATE.exec(value)
  if (!m) return false
  const d = new Date(Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3])))
  return d.toISOString().slice(0, 10) === value
}

export function isTime(value: unknown): value is string {
  return typeof value === 'string' && /^([01]\d|2[0-3]):[0-5]\d$/.test(value)
}

/** The calendar date in [timeZone] for an instant (ISO timestamp or Date). */
export function dateInZone(instant: string | Date, timeZone: string): string {
  const date = typeof instant === 'string' ? new Date(instant) : instant
  if (Number.isNaN(date.getTime())) return ''
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(date)
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? ''
  return `${get('year')}-${get('month')}-${get('day')}`
}

export function todayInZone(timeZone: string, now = new Date()): string {
  return dateInZone(now, timeZone)
}

export function addDays(date: string, n: number): string {
  const d = new Date(`${date}T00:00:00Z`)
  d.setUTCDate(d.getUTCDate() + n)
  return d.toISOString().slice(0, 10)
}

export function addWeeks(date: string, n: number): string {
  return addDays(date, n * 7)
}

export function addMonths(date: string, n: number): string {
  const [y, m, day] = date.split('-').map(Number)
  const target = new Date(Date.UTC(y, m - 1 + n, 1))
  const year = target.getUTCFullYear()
  const month = target.getUTCMonth() + 1
  const length = new Date(Date.UTC(year, month, 0)).getUTCDate()
  return iso(year, month, Math.min(day, length))
}

export function addYears(date: string, n: number): string {
  const [y, m, day] = date.split('-').map(Number)
  const year = y + n
  const length = new Date(Date.UTC(year, m, 0)).getUTCDate()
  return iso(year, m, Math.min(day, length))
}

export function dayOfWeek(date: string): number {
  // Kotlin: DayOfWeek.value, Monday = 1 … Sunday = 7.
  return ((new Date(`${date}T00:00:00Z`).getUTCDay() + 6) % 7) + 1
}

export function dayOfMonth(date: string): number {
  return Number(date.slice(8, 10))
}

export function daysBetween(from: string, to: string): number {
  return Math.round(
    (Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000,
  )
}

export function startOfWeek(date: string): string {
  return addDays(date, -(dayOfWeek(date) - 1))
}

export function nextOrSameWeekday(date: string, weekday: number): string {
  return addDays(date, (weekday - dayOfWeek(date) + 7) % 7)
}

export function startOfMonth(date: string): string {
  return `${date.slice(0, 7)}-01`
}

export function lastDayOfMonth(date: string): string {
  const [y, m] = date.split('-').map(Number)
  const length = new Date(Date.UTC(y, m, 0)).getUTCDate()
  return iso(y, m, length)
}

export function nthWeekdayOfMonth(date: string, n: number, weekday: number): string {
  const first = startOfMonth(date)
  const length = Number(lastDayOfMonth(date).slice(8, 10))
  const matches: number[] = []
  for (let d = 1; d <= length; d++) {
    if (dayOfWeek(iso(Number(first.slice(0, 4)), Number(first.slice(5, 7)), d)) === weekday) matches.push(d)
  }
  if (!matches.length) return lastDayOfMonth(date)
  const day = n < 0 ? matches[matches.length - 1] : matches[Math.min(n - 1, matches.length - 1)]
  return iso(Number(first.slice(0, 4)), Number(first.slice(5, 7)), day)
}

export function compareDates(a: string, b: string): number {
  return a === b ? 0 : a < b ? -1 : 1
}

/** "14 Nov 2026" — the style Recurrences.describe uses. */
export function describeDate(date: string): string {
  const [y, m, d] = date.split('-').map(Number)
  const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']
  return `${d} ${months[m - 1]} ${y}`
}

function iso(y: number, m: number, d: number): string {
  return `${String(y).padStart(4, '0')}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`
}
