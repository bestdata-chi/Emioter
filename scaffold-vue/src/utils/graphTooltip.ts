interface Bounds { left: number; right: number; top: number; bottom: number }
interface Size { width: number; height: number }

export function placeGraphTooltip(anchor: Bounds, surface: Bounds, card: Size): { left: number; top: number } {
  const margin = 12
  const gap = 10
  const clamp = (value: number, max: number) => Math.min(Math.max(value, margin), Math.max(margin, max))
  const top = clamp((anchor.top + anchor.bottom) / 2 - surface.top - card.height / 2, surface.bottom - surface.top - card.height - margin)

  if (surface.right - anchor.right >= card.width + gap + margin) {
    return { left: anchor.right + gap - surface.left, top }
  }
  if (anchor.left - surface.left >= card.width + gap + margin) {
    return { left: anchor.left - gap - card.width - surface.left, top }
  }

  const left = clamp((anchor.left + anchor.right) / 2 - surface.left - card.width / 2, surface.right - surface.left - card.width - margin)
  const below = surface.bottom - anchor.bottom >= card.height + gap + margin
  return {
    left,
    top: clamp((below ? anchor.bottom + gap : anchor.top - gap - card.height) - surface.top, surface.bottom - surface.top - card.height - margin),
  }
}
