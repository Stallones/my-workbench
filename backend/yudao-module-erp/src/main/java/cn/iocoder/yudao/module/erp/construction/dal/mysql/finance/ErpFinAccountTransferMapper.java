package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountTransferDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 账户转账 Mapper
 */
@Mapper
public interface ErpFinAccountTransferMapper extends BaseMapperX<ErpFinAccountTransferDO> {

    /**
     * 转账状态：已生效
     */
    Integer STATUS_ACTIVE = 10;
    /**
     * 转账状态：已作废
     */
    Integer STATUS_VOID = 40;

    default ErpFinAccountTransferDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinAccountTransferDO::getId, id);
    }

    default PageResult<ErpFinAccountTransferDO> selectPage(FundAccountTransferPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinAccountTransferDO>()
                .likeIfPresent(ErpFinAccountTransferDO::getNo, reqVO.getNo())
                .likeIfPresent(ErpFinAccountTransferDO::getPurpose, reqVO.getPurpose())
                .likeIfPresent(ErpFinAccountTransferDO::getBankTxnNo, reqVO.getBankTxnNo())
                .eqIfPresent(ErpFinAccountTransferDO::getFromAccountId, reqVO.getFromAccountId())
                .eqIfPresent(ErpFinAccountTransferDO::getToAccountId, reqVO.getToAccountId())
                .eqIfPresent(ErpFinAccountTransferDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpFinAccountTransferDO::getTransferDate, reqVO.getTransferDate())
                .orderByDesc(ErpFinAccountTransferDO::getTransferDate)
                .orderByDesc(ErpFinAccountTransferDO::getId));
    }

    /**
     * 查询资金台账使用的已生效转账
     *
     * 条件：status=10、transfer_date <= endDate；accountId 非空时匹配转出或转入账户。
     *
     * @param accountId 账户编号，可为空
     * @param endDate   截止日期（含），可为空
     * @return 转账列表
     */
    default List<ErpFinAccountTransferDO> selectListForLedger(Long accountId, LocalDate endDate) {
        return selectList(new LambdaQueryWrapperX<ErpFinAccountTransferDO>()
                .eq(ErpFinAccountTransferDO::getStatus, STATUS_ACTIVE)
                .and(accountId != null, wrapper -> wrapper
                        .eq(ErpFinAccountTransferDO::getFromAccountId, accountId)
                        .or()
                        .eq(ErpFinAccountTransferDO::getToAccountId, accountId))
                .leIfPresent(ErpFinAccountTransferDO::getTransferDate, endDate)
                .orderByAsc(ErpFinAccountTransferDO::getTransferDate)
                .orderByAsc(ErpFinAccountTransferDO::getId));
    }

}
