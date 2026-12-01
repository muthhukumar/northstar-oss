<script lang="ts">
  import { app } from './state.svelte.js'
  import { builderText, toBuilder, type Condition } from './domain/filter.js'
  import { newId } from './domain/model.js'
  import TaskRow from './TaskRow.svelte'
  import Icon from './Icon.svelte'

  let { id, query }: { id: string | null; query: string } = $props()
  const existing = $derived(id ? app.filters.find((f) => f.id === id) ?? null : null)

  let name = $state('')
  let text = $state('')
  let any = $state(false)
  let conds = $state<Condition[]>([])
  let raw = $state(false)

  $effect.pre(() => {
    void id
    name = existing?.name ?? ''
    text = query || existing?.query || ''
    const b = toBuilder(text || 'is:open')
    raw = !b
    any = b?.any ?? false
    conds = b?.conditions.length ? b.conditions : text ? [] : [{ field: 'due', op: '<=', value: '7d', negate: false }]
    if (!text) text = builderText(any, conds)
  })

  const DATE = ['today', 'tomorrow', '7d', '14d', '30d', 'overdue', 'none', 'any']
  const FIELDS: Record<string, { label: string; ops: string[]; values?: () => string[] }> = {
    priority: { label: 'Priority', ops: ['=', '>=', '<='], values: () => ['p1', 'p2', 'p3', 'p4'] },
    due: { label: 'Date', ops: ['=', '>=', '<='], values: () => DATE },
    deadline: { label: 'Deadline', ops: ['=', '>=', '<='], values: () => DATE },
    start: { label: 'Start', ops: ['=', '>=', '<='], values: () => DATE },
    project: { label: 'Project / area', ops: ['='], values: () => [...app.projects.filter((p) => !p.completed).map((p) => p.name), ...app.areas.map((a) => a.name)] },
    tag: { label: 'Tag', ops: ['='], values: () => app.tags.map(([t]) => t) },
    is: { label: 'Is', ops: ['='], values: () => ['open', 'done', 'someday', 'repeating', 'inbox', 'evening'] },
    has: { label: 'Has', ops: ['='], values: () => ['deadline', 'reminder', 'notes', 'time', 'checklist', 'subtasks'] },
    text: { label: 'Text', ops: ['='] },
  }
  const OPS: Record<string, string> = { '=': 'is', '>=': 'at least', '<=': 'at most' }

  function sync() {
    text = builderText(any, conds)
  }
  function setField(c: Condition, f: string) {
    c.field = f
    c.op = '='
    c.value = FIELDS[f].values?.()[0] ?? ''
    sync()
  }
  function fromText() {
    const b = toBuilder(text)
    raw = !b
    if (b) {
      any = b.any
      conds = b.conditions
    }
  }

  const result = $derived.by(() => {
    try {
      return { tasks: app.runQuery(text || 'is:open'), error: null as string | null }
    } catch (e) {
      return { tasks: [], error: e instanceof Error ? e.message : String(e) }
    }
  })

  async function save() {
    if (!name.trim() || result.error) return
    const f = { id: existing?.id ?? newId(), name: name.trim(), query: text.trim(), order: existing?.order ?? Date.now() }
    await app.saveFilter(f)
    app.go({ kind: 'filter', id: f.id })
  }
</script>

