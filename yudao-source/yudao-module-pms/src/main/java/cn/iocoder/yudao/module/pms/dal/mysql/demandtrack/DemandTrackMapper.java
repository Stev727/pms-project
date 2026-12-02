package cn.iocoder.yudao.module.pms.dal.mysql.demandtrack;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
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
}
