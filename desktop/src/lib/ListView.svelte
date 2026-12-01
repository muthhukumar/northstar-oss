<script lang="ts">
  import { app, type Group } from './state.svelte.js'
  import { ui, type MenuItem } from './ui.svelte.js'
  import { drag } from './drag.svelte.js'
  import { colorVar, dateText, deadlineText, dueText, longDate } from './format.js'
  import { ParseError } from './domain/filter.js'
  import type { Section, Task } from './domain/model.js'
  import { addDays, startOfMonth, addMonths, dayOfWeek } from './domain/dates.js'
  import TaskRow from './TaskRow.svelte'
  import Icon from './Icon.svelte'
  import Check from './Check.svelte'

  const v = $derived(app.view)
  const groups = $derived(app.groups)
  const project = $derived(v.kind === 'project' ? app.projectById.get(v.id) ?? null : null)
  const area = $derived(v.kind === 'area' ? app.areaById.get(v.id) ?? null : project?.areaId ? app.areaById.get(project.areaId) ?? null : null)
  const prog = $derived(project ? app.progress.get(project.id) ?? { done: 0, total: 0 } : null)
  const areaProjects = $derived(v.kind === 'area' ? app.projects.filter((p) => p.areaId === v.id && !p.completed) : [])
  const filter = $derived(v.kind === 'filter' ? app.filters.find((f) => f.id === v.id) : null)
  const ns = $derived(v.kind === 'today' ? app.todayData.northStar : null)
  const stats = $derived(app.todayStats)
  const showProject = $derived(v.kind !== 'project' && v.kind !== 'area')
  const showDate = $derived(v.kind !== 'upcoming' && v.kind !== 'logbook')
  const layout = $derived(project?.layout ?? 'list')
  const empty = $derived(groups.every((g) => g.tasks.length === 0) && !ns && !(project && project.sections.length))

  // Search
  const q = $derived(v.kind === 'search' ? v.q : '')
  const searchError = $derived.by(() => {
    if (v.kind !== 'search' || !q.trim()) return null
    try {
      app.runQuery(q)
      return null
    } catch (e) {
      return e instanceof ParseError || e instanceof Error ? e.message : String(e)
    }
  })
  const CHIPS: [string, string][] = [['Has deadline', 'has:deadline'], ['P1–P2', 'p:>=p2'], ['No date', 'no:date'], ['Due this week', 'due:<=7d'], ['Repeating', 'is:repeating'], ['Completed', 'is:done']]

  const subtitle = $derived.by(() => {
    switch (v.kind) {
      case 'today': return longDate(app.today)
      case 'inbox': return 'Not sorted yet'
      case 'upcoming': return 'Next 14 days, then weeks and months'
      case 'anytime': return 'No date, ready whenever'
      case 'someday': return 'Parked — never nagged about'
      case 'logbook': return 'Finished, by day'
      case 'trash': return 'Kept for 30 days'
      case 'area': return `${areaProjects.length} projects · ${groups[0]?.tasks.length ?? 0} loose tasks`
      case 'tag': return `${groups[0]?.tasks.length ?? 0} open`
      case 'filter': return filter?.query ?? ''
      case 'project': return [prog && prog.total ? `${prog.done} of ${prog.total} done` : '', project?.deadline ? `Deadline ${deadlineText(project.deadline, app.today)}` : '', project?.completed ? 'Completed' : ''].filter(Boolean).join(' · ')
      default: return ''
    }
  })

  const EMPTY: Record<string, [string, string]> = {
    today: ['All clear for today', 'Nothing left for today. Plan tomorrow from Upcoming, or enjoy the evening.'],
    inbox: ['Inbox zero', 'Nothing waiting to be sorted. Press N anywhere to capture.'],
    upcoming: ['Nothing scheduled', 'Tasks with a date in the future show up here.'],
    anytime: ['Nothing here', 'Tasks in a project or area with no date show up here.'],
    someday: ['Nothing parked', 'Move a task to Someday to get it out of the way without losing it.'],
    logbook: ['No finished tasks yet', 'Completed tasks are kept here by day.'],
    trash: ['Trash is empty', 'Deleted tasks stay here for 30 days.'],
    project: ['No tasks yet', 'What’s the first step? Press N to add it.'],
    area: ['No loose tasks', 'Tasks in this area without a project show up here.'],
    tag: ['No open tasks', 'Nothing open carries this tag.'],
    filter: ['No matches', 'Nothing matches this filter right now.'],
    search: ['Search everything', 'Words match titles and notes. Fields narrow it down: p:p1 · due:<=7d · @tag · #project · is:done · has:reminder · no:date · -word · OR'],
  }

  // ---------------------------------------------------------------- drag & drop into groups

  function patchFor(g: Group): Partial<Task> {
    if (g.section !== undefined) return { sectionId: g.section?.id ?? null, projectId: project?.id ?? null, areaId: project?.areaId ?? null }
    if (g.key === 'evening') return { evening: true, due: app.today, someday: false }
    if (g.key === 'today') return { evening: false, due: app.today, someday: false }
    return {}
  }

  async function dropInto(g: Group, ids: string[], targetId: string | null, after: boolean) {
    const today = g.reorder === 'today'
    const list = g.tasks.map((t) => t.id).filter((id) => !ids.includes(id))
    let i = targetId ? list.indexOf(targetId) : list.length
    if (targetId && after) i++
    list.splice(Math.max(0, i), 0, ...ids)
    const patch = patchFor(g)
    const base = Date.now()
    const now = new Date().toISOString()
    const edits = list.flatMap((id, k) => {
      const t = app.byId.get(id)
      if (!t) return []
      const moved = ids.includes(id) && g.tasks.every((x) => x.id !== id)
      const after = { ...t, ...(moved ? patch : {}), ...(today ? { todayOrder: k } : { order: base + k }), updatedAt: now }
      return [{ before: t, after: moved ? app.ops.edit(t, after, 'Moved') : after }]
    })
    app.selection.clear()
    await app.commit(edits, ids.length > 1 ? `Moved ${ids.length}` : 'Moved')
  }

  function groupDrop(g: Group) {
    return {
      ondragover: (e: DragEvent) => {
        if (!g.reorder || !drag.ids) return
        e.preventDefault()
      },
      ondrop: (e: DragEvent) => {
        if (!g.reorder || !drag.ids) return
        e.preventDefault()
        const ids = drag.ids
        drag.ids = null
        void dropInto(g, ids, null, true)
      },
    }
  }

  // ---------------------------------------------------------------- sections

  function sectionMenu(s: Section): MenuItem[] {
    const p = project!
    const sorted = [...p.sections].sort((a, b) => a.order - b.order)
    const i = sorted.findIndex((x) => x.id === s.id)
    return [
      { label: 'Add task here', icon: 'plus', run: () => app.openCapture({ projectId: p.id, areaId: p.areaId ?? undefined, sectionId: s.id }) },
      { label: 'Move tasks here…', icon: 'folder', run: () => ui.open({ kind: 'fill', projectId: p.id, sectionId: s.id }) },
      { label: 'Rename…', icon: 'edit', run: () => ui.open({ kind: 'name', title: 'Rename section', value: s.name, placeholder: 'Section name', action: 'Save', done: (n) => app.renameSection(p, s.id, n) }) },
      { label: 'Move up', icon: 'chu', disabled: i <= 0, run: () => app.moveSection(p, s.id, -1) },
      { label: 'Move down', icon: 'chd', disabled: i >= sorted.length - 1, run: () => app.moveSection(p, s.id, 1) },
      { sep: true },
      { label: 'Delete section', icon: 'trash', danger: true, run: () => app.deleteSection(p, s.id) },
    ]
  }

  function projectMenu(): MenuItem[] {
    const p = project!
    return [
      { label: 'Edit project…', icon: 'edit', run: () => ui.open({ kind: 'project', id: p.id, areaId: p.areaId }) },
      { label: 'Add section', icon: 'list', run: () => ui.open({ kind: 'name', title: 'New section', value: '', placeholder: 'e.g. Packing', action: 'Add', done: (n) => app.addSection(p, n) }) },
      { sep: true },
      p.completed
        ? { label: 'Reopen project', icon: 'restore', run: () => app.saveProject({ ...p, completed: false }, 'Project reopened') }
        : { label: 'Complete project', icon: 'circlecheck', run: () => app.completeProject(p) },
      { label: 'Delete project', icon: 'trash', danger: true, run: () => ui.open({ kind: 'confirm', title: `Delete “${p.name}”?`, body: 'Its open tasks move to Trash, where they stay for 30 days.', action: 'Delete project', danger: true, done: () => app.deleteProject(p) }) },
    ]
  }

  // ---------------------------------------------------------------- project calendar

  let calMonth = $state(startOfMonth(app.today))
  const calCells = $derived.by(() => {
    const ws = app.settings.weekStart
    const lead = (dayOfWeek(calMonth) - ws + 7) % 7
    const first = addDays(calMonth, -lead)
    const weeks = Math.ceil((lead + Number(addDays(addMonths(calMonth, 1), -1).slice(8))) / 7)
    return Array.from({ length: weeks * 7 }, (_, i) => addDays(first, i))
  })
  const calTasks = $derived(project ? app.viewTasks.filter((t) => t.projectId === project.id && t.status === 'open' && t.due) : [])
  const undated = $derived(project ? app.viewTasks.filter((t) => t.projectId === project.id && t.status === 'open' && !t.due).length : 0)
  const WD = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
  let dayOver = $state<string | null>(null)

  function setSearch(s: string) {
    app.view = { kind: 'search', q: s }
  }
