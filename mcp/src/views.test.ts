import assert from 'node:assert/strict'
import { test } from 'node:test'
import { defaultTask, type Area, type Project, type Task } from './model.js'
import {
  anytimeView,
  inboxView,
  logbookView,
  projectProgress,
  projectView,
  somedayView,
  todayView,
  trashView,
  upcomingView,
} from './views.js'

const TODAY = '2026-11-14'

let seq = 0
function task(overrides: Partial<Task>): Task {
  seq++
  return {
    ...defaultTask(),
    id: `t${String(seq).padStart(4, '0')}`,
    title: `task ${seq}`,
    order: seq,
    createdAt: `2026-11-01T00:${String(seq % 60).padStart(2, '0')}:00.000Z`,
    ...overrides,
  }
}

function ids(tasks: Task[]): string[] {
  return tasks.map((t) => t.id)
}

test('Today stacks north star, from earlier, today, evening and coming up', () => {
  const star = task({ northStarOn: TODAY, due: TODAY, priority: 3 })
  const earlierLate = task({ due: '2026-11-10', priority: 1 })
  const earlierEarly = task({ due: '2026-11-09', priority: 4 })
  const todayP2 = task({ due: TODAY, priority: 2 })
  const todayP1 = task({ due: TODAY, priority: 1 })
  const evening = task({ due: TODAY, evening: true, priority: 1 })
  const coming = task({ deadline: '2026-11-15', priority: 4 })
  const farDeadline = task({ deadline: '2026-11-20' })
  const future = task({ due: '2026-11-20' })
  const hiddenByStart = task({ due: TODAY, start: '2026-11-20' })
  const someday = task({ due: TODAY, someday: true })
  const inbox = task({})

  const view = todayView(
    [star, earlierLate, earlierEarly, todayP2, todayP1, evening, coming, farDeadline, future, hiddenByStart, someday, inbox],
    TODAY,
  )

  assert.equal(view.northStar?.id, star.id)
  assert.deepEqual(ids(view.fromEarlier), [earlierEarly.id, earlierLate.id])
  assert.deepEqual(ids(view.today), [todayP1.id, todayP2.id])
  assert.deepEqual(ids(view.evening), [evening.id])
  assert.deepEqual(ids(view.comingUp), [coming.id])
  assert.ok(!view.today.some((t) => t.id === hiddenByStart.id || t.id === someday.id || t.id === inbox.id))
})

test('todayOrder beats priority, and priority beats due time', () => {
  const manual = task({ due: TODAY, priority: 4, todayOrder: 1 })
  const p1 = task({ due: TODAY, priority: 1 })
  const p2 = task({ due: TODAY, priority: 2 })
  const p2Late = task({ due: TODAY, priority: 2, dueTime: '18:00' })
  const p2Early = task({ due: TODAY, priority: 2, dueTime: '09:00' })

  assert.deepEqual(
    ids(todayView([p1, manual, p2Late, p2Early, p2], TODAY).today),
    [manual.id, p1.id, p2.id, p2Early.id, p2Late.id],
  )
})

test('a task that starts today but has no due date is in Today', () => {
  const starting = task({ start: TODAY })
  assert.deepEqual(ids(todayView([starting], TODAY).today), [starting.id])
})

test('Inbox is unfiled open tasks, newest first; someday and dated tasks are out', () => {
  const older = task({ notes: 'x' })
  const newer = task({ order: 99 })
  const dated = task({ due: TODAY })
  const filed = task({ projectId: 'p1' })
  const someday = task({ someday: true })
  const subtask = task({ parentId: 'parent' })
  const done = task({ status: 'done' })

  assert.deepEqual(ids(inboxView([older, newer, dated, filed, someday, subtask, done])), [newer.id, older.id])
})

test('Upcoming: 14 calendar days, then weeks, then months', () => {
  const tomorrow = task({ due: '2026-11-15' })
  const nextMonth = task({ due: '2027-01-20' })
  const soonAfter = task({ due: '2026-11-29' })
  const today = task({ due: TODAY })
  const done = task({ due: '2026-11-16', status: 'done' })

  const groups = upcomingView([tomorrow, nextMonth, soonAfter, today, done], TODAY)
  assert.equal(groups.length, 14 + 1 + 1)
  assert.deepEqual(groups[0], { kind: 'day', date: '2026-11-15', tasks: [tomorrow] })
  const empty = groups[1]
  assert.equal(empty.kind, 'day')
  assert.deepEqual(empty.tasks, [])
  const week = groups.find((g) => g.kind === 'week')
  assert.deepEqual(week, { kind: 'week', date: '2026-11-23', tasks: [soonAfter] })
  const month = groups.find((g) => g.kind === 'month')
  assert.deepEqual(month, { kind: 'month', month: '2027-01', tasks: [nextMonth] })
})

