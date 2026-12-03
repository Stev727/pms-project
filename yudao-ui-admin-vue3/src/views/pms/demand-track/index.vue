<template>
  <div class="p-10px">
    <!-- 统计卡 -->
    <el-row :gutter="12" class="mb-12px">
      <el-col :span="6">
        <div class="stat-card" @click="quickFilter('')">
          <div class="stat-label">累计接收</div>
          <div class="stat-value">{{ stats.total ?? 0 }}</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="stat-card stat-tracking" @click="quickFilter('')">
          <div class="stat-label">跟踪中</div>
          <div class="stat-value">{{ stats.tracking ?? 0 }}</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="stat-card stat-stale" @click="quickFilter('stale')">
          <div class="stat-label">呆滞超3天（点击筛选）</div>
          <div class="stat-value">{{ stats.stale ?? 0 }}</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="stat-card stat-done" @click="quickFilter('completed')">
          <div class="stat-label">已完成（点击筛选）</div>
          <div class="stat-value">{{ stats.completed ?? 0 }}</div>
        </div>
      </el-col>
    </el-row>

    <!-- 筛选区 -->
    <el-form :inline="true" class="mb-10px">
      <el-form-item label="关键字">
        <el-input
          v-model="queryForm.keyword"
          placeholder="流程编号 / 标题"
          clearable
          class="w-200px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryForm.status" placeholder="全部状态" clearable class="w-130px">
          <el-option label="未开始" value="received" />
          <el-option label="已确认" value="confirmed" />
          <el-option label="进行中" value="started" />
          <el-option label="已完成" value="completed" />
          <el-option label="呆滞超3天" value="stale" />
        </el-select>
      </el-form-item>
      <el-form-item label="执行人">
        <el-select
          v-model="queryForm.executorUserId"
          placeholder="全部执行人（含子任务）"
          clearable
          filterable
          class="w-160px"
        >
          <el-option
            v-for="u in userList"
            :key="u.id"
            :label="u.nickname"
            :value="u.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="申请人">
        <el-input v-model="queryForm.applicant" placeholder="申请人姓名" clearable class="w-140px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="handleSearch">
          <Icon icon="ep:search" class="mr-4px" /> 搜索
        </el-button>
        <el-button @click="handleReset">
          <Icon icon="ep:refresh" class="mr-4px" /> 重置
        </el-button>
      </el-form-item>
    </el-form>

    <!-- 主表（行展开=子任务明细） -->
    <el-table v-loading="loading" :data="list" border stripe size="small" row-key="id">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="subtask-wrap">
            <div v-if="!row.subtasks || row.subtasks.length === 0" class="subtask-empty">
              该需求暂无 E10 拆分子任务
            </div>
            <el-table v-else :data="row.subtasks" border size="small" class="subtask-table">
              <el-table-column label="子任务名称" prop="taskName" min-width="180" show-overflow-tooltip />
              <el-table-column label="执行人" width="100" align="center">
                <template #default="{ row: t }">{{ t.executorName || '-' }}</template>
              </el-table-column>
              <el-table-column label="状态" width="86" align="center">
                <template #default="{ row: t }">
                  <el-tag :type="statusTag(t.status)" size="small" effect="plain">
                    {{ statusText(t.status) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="确认时间" width="150" align="center">
                <template #default="{ row: t }">{{ fmtTs(t.confirmTime) }}</template>
              </el-table-column>
              <el-table-column label="预计开始" width="100" align="center">
                <template #default="{ row: t }">{{ fmtDay(t.planStartDate) }}</template>
              </el-table-column>
              <el-table-column label="预计结束" width="100" align="center">
                <template #default="{ row: t }">{{ fmtDay(t.planEndDate) }}</template>
              </el-table-column>
              <el-table-column label="开始执行" width="150" align="center">
                <template #default="{ row: t }">{{ fmtTs(t.startTime) }}</template>
              </el-table-column>
              <el-table-column label="完成时间" width="150" align="center">
                <template #default="{ row: t }">{{ fmtTs(t.completeTime) }}</template>
              </el-table-column>
              <el-table-column label="呆滞/执行天数" width="120" align="center">
                <template #default="{ row: t }">
                  <span v-if="t.status === 'completed'" class="days muted">执行 {{ t.execDays ?? '—' }} 天</span>
                  <span v-else>
                    <b :class="t.stale ? 'days danger' : 'days'">{{ t.stayDays ?? 0 }} 天</b>
                    <span v-if="t.status === 'started'" class="days muted">未动 / 已执行{{ t.execDays ?? '—' }}天</span>
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="期望完成" width="105" align="center">
                <template #default="{ row: t }">{{ t.expectDate || '-' }}</template>
              </el-table-column>
              <el-table-column label="说明" prop="remark" min-width="140" show-overflow-tooltip />
            </el-table>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="流程编号" prop="flowNo" width="150" show-overflow-tooltip />
      <el-table-column label="需求标题" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">
          <span :class="row.stale ? 'row-stale' : ''">{{ row.title }}</span>
        </template>
      </el-table-column>
      <el-table-column label="申请人" prop="applicant" width="100" show-overflow-tooltip />
      <el-table-column label="负责人" width="100" show-overflow-tooltip>
        <template #default="{ row }">{{ row.executorName || '-' }}</template>
      </el-table-column>
      <el-table-column label="子任务进度" width="95" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.subtaskTotal > 0" size="small" effect="plain" :type="row.subtaskCompleted === row.subtaskTotal ? 'success' : 'warning'">
            {{ row.subtaskCompleted }} / {{ row.subtaskTotal }}
          </el-tag>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="86" align="center">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status)" size="small" effect="plain">
            {{ statusText(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="接收时间" width="150" align="center">
        <template #default="{ row }">{{ fmtTs(row.receiveTime) }}</template>
      </el-table-column>
      <el-table-column label="开始执行" width="150" align="center">
        <template #default="{ row }">{{ fmtTs(row.startTime) }}</template>
      </el-table-column>
      <el-table-column label="完成时间" width="150" align="center">
        <template #default="{ row }">{{ fmtTs(row.completeTime) }}</template>
      </el-table-column>
      <el-table-column label="呆滞/执行天数" width="120" align="center">
        <template #default="{ row }">
          <span v-if="row.status === 'completed'" class="days muted">执行 {{ row.execDays ?? '—' }} 天</span>
          <span v-else>
            <b :class="row.stale ? 'days danger' : 'days'">{{ row.stayDays ?? 0 }} 天</b>
            <span v-if="row.status === 'started'" class="days muted">未动 / 已执行{{ row.execDays ?? '—' }}天</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="分配耗时" width="110" align="center">
        <template #default="{ row }">
          <span :class="row.allocDuration ? 'days' : 'muted'">{{ row.allocDuration || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="总耗时" width="120" align="center">
        <template #default="{ row }">
          <span :class="row.totalDuration ? 'days' : 'muted'">{{ row.totalDuration || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="期望完成" width="105" align="center">
        <template #default="{ row }">{{ row.expectDate || '-' }}</template>
      </el-table-column>
      <el-table-column label="说明" prop="remark" min-width="140" show-overflow-tooltip />
      <!-- 迭代17.3 需求转项目：已传子任务且未立项 → 转为项目；已立项 → 徽标跳转项目详情 -->
      <el-table-column label="操作" width="110" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.subtaskTotal > 0 && !row.projectId"
            link
            type="primary"
            size="small"
            @click="openConvert(row)"
          >
            转为项目
          </el-button>
          <el-tag
            v-else-if="row.projectId"
            type="success"
            size="small"
            class="cursor-pointer"
            @click="gotoProject(row.projectId)"
          >
            已立项
          </el-tag>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
    </el-table>

    <!-- 分页 -->
    <el-pagination
      v-model:current-page="queryForm.pageNo"
      v-model:page-size="queryForm.pageSize"
      :total="total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next, jumper"
      class="mt-12px"
      @size-change="loadList"
      @current-change="loadList"
    />

    <!-- 迭代17.3 转为项目弹窗：预填需求信息，确认后建项目+迁任务 -->
    <el-dialog v-model="convertVisible" title="需求转项目" width="560px" :close-on-click-modal="false">
      <el-form label-width="90px">
        <el-form-item label="项目名称">
          <el-input v-model="convertForm.projectName" maxlength="100" />
        </el-form-item>
        <el-form-item label="项目类型">
          <el-select v-model="convertForm.projectType" class="w-full">
            <el-option label="运维改造" value="erp" />
            <el-option label="改型项目" value="modification" />
            <el-option label="降本项目" value="cost_down" />
            <el-option label="创新研发" value="newy" />
            <el-option label="咨询服务" value="zxfw" />
          </el-select>
        </el-form-item>
        <el-form-item label="项目周期">
          <div class="w-full">
            <el-date-picker
              v-model="convertForm.planStartDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="计划开始"
              class="!w-[calc(50%-6px)]"
            />
            <el-date-picker
              v-model="convertForm.planEndDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="计划结束"
              class="!w-[calc(50%-6px)] ml-12px"
            />
          </div>
        </el-form-item>
        <el-form-item label="项目描述">
          <el-input v-model="convertForm.description" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-form-item label="项目成员">
          <div class="member-preview">
            <el-tag type="primary" class="mr-4px mb-4px">项目经理：{{ convertRow?.executorName || '—' }}</el-tag>
            <el-tag
              v-for="m in convertMembers"
              :key="m"
              type="info"
              class="mr-4px mb-4px"
            >
              {{ m }}
            </el-tag>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="convertVisible = false">取消</el-button>
        <el-button type="primary" :loading="convertLoading" @click="doConvert">确认转化</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import {
  getDemandTrackPage,
  getDemandTrackStats,
  convertDemandTrackToProject,
  DemandTrackPageItemVO,
  DemandTrackStatsVO
} from '@/api/pms/demandTrack'
import { useUserNames } from '@/hooks/pms/useUserNames'
import { formatDate } from '../pms-utils'
import { ElMessage } from 'element-plus'
import { onMounted, reactive, ref, computed } from 'vue'
import { useRouter } from 'vue-router'

defineOptions({ name: 'PmsDemandTrack' })

const { userList, ensureLoaded: ensureUsersLoaded } = useUserNames()

const loading = ref(false)
const list = ref<DemandTrackPageItemVO[]>([])
const total = ref(0)
const stats = ref<DemandTrackStatsVO>({})

const queryForm = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  status: '',
  executorUserId: undefined as number | undefined,
  applicant: ''
})

const statusText = (s?: string) =>
  ({ received: '未开始', confirmed: '已确认', started: '进行中', completed: '已完成' } as Record<string, string>)[
    s as string
  ] || s || '-'
const statusTag = (s?: string) =>
  ({ received: 'warning', confirmed: 'primary', started: 'success', completed: 'info' } as Record<string, string>)[
    s as string
  ] || 'info'

// 时间字段兼容 number 时间戳 / ISO 字符串 → YYYY-MM-DD HH:mm
const fmtTs = (v?: any) => {
  if (v == null) return '—'
  const d = new Date(typeof v === 'number' ? v : String(v).replace('T', ' ').replace(/-/g, '/'))
  return isNaN(d.getTime()) ? '—' : formatDate(d, 'YYYY-MM-DD HH:mm')
}

// 日期字段兼容 number 时间戳 / ISO 字符串 → YYYY-MM-DD
const fmtDay = (v?: any) => {
  if (v == null) return '—'
  const d = new Date(typeof v === 'number' ? v : String(v).replace('T', ' ').replace(/-/g, '/'))
  return isNaN(d.getTime()) ? '—' : formatDate(d, 'YYYY-MM-DD')
}

const loadList = async () => {
  loading.value = true
  try {
    const res: any = await getDemandTrackPage({
      pageNo: queryForm.pageNo,
      pageSize: queryForm.pageSize,
      keyword: queryForm.keyword || undefined,
      status: queryForm.status || undefined,
      executorUserId: queryForm.executorUserId,
      applicant: queryForm.applicant || undefined
    })
    list.value = res?.list || []
    total.value = res?.total || 0
  } catch (e) {
    console.error('加载OA需求跟踪失败', e)
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const loadStats = async () => {
  try {
    stats.value = (await getDemandTrackStats()) as DemandTrackStatsVO
  } catch (e) {
    console.error('加载统计失败', e)
  }
}

const handleSearch = () => {
  queryForm.pageNo = 1
  loadList()
}

const handleReset = () => {
  queryForm.keyword = ''
  queryForm.status = ''
  queryForm.executorUserId = undefined
  queryForm.applicant = ''
  queryForm.pageNo = 1
  loadList()
}

// 统计卡点击 → 快捷筛选
const quickFilter = (status: string) => {
  queryForm.status = status
  queryForm.pageNo = 1
  loadList()
}

// ========== 迭代17.3 需求转项目 ==========

const { push } = useRouter()
const convertVisible = ref(false)
const convertLoading = ref(false)
const convertRow = ref<DemandTrackPageItemVO | null>(null)
const convertForm = reactive({
  id: 0,
  projectName: '',
  projectType: 'erp',
  planStartDate: '' as string,
  planEndDate: '' as string,
  description: ''
})

// 成员预览：子任务执行人去重（项目经理=主需求负责人）
const convertMembers = computed(() => {
  const names = new Set<string>()
  convertRow.value?.subtasks?.forEach((t) => {
    if (t.executorName) names.add(t.executorName)
  })
  return Array.from(names)
})

const openConvert = (row: DemandTrackPageItemVO) => {
  convertRow.value = row
  convertForm.id = row.id!
  convertForm.projectName = row.title || ''
  convertForm.projectType = 'erp'
  // 计划周期预填：子任务最早预计开始 / 最晚预计结束（缺省回退期望完成）
  const starts = (row.subtasks || []).map((t) => t.planStartDate).filter(Boolean) as string[]
  const ends = (row.subtasks || []).map((t) => t.planEndDate).filter(Boolean) as string[]
  convertForm.planStartDate = starts.length ? starts.sort()[0] : ''
  convertForm.planEndDate = ends.length ? ends.sort().reverse()[0] : row.expectDate || ''
  convertForm.description = row.remark || ''
  convertVisible.value = true
}

const doConvert = async () => {
  convertLoading.value = true
  try {
    const projectId = (await convertDemandTrackToProject({
      id: convertForm.id,
      projectName: convertForm.projectName || undefined,
      projectType: convertForm.projectType,
      planStartDate: convertForm.planStartDate || undefined,
      planEndDate: convertForm.planEndDate || undefined,
      description: convertForm.description || undefined
    })) as string
    convertVisible.value = false
    ElMessage.success('已转为项目，子任务已迁入项目任务')
    await loadList()
    await loadStats()
    if (projectId) gotoProject(projectId)
  } catch (e: any) {
    ElMessage.error(e?.msg || e?.message || '转化失败')
  } finally {
    convertLoading.value = false
  }
}

const gotoProject = (projectId: string | number) => {
  push({ name: 'PmsProjectDetail', params: { id: String(projectId) } })
}

onMounted(async () => {
  await ensureUsersLoaded()
  await Promise.all([loadList(), loadStats()])
})
</script>

<style scoped>
.stat-card {
  background: #f7f8fa;
  border-radius: 8px;
  padding: 14px 16px;
  cursor: default;
}
.stat-card.stat-stale,
.stat-card.stat-done {
  cursor: pointer;
}
.stat-label {
  font-size: 12px;
  color: #86909c;
}
.stat-value {
  font-size: 24px;
  font-weight: 600;
  color: #1d2129;
  margin-top: 4px;
}
.stat-tracking .stat-value {
  color: #1652ff;
}
.stat-stale .stat-value {
  color: #f53f3f;
}
.stat-done .stat-value {
  color: #00b42a;
}
.subtask-wrap {
  padding: 6px 10px 10px 46px;
}
.subtask-empty {
  color: #86909c;
  font-size: 12px;
  padding: 8px 0 2px 0;
}
.days {
  font-size: 13px;
}
.days.danger {
  color: #f53f3f;
}
.days.muted {
  color: #909399;
  font-size: 12px;
  display: block;
  line-height: 1.3;
}
.muted {
  color: #909399;
}
.cursor-pointer {
  cursor: pointer;
}
.member-preview {
  line-height: 1.6;
}
.row-stale {
  color: #f53f3f;
}
</style>
