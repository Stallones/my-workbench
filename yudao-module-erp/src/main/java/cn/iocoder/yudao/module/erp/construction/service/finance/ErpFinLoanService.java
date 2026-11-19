package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * erp 借支 Service 接口
 *
 * 余额不变式：offsetAmount + balanceAmount = amount，任何更新不得为负。
 */
public interface ErpFinLoanService {

    /**
     * 创建借支
     *
     * @param createReqVO 创建信息
     * @return 借支编号
     */
    Long createLoan(@Valid LoanSaveReqVO createReqVO);

    /**
     * 修改借支（仅待放款）
     *
     * @param updateReqVO 修改信息
     */
    void updateLoan(@Valid LoanSaveReqVO updateReqVO);

    /**
     * 删除借支（仅待放款）
     *
     * @param id 借支编号
     */
    void deleteLoan(Long id);

    /**
     * 校验借支存在
     *
     * @param id 借支编号
     * @return 借支
     */
    ErpFinLoanDO validateLoanExists(Long id);

    /**
     * 获得借支
     *
     * @param id 借支编号
     * @return 借支
     */
    LoanRespVO getLoan(Long id);

    /**
     * 获得借支分页
     *
     * @param pageReqVO 分页查询
     * @return 借支分页
     */
    PageResult<LoanRespVO> getLoanPage(LoanPageReqVO pageReqVO);

    /**
     * 获得借支（加行锁），必须在事务中调用
     *
     * @param id 借支编号
     * @return 借支
     */
    ErpFinLoanDO getLoanForUpdate(Long id);

    /**
     * 借支放款：待放款 -> 已放款
     *
     * @param id 借支编号
     */
    void payLoan(Long id);

    /**
     * 通过付款单放款：待放款 -> 已放款，并记录付款单编号
     *
     * @param id        借支编号
     * @param paymentId 付款单编号
     */
    void payLoanWithPayment(Long id, Long paymentId);

    /**
     * 付款失败回滚放款：已放款 -> 待放款，并清空付款单编号
     *
     * @param id        借支编号
     * @param paymentId 付款单编号
     */
    void reverseLoanPayment(Long id, Long paymentId);

    /**
     * 获得工人未结清借支余额合计（已放款 / 部分冲销且余额 > 0）
     *
     * @param workerId 工人编号
     * @return 余额合计
     */
    BigDecimal getOutstandingBalance(Long workerId);

    /**
     * 获得工人未结清借支列表并加行锁，按 loan_date、id 升序（FIFO）
     *
     * 必须在事务中调用。
     *
     * @param workerId 工人编号
     * @return 借支列表
     */
    List<ErpFinLoanDO> getOutstandingLoanListForUpdate(Long workerId);

    /**
     * 按 FIFO 冲销工人未结清借支，并写入借支冲销明细
     *
     * 封装行锁、余额校验、offset_amount / balance_amount / status 维护。
     *
     * @param workerId   工人编号
     * @param bizType    业务类型
     * @param bizId      业务单据编号
     * @param amount     冲销金额
     * @param offsetDate 冲销日期
     */
    void offsetLoans(Long workerId, String bizType, Long bizId, BigDecimal amount, LocalDate offsetDate);

    /**
     * 反向冲销指定业务单据产生的借支冲销，恢复借支余额与状态
     *
     * 幂等：没有冲销明细时为空操作。
     *
     * @param bizType 业务类型
     * @param bizId   业务单据编号
     */
    void reverseOffset(String bizType, Long bizId);

}
