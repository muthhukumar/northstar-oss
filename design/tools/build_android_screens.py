"""Builds design/site/android-screens.html from the design system's own CSS (tokens.css + bundle.css),
so every screen uses exactly the published tokens and components."""
import os, re, sys, random
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
TOK = open(f"{ROOT}/system/tokens.css").read()
BUN = open(f"{ROOT}/system/components/bundle.css").read()
BUN = re.sub(r'@import url\([^)]*\);', '', BUN)
from build_components import I, ic, STAR_P, check, FLAG, HAPTIC_JS  # noqa (reuse the exact component markup)
I.update({
 "more": '<circle cx="12" cy="12" r="1"/><circle cx="12" cy="5" r="1"/><circle cx="12" cy="19" r="1"/>',
 "back": '<path d="m12 19-7-7 7-7M19 12H5"/>', "chev": '<path d="m9 18 6-6-6-6"/>', "chevd": '<path d="m6 9 6 6 6-6"/>',
 "sliders": '<path d="M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6"/>',
 "clip": '<path d="m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48"/>',
 "file": '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4M10 9H8M16 13H8M16 17H8"/>',
 "image": '<rect width="18" height="18" x="3" y="3" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.09-3.09a2 2 0 0 0-2.82 0L6 21"/>',
 "bell": '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/>',
 "mail": '<rect width="20" height="16" x="2" y="4" rx="2"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/>',
 "eye": '<path d="M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/>',
 "grip": '<circle cx="9" cy="5" r="1"/><circle cx="9" cy="12" r="1"/><circle cx="9" cy="19" r="1"/><circle cx="15" cy="5" r="1"/><circle cx="15" cy="12" r="1"/><circle cx="15" cy="19" r="1"/>',
 "undo": '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/>',
 "cloudoff": '<path d="m2 2 20 20M5.78 5.78A7 7 0 0 0 9 19h8.5a4.5 4.5 0 0 0 1.31-.2M21.53 16.5A4.5 4.5 0 0 0 17.5 10h-1.79A7 7 0 0 0 10.2 5.06"/>',
 "download": '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3"/>',
 "upload": '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M17 8l-5-5-5 5M12 3v12"/>',
 "user": '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
 "contrast": '<circle cx="12" cy="12" r="10"/><path d="M12 2a10 10 0 0 1 0 20Z" fill="currentColor"/>',
 "sunrise": '<path d="M12 2v6M4.93 10.93l1.41 1.41M2 18h2M20 18h2M19.07 10.93l-1.41 1.41M22 22H2M8 5l4-3 4 3M16 18a4 4 0 0 0-8 0"/>',
 "kanban": '<path d="M6 5v11M12 5v6M18 5v14"/>', "list": '<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>',
 "chart": '<path d="M3 3v18h18M18 17V9M13 17V5M8 17v-3"/>',
 "tag": '<path d="M12.59 2.59A2 2 0 0 0 11.17 2H4a2 2 0 0 0-2 2v7.17a2 2 0 0 0 .59 1.41l8.7 8.7a2.43 2.43 0 0 0 3.42 0l6.58-6.58a2.43 2.43 0 0 0 0-3.42z"/><circle cx="7.5" cy="7.5" r="1"/>',
 "filter": '<path d="M22 3H2l8 9.46V19l4 2v-8.54z"/>',
 "phone": '<rect width="14" height="20" x="5" y="2" rx="2"/><path d="M12 18h.01"/>',
 "laptop": '<path d="M20 16V7a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v9m16 0H4m16 0 1.28 2.55a1 1 0 0 1-.9 1.45H3.62a1 1 0 0 1-.9-1.45L4 16"/>',
 "skip": '<path d="m5 4 10 8-10 8zM19 5v14"/>', "lock": '<rect width="18" height="11" x="3" y="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
 "edit": '<path d="M12 20h9M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z"/>',
})
STARSVG = lambda cls="", st="": f'<svg class="{cls}" style="{st}" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">{STAR_P}</svg>'

# ------------------------------------------------------------------ building blocks
def pin(n): return f'<b class="pin" aria-hidden="true">{n}</b>'
def hap(name): return f'<span class="hap" aria-hidden="true">⟡ {name}</span>'
def topbar(title, sub="", left=None, right=("search", "more"), large=True, ring=None, p=""):
    l = f'<button class="ib" aria-label="Back">{ic(I[left])}</button>' if left else ""
    r = "".join(f'<button class="ib" aria-label="{x}">{ic(I[x])}</button>' for x in right)
    head = f'<div class="ring-s">{ring}</div>' if ring else ""
    if large:
        return f'<div class="tb rel">{l}<span class="grow"></span>{r}{p}</div><div class="hd rel">{head}<div><h2>{title}</h2>{f"<div class=sub>{sub}</div>" if sub else ""}</div></div>'
    return f'<div class="tb rel">{l}<span class="tbt">{title}</span><span class="grow"></span>{r}{p}</div>'
def ring(done, total):
    off = 113.1 * (1 - done / total)
    return f'<div class="ns-ring"><svg class="track" viewBox="0 0 40 40"><circle class="bg" cx="20" cy="20" r="18"/><circle class="fg" cx="20" cy="20" r="18" stroke-dasharray="113.1" stroke-dashoffset="{off:.1f}"/></svg>{STARSVG("mark")}</div>'
def task(title, meta="", p="", cls="", extra="", chk=True):
    c = check(p, "Complete " + re.sub("<[^>]+>", "", title)) if chk else ""
    return f'<div class="ns-task rel {cls}">{c}<div class="ns-task__body"><span class="ns-task__title">{title}</span>{f"<span class=ns-task__meta>{meta}</span>" if meta else ""}</div>{extra}</div>'
def grp(label, cls="", action="", p=""): return f'<div class="grp rel {cls}"><span>{label}</span>{f"<button class=link>{action}</button>" if action else ""}{p}</div>'
def dot(c): return f'<i class="ns-dot" style="background:var(--project-{c})"></i>'
def due(t, k=""): return f'<span class="{ {"t":"ns-due-today","l":"ns-due-late"}.get(k,"") }">{t}</span>'
def rep(t): return f'<span>{ic(I["repeat"])} {t}</span>'
def nav(active):
    items = [("inbox", "Inbox"), ("star", "Today"), ("cal", "Upcoming"), ("layers", "Browse")]
    out = ""
    for k, lab in items:
        icon = f'<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">{STAR_P}</svg>' if k == "star" else ic(I[k])
        out += f'<button class="ns-nav__item" aria-current="{"page" if lab.lower()==active else "false"}">{icon}{lab}</button>'
    return f'<nav class="ns-nav" aria-label="Main">{out}<button class="ns-fab" aria-label="Quick add">{ic(I["plus"])}</button></nav>'
def kb():
    rows = ["qwertyuiop", "asdfghjkl", "zxcvbnm"]
    r = "".join('<div class="kr">' + "".join(f"<span>{c}</span>" for c in row) + "</div>" for row in rows)
    return f'<div class="kb" aria-hidden="true">{r}<div class="kr"><span class="w">?123</span><span class="sp">space</span><span class="w">↵</span></div></div>'
def sheet(body, under="", p=""):
    return f'<div class="under">{under}</div><div class="scrim"></div><div class="ns-sheet sh rel"><div class="ns-sheet__grab"></div>{body}{p}</div>'
def btn(t, v="primary", extra="", cls=""): return f'<button class="ns-btn ns-btn--{v} ns-interactive {cls}" {extra}>{t}</button>'
def field(lab, val="", ph="", typ="text", err="", fid=""):
    e = f'<span class="ns-help ns-help--error">{err}</span>' if err else ""
    return f'<div class="ns-field"><label for="{fid}">{lab}</label><input class="ns-input" id="{fid}" type="{typ}" value="{val}" placeholder="{ph}" {"aria-invalid=true" if err else ""}>{e}</div>'
def opt(icon, a, b="", cls=""):
    i = ic(I[icon]) if icon in I else STARSVG()
    return f'<div class="opt {cls}">{i}<span class="grow">{a}</span><span class="ns-meta tnum">{b}</span></div>'
def row(icon, label, val="", chev=True, cls=""):
    i = (ic(I[icon]) if icon in I else STARSVG()) if icon else ""
    return f'<div class="srow {cls}">{i}<span class="grow">{label}</span><span class="ns-meta">{val}</span>{ic(I["chev"]) if chev else ""}</div>'
def chip(t, cls="", icon=None, pressed=None):
    i = ic(I[icon]) if icon else ""
    pr = f'aria-pressed="{str(pressed).lower()}"' if pressed is not None else ""
    return f'<span class="ns-chip {cls}" {pr}>{i}{t}</span>'
def sw(on): return f'<span class="ns-switch" role="switch" aria-checked="{str(on).lower()}"></span>'
def seg(items, sel=0):
    w = 100 / len(items)
    b = "".join(f'<button role="tab" aria-selected="{str(i==sel).lower()}">{t}</button>' for i, t in enumerate(items))
    return f'<div class="ns-seg segf" role="tablist"><span class="ns-seg__ind" style="width:calc({w}% - 2px);transform:translateX(calc({sel} * 100%))"></span>{b}</div>'

SCREENS = []  # (group, id, title, html, nav, notes, kind)
def S(group, sid, title, body, notes, navsel=None, kind="app"):
    SCREENS.append((group, sid, title, body, navsel, notes, kind))

# ================================================================== A · Onboarding & account
S("Onboarding & account", "A1", "Welcome", f"""
<div class="center col" style="flex:1;justify-content:center;gap:18px;padding:0 32px">
 <div class="rel">{STARSVG("", "width:84px;height:84px;color:var(--accent)")}{pin(1)}</div>
 <div style="font:600 40px/1 var(--font-sans);letter-spacing:-1.2px">northstar</div>
 <div class="ns-meta" style="font-size:17px;line-height:24px">Know what's next.</div>
</div>
<div class="col" style="gap:10px;padding:0 24px 28px">
 <div class="rel">{btn("Create account", "primary", cls="full")}{pin(2)}</div>
 {btn("I already have an account", "secondary", cls="full")}
 <p class="ns-meta center" style="font-size:12px;margin:6px 0 0">Your tasks sync between this phone and your Mac.</p>
</div>""", [
 "The star rises 24dp and fades in on the <code>gentle</code> spring, then the wordmark and tagline fade in 80ms later. There's one moment of motion and no carousel: the app has one user, who already knows what it does.",
 "Only two choices. Email + password via Firebase Auth. On a new phone, Credential Manager offers your saved password straight away, so returning is one tap."])
