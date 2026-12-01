import os, sys

def ic(paths, cls=""):
    return f'<svg class="{cls}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{paths}</svg>'
STAR_P = '<path d="M12 1.44Q12.96 11.04 20.16 12Q12.96 12.96 12 20.16Q11.04 12.96 3.84 12Q11.04 11.04 12 1.44Z"/>'
STAR = f'<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">{STAR_P}</svg>'
I = {
 "inbox": '<polyline points="22 12 16 12 14 15 10 15 8 12 2 12"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
 "cal": '<rect width="18" height="18" x="3" y="4" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/>',
 "layers": '<path d="M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83Z"/><path d="m22 17.65-9.17 4.16a2 2 0 0 1-1.66 0L2 17.65"/><path d="m22 12.65-9.17 4.16a2 2 0 0 1-1.66 0L2 12.65"/>',
 "search": '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>',
 "plus": '<path d="M5 12h14M12 5v14"/>',
 "flag": '<path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"/><path d="M4 22v-7"/>',
 "repeat": '<path d="m17 2 4 4-4 4"/><path d="M3 11v-1a4 4 0 0 1 4-4h14"/><path d="m7 22-4-4 4-4"/><path d="M21 13v1a4 4 0 0 1-4 4H3"/>',
 "hash": '<path d="M4 9h16M4 15h16M10 3 8 21M16 3l-2 18"/>',
 "clock": '<circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>',
 "wifioff": '<path d="M12 20h.01M8.5 16.43a5 5 0 0 1 7 0M2 8.82a15 15 0 0 1 4.17-2.65M10.66 5c4.01-.36 8.14.9 11.34 3.76M16.85 11.25a10 10 0 0 1 2.22 1.68M5 13a10 10 0 0 1 5.24-2.76M2 2l20 20"/>',
 "alert": '<circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>',
 "merge": '<circle cx="18" cy="18" r="3"/><circle cx="6" cy="6" r="3"/><path d="M13 6h3a2 2 0 0 1 2 2v7"/><path d="M11 18H8a2 2 0 0 1-2-2V9"/>',
 "sync": '<path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16"/><path d="M16 16h5v5"/>',
 "folder": '<path d="M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"/>',
 "archive": '<rect width="20" height="5" x="2" y="3" rx="1"/><path d="M4 8v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8M10 12h4"/>',
 "book": '<path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20"/><path d="m9 9.5 2 2 4-4"/>',
 "trash": '<path d="M3 6h18M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"/>',
 "mic": '<path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2M12 19v3"/>',
 "up": '<path d="m5 12 7-7 7 7M12 19V5"/>',
 "sun": '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/>',
 "moon": '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>',
 "sofa": '<path d="M20 9V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v3"/><path d="M2 16a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-5a2 2 0 0 0-4 0v1.5a.5.5 0 0 1-.5.5h-11a.5.5 0 0 1-.5-.5V11a2 2 0 0 0-4 0z"/><path d="M4 18v2M20 18v2"/>',
 "arrowr": '<path d="M5 12h14M12 5l7 7-7 7"/>',
 "x": '<path d="M18 6 6 18M6 6l12 12"/>',
 "calcheck": '<rect width="18" height="18" x="3" y="4" rx="2"/><path d="M16 2v4M8 2v4M3 10h18M9 16l2 2 4-4"/>',
 "check": '<path d="M20 6 9 17l-5-5"/>',
}
TICK = '<svg class="ns-check__tick" viewBox="0 0 12 12" aria-hidden="true"><path d="M2.2 6.3 4.9 9 9.8 3.4"/></svg>'
SPARK = ('<svg class="ns-check__spark" viewBox="0 0 44 44" fill="currentColor" aria-hidden="true">'
         + "".join(f'<path transform="translate({x} {y}) scale(.22)" d="M12 1.44Q12.96 11.04 20.16 12Q12.96 12.96 12 20.16Q11.04 12.96 3.84 12Q11.04 11.04 12 1.44Z"/>' for x, y in ((19.4, -1), (39, 19.4), (19.4, 39.5), (-0.5, 19.4)))
         + '<path d="M9 9l3 3M35 9l-3 3M9 35l3-3M35 35l-3-3" stroke="currentColor" stroke-width="1.5" stroke-linecap="round"/></svg>')
def check(p="", label="Complete task", extra=""):
    return f'<button class="ns-check {p}" aria-label="{label}" {extra}><span class="ns-check__ring"><span class="ns-check__fill"></span>{TICK}</span>{SPARK}</button>'
FLAG = lambda p: f'<svg class="ns-flag ns-flag--{p}" viewBox="0 0 24 24" stroke-width="1.75" stroke-linejoin="round" aria-hidden="true">{I["flag"]}</svg>'
HAPTIC_JS = r"""
function haptic(el, name){ var b=document.createElement('span'); b.textContent='haptic · '+name; b.style.cssText='position:fixed;right:12px;top:10px;font:500 11px/16px var(--font-mono);color:var(--accent-ink);background:var(--accent-soft);padding:3px 8px;border-radius:999px;transition:opacity .3s;z-index:9'; document.body.appendChild(b); setTimeout(function(){b.style.opacity=0},900); setTimeout(function(){b.remove()},1300); }
function complete(btn, onDone){ var row=btn.closest('.ns-task')||btn.parentElement; var tgt=btn.closest('.ns-task')?row:btn; var done=!tgt.classList.contains('is-done'); if(!done){ tgt.classList.remove('is-done','is-settled','is-sparking'); btn.classList.remove('is-done','is-settled','is-sparking'); haptic(btn,'ToggleOff'); btn.setAttribute('aria-pressed','false'); return; }
  haptic(btn,'Confirm'); btn.setAttribute('aria-pressed','true'); [tgt,btn].forEach(function(e){e.classList.add('is-done','is-sparking')}); setTimeout(function(){[tgt,btn].forEach(function(e){e.classList.add('is-settled')})},200); setTimeout(function(){[tgt,btn].forEach(function(e){e.classList.remove('is-sparking')})},600); if(onDone) setTimeout(function(){onDone(row)},1200); }
"""
def doc(marker, body, style="", script=""):
    return f"""{marker}
<!doctype html>
<html>
<head><meta charset="utf-8"><title>preview</title>{('<style>' + style + '</style>') if style else ''}</head>
<body>
{body}
{('<script>' + script + '</script>') if script else ''}
</body>
</html>
"""
C = {}

