package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 其他收入/支出 Mapper
 */
@Mapper
public interface ErpFinOtherEntryMapper extends BaseMapperX<ErpFinOtherEntryDO> {

    /**
     * 其他收支状态：已生效
     */
    Integer STATUS_ACTIVE = 10;
    /**
     * 其他收支状态：已作废
     */
    Integer STATUS_VOID = 40;

    default ErpFinOtherEntryDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinOtherEntryDO::getId, id);
    }

    default PageResult<ErpFinOtherEntryDO> selectPage(FundOtherEntryPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinOtherEntryDO>()
                .likeIfPresent(ErpFinOtherEntryDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinOtherEntryDO::getAccountId, reqVO.getAccountId())
                .eqIfPresent(ErpFinOtherEntryDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinOtherEntryDO::getDirection, reqVO.getDirection())
                .eqIfPresent(ErpFinOtherEntryDO::getCategory, reqVO.getCategory())
                .eqIfPresent(ErpFinOtherEntryDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpFinOtherEntryDO::getEntryDate, reqVO.getEntryDate())
                .orderByDesc(ErpFinOtherEntryDO::getEntryDate)
                .orderByDesc(ErpFinOtherEntryDO::getId));
    }

    /**
     * 查询资金台账使用的已生效其他收支
     *
     * 条件：status=10、entry_date <= endDate。
     *
     * @param accountId 账户编号，可为空
     * @param endDate   截止日期（含），可为空
     * @return 其他收支列表
     */
    default List<ErpFinOtherEntryDO> selectListForLedger(Long accountId, LocalDate endDate) {
        return selectList(new LambdaQueryWrapperX<ErpFinOtherEntryDO>()
                .eq(ErpFinOtherEntryDO::getStatus, STATUS_ACTIVE)
                .eqIfPresent(ErpFinOtherEntryDO::getAccountId, accountId)
                .leIfPresent(ErpFinOtherEntryDO::getEntryDate, endDate)
                .orderByAsc(ErpFinOtherEntryDO::getEntryDate)
                .orderByAsc(ErpFinOtherEntryDO::getId));
    }

}
