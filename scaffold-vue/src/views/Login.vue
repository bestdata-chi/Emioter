<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import Button from '@/components/ui/Button.vue'
import Field from '@/components/ui/Field.vue'
import TextInput from '@/components/ui/TextInput.vue'
import Checkbox from '@/components/ui/Checkbox.vue'
import { ApiError, authApi, portalApi } from '@/api'
import LoginField from '@/components/LoginField.vue'
import { login } from '@/composables/auth'
import { EASE, gsap, motionSkipped, trackGlow } from '@/composables/motion'
import { required, validate } from '@/utils/validate'
import { APP } from '@/data'

const router = useRouter()
const route = useRoute()

const form = reactive({ username: '', password: '', captcha: '' })
const errors = ref<Partial<Record<keyof typeof form, string>>>({})
const remember = ref(true)
const submitting = ref(false)
const formError = ref('')
const captchaCode = ref('')
const captchaUuid = ref('')
const captchaLoading = ref(false)
const root = ref<HTMLElement | null>(null)
const card = ref<HTMLElement | null>(null)
const succeeded = ref(false)

/* ── 左半区：实时时钟与服务健康 ── */
const now = ref(new Date())
const health = ref<{ ok: boolean; latency: number | null }>({ ok: false, latency: null })
const clock = computed(() => now.value.toTimeString().slice(0, 8))
const dateLine = computed(() => {
  const d = now.value
  return `${d.getFullYear()}.${String(d.getMonth() + 1).padStart(2, '0')}.${String(d.getDate()).padStart(2, '0')} · ${'SUN MON TUE WED THU FRI SAT'.split(' ')[d.getDay()]}`
})
let clockTimer = 0

/* ── 右下沉底的网关信道读数：纯氛围，模拟链路吞吐 ── */
const channels = ref([12.4, 9.8, 7.1, 3.6])
let rateTimer = 0
function jitterRates() {
  channels.value = channels.value.map((v) => {
    const next = v + (Math.random() - 0.48) * 1.8
    return Math.min(24, Math.max(1.2, next))
  })
}

async function probeHealth() {
  const start = performance.now()
  try {
    const res = await portalApi.health()
    health.value = { ok: res.status === 'UP', latency: Math.round(performance.now() - start) }
  } catch {
    health.value = { ok: false, latency: null }
  }
}

/* ── 登录卡随指针轻倾（≤ 4°），离开回正；只在可悬停设备上启用 ── */
let tiltX: ((v: number) => void) | null = null
let tiltY: ((v: number) => void) | null = null
function onTilt(event: PointerEvent) {
  if (!card.value || !tiltX || !tiltY || motionSkipped()) return
  const r = card.value.getBoundingClientRect()
  const px = (event.clientX - r.left) / r.width - 0.5
  const py = (event.clientY - r.top) / r.height - 0.5
  tiltY(Math.max(-1, Math.min(1, px * 2)) * 4)
  tiltX(Math.max(-1, Math.min(1, py * 2)) * -3)
}
function resetTilt() {
  tiltX?.(0)
  tiltY?.(0)
}

/* ── 登录成功三拍：按钮收拢成圆（放）→ 对勾圆环描出（结）→ 进入外壳 ── */
async function playSuccess() {
  succeeded.value = true
  await nextTick()
  const orb = card.value?.querySelector<HTMLElement>('.success-orb')
  if (!orb || motionSkipped()) return
  const ring = orb.querySelector<SVGCircleElement>('circle')
  const check = orb.querySelector<SVGPathElement>('path')
  await new Promise<void>((resolve) => {
    const tl = gsap.timeline({ onComplete: resolve })
    tl.fromTo(orb, { width: orb.parentElement!.clientWidth }, { width: 46, duration: 0.42, ease: EASE.swap })
    if (ring) tl.fromTo(ring, { strokeDashoffset: 126 }, { strokeDashoffset: 0, duration: 0.5, ease: EASE.reveal }, '-=0.08')
    if (check) tl.fromTo(check, { strokeDashoffset: 24 }, { strokeDashoffset: 0, duration: 0.32, ease: EASE.settle }, '-=0.22')
    tl.to(orb, { scale: 1.06, duration: 0.16, ease: 'power1.out' }).to(orb, { scale: 1, duration: 0.3, ease: EASE.settle })
  })
}

async function refreshCaptcha() {
  captchaLoading.value = true
  try {
    const res = await authApi.captcha()
    captchaUuid.value = res.uuid
    captchaCode.value = res.code
  } catch {
    captchaUuid.value = ''
    captchaCode.value = ''
    formError.value = '无法连接服务，请确认后端已启动'
  } finally {
    captchaLoading.value = false
  }
  form.captcha = ''
}

