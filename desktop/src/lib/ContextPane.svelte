<script lang="ts">
  import { app } from './state.svelte.js'
  import { addDays } from './domain/dates.js'
  import { summarize, fmtAvg } from './domain/insights.js'
  import { colorVar, dateText, deadlineText, longDate } from './format.js'
  import DayTimeline from './DayTimeline.svelte'
  import MonthGrid from './MonthGrid.svelte'
  import Constellation from './Constellation.svelte'
  import Icon from './Icon.svelte'

  const v = $derived(app.view)
  const sum = $derived(summarize(app.tasks, app.areas, app.projects, app.today, app.zone, app.settings.restDays))
  let day = $state<string | null>(null)
  const dueMarks = $derived.by(() => {
    const m = new Map<string, number>()
    for (const t of app.tasks) if (t.status === 'open' && t.due && t.due > app.today) m.set(t.due, (m.get(t.due) ?? 0) + 1)
    return m
  })
  const dayTasks = $derived(day ? app.tasks.filter((t) => t.status === 'open' && (t.due === day || t.deadline === day)) : [])
  const project = $derived(v.kind === 'project' ? app.projectById.get(v.id) ?? null : null)
  const timed = $derived(app.tasks.some((t) => t.status === 'open' && t.due === app.today && t.dueTime && !t.someday))
  const tomorrow = $derived(app.tasks.filter((t) => t.status === 'open' && t.due === addDays(app.today, 1)))
  const deadlines = $derived(
    app.tasks
      .filter((t) => t.status === 'open' && t.deadline && (!project || t.projectId === project.id))
      .sort((a, b) => a.deadline!.localeCompare(b.deadline!))
      .slice(0, 6),
  )
</script>