# ---------------------------------------------------------------- Button
C["Button"] = (doc('<!-- @dsCard group="Actions" height=230 subtitle="primary · secondary · ghost · destructive, with every state" -->', f"""
<div class="ns-pad ns-col">
 <div class="ns-row-wrap">
  <button class="ns-btn ns-btn--primary ns-interactive">Plan my day</button>
  <button class="ns-btn ns-btn--secondary ns-interactive">Move all to today</button>
  <button class="ns-btn ns-btn--ghost ns-interactive">Skip</button>
  <button class="ns-btn ns-btn--destructive ns-interactive">Empty Trash</button>
 </div>
 <div class="ns-label">States: default · pressed · focused · disabled · loading</div>
 <div class="ns-row-wrap">
  <button class="ns-btn ns-btn--primary ns-interactive">Save</button>
  <button class="ns-btn ns-btn--primary ns-interactive demo-pressed">Save</button>
  <button class="ns-btn ns-btn--primary ns-interactive demo-focus">Save</button>
  <button class="ns-btn ns-btn--primary ns-interactive" disabled>Save</button>
  <button class="ns-btn ns-btn--primary ns-interactive" aria-busy="true"><svg class="ns-star-spin ns-twinkle" viewBox="0 0 24 24" fill="currentColor">{STAR_P}</svg>Saving</button>
  <button class="ns-btn ns-btn--secondary ns-btn--sm ns-interactive">Compact (Mac)</button>
 </div>
</div>""", ".demo-pressed{transform:scale(.98)}.demo-pressed::after{opacity:var(--state-pressed)!important}.demo-focus{outline:2px solid var(--focus-ring);outline-offset:2px}"),
"""# Button
Buttons trigger an action; Northstar uses at most one primary (gold) button per screen.

**Consumer provides:** a label (verb first: "Plan my day", "Move all to today"), a variant, and an `onClick`. Optional leading icon.

| Variant | Use |
|---|---|
| `primary` | The one action the screen exists for. Gold `accent` fill, `on-accent` label. |
| `secondary` | Other useful actions. `surface` + 1px `line`. |
| `ghost` | Low-emphasis actions inside sheets and banners. |
| `destructive` | Only for actions that cannot be undone (Empty Trash). Uses `danger` text, never a red fill. |

**States:** pressed = 10% layer + scale 0.98 (snappy spring on release) · focused = 2px `focus-ring`, 2px offset · disabled = 38% opacity, no haptic · loading = label stays (no width jump), the star twinkles in place of the icon after 400ms.

**Sizes:** 48dp (Android), 32px `--sm` (Mac compact).

- Do write the result, not the mechanism ("Move all to today", not "Submit").
- Don't add confirmation dialogs behind a button. Make the action undoable instead.

**Compose:** `NsButton(variant, onClick)` built on `Surface` + `NsIndication`. **Svelte:** `<Button variant>` → `.ns-btn.ns-btn--primary`.
""")

# ---------------------------------------------------------------- TaskCheck
C["TaskCheck"] = (doc('<!-- @dsCard group="Tasks" height=200 subtitle="Tap to complete: fill, tick, sparkle, Confirm haptic" -->', f"""
<div class="ns-pad ns-col">
 <div class="ns-row-wrap" style="gap:28px;padding:10px 14px">
  <div class="ns-col" style="align-items:center;gap:14px">{check("ns-check--p1","Complete, priority 1")}<span class="ns-meta">P1</span></div>
  <div class="ns-col" style="align-items:center;gap:14px">{check("ns-check--p2","Complete, priority 2")}<span class="ns-meta">P2</span></div>
  <div class="ns-col" style="align-items:center;gap:14px">{check("","Complete")}<span class="ns-meta">P3 / P4</span></div>
  <div class="ns-col" style="align-items:center;gap:14px">{check("is-done is-settled","Completed")}<span class="ns-meta">Done</span></div>
  <div class="ns-col" style="align-items:center;gap:14px">{check("ns-check--square","Checklist item")}<span class="ns-meta">Checklist</span></div>
 </div>
 <p class="ns-meta" style="margin:0">Tap any circle. The fill pops on the <code>bouncy</code> spring, the tick draws in 150ms, and a four-point sparkle fades over 420ms. Tap again to undo.</p>
</div>""", "", HAPTIC_JS + "document.querySelectorAll('.ns-check').forEach(function(b){b.onclick=function(){complete(b)}});"),
"""# TaskCheck
The task circle completes a task. It is the most-used control in the app and carries the signature completion animation.

**Consumer provides:** `checked`, `priority` (1–4), `kind` (`task` circle | `checklist` square), `onToggle`, and an accessible label that includes the task title ("Complete Pay rent").

**Anatomy:** a 22dp ring (`text-tertiary`; P1 `accent`; P2 `priority-2`) inside a 48dp hit area. When checked, an `accent` fill and an `on-accent` tick.

**Completion sequence:** 0ms Confirm haptic, fill scales 0→1 on `bouncy` and the ring scales to 1.12 → 40ms tick draws (`dur-fast`) → 60ms sparkle, 4 rays (`dur-deliberate`, skipped under reduced motion) → the row handles the strike-through and the 1.2s hold before collapsing (see TaskRow).

- Checklist items (inside Task Detail) use the square variant. They're lighter: no sparkle, and the haptic is `ToggleOn`.
- Never put a priority color fill inside the ring. Priority shows only on the ring edge and the row's flag.

**Compose:** `NsTaskCheck(checked, priority, onCheckedChange)`, `Modifier.toggleable(role = Role.Checkbox)`, `Animatable` with `NsMotion.bouncySpring()`. **Svelte:** `<TaskCheck bind:checked>` → `button[aria-pressed]`.
""")

