import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { test } from 'node:test'
import { repoRoot } from './config.js'
import { defaultTask, type Recurrence, type Task } from './model.js'
import { afterComplete, describe, next } from './recurrences.js'
import { pick } from './select.js'

interface RawRule {
  freq: Recurrence['freq']
  interval?: number
  mode?: Recurrence['mode']
  weekdays?: number[]
  monthDay?: { day: number } | { n: number; weekday: number }
  end?: { date: string } | { count: number }
  occurrences?: number
  anchor?: string
}

interface Vectors {
  today: string
  recurrences: { name: string; rule: RawRule; anchor: string; next: string | null }[]
  afterCompletion: { name: string; rule: RawRule; due: string; completedOn: string; next: string | null }[]
  descriptions: { rule: RawRule; text: string }[]
  selection: {
    tag: string
    expect: string[]
    tasks: {
      id: string
      title: string
      due?: string
      start?: string
      deadline?: string
      priority?: number
      evening?: boolean
      someday?: boolean
      tags?: string[]
      northStarOn?: string
      todayOrder?: number
      order?: number
    }[]
  }
}

const vectors = JSON.parse(
  readFileSync(join(repoRoot(), 'shared', 'domain-cases.json'), 'utf8'),
) as Vectors

function rule(raw: RawRule): Recurrence {
  return {
    freq: raw.freq,
    interval: raw.interval ?? 1,
    mode: raw.mode ?? 'schedule',
    weekdays: [...(raw.weekdays ?? [])].sort((a, b) => a - b),
    monthDay: raw.monthDay ?? null,
    end: raw.end ?? null,
    occurrences: raw.occurrences ?? 0,
    anchor: raw.anchor ?? null,
  }
}

test('shared recurrence vectors: next occurrence', () => {
  for (const c of vectors.recurrences) {
    assert.equal(next(rule(c.rule), c.anchor), c.next, c.name)
  }
})

test('shared recurrence vectors: after completion', () => {
  for (const c of vectors.afterCompletion) {
    assert.equal(afterComplete(rule(c.rule), c.due, c.completedOn), c.next, c.name)
  }
})

test('shared recurrence vectors: descriptions', () => {
  for (const c of vectors.descriptions) {
    assert.equal(describe(rule(c.rule)), c.text)
  }
})

test('shared selection vectors: pick returns the Today order', () => {
  const s = vectors.selection
  const tasks: Task[] = s.tasks.map((raw) => ({
    ...defaultTask(),
    id: raw.id,
    title: raw.title,
    due: raw.due ?? null,
    start: raw.start ?? null,
    deadline: raw.deadline ?? null,
    priority: raw.priority ?? 4,
    evening: raw.evening ?? false,
    someday: raw.someday ?? false,
    tags: raw.tags ?? [],
    northStarOn: raw.northStarOn ?? null,
    todayOrder: raw.todayOrder ?? null,
    order: raw.order ?? 0,
    createdAt: '2026-11-01T00:00:00.000Z',
    updatedAt: '2026-11-01T00:00:00.000Z',
  }))

  const result = pick(tasks, [], [], { tag: s.tag, today: vectors.today, scope: 'today' })
  assert.ok(result)
  assert.equal(result.task?.id, s.expect[0])
  assert.deepEqual(
    result.candidates.map((c) => c.id),
    s.expect,
  )
})
