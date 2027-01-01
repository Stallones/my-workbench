package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollGenerateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.List;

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
     * 将在职固定月薪人员幂等补入公司月度合并草稿工资单（已存在的月薪拆解行不覆盖手工调整金额）
     *
     * @param payrollId 工资单编号
     */
    void syncMonthlyWorkers(Long payrollId);

    /**
     * 记工确认后自动并入「月份 × 项目」草稿工资单；不存在则创建，按工人 × 项目汇总工时与金额
     *
     * @param workLog     已确认的记工单
     * @param workLogItems 记工明细
     */
    void mergeConfirmedWorkLog(ErpWorkLogDO workLog, List<ErpWorkLogItemDO> workLogItems);

    /**
     * 记工作废时退出工资单：草稿直接回退；已确认且未付款的先退回草稿（反冲成本/借支）再回退；
     * 已付款/已发放时拒绝
     *
     * @param workLog     待作废的记工单
     * @param workLogItems 记工明细
     */
    void withdrawConfirmedWorkLog(ErpWorkLogDO workLog, List<ErpWorkLogItemDO> workLogItems);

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
     * 退回工资单（反确认回草稿）：反冲项目成本/借支冲销并释放随工资报销，允许继续修改或删除
     *
     * @param id 工资单编号
     */
    void returnPayroll(Long id);

    /**
     * 退回工资单回草稿（附带退回原因）
     *
     * @param id           工资单编号
     * @param returnReason 退回原因
     */
    void returnPayroll(Long id, String returnReason);

    /**
     * 作废工资单：已确认 -> 已作废；反冲成本、回滚借支冲销、释放记工明细
     *
     * @param id 工资单编号
     */
    void voidPayroll(Long id);

}