<div class="fe">
  <header data-tauri-drag-region>
    <button class="back" onclick={() => app.back()}><Icon name="chl" size={15} />Back</button>
    <h1>{existing ? 'Edit filter' : 'New filter'}</h1>
    <span class="sp" data-tauri-drag-region></span>
    {#if existing}<button class="btn ghost danger" onclick={() => app.deleteFilter(existing)}><Icon name="trash" size={14} />Delete</button>{/if}
    <button class="btn gold" disabled={!name.trim() || !!result.error} onclick={save}>Save filter</button>
  </header>
  <div class="body">
    <div class="form scroll">
      <label class="f">Name<input bind:value={name} placeholder="e.g. Quick wins" /></label>
      <div class="f">
        <span>Match</span>
        <div class="seg"><button class:on={!any} onclick={() => { any = false; sync() }}>All of these</button><button class:on={any} onclick={() => { any = true; sync() }}>Any of these</button></div>
      </div>
      {#if raw}
        <p class="muted">This query is too complex for the builder. Edit it as text below.</p>
      {:else}
        {#each conds as c, i (i)}
          <div class="cond">
            <button class="neg" class:on={c.negate} title="Not" onclick={() => { c.negate = !c.negate; sync() }}>{c.negate ? 'not' : 'is'}</button>
            <select value={c.field} onchange={(e) => setField(c, (e.target as HTMLSelectElement).value)}>
              {#each Object.entries(FIELDS) as [k, f] (k)}<option value={k}>{f.label}</option>{/each}
            </select>
            {#if FIELDS[c.field]?.ops.length > 1}
              <select bind:value={c.op} onchange={sync}>{#each FIELDS[c.field].ops as o (o)}<option value={o}>{OPS[o]}</option>{/each}</select>
            {/if}
            {#if FIELDS[c.field]?.values}
              <select bind:value={c.value} onchange={sync}>{#each FIELDS[c.field].values!() as v (v)}<option value={v}>{v}</option>{/each}</select>
            {:else}
              <input bind:value={c.value} oninput={sync} placeholder="words" />
            {/if}
            <button class="rm" aria-label="Remove" onclick={() => { conds.splice(i, 1); sync() }}><Icon name="x" size={13} /></button>
          </div>
        {/each}
        <button class="btn ghost add" onclick={() => { conds.push({ field: 'priority', op: '<=', value: 'p2', negate: false }); sync() }}><Icon name="plus" size={14} />Add condition</button>
      {/if}
      <label class="f">Query<textarea rows="2" bind:value={text} oninput={fromText} spellcheck="false"></textarea></label>
      {#if result.error}<p class="err">{result.error}</p>{/if}
      <p class="muted">p:p1 · due:&lt;=7d · deadline:overdue · @tag · #project · is:done · has:reminder · no:date · -word · OR · ( )</p>
    </div>
    <div class="res">
      <div class="lbl">{result.error ? 'Fix the query to see matches' : `${result.tasks.length} match${result.tasks.length === 1 ? '' : 'es'}`}</div>
      <div class="scroll list">{#each result.tasks.slice(0, 200) as t (t.id)}<TaskRow task={t} />{/each}</div>
    </div>
  </div>
</div>

<style>
  .fe { height: 100%; display: flex; flex-direction: column; }
  header { display: flex; align-items: center; gap: 12px; padding: 8px 24px; min-height: 56px; }
  .back { display: flex; align-items: center; gap: 4px; font-size: 13px; color: var(--ns-text-tertiary); }
  h1 { margin: 0; font: 600 22px/28px var(--ns-font-sans); }
  .sp { flex: 1; align-self: stretch; }
  .btn:disabled { opacity: .45; }
  .body { flex: 1; min-height: 0; display: grid; grid-template-columns: minmax(380px, 520px) minmax(0, 1fr); gap: 28px; padding: 0 24px 24px; }
  .form { display: flex; flex-direction: column; gap: 12px; padding-right: 6px; }
  .f { display: flex; flex-direction: column; gap: 6px; font-size: 12px; color: var(--ns-text-tertiary); }
  .f input, .f textarea, .cond select, .cond input { height: 34px; border: 0; border-radius: 9px; padding: 0 10px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); color: var(--ns-text); font-size: 13px; }
  .f textarea { height: auto; padding: 8px 10px; font: 13px/19px var(--ns-font-mono); resize: vertical; }
  .seg { display: flex; padding: 3px; border-radius: 10px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); }
  .seg button { flex: 1; height: 28px; border-radius: 7px; font-size: 12px; color: var(--ns-text-tertiary); }
  .seg button.on { background: var(--ns-raised); color: var(--ns-text); }
  .cond { display: flex; gap: 6px; align-items: center; }
  .cond select, .cond input { flex: 1; min-width: 0; }
  .neg { width: 40px; height: 34px; border-radius: 9px; font-size: 12px; color: var(--ns-text-tertiary); box-shadow: inset 0 0 0 1px var(--ns-line); flex: none; }
  .neg.on { color: var(--ns-danger); box-shadow: inset 0 0 0 1px var(--ns-danger); }
  .rm { color: var(--ns-text-tertiary); width: 26px; height: 26px; display: grid; place-items: center; border-radius: 7px; flex: none; }
  .rm:hover { background: var(--ns-surface); }
  .add { align-self: flex-start; }
  .muted { margin: 0; color: var(--ns-text-tertiary); font-size: 12px; line-height: 18px; }
  .err { margin: 0; color: var(--ns-danger); font-size: 12px; }
  .res { display: flex; flex-direction: column; min-height: 0; border-left: 1px solid var(--ns-line-subtle); padding-left: 20px; }
  .list { flex: 1; min-height: 0; container: list / inline-size; }
  @media (max-width: 1000px) { .body { grid-template-columns: 1fr; } .res { border: 0; padding: 0; } }
</style>
