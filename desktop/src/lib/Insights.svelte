<script lang="ts">
  import { app } from './state.svelte.js'
  import { summarize, fmtAvg } from './domain/insights.js'
  import Constellation from './Constellation.svelte'

  const s = $derived(summarize(app.tasks, app.areas, app.projects, app.today, app.zone, app.settings.restDays))
  const total = $derived(app.tasks.filter((t) => t.status === 'done').length)
  const partMax = $derived(Math.max(1, ...s.partsOfDay.map((p) => p[1])))
  const areaMax = $derived(Math.max(1, ...s.areas.map((p) => p[1])))
  const vsAvg = $derived(s.fourWeekAverage === 0 ? 'Your first weeks — the average starts after a month.' : s.thisWeek >= s.fourWeekAverage ? `Above your ${fmtAvg(s.fourWeekAverage)} a week average.` : `Your average is ${fmtAvg(s.fourWeekAverage)} a week. No pressure.`)
</script>

<div class="ins scroll">
  <header data-tauri-drag-region><h1>Insights</h1><span class="sub">The last 12 weeks, gently</span></header>
  <div class="grid">
    <section class="card sky"><div class="lbl">Constellation</div><Constellation sky={s.sky} /><p class="muted">{s.total12Weeks} finished in 12 weeks. Bigger, brighter stars are busier days; rest days stay dark, never red.</p></section>
    <section class="card"><div class="lbl">This week</div><div class="big">{s.thisWeek}</div><p>{vsAvg}</p></section>
    <section class="card"><div class="lbl">Streak</div><div class="big">{s.streak}<small> day{s.streak === 1 ? '' : 's'}</small></div><p>{s.streak === 0 ? 'Finish one task to start a new one.' : s.streakWaiting ? 'One task today keeps it going.' : 'Kept going today.'}{app.settings.restDays.length ? ' Rest days don’t break it.' : ''}</p></section>
    <section class="card"><div class="lbl">Longest streak</div><div class="big">{s.longestStreak}<small> days</small></div><p>In the last 12 weeks.</p></section>
    <section class="card"><div class="lbl">All time</div><div class="big">{total}</div><p>Tasks finished since you started.</p></section>
    <section class="card wide2"><div class="lbl">When you get things done</div>
      {#each s.partsOfDay as [p, n] (p)}<div class="bar"><span>{p}</span><i><b style:width="{(n / partMax) * 100}%"></b></i><em>{n}</em></div>{/each}
      <p class="muted">Last 4 weeks.</p>
    </section>
    <section class="card wide2"><div class="lbl">Where it went</div>
      {#each s.areas as [a, n] (a)}<div class="bar"><span>{a}</span><i><b style:width="{(n / areaMax) * 100}%"></b></i><em>{n}</em></div>{:else}<p class="muted">Nothing finished in the last 4 weeks yet.</p>{/each}
    </section>
  </div>
</div>

<style>
  .ins { height: 100%; padding: 8px 28px 40px; }
  header { display: flex; align-items: baseline; gap: 12px; min-height: 48px; padding-top: 8px; }
  h1 { margin: 0; font: 600 26px/32px var(--ns-font-sans); letter-spacing: -.5px; }
  .sub { color: var(--ns-text-tertiary); font-size: 13px; }
  .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 14px; }
  .card { padding: 18px; border-radius: 16px; background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); display: flex; flex-direction: column; gap: 8px; min-width: 0; }
  .sky { grid-column: 1 / -1; }
  .sky :global(svg) { max-height: 300px; }
  .wide2 { grid-column: span 2; }
  @media (max-width: 760px) { .wide2 { grid-column: 1 / -1; } }
  .big { font: 600 40px/44px var(--ns-font-sans); letter-spacing: -1px; }
  .big small { font-size: 15px; font-weight: 500; color: var(--ns-text-tertiary); letter-spacing: 0; }
  p { margin: 0; font-size: 13px; line-height: 19px; color: var(--ns-text-secondary); }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; }
  .bar { display: grid; grid-template-columns: 110px 1fr 36px; align-items: center; gap: 10px; font-size: 13px; }
  .bar span { color: var(--ns-text-secondary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .bar i { height: 8px; border-radius: 4px; background: var(--ns-line-subtle); overflow: hidden; }
  .bar b { display: block; height: 100%; border-radius: 4px; background: var(--ns-accent); }
  .bar em { font: 500 12px/1 var(--ns-font-mono); font-style: normal; color: var(--ns-text-tertiary); text-align: right; }
  .sky :global(.sky) { background: var(--ns-canvas); }
</style>
