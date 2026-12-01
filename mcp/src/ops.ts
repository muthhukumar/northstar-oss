import { addDays, daysBetween, todayInZone } from './dates.js'
import type { Task } from './model.js'
import { newId } from './model.js'
import { afterComplete, describe } from './recurrences.js'
import { activeClaim } from './select.js'

/** Activity log is capped so a task document stays small (Firestore rule: ≤ 60). */
export const ACTIVITY_CAP = 50

/**
 * A port of android/core/domain/.../TaskOps.kt. Pure: every operation takes the clock so it is
 * testable, and returns the task documents the store should write.
 */
export class TaskOps {
  constructor(
    private readonly device: string,
    private readonly timeZone: string,
    private readonly clock: () => Date = () => new Date(),
  ) {}

  now(): string {
    return this.clock().toISOString()
  }

  today(): string {
    return todayInZone(this.timeZone, this.clock())
  }

  newId(): string {
    return newId()
  }

  /** Appends an activity entry, trimming to ACTIVITY_CAP like Task.log does. */
  log(task: Task, text: string): Task {
    return this.logAt(task, text, this.now())
  }

  private logAt(task: Task, text: string, at: string): Task {
    return {
      ...task,
      updatedAt: at,
      activity: [...task.activity, { at, text, device: this.device }].slice(-ACTIVITY_CAP),
    }
  }

  create(task: Task): Task {
    const at = this.now()
    const base: Task = { ...task, id: task.id || this.newId(), createdAt: at, updatedAt: at }
    return this.logAt(base, 'Created', at)
  }

  edit(_before: Task, after: Task, what = 'Edited'): Task {
    return this.log(after, what)
  }

  /**
   * A visible, non-exclusive claim. Returns null when this agent already holds the claim, so
   * asking twice appends nothing. A later comment does not release it; completion/release does.
   */
  claim(task: Task, agent: string, comment?: string): Task | null {
    if (activeClaim(task)?.agent.toLowerCase() === agent.toLowerCase()) return null
    let next = this.log(task, `Claimed by ${agent}`)
    if (comment?.trim()) next = this.log(next, `Comment: ${comment.trim()}`)
    return next
  }

  /**
   * Complete (or skip). A recurring task logs this occurrence as done and creates the next one,
   * exactly like TaskOps.complete: shifted start/deadline, reset checklist, occurrences + 1.
   */
  complete(task: Task, skip = false): Task[] {
    const at = this.now()
    const today = todayInZone(this.timeZone, this.clock())
    const done = this.logAt(
      {
        ...task,
        status: skip ? 'skipped' : 'done',
        completedAt: at,
        snoozedUntil: null,
      },
      skip ? 'Skipped' : 'Completed',
      at,
    )
    const rule = task.recurrence
    if (!rule) return [done]

    const nextDue = afterComplete(rule, rule.anchor ?? task.due, today)
    const doneOccurrence: Task = { ...done, recurrence: null }
    if (nextDue == null) return [doneOccurrence]

    const base = rule.anchor ?? task.due
    const shift = base ? daysBetween(base, nextDue) : 0
    const next: Task = {
      ...task,
      id: this.newId(),
      status: 'open',
      due: nextDue,
      start: task.start ? addDays(task.start, shift) : null,
      deadline: task.deadline ? addDays(task.deadline, shift) : null,
      checklist: task.checklist.map((item) => ({ ...item, done: false })),
      recurrence: { ...rule, occurrences: rule.occurrences + 1, anchor: null },
      northStarOn: null,
      todayOrder: null,
      snoozedUntil: null,
      detached: false,
      completedAt: null,
      trashedAt: null,
      trashedFrom: null,
      createdAt: at,
      updatedAt: at,
      activity: [],
    }
    const loggedNext = this.logAt(next, 'Repeats ' + lowerFirst(describe(rule)), at)
    return [doneOccurrence, loggedNext]
  }

  uncomplete(task: Task): Task {
    return this.log({ ...task, status: 'open', completedAt: null }, 'Reopened')
  }

  trash(task: Task): Task {
    return this.log(
      { ...task, status: 'trashed', trashedAt: this.now(), trashedFrom: task.status },
      'Deleted',
    )
  }

  restore(task: Task): Task {
    return this.log(
      { ...task, status: task.trashedFrom ?? 'open', trashedAt: null, trashedFrom: null },
      'Restored',
    )
  }

  /** Make [task] today's north star; clears it from any other task. One per day, as the app does. */
  setNorthStar(task: Task, all: Task[], today: string): Task[] {
    const at = this.now()
    const on = task.northStarOn !== today
    const previous = all
      .filter((t) => t.northStarOn === today && t.id !== task.id)
      .map((t) => ({ ...t, northStarOn: null, updatedAt: at }))
    const updated = this.logAt(
      {
        ...task,
        northStarOn: on ? today : null,
        due: on && (task.due == null || task.due > today) ? today : task.due,
      },
      on ? 'Set as north star' : 'Cleared north star',
      at,
    )
    return [...previous, updated]
  }

}

function lowerFirst(text: string): string {
  return text ? text[0].toLowerCase() + text.slice(1) : text
}
