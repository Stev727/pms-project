<template>
  <div class="p-20px">
    <!-- 筛选区：公司下拉（普通用户只能选择自己的公司）+ 项目名称搜索（时间范围已按确认去除） -->
    <ContentWrap>
      <el-form :inline="true" class="mb-0">
        <el-form-item v-if="companyOptions.length > 0" label="公司">
          <el-select v-model="selectedCompanyId" placeholder="全部公司" clearable filterable style="width: 260px" @change="loadData">
            <el-option v-for="c in companyOptions" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="项目名称">
          <el-input
            v-model="searchProjectName"
            placeholder="输入项目名称搜索，全部图表联动过滤"
            clearable
            style="width: 260px"
            @clear="handleSearch"
            @keyup.enter="handleSearch"
          >
            <template #prefix><Icon icon="ep:search" /></template>
          </el-input>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- ============ 模块①-1：不同状态的项目个数（KPI 卡片） ============ -->
    <el-row :gutter="16" class="mb-16px">
      <el-col :xs="12" :sm="6" v-for="card in projectStatusCards" :key="card.label">
        <ContentWrap>
          <div class="kpi-card">
            <div class="kpi-value" :style="{ color: card.color }">{{ card.value }}<span class="kpi-unit">个</span></div>
            <div class="kpi-label">{{ card.label }}</div>
            <div class="kpi-bar" :style="{ background: card.color }"></div>
          </div>
        </ContentWrap>
      </el-col>
    </el-row>

    <!-- ============ 模块①-2 项目状态分布环形图 + 模块③ 延期任务排行榜 ============ -->
    <el-row :gutter="16" class="mb-16px">
      <el-col :xs="24" :sm="24" :md="10">
        <el-card header="项目状态分布">
          <div v-if="scopedProjects.length === 0" class="text-center text-gray py-40px">暂无项目数据</div>
          <div v-show="scopedProjects.length > 0" ref="statusRingRef" style="width: 100%; height: 320px"></div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="24" :md="14">
        <el-card header="延期任务排行榜（按负责人）">
          <div v-if="delayByOwner.length === 0" class="text-center text-gray py-40px">暂无延期任务 🎉</div>
          <div v-show="delayByOwner.length > 0" ref="delayRankRef" :style="{ width: '100%', height: delayRankChartHeight }"></div>
        </el-card>
      </el-col>
    </el-row>

    <!-- ============ 模块②：每个项目的进度百分比（全项目条形图，降序） ============ -->
    <el-card class="mb-16px" header="项目进度（全部项目，按进度降序）">
      <div v-if="progressRankData.length === 0" class="text-center text-gray py-40px">暂无项目数据</div>
      <div v-show="progressRankData.length > 0" ref="progressRankRef" :style="{ width: '100%', height: progressChartHeight }"></div>
    </el-card>

    <!-- ============ 模块④：从项目维度统计任务状态（堆积柱状图） ============ -->
    <el-card class="mb-16px" header="项目任务状态（按项目维度）">
      <div v-if="taskByProject.length === 0" class="text-center text-gray py-40px">暂无任务数据</div>
      <div v-show="taskByProject.length > 0" ref="taskByProjectRef" :style="{ width: '100%', height: taskByProjectChartHeight }"></div>
    </el-card>

    <!-- ============ 模块⑤：每个项目的任务状态饼图（全部项目平铺网格） ============ -->
    <el-card class="mb-16px" header="项目任务状态饼图（每个项目）">
      <div v-if="pieGridProjects.length === 0" class="text-center text-gray py-40px">暂无有任务的项目</div>
      <div v-show="pieGridProjects.length > 0" ref="pieGridRef" :style="{ width: '100%', height: pieGridChartHeight }"></div>
    </el-card>

    <!-- ============ 模块⑥：从人员维度统计任务状态（堆积柱状图） ============ -->
    <el-card header="任务状态（按人员维度）">
      <div v-if="taskByOwner.length === 0" class="text-center text-gray py-40px">暂无任务数据</div>
      <div v-show="taskByOwner.length > 0" ref="taskByOwnerRef" :style="{ width: '100%', height: taskByOwnerChartHeight }"></div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
