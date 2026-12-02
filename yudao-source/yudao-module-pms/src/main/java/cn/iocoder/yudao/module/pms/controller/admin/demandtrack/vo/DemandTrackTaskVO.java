package cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - OA 需求子任务明细 VO（E10 拆分任务推送）")
@Data
public class DemandTrackTaskVO {

    @Schema(description = "子任务ID")
    private Long id;

    @Schema(description = "子任务编号（E10）")
    private String taskNo;

    @Schema(description = "OA 行项目号")
    private String rowNo;

    @Schema(description = "子任务名称")
    private String taskName;

    @Schema(description = "执行人姓名")
    private String executorName;

    @Schema(description = "匹配的 PMS 用户ID（null=未匹配）")
    private Long executorUserId;

    @Schema(description = "接收时间")
    private LocalDateTime receiveTime;

    @Schema(description = "负责人确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "预计开始时间")
    private LocalDate planStartDate;

    @Schema(description = "预计结束时间")
    private LocalDate planEndDate;

    @Schema(description = "开始执行时间")
    private LocalDateTime startTime;

    @Schema(description = "完成时间")
    private LocalDateTime completeTime;

    @Schema(description = "状态: received/started/completed")
    private String status;

    @Schema(description = "期望完成日期")
    private LocalDate expectDate;

    @Schema(description = "呆滞天数")
    private Long stayDays;

    @Schema(description = "执行时长天数")
    private Long execDays;

    @Schema(description = "是否呆滞超阈值（3 天）")
    private Boolean stale;

    @Schema(description = "执行说明")
    private String remark;
}