S("Onboarding & account", "A2", "Sign in", f"""
{topbar("Sign in", left="back", right=(), large=False)}
<div class="col pad" style="gap:14px">
 {field("Email", "you@example.com", fid="a2e", typ="email")}
 <div class="rel">{field("Password", "northstar1", fid="a2p", typ="password", err="That password doesn't match. Try again or reset it.")}{pin(1)}</div>
 <button class="link" style="align-self:flex-start">Forgot password?</button>
 <div class="rel">{btn("Sign in", cls="full")}{pin(2)}</div>
</div>
<span class="grow"></span>{kb()}""", [
 f"The error appears under the field that caused it and says how to fix it. It fires a {hap('Reject')} haptic on submit, never while typing. The field keeps its value.",
 "While signing in, the button keeps its label and width and shows the star twinkle after 400ms. The keyboard's Go key submits."])
S("Onboarding & account", "A3", "Create account", f"""
{topbar("Create account", left="back", right=(), large=False)}
<div class="col pad" style="gap:14px">
 {field("Email", "you@example.com", fid="a3e", typ="email")}
 <div class="rel">{field("Password", "northstar1", fid="a3p", typ="password")}{pin(1)}</div>
 <div class="col" style="gap:6px;margin-top:-4px">
  <span class="req ok">{ic(I["check"])}At least 8 characters</span><span class="req ok">{ic(I["check"])}Not a common password</span>
 </div>
 {btn("Create account", cls="full")}
 <p class="ns-meta" style="font-size:12px;margin:0">We'll send a link to confirm your email. You can start using Northstar right away.</p>
</div><span class="grow"></span>{kb()}""", [
 "Requirements check off live (<code>accent-ink</code> tick plus text). There's no strength meter. A show-password eye sits in the field's trailing slot.",
 "Email verification doesn't block you. You go straight to setup, and a quiet banner in Settings reminds you until the email is verified."])
S("Onboarding & account", "A4", "Verify email / reset password", f"""
{topbar("", left="back", right=(), large=False)}
<div class="ns-empty" style="padding-top:56px">
 <svg viewBox="0 0 120 56" aria-hidden="true"><g transform="translate(48 4)" fill="var(--accent)">{STAR_P}</g><path d="M4 50 Q60 38 116 50" fill="none" stroke="var(--line-strong)" stroke-width="1.5" stroke-linecap="round"/></svg>
 <h3>Check your inbox</h3>
 <p>We sent a link to <b style="color:var(--text)">you@example.com</b>. Open it on this phone and you'll come straight back here.</p>
</div>
<div class="col pad" style="gap:10px">
 <div class="rel">{btn("Open email app", cls="full")}{pin(1)}</div>
 {btn('Resend in <span class="tnum">0:42</span>', "ghost", "disabled", cls="full")}
 <button class="link center">Use a different email</button>
</div>""", [
 "The same screen serves <b>verify email</b> and <b>reset password</b> (only the title and line change). The link is an Android App Link, so tapping it returns to the app, already signed in, or to a \"New password\" field.",
 "Resend is rate-limited with a visible countdown rather than an error after the fact."])
S("Onboarding & account", "A5", "Setup", f"""
{topbar("", left="back", right=(), large=False)}
<div class="col pad" style="gap:22px">
 <div class="dots"><i class="on"></i><i class="on"></i><i></i></div>
 <div><h3 class="h">When do you plan your day?</h3><p class="ns-meta" style="margin:4px 0 0">One gentle nudge at this time. You can turn it off.</p></div>
 <div class="ns-row-wrap rel" style="gap:8px">{chip("7:00", pressed=False)}{chip("8:00", pressed=True)}{chip("9:00", pressed=False)}{chip("Off", pressed=False)}{pin(1)}</div>
 <div><h3 class="h">Your areas</h3><p class="ns-meta" style="margin:4px 0 0">The big parts of your life. Projects live inside them.</p></div>
 <div class="ns-row-wrap" style="gap:8px">{chip("Home", pressed=True)}{chip("Work", pressed=True)}{chip("Health", pressed=True)}{chip("Learning", pressed=False)}{chip("Family", pressed=False)}{chip("+ Add", "")}</div>
 <div class="card rel">{ic(I["bell"])}<div><b>Reminders on time, even offline</b><p class="ns-meta" style="margin:2px 0 8px">Northstar schedules reminders on this phone. Android needs your OK to ring at an exact minute.</p>{btn("Allow exact reminders", "secondary", cls="sm")}</div>{pin(2)}</div>
</div><span class="grow"></span><div class="pad">{btn("Continue", cls="full")}</div>""", [
 "Planning time defaults to 8:00. Chips toggle on the snappy spring with a ToggleOn haptic.",
 "We ask for SCHEDULE_EXACT_ALARM (and the notification permission on Android 13+) <b>in context, with a reason</b>, never cold at launch. If you decline, reminders fall back to WorkManager (within about 10 minutes), and Settings explains the difference."])

# ================================================================== B · Views
today_body = f"""
{topbar("Today", "Sat 14 Nov · 3 of 8 done", ring=ring(3, 8), p=pin(1))}
<div class="list">
 {grp("North star")}
 {task("Finish the Q4 review draft", due("Today", "t") + "<span>" + dot("lilac") + "Q4 Review</span><span>2/5</span>", "ns-check--p1", "is-northstar", pin(2))}
 {grp("3 from earlier", "late", "Move all to today", pin(3))}
 {task("Renew car insurance", due("Thu", "l") + "<span>#admin</span>")}
 {task("Reply to Arjun about the flat", due("Yesterday", "l"))}
 {grp("Today")}
 {task("Pay rent", "<span>" + FLAG("p1") + "</span>" + due("9:00 AM", "t") + rep("Monthly") + "<span>" + dot("mint") + "Home</span>", "ns-check--p1")}
 {task("Book dentist", "<span>" + FLAG("p2") + "</span><span>Health</span>", "ns-check--p2")}
 {task("30 min run", rep("Weekdays"), cls="is-done is-settled")}
 {grp("This evening", p=pin(4))}
 {task("Call mom", due("6:30 PM", "t"))}
 {grp("Coming up", p=pin(5))}
 {task("Submit expense report", '<span class="dl">' + ic(I["flag"]) + ' Deadline Mon · in 2 days</span>')}
</div>"""
S("Views", "B1", "Today", today_body, [
 "The header's progress ring is a 2px gold arc around the star. There's no percentage. Tap it to see what you've done today (a Logbook filter).",
 "<b>North star</b>: one optional pinned task per day (long-press → Make north star). It sits on <code>accent-soft</code>. It's the only gold ground on the screen.",
 "<b>From earlier</b> replaces \"Overdue\". The red is only in the dates, never on titles. <i>Move all to today</i> is one tap with Undo; tapping the header opens the review flow (E4).",
 "\"This evening\" is a split of Today (set in Quick Add with <code>tonight</code>), so the morning list stays short.",
 "<b>Coming up</b>: deadlines within 2 days appear here even if the task isn't due today, so a deadline is never a surprise."], "today")
S("Views", "B2", "Today: all done", f"""
{topbar("Today", "Sat 14 Nov · 8 of 8 done", ring=ring(8, 8))}
<div class="ns-empty rel" style="flex:1;justify-content:center;padding-bottom:80px">
 <svg viewBox="0 0 120 56" aria-hidden="true" class="glow"><g transform="translate(48 4)" fill="var(--accent)">{STAR_P}</g><path d="M4 50 Q60 38 116 50" fill="none" stroke="var(--line-strong)" stroke-width="1.5" stroke-linecap="round"/></svg>
 <h3>All clear for today</h3><p>8 done. Tomorrow has 3 waiting.</p>
 <div class="ns-row-wrap" style="justify-content:center">{btn("See tomorrow", "secondary", cls="sm")}{btn("Logbook", "ghost", cls="sm")}</div>{pin(1)}
</div>""", [
 f"Reached by completing the last task: the ring closes and the star glows once (420ms) with a {hap('Confirm')} haptic. No confetti and no \"Amazing!\". Rest is allowed; nothing pushes you to pull more work in."], "today")
S("Views", "B3", "Inbox", f"""
{topbar("Inbox", "6 to process", p=pin(1))}
<div class="list">
 {task("Look into standing desks", '<span class="age">3 days</span>')}
 {task("Book train to Mysore", '<span class="age">Yesterday</span><span>' + ic(I["clip"]) + '</span>')}
 {task("Idea: Sunday batch cooking menu", '<span class="age">Yesterday</span>')}
 {task("Ask Priya for the design review notes", '<span class="age">Today</span>')}
 {task("Return library books", '<span class="age">Today</span>')}
 {task("https://example.com/article-on-sleep", '<span class="age">Today · shared from Chrome</span>', extra=pin(2))}
</div>
<div class="pad rel">{btn("Process one by one", "secondary", cls="full")}{pin(3)}</div>""", [
 "No count badge in the nav. Inbox gets a small dot only when something has waited more than 2 days. The subtitle gives the number here, where it's useful.",
 "Shared links are captured with the page title fetched in the background; the URL is kept in the notes.",
 "\"Process one by one\" opens the same card flow as the overdue review (E4), with actions Today · Schedule · Move · Someday · Delete."], "inbox")
