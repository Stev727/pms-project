package cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - OA 需求跟踪分页查询 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class DemandTrackPageReqVO extends PageParam {

    @Schema(description = "关键字（流程编号/标题模糊）", example = "IT-XQTB")
    private String keyword;

    @Schema(description = "状态: received/started/completed/stale(呆滞超3天)", example = "started")
    private String status;

    @Schema(description = "执行人（PMS 用户ID；主需求或子任务执行人命中均带出）")
    private Long executorUserId;

    @Schema(description = "申请人（模糊）", example = "刘冬霞")
    private String applicant;
}