async function submit() {
  formError.value = ''
  errors.value = validate(form, {
    username: [required('请输入账号')],
    password: [required('请输入密码')],
    captcha: [required('请输入验证码')],
  })
  if (Object.keys(errors.value).length) return
  submitting.value = true
  try {
    await login({ username: form.username.trim(), password: form.password, captcha: form.captcha.trim(), captchaUuid: captchaUuid.value }, remember.value)
    await playSuccess()
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/') ? route.query.redirect : '/'
    const failure = await router.replace(redirect)
    // 进入外壳的导航被取消（如菜单加载期间会话过期）时仍停在登录页：恢复登录按钮
    if (failure || router.currentRoute.value.name === 'login') succeeded.value = false
  } catch (error) {
    succeeded.value = false
    formError.value = error instanceof ApiError ? error.message : '登录失败，请稍后重试'
    await refreshCaptcha()
  } finally {
    submitting.value = false
  }
}

/* ============================================================
   点亮链路：鼠标左键点一下画面（Charge）→ 能量场通电（Discharge）
   → 一条电信号从能量核心飞向右卡的接收端口（Conduct）→ 到达后登录卡弹出（Crystallize）
   ============================================================ */
const powered = ref(false)      // 电信号已到达，登录卡接管右区
const energized = ref(false)    // 能量场已通电
const thrown = ref(false)       // 已触发接通：提示、触发区、链路虚线都看它

type FieldAnchor = { x: number; y: number; r: number }
const fieldRef = ref<{ getAnchor: () => FieldAnchor | null } | null>(null)
const signalOn = ref(false)
const signalD = ref('')
const signalPathEl = ref<SVGPathElement | null>(null)
const signalChargeEl = ref<SVGPathElement | null>(null)
const signalHeadEl = ref<SVGGElement | null>(null)
/* 链路中途的接续节点：把能量核心到接收口之间那块空地连起来 */
const signalNodes = ref<Array<{ x: number; y: number }>>([])

function ignite() {
  if (thrown.value) return
  thrown.value = true
  // 留半拍让触发区先退场，光再射出去
  window.setTimeout(() => { void runSignal() }, 220)
}

/** 从能量核心右缘到右卡接收口的飞行弧线 */
function buildSignalPath() {
  const box = root.value?.querySelector('.login-canvas')?.getBoundingClientRect()
  const core = fieldRef.value?.getAnchor()
  const toEl = root.value?.querySelector('.login-ghost') ?? card.value
  const to = toEl?.getBoundingClientRect()
  // 窄屏把接收口藏掉了，没有落点就别画这条线（否则会斜插到左上角）
  if (!box || !core || !to || to.width < 1) { signalD.value = ''; signalNodes.value = []; return }
  // 起点压在核心的右缘上：光是从核心里射出去的
  const x1 = box.left + core.x + core.r * 0.62
  const y1 = box.top + core.y + core.r * 0.08
  const x2 = to.left + to.width / 2
  const y2 = to.top + to.height * 0.42
  const dx = x2 - x1
  // 往下压而不是往上拱：线贴着画面下缘走，正好填掉中下方那块空地
  const dip = Math.min(132, Math.abs(dx) * 0.19)
  signalD.value = `M ${x1.toFixed(1)} ${y1.toFixed(1)} C ${(x1 + dx * 0.34).toFixed(1)} ${(y1 + dip).toFixed(1)}, ${(x2 - dx * 0.3).toFixed(1)} ${(y2 + dip * 0.86).toFixed(1)}, ${x2.toFixed(1)} ${y2.toFixed(1)}`
  measureNodes()
}

/** 借一条临时 path 量出线路上的接续点 */
function measureNodes() {
  const svg = root.value?.querySelector('.login-signal')
  if (!svg || !signalD.value) { signalNodes.value = []; return }
  const probe = document.createElementNS('http://www.w3.org/2000/svg', 'path')
  probe.setAttribute('d', signalD.value)
  svg.appendChild(probe)
  const len = probe.getTotalLength()
  signalNodes.value = [0.3, 0.58, 0.82].map((t) => {
    const pt = probe.getPointAtLength(len * t)
    return { x: pt.x, y: pt.y }
  })
  probe.remove()
}