# ---------------------------------------------------------------- TaskRow
row = lambda cls, title, meta, p="", chk="": f'<div class="ns-task {cls}">{check(p, "Complete " + title)}<div class="ns-task__body"><span class="ns-task__title">{title}</span><span class="ns-task__meta">{meta}</span></div></div>'
C["TaskRow"] = (doc('<!-- @dsCard group="Tasks" height=620 subtitle="Every row state, tap to complete" -->', f"""
<div class="ns-pad ns-col" style="gap:4px;max-width:420px">
 <div class="ns-label" style="padding:4px 16px">North star</div>
 {row("is-northstar","Finish the Q4 review draft",'<span class="ns-due-today">Today</span><span><i class="ns-dot" style="background:var(--project-lilac)"></i>Work</span>', "ns-check--p1")}
 <div class="ns-label" style="padding:12px 16px 4px;color:var(--danger)">From earlier</div>
 {row("","Renew car insurance",'<span class="ns-due-late">Yesterday</span><span>#admin</span>')}
 <div class="ns-label" style="padding:12px 16px 4px">Today</div>
 {row("","Pay rent",'<span>' + FLAG("p1") + '</span><span class="ns-due-today">9:00 AM</span><span>' + ic(I["repeat"]) + ' Monthly</span><span><i class="ns-dot" style="background:var(--project-mint)"></i>Home</span>', "ns-check--p1")}
 {row("is-focused","Call mom · focused",'<span class="ns-due-today">6:30 PM</span>')}
 {row("is-selected","Book dentist · selected (multi-select)",'<span>' + FLAG("p2") + '</span><span>Health</span>', "ns-check--p2")}
 {row("is-dragging","Draft packing list · dragging",'<span>Trip</span>')}
 {row("is-done is-settled","30 min run · completed",'<span>' + ic(I["repeat"]) + ' Weekdays</span>')}
 <div class="ns-task"><div class="ns-skel" style="width:22px;height:22px;border-radius:50%"></div><div class="ns-task__body" style="gap:8px;padding-top:2px"><div class="ns-skel" style="height:12px;width:62%"></div><div class="ns-skel" style="height:10px;width:34%"></div></div></div>
</div>""", "", HAPTIC_JS + """document.querySelectorAll('.ns-check').forEach(function(b){b.onclick=function(){complete(b,function(r){ if(!r.classList.contains('is-done')) return; r.classList.add('is-collapsing'); setTimeout(function(){r.classList.remove('is-collapsing','is-done','is-settled'); b.classList.remove('is-done','is-settled');},1600); })}});"""),
"""# TaskRow
A task in a list: the check, a title that wraps to 2 lines, and one quiet metadata line.

**Consumer provides:** the task (title, dates, project, tags, priority, recurrence), density (`comfortable` 56dp / `compact` 36px), and handlers for complete, open, select, drag and swipe.

**Metadata line**, in this fixed order, showing only what's present: priority flag (P1–P3) · date (gold `accent-ink` if today, `danger` if overdue, `text-secondary` otherwise) · recurrence glyph · deadline flag · project dot + name (hidden inside that project) · tags · checklist progress `2/5` · attachment/notes glyphs.

| State | Treatment |
|---|---|
| default | `canvas` ground, no border; rows are separated by space only |
| pressed | 10% layer, scale 0.98 |
| focused (keyboard/D-pad, or the Mac's selected row) | `surface` ground |
| selected (multi-select) | `accent-soft` ground and a gold check-style selection mark |
| north star | `accent-soft` ground, pinned top, label "North star" |
| dragging | `overlay` + `elev-drag`, scale 1.03 |
| completing | strike-through draws at 120ms; the row holds for 1.2s, then collapses (`dur-base`) |
| overdue | the date turns `danger` and the row sits under "From earlier". The title never turns red |
| skeleton | shown only after 400ms of loading, shimmer off under reduced motion |

**Gestures (Android):** swipe right = complete (gold track), left = schedule, long left = delete (with Undo); long-press 300ms = lift for drag, or enter multi-select if released without moving.

**Compose:** `NsTaskRow` inside `LazyColumn` with `Modifier.animateItem()`, `SwipeToDismissBox` with custom thresholds, `sharedElement(key = "task-$id")` on the title and check. **Svelte:** `<TaskRow>` in `{#each}` with `animate:flip`; `view-transition-name` on the title.
""")

# ---------------------------------------------------------------- Chip
C["Chip"] = (doc('<!-- @dsCard group="Inputs" height=170 subtitle="date · project · tag · priority · filter (tap filters)" -->', f"""
<div class="ns-pad ns-col">
 <div class="ns-row-wrap" style="gap:8px">
  <span class="ns-chip ns-chip--today">{ic(I["cal"])}Today 9:00 AM</span>
  <span class="ns-chip ns-chip--late">{ic(I["alert"])}Yesterday</span>
  <span class="ns-chip">{ic(I["cal"])}Fri 20 Nov</span>
  <span class="ns-chip"><i class="ns-dot" style="background:var(--project-mint);margin:0"></i>Home</span>
  <span class="ns-chip">{ic(I["hash"])}errands</span>
  <span class="ns-chip">{FLAG("p1")}P1</span>
  <span class="ns-chip">{ic(I["repeat"])}Every 1st</span>
 </div>
 <div class="ns-label">Filter chips (toggle)</div>
 <div class="ns-row-wrap" style="gap:8px">
  <button class="ns-chip ns-interactive" aria-pressed="true">Has deadline</button>
  <button class="ns-chip ns-interactive" aria-pressed="false">P1–P2</button>
  <button class="ns-chip ns-interactive" aria-pressed="false">No date</button>
  <button class="ns-chip ns-interactive" aria-pressed="false" disabled>Assigned (n/a)</button>
 </div>
</div>""", "", HAPTIC_JS + "document.querySelectorAll('button.ns-chip').forEach(function(b){b.onclick=function(){var on=b.getAttribute('aria-pressed')!=='true';b.setAttribute('aria-pressed',on);haptic(b,on?'ToggleOn':'ToggleOff')}});"),
"""# Chip
Compact labels for dates, projects, tags, priority and recurrence, plus toggleable filter chips.

**Consumer provides:** a label, an optional leading icon or project dot, and for filters, `pressed` + `onToggle`.

- Height 32dp, with touch padding to 48dp. Pill radius. `surface` + `line` at rest.
- **Date chips** carry meaning in their colour: today = `accent-ink`, overdue = `danger` + alert icon, otherwise `text-secondary`.
- **Filter chips:** pressed = `accent-soft` ground, `accent` edge, `accent-ink` label; they toggle on the `snappy` spring with a `ToggleOn`/`ToggleOff` haptic.
- Never more than one row of chips in a list row. Overflow goes into Task Detail.

**Compose:** `FilterChip`/`AssistChip` restyled through `NsChipDefaults`. **Svelte:** `<Chip>` → `.ns-chip`.
""")

