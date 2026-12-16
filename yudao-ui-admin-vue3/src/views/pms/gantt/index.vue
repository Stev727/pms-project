<template>
  <div class="p-20px">
    <ContentWrap>
      <!-- 项目选择 + 工具栏 -->
      <div class="gantt-header">
        <div class="header-left">
          <el-select v-model="selectedProjectId" placeholder="请选择项目" clearable filterable @change="loadGanttData" style="width: 280px">
            <el-option v-for="p in projectList" :key="p.projectId" :label="p.projectName" :value="p.projectId" />
          </el-select>
        </div>
        <div class="header-right">
          <el-button-group size="small">
            <el-button @click="expandAll">展开全部</el-button>
            <el-button @click="collapseAll">折叠全部</el-button>
          </el-button-group>
          <el-divider direction="vertical" />
          <el-radio-group v-model="scale" size="small" @change="changeScale">
            <el-radio-button label="week">周</el-radio-button>
            <el-radio-button label="month">月</el-radio-button>
            <el-radio-button label="quarter">季</el-radio-button>
            <el-radio-button label="year">年</el-radio-button>
          </el-radio-group>
          <el-button size="small" @click="goToday">今天</el-button>
          <el-divider direction="vertical" />
          <el-checkbox v-model="showCritical" @change="renderGantt">关键路径</el-checkbox>
          <el-checkbox v-model="showToday" @change="renderGantt">今日线</el-checkbox>
          <el-checkbox v-model="showLinks" @change="renderGantt">依赖线</el-checkbox>
        </div>
      </div>

      <!-- 甘特图区域 -->
      <div v-show="selectedProjectId && ganttTaskCount > 0" ref="ganttRef" style="width: 100%; height: calc(100vh - 280px); min-height: 400px"></div>
      <!-- 空状态提示 -->
      <el-empty v-if="!selectedProjectId" description="请先选择项目" :image-size="120" style="padding: 60px 0" />
      <el-empty v-else-if="ganttTaskCount === 0" description="该项目暂无任务" :image-size="120" style="padding: 60px 0" />

      <!-- 图例 -->
      <div class="gantt-legend">
        <span class="legend-item"><span class="legend-color" style="background: #00B42A"></span>已完成</span>
        <span class="legend-item"><span class="legend-color" style="background: #FF9A2E"></span>进行中</span>
        <span class="legend-item"><span class="legend-color" style="background: #86909C"></span>未开始</span>
        <span class="legend-item"><span class="legend-color" style="background: #F53F3F; border: 2px solid #F53F3F"></span>延期/驳回</span>
        <span class="legend-item"><span class="legend-color" style="background: #86909C; transform: rotate(45deg)"></span>里程碑</span>
        <span class="legend-item"><span class="legend-color" style="background: #fff; border: 2px solid #F53F3F; opacity: 0.6"></span>关键路径</span>
        <span class="legend-item"><span class="legend-line"></span>前置依赖（FS）</span>
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { getProjectList, ProjectVO } from '@/api/pms/project'
import { getTaskList, updateTask, TaskVO } from '@/api/pms/task'
import { getStageList, StageVO } from '@/api/pms/stage'
import { calcDelayDays } from '../pms-utils'
import { gantt } from 'dhtmlx-gantt'
import { ElMessage } from 'element-plus'
import { useUserNames } from '@/hooks/pms/useUserNames'

defineOptions({ name: 'PmsGantt' })

const { getUserName, ensureLoaded: ensureUsersLoaded } = useUserNames()
const selectedProjectId = ref<string | undefined>()
const projectList = ref<ProjectVO[]>([])
const allTasks = ref<TaskVO[]>([])
const allStages = ref<StageVO[]>([])
const ganttRef = ref<HTMLElement>()
const scale = ref('week')
const showCritical = ref(true)
const showToday = ref(true)
const showLinks = ref(true)
let ganttReady = false
// 引用 renderGantt 用于拖拽失败回滚
let renderGanttFn: (() => void) | null = null
// 连线事件 id（拖拽画线 = 配置前置依赖，持久化用）
let linkAddEventId: any = null
let linkDeleteEventId: any = null

// 当前项目的任务数量
const ganttTaskCount = computed(() => {
  if (!selectedProjectId.value) return 0
  return allTasks.value.filter(t => String(t.projectId) === String(selectedProjectId.value)).length
})

