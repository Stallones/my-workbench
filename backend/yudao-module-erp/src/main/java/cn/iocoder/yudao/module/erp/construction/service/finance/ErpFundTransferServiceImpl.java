package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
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
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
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
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_FEE_INVALID;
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
    private ErpDocumentAttachmentService documentAttachmentService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpFundBalanceGuard fundBalanceGuard;

    @Override
    public FundAccountTransferRespVO getAccountTransfer(Long id) {
        ErpFinAccountTransferDO transfer = accountTransferMapper.selectById(id);
        if (transfer == null) {
            return null;
        }
        return buildAccountTransferRespVOList(List.of(transfer)).get(0);
    }

    @Override
    public PageResult<FundAccountTransferRespVO> getAccountTransferPage(
            FundAccountTransferPageReqVO pageReqVO) {
        PageResult<ErpFinAccountTransferDO> pageResult = accountTransferMapper.selectPage(pageReqVO);
        return new PageResult<>(buildAccountTransferRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAccountTransfer(FundAccountTransferSaveReqVO createReqVO) {
        // 1. 转出/转入不能相同，金额必须大于 0，手续费不能为负
        if (Objects.equals(createReqVO.getFromAccountId(), createReqVO.getToAccountId())) {
            throw exception(FIN_ACCOUNT_TRANSFER_SAME_ACCOUNT);
        }
        // 先按落库精度归一化再校验，避免 0.0000004 这类极小正数落成 0 元生效转账
        BigDecimal amount = normalizeAmount(createReqVO.getAmount());
        if (createReqVO.getAmount() == null || amount.signum() <= 0) {
            throw exception(FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID);
        }
        if (createReqVO.getFeeAmount() != null && createReqVO.getFeeAmount().signum() < 0) {
            throw exception(FIN_ACCOUNT_TRANSFER_FEE_INVALID);
        }
        BigDecimal feeAmount = normalizeAmount(createReqVO.getFeeAmount());
        // 2. 两个账户均存在且启用；公户余额校验包含手续费
        erpAdapter.validateAccount(createReqVO.getFromAccountId());
        erpAdapter.validateAccount(createReqVO.getToAccountId());
        fundBalanceGuard.validateTransfer(createReqVO.getFromAccountId(), createReqVO.getToAccountId(),
                amount.add(feeAmount), createReqVO.getTransferDate());
        ErpAccountDO fromAccount = erpAdapter.getAccount(createReqVO.getFromAccountId());
        ErpAccountDO toAccount = erpAdapter.getAccount(createReqVO.getToAccountId());
        // 3. 插入转账，保存即生效（固化双方银行信息快照）
        ErpFinAccountTransferDO transfer = new ErpFinAccountTransferDO();
        transfer.setNo(noRedisDAO.generate(ErpNoRedisDAO.ACCOUNT_TRANSFER_NO_PREFIX));
        transfer.setFromAccountId(createReqVO.getFromAccountId());
        transfer.setToAccountId(createReqVO.getToAccountId());
        transfer.setTransferDate(createReqVO.getTransferDate());
        transfer.setAmount(amount);
        transfer.setFeeAmount(feeAmount);
        transfer.setPurpose(StrUtil.trimToNull(createReqVO.getPurpose()));
        transfer.setBankTxnNo(StrUtil.trimToNull(createReqVO.getBankTxnNo()));
        transfer.setCrossBank(resolveCrossBank(createReqVO.getCrossBank(), fromAccount, toAccount));
        applyFromBankSnapshot(transfer, fromAccount);
        applyToBankSnapshot(transfer, toAccount);
        transfer.setStatus(ErpFinAccountTransferMapper.STATUS_ACTIVE);
        transfer.setRemark(StrUtil.trimToNull(createReqVO.getRemark()));
        accountTransferMapper.insert(transfer);
        // 4. 电子回单附件统一写入 erp_fin_attachment（遵守 STO-2 单写者）
        if (CollUtil.isNotEmpty(createReqVO.getReceiptUrls())) {
            List<DocumentAttachmentCreateReq> reqs = createReqVO.getReceiptUrls().stream()
                    .map(StrUtil::trimToNull)
                    .filter(Objects::nonNull)
                    .map(url -> DocumentAttachmentCreateReq.from(null, url, null, null, null))
                    .toList();
            if (CollUtil.isNotEmpty(reqs)) {
                documentAttachmentService.appendAll(
                        DocumentBizTypeConstants.ACCOUNT_TRANSFER, transfer.getId(), reqs);
            }
        }
        // 5. 记录单据事件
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
        // 2. 同步清理回单附件并软删除转账（不保留作废状态）
        documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.ACCOUNT_TRANSFER, id);
        accountTransferMapper.deleteById(id);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.ACCOUNT_TRANSFER, id, "DELETE",
                fromStatus, null, null, null, null);
    }

    private List<FundAccountTransferRespVO> buildAccountTransferRespVOList(
            List<ErpFinAccountTransferDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpAccountDO> accountMap = erpAdapter.getAccountMap(buildAccountIds(list));
        Set<Long> transferIds = convertSet(list, ErpFinAccountTransferDO::getId);
        Map<Long, List<String>> receiptUrlsMap = documentAttachmentService.listUrlsByBizIds(
                DocumentBizTypeConstants.ACCOUNT_TRANSFER, transferIds);
        return BeanUtils.toBean(list, FundAccountTransferRespVO.class, vo -> {
            ErpAccountDO fromAccount = accountMap.get(vo.getFromAccountId());
            if (fromAccount != null) {
                vo.setFromAccountName(fromAccount.getName());
                vo.setFromAccountType(fromAccount.getAccountType());
            }
            ErpAccountDO toAccount = accountMap.get(vo.getToAccountId());
            if (toAccount != null) {
                vo.setToAccountName(toAccount.getName());
                vo.setToAccountType(toAccount.getAccountType());
            }
            if (vo.getFeeAmount() == null) {
                vo.setFeeAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            }
            vo.setFromBankAccountNo(ErpMaskUtils.maskBankAccount(vo.getFromBankAccountNo()));
            vo.setToBankAccountNo(ErpMaskUtils.maskBankAccount(vo.getToBankAccountNo()));
            List<String> urls = receiptUrlsMap != null ? receiptUrlsMap.get(vo.getId()) : null;
            vo.setReceiptUrls(urls != null ? urls : Collections.emptyList());
        });
    }

    private static Boolean resolveCrossBank(Boolean requested, ErpAccountDO fromAccount, ErpAccountDO toAccount) {
        if (requested != null) {
            return requested;
        }
        String fromBank = fromAccount != null ? StrUtil.trimToNull(fromAccount.getBankName()) : null;
        String toBank = toAccount != null ? StrUtil.trimToNull(toAccount.getBankName()) : null;
        if (fromBank == null || toBank == null) {
            return null;
        }
        return !fromBank.equals(toBank);
    }

    private static void applyFromBankSnapshot(ErpFinAccountTransferDO transfer, ErpAccountDO account) {
        if (account == null) {
            return;
        }
        transfer.setFromAccountHolderName(account.getAccountHolderName());
        transfer.setFromBankAccountNo(account.getBankAccountNo());
        transfer.setFromBankName(account.getBankName());
        transfer.setFromBankBranchName(account.getBankBranchName());
        transfer.setFromBankProvince(account.getBankProvince());
        transfer.setFromBankCity(account.getBankCity());
        transfer.setFromBankUnionNo(account.getBankUnionNo());
    }

    private static void applyToBankSnapshot(ErpFinAccountTransferDO transfer, ErpAccountDO account) {
        if (account == null) {
            return;
        }
        transfer.setToAccountHolderName(account.getAccountHolderName());
        transfer.setToBankAccountNo(account.getBankAccountNo());
        transfer.setToBankName(account.getBankName());
        transfer.setToBankBranchName(account.getBankBranchName());
        transfer.setToBankProvince(account.getBankProvince());
        transfer.setToBankCity(account.getBankCity());
        transfer.setToBankUnionNo(account.getBankUnionNo());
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
