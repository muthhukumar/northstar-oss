<script lang="ts">
  import type { Reminder, Task } from './domain/model.js'
  import { app } from './state.svelte.js'
  import { ui } from './ui.svelte.js'
  import { addDays } from './domain/dates.js'
  import { describe } from './domain/recurrences.js'
  import { subtasks as subtasksOf } from './domain/views.js'
  import { QuickAddParser } from './domain/parser.js'
  import { describeReminder } from './domain/reminders.js'
  import { titleLink, firstLink } from './domain/links.js'
  import { taskMenu, openLink } from './actions.js'
  import { colorVar, dateText, deadlineText, relTime } from './format.js'
  import Icon from './Icon.svelte'
  import Check from './Check.svelte'
  import TaskRow from './TaskRow.svelte'

  let { task }: { task: Task } = $props()

  let title = $state('')
  let notes = $state('')
  let newItem = $state('')
  let newSub = $state('')
  let comment = $state('')
  let tagDraft = $state('')
  let customRem = $state<{ date: string; time: string } | null>(null)
  let dropping = $state(false)
  let fileInput = $state<HTMLInputElement | null>(null)
  let lastId = ''

  $effect.pre(() => {
    if (task.id !== lastId) {
      lastId = task.id
      title = task.title
      notes = task.notes
      newItem = ''
      newSub = ''
      comment = ''
      tagDraft = ''
      customRem = null
    }
  })
  // Follow remote edits while the field isn't being edited.
  $effect(() => {
    const t = task.title
    if (document.activeElement?.id !== 'd-title') title = t
  })
  $effect(() => {
    const n = task.notes
    if (document.activeElement?.id !== 'd-notes') notes = n
  })

  const today = $derived(app.today)
  const done = $derived(task.status === 'done' || task.status === 'skipped' || app.flashing.has(task.id))
  const project = $derived(task.projectId ? app.projectById.get(task.projectId) ?? null : null)
  const section = $derived(project && task.sectionId ? project.sections.find((s) => s.id === task.sectionId) ?? null : null)
  const area = $derived(app.areaById.get(task.areaId ?? project?.areaId ?? '') ?? null)
  const subs = $derived(subtasksOf(app.tasks, task.id))
  const activity = $derived([...task.activity].reverse())
  const link = $derived(titleLink(task.title) ?? firstLink(task.notes))
  const when = $derived(
    task.someday ? 'someday' : task.due === today ? (task.evening ? 'evening' : 'today') : task.due === addDays(today, 1) ? 'tomorrow' : task.due ? 'date' : 'none',
  )
  const place = $derived(task.projectId ? `p:${task.projectId}${task.sectionId ? `:${task.sectionId}` : ''}` : task.areaId ? `a:${task.areaId}` : '')
  const remOptions = $derived(task.dueTime ? [0, 10, 30, 60, 1440] : [0, 1440])

  function saveTitle() {
    const raw = title.trim()
    if (!raw || raw === task.title) {
      title = task.title
      return
    }
    // `#project`, `@tag` and `!p1` typed into the title are applied, like on the phone.
    const p = new QuickAddParser(today, app.isDestination).parse(raw)
    const tokens = p.tokens.filter((t) => t.kind === 'tag' || t.kind === 'priority' || t.kind === 'destination')
    if (!tokens.length) {
      void app.update(task, { title: raw }, 'Renamed')
      return
    }
    let clean = ''
    let last = 0
    for (const t of tokens) {
      clean += raw.slice(last, t.start) + ' '
      last = t.end
    }
    clean = (clean + raw.slice(last)).replace(/\s+/g, ' ').trim()
    const dest = app.resolveDestination(p.destination)
    const patch: Partial<Task> = { title: clean || task.title, tags: [...new Set([...task.tags, ...p.tags])] }
    if (p.priority) patch.priority = p.priority
    if (dest.projectId || dest.areaId) Object.assign(patch, { projectId: dest.projectId, areaId: dest.areaId, sectionId: null })
    title = patch.title!
    void app.update(task, patch, 'Edited')
  }

  function saveNotes() {
    if (notes !== task.notes) void app.update(task, { notes }, 'Edited notes')
  }

  function setPlace(v: string) {
    const [k, id, sid] = v.split(':')
    if (k === 'p') {
      const p = app.projectById.get(id)
      void app.update(task, { projectId: id, areaId: p?.areaId ?? null, sectionId: sid ?? null }, `Moved to ${p?.name}`, `Moved to ${p?.name}`)
    } else if (k === 'a') {
      const a = app.areaById.get(id)
      void app.update(task, { projectId: null, sectionId: null, areaId: id }, `Moved to ${a?.name}`, `Moved to ${a?.name}`)
    } else void app.update(task, { projectId: null, sectionId: null, areaId: null }, 'Moved to Inbox', 'Moved to Inbox')
  }

  /** A repeating task asks whether a new date moves just this one or the whole series (like the phone). */
  function setDate(due: string | null) {
    const rule = task.recurrence
    const save = (patch: Partial<Task>, what: string) => app.update(task, patch, what, what)
    const base: Partial<Task> = { due, someday: false, evening: due === today ? task.evening : false }
    if (rule && due && task.due && due !== task.due) {
      ui.open({
        kind: 'scope',
        done: (thisOnly) =>
          save({ ...base, recurrence: thisOnly ? { ...rule, anchor: rule.anchor ?? task.due } : { ...rule, anchor: null } }, thisOnly ? 'Moved this occurrence' : 'Moved the series'),
      })
    } else void save(due ? base : { due: null, dueTime: null, evening: false }, due ? 'Date changed' : 'Date cleared')
  }

  function setTime(v: string | null) {
    const evening = v ? v >= app.settings.eveningStarts : task.evening
    const reminders: Reminder[] = v && !task.reminders.length ? [{ before: 0 }] : task.reminders
    void app.update(task, { dueTime: v, due: v && !task.due ? today : task.due, evening: (task.due ?? today) === today ? evening : task.evening, reminders }, v ? `Time ${v}` : 'Time cleared')
  }

  const REPEATS = $derived.by(() => {
    const anchor = task.due ?? today
    const dow = ((new Date(anchor + 'T12:00').getDay() + 6) % 7) + 1
    const dom = Number(anchor.slice(8))
    const base = { interval: 1, mode: 'schedule' as const, end: null, occurrences: 0, anchor: null }
    return {
      daily: { freq: 'daily' as const, weekdays: [], monthDay: null, ...base },
      weekdays: { freq: 'daily' as const, weekdays: [1, 2, 3, 4, 5], monthDay: null, ...base },
      weekly: { freq: 'weekly' as const, weekdays: [dow], monthDay: null, ...base },
      monthly: { freq: 'monthly' as const, weekdays: [], monthDay: { day: dom }, ...base },
      yearly: { freq: 'yearly' as const, weekdays: [], monthDay: null, ...base },
    }
  })
  const repeatKey = $derived.by(() => {
    const r = task.recurrence
    if (!r) return 'none'
    for (const [k, v] of Object.entries(REPEATS)) {
      if (v.freq === r.freq && r.interval === 1 && JSON.stringify(v.weekdays) === JSON.stringify(r.weekdays) && JSON.stringify(v.monthDay) === JSON.stringify(r.monthDay) && !r.end && r.mode === 'schedule') return k
    }
    return 'custom'
  })
  function setRepeat(k: string) {
    if (k === 'edit') return ui.open({ kind: 'repeat', id: task.id })
    if (k === 'custom') return
    const rule = k === 'none' ? null : { ...REPEATS[k as keyof typeof REPEATS] }
    const patch: Partial<Task> = { recurrence: rule }
    if (rule && !task.due) patch.due = today
    void app.update(task, patch, rule ? `Repeats ${describe(rule).toLowerCase()}` : 'Stopped repeating', rule ? 'Repeat set' : 'Repeat removed')
  }

  function toggleReminder(r: Reminder) {
    const has = task.reminders.some((x) => JSON.stringify(x) === JSON.stringify(r))
    const list = has ? task.reminders.filter((x) => JSON.stringify(x) !== JSON.stringify(r)) : [...task.reminders, r]
    void app.update(task, { reminders: list, snoozedUntil: null }, 'Reminders changed')
  }
  function addCustomReminder() {
    if (!customRem?.date || !customRem.time) return
    toggleReminder({ date: customRem.date, time: customRem.time })
    customRem = null
  }

  function toggleItem(id: string) {
    void app.update(task, { checklist: task.checklist.map((c) => (c.id === id ? { ...c, done: !c.done } : c)) }, 'Edited checklist')
  }
  function renameItem(id: string, text: string) {
    const cur = task.checklist.find((c) => c.id === id)
    if (!cur || cur.text === text.trim()) return
    if (!text.trim()) return removeItem(id)
    void app.update(task, { checklist: task.checklist.map((c) => (c.id === id ? { ...c, text: text.trim() } : c)) }, 'Edited checklist')
  }
  function removeItem(id: string) {
    void app.update(task, { checklist: task.checklist.filter((c) => c.id !== id) }, 'Edited checklist')
  }
  function addItem() {
    const text = newItem.trim()
    if (!text) return
    newItem = ''
    // Several lines pasted at once become several items.
    const items = text.split('\n').map((t) => t.trim()).filter(Boolean).map((t) => ({ id: crypto.randomUUID().slice(0, 8), text: t, done: false }))
    void app.update(task, { checklist: [...task.checklist, ...items] }, 'Edited checklist')
  }
  async function addSub() {
    const t = newSub.trim()
    if (!t) return
    newSub = ''
    app.captureSeed = { parentId: task.id, projectId: task.projectId ?? undefined, areaId: task.areaId ?? undefined, sectionId: task.sectionId ?? undefined }
    await app.create(new QuickAddParser(today, app.isDestination).parse(t))
    app.captureSeed = null
  }
  function addTag() {
    const t = tagDraft.trim().replace(/^[@#]/, '')
    tagDraft = ''
    if (!t || task.tags.includes(t)) return
    void app.update(task, { tags: [...task.tags, t] }, `Tagged @${t}`)
  }
  function sendComment() {
    const c = comment
    comment = ''
    void app.comment(task, c)
  }
  async function addFiles(files: FileList | File[] | null) {
    for (const f of files ?? []) await app.attach(task, f)
  }
  const fmtSize = (n: number) => (n < 1024 ? `${n} B` : n < 1048576 ? `${Math.round(n / 1024)} KB` : `${(n / 1048576).toFixed(1)} MB`)
  const blurOnEnter = (e: KeyboardEvent) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault()
      ;(e.target as HTMLElement).blur()
    }
    if (e.key === 'Escape') {
      e.stopPropagation()
      ;(e.target as HTMLElement).blur()
    }
  }
