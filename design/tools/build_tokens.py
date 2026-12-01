"""Scratch helper: authors Northstar tokens once and writes
 - design/tokens/northstar.tokens.json   (W3C DTCG 2025.10 — the source of truth)
 - design/tokens/samples/tokens.css       (what the generator will emit for Svelte)
 - design/tokens/samples/NorthstarTokens.kt (what the generator will emit for Compose)
 - <ds>/project/tokens.json + tokens.css  (Design System artifact list format)
and prints a contrast report. Not part of the repo (the real generator is a build-phase task)."""
import json, math, sys, os, datetime

REPO = sys.argv[1]
DS = sys.argv[2]

# ---------------------------------------------------------------- colors
# name: (night, daylight, usage)
C = [
 # surfaces
 ("canvas",        "#000000", "#F7F7F5", "App background (true black on Night for OLED). Every screen starts here."),
 ("surface",       "#141416", "#FFFFFF", "Cards, grouped lists, focused task row, input wells."),
 ("raised",        "#1C1C1F", "#FFFFFF", "Bottom sheets, menus, popovers, Mac sidebar."),
 ("overlay",       "#242428", "#FFFFFF", "Command palette, dialogs, the dragged row while lifted."),
 ("scrim",         "#000000B3", "#11111366", "Dimmer behind sheets and dialogs (70% / 40%)."),
 # lines
 ("line-subtle",   "#1E1E22", "#EDEDEA", "Hairline between list rows (1px / 0.5dp)."),
 ("line",          "#2A2A2F", "#E2E2DE", "Card and input borders; the edge that replaces shadows on Night."),
 ("line-strong",   "#5C5C66", "#8E8E88", "Control borders that must reach 3:1: switch track off, unchecked checklist box, text-field focus-less edge."),
 # text
 ("text",          "#EDEDEF", "#111113", "Primary text and icons on canvas, surface, raised, overlay."),
 ("text-secondary","#A1A1AA", "#55555D", "Metadata, notes preview, section labels on canvas, surface, raised."),
 ("text-tertiary", "#8A8A93", "#6B6B73", "Placeholders, timestamps, unchecked task circle. Still >= 4.5:1 on canvas/surface."),
 ("text-disabled", "#4A4A52", "#B4B4B0", "Disabled labels only (WCAG-exempt). Never for information."),
 # accent — the north star
 ("accent",        "#F2C14E", "#F2C14E", "Star gold FILL: completed check, primary button, FAB, Today star, P1 flag fill, progress. Use sparingly: one gold thing per region."),
 ("accent-ink",    "#F2C14E", "#8A6100", "Gold as TEXT or thin icon on canvas/surface (Daylight darkens it to keep 4.5:1)."),
 ("accent-pressed","#DDAA35", "#E0AE3A", "Pressed state of gold fills."),
 ("accent-soft",   "#2A2312", "#FCF1D2", "Tinted ground: today's calendar cell, selected nav item, the 'north star' task row."),
 ("on-accent",     "#000000", "#000000", "Text/icons on accent fills (black on gold in both themes, 12.5:1)."),
 ("focus-ring",    "#F2C14E", "#8A6100", "Keyboard/D-pad focus: 2px ring, 2px gap in the ground colour."),
 # semantic (status, never brand)
 ("danger",        "#FF6B5E", "#B83025", "Overdue dates, destructive actions, errors. Always paired with a word or icon."),
 ("danger-soft",   "#2E1512", "#FCE9E7", "Ground for error banners and the delete swipe track."),
 ("info",          "#7AB8FF", "#2463B8", "Offline, syncing, sync conflict, links in notes."),
 ("info-soft",     "#0F1C2E", "#E6EFFB", "Ground for offline/conflict banners."),
 # priorities: importance, not alarm
 ("priority-1",    "{accent}", "{accent-ink}", "P1 flag (filled star-gold flag + gold check ring)."),
 ("priority-2",    "#EDEDEF", "#111113", "P2 flag: bright neutral, outline flag."),
 ("priority-3",    "#8A8A93", "#6B6B73", "P3 flag: dim neutral, outline flag."),
 # project palette (dots, board column heads, calendar bars)
 ("project-sky",   "#7AB8FF", "#2F7FD9", "Project/area colour."),
 ("project-mint",  "#5FD3B0", "#138A6C", "Project/area colour."),
 ("project-lilac", "#B39DFF", "#6E54D9", "Project/area colour."),
 ("project-rose",  "#FF8FB1", "#D6457A", "Project/area colour."),
 ("project-sand",  "#D9B88C", "#9A7546", "Project/area colour."),
 ("project-sage",  "#9CC98A", "#4F8A3C", "Project/area colour."),
 ("project-coral", "#FF8A65", "#D4552E", "Project/area colour."),
 ("project-slate", "#9AA4B2", "#5E6A7A", "Project/area colour."),
]

