package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollGenerateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;

/**
 * erp 工资 Service 接口
 */
public interface ErpPayrollService {

    /**
     * 生成工资草稿
     *
     * @param createReqVO 生成信息
     * @return 工资单编号
     */
    Long createPayroll(@Valid PayrollGenerateReqVO createReqVO);

    /**
     * 修改工资草稿（借支冲销 / 扣款 / 税额 / 备注）
     *
     * @param updateReqVO 修改信息
     */
    void updatePayroll(@Valid PayrollUpdateReqVO updateReqVO);

    /**
     * 删除工资草稿并释放记工明细
     *
     * @param id 工资单编号
     */
    void deletePayroll(Long id);

    /**
     * 校验工资单存在
     *
     * @param id 工资单编号
     * @return 工资单
     */
    ErpPayrollDO validatePayrollExists(Long id);

    /**
     * 加行锁获得工资单，必须在事务中调用
     *
     * @param id 工资单编号
     * @return 工资单
     */
    ErpPayrollDO getPayrollForUpdate(Long id);

    /**
     * 付款过账回写：累加已付金额；全额时状态 -> 已发放，并回写随工资报销
     *
     * @param id        工资单编号
     * @param amount    本次付款金额
     * @param paymentId 付款单编号
     */
    void applyPayment(Long id, BigDecimal amount, Long paymentId);

    /**
     * 付款失败回滚：扣减已付金额；已发放回退为已确认，并回滚随工资报销
     *
     * @param id        工资单编号
     * @param amount    本次回滚金额
     * @param paymentId 付款单编号
     */
    void reversePayment(Long id, BigDecimal amount, Long paymentId);

    /**
     * 获得工资单（含明细）
     *
     * @param id 工资单编号
     * @return 工资单
     */
    PayrollRespVO getPayroll(Long id);

    /**
     * 获得工资单分页
     *
     * @param pageReqVO 分页查询
     * @return 工资单分页
     */
    PageResult<PayrollRespVO> getPayrollPage(PayrollPageReqVO pageReqVO);

    /**
     * 确认工资单：草稿 -> 已确认；同一事务内冲销借支、写项目成本
     *
     * @param id 工资单编号
     */
    void confirmPayroll(Long id);

    /**
     * 作废工资单：已确认 -> 已作废；反冲成本、回滚借支冲销、释放记工明细
     *
     * @param id 工资单编号
     */
    void voidPayroll(Long id);

}