/**
 * PMS BI 看板（2026-12-16 全量重构版）
 *
 * 需求：按公司（部门）维度统计，6 模块：
 *  ① 不同状态的项目个数（KPI 卡 + 环形图）
 *  ② 每个项目的进度百分比（全项目横向条形图降序）
 *  ③ 延期任务排行榜（按负责人，红色柱状降序）
 *  ④ 项目维度任务状态堆积柱状图
 *  ⑤ 每个项目的任务状态饼图（全部项目平铺网格）
 *  ⑥ 人员维度任务状态堆积柱状图
 *
 * 统一颜色规范（与甘特图一致）：绿 #00B42A=已完成，黄 #FF9A2E=进行中，红 #F53F3F=未完成/延期
 * 数据源：/pms/dashboard/{projects,tasks}（后端 PmsDataScopeService 按超管/部门负责人/普通用户三档过滤）
 * 部门筛选器选中后后端按 deptId 二次过滤（含下级部门），所有图表联动。
 *
 * 口径（与周报/甘特图保持一致）：
 *  任务三分类：已完成=completed+completion_pending_review；进行中=in_progress+pending_accept+pending_review；
 *             未完成=not_started+delayed+rejected；已暂停/已取消不计数
 *  延期任务：超过计划结束日期未完成（calcDelayDays 现有口径）
 *  项目状态：未开始=立项中+规划中；进行中=in_progress/active；已延期=delayed；已完成=completed+archived
 */
import {
  getDashboardProjects,
  getDashboardTasks,
  getSelectableCompanies,
  PmsDeptVO
} from '@/api/pms/dashboard'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { calcDelayDays } from '../pms-utils'
import { useUserNames } from '@/hooks/pms/useUserNames'

defineOptions({ name: 'PmsDashboard' })

const { getUserName, ensureLoaded: ensureUsersLoaded } = useUserNames()

// ==================== 统一颜色规范 ====================
const C = {
  green: '#00B42A',   // 已完成
  yellow: '#FF9A2E',  // 进行中
  red: '#F53F3F',    // 未完成 / 延期 / 未开始
  darkRed: '#CB2634', // 已延期（深红区分）
  gray: '#86909C'    // 已取消
} as const

// ==================== 状态 ====================
const projectList = ref<any[]>([])
const taskList = ref<any[]>([])
// 公司下拉（2026-12-16）：普通用户只能选择自己的公司（后端只返回自己公司，仅 1 个选项）
const companyOptions = ref<PmsDeptVO[]>([])
const selectedCompanyId = ref<number | string | undefined>(undefined)
// 项目名称搜索（联动全部图表）
const searchProjectName = ref('')

// ==================== 状态分类口径 ====================
/** 任务三分类：done/doing/todo/skip(已暂停/已取消不计数) */
const taskCat = (t: any): 'done' | 'doing' | 'todo' | 'skip' => {
  switch (t.completeStatus) {
    case 'completed':
    case 'completion_pending_review':
      return 'done'
    case 'in_progress':
    case 'pending_accept':
    case 'pending_review':
      return 'doing'
    case 'not_started':
    case 'delayed':
    case 'rejected':
      return 'todo'
    default:
      return 'skip'
  }
}

/** 项目状态分类：notStart/doing/delayed/done/cancelled */
const projectCat = (p: any): 'notStart' | 'doing' | 'delayed' | 'done' | 'cancelled' => {
  switch (p.status) {
    case 'completed':
    case 'archived':
      return 'done'
    case 'in_progress':
    case 'active':
      return 'doing'
    case 'delayed':
      return 'delayed'
    case 'cancelled':
      return 'cancelled'
    default:
      return 'notStart' // initiating / planning
  }
}