S("Views", "B4", "Upcoming (list)", f"""
{topbar("Upcoming", right=("search", "more"))}
<div class="pad" style="padding-top:0">{seg(["List", "Calendar"], 0)}</div>
<div class="week rel">{''.join(f'<div class="d {"today" if n==14 else ""}"><span>{w}</span><b class="tnum">{n}</b><i style="opacity:{o}"></i></div>' for w, n, o in [("S",14,1),("S",15,.6),("M",16,1),("T",17,.4),("W",18,0),("T",19,.6),("F",20,1)])}{pin(1)}</div>
<div class="list">
 {grp("Tomorrow · Sun 15")}
 {task("Water the plants", rep("Every 3 days after done"))}
 {task("Plan the week", rep("Sundays"), cls="ghostocc", extra=pin(2))}
 {grp("Mon 16")}
 {task("Submit expense report", '<span class="dl">' + ic(I["flag"]) + ' Deadline</span><span>' + dot("lilac") + 'Work</span>')}
 {task("Dentist 10:30", due("10:30 AM"), "ns-check--p2")}
 {grp("Tue 17")}
 {task("Q4 review sync", due("3:00 PM") + "<span>" + dot("lilac") + "Q4 Review</span>")}
 {grp("Later in November")}
 {task("Renew passport photo", "<span>Starts Sat 21</span>", extra=pin(3))}
</div>""", [
 "The 7-day strip shows load as a dot whose strength is the number of tasks. Tap a day to jump; drag a task onto a day to reschedule it (SegmentTick haptic per day while dragging).",
 "Future occurrences of recurring tasks are shown dimmed (60%) so you can see what's coming without them looking actionable. Completing one early asks nothing: it counts for that occurrence.",
 "Tasks with a future <b>start</b> date appear on their start day with the label \"Starts\"."], "upcoming")
cal_days = []
loads = {2:1,4:2,7:1,9:3,11:1,12:2,14:3,15:1,16:2,17:1,19:1,20:2,23:1,24:2,27:1,30:2}
for d in range(1, 31):
    cls = "today" if d == 14 else ("sel" if d == 17 else ("past" if d < 14 else ""))
    dots = "".join("<i></i>" for _ in range(loads.get(d, 0)))
    cal_days.append(f'<div class="c {cls}"><span class="tnum">{d}</span><span class="cd">{dots}</span></div>')
S("Views", "B5", "Upcoming (calendar)", f"""
{topbar("November", right=("search", "more"))}
<div class="pad" style="padding-top:0">{seg(["List", "Calendar"], 1)}</div>
<div class="cal rel">{''.join(f'<span class="wd">{w}</span>' for w in "SMTWTFS")}{''.join(cal_days)}{pin(1)}</div>
<div class="list" style="border-top:1px solid var(--line-subtle);margin-top:6px">
 {grp("Tue 17 November")}
 {task("Q4 review sync", due("3:00 PM") + "<span>" + dot("lilac") + "Q4 Review</span>")}
 {task("Pick up dry cleaning", "<span>#errands</span>", cls="rel", extra=pin(2))}
</div>""", [
 "Month grid: today is a gold ring on <code>accent-soft</code>; the selected day is <code>surface</code>. Dots (max 3) show load and stay neutral. Swipe horizontally for the next month; the selected day's tasks list below.",
 f"Long-press a task in the agenda and drag it up onto a day: the grid cells become drop targets, with a {hap('SegmentTick')} haptic per cell and {hap('GestureEnd')} on drop."], "upcoming")
S("Views", "B6", "Anytime", f"""
{topbar("Anytime", "Ready whenever you are", left="back")}
<div class="list">
 {grp(dot("mint") + "Home · Chores")}
 {task("Descale the kettle")}{task("Fix the wobbly chair", "<span>@weekend</span>")}
 {grp(dot("sand") + "Home · Finances")}
 {task("Compare broadband plans", "<span>2/4</span>")}
 {grp(dot("lilac") + "Work · Q4 Review", p=pin(1))}
 {task("Collect team feedback", "", "ns-check--p2")}{task("Draft goals for Q1")}
 {grp("No project")}
 {task("Learn three chords on the ukulele")}
</div>""", [
 "Grouped by area → project, in your manual order. This is where you pull from when Today is light. Long-press → \"Do today\" sets the due date to today."], "browse")
S("Views", "B7", "Someday", f"""
{topbar("Someday", "Parked. Nothing here will remind you.", left="back", p=pin(1))}
<div class="list">
 {task("Learn to make sourdough")}{task("Trip to Meghalaya")}{task("Build a reading nook")}{task("Read the Three-Body trilogy")}{task("Try climbing gym", "<span>@weekend</span>")}
</div>""", [
 "Someday is guilt-free storage: no dates, no reminders, hidden from Anytime and search defaults. The weekly review asks once a week whether anything should come back."], "browse")
S("Views", "B8", "Logbook", f"""
{topbar("Logbook", "47 this month", left="back")}
<div class="list">
 {grp("Today · 3")}
 {task("30 min run", '<span class="tnum">7:12 AM</span>' + rep("Weekdays"), cls="is-done is-settled")}
 {task("Send invoice to Studio North", '<span class="tnum">9:40 AM</span>', cls="is-done is-settled")}
 {task("Water the plants", '<span class="tnum">10:05 AM</span>', cls="is-done is-settled")}
 {grp("Yesterday · 6")}
 {task("Pay electricity bill", '<span class="tnum">8:30 PM</span>', cls="is-done is-settled")}
 {task("Plan the week", '<span class="skipped">' + ic(I["skip"]) + ' Skipped</span>', chk=False, cls="rel", extra=pin(1))}
</div>""", [
 "Completed tasks are grouped by day, with the time each was completed. Skipped recurring occurrences show as <i>Skipped</i> (no tick), so the record stays honest without counting as failures. Tap a circle to restore a task."], "browse")
S("Views", "B9", "Trash", f"""
{topbar("Trash", left="back", right=("more",), p=pin(2))}
<div class="pad" style="padding-top:0"><div class="ns-banner ns-banner--info">{ic(I["trash"])}<div>Tasks here are deleted for good after 30 days.</div></div></div>
<div class="list">
 {task("Old wifi password", '<span>Deleted 2 days ago</span>', chk=False, extra='<button class="ib rel" aria-label="Restore">' + ic(I["undo"]) + pin(1) + '</button>')}
 {task("Duplicate: Pay rent", '<span>Deleted 9 days ago</span>', chk=False, extra='<button class="ib" aria-label="Restore">' + ic(I["undo"]) + '</button>')}
 {task("Gym membership form", '<span>Deleted 26 days ago · 4 days left</span>', chk=False, extra='<button class="ib" aria-label="Restore">' + ic(I["undo"]) + '</button>')}
</div>""", [
 "Restore returns the task to where it was, with its dates and subtasks.",
 "<b>Empty Trash</b> lives in the ⋮ menu. It's one of the three actions that can't be undone, so it's the only place a confirmation dialog appears (\"Delete 3 tasks permanently?\"), with a <code>danger</code> text button."], "browse")
S("Views", "B10", "Browse", f"""
{topbar("Browse", right=("sliders",), p=pin(3))}
<div class="pad" style="padding-top:0"><div class="search">{ic(I["search"])}<span>Search tasks, notes, projects</span></div></div>
<div class="list sl">
 {row("layers", "Anytime", "12")}{row("archive", "Someday", "9")}{row("book", "Logbook", "")}{row("trash", "Trash", "3")}
 {grp("Areas", action="Edit", p=pin(1))}
 {row("", dot("mint") + "Home", "3 projects", cls="area")}{row("", dot("lilac") + "Work", "2 projects", cls="area")}{row("", dot("rose") + "Health", "8 tasks", cls="area")}
 {grp("Saved filters", p=pin(2))}
 {row("filter", "P1 this week", "5")}{row("filter", "Quick wins (< 15 min)", "7")}
 {grp("Tags")}
 <div class="ns-row-wrap" style="gap:8px;padding:4px 16px 12px">{chip("@errands")}{chip("@calls")}{chip("@deep-work")}{chip("@weekend")}</div>
 {row("chart", "Insights", "")}
</div>""", [
 "Areas expand in place to show their projects (chevron rotates on snappy). Long-press to reorder; drag a task from another tab onto an area to move it.",
 "Saved filters show their live count. Tap one to open its results (C4), long-press to edit it in the builder (F2).",
 "Settings sits behind the sliders icon. It's rarely used, so it doesn't get a tab."], "browse")

# ================================================================== C · Projects
def ring_small(d, t):
    off = 62.8 * (1 - d / t)
    return f'<svg class="rs" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10" fill="none" stroke="var(--line)" stroke-width="2"/><circle cx="12" cy="12" r="10" fill="none" stroke="var(--accent)" stroke-width="2" stroke-linecap="round" stroke-dasharray="62.8" stroke-dashoffset="{off:.1f}" transform="rotate(-90 12 12)"/></svg>'
S("Projects & structure", "C1", "Area", f"""
{topbar(dot("mint") + "Home", "3 projects · 6 loose tasks", left="back")}
<div class="list" style="gap:8px">
 <div class="pcard rel"><div class="pc-h">{ring_small(5,12)}<div><b>Move flat</b><div class="ns-meta">5 of 12 · Deadline Dec 15</div></div></div><div class="ns-meta pc-n">Next: Book packers</div>{pin(1)}</div>
 <div class="pcard"><div class="pc-h">{ring_small(3,5)}<div><b>Chores</b><div class="ns-meta">Ongoing</div></div></div><div class="ns-meta pc-n">Next: Descale the kettle</div></div>
 <div class="pcard"><div class="pc-h">{ring_small(1,4)}<div><b>Finances</b><div class="ns-meta">1 of 4</div></div></div><div class="ns-meta pc-n">Next: Compare broadband plans</div></div>
 {grp("Loose tasks")}
 {task("Buy a doormat")}{task("Replace hallway bulb", "<span>@errands</span>")}
</div>""", [
 "Projects show as cards with a small progress arc and the <b>next action</b>, which answers \"what's next?\" for every project at a glance. Cards are the only place project rows get a <code>surface</code> ground."], "browse")
