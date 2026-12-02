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
  </div>
</template>

<script setup lang="ts">
import {
  getDemandTrackPage,
  getDemandTrackStats,
  DemandTrackPageItemVO,
  DemandTrackStatsVO
} from '@/api/pms/demandTrack'
import { useUserNames } from '@/hooks/pms/useUserNames'
import { formatDate } from '../pms-utils'
import { onMounted, reactive, ref } from 'vue'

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
.row-stale {
  color: #f53f3f;
}
</style>
