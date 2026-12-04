<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  AdditiveBlending, BufferAttribute, BufferGeometry, CanvasTexture, Color, DoubleSide,
  EdgesGeometry, Group, IcosahedronGeometry, Line as ThreeLine, LineBasicMaterial, LineSegments, Mesh,
  MeshBasicMaterial, PerspectiveCamera, Points, QuadraticBezierCurve3,
  Scene, ShaderMaterial, Sprite, SpriteMaterial, TorusGeometry, Vector2, Vector3, WebGLRenderer,
} from 'three'
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js'
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js'
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js'
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js'
import { createFrameLoop, prefersReducedMotion } from '@/composables/motion'

/* ============================================================
   登录页三维能量场：设备球壳 + 数据弧线 + 轨道环 + 泛光。
   点云走自定义着色器：法线即球面位置，逐点算方向光，才有明暗交界，
   否则加法混合会把球糊成一个均匀亮环。
   待机冷白低速自转；通电后转青柠、加速、脉冲扩散一次（导 Conduct）。
   ============================================================ */
const props = withDefaults(defineProps<{ energized?: boolean }>(), { energized: false })

const host = ref<HTMLElement | null>(null)

const COLD = '#cfdbe6'
const LIME = '#8ae240'
const BLUE = '#5e94ff'

const VERT = `
  uniform float uSize;
  varying float vLit;
  void main() {
    vec4 mv = modelViewMatrix * vec4(position, 1.0);
    vec3 n = normalize(normalMatrix * normalize(position));
    // 光源固定在相机左上前方：球自转时明暗交界会跟着走，才有体积
    vLit = max(0.0, dot(n, normalize(vec3(-0.42, 0.46, 0.78))));
    gl_PointSize = uSize * (900.0 / max(0.001, -mv.z));
    gl_Position = projectionMatrix * mv;
  }
`

const LINE_VERT = `
  varying float vLit;
  void main() {
    vec4 mv = modelViewMatrix * vec4(position, 1.0);
    vec3 n = normalize(normalMatrix * normalize(position));
    vLit = max(0.0, dot(n, normalize(vec3(-0.42, 0.46, 0.78))));
    gl_Position = projectionMatrix * mv;
  }
`

const LINE_FRAG = `
  uniform vec3 uTint;
  uniform float uOpacity;
  varying float vLit;
  void main() {
    // 背光面几乎隐去，网格只在前半球成形：球才不会像个平铺的线框
    gl_FragColor = vec4(uTint, uOpacity * (0.06 + vLit * 1.12));
  }
`

const FRAG = `
  uniform sampler2D uMap;
  uniform vec3 uTint;
  uniform float uMix;
  uniform float uOpacity;
  varying float vLit;
  void main() {
    vec4 tex = texture2D(uMap, gl_PointCoord);
    if (tex.a < 0.02) discard;
    // 背光面留 0.14 的底，正面拉满：暗部不消失，但明暗差别清楚
    float tone = 0.14 + vLit * 0.95;
    gl_FragColor = vec4(uTint * tone, tex.a * uOpacity);
  }
`

let renderer: WebGLRenderer | null = null
let scene: Scene | null = null
let camera: PerspectiveCamera | null = null
let composer: EffectComposer | null = null
let bloom: UnrealBloomPass | null = null
let coreGlow: Sprite | null = null
let field: Group | null = null

let shell: Points | null = null
let accShell: Points | null = null
let dust: Points | null = null
let wire: LineSegments | null = null
let cage: LineSegments | null = null
let glowTexture: CanvasTexture | null = null
let shellMat: ShaderMaterial | null = null
let accMat: ShaderMaterial | null = null
let dustMat: ShaderMaterial | null = null
const nodes: Sprite[] = []
const rings: Mesh[] = []
const arcs: Array<{ curve: QuadraticBezierCurve3; head: Sprite; speed: number; phase: number }> = []

/* 球壳半径：建模与「屏幕锚点」共用同一个数，别写两遍 */
const SHELL_R = 1.72

const state = { mix: 0, spin: 0, flash: 0, pointer: { x: 0, y: 0 } }

