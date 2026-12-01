import assert from 'node:assert/strict'
import { test } from 'node:test'
import { defaultTask, type Task } from './model.js'
import { ACTIVITY_CAP, TaskOps } from './ops.js'

const NOW = new Date('2026-11-14T08:30:00.000Z')
const ops = new TaskOps('claude', 'UTC', () => NOW)

let seq = 0
function task(overrides: Partial<Task> = {}): Task {
  seq++
  return {
    ...defaultTask(),
    id: `o${String(seq).padStart(4, '0')}`,
    title: `task ${seq}`,
    order: seq,
    createdAt: '2026-11-01T00:00:00.000Z',
    updatedAt: '2026-11-01T00:00:00.000Z',
    ...overrides,
  }
}

test('create stamps the clock, an id, and a "Created" activity entry', () => {
  const created = ops.create(task({ id: '', title: 'Write the plan' }))
  assert.match(created.id, /^[0-9a-f]{20}$/)
  assert.equal(created.createdAt, NOW.toISOString())
  assert.equal(created.updatedAt, NOW.toISOString())
  assert.deepEqual(created.activity, [
    { at: NOW.toISOString(), text: 'Created', device: 'claude' },
  ])
})

test('a log entry is capped like Task.log: keep the newest 50', () => {
  const activity = Array.from({ length: 70 }, (_, i) => ({
    at: `2026-10-${String((i % 28) + 1).padStart(2, '0')}T00:00:00.000Z`,
    text: `entry ${i}`,
    device: 'phone',
  }))
  const logged = ops.log(task({ activity }), 'Comment: newest')
  assert.equal(logged.activity.length, ACTIVITY_CAP)
  assert.equal(logged.activity.at(-1)?.text, 'Comment: newest')
  assert.equal(logged.activity.at(-1)?.device, 'claude')
  assert.equal(logged.activity[0].text, 'entry 21')
})

test('complete: status, completedAt, snooze cleared, one entry', () => {
  const before = task({ due: '2026-11-14', snoozedUntil: '2026-11-14T09:00:00.000Z' })
  const writes = ops.complete(before)
  assert.equal(writes.length, 1)
  const done = writes[0]
  assert.equal(done.status, 'done')
  assert.equal(done.completedAt, NOW.toISOString())
  assert.equal(done.snoozedUntil, null)
  assert.equal(done.activity.at(-1)?.text, 'Completed')
  assert.equal(done.recurrence, null)
})

test('skip uses status skipped and the word the app uses', () => {
  const writes = ops.complete(task({ due: '2026-11-14' }), true)
  assert.equal(writes[0].status, 'skipped')
  assert.equal(writes[0].activity.at(-1)?.text, 'Skipped')
})

test('completing a recurring task advances the series and resets the copy', () => {
  const before = task({
    due: '2026-11-01',
    start: '2026-10-30',
    deadline: '2026-11-05',
    checklist: [
      { id: 'c1', text: 'draft', done: true },
      { id: 'c2', text: 'send', done: true },
    ],
    recurrence: {
      freq: 'daily',
      interval: 1,
      mode: 'schedule',
      weekdays: [],
      monthDay: null,
      end: null,
      occurrences: 4,
      anchor: '2026-10-25',
    },
    northStarOn: '2026-11-01',
    todayOrder: 3,
    snoozedUntil: '2026-11-02T08:00:00.000Z',
    activity: [{ at: '2026-11-01T08:00:00.000Z', text: 'Created', device: 'phone' }],
  })

  const [done, next] = ops.complete(before)
  assert.equal(done.status, 'done')
  assert.equal(done.recurrence, null, 'the logbook row must not keep repeating')
  assert.equal(done.activity.at(-1)?.text, 'Completed')

  assert.notEqual(next.id, before.id)
  assert.equal(next.status, 'open')
  assert.equal(next.due, '2026-11-14')
  // anchor 25 Oct → 14 Nov is 20 days; start and deadline shift by the same amount.
  assert.equal(next.start, '2026-11-19')
  assert.equal(next.deadline, '2026-11-25')
  assert.deepEqual(next.checklist.map((i) => i.done), [false, false])
  assert.equal(next.recurrence?.occurrences, 5)
  assert.equal(next.recurrence?.anchor, null)
  assert.equal(next.northStarOn, null)
  assert.equal(next.todayOrder, null)
  assert.equal(next.snoozedUntil, null)
  assert.deepEqual(next.activity.map((a) => a.text), ['Repeats daily'])
  assert.equal(next.createdAt, NOW.toISOString())
})

