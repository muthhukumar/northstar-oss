/** The rows being dragged, shared by rows, groups, the sidebar, board columns and calendar days. */
class Drag {
  ids = $state<string[] | null>(null)
}
export const drag = new Drag()
export const DRAG_TYPE = 'application/x-northstar-tasks'