test('Anytime groups by area → project and leaves Inbox out', () => {
  const areas: Area[] = [
    { id: 'a-home', name: 'Home', color: 'green', order: 1 },
    { id: 'a-work', name: 'Work', color: 'blue', order: 0 },
  ]
  const projects: Project[] = [
    { id: 'p-garden', name: 'Garden', areaId: 'a-home', color: 'green', notes: '', deadline: null, sections: [], order: 1, completed: false, layout: 'list' },
    { id: 'p-launch', name: 'Launch', areaId: 'a-work', color: 'blue', notes: '', deadline: null, sections: [], order: 0, completed: false, layout: 'list' },
  ]
  const garden = task({ projectId: 'p-garden', areaId: 'a-home' })
  const launch = task({ projectId: 'p-launch' })
  const areaOnly = task({ areaId: 'a-home' })
  const inbox = task({})
  const dated = task({ projectId: 'p-launch', due: TODAY })
  const hidden = task({ projectId: 'p-launch', start: '2026-12-01' })

  const groups = anytimeView([garden, launch, areaOnly, inbox, dated, hidden], areas, projects, TODAY)
  assert.deepEqual(
    groups.map((g) => ({ area: g.area?.name ?? null, project: g.project?.name ?? null, ids: ids(g.tasks) })),
    [
      { area: 'Work', project: 'Launch', ids: [launch.id] },
      { area: 'Home', project: null, ids: [areaOnly.id] },
      { area: 'Home', project: 'Garden', ids: [garden.id] },
    ],
  )
})

test('Someday, Trash and Logbook read the fields the app reads', () => {
  const someday2 = task({ someday: true, order: 2 })
  const someday1 = task({ someday: true, order: 1 })
  assert.deepEqual(ids(somedayView([someday2, someday1])), [someday1.id, someday2.id])

  const trashedOld = task({ status: 'trashed', trashedAt: '2026-11-01T00:00:00.000Z' })
  const trashedNew = task({ status: 'trashed', trashedAt: '2026-11-02T00:00:00.000Z' })
  assert.deepEqual(ids(trashView([trashedOld, trashedNew])), [trashedNew.id, trashedOld.id])

  const doneLate = task({ status: 'done', completedAt: '2026-11-13T23:30:00.000Z' })
  const doneEarly = task({ status: 'done', completedAt: '2026-11-13T01:00:00.000Z' })
  const skipped = task({ status: 'skipped', completedAt: '2026-11-12T10:00:00.000Z' })
  const open = task({})
  const days = logbookView([doneLate, doneEarly, skipped, open], 'UTC')
  assert.deepEqual(
    days.map((d) => ({ date: d.date, ids: ids(d.tasks) })),
    [
      { date: '2026-11-13', ids: [doneLate.id, doneEarly.id] },
      { date: '2026-11-12', ids: [skipped.id] },
    ],
  )
})

test('Logbook groups by the user’s zone, not UTC', () => {
  const nearMidnight = task({ status: 'done', completedAt: '2026-11-13T23:30:00.000Z' })
  const utc = logbookView([nearMidnight], 'UTC')
  const kolkata = logbookView([nearMidnight], 'Asia/Kolkata')
  assert.equal(utc[0].date, '2026-11-13')
  assert.equal(kolkata[0].date, '2026-11-14')
})

test('A project splits by section and counts progress', () => {
  const project: Project = {
    id: 'p1',
    name: 'Launch',
    areaId: null,
    color: 'blue',
    notes: '',
    deadline: null,
    sections: [
      { id: 's2', name: 'Later', order: 2, collapsed: false },
      { id: 's1', name: 'Now', order: 1, collapsed: false },
    ],
    order: 0,
    completed: false,
    layout: 'list',
  }
  const loose = task({ projectId: 'p1', order: 2 })
  const first = task({ projectId: 'p1', sectionId: 's1', order: 1 })
  const second = task({ projectId: 'p1', sectionId: 's2', order: 1 })
  const done = task({ projectId: 'p1', status: 'done' })
  const other = task({ projectId: 'p2' })
  const child = task({ projectId: 'p1', parentId: 'x' })

  const groups = projectView([loose, first, second, done, other, child], project)
  assert.deepEqual(
    groups.map((g) => ({ section: g.section?.name ?? null, ids: ids(g.tasks) })),
    [
      { section: null, ids: [loose.id] },
      { section: 'Now', ids: [first.id] },
      { section: 'Later', ids: [second.id] },
    ],
  )
  assert.deepEqual(projectProgress([loose, first, second, done, other], 'p1'), { done: 1, total: 4 })
})
