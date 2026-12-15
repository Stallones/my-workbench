package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 甲方收款 Mapper
 */
@Mapper
public interface ErpFinOwnerReceiptMapper extends BaseMapperX<ErpFinOwnerReceiptDO> {

    /**
     * 已过账状态
     */
    Integer STATUS_POSTED = 10;
    /**
     * 现金结算方式
     */
    String SETTLEMENT_TYPE_CASH = "CASH";

    default ErpFinOwnerReceiptDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinOwnerReceiptDO::getId, id);
    }

    default PageResult<ErpFinOwnerReceiptDO> selectPage(OwnerReceiptPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinOwnerReceiptDO>()
                .likeIfPresent(ErpFinOwnerReceiptDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinOwnerReceiptDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinOwnerReceiptDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpFinOwnerReceiptDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(ErpFinOwnerReceiptDO::getReceiptType, reqVO.getReceiptType())
                .eqIfPresent(ErpFinOwnerReceiptDO::getSettlementType, reqVO.getSettlementType())
                .eqIfPresent(ErpFinOwnerReceiptDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpFinOwnerReceiptDO::getReceiptDate, reqVO.getReceiptDate())
                .orderByDesc(ErpFinOwnerReceiptDO::getReceiptDate)
                .orderByDesc(ErpFinOwnerReceiptDO::getId));
    }

    /**
     * 查询资金台账使用的已过账现金收款
     *
     * 条件：status=10、settlement_type=CASH、receipt_date 在区间内。
     *
     * @param accountId 账户编号，可为空
     * @param projectId 项目编号，可为空
     * @param beginDate 开始日期（含），可为空
     * @param endDate   结束日期（含），可为空
     * @return 收款列表
     */
    default List<ErpFinOwnerReceiptDO> selectListForLedger(Long accountId, Long projectId,
                                                                LocalDate beginDate, LocalDate endDate) {
        return selectList(new LambdaQueryWrapperX<ErpFinOwnerReceiptDO>()
                .eqIfPresent(ErpFinOwnerReceiptDO::getAccountId, accountId)
                .eqIfPresent(ErpFinOwnerReceiptDO::getProjectId, projectId)
                .eq(ErpFinOwnerReceiptDO::getStatus, STATUS_POSTED)
                .eq(ErpFinOwnerReceiptDO::getSettlementType, SETTLEMENT_TYPE_CASH)
                .geIfPresent(ErpFinOwnerReceiptDO::getReceiptDate, beginDate)
                .leIfPresent(ErpFinOwnerReceiptDO::getReceiptDate, endDate)
                .orderByAsc(ErpFinOwnerReceiptDO::getReceiptDate)
                .orderByAsc(ErpFinOwnerReceiptDO::getId));
    }

    default List<ErpFinOwnerReceiptDO> selectListDraft() {
        return selectList(new LambdaQueryWrapperX<ErpFinOwnerReceiptDO>()
                .eq(ErpFinOwnerReceiptDO::getStatus, OwnerReceiptStatusEnum.DRAFT.getStatus())
                .orderByAsc(ErpFinOwnerReceiptDO::getId));
    }

    default List<ErpFinOwnerReceiptDO> selectListByProjectId(Long projectId) {
        return selectList(ErpFinOwnerReceiptDO::getProjectId, projectId);
    }

}
