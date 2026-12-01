<script lang="ts">
  import { app } from './state.svelte.js'
  import { summarize, staleProjects, fmtAvg } from './domain/insights.js'
  import { somedayView } from './domain/views.js'
  import { addDays } from './domain/dates.js'
  import { colorVar, dayLabel } from './format.js'
  import TaskRow from './TaskRow.svelte'
  import Constellation from './Constellation.svelte'
  import Icon from './Icon.svelte'

  const STEPS = ['Celebrate', 'Inbox', 'Projects', 'Someday', 'Next week']
  let step = $state(0)
  const s = $derived(summarize(app.tasks, app.areas, app.projects, app.today, app.zone, app.settings.restDays))
  let kept = $state(new Set<string>())
  const stale = $derived(staleProjects(app.tasks, app.projects, app.today, app.zone).filter((p) => !kept.has(p.id)))
  const someday = $derived(somedayView(app.viewTasks))
  const week = $derived(Array.from({ length: 7 }, (_, i) => addDays(app.today, i + 1)).map((d) => ({ d, n: app.tasks.filter((t) => t.status === 'open' && t.due === d).length })))
  const doneWeek = $derived(app.tasks.filter((t) => t.status === 'done' && t.completedAt && t.completedAt.slice(0, 10) > addDays(app.today, -7)))
</script>

