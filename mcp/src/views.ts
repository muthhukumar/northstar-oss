import { addDays, addMonths, compareDates, dateInZone, daysBetween, lastDayOfMonth, startOfWeek } from './dates.js'
import type { Area, Project, Section, Task } from './model.js'

/** How many days before a deadline a task shows in Today under "Coming up". */
export const DEADLINE_LEAD_DAYS = 2
/** Trash keeps tasks this long before purging (the app owns the purge). */
export const TRASH_DAYS = 30

export function isInbox(t: Task): boolean {
  return (
    t.status === 'open' &&
    t.parentId == null &&
    t.areaId == null &&
    t.projectId == null &&
    t.due == null &&
    t.start == null &&
    t.deadline == null &&
    !t.someday
  )
}

export function started(t: Task, today: string): boolean {
  return t.start == null || t.start <= today
}

function active(t: Task): boolean {
  return t.status === 'open' && !t.someday
}

export interface TodayView {
  northStar: Task | null
  fromEarlier: Task[]
  today: Task[]
  evening: Task[]
  comingUp: Task[]
}

/** Order inside Today: manual order when set, then priority, then due time, then creation. */
function todayComparator(a: Task, b: Task): number {
  return (
    (a.todayOrder ?? Number.MAX_VALUE) - (b.todayOrder ?? Number.MAX_VALUE) ||
    a.priority - b.priority ||
    // Kotlin's compareBy puts nulls first for nullable comparables.
    (a.dueTime ?? '').localeCompare(b.dueTime ?? '') ||
    a.order - b.order ||
    a.createdAt.localeCompare(b.createdAt)
  )
}

export function todayView(tasks: Task[], today: string): TodayView {
  const live = tasks.filter((t) => active(t) && started(t, today))
  const northStar = live.find((t) => t.northStarOn === today) ?? null
  const rest = live.filter((t) => t.id !== northStar?.id)
  const fromEarlier = rest
    .filter((t) => t.due != null && t.due < today)
    .sort((a, b) => compareDates(a.due!, b.due!) || a.priority - b.priority || a.order - b.order)
  const dueToday = rest.filter((t) => t.due === today || (t.due == null && t.start === today))
  const evening = dueToday.filter((t) => t.evening).sort(todayComparator)
  const day = dueToday.filter((t) => !t.evening).sort(todayComparator)
  const shown = new Set([...fromEarlier, ...dueToday].map((t) => t.id))
  const limit = addDays(today, DEADLINE_LEAD_DAYS)
  const comingUp = rest
    .filter(
      (t) =>
        !shown.has(t.id) &&
        t.deadline != null &&
        t.deadline <= limit &&
        (t.due == null || t.due > today),
    )
    .sort((a, b) => compareDates(a.deadline!, b.deadline!))
  return { northStar, fromEarlier, today: day, evening, comingUp }
}

export function inboxView(tasks: Task[]): Task[] {
  return tasks.filter(isInbox).sort((a, b) => b.createdAt.localeCompare(a.createdAt))
}

export type UpcomingGroup =
  | { kind: 'day'; date: string; tasks: Task[] }
  | { kind: 'week'; date: string; tasks: Task[] }
  | { kind: 'month'; month: string; tasks: Task[] }

/**
 * Upcoming: the next 14 days (including empty days, so it reads as a calendar), then weeks until
 * the end of the next month, then months. Mirrors Views.upcomingView with a Monday week start.
 */
export function upcomingView(tasks: Task[], today: string): UpcomingGroup[] {
  const future = tasks
    .filter(active)
    .flatMap((t) => {
      const planned = t.due ?? t.start ?? (t.deadline != null && t.deadline > today ? t.deadline : null)
      return planned != null && planned > today ? [{ date: planned, task: t }] : []
    })
    .sort((a, b) => compareDates(a.date, b.date) || a.task.priority - b.task.priority || a.task.order - b.task.order)

  const groups: UpcomingGroup[] = []
  const dayLimit = addDays(today, 14)
  for (let d = addDays(today, 1); d <= dayLimit; d = addDays(d, 1)) {
    groups.push({ kind: 'day', date: d, tasks: future.filter((x) => x.date === d).map((x) => x.task) })
  }
  const rest = future.filter((x) => x.date > dayLimit)
  const weekLimit = lastDayOfMonth(addMonths(today, 1))
  const weeks = new Map<string, Task[]>()
  for (const item of rest.filter((x) => x.date <= weekLimit)) {
    const start = startOfWeek(item.date)
    weeks.set(start, [...(weeks.get(start) ?? []), item.task])
  }
  for (const start of [...weeks.keys()].sort(compareDates)) {
    groups.push({ kind: 'week', date: start, tasks: weeks.get(start)! })
  }
  const months = new Map<string, Task[]>()
  for (const item of rest.filter((x) => x.date > weekLimit)) {
    const month = item.date.slice(0, 7)
    months.set(month, [...(months.get(month) ?? []), item.task])
  }
  for (const month of [...months.keys()].sort()) {
    groups.push({ kind: 'month', month, tasks: months.get(month)! })
  }
  return groups
}