// ==================== 范围过滤（项目名搜索联动） ====================
const matchingProjectIds = computed<Set<string> | null>(() => {
  const kw = searchProjectName.value.trim().toLowerCase()
  if (!kw) return null
  return new Set(
    projectList.value
      .filter(p => p.projectName && p.projectName.toLowerCase().includes(kw))
      .map(p => String(p.projectId))
  )
})

// 搜索范围内的项目（排除模板；归档计入"已完成"统计）
const scopedProjects = computed(() => {
  const ids = matchingProjectIds.value
  return projectList.value.filter(p =>
    p.projectType !== 'standard_template' && (ids == null || ids.has(String(p.projectId)))
  )
})

// 搜索范围内的任务（跟着项目过滤）
const scopedTasks = computed(() => {
  const ids = matchingProjectIds.value
  if (ids == null) return taskList.value
  return taskList.value.filter(t => ids.has(String(t.projectId)))
})

// ==================== 模块①：项目状态统计 ====================
const projectStatusStats = computed(() => {
  let notStart = 0, doing = 0, delayed = 0, done = 0, cancelled = 0
  scopedProjects.value.forEach(p => {
    switch (projectCat(p)) {
      case 'notStart': notStart++; break
      case 'doing': doing++; break
      case 'delayed': delayed++; break
      case 'done': done++; break
      case 'cancelled': cancelled++; break
    }
  })
  return { notStart, doing, delayed, done, cancelled, total: notStart + doing + delayed + done + cancelled }
})

const projectStatusCards = computed(() => {
  const s = projectStatusStats.value
  return [
    { label: '未开始项目', value: s.notStart, color: C.red },
    { label: '进行中项目', value: s.doing, color: C.yellow },
    { label: '已延期项目', value: s.delayed, color: C.darkRed },
    { label: '已完成项目', value: s.done, color: C.green }
  ]
})

// ==================== 模块②：项目进度排行（降序） ====================
// 2026-12-17 修复「BI进度与项目列表不一致」：
// /pms/dashboard/projects 返回的 progress 是库里的过期值（DashboardController 直查 Mapper 不复算），
// 而项目列表页后端 fillProjectProgress 实时复算（progress = 严格 completed 任务数 × 100 / 全部任务数）。
// 这里按同口径从前端任务数据复算，保证 BI 与项目列表所见一致；
// 项目无任务时回退字段值（与项目列表 fillProjectProgress 早退行为一致）。
const progressRankData = computed(() => {
  const tasksByProject = new Map<string, any[]>()
  scopedTasks.value.forEach(t => {
    const pid = String(t.projectId)
    if (!tasksByProject.has(pid)) tasksByProject.set(pid, [])
    tasksByProject.get(pid)!.push(t)
  })
  return scopedProjects.value
    .map(p => {
      const ptasks = tasksByProject.get(String(p.projectId)) || []
      let progress: number
      if (ptasks.length > 0) {
        const completed = ptasks.filter(t => t.completeStatus === 'completed').length
        // Math.floor 与后端 (int)(completed * 100 / total) 的截断除法一致
        progress = Math.floor(completed * 100 / ptasks.length)
      } else {
        progress = p.progress || 0
      }
      return {
        name: p.projectName || '-',
        progress: Math.max(0, Math.min(100, progress)),
        cat: projectCat(p)
      }
    })
    .sort((a, b) => b.progress - a.progress)
})

const progressChartHeight = computed(() => {
  const n = progressRankData.value.length
  if (n === 0) return '300px'
  return Math.max(300, n * 26 + 70) + 'px'
})

// ==================== 模块③：延期任务排行榜（按负责人） ====================
// 2026-12-17 修复：生产 159 个延期任务中 51 个无 mainOwnerId 被静默排除，
// 排行榜总数与任务列表所见对不上 → 无负责人的延期任务归入「未分配」桶
const delayByOwner = computed(() => {
  const counter = new Map<string, number>()
  scopedTasks.value.forEach(t => {
    if (calcDelayDays(t.planEndDate, t.completeStatus) > 0) {
      const key = t.mainOwnerId ? String(t.mainOwnerId) : '__unassigned__'
      counter.set(key, (counter.get(key) || 0) + 1)
    }
  })
  return Array.from(counter.entries())
    .map(([ownerId, count]) => ({
      name: ownerId === '__unassigned__' ? '未分配' : getUserName(Number(ownerId)),
      count
    }))
    .sort((a, b) => b.count - a.count)
})