test('a recurring task that has ended completes without a new copy', () => {
  const before = task({
    due: '2026-11-14',
    recurrence: {
      freq: 'daily',
      interval: 1,
      mode: 'schedule',
      weekdays: [],
      monthDay: null,
      end: { count: 1 },
      occurrences: 0,
      anchor: null,
    },
  })
  const writes = ops.complete(before)
  assert.equal(writes.length, 1)
  assert.equal(writes[0].status, 'done')
  assert.equal(writes[0].recurrence, null)
})

test('claim appends once, then refuses a second claim by the same agent', () => {
  const before = task({})
  const claim = ops.claim(before, 'claude', 'starting now')
  assert.ok(claim)
  assert.deepEqual(claim.activity.map((a) => a.text), ['Claimed by claude', 'Comment: starting now'])
  assert.equal(ops.claim(claim, 'claude'), null)
  assert.ok(ops.claim(claim, 'other-agent'))
})

test('a released task can be claimed again', () => {
  const claimed = ops.claim(task({}), 'claude')!
  const released = ops.log(claimed, 'Released')
  const again = ops.claim(released, 'claude')
  assert.ok(again)
  assert.equal(again.activity.at(-1)?.text, 'Claimed by claude')
})

test('uncomplete reopens and logs "Reopened"', () => {
  const done = task({ status: 'done', completedAt: '2026-11-13T08:00:00.000Z' })
  const reopened = ops.uncomplete(done)
  assert.equal(reopened.status, 'open')
  assert.equal(reopened.completedAt, null)
  assert.equal(reopened.activity.at(-1)?.text, 'Reopened')
})

test('trash remembers the previous status; restore puts it back', () => {
  const done = task({ status: 'done', completedAt: '2026-11-13T08:00:00.000Z' })
  const trashed = ops.trash(done)
  assert.equal(trashed.status, 'trashed')
  assert.equal(trashed.trashedAt, NOW.toISOString())
  assert.equal(trashed.trashedFrom, 'done')
  assert.equal(trashed.activity.at(-1)?.text, 'Deleted')

  const restored = ops.restore(trashed)
  assert.equal(restored.status, 'done')
  assert.equal(restored.trashedAt, null)
  assert.equal(restored.trashedFrom, null)
  assert.equal(restored.activity.at(-1)?.text, 'Restored')
})

test('north star: one per day, pulls a future or missing due date to today', () => {
  const other = task({ northStarOn: '2026-11-14' })
  const future = task({ due: '2026-11-20' })
  const writes = ops.setNorthStar(future, [other, future], '2026-11-14')
  const updatedOther = writes.find((t) => t.id === other.id)!
  const updated = writes.find((t) => t.id === future.id)!
  assert.equal(updatedOther.northStarOn, null)
  assert.equal(updated.northStarOn, '2026-11-14')
  assert.equal(updated.due, '2026-11-14')
  assert.equal(updated.activity.at(-1)?.text, 'Set as north star')
})

test('north star: toggling the current one clears it and leaves an earlier due date alone', () => {
  const yesterday = task({ due: '2026-11-13', northStarOn: '2026-11-14' })
  const writes = ops.setNorthStar(yesterday, [yesterday], '2026-11-14')
  assert.equal(writes[0].northStarOn, null)
  assert.equal(writes[0].due, '2026-11-13')
  assert.equal(writes[0].activity.at(-1)?.text, 'Cleared north star')
})