# ---------------------------------------------------------------- QuickAdd
C["QuickAdd"] = (doc('<!-- @dsCard group="Capture" height=300 subtitle="Type, and tokens highlight live; the preview shows what will be saved" -->', f"""
<div class="ns-pad">
 <div class="ns-qa">
  <div class="ns-qa__field"><div class="ns-qa__mirror" id="m" aria-hidden="true"></div><input class="ns-qa__input" id="q" aria-label="New task" placeholder="Add a task… try “tomorrow 6pm #home !p2”" value="Pay rent every 1st at 9am #home !p1 @bills" autocomplete="off" spellcheck="false"></div>
  <div class="ns-qa__preview" id="pv" aria-live="polite"></div>
  <div class="ns-qa__bar">
   <span class="ns-chip">{ic(I["inbox"])}<span id="dest">Inbox</span></span>
   <span class="grow"></span>
   <button class="ns-btn ns-btn--ghost ns-btn--sm ns-interactive" aria-label="Voice">{ic(I["mic"])}</button>
   <button class="ns-btn ns-btn--primary ns-btn--sm ns-interactive" id="save" aria-label="Save task" style="width:40px;padding:0">{ic(I["up"])}</button>
  </div>
 </div>
</div>""", ".ns-qa__bar svg{width:18px;height:18px}", HAPTIC_JS + r"""
var q=document.getElementById('q'),m=document.getElementById('m'),pv=document.getElementById('pv'),dest=document.getElementById('dest');
var PROJECTS={home:'Home',work:'Work',trip:'Trip',health:'Health'};
var R=[
 ['repeat',/\bevery\s+(day|weekday|week|month|year|other\s+\w+|\d+(st|nd|rd|th)|(mon|tues|wednes|thurs|fri|satur|sun)day)(\s+after\s+completion)?\b/i],
 ['deadline',/\bby\s+(today|tomorrow|mon|tue|wed|thu|fri|sat|sun|next\s+week)\w*\b/i],
 ['date',/\b(today|tonight|tomorrow|this\s+weekend|next\s+week|someday|(next\s+)?(mon|tues|wednes|thurs|fri|satur|sun)day|in\s+\d+\s+(days?|weeks?))\b/i],
 ['time',/\b(at\s+)?\d{1,2}(:\d{2})?\s?(am|pm)\b/i],
 ['prio',/(^|\s)!p[1-4]\b/i],['project',/(^|\s)#\w+/],['tag',/(^|\s)@\w+/]];
function esc(s){return s.replace(/[&<>]/g,function(c){return{'&':'&amp;','<':'&lt;','>':'&gt;'}[c]})}
var last='';
function parse(){var s=q.value,spans=[];R.forEach(function(r){var re=new RegExp(r[1].source,'gi'),x;while((x=re.exec(s))){var st=x.index+(x[0].length-x[0].replace(/^\s/,'').length);var en=x.index+x[0].length;if(!spans.some(function(o){return st<o[1]&&en>o[0]}))spans.push([st,en,r[0],s.slice(st,en)]);if(!re.global)break}});
 spans.sort(function(a,b){return a[0]-b[0]});var h='',i=0,out={};
 spans.forEach(function(p){h+=esc(s.slice(i,p[0]))+'<span class="ns-tok ns-tok--'+(p[2]=='time'?'date':p[2])+'">'+esc(p[3])+'</span>';i=p[1];(out[p[2]]=out[p[2]]||[]).push(p[3].trim())});
 h+=esc(s.slice(i));m.innerHTML=h+'&#8203;';
 var title=s;spans.slice().reverse().forEach(function(p){title=title.slice(0,p[0])+title.slice(p[1])});title=title.replace(/\s+/g,' ').trim();
 var chips=[];
 if(out.repeat){var r=out.repeat[0].replace(/^every\s+/i,'');var t=out.time?' at '+out.time[0].replace(/^at\s+/i,'').toUpperCase().replace(/(\d)(AM|PM)/,'$1 $2'):'';chips.push(['repeat','Every '+(/\d/.test(r)?r+' of the month':r)+t])}
 else if(out.date||out.time){chips.push(['date',((out.date||['Today'])[0].replace(/^./,function(c){return c.toUpperCase()}))+(out.time?' · '+out.time[0].replace(/^at\s+/i,'').toUpperCase():'')])}
 if(out.deadline)chips.push(['late','Deadline '+out.deadline[0].replace(/^by\s+/i,'')]);
 if(out.prio)chips.push(['prio',out.prio[0].toUpperCase().replace('!','')]);
 if(out.tag)out.tag.forEach(function(t){chips.push(['tag',t])});
 var p=out.project?out.project[0].slice(1).toLowerCase():null;dest.textContent=p?(PROJECTS[p]||p):'Inbox';
 var key=JSON.stringify(chips)+title; if(key===last)return; last=key;
 pv.innerHTML='<span class="ns-chip" style="color:var(--text);animation:none">'+esc(title||'Untitled')+'</span>'+chips.map(function(c){var cls=c[0]=='date'||c[0]=='repeat'||c[0]=='prio'?' ns-chip--today':c[0]=='late'?' ns-chip--late':'';return '<span class="ns-chip'+cls+'">'+esc(c[1])+'</span>'}).join('');}
q.addEventListener('input',parse);parse();
document.getElementById('save').onclick=function(){haptic(this,'ContextClick');q.value='';parse();q.focus()};
q.addEventListener('keydown',function(e){if(e.key==='Enter'){e.preventDefault();document.getElementById('save').click()}});
"""),
"""# QuickAdd
The capture composer: one text field that understands natural language, highlights what it recognises as you type, and previews the task before you save it.

**Consumer provides:** the projects, areas and tags the parser can match, a default destination (Inbox, or the current list), `onSave(parsedTask)`, and `onDismiss`.

**Grammar** (the parser is shared by both apps, so tokens behave the same everywhere):

| Token | Example | Becomes | Highlight |
|---|---|---|---|
| Date | today, tomorrow, fri, next week, in 3 days, this weekend, someday | start/when date | `accent-ink` on `accent-soft` |
| Time | 9am, at 18:30 | reminder time | same as date |
| Recurrence | every day / weekday / 1st / other fri, *after completion* | repeat rule | `info` on `info-soft` |
| Deadline | by fri | deadline (hard date) | `danger` on `danger-soft` |
| Priority | !p1 … !p4 | priority | `accent-ink` bold |
| Project/area | #home | destination (shown in the bottom bar) | project colour |
| Tag | @bills | tag | `text-secondary` on `surface` |

- **Behaviour:** Enter saves, clears the field and keeps the composer open (capture several in a row). Escape or a swipe down dismisses it; an unsaved draft is kept for 24h.
- Recognised tokens are removed from the title in the preview. Tapping a highlighted token in the field offers "Keep as text" (for titles like "Read *Tomorrow* by Gabrielle Zevin").
- **Haptics:** save = `ContextClick`; an invalid or ambiguous token never buzzes while you type.
- Opens on Android as a bottom sheet with the keyboard up in ≤150ms; on Mac as a centred panel (⌘N) or the menu-bar popover (⌥Space).
""")

