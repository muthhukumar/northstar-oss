<script lang="ts">
  import { app } from './state.svelte.js'
  import { ui } from './ui.svelte.js'
  import { PROJECT_COLORS, newId, type Recurrence, type Task } from './domain/model.js'
  import { addDays, dayOfWeek } from './domain/dates.js'
  import { describe, next, ordinal } from './domain/recurrences.js'
  import { colorVar, dateText, dayName } from './format.js'
  import MonthGrid from './MonthGrid.svelte'
  import Icon from './Icon.svelte'

  const d = $derived(ui.dialog)
  const tasksOf = (ids: string[]) => ids.map((id) => app.byId.get(id)).filter((t): t is Task => !!t)

  // ------------------------------------------------ shared form state, reset per dialog
  let name = $state('')
  let color = $state<string>('sky')
  let areaId = $state<string | null>(null)
  let notes = $state('')
  let deadline = $state('')
  let q = $state('')
  let picks = $state<Set<string>>(new Set())
  let rule = $state<Recurrence | null>(null)
  let endKind = $state<'never' | 'date' | 'count'>('never')
  let first = $state<HTMLInputElement | null>(null)

  $effect.pre(() => {
    const x = ui.dialog
    if (!x) return
    q = ''
    picks = new Set()
    if (x.kind === 'name') name = x.value
    if (x.kind === 'project') {
      const p = x.id ? app.projectById.get(x.id) : null
      name = p?.name ?? ''
      color = p?.color ?? PROJECT_COLORS[app.projects.length % PROJECT_COLORS.length]
      areaId = p ? p.areaId : x.areaId
      notes = p?.notes ?? ''
      deadline = p?.deadline ?? ''
    }
    if (x.kind === 'area') {
      const a = x.id ? app.areaById.get(x.id) : null
      name = a?.name ?? ''
      color = a?.color ?? PROJECT_COLORS[app.areas.length % PROJECT_COLORS.length]
    }
    if (x.kind === 'repeat') {
      const t = app.byId.get(x.id)
      const due = t?.due ?? app.today
      rule = t?.recurrence ? structuredClone($state.snapshot(t.recurrence)) as Recurrence : { freq: 'weekly', interval: 1, mode: 'schedule', weekdays: [dayOfWeek(due)], monthDay: null, end: null, occurrences: 0, anchor: null }
      endKind = !rule.end ? 'never' : 'date' in rule.end ? 'date' : 'count'
    }
    queueMicrotask(() => first?.focus())
  })

  function close() {
    ui.close()
  }
  function run(fn: () => unknown) {
    close()
    void fn()
  }

  function key(e: KeyboardEvent) {
    if (e.key === 'Escape') {
      e.preventDefault()
      e.stopPropagation()
      if (ui.menu) ui.menu = null
      else close()
    }
  }

  // ------------------------------------------------ project / area
  function saveProject() {
    const x = d as Extract<typeof d, { kind: 'project' }>
    if (!name.trim()) return
    const before = x.id ? app.projectById.get(x.id) : null
    const p = {
      id: before?.id ?? newId(), name: name.trim(), areaId, color, notes, deadline: deadline || null,
      sections: before?.sections ?? [], order: before?.order ?? Date.now(), completed: before?.completed ?? false, layout: before?.layout ?? 'list',
    }
    run(async () => {
      await app.saveProject(p, before ? 'Project saved' : `Created ${p.name}`)
      if (!before) app.go({ kind: 'project', id: p.id })
    })
  }
  function saveArea() {
    const x = d as Extract<typeof d, { kind: 'area' }>
    if (!name.trim()) return
    const before = x.id ? app.areaById.get(x.id) : null
    const a = { id: before?.id ?? newId(), name: name.trim(), color, order: before?.order ?? Date.now() }
    run(() => app.saveArea(a, before ? 'Area saved' : `Created ${a.name}`))
  }

  // ------------------------------------------------ move
  const places = $derived.by(() => {
    const out: { key: string; label: string; sub?: string; color?: string; dest: { projectId: string | null; areaId: string | null; sectionId?: string | null } }[] = [
      { key: 'inbox', label: 'Inbox', dest: { projectId: null, areaId: null } },
    ]
    for (const a of app.areas) {
      out.push({ key: a.id, label: a.name, sub: 'Area', color: colorVar(a.color), dest: { projectId: null, areaId: a.id } })
      for (const p of app.projects.filter((p) => p.areaId === a.id && !p.completed)) {
        out.push({ key: p.id, label: p.name, sub: a.name, color: colorVar(p.color), dest: { projectId: p.id, areaId: a.id } })
        for (const s of [...p.sections].sort((x, y) => x.order - y.order)) out.push({ key: s.id, label: `${p.name} › ${s.name}`, sub: 'Section', color: colorVar(p.color), dest: { projectId: p.id, areaId: a.id, sectionId: s.id } })
      }
    }
    for (const p of app.projects.filter((p) => !p.areaId && !p.completed)) {
      out.push({ key: p.id, label: p.name, sub: 'Project', color: colorVar(p.color), dest: { projectId: p.id, areaId: null } })
      for (const s of [...p.sections].sort((x, y) => x.order - y.order)) out.push({ key: s.id, label: `${p.name} › ${s.name}`, sub: 'Section', color: colorVar(p.color), dest: { projectId: p.id, areaId: null, sectionId: s.id } })
    }
    const s = q.trim().toLowerCase()
    return s ? out.filter((x) => x.label.toLowerCase().includes(s)) : out
  })
  let mi = $state(0)
  $effect(() => {
    void q
    mi = 0
  })
  function moveKey(e: KeyboardEvent, ids: string[]) {
    if (e.key === 'ArrowDown') { e.preventDefault(); mi = Math.min(places.length - 1, mi + 1) }
    else if (e.key === 'ArrowUp') { e.preventDefault(); mi = Math.max(0, mi - 1) }
    else if (e.key === 'Enter' && places[mi]) { e.preventDefault(); const p = places[mi]; run(() => app.moveTo(tasksOf(ids), p.dest)) }
  }

  // ------------------------------------------------ fill a section with tasks from the project
  const fillable = $derived.by(() => {
    if (d?.kind !== 'fill') return []
    const x = d
    return app.tasks.filter((t) => t.projectId === x.projectId && t.status === 'open' && t.sectionId !== x.sectionId && t.parentId == null)
  })

  // ------------------------------------------------ repeat editor
  const WD = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
  const repeatTask = $derived(d?.kind === 'repeat' ? app.byId.get(d.id) ?? null : null)
  const anchorDay = $derived(repeatTask?.due ?? app.today)
  const preview = $derived.by(() => {
    if (!rule) return []
    const out: string[] = []
    let cur = anchorDay
    const r = { ...rule, occurrences: 0 }
    out.push(cur)
    for (let i = 0; i < 3; i++) {
      const n = next({ ...r, occurrences: i }, cur)
      if (!n) break
      out.push(n)
      cur = n
    }
    return out
  })
  const nth = $derived(Math.ceil(Number(anchorDay.slice(8)) / 7))
  const lastWeekOfMonth = $derived(Number(addDays(anchorDay, 7).slice(5, 7)) !== Number(anchorDay.slice(5, 7)))
  function setFreq(f: Recurrence['freq']) {
    if (!rule) return
    rule.freq = f
    rule.weekdays = f === 'weekly' ? [dayOfWeek(anchorDay)] : []
    rule.monthDay = f === 'monthly' ? { day: Number(anchorDay.slice(8)) } : null
  }
  function toggleWd(n: number) {
    if (!rule) return
    rule.weekdays = rule.weekdays.includes(n) ? rule.weekdays.filter((x) => x !== n) : [...rule.weekdays, n].sort()
  }
  function setEnd(k: typeof endKind) {
    if (!rule) return
    endKind = k
    rule.end = k === 'never' ? null : k === 'date' ? { date: addDays(anchorDay, 90) } : { count: 10 }
  }
  function saveRepeat() {
    if (!rule || !repeatTask) return
    const r = $state.snapshot(rule) as Recurrence
    if (r.freq !== 'daily' && r.freq !== 'weekly') r.weekdays = []
    if (r.freq === 'weekly' && !r.weekdays.length) r.weekdays = [dayOfWeek(anchorDay)]
    const t = repeatTask
    run(() => app.update(t, { recurrence: r, due: t.due ?? app.today }, `Repeats ${describe(r).toLowerCase()}`, 'Repeat set'))
  }

  const PRIOS = [[1, 'P1 — must happen'], [2, 'P2 — important'], [3, 'P3 — nice to do'], [4, 'No priority']] as const
