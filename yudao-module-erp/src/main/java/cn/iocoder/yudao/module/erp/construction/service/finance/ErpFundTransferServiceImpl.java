package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountTransferDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountTransferMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_SAME_ACCOUNT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_VOID_FAIL_STATUS;

/**
 * erp 账户转账 Service 实现类
 *
 * 保存即生效（status=10）；作废后（status=40）不再出现在资金总账。
 */
@Service
@Validated
public class ErpFundTransferServiceImpl implements ErpFundTransferService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpFinAccountTransferMapper accountTransferMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpFundBalanceGuard fundBalanceGuard;

    @Override
    public PageResult<FundAccountTransferRespVO> getAccountTransferPage(
            FundAccountTransferPageReqVO pageReqVO) {
        PageResult<ErpFinAccountTransferDO> pageResult = accountTransferMapper.selectPage(pageReqVO);
        return new PageResult<>(buildAccountTransferRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAccountTransfer(FundAccountTransferSaveReqVO createReqVO) {
        // 1. 转出/转入不能相同，金额必须大于 0
        if (Objects.equals(createReqVO.getFromAccountId(), createReqVO.getToAccountId())) {
            throw exception(FIN_ACCOUNT_TRANSFER_SAME_ACCOUNT);
        }
        // 先按落库精度归一化再校验，避免 0.0000004 这类极小正数落成 0 元生效转账
        BigDecimal amount = normalizeAmount(createReqVO.getAmount());
        if (createReqVO.getAmount() == null || amount.signum() <= 0) {
            throw exception(FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID);
        }
        // 2. 两个账户均存在且启用
        erpAdapter.validateAccount(createReqVO.getFromAccountId());
        erpAdapter.validateAccount(createReqVO.getToAccountId());
        fundBalanceGuard.validateSufficient(createReqVO.getFromAccountId(), amount,
                createReqVO.getTransferDate());
        // 3. 插入转账，保存即生效
        ErpFinAccountTransferDO transfer = new ErpFinAccountTransferDO();
        transfer.setNo(noRedisDAO.generate(ErpNoRedisDAO.ACCOUNT_TRANSFER_NO_PREFIX));
        transfer.setFromAccountId(createReqVO.getFromAccountId());
        transfer.setToAccountId(createReqVO.getToAccountId());
        transfer.setTransferDate(createReqVO.getTransferDate());
        transfer.setAmount(amount);
        transfer.setStatus(ErpFinAccountTransferMapper.STATUS_ACTIVE);
        transfer.setRemark(createReqVO.getRemark());
        accountTransferMapper.insert(transfer);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.ACCOUNT_TRANSFER, transfer.getId(), "CREATE",
                null, ErpFinAccountTransferMapper.STATUS_ACTIVE, null, null, null);
        return transfer.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidAccountTransfer(Long id) {
        // 1. 行锁转账，仅已生效可作废
        ErpFinAccountTransferDO transfer = accountTransferMapper.selectByIdForUpdate(id);
        if (transfer == null) {
            throw exception(FIN_ACCOUNT_TRANSFER_NOT_EXISTS);
        }
        Integer fromStatus = transfer.getStatus();
        if (!Objects.equals(fromStatus, ErpFinAccountTransferMapper.STATUS_ACTIVE)) {
            throw exception(FIN_ACCOUNT_TRANSFER_VOID_FAIL_STATUS, id);
        }
        // 2. 置作废
        transfer.setStatus(ErpFinAccountTransferMapper.STATUS_VOID);
        accountTransferMapper.updateById(transfer);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.ACCOUNT_TRANSFER, id, "VOID",
                fromStatus, ErpFinAccountTransferMapper.STATUS_VOID, null, null, null);
    }

    private List<FundAccountTransferRespVO> buildAccountTransferRespVOList(
            List<ErpFinAccountTransferDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpAccountDO> accountMap = erpAdapter.getAccountMap(buildAccountIds(list));
        return BeanUtils.toBean(list, FundAccountTransferRespVO.class, vo -> {
            ErpAccountDO fromAccount = accountMap.get(vo.getFromAccountId());
            if (fromAccount != null) {
                vo.setFromAccountName(fromAccount.getName());
            }
            ErpAccountDO toAccount = accountMap.get(vo.getToAccountId());
            if (toAccount != null) {
                vo.setToAccountName(toAccount.getName());
            }
        });
    }

    private static Set<Long> buildAccountIds(List<ErpFinAccountTransferDO> list) {
        Set<Long> accountIds = convertSet(list, ErpFinAccountTransferDO::getFromAccountId);
        accountIds.addAll(convertSet(list, ErpFinAccountTransferDO::getToAccountId));
        return accountIds;
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
