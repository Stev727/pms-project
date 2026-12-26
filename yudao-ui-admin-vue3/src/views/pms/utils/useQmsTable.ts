import { computed, nextTick, reactive, ref, watch } from 'vue'
import type { FilterCond, FilterField } from '@/views/pms/utils/filterBuilder'

/**
 * QMS 列表页通用「列设置 + 服务端排序 + 自定义筛选」组合逻辑（2026-12-24）
 *
 * 配合 <QmsTable> / <FilterBuilder> / <QmsFilterChips> 使用：
 *  - visibleCols / defaultFields / tableName → 传给 QmsTable（table-field 列设置，本机记住）
 *  - onSortChange → QmsTable 的 @sort-change（点表头升序/降序/取消，走服务端排序）
 *  - customFilters / filterFields → FilterBuilder + QmsFilterChips
 *  - buildListParams() → 追加到查询参数里的 sortField / sortOrder / filters
 *  - resetTableState() → 点「重置」时清排序 + 自定义筛选
 *
 * 后端约定：sortField = 实体属性名（白名单），filters = JSON 数组 [{field,op,value,value2}]（见 QmsQuerySupport）。
 */
export interface QmsColumnDef {
  /** 列 key：真实字段用实体属性名（可排序/可筛选）；纯展示列用自定义 prop（不排序） */
  prop: string
  label: string
  width?: number | string
  minWidth?: number | string
  align?: 'left' | 'center' | 'right'
  fixed?: boolean | 'left' | 'right'
  showOverflowTooltip?: boolean
  /** 'custom' = 表头点击升序/降序/取消，走服务端排序 */
  sortable?: 'custom' | boolean
  /** 列设置里默认不勾选（表格默认不显示，用户在右上角「列设置」勾选后显示；不影响可配置） */
  defaultHidden?: boolean
  [key: string]: any
}

export function useQmsTable(options: {
  /** localStorage 表名（同一表格固定不变，如 qms-workbench-todo） */
  tableName: string
  /** 列定义（含默认顺序）；可排序的列标 sortable: 'custom' */
  columns: QmsColumnDef[]
  /** 自定义筛选可选字段（按后端白名单） */
  filterFields: FilterField[]
  /** 条件变化后重新查询（内部会回到第 1 页并刷新） */
  onReload: () => void
}) {
  const tableRef = ref()
  // 默认展示列（defaultHidden=true 的列进「列设置」但不默认展示，由用户自行勾选）
  const defaultFields = options.columns.filter((c) => !c.defaultHidden).map((c) => c.prop)
  const visibleCols = ref<any[]>(options.columns.map((c) => ({ ...c })))
  /** 传给 el-table-column 的列（去掉 table-field 附加的 show / rank） */
  const tableColumns = computed(() =>
    visibleCols.value.map((col: any) => {
      const c = { ...col }
      delete c.show
      delete c.rank
      delete c.defaultHidden
      return c
    })
  )

  // ===== 排序（服务端） =====
  const sortState = reactive<{ sortField?: string; sortOrder?: 'asc' | 'desc' }>({})
  const onSortChange = ({ prop, order }: { prop?: string; order?: 'ascending' | 'descending' | null }) => {
    const nextField = order ? prop : undefined
    const nextOrder = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : undefined
    if (nextField === sortState.sortField && nextOrder === sortState.sortOrder) return
    sortState.sortField = nextField
    sortState.sortOrder = nextOrder
    options.onReload()
  }
  // 列设置（隐藏 / 拖动）会重建列：恢复排序箭头；正在排序的列被隐藏时自动取消排序
  watch(visibleCols, async () => {
    await nextTick()
    if (!sortState.sortField) return
    const col = tableColumns.value.find((c: any) => c.prop === sortState.sortField)
    if (!col) {
      sortState.sortField = undefined
      sortState.sortOrder = undefined
      options.onReload()
      return
    }
    if (col.sortable) {
      tableRef.value?.sort?.(sortState.sortField, sortState.sortOrder === 'asc' ? 'ascending' : 'descending')
    }
  })

  // ===== 自定义筛选 =====
  const customFilters = ref<FilterCond[]>([])
  const handleFilterChange = () => {
    options.onReload()
  }

  /** 追加到查询参数：排序 + 自定义筛选（没有就不传） */
  const buildListParams = () => ({
    ...(sortState.sortField ? { sortField: sortState.sortField, sortOrder: sortState.sortOrder } : {}),
    ...(customFilters.value.length
      ? {
          filters: JSON.stringify(
            customFilters.value.map(({ field, op, value, value2 }) => ({
              field,
              op,
              value: value ?? '',
              value2: value2 ?? ''
            }))
          )
        }
      : {})
  })

  /** 点「重置」：清排序（含表头箭头）+ 清自定义筛选 */
  const resetTableState = () => {
    sortState.sortField = undefined
    sortState.sortOrder = undefined
    customFilters.value = []
    tableRef.value?.clearSort?.()
  }

  return {
    tableRef,
    defaultFields,
    visibleCols,
    tableColumns,
    sortState,
    onSortChange,
    customFilters,
    filterFields: options.filterFields,
    handleFilterChange,
    buildListParams,
    resetTableState
  }
}
