<template>
  <span class="pms-fb-ref">
    <el-badge :value="appliedCount" :hidden="!appliedCount" :offset="[8, 0]">
      <el-button @click="visible = true">
        <Icon icon="ep:filter" class="mr-4px" />自定义筛选
      </el-button>
    </el-badge>
    <el-dialog
      v-model="visible"
      title="自定义筛选"
      width="640px"
      append-to-body
      :close-on-click-modal="false"
      class="pms-fb-dialog"
    >
      <div class="pms-fb">
        <div class="pms-fb-head">
          <div class="pms-fb-title">
            筛选条件 <span class="pms-fb-sub">以下条件需同时满足（且）</span>
          </div>
          <el-button link type="danger" size="small" :disabled="!draft.length" @click="draft = []">
            清空条件
          </el-button>
        </div>

        <div v-if="!draft.length" class="pms-fb-empty">还没有条件，点下方「添加条件」自定义筛选内容</div>

        <div v-for="(c, i) in draft" :key="c._key" class="pms-fb-row">
          <el-select v-model="c.field" filterable class="fb-field" @change="onFieldChange(c)">
            <el-option v-for="f in fields" :key="f.prop" :label="f.label" :value="f.prop" />
          </el-select>
          <el-select v-model="c.op" class="fb-op" @change="onOpChange(c)">
            <el-option v-for="o in opsOf(c.field)" :key="o" :label="opLabel(o, typeOf(c.field))" :value="o" />
          </el-select>

          <div class="fb-val">
            <template v-if="noValue(c)">
              <span class="fb-none">无需填写值</span>
            </template>
            <template v-else>
              <el-select v-if="typeOf(c.field) === 'enum'" v-model="c.value" placeholder="请选择" class="fb-in">
                <el-option v-for="o in optionsOf(c.field)" :key="o.value" :label="o.label" :value="o.value" />
              </el-select>
              <el-date-picker
                v-else-if="typeOf(c.field) === 'date'"
                v-model="c.value"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="选日期"
                class="fb-in"
              />
              <el-input
                v-else-if="typeOf(c.field) === 'number'"
                v-model="c.value"
                type="number"
                placeholder="输入数值"
                class="fb-in"
                @keyup.enter="apply"
              />
              <el-input
                v-else
                v-model="c.value"
                placeholder="输入内容"
                class="fb-in"
                @keyup.enter="apply"
              />

              <template v-if="c.op === 'between'">
                <span class="fb-sep">至</span>
                <el-date-picker
                  v-if="typeOf(c.field) === 'date'"
                  v-model="c.value2"
                  type="date"
                  value-format="YYYY-MM-DD"
                  placeholder="结束日期"
                  class="fb-in"
                />
                <el-input
                  v-else
                  v-model="c.value2"
                  type="number"
                  placeholder="上限"
                  class="fb-in"
                  @keyup.enter="apply"
                />
              </template>
            </template>
          </div>

          <el-button link type="danger" class="fb-del" title="删除条件" @click="draft.splice(i, 1)">
            <Icon icon="ep:delete" />
          </el-button>
        </div>
      </div>

      <template #footer>
        <div class="pms-fb-foot">
          <el-button size="small" plain @click="addRow">
            <Icon icon="ep:plus" class="mr-4px" />添加条件
          </el-button>
          <div>
            <el-button size="small" @click="visible = false">取消</el-button>
            <el-button size="small" type="primary" @click="apply">应用筛选</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </span>
</template>

<script lang="ts" setup>
import { NO_VALUE_OPS, opLabel, type FilterCond, type FilterField } from '../utils/filterBuilder'

/**
 * 自定义筛选（条件构造器）：字段 → 条件 → 值，多条条件同时满足（AND）
 * 用法：<FilterBuilder v-model="customFilters" :fields="filterFields" @change="onFilterChange" />
 * 说明：字段 / 操作符由父页面按后端白名单传进来；条件不落库，只在本页生效。
 * 2026-12-26 从 QMS 同步，裁剪 material / supplier 远程选择类型（PMS 无物料/供应商领域）。
 */