# ---------------------------------------------------------------- type
FAM = {"sans": '"Geist", system-ui, -apple-system, "Segoe UI", Roboto, sans-serif',
       "mono": '"Geist Mono", ui-monospace, "SF Mono", Menlo, monospace'}
# name, size, line, weight, letterSpacing(px), family, usage
TYPE_MOBILE = [
 ("display",    34, 40, 600, -0.7, "sans", "View titles (Today, Upcoming) on Android."),
 ("title-1",    28, 34, 600, -0.5, "sans", "Task title in Task Detail; Insights hero number label."),
 ("title-2",    22, 28, 600, -0.3, "sans", "Sheet titles, project headers."),
 ("title-3",    17, 24, 600, -0.1, "sans", "Section headers inside a list, dialog titles."),
 ("body",       15, 22, 400,  0,   "sans", "Task titles in lists, notes, all running text."),
 ("body-strong",15, 22, 500,  0,   "sans", "Emphasis inside body; selected nav label."),
 ("callout",    14, 20, 400,  0,   "sans", "Secondary rows, settings descriptions."),
 ("footnote",   13, 18, 400,  0,   "sans", "Task metadata line (date, project, tags)."),
 ("caption",    12, 16, 500,  0.1, "sans", "Chips, timestamps, helper text."),
 ("overline",   11, 14, 600,  0.9, "sans", "UPPERCASE group labels (OVERDUE, THIS EVENING)."),
 ("mono",       14, 20, 500,  0,   "mono", "Parsed tokens in Quick Add, keyboard shortcuts."),
 ("numeral",    48, 52, 600, -1.2, "sans", "Insights hero numbers (tabular figures)."),
]
TYPE_DESKTOP = [
 ("d-title",    22, 28, 600, -0.3, "sans", "View title in the Mac main pane."),
 ("d-heading",  15, 20, 600, -0.1, "sans", "Section headers, inspector headings."),
 ("d-body",     13, 18, 400,  0,   "sans", "Task rows, notes on Mac (compact density)."),
 ("d-meta",     12, 16, 400,  0,   "sans", "Row metadata, sidebar counts."),
 ("d-overline", 10, 14, 600,  0.8, "sans", "Sidebar group labels."),
 ("d-mono",     12, 16, 500,  0,   "mono", "Shortcuts in menus and the command palette."),
]

SPACE = [("space-0", 0, "No gap."), ("space-0-5", 2, "Hairline nudges, icon-to-badge."),
 ("space-1", 4, "Icon to label inside chips."), ("space-2", 8, "Between chips; check to text on Mac."),
 ("space-3", 12, "Check to title on Android; row vertical padding (compact)."),
 ("space-4", 16, "Screen gutter on Android; card padding; row vertical padding (comfortable)."),
 ("space-5", 20, "Sheet inner padding."), ("space-6", 24, "Mac pane gutter; between groups."),
 ("space-8", 32, "Between sections of a view."), ("space-10", 40, "Empty-state block spacing."),
 ("space-14", 56, "Top of a view to its title (Android)."), ("space-18", 72, "Hero breathing room (Insights, onboarding).")]
