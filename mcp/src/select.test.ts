import assert from 'node:assert/strict'
import { test } from 'node:test'
import { defaultTask, type Area, type Project, type Task } from './model.js'
import { activeClaim, describePriority, hasTag, normalizeTag, pick } from './select.js'

const TODAY = '2026-11-14'
const areas: Area[] = [{ id: 'a1', name: 'Work', color: 'blue', order: 0 }]
const projects: Project[] = [
  {
    id: 'p1',
    name: 'Launch',
    areaId: 'a1',
    color: 'blue',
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
    id: `s${String(seq).padStart(4, '0')}`,
    title: `task ${seq}`,
    order: seq,
    createdAt: `2026-11-01T00:${String(seq % 60).padStart(2, '0')}:00.000Z`,
    ...overrides,
  }
}

function claim(agent: string, at = '2026-11-14T08:00:00.000Z'): Task['activity'][number] {
  return { at, text: `Claimed by ${agent}`, device: agent }
}

test('normalizeTag and hasTag ignore case and a leading #', () => {
  assert.equal(normalizeTag(' #Claude '), 'claude')
  const t = task({ tags: ['Claude'] })
  assert.equal(hasTag(t, '#claude'), true)
  assert.equal(hasTag(t, 'other'), false)
})

test('pick follows Today order: north star, from earlier, today, evening, coming up', () => {
  const star = task({ tags: ['claude'], due: TODAY, northStarOn: TODAY })
  const earlier = task({ tags: ['claude'], due: '2026-11-10' })
  const today = task({ tags: ['claude'], due: TODAY, priority: 1 })
  const evening = task({ tags: ['claude'], due: TODAY, evening: true, priority: 1 })
  const coming = task({ tags: ['claude'], deadline: '2026-11-15' })
  const untagged = task({ due: TODAY, priority: 1 })

  const result = pick([untagged, coming, evening, today, earlier, star], areas, projects, {
    tag: 'claude',
    today: TODAY,
    scope: 'today',
  })
  assert.ok(result)
  assert.equal(result.task?.id, star.id)
  assert.equal(result.section, 'North star')
  assert.deepEqual(
    result.candidates.map((c) => c.id),
    [star.id, earlier.id, today.id, evening.id, coming.id],
  )

  const withoutStar = pick([untagged, coming, evening, today, earlier], areas, projects, {
    tag: 'claude',
    today: TODAY,
    scope: 'today',
  })
  assert.equal(withoutStar?.task?.id, earlier.id)
  assert.equal(withoutStar?.section, 'From earlier')
})

test('pick ignores tasks that are done, someday, hidden by start, or untagged', () => {
  const done = task({ tags: ['claude'], due: TODAY, status: 'done' })
  const someday = task({ tags: ['claude'], due: TODAY, someday: true })
  const hidden = task({ tags: ['claude'], due: TODAY, start: '2026-12-01' })
  const otherTag = task({ due: TODAY, tags: ['work'] })
  const good = task({ tags: ['claude'], due: TODAY, priority: 4 })

  const result = pick([done, someday, hidden, otherTag, good], areas, projects, {
    tag: 'claude',
    today: TODAY,
    scope: 'today',
  })
  assert.equal(result?.task?.id, good.id)
})

test('a claim hides a task unless includeClaimed is set', () => {
  const first = task({ tags: ['claude'], due: TODAY, priority: 1, todayOrder: 1 })
  const second = task({ tags: ['claude'], due: TODAY, priority: 1, todayOrder: 2 })
  const claimed = { ...first, activity: [claim('other-agent')] }

  const skipped = pick([claimed, second], areas, projects, {
    tag: 'claude',
    today: TODAY,
    scope: 'today',
  })
  assert.equal(skipped?.task?.id, second.id)

  const included = pick([claimed, second], areas, projects, {
    tag: 'claude',
    today: TODAY,
    scope: 'today',
    includeClaimed: true,
  })
  assert.equal(included?.task?.id, first.id)
  assert.equal(included?.candidates[0].claimedBy, 'other-agent')
})

test('claim detection: last claim wins; completion, skip or release clears it; comments do not', () => {
  const base = task({})
  assert.equal(activeClaim(base), null)
  assert.equal(activeClaim({ ...base, activity: [claim('claude')] })?.agent, 'claude')
  assert.equal(
    activeClaim({
      ...base,
      activity: [claim('claude'), { at: '2026-11-14T08:01:00.000Z', text: 'Comment: working on it', device: 'claude' }],
    })?.agent,
    'claude',
  )
  for (const marker of ['Released', 'Completed', 'Skipped', 'Restored', 'Reopened']) {
    assert.equal(
      activeClaim({
        ...base,
        activity: [claim('claude'), { at: '2026-11-14T08:02:00.000Z', text: marker, device: 'claude' }],
      }),
      null,
      `${marker} should clear the claim`,
    )
  }
  assert.equal(
    activeClaim({ ...base, activity: [claim('claude'), { at: '2026-11-14T09:00:00.000Z', text: 'Claimed by bob', device: 'bob' }] })?.agent,
    'bob',
  )
})

test('scope=today reports tagged tasks that live outside Today instead of offering them', () => {
  const inbox = task({ tags: ['claude'] })
  const future = task({ tags: ['claude'], due: '2026-11-20' })
  const result = pick([inbox, future], areas, projects, { tag: 'claude', today: TODAY, scope: 'today' })
  assert.ok(result)
  assert.equal(result.task, null)
  assert.equal(result.candidates.length, 0)
  assert.match(result.note ?? '', /not on Today/)
  assert.match(result.note ?? '', /1 in Inbox/)
  assert.match(result.note ?? '', /1 on future dates/)
  assert.match(result.note ?? '', /scope="all"/)
})

test('scope=all reaches Anytime and Inbox after Today', () => {
  const today = task({ tags: ['claude'], due: TODAY, priority: 4 })
  const anytimeTask = task({ tags: ['claude'], projectId: 'p1', priority: 1 })
  const inboxTask = task({ tags: ['claude'], priority: 1 })

  const result = pick([today, anytimeTask, inboxTask], areas, projects, {
    tag: 'claude',
    today: TODAY,
    scope: 'all',
  })
  assert.equal(result?.task?.id, today.id)
  assert.deepEqual(
    result?.candidates.map((c) => c.section),
    ['Today', 'Anytime · Work / Launch', 'Inbox'],
  )
})

test('pick returns null when nothing carries the tag', () => {
  const untagged = task({ due: TODAY })
  assert.equal(pick([untagged], areas, projects, { tag: 'claude', today: TODAY, scope: 'today' }), null)
  assert.equal(
    pick([task({ tags: ['claude'], status: 'done' })], areas, projects, {
      tag: 'claude',
      today: TODAY,
      scope: 'all',
    }),
    null,
  )
})

test('priority labels match the app’s inverse wording', () => {
  assert.equal(describePriority(1), '1 (highest)')
  assert.equal(describePriority(2), '2 (high)')
  assert.equal(describePriority(3), '3 (normal)')
  assert.equal(describePriority(4), '4 (none)')
})
