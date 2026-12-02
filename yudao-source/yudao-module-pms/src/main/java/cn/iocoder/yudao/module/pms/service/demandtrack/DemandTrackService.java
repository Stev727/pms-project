package cn.iocoder.yudao.module.pms.service.demandtrack;

import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPushReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackItemVO;

import java.util.List;

/**
 * 需求任务跟踪 Service（迭代17）
 *
 * E10 IT需求提报推送接收（幂等 upsert）+ 周报看板「需求任务跟踪」区块聚合查询。
 */
public interface DemandTrackService {

    /**
     * E10 推送接收：按 flowNo 幂等 upsert。
     * 事件等级 completed(3) > started(2) > received(1)，低等级事件晚到会被忽略（乱序容错）。
     */
    boolean handlePush(DemandTrackPushReqVO req);

    /**
     * 周报看板「需求任务跟踪」区块数据：
     * E10 推送记录（执行人=目标用户）∪ PMS 日常任务（负责/协助=目标用户），
     * 统一口径计算接收/开始/呆滞/执行时长。
     *
     * @param userId 目标用户；为空=当前登录人
     */
    List<DemandTrackItemVO> getTrackList(Long userId);
}
