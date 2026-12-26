<template>
  <div v-if="modelValue && modelValue.length" class="filter-chips">
    <span class="filter-chips-label"><Icon icon="ep:filter" class="mr-4px" />自定义条件：</span>
    <el-tag
      v-for="(c, i) in modelValue"
      :key="i"
      size="small"
      type="primary"
      effect="plain"
      closable
      @close="remove(i)"
    >
      {{ formatCond(c, fields) }}
    </el-tag>
    <el-button link type="primary" size="small" @click="clear">清除全部</el-button>
  </div>
</template>

<script lang="ts" setup>
import { formatCond, type FilterCond, type FilterField } from '@/views/pms/utils/filterBuilder'

/** 自定义筛选已生效条件标签（搜索表单下方；配合 FilterBuilder + useQmsTable 使用） */
defineOptions({ name: 'PmsFilterChips' })

const modelValue = defineModel<FilterCond[]>({ default: () => [] })
defineProps<{ fields: FilterField[] }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const remove = (i: number) => {
  modelValue.value = modelValue.value.filter((_, idx) => idx !== i)
  emit('change')
}
const clear = () => {
  modelValue.value = []
  emit('change')
}
</script>

<style scoped>
.filter-chips {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  padding-top: 2px;
}
.filter-chips-label {
  display: inline-flex;
  align-items: center;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