/* ── 柔光贴图：一次生成，点云与精灵共用 ── */
function makeGlow(): CanvasTexture {
  const S = 64
  const c = document.createElement('canvas')
  c.width = S
  c.height = S
  const g = c.getContext('2d')!
  const grad = g.createRadialGradient(S / 2, S / 2, 0, S / 2, S / 2, S / 2)
  grad.addColorStop(0, 'rgba(255,255,255,1)')
  grad.addColorStop(0.18, 'rgba(255,255,255,.9)')
  grad.addColorStop(0.46, 'rgba(255,255,255,.16)')
  grad.addColorStop(1, 'rgba(255,255,255,0)')
  g.fillStyle = grad
  g.fillRect(0, 0, S, S)
  const tex = new CanvasTexture(c)
  tex.needsUpdate = true
  return tex
}

function pointMaterial(tint: string, size: number, opacity: number): ShaderMaterial {
  return new ShaderMaterial({
    uniforms: {
      uMap: { value: glowTexture },
      uTint: { value: new Color(tint) },
      uMix: { value: 0 },
      uSize: { value: size },
      uOpacity: { value: opacity },
    },
    vertexShader: VERT,
    fragmentShader: FRAG,
    transparent: true,
    depthWrite: false,
    blending: AdditiveBlending,
  })
}

function randomOnSphere(r: number, minR = r, maxR = r): Vector3 {
  const theta = Math.random() * Math.PI * 2
  const phi = Math.acos(2 * Math.random() - 1)
  const rad = minR + Math.random() * (maxR - minR)
  return new Vector3(
    Math.sin(phi) * Math.cos(theta) * rad,
    Math.cos(phi) * rad,
    Math.sin(phi) * Math.sin(theta) * rad,
  )
}

/* ── 球壳：斐波那契均布，带壳厚，投影后才有体积而不是一层皮 ── */
function buildShell(r: number, n: number, spread: number, tint: string, size: number, opacity: number) {
  const pos = new Float32Array(n * 3)
  const golden = Math.PI * (3 - Math.sqrt(5))
  for (let i = 0; i < n; i += 1) {
    const y = 1 - (i / (n - 1)) * 2
    const rad = Math.sqrt(Math.max(0, 1 - y * y))
    const th = golden * i
    const shellR = r * (1 - spread + ((i * 0.7548776662) % 1) * spread)
    pos[i * 3] = Math.cos(th) * rad * shellR
    pos[i * 3 + 1] = y * shellR
    pos[i * 3 + 2] = Math.sin(th) * rad * shellR
  }
  const geo = new BufferGeometry()
  geo.setAttribute('position', new BufferAttribute(pos, 3))
  return new Points(geo, pointMaterial(tint, size, opacity))
}

/* ── 尘埃：包住场景的稀疏星尘，提供纵深 ── */
function buildDust(n: number) {
  const pos = new Float32Array(n * 3)
  for (let i = 0; i < n; i += 1) {
    const p = randomOnSphere(1, 2.2, 6.6)
    pos[i * 3] = p.x
    pos[i * 3 + 1] = p.y
    pos[i * 3 + 2] = p.z
  }
  const geo = new BufferGeometry()
  geo.setAttribute('position', new BufferAttribute(pos, 3))
  return new Points(geo, pointMaterial(COLD, 0.02, 0.5))
}

function buildArc(r: number) {
  const a = randomOnSphere(r)
  let b = randomOnSphere(r)
  let guard = 0
  // 两端夹角控制在 40°~80°：跨太大就成了穿过球心的直线，弧线张不开
  while ((a.dot(b) / (r * r) > 0.75 || a.dot(b) / (r * r) < 0.12) && guard++ < 24) b = randomOnSphere(r)
  const mid = a.clone().add(b).multiplyScalar(0.5).normalize().multiplyScalar(r * (1.45 + Math.random() * 0.35))
  const curve = new QuadraticBezierCurve3(a, mid, b)
  return {
    curve,
    head: new Sprite(new SpriteMaterial({
      map: glowTexture,
      color: new Color('#dcffbc'),
      transparent: true,
      blending: AdditiveBlending,
      depthWrite: false,
      opacity: 0.85,
    })),
    speed: 0.1 + Math.random() * 0.14,
    phase: Math.random(),
  }
}