# ---------------------------------------------------------------- TextField
C["TextField"] = (doc('<!-- @dsCard group="Inputs" height=330 subtitle="default · focused · error · disabled" -->', """
<div class="ns-pad ns-col" style="max-width:380px">
 <div class="ns-field"><label for="a">Email</label><input class="ns-input" id="a" type="email" placeholder="you@example.com"></div>
 <div class="ns-field"><label for="b">Password · focused</label><input class="ns-input" id="b" type="password" value="northstar" style="box-shadow:inset 0 0 0 1px var(--accent-ink)"></div>
 <div class="ns-field"><label for="c">Project name · error</label><input class="ns-input" id="c" value="Home" aria-invalid="true" aria-describedby="ce"><span class="ns-help ns-help--error" id="ce">You already have a project called Home.</span></div>
 <div class="ns-field"><label for="d">Synced account · disabled</label><input class="ns-input" id="d" value="Signed in" disabled></div>
</div>"""),
"""# TextField
A single-line or multi-line text input on a `surface` well.

**Consumer provides:** a visible label (never placeholder-only), a value, an optional helper or error text, and an input type.

- Rest: `surface` + 1px `line`. Focus: the edge becomes `accent-ink`, the caret is gold. Error: `danger` edge plus a message that says how to fix it. Disabled: 38%.
- Height 48dp; padding 13/16. Notes in Task Detail use the multiline variant with Markdown shortcuts (headings, lists, checkboxes, links), which renders when you leave the field.
- The error haptic (`Reject`) fires on submit, never on each keystroke.

**Compose:** `BasicTextField` + `NsFieldDecoration`. **Svelte:** `<TextField>` → `input.ns-input`.
""")

# ---------------------------------------------------------------- Switch & Segmented
C["Switch"] = (doc('<!-- @dsCard group="Inputs" height=150 subtitle="Tap to toggle (ToggleOn / ToggleOff haptic)" -->', """
<div class="ns-pad ns-col" style="max-width:380px;gap:4px">
 <label style="display:flex;align-items:center;gap:16px;min-height:56px"><span style="flex:1">Roll overdue into Today<br><span class="ns-meta">Keeps unfinished tasks visible without nagging.</span></span><button class="ns-switch" role="switch" aria-checked="true" aria-label="Roll overdue into Today"></button></label>
 <label style="display:flex;align-items:center;gap:16px;min-height:56px"><span style="flex:1">Daily planning reminder</span><button class="ns-switch" role="switch" aria-checked="false" aria-label="Daily planning reminder"></button><button class="ns-switch" role="switch" aria-checked="false" disabled aria-label="Disabled example"></button></label>
</div>""", "", HAPTIC_JS + "document.querySelectorAll('.ns-switch').forEach(function(s){s.onclick=function(e){e.preventDefault();var on=s.getAttribute('aria-checked')!=='true';s.setAttribute('aria-checked',on);haptic(s,on?'ToggleOn':'ToggleOff')}});"),
"""# Switch
An on/off setting that takes effect immediately (no Save button).

**Consumer provides:** a label (and optional description) in the same row, `checked`, and `onCheckedChange`. The whole row is the touch target.

- Off: a 2px `line-strong` outline (3:1) with a `text-secondary` thumb. On: an `accent` track with an `on-accent` thumb that grows from 16 to 24 as it slides (`snappy`).
- Haptic: `ToggleOn` / `ToggleOff`.

**Compose:** M3 `Switch` with `NsSwitchColors`. **Svelte:** `button[role=switch]`.
""")
C["SegmentedControl"] = (doc('<!-- @dsCard group="Navigation" height=120 subtitle="Layout switcher, indicator on snappy spring" -->', """
<div class="ns-pad"><div class="ns-seg" role="tablist" aria-label="Layout" id="s"><span class="ns-seg__ind" id="i"></span><button role="tab" aria-selected="true">List</button><button role="tab" aria-selected="false">Board</button><button role="tab" aria-selected="false">Calendar</button></div></div>""",
"", HAPTIC_JS + "var s=document.getElementById('s'),ind=document.getElementById('i'),bs=s.querySelectorAll('button');function place(b){ind.style.width=b.offsetWidth+'px';ind.style.transform='translateX('+(b.offsetLeft-3)+'px)'}bs.forEach(function(b){b.onclick=function(){bs.forEach(function(x){x.setAttribute('aria-selected',x===b)});place(b);haptic(b,'SegmentTick')}});requestAnimationFrame(function(){place(bs[0])});"),
"""# SegmentedControl
Switches between 2–4 peer views of the same content, such as a project's List · Board · Calendar layouts.

**Consumer provides:** the segment labels, the selected index, and `onSelect`.

- The `overlay` indicator slides on the `snappy` spring; the content below crossfades in 150ms (it never slides, because the layouts are peers).
- Haptic: `SegmentTick`. Each segment is ≥ 48dp wide on Android.
""")

# ---------------------------------------------------------------- Snackbar
C["Snackbar"] = (doc('<!-- @dsCard group="Feedback" height=190 subtitle="Undo instead of confirm. Tap the button to replay" -->', f"""
<div class="ns-pad ns-col" style="max-width:420px">
 <button class="ns-btn ns-btn--secondary ns-btn--sm ns-interactive" id="go" style="align-self:flex-start">Delete “Old wifi password”</button>
 <div id="slot" style="min-height:56px"><div class="ns-snack" role="status"><span>3 tasks moved to Tomorrow</span><svg class="ns-snack__timer" viewBox="0 0 20 20"><circle cx="10" cy="10" r="8"/></svg><button class="ns-btn ns-btn--ghost ns-btn--sm ns-interactive">Undo</button></div></div>
</div>""", "", HAPTIC_JS + """document.getElementById('go').onclick=function(){var s=document.getElementById('slot');s.innerHTML='<div class="ns-snack is-entering" role="status"><span>Moved to Trash</span><svg class="ns-snack__timer" viewBox="0 0 20 20"><circle cx="10" cy="10" r="8" style="transition:stroke-dashoffset 6s linear"/></svg><button class="ns-btn ns-btn--ghost ns-btn--sm ns-interactive">Undo</button></div>';var c=s.querySelector('circle');requestAnimationFrame(function(){requestAnimationFrame(function(){c.style.strokeDashoffset='50.3'})});s.querySelector('button').onclick=function(){haptic(this,'ToggleOff');s.innerHTML='<div class="ns-snack is-entering" role="status"><span>Restored</span></div>'}};"""),
"""# Snackbar
A brief confirmation at the bottom of the screen with an Undo. Northstar uses it instead of confirmation dialogs.

**Consumer provides:** a message in past tense ("Moved to Trash", "3 tasks moved to Tomorrow"), an optional action (almost always Undo), and a duration (6s; 8s for bulk actions).

- `overlay` + `elev-2`, enters on the `gentle` spring from 24dp below. A thin countdown ring shows the time left.
- Only one at a time: a new snackbar replaces the current one. It sits above the nav bar and the FAB and can be swiped away.
- Undo restores the exact previous state, including position and selection. Haptic on Undo: `ToggleOff`.
- TalkBack/VoiceOver announce it politely; it stays until dismissed while a screen reader is on.
""")