const loadProjects = async () => {
  projectList.value = (await getProjectList()).filter((p: ProjectVO) => p.projectType !== 'standard_template')
  // 预加载所有任务和阶段
  const [tasks, stages] = await Promise.all([getTaskList(), getStageList()])
  allTasks.value = Array.isArray(tasks) ? tasks : ((tasks as any)?.list || [])
  allStages.value = Array.isArray(stages) ? stages : ((stages as any)?.list || [])
  await ensureUsersLoaded()
}

const loadGanttData = () => {
  nextTick(() => renderGantt())
}

const configGantt = () => {
  gantt.config.row_height = 44
  gantt.config.bar_height = 22
  gantt.config.grid_width = 420
  gantt.config.scale_height = 50
  gantt.config.date_format = '%Y-%m-%d'
  gantt.config.drag_move = true
  gantt.config.drag_resize = true
  gantt.config.drag_links = true
  gantt.config.show_errors = false

  gantt.config.columns = [
    { name: 'text', label: '任务名称', tree: true, width: 220, resize: true },
    { name: 'owner', label: '负责人', align: 'center', width: 80, template: (o: any) => o.owner || '-' },
    { name: 'duration', label: '工期', align: 'center', width: 60, template: (o: any) => o.duration ? o.duration + '天' : '-' }
  ]

  // 任务条四色语义（2026-12-16 定稿）：绿=已完成 黄=进行中 灰=未开始 红=延期/驳回；关键路径附加描边
  gantt.templates.task_class = (_s: any, _e: any, task: any) => {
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

  gantt.templates.task_text = (_s: any, _e: any, task: any) => {
    if (task.milestone) return ''
    const pct = task.progress ? Math.round(task.progress * 100) + '%' : ''
    return `<span style="font-size:11px;color:#fff;">${task.text} ${pct}</span>`
  }

  gantt.templates.date_grid = (date: any) => gantt.date.date_to_str('%Y-%m-%d')(date)

  // 时间轴刻度统一由 ext.zoom 驱动（configGantt 内不直接设置 scales，避免双机制打架）

  // 今日标线
  gantt.config.markers = showToday.value ? [{
    start_date: new Date(),
    css: 'today-marker',
    text: '今日'
  }] : []

  // 拖拽后更新
  gantt.attachEvent('onAfterTaskDrag', async (id: any, mode: any, _e: any) => {
    const task = gantt.getTask(id)
    if (task.type === 'project') return
    try {
      await updateTask({
        taskId: String(id),
        planStartDate: task.start_date ? new Date(task.start_date).toISOString().split('T')[0] : undefined,
        cycle: task.duration || 1
      } as TaskVO)
      ElMessage.success(`任务「${task.text}」日期已更新`)
    } catch (e) {
      console.error('保存任务日期失败', e)
      ElMessage.error('拖拽保存失败，正在回滚...')
      // 重新加载甘特图数据回滚 UI
      if (renderGanttFn) renderGanttFn()
    }
  })

  // 双击编辑 — 跳转到任务详情
  gantt.attachEvent('onTaskDblClick', (id: any, _e: any) => {
    const task = gantt.getTask(id)
    if (task.type === 'project') return
    ElMessage.info(`任务「${task.text}」— 请前往任务管理页面编辑详情`)
  })

  // 拖拽连线（2026-12-16）：拖拽画线 = 配置 FS 前置依赖，持久化到 predecessorIds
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
    const taskVO: any = allTasks.value.find((t: any) => String(t.taskId) === tid)
    if (!taskVO) {
      gantt.deleteLink(id)
      return
    }
    const existing = String((taskVO as any).predecessorIds || '')
      .split(',').map((s: string) => s.trim()).filter(Boolean)
    if (existing.includes(pid)) {
      ElMessage.info('该前置依赖已存在')
      return
    }
    existing.push(pid)
    try {
      await updateTask({ taskId: tid, predecessorIds: existing.join(',') } as any)
      ;(taskVO as any).predecessorIds = existing.join(',')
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
    const taskVO: any = allTasks.value.find((t: any) => String(t.taskId) === tid)
    if (!taskVO || !(taskVO as any).predecessorIds) return
    const existing = String((taskVO as any).predecessorIds)
      .split(',').map((s: string) => s.trim()).filter(Boolean)
    const next = existing.filter((x: string) => x !== pid)
    if (next.length === existing.length) return
    try {
      await updateTask({ taskId: tid, predecessorIds: next.join(',') } as any)
      ;(taskVO as any).predecessorIds = next.join(',')
      ElMessage.success('前置依赖已移除')
    } catch (err: any) {
      console.error('移除前置依赖失败', err)
      ElMessage.error('移除前置依赖失败')
      if (renderGanttFn) renderGanttFn()
    }
  })
}

