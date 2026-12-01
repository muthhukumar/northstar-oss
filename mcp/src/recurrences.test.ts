import assert from 'node:assert/strict'
import { test } from 'node:test'
import type { Recurrence } from './model.js'
import { afterComplete, describe, next, ordinal } from './recurrences.js'

function rule(overrides: Partial<Recurrence> = {}): Recurrence {
  return {
    freq: 'daily',
    interval: 1,
    mode: 'schedule',
    weekdays: [],
    monthDay: null,
    end: null,
    occurrences: 0,
    anchor: null,
    ...overrides,
  }
}

test('daily: every N days', () => {
  assert.equal(next(rule(), '2026-11-14'), '2026-11-15')
  assert.equal(next(rule({ interval: 7 }), '2026-11-14'), '2026-11-21')
})

test('daily on chosen weekdays skips the others (Friday → Monday)', () => {
  // 2026-11-13 is a Friday.
  assert.equal(next(rule({ weekdays: [1, 2, 3, 4, 5] }), '2026-11-13'), '2026-11-16')
  assert.equal(next(rule({ weekdays: [6, 7] }), '2026-11-13'), '2026-11-14')
})

test('weekly: later day in the same week, else the first day n weeks on', () => {
  // Monday 2026-11-09, chosen Mon + Thu → Thursday 12.
  assert.equal(next(rule({ freq: 'weekly', weekdays: [1, 4] }), '2026-11-09'), '2026-11-12')
  // Saturday 14 → Monday 16 (weeks start Monday for rule maths).
  assert.equal(next(rule({ freq: 'weekly', weekdays: [1, 4] }), '2026-11-14'), '2026-11-16')
  // No weekdays: exactly N weeks later.
  assert.equal(next(rule({ freq: 'weekly' }), '2026-11-14'), '2026-11-21')
  assert.equal(next(rule({ freq: 'weekly', interval: 2 }), '2026-11-14'), '2026-11-28')
  // Saturday with Mon only → Monday two days later.
  assert.equal(next(rule({ freq: 'weekly', weekdays: [1] }), '2026-11-14'), '2026-11-16')
})

test('monthly: keeps the day, clamps to a short month, supports last and nth weekday', () => {
  assert.equal(next(rule({ freq: 'monthly', monthDay: { day: 31 } }), '2026-01-31'), '2026-02-28')
  assert.equal(next(rule({ freq: 'monthly', monthDay: { day: 15 } }), '2026-01-15'), '2026-02-15')
  assert.equal(next(rule({ freq: 'monthly', monthDay: { day: -1 } }), '2026-01-15'), '2026-02-28')
  assert.equal(next(rule({ freq: 'monthly', monthDay: { n: -1, weekday: 5 } }), '2026-01-15'), '2026-02-27')
  assert.equal(next(rule({ freq: 'monthly', monthDay: { n: 2, weekday: 1 } }), '2026-01-15'), '2026-02-09')
  assert.equal(next(rule({ freq: 'monthly', interval: 2, monthDay: { day: 1 } }), '2026-01-01'), '2026-03-01')
  assert.equal(next(rule({ freq: 'monthly' }), '2026-01-31'), '2026-02-28')
})

test('yearly: 29 February clamps to 28 in non-leap years', () => {
  assert.equal(next(rule({ freq: 'yearly' }), '2024-02-29'), '2025-02-28')
  assert.equal(next(rule({ freq: 'yearly' }), '2025-02-28'), '2026-02-28')
  assert.equal(next(rule({ freq: 'yearly', interval: 4 }), '2024-02-29'), '2028-02-29')
})

test('end: on a date and after a count', () => {
  const until = rule({ end: { date: '2026-11-12' } })
  assert.equal(next(until, '2026-11-10'), '2026-11-11')
  assert.equal(next(until, '2026-11-11'), '2026-11-12')
  assert.equal(next(until, '2026-11-12'), null)

  const count = rule({ end: { count: 3 } })
  assert.equal(next({ ...count, occurrences: 0 }, '2026-11-10'), '2026-11-11')
  assert.equal(next({ ...count, occurrences: 1 }, '2026-11-11'), '2026-11-12')
  assert.equal(next({ ...count, occurrences: 2 }, '2026-11-12'), null)
})

test('schedule mode steps past dates that are already in the past', () => {
  // A daily task due 1 Nov, completed on 14 Nov, lands on 14 Nov — today, not five overdue copies.
  assert.equal(afterComplete(rule(), '2026-11-01', '2026-11-14'), '2026-11-14')
  // A monthly task due 1 Nov, completed 14 Nov → 1 Dec.
  assert.equal(afterComplete(rule({ freq: 'monthly', monthDay: { day: 1 } }), '2026-11-01', '2026-11-14'), '2026-12-01')
  // When the next date is already today or later, it is used unchanged.
  assert.equal(afterComplete(rule(), '2026-11-13', '2026-11-14'), '2026-11-14')
})

test('after-completion mode counts from the completion day', () => {
  const after = rule({ mode: 'after', interval: 3 })
  assert.equal(afterComplete(after, '2026-11-01', '2026-11-14'), '2026-11-17')
  assert.equal(afterComplete(after, null, '2026-11-14'), '2026-11-17')
})

test('a rule that has ended returns null from afterComplete', () => {
  assert.equal(afterComplete(rule({ end: { count: 1 } }), '2026-11-01', '2026-11-14'), null)
})

test('describe speaks the app’s words', () => {
  assert.equal(describe(rule()), 'Daily')
  assert.equal(describe(rule({ interval: 3 })), 'Every 3 days')
  assert.equal(describe(rule({ weekdays: [1, 2, 3, 4, 5] })), 'Every weekday')
  assert.equal(describe(rule({ weekdays: [1, 3] })), 'Every Mon, Wed')
  assert.equal(describe(rule({ freq: 'weekly', weekdays: [1, 4] })), 'Weekly on Mon, Thu')
  assert.equal(describe(rule({ freq: 'weekly', interval: 2, weekdays: [4, 1] })), 'Every 2 weeks on Mon, Thu')
  assert.equal(describe(rule({ freq: 'monthly', monthDay: { day: 1 } })), 'Monthly on the 1st')
  assert.equal(describe(rule({ freq: 'monthly', monthDay: { day: -1 } })), 'Monthly on the last day')
  assert.equal(describe(rule({ freq: 'monthly', monthDay: { n: 2, weekday: 1 } })), 'Monthly on the 2nd Mon')
  assert.equal(describe(rule({ freq: 'monthly', monthDay: { n: -1, weekday: 5 } })), 'Monthly on the last Fri')
  assert.equal(describe(rule({ freq: 'yearly', interval: 2 })), 'Every 2 years')
  assert.equal(describe(rule({ mode: 'after' })), 'Daily after completion')
  assert.equal(describe(rule({ end: { date: '2026-12-01' } })), 'Daily until 1 Dec 2026')
  assert.equal(describe(rule({ end: { count: 5 } })), 'Daily · 5 times')
})

test('ordinals match the Kotlin helper', () => {
  assert.deepEqual([1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 101, 111].map(ordinal), [
    '1st', '2nd', '3rd', '4th', '11th', '12th', '13th', '21st', '22nd', '23rd', '101st', '111th',
  ])
})
