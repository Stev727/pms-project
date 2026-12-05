package cn.iocoder.yudao.module.pms.service.demandtrack.impl;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackConvertReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPushReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackStatsVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackTaskVO;
import cn.iocoder.yudao.module.pms.dal.dataobject.demandtrack.PmsDemandTrackDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.demandtrack.PmsDemandTrackTaskDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.dingtalk.PmsDingTalkUserDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.project.PmsProjectDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.projectmember.PmsProjectMemberDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.task.PmsTaskDO;
import cn.iocoder.yudao.module.pms.dal.mysql.demandtrack.DemandTrackMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.demandtrack.DemandTrackTaskMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.dingtalk.PmsDingTalkUserMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.projectmember.ProjectMemberMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.task.TaskMapper;
import cn.iocoder.yudao.module.pms.service.demandtrack.DemandTrackService;
import cn.iocoder.yudao.module.pms.service.project.ProjectService;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 需求任务跟踪 Service 实现（迭代17 / 17.1 / 17.3）
 */
@Slf4j
@Service
public class DemandTrackServiceImpl implements DemandTrackService {

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 呆滞阈值（天），超过即标红 */
    private static final long STALE_DAYS = 3L;

    @Resource
    private DemandTrackMapper demandTrackMapper;
    @Resource
    private DemandTrackTaskMapper demandTrackTaskMapper;
    @Resource
    private PmsDingTalkUserMapper dingTalkUserMapper;
    @Resource
    private TaskMapper taskMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ProjectService projectService;
    @Resource
    private ProjectMemberMapper projectMemberMapper;

    @Override
    public boolean handlePush(DemandTrackPushReqVO req) {
        // E10 推送无登录/租户上下文：固定租户 1 执行（与 PmsDingTalkNotifyJob 同模式）
        return TenantUtils.execute(1L, () -> doHandlePush(req));
    }

    private boolean doHandlePush(DemandTrackPushReqVO req) {
        String event = normalizeEvent(req.getEvent());
        // 带 taskNo = 子任务事件（E10 拆分任务同步）：子任务独立 upsert，不影响主需求状态
        if (StrUtil.isNotBlank(req.getTaskNo())) {
            return doHandleTaskPush(req, event);
        }
        return doHandleMainPush(req, event);
    }

    // ========== 主需求事件 ==========

    private boolean doHandleMainPush(DemandTrackPushReqVO req, String event) {
        PmsDemandTrackDO exist = demandTrackMapper.selectByFlowNo(req.getFlowNo());
        LocalDateTime eventTime = parseDateTime(req.getEventTime());
        LocalDate applyDate = parseDate(req.getApplyDate());
        LocalDate expectDate = parseDate(req.getExpectDate());

        // 执行人匹配：工号优先 → 姓名兜底 → 未匹配（executorUserId=null，页面上可见告警）
        Long executorUserId = resolveExecutorUserId(req.getExecutorJobNo(), req.getExecutorName());
        if (executorUserId == null) {
            log.warn("[DemandTrack] 执行人未能匹配到 PMS 用户: flowNo={}, jobNo={}, name={}",
                    req.getFlowNo(), req.getExecutorJobNo(), req.getExecutorName());
        }

        if (exist == null) {
            PmsDemandTrackDO record = new PmsDemandTrackDO();
            record.setFlowNo(req.getFlowNo());
            record.setTitle(StrUtil.isNotBlank(req.getTitle()) ? req.getTitle() : req.getFlowNo());
            record.setApplicant(req.getApplicant());
            record.setApplyDate(applyDate);
            record.setExecutorJobNo(req.getExecutorJobNo());
            record.setExecutorName(req.getExecutorName());
            record.setExecutorUserId(executorUserId);
            record.setExpectDate(expectDate);
            record.setRemark(req.getRemark());
            record.setStatus(event);
            fillEventTime(record, event, eventTime, applyDate);
            demandTrackMapper.insert(record);
            log.info("[DemandTrack] 新增需求跟踪: flowNo={}, event={}, executor={}",
                    req.getFlowNo(), event, executorUserId);
            return true;
        }

        // 乱序容错：只接受更高等级的事件（completed > started > confirmed > received）
        if (eventRank(event) <= eventRank(exist.getStatus())) {
            log.info("[DemandTrack] 忽略低等级/重复事件: flowNo={}, push={}, current={}",
                    req.getFlowNo(), event, exist.getStatus());
            // 状态/时间受等级保护不回退；但内容字段以本次推送为准刷新（E10 表单修改后重推 → PMS 同步最新内容）
            refreshMainContent(exist, req, applyDate, expectDate);
            // 确认时间补记：confirmed 携带的 eventTime=确认动作时间，即使状态已推进到 started/completed，
            // 确认时间仍应记录（首次写入锁定，不覆盖已有值；状态不回退）
            if ("confirmed".equals(event) && exist.getConfirmTime() == null && eventTime != null) {
                PmsDemandTrackDO patch = new PmsDemandTrackDO();
                patch.setId(exist.getId());
                patch.setConfirmTime(eventTime);
                demandTrackMapper.updateById(patch);
                log.info("[DemandTrack] 主需求确认时间补记: flowNo={}, confirmTime={}", req.getFlowNo(), eventTime);
            }
            return true;
        }
        PmsDemandTrackDO update = new PmsDemandTrackDO();
        update.setId(exist.getId());
        update.setStatus(event);
        // 内容字段：非空即覆盖（流程编号已存在 → 更新里面的内容）
        if (StrUtil.isNotBlank(req.getTitle())) {
            update.setTitle(req.getTitle());
        }
        if (StrUtil.isNotBlank(req.getApplicant())) {
            update.setApplicant(req.getApplicant());
        }
        update.setExecutorJobNo(req.getExecutorJobNo());
        update.setExecutorName(req.getExecutorName());
        update.setExecutorUserId(executorUserId);
        if (StrUtil.isNotBlank(req.getRemark())) {
            update.setRemark(req.getRemark());
        }
        if (expectDate != null) {
            update.setExpectDate(expectDate);
        }
        // 补事件时间：received 补接收、confirmed 置确认、started 置开始（并兜底接收）、completed 补完成
        LocalDateTime receive = exist.getReceiveTime() != null ? exist.getReceiveTime()
                : (applyDate != null ? applyDate.atStartOfDay() : null);
        LocalDateTime confirm = "confirmed".equals(event)
                ? (eventTime != null ? eventTime : exist.getConfirmTime())
                : exist.getConfirmTime();
        LocalDateTime start = "started".equals(event)
                ? (eventTime != null ? eventTime : exist.getStartTime())
                : exist.getStartTime();
        LocalDateTime complete = "completed".equals(event) ? eventTime : exist.getCompleteTime();
        update.setReceiveTime(receive);
        update.setConfirmTime(confirm);
        update.setStartTime(start);
        update.setCompleteTime(complete);
        demandTrackMapper.updateById(update);
        log.info("[DemandTrack] 更新需求跟踪: flowNo={}, event={}, executor={}",
                req.getFlowNo(), event, executorUserId);

        // 主任务关闭 → 级联关闭该需求下所有未完成子任务（E10 联动规则）
        if ("completed".equals(event)) {
            int closed = cascadeCompleteSubtasks(exist.getId(), complete);
            if (closed > 0) {
                log.info("[DemandTrack] 主需求关闭，级联关闭子任务: flowNo={}, count={}", req.getFlowNo(), closed);
            }
        }
        return true;
    }

