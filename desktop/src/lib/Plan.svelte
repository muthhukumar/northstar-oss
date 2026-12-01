<script lang="ts">
  import { app } from './state.svelte.js'
  import { anytimeView, somedayView } from './domain/views.js'
  import { addDays } from './domain/dates.js'
  import { colorVar, dayLabel, longDate } from './format.js'
  import MonthGrid from './MonthGrid.svelte'
  import Icon from './Icon.svelte'

  /** Plan a day: pick undated tasks (Inbox, Anytime, Someday) to put on it. */
  let { date }: { date: string } = $props()
  let picked = $state(new Set<string>())
  let q = $state('')

  const match = (s: string) => !q.trim() || s.toLowerCase().includes(q.trim().toLowerCase())
  const groups = $derived.by(() => {
    const out: { key: string; label: string; color?: string; tasks: typeof app.tasks }[] = []
    const inbox = app.inbox.filter((t) => match(t.title))
    if (inbox.length) out.push({ key: 'inbox', label: 'Inbox', tasks: inbox })
    for (const g of anytimeView(app.tasks, app.areas, app.projects, app.today)) {
      const ts = g.tasks.filter((t) => !t.due && match(t.title))
      if (ts.length) out.push({ key: `${g.project?.id ?? g.area?.id}`, label: g.project?.name ?? g.area?.name ?? 'No project', color: colorVar((g.project ?? g.area)?.color), tasks: ts })
    }
    const some = somedayView(app.tasks).filter((t) => match(t.title))
    if (some.length) out.push({ key: 'someday', label: 'Someday', tasks: some })
    return out
  })
  const already = $derived(app.tasks.filter((t) => t.status === 'open' && t.due === date))
  const label = $derived(dayLabel(date, app.today))

  function toggle(id: string) {
    const n = new Set(picked)
    if (n.has(id)) n.delete(id)
    else n.add(id)
    picked = n
  }
  async function schedule() {
    const ts = [...picked].map((id) => app.byId.get(id)!).filter(Boolean)
    picked = new Set()
    await app.scheduleMany(ts, date === app.today ? 'today' : { date })
  }
</script>

<div class="pl">
  <header class="top" data-tauri-drag-region>
    <button class="back" onclick={() => app.back()}><Icon name="chl" size={15} />Back</button>
    <h1>Plan {label.label.toLowerCase() === 'today' || label.label.toLowerCase() === 'tomorrow' ? label.label.toLowerCase() : label.label}</h1>
    <span class="sub">{longDate(date)}</span>
    <span class="sp" data-tauri-drag-region></span>
    <input class="find" placeholder="Filter tasks" bind:value={q} />
    <button class="btn gold" disabled={!picked.size} onclick={schedule}>Schedule {picked.size || ''} for {label.label}</button>
  </header>
  <div class="body">
    <div class="scroll pick">
      {#each groups as g (g.key)}
        <section>
          <div class="lbl">{#if g.color}<i class="sq" style:background={g.color}></i>{/if}{g.label}<span class="n">{g.tasks.length}</span></div>
          {#each g.tasks as t (t.id)}
            <label class="opt" class:on={picked.has(t.id)}>
              <input type="checkbox" checked={picked.has(t.id)} onchange={() => toggle(t.id)} />
              <span>{t.title}</span>
              {#if t.deadline}<em>by {t.deadline.slice(5)}</em>{/if}
            </label>
          {/each}
        </section>
      {:else}
        <p class="muted">Nothing undated to pick from.</p>
      {/each}
    </div>
    <aside class="side scroll">
      <div class="card"><MonthGrid selected={date} onPick={(d) => app.go({ kind: 'plan', date: d }, false)} /></div>
      <div class="card">
        <div class="lbl">Already on {label.label}<span class="n">{already.length}</span></div>
        {#each already as t (t.id)}<div class="q">{t.dueTime ? `${t.dueTime} · ` : ''}{t.title}</div>{:else}<p class="muted">Free so far.</p>{/each}
      </div>
      <div class="nav">
        <button class="btn ghost" onclick={() => app.go({ kind: 'plan', date: addDays(date, -1) }, false)} disabled={date <= app.today}><Icon name="chl" size={14} />Previous day</button>
        <button class="btn ghost" onclick={() => app.go({ kind: 'plan', date: addDays(date, 1) }, false)}>Next day<Icon name="chr" size={14} /></button>
      </div>
    </aside>
  </div>
</div>

<style>
  .pl { height: 100%; display: flex; flex-direction: column; }
  .top { display: flex; align-items: center; gap: 14px; padding: 8px 24px; min-height: 56px; }
  .back { display: flex; align-items: center; gap: 4px; font-size: 13px; color: var(--ns-text-tertiary); }
  h1 { margin: 0; font: 600 22px/28px var(--ns-font-sans); white-space: nowrap; }
  .sub { color: var(--ns-text-tertiary); font-size: 13px; white-space: nowrap; }
  .sp { flex: 1; align-self: stretch; }
  .find { width: 220px; height: 32px; border: 0; border-radius: 9px; padding: 0 10px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); color: var(--ns-text); font-size: 13px; }
  .btn:disabled { opacity: .45; }
  .body { flex: 1; min-height: 0; display: grid; grid-template-columns: minmax(0, 1fr) 320px; gap: 24px; padding: 0 24px 24px; }
  .pick { columns: 360px; column-gap: 28px; padding-right: 8px; }
  section { break-inside: avoid; margin-bottom: 18px; }
  .lbl { display: flex; align-items: center; gap: 8px; padding: 8px 4px; }
  .sq { width: 8px; height: 8px; border-radius: 3px; }
  .opt { display: flex; align-items: center; gap: 10px; min-height: 32px; padding: 4px 8px; border-radius: 8px; font-size: 13px; cursor: pointer; }
  .opt:hover { background: var(--ns-surface); }
  .opt.on { background: var(--ns-accent-soft); }
  .opt input { accent-color: var(--ns-accent); }
  .opt span { flex: 1; min-width: 0; display: -webkit-box; -webkit-line-clamp: 2; line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; overflow-wrap: anywhere; }
  .opt em { font-style: normal; font-size: 11px; color: var(--ns-accent-ink); }
  .side { display: flex; flex-direction: column; gap: 12px; }
  .card { padding: 14px; border-radius: 14px; background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); }
  .q { font-size: 13px; padding: 5px 0; color: var(--ns-text-secondary); border-bottom: 1px solid var(--ns-line-subtle); }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; margin: 4px; }
  .nav { display: flex; justify-content: space-between; }
  @media (max-width: 1000px) { .body { grid-template-columns: 1fr; } .side { display: none; } }
</style>
