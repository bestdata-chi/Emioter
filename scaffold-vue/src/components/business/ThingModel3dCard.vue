<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { WorkbenchRow } from '@/api'

type Tone = 'ok' | 'warn' | 'bad' | 'off' | 'ref'
interface Attribute { label: string; value: string; unit: string; state: Tone }

const props = defineProps<{
  row: WorkbenchRow | null
  attributes: Attribute[]
}>()

const canvas = ref<HTMLCanvasElement | null>(null)
const reduce = matchMedia('(prefers-reduced-motion: reduce)')
const ANCHORS = [{ x: -70, y: 50, z: 20 }, { x: 100, y: 80, z: 8 }, { x: 4, y: 28, z: 104 }]
let width = 0
let height = 0
let angle = -0.62
let phase = 0
let swing = 0
let visible = true
let raf = 0
let observer: ResizeObserver | null = null

function triple(name: string) {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim()
}
function stateColor(state: Tone, pal: Record<string, string>) {
  if (state === 'bad') return pal.danger
  if (state === 'warn') return pal.sand
  if (state === 'ref' || state === 'off') return pal.ink
  return pal.lime
}
function kind(category: string) {
  if (/水位|水深|water/i.test(category)) return '水位'
  if (/流量|flow/i.test(category)) return '流量'
  if (/流速|velocity|speed/i.test(category)) return '流速'
  if (/内部位移|测斜|incline/i.test(category)) return '内部位移'
  if (/表面位移|gnss|位移/i.test(category)) return '表面位移'
  return '通用'
}

function project(x: number, y: number, z: number, cx: number, cy: number, s: number) {
  const ca = Math.cos(angle)
  const sa = Math.sin(angle)
  const rx = x * ca - z * sa
  const rz = x * sa + z * ca
  return { x: cx + (rx - rz) * 0.866 * s, y: cy + (rx + rz) * 0.5 * s - y * s }
}
function quad(ctx: CanvasRenderingContext2D, pts: Array<{ x: number; y: number }>, fill: string, stroke: string) {
  ctx.beginPath()
  pts.forEach((p, i) => (i ? ctx.lineTo(p.x, p.y) : ctx.moveTo(p.x, p.y)))
  ctx.closePath()
  ctx.fillStyle = fill
  ctx.fill()
  ctx.strokeStyle = stroke
  ctx.lineWidth = 0.7
  ctx.stroke()
}
function box(ctx: CanvasRenderingContext2D, cx: number, cy: number, s: number,
  x0: number, x1: number, y0: number, y1: number, z0: number, z1: number,
  fill: { top: string; side: string; side2: string }, edge: string) {
  const a = project(x0, y1, z0, cx, cy, s)
  const b = project(x1, y1, z0, cx, cy, s)
  const c = project(x1, y1, z1, cx, cy, s)
  const d = project(x0, y1, z1, cx, cy, s)
  const a2 = project(x0, y0, z0, cx, cy, s)
  const b2 = project(x1, y0, z0, cx, cy, s)
  const c2 = project(x1, y0, z1, cx, cy, s)
  const d2 = project(x0, y0, z1, cx, cy, s)
  quad(ctx, [a, b, c, d], fill.top, edge)
  quad(ctx, [d, c, c2, d2], fill.side2, edge)
  quad(ctx, [b, b2, c2, c], fill.side, edge)
}