    /**
     * 事件幂等忽略时仍刷新主需求内容字段（非空即覆盖）：
     * E10 表单修改后重推（同 event 或低等级）→ PMS 侧标题/申请人/执行人/日期同步最新值。
     * 状态与时间字段受等级保护，不会被低等级/重复事件回退。
     */
    private void refreshMainContent(PmsDemandTrackDO exist, DemandTrackPushReqVO req,
                                   LocalDate applyDate, LocalDate expectDate) {
        PmsDemandTrackDO patch = new PmsDemandTrackDO();
        patch.setId(exist.getId());
        boolean changed = false;
        if (StrUtil.isNotBlank(req.getTitle())) {
            patch.setTitle(req.getTitle());
            changed = true;
        }
        if (StrUtil.isNotBlank(req.getApplicant())) {
            patch.setApplicant(req.getApplicant());
            changed = true;
        }
        if (StrUtil.isNotBlank(req.getExecutorJobNo()) || StrUtil.isNotBlank(req.getExecutorName())) {
            patch.setExecutorJobNo(req.getExecutorJobNo());
            patch.setExecutorName(req.getExecutorName());
            patch.setExecutorUserId(resolveExecutorUserId(req.getExecutorJobNo(), req.getExecutorName()));
            changed = true;
        }
        if (applyDate != null) {
            patch.setApplyDate(applyDate);
            changed = true;
        }
        if (expectDate != null) {
            patch.setExpectDate(expectDate);
            changed = true;
        }
        if (StrUtil.isNotBlank(req.getRemark())) {
            patch.setRemark(req.getRemark());
            changed = true;
        }
        if (changed) {
            demandTrackMapper.updateById(patch);
            log.info("[DemandTrack] 事件幂等忽略，但已刷新内容字段: flowNo={}", req.getFlowNo());
        }
    }

    /** 主需求关闭时级联：未完成子任务全部置 completed（完成时间取主需求完成时间）；对应同步任务一并置完成 */
    private int cascadeCompleteSubtasks(Long trackId, LocalDateTime completeTime) {
        List<PmsDemandTrackTaskDO> subs = demandTrackTaskMapper.selectListByTrackIdNotCompleted(trackId);
        for (PmsDemandTrackTaskDO s : subs) {
            PmsDemandTrackTaskDO up = new PmsDemandTrackTaskDO();
            up.setId(s.getId());
            up.setStatus("completed");
            up.setCompleteTime(completeTime != null ? completeTime : LocalDateTime.now());
            demandTrackTaskMapper.updateById(up);
            // 迭代17.2：同步任务一并置完成
            syncOaTaskComplete(s, completeTime);
        }
        return subs.size();
    }

    // ========== 子任务事件（E10 拆分任务同步） ==========