# ---------------------------------------------------------------- Banner
C["Banner"] = (doc('<!-- @dsCard group="Feedback" height=430 subtitle="offline · syncing · sync conflict · error" -->', f"""
<div class="ns-pad ns-col" style="max-width:440px">
 <div class="ns-banner ns-banner--info" role="status">{ic(I["wifioff"])}<div><b>You're offline.</b> Changes are saved on this phone and will sync when you're back. Reminders still fire.</div></div>
 <div class="ns-banner ns-banner--info" role="status">{ic(I["sync"], "ns-twinkle")}<div>Syncing 12 changes…</div></div>
 <div class="ns-banner ns-banner--info" role="alert">{ic(I["merge"])}<div><b>“Pay rent” was edited on two devices.</b><div class="ns-meta" style="margin-top:2px">Phone: due Dec 1 · Mac: due Dec 2</div><div class="ns-banner__actions"><button class="ns-btn ns-btn--secondary ns-btn--sm ns-interactive">Keep phone</button><button class="ns-btn ns-btn--secondary ns-btn--sm ns-interactive">Keep Mac</button><button class="ns-btn ns-btn--ghost ns-btn--sm ns-interactive">Compare</button></div></div></div>
 <div class="ns-banner ns-banner--danger" role="alert">{ic(I["alert"])}<div><b>Couldn't upload “lease.pdf”.</b> It's kept on this phone and will retry automatically.<div class="ns-banner__actions"><button class="ns-btn ns-btn--secondary ns-btn--sm ns-interactive">Retry now</button></div></div></div>
</div>"""),
"""# Banner
Inline status at the top of a list for conditions that last longer than a moment: offline, syncing, sync conflict, failed upload.

**Consumer provides:** a tone (`info` | `danger`), an icon, a message (what happened, what the app is doing about it, what you can do), and up to 3 actions.

- Grounds: `info-soft` / `danger-soft`; icons in `info` / `danger`. Text stays `text`, so contrast never depends on the tint.
- **Offline is not an error:** it's info-toned, and it says what still works.
- **Sync conflicts:** Firestore resolves most conflicts by last write wins, field by field. The banner appears only when the *same field* changed on two devices within the same offline window. It shows both values and lets you pick one or compare.
- Banners push content down (they never cover it) and animate height on `gentle`.
""")

# ---------------------------------------------------------------- BottomSheet (snooze)
opt = lambda icon, a, b: f'<button class="ns-interactive" style="display:flex;align-items:center;gap:14px;width:100%;min-height:52px;border:0;background:none;color:var(--text);font:inherit;border-radius:10px;padding:0 8px;text-align:left">{ic(I[icon])}<span style="flex:1">{a}</span><span class="ns-meta tnum">{b}</span></button>'
C["BottomSheet"] = (doc('<!-- @dsCard group="Containers" height=470 subtitle="Snooze sheet: one of Northstar\'s most frequent sheets" -->', f"""
<div style="background:var(--scrim);padding:40px 16px 0;min-height:430px;display:flex;align-items:flex-end;box-sizing:border-box">
 <div class="ns-sheet" style="width:100%;max-width:420px;margin:0 auto">
  <div class="ns-sheet__grab"></div>
  <div style="font:600 17px/24px var(--font-sans);margin-bottom:2px">Snooze “Pay rent”</div>
  <div class="ns-meta" style="margin-bottom:10px">Reminder was 9:00 AM</div>
  {opt("clock","In 1 hour","10:12 AM")}{opt("moon","This evening","6:00 PM")}{opt("sun","Tomorrow morning","Sun 9:00 AM")}{opt("sofa","This weekend","Sat 10:00 AM")}{opt("cal","Pick date & time","")}
 </div>
</div>""", ".ns-sheet button svg{width:20px;height:20px;color:var(--text-secondary)}"),
"""# BottomSheet
A surface that slides up from the bottom of the screen (Android) for focused, short tasks: snooze, date picking, move-to, bulk edit, Quick Add.

**Consumer provides:** a title (what you're acting on, quoted), content, and its detents (`partial` ≈ 50% or `full`).

- `raised` + `elev-3`, `radius-xl` top corners, a 36×4 grab handle in `line-strong`. Scrim = `scrim`.
- Opens and snaps between detents on the `gentle` spring and follows the finger on `drag`; every detent snap gives a `SegmentTick`. Predictive back and a swipe down dismiss it.
- Lists of options show their resolved value on the right ("Sat 10:00 AM"), so you never have to work out what "This weekend" means.
- On Mac, the same content appears as a popover anchored to the control.
""")

# ---------------------------------------------------------------- NavBar
C["NavBar"] = (doc('<!-- @dsCard group="Navigation" height=150 subtitle="Android nav: Inbox · Today · Upcoming · Browse + capture" -->', f"""
<div style="max-width:420px;padding-top:24px"><nav class="ns-nav" aria-label="Main">
 <button class="ns-nav__item" aria-current="false">{ic(I["inbox"])}Inbox</button>
 <button class="ns-nav__item" aria-current="page"><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">{STAR_P}</svg>Today</button>
 <button class="ns-nav__item" aria-current="false">{ic(I["cal"])}Upcoming</button>
 <button class="ns-nav__item" aria-current="false">{ic(I["layers"])}Browse</button>
 <button class="ns-fab" aria-label="Quick add">{ic(I["plus"])}</button>
</nav></div>""", "", HAPTIC_JS + "var it=document.querySelectorAll('.ns-nav__item');it.forEach(function(b){b.onclick=function(){it.forEach(function(x){x.setAttribute('aria-current',x===b?'page':'false')})}});document.querySelector('.ns-fab').onclick=function(){haptic(this,'ContextClick')};"),
"""# NavBar
Android's main navigation: four destinations and the capture button.

**Consumer provides:** the destinations (fixed: Inbox, Today, Upcoming, Browse), the current one, and the capture handler.

- Active: icon in `accent`, label in `text`, with a 1px lift on the `bouncy` spring. No pill indicator, which keeps it calm; the gold icon is enough.
- **Today's icon is the star.** It's the only place the mark appears in navigation.
- The capture button sits *inside* the bar on the right (not floating over content), always in thumb reach, so it never covers the last task in the list.
- No badge counts. Inbox shows a small dot only when there are unprocessed items older than 2 days.
- Height 72dp + gesture inset; tabs crossfade (150ms), they don't slide.
""")

