/** Shared chrome state: one context menu and one dialog at a time. */
export interface MenuItem {
  label?: string
  icon?: string
  kbd?: string
  danger?: boolean
  disabled?: boolean
  sep?: boolean
  checked?: boolean
  run?: () => unknown
}

class Ui {
  menu = $state<{ x: number; y: number; items: MenuItem[] } | null>(null)
  dialog = $state<Dialog | null>(null)

  openMenu(e: MouseEvent | { x: number; y: number }, items: MenuItem[]) {
    const x = 'clientX' in e ? e.clientX : e.x
    const y = 'clientY' in e ? e.clientY : e.y
    const h = items.reduce((s, i) => s + (i.sep ? 9 : 30), 10)
    this.menu = { x: Math.min(x, window.innerWidth - 236), y: Math.max(8, Math.min(y, window.innerHeight - h - 8)), items }
  }

  /** Opens a menu under a button. */
  menuAt(el: HTMLElement, items: MenuItem[]) {
    const r = el.getBoundingClientRect()
    this.openMenu({ x: r.left, y: r.bottom + 4 }, items)
  }

  open(d: Dialog) {
    this.menu = null
    this.dialog = d
  }

  close() {
    this.dialog = null
  }
}

export type Dialog =
  | { kind: 'name'; title: string; value: string; placeholder: string; action: string; done: (v: string) => unknown }
  | { kind: 'project'; id: string | null; areaId: string | null }
  | { kind: 'area'; id: string | null }
  | { kind: 'move'; ids: string[] }
  | { kind: 'date'; ids: string[]; title?: string }
  | { kind: 'priority'; ids: string[] }
  | { kind: 'repeat'; id: string }
  | { kind: 'confirm'; title: string; body: string; action: string; danger?: boolean; done: () => unknown }
  | { kind: 'scope'; done: (thisOnly: boolean) => unknown }
  | { kind: 'fill'; projectId: string; sectionId: string }

export const ui = new Ui()
