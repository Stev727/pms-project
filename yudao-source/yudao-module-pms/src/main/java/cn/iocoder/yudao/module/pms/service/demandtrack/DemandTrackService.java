package cn.iocoder.yudao.module.pms.service.demandtrack;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackConvertReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPushReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackStatsVO;

import java.util.List;

/**
 * 需求任务跟踪 Service（迭代17 / 17.1）
 *
 * E10 IT需求提报推送接收（幂等 upsert，主需求 + 子任务两层）
 * + 周报看板「需求任务跟踪」区块聚合查询
 * + OA 需求跟踪独立页面分页/统计（全量视角）。
 */
public interface DemandTrackService {

    /**
     * E10 推送接收：幂等 upsert。
     * 无 taskNo = 主需求事件（flowNo 幂等）；带 taskNo = 子任务事件（flowNo+taskNo 幂等）。
     * 事件等级 completed(3) > started(2) > received(1)，低等级事件晚到会被忽略（乱序容错）。
     * 主需求 completed 事件触发级联：该需求下未完成子任务同时置 completed。
     */
    boolean handlePush(DemandTrackPushReqVO req);

    /**
     * 周报看板「需求任务跟踪」区块数据：
     * E10 主需求（执行人=目标用户）∪ E10 子任务（子任务执行人=目标用户）∪ PMS 日常任务（负责/协助=目标用户），
     * 统一口径计算接收/开始/呆滞/执行时长。
     * 周报口径（迭代17.3+）：基准周内接收 / 周内完成 / 未完成未超期持续挂；
     * 超过子任务最晚预计结束且未完成 → overdue=true（前端归历史延期板块）；日常任务超期未完成不返回（历史延期任务卡已覆盖）。
     *
     * @param userId 目标用户；为空=当前登录人
     * @param date   基准日期；为空=今天（周口径=该日所在自然周）
     */
    List<DemandTrackItemVO> getTrackList(Long userId, java.time.LocalDate date);

    /**
     * OA 需求跟踪页面分页查询（全量视角）：
     * 主需求行 + 子任务明细（含进度聚合、呆滞口径），支持关键字/状态/执行人/申请人筛选。
     */
    PageResult<DemandTrackPageItemVO> getDemandTrackPage(DemandTrackPageReqVO req);

    /**
     * OA 需求跟踪页面统计卡：累计接收 / 跟踪中 / 呆滞超3天 / 已完成。
     */
    DemandTrackStatsVO getDemandTrackStats();

    /**
     * 需求转项目（迭代17.3）：
     * 校验（已传子任务 subtaskTotal>0 且未立项）→ 创建 pms_project（主负责人=项目经理，
     * 子任务执行人=成员）→ OA 同步任务批量挂 projectId（origin 绑定保留联动）→ 回写 project_id。
     * 转化后需求及子任务整体退出周报看板需求跟踪区块，项目机制承接；E10 后续事件照常联动项目任务。
     *
     * @return 新项目ID
     */
    Long convertToProject(DemandTrackConvertReqVO req);
}
