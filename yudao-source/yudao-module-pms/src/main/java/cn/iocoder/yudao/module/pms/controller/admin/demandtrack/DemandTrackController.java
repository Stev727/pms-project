package cn.iocoder.yudao.module.pms.controller.admin.demandtrack;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackConvertReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageItemVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPushReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackStatsVO;
import cn.iocoder.yudao.module.pms.service.demandtrack.DemandTrackService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.annotation.security.PermitAll;
import javax.validation.Valid;
import java.util.ArrayList;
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

    @Resource
    private ObjectMapper objectMapper;

    /**
     * E10 推送 API Key（默认值，可通过 application.yaml 的 pms.demand-track.api-key 覆盖）
     */
    @Value("${pms.demand-track.api-key:it-demand-track-2026}")
    private String apiKey;

    // ========== E10 推送接口（免登录，API Key 认证） ==========

    /**
     * 兼容两种报文格式：
     * ① 单对象：{"flowNo":"...","event":"received",...}
     * ② E10 集成中心 HTTP 组件默认数组包装：{"data":[{...},{...}]}（逐条处理）
     */
    @PostMapping(value = "/push", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PermitAll
    @Operation(summary = "E10 需求提报推送（API Key 认证，幂等 upsert；兼容单对象与 {\"data\":[...]} 数组包装）")
    public CommonResult<Boolean> push(
            @RequestHeader(value = "X-Api-Key", required = false) String apiKeyHeader,
            @RequestBody String body) {
        if (apiKeyHeader == null || !apiKeyHeader.equals(apiKey)) {
            log.warn("[DemandTrack] 推送认证失败: body={}", StrUtil.sub(body, 0, 200));
            return CommonResult.error(401, "API Key 无效");
        }
        List<DemandTrackPushReqVO> reqs;
        try {
            JsonNode root = objectMapper.readTree(body);
            reqs = new ArrayList<>();
            if (root.has("data") && root.get("data").isArray()) {
                for (JsonNode n : root.get("data")) {
                    reqs.add(objectMapper.treeToValue(n, DemandTrackPushReqVO.class));
                }
            } else {
                reqs.add(objectMapper.treeToValue(root, DemandTrackPushReqVO.class));
            }
        } catch (Exception e) {
            log.warn("[DemandTrack] 报文解析失败: body={}, err={}", StrUtil.sub(body, 0, 200), e.getMessage());
            return CommonResult.error(400, "报文解析失败，期望 JSON 对象或 {\"data\":[对象]} 结构");
        }
        if (reqs.isEmpty()) {
            return CommonResult.error(400, "推送内容为空");
        }
        for (DemandTrackPushReqVO req : reqs) {
            if (StrUtil.isBlank(req.getFlowNo()) || StrUtil.isBlank(req.getEvent())) {
                return CommonResult.error(400, "flowNo / event 不能为空");
            }
        }
        for (DemandTrackPushReqVO req : reqs) {
            demandTrackService.handlePush(req);
        }
        return success(true);
    }

    // ========== 周报看板「需求任务跟踪」区块查询 ==========

    @GetMapping("/track-list")
    @Operation(summary = "需求任务跟踪列表（周报基准周口径：本周接收/本周完成/未完成持续挂；超期未完成带 overdue 标志）")
    @PreAuthorize("@ss.hasPermission('pms:task:query')")
    @Parameter(name = "userId", description = "目标用户ID；为空=本人")
    @Parameter(name = "date", description = "基准日期(yyyy-MM-dd)；为空=今天（周口径=该日所在自然周）")
    public CommonResult<List<DemandTrackItemVO>> getTrackList(
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "date", required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate date) {
        return success(demandTrackService.getTrackList(userId, date));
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

    // ========== 需求转项目（迭代17.3） ==========

    @PostMapping("/convert-project")
    @Operation(summary = "OA 需求转项目（已传子任务且未立项 → 建项目+迁任务+回写；E10 单向推送不回传）")
    @PreAuthorize("@ss.hasPermission('pms:project:create')")
    public CommonResult<String> convertProject(@Valid @RequestBody DemandTrackConvertReqVO req) {
        // 返回字符串避免 19 位 Long 经 JS number 丢精度
        return success(String.valueOf(demandTrackService.convertToProject(req)));
    }
}
