package cn.iocoder.yudao.module.pms.dal.mysql.demandtrack;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.controller.admin.demandtrack.vo.DemandTrackPageReqVO;
import cn.iocoder.yudao.module.pms.dal.dataobject.demandtrack.PmsDemandTrackDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.demandtrack.PmsDemandTrackTaskDO;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface DemandTrackTaskMapper extends BaseMapperX<PmsDemandTrackTaskDO> {

    default PmsDemandTrackTaskDO selectByTrackIdAndTaskNo(Long trackId, String taskNo) {
        return selectOne(PmsDemandTrackTaskDO::getTrackId, trackId,
                PmsDemandTrackTaskDO::getTaskNo, taskNo);
    }

    default List<PmsDemandTrackTaskDO> selectListByTrackIds(List<Long> trackIds) {
        return selectList(new LambdaQueryWrapperX<PmsDemandTrackTaskDO>()
                .in(PmsDemandTrackTaskDO::getTrackId, trackIds)
                .orderByAsc(PmsDemandTrackTaskDO::getTaskNo));
    }

    default List<PmsDemandTrackTaskDO> selectListByExecutorUserId(Long executorUserId) {
        return selectList(PmsDemandTrackTaskDO::getExecutorUserId, executorUserId);
    }

    /** 主需求关闭时级联：未完成的子任务清单 */
    default List<PmsDemandTrackTaskDO> selectListByTrackIdNotCompleted(Long trackId) {
        return selectList(new LambdaQueryWrapperX<PmsDemandTrackTaskDO>()
                .eq(PmsDemandTrackTaskDO::getTrackId, trackId)
                .ne(PmsDemandTrackTaskDO::getStatus, "completed"));
    }

    /** OA 需求跟踪页面：执行人筛选（主需求执行人 OR 子任务执行人命中均带出） */
    default List<PmsDemandTrackTaskDO> selectListByFlowNos(List<String> flowNos) {
        return selectList(new LambdaQueryWrapperX<PmsDemandTrackTaskDO>()
                .in(PmsDemandTrackTaskDO::getFlowNo, flowNos));
    }
}