    private boolean doHandleTaskPush(DemandTrackPushReqVO req, String event) {
        PmsDemandTrackDO main = demandTrackMapper.selectByFlowNo(req.getFlowNo());
        if (main == null) {
            // 子任务先于主需求到达（乱序容错）：落主需求壳记录，保证两层数据完整
            main = new PmsDemandTrackDO();
            main.setFlowNo(req.getFlowNo());
            main.setTitle(StrUtil.isNotBlank(req.getTitle()) ? req.getTitle() : req.getFlowNo());
            main.setApplicant(req.getApplicant());
            main.setApplyDate(parseDate(req.getApplyDate()));
            main.setExecutorJobNo(req.getExecutorJobNo());
            main.setExecutorName(req.getExecutorName());
            main.setExecutorUserId(resolveExecutorUserId(req.getExecutorJobNo(), req.getExecutorName()));
            main.setExpectDate(parseDate(req.getExpectDate()));
            main.setStatus("received");
            fillEventTime(main, "received", parseDateTime(req.getEventTime()), parseDate(req.getApplyDate()));
            demandTrackMapper.insert(main);
            log.warn("[DemandTrack] 子任务先于主需求到达，已落主需求壳记录: flowNo={}", req.getFlowNo());
        }

        LocalDateTime eventTime = parseDateTime(req.getEventTime());
        LocalDate expectDate = parseDate(req.getExpectDate());
        Long executorUserId = resolveExecutorUserId(req.getExecutorJobNo(), req.getExecutorName());
        if (executorUserId == null) {
            log.warn("[DemandTrack] 子任务执行人未能匹配到 PMS 用户: flowNo={}, taskNo={}, jobNo={}, name={}",
                    req.getFlowNo(), req.getTaskNo(), req.getExecutorJobNo(), req.getExecutorName());
        }

        PmsDemandTrackTaskDO exist = demandTrackTaskMapper.selectByTrackIdAndTaskNo(main.getId(), req.getTaskNo());
        if (exist == null) {
            PmsDemandTrackTaskDO t = new PmsDemandTrackTaskDO();
            t.setTrackId(main.getId());
            t.setFlowNo(req.getFlowNo());
            t.setTaskNo(req.getTaskNo());
            t.setTaskName(StrUtil.isNotBlank(req.getTaskName()) ? req.getTaskName() : req.getTaskNo());
            t.setRowNo(req.getRowNo());
            t.setExecutorJobNo(req.getExecutorJobNo());
            t.setExecutorName(req.getExecutorName());
            t.setExecutorUserId(executorUserId);
            t.setExpectDate(expectDate);
            t.setPlanStartDate(parsePlanDate(req.getPlanStartDate()));
            t.setPlanEndDate(parsePlanDate(req.getPlanEndDate()));
            t.setRemark(req.getRemark());
            t.setStatus(event);
            fillTaskEventTime(t, event, eventTime);
            demandTrackTaskMapper.insert(t);
            log.info("[DemandTrack] 新增子任务跟踪: flowNo={}, taskNo={}, event={}, executor={}",
                    req.getFlowNo(), req.getTaskNo(), event, executorUserId);
            // 迭代17.2：同步创建任务管理「日常任务」（执行人在任务管理统一点开始执行）
            syncOaDailyTask(main, t);
            return true;
        }

        // 乱序容错：子任务独立按等级只进不退；内容字段（任务名/执行人/日期/说明）以最新推送刷新
        if (eventRank(event) <= eventRank(exist.getStatus())) {
            log.info("[DemandTrack] 忽略子任务低等级/重复事件: flowNo={}, taskNo={}, push={}, current={}",
                    req.getFlowNo(), req.getTaskNo(), event, exist.getStatus());
            PmsDemandTrackTaskDO patch = new PmsDemandTrackTaskDO();
            patch.setId(exist.getId());
            boolean changed = false;
            if (StrUtil.isNotBlank(req.getTaskName())) {
                patch.setTaskName(req.getTaskName());
                changed = true;
            }
            if (StrUtil.isNotBlank(req.getRowNo())) {
                patch.setRowNo(req.getRowNo());
                changed = true;
            }
            if (StrUtil.isNotBlank(req.getExecutorJobNo()) || StrUtil.isNotBlank(req.getExecutorName())) {
                patch.setExecutorJobNo(req.getExecutorJobNo());
                patch.setExecutorName(req.getExecutorName());
                patch.setExecutorUserId(executorUserId);
                changed = true;
            }
            if (expectDate != null) {
                patch.setExpectDate(expectDate);
                changed = true;
            }
            if (parsePlanDate(req.getPlanStartDate()) != null) {
                patch.setPlanStartDate(parsePlanDate(req.getPlanStartDate()));
                changed = true;
            }
            if (parsePlanDate(req.getPlanEndDate()) != null) {
                patch.setPlanEndDate(parsePlanDate(req.getPlanEndDate()));
                changed = true;
            }
            if (StrUtil.isNotBlank(req.getRemark())) {
                patch.setRemark(req.getRemark());
                changed = true;
            }
            // 确认时间补记：子任务已 started/completed 后才推 confirmed（确认动作晚于开始执行），
            // 确认时间仍应记录——首次写入锁定，不覆盖已有值；状态不回退
            if ("confirmed".equals(event) && exist.getConfirmTime() == null && eventTime != null) {
                patch.setConfirmTime(eventTime);
                changed = true;
                log.info("[DemandTrack] 子任务确认时间补记: flowNo={}, taskNo={}, confirmTime={}",
                        req.getFlowNo(), req.getTaskNo(), eventTime);
            }
            if (changed) {
                demandTrackTaskMapper.updateById(patch);
                log.info("[DemandTrack] 子任务事件幂等忽略，但已刷新内容字段: flowNo={}, taskNo={}",
                        req.getFlowNo(), req.getTaskNo());
                // 迭代17.2：内容变动（执行人/预计起止/名称）同步更新对应日常任务
                PmsDemandTrackTaskDO latest = demandTrackTaskMapper.selectByTrackIdAndTaskNo(main.getId(), req.getTaskNo());
                if (latest != null) {
                    syncOaDailyTask(main, latest);
                }
            }
            return true;
        }
        PmsDemandTrackTaskDO up = new PmsDemandTrackTaskDO();
        up.setId(exist.getId());
        up.setStatus(event);
        if (StrUtil.isNotBlank(req.getTaskName())) {
            up.setTaskName(req.getTaskName());
        }
        if (StrUtil.isNotBlank(req.getRowNo())) {
            up.setRowNo(req.getRowNo());
        }
        up.setExecutorJobNo(req.getExecutorJobNo());
        up.setExecutorName(req.getExecutorName());
        up.setExecutorUserId(executorUserId);
        if (expectDate != null) {
            up.setExpectDate(expectDate);
        }
        if (parsePlanDate(req.getPlanStartDate()) != null) {
            up.setPlanStartDate(parsePlanDate(req.getPlanStartDate()));
        }
        if (parsePlanDate(req.getPlanEndDate()) != null) {
            up.setPlanEndDate(parsePlanDate(req.getPlanEndDate()));
        }
        if (StrUtil.isNotBlank(req.getRemark())) {
            up.setRemark(req.getRemark());
        }
        LocalDateTime receive = exist.getReceiveTime() != null ? exist.getReceiveTime() : eventTime;
        LocalDateTime confirm = "confirmed".equals(event)
                ? (eventTime != null ? eventTime : exist.getConfirmTime())
                : exist.getConfirmTime();
        LocalDateTime start = "started".equals(event)
                ? (eventTime != null ? eventTime : exist.getStartTime())
                : exist.getStartTime();
        LocalDateTime complete = "completed".equals(event) ? eventTime : exist.getCompleteTime();
        up.setReceiveTime(receive);
        up.setConfirmTime(confirm);
        up.setStartTime(start);
        up.setCompleteTime(complete);
        demandTrackTaskMapper.updateById(up);
        log.info("[DemandTrack] 更新子任务跟踪: flowNo={}, taskNo={}, event={}, executor={}",
                req.getFlowNo(), req.getTaskNo(), event, executorUserId);
        // 迭代17.2：内容/执行人变动同步更新对应日常任务
        PmsDemandTrackTaskDO latest = demandTrackTaskMapper.selectByTrackIdAndTaskNo(main.getId(), req.getTaskNo());
        if (latest != null) {
            syncOaDailyTask(main, latest);
        }
        return true;
    }

    // ========== OA 子任务 → 任务管理日常任务同步（迭代17.2） ==========

    /** OA 来源标识 */
    private static final String OA_TASK_ORIGIN = "oa";

    /**
     * 子任务同步为任务管理「日常任务」（无项目归属）：
     * 不存在且执行人匹配 → 创建（初始待接收 pending_accept，执行人在任务管理点开始执行后回写 OA started）；
     * 已存在 → 跟随最新值更新（任务名/执行人/计划起止）。
     * 同步失败仅告警，不影响需求跟踪主流程。
     */
    private void syncOaDailyTask(PmsDemandTrackDO main, PmsDemandTrackTaskDO t) {
        try {
            PmsTaskDO task = taskMapper.selectOne(new LambdaQueryWrapperX<PmsTaskDO>()
                    .eq(PmsTaskDO::getOriginType, OA_TASK_ORIGIN)
                    .eq(PmsTaskDO::getOriginTaskId, t.getId()));
            if (task == null) {
                if (t.getExecutorUserId() == null) {
                    log.warn("[TaskSync] 子任务执行人未匹配到 PMS 用户，暂不创建同步任务: flowNo={}, taskNo={}",
                            t.getFlowNo(), t.getTaskNo());
                    return;
                }
                PmsTaskDO nt = new PmsTaskDO();
                nt.setTaskName(buildOaTaskName(main, t));
                nt.setDescription("OA 需求同步（E10）：" + main.getTitle() + " ｜ 流程编号 " + main.getFlowNo()
                        + " ｜ 行项目号 " + StrUtil.nullToEmpty(t.getRowNo()));
                nt.setMainOwnerId(t.getExecutorUserId());
                nt.setPlanStartDate(t.getPlanStartDate());
                nt.setPlanEndDate(t.getPlanEndDate() != null ? t.getPlanEndDate() : t.getExpectDate());
                nt.setOriginType(OA_TASK_ORIGIN);
                nt.setOriginTaskId(t.getId());
                nt.setReviewStatus("none");
                nt.setProgress(0);
                // 初始「待接收」：执行人在任务管理统一点开始执行（in_progress）后回写 OA started
                nt.setCompleteStatus("pending_accept");
                // 迭代17.3：主需求已立项 → 同步任务直接挂项目（转化前创建的任务已由 convertToProject 迁移）
                if (main.getProjectId() != null) {
                    nt.setProjectId(main.getProjectId());
                }
                taskMapper.insert(nt);
                log.info("[TaskSync] OA 子任务已同步创建日常任务: flowNo={}, taskNo={}, taskId={}, executor={}",
                        t.getFlowNo(), t.getTaskNo(), nt.getTaskId(), t.getExecutorUserId());
                return;
            }
            // 已存在：跟随最新推送值更新（覆盖式，与行项目匹配口径一致）
            PmsTaskDO patch = new PmsTaskDO();
            patch.setTaskId(task.getTaskId());
            patch.setTaskName(buildOaTaskName(main, t));
            if (t.getExecutorUserId() != null) {
                patch.setMainOwnerId(t.getExecutorUserId());
            }
            patch.setPlanStartDate(t.getPlanStartDate());
            patch.setPlanEndDate(t.getPlanEndDate() != null ? t.getPlanEndDate() : t.getExpectDate());
            taskMapper.updateById(patch);
            log.info("[TaskSync] OA 子任务同步任务已更新: flowNo={}, taskNo={}, taskId={}",
                    t.getFlowNo(), t.getTaskNo(), task.getTaskId());
        } catch (Exception e) {
            log.warn("[TaskSync] OA 子任务同步任务管理失败（不影响需求跟踪主流程）: flowNo={}, taskNo={}",
                    t.getFlowNo(), t.getTaskNo(), e);
        }
    }