</script>

<!-- ------------------------------------------------ context menu -->
{#if ui.menu}
  {@const m = ui.menu}
  <!-- svelte-ignore a11y_click_events_have_key_events -->
  <!-- svelte-ignore a11y_no_static_element_interactions -->
  <div class="catch" onclick={() => (ui.menu = null)} oncontextmenu={(e) => { e.preventDefault(); ui.menu = null }}></div>
  <div class="menu" style:left="{m.x}px" style:top="{m.y}px" role="menu">
    {#each m.items as it, i (i)}
      {#if it.sep}<hr />{:else}
        <button class:danger={it.danger} disabled={it.disabled} role="menuitem" onclick={() => { ui.menu = null; void it.run?.() }}>
          {#if it.icon}<Icon name={it.icon} size={14} />{/if}<span>{it.label}</span>{#if it.kbd}<kbd>{it.kbd}</kbd>{/if}
        </button>
      {/if}
    {/each}
  </div>
{/if}

<svelte:window onkeydown={(e) => { if (ui.menu && e.key === 'Escape') { e.stopPropagation(); ui.menu = null } }} />

<!-- ------------------------------------------------ dialogs -->
{#if d}
  <!-- svelte-ignore a11y_click_events_have_key_events -->
  <!-- svelte-ignore a11y_no_static_element_interactions -->
  <div class="scrim" onclick={close} onkeydown={key}>
    <div class="dlg" class:wide={d.kind === 'repeat' || d.kind === 'fill' || d.kind === 'project'} onclick={(e) => e.stopPropagation()} role="dialog" aria-modal="true" tabindex="-1">
      {#if d.kind === 'name'}
        <h2>{d.title}</h2>
        <form onsubmit={(e) => { e.preventDefault(); if (name.trim()) { const v = name.trim(), fn = d.done; run(() => fn(v)) } }}>
          <input bind:this={first} bind:value={name} placeholder={d.placeholder} />
          <div class="actions"><button type="button" class="btn ghost" onclick={close}>Cancel</button><button class="btn gold" disabled={!name.trim()}>{d.action}</button></div>
        </form>

      {:else if d.kind === 'project'}
        <h2>{d.id ? 'Edit project' : 'New project'}</h2>
        <form onsubmit={(e) => { e.preventDefault(); saveProject() }}>
          <label>Name<input bind:this={first} bind:value={name} placeholder="e.g. Japan trip" /></label>
          <div class="two">
            <label>Area
              <select bind:value={areaId}>
                <option value={null}>No area</option>
                {#each app.areas as a (a.id)}<option value={a.id}>{a.name}</option>{/each}
              </select>
            </label>
            <label>Deadline<input type="date" bind:value={deadline} /></label>
          </div>
          {@render colors()}
          <label>Notes<textarea rows="3" bind:value={notes} placeholder="What does done look like?"></textarea></label>
          <div class="actions"><button type="button" class="btn ghost" onclick={close}>Cancel</button><button class="btn gold" disabled={!name.trim()}>{d.id ? 'Save' : 'Create project'}</button></div>
        </form>

      {:else if d.kind === 'area'}
        <h2>{d.id ? 'Edit area' : 'New area'}</h2>
        <form onsubmit={(e) => { e.preventDefault(); saveArea() }}>
          <label>Name<input bind:this={first} bind:value={name} placeholder="e.g. Home, Work, Health" /></label>
          {@render colors()}
          <div class="actions"><button type="button" class="btn ghost" onclick={close}>Cancel</button><button class="btn gold" disabled={!name.trim()}>{d.id ? 'Save' : 'Create area'}</button></div>
        </form>

      {:else if d.kind === 'move'}
        {@const ids = d.ids}
        <h2>Move {ids.length === 1 ? `“${app.byId.get(ids[0])?.title}”` : `${ids.length} tasks`}</h2>
        <input bind:this={first} bind:value={q} placeholder="Project, area or section" onkeydown={(e) => moveKey(e, ids)} />
        <div class="list scroll">
          {#each places as p, i (p.key + i)}
            <button class="opt" class:on={i === mi} onmouseenter={() => (mi = i)} onclick={() => run(() => app.moveTo(tasksOf(ids), p.dest))}>
              {#if p.color}<i class="sq" style:background={p.color}></i>{:else}<Icon name="inbox" size={14} />{/if}
              <span>{p.label}</span>{#if p.sub}<em>{p.sub}</em>{/if}
            </button>
          {:else}
            <p class="muted">No match</p>
          {/each}
        </div>

      {:else if d.kind === 'date'}
        {@const ts = tasksOf(d.ids)}
        <h2>{d.title ?? (ts.length === 1 ? 'When?' : `When? · ${ts.length} tasks`)}</h2>
        <div class="quick">
          <button onclick={() => run(() => app.scheduleMany(ts, 'today'))}><Icon name="star" size={14} />Today</button>
          <button onclick={() => run(() => app.scheduleMany(ts, 'evening'))}><Icon name="moon" size={14} />This evening</button>
          <button onclick={() => run(() => app.scheduleMany(ts, 'tomorrow'))}><Icon name="sun" size={14} />Tomorrow</button>
          <button onclick={() => run(() => app.scheduleMany(ts, { date: addDays(app.today, (8 - dayOfWeek(app.today)) % 7 || 7) }))}><Icon name="cal" size={14} />Next week</button>
          <button onclick={() => run(() => app.scheduleMany(ts, 'someday'))}><Icon name="archive" size={14} />Someday</button>
          <button onclick={() => run(() => app.scheduleMany(ts, 'clear'))}><Icon name="x" size={14} />No date</button>
        </div>
        <MonthGrid selected={ts.length === 1 ? ts[0].due : null} onPick={(day) => run(() => app.scheduleMany(ts, { date: day }))} />

      {:else if d.kind === 'priority'}
        {@const ts = tasksOf(d.ids)}
        <h2>Priority</h2>
        <div class="list">
          {#each PRIOS as [p, l] (p)}
            <button class="opt" onclick={() => run(() => app.bulkEdit(ts, p === 4 ? 'Priority cleared' : `Priority P${p}`, () => ({ priority: p })))}>
              <i class="ring p{p}"></i><span>{l}</span>{#if ts.length === 1 && ts[0].priority === p}<Icon name="check" size={14} />{/if}
            </button>
          {/each}
        </div>

      {:else if d.kind === 'confirm'}
        <h2>{d.title}</h2>
        <p class="body">{d.body}</p>
        <div class="actions">
          <button class="btn ghost" onclick={close}>Cancel</button>
          <!-- svelte-ignore a11y_autofocus -->
          <button class="btn {d.danger ? 'danger solid' : 'gold'}" autofocus onclick={() => { const fn = d.done; run(fn) }}>{d.action}</button>
        </div>

      {:else if d.kind === 'scope'}
        <h2>Move a repeating task</h2>
        <p class="body">Move just this occurrence, or every one from here on?</p>
        <div class="list">
          <button class="opt big" onclick={() => { const fn = d.done; run(() => fn(true)) }}><span><b>This occurrence only</b><em>The series keeps its rhythm</em></span></button>
          <button class="opt big" onclick={() => { const fn = d.done; run(() => fn(false)) }}><span><b>This and future</b><em>The series follows the new date</em></span></button>
        </div>

      {:else if d.kind === 'fill'}
        {@const p = app.projectById.get(d.projectId)}
        {@const sec = p?.sections.find((s) => s.id === d.sectionId)}
        <h2>Move tasks into {sec?.name}</h2>
        <div class="list scroll tall">
          {#each fillable as t (t.id)}
            <label class="opt check"><input type="checkbox" checked={picks.has(t.id)} onchange={() => { const n = new Set(picks); n.has(t.id) ? n.delete(t.id) : n.add(t.id); picks = n }} /><span>{t.title}</span><em>{p?.sections.find((s) => s.id === t.sectionId)?.name ?? 'No section'}</em></label>
          {:else}
            <p class="muted">Every task in this project is already here.</p>
          {/each}
        </div>
        <div class="actions">
          <button class="btn ghost" onclick={close}>Cancel</button>
          <button class="btn gold" disabled={!picks.size} onclick={() => { const ts = tasksOf([...picks]); const dest = { projectId: d.projectId, areaId: p?.areaId ?? null, sectionId: d.sectionId }; run(() => app.moveTo(ts, dest)) }}>Move {picks.size || ''}</button>
        </div>

      {:else if d.kind === 'repeat' && rule}
        <h2>Repeat</h2>
        <div class="presets">
          {#each [['daily', 'Daily'], ['weekly', 'Weekly'], ['monthly', 'Monthly'], ['yearly', 'Yearly']] as [f, l] (f)}
            <button class:on={rule.freq === f} onclick={() => setFreq(f as Recurrence['freq'])}>{l}</button>
          {/each}
        </div>
        <div class="line">Every <input class="num" type="number" min="1" max="99" bind:value={rule.interval} /> {rule.freq === 'daily' ? 'day' : rule.freq === 'weekly' ? 'week' : rule.freq === 'monthly' ? 'month' : 'year'}{rule.interval === 1 ? '' : 's'}</div>
        {#if rule.freq === 'weekly' || rule.freq === 'daily'}
          <div class="wds">
            {#each WD as w, i (w)}<button class:on={rule.weekdays.includes(i + 1)} onclick={() => toggleWd(i + 1)}>{w.slice(0, 2)}</button>{/each}
          </div>
          {#if rule.freq === 'daily'}<p class="muted">Pick days to repeat only on those (e.g. weekdays).</p>{/if}
        {/if}
        {#if rule.freq === 'monthly'}
          {@const dom = Number(anchorDay.slice(8))}
          {@const wd = dayOfWeek(anchorDay)}
          <div class="list">
            <label class="opt check"><input type="radio" name="md" checked={!!rule.monthDay && 'day' in rule.monthDay && rule.monthDay.day === dom} onchange={() => (rule!.monthDay = { day: dom })} /><span>On the {ordinal(dom)}</span></label>
            <label class="opt check"><input type="radio" name="md" checked={!!rule.monthDay && 'n' in rule.monthDay && rule.monthDay.n === nth} onchange={() => (rule!.monthDay = { n: nth, weekday: wd })} /><span>On the {ordinal(nth)} {dayName(anchorDay, true)}</span></label>
            {#if lastWeekOfMonth}<label class="opt check"><input type="radio" name="md" checked={!!rule.monthDay && 'n' in rule.monthDay && rule.monthDay.n === -1} onchange={() => (rule!.monthDay = { n: -1, weekday: wd })} /><span>On the last {dayName(anchorDay, true)}</span></label>{/if}
            <label class="opt check"><input type="radio" name="md" checked={!!rule.monthDay && 'day' in rule.monthDay && rule.monthDay.day === -1} onchange={() => (rule!.monthDay = { day: -1 })} /><span>On the last day</span></label>
          </div>
        {/if}
        <div class="sub">Next one counts from</div>
        <div class="presets">
          <button class:on={rule.mode === 'schedule'} onclick={() => (rule!.mode = 'schedule')}>The schedule</button>
          <button class:on={rule.mode === 'after'} onclick={() => (rule!.mode = 'after')}>When I finish</button>
        </div>
        <div class="sub">Ends</div>
        <div class="presets">
          <button class:on={endKind === 'never'} onclick={() => setEnd('never')}>Never</button>
          <button class:on={endKind === 'date'} onclick={() => setEnd('date')}>On a date</button>
          <button class:on={endKind === 'count'} onclick={() => setEnd('count')}>After N times</button>
        </div>
        {#if rule.end && 'date' in rule.end}<input type="date" class="inl" bind:value={rule.end.date} />{/if}
        {#if rule.end && 'count' in rule.end}<div class="line">After <input class="num" type="number" min="1" bind:value={rule.end.count} /> times</div>{/if}
        <div class="preview"><b>{describe(rule)}</b><span>{preview.map((x) => dateText(x, app.today)).join(' · ')}</span></div>
        <div class="actions">
          {#if repeatTask?.recurrence}<button class="btn ghost danger" onclick={() => { const t = repeatTask!; run(() => app.update(t, { recurrence: null }, 'Stopped repeating', 'Repeat removed')) }}>Stop repeating</button>{/if}
          <span class="sp"></span>
          <button class="btn ghost" onclick={close}>Cancel</button><button class="btn gold" onclick={saveRepeat}>Save</button>
        </div>
      {/if}
    </div>
  </div>
{/if}

{#snippet colors()}
  <div class="colors">
    {#each PROJECT_COLORS as c (c)}
      <button type="button" class:on={color === c} style:background={colorVar(c)} aria-label={c} onclick={() => (color = c)}></button>
    {/each}
  </div>
{/snippet}

<style>
  .catch { position: fixed; inset: 0; z-index: 60; }
  .menu { position: fixed; z-index: 61; width: 228px; padding: 5px; border-radius: 12px; background: var(--ns-overlay); box-shadow: var(--ns-elev-3); animation: pop var(--ns-dur-fast) var(--ns-ease-enter); }
  @keyframes pop { from { opacity: 0; transform: translateY(-3px); } }
  .menu button { width: 100%; display: flex; align-items: center; gap: 9px; height: 30px; padding: 0 9px; border-radius: 7px; font-size: 13px; text-align: left; color: var(--ns-text); }
  .menu button span { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .menu button:hover:not(:disabled) { background: var(--ns-raised); }
  .menu button:disabled { opacity: .4; }
  .menu button :global(.ic) { color: var(--ns-text-tertiary); }
  .menu button :global(.star) { color: var(--ns-accent); }
  .menu .danger, .menu .danger :global(.ic) { color: var(--ns-danger); }
  .menu kbd { margin-left: auto; }
  .menu hr { border: 0; height: 1px; background: var(--ns-line-subtle); margin: 4px 6px; }

  .scrim { position: fixed; inset: 0; z-index: 55; background: color-mix(in srgb, #000 40%, transparent); display: flex; justify-content: center; align-items: flex-start; padding: 12vh 24px 24px; animation: fade var(--ns-dur-fast); }
  @keyframes fade { from { opacity: 0; } }
  .dlg { width: 420px; max-width: 100%; max-height: 76vh; overflow-y: auto; padding: 20px; border-radius: 18px; background: var(--ns-overlay); box-shadow: var(--ns-elev-3); display: flex; flex-direction: column; gap: 12px; animation: pop var(--ns-dur-base) var(--ns-ease-enter); }
  .dlg.wide { width: 520px; }
  h2 { margin: 0; font: 600 17px/24px var(--ns-font-sans); overflow: hidden; text-overflow: ellipsis; }
  form { display: flex; flex-direction: column; gap: 12px; }
  label { display: flex; flex-direction: column; gap: 6px; font-size: 12px; color: var(--ns-text-tertiary); }
  input:not([type='checkbox']):not([type='radio']), select, textarea {
    height: 36px; border: 0; border-radius: 9px; padding: 0 12px; background: var(--ns-canvas); box-shadow: var(--ns-elev-1); color: var(--ns-text); font-size: 14px; width: 100%; color-scheme: inherit;
  }
  textarea { height: auto; padding: 10px 12px; resize: vertical; font: inherit; font-size: 13px; line-height: 19px; }
  .two { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
  .colors { display: flex; gap: 8px; }
  .colors button { width: 24px; height: 24px; border-radius: 8px; }
  .colors button.on { box-shadow: 0 0 0 2px var(--ns-overlay), 0 0 0 4px var(--ns-text); }
  .actions { display: flex; justify-content: flex-end; align-items: center; gap: 8px; margin-top: 4px; }
  .sp { flex: 1; }
  :global(.btn.solid.danger) { background: var(--ns-danger); color: #fff; }
  .body { margin: 0; color: var(--ns-text-secondary); font-size: 14px; line-height: 21px; }
  .list { display: flex; flex-direction: column; gap: 2px; }
  .list.scroll { max-height: 340px; }
  .list.tall { max-height: 420px; }
  .opt { display: flex; align-items: center; gap: 10px; min-height: 34px; padding: 4px 10px; border-radius: 8px; text-align: left; font-size: 13px; color: var(--ns-text); flex-direction: row; cursor: pointer; }
  .opt span { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .opt em { font-style: normal; font-size: 11px; color: var(--ns-text-tertiary); }
  .opt:hover, .opt.on { background: var(--ns-raised); }
  .opt.big span { display: flex; flex-direction: column; gap: 2px; white-space: normal; }
  .opt.big { padding: 10px 12px; box-shadow: inset 0 0 0 1px var(--ns-line); }
  .opt.check { color: var(--ns-text); font-size: 13px; }
  .sq { width: 10px; height: 10px; border-radius: 3px; flex: none; }
  .ring { width: 14px; height: 14px; border-radius: 50%; border: 1.5px solid var(--ns-line-strong); flex: none; }
  .ring.p1 { border-color: var(--ns-priority-1); } .ring.p2 { border-color: var(--ns-priority-2); } .ring.p3 { border-color: var(--ns-priority-3); }
  .quick { display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px; }
  .quick button { display: flex; align-items: center; gap: 7px; height: 34px; padding: 0 10px; border-radius: 9px; font-size: 13px; background: var(--ns-canvas); box-shadow: var(--ns-elev-1); }
  .quick button:hover { background: var(--ns-raised); }
  .quick :global(.star) { color: var(--ns-accent); }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; margin: 0; }
  .presets { display: flex; gap: 4px; padding: 3px; border-radius: 10px; background: var(--ns-canvas); box-shadow: var(--ns-elev-1); }
  .presets button { flex: 1; height: 30px; border-radius: 7px; font-size: 13px; color: var(--ns-text-tertiary); }
  .presets button.on { background: var(--ns-raised); color: var(--ns-text); }
  .line { display: flex; align-items: center; gap: 8px; font-size: 14px; }
  .num { width: 64px !important; text-align: center; }
  .inl { width: 200px !important; }
  .wds { display: flex; gap: 6px; }
  .wds button { width: 38px; height: 34px; border-radius: 9px; font-size: 12px; color: var(--ns-text-tertiary); box-shadow: inset 0 0 0 1px var(--ns-line); }
  .wds button.on { background: var(--ns-accent); color: var(--ns-on-accent); box-shadow: none; }
  .sub { font: 600 11px/14px var(--ns-font-sans); letter-spacing: .6px; text-transform: uppercase; color: var(--ns-text-tertiary); margin-top: 4px; }
  .preview { display: flex; flex-direction: column; gap: 4px; padding: 12px; border-radius: 12px; background: var(--ns-accent-soft); font-size: 13px; }
  .preview span { color: var(--ns-text-secondary); font-size: 12px; }
</style>