S("Projects & structure", "C2", "Project (list with sections)", f"""
{topbar("Move flat", left="back", right=("search", "more"), large=False)}
<div class="col pad" style="gap:10px;padding-top:0">
 <div class="ns-meta">{dot("mint")}Home · 5 of 12 done</div>
 <div class="ns-row-wrap rel" style="gap:8px">{chip("Deadline Dec 15 · in 31 days", "", "flag")}{chip("Notes", "", "file")}{pin(1)}</div>
 {seg(["List", "Board", "Calendar"], 0)}
</div>
<div class="list">
 {grp("Admin", action="⋯")}
 {task("Give notice to landlord", "", cls="is-done is-settled")}
 {task("Update address with bank", "<span>3 subtasks</span>")}
 {task("Transfer broadband", due("Fri 20"))}
 {grp("Packing", action="⋯", p=pin(2))}
 {task("Book packers", due("Tomorrow"), "ns-check--p1")}
 {task("Buy boxes and tape", "<span>@errands</span>")}
 {task("Declutter bookshelf", "<span>0/6</span>")}
 <div class="addsec">{ic(I["plus"])} Add section</div>
</div>""", [
 "Project header: a deadline chip with a countdown (turns <code>danger</code> only once passed) and a notes chip (Markdown notes for the project brief).",
 "Sections collapse (tap the header) and reorder by long-press dragging the header. Dragging a task between sections moves it, with a SegmentTick at each section boundary."], "browse")
def bcard(t, m="", cls=""): return f'<div class="bcard {cls}"><div class="bc-t">{t}</div>{f"<div class=ns-task__meta>{m}</div>" if m else ""}</div>'
S("Projects & structure", "C3", "Project (board)", f"""
{topbar("Move flat", left="back", right=("search", "more"), large=False)}
<div class="pad" style="padding-top:0">{seg(["List", "Board", "Calendar"], 1)}</div>
<div class="board rel">
 <div class="bcol"><div class="bh"><span>Admin</span><span class="ns-meta tnum">3</span></div>{bcard("Update address with bank", "<span>3 subtasks</span>")}{bcard("Transfer broadband", due("Fri 20"))}{bcard("Give notice to landlord", "", "done")}</div>
 <div class="bcol"><div class="bh"><span>Packing</span><span class="ns-meta tnum">3</span></div>{bcard("Book packers", "<span>" + FLAG("p1") + "</span>" + due("Tomorrow"))}{bcard("Buy boxes and tape", "<span>@errands</span>", "lift")}{bcard("Declutter bookshelf", "<span>0/6</span>")}</div>
 <div class="bcol"><div class="bh"><span>Moving day</span><span class="ns-meta tnum">2</span></div>{bcard("Hand over keys")}</div>
 {pin(1)}
</div>""", [
 f"Columns are the project's sections; cards are 280dp wide and columns snap on scroll. Long-press lifts a card ({hap('LongPress')}): it scales to 1.03 with <code>elev-drag</code>, and dragging to a screen edge scrolls the board. Drop gives {hap('GestureEnd')}. The card \"Buy boxes and tape\" is shown lifted."], "browse")
S("Projects & structure", "C4", "Saved filter results", f"""
{topbar("P1 this week", "5 tasks", left="back", right=("sliders", "more"))}
<div class="pad" style="padding-top:0"><div class="q rel">priority:p1 AND due:&lt;=7d{pin(1)}</div></div>
<div class="list">
 {grp("Today")}
 {task("Pay rent", "<span>" + FLAG("p1") + "</span>" + due("9:00 AM", "t") + "<span>" + dot("mint") + "Home</span>", "ns-check--p1")}
 {grp("Tomorrow")}
 {task("Book packers", "<span>" + FLAG("p1") + "</span><span>" + dot("mint") + "Move flat</span>", "ns-check--p1")}
 {grp("Wed 18")}
 {task("Send Q4 numbers to finance", "<span>" + FLAG("p1") + "</span><span>" + dot("lilac") + "Q4 Review</span>", "ns-check--p1")}
 {task("Renew passport", "<span>" + FLAG("p1") + "</span>" + '<span class="dl">' + ic(I["flag"]) + ' Deadline Fri</span>', "ns-check--p1")}
</div>""", [
 "The query shows in Geist Mono at the top: you always know why a task is here. Tap it to edit in the builder (F2). Tag views look the same, with the tag as the title and List · Board · Calendar available."], "browse")

# ================================================================== D · Tasks
detail_head = f"""
{topbar("", left="back", right=("more",), large=False)}
<div class="dt rel">{check("ns-check--p1", "Complete Pay rent")}<h1>Pay rent</h1>{pin(1)}</div>
<div class="ns-row-wrap rel" style="gap:8px;padding:4px 16px 14px">{chip("Today 9:00 AM", "ns-chip--today", "cal")}{chip("Every 1st", "", "repeat")}{chip("Home", "", "folder")}{chip("P1", "", None)}{chip("@bills", "", "tag")}{pin(2)}</div>"""
S("Tasks", "D1", "Task Detail", detail_head + f"""
<div class="list">
 <div class="srow rel">{ic(I["bell"])}<span class="grow">Reminder</span><span class="ns-meta">9:00 AM, 1 day before</span>{pin(3)}</div>
 <div class="srow">{ic(I["sunrise"])}<span class="grow ns-meta">Add start date</span></div>
 <div class="srow">{ic(I["flag"])}<span class="grow ns-meta">Add deadline</span></div>
 <div class="notes rel"><p>Landlord: <b>R. Kumar</b> · ₹28,000</p><ul><li>Transfer by NEFT before 10 AM</li><li>Send screenshot on WhatsApp</li></ul><p class="ns-meta">Lease details in <a>lease.pdf</a></p>{pin(4)}</div>
</div>""", [
 "The title and check arrive as a <b>shared element</b> from the row (gentle spring); the rest fades in 60ms later. Title edits inline; completing here plays the same sequence, then returns to the list after the 1.2s hold.",
 "Chips summarise everything set; tap one to edit it in its sheet (D3 date, D4 repeat, E5 move). Unset properties sit in the rows below in <code>text-secondary</code>, so the top shows only what's real.",
 "Reminders: one row, all reminders listed. Tap → D6.",
 "Notes are Markdown, edited as plain text with live shortcuts (<code>- </code> list, <code>[] </code> checklist, <code>**</code>); rendered when you leave the field. Links open in the browser."])
S("Tasks", "D2", "Task Detail (subtasks, checklist, attachments, activity)", f"""
{topbar("Move flat › Update address with bank", left="back", right=("more",), large=False)}
<div class="list">
 {grp("Subtasks · 1 of 3", p=pin(1))}
 {task("HDFC: update via net banking", "", cls="is-done is-settled")}
 {task("SBI: visit branch with rental agreement", due("Mon 16"))}
 {task("Update PAN address", "<span>@admin</span>")}
 {grp("Checklist · 2 of 4", p=pin(2))}
 <div class="cl">{check("ns-check--square is-done is-settled", "Rental agreement copy")}<span class="d">Rental agreement copy</span></div>
 <div class="cl">{check("ns-check--square is-done is-settled", "Electricity bill")}<span class="d">Electricity bill as proof</span></div>
 <div class="cl">{check("ns-check--square", "Passport")}<span>Passport</span></div>
 <div class="cl">{check("ns-check--square", "Photos")}<span>2 passport photos</span></div>
 {grp("Attachments", p=pin(3))}
 <div class="att"><div class="tile">{ic(I["file"])}<span>agreement.pdf</span><small>1.2 MB</small></div><div class="tile img">{ic(I["image"])}<span>bill.jpg</span><small>Uploading…</small><i class="prog" style="width:62%"></i></div><div class="tile add">{ic(I["plus"])}<span>Add</span></div></div>
 {grp("Activity", p=pin(4))}
 <div class="act"><span>Due date moved Fri 13 → Mon 16</span><small>Yesterday · Mac</small></div>
 <div class="act"><span>Subtask completed: HDFC</span><small>Thu · Phone</small></div>
 <div class="act"><span>Created from Quick Add</span><small>Nov 2 · Phone</small></div>
</div>""", [
 "<b>Subtasks</b> are real tasks (one level deep): own dates, appear in Today/Upcoming with a breadcrumb back to the parent. The parent shows \"1 of 3\". Completing the parent asks nothing; open subtasks complete with it (Undo restores them).",
 "<b>Checklist</b> items are lightweight lines: square checks, no dates, no sparkle, ToggleOn haptic. Rule shown in an info tooltip: \"Could it have its own date? Make it a subtask.\"",
 "<b>Attachments</b> upload to Firebase Storage in the background. They're stored locally first, so they work offline, with progress on the tile. Images preview; PDFs open in the system viewer.",
 "<b>Activity</b> history: what changed, when, and on which device. Kept for 90 days. Quiet by design, at the bottom."])
cal_mini = "".join(f'<span class="wd">{w}</span>' for w in "SMTWTFS") + "".join(f'<div class="c {"today" if d==14 else ("past" if d<14 else "")}"><span class="tnum">{d}</span></div>' for d in range(1, 31))
S("Tasks", "D3", "Date sheet (due · start · deadline)", sheet(f"""
<div class="rel">{seg(["Due", "Start", "Deadline"], 0)}{pin(1)}</div>
<div class="opts rel">{opt("star", "Today", "Sat 14")}{opt("sun", "Tomorrow", "Sun 15")}{opt("sofa", "This weekend", "Sat 21")}{opt("cal", "Next week", "Mon 16")}{opt("archive", "Someday", "")}{opt("x", "No date", "")}{pin(2)}</div>
<div class="cal mini">{cal_mini}</div>
<div class="ns-row-wrap" style="gap:8px;margin-top:10px">{chip("Add time", "", "clock")}{chip("Repeat", "", "repeat")}</div>""", topbar("Pay rent", large=False, left="back", right=())), [
 "One sheet, three tabs: <b>Due</b> (when you plan to do it), <b>Start</b> (hide until), <b>Deadline</b> (hard limit). Each tab shows the same picker, and a line under the tabs explains it in plain words.",
 f"Shortcuts first, each showing the date it resolves to. One tap sets the date and closes the sheet ({hap('ContextClick')}). Scrubbing through months gives {hap('SegmentFrequentTick')}; the sheet's detents snap with {hap('SegmentTick')}."])