/* ── 经纬网格球：经线 + 纬线，比二十面体边线干净得多 ── */
function buildGridSphere(r: number, meridians: number, parallels: number): BufferGeometry {
  const pts: number[] = []
  const SEG = 64
  for (let m = 0; m < meridians; m += 1) {
    const phi = (m / meridians) * Math.PI * 2
    for (let k = 0; k < SEG; k += 1) {
      const t0 = (k / SEG) * Math.PI * 2
      const t1 = ((k + 1) / SEG) * Math.PI * 2
      const c0 = Math.cos(t0)
      const c1 = Math.cos(t1)
      pts.push(Math.cos(phi) * c0 * r, Math.sin(t0) * r, Math.sin(phi) * c0 * r)
      pts.push(Math.cos(phi) * c1 * r, Math.sin(t1) * r, Math.sin(phi) * c1 * r)
    }
  }
  for (let p = 1; p < parallels; p += 1) {
    const lat = -Math.PI / 2 + (p / parallels) * Math.PI
    const rr = Math.cos(lat) * r
    const y = Math.sin(lat) * r
    for (let k = 0; k < SEG; k += 1) {
      const a0 = (k / SEG) * Math.PI * 2
      const a1 = ((k + 1) / SEG) * Math.PI * 2
      pts.push(Math.cos(a0) * rr, y, Math.sin(a0) * rr)
      pts.push(Math.cos(a1) * rr, y, Math.sin(a1) * rr)
    }
  }
  const geo = new BufferGeometry()
  geo.setAttribute('position', new BufferAttribute(new Float32Array(pts), 3))
  return geo
}

function init() {
  const box = host.value
  if (!box) return
  glowTexture = makeGlow()

  scene = new Scene()
  camera = new PerspectiveCamera(45, 1, 0.1, 100)
  camera.position.set(0, 0, 8.75)

  // 透明底 + screen 混合：背景色交给 CSS，three 只负责发光部分，
  // 避免 composer 链路把 clearColor 多做一次 sRGB 编码、把整页刷成灰雾
  renderer = new WebGLRenderer({ antialias: false, alpha: true, powerPreference: 'high-performance' })
  renderer.setClearColor(0x000000, 0)
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.25))
  box.appendChild(renderer.domElement)
  renderer.domElement.className = 'login-field-canvas'

  field = new Group()
  scene.add(field)

  const R = SHELL_R
  shell = buildShell(R, 1700, 0.06, COLD, 0.029, 0.95)
  accShell = buildShell(R * 1.005, 150, 0.02, '#f0ffe4', 0.05, 0.9)
  dust = buildDust(900)
  field.add(shell, accShell, dust)
  shellMat = shell.material as ShaderMaterial
  accMat = accShell.material as ShaderMaterial
  dustMat = dust.material as ShaderMaterial

  /* 球心辉光：一整块柔光垫在点云底下，暗场里球才不会只剩一把散点 */
  coreGlow = new Sprite(new SpriteMaterial({
    map: glowTexture,
    color: new Color('#9cf06a'),
    transparent: true,
    blending: AdditiveBlending,
    depthWrite: false,
    opacity: 0.05,
  }))
  coreGlow.scale.setScalar(R * 2.5)
  field.add(coreGlow)

  /* 经纬网格球：结构性线条，背半球随光照隐去，前半球才成形 */
  wire = new LineSegments(
    buildGridSphere(R * 1.004, 12, 7),
    new ShaderMaterial({
      uniforms: { uTint: { value: new Color(COLD) }, uOpacity: { value: 0.23 } },
      vertexShader: LINE_VERT,
      fragmentShader: LINE_FRAG,
      transparent: true,
      depthWrite: false,
    }),
  )
  field.add(wire)

  /* 外层多面体骨架：给球一个机械外壳，球体轮廓才不只是「一颗地球」 */
  cage = new LineSegments(
    new EdgesGeometry(new IcosahedronGeometry(R * 1.33, 0)),
    new LineBasicMaterial({ color: new Color(COLD), transparent: true, opacity: 0.085 }),
  )
  cage.rotation.set(0.26, 0.4, 0.12)
  field.add(cage)

  /* 两条大轨道环 */
  for (let i = 0; i < 2; i += 1) {
    const ring = new Mesh(
      new TorusGeometry(R * (1.36 + i * 0.2), 0.0032, 3, 200),
      new MeshBasicMaterial({ color: new Color(COLD), transparent: true, opacity: 0.18 - i * 0.06 }),
    )
    ring.rotation.set(1.15 - i * 0.5, i * 0.6, 0.3 + i * 0.9)
    rings.push(ring)
    field.add(ring)
  }

  /* 数据弧线：球面到球面，弧顶冲到球外，弧上有流动的头点 */
  for (let i = 0; i < 4; i += 1) {
    const arc = buildArc(R)
    const line = new ThreeLine(
      new BufferGeometry().setFromPoints(arc.curve.getPoints(72)),
      new LineBasicMaterial({ color: new Color('#9fe86a'), transparent: true, opacity: 0.22 }),
    )
    field.add(line)
    field.add(arc.head)
    arcs.push(arc)
  }

  /* 球面设备节点：呼吸闪烁的小信标 */
  for (let i = 0; i < 18; i += 1) {
    const s = new Sprite(new SpriteMaterial({
      map: glowTexture,
      color: i % 5 === 0 ? new Color(BLUE) : new Color('#eaffd8'),
      transparent: true,
      blending: AdditiveBlending,
      depthWrite: false,
      opacity: 0.8,
    }))
    s.position.copy(randomOnSphere(R * 1.02))
    s.scale.setScalar(0.06 + Math.random() * 0.035)
    nodes.push(s)
    field.add(s)
  }


  composer = new EffectComposer(renderer)
  composer.addPass(new RenderPass(scene, camera))
  // 阈值抬高、强度收小：只有真正的亮点才泛光，背景不会被糊成一片灰
  bloom = new UnrealBloomPass(new Vector2(1, 1), 0.75, 0.46, 0.36)
  composer.addPass(bloom)
  // 没有 OutputPass 时 composer 输出停在渲染目标里，颜色空间不会被转回 sRGB，
  // 整页会被 gamma 提亮成灰雾（#0a0e10 会显示成 #374146）
  composer.addPass(new OutputPass())

  resize()
  window.addEventListener('resize', resize)
  window.addEventListener('pointermove', onPointer, { passive: true })

  if (prefersReducedMotion()) {
    state.mix = props.energized ? 1 : 0
    applyTone()
    loop.flush()
    return
  }
  loop.start(box)
}