// 时间轴四档刻度（2026-12-16 甘特优化：周/月/季/年，dhtmlx zoom 统一驱动，修复原刻度重叠）
const initZoomLevels = () => {
  if (!gantt.ext || !gantt.ext.zoom) return
  gantt.ext.zoom.init({
    levels: [
      {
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
        name: 'month',
        scale_height: 56,
        min_column_width: 24,
        scales: [
          { unit: 'month', step: 1, format: '%Y年%m月' },
          { unit: 'day', step: 1, format: '%d' }
        ]
      },
      {
        name: 'quarter',
        scale_height: 56,
        min_column_width: 36,
        scales: [
          { unit: 'quarter', step: 1, format: (d: any) => d.getFullYear() + '年 Q' + (Math.floor(d.getMonth() / 3) + 1) },
          { unit: 'month', step: 1, format: '%m月' }
        ]
      },
      {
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

const goToday = () => {
  gantt.showDate(new Date())
}

const buildGanttData = () => {
  const tasks: any[] = []
  const links: any[] = []

  let projectTasks = allTasks.value
  let projectStages = allStages.value

  if (selectedProjectId.value) {
    projectTasks = projectTasks.filter(t => String(t.projectId) === String(selectedProjectId.value))
    projectStages = projectStages.filter(s => String(s.projectId) === String(selectedProjectId.value))
  }

  // 阶段节点
  const stageMap = new Map<string, any>()
  for (const stage of projectStages) {
    const stageId = `stage_${stage.stageId}`
    const stageTask = {
      id: stageId,
      text: stage.stageName,
      type: 'project',
      open: true,
      render: 'split',
      start_date: stage.planStartDate || new Date().toISOString().split('T')[0],
      duration: 1,
      progress: 0,
      parent: 0,
      owner: ''
    }
    stageMap.set(String(stage.stageId), stageTask)
    tasks.push(stageTask)
  }

  // 任务
  for (const task of projectTasks) {
    const parentStage = stageMap.get(String(task.stageId || ''))
    const isDelayed = calcDelayDays(task.planEndDate, task.completeStatus) > 0

    tasks.push({
      id: String(task.taskId),
      text: task.taskName,
      start_date: task.planStartDate || new Date().toISOString().split('T')[0],
      duration: task.cycle || 1,
      progress: (task.progress || 0) / 100,
      parent: parentStage?.id || 0,
      owner: task.mainOwnerId ? getUserName(task.mainOwnerId) : '-',
      status: task.completeStatus,
      critical: task.isCriticalPath,
      delayed: isDelayed,
      milestone: task.isMilestone,
      type: task.isMilestone ? 'milestone' : 'task'
    })
  }

  // 依赖关系（2026-12-16：前置依赖 predecessorIds 优先 FS 连线；parentTaskId 父子关系不画依赖线）
  if (showLinks.value) {
    const taskIds = new Set(projectTasks.map(t => String(t.taskId)))
    for (const task of projectTasks) {
      if ((task as any).predecessorIds) {
        for (const pid of String((task as any).predecessorIds).split(',').map(s => s.trim()).filter(Boolean)) {
          if (taskIds.has(pid) && pid !== String(task.taskId)) {
            links.push({
              id: `pred_${task.taskId}_${pid}`,
              source: pid,
              target: String(task.taskId),
              type: '0'
            })
          }
        }
      }
    }
  }

  return { data: tasks, links }
}

const renderGantt = () => {
  if (!ganttRef.value) return
  if (!selectedProjectId.value) return  // 未选择项目时不渲染，避免在隐藏元素上初始化
  try {
    if (!ganttReady) {
      configGantt()
      gantt.init(ganttRef.value)
      initZoomLevels()
      ganttReady = true
    } else {
      gantt.clearAll()
      gantt.config.markers = showToday.value ? [{
        start_date: new Date(), css: 'today-marker', text: '今日'
      }] : []
      gantt.render()
    }
    // 注意：dhtmlx v9 的 zoom API 是 setLevel(name)，v6 旧 API setScale 在 v9 不存在
    // （2026-12-17 生产空白根因：setScale 抛 TypeError → parse 永不执行 → 只剩刻度头）
    if (gantt.ext && gantt.ext.zoom) {
      gantt.ext.zoom.setLevel(scale.value)
    }
    gantt.parse(buildGanttData())
  } catch (err) {
    // 2026-12-17 教训：异常必须给出用户可见提示，避免静默空白再次上线
    console.error('[Gantt] renderGantt ERROR:', err)
    ElMessage.error('甘特图渲染失败：' + (err instanceof Error ? err.message : String(err)))
  }
}

// 保存 renderGantt 引用用于拖拽失败回滚
renderGanttFn = renderGantt

const changeScale = () => {
  // 四档刻度切换（周/月/季/年，dhtmlx zoom 驱动；v9 API 为 setLevel）
  if (ganttReady && gantt.ext && gantt.ext.zoom) {
    gantt.ext.zoom.setLevel(scale.value)
  }
}

const expandAll = () => {
  gantt.eachTask((t: any) => { t.$open = true })
  gantt.render()
}

const collapseAll = () => {
  gantt.eachTask((t: any) => { t.$open = false })
  gantt.render()
}

onMounted(async () => {
  await loadProjects()
  // 不在此处调用 renderGantt，因为此时未选择项目，甘特图 div 被隐藏
  // renderGantt 会在用户选择项目后通过 loadGanttData 触发
})

onUnmounted(() => {
  gantt.clearAll()
  ganttReady = false
})
</script>

<style scoped>
.gantt-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
  gap: 8px;
}
.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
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
.legend-line {
  display: inline-block;
  width: 14px;
  height: 2px;
  background: #86909C;
}
</style>

<style>
@import 'dhtmlx-gantt/codebase/dhtmlxgantt.css';

/* 任务条样式（2026-12-16 四色定稿）：绿=已完成 黄=进行中 灰=未开始 红=延期/驳回 */
.gantt_task_line.gantt-project { background: transparent !important; border: none !important; box-shadow: none !important; }
.gantt_task_line.gantt-project .gantt_task_progress { display: none; }
.gantt_task_line.gantt-project .gantt_task_content { font-weight: 600; color: #1D2129; }
.gantt_task_line.gantt-completed { background: #00B42A !important; border: 1px solid #009A29 !important; border-radius: 3px; }
.gantt_task_line.gantt-completed .gantt_task_progress { background: #009A29 !important; }
.gantt_task_line.gantt-inprogress { background: #FF9A2E !important; border: 1px solid #E87A1F !important; border-radius: 3px; }
.gantt_task_line.gantt-inprogress .gantt_task_progress { background: #E87A1F !important; }
.gantt_task_line.gantt-pending { background: #86909C !important; border: 1px solid #6B7787 !important; border-radius: 3px; }
.gantt_task_line.gantt-pending .gantt_task_progress { background: #6B7787 !important; }
.gantt_task_line.gantt-delayed { background: #F53F3F !important; border: 2px solid #CB2634 !important; border-radius: 3px; }
.gantt_task_line.gantt-delayed .gantt_task_progress { background: #CB2634 !important; }
.gantt_task_line.gantt-critical-mark { box-shadow: 0 0 0 2px #F53F3F !important; }
.gantt_task_line.gantt-milestone .gantt_task_content { background: #86909C !important; transform: rotate(45deg); width: 12px !important; height: 12px !important; border-radius: 0; margin: 5px auto 0; }
/* 依赖连线颜色 */
.gantt_line { background: #4E5969; }
.gantt_link_arrow { background-color: #4E5969; border-color: #4E5969; }
.today-marker { background-color: #F53F3F; width: 2px !important; }
.today-marker::before { content: '今日'; position: absolute; top: -20px; left: -12px; font-size: 11px; color: #F53F3F; font-weight: 600; }
.gantt_grid_scale, .gantt_task_scale { background: #F2F3F5 !important; font-size: 12px; }
.gantt_task_row:nth-child(even) { background: #FAFBFC; }
</style>