function drawDevice(ctx: CanvasRenderingContext2D, cx: number, cy: number, s: number,
  pal: Record<string, string>, edge: string, tone: Tone) {
  const ink = pal.ink
  const blue = pal.blue
  const danger = pal.danger
  // 未上报时设备本体保持可辨的主色，状态仍由属性牌与状态词表达
  const col = tone === 'off' ? pal.blue : stateColor(tone, pal)
  const solid = { top: `rgba(${ink},.30)`, side: `rgba(${ink},.26)`, side2: `rgba(${ink},.22)` }
  box(ctx, cx, cy, s, -72, 72, 0, 8, -52, 52, solid, edge)
  switch (kind(props.row?.category ?? '')) {
    case '水位':
      box(ctx, cx, cy, s, -72, 72, 8, 22, -52, 2,
        { top: `rgba(${blue},.28)`, side: `rgba(${blue},.18)`, side2: `rgba(${blue},.14)` }, `rgba(${blue},.3)`)
      box(ctx, cx, cy, s, -5, 5, 8, 98, -5, 5, solid, edge)
      for (let i = 0; i < 6; i += 1) {
        const yy = 32 + i * 10
        const a = project(-5, yy, -5, cx, cy, s)
        const b = project(12, yy, -5, cx, cy, s)
        ctx.beginPath()
        ctx.moveTo(a.x, a.y)
        ctx.lineTo(b.x, b.y)
        ctx.strokeStyle = `rgba(${pal.paper},.85)`
        ctx.lineWidth = 1
        ctx.stroke()
      }
      {
        const f = project(26, 24, -22, cx, cy, s)
        ctx.beginPath()
        ctx.arc(f.x, f.y, 6, 0, 7)
        ctx.fillStyle = `rgba(${col},.95)`
        ctx.fill()
      }
      break
    case '流量':
      box(ctx, cx, cy, s, -58, 58, 22, 46, -14, 14, solid, edge)
      box(ctx, cx, cy, s, -14, 14, 46, 70, -12, 12,
        { top: `rgba(${ink},.34)`, side: `rgba(${ink},.28)`, side2: `rgba(${ink},.24)` }, edge)
      {
        const c = project(0, 34, 0, cx, cy, s)
        ctx.save()
        ctx.translate(c.x, c.y)
        for (let i = 0; i < 4; i += 1) {
          ctx.beginPath()
          ctx.ellipse(0, 0, 18, 4, 0, 0, 7)
          ctx.fillStyle = `rgba(${col},.82)`
          ctx.fill()
          ctx.rotate(Math.PI / 4)
        }
        ctx.restore()
      }
      break
    case '流速':
      box(ctx, cx, cy, s, -5, 5, 8, 92, -5, 5, solid, edge)
      {
        const c = project(0, 76, 0, cx, cy, s)
        ctx.save()
        ctx.translate(c.x, c.y)
        for (let i = 0; i < 3; i += 1) {
          const a = (i * 2 * Math.PI) / 3 + phase * 0.14
          ctx.beginPath()
          ctx.ellipse(Math.cos(a) * 14, Math.sin(a) * 6, 9, 3, a, 0, 7)
          ctx.fillStyle = `rgba(${col},.88)`
          ctx.fill()
        }
        ctx.restore()
      }
      break
    case '内部位移':
      box(ctx, cx, cy, s, -10, 10, 8, 96, -10, 10,
        { top: `rgba(${pal.paper},.32)`, side: `rgba(${ink},.2)`, side2: `rgba(${ink},.16)` }, edge)
      ctx.beginPath()
      for (let i = 0; i <= 8; i += 1) {
        const q = project(Math.sin(i * 0.72) * 11, 94 - i * 10, 0, cx, cy, s)
        if (i) ctx.lineTo(q.x, q.y)
        else ctx.moveTo(q.x, q.y)
      }
      ctx.strokeStyle = `rgba(${danger},.95)`
      ctx.lineWidth = 2.2
      ctx.stroke()
      break
    case '表面位移':
      ctx.strokeStyle = `rgba(${ink},.6)`
      ctx.lineWidth = 1.6
      ;[[-34, 20], [34, 20], [0, -34]].forEach(p => {
        const q = project(p[0], 8, p[1], cx, cy, s)
        const t = project(0, 80, 0, cx, cy, s)
        ctx.beginPath()
        ctx.moveTo(q.x, q.y)
        ctx.lineTo(t.x, t.y)
        ctx.stroke()
      })
      {
        const t = project(0, 80, 0, cx, cy, s)
        ctx.beginPath()
        ctx.ellipse(t.x, t.y, 15, 5, 0, 0, 7)
        ctx.fillStyle = `rgba(${ink},.68)`
        ctx.fill()
        ctx.beginPath()
        ctx.moveTo(t.x, t.y - 3)
        ctx.lineTo(t.x, t.y - 16)
        ctx.strokeStyle = `rgba(${col},1)`
        ctx.lineWidth = 2
        ctx.stroke()
        const b = project(0, 8, 0, cx, cy, s)
        ctx.beginPath()
        ctx.arc(b.x, b.y, 4, 0, 7)
        ctx.fillStyle = `rgba(${blue},.9)`
        ctx.fill()
      }
      break
    default:
      box(ctx, cx, cy, s, -5, 5, 8, 78, -5, 5, solid, edge)
      box(ctx, cx, cy, s, -22, 22, 78, 100, -16, 16,
        { top: `rgba(${ink},.34)`, side: `rgba(${ink},.28)`, side2: `rgba(${ink},.24)` }, edge)
      {
        const t = project(0, 104, 0, cx, cy, s)
        ctx.beginPath()
        ctx.arc(t.x, t.y, 5, 0, 7)
        ctx.fillStyle = `rgba(${col},.95)`
        ctx.fill()
      }
  }
}

