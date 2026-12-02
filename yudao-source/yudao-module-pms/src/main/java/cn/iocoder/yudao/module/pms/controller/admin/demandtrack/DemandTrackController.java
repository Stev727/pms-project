package cn.iocoder.yudao.module.pms.controller.admin.demandtrack;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPushReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackStatsVO;
import cn.iocoder.yudao.module.pms.service.demandtrack.DemandTrackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.annotation.security.PermitAll;
import javax.validation.Valid;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - PMS 需求任务跟踪")
@RestController
@RequestMapping("/pms/demand-track")
@Validated
@Slf4j
public class DemandTrackController {

    @Resource
    private DemandTrackService demandTrackService;

    /**
     * E10 推送 API Key（默认值，可通过 application.yaml 的 pms.demand-track.api-key 覆盖）
     */
    @Value("${pms.demand-track.api-key:it-demand-track-2026}")
    private String apiKey;

    // ========== E10 推送接口（免登录，API Key 认证） ==========

    @PostMapping("/push")
    @PermitAll
    @Operation(summary = "E10 需求提报推送（API Key 认证，幂等 upsert）")
    public CommonResult<Boolean> push(
            @RequestHeader(value = "X-Api-Key", required = false) String apiKeyHeader,
            @Valid @RequestBody DemandTrackPushReqVO req) {
        if (apiKeyHeader == null || !apiKeyHeader.equals(apiKey)) {
            log.warn("[DemandTrack] 推送认证失败: flowNo={}", req.getFlowNo());
            return CommonResult.error(401, "API Key 无效");
        }
        return success(demandTrackService.handlePush(req));
    }

    // ========== 周报看板「需求任务跟踪」区块查询 ==========

    @GetMapping("/track-list")
    @Operation(summary = "需求任务跟踪列表（E10推送 ∪ PMS日常任务，统一呆滞口径）")
    @PreAuthorize("@ss.hasPermission('pms:task:query')")
    @Parameter(name = "userId", description = "目标用户ID；为空=本人")
    public CommonResult<List<DemandTrackItemVO>> getTrackList(
            @RequestParam(value = "userId", required = false) Long userId) {
        return success(demandTrackService.getTrackList(userId));
    }

    // ========== OA 需求跟踪独立页面（全量视角，迭代17.1） ==========

    @GetMapping("/page")
    @Operation(summary = "OA 需求跟踪分页（主需求 + 子任务明细 + 进度聚合）")
    @PreAuthorize("@ss.hasPermission('pms:demand-track:query')")
    public CommonResult<PageResult<DemandTrackPageItemVO>> getDemandTrackPage(@Valid DemandTrackPageReqVO req) {
        return success(demandTrackService.getDemandTrackPage(req));
    }

    @GetMapping("/stats")
    @Operation(summary = "OA 需求跟踪统计（累计接收/跟踪中/呆滞超3天/已完成）")
    @PreAuthorize("@ss.hasPermission('pms:demand-track:query')")
    public CommonResult<DemandTrackStatsVO> getDemandTrackStats() {
        return success(demandTrackService.getDemandTrackStats());
    }
}