S("Tasks", "D4", "Repeat sheet", sheet(f"""
<div style="font:600 17px/24px var(--font-sans);margin-bottom:12px">Repeat “Pay rent”</div>
<div class="rel">{seg(["On a schedule", "After completion"], 0)}{pin(1)}</div>
<div class="col" style="gap:12px;margin-top:16px">
 <div class="rr"><span>Every</span><span class="pill tnum">1</span><span class="pill">month</span></div>
 <div class="rr"><span>On</span><span class="pill">the 1st</span><span class="pill ghost">last day</span><span class="pill ghost">1st Monday</span></div>
 <div class="rr"><span>At</span><span class="pill tnum">9:00 AM</span></div>
 <div class="rr"><span>Ends</span><span class="pill">Never</span><span class="pill ghost">On date</span><span class="pill ghost">After N times</span></div>
 <div class="next rel"><span class="ns-label">Next</span><span class="tnum">Tue 1 Dec · Fri 1 Jan · Mon 1 Feb</span>{pin(2)}</div>
</div>
<div style="margin-top:16px">{btn("Done", cls="full")}</div>""", ""), [
 "<b>On a schedule</b>: next date from the calendar, however late you finish (rent, bills). <b>After completion</b>: next date counted from when you finish (\"water plants every 3 days\"). The two modes are worded so you can't mix them up, and Quick Add's <code>after completion</code> suffix maps to the second tab.",
 "A live preview of the next three dates is the real confirmation that the rule is right. It updates on every change."])
S("Tasks", "D5", "Edit recurring task: scope", sheet(f"""
<div style="font:600 17px/24px var(--font-sans)">Change the time to 10:00 AM for…</div>
<div class="ns-meta" style="margin:2px 0 14px">“Pay rent” repeats every 1st of the month</div>
<div class="radio rel"><i></i><div><b>This task only</b><div class="ns-meta">Tue 1 Dec. The rest keep 9:00 AM.</div></div></div>
<div class="radio on rel"><i></i><div><b>This and all future</b><div class="ns-meta">From Tue 1 Dec onward</div></div>{pin(1)}</div>
<div class="ns-row-wrap" style="margin-top:16px;justify-content:flex-end">{btn("Cancel", "ghost")}{btn("Apply")}</div>""", ""), [
 "Shown only when you change something on a recurring task. It's a <b>scope choice</b>, not a confirmation: the change is already described in the title. Your last choice is preselected. A detached occurrence shows <code>↻ edited</code> in its metadata. Undo works for both."])
S("Tasks", "D6", "Reminders & snooze", sheet(f"""
<div style="font:600 17px/24px var(--font-sans);margin-bottom:10px">Reminders</div>
<div class="opts">
 <div class="opt">{ic(I["bell"])}<span class="grow">At due time</span><span class="ns-meta tnum">Tue 1 Dec, 9:00 AM</span>{ic(I["x"])}</div>
 <div class="opt">{ic(I["bell"])}<span class="grow">1 day before</span><span class="ns-meta tnum">Mon 30 Nov, 9:00 AM</span>{ic(I["x"])}</div>
</div>
<div class="ns-label" style="margin:14px 0 8px">Add</div>
<div class="ns-row-wrap rel" style="gap:8px">{chip("10 min before")}{chip("1 hour before")}{chip("1 day before")}{chip("Custom…", "", "clock")}{pin(1)}</div>
<div class="ns-label" style="margin:18px 0 6px">When a reminder is snoozed</div>
<div class="opts rel">{opt("clock", "In 1 hour", "")}{opt("moon", "This evening", "6:00 PM")}{opt("sun", "Tomorrow morning", "9:00 AM")}{opt("sofa", "This weekend", "Sat 10:00 AM")}{pin(2)}</div>""", ""), [
 "Multiple reminders per task. All are scheduled locally (AlarmManager exact alarms), so they fire offline and survive a reboot (re-registered on BOOT_COMPLETED). Reminder times follow the task when it's rescheduled.",
 "Snooze presets are editable here and in Settings. Each shows the time it resolves to, so \"This evening\" is never ambiguous."])
S("Tasks", "D7", "Notifications", f"""
<div class="lock">
 <div class="lt tnum">9:00</div><div class="ld">Saturday 14 November</div>
 <div class="noti rel"><div class="nh">{STARSVG("ni")}<span>Northstar · now</span></div><b>Pay rent</b><div class="ns-meta">Due 9:00 AM · Home · Every 1st</div>
  <div class="na"><button>Done</button><button>Snooze 1 h</button><button>Later…</button></div>{pin(1)}</div>
 <div class="noti rel"><div class="nh">{STARSVG("ni")}<span>Northstar · 8:00 AM</span></div><b>Plan your day</b><div class="ns-meta">3 from earlier, 5 for today</div>{pin(2)}</div>
 <div class="noti grpd rel"><div class="nh">{STARSVG("ni")}<span>Northstar · 3 reminders</span></div><div class="ns-meta">Book packers · Call mom · Submit expense report</div>{pin(3)}</div>
</div>""", [
 "Task reminders use a high-importance channel with your chosen sound. <b>Done</b> completes it without unlocking (logged as completed from the notification). <b>Snooze 1 h</b> is the one-tap default; <b>Later…</b> opens D6's presets as a small sheet over the lock screen.",
 "The daily planning nudge is on a separate, quiet channel (no sound by default), so you can mute it without muting reminders. Tapping it opens Today.",
 "Several reminders at once are bundled into one group; the star small icon is monochrome, as Android requires. Overdue tasks are never re-notified unless you snoozed them."], kind="lock")

# ================================================================== E · Capture & organise
S("Capture & organise", "E1", "Quick Add with live parsing", sheet(f"""
<div class="ns-qa" style="box-shadow:none;padding:0;background:none">
 <div class="ns-qa__field rel"><div class="ns-qa__mirror">Pay rent <span class="ns-tok ns-tok--repeat">every 1st</span> <span class="ns-tok ns-tok--date">at 9am</span> <span class="ns-tok ns-tok--project">#home</span> <span class="ns-tok ns-tok--prio">!p1</span> <span class="ns-tok ns-tok--tag">@bi</span><span class="caret"></span></div>{pin(1)}</div>
 <div class="ns-qa__preview rel"><span class="ns-chip" style="color:var(--text)">Pay rent</span><span class="ns-chip ns-chip--today">Every 1st of the month at 9 AM</span><span class="ns-chip ns-chip--today">P1</span>{pin(2)}</div>
 <div class="sugg rel">{ic(I["tag"])}<span><b>@bi</b>lls</span><span class="ns-meta">tag · 12 tasks</span><span class="grow"></span><span class="ns-meta">@bike</span>{pin(3)}</div>
 <div class="ns-qa__bar"><span class="ns-chip"><i class="ns-dot" style="background:var(--project-mint);margin:0"></i>Home</span><span class="grow"></span><button class="ib" aria-label="Voice">{ic(I["mic"])}</button><button class="ns-btn ns-btn--primary ns-btn--sm" style="width:40px;padding:0" aria-label="Save">{ic(I["up"])}</button></div>
</div>""", today_body) + kb(), [
 "Tokens highlight as you type with the same colours as their chips: dates gold, recurrence blue, project in its colour, priority gold-bold, tags neutral. The title never changes colour. If a word was matched by mistake, tap the token → \"Keep as text\".",
 "The preview line shows exactly what will be saved, with the tokens removed from the title. The destination (Home) moves to the bottom bar.",
 f"Typing <code>@</code>, <code>#</code> or <code>!</code> shows one suggestion row above the keyboard; tap or Tab to accept. Enter saves ({hap('ContextClick')}) and keeps the sheet open for the next task."])
S("Capture & organise", "E2", "Multi-select & bulk edit", f"""
<div class="tb ctx rel"><button class="ib" aria-label="Exit selection">{ic(I["x"])}</button><span class="tbt">3 selected</span><span class="grow"></span><button class="link">Select all</button>{pin(1)}</div>
<div class="list">
 {grp("Today")}
 {task("Pay rent", due("9:00 AM", "t"), "ns-check--p1", "is-selected")}
 {task("Book dentist", "<span>Health</span>", "", "is-selected")}
 {task("30 min run", rep("Weekdays"))}
 {task("Call mom", due("6:30 PM", "t"), "", "is-selected")}
 {task("Water the plants", rep("Every 3 days"))}
</div>
<div class="bulk rel">{''.join(f'<button>{ic(I[i])}<span>{l}</span></button>' for i, l in [("cal","Date"),("folder","Move"),("tag","Tag"),("flag","Priority"),("more","More")])}{pin(2)}</div>""", [
 f"Long-press any row ({hap('LongPress')}) to enter selection mode; then taps toggle rows, and dragging a finger down the check column selects a range. The top bar becomes contextual. Back exits.",
 "The bulk bar replaces the nav bar (it slides up on gentle). Every bulk action applies immediately with an <b>8-second</b> Undo snackbar: \"3 tasks moved to Tomorrow · Undo\". More → Complete, Someday, Delete, Duplicate."], "today")
def swipe(title, meta, track, icon, label, pct, cls=""):
    return f'<div class="swp rel"><div class="track {track}" style="--p:{pct}%">{ic(I[icon])}<span>{label}</span></div><div class="ns-task {cls}" style="transform:translateX({pct if track=="done" else -pct}%)">{check()}<div class="ns-task__body"><span class="ns-task__title">{title}</span><span class="ns-task__meta">{meta}</span></div></div></div>'
S("Capture & organise", "E3", "Swipe actions", f"""
{topbar("Today", "Sat 14 Nov · 3 of 8 done", ring=ring(3, 8))}
<div class="list">
 {task("Finish the Q4 review draft", due("Today", "t"))}
 <div class="rel">{swipe("Pay rent", due("9:00 AM", "t"), "done", "check", "Complete", 42)}{pin(1)}</div>
 {task("Book dentist", "<span>Health</span>")}
 <div class="rel">{swipe("Call mom", due("6:30 PM", "t"), "sched", "cal", "Schedule", 38)}{pin(2)}</div>
 <div class="rel">{swipe("Return library books", "<span>@errands</span>", "del", "trash", "Delete", 72)}{pin(3)}</div>
 {task("30 min run", rep("Weekdays"))}
</div>""", [
 f"Swipe right → <b>Complete</b> (gold track). At 30% width the icon pops and the track fills: {hap('GestureThresholdActivate')}. Release commits; drag back below the threshold to cancel (deactivate haptic via the View API).",
 "Swipe left → <b>Schedule</b> (opens D3 as the row springs back). For recurring tasks the left action is <b>Skip</b>.",
 "Long swipe left past 70% → <b>Delete</b> (a second threshold, a second haptic, the track turns <code>danger</code>). Undo snackbar, no dialog. TalkBack users get the same three as custom actions."], "today")
