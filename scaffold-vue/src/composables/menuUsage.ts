import { ref, watch } from 'vue'
import { currentUser, navGroups } from './auth'

const counts = ref<Record<string, number>>({})
const storageKey = (username: string) => `scaffold.menu-clicks.${username}`

watch(() => currentUser.value?.username, username => {
  if (!username) { counts.value = {}; return }
  try {
    const saved = JSON.parse(localStorage.getItem(storageKey(username)) || '{}') as Record<string, unknown>
    counts.value = Object.fromEntries(Object.entries(saved).filter(([, count]) => typeof count === 'number' && Number.isFinite(count) && count >= 0)) as Record<string, number>
  } catch { counts.value = {} }
}, { immediate: true })

export const menuClickCounts = counts

export function recordMenuClick(path: string) {
  const username = currentUser.value?.username
  if (!username || !navGroups.value.some(group => group.items.some(item => item.path === path))) return
  counts.value = { ...counts.value, [path]: (counts.value[path] ?? 0) + 1 }
  try { localStorage.setItem(storageKey(username), JSON.stringify(counts.value)) } catch { /* Storage unavailable; keep this session's counts. */ }
}