const delayRankChartHeight = computed(() => {
  const n = delayByOwner.value.length
  // 与左侧环形图等高（320px），人少时不拉高
  return Math.max(280, Math.min(320, n * 34 + 80)) + 'px'
})

// ==================== 模块④：项目维度任务状态 ====================
const taskByProject = computed(() => {
  const projectNameById = new Map(scopedProjects.value.map(p => [String(p.projectId), p.projectName || '-']))
  const stat = new Map<string, { done: number; doing: number; todo: number }>()
  scopedTasks.value.forEach(t => {
    const cat = taskCat(t)
    if (cat === 'skip') return
    const pid = String(t.projectId)
    if (!projectNameById.has(pid)) return
    const row = stat.get(pid) || { done: 0, doing: 0, todo: 0 }
    row[cat]++
    stat.set(pid, row)
  })
  return Array.from(stat.entries())
    .map(([pid, v]) => ({ name: projectNameById.get(pid) as string, ...v, total: v.done + v.doing + v.todo }))
    .sort((a, b) => b.total - a.total)
})

const taskByProjectChartHeight = computed(() => {
  const n = taskByProject.value.length
  if (n === 0) return '300px'
  return Math.max(300, Math.min(560, n * 18 + 120)) + 'px'
})

// ==================== 模块⑤：每个项目的任务状态饼图网格 ====================
const pieGridProjects = computed(() => {
  return taskByProject.value.filter(p => p.total > 0)
})

const PIE_GRID_COLS = 4
const PIE_GRID_ROW_H = 230

const pieGridChartHeight = computed(() => {
  const rows = Math.ceil(pieGridProjects.value.length / PIE_GRID_COLS) || 1
  return rows * PIE_GRID_ROW_H + 'px'
})

// ==================== 模块⑥：人员维度任务状态 ====================
const taskByOwner = computed(() => {
  const stat = new Map<string, { done: number; doing: number; todo: number }>()
  scopedTasks.value.forEach(t => {
    const cat = taskCat(t)
    if (cat === 'skip' || !t.mainOwnerId) return
    const key = String(t.mainOwnerId)
    const row = stat.get(key) || { done: 0, doing: 0, todo: 0 }
    row[cat]++
    stat.set(key, row)
  })
  return Array.from(stat.entries())
    .map(([ownerId, v]) => ({ name: getUserName(Number(ownerId)), ...v, total: v.done + v.doing + v.todo }))
    .sort((a, b) => b.total - a.total)
})

const taskByOwnerChartHeight = computed(() => {
  const n = taskByOwner.value.length
  if (n === 0) return '300px'
  return Math.max(300, Math.min(560, n * 34 + 120)) + 'px'
})

// ==================== 图表渲染 ====================
const statusRingRef = ref<HTMLElement>()
const delayRankRef = ref<HTMLElement>()
const progressRankRef = ref<HTMLElement>()
const taskByProjectRef = ref<HTMLElement>()
const pieGridRef = ref<HTMLElement>()
const taskByOwnerRef = ref<HTMLElement>()

const chartInstances: echarts.ECharts[] = []

const getOrCreateChart = (el: HTMLElement | undefined): echarts.ECharts | null => {
  if (!el) return null
  const existing = chartInstances.find(c => c.getDom() === el)
  if (existing) {
    existing.clear()
    return existing
  }
  const chart = echarts.init(el)
  chartInstances.push(chart)
  return chart
}

const renderAllCharts = () => {
  renderStatusRing()
  renderDelayRank()
  renderProgressRank()
  renderTaskByProject()
  renderPieGrid()
  renderTaskByOwner()
}