async function runSignal() {
  if (powered.value) return
  energized.value = true
  buildSignalPath()
  if (!signalD.value) { arrive(); return }
  signalOn.value = true
  await nextTick()
  const path = signalPathEl.value
  const charge = signalChargeEl.value
  if (motionSkipped() || !path || !charge) { arrive(); return }

  const len = path.getTotalLength()
  charge.style.strokeDasharray = `${len}`
  charge.style.strokeDashoffset = `${len}`
  const head = { p: 0 }
  gsap.to(charge, { strokeDashoffset: 0, duration: 1.15, ease: 'power1.inOut' })
  await new Promise<void>((resolve) => {
    gsap.to(head, {
      p: 1,
      duration: 1.15,
      ease: 'power1.inOut',
      onUpdate: () => {
        const point = path.getPointAtLength(len * head.p)
        signalHeadEl.value?.setAttribute('transform', `translate(${point.x.toFixed(1)},${point.y.toFixed(1)})`)
      },
      onComplete: resolve,
    })
  })
  arrive()
}

function arrive() {
  signalOn.value = false
  powered.value = true
  const el = root.value
  if (!el) return
  el.classList.add('is-entrance-ready')
  if (motionSkipped()) return
  nextTick(() => {
    const target = card.value
    if (!target) return
    gsap.timeline()
      .fromTo(target, { opacity: 0, y: 30, scale: 0.93, filter: 'blur(14px)' },
        { opacity: 1, y: 0, scale: 1, filter: 'blur(0px)', duration: 0.95, ease: EASE.glide })
      .add(() => gsap.set(target, { clearProps: 'opacity,transform,filter' }))
    if (card.value) {
      tiltX = gsap.quickTo(card.value, 'rotationX', { duration: 0.6, ease: 'power3.out' })
      tiltY = gsap.quickTo(card.value, 'rotationY', { duration: 0.6, ease: 'power3.out' })
    }
  })
}


onMounted(() => {
  refreshCaptcha()
  probeHealth()
  clockTimer = window.setInterval(() => { if (!document.hidden) now.value = new Date() }, 1000)
  rateTimer = window.setInterval(() => { if (!document.hidden) jitterRates() }, 2600)
  // 待机就先把链路画出来：布局稳定后再量位置，窗口变化重算
  requestAnimationFrame(() => requestAnimationFrame(buildSignalPath))
  window.addEventListener('resize', buildSignalPath)
})
onBeforeUnmount(() => {
  window.clearInterval(clockTimer)
  window.clearInterval(rateTimer)
  window.removeEventListener('resize', buildSignalPath)
})
</script>

