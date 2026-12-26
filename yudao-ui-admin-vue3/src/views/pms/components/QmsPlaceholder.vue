<template>
  <div class="flex flex-col items-center justify-center py-60px">
    <Icon icon="ep:hammer" :size="48" class="text-gray-300" />
    <div class="mt-16px text-18px font-bold text-gray-600">{{ title }}</div>
    <div class="mt-8px text-13px text-gray-400">{{ stage }} · 开发排期中（见《QMS 开发总控确认清单》）</div>
    <el-tag class="mt-16px" type="info">占位页</el-tag>
  </div>
</template>
<script lang="ts" setup>
defineOptions({ name: 'QmsPlaceholder' })
defineProps<{ title: string; stage?: string }>()
</script>
