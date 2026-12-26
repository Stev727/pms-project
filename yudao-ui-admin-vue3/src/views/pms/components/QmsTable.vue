<template>
  <div class="qms-table-shell">
    <div v-if="showToolbar" class="qms-table-toolbar">
      <span class="qms-table-tip">{{ tip || DEFAULT_TIP }}</span>
      <TableField v-model="cols" :table-name="tableName" :default-fields="defaultFields" reverse-select>
        <template #head>
          <el-button size="small" plain><Icon icon="ep:setting" class="mr-4px" />列设置</el-button>
        </template>
      </TableField>
    </div>
    <el-table
      ref="inner"
      v-loading="loading"
      :data="data"
      size="small"
      class="qms-fit-table"
      :empty-text="emptyText"
      v-bind="$attrs"
      @sort-change="(e: any) => emit('sort-change', e)"
    >
      <el-table-column v-if="selection" type="selection" width="38" fixed="left" />
      <el-table-column v-for="col in colsForTable" :key="col.prop" v-bind="col">
        <template #default="scope">
          <slot v-if="slots['c-' + col.prop]" :name="'c-' + col.prop" v-bind="scope" />
          <template v-else>{{ scope.row[col.prop] }}</template>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script lang="ts" setup>
import { TableField } from 'table-field'

/**
 * QMS 通用表格（列设置 + 服务端排序 + 自定义单元格插槽）
 *
 * 用法：
 *  <QmsTable ref="tableRef" v-model:visible-cols="visibleCols" table-name="qms-xxx"
 *            :default-fields="defaultFields" :data="list" :loading="loading"
 *            @sort-change="onSortChange">
 *    <template #c-status="{ row }"><el-tag>{{ ... }}</el-tag></template>
 *  </QmsTable>
 *  - 列由 visibleCols（useQmsTable 生成）循环渲染，右上角自带「列设置」（显隐 / 拖动排序 / 恢复默认 / 本机记住）
 *  - 自定义单元格用插槽 #c-<列prop>；没有插槽的列直接显示 row[prop]
 *  - 其余 el-table 属性 / 事件（如 row-class-name、@row-click）原样透传给内部 el-table
 */
defineOptions({ name: 'PmsTable', inheritAttrs: false })

const DEFAULT_TIP = '右上角「列设置」可勾选显示列、拖动调整列顺序；点表头文字可升序 / 降序；列设置只影响本机，自动记住'

const props = withDefaults(
  defineProps<{
    visibleCols: any[]
    tableName: string
    defaultFields: string[]
    data: any[]
    loading?: boolean
    /** 是否显示勾选列（selection 列不参与列设置，固定在最左） */
    selection?: boolean
    showToolbar?: boolean
    tip?: string
    emptyText?: string
  }>(),
  { loading: false, selection: false, showToolbar: true, tip: '', emptyText: undefined }
)
const emit = defineEmits<{
  (e: 'update:visibleCols', value: any[]): void
  (e: 'sort-change', value: any): void
}>()

const slots = useSlots()
const inner = ref()

const cols = computed({
  get: () => props.visibleCols,
  set: (v: any[]) => emit('update:visibleCols', v)
})
// 剔除 table-field 附加的 show / rank
const colsForTable = computed(() =>
  (props.visibleCols || []).map((col: any) => {
    const c = { ...col }
    delete c.show
    delete c.rank
    delete c.defaultHidden
    return c
  })
)

/** 供父组件（useQmsTable）恢复排序箭头 / 清除排序 */
const sort = (prop: string, order: 'ascending' | 'descending') => inner.value?.sort?.(prop, order)
const clearSort = () => inner.value?.clearSort?.()
const clearSelection = () => inner.value?.clearSelection?.()
defineExpose({ sort, clearSort, clearSelection })
</script>

<style scoped>
.qms-table-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 6px;
}
.qms-table-tip {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.4;
}
</style>
