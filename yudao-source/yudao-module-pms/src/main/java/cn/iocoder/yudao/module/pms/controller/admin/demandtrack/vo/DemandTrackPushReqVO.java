package cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;

@Schema(description = "管理后台 - E10 需求提报推送 Request VO")
@Data
public class DemandTrackPushReqVO {

    @Schema(description = "OA 流程编号（唯一键）", requiredMode = Schema.RequiredMode.REQUIRED, example = "IT-XQTB-202611-014")
    @NotBlank(message = "流程编号不能为空")
    private String flowNo;

    @Schema(description = "需求标题（received 事件必传；后续事件可不传）", example = "IT需求提报-刘冬霞-2026-11-17")
    private String title;

    @Schema(description = "申请人姓名", example = "刘冬霞")
    private String applicant;

    @Schema(description = "申请日期 yyyy-MM-dd", example = "2026-11-17")
    private String applyDate;

    @Schema(description = "执行人工号（优先匹配）", example = "0001234")
    private String executorJobNo;

    @Schema(description = "执行人姓名（工号匹配不到时兜底）", example = "贺位栋")
    private String executorName;

    @Schema(description = "期望完成日期 yyyy-MM-dd", example = "2026-11-28")
    private String expectDate;

    @Schema(description = "事件类型: received(已接收)/confirmed(负责人确认)/started(开始执行)/completed(已完成)", requiredMode = Schema.RequiredMode.REQUIRED, example = "received")
    @NotBlank(message = "事件类型不能为空")
    private String event;

    @Schema(description = "事件发生时间 yyyy-MM-dd HH:mm:ss", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-17 09:30:00")
    private String eventTime;

    @Schema(description = "执行说明/方案摘要")
    private String remark;

    @Schema(description = "子任务编号（带此字段=子任务事件：E10 拆分任务/子任务进度推送）", example = "TASK-001")
    private String taskNo;

    @Schema(description = "子任务名称（子任务 received 事件必传，后续事件可不传）", example = "权限方案设计")
    private String taskName;

    @Schema(description = "OA 行项目号（明细行号）", example = "1")
    private String rowNo;

    @Schema(description = "预计开始时间 yyyy-MM-dd（或 yyyy-MM-dd HH:mm:ss），拆分子任务时传；负责人确认时如有变动也传", example = "2026-12-03")
    private String planStartDate;

    @Schema(description = "预计结束时间 yyyy-MM-dd（或 yyyy-MM-dd HH:mm:ss），拆分子任务时传；负责人确认时如有变动也传", example = "2026-12-06")
    private String planEndDate;
}
