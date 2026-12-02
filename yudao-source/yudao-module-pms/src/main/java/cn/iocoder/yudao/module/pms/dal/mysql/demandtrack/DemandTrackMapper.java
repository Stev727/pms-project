package cn.iocoder.yudao.module.pms.dal.mysql.demandtrack;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageReqVO;
import cn.iocoder.yudao.module.pms.dal.dataobject.demandtrack.PmsDemandTrackDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface DemandTrackMapper extends BaseMapperX<PmsDemandTrackDO> {

    default PmsDemandTrackDO selectByFlowNo(String flowNo) {
        return selectOne(PmsDemandTrackDO::getFlowNo, flowNo);
    }

    default List<PmsDemandTrackDO> selectListByExecutorUserId(Long executorUserId) {
        return selectList(PmsDemandTrackDO::getExecutorUserId, executorUserId);
    }

    /** OA 需求跟踪页面分页查询（全量视角 + 筛选） */
    default PageResult<PmsDemandTrackDO> selectPage(DemandTrackPageReqVO req) {
        LambdaQueryWrapperX<PmsDemandTrackDO> w = new LambdaQueryWrapperX<>();
        if (StrUtil.isNotBlank(req.getKeyword())) {
            w.and(q -> q.like(PmsDemandTrackDO::getFlowNo, req.getKeyword())
                    .or().like(PmsDemandTrackDO::getTitle, req.getKeyword()));
        }
        if (StrUtil.isNotBlank(req.getApplicant())) {
            w.like(PmsDemandTrackDO::getApplicant, req.getApplicant());
        }
        if ("stale".equals(req.getStatus())) {
            // 呆滞：未完成且 3 天无动静（received=距接收；confirmed/started=距最近动静），与行内呆滞口径一致
            w.apply("(status != 'completed' AND ((status = 'received' AND IFNULL(receive_time, create_time) <= NOW() - INTERVAL 3 DAY)"
                    + " OR (status IN ('confirmed','started') AND update_time <= NOW() - INTERVAL 3 DAY)))");
        } else if (StrUtil.isNotBlank(req.getStatus())) {
            w.eq(PmsDemandTrackDO::getStatus, req.getStatus());
        }
        if (req.getExecutorUserId() != null) {
            // 执行人命中：主需求执行人 OR 任意子任务执行人
            w.apply("(executor_user_id = {0} OR id IN (SELECT track_id FROM pms_demand_track_task "
                    + "WHERE executor_user_id = {0} AND deleted = 0))", req.getExecutorUserId());
        }
        w.orderByDesc(PmsDemandTrackDO::getUpdateTime);
        return selectPage(req, w);
    }
}