# ---------------------------------------------------------------- Sidebar
si = lambda icon, label, n="", cur=False, dot=None: f'<button class="ns-side__item ns-interactive" {"aria-current=page" if cur else ""}>' + (f'<i class="ns-dot" style="background:var(--{dot});margin:0 4px"></i>' if dot else (f'<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">{STAR_P}</svg>' if icon == "star" else ic(I[icon]))) + f'<span>{label}</span><span class="n">{n}</span></button>'
C["SidebarItem"] = (doc('<!-- @dsCard group="Navigation" height=560 subtitle="Mac sidebar: views, areas, projects, saved filters" -->', f"""
<div style="display:flex;background:var(--canvas)"><nav class="ns-side" aria-label="Sidebar">
 {si("inbox","Inbox","4")}{si("star","Today","6",True)}{si("cal","Upcoming")}{si("layers","Anytime")}{si("archive","Someday")}
 <div class="ns-side__group">Home</div>{si("","Chores","3",dot="project-mint")}{si("","Finances","2",dot="project-sand")}
 <div class="ns-side__group">Work</div>{si("","Q4 Review","8",dot="project-lilac")}{si("","Hiring",dot="project-sky")}
 <div class="ns-side__group">Filters</div>{si("search","P1 this week","5")}{si("hash","errands","")}
 <div style="flex:1;min-height:12px"></div>{si("book","Logbook")}{si("trash","Trash")}
</nav></div>""", ".ns-side{min-height:540px}"),
"""# SidebarItem
A row in the Mac sidebar: a view, area, project, tag or saved filter.

**Consumer provides:** an icon or project dot, a label, an optional count, `current`, and a drop target handler (tasks can be dropped onto any item).

- 28px rows on `raised`. Hover = 5% layer. Current = `surface` + `line` edge + `accent` icon. Counts in `text-tertiary`, tabular.
- Areas are group headers (overline style); projects sit under their area. Logbook and Trash are pinned to the bottom.
- Drag a task over an item → the item highlights in `accent-soft`; drop → it pulses once.
- Shortcuts: ⌘1–⌘5 for the views, ⌘⇧F to focus filters.
""")

# ---------------------------------------------------------------- Command palette
pi = lambda icon, label, keys="", sel=False: f'<li role="option" aria-selected="{str(sel).lower()}">{ic(I[icon]) if icon!="star" else STAR}<span>{label}</span><span class="ns-kbd">' + "".join(f"<span>{k}</span>" for k in keys.split()) + "</span></li>"
C["CommandPalette"] = (doc('<!-- @dsCard group="Navigation" height=380 subtitle="Mac ⌘K: commands, views and tasks in one list" -->', f"""
<div class="ns-pad"><div class="ns-palette" role="dialog" aria-label="Command palette">
 <input aria-label="Search commands and tasks" value="tom" autocomplete="off">
 <ul role="listbox"><div class="ns-palette__group">Actions</div>
 {pi("cal","Schedule selected for <b>Tom</b>orrow","T",True)}{pi("arrowr","Move selected to…","⌘ ⇧ M")}
 <div class="ns-palette__group">Tasks</div>{pi("calcheck","Call <b>Tom</b> about the lease","")}{pi("calcheck","Return <b>Tom</b>'s drill","")}
 <div class="ns-palette__group">Go to</div>{pi("star","Today","⌘ 2")}
 </ul></div></div>""", ".ns-palette li svg{color:var(--text-tertiary)}.ns-palette li[aria-selected=true] svg{color:var(--accent)}.ns-palette b{color:var(--text);font-weight:600}"),
"""# CommandPalette
⌘K on Mac: one fuzzy search over actions, views, projects and tasks, so every feature can be reached from the keyboard.

**Consumer provides:** the command registry (label, shortcut, availability given the current selection), plus task and project search results.

- `overlay` + `elev-3`, 560px wide, centred in the top third. Opens in 150ms (fade + 4px rise on `enter`); Escape closes instantly.
- Groups: Actions (context-aware: they act on the current selection), Tasks, Go to. Matched letters are shown in `text` semibold.
- ↑↓ to move, Enter to run, ⌘Enter to run and keep the palette open. Recently used commands rank first.
""")

# ---------------------------------------------------------------- Empty state
C["EmptyState"] = (doc('<!-- @dsCard group="Feedback" height=300 subtitle="Today, nothing planned" -->', f"""
<div class="ns-empty">
 <svg viewBox="0 0 120 56" aria-hidden="true"><g transform="translate(48 4) scale(1)" fill="var(--accent)">{STAR_P}</g><path d="M4 50 Q60 38 116 50" fill="none" stroke="var(--line-strong)" stroke-width="1.5" stroke-linecap="round"/></svg>
 <h3>Nothing planned for today</h3>
 <p>Enjoy the open sky, or pull something in from Anytime.</p>
 <button class="ns-btn ns-btn--secondary ns-btn--sm ns-interactive">Plan today</button>
</div>"""),
"""# EmptyState
What a view shows when it has no content: a small star over a horizon line, one sentence, and at most one action.

**Consumer provides:** a title, a line of copy written for that view, and an optional action.

| View | Title | Line | Action |
|---|---|---|---|
| Today | Nothing planned for today | Enjoy the open sky, or pull something in from Anytime. | Plan today |
| Today (all done) | All clear for today | 7 done. Tomorrow has 3 waiting. | — |
| Inbox | Inbox zero | Everything has a place. | — |
| Search | No matches for “rent” | Try fewer words, or search the Logbook. | Search Logbook |
| Logbook | Nothing completed yet | Finished tasks collect here. | — |

- No illustrations of people, no confetti, no exclamation marks. The star is the only gold thing on the screen.
""")

# ---------------------------------------------------------------- ProgressRing
C["ProgressRing"] = (doc('<!-- @dsCard group="Feedback" height=150 subtitle="Today header: a gold arc around the star. Tap to advance" -->', f"""
<div class="ns-pad" style="display:flex;align-items:center;gap:14px">
 <button class="ns-ring" id="r" style="border:0;background:none;padding:0;cursor:pointer" aria-label="Today progress, 3 of 7 done"><svg class="track" viewBox="0 0 40 40"><circle class="bg" cx="20" cy="20" r="18"/><circle class="fg" id="fg" cx="20" cy="20" r="18" stroke-dasharray="113.1" stroke-dashoffset="64.6"/></svg><svg class="mark" viewBox="0 0 24 24" fill="currentColor">{STAR_P}</svg></button>
 <div><div style="font:600 34px/40px var(--font-sans);letter-spacing:-.7px">Today</div><div class="ns-meta tnum" id="t">3 of 7 done · Sat 14 Nov</div></div>
</div>""", "", "var d=3,n=7,r=document.getElementById('r');r.onclick=function(){d=d>=n?0:d+1;document.getElementById('fg').style.strokeDashoffset=113.1*(1-d/n);document.getElementById('t').textContent=(d===n?'All clear':d+' of '+n+' done')+' · Sat 14 Nov';r.setAttribute('aria-label','Today progress, '+d+' of '+n+' done')};"),
"""# ProgressRing
A thin gold arc around the Today star that shows how much of today is done.

**Consumer provides:** `done` and `total` for today.

- 2px arc in `accent` on a `line` track; it animates on the `gentle` spring. There's no percentage and no number inside the ring.
- When everything is done, the ring closes and the star glows once (`dur-deliberate`), with a `Confirm` haptic: the day's one celebration.
- Tasks added later grow the total, so the arc can move backwards. That's intentional and never framed as failure.
""")

