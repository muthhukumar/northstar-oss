import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Client } from '@modelcontextprotocol/sdk/client/index.js'
import { InMemoryTransport } from '@modelcontextprotocol/sdk/inMemory.js'
import type { Settings } from './config.js'
import { TaskOps } from './ops.js'
import { buildServer, type Ctx } from './server.js'
import { Store } from './store.js'
import { FakeDb, fields } from './testdb.js'
import type { Task } from './model.js'

const TODAY = '2026-11-15'
const NOW = new Date(`${TODAY}T08:00:00.000Z`)

interface Harness {
  client: Client
  db: FakeDb
  close(): Promise<void>
}

async function harness(): Promise<Harness> {
  const db = new FakeDb()
  const ops = new TaskOps('claude', 'UTC', () => NOW)
  const settings: Settings = {
    config: { apiKey: 'key', projectId: 'project', uid: 'uid', email: 'test@example.com', refreshToken: 'token' },
    agent: 'claude',
    tag: 'claude',
    timeZone: 'UTC',
  }
  const ctx: Ctx = { store: new Store(db), ops, settings, today: () => TODAY }
  const server = buildServer(ctx)
  const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair()
  await server.connect(serverTransport)
  const client = new Client({ name: 'test', version: '1' })
  await client.connect(clientTransport)
  return {
    client,
    db,
    async close() {
      await client.close()
      await server.close()
    },
  }
}

async function call(h: Harness, name: string, args: Record<string, unknown> = {}): Promise<{ json: any; error: string | null }> {
  const result = (await h.client.callTool({ name, arguments: args })) as {
    content: { type: string; text?: string }[]
    isError?: boolean
  }
  const text = result.content.find((c) => c.type === 'text')?.text ?? ''
  let json: any = null
  try {
    json = JSON.parse(text)
  } catch {
    json = null
  }
  return { json, error: result.isError ? text : null }
}