SIZE = [("touch-min", 48, "Minimum touch target on Android (Material/TalkBack)."),
 ("row-comfortable", 56, "Task row min height, Android."), ("row-compact", 36, "Task row height, Mac."),
 ("check-size", 22, "Task circle diameter (hit area grows to 48)."), ("fab-size", 56, "Capture button."),
 ("icon-sm", 16, "Inline icons in metadata."), ("icon-md", 20, "Default icon."), ("icon-lg", 24, "Nav bar icons.")]
RADIUS = [("radius-xs", 6, "Tags, small chips, Mac sidebar selection."),
 ("radius-sm", 10, "Buttons, inputs, menu items."), ("radius-md", 14, "Cards, selected/focused rows, banners."),
 ("radius-lg", 18, "FAB, quick-add composer, calendar day cell."), ("radius-xl", 28, "Bottom sheet top corners, dialogs."),
 ("radius-full", 999, "Task circle, pills, switches, avatars.")]
# shadows: elevation on Night = lighter surface + 1px line; shadows only for lift
SHADOW = [
 ("elev-1", "0 0 0 1px #2A2A2F", "0 1px 2px #0000000F, 0 0 0 1px #E2E2DE", "Cards and inputs (a border on Night, a soft edge on Daylight)."),
 ("elev-2", "0 0 0 1px #2A2A2F, 0 8px 24px #00000099", "0 4px 16px #00000014, 0 0 0 1px #E2E2DE", "Menus, popovers, snackbars."),
 ("elev-3", "0 0 0 1px #3A3A41, 0 16px 48px #000000CC", "0 12px 40px #0000001F, 0 0 0 1px #E2E2DE", "Sheets, dialogs, command palette."),
 ("elev-drag","0 0 0 1px #3A3A41, 0 18px 40px #000000E6", "0 16px 36px #00000029", "A task row while lifted for drag."),
]
OPACITY = [("state-hover", "0.05", "Hover layer (Mac only): text colour at 5% over the element."),
 ("state-pressed", "0.10", "Pressed layer: text colour at 10% (plus scale 0.98 on rows)."),
 ("state-selected", "0.08", "Selected (multi-select) layer, with the gold check visible."),
 ("state-dragged", "0.16", "Dragged layer while lifted."),
 ("state-disabled", "0.38", "Disabled content opacity.")]

# ---------------------------------------------------------------- motion
DUR = [("instant", 90, "Hover, press-down, colour swaps."), ("fast", 150, "Chips toggling, check stroke, small fades."),
       ("base", 220, "Row collapse, list insert, snackbar in."), ("slow", 300, "Screen transitions, sheet fade."),
       ("deliberate", 420, "Completion sparkle, onboarding, streak moments. Never for routine actions.")]
EASE = [("standard", [0.2, 0, 0, 1], "Things that move within the screen."),
        ("enter", [0.05, 0.7, 0.1, 1], "Things arriving (decelerate)."),
        ("exit", [0.3, 0, 0.8, 0.15], "Things leaving (accelerate); use with fast/base."),
        ("linear", [0, 0, 1, 1], "Progress and continuous rotation only.")]
SPRING = [("snappy", 0.9, 700, "Default UI spring: chips, toggles, row press release, tab indicator."),
          ("bouncy", 0.55, 500, "Completion check pop, FAB press release. The only bouncy thing."),
          ("gentle", 1.0, 380, "Sheets, screen/shared-element transitions, list reorder settle."),
          ("drag", 0.8, 1500, "Follows the finger: dragged rows, swipe reveal, sheet drag.")]

