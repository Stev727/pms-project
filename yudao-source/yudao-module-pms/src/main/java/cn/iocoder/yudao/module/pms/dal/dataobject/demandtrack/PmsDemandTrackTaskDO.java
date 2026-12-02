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
 * 需求任务跟踪-子任务 DO（E10 拆分任务推送数据）
 *
 * 幂等键：flow_no + task_no；主需求关闭时级联置 completed。
 */
@TableName("pms_demand_track_task")
@Data
@EqualsAndHashCode(callSuper = true)
public class PmsDemandTrackTaskDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 主需求ID（pms_demand_track.id）
     */
    private Long trackId;

    /**
     * OA 流程编号
     */
    private String flowNo;

    /**
     * 子任务编号（E10 推送，upsert 键之一）
     */
    private String taskNo;

    /**
     * OA 行项目号（明细行号，展示用）
     */
    private String rowNo;

    /**
     * 子任务名称
     */
    private String taskName;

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
     * 执行说明
     */
    private String remark;

    /**
     * 状态：received / started / completed
     */
    private String status;

    /**
     * 接收时间
     */
    private LocalDateTime receiveTime;

    /**
     * 负责人确认时间（OA 上各模块负责人做接收确认的时间）
     */
    private LocalDateTime confirmTime;

    /**
     * 预计开始时间（E10 明细行计划开始）
     */
    private LocalDate planStartDate;

    /**
     * 预计结束时间（E10 明细行计划结束）
     */
    private LocalDate planEndDate;

    /**
     * 开始执行时间
     */
    private LocalDateTime startTime;

    /**
     * 完成时间
     */
    private LocalDateTime completeTime;
}
