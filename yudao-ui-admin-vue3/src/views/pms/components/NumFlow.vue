<template>
  <span class="qms-numflow">
    <template v-if="segments">
      <template v-for="(p, i) in segments" :key="i">
        <span v-if="p.text !== undefined" class="qms-numflow-text">{{ p.text }}</span>
        <NumberFlow
          v-else
          :value="p.value!"
          :format="p.format"
          locales="zh-CN"
          :animated="true"
          :respect-motion-preference="true"
        />
      </template>
    </template>
    <template v-else>{{ text }}</template>
  </span>
</template>

<script setup lang="ts">
/**
 * 数字滚动动画（KPI / 统计卡片用）
 * - 传入 number：直接按原样（不额外加千分位）滚动
 * - 传入 string：自动识别其中的数字（如 "96.42%"、"1,284"、"¥ 1,234.00"、"10 / 3"），数字部分滚动，其余文字原样显示
 * - 无数字（"-"、"合格"）或疑似编码/日期：原样纯文本，不做动画
 * 系统偏好「减少动态效果」时自动关闭动画（respectMotionPreference）。
 */
import NumberFlow from '@number-flow/vue'
import { computed } from 'vue'

type Seg = { text: string } | { value: number; format: Intl.NumberFormatOptions }

const props = defineProps<{
  value: string | number | null | undefined
}>()

const text = computed(() => (props.value === null || props.value === undefined ? '-' : String(props.value)))

const segments = computed<Seg[] | null>(() => {
  const raw = props.value
  if (typeof raw === 'number') {
    if (!Number.isFinite(raw)) return null
    return [{ value: raw, format: { useGrouping: false } }]
  }
  if (typeof raw !== 'string' || !raw) return null
  // 日期（2026-12-24）不做数字拆分
  if (/^\d{4}[-/]\d{1,2}/.test(raw)) return null
  const re = /-?\d+(?:,\d{3})*(?:\.\d+)?/g
  const out: Seg[] = []
  let last = 0
  let count = 0
  let m: RegExpExecArray | null
  while ((m = re.exec(raw))) {
    const tok = m[0]
    const before = m.index > 0 ? raw[m.index - 1] : ''
    const after = m.index + tok.length < raw.length ? raw[m.index + tok.length] : ''
    // 字母/数字/下划线相邻、或前导 0 的数字（批号、编码）→ 整段按纯文本
    if (/[A-Za-z0-9_]/.test(before) || /[A-Za-z0-9_.]/.test(after) || /^-?0\d/.test(tok)) return null
    const value = Number(tok.replace(/,/g, ''))
    if (!Number.isFinite(value)) return null
    const frac = tok.includes('.') ? tok.split('.')[1].length : 0
    if (m.index > last) out.push({ text: raw.slice(last, m.index) })
    out.push({
      value,
      format: {
        minimumFractionDigits: frac,
        maximumFractionDigits: frac,
        useGrouping: tok.includes(',')
      }
    })
    last = m.index + tok.length
    count++
  }
  if (count === 0) return null
  if (last < raw.length) out.push({ text: raw.slice(last) })
  return out
})
</script>

<style scoped>
.qms-numflow {
  display: inline;
}
.qms-numflow-text {
  white-space: pre;
}
.qms-numflow :deep(number-flow-vue) {
  vertical-align: baseline;
}
</style>
