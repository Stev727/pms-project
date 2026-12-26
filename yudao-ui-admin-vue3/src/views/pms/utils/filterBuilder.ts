/** 自定义筛选（FilterBuilder）：字段定义 / 条件结构 / 中文标签格式化
 * 2026-12-26 从 QMS 同步至 PMS 并裁剪：去掉 material / supplier 两种远程选择类型（PMS 无物料/供应商领域），
 * 删除 QMS 各实体字段工厂函数，仅保留通用骨架 + PMS 周报「需求任务跟踪」字段工厂。
 */

export type FilterFieldType = 'text' | 'number' | 'date' | 'enum'

export interface FilterField {
  /** 字段名（后端白名单 key） */
  prop: string
  /** 字段中文名 */
  label: string
  /** 值类型：决定值控件样式与操作符说法 */
  type: FilterFieldType
  /** 可用操作符（只允许白名单内的） */
  ops: string[]
  /** 枚举选项（type=enum 时使用） */
  options?: { label: string; value: string | number }[]
}

export interface FilterCond {
  field: string
  op: string
  value?: string | number | null
  value2?: string | number | null
}

/** 不需要填写值的操作符 */
export const NO_VALUE_OPS = ['isEmpty', 'notEmpty']

const OP_LABELS: Record<string, string> = {
  eq: '等于',
  ne: '不等于',
  contains: '包含',
  ncontains: '不包含',
  startsWith: '开头是',
  gt: '大于',
  ge: '大于等于',
  lt: '小于',
  le: '小于等于',
  between: '介于',
  isEmpty: '为空',
  notEmpty: '不为空'
}

/** 日期字段的操作符用更直白的说法 */
const DATE_OP_LABELS: Record<string, string> = {
  eq: '就是当天',
  ne: '不是当天',
  ge: '不早于',
  le: '不晚于',
  between: '介于'
}

export const opLabel = (op: string, type?: FilterFieldType) => {
  if (type === 'date' && DATE_OP_LABELS[op]) return DATE_OP_LABELS[op]
  return OP_LABELS[op] || op
}

/** 条件 → 中文短语（如：数量 大于 100） */
export const formatCond = (cond: FilterCond, fields: FilterField[]) => {
  const f = fields.find((x) => x.prop === cond.field)
  const label = f ? f.label : cond.field
  const op = opLabel(cond.op, f?.type)
  if (NO_VALUE_OPS.includes(cond.op)) return `${label} ${op}`
  const disp = (v: any) => {
    if (v === undefined || v === null || v === '') return '…'
    if (f?.type === 'enum') {
      const o = f.options?.find((x) => String(x.value) === String(v))
      return o ? o.label : String(v)
    }
    return String(v)
  }
  if (cond.op === 'between') {
    return `${label} ${op} ${disp(cond.value)} ~ ${disp(cond.value2)}`
  }
  return `${label} ${op} ${disp(cond.value)}`
}

// ============ 通用操作符集合 ============
const TEXT_OPS = ['contains', 'eq', 'ne', 'startsWith', 'notEmpty', 'isEmpty']
const DATE_OPS = ['ge', 'le', 'between', 'eq', 'isEmpty', 'notEmpty']
const ENUM_OPS = ['eq', 'ne']
const NUM_OPS = ['eq', 'ne', 'gt', 'ge', 'lt', 'le', 'between']

// ============ PMS 周报「需求任务跟踪」自定义筛选字段 ============
// 字段名对应 DemandTrackItemVO 前端字段（周报需求跟踪板块为前端内存过滤，不落库）。

export const createDemandTrackFilterFields = (): FilterField[] => [
  { prop: 'title', label: '需求 / 任务名称', type: 'text', ops: TEXT_OPS },
  {
    prop: 'source',
    label: '来源',
    type: 'enum',
    ops: ENUM_OPS,
    options: [
      { value: 'oa', label: 'OA提报' },
      { value: 'daily', label: '日常任务' }
    ]
  },
  {
    prop: 'status',
    label: '状态',
    type: 'enum',
    ops: ENUM_OPS,
    options: [
      { value: 'received', label: '未开始' },
      { value: 'confirmed', label: '已确认' },
      { value: 'started', label: '进行中' },
      { value: 'completed', label: '已完成' }
    ]
  },
  { prop: 'executorName', label: '执行人', type: 'text', ops: TEXT_OPS },
  { prop: 'receiveTime', label: '接收时间', type: 'date', ops: DATE_OPS },
  { prop: 'expectDate', label: '期望完成', type: 'date', ops: DATE_OPS }
]
