import {
  addDays,
  addMonths,
  addWeeks,
  addYears,
  dayOfWeek,
  dayOfMonth,
  describeDate,
  lastDayOfMonth,
  nextOrSameWeekday,
  nthWeekdayOfMonth,
  startOfWeek,
} from './dates.js'
import type { MonthDay, Recurrence, RepeatEnd } from './model.js'

/**
 * A faithful port of android/core/domain/.../Recurrences.kt. Pure: given a rule and an anchor
 * date, find the next occurrence. Kept in lockstep by shared/domain-cases.json.
 */
export const WEEKDAYS = [1, 2, 3, 4, 5]

export function next(rule: Recurrence, anchor: string): string | null {
  const n = Math.max(1, rule.interval)
  const candidate = nextCandidate(rule, anchor, n)
  const end = rule.end
  if (!end) return candidate
  if ('date' in end) return candidate <= end.date ? candidate : null
  return rule.occurrences + 1 < end.count ? candidate : null
}

function nextCandidate(rule: Recurrence, anchor: string, n: number): string {
  switch (rule.freq) {
    case 'daily':
      return rule.weekdays.length ? nextWeekday(anchor, rule.weekdays) : addDays(anchor, n)
    case 'weekly':
      return nextWeekly(anchor, n, rule.weekdays)
    case 'monthly':
      return nextMonthly(anchor, n, rule.monthDay)
    case 'yearly':
      return addYears(anchor, n)
  }
}

/**
 * Where the next occurrence goes after completing one.
 * Schedule mode: from the occurrence's due date, stepping past dates that are already in the past.
 * After-completion mode: from the completion day.
 */
export function afterComplete(rule: Recurrence, due: string | null, completedOn: string): string | null {
  if (rule.mode === 'after' || due == null) return next(rule, completedOn)
  let r = { ...rule }
  let d = next(r, due)
  if (d == null) return null
  let guard = 0
  while (d < completedOn && guard++ < 5000) {
    r = { ...r, occurrences: r.occurrences + 1 }
    d = next(r, d)
    if (d == null) return null
  }
  return d
}

function nextWeekday(anchor: string, days: number[]): string {
  const set = new Set(days)
  let d = addDays(anchor, 1)
  while (!set.has(dayOfWeek(d))) d = addDays(d, 1)
  return d
}

function nextWeekly(anchor: string, n: number, days: number[]): string {
  if (!days.length) return addWeeks(anchor, n)
  const sorted = [...days].sort((a, b) => a - b)
  const later = sorted.find((d) => d > dayOfWeek(anchor))
  if (later != null) return nextOrSameWeekday(anchor, later)
  // Weeks start Monday for rule maths.
  const weekStart = addWeeks(startOfWeek(anchor), n)
  return nextOrSameWeekday(weekStart, sorted[0])
}

function nextMonthly(anchor: string, n: number, md: MonthDay | null): string {
  const target = addMonths(`${anchor.slice(0, 7)}-01`, n)
  const length = Number(lastDayOfMonth(target).slice(8, 10))
  if (md == null) return `${target.slice(0, 8)}${String(Math.min(dayOfMonth(anchor), length)).padStart(2, '0')}`
  if ('day' in md) {
    if (md.day === -1) return lastDayOfMonth(target)
    return `${target.slice(0, 8)}${String(Math.min(md.day, length)).padStart(2, '0')}`
  }
  return nthWeekdayOfMonth(target, md.n, md.weekday)
}

/** Human description, e.g. "Every 2 weeks on Mon, Thu", "Every weekday", "Monthly on the last Fri". */
export function describe(rule: Recurrence): string {
  const n = rule.interval
  let base: string
  switch (rule.freq) {
    case 'daily':
      if (sameDays(rule.weekdays, WEEKDAYS)) base = 'Every weekday'
      else if (rule.weekdays.length) base = 'Every ' + days(rule.weekdays)
      else if (n === 1) base = 'Daily'
      else base = `Every ${n} days`
      break
    case 'weekly':
      base = (n === 1 ? 'Weekly' : `Every ${n} weeks`) +
        (rule.weekdays.length ? ' on ' + days(rule.weekdays) : '')
      break
    case 'monthly':
      base = (n === 1 ? 'Monthly' : `Every ${n} months`)
      if (rule.monthDay) {
        if ('day' in rule.monthDay) {
          base += rule.monthDay.day === -1 ? ' on the last day' : ` on the ${ordinal(rule.monthDay.day)}`
        } else {
          base += ` on the ${rule.monthDay.n === -1 ? 'last' : ordinal(rule.monthDay.n)} ${short(rule.monthDay.weekday)}`
        }
      }
      break
    case 'yearly':
      base = n === 1 ? 'Yearly' : `Every ${n} years`
      break
  }
  const mode = rule.mode === 'after' ? ' after completion' : ''
  let end = ''
  if (rule.end) end = 'date' in rule.end ? ` until ${describeDate(rule.end.date)}` : ` · ${rule.end.count} times`
  return base + mode + end
}

export function ordinal(i: number): string {
  const suffix = i % 100 >= 11 && i % 100 <= 13
    ? 'th'
    : i % 10 === 1
      ? 'st'
      : i % 10 === 2
        ? 'nd'
        : i % 10 === 3
          ? 'rd'
          : 'th'
  return `${i}${suffix}`
}

const NAMES = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

function short(weekday: number): string {
  return NAMES[weekday - 1] ?? ''
}

function days(ds: number[]): string {
  return [...ds].sort((a, b) => a - b).map(short).join(', ')
}

function sameDays(a: number[], b: number[]): boolean {
  return a.length === b.length && [...a].sort((x, y) => x - y).every((v, i) => v === [...b].sort((x, y) => x - y)[i])
}

/** Normalises a rule written by a client into the shape Codec.encodeRule produces. */
export function normaliseEnd(end: RepeatEnd | null): RepeatEnd | null {
  return end
}
