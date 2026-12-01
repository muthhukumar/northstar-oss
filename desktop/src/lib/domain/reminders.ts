import type { Reminder, Task } from './model.js'
import { dueText, timeText } from '../format.js'

/** When reminders fire (port of domain/Reminders.kt). Instants are epoch ms in the local zone. */
export interface Alarm {
  key: string
  taskId: string
  at: number
  title: string
  body: string
}

function local(date: string, time: string): number {
  const [y, m, d] = date.split('-').map(Number)
  const [hh, mm] = time.split(':').map(Number)
  return new Date(y, m - 1, d, hh, mm).getTime()
}

export function instantOf(r: Reminder, task: Task, defaultTime: string): number | null {
  if ('date' in r) return local(r.date, r.time)
  if (!task.due) return null
  return local(task.due, task.dueTime ?? defaultTime) - r.before * 60_000
}

export function keyOf(taskId: string, r: Reminder): string {
  return 'before' in r ? `${taskId}|b${r.before}` : `${taskId}|a${r.date}T${r.time}`
}

function bodyFor(t: Task, today: string): string {
  if (!t.due) return 'Reminder'
  if (t.dueTime) return `${dueText(t.due, today)} at ${timeText(t.dueTime)}`
  const d = dueText(t.due, today)
  return 'Due ' + d[0].toLowerCase() + d.slice(1)
}

/** Every future alarm: open, not someday, after [now], plus a pending snooze. */
export function alarms(tasks: Task[], now: number, defaultTime: string, today: string): Alarm[] {
  const out: Alarm[] = []
  for (const t of tasks) {
    if (t.status !== 'open' || t.someday) continue
    const body = bodyFor(t, today)
    const snooze = t.snoozedUntil ? Date.parse(t.snoozedUntil) : null
    const fromRules: Alarm[] = []
    for (const r of t.reminders) {
      const at = instantOf(r, t, defaultTime)
      if (at != null && at > now) fromRules.push({ key: keyOf(t.id, r), taskId: t.id, at, title: t.title, body })
    }
    if (snooze != null && snooze > now) {
      out.push(...fromRules.filter((a) => a.at > snooze), { key: `${t.id}|snooze`, taskId: t.id, at: snooze, title: t.title, body })
    } else out.push(...fromRules)
  }
  return out.sort((a, b) => a.at - b.at)
}

export function describeReminder(r: Reminder, task: Task, today: string): string {
  if ('date' in r) return `${dueText(r.date, today)} ${timeText(r.time)}`
  const m = r.before
  if (m === 0) return task.dueTime ? `At ${timeText(task.dueTime)}` : 'Morning of'
  if (m < 60) return `${m} min before`
  if (m % 1440 === 0) return m / 1440 === 1 ? '1 day before' : `${m / 1440} days before`
  if (m % 60 === 0) return m / 60 === 1 ? '1 hour before' : `${m / 60} hours before`
  return `${m} min before`
}
