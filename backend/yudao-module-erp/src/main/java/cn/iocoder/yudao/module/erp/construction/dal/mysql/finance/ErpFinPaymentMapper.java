package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 付款单 Mapper
 */
@Mapper
public interface ErpFinPaymentMapper extends BaseMapperX<ErpFinPaymentDO> {

    default PageResult<ErpFinPaymentDO> selectPage(PaymentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinPaymentDO>()
                .likeIfPresent(ErpFinPaymentDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinPaymentDO::getPaymentType, reqVO.getPaymentType())
                .eqIfPresent(ErpFinPaymentDO::getPayeeType, reqVO.getPayeeType())
                .eqIfPresent(ErpFinPaymentDO::getPayeeId, reqVO.getPayeeId())
                .eqIfPresent(ErpFinPaymentDO::getAccountId, reqVO.getAccountId())
                .eqIfPresent(ErpFinPaymentDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ErpFinPaymentDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinPaymentDO::getBatchNo, reqVO.getBatchNo())
                .betweenIfPresent(ErpFinPaymentDO::getPaymentDate, reqVO.getPaymentDate())
                .orderByDesc(ErpFinPaymentDO::getPaymentDate)
                .orderByDesc(ErpFinPaymentDO::getId));
    }

    default ErpFinPaymentDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinPaymentDO::getId, id);
    }

    default List<ErpFinPaymentDO> selectListPendingConfirm() {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentDO>()
                .in(ErpFinPaymentDO::getStatus,
                        PaymentStatusEnum.DRAFT.getStatus(),
                        PaymentStatusEnum.APPROVED.getStatus())
                .orderByAsc(ErpFinPaymentDO::getId));
    }

    /**
     * 查询资金台账相关付款单头（已过账 + 部分失败），金额由成功明细汇总
     *
     * @param accountId 付款账户编号，为空时不过滤
     * @param projectId 项目编号，为空时不过滤
     * @param beginDate 开始日期（含），为空时不过滤
     * @param endDate   结束日期（含），为空时不过滤
     * @return 付款单列表
     */
    default List<ErpFinPaymentDO> selectListForLedger(Long accountId, Long projectId,
                                                            LocalDate beginDate, LocalDate endDate) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentDO>()
                .eqIfPresent(ErpFinPaymentDO::getAccountId, accountId)
                .eqIfPresent(ErpFinPaymentDO::getProjectId, projectId)
                .geIfPresent(ErpFinPaymentDO::getPaymentDate, beginDate)
                .leIfPresent(ErpFinPaymentDO::getPaymentDate, endDate)
                .in(ErpFinPaymentDO::getStatus, PaymentStatusEnum.POSTED.getStatus(),
                        PaymentStatusEnum.FAILED.getStatus()));
    }

}