    /** 同步任务名：主需求标题 · 子任务名（任务管理里可辨识归属） */
    private String buildOaTaskName(PmsDemandTrackDO main, PmsDemandTrackTaskDO t) {
        String sub = StrUtil.isNotBlank(t.getTaskName()) ? t.getTaskName() : t.getTaskNo();
        String mainTitle = main != null && StrUtil.isNotBlank(main.getTitle()) ? main.getTitle() : main.getFlowNo();
        return mainTitle + " · " + sub;
    }

    /** OA 同步任务查询（按子任务ID） */
    private PmsTaskDO selectOaTaskByOrigin(Long trackTaskId) {
        return taskMapper.selectOne(new LambdaQueryWrapperX<PmsTaskDO>()
                .eq(PmsTaskDO::getOriginType, OA_TASK_ORIGIN)
                .eq(PmsTaskDO::getOriginTaskId, trackTaskId));
    }

    /** 主需求级联关闭子任务时：对应同步任务一并置完成（避免僵尸任务永不关闭） */
    private void syncOaTaskComplete(PmsDemandTrackTaskDO s, LocalDateTime completeTime) {
        try {
            PmsTaskDO task = selectOaTaskByOrigin(s.getId());
            if (task == null) {
                return;
            }
            if ("completed".equals(task.getCompleteStatus())) {
                return;
            }
            PmsTaskDO up = new PmsTaskDO();
            up.setTaskId(task.getTaskId());
            up.setCompleteStatus("completed");
            up.setActualCompleteDate(completeTime != null ? completeTime.toLocalDate() : LocalDate.now());
            up.setProgress(100);
            taskMapper.updateById(up);
            log.info("[TaskSync] 主需求关闭，同步任务置完成: taskId={}, taskNo={}", task.getTaskId(), s.getTaskNo());
        } catch (Exception e) {
            log.warn("[TaskSync] 同步任务置完成失败（忽略）: trackTaskId={}", s.getId(), e);
        }
    }

    // ========== 周报看板「需求任务跟踪」区块 ==========

