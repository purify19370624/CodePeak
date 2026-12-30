<template>
  <div ref="host" class="echart" :style="{ height }" role="img" :aria-label="ariaLabel" />
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { LineChart, PieChart, RadarChart } from 'echarts/charts'
import { GraphicComponent, GridComponent, LegendComponent, RadarComponent, TooltipComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'

echarts.use([LineChart, PieChart, RadarChart, GraphicComponent, GridComponent,
  LegendComponent, RadarComponent, TooltipComponent, SVGRenderer])

const props = defineProps({
  option: { type: Object, required: true },
  ariaLabel: { type: String, default: '数据图表' },
  height: { type: String, default: '300px' },
})

const host = ref(null)
let chart
let resizeObserver

function render() {
  if (!chart) return
  chart.setOption(props.option, { notMerge: true, lazyUpdate: true })
}

onMounted(() => {
  chart = echarts.init(host.value, null, { renderer: 'svg' })
  render()
  resizeObserver = new ResizeObserver(() => chart?.resize())
  resizeObserver.observe(host.value)
})

watch(() => props.option, render, { deep: true })

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
.echart {
  width: 100%;
  min-width: 0;
}
</style>
