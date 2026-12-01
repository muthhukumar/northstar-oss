import assert from 'node:assert/strict'
import { test } from 'node:test'
import { defaultTask, encodeTask, type Task } from './model.js'
import { buildWrite, loadSnapshot, resolveArea, resolveProject, resolveTask, Store } from './store.js'
import { FakeDb, fields } from './testdb.js'

let seq = 0
function task(overrides: Partial<Task> = {}): Task {
  seq++
  return {
    ...defaultTask(),
    id: `u${String(seq).padStart(4, '0')}`,
    title: `task ${seq}`,
    order: seq,
    createdAt: '2026-11-01T00:00:00.000Z',
    updatedAt: '2026-11-01T00:00:00.000Z',
    ...overrides,
  }
}

test('a create writes the whole document with exists:false', () => {
  const t = task()
  const write = buildWrite(undefined, t)
  assert.ok(write)
  assert.equal(write.exists, false)
  assert.deepEqual(write.fields, encodeTask(t))
  assert.ok(write.mask?.includes('title'))
  assert.ok(write.mask?.includes('activity'))
  assert.equal(write.transforms, undefined)
})

test('an edit writes only the fields that changed', () => {
  const before = task({ title: 'old', notes: 'same', due: '2026-11-14' })
  const after = { ...before, title: 'new' }
  const write = buildWrite(before, after)
  assert.ok(write)
  assert.equal(write.exists, true)
  assert.deepEqual(write.mask, ['title'])
  assert.deepEqual(Object.keys(write.fields ?? {}), ['title'])
  assert.equal(write.transforms, undefined)
})

test('new activity is appended atomically with appendMissingElements', () => {
  const before = task({
    activity: [{ at: '2026-11-01T00:00:00.000Z', text: 'Created', device: 'phone' }],
  })
  const after = {
    ...before,
    activity: [
      ...before.activity,
      { at: '2026-11-14T08:00:00.000Z', text: 'Claimed by claude', device: 'claude' },
    ],
  }
  const write = buildWrite(before, after)
  assert.ok(write)
  assert.equal(write.mask?.includes('activity'), false)
  assert.equal(write.transforms?.length, 1)
  assert.equal(write.transforms?.[0].fieldPath, 'activity')
  assert.equal(write.transforms?.[0].appendMissingElements?.values.length, 1)
})

test('a rewritten activity list (trimmed to the cap) replaces the field', () => {
  const activity = Array.from({ length: 50 }, (_, i) => ({
    at: `2026-11-01T00:00:${String(i % 60).padStart(2, '0')}.000Z`,
    text: `entry ${i}`,
    device: 'phone',
  }))
  const before = task({ activity })
  const after = {
    ...before,
    activity: [...activity.slice(1), { at: '2026-11-14T08:00:00.000Z', text: 'Completed', device: 'claude' }],
  }
  const write = buildWrite(before, after)
  assert.ok(write)
  assert.ok(write.mask?.includes('activity'))
  assert.equal(write.transforms, undefined)
})

test('an edit that changes nothing produces no write', () => {
  const before = task()
  assert.equal(buildWrite(before, { ...before }), null)
})

test('Store.applyAll commits every related write in one batch', async () => {
  const db = new FakeDb()
  const before = task({ title: 'a' })
  db.seed(before)
  const store = new Store(db)
  const second = task({ title: 'b' })
  await store.applyAll([
    { before, after: { ...before, title: 'a2' } },
    { before: undefined, after: second },
  ])
  assert.equal(db.commits.length, 1)
  assert.equal(db.commits[0].length, 2)
  assert.equal(db.task(before.id).title, 'a2')
  assert.equal(db.task(second.id).title, 'b')
})

test('the fake database honours masks and appends, so a Store round-trip is faithful', async () => {
  const db = new FakeDb()
  const store = new Store(db)
  const created = { ...task({ title: 'round trip' }), activity: [{ at: '2026-11-01T00:00:00.000Z', text: 'Created', device: 'phone' }] }
  await store.apply(undefined, created)
  assert.equal(db.task(created.id).title, 'round trip')

  const withComment = {
    ...db.task(created.id),
    activity: [...db.task(created.id).activity, { at: '2026-11-14T08:00:00.000Z', text: 'Comment: hi', device: 'claude' }],
  }
  await store.apply(db.task(created.id), withComment)
  const after = db.task(created.id)
  assert.deepEqual(after.activity.map((a) => a.text), ['Created', 'Comment: hi'])
  assert.equal(after.title, 'round trip')
})

test('loadSnapshot decodes tasks, areas, projects and filters', async () => {
  const db = new FakeDb()
  db.seed(task({ title: 'one' }))
  db.seedArea('a1', fields({ name: 'Home', color: 'green', order: 1 }))
  db.seedProject('p1', fields({ name: 'Garden', areaId: 'a1', color: 'green', notes: '', order: 2 }))
  db.seedFilter('f1', fields({ name: 'Today', query: 'due:today', order: 3 }))

  const snap = await loadSnapshot(db)
  assert.equal(snap.tasks.length, 1)
  assert.deepEqual(snap.areas[0], { id: 'a1', name: 'Home', color: 'green', order: 1 })
  assert.equal(snap.projects[0].name, 'Garden')
  assert.equal(snap.projects[0].areaId, 'a1')
  assert.equal(snap.projects[0].layout, 'list')
  assert.deepEqual(snap.filters[0], { id: 'f1', name: 'Today', query: 'due:today', order: 3 })
})

test('resolveTask accepts an id or a unique prefix and explains ambiguity', () => {
  const a = task({ id: 'abcdef01', title: 'alpha' })
  const b = task({ id: 'abcdef02', title: 'beta' })
  const c = task({ id: 'ffff0000', title: 'gamma' })
  assert.equal(resolveTask([a, b, c], 'abcdef02').id, b.id)
  assert.equal(resolveTask([a, b, c], 'ffff').id, c.id)
  assert.throws(() => resolveTask([a, b, c], 'abcdef'), /ambiguous.*abcdef01.*abcdef02/s)
  assert.throws(() => resolveTask([a, b, c], 'zzz'), /No task matches/)
})

test('resolveProject and resolveArea accept an id, a prefix or a normalised name', () => {
  const projects = [
    { id: 'p1', name: 'Home Renovation', areaId: null, color: 'slate', notes: '', deadline: null, sections: [], order: 1, completed: false, layout: 'list' },
    { id: 'p2', name: 'Home', areaId: null, color: 'slate', notes: '', deadline: null, sections: [], order: 2, completed: false, layout: 'list' },
  ]
  const areas = [
    { id: 'a1', name: 'Work Stuff', color: 'slate', order: 1 },
    { id: 'a2', name: 'Personal', color: 'slate', order: 2 },
  ]
  assert.equal(resolveProject(projects, 'p2').id, 'p2')
  assert.equal(resolveProject(projects, 'home renovation').id, 'p1')
  assert.equal(resolveProject(projects, 'Home_Renovation').id, 'p1')
  assert.throws(() => resolveProject(projects, 'nope'), /No project matches/)
  assert.equal(resolveArea(areas, 'work stuff').id, 'a1')
  assert.equal(resolveArea(areas, 'Personal').id, 'a2')
})
