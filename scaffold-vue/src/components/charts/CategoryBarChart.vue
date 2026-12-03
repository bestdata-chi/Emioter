<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Highcharts from 'highcharts'
import { appearance } from '@/composables/appearance'

const props = defineProps<{ items: Array<{ label: string; value: number }> }>()
const element = ref<HTMLElement | null>(null)
let chart: Highcharts.Chart | null = null
let observer: ResizeObserver | null = null

function draw() {
  if (!element.value) return
  const styles = getComputedStyle(element.value)
  const color = (name: string) => styles.getPropertyValue(name).trim()
  const max = Math.max(1, ...props.items.map(item => Number(item.value)))
  const palette = ['--cat-2-ink', '--cat-5-ink', '--cat-3-ink', '--cat-1-ink', '--cat-4-ink']
  chart?.destroy()
  chart = Highcharts.chart(element.value, {
    chart: { type: 'bar', backgroundColor: 'transparent', height: element.value.clientHeight, spacing: [4, 22, 4, 0], style: { fontFamily: 'inherit' } },
    title: { text: undefined }, credits: { enabled: false }, legend: { enabled: false },
    xAxis: { categories: props.items.map(item => item.label || '未分类'), lineWidth: 0, tickLength: 0, labels: { x: -10, style: { color: color('--ink-muted'), fontSize: '11px', fontWeight: '500' } } },
    yAxis: { title: { text: undefined }, min: 0, max: max * 1.18, endOnTick: false, gridLineWidth: 0, labels: { enabled: false } },
    tooltip: { pointFormat: '<b>{point.y} 台</b>', backgroundColor: color('--surface-solid'), borderColor: color('--line-strong'), borderRadius: 8, shadow: false, style: { color: color('--ink') } },
    plotOptions: { bar: { grouping: false, borderWidth: 0, borderRadius: 6, pointWidth: 12, states: { hover: { brightness: 0.08 } } } },
    series: [
      { type: 'bar', name: '总刻度', color: color('--groove-bg'), enableMouseTracking: false, data: props.items.map(() => max) },
      { type: 'bar', name: '设备数', data: props.items.map((item, index) => ({ y: Number(item.value), color: color(palette[index % palette.length]!) })), dataLabels: { enabled: true, format: '{y}', align: 'left', inside: false, x: 7, crop: false, overflow: 'allow', style: { color: color('--ink-muted'), textOutline: 'none', fontSize: '11px', fontWeight: '600' } } },
    ],
  })
}

onMounted(() => {
  draw()
  if (element.value) {
    observer = new ResizeObserver(() => {
      const height = element.value?.clientHeight
      if (height && chart && chart.chartHeight !== height) chart.setSize(null, height, false)
    })
    observer.observe(element.value)
  }
})
watch(() => [props.items, appearance.theme], draw, { deep: true })
onBeforeUnmount(() => { observer?.disconnect(); chart?.destroy() })
</script>

<template><div ref="element" class="dashboard-category-chart" role="img" :aria-label="`设备类型分布：${items.map(item => `${item.label || '未分类'} ${item.value} 台`).join('，')}`" /></template>