export interface AnytimeGroup {
  area: Area | null
  project: Project | null
  tasks: Task[]
}

/** Anytime: active, started, no due date, not in Inbox; grouped by area → project. */
export function anytimeView(tasks: Task[], areas: Area[], projects: Project[], today: string): AnytimeGroup[] {
  const list = tasks.filter((t) => active(t) && started(t, today) && t.due == null && !isInbox(t) && t.parentId == null)
  const projectById = new Map(projects.map((p) => [p.id, p]))
  const areaById = new Map(areas.map((a) => [a.id, a]))
  const groups = new Map<string, { areaId: string | null; projectId: string | null; tasks: Task[] }>()
  for (const t of list) {
    const project = t.projectId ? projectById.get(t.projectId) : undefined
    const areaId = t.areaId ?? project?.areaId ?? null
    const key = `${t.projectId ?? ''}|${areaId ?? ''}`
    if (!groups.has(key)) groups.set(key, { areaId, projectId: t.projectId, tasks: [] })
    groups.get(key)!.tasks.push(t)
  }
  return [...groups.values()]
    .map((g) => ({
      area: g.areaId ? areaById.get(g.areaId) ?? null : null,
      project: g.projectId ? projectById.get(g.projectId) ?? null : null,
      tasks: g.tasks.sort((a, b) => a.order - b.order),
    }))
    .sort(
      (a, b) =>
        (a.area?.order ?? -1) - (b.area?.order ?? -1) ||
        (a.project?.order ?? -1) - (b.project?.order ?? -1),
    )
}

export function somedayView(tasks: Task[]): Task[] {
  return tasks.filter((t) => t.status === 'open' && t.someday).sort((a, b) => a.order - b.order)
}

export interface LogbookDay {
  date: string
  tasks: Task[]
}

export function logbookView(tasks: Task[], timeZone: string): LogbookDay[] {
  const done = tasks
    .filter((t) => (t.status === 'done' || t.status === 'skipped') && t.completedAt != null)
    .sort((a, b) => b.completedAt!.localeCompare(a.completedAt!))
  const byDay = new Map<string, Task[]>()
  for (const t of done) {
    const day = dateInZone(t.completedAt!, timeZone)
    byDay.set(day, [...(byDay.get(day) ?? []), t])
  }
  return [...byDay.entries()].sort((a, b) => b[0].localeCompare(a[0])).map(([date, list]) => ({ date, tasks: list }))
}

export function trashView(tasks: Task[]): Task[] {
  return tasks
    .filter((t) => t.status === 'trashed')
    .sort((a, b) => (b.trashedAt ?? '').localeCompare(a.trashedAt ?? ''))
}

/** Tasks in a project, grouped by section (null = no section). Completed tasks are excluded. */
export function projectView(tasks: Task[], project: Project): { section: Section | null; tasks: Task[] }[] {
  const open = tasks.filter((t) => t.projectId === project.id && t.status === 'open' && t.parentId == null)
  const bySection = new Map<string, Task[]>()
  for (const t of open) {
    const key = t.sectionId ?? ''
    bySection.set(key, [...(bySection.get(key) ?? []), t])
  }
  return [
    { section: null, tasks: (bySection.get('') ?? []).sort((a, b) => a.order - b.order) },
    ...[...project.sections]
      .sort((a, b) => a.order - b.order)
      .map((section) => ({
        section,
        tasks: (bySection.get(section.id) ?? []).sort((a, b) => a.order - b.order),
      })),
  ]
}

export function projectProgress(tasks: Task[], projectId: string): { done: number; total: number } {
  const all = tasks.filter((t) => t.projectId === projectId && t.parentId == null && t.status !== 'trashed')
  return { done: all.filter((t) => t.status === 'done').length, total: all.length }
}

export function allProjectProgress(tasks: Task[]): Map<string, { done: number; total: number }> {
  const out = new Map<string, { done: number; total: number }>()
  for (const t of tasks) {
    if (!t.projectId || t.parentId != null || t.status === 'trashed') continue
    const current = out.get(t.projectId) ?? { done: 0, total: 0 }
    current.total++
    if (t.status === 'done') current.done++
    out.set(t.projectId, current)
  }
  return out
}

export function subtasks(tasks: Task[], parentId: string): Task[] {
  return tasks
    .filter((t) => t.parentId === parentId && t.status !== 'trashed')
    .sort((a, b) => a.order - b.order)
}

export function daysUntil(today: string, date: string): number {
  return daysBetween(today, date)
}