    @Override
    public List<DemandTrackItemVO> getTrackList(Long userId, LocalDate date) {
        Long owner = (userId != null) ? userId : SecurityFrameworkUtils.getLoginUserId();
        if (owner == null) {
            return new ArrayList<>();
        }
        LocalDate today = LocalDate.now();
        // 周报基准日（迭代17.3+）：超期判定基准（支持切换基准日回看）；周报口径=未完成的一直挂、已完成不显示
        LocalDate baseDate = (date != null) ? date : today;
        List<DemandTrackItemVO> result = new ArrayList<>();

        // 1. E10 主需求（执行人=目标用户）
        //    周报口径：未完成的一直挂（超期带 overdue 标志归历史延期）；已完成不显示；已立项 converted 行无条件保留
        //    主负责人视角：行内附带该需求下全部子任务明细（前端行展开展示，像 OA 需求跟踪页面）
        List<PmsDemandTrackDO> mains = demandTrackMapper.selectListByExecutorUserId(owner);
        Map<Long, List<PmsDemandTrackTaskDO>> mainSubMap = new HashMap<>();
        if (!mains.isEmpty()) {
            List<Long> mainIds = mains.stream().map(PmsDemandTrackDO::getId).collect(Collectors.toList());
            for (PmsDemandTrackTaskDO t : demandTrackTaskMapper.selectListByTrackIds(mainIds)) {
                mainSubMap.computeIfAbsent(t.getTrackId(), k -> new ArrayList<>()).add(t);
            }
        }
        for (PmsDemandTrackDO d : mains) {
            boolean converted = d.getProjectId() != null;
            DemandTrackItemVO vo = new DemandTrackItemVO();
            vo.setSource("oa");
            vo.setBizId(d.getFlowNo());
            vo.setTitle(d.getTitle());
            vo.setApplicant(d.getApplicant());
            vo.setExecutorName(d.getExecutorName());
            vo.setReceiveTime(d.getReceiveTime());
            vo.setConfirmTime(d.getConfirmTime());
            vo.setStartTime(d.getStartTime());
            vo.setCompleteTime(d.getCompleteTime());
            vo.setExpectDate(d.getExpectDate());
            vo.setRemark(d.getRemark());
            vo.setStatus(d.getStatus());
            if (converted) {
                // 迭代17.3 方案A：已立项行保留显示——置灰+徽标+不计统计，子任务不展开（承接在项目任务卡）
                vo.setConverted(true);
                vo.setProjectId(String.valueOf(d.getProjectId()));
                vo.setSubtasks(new ArrayList<>());
                result.add(vo);
                continue;
            }
            fillStayDays(vo, today, d.getUpdateTime() != null ? d.getUpdateTime() : LocalDateTime.now());
            // 周报口径判定：deadline = 子任务最晚预计结束（无子任务回退期望完成）
            LocalDate mainDeadline = mainSubMap.getOrDefault(d.getId(), new ArrayList<>()).stream()
                    .map(PmsDemandTrackTaskDO::getPlanEndDate)
                    .filter(Objects::nonNull)
                    .max(Comparator.naturalOrder())
                    .orElse(d.getExpectDate());
            if (!applyWeeklyScope(vo, converted, baseDate, mainDeadline)) {
                continue;
            }
            // 该主需求下全部子任务（行展开明细）
            List<DemandTrackTaskVO> subVOs = new ArrayList<>();
            for (PmsDemandTrackTaskDO t : mainSubMap.getOrDefault(d.getId(), new ArrayList<>())) {
                subVOs.add(buildTaskVO(t, today));
            }
            vo.setSubtasks(subVOs);
            result.add(vo);
        }

        // 1.5 E10 子任务（子任务执行人=目标用户 且 主需求负责人不是本人）：
        //     主负责人已在主需求行展开中看到全部子任务，不重复出独立行；
        //     其他子任务负责人只显示自己负责的子任务行（标题下带主需求归属，不显示主需求行）
        List<PmsDemandTrackTaskDO> subTasks = demandTrackTaskMapper.selectListByExecutorUserId(owner);
        if (!subTasks.isEmpty()) {
            Map<Long, PmsDemandTrackDO> parentMap = new HashMap<>();
            for (PmsDemandTrackDO p : demandTrackMapper.selectBatchIds(
                    subTasks.stream().map(PmsDemandTrackTaskDO::getTrackId).collect(Collectors.toSet()))) {
                parentMap.put(p.getId(), p);
            }
            for (PmsDemandTrackTaskDO st : subTasks) {
                PmsDemandTrackDO parent = parentMap.get(st.getTrackId());
                // 迭代17.3 去重：父需求已立项 → 子任务随主需求整体退出周报需求跟踪区块
                if (parent != null && parent.getProjectId() != null) {
                    continue;
                }
                if (parent != null && owner.equals(parent.getExecutorUserId())) {
                    // 本人即该主需求负责人：子任务在主需求行展开中体现，跳过独立行
                    continue;
                }
                DemandTrackItemVO vo = new DemandTrackItemVO();
                vo.setSource("oa");
                vo.setBizId(st.getFlowNo() + "#" + st.getTaskNo());
                vo.setTaskNo(st.getTaskNo());
                vo.setTitle(st.getTaskName() != null ? st.getTaskName() : st.getTaskNo());
                vo.setParentTitle(parent != null ? parent.getTitle() : null);
                vo.setExecutorName(st.getExecutorName());
                vo.setReceiveTime(st.getReceiveTime());
                vo.setConfirmTime(st.getConfirmTime());
                vo.setStartTime(st.getStartTime());
                vo.setCompleteTime(st.getCompleteTime());
                vo.setExpectDate(st.getExpectDate());
                vo.setRemark(st.getRemark());
                vo.setStatus(st.getStatus());
                fillStayDays(vo, today, st.getUpdateTime() != null ? st.getUpdateTime() : LocalDateTime.now());
                // 周报口径：deadline = 子任务自身预计结束（回退期望完成）
                LocalDate subDeadline = st.getPlanEndDate() != null ? st.getPlanEndDate() : st.getExpectDate();
                if (!applyWeeklyScope(vo, false, baseDate, subDeadline)) {
                    continue;
                }
                result.add(vo);
            }
        }

        // 2. PMS 日常任务（无项目；本人负责或协助）
        //    迭代17.2：排除 OA 同步生成的任务——该类子任务已在上方以 OA 视角展示（需求跟踪区块），不重复出日常任务行
        List<PmsTaskDO> dailyTasks = taskMapper.selectList(new LambdaQueryWrapperX<PmsTaskDO>()
                .isNull(PmsTaskDO::getProjectId)
                .and(w -> w.isNull(PmsTaskDO::getOriginType).or().ne(PmsTaskDO::getOriginType, OA_TASK_ORIGIN))
                .apply("(main_owner_id = " + owner + " OR (helper_ids IS NOT NULL AND FIND_IN_SET(" + owner + ", helper_ids)))"));
        if (!dailyTasks.isEmpty()) {
            // 开始执行时间：任务日志中首次进入 in_progress 的 status_change 时间
            Map<Long, LocalDateTime> startMap = queryDailyTaskStartTimes(
                    dailyTasks.stream().map(PmsTaskDO::getTaskId).collect(Collectors.toList()));
            for (PmsTaskDO t : dailyTasks) {
                DemandTrackItemVO vo = new DemandTrackItemVO();
                vo.setSource("daily");
                vo.setBizId(String.valueOf(t.getTaskId()));
                vo.setTitle(t.getTaskName());
                vo.setExecutorName(resolveName(t.getMainOwnerId()));
                vo.setReceiveTime(t.getCreateTime());
                vo.setStartTime(startMap.get(t.getTaskId()));
                String st = t.getCompleteStatus();
                if ("completed".equals(st) || "completion_pending_review".equals(st)) {
                    vo.setStatus("completed");
                    vo.setCompleteTime(t.getUpdateTime());
                } else if (vo.getStartTime() != null || "in_progress".equals(st) || "pending_accept".equals(st)) {
                    vo.setStatus("started");
                } else {
                    vo.setStatus("received");
                }
                vo.setExpectDate(t.getPlanEndDate());
                fillStayDays(vo, today, t.getUpdateTime() != null ? t.getUpdateTime() : LocalDateTime.now());
                // 2026-12-05：已暂停任务不进周报看板（需求任务跟踪区块同步排除）
                if ("paused".equals(t.getCompleteStatus())) {
                    continue;
                }
                // 周报口径与需求统一：未完成挂/超期归历史延期（前端仅渲染 OA 来源小节）；本周完成归「上周应完成」；其余不显示
                if (!applyWeeklyScope(vo, false, baseDate, t.getPlanEndDate())) {
                    continue;
                }
                result.add(vo);
            }
        }

        // 排序：跟踪中在前（呆滞降序），已完成在后，已立项行最后（置灰归档视角）
        result.sort((a, b) -> {
            boolean va = Boolean.TRUE.equals(a.getConverted());
            boolean vb = Boolean.TRUE.equals(b.getConverted());
            if (va != vb) {
                return va ? 1 : -1;
            }
            boolean oa = Boolean.TRUE.equals(a.getOverdue());
            boolean ob = Boolean.TRUE.equals(b.getOverdue());
            if (oa != ob) {
                return oa ? 1 : -1;
            }
            boolean ca = "completed".equals(a.getStatus());
            boolean cb = "completed".equals(b.getStatus());
            if (ca != cb) {
                return ca ? 1 : -1;
            }
            long sa = a.getStayDays() != null ? a.getStayDays() : 0L;
            long sb = b.getStayDays() != null ? b.getStayDays() : 0L;
            return Long.compare(sb, sa);
        });
        return result;
    }

    /**
     * 周报口径统一判定（迭代17.3+，2026-12-04 定稿）：
     * ① 未完成 → 一直挂（超期带 overdue 标志归历史延期板块，未超期归需求任务跟踪板块）；
     * ② 已完成 → 需求任务跟踪不显示；完成时间落在基准周（基线范围）内 → completedInWeek=true 返回（前端归「上周应完成」完成统计）；
     * ③ 已完成且完成时间不在基准周内 → 不返回；converted（已立项置灰行）无条件保留。
     * 逾期起算：deadline（子任务最晚预计结束/期望完成）与接收日期孰晚——E10 存量补推的需求
     * （接收时间晚于期望完成日期）从接收日起算，不误判「刚接收就逾期」。
     *
     * @return 是否保留该行
     */
    private boolean applyWeeklyScope(DemandTrackItemVO vo, boolean converted, LocalDate baseDate, LocalDate deadline) {
        if (converted) {
            return true;
        }
        boolean unfinished = !"completed".equals(vo.getStatus());
        if (unfinished) {
            LocalDate effective = deadline;
            if (deadline != null && vo.getReceiveTime() != null
                    && vo.getReceiveTime().toLocalDate().isAfter(deadline)) {
                effective = vo.getReceiveTime().toLocalDate();
            }
            if (effective != null && baseDate.isAfter(effective)) {
                vo.setOverdue(true);
                vo.setOverdueDays(java.time.temporal.ChronoUnit.DAYS.between(effective, baseDate));
            }
            return true;
        }
        // 已完成：基线（基准周）内完成 → 进「上周应完成」完成统计；否则不返回
        if (vo.getCompleteTime() != null) {
            LocalDate cd = vo.getCompleteTime().toLocalDate();
            LocalDate weekStart = baseDate.with(java.time.DayOfWeek.MONDAY);
            LocalDate weekEnd = weekStart.plusDays(6);
            if (!cd.isBefore(weekStart) && !cd.isAfter(weekEnd)) {
                vo.setCompletedInWeek(true);
                return true;
            }
        }
        return false;
    }

