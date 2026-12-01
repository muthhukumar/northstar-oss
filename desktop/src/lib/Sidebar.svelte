<script lang="ts">
  import { app, type View } from './state.svelte.js'
  import { ui, type MenuItem } from './ui.svelte.js'
  import { drag } from './drag.svelte.js'
  import { colorVar } from './format.js'
  import type { Area, Project, Task } from './domain/model.js'
  import Icon from './Icon.svelte'

  type Drop = (tasks: Task[]) => unknown

  const VIEWS: { v: View; label: string; icon: string; count?: () => number; key: string; drop?: Drop }[] = [
    { v: { kind: 'inbox' }, label: 'Inbox', icon: 'inbox', count: () => app.counts.inbox, key: '1', drop: (ts) => app.moveTo(ts, { projectId: null, areaId: null }) },
    { v: { kind: 'today' }, label: 'Today', icon: 'star', count: () => app.counts.today, key: '2', drop: (ts) => app.scheduleMany(ts, 'today') },
    { v: { kind: 'upcoming' }, label: 'Upcoming', icon: 'cal', key: '3' },
    { v: { kind: 'anytime' }, label: 'Anytime', icon: 'list', key: '4', drop: (ts) => app.scheduleMany(ts, 'clear') },
    { v: { kind: 'someday' }, label: 'Someday', icon: 'archive', key: '5', drop: (ts) => app.scheduleMany(ts, 'someday') },
    { v: { kind: 'logbook' }, label: 'Logbook', icon: 'book', key: '6', drop: (ts) => app.bulkComplete(ts) },
    { v: { kind: 'trash' }, label: 'Trash', icon: 'trash', key: '7', drop: (ts) => app.bulkTrash(ts) },
  ]

  let over = $state<string | null>(null)
  let collapsed = $state<Record<string, boolean>>(JSON.parse(localStorage.getItem('ns.collapsed') ?? '{}'))
  const toggle = (id: string) => {
    collapsed = { ...collapsed, [id]: !collapsed[id] }
    try {
      localStorage.setItem('ns.collapsed', JSON.stringify(collapsed))
    } catch {}
  }

  const isActive = (v: View) => JSON.stringify(v) === JSON.stringify(app.view)
  const looseProjects = $derived(app.projects.filter((p) => !p.areaId && !p.completed))
  const openCount = (p: Project) => {
    const pr = app.progress.get(p.id) ?? { done: 0, total: 0 }
    return pr.total - pr.done
  }
  const ring = (p: Project) => {
    const pr = app.progress.get(p.id) ?? { done: 0, total: 0 }
    return pr.total ? pr.done / pr.total : 0
  }
  const L = 2 * Math.PI * 5.5

  function dropZone(key: string, fn: Drop | undefined) {
    return {
      ondragover: (e: DragEvent) => {
        if (!fn || !drag.ids) return
        e.preventDefault()
        over = key
      },
      ondragleave: () => (over = over === key ? null : over),
      ondrop: (e: DragEvent) => {
        if (!fn || !drag.ids) return
        e.preventDefault()
        const ts = drag.ids.map((id) => app.byId.get(id)).filter((t): t is Task => !!t)
        drag.ids = null
        over = null
        app.selection.clear()
        void fn(ts)
      },
    }
  }

  function projectMenu(p: Project): MenuItem[] {
    return [
      { label: 'Add task', icon: 'plus', run: () => app.openCapture({ projectId: p.id, areaId: p.areaId ?? undefined }) },
      { label: 'Add section', icon: 'list', run: () => ui.open({ kind: 'name', title: 'New section', value: '', placeholder: 'e.g. Packing', action: 'Add', done: (n) => app.addSection(p, n) }) },
      { label: 'Edit project…', icon: 'edit', run: () => ui.open({ kind: 'project', id: p.id, areaId: p.areaId }) },
      { sep: true },
      { label: 'Complete project', icon: 'circlecheck', run: () => app.completeProject(p) },
      { label: 'Delete project', icon: 'trash', danger: true, run: () => ui.open({ kind: 'confirm', title: `Delete “${p.name}”?`, body: 'Its open tasks move to Trash, where they stay for 30 days.', action: 'Delete project', danger: true, done: () => app.deleteProject(p) }) },
    ]
  }

  function areaMenu(a: Area): MenuItem[] {
    return [
      { label: `New project in ${a.name}`, icon: 'folder', run: () => ui.open({ kind: 'project', id: null, areaId: a.id }) },
      { label: 'Add task', icon: 'plus', run: () => app.openCapture({ areaId: a.id }) },
      { label: 'Edit area…', icon: 'edit', run: () => ui.open({ kind: 'area', id: a.id }) },
      { sep: true },
      { label: 'Delete area', icon: 'trash', danger: true, run: () => ui.open({ kind: 'confirm', title: `Delete “${a.name}”?`, body: 'Its projects and tasks stay; they just lose the area.', action: 'Delete area', danger: true, done: () => app.deleteArea(a) }) },
    ]
  }