// ---- 模块①-2 环形图 ----
const renderStatusRing = () => {
  const chart = getOrCreateChart(statusRingRef.value)
  if (!chart) return
  const s = projectStatusStats.value
  const data = [
    { name: '未开始', value: s.notStart, itemStyle: { color: C.red } },
    { name: '进行中', value: s.doing, itemStyle: { color: C.yellow } },
    { name: '已延期', value: s.delayed, itemStyle: { color: C.darkRed } },
    { name: '已完成', value: s.done, itemStyle: { color: C.green } },
    { name: '已取消', value: s.cancelled, itemStyle: { color: C.gray } }
  ].filter(d => d.value > 0)
  chart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c}个 ({d}%)' },
    legend: { bottom: 0, icon: 'circle' },
    title: {
      text: String(s.total),
      subtext: '项目总数',
      left: 'center',
      top: '36%',
      textStyle: { fontSize: 28, fontWeight: 700, color: '#1D2129' },
      subtextStyle: { fontSize: 12, color: '#86909C' }
    },
    series: [{
      type: 'pie',
      radius: ['42%', '62%'],
      center: ['50%', '44%'],
      avoidLabelOverlap: true,
      itemStyle: { borderRadius: 4, borderColor: '#fff', borderWidth: 2 },
      label: { show: true, formatter: '{b} {d}%', fontSize: 12 },
      data
    }]
  })
}

// ---- 模块③ 延期任务排行榜 ----
const renderDelayRank = () => {
  const chart = getOrCreateChart(delayRankRef.value)
  if (!chart) return
  const rows = delayByOwner.value
  chart.setOption({
    tooltip: { trigger: 'axis', formatter: (p: any) => `${p[0].name}：延期任务 ${p[0].value} 个` },
    grid: { left: 10, right: 24, top: 20, bottom: 10, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map(r => r.name),
      axisLabel: { interval: 0, rotate: rows.length > 8 ? 40 : 0, fontSize: 11 }
    },
    yAxis: { type: 'value', minInterval: 1, name: '延期任务数' },
    series: [{
      type: 'bar',
      data: rows.map(r => r.count),
      barMaxWidth: 36,
      itemStyle: { color: C.red, borderRadius: [4, 4, 0, 0] },
      label: { show: true, position: 'top', fontWeight: 600, color: '#1D2129' }
    }]
  })
}

// ---- 模块② 项目进度横向条形图 ----
const renderProgressRank = () => {
  const chart = getOrCreateChart(progressRankRef.value)
  if (!chart) return
  const rows = progressRankData.value
  const colorOf = (cat: string) => {
    if (cat === 'done') return C.green
    if (cat === 'delayed' || cat === 'notStart') return C.red
    return C.yellow
  }
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (p: any) => `${p[0].name}：${p[0].value}%`
    },
    grid: { left: 10, right: 48, top: 10, bottom: 10, containLabel: true },
    xAxis: { type: 'value', max: 100, axisLabel: { formatter: '{value}%' } },
    yAxis: {
      type: 'category',
      // echarts 类目轴自下而上，reverse 后最大值在顶部
      data: rows.map(r => r.name).reverse(),
      axisLabel: { width: 150, overflow: 'truncate', fontSize: 11 }
    },
    series: [{
      type: 'bar',
      data: rows.map(r => ({ value: r.progress, itemStyle: { color: colorOf(r.cat), borderRadius: [0, 3, 3, 0] } })).reverse(),
      barMaxWidth: 16,
      label: { show: true, position: 'right', formatter: '{c}%', fontSize: 11 }
    }]
  })
}