/** 能量核心在页面上的位置与投影半径：父组件拿它当电信号的起点 */
function getAnchor() {
  const box = host.value
  if (!box || !camera || !field) return null
  const w = box.clientWidth
  const h = box.clientHeight
  if (!w || !h) return null
  camera.updateMatrixWorld()
  const origin = new Vector3(field.position.x, field.position.y, 0).project(camera)
  const edge = new Vector3(
    field.position.x + SHELL_R * field.scale.x,
    field.position.y,
    0,
  ).project(camera)
  return {
    x: (origin.x * 0.5 + 0.5) * w,
    y: (-origin.y * 0.5 + 0.5) * h,
    r: Math.abs(edge.x - origin.x) * 0.5 * w,
  }
}

function onPointer(e: PointerEvent) {
  state.pointer.x = (e.clientX / window.innerWidth - 0.5) * 2
  state.pointer.y = (e.clientY / window.innerHeight - 0.5) * 2
}

function resize() {
  const box = host.value
  if (!box || !renderer || !camera || !composer || !field) return
  const w = box.clientWidth
  const h = box.clientHeight
  if (!w || !h) return
  camera.aspect = w / h
  camera.updateProjectionMatrix()
  renderer.setSize(w, h, false)
  renderer.domElement.style.width = '100%'
  renderer.domElement.style.height = '100%'
  composer.setSize(w, h)

  const vh = 2 * Math.tan((camera.fov * Math.PI) / 360) * camera.position.z
  const vw = vh * camera.aspect
  const narrow = w < 760
  field.scale.setScalar(narrow ? 0.62 : 1)
  field.position.x = narrow ? 0 : -vw * 0.2
  // 去掉闸刀后核心独立成主角：整体下沉，让出上方的舞台标签行
  field.position.y = narrow ? 0.12 : -0.08
}

