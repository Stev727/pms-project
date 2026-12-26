<template>
  <div class="pms-summary-card">
    <div class="pms-summary-icon" :style="{ background: iconBg, color: iconColor }">
      <Icon :icon="icon" class="pms-summary-icon-inner" />
    </div>
    <div class="pms-summary-body">
      <div class="pms-summary-title">
        <span>{{ title }}</span>
        <el-tooltip v-if="tooltip" :content="tooltip" placement="top-start">
          <Icon icon="ep:warning" class="pms-summary-warn" />
        </el-tooltip>
      </div>
      <div class="pms-summary-value">
        <CountTo :prefix="prefix" :end-val="value" :decimals="decimals" />
        <span v-if="percent != undefined" class="pms-summary-percent" :class="toNumber(percent) > 0 ? 'up' : 'down'">
          <span class="pms-summary-percent-num">{{ Math.abs(toNumber(percent)) }}%</span>
          <Icon :icon="toNumber(percent) > 0 ? 'ep:caret-top' : 'ep:caret-bottom'" class="pms-summary-caret" />
        </span>
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import { propTypes } from '@/utils/propTypes'
import { toNumber } from 'lodash-es'

/**
 * 统计卡片（2026-12-26 从 QMS SummaryCard 同步，改造为 PMS 无 tailwind 环境可用版：
 * 去掉全部 tailwind 原子类，改用 scoped CSS；配色由调用方传入 hex 色值，统一 BI 绿黄红规范）
 * 用法：<SummaryCard title="本周应完成" icon="ep:alarm-clock" icon-bg="#FF9A2E" :value="10" />
 */
defineOptions({ name: 'SummaryCard' })

defineProps({
  title: propTypes.string.def(''),
  tooltip: propTypes.string.def(''),
  icon: propTypes.string.def(''),
  iconColor: propTypes.string.def('#ffffff'),
  iconBg: propTypes.string.def('#2468F2'),
  prefix: propTypes.string.def(''),
  value: propTypes.number.def(0),
  decimals: propTypes.number.def(0),
  percent: propTypes.oneOfType([Number, String]).def(undefined)
})
</script>

<style scoped>
.pms-summary-card {
  display: flex;
  flex-direction: row;
  align-items: center;
  gap: 12px;
  padding: 16px;
  border-radius: 6px;
  background: var(--el-bg-color-overlay);
}
.pms-summary-icon {
  width: 48px;
  height: 48px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 4px;
}
.pms-summary-icon-inner {
  font-size: 24px;
}
.pms-summary-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}
.pms-summary-title {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.pms-summary-warn {
  font-size: 12px;
  display: inline-flex;
  align-items: center;
}
.pms-summary-value {
  display: flex;
  flex-direction: row;
  align-items: baseline;
  gap: 8px;
  font-size: 28px;
  font-weight: 700;
  color: var(--el-text-color-primary);
  line-height: 1.2;
}
.pms-summary-percent {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}
.pms-summary-percent.up {
  color: #f53f3f;
}
.pms-summary-percent.down {
  color: #00b42a;
}
.pms-summary-percent-num {
  font-size: 14px;
}
.pms-summary-caret {
  font-size: 12px;
}
</style>