function draw() {
  const el = canvas.value
  if (!el || !width || !visible) return
  const ctx = el.getContext('2d')
  if (!ctx) return
  const dpr = el.width / width
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  ctx.clearRect(0, 0, width, height)
  const pal = {
    ink: triple('--graph-ink'), paper: triple('--graph-paper'), blue: triple('--graph-accent'),
    lime: triple('--graph-lime'), danger: triple('--graph-danger'), sand: triple('--graph-1'),
  }
  const cx = width / 2
  const cy = height / 2 + 30
  const s = Math.min(width / 215, height / 175) * 1.02
  const edge = `rgba(${pal.ink},.13)`
  drawDevice(ctx, cx, cy, s, pal, edge, props.row?.field.state ?? 'off')
  const dev = project(0, 52, 0, cx, cy, s)
  const font = getComputedStyle(document.body).fontFamily
  props.attributes.slice(0, 3).forEach((attribute, i) => {
    const anchor = project(ANCHORS[i].x, ANCHORS[i].y, ANCHORS[i].z, cx, cy, s)
    const col = stateColor(attribute.state, pal)
    ctx.setLineDash([2, 2])
    ctx.beginPath()
    ctx.moveTo(anchor.x, anchor.y)
    ctx.lineTo(dev.x, dev.y)
    ctx.strokeStyle = `rgba(${col},.42)`
    ctx.lineWidth = 1
    ctx.stroke()
    ctx.setLineDash([])
    const w = 80
    const h = 32
    const x = Math.max(3, Math.min(width - w - 3, anchor.x - w / 2))
    const y = Math.max(3, Math.min(height - h - 3, anchor.y - h / 2))
    ctx.beginPath()
    ctx.roundRect(x, y, w, h, 6)
    ctx.fillStyle = `rgba(${pal.paper},.95)`
    ctx.fill()
    ctx.strokeStyle = `rgba(${col},.5)`
    ctx.lineWidth = 1
    ctx.stroke()
    ctx.beginPath()
    ctx.arc(x + 9, y + 9, 2.4, 0, 7)
    ctx.fillStyle = `rgba(${col},1)`
    ctx.fill()
    ctx.font = `9px ${font}`
    ctx.fillStyle = `rgba(${pal.ink},.62)`
    ctx.textAlign = 'left'
    ctx.fillText(attribute.label, x + 15, y + 12)
    ctx.font = `600 12px ${font}`
    ctx.fillStyle = `rgba(${col},1)`
    ctx.fillText(attribute.value, x + 7, y + 25)
    ctx.font = `9px ${font}`
    ctx.fillStyle = `rgba(${pal.ink},.5)`
    ctx.fillText(attribute.unit, x + 11 + ctx.measureText(attribute.value).width, y + 25)
  })
}

function resize() {
  const el = canvas.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const dpr = Math.min(devicePixelRatio || 1, 2)
  el.width = Math.max(1, Math.round(rect.width * dpr))
  el.height = Math.max(1, Math.round(rect.height * dpr))
  width = rect.width
  height = rect.height
  draw()
}
function loop() {
  if (!reduce.matches) {
    swing += 0.011
    angle = -0.62 + Math.sin(swing) * 0.26
  }
  phase += 0.02
  draw()
  raf = requestAnimationFrame(loop)
}
function onKey(event: KeyboardEvent) {
  if (event.key !== 'ArrowRight' && event.key !== 'ArrowDown' && event.key !== 'ArrowLeft' && event.key !== 'ArrowUp') return
  event.preventDefault()
  swing += event.key === 'ArrowRight' || event.key === 'ArrowDown' ? 0.3 : -0.3
  angle = -0.62 + Math.sin(swing) * 0.26
  draw()
}
function onVisibility() {
  visible = !document.hidden
  if (visible) draw()
}