</script>

<div class="lv">
  <header class="vh" data-tauri-drag-region>
    <div class="hrow" data-tauri-drag-region>
      {#if project}<i class="pdot" style:background={colorVar(project.color)}></i>{/if}
      {#if v.kind === 'area' && area}<i class="pdot" style:background={colorVar(area.color)}></i>{/if}
      <h1>{app.title}</h1>
      {#if subtitle}<span class="sub" class:gold={v.kind === 'today'}>{subtitle}</span>{/if}
      <span class="sp" data-tauri-drag-region></span>
      {#if v.kind === 'today' && stats.total}
        <span class="prog"><span>{stats.done} / {stats.total}</span><i><b style:width="{(stats.done / stats.total) * 100}%"></b></i></span>
      {/if}
      {#if prog && prog.total}
        <span class="prog"><i><b style:width="{(prog.done / prog.total) * 100}%" style:background={colorVar(project?.color)}></b></i></span>
      {/if}
      {#if v.kind === 'inbox' && app.inbox.length}
        <button class="btn" onclick={() => app.go({ kind: 'review', inbox: true })}><Icon name="layers" size={14} />Process</button>
      {/if}
      {#if v.kind === 'trash' && groups[0]?.tasks.length}
        <button class="btn danger" onclick={() => ui.open({ kind: 'confirm', title: 'Empty Trash?', body: `${groups[0].tasks.length} tasks will be deleted for good. You can undo for a few seconds.`, action: 'Empty Trash', danger: true, done: () => app.emptyTrash() })}>Empty</button>
      {/if}
      {#if project}
        <div class="seg">
          {#each [['list', 'list', 'List'], ['board', 'board', 'Board'], ['calendar', 'grid', 'Calendar']] as [k, ic, l] (k)}
            <button class:on={layout === k} title={l} onclick={() => app.saveProject({ ...project, layout: k })}><Icon name={ic} size={14} />{l}</button>
          {/each}
        </div>
        <button class="icon" title="Project options" onclick={(e) => ui.menuAt(e.currentTarget as HTMLElement, projectMenu())}><Icon name="more" size={16} /></button>
      {/if}
      {#if v.kind === 'area' && area}
        <button class="icon" title="Area options" onclick={(e) => ui.menuAt(e.currentTarget as HTMLElement, [
          { label: `New project in ${area.name}`, icon: 'folder', run: () => ui.open({ kind: 'project', id: null, areaId: area.id }) },
          { label: 'Edit area…', icon: 'edit', run: () => ui.open({ kind: 'area', id: area.id }) },
          { sep: true },
          { label: 'Delete area', icon: 'trash', danger: true, run: () => ui.open({ kind: 'confirm', title: `Delete “${area.name}”?`, body: 'Its projects and tasks stay; they just lose the area.', action: 'Delete area', danger: true, done: () => app.deleteArea(area) }) },
        ])}><Icon name="more" size={16} /></button>
      {/if}
      {#if v.kind === 'filter' && filter}
        <button class="btn ghost" onclick={() => app.go({ kind: 'filterEdit', id: filter.id, query: filter.query })}><Icon name="edit" size={14} />Edit</button>
      {/if}
    </div>
    {#if v.kind === 'search'}
      <div class="searchbox">
        <Icon name="search" size={16} />
        <!-- svelte-ignore a11y_autofocus -->
        <input autofocus value={q} oninput={(e) => setSearch((e.target as HTMLInputElement).value)} placeholder="Tasks, notes, p:p1, @tag, #project…" spellcheck="false" />
        {#if q}<button class="clear" onclick={() => setSearch('')}><Icon name="x" size={13} /></button>{/if}
      </div>
      <div class="chips">
        {#each CHIPS as [l, query] (query)}
          <button class="chip" class:on={q.includes(query)} onclick={() => setSearch(q.includes(query) ? q.replace(query, '').trim() : `${q} ${query}`.trim())}>{l}</button>
        {/each}
        <span class="sp"></span>
        {#if q.trim() && !searchError}
          <button class="btn ghost" onclick={() => app.go({ kind: 'filterEdit', id: null, query: q })}><Icon name="filter" size={14} />Save as filter</button>
        {/if}
      </div>
      {#if searchError}<p class="err">{searchError}</p>{/if}
    {/if}
    {#if project?.notes}<p class="pnotes">{project.notes}</p>{/if}
  </header>

  <div class="scroll body" class:board={project && layout === 'board'}>
    {#if ns}
      <div class="ns-card" class:sel={app.selectedId === ns.id}>
        <Icon name="star" size={18} />
        <!-- svelte-ignore a11y_click_events_have_key_events -->
        <!-- svelte-ignore a11y_no_static_element_interactions -->
        <div class="nsb" data-task={ns.id} onclick={() => app.select(ns.id)} oncontextmenu={(e) => { e.preventDefault(); app.select(ns.id); ui.openMenu(e, [{ label: 'Clear north star', icon: 'star', run: () => app.toggleNorthStar(ns) }]) }}>
          <div class="k">North star</div>
          <div class="t">{ns.title}</div>
          {#if ns.notes}<div class="s">{ns.notes.split('\n')[0]}</div>{/if}
        </div>
        <Check task={ns} done={app.flashing.has(ns.id)} size={22} />
      </div>
    {/if}

    {#if areaProjects.length}
      <div class="plist">
        {#each areaProjects as p (p.id)}
          {@const pr = app.progress.get(p.id) ?? { done: 0, total: 0 }}
          {@const next = app.viewTasks.filter((t) => t.projectId === p.id && t.status === 'open').sort((a, b) => a.order - b.order)[0]}
          <button class="pcard" onclick={() => app.go({ kind: 'project', id: p.id })}>
            <span class="pt"><i class="pdot" style:background={colorVar(p.color)}></i>{p.name}</span>
            <span class="pn">{next ? `Next: ${next.title}` : 'Nothing open'}</span>
            <span class="pb"><i><b style:width="{pr.total ? (pr.done / pr.total) * 100 : 0}%" style:background={colorVar(p.color)}></b></i>{pr.done}/{pr.total}</span>
          </button>
        {/each}
        <button class="pcard add" onclick={() => ui.open({ kind: 'project', id: null, areaId: area?.id ?? null })}><Icon name="plus" size={16} />New project</button>
      </div>
    {/if}

    {#if project && layout === 'board'}
      <div class="cols">
        {#each groups as g (g.key)}
          <!-- svelte-ignore a11y_no_static_element_interactions -->
          <section class="col" {...groupDrop(g)}>
            <div class="colh">
              <span>{g.section?.name ?? 'No section'}</span><span class="n">{g.tasks.length || ''}</span>
              {#if g.section}<button class="icon sm" onclick={(e) => ui.menuAt(e.currentTarget as HTMLElement, sectionMenu(g.section!))}><Icon name="more" size={14} /></button>{/if}
            </div>
            <div class="cards">
              {#each g.tasks as t (t.id)}
                <div class="card"><TaskRow task={t} showProject={false} onDrop={(ids, target, after) => dropInto(g, ids, target, after)} /></div>
              {/each}
            </div>
            <button class="addrow" onclick={() => app.openCapture({ projectId: project.id, areaId: project.areaId ?? undefined, sectionId: g.section?.id })}><Icon name="plus" size={14} />Add</button>
          </section>
        {/each}
        <button class="col addcol" onclick={() => ui.open({ kind: 'name', title: 'New section', value: '', placeholder: 'e.g. Packing', action: 'Add', done: (n) => app.addSection(project, n) })}><Icon name="plus" size={16} />Add section</button>
      </div>
    {:else if project && layout === 'calendar'}
      <div class="cal">
        <div class="calh">
          <span class="t">{new Date(calMonth + 'T12:00').toLocaleString('en-GB', { month: 'long', year: 'numeric' })}</span>
          {#if undated}<span class="muted">{undated} without a date</span>{/if}
          <span class="sp"></span>
          <button class="icon" onclick={() => (calMonth = addMonths(calMonth, -1))}><Icon name="chl" size={15} /></button>
          <button class="btn ghost" onclick={() => (calMonth = startOfMonth(app.today))}>Today</button>
          <button class="icon" onclick={() => (calMonth = addMonths(calMonth, 1))}><Icon name="chr" size={15} /></button>
        </div>
        <div class="calg">
          {#each Array.from({ length: 7 }, (_, i) => WD[(app.settings.weekStart - 1 + i) % 7]) as w (w)}<span class="wd">{w}</span>{/each}
          {#each calCells as d (d)}
            {@const ts = calTasks.filter((t) => t.due === d)}
            <!-- svelte-ignore a11y_no_static_element_interactions -->
            <div class="cell" class:out={d.slice(0, 7) !== calMonth.slice(0, 7)} class:today={d === app.today} class:over={dayOver === d}
              ondblclick={() => app.openCapture({ projectId: project.id, areaId: project.areaId ?? undefined, due: d })}
              ondragover={(e) => { if (drag.ids) { e.preventDefault(); dayOver = d } }}
              ondragleave={() => (dayOver = null)}
              ondrop={(e) => { e.preventDefault(); const ids = drag.ids ?? []; drag.ids = null; dayOver = null; void app.scheduleMany(ids.map((id) => app.byId.get(id)!).filter(Boolean), { date: d }) }}>
              <span class="dn">{Number(d.slice(8))}</span>
              {#each ts.slice(0, 4) as t (t.id)}
                <button class="ct" class:sel={app.selectedId === t.id} draggable="true"
                  ondragstart={(e) => { drag.ids = [t.id]; e.dataTransfer!.setData('text/plain', t.title) }}
                  onclick={() => app.select(t.id)}>{t.dueTime ? `${t.dueTime} ` : ''}{t.title}</button>
              {/each}
              {#if ts.length > 4}<span class="more">+{ts.length - 4} more</span>{/if}
            </div>
          {/each}
        </div>
        <p class="muted hint">Double-click a day to add a task on it. Drag tasks between days to reschedule.</p>
      </div>
    {:else if empty && !areaProjects.length && v.kind !== 'search'}
      <div class="empty">
        <Icon name={v.kind === 'today' ? 'star' : v.kind === 'inbox' ? 'inbox' : v.kind === 'trash' ? 'trash' : 'checks'} size={36} />
        <h3>{EMPTY[v.kind]?.[0] ?? 'Nothing here'}</h3>
        <p>{EMPTY[v.kind]?.[1] ?? ''}</p>
        {#if v.kind === 'today'}
          <div class="row-btns">
            <button class="btn" onclick={() => app.go({ kind: 'plan', date: app.today })}><Icon name="plus" size={14} />Add to today</button>
            <button class="btn ghost" onclick={() => app.go({ kind: 'upcoming' })}>See tomorrow <Icon name="arrow" size={14} /></button>
          </div>
        {/if}
        {#if project}<button class="btn" onclick={() => app.openCapture({ projectId: project.id, areaId: project.areaId ?? undefined })}><Icon name="plus" size={14} />Add task</button>{/if}
      </div>
    {:else if v.kind === 'search' && !q.trim()}
      <div class="empty"><Icon name="search" size={32} /><h3>{EMPTY.search[0]}</h3><p>{EMPTY.search[1]}</p></div>
    {:else if v.kind === 'search' && !searchError && !groups[0]?.tasks.length}
      <div class="empty"><Icon name="search" size={32} /><h3>Nothing matches “{q}”</h3></div>
    {:else}
      {#each groups as g (g.key)}
        {#if g.tasks.length || g.showEmpty}
          {@const closed = !!g.section?.collapsed}
          <!-- svelte-ignore a11y_no_static_element_interactions -->
          <section class="grp" class:emptyday={!g.tasks.length && !g.section} {...groupDrop(g)}>
            {#if g.label}
              <div class="lbl {g.tone ?? ''}" class:sechead={g.section}>
                {#if g.section}
                  <button class="tw" class:closed aria-label="Collapse" onclick={() => app.toggleSection(project!, g.section!.id)}><Icon name="chd" size={12} /></button>
                {/if}
                <span>{g.label}</span>{#if g.sub}<span class="subl">{g.sub}</span>{/if}<span class="n">{g.tasks.length || ''}</span>
                <span class="sp"></span>
                {#if g.key === 'earlier' && g.tasks.length}
                  <button class="ga" onclick={() => app.go({ kind: 'review', inbox: false })}>Review one by one</button>
                  <button class="ga gold" onclick={() => app.rollover()}>Move all to today</button>
                {/if}
                {#if g.date && g.key.startsWith('d:')}
                  <button class="ga hov" onclick={() => app.go({ kind: 'plan', date: g.date! })}><Icon name="plus" size={12} />Plan</button>
                {/if}
                {#if g.section}
                  <button class="ga hov" onclick={() => app.openCapture({ projectId: project!.id, areaId: project!.areaId ?? undefined, sectionId: g.section!.id })}><Icon name="plus" size={12} /></button>
                  <button class="ga hov" onclick={(e) => ui.menuAt(e.currentTarget as HTMLElement, sectionMenu(g.section!))}><Icon name="more" size={13} /></button>
                {/if}
              </div>
            {/if}
            {#if !closed}
              {#each g.tasks as t (t.id)}
                <TaskRow task={t} {showProject} {showDate} onDrop={g.reorder ? (ids, target, after) => dropInto(g, ids, target, after) : undefined} />
              {/each}
              {#if g.section && !g.tasks.length}<p class="none">Nothing here yet</p>{/if}
            {/if}
          </section>
        {/if}
      {/each}
      {#if project}
        <div class="addbar">
          <button class="btn ghost" onclick={() => app.openCapture({ projectId: project.id, areaId: project.areaId ?? undefined })}><Icon name="plus" size={14} />Add task</button>
          <button class="btn ghost" onclick={() => ui.open({ kind: 'name', title: 'New section', value: '', placeholder: 'e.g. Packing', action: 'Add', done: (n) => app.addSection(project, n) })}><Icon name="list" size={14} />Add section</button>
        </div>
      {/if}
      {#if v.kind === 'area' && area}
        <div class="addbar"><button class="btn ghost" onclick={() => app.openCapture({ areaId: area.id })}><Icon name="plus" size={14} />Add task</button></div>
      {/if}
      {#if v.kind === 'logbook'}<p class="muted hint">Showing the last 90 days with completions.</p>{/if}
    {/if}
  </div>
</div>

<style>
  .lv { height: 100%; display: flex; flex-direction: column; min-width: 0; }
  .vh { padding: 8px 24px 10px; flex: none; }
  .hrow { display: flex; align-items: center; gap: 12px; min-width: 0; min-height: 40px; }
  h1 { margin: 0; font: 600 26px/32px var(--ns-font-sans); letter-spacing: -.5px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; flex: 0 1 auto; min-width: 4ch; }
  .sub { color: var(--ns-text-tertiary); font-size: 13px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; min-width: 0; flex: 0 100 auto; padding-top: 6px; }
  .sub.gold { color: var(--ns-accent-ink); font-weight: 500; }
  .sp { flex: 1; align-self: stretch; }
  .pdot { width: 12px; height: 12px; border-radius: 4px; flex: none; }
  .prog { display: flex; align-items: center; gap: 10px; font: 500 12px/16px var(--ns-font-mono); color: var(--ns-text-tertiary); flex: none; }
  .prog i { display: block; width: 90px; height: 4px; border-radius: 2px; background: var(--ns-line); overflow: hidden; }
  .prog b { display: block; height: 100%; background: var(--ns-accent); transition: width var(--ns-dur-slow) var(--ns-ease-standard); }
  .seg { display: flex; padding: 2px; border-radius: 9px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); flex: none; }
  .seg button { display: flex; align-items: center; gap: 5px; height: 26px; padding: 0 9px; border-radius: 7px; font-size: 12px; color: var(--ns-text-tertiary); }
  .seg button.on { background: var(--ns-raised); color: var(--ns-text); }
  .icon { width: 30px; height: 30px; border-radius: 8px; display: grid; place-items: center; color: var(--ns-text-tertiary); flex: none; }
  .icon.sm { width: 24px; height: 24px; }
  .icon:hover { background: var(--ns-surface); color: var(--ns-text); }
  .pnotes { margin: 6px 0 0; max-width: 760px; color: var(--ns-text-secondary); font-size: 13px; line-height: 19px; white-space: pre-wrap; user-select: text; }
  .searchbox { display: flex; align-items: center; gap: 10px; height: 40px; max-width: 640px; margin-top: 8px; padding: 0 12px; border-radius: 10px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); color: var(--ns-text-tertiary); }
  .searchbox input { flex: 1; border: 0; background: transparent; font-size: 15px; color: var(--ns-text); }
  .clear { color: var(--ns-text-tertiary); }
  .chips { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-top: 10px; }
  .err { margin: 8px 0 0; font-size: 12px; color: var(--ns-danger); }

  .body { flex: 1; min-height: 0; padding: 0 14px 40px; container: list / inline-size; }
  .ns-card {
    display: flex; gap: 14px; align-items: flex-start; margin: 2px 10px 10px; padding: 14px 16px; border-radius: 14px; max-width: 900px;
    background: var(--ns-accent-soft); box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--ns-accent) 22%, transparent); color: var(--ns-accent);
  }
  .ns-card.sel { box-shadow: inset 0 0 0 1px var(--ns-accent); }
  .ns-card :global(.ic) { margin-top: 3px; }
  .nsb { flex: 1; min-width: 0; cursor: pointer; }
  .k { font: 600 10px/14px var(--ns-font-sans); letter-spacing: .8px; text-transform: uppercase; color: var(--ns-accent-ink); }
  .t { font: 600 16px/22px var(--ns-font-sans); color: var(--ns-text); margin-top: 2px; }
  .s { font-size: 13px; color: var(--ns-text-secondary); margin-top: 2px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .grp { padding: 0 0 6px; }
  .lbl { display: flex; align-items: center; gap: 8px; padding: 14px 10px 6px; min-height: 22px; }
  .lbl.danger { color: var(--ns-danger); }
  .lbl.gold { color: var(--ns-accent-ink); }
  .sechead { border-bottom: 1px solid var(--ns-line-subtle); margin: 0 10px 4px; padding-left: 0; padding-right: 0; color: var(--ns-text-secondary); }
  .tw { width: 18px; height: 18px; display: grid; place-items: center; border-radius: 4px; color: var(--ns-text-disabled); transition: transform var(--ns-dur-fast); }
  .tw.closed { transform: rotate(-90deg); }
  .subl { font-weight: 500; letter-spacing: .2px; text-transform: none; color: var(--ns-text-disabled); }
  .ga { display: inline-flex; align-items: center; gap: 4px; height: 22px; padding: 0 8px; border-radius: 6px; font: 500 11px/1 var(--ns-font-sans); letter-spacing: 0; text-transform: none; color: var(--ns-text-tertiary); }
  .ga:hover { background: var(--ns-surface); color: var(--ns-text); }
  .ga.gold { color: var(--ns-accent-ink); background: var(--ns-accent-soft); }
  .ga.hov { opacity: 0; }
  .grp:hover .ga.hov { opacity: 1; }
  .emptyday .lbl { padding-top: 8px; padding-bottom: 2px; color: var(--ns-text-disabled); }
  .none { margin: 0; padding: 6px 12px; font-size: 12px; color: var(--ns-text-disabled); }
  .addbar { display: flex; gap: 6px; padding: 10px 4px; }
  .plist { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 10px; padding: 0 10px 14px; }
  .pcard { display: flex; flex-direction: column; gap: 6px; padding: 12px 14px; border-radius: 12px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); text-align: left; min-width: 0; }
  .pcard:hover { background: var(--ns-raised); }
  .pcard.add { flex-direction: row; align-items: center; justify-content: center; color: var(--ns-text-tertiary); background: transparent; box-shadow: inset 0 0 0 1px var(--ns-line); }
  .pt { display: flex; align-items: center; gap: 8px; font-weight: 600; font-size: 14px; }
  .pn { font-size: 12px; color: var(--ns-text-tertiary); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .pb { display: flex; align-items: center; gap: 8px; font: 500 11px/1 var(--ns-font-mono); color: var(--ns-text-tertiary); }
  .pb i { flex: 1; height: 3px; border-radius: 2px; background: var(--ns-line); overflow: hidden; }
  .pb b { display: block; height: 100%; }
  .empty { display: flex; flex-direction: column; align-items: center; text-align: center; gap: 8px; padding: 80px 24px; color: var(--ns-accent); }
  .empty h3 { margin: 8px 0 0; font: 600 20px/26px var(--ns-font-sans); color: var(--ns-text); }
  .empty p { margin: 0 0 12px; max-width: 420px; color: var(--ns-text-secondary); font-size: 14px; line-height: 21px; }
  .row-btns { display: flex; gap: 8px; }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; }
  .hint { padding: 8px 10px; }

  /* Board */
  .body.board { overflow-x: auto; }
  .cols { display: flex; gap: 12px; align-items: flex-start; padding: 4px 10px 20px; min-height: 100%; }
  .col { flex: 1 0 280px; max-width: 420px; display: flex; flex-direction: column; gap: 4px; padding: 10px 8px; border-radius: 14px; background: color-mix(in srgb, var(--ns-surface) 60%, transparent); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); container: list / inline-size; }
  .colh { display: flex; align-items: center; gap: 8px; padding: 0 6px 6px; font: 600 13px/18px var(--ns-font-sans); }
  .colh span:first-child { flex: 1; }
  .colh .n { font: 500 11px/1 var(--ns-font-mono); color: var(--ns-text-tertiary); }
  .cards { display: flex; flex-direction: column; gap: 6px; min-height: 30px; }
  .card { border-radius: 10px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); }
  .addrow { display: flex; align-items: center; gap: 6px; height: 30px; padding: 0 8px; border-radius: 8px; color: var(--ns-text-tertiary); font-size: 13px; }
  .addrow:hover { background: var(--ns-surface); color: var(--ns-text); }
  .addcol { flex: 0 0 170px; align-items: center; justify-content: center; flex-direction: row; gap: 8px; height: 60px; color: var(--ns-text-tertiary); background: transparent; }
  .addcol:hover { color: var(--ns-text); }

  /* Calendar */
  .cal { padding: 0 10px 20px; }
  .calh { display: flex; align-items: center; gap: 10px; margin-bottom: 8px; }
  .calh .t { font: 600 15px/20px var(--ns-font-sans); }
  .calg { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); border-top: 1px solid var(--ns-line-subtle); border-left: 1px solid var(--ns-line-subtle); }
  .wd { padding: 6px 8px; font: 600 10px/14px var(--ns-font-sans); letter-spacing: .6px; text-transform: uppercase; color: var(--ns-text-tertiary); border-right: 1px solid var(--ns-line-subtle); border-bottom: 1px solid var(--ns-line-subtle); }
  .cell { min-height: 104px; padding: 4px; display: flex; flex-direction: column; gap: 2px; border-right: 1px solid var(--ns-line-subtle); border-bottom: 1px solid var(--ns-line-subtle); min-width: 0; }
  .cell.out { background: color-mix(in srgb, var(--ns-surface) 40%, transparent); }
  .cell.out .dn { color: var(--ns-text-disabled); }
  .cell.over { background: var(--ns-accent-soft); }
  .dn { font: 500 11px/18px var(--ns-font-sans); color: var(--ns-text-tertiary); padding: 0 4px; }
  .cell.today .dn { color: var(--ns-accent-ink); font-weight: 700; }
  .ct { text-align: left; font-size: 11.5px; line-height: 16px; padding: 2px 6px; border-radius: 5px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; color: var(--ns-text); }
  .ct:hover, .ct.sel { background: var(--ns-raised); }
  .more { font-size: 11px; color: var(--ns-text-tertiary); padding: 0 6px; }
</style>
