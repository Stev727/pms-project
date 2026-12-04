import request from '@/config/axios'

// 需求任务跟踪条目（E10 推送 ∪ PMS 日常任务，统一口径）
export interface DemandTrackItemVO {
  source: 'oa' | 'daily' // 来源
  bizId?: string // OA=流程编号 / 日常任务=taskId
  title?: string // 需求/任务名称
  applicant?: string // 申请人/创建人
  executorName?: string // 执行人
  receiveTime?: string // 接收时间
  confirmTime?: string // 负责人确认时间
  startTime?: string // 开始执行时间
  completeTime?: string // 完成时间
  status?: 'received' | 'confirmed' | 'started' | 'completed' // 未开始/已确认/进行中/已完成
  expectDate?: string // 期望完成日期
  stayDays?: number // 呆滞天数
  execDays?: number | null // 执行时长天数
  stale?: boolean // 呆滞超阈值(3天)
  remark?: string // 执行说明
  taskNo?: string // 子任务编号（OA 子任务行非空）
  parentTitle?: string // 主需求标题（OA 子任务行非空）
  subtasks?: DemandTrackTaskVO[] // 子任务明细（主需求行非空——主负责人视角行展开）
  converted?: boolean // 是否已转项目（行置灰+已立项徽标+不计统计）
  projectId?: string // 已转项目的项目ID（字符串防丢精度）
  overdue?: boolean // 逾期未完成（归历史延期板块）
  overdueDays?: number // 逾期天数
  completedInWeek?: boolean // 基线（基准周）内完成（归「上周应完成」完成统计）
}

// OA 需求子任务明细（E10 拆分任务推送）
export interface DemandTrackTaskVO {
  id?: number
  taskNo?: string
  rowNo?: string // OA 行项目号
  taskName?: string
  executorName?: string
  executorUserId?: number | null
  receiveTime?: string
  confirmTime?: string
  planStartDate?: string // 预计开始时间
  planEndDate?: string // 预计结束时间
  startTime?: string
  completeTime?: string
  status?: 'received' | 'confirmed' | 'started' | 'completed'
  expectDate?: string
  stayDays?: number
  execDays?: number | null
  stale?: boolean
  remark?: string
}

// OA 需求跟踪页面条目（主需求 + 子任务明细）
export interface DemandTrackPageItemVO {
  id?: number
  flowNo?: string
  title?: string
  applicant?: string
  applyDate?: string
  executorName?: string
  executorUserId?: number | null
  status?: 'received' | 'started' | 'completed'
  receiveTime?: string
  confirmTime?: string
  startTime?: string
  completeTime?: string
  expectDate?: string
  remark?: string
  stayDays?: number
  execDays?: number | null
  stale?: boolean
  subtaskTotal?: number
  subtaskCompleted?: number
  subtasks?: DemandTrackTaskVO[]
  allocDuration?: string // 分配耗时（接收→首个子任务拆分）
  totalDuration?: string // 总耗时（接收→完成；未完成为接收至今）
  projectId?: string // 已立项的项目ID（字符串防丢精度；非空=已转化为项目，显示徽标可跳转）
}

// OA 需求跟踪统计
export interface DemandTrackStatsVO {
  total?: number
  tracking?: number
  stale?: number
  completed?: number
}

// OA 需求跟踪页面分页查询参数
export interface DemandTrackPageParams {
  pageNo?: number
  pageSize?: number
  keyword?: string
  status?: string // received/started/completed/stale
  executorUserId?: number
  applicant?: string
}

// 周报看板「需求任务跟踪」区块数据（基准周口径；超期未完成行带 overdue 标志归历史延期）
export const getDemandTrackList = (params?: { userId?: number; date?: string }) => {
  return request.get({ url: '/pms/demand-track/track-list', params })
}

// OA 需求跟踪页面：分页（主需求 + 子任务明细）
export const getDemandTrackPage = (params?: DemandTrackPageParams) => {
  return request.get({ url: '/pms/demand-track/page', params })
}

// OA 需求跟踪页面：统计卡
export const getDemandTrackStats = () => {
  return request.get({ url: '/pms/demand-track/stats' })
}

// 需求转项目（迭代17.3）请求参数
export interface DemandTrackConvertParams {
  id: number // 主需求ID
  projectName?: string // 项目名称（默认取需求标题）
  projectType?: string // 项目类型（pms_project_type，默认 erp）
  planStartDate?: string // 计划开始（默认子任务最早预计开始）
  planEndDate?: string // 计划结束（默认子任务最晚预计结束/期望完成）
  description?: string // 项目描述（默认取执行说明）
}

// OA 需求转项目：建项目+迁任务+回写，返回新项目ID
export const convertDemandTrackToProject = (data: DemandTrackConvertParams) => {
  return request.post({ url: '/pms/demand-track/convert-project', data })
}