watch(() => [props.row, props.attributes], draw)
onMounted(() => {
  resize()
  if (canvas.value) {
    observer = new ResizeObserver(resize)
    observer.observe(canvas.value)
  }
  document.addEventListener('visibilitychange', onVisibility)
  raf = requestAnimationFrame(loop)
})
onBeforeUnmount(() => {
  cancelAnimationFrame(raf)
  observer?.disconnect()
  document.removeEventListener('visibilitychange', onVisibility)
})
</script>

<template>
  <div class="tm3d-card">
    <div class="tm3d-stage">
      <canvas ref="canvas" tabindex="0" aria-label="设备物模型三维示意，显示当前设备各项物模型属性实时读数" @keydown="onKey" />
      <div class="tm3d-readout">
        <div class="tm3d-cap">当前设备 · {{ kind(row?.category ?? '') }}</div>
        <div class="tm3d-name">{{ row?.deviceName || '未选择设备' }}</div>
      </div>
    </div>
    <div class="tm3d-props">
      <div v-for="item in attributes" :key="item.label" class="tm3d-prop">
        <span class="tm3d-dot" :class="item.state" />
        <span class="tm3d-key">{{ item.label }}</span>
        <strong class="tm3d-value" :class="item.state">{{ item.value }}</strong>
        <span class="tm3d-unit">{{ item.unit }}</span>
      </div>
      <p v-if="!attributes.length" class="tm3d-empty">该设备暂无数值型物模型属性</p>
    </div>
    <div class="tm3d-foot">
      <span class="tm3d-dot" :class="row?.field.state ?? 'off'" />
      <span>{{ row ? `${row.deviceCode} · ${row.location || row.groupName || '未填安装位置'}` : '点击左侧测点查看物模型' }}</span>
    </div>
  </div>
</template>

<style scoped>
.tm3d-card { min-width: 0; }
.tm3d-stage { position: relative; height: 262px; background: var(--stage); border-bottom: 1px solid var(--line); overflow: hidden; }
.tm3d-stage canvas { position: absolute; left: 0; top: 0; width: 100%; height: 100%; display: block; touch-action: none; }
.tm3d-stage canvas:focus-visible { outline: 2px solid var(--focus); outline-offset: -2px; }
.tm3d-readout { position: absolute; left: 12px; top: 11px; z-index: 2; background: var(--plate-bg); color: var(--plate-ink); border-radius: 9px; padding: 8px 11px; box-shadow: var(--e3); pointer-events: none; min-width: 118px; max-width: calc(100% - 24px); }
.tm3d-cap { font-size: 10px; letter-spacing: .08em; color: var(--plate-soft); }
.tm3d-name { margin-top: 2px; font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tm3d-props { padding: 11px 14px 4px; display: flex; flex-direction: column; gap: 7px; }
.tm3d-prop { display: flex; align-items: center; gap: 9px; min-width: 0; }
.tm3d-dot { width: 7px; height: 7px; border-radius: 2px; flex: 0 0 7px; background: var(--leaf-text); }
.tm3d-dot.warn { background: var(--sand); }
.tm3d-dot.bad { background: var(--red); }
.tm3d-dot.off, .tm3d-dot.ref { background: var(--ink-faint); }
.tm3d-key { font-size: 12px; color: var(--ink-muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tm3d-value { margin-left: auto; font-family: var(--font-mono); font-size: 13px; font-weight: 600; color: var(--leaf-text); }
.tm3d-value.warn { color: var(--sand-text); }
.tm3d-value.bad { color: var(--red-text); }
.tm3d-value.off, .tm3d-value.ref { color: var(--ink-faint); }
.tm3d-unit { font-size: 10px; color: var(--ink-faint); min-width: 34px; }
.tm3d-empty { margin: 0; font-size: 12px; color: var(--ink-faint); }
.tm3d-foot { display: flex; align-items: center; gap: 8px; padding: 8px 14px; font-size: 11px; color: var(--ink-faint); border-top: 1px solid var(--line); margin-top: 8px; }
.tm3d-foot span:last-child { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tm3d-foot .tm3d-dot { border-radius: 50%; }
@media (prefers-reduced-motion: reduce) { .tm3d-foot .tm3d-dot { animation: none; } }
</style>