// ---- 模块④ 项目维度任务状态堆积柱状图 ----
const renderTaskByProject = () => {
  const chart = getOrCreateChart(taskByProjectRef.value)
  if (!chart) return
  const rows = taskByProject.value
  const names = rows.map(r => r.name)
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: any) => {
        let html = params[0].name
        let total = 0
        params.forEach((p: any) => { total += p.value })
        params.forEach((p: any) => { html += `<br/>${p.marker}${p.seriesName}：${p.value}（${total > 0 ? Math.round(p.value / total * 100) : 0}%）` })
        html += `<br/>合计：${total}`
        return html
      }
    },
    legend: { top: 0 },
    grid: { left: 10, right: 10, top: 34, bottom: 10, containLabel: true },
    xAxis: {
      type: 'category',
      data: names,
      axisLabel: {
        interval: names.length > 20 ? 'auto' : 0,
        rotate: names.length > 6 ? 32 : 0,
        fontSize: 11,
        formatter: (n: string) => (n.length > 8 ? n.slice(0, 8) + '…' : n)
      }
    },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      { name: '已完成', type: 'bar', stack: 'total', data: rows.map(r => r.done), itemStyle: { color: C.green }, barMaxWidth: 36, label: { show: true, position: 'inside', formatter: (p: any) => (p.value > 0 ? p.value : '') } },
      { name: '进行中', type: 'bar', stack: 'total', data: rows.map(r => r.doing), itemStyle: { color: C.yellow }, label: { show: true, position: 'inside', formatter: (p: any) => (p.value > 0 ? p.value : '') } },
      { name: '未完成', type: 'bar', stack: 'total', data: rows.map(r => r.todo), itemStyle: { color: C.red, borderRadius: [3, 3, 0, 0] }, label: { show: true, position: 'inside', formatter: (p: any) => (p.value > 0 ? p.value : '') } }
    ]
  })
}

// ---- 模块⑤ 项目任务状态饼图网格（单 echarts 多 pie series 平铺） ----
const renderPieGrid = () => {
  const chart = getOrCreateChart(pieGridRef.value)
  if (!chart) return
  const rows = pieGridProjects.value
  if (rows.length === 0) return

  const cols = PIE_GRID_COLS
  const cellW = chart.getWidth() / cols
  const cellH = PIE_GRID_ROW_H
  const radius = Math.min(cellW, cellH) * 0.26

  const titles: any[] = []
  const series: any[] = []
  rows.forEach((p, i) => {
    const col = i % cols
    const row = Math.floor(i / cols)
    const cx = col * cellW + cellW / 2
    const cy = row * cellH + cellH / 2 + 14
    titles.push({
      text: p.name.length > 12 ? p.name.slice(0, 12) + '…' : p.name,
      left: col * cellW,
      top: row * cellH,
      width: cellW,
      overflow: 'truncate',
      textAlign: 'center',
      textStyle: { fontSize: 13, fontWeight: 600, color: '#1D2129' }
    })
    series.push({
      name: p.name,
      type: 'pie',
      radius: [radius * 0.55, radius],
      center: [cx, cy],
      avoidLabelOverlap: true,
      itemStyle: { borderRadius: 3, borderColor: '#fff', borderWidth: 1 },
      label: { fontSize: 10, formatter: '{b} {c}\n{d}%' },
      labelLine: { length: 6, length2: 6 },
      data: [
        { name: '已完成', value: p.done, itemStyle: { color: C.green } },
        { name: '进行中', value: p.doing, itemStyle: { color: C.yellow } },
        { name: '未完成', value: p.todo, itemStyle: { color: C.red } }
      ].filter(d => d.value > 0)
    })
  })

  chart.setOption({
    tooltip: {
      trigger: 'item',
      formatter: (p: any) => `${p.seriesName}<br/>${p.marker}${p.name}：${p.value} 个（${p.percent}%）`
    },
    legend: {
      top: 0,
      data: [
        { name: '已完成', itemStyle: { color: C.green } },
        { name: '进行中', itemStyle: { color: C.yellow } },
        { name: '未完成', itemStyle: { color: C.red } }
      ]
    },
    title: titles,
    series
  })
}