</script>

<!-- svelte-ignore a11y_no_static_element_interactions -->
<article
  class="detail"
  class:dropping
  ondragover={(e) => { if (e.dataTransfer?.types.includes('Files')) { e.preventDefault(); dropping = true } }}
  ondragleave={(e) => { if (e.currentTarget === e.target) dropping = false }}
  ondrop={(e) => { if (e.dataTransfer?.files.length) { e.preventDefault(); dropping = false; void addFiles(e.dataTransfer.files) } }}
>
  <header>
    <div class="crumb">
      {#if project}
        <button onclick={() => app.go({ kind: 'project', id: project.id })}><i class="dot" style:background={colorVar(project.color)}></i>{area ? `${area.name} › ` : ''}{project.name}{section ? ` › ${section.name}` : ''}</button>
      {:else if area}
        <button onclick={() => app.go({ kind: 'area', id: area.id })}><i class="dot" style:background={colorVar(area.color)}></i>{area.name}</button>
      {:else}
        <span><Icon name="inbox" size={12} />Inbox</span>
      {/if}
      <span class="sp"></span>
      {#if link}<button class="icon" title="Open link" onclick={() => openLink(link)}><Icon name="link" size={14} /></button>{/if}
      <button class="icon" title="More" onclick={(e) => ui.menuAt(e.currentTarget as HTMLElement, taskMenu([task]))}><Icon name="more" size={15} /></button>
      <button class="icon" title="Close  Esc" onclick={() => app.select(null)}><Icon name="x" size={15} /></button>
    </div>
    <div class="title">
      <Check {task} {done} size={22} />
      <textarea id="d-title" rows="1" bind:value={title} onblur={saveTitle} onkeydown={blurOnEnter} class:done spellcheck="false"></textarea>
    </div>
  </header>

  <div class="body scroll">
    {#if task.status === 'open'}
      <section class="when">
        <div class="seg">
          <button class:on={when === 'today'} onclick={() => app.schedule(task, 'today')}><Icon name="star" size={12} />Today</button>
          <button class:on={when === 'evening'} onclick={() => app.schedule(task, 'evening')}><Icon name="moon" size={12} />Evening</button>
          <button class:on={when === 'tomorrow'} onclick={() => app.schedule(task, 'tomorrow')}>Tomorrow</button>
          <button class:on={when === 'someday'} onclick={() => app.schedule(task, 'someday')}>Someday</button>
        </div>
      </section>
    {:else}
      <p class="state">{task.status === 'trashed' ? `Deleted ${task.trashedAt ? relTime(task.trashedAt) + ' ago' : ''}` : `${task.status === 'skipped' ? 'Skipped' : 'Completed'} ${task.completedAt ? dateText(task.completedAt.slice(0, 10), today) : ''}`}</p>
    {/if}

    <dl class="props">
      <dt><Icon name="cal" size={14} />Date</dt>
      <dd>
        <input type="date" value={task.due ?? ''} onchange={(e) => setDate((e.target as HTMLInputElement).value || null)} />
        {#if task.due}<button class="clear" title="Clear" onclick={() => setDate(null)}><Icon name="x" size={12} /></button>{/if}
      </dd>
      <dt><Icon name="clock" size={14} />Time</dt>
      <dd>
        <input type="time" value={task.dueTime ?? ''} onchange={(e) => setTime((e.target as HTMLInputElement).value || null)} />
        {#if task.dueTime}<button class="clear" title="Clear" onclick={() => setTime(null)}><Icon name="x" size={12} /></button>{/if}
      </dd>
      <dt><Icon name="hour" size={14} />Deadline</dt>
      <dd>
        <input type="date" value={task.deadline ?? ''} onchange={(e) => {
          const v = (e.target as HTMLInputElement).value || null
          void app.update(task, { deadline: v }, v ? `Deadline ${v}` : 'Deadline cleared')
        }} />
        {#if task.deadline}<span class="muted">{deadlineText(task.deadline, today)}</span>{/if}
      </dd>
      <dt><Icon name="arrow" size={14} />Start</dt>
      <dd>
        <input type="date" value={task.start ?? ''} onchange={(e) => {
          const v = (e.target as HTMLInputElement).value || null
          void app.update(task, { start: v }, v ? `Starts ${v}` : 'Start cleared')
        }} />
        {#if task.start && task.start > today}<span class="muted">hidden until then</span>{/if}
      </dd>
      <dt><Icon name="repeat" size={14} />Repeat</dt>
      <dd>
        <select value={repeatKey} onchange={(e) => setRepeat((e.target as HTMLSelectElement).value)}>
          <option value="none">Never</option>
          <option value="daily">Daily</option>
          <option value="weekdays">Every weekday</option>
          <option value="weekly">Weekly</option>
          <option value="monthly">Monthly</option>
          <option value="yearly">Yearly</option>
          {#if repeatKey === 'custom' && task.recurrence}<option value="custom">{describe(task.recurrence)}</option>{/if}
          <option value="edit">Custom…</option>
        </select>
        {#if task.recurrence}<button class="link" onclick={() => ui.open({ kind: 'repeat', id: task.id })}>Edit</button>{/if}
      </dd>
      <dt><Icon name="bell" size={14} />Remind</dt>
      <dd class="wrap">
        {#each remOptions as m (m)}
          {@const r = { before: m }}
          <button class="chip" class:on={task.reminders.some((x) => 'before' in x && x.before === m)} disabled={!task.due} title={task.due ? '' : 'Add a date first'} onclick={() => toggleReminder(r)}>{describeReminder(r, task, today)}</button>
        {/each}
        {#each task.reminders.filter((x) => 'date' in x) as r (JSON.stringify(r))}
          <button class="chip on" title="Remove" onclick={() => toggleReminder(r)}>{describeReminder(r, task, today)}<Icon name="x" size={10} /></button>
        {/each}
        {#if customRem}
          <span class="custom">
            <input type="date" bind:value={customRem.date} />
            <input type="time" bind:value={customRem.time} />
            <button class="chip on" onclick={addCustomReminder}>Add</button>
          </span>
        {:else}
          <button class="chip" onclick={() => (customRem = { date: task.due ?? today, time: task.dueTime ?? app.settings.defaultReminderTime })}><Icon name="plus" size={11} />At…</button>
        {/if}
      </dd>
      <dt><Icon name="flag" size={14} />Priority</dt>
      <dd>
        <div class="seg small">
          {#each [1, 2, 3, 4] as p (p)}
            <button class:on={task.priority === p} class="p{p}" onclick={() => app.update(task, { priority: p }, p === 4 ? 'Priority cleared' : `Priority P${p}`)}>{p === 4 ? 'None' : `P${p}`}</button>
          {/each}
        </div>
      </dd>
      <dt><Icon name="folder" size={14} />Place</dt>
      <dd>
        <select value={place} onchange={(e) => setPlace((e.target as HTMLSelectElement).value)}>
          <option value="">Inbox / none</option>
          {#each app.areas as a (a.id)}
            <optgroup label={a.name}>
              <option value="a:{a.id}">{a.name} (area)</option>
              {#each app.projects.filter((p) => p.areaId === a.id && !p.completed) as p (p.id)}
                <option value="p:{p.id}">{p.name}</option>
                {#each [...p.sections].sort((x, y) => x.order - y.order) as s (s.id)}<option value="p:{p.id}:{s.id}">&nbsp;&nbsp;› {s.name}</option>{/each}
              {/each}
            </optgroup>
          {/each}
          {#each app.projects.filter((p) => !p.areaId && !p.completed) as p (p.id)}
            <option value="p:{p.id}">{p.name}</option>
            {#each [...p.sections].sort((x, y) => x.order - y.order) as s (s.id)}<option value="p:{p.id}:{s.id}">&nbsp;&nbsp;› {s.name}</option>{/each}
          {/each}
        </select>
      </dd>
      <dt><Icon name="tag" size={14} />Tags</dt>
      <dd class="wrap">
        {#each task.tags as t (t)}
          <button class="chip" title="Remove" onclick={() => app.update(task, { tags: task.tags.filter((x) => x !== t) }, `Untagged @${t}`)}>@{t}<Icon name="x" size={10} /></button>
        {/each}
        <input class="tag-in" list="ns-tags" placeholder="Add tag" bind:value={tagDraft} onkeydown={(e) => { if (e.key === 'Enter') addTag() }} onblur={addTag} />
        <datalist id="ns-tags">{#each app.tags as [t] (t)}<option value={t}></option>{/each}</datalist>
      </dd>
    </dl>

    <div class="row-btns">
      <button class="nsbtn" class:on={task.northStarOn === today} onclick={() => app.toggleNorthStar(task)}>
        <Icon name="star" size={13} />{task.northStarOn === today ? 'Today’s north star' : 'Make it today’s north star'}
      </button>
      {#if task.recurrence && task.status === 'open'}
        <button class="nsbtn" onclick={() => app.toggleComplete(task, true)}><Icon name="skip" size={12} />Skip this one</button>
      {/if}
    </div>

    <section>
      <div class="lbl">Notes</div>
      <textarea id="d-notes" class="notes" bind:value={notes} onblur={saveNotes} placeholder="Add notes" rows="4"></textarea>
    </section>

    <section>
      <div class="lbl">Checklist {#if task.checklist.length}<span class="n">{task.checklist.filter((c) => c.done).length}/{task.checklist.length}</span>{/if}</div>
      <ul class="cl">
        {#each task.checklist as item (item.id)}
          <li class:done={item.done}>
            <button class="box" class:on={item.done} aria-label="Toggle" onclick={() => toggleItem(item.id)}>
              <svg viewBox="0 0 12 12"><path d="M2.2 6.3 4.9 9 9.8 3.4" /></svg>
            </button>
            <input value={item.text} onblur={(e) => renameItem(item.id, (e.target as HTMLInputElement).value)} onkeydown={blurOnEnter} />
            <button class="rm" aria-label="Remove" onclick={() => removeItem(item.id)}><Icon name="x" size={12} /></button>
          </li>
        {/each}
        <li class="add">
          <Icon name="plus" size={14} />
          <input placeholder="Add item" bind:value={newItem} onkeydown={(e) => { if (e.key === 'Enter') addItem() }} />
        </li>
      </ul>
    </section>

    <section>
      <div class="lbl">Subtasks {#if subs.length}<span class="n">{subs.length}</span>{/if}</div>
      <div class="subs">{#each subs as s (s.id)}<TaskRow task={s} showProject={false} />{/each}</div>
      <div class="cl"><div class="add li"><Icon name="plus" size={14} /><input placeholder="Add subtask" bind:value={newSub} onkeydown={(e) => { if (e.key === 'Enter') void addSub() }} /></div></div>
    </section>

    <section>
      <div class="lbl">Files {#if task.attachments.length}<span class="n">{task.attachments.length}</span>{/if}</div>
      {#each task.attachments as a (a.id)}
        <div class="file">
          <Icon name="file" size={15} />
          <button class="fname" onclick={() => app.openAttachment(a)}>{a.name}</button>
          <span class="muted">{app.uploading.has(a.id) ? 'Uploading…' : fmtSize(a.size)}</span>
          <button class="rm show" aria-label="Remove" onclick={() => app.detach(task, a)}><Icon name="x" size={12} /></button>
        </div>
      {/each}
      <button class="addfile" onclick={() => fileInput?.click()}><Icon name="clip" size={14} />Add file <span class="muted">or drop it here · up to 10 MB</span></button>
      <input bind:this={fileInput} type="file" multiple hidden onchange={(e) => { void addFiles((e.target as HTMLInputElement).files); (e.target as HTMLInputElement).value = '' }} />
    </section>

    <section>
      <div class="lbl">Activity</div>
      <div class="comment">
        <input placeholder="Comment — mention @claude to hand it over" bind:value={comment} onkeydown={(e) => { if (e.key === 'Enter') sendComment() }} />
      </div>
      <ol class="act">
        {#each activity.slice(0, 40) as a, i (i)}
          <li>
            <span class="av" class:claude={/claude/i.test(a.device)}>{(a.device || '?').slice(0, 1).toUpperCase()}</span>
            <div>
              <span class="txt">{a.text}</span>
              <span class="meta">{a.device} · {relTime(a.at)}</span>
            </div>
          </li>
        {/each}
      </ol>
    </section>
  </div>

  <footer>
    <span class="muted small">Created {task.createdAt ? dateText(task.createdAt.slice(0, 10), today) : ''}</span>
    <span class="sp"></span>
    {#if task.status === 'trashed'}
      <button class="btn" onclick={() => app.restore(task)}><Icon name="restore" size={14} />Restore</button>
      <button class="btn ghost danger" onclick={() => ui.open({ kind: 'confirm', title: `Delete “${task.title}” for good?`, body: 'You can undo for a few seconds, then it’s gone.', action: 'Delete forever', danger: true, done: () => app.deleteForever(task) })}>Delete forever</button>
    {:else}
      <button class="btn ghost" onclick={() => app.duplicate(task)} title="Duplicate  ⌘D"><Icon name="copy" size={14} />Duplicate</button>
      <button class="btn ghost danger" onclick={() => app.trash(task)} title="Delete  ⌘⌫"><Icon name="trash" size={14} />Delete</button>
    {/if}
  </footer>
  {#if dropping}<div class="dropmask"><Icon name="clip" size={22} />Drop to attach</div>{/if}
</article>

<style>
  .detail { position: relative; height: 100%; display: flex; flex-direction: column; background: var(--ns-surface); border-left: 1px solid var(--ns-line-subtle); overflow: hidden; }
  header { padding: 10px 18px 8px; }
  .crumb { display: flex; align-items: center; gap: 4px; font-size: 12px; color: var(--ns-text-tertiary); min-height: 28px; }
  .crumb > button:first-child, .crumb > span:first-child { display: inline-flex; align-items: center; gap: 6px; color: inherit; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .crumb button:hover { color: var(--ns-text); }
  .sp { flex: 1; }
  .icon { width: 26px; height: 26px; border-radius: 7px; display: grid !important; place-items: center; flex: none; }
  .icon:hover { background: var(--ns-raised); }
  .title { display: flex; gap: 12px; align-items: flex-start; margin-top: 8px; }
  .title :global(.ck) { margin-top: 4px; }
  #d-title { flex: 1; border: 0; background: transparent; resize: none; padding: 0; field-sizing: content; font: 600 19px/26px var(--ns-font-sans); letter-spacing: -.2px; color: var(--ns-text); user-select: text; }
  #d-title.done { color: var(--ns-text-tertiary); text-decoration: line-through; }
  .body { flex: 1; padding: 6px 18px 18px; display: flex; flex-direction: column; gap: 18px; }
  .state { margin: 0; font-size: 13px; color: var(--ns-text-tertiary); }
  .seg { display: flex; padding: 3px; border-radius: 10px; background: var(--ns-canvas); box-shadow: var(--ns-elev-1); }
  .seg button { flex: 1; height: 28px; border-radius: 7px; display: flex; align-items: center; justify-content: center; gap: 5px; font: 500 12px/16px var(--ns-font-sans); color: var(--ns-text-tertiary); transition: background var(--ns-dur-fast), color var(--ns-dur-fast); }
  .seg button:hover { color: var(--ns-text); }
  .seg button.on { background: var(--ns-raised); color: var(--ns-text); box-shadow: var(--ns-elev-1); }
  .seg button.on :global(.star) { color: var(--ns-accent); }
  .seg.small button { height: 24px; }
  .seg.small button.on.p1 { color: var(--ns-accent-ink); }
  .props { display: grid; grid-template-columns: 92px 1fr; row-gap: 2px; margin: 0; font-size: 13px; }
  .props dt { display: flex; align-items: center; gap: 8px; color: var(--ns-text-tertiary); min-height: 32px; }
  .props dd { margin: 0; display: flex; align-items: center; gap: 8px; min-height: 32px; flex-wrap: wrap; min-width: 0; }
  .props dd.wrap { padding: 3px 0; gap: 5px; }
  .props input[type='date'], .props input[type='time'], .props select {
    height: 28px; border: 0; border-radius: 7px; padding: 0 8px; background: var(--ns-canvas); color: var(--ns-text);
    box-shadow: var(--ns-elev-1); font-size: 13px; color-scheme: inherit; max-width: 100%;
  }
  .props select { min-width: 160px; max-width: 240px; }
  .props dd > :global(.seg) { flex: 1; max-width: 280px; }
  .chip { height: 24px; font-size: 12px; }
  .chip:disabled { opacity: .45; cursor: default; }
  .custom { display: inline-flex; gap: 4px; align-items: center; }
  .custom input { height: 24px !important; font-size: 12px !important; }
  .link { font-size: 12px; color: var(--ns-accent-ink); }
  .clear { color: var(--ns-text-tertiary); width: 22px; height: 22px; display: grid; place-items: center; border-radius: 6px; }
  .clear:hover { background: var(--ns-raised); color: var(--ns-text); }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; }
  .small { font-size: 12px; }
  .tag-in { border: 0; background: transparent; width: 100px; font-size: 13px; color: var(--ns-text); }
  .row-btns { display: flex; gap: 8px; flex-wrap: wrap; }
  .nsbtn { display: inline-flex; align-items: center; gap: 8px; height: 28px; padding: 0 10px; border-radius: 999px; font: 500 12px/16px var(--ns-font-sans); color: var(--ns-text-tertiary); box-shadow: inset 0 0 0 1px var(--ns-line); }
  .nsbtn:hover { color: var(--ns-text); }
  .nsbtn.on { background: var(--ns-accent-soft); color: var(--ns-accent-ink); box-shadow: none; }
  .nsbtn :global(.star) { color: var(--ns-accent); }
  section { display: flex; flex-direction: column; gap: 8px; }
  .notes { border: 0; resize: none; background: transparent; padding: 0; field-sizing: content; min-height: 60px; font: 400 14px/21px var(--ns-font-sans); color: var(--ns-text-secondary); user-select: text; }
  .notes:focus { color: var(--ns-text); }
  .cl { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; }
  .cl li, .cl .li { display: flex; align-items: center; gap: 10px; min-height: 30px; padding: 0 4px; border-radius: 7px; }
  .cl li:hover .rm { opacity: 1; }
  .cl input { flex: 1; border: 0; background: transparent; font-size: 13px; color: var(--ns-text); padding: 4px 0; }
  .cl li.done input { color: var(--ns-text-tertiary); text-decoration: line-through; }
  .box { width: 16px; height: 16px; border-radius: 5px; border: 1.5px solid var(--ns-line-strong); display: grid; place-items: center; flex: none; }
  .box svg { width: 11px; height: 11px; fill: none; stroke: var(--ns-on-accent); stroke-width: 2; stroke-linecap: round; opacity: 0; }
  .box.on { background: var(--ns-accent); border-color: var(--ns-accent); }
  .box.on svg { opacity: 1; }
  .rm { opacity: 0; color: var(--ns-text-tertiary); }
  .rm.show { opacity: .7; }
  .add { color: var(--ns-text-disabled); }
  .subs { container: list / inline-size; }
  .file { display: flex; align-items: center; gap: 8px; padding: 4px; border-radius: 7px; color: var(--ns-text-tertiary); }
  .fname { flex: 1; min-width: 0; text-align: left; font-size: 13px; color: var(--ns-text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .fname:hover { text-decoration: underline; }
  .addfile { display: flex; align-items: center; gap: 8px; padding: 4px; font-size: 13px; color: var(--ns-text-tertiary); text-align: left; }
  .addfile:hover { color: var(--ns-text); }
  .comment input { width: 100%; height: 32px; border: 0; border-radius: 9px; padding: 0 10px; background: var(--ns-canvas); box-shadow: var(--ns-elev-1); font-size: 13px; color: var(--ns-text); }
  .act { list-style: none; margin: 4px 0 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
  .act li { display: flex; gap: 10px; font-size: 12px; line-height: 17px; }
  .av { width: 20px; height: 20px; border-radius: 50%; flex: none; display: grid; place-items: center; font: 600 9px/1 var(--ns-font-sans); background: var(--ns-raised); color: var(--ns-text-secondary); }
  .av.claude { background: #2a1a12; color: #e8a27c; }
  .txt { color: var(--ns-text-secondary); display: block; user-select: text; }
  .act .meta { color: var(--ns-text-disabled); font-size: 11px; }
  footer { display: flex; align-items: center; gap: 6px; padding: 10px 14px; border-top: 1px solid var(--ns-line-subtle); }
  .dropmask { position: absolute; inset: 8px; border-radius: 14px; display: grid; place-items: center; align-content: center; gap: 8px; background: color-mix(in srgb, var(--ns-accent-soft) 85%, var(--ns-surface)); box-shadow: inset 0 0 0 2px var(--ns-accent); color: var(--ns-accent-ink); font-weight: 600; pointer-events: none; }
</style>
