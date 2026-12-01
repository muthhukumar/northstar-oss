<script lang="ts">
  import type { Task } from './domain/model.js'
  import { app } from './state.svelte.js'
  import { ui } from './ui.svelte.js'
  import { drag, DRAG_TYPE } from './drag.svelte.js'
  import { taskMenu, openLink } from './actions.js'
  import { titleLink } from './domain/links.js'
  import { colorVar, deadlineText, dueText } from './format.js'
  import Icon from './Icon.svelte'
  import Check from './Check.svelte'

  let {
    task,
    showProject = true,
    showDate = true,
    onDrop,
  }: {
    task: Task
    showProject?: boolean
    showDate?: boolean
    /** Called when rows are dropped on this one (after = below it). Omit where order isn't manual. */
    onDrop?: (ids: string[], targetId: string, after: boolean) => void
  } = $props()

  const today = $derived(app.today)
  const done = $derived(task.status === 'done' || task.status === 'skipped' || app.flashing.has(task.id))
  const project = $derived(task.projectId ? app.projectById.get(task.projectId) : null)
  const area = $derived(!project && task.areaId ? app.areaById.get(task.areaId) : null)
  const section = $derived(project && task.sectionId ? project.sections.find((s) => s.id === task.sectionId) : null)
  const parent = $derived(task.parentId ? app.byId.get(task.parentId) : null)
  const checklist = $derived(task.checklist.length ? `${task.checklist.filter((c) => c.done).length}/${task.checklist.length}` : '')
  const selected = $derived(app.selectedId === task.id)
  const picked = $derived(app.selection.has(task.id))
  const dueTone = $derived(task.due == null ? '' : task.due < today ? 'over' : task.due === today ? 'today' : '')
  const deadlineHot = $derived(task.deadline != null && task.deadline <= today)
  const link = $derived(titleLink(task.title))
  const showDue = $derived(showDate && !!task.due && !(task.due === today && (task.dueTime || (app.view.kind === 'today' && !task.evening))))
  let dropAt = $state<'above' | 'below' | null>(null)

  function click(e: MouseEvent) {
    if ((e.target as HTMLElement).closest('button')) return
    app.pick(task.id, e)
  }

  function menu(e: MouseEvent) {
    e.preventDefault()
    if (!app.selection.has(task.id)) {
      app.selection.clear()
      app.select(task.id)
    }
    ui.openMenu(e, taskMenu(app.targets()))
  }

  function dragStart(e: DragEvent) {
    const ids = app.selection.has(task.id) ? [...app.selection] : [task.id]
    drag.ids = ids
    e.dataTransfer!.effectAllowed = 'move'
    e.dataTransfer!.setData(DRAG_TYPE, JSON.stringify(ids))
    e.dataTransfer!.setData('text/plain', ids.map((id) => app.byId.get(id)?.title ?? '').join('\n'))
  }

  function over(e: DragEvent) {
    if (!onDrop || !drag.ids || drag.ids.includes(task.id)) return
    e.preventDefault()
    const r = (e.currentTarget as HTMLElement).getBoundingClientRect()
    dropAt = e.clientY < r.top + r.height / 2 ? 'above' : 'below'
  }

  function drop(e: DragEvent) {
    if (!onDrop || !drag.ids) return
    e.preventDefault()
    e.stopPropagation()
    onDrop(drag.ids, task.id, dropAt === 'below')
    dropAt = null
    drag.ids = null
  }
</script>

<!-- svelte-ignore a11y_click_events_have_key_events -->
<div
  class="row"
  class:selected
  class:picked
  class:done
  class:dragging={drag.ids?.includes(task.id)}
  class:above={dropAt === 'above'}
  class:below={dropAt === 'below'}
  class:trashed={task.status === 'trashed'}
  data-task={task.id}
  role="button"
  tabindex="-1"
  draggable={task.status !== 'trashed'}
  onclick={click}
  ondblclick={() => app.select(task.id)}
  oncontextmenu={menu}
  ondragstart={dragStart}
  ondragend={() => (drag.ids = null)}
  ondragover={over}
  ondragleave={() => (dropAt = null)}
  ondrop={drop}