def spring_curve(zeta, k, n=24):
    c = 2 * zeta * math.sqrt(k); x, v, t, dt = 0.0, 0.0, 0.0, 1 / 2000
    pts = [(0, 0)]; settled = None
    while t < 3:
        a = -k * (x - 1) - c * v; v += a * dt; x += v * dt; t += dt
        pts.append((t, x))
        if abs(x - 1) < 0.001 and abs(v) < 0.01 and settled is None: settled = t
        if settled and t > settled: break
    T = settled or t
    samples = []
    for i in range(n + 1):
        tt = T * i / n
        j = min(int(tt / dt), len(pts) - 1); samples.append(round(pts[j][1], 4))
    samples[-1] = 1
    return round(T * 1000), "linear(" + ", ".join(f"{s:g}" for s in samples) + ")"

# ---------------------------------------------------------------- helpers
def hx(h): h = h.lstrip("#"); return [int(h[i:i+2], 16) / 255 for i in (0, 2, 4)], (int(h[6:8], 16) / 255 if len(h) == 8 else 1)
def lum(h):
    rgb, _ = hx(h); rgb = [x / 12.92 if x <= 0.04045 else ((x + .055) / 1.055) ** 2.4 for x in rgb]
    return .2126 * rgb[0] + .7152 * rgb[1] + .0722 * rgb[2]
def cr(a, b): a, b = lum(a), lum(b); return (max(a, b) + .05) / (min(a, b) + .05)
cmap = {n: (a, b) for n, a, b, _ in C}
def res(v, i):
    while v.startswith("{"): v = cmap[v[1:-1]][i]
    return v
def dtcg_color(h):
    if h.startswith("{"): return h
    rgb, a = hx(h); o = {"colorSpace": "srgb", "components": [round(x, 4) for x in rgb], "hex": h[:7].lower()}
    if a != 1: o["alpha"] = round(a, 3)
    return o

# ---------------------------------------------------------------- DTCG source of truth
MODE_EXT = "app.northstar.modes"
d = {"$schema": "https://www.designtokens.org/schemas/2025.10/format.json",
     "$description": "Northstar design tokens. Single source of truth for Android (Compose) and macOS (Svelte). Default mode = night; daylight values live in $extensions['app.northstar.modes'].",
     "color": {"$type": "color"}, "font": {}, "typography": {"$type": "typography"},
     "space": {"$type": "dimension"}, "size": {"$type": "dimension"}, "radius": {"$type": "dimension"},
     "shadow": {"$type": "shadow"}, "opacity": {"$type": "number"},
     "duration": {"$type": "duration"}, "easing": {"$type": "cubicBezier"}, "spring": {}}
for n, a, b, u in C:
    d["color"][n] = {"$value": dtcg_color(a), "$description": u, "$extensions": {MODE_EXT: {"daylight": dtcg_color(b)}}}
d["font"] = {"$type": "fontFamily", "sans": {"$value": ["Geist", "system-ui", "sans-serif"]},
             "mono": {"$value": ["Geist Mono", "ui-monospace", "monospace"]}}
for grp, lst in (("mobile", TYPE_MOBILE), ("desktop", TYPE_DESKTOP)):
    d["typography"][grp] = {}
    for n, s, lh, w, ls, f, u in lst:
        d["typography"][grp][n] = {"$value": {"fontFamily": "{font." + f + "}", "fontSize": {"value": s, "unit": "px"},
            "fontWeight": w, "letterSpacing": {"value": ls, "unit": "px"}, "lineHeight": round(lh / s, 4)},
            "$description": u + f" ({s}/{lh})"}
for key, lst in (("space", SPACE), ("size", SIZE), ("radius", RADIUS)):
    for n, v, u in lst: d[key][n] = {"$value": {"value": v, "unit": "px"}, "$description": u}
for n, a, b, u in SHADOW:
    d["shadow"][n] = {"$value": a, "$description": u + " (CSS shorthand; generator expands to DTCG shadow objects)",
                      "$extensions": {MODE_EXT: {"daylight": b}}}
