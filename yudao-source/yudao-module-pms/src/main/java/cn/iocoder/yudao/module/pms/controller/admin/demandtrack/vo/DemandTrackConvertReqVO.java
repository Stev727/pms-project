package cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import javax.validation.constraints.NotNull;
import java.time.LocalDate;

@Schema(description = "管理后台 - OA 需求转项目请求 VO（迭代17.3）")
@Data
public class DemandTrackConvertReqVO {

    @Schema(description = "主需求ID（pms_demand_track.id）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "需求ID不能为空")
    private Long id;

    @Schema(description = "项目名称（为空则取需求标题）")
    private String projectName;

    @Schema(description = "项目类型（pms_project_type 字典，为空则默认 erp=运维改造）")
    private String projectType;

    @Schema(description = "计划开始日期（为空则取子任务最早预计开始）")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate planStartDate;

    @Schema(description = "计划结束日期（为空则取子任务最晚预计结束/期望完成）")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate planEndDate;

    @Schema(description = "项目描述（为空则取需求执行说明）")
    private String description;
}