<div class="wk">
  <header data-tauri-drag-region>
    <h1>Weekly review</h1>
    <span class="sp" data-tauri-drag-region></span>
    <ol class="steps">
      {#each STEPS as l, i (l)}<li><button class:on={i === step} class:past={i < step} onclick={() => (step = i)}><b>{i + 1}</b>{l}</button></li>{/each}
    </ol>
  </header>

  <div class="body scroll">
    {#if step === 0}
      <h2>You finished {doneWeek.length} task{doneWeek.length === 1 ? '' : 's'} this past week.</h2>
      <p class="lede">{s.fourWeekAverage ? `Your 4-week average is ${fmtAvg(s.fourWeekAverage)}.` : ''} {s.streak ? `${s.streak}-day streak.` : ''}</p>
      <div class="two">
        <Constellation sky={s.sky} />
        <div class="done scroll">{#each doneWeek.slice(0, 40) as t (t.id)}<div class="q"><Icon name="check" size={13} />{t.title}</div>{/each}</div>
      </div>
    {:else if step === 1}
      <h2>{app.inbox.length ? `${app.inbox.length} in the Inbox` : 'Inbox is empty'}</h2>
      <p class="lede">Give each one a home. Right-click for options, or process them one by one.</p>
      {#if app.inbox.length}<button class="btn gold" onclick={() => app.go({ kind: 'review', inbox: true })}><Icon name="layers" size={14} />Process one by one</button>{/if}
      <div class="list">{#each app.inbox as t (t.id)}<TaskRow task={t} />{/each}</div>
    {:else if step === 2}
      <h2>{stale.length ? `${stale.length} project${stale.length === 1 ? '' : 's'} haven’t moved in two weeks` : 'Every project is moving'}</h2>
      <p class="lede">Keep it, park it in Someday, or call it done.</p>
      <div class="cards">
        {#each stale as p (p.id)}
          {@const open = app.tasks.filter((t) => t.projectId === p.id && t.status === 'open')}
          <div class="pc">
            <button class="pt" onclick={() => app.go({ kind: 'project', id: p.id })}><i class="sq" style:background={colorVar(p.color)}></i>{p.name}</button>
            <span class="muted">{open.length} open{open[0] ? ` · next: ${open[0].title}` : ''}</span>
            <div class="acts">
              <button class="btn ghost" onclick={() => (kept = new Set([...kept, p.id]))}>Keep</button>
              <button class="btn ghost" onclick={() => app.bulkEdit(open, 'Moved to Someday', () => ({ someday: true, due: null, dueTime: null, evening: false }), `${p.name} parked in Someday`)}>Someday</button>
              <button class="btn ghost" onclick={() => app.completeProject(p)}>Complete</button>
            </div>
          </div>
        {/each}
      </div>
    {:else if step === 3}
      <h2>Someday · {someday.length}</h2>
      <p class="lede">Anything ready to come back? Right-click a task to schedule it, or delete what no longer matters.</p>
      <div class="list">{#each someday as t (t.id)}<TaskRow task={t} />{/each}</div>
    {:else}
      <h2>Next week</h2>
      <p class="lede">See how the days look. Plan a light one.</p>
      <div class="days">
        {#each week as w (w.d)}
          {@const l = dayLabel(w.d, app.today)}
          <button class="day" onclick={() => app.go({ kind: 'plan', date: w.d })}>
            <span class="dl">{l.label}</span><span class="muted">{l.sub ?? ''}</span>
            <span class="dn" class:free={!w.n}>{w.n ? `${w.n} task${w.n === 1 ? '' : 's'}` : 'Free'}</span>
            <span class="plan"><Icon name="plus" size={12} />Plan</span>
          </button>
        {/each}
      </div>
    {/if}
  </div>

  <footer>
    <button class="btn ghost" disabled={step === 0} onclick={() => step--}><Icon name="chl" size={14} />Back</button>
    <span class="sp"></span>
    {#if step < STEPS.length - 1}
      <button class="btn gold" onclick={() => step++}>Next: {STEPS[step + 1]}<Icon name="chr" size={14} /></button>
    {:else}
      <button class="btn gold" onclick={() => app.go({ kind: 'today' })}>Finish review</button>
    {/if}
  </footer>
</div>

<style>
  .wk { height: 100%; display: flex; flex-direction: column; }
  header { display: flex; align-items: center; gap: 16px; padding: 8px 28px; min-height: 56px; }
  h1 { margin: 0; font: 600 22px/28px var(--ns-font-sans); white-space: nowrap; }
  .sp { flex: 1; align-self: stretch; }
  .steps { display: flex; gap: 4px; list-style: none; margin: 0; padding: 0; }
  .steps button { display: flex; align-items: center; gap: 7px; height: 30px; padding: 0 10px; border-radius: 999px; font-size: 12px; color: var(--ns-text-tertiary); }
  .steps b { width: 18px; height: 18px; border-radius: 50%; display: grid; place-items: center; font-size: 10px; box-shadow: inset 0 0 0 1px var(--ns-line-strong); }
  .steps .on { background: var(--ns-surface); color: var(--ns-text); }
  .steps .on b, .steps .past b { background: var(--ns-accent); color: var(--ns-on-accent); box-shadow: none; }
  .body { flex: 1; min-height: 0; padding: 12px 28px 24px; display: flex; flex-direction: column; gap: 12px; container: list / inline-size; }
  h2 { margin: 0; font: 600 24px/30px var(--ns-font-sans); letter-spacing: -.3px; }
  .lede { margin: 0; color: var(--ns-text-secondary); font-size: 14px; }
  .btn { align-self: flex-start; }
  .two { display: grid; grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr); gap: 20px; align-items: start; }
  .done { max-height: 420px; }
  .q { display: flex; gap: 8px; align-items: center; padding: 6px 0; font-size: 13px; color: var(--ns-text-secondary); border-bottom: 1px solid var(--ns-line-subtle); }
  .q :global(.ic) { color: var(--ns-accent); flex: none; }
  .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 12px; }
  .pc { padding: 16px; border-radius: 14px; background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); display: flex; flex-direction: column; gap: 8px; }
  .pt { display: flex; align-items: center; gap: 8px; font-weight: 600; font-size: 15px; text-align: left; }
  .sq { width: 10px; height: 10px; border-radius: 3px; }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; }
  .acts { display: flex; gap: 6px; }
  .days { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 10px; }
  .day { display: flex; flex-direction: column; align-items: flex-start; gap: 4px; padding: 16px; border-radius: 14px; background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); text-align: left; }
  .day:hover { background: var(--ns-raised); }
  .dl { font-weight: 600; font-size: 15px; }
  .dn { margin-top: 8px; font-size: 13px; }
  .dn.free { color: var(--ns-accent-ink); }
  .plan { display: flex; align-items: center; gap: 4px; font-size: 12px; color: var(--ns-text-tertiary); opacity: 0; }
  .day:hover .plan { opacity: 1; }
  footer { display: flex; align-items: center; padding: 12px 28px; border-top: 1px solid var(--ns-line-subtle); }
  .btn:disabled { opacity: .4; }
</style>
