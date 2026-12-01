import { daysBetween, dayOfWeek } from './domain/dates.js'

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']
const LONG_MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']
const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
const LONG_DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']

const day = (d: string) => Number(d.slice(8, 10))
const month = (d: string) => Number(d.slice(5, 7))

export function dayName(d: string, long = false): string {
  return (long ? LONG_DAYS : DAYS)[dayOfWeek(d) - 1]
}

/** "12 Dec", plus the year when it isn't this year's. */
export function dateText(d: string, today: string): string {
  const base = `${day(d)} ${MONTHS[month(d) - 1]}`
  return d.slice(0, 4) === today.slice(0, 4) ? base : `${base} ${d.slice(0, 4)}`
}

/** What a row shows for a due date. */
export function dueText(d: string, today: string): string {
  const n = daysBetween(today, d)
  if (n === 0) return 'Today'
  if (n === 1) return 'Tomorrow'
  if (n === -1) return 'Yesterday'
  if (n > 1 && n < 7) return dayName(d)
  return dateText(d, today)
}

export function deadlineText(d: string, today: string): string {
  const n = daysBetween(today, d)
  if (n === 0) return 'due today'
  if (n === 1) return 'tomorrow'
  if (n > 1 && n <= 14) return `in ${n} days`
  if (n < 0) return `${-n} day${n === -1 ? '' : 's'} late`
  return dateText(d, today)
}

export function dayLabel(d: string, today: string): { label: string; sub?: string } {
  const n = daysBetween(today, d)
  const label = `${dayName(d)} ${day(d)}`
  if (n === 0) return { label, sub: 'Today' }
  if (n === 1) return { label, sub: 'Tomorrow' }
  if (n === -1) return { label, sub: 'Yesterday' }
  return { label, sub: n < -6 || n > 6 ? MONTHS[month(d) - 1] : undefined }
}

export function weekLabel(start: string): string {
  return `Week of ${day(start)} ${MONTHS[month(start) - 1]}`
}

export function monthLabel(ym: string): string {
  return `${LONG_MONTHS[Number(ym.slice(5, 7)) - 1]} ${ym.slice(0, 4)}`
}

export function longDate(d: string): string {
  return `${dayName(d, true)}, ${day(d)} ${LONG_MONTHS[month(d) - 1]}`
}

export function relTime(iso: string, now = Date.now()): string {
  const s = Math.max(0, Math.round((now - Date.parse(iso)) / 1000))
  if (s < 60) return 'just now'
  if (s < 3600) return `${Math.floor(s / 60)}m`
  if (s < 86400) return `${Math.floor(s / 3600)}h`
  if (s < 86400 * 7) return `${Math.floor(s / 86400)}d`
  const d = new Date(iso)
  return `${d.getDate()} ${MONTHS[d.getMonth()]}`
}

export function timeText(t: string): string {
  return t
}

export function colorVar(color: string | undefined | null): string {
  const c = (color ?? 'slate').toLowerCase()
  return `var(--ns-project-${['sky', 'mint', 'lilac', 'rose', 'sand', 'sage', 'coral', 'slate'].includes(c) ? c : 'slate'})`
}