S("Capture & organise", "E4", "Overdue review (From earlier)", f"""
{topbar("From earlier", "1 of 3", left="x", right=(), large=False)}
<div class="dots" style="padding:0 16px 8px"><i class="on"></i><i></i><i></i></div>
<div class="revcard rel"><div class="ns-meta">Due Thursday · 2 days ago</div><h3>Renew car insurance</h3><div class="ns-task__meta"><span>#admin</span><span>{ic(I["clip"])} policy.pdf</span></div><p class="ns-meta" style="margin:10px 0 0">Policy ends Nov 30. Compare at least two quotes.</p>{pin(1)}</div>
<div class="revgrid rel">
 <button class="rv pri">{STARSVG()}<span>Today</span></button><button class="rv">{ic(I["sun"])}<span>Tomorrow</span></button>
 <button class="rv">{ic(I["cal"])}<span>Pick date</span></button><button class="rv">{ic(I["archive"])}<span>Someday</span></button>
 <button class="rv">{ic(I["check"])}<span>Already done</span></button><button class="rv">{ic(I["trash"])}<span>Drop it</span></button>{pin(2)}
</div>
<p class="ns-meta center" style="margin:6px 16px">Swipe right for Today, left for Tomorrow</p>""", [
 "One card per overdue task, with its context (notes, attachments) so you can decide without opening it. The language is neutral (\"Due Thursday · 2 days ago\"); there's no red on this screen at all.",
 f"Six one-tap outcomes, Today first. Each card flies out on <code>drag</code> in the direction of the choice ({hap('ContextClick')}), and the next card rises. Finishing shows \"All sorted\" with a summary and a single Undo for the whole review."])
S("Capture & organise", "E5", "Move to…", sheet(f"""
<div style="font:600 17px/24px var(--font-sans);margin-bottom:10px">Move 3 tasks to…</div>
<div class="search rel" style="margin-bottom:10px">{ic(I["search"])}<span>Search areas and projects</span>{pin(1)}</div>
<div class="ns-label" style="margin:6px 0">Recent</div>
<div class="opts">{opt("folder", dot("mint") + "Home › Chores")}{opt("folder", dot("lilac") + "Work › Q4 Review")}</div>
<div class="ns-label" style="margin:12px 0 6px">All</div>
<div class="opts">{opt("inbox", "Inbox")}{opt("chevd", dot("mint") + "<b>Home</b>")}<div class="opt sub">Move flat</div><div class="opt sub">Chores</div><div class="opt sub">Finances</div>{opt("chev", dot("lilac") + "<b>Work</b>")}{opt("chev", dot("rose") + "<b>Health</b>")}</div>""", ""), [
 "Recent destinations first (most moves go to the same few places). Typing filters with fuzzy matching. Choosing a destination closes the sheet with an Undo snackbar. Moving to a project with sections shows a second step for the section, skippable."])

# ================================================================== F · Find
S("Find", "F1", "Search", f"""
<div class="tb rel"><button class="ib" aria-label="Back">{ic(I["back"])}</button><div class="search on grow">{ic(I["search"])}<span style="color:var(--text)">rent</span><span class="caret"></span></div></div>
<div class="ns-row-wrap rel" style="gap:8px;padding:4px 16px 8px;flex-wrap:nowrap;overflow:hidden">{chip("Has deadline", pressed=False)}{chip("P1–P2", pressed=False)}{chip("Include Logbook", pressed=True)}{chip("No date", pressed=False)}{pin(1)}</div>
<div class="list">
 {grp("Today · 1")}
 {task("Pay <mark>rent</mark>", due("9:00 AM", "t") + "<span>" + dot("mint") + "Home</span>", "ns-check--p1")}
 {grp("Notes · 1", p=pin(2))}
 {task("Move flat", '<span class="snip">“…first month’s <mark>rent</mark> and deposit due on…”</span>', chk=False)}
 {grp("Logbook · 3")}
 {task("Pay <mark>rent</mark>", "<span>Done Nov 1</span>", cls="is-done is-settled")}
 {task("Pay <mark>rent</mark>", "<span>Done Oct 1</span>", cls="is-done is-settled")}
</div>
<div class="pad rel"><button class="ns-btn ns-btn--secondary ns-interactive full">{ic(I["filter"])} Save as filter</button>{pin(3)}</div>""", [
 "Results update as you type (local Firestore cache plus an on-device index, so it works offline). Filter chips narrow the results. The Logbook is excluded by default, and including it is one chip.",
 "Matches in notes show a snippet with the match highlighted on <code>accent-soft</code>.",
 "\"Save as filter\" turns the current search and chips into a saved filter, opening the builder (F2) pre-filled."], "browse")
S("Find", "F2", "Filter builder", f"""
{topbar("New filter", left="x", right=(), large=False)}
<div class="col pad" style="gap:12px;padding-top:0">
 {field("Name", "P1 this week", fid="f2n")}
 <div class="rel">{seg(["Match all", "Match any"], 0)}{pin(1)}</div>
 <div class="cond"><span class="pill">Priority</span><span class="ns-meta">is</span><span class="pill">P1</span>{ic(I["x"])}</div>
 <div class="cond"><span class="pill">Due</span><span class="ns-meta">within</span><span class="pill">next 7 days</span>{ic(I["x"])}</div>
 <div class="condg rel"><div class="ns-label">Any of</div><div class="cond"><span class="pill">Tag</span><span class="ns-meta">is</span><span class="pill">@work</span>{ic(I["x"])}</div><div class="cond"><span class="pill">Project</span><span class="ns-meta">is</span><span class="pill">Q4 Review</span>{ic(I["x"])}</div>{pin(2)}</div>
 <div class="ns-row-wrap" style="gap:8px">{chip("+ Condition")}{chip("+ Group")}</div>
 <div class="q rel">priority:p1 AND due:&lt;=7d AND (@work OR #q4-review){pin(3)}</div>
</div><span class="grow"></span>
<div class="pad" style="display:flex;align-items:center;gap:12px"><span class="ns-meta grow tnum">5 tasks match</span>{btn("Save filter")}</div>""", [
 "Top level is All (AND) or Any (OR). Each condition is three tappable pills: field → operator → value, chosen from sheets with only valid options, so you can't build an invalid filter.",
 "Groups nest one level (enough for real use, and still readable).",
 "The same filter as a text query, kept in sync both ways. Power users can type it directly, and it works in Search and on Mac too. The live match count updates as you edit."])

# ================================================================== G · Review
def constellation():
    random.seed(7)
    s = '<svg viewBox="0 0 316 132" class="const" role="img" aria-label="Completions per day for the last 12 weeks">'
    days = ["M", "", "W", "", "F", "", "S"]
    for r, d in enumerate(days):
        if d: s += f'<text x="0" y="{r*17+14}" class="ax">{d}</text>'
    for c in range(12):
        for r in range(7):
            v = max(0, min(9, int(random.gauss(4 if r < 5 else 2, 2.4))))
            if c == 11 and r > 5: v = -1
            if v < 0: continue
            op = 0.12 if v == 0 else 0.25 + v / 12
            rr = 2 if v == 0 else 2.5 + v * 0.35
            fill = "var(--line-strong)" if v == 0 else "var(--accent)"
            s += f'<circle cx="{24 + c*24}" cy="{r*17+10}" r="{rr:.1f}" fill="{fill}" opacity="{op:.2f}"><title>{v} done</title></circle>'
    s += '<text x="24" y="130" class="ax">Aug 24</text><text x="288" y="130" class="ax" text-anchor="end">This week</text></svg>'
    return s
def bars():
    vals = [5, 7, 4, 6, 8, 2, 3, 6, 9, 5, 7, 6, 1, 4]
    labels = ["S","M","T","W","T","F","S","S","M","T","W","T","F","S"]
    s = '<svg viewBox="0 0 316 120" class="bars" role="img" aria-label="Completions per day, last 14 days">'
    for y, v in ((14, 10), (54, 5)):
        s += f'<line x1="22" x2="316" y1="{y}" y2="{y}" class="gl"/><text x="0" y="{y+4}" class="ax">{v}</text>'
    s += '<line x1="22" x2="316" y1="94" y2="94" class="bl"/><text x="0" y="98" class="ax">0</text>'
    w = 294 / 14
    for i, v in enumerate(vals):
        h = v * 8; x = 22 + i * w + 4
        last = i == len(vals) - 1
        s += f'<path d="M{x:.1f} 94V{94-h+4}a4 4 0 0 1 4-4h{w-16:.1f}a4 4 0 0 1 4 4V94Z" fill="var(--accent)" opacity="{1 if last else .55}"><title>{v} done</title></path>'
        s += f'<text x="{x + (w-8)/2:.1f}" y="112" class="ax" text-anchor="middle">{labels[i]}</text>'
    s += '<line x1="22" x2="316" y1="50" y2="50" class="avg"/><text x="316" y="45" class="ax" text-anchor="end">your avg 5.5</text></svg>'
    return s