test('the server exposes the Phase 1 tools with instructions', async () => {
  const h = await harness()
  try {
    const { tools } = await h.client.listTools()
    assert.deepEqual(tools.map((t) => t.name).sort(), [
      'add_comment',
      'checklist_task',
      'claim_task',
      'complete_task',
      'create_project',
      'create_task',
      'get_task',
      'list_structure',
      'list_tasks',
      'pick_task',
      'recurrence_task',
      'release_task',
      'reminder_task',
      'reopen_task',
      'restore_task',
      'search_tasks',
      'set_north_star',
      'skip_task',
      'trash_task',
      'update_task',
    ])
    assert.match(h.client.getInstructions() ?? '', /priority is 1–4/i)
    assert.match(h.client.getInstructions() ?? '', /tagged #claude/)
    assert.match(h.client.getInstructions() ?? '', /never hard-delete/i)
  } finally {
    await h.close()
  }
})

test('create → pick → claim → comment → update → search → checklist → complete', async () => {
  const h = await harness()
  try {
    const created = await call(h, 'create_task', {
      title: 'Write the MCP plan',
      notes: '- sign in\n- pick a task',
      due: TODAY,
      due_time: '09:30',
      priority: 1,
      tags: ['claude'],
      checklist: ['draft', { text: 'review', done: true }],
    })
    assert.equal(created.error, null)
    const task = created.json.task as Task
    assert.equal(task.title, 'Write the MCP plan')
    assert.equal(task.due, TODAY)
    assert.equal(task.dueTime, '09:30')
    assert.equal(task.priority, 1)
    assert.deepEqual(task.tags, ['claude'])
    assert.equal(task.status, 'open')
    assert.deepEqual(task.checklist, { done: 1, total: 2 })

    const id = task.id
    const detail = (await call(h, 'get_task', { id })).json
    assert.equal(detail.notes, '- sign in\n- pick a task')
    assert.equal(detail.checklist.length, 2)
    // The New task screen's default reminder when a due time is set.
    assert.deepEqual(detail.reminders, [{ before: 0 }])
    assert.equal(detail.activity.at(-1)?.text, 'Created')
    const picked = await call(h, 'pick_task')
    assert.equal(picked.json.found, true)
    assert.equal(picked.json.task.id, id)
    assert.equal(picked.json.why, 'Today')

    const claimed = await call(h, 'claim_task', { id, comment: 'on it' })
    assert.equal(claimed.json.claimed, true)
    assert.equal(claimed.json.task.claimedBy, 'claude')
    const claimedAgain = await call(h, 'claim_task', { id })
    assert.equal(claimedAgain.json.alreadyClaimed, true)
    assert.equal(h.db.task(id).activity.filter((a) => a.text === 'Claimed by claude').length, 1)

    await call(h, 'add_comment', { id, text: 'halfway' })
    assert.ok(h.db.task(id).activity.some((a) => a.text === 'Comment: halfway'))

    const updated = await call(h, 'update_task', { id, due: '2026-11-18', add_tags: ['deep-work'] })
    assert.equal(updated.json.task.due, '2026-11-18')
    assert.deepEqual(updated.json.task.tags, ['claude', 'deep-work'])
    const moved = await call(h, 'update_task', { id, move_to_today: true })
    assert.equal(moved.json.task.due, TODAY)
    assert.equal(h.db.task(id).activity.at(-1)?.text, 'Moved to today')

    const found = await call(h, 'search_tasks', { query: '@claude due:today' })
    assert.equal(found.json.total, 1)
    assert.equal(found.json.tasks[0].id, id)

    const added = await call(h, 'checklist_task', { id, action: 'add', text: 'send' })
    assert.equal(added.json.checklist.length, 3)

    const completed = await call(h, 'complete_task', { id })
    assert.equal(completed.json.completed.status, 'done')
    assert.equal(completed.json.next, null)
    assert.equal(h.db.task(id).status, 'done')
    assert.equal(h.db.task(id).completedAt, NOW.toISOString())

    const logbook = await call(h, 'list_tasks', { view: 'logbook' })
    assert.equal(logbook.json.total, 1)
    assert.equal(logbook.json.groups[0].name, TODAY)
  } finally {
    await h.close()
  }
})

test('a recurring task advances through complete_task, and skip advances too', async () => {
  const h = await harness()
  try {
    const created = await call(h, 'create_task', {
      title: 'Water the plants',
      due: TODAY,
      tags: ['claude'],
      recurrence: { frequency: 'daily', interval: 1 },
    })
    const id = created.json.task.id
    const done = await call(h, 'complete_task', { id })
    assert.equal(done.json.completed.status, 'done')
    assert.equal(done.json.completed.repeating, null)
    assert.equal(done.json.next.due, '2026-11-16')
    assert.equal(done.json.next.repeating, 'Daily')
    const nextTask = h.db.task(done.json.next.id)
    assert.equal(nextTask.recurrence?.occurrences, 1)
    assert.equal(nextTask.activity.at(-1)?.text, 'Repeats daily')
    assert.equal(h.db.tasks().length, 2)

    const skipped = await call(h, 'skip_task', { id: done.json.next.id })
    assert.equal(skipped.json.skipped.status, 'skipped')
    assert.equal(skipped.json.next.due, '2026-11-17')
  } finally {
    await h.close()
  }
})

test('trash needs confirm and restore brings the previous status back', async () => {
  const h = await harness()
  try {
    const task = (await call(h, 'create_task', { title: 'stale', tags: ['claude'] })).json.task
    const refused = await call(h, 'trash_task', { id: task.id })
    assert.match(refused.error ?? '', /confirm:true/)

    const trashed = await call(h, 'trash_task', { id: task.id, confirm: true })
    assert.equal(trashed.json.task.status, 'trashed')
    assert.equal(trashed.json.restoresTo, 'open')

    const restored = await call(h, 'restore_task', { id: task.id })
    assert.equal(restored.json.task.status, 'open')
    assert.equal(h.db.task(task.id).activity.map((a) => a.text).slice(-2).join(','), 'Deleted,Restored')
  } finally {
    await h.close()
  }
})

test('project, section and area moves, and the north star', async () => {
  const h = await harness()
  try {
    h.db.seedArea('a1', fields({ name: 'Home', color: 'green', order: 1 }))
    h.db.seedProject('p1', fields({ name: 'Garden', areaId: 'a1', color: 'green', notes: '', order: 2 }))
    // FakeDb stores project sections as maps; seed them directly.
    h.db.projects.set('p1', {
      ...h.db.projects.get('p1')!,
      sections: {
        arrayValue: {
          values: [
            { mapValue: { fields: fields({ id: 's1', name: 'Doing', order: 1, collapsed: false }) } },
            { mapValue: { fields: fields({ id: 's2', name: 'Later', order: 2, collapsed: false }) } },
          ],
        },
      },
    })

    const structure = await call(h, 'list_structure')
    assert.equal(structure.json.projects[0].name, 'Garden')
    assert.deepEqual(structure.json.projects[0].sections.map((s: { name: string }) => s.name), ['Doing', 'Later'])

    const task = (
      await call(h, 'create_task', { title: 'prune roses', project: 'Garden', tags: ['claude'] })
    ).json.task
    assert.equal(task.project, 'Garden')
    assert.equal(task.area, 'Home', 'a project brings its area with it')
    assert.deepEqual(task.tags, ['claude'])

    const section = await call(h, 'update_task', { id: task.id, section: 'Doing' })
    const withSection = await call(h, 'get_task', { id: task.id })
    assert.equal(withSection.json.section, 'Doing')
    assert.equal(section.json.task.section, undefined, 'the compact row stays compact')

    const moved = await call(h, 'update_task', { id: task.id, area: 'Home', project: null })
    assert.equal(moved.json.task.project, null)
    assert.equal(moved.json.task.area, 'Home')
    const movedDetail = await call(h, 'get_task', { id: task.id })
    assert.equal(movedDetail.json.section, null)

    const star = await call(h, 'set_north_star', { id: task.id })
    assert.equal(h.db.task(task.id).northStarOn, TODAY)
    const list = await call(h, 'list_tasks', { view: 'today' })
    assert.equal(list.json.groups[0].name, 'North star')
    assert.equal(list.json.groups[0].tasks[0].id, task.id)

    const cleared = await call(h, 'set_north_star', { clear: true })
    assert.equal(cleared.json.cleared, true)
    assert.equal(h.db.task(task.id).northStarOn, null)
  } finally {
    await h.close()
  }
})

test('create_project writes the app fields, and tasks can live in its sections', async () => {
  const h = await harness()
  try {
    h.db.seedArea('a1', fields({ name: 'Home', color: 'green', order: 1 }))

    const made = await call(h, 'create_project', {
      name: 'Home Makeover',
      area: 'Home',
      color: 'mint',
      notes: 'Paint, tiles and shelves',
      deadline: '2026-12-01',
      layout: 'board',
      sections: ['Ideas', 'In Progress'],
    })
    assert.equal(made.error, null)
    const project = made.json.project
    assert.equal(project.name, 'Home Makeover')
    assert.equal(project.area, 'Home')
    assert.equal(project.color, 'mint')
    assert.deepEqual(
      project.sections.map((s: { name: string }) => s.name),
      ['Ideas', 'In Progress'],
    )

    const stored = h.db.project(project.id)
    assert.equal(stored.layout, 'board')
    assert.equal(stored.deadline, '2026-12-01')
    assert.equal(stored.completed, false)
    assert.equal(stored.sections[0]?.collapsed, false)

    const duplicate = await call(h, 'create_project', { name: 'home makeover' })
    assert.match(duplicate.error ?? '', /already exists/)

    const task = (
      await call(h, 'create_task', {
        title: 'Pick tiles',
        project: 'Home Makeover',
        section: 'Ideas',
        tags: ['claude'],
      })
    ).json.task
    assert.equal(task.project, 'Home Makeover')
    assert.equal(h.db.task(task.id).sectionId, project.sections[0].id)

    const structure = await call(h, 'list_structure')
    assert.equal(structure.json.projects[0].name, 'Home Makeover')
    assert.equal(structure.json.projects[0].sections[0].open, 1)
    assert.equal(structure.json.projects[0].sections[1].open, 0)
  } finally {
    await h.close()
  }
})

test('bad input is an error result, not a crash', async () => {
  const h = await harness()
  try {
    const unknown = await call(h, 'get_task', { id: 'does-not-exist' })
    assert.match(unknown.error ?? '', /No task matches/)

    const badDate = await call(h, 'create_task', { title: 'x', due: '2026-02-30' })
    assert.match(badDate.error ?? '', /calendar date|Invalid/i)

    const badQuery = await call(h, 'search_tasks', { query: 'priority:p9' })
    assert.match(badQuery.error ?? '', /Priority is p1 to p4/)
    assert.match(badQuery.error ?? '', /character 0/)
  } finally {
    await h.close()
  }
})

test('list_tasks narrows a view with FilterQuery; search_tasks runs saved filters', async () => {
  const h = await harness()
  try {
    const a = await call(h, 'create_task', { title: 'Urgent agent job', due: TODAY, priority: 1, tags: ['claude'] })
    await call(h, 'create_task', { title: 'Low agent job', due: TODAY, priority: 4, tags: ['claude'] })
    await call(h, 'create_task', { title: 'Mine', due: TODAY, priority: 1 })

    const today = await call(h, 'list_tasks', { view: 'today', query: '@claude priority:>=p2' })
    assert.equal(today.error, null)
    assert.deepEqual(today.json.groups.flatMap((g: any) => g.tasks.map((t: any) => t.id)), [a.json.task.id])

    const bad = await call(h, 'list_tasks', { view: 'today', query: 'due:someday-ish' })
    assert.match(bad.error ?? '', /at character/)

    h.db.seedFilter('f1', fields({ name: 'Agent queue', query: '@claude', order: 1 }))
    const saved = await call(h, 'search_tasks', { filter: 'agent queue', query: 'p:1' })
    assert.equal(saved.json.filter, 'Agent queue')
    assert.deepEqual(saved.json.tasks.map((t: any) => t.id), [a.json.task.id])

    const missing = await call(h, 'search_tasks', { filter: 'nope' })
    assert.match(missing.error ?? '', /Saved filters: Agent queue/)
    const empty = await call(h, 'search_tasks', {})
    assert.match(empty.error ?? '', /Pass a query/)
  } finally {
    await h.close()
  }
})

test('set_north_star sets (never toggles off) and replaces the current star', async () => {
  const h = await harness()
  try {
    const one = (await call(h, 'create_task', { title: 'One', due: TODAY })).json.task.id
    const two = (await call(h, 'create_task', { title: 'Two', due: TODAY })).json.task.id

    await call(h, 'set_north_star', { id: one })
    const again = await call(h, 'set_north_star', { id: one })
    assert.equal(again.json.alreadyNorthStar, true)
    assert.equal(h.db.task(one).northStarOn, TODAY, 'setting twice keeps the star')

    await call(h, 'set_north_star', { id: two })
    assert.equal(h.db.task(one).northStarOn, null)
    assert.equal(h.db.task(two).northStarOn, TODAY)

    const both = await call(h, 'set_north_star', { id: one, clear: true })
    assert.match(both.error ?? '', /not both/)
    assert.equal(h.db.task(two).northStarOn, TODAY)

    await call(h, 'set_north_star', { clear: true })
    assert.equal(h.db.task(two).northStarOn, null)
  } finally {
    await h.close()
  }
})

test('a completion comment is logged before "Completed", and the next occurrence starts clean', async () => {
  const h = await harness()
  try {
    const id = (await call(h, 'create_task', { title: 'Water plants', recurrence: { frequency: 'daily' } })).json.task.id
    const done = await call(h, 'complete_task', { id, comment: 'all watered' })
    assert.deepEqual(h.db.task(id).activity.slice(-2).map((e: any) => e.text), ['Comment: all watered', 'Completed'])
    const next = h.db.task(done.json.next.id)
    assert.ok(!next.activity.some((e: any) => e.text.startsWith('Comment:')), 'the comment stays on the finished occurrence')

    const skipId = (await call(h, 'create_task', { title: 'Gym', due: TODAY })).json.task.id
    await call(h, 'skip_task', { id: skipId, comment: 'rest day' })
    assert.deepEqual(h.db.task(skipId).activity.slice(-2).map((e: any) => e.text), ['Comment: rest day', 'Skipped'])
  } finally {
    await h.close()
  }
})
