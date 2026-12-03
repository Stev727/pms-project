package cn.iocoder.yudao.module.pms.dal.dataobject.demandtrack;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 需求任务跟踪 DO（E10 IT需求提报推送数据）
 */
@TableName("pms_demand_track")
@Data
@EqualsAndHashCode(callSuper = true)
public class PmsDemandTrackDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * OA 流程编号（唯一，upsert 键）
     */
    private String flowNo;

    /**
     * 需求标题
     */
    private String title;

    /**
     * 申请人姓名
     */
    private String applicant;

    /**
     * 申请日期
     */
    private LocalDate applyDate;

    /**
     * 执行人工号（E10 推送）
     */
    private String executorJobNo;

    /**
     * 执行人姓名（E10 推送）
     */
    private String executorName;

    /**
     * 匹配到的 PMS 用户ID（钉钉工号/姓名映射，未匹配为 NULL）
     */
    private Long executorUserId;

    /**
     * 期望完成日期
     */
    private LocalDate expectDate;

    /**
     * 执行说明/方案摘要
     */
    private String remark;

    /**
     * 状态：received（已接收未开始）/ started（已开始执行）/ completed（已完成）
     */
    private String status;

    /**
     * 接收时间
     */
    private LocalDateTime receiveTime;

    /**
     * 负责人确认时间（主负责人在 OA 上确认的时间）
     */
    private LocalDateTime confirmTime;

    /**
     * 开始执行时间
     */
    private LocalDateTime startTime;

    /**
     * 完成时间
     */
    private LocalDateTime completeTime;

    // ==================== 迭代17.3 需求转项目（新增） ====================

    /**
     * 转化后的项目ID（pms_project.project_id）。
     * 非空 = 已立项：需求及子任务整体退出周报看板需求跟踪区块，由项目机制承接；
     * OA 需求跟踪页保留全量台账（已立项徽标 + 跳转项目详情）。
     */
    private Long projectId;
}
