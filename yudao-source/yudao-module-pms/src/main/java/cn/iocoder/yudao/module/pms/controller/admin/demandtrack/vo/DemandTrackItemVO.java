package cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 需求任务跟踪条目 VO（E10 + PMS 日常任务统一口径）")
@Data
public class DemandTrackItemVO {

    @Schema(description = "来源: oa（E10需求提报）/ daily（PMS日常任务）")
    private String source;

    @Schema(description = "业务ID（OA=flowNo / 日常任务=taskId）")
    private String bizId;

    @Schema(description = "需求/任务名称")
    private String title;

    @Schema(description = "申请人/创建人")
    private String applicant;

    @Schema(description = "执行人姓名")
    private String executorName;

    @Schema(description = "接收时间（E10=接收事件时间 / 日常任务=创建时间）")
    private LocalDateTime receiveTime;

    @Schema(description = "负责人确认时间（OA 上负责人接收确认的时间）")
    private LocalDateTime confirmTime;

    @Schema(description = "开始执行时间")
    private LocalDateTime startTime;

    @Schema(description = "完成时间")
    private LocalDateTime completeTime;

    @Schema(description = "状态: received(未开始)/started(进行中)/completed(已完成)")
    private String status;

    @Schema(description = "期望完成日期")
    private LocalDate expectDate;

    @Schema(description = "呆滞天数（未开始=接收至今；进行中=距最近动静；已完成=0）")
    private Long stayDays;

    @Schema(description = "执行时长天数（开始执行至今 / 至完成）")
    private Long execDays;

    @Schema(description = "是否呆滞超阈值（3 天）")
    private Boolean stale;

    @Schema(description = "执行说明/摘要")
    private String remark;

    @Schema(description = "子任务编号（OA 子任务行非空）")
    private String taskNo;

    @Schema(description = "主需求标题（OA 子任务行非空，用于展示归属）")
    private String parentTitle;

    @Schema(description = "子任务明细（主需求行非空——主负责人视角行展开可见全部子任务）")
    private List<DemandTrackTaskVO> subtasks;

    @Schema(description = "是否已转项目（迭代17.3：行置灰+已立项徽标+不计入跟踪统计，点击徽标跳项目详情）")
    private Boolean converted;

    @Schema(description = "已转项目的项目ID（字符串防 19 位 Long 丢精度）")
    private String projectId;

    @Schema(description = "是否逾期未完成（基准日 > 子任务最晚预计结束/期望完成且未完成；周报看板归历史延期板块展示）")
    private Boolean overdue;

    @Schema(description = "逾期天数（基准日 - 最晚预计结束）")
    private Long overdueDays;

    @Schema(description = "是否基线（基准周）内完成（周报看板归「上周应完成」板块完成统计；需求任务跟踪板块不显示已完成）")
    private Boolean completedInWeek;
}
