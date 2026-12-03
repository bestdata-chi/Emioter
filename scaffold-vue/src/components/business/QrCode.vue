<script setup lang="ts">
import { ref, watch } from 'vue'
import QRCode from 'qrcode'

const props = withDefaults(defineProps<{ value: string; size?: number }>(), { size: 240 })
const image = ref('')
const failed = ref(false)
let requestId = 0

watch(() => [props.value, props.size] as const, async ([value, size]) => {
  const current = ++requestId
  image.value = ''
  failed.value = false
  try {
    const result = await QRCode.toDataURL(value, { width: size, margin: 2, errorCorrectionLevel: 'M' })
    if (current === requestId) image.value = result
  } catch {
    if (current === requestId) failed.value = true
  }
}, { immediate: true })

defineExpose({ image })
</script>

<template>
  <img v-if="image" :src="image" :width="size" :height="size" alt="设备详情二维码" />
  <p v-else-if="failed" role="alert">二维码生成失败</p>
  <span v-else class="spinner" aria-label="二维码生成中" />
</template>
