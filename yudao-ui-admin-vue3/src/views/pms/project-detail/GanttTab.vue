<template>
  <div class="gantt-container">
    <!-- 工具栏 -->
    <div class="gantt-toolbar">
      <div class="toolbar-left">
        <el-button-group size="small">
          <el-button @click="expandAll">展开全部</el-button>
          <el-button @click="collapseAll">折叠全部</el-button>
        </el-button-group>
        <el-divider direction="vertical" />
        <span class="toolbar-label">视图：</span>
        <el-radio-group v-model="viewMode" size="small" @change="changeViewMode">
          <el-radio-button :value="'phase'">阶段</el-radio-button>
          <el-radio-button :value="'task'">任务</el-radio-button>
        </el-radio-group>
      </div>
      <div class="toolbar-right">
        <el-checkbox v-model="showCritical" @change="renderGantt">显示关键路径</el-checkbox>
        <el-checkbox v-model="showToday" @change="renderGantt">显示今日线</el-checkbox>
        <el-checkbox v-model="showLinks" @change="renderGantt">显示依赖线</el-checkbox>
        <el-divider direction="vertical" />
        <span class="toolbar-label">刻度：</span>
        <el-radio-group v-model="scale" size="small" @change="changeScale">
          <el-radio-button value="week">周</el-radio-button>
          <el-radio-button value="month">月</el-radio-button>
          <el-radio-button value="quarter">季</el-radio-button>
          <el-radio-button value="year">年</el-radio-button>
        </el-radio-group>
        <el-button size="small" @click="goToday">今天</el-button>
      </div>
    </div>

    <!-- 甘特图区域 -->
    <div ref="ganttRef" class="gantt-chart"></div>

    <!-- 图例 -->
    <div class="gantt-legend">
      <span class="legend-item"><span class="legend-color" style="background: #00B42A"></span>已完成</span>
      <span class="legend-item"><span class="legend-color" style="background: #FF9A2E"></span>进行中</span>
      <span class="legend-item"><span class="legend-color" style="background: #86909C"></span>未开始</span>
      <span class="legend-item"><span class="legend-color" style="background: #F53F3F; border: 2px solid #F53F3F"></span>延期/驳回</span>
      <span class="legend-item"><span class="legend-color" style="background: #86909C; transform: rotate(45deg)"></span>里程碑</span>
      <span class="legend-item"><span class="legend-color" style="background: #fff; border: 2px solid #F53F3F; opacity: 0.6"></span>关键路径</span>
      <span class="legend-item"><span class="legend-link">→</span>前置依赖（FS）</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { TaskVO } from '@/api/pms/task'
