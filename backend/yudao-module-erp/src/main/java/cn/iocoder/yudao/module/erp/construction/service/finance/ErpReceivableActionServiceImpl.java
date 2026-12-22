package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEASUREMENT_VOID_FAIL_RECEIVED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_RETURN_FAIL_RECEIVED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_RETURN_FAIL_SOURCE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_RETURN_REASON_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_STATUS_INVALID;

/**
 * 应收台账动作 Service 实现类：收口计量自动来源应收的退回权。
 *
 * <p>锁序约束（DB-1）：本入口先无锁读取应收拿到源单 ID，再委托
 * {@link ErpMeasurementService#returnMeasurement(Long, String)} 按「measurement → receivable」固定锁序加锁复核，
 * 避免与计量侧并发操作产生 AB-BA 死锁。
 */
@Service
@Validated
public class ErpReceivableActionServiceImpl implements ErpReceivableActionService {

    @Resource
    private ErpFinReceivableMapper receivableMapper;
    @Resource
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Resource
    private ErpMeasurementService measurementService;
    @Resource
    private ErpDocumentEventService documentEventService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnReceivable(ReceivableReturnReqVO reqVO) {
        String returnReason = StrUtil.trimToNull(reqVO.getReturnReason());
        if (returnReason == null) {
            throw exception(RECEIVABLE_RETURN_REASON_REQUIRED);
        }
        Long id = reqVO.getId();
        // DB-1：先无锁读取源单信息，由 measurementService 按 measurement → receivable 固定顺序加锁复核
        ErpFinReceivableDO receivable = receivableMapper.selectById(id);
        if (receivable == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        if (Objects.equals(receivable.getStatus(), ReceivableStatusEnum.VOID.getStatus())) {
            throw exception(RECEIVABLE_STATUS_INVALID, receivable.getStatus());
        }
        if (!ReceivableSourceTypeEnum.MEASUREMENT.getSourceType().equals(receivable.getSourceType())
                || receivable.getSourceId() == null) {
            throw exception(RECEIVABLE_RETURN_FAIL_SOURCE);
        }
        BigDecimal receivedAmount = receivable.getReceivedAmount() != null
                ? receivable.getReceivedAmount() : BigDecimal.ZERO;
        if (receivedAmount.signum() > 0 || receiptAllocationMapper.selectCountActiveByReceivableId(id) > 0) {
            throw exception(RECEIVABLE_RETURN_FAIL_RECEIVED, id);
        }
        try {
            measurementService.returnMeasurement(receivable.getSourceId(), returnReason);
        } catch (ServiceException ex) {
            if (Objects.equals(ex.getCode(), MEASUREMENT_VOID_FAIL_RECEIVED.getCode())) {
                throw exception(RECEIVABLE_RETURN_FAIL_RECEIVED, id);
            }
            throw ex;
        }
        documentEventService.record(DocumentBizTypeConstants.RECEIVABLE, id, "RETURN",
                receivable.getStatus(), null, null, returnReason, null);
    }

}