<template>
  <div ref="root" class="login" :class="{ 'is-entrance-ready': powered }" @pointermove="trackGlow">
    <!-- 左：全幅画布 + 三维能量场 -->
    <section class="login-canvas" aria-label="系统介绍">
      <LoginField ref="fieldRef" :energized="energized" />
      <div class="canvas-grid" aria-hidden="true" />
      <div class="canvas-glow" aria-hidden="true" />
      <div class="canvas-spot" aria-hidden="true" />
      <!-- 待机：整块画布是触发区，左键点一下点亮链路 -->
      <button
        v-if="!thrown"
        type="button"
        class="login-trigger"
        aria-label="点击接通数据链路"
        @click="ignite"
      />
      <div class="login-brand">
        <span class="brand-mark"><span class="brand-dot" /></span>
        <div class="brand-lockup">
          <div class="brand-word">{{ APP.wordmark }}</div>
          <div class="brand-sub"><span class="brand-sub-dot" aria-hidden="true" />{{ APP.name }}</div>
        </div>
      </div>

      <div class="canvas-main">
        <div class="login-stage">
          <div class="login-stage-head">
            <span class="eyebrow">EDGE GATEWAY · 能量核心</span>
            <span :class="['login-stage-chip', { 'is-on': energized }]" aria-live="polite">
              <i aria-hidden="true" />{{ powered ? 'LINK ACTIVE' : energized ? 'ENERGIZING' : 'STANDBY' }}
            </span>
          </div>

          <p class="login-stage-hint">
            {{ thrown ? '触点闭合，电信号正在握手' : '点击画面 · 接通数据链路' }}
          </p>
        </div>
      </div>

      <!-- 服务状态：沉在页面底部，通电后浮上来 -->
      <dl class="login-rail">
        <div class="login-rail-cell">
          <dt>服务状态</dt>
          <dd><span :class="['health-dot', { 'is-ok': health.ok }]" aria-hidden="true" />{{ health.ok ? '运行正常' : health.latency === null ? '连接中断' : '状态异常' }}</dd>
        </div>
        <div class="login-rail-cell">
          <dt>响应</dt>
          <dd class="tnum">{{ health.latency === null ? '—' : `${health.latency}ms` }}</dd>
        </div>
        <div class="login-rail-cell">
          <dt>协议</dt>
          <dd>MQTT / TLS</dd>
        </div>
        <div class="login-rail-cell">
          <dt>本地时间</dt>
          <dd class="tnum">{{ clock }}</dd>
        </div>
        <div class="login-rail-cell">
          <dt>时区</dt>
          <dd>UTC+08:00</dd>
        </div>
      </dl>

      <!-- 右下沉底的网关信道读数 -->
      <div class="canvas-log" aria-hidden="true">
        <div class="canvas-log-head"><i />DATA LINK · LIVE</div>
        <ol class="canvas-log-list">
          <li v-for="(v, i) in channels" :key="i">
            <span>CH-0{{ i + 1 }}</span>
            <b>{{ v.toFixed(1) }}k <em>pkt/s</em></b>
          </li>
        </ol>
      </div>

      <div class="login-foot">{{ APP.copyright }}</div>
    </section>

    <!-- 链路：待机时是一条等电的虚线，通电后由电信号沿同一路径跑过去 -->
    <svg class="login-signal" aria-hidden="true">
      <template v-if="signalD && !thrown">
        <path :d="signalD" class="signal-idle" />
        <g v-for="(n, i) in signalNodes" :key="i" class="signal-node">
          <circle :cx="n.x.toFixed(1)" :cy="n.y.toFixed(1)" r="4.4" />
          <circle :cx="n.x.toFixed(1)" :cy="n.y.toFixed(1)" r="1.3" class="signal-node-dot" />
        </g>
      </template>
      <template v-if="signalOn">
        <path ref="signalPathEl" :d="signalD" class="signal-track" />
        <path ref="signalChargeEl" :d="signalD" class="signal-charge" />
        <g ref="signalHeadEl" class="signal-head">
          <circle r="12" class="signal-halo" />
          <circle r="6.5" class="signal-core" />
          <circle r="2.2" class="signal-pin" />
        </g>
      </template>
    </svg>

    <!-- 右：接收端口 → 登录卡 -->
    <section class="login-side" @pointermove="onTilt" @pointerleave="resetTilt">
      <Transition name="ghost">
        <div v-if="!powered" class="login-ghost" aria-hidden="true">
          <span class="ghost-port">
            <i /><i /><i />
          </span>
          <span class="ghost-tag">AUTH · RX</span>
          <span class="ghost-note">等待链路接通</span>
        </div>
      </Transition>

      <div ref="card" class="login-card m-float m-glow" role="region" aria-labelledby="login-heading" @pointermove="trackGlow">
        <span class="glow-layer" aria-hidden="true" />
        <div class="login-card-inner">
          <h2 id="login-heading" class="login-card-title">登录</h2>

          <form class="login-form" novalidate @submit.prevent="submit">
            <Field label="账号" :error="errors.username">
              <TextInput v-model="form.username" icon="user" placeholder="请输入账号" autocomplete="username" :invalid="!!errors.username" />
            </Field>
            <Field label="密码" :error="errors.password">
              <TextInput v-model="form.password" type="password" icon="lock" placeholder="请输入密码" autocomplete="current-password" :invalid="!!errors.password" />
            </Field>
            <Field label="验证码" :error="errors.captcha">
              <div class="captcha-row">
                <TextInput v-model="form.captcha" icon="shield" placeholder="请输入右侧字符" :maxlength="6" autocomplete="off" :invalid="!!errors.captcha" />
                <button type="button" class="captcha-box m-groove" :disabled="captchaLoading" aria-label="看不清，换一张" title="看不清，换一张" @click="refreshCaptcha">
                  <span v-if="captchaCode" class="captcha-code" aria-hidden="true">
                    <span v-for="(ch, i) in captchaCode.split('')" :key="i" :style="{ rotate: `${(i % 2 ? 1 : -1) * (6 + i * 3)}deg` }">{{ ch }}</span>
                  </span>
                  <Icon v-else name="refresh" :size="16" />
                </button>
              </div>
            </Field>
            <div class="login-options">
              <Checkbox v-model="remember" label="记住登录状态" />
            </div>
            <p v-if="formError" class="login-error" role="alert"><Icon name="alert" :size="15" />{{ formError }}</p>
            <div class="login-submit-slot">
              <Button v-if="!succeeded" type="submit" variant="primary" block :loading="submitting" class="login-submit">登录</Button>
              <div v-else class="success-orb" role="status" aria-label="登录成功，正在进入">
                <svg width="30" height="30" viewBox="0 0 46 46" aria-hidden="true">
                  <circle cx="23" cy="23" r="20" stroke-dasharray="126" />
                  <path d="m15 23.5 5.5 5.5L31.5 18" stroke-dasharray="24" />
                </svg>
              </div>
            </div>
          </form>
        </div>
      </div>
    </section>
  </div>
</template>
