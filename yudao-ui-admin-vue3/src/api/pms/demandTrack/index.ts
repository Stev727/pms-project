import request from '@/config/axios'

// 需求任务跟踪条目（E10 推送 ∪ PMS 日常任务，统一口径）
export interface DemandTrackItemVO {
  source: 'oa' | 'daily' // 来源
  bizId?: string // OA=流程编号 / 日常任务=taskId
  title?: string // 需求/任务名称
  applicant?: string // 申请人/创建人
  executorName?: string // 执行人
  receiveTime?: string // 接收时间
  startTime?: string // 开始执行时间
  completeTime?: string // 完成时间
  status?: 'received' | 'started' | 'completed' // 未开始/进行中/已完成
  expectDate?: string // 期望完成日期
  stayDays?: number // 呆滞天数
  execDays?: number | null // 执行时长天数
  stale?: boolean // 呆滞超阈值(3天)
  remark?: string // 执行说明
}

// 周报看板「需求任务跟踪」区块数据
export const getDemandTrackList = (params?: { userId?: number }) => {
  return request.get({ url: '/pms/demand-track/track-list', params })
}