</script>

<nav class="side">
  <div class="top" data-tauri-drag-region></div>
  <button class="search" onclick={() => (app.paletteOpen = true)}><Icon name="search" size={14} /><span>Search</span><kbd>⌘K</kbd></button>

  <div class="scroll body">
    <ul class="views">
      {#each VIEWS as it (it.label)}
        {@const n = it.count?.() ?? 0}
        <li>
          <button class="item" class:on={isActive(it.v)} class:over={over === it.label} onclick={() => app.go(it.v)} {...dropZone(it.label, it.drop)}>
            <Icon name={it.icon} size={15} />
            <span class="name">{it.label}</span>
            {#if it.label === 'Today' && app.counts.overdue}<span class="badge red" title="From earlier">{app.counts.overdue}</span>{/if}
            {#if n}<span class="n" class:gold={it.label === 'Inbox'}>{n}</span>{/if}
          </button>
        </li>
      {/each}
    </ul>

    {#each app.areas as a (a.id)}
      <div class="grp">
        <div class="ghead" class:on={isActive({ kind: 'area', id: a.id })} class:over={over === a.id} {...dropZone(a.id, (ts) => app.moveTo(ts, { projectId: null, areaId: a.id }))}>
          <button class="tw" class:closed={collapsed[a.id]} aria-label="Collapse" onclick={() => toggle(a.id)}><Icon name="chd" size={12} /></button>
          <button class="aname" onclick={() => app.go({ kind: 'area', id: a.id })} oncontextmenu={(e) => { e.preventDefault(); ui.openMenu(e, areaMenu(a)) }}>
            <i class="sq" style:background={colorVar(a.color)}></i>{a.name}
          </button>
          <button class="add" title="New project in {a.name}" onclick={() => ui.open({ kind: 'project', id: null, areaId: a.id })}><Icon name="plus" size={13} /></button>
        </div>
        {#if !collapsed[a.id]}
          <ul>
            {#each app.projects.filter((p) => p.areaId === a.id && !p.completed) as p (p.id)}
              {@render proj(p)}
            {/each}
          </ul>
        {/if}
      </div>
    {/each}

    {#if looseProjects.length}
      <div class="grp">
        <div class="ghead plain"><span class="aname static">Projects</span><button class="add" title="New project" onclick={() => ui.open({ kind: 'project', id: null, areaId: null })}><Icon name="plus" size={13} /></button></div>
        <ul>
          {#each looseProjects as p (p.id)}{@render proj(p)}{/each}
        </ul>
      </div>
    {/if}

    {#if app.filters.length}
      <div class="grp">
        <div class="ghead plain"><span class="aname static">Filters</span><button class="add" title="New filter" onclick={() => app.go({ kind: 'filterEdit', id: null, query: '' })}><Icon name="plus" size={13} /></button></div>
        <ul>
          {#each app.filters as f (f.id)}
            <li>
              <button class="item" class:on={isActive({ kind: 'filter', id: f.id })} onclick={() => app.go({ kind: 'filter', id: f.id })}
                oncontextmenu={(e) => { e.preventDefault(); ui.openMenu(e, [
                  { label: 'Edit filter…', icon: 'edit', run: () => app.go({ kind: 'filterEdit', id: f.id, query: f.query }) },
                  { sep: true },
                  { label: 'Delete filter', icon: 'trash', danger: true, run: () => app.deleteFilter(f) },
                ]) }}>
                <Icon name="filter" size={14} /><span class="name">{f.name}</span>
              </button>
            </li>
          {/each}
        </ul>
      </div>
    {/if}

    {#if app.tags.length}
      <div class="grp">
        <div class="ghead plain"><button class="tw" class:closed={collapsed.__tags} aria-label="Collapse" onclick={() => toggle('__tags')}><Icon name="chd" size={12} /></button><span class="aname static">Tags</span></div>
        {#if !collapsed.__tags}
          <div class="tags">
            {#each app.tags as [tag, n] (tag)}
              <button class="tag" class:on={isActive({ kind: 'tag', tag })} class:over={over === `#${tag}`} onclick={() => app.go({ kind: 'tag', tag })}
                {...dropZone(`#${tag}`, (ts) => app.bulkEdit(ts, `Tagged @${tag}`, (t) => ({ tags: [...new Set([...t.tags, tag])] })))}>@{tag}<span>{n}</span></button>
            {/each}
          </div>
        {/if}
      </div>
    {/if}
  </div>

  <div class="foot">
    <button class="newp" onclick={(e) => ui.menuAt(e.currentTarget as HTMLElement, [
      { label: 'New project', icon: 'folder', run: () => ui.open({ kind: 'project', id: null, areaId: null }) },
      { label: 'New area', icon: 'layers', run: () => ui.open({ kind: 'area', id: null }) },
      { label: 'New filter', icon: 'filter', run: () => app.go({ kind: 'filterEdit', id: null, query: '' }) },
    ])}><Icon name="plus" size={14} />New list</button>
    <span class="sp"></span>
    <button class="ic" class:on={app.view.kind === 'insights'} title="Insights" onclick={() => app.go({ kind: 'insights' })}><Icon name="chart" size={15} /></button>
    <button class="ic" class:on={app.view.kind === 'weekly'} title="Weekly review" onclick={() => app.go({ kind: 'weekly' })}><Icon name="history" size={15} /></button>
    <button class="ic" class:on={app.view.kind === 'settings'} title="Settings  ⌘," onclick={() => app.go({ kind: 'settings' })}><Icon name="gear" size={15} /></button>
  </div>
</nav>

{#snippet proj(p: Project)}
  <li>
    <button class="item proj" class:on={isActive({ kind: 'project', id: p.id })} class:over={over === p.id}
      onclick={() => app.go({ kind: 'project', id: p.id })}
      oncontextmenu={(e) => { e.preventDefault(); ui.openMenu(e, projectMenu(p)) }}
      {...dropZone(p.id, (ts) => app.moveTo(ts, { projectId: p.id, areaId: p.areaId }))}>
      <svg class="ring" viewBox="0 0 14 14">
        <circle cx="7" cy="7" r="5.5" fill="none" stroke="var(--ns-line-strong)" stroke-width="1.6" />
        <circle cx="7" cy="7" r="5.5" fill="none" stroke={colorVar(p.color)} stroke-width="1.6" stroke-linecap="round" stroke-dasharray="{L * ring(p)} {L}" transform="rotate(-90 7 7)" />
      </svg>
      <span class="name">{p.name}</span>
      {#if openCount(p)}<span class="n">{openCount(p)}</span>{/if}
    </button>
  </li>
{/snippet}

<style>
  .side {
    height: 100%; display: flex; flex-direction: column; min-height: 0;
    background: color-mix(in srgb, var(--ns-surface) 55%, var(--ns-canvas));
    border-right: 1px solid var(--ns-line-subtle);
  }
  .top { height: 40px; flex: none; }
  .search {
    margin: 0 12px 8px; height: 30px; display: flex; align-items: center; gap: 8px; padding: 0 8px 0 10px; border-radius: 8px;
    background: var(--ns-canvas); box-shadow: var(--ns-elev-1); color: var(--ns-text-tertiary); font-size: 13px;
  }
  .search span { flex: 1; text-align: left; }
  .search:hover { color: var(--ns-text-secondary); }
  .body { flex: 1; min-height: 0; padding: 0 8px 12px; }
  ul { list-style: none; margin: 0; padding: 0; }
  .views { margin-bottom: 14px; }
  .item {
    width: 100%; display: flex; align-items: center; gap: 9px; height: 30px; padding: 0 8px; border-radius: 7px;
    font-size: 13px; color: var(--ns-text-secondary); text-align: left;
  }
  .item :global(.ic) { color: var(--ns-text-tertiary); flex: none; }
  .item:hover { background: color-mix(in srgb, var(--ns-text) 5%, transparent); color: var(--ns-text); }
  .item.on { background: var(--ns-raised); color: var(--ns-text); font-weight: 500; }
  .item.on :global(.star) { color: var(--ns-accent); }
  .item.over, .ghead.over, .tag.over { background: var(--ns-accent-soft); box-shadow: inset 0 0 0 1px var(--ns-accent); color: var(--ns-text); }
  .name { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .n { font: 500 11px/1 var(--ns-font-mono); color: var(--ns-text-tertiary); }
  .n.gold { color: var(--ns-accent-ink); }
  .badge { font: 600 10px/1 var(--ns-font-mono); padding: 3px 5px; border-radius: 6px; }
  .badge.red { color: var(--ns-danger); background: color-mix(in srgb, var(--ns-danger) 14%, transparent); }
  .grp { margin-bottom: 12px; }
  .ghead { display: flex; align-items: center; gap: 2px; height: 28px; border-radius: 7px; padding-right: 4px; }
  .ghead:hover .add { opacity: 1; }
  .ghead.on .aname { color: var(--ns-text); }
  .tw { width: 18px; height: 18px; display: grid; place-items: center; color: var(--ns-text-disabled); border-radius: 4px; flex: none; transition: transform var(--ns-dur-fast); }
  .tw.closed { transform: rotate(-90deg); }
  .aname {
    flex: 1; display: flex; align-items: center; gap: 8px; min-width: 0; text-align: left;
    font: 600 11px/14px var(--ns-font-sans); letter-spacing: .6px; text-transform: uppercase; color: var(--ns-text-tertiary);
  }
  .aname:not(.static):hover { color: var(--ns-text); }
  .plain .aname { padding-left: 4px; }
  .sq { width: 8px; height: 8px; border-radius: 3px; flex: none; }
  .add { opacity: 0; width: 22px; height: 22px; display: grid; place-items: center; border-radius: 6px; color: var(--ns-text-tertiary); }
  .add:hover { background: var(--ns-raised); color: var(--ns-text); }
  .proj { padding-left: 12px; }
  .ring { width: 14px; height: 14px; flex: none; }
  .tags { display: flex; flex-wrap: wrap; gap: 4px; padding: 4px 6px; }
  .tag { display: inline-flex; gap: 5px; align-items: center; height: 24px; padding: 0 8px; border-radius: 999px; font-size: 12px; color: var(--ns-text-secondary); box-shadow: inset 0 0 0 1px var(--ns-line); }
  .tag span { font: 500 10px/1 var(--ns-font-mono); color: var(--ns-text-disabled); }
  .tag:hover, .tag.on { color: var(--ns-text); background: var(--ns-raised); }
  .foot { display: flex; align-items: center; gap: 2px; padding: 8px 10px 10px; border-top: 1px solid var(--ns-line-subtle); }
  .newp { display: flex; align-items: center; gap: 6px; height: 28px; padding: 0 8px; border-radius: 7px; font-size: 13px; color: var(--ns-text-secondary); }
  .newp:hover { background: var(--ns-raised); color: var(--ns-text); }
  .sp { flex: 1; }
  .ic { width: 28px; height: 28px; display: grid; place-items: center; border-radius: 7px; color: var(--ns-text-tertiary); }
  .ic:hover, .ic.on { background: var(--ns-raised); color: var(--ns-text); }
</style>