for n, v, u in OPACITY: d["opacity"][n] = {"$value": float(v), "$description": u}
for n, v, u in DUR: d["duration"][n] = {"$value": {"value": v, "unit": "ms"}, "$description": u}
for n, v, u in EASE: d["easing"][n] = {"$value": v, "$description": u}
spring_out = []
for n, z, k, u in SPRING:
    ms, lin = spring_curve(z, k)
    spring_out.append((n, z, k, ms, lin, u))
    d["spring"][n] = {"$type": "app.northstar.spring", "$value": {"dampingRatio": z, "stiffness": k},
                      "$description": u, "$extensions": {"app.northstar.css": {"duration": f"{ms}ms", "easing": lin}}}
os.makedirs(f"{REPO}/design/tokens/samples", exist_ok=True)
json.dump(d, open(f"{REPO}/design/tokens/northstar.tokens.json", "w"), indent=2)

# ---------------------------------------------------------------- CSS sample (Svelte)
def css_name(n): return "--ns-" + n
lines = ["/* Northstar — generated from design/tokens/northstar.tokens.json. Do not edit. */",
         "/* Sample output of the build-phase generator (Style Dictionary 5 + custom formats). */", "",
         ":root, [data-theme=\"night\"] {", "  color-scheme: dark;"]
def cval(v): return "var(--ns-" + v[1:-1] + ")" if v.startswith("{") else v.lower()
for n, a, b, u in C: lines.append(f"  {css_name(n)}: {cval(a)};")
for n, a, b, u in SHADOW: lines.append(f"  --ns-{n}: {a};")
lines += ["}", "", "[data-theme=\"daylight\"] {", "  color-scheme: light;"]
for n, a, b, u in C:
    if a != b: lines.append(f"  {css_name(n)}: {cval(b)};")
for n, a, b, u in SHADOW: lines.append(f"  --ns-{n}: {b};")
lines += ["}", "", ":root {"]
lines += [f"  --ns-font-{k}: {v};" for k, v in FAM.items()]
for key, lst in (("", SPACE), ("", SIZE), ("", RADIUS)):
    lines += [f"  --ns-{n}: {v}px;" for n, v, u in lst]
lines += [f"  --ns-{n}: {v};" for n, v, u in OPACITY]
lines += [f"  --ns-dur-{n}: {v}ms;" for n, v, u in DUR]
lines += [f"  --ns-ease-{n}: cubic-bezier({', '.join(str(x) for x in v)});" for n, v, u in EASE]
for n, z, k, ms, lin, u in spring_out:
    lines += [f"  --ns-spring-{n}-dur: {ms}ms;", f"  --ns-spring-{n}: {lin};"]
lines += ["}", "", "/* Desktop density is the default on Mac: */"]
for n, s, lh, w, ls, f, u in TYPE_MOBILE + TYPE_DESKTOP:
    lines.append(f".ns-text-{n} {{ font: {w} {s}px/{lh}px var(--ns-font-{f}); letter-spacing: {ls}px; }}")
lines += ["", "@media (prefers-reduced-motion: reduce) {", "  :root { --ns-dur-fast: 0ms; --ns-dur-base: 0ms; --ns-dur-slow: 120ms; --ns-dur-deliberate: 0ms; }", "}"]
open(f"{REPO}/design/tokens/samples/tokens.css", "w").write("\n".join(lines) + "\n")

# ---------------------------------------------------------------- Kotlin sample (Compose)
def kc(h):
    rgb, a = hx(h); return "Color(0x%02X%02X%02X%02X)" % (round(a * 255), *[round(x * 255) for x in rgb])
def camel(n): p = n.replace("-", " ").split(); return p[0] + "".join(x.capitalize() for x in p[1:])
k = ["// Northstar — generated from design/tokens/northstar.tokens.json. Do not edit.",
     "// Sample output of the build-phase generator.", "package app.northstar.design.tokens", "",
     "import androidx.compose.animation.core.CubicBezierEasing",
     "import androidx.compose.animation.core.spring",
     "import androidx.compose.runtime.Immutable", "import androidx.compose.ui.graphics.Color",
     "import androidx.compose.ui.text.TextStyle", "import androidx.compose.ui.text.font.FontWeight",
     "import androidx.compose.ui.unit.dp", "import androidx.compose.ui.unit.sp", "",
     "@Immutable", "data class NorthstarColors("]
