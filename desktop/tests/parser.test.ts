import { readFileSync } from 'node:fs'
import { QuickAddParser } from '../src/lib/domain/parser.js'

const NAMES = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const data = JSON.parse(readFileSync(new URL('../../shared/nlp-cases.json', import.meta.url), 'utf8'))
const norm = (s: string) => s.toLowerCase().replace(/[\s_-]+/g, '')
const dest = new Set((data.destinations as string[]).map(norm))
const parser = new QuickAddParser(data.today, (n) => dest.has(norm(n)))
let fail = 0
for (const c of data.cases) {
  const p = parser.parse(c.input)
  const r = p.recurrence
  let repeat: string | undefined
  if (r) {
    repeat = `${r.freq}:${r.interval}:${r.mode}`
    if (r.weekdays.length) repeat += ':' + r.weekdays.map((d) => NAMES[d - 1]).join(',')
    else if (r.monthDay && 'day' in r.monthDay) repeat += `:day=${r.monthDay.day}`
  }
  const got: Record<string, unknown> = {
    title: p.title, due: p.due ?? undefined, time: p.dueTime ?? undefined, start: p.start ?? undefined,
    deadline: p.deadline ?? undefined, evening: p.evening || undefined, someday: p.someday || undefined,
    priority: p.priority ?? undefined, destination: p.destination ?? undefined,
    tags: p.tags.length ? p.tags : undefined, repeat,
  }
  for (const k of Object.keys(got)) if (got[k] === undefined) delete got[k]
  const a = JSON.stringify(got, Object.keys(got).sort())
  const e = JSON.stringify(c.expect, Object.keys(c.expect).sort())
  if (a !== e) { fail++; console.log(`FAIL ${c.input}\n  want ${e}\n  got  ${a}`) }
}
console.log(`${data.cases.length - fail}/${data.cases.length} parser cases pass`)
process.exit(fail ? 1 : 0)