S("Review", "G1", "Insights", f"""
{topbar("Insights", left="back", right=())}
<div class="pad" style="padding-top:0">{seg(["Week", "Month", "Year"], 1)}</div>
<div class="list ins">
 <div class="hero rel"><span class="big tnum">128</span><span class="ns-meta">done this month</span><div class="delta">12 more than your usual month</div>{pin(1)}</div>
 <div class="icard rel"><div class="ih"><b>Constellation</b><span class="ns-meta">12 weeks</span></div>{constellation()}{pin(2)}</div>
 <div class="icard rel"><div class="ih"><b>Last 14 days</b><span class="ns-meta">completions</span></div>{bars()}{pin(3)}</div>
 <div class="two"><div class="icard"><span class="ns-label">Streak</span><span class="mid tnum">9 days</span><span class="ns-meta">Longest 21</span></div><div class="icard rel"><span class="ns-label">Best time</span><span class="mid">Mornings</span><span class="ns-meta">41% before 11 AM</span>{pin(4)}</div></div>
 <div class="icard"><div class="ih"><b>Where your time went</b><span class="ns-meta">this month</span></div>{''.join(f'<div class="hb"><span>{dot(c)}{n}</span><span class="hbt"><i style="width:{w}%"></i></span><span class="tnum ns-meta">{v}</span></div>' for c, n, w, v in [("lilac","Work",100,58),("mint","Home",62,36),("rose","Health",36,21),("sky","Learning",22,13)])}</div>
</div>""", [
 "The hero compares you only with <b>yourself</b> (your 4-week average), in words rather than a red/green percentage. On a lighter month it says \"A quieter month: 31 done\". There's no down arrow.",
 "<b>Constellation</b>: one dot per day, brighter and larger with more done (single gold hue, sequential). Days with nothing done are dim dots, never red Xs. Rest is part of the sky. Each dot shows its count on press.",
 "Bars: 2px-gap thin bars with 4px rounded tops anchored to the baseline; today is full gold, earlier days 55%. A dashed line marks your average. One series, so no legend; the title names it.",
 "Streaks count days with at least one completion; <b>rest days</b> you set (e.g. Sundays) don't break them. A break is shown as \"Streak paused\", and the longest streak is kept as a positive record."], "browse")
S("Review", "G2", "Weekly review", f"""
{topbar("Weekly review", "Step 1 of 5 · Celebrate", left="x", right=(), large=True, p=pin(1))}
<div class="dots" style="padding:0 16px"><i class="on"></i><i></i><i></i><i></i><i></i></div>
<div class="list ins" style="padding-top:12px">
 <div class="hero"><span class="big tnum">34</span><span class="ns-meta">done this week</span></div>
 <div class="icard"><div class="ih"><b>Finished</b></div>
  <div class="win">{STARSVG()}<span>Project <b>Q3 taxes</b> completed</span></div>
  <div class="win">{STARSVG()}<span>5 of 5 north stars done</span></div>
  <div class="win">{STARSVG()}<span>Inbox stayed under 5 all week</span></div>
 </div>
 <div class="icard rel"><div class="ih"><b>Up next</b></div>{row("inbox","Inbox to zero","3")}{row("folder","Stale projects","2")}{row("archive","Someday check","9")}{row("cal","Next week","14")}{pin(2)}</div>
</div><span class="grow"></span><div class="pad">{btn("Next: Inbox (3)", cls="full")}</div>""", [
 "A guided 5-step pass, about 5 minutes, started from a Sunday-evening notification or Browse. Step 1 is always <b>Celebrate</b>: you start the review by seeing what you did.",
 "Stale projects (no activity for 14 days) get Keep / Someday / Complete. Each step can be skipped, and progress is saved if you leave."])

# ================================================================== H · Widgets
S("System", "H1", "Home-screen widgets", f"""
<div class="home">
 <div class="wg w42 rel"><div class="wgh">{ring(3,8)}<div><b>Today</b><div class="ns-meta tnum">3 of 8</div></div><span class="grow"></span><button class="wadd" aria-label="Add">{ic(I["plus"])}</button></div>
  <div class="wl">{check("ns-check--p1")}<span>Pay rent</span><span class="ns-due-today tnum">9:00</span></div>
  <div class="wl">{check()}<span>Book dentist</span></div>
  <div class="wl">{check()}<span>Call mom</span><span class="ns-meta tnum">18:30</span></div>
  <div class="wl">{check()}<span>Reply to Arjun</span><span class="ns-due-late">Yday</span></div>{pin(1)}</div>
 <div class="wrow"><div class="wg w21 rel">{STARSVG()}<span class="ns-meta grow">Add a task</span>{ic(I["mic"])}{pin(2)}</div></div>
 <div class="wrow"><div class="wg w22 rel">{ring(5,8)}<b class="tnum" style="font-size:22px">5/8</b><span class="ns-meta">today</span>{pin(3)}</div>
 <div class="wg w22">{STARSVG("", "width:16px;height:16px;color:var(--accent)")}<b style="font-size:13px;line-height:18px">Finish the Q4 review draft</b><span class="ns-meta" style="font-size:11px">North star</span></div></div>
 <div class="dock">{''.join('<i></i>' for _ in range(4))}</div>
</div>""", [
 "<b>Today (4×2, resizable)</b>: Glance widget. Checks complete in place (the row fades and the next task slides up) without opening the app. + opens Quick Add. Overdue shows in <code>danger</code> text. Updates from the local cache immediately and refreshes on any change.",
 "<b>Quick Add (2×1)</b>: one tap to capture; the mic starts voice capture. Opens the Quick Add sheet over a translucent activity, so capture doesn't load the full app (≤1.2s cold).",
 "<b>Progress (2×2)</b> and <b>North star (2×2)</b>: small, glanceable. All widgets follow the app theme (Night/Daylight), not the wallpaper. Widget corner radius follows the system."], kind="home")

# ================================================================== I · Settings
S("Settings", "I1", "Settings", f"""
{topbar("Settings", left="back", right=())}
<div class="list sl">
 {grp("Account")}
 {row("user", "you@example.com", "Verified")}{row("lock", "Change password", "")}
 {grp("General")}
 {row("cal", "Week starts on", "Monday")}{row("bell", "Default reminder time", "9:00 AM")}{row("sun", "Plan your day", "8:00 AM")}{row("moon", "This evening starts at", "6:00 PM")}
 {grp("App", p=pin(1))}
 {row("contrast", "Appearance & behaviour", "Night")}{row("bell", "Notifications", "")}{row("download", "Import & export", "")}
 {grp("About")}
 {row("", "Version", "1.0 (100)", chev=False)}{row("", "Open-source licences", "")}
 <div class="pad">{btn("Sign out", "secondary", cls="full")}</div>
 <p class="ns-meta center" style="font-size:12px;margin:0 0 16px">Delete account and all data</p>
</div>""", [
 "Settings are grouped by how often you'll touch them. Everything takes effect immediately (no Save). Signing out keeps a local copy until you sign in again. <b>Delete account</b> is one of the three actions with a confirmation: you type DELETE."], "browse")
S("Settings", "I2", "Appearance & behaviour", f"""
{topbar("Appearance", left="back", right=(), large=False)}
<div class="list sl">
 {grp("Theme", p=pin(1))}
 <div class="themes"><div class="th sel"><div class="tp night"><i></i><i></i><i></i></div><span>Night</span></div><div class="th"><div class="tp day"><i></i><i></i><i></i></div><span>Daylight</span></div><div class="th"><div class="tp sys"><i></i><i></i><i></i></div><span>System</span></div></div>
 {grp("Density")}
 <div class="pad" style="padding-top:4px">{seg(["Comfortable", "Compact"], 0)}</div>
 {grp("Haptics", p=pin(2))}
 <div class="pad" style="padding-top:4px">{seg(["Full", "Subtle", "Off"], 0)}</div>
 {grp("Behaviour")}
 <div class="srow"><span class="grow">Move overdue into Today automatically<div class="ns-meta">Off: they wait in “From earlier” for you to decide</div></span>{sw(False)}</div>
 <div class="srow"><span class="grow">Completion sparkle</span>{sw(True)}</div>
 <div class="srow rel"><span class="grow">Reduce motion<div class="ns-meta">Following system: off</div></span>{sw(False)}{pin(3)}</div>
</div>""", [
 "Night is the default on install, whatever the system setting. Daylight is a full theme, not an inversion (two golds; shadows return). Switching crossfades the whole app in 300ms.",
 "Haptics: <b>Full</b> (default) · <b>Subtle</b> (only Confirm, Reject, LongPress) · <b>Off</b>. The system's touch-feedback setting always wins.",
 "Reduce motion follows Android's \"Remove animations\" unless you override it here. It removes slides and the sparkle and keeps fades and haptics."], "browse")
S("Settings", "I3", "Import & export", f"""
{topbar("Import & export", left="back", right=(), large=False)}
<div class="list sl">
 {grp("Import from", p=pin(1))}
 {row("upload", "Todoist", "Backup .zip or CSV")}{row("upload", "Things 3", "Exported JSON")}{row("upload", "TickTick", "CSV")}{row("upload", "Plain text", "One task per line")}
 <div class="pad rel" style="padding-top:8px"><div class="card col" style="gap:6px;align-items:stretch"><b>Ready to import from Todoist</b><span class="ns-meta">214 tasks · 9 projects · 31 recurring · 12 tags</span><span class="ns-meta">Brought in as a new area “From Todoist”, so nothing you have is changed.</span><div class="ns-row-wrap" style="margin-top:6px">{btn("Import", cls="sm")}{btn("Review mapping", "ghost", cls="sm")}</div></div>{pin(2)}</div>
 {grp("Export")}
 {row("download", "Full backup", "JSON · includes attachments list")}{row("download", "Spreadsheet", "CSV")}{row("download", "Readable", "Markdown, one file per project")}
 <div class="pad"><div class="ns-meta" style="font-size:12px">Last automatic backup: today 3:12 AM (Firestore). Exports are saved with the Android share sheet.</div></div>
</div>""", [
 "Imports parse on device and show a summary before anything is written. Priorities, recurrence and sections are mapped, and anything unmappable is listed in Review mapping.",
 "Imports are <b>additive</b> (a new area) and can be undone as a whole for 24h. \"Replace all data\" exists under Review mapping and is the third action that needs typed confirmation."], "browse")