# ---------------------------------------------------------------- Pages: Type choice, Motion, Brand
C["Typeface"] = (doc('<!-- @dsCard group="Foundations" height=470 page subtitle="Geist + Geist Mono, bundled in both apps" -->', """
<div class="ns-pad" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(260px,1fr));gap:16px">
 <section class="spec"><div class="ns-label">Geist · UI</div>
  <div style="font-weight:600;font-size:72px;line-height:72px;letter-spacing:-2px">Aa</div>
  <div style="display:flex;gap:18px;font-size:17px"><span style="font-weight:400">Regular 400</span><span style="font-weight:500">Medium 500</span><span style="font-weight:600">SemiBold 600</span></div>
  <div style="font-size:15px;line-height:22px">Finish the Q4 review draft and send it before the Thursday sync<br><span style="color:var(--text-secondary);font-size:13px">9:00 AM · Monthly · Home</span></div>
 </section>
 <section class="spec"><div class="ns-label">Geist Mono · tokens &amp; shortcuts</div>
  <div style="font-family:var(--font-mono);font-weight:500;font-size:14px;color:var(--accent-ink)">every 1st at 9am #home !p1</div>
  <div style="font-family:var(--font-mono);font-weight:500;font-size:12px;color:var(--text-secondary)">⌘K &nbsp; ⌘N &nbsp; ⌥Space &nbsp; ⌘⇧M</div>
  <div class="ns-label" style="margin-top:6px">Tabular numerals</div>
  <div style="font-weight:600;font-size:48px;line-height:52px;letter-spacing:-1.2px;font-variant-numeric:tabular-nums">128 <span style="font-size:15px;font-weight:400;letter-spacing:0;color:var(--text-secondary)">done this month</span></div>
  <div class="tnum" style="font-size:15px;color:var(--text-secondary)">09:00 · 11:11 · 18:30</div>
 </section>
</div>""", ".spec{display:flex;flex-direction:column;gap:14px;background:var(--surface);box-shadow:inset 0 0 0 1px var(--line);border-radius:var(--radius-md);padding:20px}"),
None)

curves = [("ease-standard", "var(--dur-slow) var(--ease-standard)"), ("ease-enter", "var(--dur-slow) var(--ease-enter)"), ("ease-exit", "var(--dur-base) var(--ease-exit)"),
          ("spring snappy", "var(--spring-snappy-dur) var(--spring-snappy)"), ("spring bouncy", "var(--spring-bouncy-dur) var(--spring-bouncy)"), ("spring gentle", "var(--spring-gentle-dur) var(--spring-gentle)"), ("spring drag", "var(--spring-drag-dur) var(--spring-drag)")]
C["Motion"] = (doc('<!-- @dsCard group="Foundations" height=420 page subtitle="Every curve, side by side. Tap Play" -->',
 '<div class="ns-pad ns-col"><button class="ns-btn ns-btn--primary ns-btn--sm ns-interactive" id="p" style="align-self:flex-start">Play</button>' +
 "".join(f'<div class="lane"><span class="ns-meta ns-mono">{n}</span><div class="track"><span class="ball" style="transition:transform {t}"></span></div></div>' for n, t in curves) +
 '<p class="ns-meta" style="margin:0">Springs use the same damping and stiffness as Compose\'s <code>spring()</code>; CSS gets a pre-computed <code>linear()</code> curve.</p></div>',
 ".lane{display:grid;grid-template-columns:120px 1fr;align-items:center;gap:12px}.track{height:24px;border-radius:999px;background:var(--surface);position:relative;box-shadow:inset 0 0 0 1px var(--line-subtle)}.ball{position:absolute;left:4px;top:4px;width:16px;height:16px;border-radius:50%;background:var(--accent)}.go .ball{transform:translateX(calc(var(--w) - 24px))}",
 "var p=document.getElementById('p');function w(){document.querySelectorAll('.track').forEach(function(t){t.style.setProperty('--w',t.offsetWidth+'px')})}w();addEventListener('resize',w);p.onclick=function(){w();document.body.classList.toggle('go');p.textContent=document.body.classList.contains('go')?'Play back':'Play'};"),
 None)

C["BrandMark"] = (doc('<!-- @dsCard group="Foundations" height=320 page subtitle="App icon, mark and wordmark lockup" -->', f"""
<div class="ns-pad" style="display:flex;flex-wrap:wrap;gap:32px;align-items:center">
 <svg width="128" height="128" viewBox="0 0 100 100" aria-label="App icon"><rect x="1" y="1" width="98" height="98" rx="23" fill="#000" stroke="var(--line)" stroke-width="1"/><g transform="translate(19.5 15) scale(2.55)" fill="#F2C14E">{STAR_P}</g></svg>
 <svg width="64" height="64" viewBox="0 0 100 100" aria-label="App icon, small"><rect x="1" y="1" width="98" height="98" rx="23" fill="#000" stroke="var(--line)"/><g transform="translate(19.5 15) scale(2.55)" fill="#F2C14E">{STAR_P}</g></svg>
 <svg width="64" height="64" viewBox="0 0 100 100" aria-label="Themed icon"><circle cx="50" cy="50" r="49" fill="#2C3A2A"/><g transform="translate(19.5 15) scale(2.55)" fill="#CFE6C4">{STAR_P}</g></svg>
 <div style="display:flex;align-items:center;gap:12px"><svg width="34" height="34" viewBox="0 0 24 24" fill="var(--accent)">{STAR_P}</svg><span style="font:600 40px/1 Geist,var(--font-sans);letter-spacing:-1.2px;color:var(--text)">northstar</span></div>
 <p class="ns-meta" style="flex-basis:100%;margin:0">Large icon · small icon · Android themed (monochrome) icon, which takes its colours from the wallpaper · wordmark lockup. The north ray is 30% longer than the others: a star and a compass needle at once.</p>
</div>"""), None)

if __name__ == "__main__":
  DS = sys.argv[1] + "/project/components"
  for name, (prev, readme) in C.items():
    os.makedirs(f"{DS}/{name}", exist_ok=True)
    open(f"{DS}/{name}/preview.html", "w").write(prev)
    if readme: open(f"{DS}/{name}/README.md", "w").write(readme)
  print(len(C), "components")
