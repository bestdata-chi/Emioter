<script setup lang="ts">
import { Tag } from '@/components/ui'

defineProps<{ status: 1 | 2 | 3 }>()
</script>

<template>
  <Tag :tone="status === 1 ? 'ok' : status === 2 ? 'neutral' : 'info'" dot>
    {{ status === 1 ? '已连接' : status === 2 ? '未连接' : '未激活' }}
  </Tag>
</template>
