package cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - OA 需求跟踪分页条目 VO（主需求 + 子任务明细）")
@Data
public class DemandTrackPageItemVO {

    @Schema(description = "主需求ID")
    private Long id;

    @Schema(description = "OA 流程编号")
    private String flowNo;

    @Schema(description = "需求标题")
    private String title;

    @Schema(description = "申请人姓名")
    private String applicant;

    @Schema(description = "申请日期")
    private LocalDate applyDate;

    @Schema(description = "负责人（主需求执行人姓名）")
    private String executorName;

    @Schema(description = "负责人匹配的 PMS 用户ID（null=未匹配）")
    private Long executorUserId;

    @Schema(description = "状态: received/started/completed")
    private String status;

    @Schema(description = "接收时间")
    private LocalDateTime receiveTime;

    @Schema(description = "负责人确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "开始执行时间")
    private LocalDateTime startTime;

    @Schema(description = "完成时间")
    private LocalDateTime completeTime;

    @Schema(description = "期望完成日期")
    private LocalDate expectDate;

    @Schema(description = "执行说明/方案摘要")
    private String remark;

    @Schema(description = "呆滞天数（未开始=接收至今；进行中=距最近动静）")
    private Long stayDays;

    @Schema(description = "执行时长天数")
    private Long execDays;

    @Schema(description = "是否呆滞超阈值（3 天）")
    private Boolean stale;

    @Schema(description = "子任务总数")
    private Integer subtaskTotal;

    @Schema(description = "已完成子任务数")
    private Integer subtaskCompleted;

    @Schema(description = "子任务明细")
    private List<DemandTrackTaskVO> subtasks;

    @Schema(description = "分配耗时（接收→首个子任务拆分），如 '2天3小时'/'6小时'/'45分钟'；无子任务为 null")
    private String allocDuration;

    @Schema(description = "总耗时（接收→完成；未完成=接收至今，带'·进行中'后缀）")
    private String totalDuration;

    @Schema(description = "已立项的项目ID（字符串防 19 位 Long 丢精度；非空=已转化为项目，前端显示徽标并可跳转项目详情）")
    private String projectId;
}