/* ── 颜色语态：冷白 → 青柠，一次插值套到全部材质 ── */
function applyTone() {
  const mix = state.mix
  if (shellMat) {
    shellMat.uniforms.uTint.value.set(COLD).lerp(new Color(LIME), mix)
    shellMat.uniforms.uMix.value = mix
  }
  if (accMat) {
    accMat.uniforms.uOpacity.value = 0.85 + mix * 0.15
  }
  if (dustMat) {
    dustMat.uniforms.uTint.value.set(COLD).lerp(new Color(LIME), mix * 0.6)
  }
  const wireMat = wire?.material as ShaderMaterial | undefined
  if (wireMat) {
    wireMat.uniforms.uTint.value.set(COLD).lerp(new Color(LIME), mix)
    wireMat.uniforms.uOpacity.value = 0.22 + mix * 0.2
  }
  if (cage) {
    const m = cage.material as LineBasicMaterial
    m.color.set(COLD).lerp(new Color(LIME), mix)
    m.opacity = 0.08 + mix * 0.14
  }
  for (const ring of rings) {
    const m = ring.material as MeshBasicMaterial
    m.color.set(COLD).lerp(new Color(LIME), mix)
  }
  if (coreGlow) {
    ;(coreGlow.material as SpriteMaterial).opacity = 0.048 + mix * 0.115
    coreGlow.scale.setScalar(4.3 * (1 + mix * 0.08))
  }
  // 通电那一下整场泛光冲高再回落：比扩散圆环干净
  if (bloom) bloom.strength = 0.62 + mix * 0.26 + state.flash * 0.95
}

function render(dt: number, t: number) {
  if (!renderer || !scene || !camera || !composer || !field) return

  state.mix += (Number(props.energized) - state.mix) * (1 - Math.exp(-dt * 3.4))
  state.spin += dt * (0.06 + state.mix * 0.16)
  state.flash *= Math.exp(-dt * 3.4)
  applyTone()

  field.rotation.y = state.spin + state.pointer.x * 0.1
  field.rotation.x = state.pointer.y * 0.055
  if (shell) shell.rotation.y = -state.spin * 0.35
  if (accShell) accShell.rotation.y = -state.spin * 0.5
  if (dust) dust.rotation.y = -state.spin * 0.14
  if (wire) wire.rotation.y = state.spin * 0.26
  if (cage) {
    cage.rotation.y = 0.4 - state.spin * 0.17
    cage.rotation.z = 0.12 + state.spin * 0.05
  }

  rings[0].rotation.z += dt * 0.045
  rings[1].rotation.z -= dt * 0.03

  for (let i = 0; i < nodes.length; i += 1) {
    const s = nodes[i]
    const pulse = 0.72 + 0.28 * Math.sin(t * (1.1 + (i % 5) * 0.23) + i)
    s.scale.setScalar((0.06 + (i % 7) * 0.005) * pulse * (1 + state.mix * 0.2))
  }

  for (const arc of arcs) {
    const u = (t * arc.speed + arc.phase) % 1
    arc.head.position.copy(arc.curve.getPointAt(u))
    const r = 0.1 + Math.sin(u * Math.PI) * 0.075
    arc.head.scale.setScalar(r * (0.8 + state.mix * 0.5))
  }


  composer.render()
}

const loop = createFrameLoop((dt, t) => render(dt, t))

watch(() => props.energized, (on) => {
  if (!on) return
  state.flash = 1
  if (prefersReducedMotion()) {
    state.mix = 1
    applyTone()
    loop.flush()
  }
})

defineExpose({ getAnchor })

onMounted(init)

onBeforeUnmount(() => {
  loop.stop()
  window.removeEventListener('resize', resize)
  window.removeEventListener('pointermove', onPointer)
  scene?.traverse((obj) => {
    const anyObj = obj as unknown as { geometry?: BufferGeometry; material?: unknown }
    anyObj.geometry?.dispose()
    const mat = anyObj.material as { dispose?: () => void } | undefined
    mat?.dispose?.()
  })
  glowTexture?.dispose()
  composer?.dispose()
  renderer?.dispose()
  if (renderer?.domElement.parentElement) renderer.domElement.parentElement.removeChild(renderer.domElement)
})
</script>

<template>
  <div ref="host" class="login-field" aria-hidden="true" />
</template>
