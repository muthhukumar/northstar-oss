import assert from 'node:assert/strict'
import { test } from 'node:test'
import { defaultTask, type Area, type Project, type Task } from './model.js'
import { ParseError, mentionsStatus, parse, run, subtaskParents, type Context } from './filter.js'

const TODAY = '2026-11-14'
const areas: Area[] = [{ id: 'a1', name: 'Work', color: 'blue', order: 0 }]
const projects: Project[] = [
  {
    id: 'p1',
    name: 'Home Renovation',
    areaId: 'a1',
    color: 'green',
    notes: '',
    deadline: null,
    sections: [],
    order: 0,
    completed: false,
    layout: 'list',
  },
]

let seq = 0
function task(overrides: Partial<Task>): Task {
  seq++
  return {
    ...defaultTask(),
    id: `f${String(seq).padStart(4, '0')}`,
    title: `task ${seq}`,
    order: seq,
    createdAt: `2026-11-01T00:${String(seq % 60).padStart(2, '0')}:00.000Z`,
    ...overrides,
  }
}

const ctx: Context = { today: TODAY, projects, areas, subtaskParents: new Set() }

function query(input: string, tasks: Task[]): string[] {
  return run(input, tasks, ctx).map((t) => t.id)
}

test('a bare word searches title, notes and checklist', () => {
  const inTitle = task({ title: 'buy milk' })
  const inNotes = task({ notes: 'remember the milk' })
  const inChecklist = task({ checklist: [{ id: 'c', text: 'milk', done: false }] })
  const none = task({ title: 'call bank' })
  assert.deepEqual(query('milk', [inTitle, inNotes, inChecklist, none]), [
    inTitle.id,
    inNotes.id,
    inChecklist.id,
  ])
  assert.deepEqual(query('"buy milk"', [inTitle, none]), [inTitle.id])
  assert.equal(parse('').type, 'all')
})

test('#name resolves a project or area; @name is always a tag', () => {
  const inProject = task({ projectId: 'p1' })
  const inArea = task({ areaId: 'a1' })
  const tagged = task({ tags: ['home-renovation'] })
  const other = task({})

  assert.deepEqual(query('#work', [inProject, inArea, tagged, other]), [inProject.id, inArea.id])
  assert.deepEqual(query('#home-renovation', [inProject, inArea, tagged, other]), [inProject.id])
  assert.deepEqual(query('#"home renovation"', [inProject, other]), [inProject.id])
  assert.deepEqual(query('@home-renovation', [inProject, tagged]), [tagged.id])
})

test('priority compares in the inverse direction: p1 is highest', () => {
  const p1 = task({ priority: 1, due: '2026-11-14' })
  const p2 = task({ priority: 2, due: '2026-11-14' })
  const p3 = task({ priority: 3, due: '2026-11-14' })
  // >=p2 means "p2 or better", i.e. numerically at most 2.
  assert.deepEqual(query('priority:>=p2', [p1, p2, p3]), [p1.id, p2.id])
  assert.deepEqual(query('p:>p2', [p1, p2, p3]), [p1.id])
  // <=p2 means "p2 or lower priority".
  assert.deepEqual(query('priority:<=p2', [p1, p2, p3]), [p2.id, p3.id])
  // A bare p1 is a text search, not a priority filter.
  assert.deepEqual(query('p1', [p1, p2, p3]), [])

  const hit = task({ priority: 1 })
  assert.deepEqual(query('priority:p1', [hit, p2]), [hit.id])
})

test('date fields understand today, tomorrow, relative days and circuits', () => {
  const overdue = task({ due: '2026-11-10' })
  const today = task({ due: TODAY })
  const inSeven = task({ due: '2026-11-21' })
  const none = task({})
  const startTomorrow = task({ start: '2026-11-15' })

  assert.deepEqual(query('due:<today', [overdue, today, inSeven, none]), [overdue.id])
  assert.deepEqual(query('due:today', [overdue, today, inSeven]), [today.id])
  assert.deepEqual(query('due:<=7d', [overdue, today, inSeven]), [overdue.id, today.id, inSeven.id])
  assert.deepEqual(query('due:none', [overdue, today, none]), [none.id])
  assert.deepEqual(query('due:any', [overdue, none]), [overdue.id])
  assert.deepEqual(query('due:overdue', [overdue, today]), [overdue.id])
  assert.deepEqual(query('start:tomorrow', [startTomorrow, today]), [startTomorrow.id])
})

