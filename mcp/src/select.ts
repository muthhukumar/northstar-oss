import type { Area, Project, Task } from './model.js'
import { anytimeView, inboxView, isInbox, started, todayView } from './views.js'

export function normalizeTag(tag: string): string {
  return tag.trim().replace(/^#/, '').toLowerCase()
}

export function hasTag(task: Task, tag: string): boolean {
  const want = normalizeTag(tag)
  return task.tags.some((t) => normalizeTag(t) === want)
}

export interface Claim {
  agent: string
  at: string
}

/**
 * A claim is visible in Activity, not exclusive. The last claim/end marker wins, so a comment after
 * a claim does not release it and a completion or release does.
 */
export function activeClaim(task: Task): Claim | null {
  const claim = /^Claimed by\s+(.+)$/i
  const end = /^(Released|Completed|Skipped|Restored|Reopened)\b/i
  for (let i = task.activity.length - 1; i >= 0; i--) {
    const entry = task.activity[i]
    const claimed = claim.exec(entry.text)
    if (claimed) return { agent: claimed[1].trim(), at: entry.at }
    if (end.test(entry.text)) return null
  }
  return null
}

export type Scope = 'today' | 'all'

export interface PickOptions {
  tag: string
  today: string
  scope: Scope
  includeClaimed?: boolean
}

export interface PickCandidate {
  id: string
  title: string
  section: string
  priority: number
  due: string | null
  claimedBy: string | null
}

export interface PickResult {
  task: Task | null
  section: string
  candidates: PickCandidate[]
  note?: string
}

interface Ordered {
  task: Task
  section: string
}

function eligible(task: Task, tag: string, today: string): boolean {
  return task.status === 'open' && !task.someday && started(task, today) && hasTag(task, tag)
}

/** The agent queue: the Today screen's order, filtered to the agent's tag. */
export function pick(
  tasks: Task[],
  areas: Area[],
  projects: Project[],
  opts: PickOptions,
): PickResult | null {
  const { tag, today, scope } = opts
  const ordered: Ordered[] = []
  const seen = new Set<string>()
  const add = (list: Task[], section: string) => {
    for (const task of list) {
      if (!task || seen.has(task.id) || !eligible(task, tag, today)) continue
      seen.add(task.id)
      ordered.push({ task, section })
    }
  }

  const todaySections = todayView(tasks, today)
  add(todaySections.northStar ? [todaySections.northStar] : [], 'North star')
  add(todaySections.fromEarlier, 'From earlier')
  add(todaySections.today, 'Today')
  add(todaySections.evening, 'This evening')
  add(todaySections.comingUp, 'Coming up')

  if (scope === 'all') {
    for (const group of anytimeView(tasks, areas, projects, today)) {
      const where = [group.area?.name, group.project?.name].filter(Boolean).join(' / ')
      add(group.tasks, where ? `Anytime · ${where}` : 'Anytime')
    }
    add(inboxView(tasks), 'Inbox')
    const rest = tasks
      .filter((t) => !seen.has(t.id) && eligible(t, tag, today))
      .sort(
        (a, b) =>
          (a.due ?? '9999-12-31').localeCompare(b.due ?? '9999-12-31') ||
          a.priority - b.priority ||
          a.order - b.order,
      )
    add(rest, 'Other')
  }

  const open = ordered.filter((c) => opts.includeClaimed || !activeClaim(c.task))
  const candidates: PickCandidate[] = open.slice(0, 5).map((c) => ({
    id: c.task.id,
    title: c.task.title,
    section: c.section,
    priority: c.task.priority,
    due: c.task.due,
    claimedBy: activeClaim(c.task)?.agent ?? null,
  }))

  if (!open.length) {
    const anywhere = tasks.filter((t) => eligible(t, tag, today))
    if (!anywhere.length) return null
    if (scope === 'today') {
      const inbox = anywhere.filter(isInbox).length
      const anytime = anywhere.filter((t) => !isInbox(t) && t.due == null).length
      const future = anywhere.filter((t) => t.due != null && t.due > today).length
      const parts = [
        inbox ? `${inbox} in Inbox` : '',
        anytime ? `${anytime} in Anytime` : '',
        future ? `${future} on future dates` : '',
      ].filter(Boolean)
      return {
        task: null,
        section: '',
        candidates: [],
        note: `${anywhere.length} task(s) tagged #${normalizeTag(tag)} are not on Today${
          parts.length ? ` (${parts.join(', ')})` : ''
        }. Retry with scope="all" to include them.`,
      }
    }
    return null
  }

  return { task: open[0].task, section: open[0].section, candidates }
}

export function describePriority(priority: number): string {
  return priority === 1
    ? '1 (highest)'
    : priority === 2
      ? '2 (high)'
      : priority === 3
        ? '3 (normal)'
        : '4 (none)'
}