k += [f"    val {camel(n)}: Color," for n, a, b, u in C] + [")", ""]
for mode, i in (("Night", 0), ("Daylight", 1)):
    k.append(f"val {mode}Colors = NorthstarColors(")
    k += [f"    {camel(n)} = {kc(res((a, b)[i], i))}," for n, a, b, u in C]
    k += [")", ""]
k += ["object NsSpace {"] + [f"    val {camel(n).replace('space','s').replace('S','s',1) if False else camel(n)} = {v}.dp" for n, v, u in SPACE] + ["}", ""]
k += ["object NsSize {"] + [f"    val {camel(n)} = {v}.dp" for n, v, u in SIZE] + ["}", ""]
k += ["object NsRadius {"] + [f"    val {camel(n)} = {v}.dp" for n, v, u in RADIUS] + ["}", ""]
k += ["object NsType {"]
for n, s, lh, w, ls, f, u in TYPE_MOBILE:
    fam = "GeistMono" if f == "mono" else "Geist"
    k.append(f"    val {camel(n)} = TextStyle(fontFamily = {fam}, fontSize = {s}.sp, lineHeight = {lh}.sp, fontWeight = FontWeight({w}), letterSpacing = {ls}.sp)")
k += ["}", "", "object NsMotion {"]
k += [f"    const val {camel(n)}Ms = {v}" for n, v, u in DUR]
k += [f"    val {camel(n)} = CubicBezierEasing({'f, '.join(str(x) for x in v)}f)" for n, v, u in EASE]
k += [f"    fun <T> {camel(n)}Spring() = spring<T>(dampingRatio = {z}f, stiffness = {k_}f)" for n, z, k_, ms, lin, u in spring_out]
k += ["}"]
open(f"{REPO}/design/tokens/samples/NorthstarTokens.kt", "w").write("\n".join(k) + "\n")

# ---------------------------------------------------------------- Design System artifact tokens.json
t = {"name": "Northstar", "version": 1,
     "color": {"themes": [{"id": "night", "name": "Night"}, {"id": "daylight", "name": "Daylight"}], "tokens": []},
     "type": {"fonts": [], "families": FAM, "groups": []},
     "spacing": {"tokens": []}, "radius": {"tokens": []}, "shadow": {"tokens": []}, "size": {"tokens": []},
     "opacity": {"tokens": []}, "duration": {"tokens": []}, "easing": {"tokens": []}}
for n, a, b, u in C:
    t["color"]["tokens"].append({"name": n, "value": {"night": a.lower(), "daylight": b.lower()}, "usage": u})
for gname, lst in (("Android (comfortable)", TYPE_MOBILE), ("Mac (compact)", TYPE_DESKTOP)):
    t["type"]["groups"].append({"name": gname, "family": "sans", "styles": [
        {"name": n, "family": f, "fontSize": f"{s}px", "lineHeight": f"{lh}px", "fontWeight": w,
         "letterSpacing": f"{ls}px", "usage": u} for n, s, lh, w, ls, f, u in lst]})
t["spacing"]["tokens"] = [{"name": n, "value": f"{v}px", "usage": u} for n, v, u in SPACE]
t["size"]["tokens"] = [{"name": n, "value": f"{v}px", "usage": u} for n, v, u in SIZE]
t["radius"]["tokens"] = [{"name": n, "value": f"{v}px", "usage": u} for n, v, u in RADIUS]
t["shadow"]["tokens"] = [{"name": n, "value": {"night": a, "daylight": b}, "usage": u} for n, a, b, u in SHADOW]
t["opacity"]["tokens"] = [{"name": n, "value": v, "usage": u} for n, v, u in OPACITY]
t["duration"]["tokens"] = [{"name": "dur-" + n, "value": f"{v}ms", "usage": u} for n, v, u in DUR] + \
    [{"name": "spring-" + n + "-dur", "value": f"{ms}ms", "usage": f"CSS duration for the {n} spring (damping {z}, stiffness {k_}). {u}"} for n, z, k_, ms, lin, u in spring_out]