# ================================================================== J · States
S("States", "J1", "Loading", f"""
<div class="tb"></div><div class="hd"><div class="ring-s">{STARSVG("ns-twinkle", "width:22px;height:22px;color:var(--accent)")}</div><div><h2>Today</h2><div class="sub">Sat 14 Nov</div></div></div>
<div class="list rel">{''.join(f'<div class="ns-task"><div class="ns-skel" style="width:22px;height:22px;border-radius:50%"></div><div class="ns-task__body" style="gap:8px;padding-top:2px"><div class="ns-skel" style="height:12px;width:{w}%"></div><div class="ns-skel" style="height:10px;width:{w2}%"></div></div></div>' for w, w2 in [(70,30),(52,40),(64,22),(44,36),(58,28)])}{pin(1)}</div>""", [
 "Rarely seen: Firestore's persistent cache renders the last known state instantly, even offline. Skeletons appear only for a first sign-in on a new device, and only after 400ms. The star twinkles in place of the ring. Shimmer is off under reduced motion."], "today")
S("States", "J2", "Error", f"""
{topbar("", left="back", right=("more",), large=False)}
<div class="dt">{check("", "Complete")}<h1>Update address with bank</h1></div>
<div class="pad rel" style="padding-top:0"><div class="ns-banner ns-banner--danger" role="alert">{ic(I["alert"])}<div><b>Couldn't upload “bill.jpg”.</b> It's kept on this phone and will retry automatically.<div class="ns-banner__actions">{btn("Retry now", "secondary", cls="sm")}{btn("Remove", "ghost", cls="sm")}</div></div></div>{pin(1)}</div>
<div class="list">{grp("Attachments")}<div class="att"><div class="tile">{ic(I["file"])}<span>agreement.pdf</span><small>1.2 MB</small></div><div class="tile img err">{ic(I["alert"])}<span>bill.jpg</span><small>Waiting to retry</small></div></div></div>
<span class="grow"></span><div class="pad rel"><div class="ns-snack"><span>Couldn't save. Your change is kept and will sync later.</span></div>{pin(2)}</div>""", [
 "Errors are inline, on the thing that failed, in <code>danger-soft</code>. They say what happened, what the app is doing about it, and what you can do. No error codes in the UI (they go in a \"Copy details\" menu item).",
 f"Transient errors use a snackbar with a {hap('Reject')} haptic. Nothing is ever lost: every write lands in the local cache first."])
S("States", "J3", "Offline", f"""
{topbar("Today", "Sat 14 Nov · 3 of 8 done", ring=ring(3, 8))}
<div class="pad rel" style="padding-top:0"><div class="ns-banner ns-banner--info" role="status">{ic(I["wifioff"])}<div><b>You're offline.</b> Changes are saved on this phone. Reminders still fire.</div></div>{pin(1)}</div>
<div class="list">
 {grp("Today")}
 {task("Pay rent", due("9:00 AM", "t") + rep("Monthly"), "ns-check--p1")}
 {task("Book dentist", "<span>Health</span><span class=pend>" + ic(I["cloudoff"]) + "</span>", extra=pin(2))}
 {task("Buy boxes and tape", "<span>@errands</span><span class=pend>" + ic(I["cloudoff"]) + "</span>")}
 {task("30 min run", rep("Weekdays"), cls="is-done is-settled")}
</div>""", [
 "Offline is <code>info</code>, not an error. The banner appears after 5s without a connection (to avoid flicker), collapses to a small cloud-off icon in the top bar after you scroll, and disappears with a brief \"Synced\" when you're back.",
 "Rows with unsynced changes carry a tiny cloud-off glyph in their metadata until the server confirms. Everything stays editable."], "today")
S("States", "J4", "Sync conflict", f"""
{topbar("Resolve conflict", left="x", right=(), large=False)}
<div class="col pad" style="gap:12px;padding-top:0">
 <p class="ns-meta" style="margin:0">“Pay rent” was edited on two devices while one was offline.</p>
 <div class="ns-label">Due date</div>
 <div class="cmp rel"><div class="cv sel">{ic(I["phone"])}<b>Tue 1 Dec</b><span class="ns-meta">Phone · 2:02 PM (offline)</span></div><div class="cv">{ic(I["laptop"])}<b>Wed 2 Dec</b><span class="ns-meta">Mac · 2:10 PM</span></div>{pin(1)}</div>
 <div class="ns-label">Title</div>
 <div class="cmp"><div class="cv same">{ic(I["check"])}<b>Pay rent</b><span class="ns-meta">Same on both</span></div></div>
 <div class="ns-banner ns-banner--info rel">{ic(I["merge"])}<div>Other changes (notes, tags) were merged automatically.</div>{pin(2)}</div>
</div><span class="grow"></span>
<div class="pad col" style="gap:8px">{btn("Keep phone version", cls="full")}<div class="ns-row-wrap" style="gap:8px">{btn("Keep Mac version", "secondary", cls="grow")}{btn("Keep both", "ghost")}</div></div>""", [
 "Only fields that really conflict are shown, side by side with device and time. Tap a side to choose it; the most recent edit is preselected. \"Keep both\" duplicates the task with \"(Mac)\" appended.",
 "Firestore merges per field, so conflicts are rare: they need the <i>same field</i> changed on both devices during an offline window. Until resolved, the task shows a conflict glyph and Today shows the banner from the design system."])
S("States", "J5", "Empty states", f"""
{topbar("Inbox", "", right=("search", "more"))}
<div class="ns-empty rel" style="flex:1;justify-content:center;padding-bottom:90px">
 <svg viewBox="0 0 120 56" aria-hidden="true"><g transform="translate(48 4)" fill="var(--accent)">{STAR_P}</g><path d="M4 50 Q60 38 116 50" fill="none" stroke="var(--line-strong)" stroke-width="1.5" stroke-linecap="round"/></svg>
 <h3>Inbox zero</h3><p>Everything has a place.</p>{pin(1)}
</div>""", [
 "Every view has one sentence and at most one action. The full set: <b>Today</b> \"Nothing planned for today\" → Plan today · <b>Upcoming</b> \"Nothing scheduled\" · <b>Anytime</b> \"Nothing waiting\" · <b>Someday</b> \"No parked ideas\" · <b>Logbook</b> \"Finished tasks collect here\" · <b>Trash</b> \"Trash is empty\" · <b>Search</b> \"No matches for “rent”\" → Search Logbook · <b>Filter</b> \"Nothing matches right now\" → Edit filter. The star over the horizon is the only illustration in the app."], "inbox")

# ------------------------------------------------------------------ page
def frame(sid, body, navsel, kind):
    status = '<div class="sb tnum"><span>9:41</span><span class="sbr"><i></i><i></i><b></b></span></div>'
    cls = {"lock": " k-lock", "home": " k-home"}.get(kind, "")
    n = nav(navsel) if navsel else ""
    return f'<div class="phone{cls}" data-theme="night"><div class="scr">{status}<div class="body">{body}</div>{n}<div class="gest"><i></i></div></div></div>'
groups = []
for g, *_ in SCREENS:
    if g not in groups: groups.append(g)
slug = lambda s: re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")
out = []
for g in groups:
    items = [s for s in SCREENS if s[0] == g]
    out.append(f'<section class="grp-sec" id="{slug(g)}"><h2 class="gh">{g}</h2>')
    for _, sid, title, body, navsel, notes, kind in items:
        li = "".join(f"<li><b class='pn'>{i+1}</b><span>{n}</span></li>" for i, n in enumerate(notes))
        out.append(f'<article class="scard" id="s-{sid.lower()}"><div class="pw">{frame(sid, body, navsel, kind)}</div><div class="notes-col"><div class="sid">{sid}</div><h3>{title}</h3><ol>{li}</ol></div></article>')
    out.append("</section>")
toc = "".join(f'<a href="#{slug(g)}">{g} <span>{sum(1 for s in SCREENS if s[0]==g)}</span></a>' for g in groups)
PAGE_CSS = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "android_screens.css")).read()
html = f"""<title>Northstar Android Screens</title>
<meta name="claude:viewport-fit-sides" content="cover">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Geist:wght@400;500;600&family=Geist+Mono:wght@500&display=swap">
<style>
{TOK}
{BUN}
{PAGE_CSS}
</style>
<header class="top">
 <div class="brand"><svg viewBox="0 0 24 24" fill="currentColor">{STAR_P}</svg>northstar</div>
 <h1>Android screens</h1>
 <p class="lede">Stage 2 of the design: all {len(SCREENS)} screens in the inventory, built from the published design system's own tokens and components. Numbered pins match the notes beside each screen; <span class="hap">⟡ haptic</span> labels mark where the phone vibrates.</p>
 <div class="ctrls"><div class="tg" role="group" aria-label="Theme"><button id="t-night" aria-pressed="true">Night</button><button id="t-day" aria-pressed="false">Daylight</button></div><div class="tg" role="group" aria-label="Annotations"><button id="pins" aria-pressed="true">Pins on</button></div></div>
 <nav class="toc">{toc}</nav>
</header>
<main>{''.join(out)}</main>
<script>
{HAPTIC_JS}
document.querySelectorAll('.phone .ns-check').forEach(function(b){{b.addEventListener('click',function(e){{e.stopPropagation();complete(b)}})}});
function theme(d){{document.querySelectorAll('.phone').forEach(function(p){{p.setAttribute('data-theme',d?'daylight':'night')}});document.getElementById('t-night').setAttribute('aria-pressed',!d);document.getElementById('t-day').setAttribute('aria-pressed',d);try{{localStorage.setItem('ns-theme',d?'d':'n')}}catch(e){{}}}}
document.getElementById('t-night').onclick=function(){{theme(false)}};document.getElementById('t-day').onclick=function(){{theme(true)}};
var pb=document.getElementById('pins');pb.onclick=function(){{var on=pb.getAttribute('aria-pressed')!=='true';pb.setAttribute('aria-pressed',on);pb.textContent=on?'Pins on':'Pins off';document.body.classList.toggle('nopins',!on)}};
try{{if(localStorage.getItem('ns-theme')==='d')theme(true)}}catch(e){{}}
</script>
"""
os.makedirs(f"{ROOT}/site", exist_ok=True)
open(f"{ROOT}/site/android-screens.html", "w").write(html)
print(len(SCREENS), "screens,", len(html) // 1024, "KB")
