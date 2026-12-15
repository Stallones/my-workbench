package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 应收 Mapper
 */
@Mapper
public interface ErpFinReceivableMapper extends BaseMapperX<ErpFinReceivableDO> {

    default LambdaQueryWrapperX<ErpFinReceivableDO> buildPageQuery(ReceivablePageReqVO reqVO) {
        return new LambdaQueryWrapperX<ErpFinReceivableDO>()
                .likeIfPresent(ErpFinReceivableDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinReceivableDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinReceivableDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpFinReceivableDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(ErpFinReceivableDO::getSourceType, reqVO.getSourceType())
                .eqIfPresent(ErpFinReceivableDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpFinReceivableDO::getDueDate, reqVO.getDueDate())
                .orderByDesc(ErpFinReceivableDO::getReceivableDate)
                .orderByDesc(ErpFinReceivableDO::getId);
    }

    default PageResult<ErpFinReceivableDO> selectPage(ReceivablePageReqVO reqVO) {
        return selectPage(reqVO, buildPageQuery(reqVO));
    }

    default List<ErpFinReceivableDO> selectListByReq(ReceivablePageReqVO reqVO) {
        return selectList(buildPageQuery(reqVO));
    }

    default ErpFinReceivableDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinReceivableDO::getId, id);
    }

    /**
     * 按来源查询有效应收（不含已作废）
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     * @return 应收，可为空
     */
    default ErpFinReceivableDO selectBySource(String sourceType, Long sourceId) {
        return selectOne(new LambdaQueryWrapper<ErpFinReceivableDO>()
                .eq(ErpFinReceivableDO::getSourceType, sourceType)
                .eq(ErpFinReceivableDO::getSourceId, sourceId)
                .ne(ErpFinReceivableDO::getStatus, ReceivableStatusEnum.VOID.getStatus()));
    }

    /**
     * 查询未收应收（状态待收款/部分收款且未收 > 0），按到期日升序
     *
     * @param projectId  项目编号，可为空
     * @param contractId 合同编号，可为空
     * @return 应收列表
     */
    default List<ErpFinReceivableDO> selectListUnreceived(Long projectId, Long contractId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReceivableDO>()
                .eqIfPresent(ErpFinReceivableDO::getProjectId, projectId)
                .eqIfPresent(ErpFinReceivableDO::getContractId, contractId)
                .in(ErpFinReceivableDO::getStatus, ReceivableStatusEnum.PENDING.getStatus(),
                        ReceivableStatusEnum.PARTIAL.getStatus())
                .gt(ErpFinReceivableDO::getUnreceivedAmount, 0)
                .orderByAsc(ErpFinReceivableDO::getDueDate)
                .orderByAsc(ErpFinReceivableDO::getId));
    }

    /**
     * 按 id 升序锁定应收，核销/作废使用，避免死锁
     *
     * @param ids 应收编号集合
     * @return 应收列表
     */
    default List<ErpFinReceivableDO> selectListByIdsForUpdate(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return selectListForUpdate(new LambdaQueryWrapper<ErpFinReceivableDO>()
                .in(ErpFinReceivableDO::getId, ids)
                .orderByAsc(ErpFinReceivableDO::getId));
    }

    default Long selectCountByPaymentPlanId(Long paymentPlanId) {
        return selectCount(ErpFinReceivableDO::getPaymentPlanId, paymentPlanId);
    }

}
