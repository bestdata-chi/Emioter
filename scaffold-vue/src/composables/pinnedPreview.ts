import { computed, ref } from 'vue'

export function usePinnedPreview() {
  const hoveredId = ref<number | null>(null)
  const pinnedId = ref<number | null>(null)
  const activeId = computed(() => pinnedId.value ?? hoveredId.value)

  function hover(id: number | null) { hoveredId.value = id }
  function pin(id: number) { if (pinnedId.value === null) pinnedId.value = id }
  function dismiss() {
    pinnedId.value = null
    hoveredId.value = null
  }

  return { activeId, pinnedId, hover, pin, dismiss }
}