// ---- 模块⑥ 人员维度任务状态堆积柱状图 ----
const renderTaskByOwner = () => {
  const chart = getOrCreateChart(taskByOwnerRef.value)
  if (!chart) return
  const rows = taskByOwner.value
  const names = rows.map(r => r.name)
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: any) => {
        let html = params[0].name
        let total = 0
        params.forEach((p: any) => { total += p.value })
        params.forEach((p: any) => { html += `<br/>${p.marker}${p.seriesName}：${p.value}（${total > 0 ? Math.round(p.value / total * 100) : 0}%）` })
        html += `<br/>合计：${total}`
        return html
      }
    },
    legend: { top: 0 },
    grid: { left: 10, right: 10, top: 34, bottom: 10, containLabel: true },
    xAxis: {
      type: 'category',
      data: names,
      axisLabel: { interval: names.length > 20 ? 'auto' : 0, rotate: names.length > 8 ? 40 : 0, fontSize: 11 }
    },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      { name: '已完成', type: 'bar', stack: 'total', data: rows.map(r => r.done), itemStyle: { color: C.green }, barMaxWidth: 36, label: { show: true, position: 'inside', formatter: (p: any) => (p.value > 0 ? p.value : '') } },
      { name: '进行中', type: 'bar', stack: 'total', data: rows.map(r => r.doing), itemStyle: { color: C.yellow }, label: { show: true, position: 'inside', formatter: (p: any) => (p.value > 0 ? p.value : '') } },
      { name: '未完成', type: 'bar', stack: 'total', data: rows.map(r => r.todo), itemStyle: { color: C.red, borderRadius: [3, 3, 0, 0] }, label: { show: true, position: 'inside', formatter: (p: any) => (p.value > 0 ? p.value : '') } }
    ]
  })
}

// ==================== 公司下拉初始化 ====================
/**
 * 加载当前用户可选公司（后端按数据范围返回）：
 * - 普通用户：仅自己所在公司（1 个选项）→ 自动选中并锁定视角
 * - 超管/全局权限：全部公司 → 默认不选（=全部公司数据），可切换
 */
const loadCompanies = async () => {
  try {
    const list = await getSelectableCompanies()
    companyOptions.value = list || []
    if (companyOptions.value.length === 1) {
      // 普通用户只有自己公司：自动选中
      selectedCompanyId.value = companyOptions.value[0].id
    }
  } catch (e) {
    // 公司列表加载失败不影响主流程：不显示筛选器即可
    console.warn('加载可选公司失败', e)
  }
}

// ==================== 数据加载 ====================
const loadData = async () => {
  try {
    const deptParam = selectedCompanyId.value || undefined
    const [projects, tasks] = await Promise.all([
      getDashboardProjects(deptParam),
      getDashboardTasks(deptParam)
    ])
    projectList.value = projects || []
    taskList.value = tasks || []
    await ensureUsersLoaded()
    nextTick(() => renderAllCharts())
  } catch (e) {
    console.error('加载仪表盘数据失败', e)
    ElMessage.error('加载仪表盘数据失败，请重试')
  }
}

// ==================== 项目名称搜索（防抖联动重绘） ====================
const handleSearch = () => {
  nextTick(() => renderAllCharts())
}
let searchTimer: ReturnType<typeof setTimeout> | null = null
watch(searchProjectName, () => {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => handleSearch(), 300)
})

// ==================== 生命周期 ====================
const handleResize = () => chartInstances.forEach(c => c.resize())

onMounted(async () => {
  await loadCompanies()
  await loadData()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  chartInstances.forEach(c => c.dispose())
  chartInstances.length = 0
})
</script>

<style scoped>
.kpi-card {
  position: relative;
  text-align: center;
  padding: 18px 12px 22px;
  overflow: hidden;
}
.kpi-value {
  font-size: 34px;
  font-weight: 700;
  line-height: 1.2;
}
.kpi-unit {
  font-size: 13px;
  font-weight: 400;
  margin-left: 4px;
  color: #86909C;
}
.kpi-label {
  margin-top: 4px;
  font-size: 13px;
  color: #4E5969;
}
.kpi-bar {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 4px;
  border-radius: 0 0 2px 2px;
}
</style>