import { updateTask } from '@/api/pms/task'
import { StageVO } from '@/api/pms/stage'
import { taskStatusMap, formatDate, calcDelayDays } from '../pms-utils'
import { inclusiveDuration, summarizeStageDates } from '../pms-date-utils'
import { gantt } from 'dhtmlx-gantt'
import 'dhtmlx-gantt/codebase/dhtmlxgantt.css'
import { onMounted, onUnmounted, ref, watch, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { useUserNames } from '@/hooks/pms/useUserNames'

defineOptions({ name: 'GanttTab' })

const props = defineProps<{
  projectId: string
  tasks: TaskVO[]
  stages: StageVO[]
  dependencies?: any[]
}>()

const emit = defineEmits<{
  taskClick: [task: TaskVO]
}>()

const { getUserName } = useUserNames()
const ganttRef = ref<HTMLElement>()
const viewMode = ref('task') // 'phase' | 'task'：阶段视图只展示阶段，任务视图按阶段+任务层级展示
const scale = ref('week') // 2026-12-16 甘特优化：周/月/季/年四档刻度（dhtmlx zoom 统一驱动）
const showCritical = ref(true)
const showToday = ref(true)
const showLinks = ref(true)

let ganttInitialized = false

// ==================== 甘特图配置 ====================
const configGantt = () => {
  gantt.config.row_height = 44
  gantt.config.bar_height = 22
  gantt.config.grid_width = 380
  gantt.config.scale_height = 56
  gantt.config.date_format = '%Y-%m-%d'
  gantt.config.drag_move = viewMode.value === 'task'
  gantt.config.drag_resize = viewMode.value === 'task'
  gantt.config.drag_progress = false
  gantt.config.drag_links = viewMode.value === 'task'
  gantt.config.work_time = false
  gantt.config.show_errors = false
  gantt.config.auto_scheduling = false

  // 列定义
  gantt.config.columns = [
    {
      name: 'text', label: '任务名称', tree: true, width: 200, resize: true
    },
    {
      name: 'owner', label: '负责人', align: 'center', width: 80,
      template: (obj: any) => obj.owner || '-'
    },
    {
      name: 'duration', label: '工期', align: 'center', width: 60,
      template: (obj: any) => obj.duration ? obj.duration + '天' : '-'
    }
  ]

  // 任务条样式（2026-12-16 定稿四色语义）：
  // 绿=已完成（completed/待审核完成）黄=进行中（in_progress/待接收）灰=未开始 红=延期/驳回
  // 关键路径为附加边框强调类，与状态色叠加
  gantt.templates.task_class = (start: any, end: any, task: any) => {
    if (task.type === 'project') return 'gantt-project'
    if (task.milestone) return 'gantt-milestone'
    let cls = ''
    const st = task.status
    if (task.progress >= 1 || st === 'completed' || st === 'completion_pending_review') {
      cls = 'gantt-completed'
    } else if (task.delayed || st === 'delayed' || st === 'rejected') {
      cls = 'gantt-delayed'
    } else if (st === 'in_progress' || st === 'pending_accept') {
      cls = 'gantt-inprogress'
    } else {
      cls = 'gantt-pending'
    }
    if (showCritical.value && task.critical) cls += ' gantt-critical-mark'
    return cls
  }

  // 任务条文本
  gantt.templates.task_text = (start: any, end: any, task: any) => {
    if (task.milestone) return ''
    return `<span style="font-size:11px;color:#fff;">${task.text} ${task.progress ? Math.round(task.progress * 100) + '%' : ''}</span>`
  }

  // 日期格式化
  gantt.templates.date_grid = (date: any) => {
    return gantt.date.date_to_str('%Y-%m-%d')(date)
  }

  // 今日标线
  const markers = []
  if (showToday.value) {
    markers.push({
      start_date: new Date(),
      css: 'today-marker',
      text: '今日',
      title: '今日: ' + formatDate(new Date())
    })
  }
  gantt.config.markers = markers

  // 右键菜单
  gantt.config.context_menu = true
}

// ==================== 时间轴四档刻度（dhtmlx zoom 统一驱动，2026-12-16） ====================
const initZoomLevels = () => {
  if (!gantt.ext || !gantt.ext.zoom) return
  gantt.ext.zoom.init({
    levels: [
      {
        // 周档：上层按周（含起止日），下层按天
        name: 'week',
        scale_height: 56,
        min_column_width: 28,
        scales: [
          {
            unit: 'week', step: 1,
            format: (d: any) => {
              const end = new Date(d)
              end.setDate(end.getDate() + 6)
              const f = (x: any) => `${x.getMonth() + 1}/${x.getDate()}`
              return `${f(d)} - ${f(end)}`
            }
          },
          { unit: 'day', step: 1, format: '%m-%d' }
        ]
      },
      {
        // 月档：上层按月，下层按天
        name: 'month',
        scale_height: 56,
        min_column_width: 24,
        scales: [
          { unit: 'month', step: 1, format: '%Y年%m月' },
          { unit: 'day', step: 1, format: '%d' }
        ]
      },
      {
        // 季档：上层按季度，下层按月
        name: 'quarter',
        scale_height: 56,
        min_column_width: 36,
        scales: [
          { unit: 'quarter', step: 1, format: (d: any) => d.getFullYear() + '年 Q' + (Math.floor(d.getMonth() / 3) + 1) },
          { unit: 'month', step: 1, format: '%m月' }
        ]
      },
      {
        // 年档：上层按年，下层按月（修复原 year 格式重叠不可读问题）
        name: 'year',
        scale_height: 56,
        min_column_width: 32,
        scales: [
          { unit: 'year', step: 1, format: '%Y年' },
          { unit: 'month', step: 1, format: '%m月' }
        ]
      }
    ]
  })
}

// ==================== 数据转换 ====================
const buildGanttData = () => {
  const tasks: any[] = []
  const links: any[] = []
  const isTaskMode = viewMode.value === 'task'

  // 阶段按 sortOrder 排序，与任务列表(TaskListTab)保持一致，确保甘特图阶段顺序同步
  const sortedStages = [...(props.stages || [])].sort(
    (a: any, b: any) => (Number(a.sortOrder) || 0) - (Number(b.sortOrder) || 0)
  )

  // 创建阶段作为父节点
  const stageMap = new Map<string, any>()
  for (const stage of sortedStages) {
    const stageId = `stage_${stage.stageId}`
    // 从子任务计算阶段开始/结束/工期
    const stageTasks = props.tasks.filter(t => String(t.stageId) === String(stage.stageId))
    const summary = summarizeStageDates(stageTasks)
    const stageStart = summary.start
    const stageDuration = summary.duration
    // 计算阶段进度（子任务平均进度）
    let stageProgress = 0
    if (stageTasks.length > 0) {
      stageProgress = stageTasks.reduce((sum, t) => sum + (t.progress || 0), 0) / (stageTasks.length * 100)
    }
    const stageTask = {
      id: stageId,
      text: stage.stageName,
      type: 'project',
      open: true,
      start_date: stageStart || undefined,
      duration: stageDuration,
      progress: stageProgress,
      parent: 0,
      owner: ''
    }
    stageMap.set(String(stage.stageId), stageTask)
    tasks.push(stageTask)
  }

  // 任务视图下才创建任务子节点
  if (isTaskMode) {
    // 任务按 (所属阶段 sortOrder, 任务自身 sortOrder) 排序，与任务列表顺序保持一致；
    // 无阶段归属的任务排到最后（与 TaskListTab 处理一致）
    const stageOrderOf = (task: any) => {
      const idx = sortedStages.findIndex((s: any) => String(s.stageId) === String(task.stageId))
      return idx === -1 ? Number.MAX_SAFE_INTEGER : idx
    }
    const sortedTasks = [...(props.tasks || [])].sort((a: any, b: any) => {
      const sa = stageOrderOf(a)
      const sb = stageOrderOf(b)
      if (sa !== sb) return sa - sb
      return (Number(a.sortOrder) || 0) - (Number(b.sortOrder) || 0)
    })
    const taskIds = new Set(sortedTasks.map((t: any) => String(t.taskId)))
    for (const task of sortedTasks) {
      const parentStage = stageMap.get(String(task.stageId || ''))
      const isDelayed = calcDelayDays(task.planEndDate, task.completeStatus) > 0

      tasks.push({
        id: String(task.taskId),
        text: task.taskName,
        start_date: task.planStartDate ? formatDate(task.planStartDate, 'YYYY-MM-DD') : undefined,
        duration: inclusiveDuration(task.planStartDate, task.planEndDate) || task.cycle || 1,
        progress: (task.progress || 0) / 100,
        parent: parentStage?.id || 0,
        owner: task.mainOwnerId ? getUserName(task.mainOwnerId) : '-',
        status: task.completeStatus,
        critical: task.isCriticalPath,
        delayed: isDelayed,
        milestone: task.isMilestone,
        type: task.isMilestone ? 'milestone' : 'task'
      })

      // 前置依赖连线（2026-12-16）：从任务 predecessorIds 构建 FS 依赖（同项目内、双向校验防脏数据）
      if (showLinks.value && task.predecessorIds) {
        for (const pid of String(task.predecessorIds).split(',').map(s => s.trim()).filter(Boolean)) {
          if (taskIds.has(pid) && pid !== String(task.taskId)) {
            links.push({
              id: `pred_${task.taskId}_${pid}`,
              source: pid,
              target: String(task.taskId),
              type: '0' // finish-to-start
            })
          }
        }
      }
    }
  }

  // 兼容外部依赖数据（如有）
  if (isTaskMode && showLinks.value && props.dependencies && props.dependencies.length) {
    for (const dep of props.dependencies) {
      links.push({
        id: String(dep.id || 'ext_' + links.length),
        source: String(dep.from || dep.predecessorTaskId || ''),
        target: String(dep.to || dep.successorTaskId || ''),
        type: '0'
      })
    }
  }

  return { data: tasks, links }
}

// ==================== 渲染 ====================
let dragEventId: any = null
let clickEventId: any = null
let linkAddEventId: any = null
let linkDeleteEventId: any = null

const renderGantt = () => {
  if (!ganttRef.value) {
    return
  }

  try {
    if (!ganttInitialized) {
      configGantt()
      gantt.init(ganttRef.value)
      initZoomLevels()
      ganttInitialized = true
    } else {
      gantt.clearAll()
      configGantt()
    }
    // 应用当前刻度档（周/月/季/年）
    // 注意：dhtmlx v9 的 zoom API 是 setLevel(name)，v6 旧 API setScale 在 v9 不存在
    // （2026-12-17 生产空白根因：setScale 抛 TypeError 被 catch 吞掉 → parse 永不执行 → 只剩刻度头）
    if (gantt.ext && gantt.ext.zoom) {
      gantt.ext.zoom.setLevel(scale.value)
    }

    const ganttData = buildGanttData()
    gantt.parse(ganttData)

    // 拖拽事件 - 先分离旧的再绑定新的
    if (dragEventId) gantt.detachEvent(dragEventId)
    dragEventId = gantt.attachEvent('onAfterTaskDrag', async (id: any, mode: any, e: any) => {
      const task = gantt.getTask(id)
      if (task.type === 'project') return
      try {
        await updateTask({
          taskId: String(id),
          planStartDate: task.start_date ? formatDate(task.start_date, 'YYYY-MM-DD') : undefined,
          planEndDate: task.end_date ? formatDate(task.end_date, 'YYYY-MM-DD') : undefined,
          cycle: task.duration || 1
        } as TaskVO)
      } catch (err) {
        console.error('甘特图拖拽保存失败', err)
        ElMessage.error('拖拽保存失败，正在回滚...')
        renderGantt()
      }
    })

    // 点击事件 - 先分离旧的再绑定新的
    if (clickEventId) gantt.detachEvent(clickEventId)
    clickEventId = gantt.attachEvent('onTaskClick', (id: any, e: any) => {
      const task = gantt.getTask(id)
      if (task.type === 'project') return true
      const taskVO = props.tasks.find(t => String(t.taskId) === String(id))
      if (taskVO) {
        emit('taskClick', taskVO)
      }
      return true
    })

    // 拖拽连线（2026-12-16）：甘特图上直接拖拽画线 = 配置 FS 前置依赖，持久化到 predecessorIds
    if (linkAddEventId) gantt.detachEvent(linkAddEventId)
    linkAddEventId = gantt.attachEvent('onAfterLinkAdd', async (id: any, link: any) => {
      if (String(link.type) !== '0') {
        gantt.deleteLink(id)
        ElMessage.warning('仅支持「完成-开始(FS)」类型依赖')
        return
      }
      const pid = String(link.source)
      const tid = String(link.target)
      if (pid === tid || !pid || !tid) {
        gantt.deleteLink(id)
        return
      }
      const taskVO: any = props.tasks.find(t => String(t.taskId) === tid)
      if (!taskVO) {
        gantt.deleteLink(id)
        return
      }
      const existing = String(taskVO.predecessorIds || '')
        .split(',').map((s: string) => s.trim()).filter(Boolean)
      if (existing.includes(pid)) {
        ElMessage.info('该前置依赖已存在')
        return
      }
      existing.push(pid)
      try {
        await updateTask({ taskId: tid, predecessorIds: existing.join(',') } as TaskVO)
        taskVO.predecessorIds = existing.join(',')
        ElMessage.success('前置依赖已保存')
      } catch (err: any) {
        gantt.deleteLink(id)
        ElMessage.error(err?.msg || '前置依赖保存失败（可能构成循环依赖）')
      }
    })

    // 删除连线：同步移除 predecessorIds 中对应前置任务
    if (linkDeleteEventId) gantt.detachEvent(linkDeleteEventId)
    linkDeleteEventId = gantt.attachEvent('onAfterLinkDelete', async (_id: any, link: any) => {
      const pid = String(link.source)
      const tid = String(link.target)
      const taskVO: any = props.tasks.find(t => String(t.taskId) === tid)
      if (!taskVO || !taskVO.predecessorIds) return
      const existing = String(taskVO.predecessorIds)
        .split(',').map((s: string) => s.trim()).filter(Boolean)
      const next = existing.filter((x: string) => x !== pid)
      if (next.length === existing.length) return
      try {
        await updateTask({ taskId: tid, predecessorIds: next.join(',') } as TaskVO)
        taskVO.predecessorIds = next.join(',')
        ElMessage.success('前置依赖已移除')
      } catch (err: any) {
        console.error('移除前置依赖失败', err)
        ElMessage.error('移除前置依赖失败')
        renderGantt()
      }
    })
  } catch (err) {
    // 2026-12-17 教训：此前异常被静默吞掉导致生产甘特整块空白（setScale API 误用），
    // 现在必须给出用户可见提示，避免同类问题再次静默上线
    console.error('[Gantt] renderGantt ERROR:', err)
    ElMessage.error('甘特图渲染失败：' + (err instanceof Error ? err.message : String(err)))
  }
}

const changeViewMode = () => {
  renderGantt()
}

const changeScale = () => {
  // 四档刻度切换（周/月/季/年，dhtmlx zoom 驱动；v9 API 为 setLevel）
  if (ganttInitialized && gantt.ext && gantt.ext.zoom) {
    gantt.ext.zoom.setLevel(scale.value)
  }
}

const goToday = () => {
  const today = new Date()
  gantt.showDate(today)
}

const expandAll = () => {
  gantt.eachTask((task: any) => {
    task.$open = true
  })
  gantt.render()
}

const collapseAll = () => {
  gantt.eachTask((task: any) => {
    task.$open = false
  })
  gantt.render()
}

// ==================== 生命周期 ====================
// 同时监听 tasks、stages、dependencies，任一变化都重新渲染甘特图
watch(
  [() => props.tasks, () => props.stages, () => props.dependencies],
  () => {
    nextTick(() => renderGantt())
  },
  { deep: true }
)

onMounted(() => {
  nextTick(() => {
    if (ganttRef.value) {
      renderGantt()
    } else {
      nextTick(() => renderGantt())
    }
  })
})

onUnmounted(() => {
  gantt.clearAll()
  ganttInitialized = false
})
</script>

<style scoped>
.gantt-container {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.gantt-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 12px;
  background: #F7F8FA;
  border-radius: 4px;
  margin-bottom: 8px;
  flex-wrap: wrap;
  gap: 8px;
}
.toolbar-left, .toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.toolbar-label {
  font-size: 13px;
  color: #4E5969;
}
.gantt-chart {
  width: 100%;
  flex: 1;
  min-height: 400px;
  overflow: hidden;
}
.gantt-legend {
  display: flex;
  gap: 16px;
  padding: 8px 12px;
  background: #F7F8FA;
  border-radius: 4px;
  margin-top: 8px;
  flex-wrap: wrap;
}
.legend-item {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #4E5969;
}
.legend-color {
  display: inline-block;
  width: 14px;
  height: 14px;
  border-radius: 2px;
}
.legend-link {
  font-size: 14px;
  color: #F53F3F;
  font-weight: 600;
}
</style>

<style>
/* dhtmlx-gantt 全局样式覆盖 */

/* 任务条样式（2026-12-16 四色定稿） */
.gantt_task_line.gantt-project {
  background: transparent !important;
  border: none !important;
  box-shadow: none !important;
}
.gantt_task_line.gantt-project .gantt_task_progress {
  display: none;
}
.gantt_task_line.gantt-project .gantt_task_content {
  font-weight: 600;
  color: #1D2129;
}

/* 绿：已完成（含待审核完成） */
.gantt_task_line.gantt-completed {
  background: #00B42A !important;
  border: 1px solid #009A29 !important;
  border-radius: 3px;
}
.gantt_task_line.gantt-completed .gantt_task_progress {
  background: #009A29 !important;
}

/* 黄：进行中（含待接收） */
.gantt_task_line.gantt-inprogress {
  background: #FF9A2E !important;
  border: 1px solid #E87A1F !important;
  border-radius: 3px;
}
.gantt_task_line.gantt-inprogress .gantt_task_progress {
  background: #E87A1F !important;
}

/* 灰：未开始（未到计划时间不算异常） */
.gantt_task_line.gantt-pending {
  background: #86909C !important;
  border: 1px solid #6B7787 !important;
  border-radius: 3px;
}
.gantt_task_line.gantt-pending .gantt_task_progress {
  background: #6B7787 !important;
}

/* 红：延期/驳回 */
.gantt_task_line.gantt-delayed {
  background: #F53F3F !important;
  border: 2px solid #CB2634 !important;
  border-radius: 3px;
}
.gantt_task_line.gantt-delayed .gantt_task_progress {
  background: #CB2634 !important;
}

/* 关键路径：附加红色描边强调（与状态色叠加） */
.gantt_task_line.gantt-critical-mark {
  box-shadow: 0 0 0 2px #F53F3F !important;
}

.gantt_task_line.gantt-milestone .gantt_task_content {
  background: #86909C !important;
  transform: rotate(45deg);
  width: 12px !important;
  height: 12px !important;
  border-radius: 0;
  margin: 5px auto 0;
}

/* 依赖连线颜色 */
.gantt_line {
  background: #4E5969;
}
.gantt_link_arrow {
  background-color: #4E5969;
  border-color: #4E5969;
}

/* 今日标线 */
.today-marker {
  background-color: #F53F3F;
  width: 2px !important;
}
.today-marker::before {
  content: '今日';
  position: absolute;
  top: -20px;
  left: -12px;
  font-size: 11px;
  color: #F53F3F;
  font-weight: 600;
}

/* 网格线 */
.gantt_grid_scale,
.gantt_task_scale {
  background: #F2F3F5 !important;
  font-size: 12px;
}

/* 行交替色 */
.gantt_task_row:nth-child(even) {
  background: #FAFBFC;
}
.gantt_task_row.odd {
  background: #FFF;
}

/* 网格线 */
.gantt_grid_data .gantt_row,
.gantt_task .gantt_task_row {
  border-bottom: 1px solid #E5E6EB;
}
</style>
