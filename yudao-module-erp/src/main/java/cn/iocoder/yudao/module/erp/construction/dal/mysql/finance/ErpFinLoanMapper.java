package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.enums.BorrowerTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.List;

/**
 * erp 借支 Mapper
 */
@Mapper
public interface ErpFinLoanMapper extends BaseMapperX<ErpFinLoanDO> {

    default PageResult<ErpFinLoanDO> selectPage(LoanPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinLoanDO>()
                .eqIfPresent(ErpFinLoanDO::getBorrowerType, reqVO.getBorrowerType())
                .eqIfPresent(ErpFinLoanDO::getBorrowerId, reqVO.getBorrowerId())
                .eqIfPresent(ErpFinLoanDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinLoanDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpFinLoanDO::getLoanDate, reqVO.getLoanDate())
                .orderByDesc(ErpFinLoanDO::getLoanDate)
                .orderByDesc(ErpFinLoanDO::getId));
    }

    /**
     * 查询工人未结清的借支（已放款 / 部分冲销且余额 > 0），不加锁
     *
     * @param workerId 工人编号
     * @return 借支列表
     */
    default List<ErpFinLoanDO> selectListOutstanding(Long workerId) {
        return selectList(buildOutstandingWrapper(workerId));
    }

    /**
     * 查询工人未结清的借支并加行锁，按 loan_date、id 升序（FIFO）
     *
     * 必须在事务中调用；多个工人按 workerId 升序加锁，避免死锁。
     *
     * @param workerId 工人编号
     * @return 借支列表
     */
    default List<ErpFinLoanDO> selectListOutstandingForUpdate(Long workerId) {
        return selectListForUpdate(buildOutstandingWrapper(workerId));
    }

    default ErpFinLoanDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(new LambdaQueryWrapper<ErpFinLoanDO>()
                .eq(ErpFinLoanDO::getId, id));
    }

    private LambdaQueryWrapper<ErpFinLoanDO> buildOutstandingWrapper(Long workerId) {
        return new LambdaQueryWrapper<ErpFinLoanDO>()
                .eq(ErpFinLoanDO::getBorrowerType, BorrowerTypeEnum.WORKER.getType())
                .eq(ErpFinLoanDO::getBorrowerId, workerId)
                .in(ErpFinLoanDO::getStatus, LoanStatusEnum.PAID.getStatus(),
                        LoanStatusEnum.PARTIAL_OFFSET.getStatus())
                .gt(ErpFinLoanDO::getBalanceAmount, BigDecimal.ZERO)
                .orderByAsc(ErpFinLoanDO::getLoanDate)
                .orderByAsc(ErpFinLoanDO::getId);
    }

}
