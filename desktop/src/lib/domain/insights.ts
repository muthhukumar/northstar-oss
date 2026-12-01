import { addDays, dateInZone, dayOfWeek, daysBetween, startOfWeek } from './dates.js'
import type { Area, Project, Task } from './model.js'

/** Port of domain/Insights.kt: compare only with your own recent average; streaks pause, never break on rest days. */
export interface Summary {
  /** 12 weeks × 7 days, oldest first, Monday first. null = a future day. */
  sky: (number | null)[][]
  thisWeek: number
  fourWeekAverage: number
  streak: number
  streakWaiting: boolean
  longestStreak: number
  partsOfDay: [string, number][]
  areas: [string, number][]
  total12Weeks: number
}

export function summarize(tasks: Task[], areas: Area[], projects: Project[], today: string, zone: string, restDays: number[] = []): Summary {
  const done = tasks.filter((t) => t.status === 'done' && t.completedAt)
  const byDay = new Map<string, number>()
  for (const t of done) {
    const d = dateInZone(t.completedAt!, zone)
    byDay.set(d, (byDay.get(d) ?? 0) + 1)
  }
  const thisMonday = startOfWeek(today)
  const firstMonday = addDays(thisMonday, -77)
  const sky = Array.from({ length: 12 }, (_, w) =>
    Array.from({ length: 7 }, (_, d) => {
      const day = addDays(firstMonday, w * 7 + d)
      return day > today ? null : byDay.get(day) ?? 0
    }),
  )
  const weekCount = (monday: string) => Array.from({ length: 7 }, (_, i) => byDay.get(addDays(monday, i)) ?? 0).reduce((a, b) => a + b, 0)
  const thisWeek = weekCount(thisMonday)
  const avg = [1, 2, 3, 4].map((i) => weekCount(addDays(thisMonday, -7 * i))).reduce((a, b) => a + b, 0) / 4
  const active = (d: string) => (byDay.get(d) ?? 0) > 0
  const rest = (d: string) => restDays.includes(dayOfWeek(d))
  const waiting = !active(today)
  let cursor = waiting ? addDays(today, -1) : today
  let streak = 0
  for (let guard = 0; guard < 400; guard++) {
    if (active(cursor)) streak++
    else if (!rest(cursor)) break
    cursor = addDays(cursor, -1)
  }
  let longest = 0
  let run = 0
  for (let d = firstMonday; d <= today; d = addDays(d, 1)) {
    if (active(d)) longest = Math.max(longest, ++run)
    else if (!rest(d)) run = 0
  }
  const recent = done.filter((t) => daysBetween(dateInZone(t.completedAt!, zone), today) < 28)
  const parts = ['Morning', 'Afternoon', 'Evening', 'Night']
  const partCounts = [0, 0, 0, 0]
  for (const t of recent) {
    const h = new Date(t.completedAt!).getHours()
    partCounts[h >= 5 && h <= 11 ? 0 : h >= 12 && h <= 16 ? 1 : h >= 17 && h <= 21 ? 2 : 3]++
  }
  const areaOf = (t: Task) => t.areaId ?? projects.find((p) => p.id === t.projectId)?.areaId ?? null
  const areaCounts = new Map<string | null, number>()
  for (const t of recent) areaCounts.set(areaOf(t), (areaCounts.get(areaOf(t)) ?? 0) + 1)
  const areaRows: [string, number][] = areas
    .map((a): [string, number] => [a.name, areaCounts.get(a.id) ?? 0])
    .filter((r) => r[1] > 0)
    .sort((a, b) => b[1] - a[1])
  if (areaCounts.get(null)) areaRows.push(['No area', areaCounts.get(null)!])
  return {
    sky,
    thisWeek,
    fourWeekAverage: avg,
    streak,
    streakWaiting: waiting && streak > 0,
    longestStreak: Math.max(longest, streak),
    partsOfDay: parts.map((p, i) => [p, partCounts[i]]),
    areas: areaRows,
    total12Weeks: sky.flat().reduce<number>((a, b) => a + (b ?? 0), 0),
  }
}

/** Projects with open tasks and no activity for [days] days. */
export function staleProjects(tasks: Task[], projects: Project[], today: string, zone: string, days = 14): Project[] {
  return projects.filter((p) => {
    if (p.completed) return false
    const mine = tasks.filter((t) => t.projectId === p.id && t.status !== 'trashed')
    if (!mine.some((t) => t.status === 'open')) return false
    const last = mine.map((t) => (t.completedAt && t.completedAt > t.updatedAt ? t.completedAt : t.updatedAt)).sort().pop()
    return !!last && daysBetween(dateInZone(last, zone), today) >= days
  })
}

export const fmtAvg = (d: number) => (d % 1 === 0 ? String(d) : d.toFixed(1))