    // ========== OA 需求跟踪页面（全量视角） ==========

    @Override
    public PageResult<DemandTrackPageItemVO> getDemandTrackPage(DemandTrackPageReqVO req) {
        PageResult<PmsDemandTrackDO> page = demandTrackMapper.selectPage(req);
        List<DemandTrackPageItemVO> list = new ArrayList<>();
        if (page.getList() == null || page.getList().isEmpty()) {
            return new PageResult<>(list, page.getTotal());
        }
        LocalDate today = LocalDate.now();

        // 批量装载子任务明细
        List<Long> trackIds = page.getList().stream().map(PmsDemandTrackDO::getId).collect(Collectors.toList());
        Map<Long, List<PmsDemandTrackTaskDO>> subMap = new HashMap<>();
        for (PmsDemandTrackTaskDO t : demandTrackTaskMapper.selectListByTrackIds(trackIds)) {
            subMap.computeIfAbsent(t.getTrackId(), k -> new ArrayList<>()).add(t);
        }

        for (PmsDemandTrackDO d : page.getList()) {
            DemandTrackPageItemVO vo = new DemandTrackPageItemVO();
            vo.setId(d.getId());
            vo.setFlowNo(d.getFlowNo());
            vo.setTitle(d.getTitle());
            vo.setApplicant(d.getApplicant());
            vo.setApplyDate(d.getApplyDate());
            vo.setExecutorName(d.getExecutorName());
            vo.setExecutorUserId(d.getExecutorUserId());
            vo.setStatus(d.getStatus());
            vo.setReceiveTime(d.getReceiveTime());
            vo.setConfirmTime(d.getConfirmTime());
            vo.setStartTime(d.getStartTime());
            vo.setCompleteTime(d.getCompleteTime());
            vo.setExpectDate(d.getExpectDate());
            vo.setRemark(d.getRemark());
            vo.setProjectId(d.getProjectId() != null ? String.valueOf(d.getProjectId()) : null);
            fillStayDaysFor(vo, today, d.getUpdateTime() != null ? d.getUpdateTime() : LocalDateTime.now());

            List<PmsDemandTrackTaskDO> subs = subMap.getOrDefault(d.getId(), new ArrayList<>());
            int completed = 0;
            List<DemandTrackTaskVO> subVOs = new ArrayList<>();
            for (PmsDemandTrackTaskDO t : subs) {
                if ("completed".equals(t.getStatus())) {
                    completed++;
                }
                subVOs.add(buildTaskVO(t, today));
            }
            vo.setSubtaskTotal(subs.size());
            vo.setSubtaskCompleted(completed);
            vo.setSubtasks(subVOs);

            // 耗时口径（2026-12-05 调整）：已立项行不再计算（项目机制承接，显示 —）；
            // 仅天维度（不足一天按 1 天），不再精确到时分
            if (d.getProjectId() == null) {
                // 分配耗时：主需求接收 → 首个子任务接收（receive_time 为 E10 推送的业务时间，
                // 与主需求 receive_time 同时区口径；不依赖 DB CURRENT_TIMESTAMP 自动列）
                LocalDateTime firstSub = subs.stream()
                        .map(PmsDemandTrackTaskDO::getReceiveTime)
                        .filter(Objects::nonNull)
                        .min(Comparator.naturalOrder())
                        .orElse(null);
                if (firstSub == null) {
                    firstSub = subs.stream()
                            .map(PmsDemandTrackTaskDO::getCreateTime)
                            .filter(Objects::nonNull)
                            .min(Comparator.naturalOrder())
                            .orElse(null);
                }
                if (d.getReceiveTime() != null && firstSub != null && firstSub.isAfter(d.getReceiveTime())) {
                    vo.setAllocDuration(formatDuration(Duration.between(d.getReceiveTime(), firstSub)));
                }
                // 总耗时：接收 → 完成（未完成 = 接收至今）
                if (d.getReceiveTime() != null) {
                    LocalDateTime end = d.getCompleteTime() != null ? d.getCompleteTime() : LocalDateTime.now();
                    if (end.isAfter(d.getReceiveTime())) {
                        String dur = formatDuration(Duration.between(d.getReceiveTime(), end));
                        vo.setTotalDuration(d.getCompleteTime() != null ? dur : dur + " · 进行中");
                    }
                }
            }
            list.add(vo);
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public DemandTrackStatsVO getDemandTrackStats() {
        DemandTrackStatsVO vo = new DemandTrackStatsVO();
        vo.setTotal(demandTrackMapper.selectCount(null));
        vo.setCompleted(demandTrackMapper.selectCount(
                new LambdaQueryWrapperX<PmsDemandTrackDO>().eq(PmsDemandTrackDO::getStatus, "completed")));
        vo.setTracking(demandTrackMapper.selectCount(
                new LambdaQueryWrapperX<PmsDemandTrackDO>().ne(PmsDemandTrackDO::getStatus, "completed")));
        vo.setStale(demandTrackMapper.selectCount(
                new LambdaQueryWrapperX<PmsDemandTrackDO>()
                        .apply("(status != 'completed' AND ((status = 'received' AND IFNULL(receive_time, create_time) <= NOW() - INTERVAL 3 DAY)"
                                + " OR (status IN ('confirmed','started') AND update_time <= NOW() - INTERVAL 3 DAY)))")));
        return vo;
    }

    // ========== 需求转项目（迭代17.3） ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long convertToProject(DemandTrackConvertReqVO req) {
        PmsDemandTrackDO track = demandTrackMapper.selectById(req.getId());
        if (track == null) {
            throw new ServiceException(400, "需求不存在");
        }
        if (track.getProjectId() != null) {
            throw new ServiceException(400, "该需求已立项（项目ID：" + track.getProjectId() + "），无需重复转化");
        }
        List<PmsDemandTrackTaskDO> subs = demandTrackTaskMapper.selectListByTrackIds(
                new ArrayList<>(List.of(track.getId())));
        if (subs.isEmpty()) {
            throw new ServiceException(400, "该需求尚未拆分子任务，不满足转化条件（需已传子任务）");
        }

        // 1. 建项目：主负责人=项目经理；编号自动生成；权限矩阵由 createProject 内部初始化
        LocalDate planStart = req.getPlanStartDate() != null ? req.getPlanStartDate()
                : subs.stream().map(PmsDemandTrackTaskDO::getPlanStartDate)
                        .filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
        LocalDate planEnd = req.getPlanEndDate() != null ? req.getPlanEndDate()
                : subs.stream().map(PmsDemandTrackTaskDO::getPlanEndDate)
                        .filter(Objects::nonNull).max(Comparator.naturalOrder())
                        .orElse(track.getExpectDate());
        PmsProjectDO project = new PmsProjectDO();
        project.setProjectName(StrUtil.isNotBlank(req.getProjectName()) ? req.getProjectName() : track.getTitle());
        project.setProjectType(StrUtil.isNotBlank(req.getProjectType()) ? req.getProjectType() : "erp");
        project.setStatus("active");
        project.setPlanStartDate(planStart);
        project.setPlanEndDate(planEnd);
        project.setProjectManagerId(track.getExecutorUserId());
        project.setCreateMethod("oa");
        project.setDescription(StrUtil.isNotBlank(req.getDescription()) ? req.getDescription() : track.getRemark());
        project.setProgress(0);
        project.setArchived(false);
        Long projectId = projectService.createProject(project);

        // 2. 成员：项目经理（主负责人，roleCode=pm）+ 子任务执行人（roleCode=main_owner，去重）
        Set<Long> memberIds = new LinkedHashSet<>();
        LocalDateTime now = LocalDateTime.now();
        if (track.getExecutorUserId() != null) {
            projectMemberMapper.insert(buildMember(projectId, track.getExecutorUserId(), "pm", now));
            memberIds.add(track.getExecutorUserId());
        }
        for (PmsDemandTrackTaskDO sub : subs) {
            Long uid = sub.getExecutorUserId();
            if (uid == null || !memberIds.add(uid)) {
                continue;
            }
            projectMemberMapper.insert(buildMember(projectId, uid, "main_owner", now));
        }

        // 3. 迁移任务：OA 同步任务批量挂 projectId（origin 绑定保留，E10 后续事件照常联动）
        for (PmsDemandTrackTaskDO sub : subs) {
            PmsTaskDO task = selectOaTaskByOrigin(sub.getId());
            if (task == null) {
                continue;
            }
            PmsTaskDO patch = new PmsTaskDO();
            patch.setTaskId(task.getTaskId());
            patch.setProjectId(projectId);
            taskMapper.updateById(patch);
        }

        // 4. 回写需求 project_id（去重开关：非空=已立项，周报看板整体退出需求跟踪区块）
        PmsDemandTrackDO upd = new PmsDemandTrackDO();
        upd.setId(track.getId());
        upd.setProjectId(projectId);
        demandTrackMapper.updateById(upd);

        log.info("[ConvertProject] OA 需求已转项目: flowNo={}, trackId={}, projectId={}, 迁移任务数={}",
                track.getFlowNo(), track.getId(), projectId, subs.size());
        return projectId;
    }

    /** 项目成员装配（需求转项目） */
    private PmsProjectMemberDO buildMember(Long projectId, Long userId, String roleCode, LocalDateTime now) {
        PmsProjectMemberDO m = new PmsProjectMemberDO();
        m.setProjectId(projectId);
        m.setUserId(userId);
        m.setRoleCode(roleCode);
        m.setIsExternal(false);
        m.setJoinTime(now);
        m.setStatus("active");
        return m;
    }

    // ========== 私有工具 ==========

    /** 时长格式化（2026-12-05 调整）：天维度（不足一天按 1 天），不再精确到时分 */
    private String formatDuration(Duration d) {
        if (d == null) {
            return null;
        }
        long days = d.toDays();
        if (days < 1) {
            return "1 天";
        }
        return days + " 天";
    }

    /** 子任务 DO → VO（周报看板主需求行展开 / OA 需求跟踪页面共用装配） */
    private DemandTrackTaskVO buildTaskVO(PmsDemandTrackTaskDO t, LocalDate today) {
        DemandTrackTaskVO tv = new DemandTrackTaskVO();
        tv.setId(t.getId());
        tv.setTaskNo(t.getTaskNo());
        tv.setRowNo(t.getRowNo());
        tv.setTaskName(t.getTaskName());
        tv.setExecutorName(t.getExecutorName());
        tv.setExecutorUserId(t.getExecutorUserId());
        tv.setReceiveTime(t.getReceiveTime());
        tv.setConfirmTime(t.getConfirmTime());
        tv.setPlanStartDate(t.getPlanStartDate());
        tv.setPlanEndDate(t.getPlanEndDate());
        tv.setStartTime(t.getStartTime());
        tv.setCompleteTime(t.getCompleteTime());
        tv.setStatus(t.getStatus());
        tv.setExpectDate(t.getExpectDate());
        tv.setRemark(t.getRemark());
        fillStayDaysFor(tv, today, t.getUpdateTime() != null ? t.getUpdateTime() : LocalDateTime.now());
        return tv;
    }

    /** yyyy-MM-dd HH:mm:ss → LocalDateTime（失败返回 null，容错不抛） */
    private LocalDateTime parseDateTime(String s) {
        if (StrUtil.isBlank(s)) {
            return null;
        }
        try {
            return LocalDateTime.parse(s.trim(), DATE_TIME_FMT);
        } catch (Exception e) {
            log.warn("[DemandTrack] 事件时间格式无法解析: {}", s);
            return null;
        }
    }

    /** yyyy-MM-dd → LocalDate（失败返回 null） */
    private LocalDate parseDate(String s) {
        if (StrUtil.isBlank(s)) {
            return null;
        }
        try {
            return LocalDate.parse(s.trim(), DATE_FMT);
        } catch (Exception e) {
            log.warn("[DemandTrack] 日期格式无法解析: {}", s);
            return null;
        }
    }

    /** 预计开始/结束时间：兼容 yyyy-MM-dd 与 yyyy-MM-dd HH:mm:ss 两种格式 → LocalDate */
    private LocalDate parsePlanDate(String s) {
        if (StrUtil.isBlank(s)) {
            return null;
        }
        LocalDate d = parseDate(s);
        if (d != null) {
            return d;
        }
        LocalDateTime dt = parseDateTime(s);
        return dt != null ? dt.toLocalDate() : null;
    }

    /** 日常任务开始时间：pms_task_log 首次进入 in_progress 的时间 */
    private Map<Long, LocalDateTime> queryDailyTaskStartTimes(List<Long> taskIds) {
        Map<Long, LocalDateTime> result = new HashMap<>();
        if (taskIds == null || taskIds.isEmpty()) {
            return result;
        }
        String in = taskIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        try {
            jdbcTemplate.query(
                    "SELECT task_id, MIN(operation_time) AS st FROM pms_task_log " +
                            "WHERE operation_type = 'status_change' AND after_value LIKE '%in_progress%' " +
                            "AND task_id IN (" + in + ") GROUP BY task_id",
                    rs -> {
                        result.put(rs.getLong("task_id"), rs.getTimestamp("st") != null
                                ? rs.getTimestamp("st").toLocalDateTime() : null);
                    });
        } catch (Exception e) {
            log.warn("[DemandTrack] 查询任务开始时间失败（忽略，开始时间显示为空）", e);
        }
        return result;
    }

    private void fillStayDays(DemandTrackItemVO vo, LocalDate today, LocalDateTime lastActiveTime) {
        LocalDateTime now = LocalDateTime.now();
        if ("received".equals(vo.getStatus())) {
            vo.setStayDays(vo.getReceiveTime() != null
                    ? Duration.between(vo.getReceiveTime(), now).toDays() : 0L);
        } else if ("confirmed".equals(vo.getStatus())) {
            vo.setStayDays(lastActiveTime != null ? Duration.between(lastActiveTime, now).toDays() : 0L);
        } else if ("started".equals(vo.getStatus())) {
            vo.setStayDays(lastActiveTime != null ? Duration.between(lastActiveTime, now).toDays() : 0L);
            vo.setExecDays(vo.getStartTime() != null
                    ? Duration.between(vo.getStartTime(), now).toDays() : null);
        } else {
            vo.setStayDays(0L);
            vo.setExecDays(vo.getStartTime() != null
                    ? Duration.between(vo.getStartTime(),
                            vo.getCompleteTime() != null ? vo.getCompleteTime() : now).toDays() : null);
        }
        vo.setStale(!"completed".equals(vo.getStatus())
                && vo.getStayDays() != null && vo.getStayDays() >= STALE_DAYS);
    }

    /** 页面条目（主需求/子任务通用呆滞口径，字段同名） */
    private void fillStayDaysFor(DemandTrackPageItemVO vo, LocalDate today, LocalDateTime lastActiveTime) {
        LocalDateTime now = LocalDateTime.now();
        if ("received".equals(vo.getStatus())) {
            vo.setStayDays(vo.getReceiveTime() != null
                    ? Duration.between(vo.getReceiveTime(), now).toDays() : 0L);
        } else if ("confirmed".equals(vo.getStatus())) {
            vo.setStayDays(lastActiveTime != null ? Duration.between(lastActiveTime, now).toDays() : 0L);
        } else if ("started".equals(vo.getStatus())) {
            vo.setStayDays(lastActiveTime != null ? Duration.between(lastActiveTime, now).toDays() : 0L);
            vo.setExecDays(vo.getStartTime() != null
                    ? Duration.between(vo.getStartTime(), now).toDays() : null);
        } else {
            vo.setStayDays(0L);
            vo.setExecDays(vo.getStartTime() != null
                    ? Duration.between(vo.getStartTime(),
                            vo.getCompleteTime() != null ? vo.getCompleteTime() : now).toDays() : null);
        }
        vo.setStale(!"completed".equals(vo.getStatus())
                && vo.getStayDays() != null && vo.getStayDays() >= STALE_DAYS);
    }

    private void fillStayDaysFor(DemandTrackTaskVO vo, LocalDate today, LocalDateTime lastActiveTime) {
        LocalDateTime now = LocalDateTime.now();
        if ("received".equals(vo.getStatus())) {
            vo.setStayDays(vo.getReceiveTime() != null
                    ? Duration.between(vo.getReceiveTime(), now).toDays() : 0L);
        } else if ("confirmed".equals(vo.getStatus())) {
            vo.setStayDays(lastActiveTime != null ? Duration.between(lastActiveTime, now).toDays() : 0L);
        } else if ("started".equals(vo.getStatus())) {
            vo.setStayDays(lastActiveTime != null ? Duration.between(lastActiveTime, now).toDays() : 0L);
            vo.setExecDays(vo.getStartTime() != null
                    ? Duration.between(vo.getStartTime(), now).toDays() : null);
        } else {
            vo.setStayDays(0L);
            vo.setExecDays(vo.getStartTime() != null
                    ? Duration.between(vo.getStartTime(),
                            vo.getCompleteTime() != null ? vo.getCompleteTime() : now).toDays() : null);
        }
        vo.setStale(!"completed".equals(vo.getStatus())
                && vo.getStayDays() != null && vo.getStayDays() >= STALE_DAYS);
    }

    /** 工号匹配 → 姓名兜底 */
    private Long resolveExecutorUserId(String jobNo, String name) {
        try {
            if (StrUtil.isNotBlank(jobNo)) {
                PmsDingTalkUserDO byJobNo = dingTalkUserMapper.selectOne(
                        new LambdaQueryWrapperX<PmsDingTalkUserDO>()
                                .eq(PmsDingTalkUserDO::getJobNumber, jobNo)
                                .isNotNull(PmsDingTalkUserDO::getUserId));
                if (byJobNo != null) {
                    return byJobNo.getUserId();
                }
            }
            if (StrUtil.isNotBlank(name)) {
                List<PmsDingTalkUserDO> byName = dingTalkUserMapper.selectList(
                        new LambdaQueryWrapperX<PmsDingTalkUserDO>()
                                .eq(PmsDingTalkUserDO::getName, name)
                                .isNotNull(PmsDingTalkUserDO::getUserId));
                if (byName != null && !byName.isEmpty()) {
                    if (byName.size() > 1) {
                        log.warn("[DemandTrack] 姓名匹配到多个钉钉用户，取第一个: name={}, count={}", name, byName.size());
                    }
                    return byName.get(0).getUserId();
                }
            }
        } catch (Exception e) {
            log.warn("[DemandTrack] 执行人匹配异常: jobNo={}, name={}", jobNo, name, e);
        }
        return null;
    }

    private String resolveName(Long userId) {
        if (userId == null) {
            return "";
        }
        try {
            List<String> names = jdbcTemplate.queryForList(
                    "SELECT nickname FROM system_users WHERE id = ? AND deleted = 0", String.class, userId);
            return names.isEmpty() ? "" : (names.get(0) != null ? names.get(0) : "");
        } catch (Exception e) {
            return "";
        }
    }

    private String normalizeEvent(String event) {
        if (event == null) {
            return "received";
        }
        switch (event.trim().toLowerCase()) {
            case "confirmed":
            case "confirm":
            case "acknowledged":
            case "ack":
                return "confirmed";
            case "started":
            case "start":
            case "in_progress":
                return "started";
            case "completed":
            case "complete":
            case "done":
                return "completed";
            default:
                return "received";
        }
    }

    /** 状态等级：received(1) → confirmed(2) → started(3) → completed(4)，只进不退 */
    private int eventRank(String status) {
        if ("completed".equals(status)) {
            return 4;
        }
        if ("started".equals(status)) {
            return 3;
        }
        if ("confirmed".equals(status)) {
            return 2;
        }
        return 1;
    }

    private void fillEventTime(PmsDemandTrackDO record, String event, LocalDateTime eventTime, LocalDate applyDate) {
        if (eventTime == null) {
            eventTime = LocalDateTime.now();
        }
        switch (event) {
            case "received":
                record.setReceiveTime(eventTime);
                break;
            case "confirmed":
                record.setConfirmTime(eventTime);
                record.setReceiveTime(eventTime);
                break;
            case "started":
                record.setStartTime(eventTime);
                record.setReceiveTime(applyDate != null ? applyDate.atStartOfDay() : eventTime);
                break;
            default:
                record.setCompleteTime(eventTime);
                record.setReceiveTime(applyDate != null ? applyDate.atStartOfDay() : eventTime);
                break;
        }
    }

    private void fillTaskEventTime(PmsDemandTrackTaskDO t, String event, LocalDateTime eventTime) {
        if (eventTime == null) {
            eventTime = LocalDateTime.now();
        }
        switch (event) {
            case "received":
                t.setReceiveTime(eventTime);
                break;
            case "confirmed":
                t.setConfirmTime(eventTime);
                t.setReceiveTime(eventTime);
                break;
            case "started":
                t.setStartTime(eventTime);
                t.setReceiveTime(eventTime);
                break;
            default:
                t.setCompleteTime(eventTime);
                t.setReceiveTime(eventTime);
                break;
        }
    }
}
