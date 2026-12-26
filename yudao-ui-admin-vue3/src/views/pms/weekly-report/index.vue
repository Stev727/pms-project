<template>
  <div class="p-20px">
    <ContentWrap title="周报看板">
      <el-form :inline="true" class="mb-4">
        <el-form-item label="基准日期" required>
          <el-date-picker
            v-model="baseDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="默认今天"
            :clearable="false"
          />
        </el-form-item>
        <el-form-item label="人员">
          <el-select
            v-model="selectedUsers"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            :placeholder="boardScope.isAdmin ? '默认本人 / 选「全公司」看全部' : '默认本人'"
            style="width: 300px"
          >
            <el-option v-if="boardScope.isAdmin" :key="ALL_SENTINEL" label="🌐 全公司（全部人员）" :value="ALL_SENTINEL" />
            <el-option v-for="u in selectableUsers" :key="u.id" :label="u.nickname" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load" :loading="loading">
            <Icon icon="ep:search" class="mr-5px" />查询
          </el-button>
        </el-form-item>
        <el-form-item>
          <el-tag type="info" effect="plain">本周 {{ report.weekStart }} ~ {{ report.weekEnd }}</el-tag>
          <el-tag type="warning" effect="plain" class="ml-8px">上周 {{ report.lastWeekStart }} ~ {{ report.lastWeekEnd }}</el-tag>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <div v-loading="loading">
      <!-- 顶部 KPI 统计卡（2026-12-26 参照 QMS SummaryCard + NumFlow，配色统一 BI 绿黄红） -->
      <el-row :gutter="16" class="mb-16px">
        <el-col :xs="12" :sm="6">
          <SummaryCard
            title="上周应完成"
            icon="ep:alarm-clock"
            icon-bg="#FF9A2E"
            :value="report.lastWeekDue.length"
            tooltip="计划结束日期落在上周的任务数"
          />
        </el-col>
        <el-col :xs="12" :sm="6">
          <SummaryCard
            title="上周已完成"
            icon="ep:circle-check"
            icon-bg="#00B42A"
            :value="lastWeekDueCompletedCount"
            tooltip="上周应完成中已标记完成的任务数"
          />
        </el-col>
        <el-col :xs="12" :sm="6">
          <SummaryCard
            title="历史延期"
            icon="ep:warning"
            icon-bg="#F53F3F"
            :value="report.lastWeekDelayed.length + overdueDemandTracks.length"
            tooltip="应完成而未完成的全部任务 + 逾期未完成需求"
          />
        </el-col>
        <el-col :xs="12" :sm="6">
          <SummaryCard
            title="呆滞需求"
            icon="ep:timer"
            icon-bg="#86909C"
            :value="demandStaleCount"
            tooltip="需求任务跟踪中呆滞超 3 天的数量"
          />
        </el-col>
      </el-row>

      <!-- C 历史延期 -->
      <el-card class="section" shadow="never">
        <template #header>
          <div class="section-header">
            <span class="section-title">⏰ 历史延期</span>
            <el-tag type="danger" effect="plain">{{ report.lastWeekDelayed.length + overdueDemandTracks.length }}</el-tag>
            <span class="section-hint">应完成而未完成的全部任务（含未启动），计划结束日期早于上周末（{{ report.lastWeekEnd }}）</span>
          </div>
        </template>
        <el-empty
          v-if="report.lastWeekDelayed.length === 0 && overdueDemandTracks.length === 0"
          description="无历史延期任务"
          :image-size="60"
        />
        <div v-else class="delay-list">
          <div v-for="d in historyDelayedShown" :key="d.task.taskId" class="delay-row">
            <task-board-card :task="d.task" :project-name="d.task.projectName" :current-user-id="viewUserId" @detail="openDetail" />
          </div>
          <div v-if="report.lastWeekDelayed.length > 50" class="delay-more">
            共 {{ report.lastWeekDelayed.length }} 条，当前展示逾期最久的前 50 条
          </div>
          <!-- 迭代17.3+：逾期未完成的 E10 需求（超过子任务最晚预计结束仍未完成，从需求跟踪板块移入） -->
          <template v-if="overdueDemandTracks.length">
            <div class="overdue-demand-title">
              📮 逾期未完成需求（超子任务最晚预计结束仍未完成）
              <el-tag type="danger" effect="plain" size="small">{{ overdueDemandTracks.length }}</el-tag>
            </div>
            <div
              v-for="d in overdueDemandTracks"
              :key="'od-' + d.bizId"
              class="overdue-demand-row"
              @click="gotoDemandTrack"
            >
              <span class="overdue-name">{{ d.parentTitle ? d.parentTitle + ' · ' : '' }}{{ d.title }}</span>
              <span class="overdue-meta">👤 {{ d.executorName || '—' }}</span>
              <span class="overdue-meta">接收 {{ fmtTsDate(d.receiveTime) }}</span>
              <span class="overdue-meta">最晚 {{ d.expectDate || '—' }}</span>
              <el-tag type="danger" effect="dark" size="small">逾期 {{ d.overdueDays ?? '—' }} 天</el-tag>
            </div>
          </template>
        </div>
      </el-card>

      <!-- A 上周应完成 -->
      <el-card class="section" shadow="never">
        <template #header>
          <div class="section-header">
            <span class="section-title">📌 上周应完成</span>
            <el-tag type="primary" effect="plain">应完成 {{ report.lastWeekDue.length }}</el-tag>
            <el-tag type="success" effect="plain">已完成 {{ lastWeekDueCompletedCount }}</el-tag>
            <span class="section-hint">计划结束日期落在上周（{{ report.lastWeekStart }} ~ {{ report.lastWeekEnd }}）的任务；未完成即延期</span>
          </div>
        </template>
        <el-empty v-if="report.lastWeekDue.length === 0" description="上周无应完成任务" :image-size="60" />
        <div v-else class="task-list">
          <task-board-card :show-header="true" />
          <task-board-card
            v-for="t in report.lastWeekDue"
            :key="t.taskId"
            :task="t"
            :project-name="t.projectName"
            :current-user-id="viewUserId"
            :mark-overdue="true"
            @detail="openDetail"
          />
        </div>
      </el-card>

      <!-- B 本周计划 -->
      <el-card class="section" shadow="never">
        <template #header>
          <div class="section-header">
            <span class="section-title">📋 本周计划</span>
            <el-tag type="primary" effect="plain">{{ report.thisWeekPlan.length }}</el-tag>
            <span class="section-hint">未完成且计划窗口与本周（{{ report.weekStart }}~{{ report.weekEnd }}）重叠的任务</span>
          </div>
        </template>
        <el-empty v-if="report.thisWeekPlan.length === 0" description="本周无计划任务" :image-size="60" />
        <div v-else class="task-list">
          <task-board-card :show-header="true" />
          <task-board-card
            v-for="t in report.thisWeekPlan"
            :key="t.taskId"
            :task="t"
            :project-name="t.projectName"
            :current-user-id="viewUserId"
            @detail="openDetail"
          />
        </div>
      </el-card>

      <!-- F 需求任务跟踪（E10 需求提报 ∪ PMS 日常任务） -->
      <el-card class="section" shadow="never">
        <template #header>
          <div class="section-header">
            <span class="section-title">📮 需求任务跟踪</span>
            <el-tag type="primary" effect="plain">跟踪中 {{ demandTrackingCount }}</el-tag>
            <el-tag type="warning" effect="plain">未开始 {{ demandNotStartedCount }}</el-tag>
            <el-tag type="danger" effect="plain">呆滞超3天 {{ demandStaleCount }}</el-tag>
            <el-select v-model="demandSourceFilter" size="small" class="demand-filter" placeholder="来源">
              <el-option label="全部来源" value="all" />
              <el-option label="OA提报" value="oa" />
            </el-select>
            <el-select v-model="demandStatusFilter" size="small" class="demand-filter" placeholder="状态">
              <el-option label="全部状态" value="all" />
              <el-option label="未开始" value="received" />
              <el-option label="已确认" value="confirmed" />
              <el-option label="进行中" value="started" />
              <el-option label="已完成" value="completed" />
            </el-select>
            <FilterBuilder v-model="demandCustomFilters" :fields="demandFilterFields" @change="handleDemandFilterChange" />
            <span class="section-hint">什么时候接收 · 是否开始执行 · 呆滞多久（超3天标红）</span>
          </div>
          <FilterChips v-if="demandCustomFilters.length" :model-value="demandCustomFilters" :fields="demandFilterFields" @change="handleDemandFilterChange" />
        </template>
        <el-empty v-if="filteredDemandTracks.length === 0" description="暂无需求任务跟踪数据" :image-size="60" />
        <el-table
          v-else
          :data="filteredDemandTracks"
          border
          stripe
          size="small"
          row-class-name="demandRowClass"
          @row-click="openDemandDetail"
        >
          <el-table-column type="expand" width="36">
            <template #default="{ row }">
              <div class="subtask-wrap">
                <div v-if="!row.subtasks || row.subtasks.length === 0" class="subtask-empty">
                  该行无子任务明细
                </div>
                <el-table v-else :data="row.subtasks" border size="small" class="subtask-table">
                  <el-table-column label="子任务名称" prop="taskName" min-width="160" show-overflow-tooltip />
                  <el-table-column label="执行人" width="90" align="center">
                    <template #default="{ row: t }">{{ t.executorName || '-' }}</template>
                  </el-table-column>
                  <el-table-column label="状态" width="80" align="center">
                    <template #default="{ row: t }">
                      <el-tag :type="demandStatusTag(t.status)" size="small" effect="plain">
                        {{ demandStatusText(t.status) }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column label="确认时间" width="105" align="center">
                    <template #default="{ row: t }">{{ fmtTs(t.confirmTime) }}</template>
                  </el-table-column>
                  <el-table-column label="预计开始" width="100" align="center">
                    <template #default="{ row: t }">{{ fmtDay(t.planStartDate) }}</template>
                  </el-table-column>
                  <el-table-column label="预计结束" width="100" align="center">
                    <template #default="{ row: t }">{{ fmtDay(t.planEndDate) }}</template>
                  </el-table-column>
                  <el-table-column label="开始执行" width="105" align="center">
                    <template #default="{ row: t }">{{ fmtTs(t.startTime) }}</template>
                  </el-table-column>
                  <el-table-column label="呆滞/执行" width="110" align="center">
                    <template #default="{ row: t }">
                      <span v-if="t.status === 'completed'" class="demand-days muted">执行 {{ t.execDays ?? '—' }} 天</span>
                      <span v-else>
                        <b :class="t.stale ? 'demand-days danger' : 'demand-days'">{{ t.stayDays ?? 0 }} 天</b>
                        <span v-if="t.status === 'started'" class="demand-days muted">未动 / 已执行{{ t.execDays ?? '—' }}天</span>
                      </span>
                    </template>
                  </el-table-column>
                  <el-table-column label="期望完成" width="100" align="center">
                    <template #default="{ row: t }">{{ t.expectDate || '-' }}</template>
                  </el-table-column>
                  <el-table-column label="说明" prop="remark" min-width="120" show-overflow-tooltip />
                </el-table>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="80" align="center">
            <template #default="{ row }">
              <el-tag :type="row.source === 'oa' ? 'primary' : 'success'" size="small" effect="plain">
                {{ row.source === 'oa' ? 'OA提报' : '日常任务' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="需求 / 任务名称" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <el-link v-if="row.source === 'daily'" type="primary" @click="openDemandTask(row)">{{ row.title }}</el-link>
              <template v-else>
                <span>{{ row.title }}</span>
                <!-- 迭代17.3：已转项目——徽标跳项目详情 -->
                <el-tag
                  v-if="row.converted"
                  type="success"
                  size="small"
                  effect="dark"
                  class="subtask-badge cursor-pointer"
                  @click="gotoProject(row.projectId)"
                >已立项</el-tag>
                <el-tag
                  v-else-if="row.subtasks && row.subtasks.length"
                  size="small"
                  effect="plain"
                  type="primary"
                  class="subtask-badge"
                >子任务 {{ row.subtasks.length }} 个</el-tag>
                <div v-if="row.taskNo" class="demand-parent">└ 主需求：{{ row.parentTitle || row.bizId }}</div>
              </template>
            </template>
          </el-table-column>
          <el-table-column label="接收日期" width="110" align="center">
            <template #default="{ row }">{{ fmtTsDate(row.receiveTime) }}</template>
          </el-table-column>
          <el-table-column label="确认时间" width="110" align="center">
            <template #default="{ row }">{{ fmtTsDate(row.confirmTime) === '-' ? '—' : fmtTsDate(row.confirmTime) }}</template>
          </el-table-column>
          <el-table-column label="执行人" width="100" show-overflow-tooltip>
            <template #default="{ row }">{{ row.executorName || '-' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <!-- 迭代17.3：已立项行状态列显示「已立项」，不与原状态矛盾 -->
              <el-tag v-if="row.converted" type="success" size="small" effect="plain">已立项</el-tag>
              <el-tag v-else :type="demandStatusTag(row.status)" size="small" effect="plain">
                {{ demandStatusText(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="开始执行" width="110" align="center">
            <template #default="{ row }">{{ fmtTsDate(row.startTime) === '-' ? '—' : fmtTsDate(row.startTime) }}</template>
          </el-table-column>
          <el-table-column label="呆滞/执行" width="110" align="center">
            <template #default="{ row }">
              <!-- 迭代17.3：已立项行呆滞列显示 —，跟踪已由项目承接 -->
              <span v-if="row.converted" class="demand-days muted">—</span>
              <span v-else-if="row.status === 'completed'" class="demand-days muted">
                执行 {{ row.execDays ?? '—' }} 天
              </span>
              <span v-else-if="row.status === 'started'">
                <b :class="row.stale ? 'demand-days danger' : 'demand-days'">{{ row.stayDays }} 天</b>
                <span class="demand-days muted">未动 / 已执行{{ row.execDays ?? '—' }}天</span>
              </span>
              <b v-else :class="row.stale ? 'demand-days danger' : 'demand-days'">{{ row.stayDays }} 天</b>
            </template>
          </el-table-column>
          <el-table-column label="期望完成" width="105" align="center">
            <template #default="{ row }">{{ row.expectDate || '-' }}</template>
          </el-table-column>
        </el-table>
      </el-card>

      <!-- E 未来计划 -->
      <el-card class="section" shadow="never">
        <template #header>
          <div class="section-header">
            <span class="section-title">🗓️ 未来计划</span>
            <el-tag type="warning" effect="plain">{{ report.futurePlans.length }}</el-tag>
            <span class="section-hint">未完成且计划开始日期晚于本周末（{{ report.weekEnd }}）的任务</span>
          </div>
        </template>
        <el-empty v-if="report.futurePlans.length === 0" description="暂无未来计划任务" :image-size="60" />
        <div v-else class="task-list">
          <task-board-card :show-header="true" />
          <task-board-card
            v-for="t in report.futurePlans"
            :key="t.taskId"
            :task="t"
            :project-name="t.projectName"
            :current-user-id="viewUserId"
            @detail="openDetail"
          />
        </div>
      </el-card>

      <!-- D 上周动态 -->
      <el-card class="section" shadow="never">
        <template #header>
          <div class="section-header">
            <span class="section-title">🔄 上周动态（状态/进度变更）</span>
            <el-tag type="info" effect="plain">{{ report.lastWeekChanges.length }}</el-tag>
            <span class="section-hint">上周内发生的状态/进度变更（方案2：精确前后值）</span>
          </div>
        </template>
        <el-empty v-if="report.lastWeekChanges.length === 0" description="上周无状态/进度变更记录" :image-size="60" />
        <div v-else class="change-list">
          <div v-for="c in report.lastWeekChanges" :key="c.taskId" class="change-group">
            <div class="change-group-title">
              <Icon icon="ep:document" class="mr-5px" />
              {{ c.taskName }}
              <el-tag v-if="c.projectName" size="small" effect="plain" type="primary" class="ml-8px">{{ c.projectName }}</el-tag>
            </div>
            <div v-for="(it, i) in (c.changes || [])" :key="i" class="change-item">
              <el-tag size="small" :type="it.operationType === 'progress_update' ? 'warning' : 'info'" effect="plain">
                {{ it.operationType === 'progress_update' ? '进度' : it.operationType === 'status_change' ? '状态' : (it.operationType || '') }}
              </el-tag>
              <span class="change-value">
                {{ formatChangeValue(it.operationType, it.beforeValue) }}
                <Icon icon="ep:right" class="mx-4px" />
                {{ formatChangeValue(it.operationType, it.afterValue) }}
              </span>
              <span class="change-time" v-if="it.operationTime">{{ formatDateTime(it.operationTime) }}</span>
              <span class="change-operator" v-if="it.operatorName">· {{ it.operatorName }}</span>
            </div>
          </div>
        </div>
      </el-card>
    </div>

    <!-- 任务详情抽屉（复用项目详情抽屉，只读为主） -->
    <TaskDetailDrawer ref="taskDrawerRef" />

    <!-- OA 需求详情抽屉（需求任务跟踪行点击快速查看） -->
    <el-drawer v-model="oaDrawerVisible" :size="480" :close-on-click-modal="true" title="OA 需求详情">
      <div v-if="oaDrawerRow" class="oa-detail">
        <div class="oa-detail-title">{{ oaDrawerRow.title }}</div>
        <el-descriptions :column="1" border size="small" class="oa-desc">
          <el-descriptions-item label="流程编号">{{ oaDrawerRow.bizId }}</el-descriptions-item>
          <el-descriptions-item label="主需求" v-if="oaDrawerRow.parentTitle">{{ oaDrawerRow.parentTitle }}</el-descriptions-item>
          <el-descriptions-item label="申请人">{{ oaDrawerRow.applicant || '—' }}</el-descriptions-item>
          <el-descriptions-item label="执行人">{{ oaDrawerRow.executorName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="demandStatusTag(oaDrawerRow.status)" size="small" effect="plain">
              {{ demandStatusText(oaDrawerRow.status) }}
            </el-tag>
            <el-tag v-if="oaDrawerRow.converted" type="success" size="small" effect="plain" class="ml-4px">已立项</el-tag>
            <el-tag v-if="oaDrawerRow.overdue" type="danger" size="small" effect="plain" class="ml-4px">
              逾期 {{ oaDrawerRow.overdueDays ?? '—' }} 天
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="接收时间">{{ fmtTs(oaDrawerRow.receiveTime) }}</el-descriptions-item>
          <el-descriptions-item label="开始执行">{{ fmtTs(oaDrawerRow.startTime) === '—' ? '—' : fmtTs(oaDrawerRow.startTime) }}</el-descriptions-item>
          <el-descriptions-item label="期望完成">{{ oaDrawerRow.expectDate || '—' }}</el-descriptions-item>
          <el-descriptions-item label="呆滞/执行">
            <span v-if="oaDrawerRow.status === 'completed'">执行 {{ oaDrawerRow.execDays ?? '—' }} 天</span>
            <span v-else>{{ oaDrawerRow.stayDays ?? 0 }} 天{{ oaDrawerRow.stale ? '（呆滞）' : '' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="说明" :span="1">{{ oaDrawerRow.remark || '—' }}</el-descriptions-item>
        </el-descriptions>
        <template v-if="oaDrawerRow.subtasks && oaDrawerRow.subtasks.length">
          <div class="oa-subtask-title">子任务明细（{{ oaDrawerRow.subtasks.length }} 个，已完成 {{ oaDrawerRow.subtasks.filter(s => s.status === 'completed').length }}）</div>
          <el-table :data="oaDrawerRow.subtasks" border size="small">
            <el-table-column label="子任务" prop="taskName" min-width="140" show-overflow-tooltip />
            <el-table-column label="执行人" width="80" align="center">
              <template #default="{ row: t }">{{ t.executorName || '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="70" align="center">
              <template #default="{ row: t }">
                <el-tag :type="demandStatusTag(t.status)" size="small" effect="plain">{{ demandStatusText(t.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="预计起止" width="150" align="center">
              <template #default="{ row: t }">{{ fmtDay(t.planStartDate) }} ~ {{ fmtDay(t.planEndDate) }}</template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { getWeeklyReport, getBoardScope, TaskVO, WeeklyReportVO } from '@/api/pms/task'
import { getDemandTrackList, DemandTrackItemVO } from '@/api/pms/demandTrack'
import TaskDetailDrawer from '../project-detail/TaskDetailDrawer.vue'
import TaskBoardCard from '../my-task-board/components/TaskBoardCard.vue'
import SummaryCard from '../components/SummaryCard.vue'
import FilterBuilder from '../components/FilterBuilder.vue'
import FilterChips from '../components/FilterChips.vue'
import { createDemandTrackFilterFields, type FilterCond } from '../utils/filterBuilder'
import { taskStatusMap, formatDate } from '../pms-utils'
import { useUserNames } from '@/hooks/pms/useUserNames'
import { useUserStore } from '@/store/modules/user'
import { useRouter } from 'vue-router'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

defineOptions({ name: 'PmsWeeklyReport' })

const { userList, ensureLoaded: ensureUsersLoaded } = useUserNames()
const userStore = useUserStore()
const router = useRouter()
const currentUserId = computed(() => userStore.getUser?.id)
// 协助人底色判定视角：跟「当前查看的人」走（管理员切换看某人时，以该人的协助角色标蓝），
// 周报接口返回 targetUserId；空时回落登录人 —— 保证所有区块判定统一
const viewUserId = computed(() => report.targetUserId || currentUserId.value)

const loading = ref(false)
const baseDate = ref<string>(formatDate(new Date(), 'YYYY-MM-DD'))
const selectedUsers = ref<(string | number)[]>([])
const ALL_SENTINEL = '__ALL__'

// 看板人员范围（权限判定）：管理员允许全部、领导=本人+下属、非领导=本人
const boardScope = ref<{
  isAdmin?: boolean
  isLeader?: boolean
  loginUserId?: number
  allowedUserIds?: number[] | null
}>({})

const selectableUsers = computed(() => {
  const al = boardScope.value.allowedUserIds
  if (al == null) return userList.value
  const set = new Set(al.map((id) => String(id)))
  return userList.value.filter((u: any) => set.has(String(u.id)))
})

const report = reactive<WeeklyReportVO>({
  weekStart: '',
  weekEnd: '',
  lastWeekStart: '',
  lastWeekEnd: '',
  targetUserId: undefined,
  isAdmin: false,
  isLeader: false,
  lastWeekDue: [],
  thisWeekPlan: [],
  futurePlans: [],
  lastWeekDelayed: [],
  lastWeekChanges: []
})

const historyDelayedShown = computed(
  () => (report.lastWeekDelayed || []).slice(0, 50)
)
const lastWeekDueCompletedCount = computed(
  () => (report.lastWeekDue || []).filter((t: any) => t.completeStatus === 'completed').length
)

// ===== 需求任务跟踪（E10 ∪ 日常任务）=====
const demandTracks = ref<DemandTrackItemVO[]>([])
const demandSourceFilter = ref('all')
const demandStatusFilter = ref('all')
// 2026-12-26：QMS FilterBuilder 自定义筛选（前端内存过滤）
const demandFilterFields = createDemandTrackFilterFields()
const demandCustomFilters = ref<FilterCond[]>([])

/** 单个自定义条件是否命中（按字段类型做匹配） */
const matchDemandCond = (d: DemandTrackItemVO, c: FilterCond): boolean => {
  const field = demandFilterFields.find((f) => f.prop === c.field)
  const raw = (d as any)[c.field]
  const type = field?.type || 'text'
  // 空值操作符
  if (c.op === 'isEmpty') return raw === undefined || raw === null || raw === ''
  if (c.op === 'notEmpty') return raw !== undefined && raw !== null && raw !== ''
  // 日期：比较字符串日期（YYYY-MM-DD / 时间戳格式化后）
  if (type === 'date') {
    const dv = String(raw || '')
    const v = String(c.value || '')
    if (c.op === 'eq') return dv === v
    if (c.op === 'ne') return dv !== v
    if (c.op === 'ge') return dv >= v
    if (c.op === 'le') return dv <= v
    if (c.op === 'between') return dv >= v && dv <= String(c.value2 || '')
    return true
  }
  const sv = String(raw ?? '')
  const v = String(c.value ?? '')
  if (type === 'enum') {
    if (c.op === 'eq') return String(raw) === String(c.value)
    if (c.op === 'ne') return String(raw) !== String(c.value)
    return true
  }
  if (type === 'number') {
    const n = Number(raw)
    const nv = Number(c.value)
    if (c.op === 'eq') return n === nv
    if (c.op === 'ne') return n !== nv
    if (c.op === 'gt') return n > nv
    if (c.op === 'ge') return n >= nv
    if (c.op === 'lt') return n < nv
    if (c.op === 'le') return n <= nv
    if (c.op === 'between') return n >= nv && n <= Number(c.value2 || 0)
    return true
  }
  // text
  if (c.op === 'contains') return sv.includes(v)
  if (c.op === 'ncontains') return !sv.includes(v)
  if (c.op === 'startsWith') return sv.startsWith(v)
  if (c.op === 'eq') return sv === v
  if (c.op === 'ne') return sv !== v
  return true
}

const handleDemandFilterChange = () => {
  // 自定义筛选变化，filteredDemandTracks 会自动重算
}

const filteredDemandTracks = computed(() =>
  (demandTracks.value || []).filter(
    (d) =>
      // 迭代17.3+：逾期未完成需求归「历史延期」板块展示，需求跟踪区块排除
      !d.overdue &&
      // 基线内完成的需求归「上周应完成」完成统计，需求跟踪区块排除
      !d.completedInWeek &&
      (demandSourceFilter.value === 'all' || d.source === demandSourceFilter.value) &&
      // 迭代17.3：已立项行仅在「全部状态」时显示，不参与具体状态筛选
      (demandStatusFilter.value === 'all' || (!d.converted && d.status === demandStatusFilter.value)) &&
      // 2026-12-26：QMS 自定义筛选（所有条件需同时满足）
      demandCustomFilters.value.every((c) => matchDemandCond(d, c))
  )
)
// 逾期未完成需求（E10）：渲染到「历史延期」区块的小节
const overdueDemandTracks = computed(
  () => (demandTracks.value || []).filter((d) => d.overdue && d.source === 'oa')
)
const demandTrackingCount = computed(
  () => (demandTracks.value || []).filter((d) => !d.converted && !d.overdue && d.status !== 'completed').length
)
const demandNotStartedCount = computed(
  () => (demandTracks.value || []).filter((d) => !d.converted && !d.overdue && d.status === 'received').length
)
const demandStaleCount = computed(
  () => (demandTracks.value || []).filter((d) => !d.converted && !d.overdue && d.stale && d.status !== 'completed').length
)

const demandStatusText = (s?: string) =>
  ({ received: '未开始', confirmed: '已确认', started: '进行中', completed: '已完成' } as Record<string, string>)[s as string] || s || '-'
const demandStatusTag = (s?: string) =>
  ({ received: 'warning', confirmed: 'primary', started: 'success', completed: 'info' } as Record<string, string>)[s as string] || 'info'

async function loadDemandTracks(userId?: number, date?: string) {
  try {
    const params: { userId?: number; date?: string } = {}
    if (userId) params.userId = userId
    if (date) params.date = date
    demandTracks.value = ((await getDemandTrackList(
      Object.keys(params).length ? params : undefined
    )) as DemandTrackItemVO[]) || []
  } catch (e) {
    console.error('加载需求任务跟踪失败', e)
    demandTracks.value = []
  }
}

function openDemandTask(row: DemandTrackItemVO) {
  if (row.source !== 'daily' || !row.bizId) return
  taskDrawerRef.value?.open({ taskId: row.bizId } as TaskVO)
}
const taskDrawerRef = ref()
const openDetail = (task: TaskVO) => taskDrawerRef.value?.open(task)

// OA 需求行点击 → 右侧抽屉快速查看详情（2026-12-07）；已立项行跳项目详情
const oaDrawerVisible = ref(false)
const oaDrawerRow = ref<DemandTrackItemVO | null>(null)
function openDemandDetail(row: DemandTrackItemVO) {
  if (row.source === 'daily') {
    openDemandTask(row)
    return
  }
  if (row.converted && row.projectId) {
    gotoProject(row.projectId)
    return
  }
  oaDrawerRow.value = row
  oaDrawerVisible.value = true
}

// 方案2：精确前后值格式化（状态→中文标签；进度→百分比）
const formatChangeValue = (op?: string, v?: string) => {
  if (v == null || v === '') return '—'
  if (op === 'progress_update') return v + '%'
  if (op === 'status_change') return taskStatusMap[v]?.label || v
  return v
}
const formatDateTime = (s?: string) => (s ? String(s).replace('T', ' ').slice(0, 16) : '')

// 需求跟踪时间字段兼容 number 时间戳 / ISO 字符串 → YYYY-MM-DD
const fmtTsDate = (v?: any) => {
  if (v == null) return '-'
  const d = new Date(typeof v === 'number' ? v : String(v).replace('T', ' ').replace(/-/g, '/'))
  return isNaN(d.getTime()) ? '-' : formatDate(d, 'YYYY-MM-DD')
}

// 子任务明细时间字段兼容 number 时间戳 / ISO 字符串 → YYYY-MM-DD HH:mm
const fmtTs = (v?: any) => {
  if (v == null) return '—'
  const d = new Date(typeof v === 'number' ? v : String(v).replace('T', ' ').replace(/-/g, '/'))
  return isNaN(d.getTime()) ? '—' : formatDate(d, 'YYYY-MM-DD HH:mm')
}

// 子任务明细日期字段兼容 number 时间戳 / ISO 字符串 → YYYY-MM-DD
const fmtDay = (v?: any) => {
  if (v == null) return '—'
  const d = new Date(typeof v === 'number' ? v : String(v).replace('T', ' ').replace(/-/g, '/'))
  return isNaN(d.getTime()) ? '—' : formatDate(d, 'YYYY-MM-DD')
}

// 需求跟踪行：无子任务明细的行隐藏展开箭头；已立项行置灰+无展开（迭代17.3 方案A）
const demandRowClass = ({ row }: any) => {
  if (row.converted) return 'converted-row no-subtasks'
  return row.subtasks && row.subtasks.length ? 'has-subtasks' : 'no-subtasks'
}

// 已立项需求：跳转项目详情（承接展示在项目任务卡与项目详情页）
const gotoProject = (projectId?: string) => {
  if (!projectId) return
  router.push({ name: 'PmsProjectDetail', params: { id: String(projectId) } })
}

// 逾期未完成需求：跳转 OA 需求跟踪页（全量台账处理）
const gotoDemandTrack = () => {
  router.push({ name: 'PmsDemandTrack' })
}

const load = async () => {
  if (!baseDate.value) {
    ElMessage.warning('请选择基准日期')
    return
  }
  loading.value = true
  try {
    await ensureUsersLoaded()
    const sel = selectedUsers.value
    const params: { date: string; userId?: number | string } = { date: baseDate.value }
    // 全公司（管理员查看全部）哨兵
    if (sel.includes(ALL_SENTINEL)) {
      params.userId = 0
    } else if (sel.length) {
      params.userId = Number(sel[0])
    }
    // 空选择：管理员按「全公司」、其余按「本人」——后端 resolveReportOwners 已处理
    const data = await getWeeklyReport(params)
    Object.assign(report, data || {})
    // 需求任务跟踪（人员口径与周报一致；全公司视图下仍按本人/首个选中人；周口径跟基准日期联动）
    await loadDemandTracks(
      params.userId ? Number(params.userId) || undefined : undefined,
      params.date
    )
  } catch (e) {
    console.error('加载周报失败', e)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await ensureUsersLoaded()
  // 获取看板人员范围（权限判定）
  try {
    const scopeRes: any = await getBoardScope()
    boardScope.value = scopeRes?.data || {}
  } catch (e) {
    console.warn('[PMS-Weekly] 获取人员范围失败，按本人视图兜底', e)
    boardScope.value = {}
  }
  // 默认选中本人（管理员可清空或选「全公司」查看全部）
  const defaultUid = boardScope.value.loginUserId ?? currentUserId.value
  if (defaultUid != null) selectedUsers.value = [defaultUid]
  await load()
})
</script>

<style scoped>
.demand-filter {
  width: 110px;
  margin-left: 8px;
}
.demand-days {
  font-size: 13px;
}
.demand-days.danger {
  color: #f53f3f;
}
.demand-days.muted {
  color: #909399;
  font-size: 12px;
  display: block;
  line-height: 1.3;
}
.demand-parent {
  color: #86909c;
  font-size: 12px;
  line-height: 1.4;
}
.subtask-badge {
  margin-left: 8px;
}
.subtask-wrap {
  padding: 6px 10px 10px 40px;
}
.subtask-empty {
  color: #86909c;
  font-size: 12px;
  padding: 6px 0;
}
:deep(.no-subtasks .el-table__expand-icon) {
  display: none;
}
/* 迭代17.3：已立项需求行置灰（保留可见性，徽标可点击跳项目） */
:deep(.converted-row) {
  --el-table-tr-bg-color: #f7f8fa;
  color: #86909c;
}
:deep(.converted-row .el-table__cell) {
  color: #86909c;
}
.cursor-pointer {
  cursor: pointer;
}
/* 迭代17.3+：历史延期区块内的逾期未完成需求小节 */
.overdue-demand-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 600;
  color: #1d2129;
  margin: 14px 0 8px;
}
.overdue-demand-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 8px 12px;
  border: 1px solid #fde2e2;
  border-radius: 6px;
  background: #fff7f7;
  margin-bottom: 8px;
  cursor: pointer;
}
.overdue-demand-row:hover {
  border-color: #f53f3f;
}
.overdue-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 600;
  color: #1d2129;
}
.overdue-meta {
  flex-shrink: 0;
  font-size: 12px;
  color: #86909c;
}
/* OA 需求详情抽屉（2026-12-07） */
.oa-detail-title {
  font-size: 16px;
  font-weight: 600;
  color: #1d2129;
  margin-bottom: 12px;
  line-height: 1.5;
}
.oa-subtask-title {
  font-size: 13px;
  font-weight: 600;
  color: #1d2129;
  margin: 14px 0 8px;
}
.ml-4px {
  margin-left: 4px;
}
.section {
  margin-bottom: 16px;
}
.section-header {
  display: flex;
  align-items: center;
  gap: 10px;
}
.section-title {
  font-size: 15px;
  font-weight: 600;
  color: #1d2129;
}
.section-hint {
  font-size: 12px;
  color: #86909c;
}
.task-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.task-list > :nth-child(even) {
  background: #fafbfc;
}
.delay-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.delay-more {
  margin-top: 8px;
  text-align: center;
  color: #909399;
  font-size: 12px;
}
.delay-row {
  /* 任务卡内部「延期」列已显示延期天数（红 tag），不再叠加外部徽标（曾造成视觉错位） */
  display: block;
}
.change-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.change-group {
  border: 1px solid #e5e6eb;
  border-radius: 6px;
  padding: 12px 16px;
  background: #fff;
}
.change-group-title {
  font-size: 14px;
  font-weight: 600;
  color: #1d2129;
  display: flex;
  align-items: center;
  margin-bottom: 10px;
}
.change-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: #4e5969;
  padding: 4px 0;
}
.change-value {
  font-weight: 600;
  color: #1d2129;
}
.change-time {
  color: #86909c;
}
.change-operator {
  color: #86909c;
}
.ml-8px {
  margin-left: 8px;
}
.mx-4px {
  margin-left: 4px;
  margin-right: 4px;
}
</style>
