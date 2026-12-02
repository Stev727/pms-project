package cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - OA 需求跟踪统计 VO")
@Data
public class DemandTrackStatsVO {

    @Schema(description = "累计接收")
    private Long total;

    @Schema(description = "跟踪中（未完成）")
    private Long tracking;

    @Schema(description = "呆滞超3天")
    private Long stale;

    @Schema(description = "已完成")
    private Long completed;
}
