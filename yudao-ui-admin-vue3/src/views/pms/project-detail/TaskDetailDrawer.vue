<template>
  <el-drawer v-model="drawerVisible" :size="720" :with-header="false" :close-on-click-modal="true">
    <div class="task-drawer">
      <!-- 顶部标题栏 -->
      <div class="drawer-header">
        <div class="header-content">
          <div class="header-top">
            <h3 class="task-name">{{ task?.taskName }}</h3>
            <div class="header-actions">
              <el-button text @click="drawerVisible = false"><Icon icon="ep:close" size="20" /></el-button>
            </div>
          </div>
          <div class="header-meta">
            <el-tag :style="getStatusStyle(task?.completeStatus)" size="small" effect="light">
              {{ getStatusLabel(task?.completeStatus) }}
            </el-tag>
            <!-- #3 派发审核：审核状态 -->
            <el-tag :style="getReviewStatusStyle(task?.reviewStatus)" size="small" effect="light">
              {{ getReviewStatusLabel(task?.reviewStatus) }}
            </el-tag>
            <span class="progress-text">进度 {{ task?.progress || 0 }}%</span>
            <el-progress :percentage="task?.progress || 0" :stroke-width="4" :show-text="false" style="width: 100px" />
          </div>
          <div class="header-ops" style="display: flex; gap: 8px; margin-top: 8px; flex-wrap: wrap">
            <el-button v-if="!isEditMode && task?.completeStatus !== 'completed' && checkPermi(['pms:task:update'])"
              type="primary" plain size="small" @click="enterEditMode">
              <Icon icon="ep:edit" class="mr-4px" />编辑任务
            </el-button>
            <el-button v-if="!isEditMode && canSimulateDingtalk"
              type="success" plain size="small" @click="simulateDingtalkConfirm">
              <Icon icon="ep:chat-dot-round" class="mr-4px" />模拟钉钉确认
            </el-button>
            <el-button v-if="!isEditMode && canAccept"
              type="primary" size="small" :loading="accepting" @click="handleAccept">
              <Icon icon="ep:check" class="mr-4px" />确认接收任务
            </el-button>
            <!-- #3 派发审核：审核流程快捷按钮 -->
            <el-button v-if="!isEditMode && canSubmitReview" type="warning" plain size="small" @click="handleSubmitReviewBtn">
              <Icon icon="ep:upload" class="mr-4px" />提交审核
            </el-button>
            <el-button v-if="!isEditMode && canApproveReview" type="success" plain size="small" @click="handleApproveReviewBtn">
              <Icon icon="ep:select" class="mr-4px" />通过
            </el-button>
            <el-button v-if="!isEditMode && canRejectReview" type="danger" plain size="small" @click="handleRejectReviewBtn">
              <Icon icon="ep:close" class="mr-4px" />驳回
            </el-button>
            <!-- 删除任务：需 pms:task:delete 权限；PM可删所有，非PM只能删自己负责的 -->
            <el-button
              v-if="!isEditMode && checkPermi(['pms:task:delete']) && (isPM || String(task?.mainOwnerId) === currentUserId)"
              type="danger" plain size="small" @click="handleDeleteTask"
            >
              <Icon icon="ep:delete" class="mr-4px" />删除任务
            </el-button>
            <el-button v-if="isEditMode" type="primary" size="small" :loading="savingEdit" @click="saveEdit">保存</el-button>
            <el-button v-if="isEditMode" size="small" @click="cancelEdit">取消</el-button>
          </div>
        </div>
      </div>

      <!-- Tab 内容 -->
      <div class="drawer-body">
        <el-tabs v-model="activeTab">
          <!-- 基本信息 -->
          <el-tab-pane label="基本信息" name="info">
            <!-- 编辑模式 -->
            <div v-if="isEditMode">
              <el-form label-width="100px">
                <el-form-item label="任务名称">
                  <el-input v-model="editForm.taskName" placeholder="请输入任务名称" />
                </el-form-item>
                <el-form-item label="任务阶段">
                  <el-select v-model="editForm.stageId" filterable clearable placeholder="选择所属阶段" class="w-full">
                    <el-option
                      v-for="s in (props.stages || [])"
                      :key="s.stageId"
                      :label="s.stageName"
                      :value="String(s.stageId)"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="责任人">
                  <el-select v-model="editForm.mainOwnerId" filterable placeholder="选择责任人" class="w-full">
                    <el-option v-for="m in projectMembers" :key="m.userId" :label="getUserName(m.userId)" :value="String(m.userId)" />
                  </el-select>
                </el-form-item>
                <el-form-item label="协助人">
                  <el-select v-model="editForm.helperIds" multiple filterable placeholder="选择协助人" class="w-full">
                    <el-option v-for="m in projectMembers" :key="m.userId" :label="getUserName(m.userId)" :value="String(m.userId)" />
                  </el-select>
                </el-form-item>
                <el-form-item label="计划开始">
                  <el-date-picker v-model="editForm.planStartDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" class="w-full" :disabled-date="disabledTaskStartDate" />
                </el-form-item>
                <el-form-item label="计划结束">
                  <el-date-picker v-model="editForm.planEndDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" class="w-full" :disabled-date="disabledTaskEndDate" />
                </el-form-item>
                <el-form-item label="前置任务">
                  <el-select
                    v-model="editForm.predecessorIds"
                    multiple
                    filterable
                    clearable
                    class="w-full"
                    placeholder="选择前置任务（FS：前置完成后本任务才能开始，甘特图连线显示）"
                  >
                    <el-option
                      v-for="t in siblingTasks"
                      :key="t.taskId"
                      :label="t.taskName"
                      :value="String(t.taskId)"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="任务类型">
                  <el-select filterable v-model="editForm.taskType" class="w-full">
                    <el-option v-for="opt in taskTypeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
                  </el-select>
                </el-form-item>
                <el-form-item label="优先级">
                  <el-select filterable v-model="editForm.priority" class="w-full">
                    <el-option v-for="opt in priorityOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
                  </el-select>
                </el-form-item>
                <el-form-item label="工期(天)">
                  <el-input-number v-model="editForm.cycle" :min="1" :max="999" class="w-full" />
                </el-form-item>
                <el-form-item label="里程碑">
                  <el-switch v-model="editForm.isMilestone" />
                </el-form-item>
                <el-form-item label="任务描述">
                  <el-input v-model="editForm.description" type="textarea" :rows="3" />
                </el-form-item>
                <el-form-item label="要求输出物">
                  <el-switch v-model="editForm.requireDeliverable" />
                  <span style="margin-left: 8px; color: #86909c; font-size: 12px">开启后：提交审核前必须先上传任务文档</span>
                </el-form-item>
                <el-form-item label="输出物要求">
                  <el-input v-model="editForm.outputRequirement" type="textarea" :rows="2" />
                </el-form-item>
                <el-form-item label="完成标准">
                  <el-input v-model="editForm.completionStandard" type="textarea" :rows="2" />
                </el-form-item>
              </el-form>
            </div>
            <!-- 查看模式 -->
            <el-descriptions v-else :column="2" border size="small">
              <el-descriptions-item label="任务名称" :span="2">{{ task?.taskName }}</el-descriptions-item>
              <el-descriptions-item label="任务阶段">{{ getStageName(task?.stageId) }}</el-descriptions-item>
              <el-descriptions-item label="任务类型">{{ getTaskTypeLabel(task?.taskType) }}</el-descriptions-item>
              <el-descriptions-item label="优先级">
                <el-tag :color="priorityMap[task?.priority || 'normal']?.color" effect="plain" size="small">
                  {{ priorityMap[task?.priority || 'normal']?.label || '普通' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="里程碑">
                <el-tag v-if="task?.isMilestone" type="warning" size="small">是</el-tag>
                <span v-else>否</span>
              </el-descriptions-item>
              <el-descriptions-item label="负责人">{{ getOwnerName(task) }}</el-descriptions-item>
              <el-descriptions-item label="参与人">{{ getHelperNames(task) }}</el-descriptions-item>
              <!-- #1 子任务层级 / #3 派发审核 新字段 -->
              <el-descriptions-item label="层级">{{ (task?.level || 1) }} 级（{{ (task?.level || 1) >= 3 ? '已是最深层' : '可继续拆分' }}）</el-descriptions-item>
              <el-descriptions-item label="审核人">{{ getUserName(task?.reviewerId) || '未指定' }}</el-descriptions-item>
              <el-descriptions-item label="派发人">{{ task?.assignerId != null ? getUserName(task?.assignerId) : '未派发' }}</el-descriptions-item>
              <el-descriptions-item label="审核策略">{{ getReviewPolicyLabel(task?.reviewPolicy) }}</el-descriptions-item>
              <el-descriptions-item v-if="task?.reviewStatus === 'rejected'" label="驳回原因" :span="2">
                <span style="color: #F53F3F">{{ task?.reviewComment || '未填写' }}</span>
              </el-descriptions-item>
              <el-descriptions-item label="计划开始">{{ formatDate(task?.planStartDate) }}</el-descriptions-item>
              <el-descriptions-item label="计划结束">
                <span :style="{ color: isDelayed ? '#F53F3F' : '' }">
                  {{ formatDate(task?.planEndDate) }}
                  <el-tag v-if="isDelayed" type="danger" size="small" effect="plain" style="margin-left: 4px">
                    延期{{ delayDays }}天
                  </el-tag>
                </span>
              </el-descriptions-item>
              <el-descriptions-item label="前置任务">
                <span v-if="(task as any)?.predecessorIds" style="color: #4E5969">
                  {{ getPredecessorNames() }}
                </span>
                <span v-else style="color: #C9CDD4">无</span>
              </el-descriptions-item>
              <el-descriptions-item label="实际完成">{{ formatDate(task?.actualCompleteDate) }}</el-descriptions-item>
              <el-descriptions-item label="工期">{{ task?.cycle || '-' }}天</el-descriptions-item>
              <el-descriptions-item label="描述" :span="2">{{ task?.description || '-' }}</el-descriptions-item>
              <el-descriptions-item label="输出物要求" :span="2">{{ task?.outputRequirement || '-' }}</el-descriptions-item>
                  <el-descriptions-item label="要求输出物">{{ task?.requireDeliverable ? '是' : '否' }}</el-descriptions-item>
              <el-descriptions-item label="完成标准" :span="2">{{ task?.completionStandard || '-' }}</el-descriptions-item>
            </el-descriptions>
          </el-tab-pane>

          <!-- 进度填报 -->
          <el-tab-pane label="进度填报" name="progress">
            <div style="margin-bottom: 12px">
              <el-button type="primary" size="small" @click="showProgressDialog = true" v-if="canReportProgress && task?.completeStatus !== 'completed' && task?.completeStatus !== 'paused'">
                <Icon icon="ep:edit" class="mr-4px" />进度填报
              </el-button>
            </div>
            <el-table :data="progressList" stripe size="small" style="width: 100%">
              <el-table-column label="时间" width="150">
                <template #default="{ row }">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</template>
              </el-table-column>
              <el-table-column label="进度" width="80">
                <template #default="{ row }">
                  <el-progress :percentage="row.progress" :stroke-width="6" />
                </template>
              </el-table-column>
              <el-table-column label="填报人" width="100">
                <template #default="{ row }">{{ row.reporter || '-' }}</template>
              </el-table-column>
              <el-table-column label="备注" prop="remark" show-overflow-tooltip />
            </el-table>
            <el-empty v-if="progressList.length === 0" description="暂无进度记录" :image-size="60" />
          </el-tab-pane>

          <!-- 输出物 -->
          <el-tab-pane label="输出物" name="outputs">
            <div style="margin-bottom: 12px">
              <el-button type="primary" size="small" @click="handleUpload" v-if="checkPermi(['pms:task:update'])">
                <Icon icon="ep:upload" class="mr-4px" />上传文件
              </el-button>
            </div>
            <el-table :data="outputList" stripe size="small" style="width: 100%">
              <el-table-column label="文件名" prop="fileName" show-overflow-tooltip>
                <template #default="{ row }">
                  <Icon icon="ep:document" class="mr-4px" />{{ row.fileName }}
                </template>
              </el-table-column>
              <el-table-column label="版本" width="80" prop="version" />
              <el-table-column label="大小" width="80">
                <template #default="{ row }">{{ formatFileSize(row.fileSize) }}</template>
              </el-table-column>
              <el-table-column label="上传时间" width="120">
                <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="80">
                <template #default="{ row }">
                  <el-button link type="primary" size="small" @click="handleViewOutput(row)">查看</el-button>
                </template>
              </el-table-column>
            </el-table>
            <el-empty v-if="outputList.length === 0" description="暂无输出物" :image-size="60" />
          </el-tab-pane>

          <!-- 变更记录 -->
          <el-tab-pane label="变更记录" name="changes">
            <el-table :data="changeList" stripe size="small" style="width: 100%">
              <el-table-column label="变更编号" prop="changeCode" width="140" />
              <el-table-column label="类型" width="100">
                <template #default="{ row }">
                  <el-tag :type="row.changeType === 'schedule' ? 'warning' : 'info'" size="small">{{ getChangeTypeLabel(row.changeType) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="80">
                <template #default="{ row }">
                  <el-tag :type="row.status === 'approved' ? 'success' : 'warning'" size="small">{{ getChangeStatusLabel(row.status) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="变更说明" prop="changeReason" show-overflow-tooltip />
            </el-table>
            <el-empty v-if="changeList.length === 0" description="暂无变更记录" :image-size="60" />
          </el-tab-pane>

          <!-- 子任务（#1 子任务层级） -->
          <el-tab-pane label="子任务" name="subtasks">
            <div style="margin-bottom: 12px">
              <el-button type="primary" size="small" @click="openCreateSubtask" v-if="canCreateSubtask">
                <Icon icon="ep:plus" class="mr-4px" />添加子任务
              </el-button>
            </div>
            <el-table :data="subTaskList" stripe size="small" style="width: 100%">
              <el-table-column label="任务名称" prop="taskName" show-overflow-tooltip>
                <template #default="{ row }">
                  <el-button link type="primary" size="small" @click="openSubtask(row)">{{ row.taskName }}</el-button>
                </template>
              </el-table-column>
              <el-table-column label="负责人" width="100">
                <template #default="{ row }">{{ getUserName(row.mainOwnerId) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="100">
                <template #default="{ row }">
                  <el-tag :style="getStatusStyle(row.completeStatus)" size="small" effect="light">{{ getStatusLabel(row.completeStatus) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="审核" width="90">
                <template #default="{ row }">
                  <el-tag :style="getReviewStatusStyle(row.reviewStatus)" size="small" effect="light">{{ getReviewStatusLabel(row.reviewStatus) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="进度" width="120">
                <template #default="{ row }">
                  <el-progress :percentage="row.progress || 0" :stroke-width="6" />
                </template>
              </el-table-column>
            </el-table>
            <el-empty v-if="subTaskList.length === 0" description="暂无子任务" :image-size="60" />
          </el-tab-pane>

          <!-- 审核 -->
          <el-tab-pane label="审核" name="review">
            <div v-if="canReview" class="review-form">
              <el-form label-width="80px">
                <el-form-item label="审核结果">
                  <el-radio-group v-model="reviewForm.result">
                  <el-radio label="approved">通过</el-radio>
                  <el-radio label="rejected">驳回</el-radio>
                  </el-radio-group>
                </el-form-item>
                <el-form-item label="审核意见">
                  <el-input v-model="reviewForm.opinion" type="textarea" :rows="3" placeholder="请输入审核意见" />
                </el-form-item>
                <el-form-item>
                  <el-button @click="drawerVisible = false">取消</el-button>
                  <el-button type="primary" @click="handleSubmitReview">提交审核</el-button>
                </el-form-item>
              </el-form>
            </div>
            <el-empty v-else description="您不是此任务的审核人" :image-size="60" />
          </el-tab-pane>
        </el-tabs>
      </div>

      <!-- 底部操作栏 -->
      <div class="drawer-footer">
        <template v-if="task?.completeStatus !== 'completed'">
          <el-button @click="handleReportProgress" v-if="canReportProgress">
            <Icon icon="ep:edit" class="mr-4px" />进度填报
          </el-button>
          <el-button @click="handlePause" v-if="task?.completeStatus === 'in_progress' && checkPermi(['pms:task:update'])">
            <Icon icon="ep:video-pause" class="mr-4px" />暂停任务
          </el-button>
          <el-button type="warning" @click="handleResume" v-if="task?.completeStatus === 'paused' && checkPermi(['pms:task:update'])">
            <Icon icon="ep:video-play" class="mr-4px" />恢复任务
          </el-button>
          <el-button type="success" @click="handleSubmitComplete" v-if="task?.completeStatus === 'in_progress' || task?.completeStatus === 'delayed'">
            <Icon icon="ep:circle-check" class="mr-4px" />提交完成
          </el-button>
          <el-button v-if="checkPermi(['pms:task:update'])" type="primary" plain @click="openEditOwnerDialog">
            <Icon icon="ep:user" class="mr-4px" />修改责任人
          </el-button>
        </template>
        <el-button @click="handleCreateChange" v-if="ALLOW_CHANGE_STATUSES.includes(task?.completeStatus)">
          <Icon icon="ep:edit-pen" class="mr-4px" />发起变更
        </el-button>
      </div>
    </div>

    <!-- 进度填报弹窗 -->
    <el-dialog v-model="showProgressDialog" title="进度填报" width="480px" append-to-body>
      <el-form label-width="80px">
        <el-form-item label="当前进度">{{ task?.progress || 0 }}%</el-form-item>
        <el-form-item label="填报进度">
          <el-input-number
            v-model="progressForm.progress"
            :min="task?.progress || 0"
            :max="100"
            :step="10"
            :precision="0"
            controls-position="right"
          />
          <span class="ml-8px">%</span>
        </el-form-item>
        <el-form-item label="剩余工期">
          <el-input-number v-model="progressForm.remainingDays" :min="0" />天
        </el-form-item>
        <el-form-item label="填报说明">
          <el-input v-model="progressForm.remark" type="textarea" :rows="3" placeholder="请输入填报说明" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showProgressDialog = false">取消</el-button>
        <el-button type="primary" @click="submitProgress">提交填报</el-button>
      </template>
    </el-dialog>

    <!-- 修改责任人弹窗 -->
    <el-dialog v-model="showEditOwnerDialog" title="修改责任人" width="400px" append-to-body>
      <el-form label-width="80px">
        <el-form-item label="当前责任人">
          <span>{{ getUserName(task?.mainOwnerId) || '未分配' }}</span>
        </el-form-item>
        <el-form-item label="新责任人">
          <el-select v-model="newOwnerId" filterable placeholder="选择项目成员" class="w-full">
            <el-option v-for="m in projectMembers" :key="m.userId" :label="getUserName(m.userId)" :value="String(m.userId)" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showEditOwnerDialog = false">取消</el-button>
        <el-button type="primary" :loading="changingOwner" @click="changeOwner">确认修改</el-button>
      </template>
    </el-dialog>
  </el-drawer>

  <!-- 提交完成确认弹窗 -->
  <el-dialog v-model="showSubmitDialog" title="提交完成确认" width="480px" append-to-body>
    <el-alert
      v-if="task?.isOutputRequired && !hasDeliverable"
      title="此任务需要输出物，请先上传"
      type="warning"
      :closable="false"
      show-icon
      description="根据流程要求，提交完成前必须至少关联一个输出物文件。"
      class="mb-16px"
    />
    <el-form label-width="90px">
      <el-form-item label="实际完成日期" required>
        <el-date-picker v-model="submitForm.actualCompleteDate" type="date" value-format="YYYY-MM-DD" placeholder="请选择实际完成日期" class="w-full" />
      </el-form-item>
      <el-form-item label="完成说明">
        <el-input v-model="submitForm.completionNote" type="textarea" :rows="3" placeholder="请描述完成情况" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="showSubmitDialog = false">取消</el-button>
      <el-button type="primary" :disabled="task?.isOutputRequired && !hasDeliverable" @click="confirmSubmitComplete">确认提交</el-button>
    </template>
  </el-dialog>

  <!-- 隐藏的文件上传 input -->
  <input
    ref="fileInputRef"
    type="file"
    style="display: none"
    @change="handleFileSelect"
  />
</template>

<script setup lang="ts">
import { TaskVO, updateTask, getTask, getTaskList, simulateDingtalkConfirm as simulateDingtalkConfirmApi, acceptTask as acceptTaskApi, submitTaskCompletion, submitReview, approveReview, rejectReview, getSubTaskList, deleteTask } from '@/api/pms/task'
import { getProjectMemberList } from '@/api/pms/member'
import { getDocumentList, createDocument } from '@/api/pms/document'
import { getChangeRecordList } from '@/api/pms/change'
import {
  taskStatusMap, priorityMap, formatDate, calcDelayDays, calcDuration,
  getReviewStatusLabel, getReviewStatusStyle, getReviewPolicyLabel,
  getDynamicTaskTypeOptions, getDynamicPriorityOptions
} from '../pms-utils'
import { checkPermi } from '@/utils/permission'
import { getAccessToken, getTenantId } from '@/utils/auth'
import { useUserNames } from '@/hooks/pms/useUserNames'
import { useProjectPerm, PERM } from '@/hooks/pms/useProjectPerm'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'TaskDetailDrawer' })

// 【PMS】下拉统一走系统字典真源
const taskTypeOptions = getDynamicTaskTypeOptions()
const priorityOptions = getDynamicPriorityOptions()

const emit = defineEmits<{
  (e: 'refresh'): void
  (e: 'edit', task: TaskVO): void
  (e: 'upload', task: TaskVO): void
  (e: 'create-change', task: TaskVO): void
  (e: 'create-subtask', task: TaskVO): void
}>()
const message = useMessage()
const { getUserName, getUserNamesFromStr } = useUserNames()

const props = defineProps<{
  project?: any  // 项目整体，用于日期范围校验
  stages?: any[] // 项目阶段列表（用于基本信息编辑/查看阶段字段）
}>()

const drawerVisible = ref(false)
const activeTab = ref('info')
const task = ref<TaskVO | null>(null)
const showProgressDialog = ref(false)
// 修改责任人对话框状态
const showEditOwnerDialog = ref(false)
const newOwnerId = ref('')
const changingOwner = ref(false)
const projectMembers = ref<any[]>([])

// 项目级权限（降级放行）：矩阵未初始化或尚未加载完成 → 放行，避免存量项目误隐藏按钮
const { loadPerm: loadPermP, can: canProjectPerm, permLoaded: permLoadedP, permKeys: permKeysP } = useProjectPerm()
const canProject = (permKey: string): boolean => {
  if (!permLoadedP.value) return true
  if (permKeysP.value.size === 0) return true
  return canProjectPerm(permKey)
}

// ==================== #1 子任务层级：子任务列表 ====================
const subTaskList = ref<any[]>([])
const loadSubTasks = async () => {
  if (!task.value?.taskId) {
    subTaskList.value = []
    return
  }
  try {
    const res = await getSubTaskList(String(task.value.taskId))
    subTaskList.value = (res as any[]) || []
  } catch {
    subTaskList.value = []
  }
}
// 点击子任务：在当前抽屉内打开该子任务详情（重新拉取最新数据）
const openSubtask = (row: TaskVO) => {
  open(row)
}
// 添加子任务：通知父组件打开新建弹窗并预填父任务
const openCreateSubtask = () => {
  if (task.value) emit('create-subtask', task.value)
}

// 当前登录用户身份
const currentUserId = computed(() => String(useUserStore().getUser?.id || ''))
const isPM = computed(() => {
  if (!props.project?.projectManagerId) return false
  if (String(props.project.projectManagerId) === currentUserId.value) return true
  const roles = useUserStore().getUser?.roles || []
  return Array.isArray(roles) && roles.includes('super_admin')
})

// ==================== #3 派发审核：权限与动作 ====================
// 是否为该任务的审核人（或项目经理/超管）
const canReviewTask = computed(() => {
  if (!task.value) return false
  const reviewerId = task.value.reviewerId
  const isReviewer = reviewerId != null && String(reviewerId) === currentUserId.value
  return isReviewer || isPM.value
})
// 提交审核：任务处于进行中/延期/已驳回，且当前用户是负责人或 PM，且审核状态非进行中/已完成
const canSubmitReview = computed(() => {
  if (!task.value || isEditMode.value) return false
  if (!checkPermi(['pms:task:update'])) return false
  if (!canProject(PERM.TASK_REVIEW)) return false
  const statusOk = ['in_progress', 'delayed', 'rejected'].includes(task.value.completeStatus || '')
  if (!statusOk) return false
  const rs = task.value.reviewStatus || 'none'
  if (rs === 'submitted' || rs === 'completed') return false
  const isOwner = String(task.value.mainOwnerId) === currentUserId.value
  return isOwner || isPM.value
})
const canApproveReview = computed(() => {
  if (!task.value || isEditMode.value) return false
  if (task.value.reviewStatus !== 'submitted') return false
  return canReviewTask.value
})
const canRejectReview = computed(() => canApproveReview.value)
// 允许发起变更的任务状态：任务创建后即可发起变更（走审核流程），不限于已完成
const ALLOW_CHANGE_STATUSES = ['not_started', 'pending_accept', 'in_progress', 'delayed', 'paused', 'rejected', 'completion_pending_review', 'completed']
// 添加子任务：层级未满 3 级且拥有任务创建菜单权限
const canCreateSubtask = computed(() => {
  if (!task.value) return false
  if (!checkPermi(['pms:task:create'])) return false
  if (!canProject(PERM.TASK_CREATE)) return false
  return (task.value.level || 1) < 3
})

// 编辑模式状态
const isEditMode = ref(false)
const savingEdit = ref(false)
const editForm = reactive<any>({})

// 前置依赖（2026-12-16 甘特优化）：同项目任务选项（编辑多选用），排除自身与子任务（防直接环路）
const siblingTasks = ref<TaskVO[]>([])
const loadSiblingTasks = async () => {
  const pid = (task.value as any)?.projectId
  if (!pid) {
    siblingTasks.value = []
    return
  }
  try {
    const list = await getTaskList({ projectId: pid }) as any
    siblingTasks.value = (Array.isArray(list) ? list : (list?.list || [])).filter(
      (t: TaskVO) => String(t.taskId) !== String((task.value as any)?.taskId)
    )
  } catch {
    siblingTasks.value = []
  }
}
// 前置任务 ID 串 → 名称展示（详情查看模式）
const getPredecessorNames = () => {
  const raw = (task.value as any)?.predecessorIds
  if (!raw) return '—'
  const ids = String(raw).split(',').map(s => s.trim()).filter(Boolean)
  const names = ids.map(id => {
    const t = siblingTasks.value.find(x => String(x.taskId) === id)
    if (t) return t.taskName
    // 选项未加载（查看模式未拉列表）时兜底拉一次
    return null
  })
  return names.filter(Boolean).join('、') || `（${ids.length} 个前置任务）`
}

watch(
  () => [editForm.planStartDate, editForm.planEndDate],
  ([start, end]) => {
    if (start && end && end >= start) {
      editForm.cycle = calcDuration(start, end)
    }
  }
)

// 列表数据
const progressList = ref<any[]>([])
const outputList = ref<any[]>([])
const changeList = ref<any[]>([])

const progressForm = reactive({
  progress: 0,
  remainingDays: 0,
  remark: ''
})

const reviewForm = reactive({
  result: '',
  opinion: ''
})

// ==================== 权限 ====================
const canReportProgress = computed(() => checkPermi(['pms:task:update']))
// 审核表单仅对审核人 / 项目经理 / 超管开放
const canReview = computed(() => canReviewTask.value)

// ==================== 计算属性 ====================
const isDelayed = computed(() => {
  if (!task.value) return false
  return calcDelayDays(task.value.planEndDate, task.value.completeStatus) > 0
})

const delayDays = computed(() => {
  if (!task.value) return 0
  return calcDelayDays(task.value.planEndDate, task.value.completeStatus)
})

// 模拟钉钉确认：仅在未开始状态可用
const canSimulateDingtalk = computed(() =>
  task.value?.completeStatus === 'not_started'
)
// 确认接收：仅「待接收」状态可用（员工/PM 一键接收派发的任务）
const canAccept = computed(() =>
  task.value?.completeStatus === 'pending_accept'
)

// ==================== 方法 ====================
const open = async (taskData: TaskVO) => {
  drawerVisible.value = true
  // 重新获取最新任务数据，避免使用旧对象 (P0 修复: 列表与详情状态不一致)
  try {
    const freshTask = await getTask(String(taskData.taskId))
    task.value = freshTask || taskData
  } catch {
    task.value = taskData
  }
  activeTab.value = 'info'
  progressForm.progress = task.value?.progress || 0

  // 加载项目成员列表（用于修改责任人）
  await loadProjectMembers()

  // 加载项目级权限矩阵（未初始化时降级放行，不影响功能）
  if (props.project?.projectId) {
    try { await loadPermP(props.project.projectId) } catch { /* 权限模块未部署则忽略 */ }
  }

  // 优先从 task 数据加载
  progressList.value = task.value?.progressHistory || []
  outputList.value = task.value?.outputList || []
  changeList.value = task.value?.changeList || []

  // 加载进度记录、输出物、变更记录、子任务
  await loadProgressList()
  await loadOutputList()
  await loadChangeList()
  await loadSubTasks()
  // 前置依赖：拉同项目任务列表（编辑选项 + 查看模式名称展示）
  await loadSiblingTasks()
}

const loadProgressList = async () => {
  if (!task.value) return
  try {
    // 进度记录通过 task 的 progress 字段构建单条记录
    if (task.value.progress !== undefined && task.value.progress > 0) {
      progressList.value = [{
        progress: task.value.progress,
        reporter: '',
        remark: '当前进度',
        createTime: task.value.createTime || new Date().toISOString()
      }]
    } else {
      progressList.value = []
    }
  } catch {
    progressList.value = []
  }
}

const loadOutputList = async () => {
  if (!task.value) return
  try {
    const res = await getDocumentList()
    const docs = ((res as any)?.data || (res as any[]) || []).filter(
      (d: any) => String(d.taskId) === String(task.value!.taskId)
    )
    outputList.value = docs
  } catch {
    outputList.value = []
  }
}

const loadChangeList = async () => {
  if (!task.value) return
  try {
    const res = await getChangeRecordList()
    const allChanges = ((res as any)?.data || (res as any[]) || [])
    // P0-03: 变更记录按当前 taskId 隔离过滤
    changeList.value = allChanges.filter(c => String(c.taskId || c.affectedTasks) === String(task.value!.taskId))
  } catch {
    changeList.value = []
  }
}

const getStatusStyle = (status?: string) => {
  const s = taskStatusMap[status || '']
  return s ? `color: ${s.textColor}; background: ${s.bgColor}; border-color: ${s.borderColor};` : ''
}

const getStatusLabel = (status?: string) => taskStatusMap[status || '']?.label || '-'
const getOwnerName = (t?: TaskVO) => getUserName(t?.mainOwnerId)
const getHelperNames = (t?: TaskVO) => getUserNamesFromStr(t?.helperIds)
const getTaskTypeLabel = (type?: string) => taskTypeOptions.find(o => o.value === type)?.label || type || '-'

// 从 props.stages 中按 stageId 解析阶段名称（查看模式展示用）
const getStageName = (stageId?: any): string => {
  if (stageId == null || stageId === '') return '-'
  const s = (props.stages || []).find((x: any) => String(x.stageId) === String(stageId))
  return s ? s.stageName : '-'
}
const getChangeTypeLabel = (type: string) => ({ schedule: '工期变更', scope: '范围变更', cost: '成本变更' }[type] || type)
const getChangeStatusLabel = (status: string) => ({ pending: '待审批', approved: '已通过', rejected: '已驳回' }[status] || status)

const formatFileSize = (bytes?: number) => {
  if (!bytes) return '-'
  if (bytes < 1024) return bytes + 'B'
  if (bytes < 1048576) return (bytes / 1024).toFixed(1) + 'KB'
  return (bytes / 1048576).toFixed(1) + 'MB'
}

// ==================== 操作 ====================
// ==================== 编辑模式 ====================
const enterEditMode = () => {
  if (!task.value) return
  // 复制任务数据到编辑表单
  Object.keys(editForm).forEach(k => delete editForm[k])
  Object.assign(editForm, task.value)
  // helperIds: string → array 适配多选
  if (typeof editForm.helperIds === 'string' && editForm.helperIds) {
    editForm.helperIds = editForm.helperIds.split(',').map((s: string) => s.trim()).filter(Boolean)
  } else if (!Array.isArray(editForm.helperIds)) {
    editForm.helperIds = []
  }
  // mainOwnerId → string 适配 select
  if (editForm.mainOwnerId != null) {
    editForm.mainOwnerId = String(editForm.mainOwnerId)
  }
  // predecessorIds: string → array 适配多选（前置依赖）
  if (typeof editForm.predecessorIds === 'string' && editForm.predecessorIds) {
    editForm.predecessorIds = editForm.predecessorIds.split(',').map((s: string) => s.trim()).filter(Boolean)
  } else if (!Array.isArray(editForm.predecessorIds)) {
    editForm.predecessorIds = []
  }
  isEditMode.value = true
}

const cancelEdit = () => {
  isEditMode.value = false
}

const saveEdit = async () => {
  if (!task.value) return
  const hasStart = !!editForm.planStartDate
  const hasEnd = !!editForm.planEndDate
  if (hasStart !== hasEnd) {
    message.warning('计划开始和计划结束必须同时填写或同时留空')
    return
  }
  if (hasStart && editForm.planEndDate < editForm.planStartDate) {
    message.warning('计划结束日期不能早于计划开始日期')
    return
  }
  savingEdit.value = true
  try {
    const submitData: any = { ...editForm }
    // helperIds: array → string 适配后端
    if (Array.isArray(submitData.helperIds)) {
      submitData.helperIds = submitData.helperIds.length > 0
        ? submitData.helperIds.join(',')
        : null
    }
    // predecessorIds: array → string 适配后端（前置依赖 FS）
    if (Array.isArray(submitData.predecessorIds)) {
      submitData.predecessorIds = submitData.predecessorIds.length > 0
        ? submitData.predecessorIds.join(',')
        : null
    }
    await updateTask(submitData)
    message.success('任务已更新')
    isEditMode.value = false
    // 重新获取任务数据
    const fresh = await getTask(String(task.value.taskId))
    if (fresh) task.value = fresh
    emit('refresh')
  } catch (e) {
    console.error('更新任务失败', e)
    message.error('更新失败')
  } finally {
    savingEdit.value = false
  }
}

// ==================== 模拟钉钉确认 ====================
const simulateDingtalkConfirm = async () => {
  if (!task.value) return
  message.confirm(
    `模拟钉钉确认：将任务 "${task.value.taskName}" 状态改为"进行中"？`
  ).then(async () => {
    try {
      await simulateDingtalkConfirmApi(task.value.taskId)
      message.success('模拟钉钉确认成功')
      const fresh = await getTask(String(task.value.taskId))
      if (fresh) task.value = fresh
      emit('refresh')
    } catch (e) {
      console.error('模拟钉钉确认失败', e)
      message.error('模拟钉钉确认失败')
    }
  }).catch(() => {})
}

// ==================== 确认接收任务 ====================
const accepting = ref(false)
const handleAccept = async () => {
  if (!task.value) return
  message.confirm(
    '确认接收该任务？接收后将开始处理。'
  ).then(async () => {
    try {
      accepting.value = true
      await acceptTaskApi(task.value.taskId)
      message.success('已接收任务，开始处理')
      const fresh = await getTask(String(task.value.taskId))
      if (fresh) task.value = fresh
      emit('refresh')
    } catch (e) {
      console.error('接收任务失败', e)
      message.error('接收任务失败')
    } finally {
      accepting.value = false
    }
  }).catch(() => {})
}

// 供外部（钉钉深链 &action=accept）自动触发接收确认
const triggerAccept = () => {
  if (canAccept.value) {
    handleAccept()
  }
}

const handleEdit = () => {
  if (task.value) {
    emit('edit', task.value)
    drawerVisible.value = false
  }
}

const handleReportProgress = () => {
  progressForm.progress = task.value?.progress || 0
  showProgressDialog.value = true
}

const submitProgress = async () => {
  if (!task.value) return
  // 进度=100 时不自动改状态，提示用户走提交完成流程
  if (progressForm.progress >= 100) {
    message.warning('进度达到100%，请点击"提交完成"按钮进入审核流程')
    return
  }
  try {
    const updateData: any = {
      taskId: task.value.taskId,
      progress: progressForm.progress
    }
    // 自动状态流转: not_started → in_progress
    if (progressForm.progress > 0 && task.value.completeStatus === 'not_started') {
      updateData.completeStatus = 'in_progress'
    }
    await updateTask(updateData)
    message.success('进度填报成功')
    showProgressDialog.value = false
    // 重新获取任务数据，确保状态同步
    try {
      const refreshed = await getTask(String(task.value.taskId))
      if (refreshed) task.value = refreshed
    } catch { /* ignore */ }
    emit('refresh')
  } catch (e) {
    console.error('进度填报失败', e)
    message.error('进度填报失败')
  }
}

const handleCreateChange = () => {
  if (task.value) {
    emit('create-change', task.value)
    drawerVisible.value = false
  }
}

const handlePause = () => {
  message.confirm('确认暂停此任务？').then(async () => {
    if (!task.value) return
    await updateTask({ taskId: task.value.taskId, completeStatus: 'paused' })
    message.success('任务已暂停')
    task.value.completeStatus = 'paused'
    emit('refresh')
  }).catch(() => {})
}

const handleResume = () => {
  message.confirm('确认恢复此任务？').then(async () => {
    if (!task.value) return
    await updateTask({ taskId: task.value.taskId, completeStatus: 'in_progress' })
    message.success('任务已恢复')
    task.value.completeStatus = 'in_progress'
    emit('refresh')
  }).catch(() => {})
}

// 提交完成 — 走待审核流程，需校验输出物
const showSubmitDialog = ref(false)
const submitForm = reactive({ actualCompleteDate: '', completionNote: '' })
const hasDeliverable = ref(false)

const handleSubmitComplete = async () => {
  if (!task.value) return
  // 校验输出物
  try {
    const docs = await getDocumentList()
    const taskDocs = ((docs as any[]) || []).filter(d => String(d.taskId) === String(task.value!.taskId))
    hasDeliverable.value = taskDocs.length > 0
  } catch { hasDeliverable.value = false }
  submitForm.actualCompleteDate = ''
  submitForm.completionNote = ''
  showSubmitDialog.value = true
}

const confirmSubmitComplete = async () => {
  if (!task.value) return
  if (!submitForm.actualCompleteDate) {
    message.warning('请选择实际完成日期')
    return
  }
  // 输出物不强制：仅当任务标记为需要输出物时才校验
  if (task.value?.isOutputRequired && !hasDeliverable.value) {
    message.warning('此任务需要输出物，请先上传')
    return
  }
  try {
    await submitTaskCompletion(task.value.taskId, submitForm.actualCompleteDate, submitForm.completionNote)
    message.success('已提交完成，等待项目经理审核')
    showSubmitDialog.value = false
    // P0-05: 重新获取最新任务数据，避免使用旧对象
    try {
      const fresh = await getTask(String(task.value.taskId))
      if (fresh) task.value = fresh
    } catch { /* ignore */ }
    emit('refresh')
  } catch (e) {
    console.error('提交完成失败', e)
    message.error('提交失败')
  }
}

const handleUpload = () => {
  fileInputRef.value?.click()
}

const handleViewOutput = (item: any) => {
  if (item?.storagePath) {
    window.open(item.storagePath, '_blank')
  } else if (item?.fileName) {
    message.info('文档: ' + item.fileName)
  } else {
    message.info('暂无可查看的内容')
  }
}

const fileInputRef = ref<HTMLInputElement | null>(null)

const handleFileSelect = async (event: Event) => {
  const target = event.target as HTMLInputElement
  if (!target.files || !target.files.length) return
  const file = target.files[0]
  if (file.size > 50 * 1024 * 1024) {
    message.error('文件不能超过 50MB')
    return
  }
  message.info('正在上传...')
  const formData = new FormData()
  formData.append('file', file)
  try {
    const token = getAccessToken()
    const res = await fetch('/admin-api/infra/file/upload', {
      method: 'POST',
      headers: { 'Authorization': 'Bearer ' + token, 'tenant-id': String(getTenantId() || '') },
      body: formData
    })
    if (!res.ok) {
      message.error(`上传失败: HTTP ${res.status}`)
      return
    }
    const text = await res.text()
    let fileUrl = ''
    const fileName = file.name
    // 尝试 JSON 解析
    try {
      const data = JSON.parse(text)
      if (data.code === 0) {
        fileUrl = data.data
      } else {
        message.error('上传失败: ' + (data.msg || '未知错误'))
        return
      }
    } catch {
      // 不是 JSON，可能是纯文本 URL
      if (text && text.startsWith('http')) {
        fileUrl = text
      } else {
        message.error('上传失败: 服务端返回格式异常')
        console.error('Upload response:', text)
        return
      }
    }
    // 文件存储成功后立即建立 PMS 文档记录，关闭抽屉不会丢失输出物。
    const sameNameDocs = outputList.value.filter(item => item.fileName === fileName)
    const nextVersion = String(Math.max(0, ...sameNameDocs.map(item => Number(item.versionNo) || 0)) + 1)
    await createDocument({
      projectId: String(task.value?.projectId || ''),
      taskId: String(task.value?.taskId),
      fileName,
      fileType: fileName.split('.').pop()?.toLowerCase() || 'unknown',
      category: 'deliverable',
      storagePath: fileUrl,
      fileSize: file.size,
      versionNo: nextVersion,
      uploadTime: new Date().toISOString()
    } as any)
    await loadOutputList()
    message.success('文件上传成功')
    // 通知外层刷新任务树：列表「是否需要」列的 deliverableDocCount 是打开页面时的聚合快照，
    // 上传输出物后必须重载，否则列状态（未交/已交）不会变化
    emit('refresh')
  } catch (e) {
    message.error('文件上传失败: ' + (e instanceof Error ? e.message : '网络错误'))
    console.error('Upload error:', e)
  }
  target.value = ''
}

// #3 派发审核：审核 Tab 内提交（通过/驳回），走新的 review 接口
const handleSubmitReview = async () => {
  if (!reviewForm.result) {
    message.warning('请选择审核结果')
    return
  }
  if (!task.value) return
  try {
    if (reviewForm.result === 'rejected' && !reviewForm.opinion.trim()) {
      message.warning('驳回必须填写审核意见')
      return
    }
    if (reviewForm.result === 'approved') {
      await approveReview(task.value.taskId, reviewForm.opinion || undefined)
      message.success('审核已通过')
    } else {
      await rejectReview(task.value.taskId, reviewForm.opinion)
      message.success('已驳回')
    }
    reviewForm.result = ''
    reviewForm.opinion = ''
    // 重新拉取最新任务数据并刷新子任务列表
    try {
      const fresh = await getTask(String(task.value.taskId))
      if (fresh) task.value = fresh
    } catch { /* ignore */ }
    await loadSubTasks()
    emit('refresh')
  } catch (e) {
    console.error('审核提交失败', e)
    message.error('审核提交失败')
  }
}

// #3 派发审核：头部快捷按钮 —— 提交审核
const handleSubmitReviewBtn = async () => {
  if (!task.value) return
  try {
    await submitReview(task.value.taskId)
    message.success('已提交审核，等待审核人处理')
    const fresh = await getTask(String(task.value.taskId))
    if (fresh) task.value = fresh
    emit('refresh')
  } catch (e: any) {
    message.error(e?.message || '提交失败')
  }
}

// #3 派发审核：头部快捷按钮 —— 审核通过
const handleApproveReviewBtn = async () => {
  if (!task.value) return
  try {
    await approveReview(task.value.taskId)
    message.success('审核已通过')
    const fresh = await getTask(String(task.value.taskId))
    if (fresh) task.value = fresh
    await loadSubTasks()
    emit('refresh')
  } catch (e: any) {
    message.error(e?.message || '审核失败')
  }
}

// #3 派发审核：头部快捷按钮 —— 审核驳回（原因必填）
const handleRejectReviewBtn = async () => {
  if (!task.value) return
  try {
    const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回审核', {
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputValidator: (v: string) => (v && v.trim()) ? true : '驳回原因必填'
    })
    await rejectReview(task.value.taskId, value.trim())
    message.success('已驳回')
    const fresh = await getTask(String(task.value.taskId))
    if (fresh) task.value = fresh
    await loadSubTasks()
    emit('refresh')
  } catch (e: any) {
    if (e === 'cancel' || e?.action === 'cancel') return
    message.error(e?.message || '驳回失败')
  }
}

// ==================== 删除任务 ====================
// 权限校验：checkPermi(['pms:task:delete'])；业务规则：PM可删全部，非PM只能删自己负责的
const handleDeleteTask = async () => {
  if (!task.value) return
  try {
    await ElMessageBox.confirm(
      `确定删除任务「${task.value.taskName}」吗？此操作不可恢复！`,
      '删除任务',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
    await deleteTask(String(task.value.taskId))
    message.success('任务已删除')
    emit('refresh')
    drawerVisible.value = false
  } catch (e: any) {
    if (e === 'cancel' || e?.action === 'cancel') return
    message.error(e?.message || '删除任务失败')
  }
}

// ==================== 修改责任人 ====================
const loadProjectMembers = async () => {
  if (!task.value?.projectId) return
  try {
    const res: any = await getProjectMemberList()
    const list = ((res as any)?.data || (res as any[]) || []) as any[]
    projectMembers.value = list.filter(m =>
      String(m.projectId) === String(task.value?.projectId) && m.status === 'active'
    )
  } catch (e) {
    console.error('加载项目成员失败', e)
    projectMembers.value = []
  }
}

const openEditOwnerDialog = () => {
  newOwnerId.value = task.value?.mainOwnerId ? String(task.value.mainOwnerId) : ''
  showEditOwnerDialog.value = true
}

const changeOwner = async () => {
  if (!newOwnerId.value) {
    message.warning('请选择新责任人')
    return
  }
  if (!task.value) return
  if (String(newOwnerId.value) === String(task.value.mainOwnerId || '')) {
    message.warning('新责任人与当前责任人相同')
    return
  }
  changingOwner.value = true
  try {
    await updateTask({
      ...task.value,
      mainOwnerId: newOwnerId.value
    })
    message.success('责任人修改成功')
    showEditOwnerDialog.value = false
    // 重新获取任务数据，确保状态同步
    try {
      const fresh = await getTask(String(task.value.taskId))
      if (fresh) task.value = fresh
    } catch { /* ignore */ }
    emit('refresh')
  } catch (e) {
    console.error('修改责任人失败', e)
    message.error('修改失败')
  } finally {
    changingOwner.value = false
  }
}

defineExpose({ open, triggerAccept })

// 限制任务开始日期必须在项目周期内
const disabledTaskStartDate = (date: Date) => {
  if (!props.project?.planStartDate) return false
  const projStart = new Date(props.project.planStartDate + ' 00:00:00').getTime()
  if (date.getTime() < projStart) return true
  if (props.project?.planEndDate && date.getTime() > new Date(props.project.planEndDate + ' 23:59:59').getTime()) return true
  return false
}

const disabledTaskEndDate = (date: Date) => {
  if (!editForm.planStartDate) return false
  if (date.getTime() < new Date(editForm.planStartDate + ' 00:00:00').getTime()) return true
  if (props.project?.planEndDate && date.getTime() > new Date(props.project.planEndDate + ' 23:59:59').getTime()) return true
  return false
}
</script>

<style scoped>
.task-drawer {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.drawer-header {
  padding: 16px 20px;
  border-bottom: 1px solid #E5E6EB;
  background: #FFF;
}
.header-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}
.task-name {
  font-size: 18px;
  font-weight: 600;
  color: #1D2129;
  margin: 0 0 8px 0;
}
.header-meta {
  display: flex;
  align-items: center;
  gap: 12px;
}
.progress-text {
  font-size: 13px;
  color: #4E5969;
}
.drawer-body {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
}
.drawer-footer {
  padding: 12px 20px;
  border-top: 1px solid #E5E6EB;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  background: #FFF;
}
.review-form {
  padding: 16px 0;
}
</style>