t["easing"]["tokens"] = [{"name": "ease-" + n, "value": f"cubic-bezier({', '.join(str(x) for x in v)})", "usage": u} for n, v, u in EASE]
os.makedirs(f"{DS}/project", exist_ok=True)
json.dump(t, open(f"{DS}/project/tokens.json", "w"), indent=2)

# tokens.css in the page's compiled layout (first file only; the page owns it after a save)
L = ["/* Northstar — generated from tokens.json */", ':root, [data-theme="night"] {']
L += [f"  --{n}: {cval(a).replace('--ns-','--')};" for n, a, b, u in C] + [f"  --{n}: {a};" for n, a, b, u in SHADOW] + ["}", '[data-theme="daylight"] {']
L += [f"  --{n}: {cval(b).replace('--ns-','--')};" for n, a, b, u in C] + [f"  --{n}: {b};" for n, a, b, u in SHADOW] + ["}", ":root {"]
L += [f"  --{n}: {v}px;" for n, v, u in SPACE + RADIUS + SIZE]
L += [f"  --{n}: {v};" for n, v, u in OPACITY]
L += [f"  --dur-{n}: {v}ms;" for n, v, u in DUR] + [f"  --spring-{n}-dur: {ms}ms;" for n, z, k_, ms, lin, u in spring_out]
L += [f"  --ease-{n}: cubic-bezier({', '.join(str(x) for x in v)});" for n, v, u in EASE]
L += [f"  --font-{kk}: {v};" for kk, v in FAM.items()] + ["}"]
for n, s, lh, w, ls, f, u in TYPE_MOBILE + TYPE_DESKTOP:
    L.append(f".{n} {{ font-family: var(--font-{f}); font-size: {s}px; line-height: {lh}px; font-weight: {w}; letter-spacing: {ls}px; }}")
open(f"{DS}/project/tokens.css", "w").write("\n".join(L) + "\n")
json.dump({n: lin for n, z, k_, ms, lin, u in spring_out}, open(f"{DS}/springs.json", "w"))

# ---------------------------------------------------------------- contrast report
pairs = [("text", g) for g in ("canvas", "surface", "raised", "overlay")] + \
        [("text-secondary", g) for g in ("canvas", "surface", "raised", "overlay")] + \
        [("text-tertiary", g) for g in ("canvas", "surface", "raised")] + \
        [("accent-ink", g) for g in ("canvas", "surface", "raised", "accent-soft")] + \
        [("on-accent", "accent"), ("on-accent", "accent-pressed"), ("danger", "canvas"), ("danger", "surface"), ("danger", "danger-soft"),
         ("info", "canvas"), ("info", "info-soft"), ("priority-2", "canvas"), ("priority-3", "surface"),
         ("focus-ring", "canvas"), ("focus-ring", "surface"), ("line-strong", "canvas"), ("text", "accent-soft")] + \
        [(p, "canvas") for p in [n for n, *_ in C if n.startswith("project-")]]
fails = 0
for mode, i in (("night", 0), ("daylight", 1)):
    print(f"== {mode}")
    for a, b in pairs:
        fa, fb = res(cmap[a][i], i), res(cmap[b][i], i)
        r = cr(fa[:7], fb[:7]); need = 3 if a in ("focus-ring", "line-strong") or a.startswith("project-") else 4.5
        flag = "" if r >= need else "  <-- FAIL"
        fails += bool(flag)
        print(f"  {a:15s} on {b:15s} {r:5.2f}{flag}")
for n, z, k_, ms, lin, u in spring_out: print(n, ms, "ms")
print("FAILS", fails)