<aside class="ctx scroll">
  {#if v.kind === 'today'}
    {#if timed}
      <div class="tl"><DayTimeline /></div>
    {:else}
      <div class="card"><div class="h"><b>{longDate(app.today)}</b></div><p class="muted">Nothing at a set time today. Add a time to a task and it shows on a timeline here.</p></div>
      {#if tomorrow.length}
        <div class="card">
          <div class="h"><b>Tomorrow</b><span class="sp"></span><button class="btn ghost sm" onclick={() => app.go({ kind: 'plan', date: addDays(app.today, 1) })}><Icon name="plus" size={13} />Plan</button></div>
          {#each tomorrow.slice(0, 6) as t (t.id)}<button class="li" onclick={() => app.select(t.id)}><span class="dot2"></span>{t.title}</button>{/each}
        </div>
      {/if}
    {/if}
  {/if}
  {#if v.kind === 'upcoming'}
    <div class="card">
      <MonthGrid selected={day} marks={dueMarks} onPick={(d) => (day = d)} />
    </div>
    {#if day}
      <div class="card">
        <div class="h"><b>{longDate(day)}</b><span class="sp"></span><button class="btn ghost sm" onclick={() => app.go({ kind: 'plan', date: day! })}><Icon name="plus" size={13} />Plan</button></div>
        {#each dayTasks as t (t.id)}
          <button class="li" onclick={() => app.select(t.id)}><span class="dot2"></span>{t.title}{#if t.deadline === day && t.due !== day}<em>deadline</em>{/if}</button>
        {:else}
          <p class="muted">Free. Plan it to pull in tasks without a date.</p>
        {/each}
      </div>
    {:else}
      <p class="muted pad">Pick a day to see what’s on it, or plan it.</p>
    {/if}
  {/if}
  {#if v.kind !== 'today' || !timed}
    {#if v.kind === 'inbox' && app.inbox.length}
      <div class="card accent">
        <div class="big">{app.inbox.length}</div>
        <p>waiting to be sorted. Give each one a home: a day, a project, or Someday.</p>
        <button class="btn gold" onclick={() => app.go({ kind: 'review', inbox: true })}><Icon name="layers" size={14} />Process one by one</button>
      </div>
    {/if}
    {#if project}
      <div class="card">
        <div class="h"><i class="sq" style:background={colorVar(project.color)}></i><b>{project.name}</b><span class="sp"></span><button class="btn ghost sm" onclick={() => import('./ui.svelte.js').then(({ ui }) => ui.open({ kind: 'project', id: project.id, areaId: project.areaId }))}><Icon name="edit" size={13} />Edit</button></div>
        {#if project.deadline}<p class="kv"><Icon name="hour" size={13} />Deadline {dateText(project.deadline, app.today)} · {deadlineText(project.deadline, app.today)}</p>{/if}
        <p class="kv"><Icon name="list" size={13} />{project.sections.length} section{project.sections.length === 1 ? '' : 's'}</p>
        {#if !project.notes}<p class="muted">No notes. Add them from Edit.</p>{/if}
      </div>
    {/if}
    {#if deadlines.length}
      <div class="card">
        <div class="h"><b>Deadlines</b></div>
        {#each deadlines as t (t.id)}
          <button class="li" onclick={() => app.select(t.id)}><span class="dl" class:hot={t.deadline! <= app.today}>{deadlineText(t.deadline!, app.today)}</span>{t.title}</button>
        {/each}
      </div>
    {/if}
    <div class="card">
      <div class="h"><b>This week</b><span class="sp"></span><button class="btn ghost sm" onclick={() => app.go({ kind: 'insights' })}>Insights<Icon name="chr" size={13} /></button></div>
      <div class="stats">
        <div><span class="num">{sum.thisWeek}</span><span class="cap">{sum.fourWeekAverage === 0 ? 'done · first weeks' : sum.thisWeek >= sum.fourWeekAverage ? `done · above your ${fmtAvg(sum.fourWeekAverage)} average` : `done · average ${fmtAvg(sum.fourWeekAverage)}`}</span></div>
        <div><span class="num">{sum.streak}</span><span class="cap">{sum.streak === 0 ? 'streak paused' : sum.streakWaiting ? 'day streak · one task keeps it' : 'days in a row'}</span></div>
      </div>
      <Constellation sky={sum.sky} compact />
    </div>
  {/if}
</aside>

<style>
  .ctx { height: 100%; padding: 12px 16px 24px; display: flex; flex-direction: column; gap: 12px; min-height: 0; }
  .tl { flex: 1; min-height: 420px; display: flex; flex-direction: column; }
  .card { padding: 14px; border-radius: 14px; background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); display: flex; flex-direction: column; gap: 8px; }
  .card.accent { background: var(--ns-accent-soft); box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--ns-accent) 25%, transparent); }
  .card p { margin: 0; font-size: 13px; line-height: 19px; color: var(--ns-text-secondary); }
  .big { font: 600 34px/38px var(--ns-font-sans); color: var(--ns-accent-ink); }
  .h { display: flex; align-items: center; gap: 8px; font-size: 13px; }
  .sp { flex: 1; }
  .sq { width: 10px; height: 10px; border-radius: 3px; }
  :global(.btn.sm) { height: 26px; padding: 0 8px; font-size: 12px; }
  .li { display: flex; align-items: center; gap: 8px; padding: 6px 4px; border-radius: 7px; font-size: 13px; text-align: left; color: var(--ns-text); min-width: 0; }
  .li:hover { background: var(--ns-raised); }
  .li em { font-style: normal; font-size: 11px; color: var(--ns-accent-ink); margin-left: auto; }
  .dot2 { width: 6px; height: 6px; border-radius: 50%; background: var(--ns-line-strong); flex: none; }
  .dl { font-size: 11px; color: var(--ns-text-tertiary); width: 76px; flex: none; }
  .dl.hot { color: var(--ns-accent-ink); }
  .kv { display: flex; align-items: center; gap: 8px; }
  .muted { color: var(--ns-text-tertiary) !important; font-size: 12px !important; }
  .pad { padding: 0 4px; }
  .stats { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
  .stats div { display: flex; flex-direction: column; gap: 2px; }
  .num { font: 600 24px/28px var(--ns-font-sans); }
  .cap { font-size: 11px; line-height: 15px; color: var(--ns-text-tertiary); }
</style>
