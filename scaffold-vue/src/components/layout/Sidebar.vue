<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { navGroups } from '@/composables/auth'
import { recordMenuClick } from '@/composables/menuUsage'
import { appearance } from '@/composables/appearance'
import { slideThumb } from '@/composables/motion'
import { APP } from '@/data'

const emit = defineEmits<{ (e: 'navigate'): void }>()

const route = useRoute()
const router = useRouter()
const nav = ref<HTMLElement | null>(null)
const thumb = ref<HTMLElement | null>(null)

const activeKey = computed(() => String(route.name ?? ''))
const hasActive = computed(() => navGroups.value.some(g => g.items.some(i => i.key === activeKey.value)))
const activeGroupKey = computed(() => navGroups.value.find(g => g.items.some(i => i.key === activeKey.value))?.key)

/* 一级分组展开 / 收起：默认全部收起，只展开当前页所在分组；之后按分组记在本机 */
const COLLAPSE_KEY = 'scaffold.nav.collapsed'

/** 返回 null 表示本机从未记录过，需要套用「默认收起」 */
function loadCollapsed(): Set<string> | null {
  try {
    const raw = localStorage.getItem(COLLAPSE_KEY)
    if (raw === null) return null
    const saved = JSON.parse(raw)
    return new Set(Array.isArray(saved) ? saved.filter((key): key is string => typeof key === 'string') : [])
  } catch {
    return null
  }
}

const savedCollapsed = loadCollapsed()
const collapsedGroups = ref<Set<string>>(savedCollapsed ?? new Set())
let collapseDefaulted = savedCollapsed !== null

function persistCollapsed() {
  try { localStorage.setItem(COLLAPSE_KEY, JSON.stringify([...collapsedGroups.value])) } catch { /* 隐私模式忽略 */ }
}

/** 首次进入（或本机无记录）把所有分组设为收起，当前页所在分组随后由 expandActiveGroup 展开 */
function applyCollapseDefault() {
  if (collapseDefaulted || !navGroups.value.length) return
  collapseDefaulted = true
  collapsedGroups.value = new Set(navGroups.value.filter(g => !g.single).map(g => g.key).filter(key => key !== activeGroupKey.value))
  persistCollapsed()
}

function isCollapsed(key: string) {
  return !appearance.railCollapsed && collapsedGroups.value.has(key)
}

function toggleGroup(key: string) {
  const next = new Set(collapsedGroups.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  collapsedGroups.value = next
  persistCollapsed()
  nextTick(() => sync())
}

/** 当前页所在分组被收起时滑块没有落点，直接隐藏 */
const activeHidden = computed(() => Boolean(activeGroupKey.value) && isCollapsed(activeGroupKey.value as string))

/** 导航到某页时展开它所在分组，避免页面切过去了入口还收着 */
function expandActiveGroup() {
  const key = activeGroupKey.value
  if (!key || !collapsedGroups.value.has(key)) return
  const next = new Set(collapsedGroups.value)
  next.delete(key)
  collapsedGroups.value = next
  persistCollapsed()
}

function go(path: string) {
  emit('navigate')
  if (route.path !== path) void router.push(path).then(failure => { if (!failure) recordMenuClick(path) })
}

function sync(instant = false) {
  const target = nav.value?.querySelector<HTMLElement>('.nav-item.is-active') ?? null
  slideThumb(thumb.value, target, 'y', instant)
}

let observer: ResizeObserver | null = null
onMounted(() => {
  applyCollapseDefault()
  expandActiveGroup()
  nextTick(() => sync(true))
  observer = new ResizeObserver(() => sync(true))
  if (nav.value) observer.observe(nav.value)
})
onBeforeUnmount(() => observer?.disconnect())
watch(activeKey, () => nextTick(() => sync()))
watch([() => route.fullPath, activeGroupKey], expandActiveGroup)
watch(navGroups, () => { applyCollapseDefault(); expandActiveGroup() })
watch(() => [navGroups.value, appearance.railCollapsed], () => nextTick(() => sync(true)), { deep: true })
</script>

<template>
  <aside class="rail m-rail" aria-label="主导航">
    <div class="rail-brand">
      <span class="brand-mark" aria-hidden="true"><span class="brand-dot" /></span>
      <div class="brand-text">
        <div class="brand-name">{{ APP.shortName }}</div>
        <div class="brand-sub">{{ APP.subtitle }}</div>
      </div>
    </div>

    <nav ref="nav" class="rail-nav">
      <span v-show="hasActive && !activeHidden" ref="thumb" class="nav-thumb m-pill" aria-hidden="true" />
      <div
        v-for="group in navGroups"
        :key="group.key"
        :class="['nav-group', { 'is-collapsed': isCollapsed(group.key) }]"
      >
        <button
          v-if="!group.single"
          type="button"
          class="nav-group-title"
          :aria-expanded="!isCollapsed(group.key)"
          :aria-controls="`nav-group-${group.key}`"
          @click="toggleGroup(group.key)"
        >
          <span class="nav-group-text">{{ group.label }}</span>
          <Icon class="nav-group-caret" name="chevronDown" :size="12" :stroke="2" />
        </button>
        <div :id="`nav-group-${group.key}`" class="nav-group-body">
          <div class="nav-list">
            <button
              v-for="item in group.items"
              :key="item.key"
              type="button"
              :class="['nav-item', item.key === activeKey && 'is-active']"
              :aria-current="item.key === activeKey ? 'page' : undefined"
              :title="appearance.railCollapsed ? item.label : undefined"
              @click="go(item.path)"
            >
              <Icon class="nav-ico" :name="item.icon" :size="18" />
              <span class="nav-label">{{ item.label }}</span>
            </button>
          </div>
        </div>
      </div>
    </nav>

    <div class="rail-foot">
      <span class="nav-label faint" style="font-size: 11px; padding: 0 10px">{{ APP.version }}</span>
    </div>
  </aside>
</template>