>
  {#if task.status === 'trashed'}
    <button class="restore" title="Restore" onclick={() => app.restore(task)}><Icon name="restore" size={15} /></button>
  {:else}
    <Check {task} {done} />
  {/if}
  <span class="title">
    {#if task.northStarOn === today && task.status === 'open'}<Icon name="star" size={13} class="ns" />{/if}
    {#if parent}<span class="parent">{parent.title} ›</span>{/if}
    <span class="tt">{task.title || 'Untitled'}</span>
    {#if link}<button class="lnk" title="Open link" onclick={() => openLink(link)}><Icon name="link" size={12} /></button>{/if}
  </span>
  <span class="c info">
    {#if task.recurrence}<Icon name="repeat" size={12} />{/if}
    {#if task.reminders.length && task.status === 'open'}<Icon name="bell" size={12} />{/if}
    {#if checklist}<span class="m"><Icon name="checks" size={12} />{checklist}</span>{/if}
    {#if task.notes.trim()}<Icon name="note" size={12} />{/if}
    {#if task.attachments.length}<Icon name="clip" size={12} />{/if}
    {#each task.tags.slice(0, 3) as tag (tag)}<span class="m tag">@{tag}</span>{/each}
  </span>
  <span class="c when">
    {#if showDue}
      <span class="m {dueTone}">{task.evening && task.due === today ? 'Evening' : dueText(task.due!, today)}</span>
    {:else if task.someday && app.view.kind !== 'someday'}
      <span class="m">Someday</span>
    {/if}
    {#if task.dueTime}<span class="m {task.due === today ? 'today' : ''}"><Icon name="clock" size={12} />{task.dueTime}</span>{/if}
  </span>
  <span class="c dl">
    {#if task.deadline}<span class="m" class:hot={deadlineHot}><Icon name="hour" size={12} />{deadlineText(task.deadline, today)}</span>{/if}
  </span>
  <span class="c place">
    {#if showProject && (project || area)}
      <span class="m"><i class="dot" style:background={colorVar((project ?? area)?.color)}></i><span class="pn">{(project ?? area)?.name}{section ? ` › ${section.name}` : ''}</span></span>
    {/if}
  </span>
</div>

<style>
  .row {
    position: relative;
    display: grid;
    grid-template-columns: 18px minmax(0, 1fr) auto auto auto auto;
    align-items: center;
    column-gap: 11px;
    min-height: var(--row-h, 36px);
    padding: 5px 10px;
    border-radius: 9px;
    transition: background var(--ns-dur-fast) var(--ns-ease-standard), opacity var(--ns-dur-base);
  }
  .row:hover { background: color-mix(in srgb, var(--ns-text) 4%, transparent); }
  .row.selected { background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line); }
  .row.picked { background: var(--ns-accent-soft); box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--ns-accent) 35%, transparent); }
  .row.dragging { opacity: .4; }
  .row.above::before, .row.below::after {
    content: ''; position: absolute; left: 8px; right: 8px; height: 2px; border-radius: 1px; background: var(--ns-accent);
  }
  .row.above::before { top: -1px; }
  .row.below::after { bottom: -1px; }
  .title {
    min-width: 0;
    font: 400 14px/20px var(--ns-font-sans);
    display: flex;
    align-items: center;
    gap: 6px;
  }
  .tt { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; min-width: 0; }
  .title :global(.ns) { color: var(--ns-accent); flex: none; }
  .parent { color: var(--ns-text-tertiary); white-space: nowrap; flex: none; max-width: 40%; overflow: hidden; text-overflow: ellipsis; }
  .lnk { color: var(--ns-text-tertiary); display: grid; place-items: center; width: 20px; height: 20px; border-radius: 5px; flex: none; }
  .lnk:hover { color: var(--ns-accent-ink); background: var(--ns-accent-soft); }
  .done .tt { color: var(--ns-text-tertiary); text-decoration: line-through; text-decoration-color: var(--ns-text-disabled); }
  .trashed .tt { color: var(--ns-text-secondary); }
  .c { display: flex; align-items: center; gap: 8px; min-width: 0; color: var(--ns-text-tertiary); white-space: nowrap; }
  .c:empty { display: none; }
  .m { display: inline-flex; align-items: center; gap: 4px; font: 400 12px/16px var(--ns-font-sans); color: var(--ns-text-tertiary); white-space: nowrap; min-width: 0; }
  .m.today { color: var(--ns-accent-ink); }
  .m.over { color: var(--ns-danger); }
  .m.hot { color: var(--ns-accent-ink); }
  .place .m { max-width: 160px; }
  .pn { overflow: hidden; text-overflow: ellipsis; }
  .restore { width: 18px; height: 18px; display: grid; place-items: center; color: var(--ns-text-tertiary); border-radius: 6px; }
  .restore:hover { color: var(--ns-accent-ink); background: var(--ns-accent-soft); }

  /* Wide lists: details line up in columns, so the width carries information instead of a gap. */
  @container list (min-width: 820px) {
    .row { grid-template-columns: 18px minmax(0, 1fr) 150px 120px 120px 190px; }
    .c, .c:empty { display: flex; }
    .info { justify-content: flex-end; }
    .place .m { max-width: 190px; }
  }
</style>