test('is:, has: and no: map to the fields the app shows', () => {
  const open = task({ due: TODAY, deadline: '2026-11-20', notes: 'x', dueTime: '09:00' })
  const done = task({ status: 'done' })
  const someday = task({ someday: true })
  const repeating = task({
    recurrence: { freq: 'daily', interval: 1, mode: 'schedule', weekdays: [], monthDay: null, end: null, occurrences: 0, anchor: null },
  })
  const inbox = task({})
  const evening = task({ due: TODAY, evening: true })
  const tagged = task({ tags: ['claude'] })
  const trashed = task({ status: 'trashed', trashedAt: '2026-11-01T00:00:00.000Z' })
  const all = [open, done, someday, repeating, inbox, evening, tagged, trashed]

  assert.deepEqual(query('is:open', all), [open.id, evening.id, someday.id, repeating.id, inbox.id, tagged.id])
  assert.deepEqual(query('is:done', all), [done.id])
  assert.deepEqual(query('is:trashed', all), [trashed.id])
  assert.deepEqual(query('is:someday', all), [someday.id])
  assert.deepEqual(query('is:repeating', all), [repeating.id])
  assert.deepEqual(query('is:inbox', all), [repeating.id, inbox.id, tagged.id])
  assert.deepEqual(query('is:evening', all), [evening.id])

  assert.deepEqual(query('has:deadline', all), [open.id])
  assert.deepEqual(query('has:notes', all), [open.id])
  assert.deepEqual(query('has:time', all), [open.id])
  assert.deepEqual(query('has:checklist', all), [])

  assert.deepEqual(query('no:project', all), [
    open.id,
    evening.id,
    someday.id,
    repeating.id,
    inbox.id,
    tagged.id,
  ])
  assert.deepEqual(query('no:tags', all), [open.id, evening.id, someday.id, repeating.id, inbox.id])
})

test('subtasks are distinguished with has:subtasks', () => {
  const parent = task({})
  const child = task({ parentId: parent.id })
  const local: Context = { ...ctx, subtaskParents: subtaskParents([parent, child]) }
  const found = run('has:subtasks', [parent, child], local).map((t) => t.id)
  assert.deepEqual(found, [parent.id])
})

test('NOT, -, AND, OR and parentheses combine', () => {
  const home = task({ tags: ['home'], priority: 1 })
  const work = task({ tags: ['work'], priority: 2 })
  const inbox = task({ priority: 3 })

  assert.deepEqual(query('@home NOT priority:p1', [home, work, inbox]), [])
  assert.deepEqual(query('@work NOT priority:p1', [home, work, inbox]), [work.id])
  assert.deepEqual(query('-priority:p1', [home, work, inbox]), [work.id, inbox.id])
  assert.deepEqual(query('priority:p1 OR priority:p3', [home, work, inbox]), [home.id, inbox.id])
  assert.deepEqual(query('(priority:p1 OR priority:p2) AND @work', [home, work, inbox]), [work.id])
  assert.deepEqual(query('priority:p1 priority:p2', [home, work, inbox]), [])
})

test('errors carry a position, like the app’s parser', () => {
  const cases: [string, number, RegExp][] = [
    ['(', 1, /Expected a condition/],
    ['a OR', 2, /OR needs a condition after it/],
    ['OR a', 0, /OR needs a condition before it/],
    ['(a))', 3, /Unexpected \)/],
    ['priority:p9', 0, /Priority is p1 to p4/],
    ['due:soon', 0, /Use today, tomorrow/],
    ['is:everything', 0, /is: takes/],
    ['"unclosed', 0, /Missing closing quote/],
  ]
  for (const [input, position, message] of cases) {
    assert.throws(
      () => parse(input),
      (error: unknown) =>
        error instanceof ParseError && error.position === position && message.test(error.message),
      `expected ${input} to fail at ${position}`,
    )
  }
})

test('a query without is:open|done|trashed sees open tasks only, and trashed only on request', () => {
  const open = task({ title: 'alpha' })
  const done = task({ title: 'alpha', status: 'done' })
  const trashed = task({ title: 'alpha', status: 'trashed', trashedAt: '2026-11-01T00:00:00.000Z' })

  assert.equal(mentionsStatus(parse('alpha')), false)
  assert.equal(mentionsStatus(parse('alpha is:done')), true)
  assert.deepEqual(query('alpha', [open, done, trashed]), [open.id])
  assert.deepEqual(query('alpha is:done', [open, done, trashed]), [done.id])
})

test('results sort open first, then due, priority and order', () => {
  const late = task({ due: '2026-11-20', priority: 1 })
  const today = task({ due: TODAY, priority: 4 })
  const undated = task({})
  const done = task({ status: 'done', due: '2026-11-01' })

  assert.deepEqual(query('is:done OR is:open', [done, late, undated, today]), [
    today.id,
    late.id,
    undated.id,
    done.id,
  ])
})