defineOptions({ name: 'PmsFilterBuilder' })

const props = defineProps<{
  modelValue: FilterCond[]
  fields: FilterField[]
}>()
const emit = defineEmits<{
  (e: 'update:modelValue', value: FilterCond[]): void
  (e: 'change', value: FilterCond[]): void
}>()

const message = useMessage()

interface Row extends FilterCond {
  _key: number
}
let seq = 0

const visible = ref(false)
const draft = ref<Row[]>([])

const fieldOf = (prop: string) => props.fields.find((f) => f.prop === prop)
const typeOf = (prop: string) => fieldOf(prop)?.type || 'text'
const opsOf = (prop: string) => fieldOf(prop)?.ops || []
const optionsOf = (prop: string) => fieldOf(prop)?.options || []
const noValue = (c: Row) => NO_VALUE_OPS.includes(c.op)

/** 已应用的条件数（按钮角标） */
const appliedCount = computed(() => (props.modelValue || []).length)

const hasValue = (v: any) => v !== undefined && v !== null && String(v).trim() !== ''

/** 条件是否填写完整（不完整的行应用时忽略） */
const isValid = (c: Row) => {
  if (!c.field || !c.op) return false
  if (NO_VALUE_OPS.includes(c.op)) return true
  if (!hasValue(c.value)) return false
  if (c.op === 'between' && !hasValue(c.value2)) return false
  if (typeOf(c.field) === 'number') {
    if (Number.isNaN(Number(c.value))) return false
    if (c.op === 'between' && Number.isNaN(Number(c.value2))) return false
  }
  return true
}

const addRow = () => {
  const f = props.fields[0]
  if (!f) return
  draft.value.push({ _key: ++seq, field: f.prop, op: f.ops[0], value: '', value2: '' })
}

const onFieldChange = (c: Row) => {
  const ops = opsOf(c.field)
  c.op = ops[0] || 'eq'
  c.value = ''
  c.value2 = ''
}

const onOpChange = (c: Row) => {
  if (NO_VALUE_OPS.includes(c.op)) {
    c.value = ''
    c.value2 = ''
  }
}

/** 打开弹层：拷贝已应用的条件到草稿；没有条件时默认给一行 */
const openDraft = () => {
  draft.value = (props.modelValue || []).map((c) => ({ ...c, _key: ++seq }))
  if (!draft.value.length) addRow()
}

watch(visible, (v) => {
  if (v) openDraft()
})

const apply = () => {
  const validRows = draft.value.filter(isValid)
  if (validRows.length < draft.value.length) {
    message.warning('有未填写完整的条件，已自动忽略')
  }
  const cleaned: FilterCond[] = validRows.map((c) => {
    const out: FilterCond = { field: c.field, op: c.op }
    if (!NO_VALUE_OPS.includes(c.op)) {
      out.value = typeOf(c.field) === 'number' ? Number(c.value) : c.value
      if (c.op === 'between') {
        out.value2 = typeOf(c.field) === 'number' ? Number(c.value2) : c.value2
      }
    }
    return out
  })
  emit('update:modelValue', cleaned)
  emit('change', cleaned)
  visible.value = false
}
</script>

<style scoped>
.pms-fb-ref {
  display: inline-flex;
}
.pms-fb-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.pms-fb-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.pms-fb-sub {
  margin-left: 4px;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}
.pms-fb-empty {
  padding: 6px 0 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.pms-fb-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}
.fb-field {
  flex-shrink: 0;
  width: 150px;
}
.fb-op {
  flex-shrink: 0;
  width: 122px;
}
.fb-val {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
  min-width: 0;
}
.fb-val > .fb-in {
  width: 100%;
  min-width: 0;
}
.fb-sep {
  flex-shrink: 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.fb-none {
  padding-left: 4px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
.fb-del {
  flex-shrink: 0;
}
.pms-fb-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}
</style>
