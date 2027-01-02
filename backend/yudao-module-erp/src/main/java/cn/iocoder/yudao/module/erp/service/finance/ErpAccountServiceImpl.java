package cn.iocoder.yudao.module.erp.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.account.ErpAccountPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.account.ErpAccountSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.AccountTypeEnum;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpAccountMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 结算账户 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpAccountServiceImpl implements ErpAccountService {

    @Resource
    private ErpAccountMapper accountMapper;
    @Resource
    private ErpMasterDataReferenceMapper referenceMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAccount(ErpAccountSaveReqVO createReqVO) {
        // 归一化银行文本字段并校验账户类型
        normalizeFields(createReqVO);
        if (ErpMaskUtils.isBlankOrMasked(createReqVO.getBankAccountNo())) {
            createReqVO.setBankAccountNo(null);
        }
        validateAccountType(createReqVO, createReqVO.getBankAccountNo());
        // 若设为默认账户，先清除已有默认账户
        if (Boolean.TRUE.equals(createReqVO.getDefaultStatus())) {
            clearOtherDefaultAccount(null);
        }
        // 插入
        ErpAccountDO account = BeanUtils.toBean(createReqVO, ErpAccountDO.class);
        account.setAccountType(AccountTypeEnum.normalize(createReqVO.getAccountType()));
        accountMapper.insert(account);
        // 返回
        return account.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAccount(ErpAccountSaveReqVO updateReqVO) {
        // 校验存在
        ErpAccountDO oldAccount = validateAccountExists(updateReqVO.getId());
        // 归一化银行文本字段并校验账户类型；编辑时银行账号留空或回传脱敏值表示不修改
        normalizeFields(updateReqVO);
        boolean keepOldBankAccountNo = ErpMaskUtils.isBlankOrMasked(updateReqVO.getBankAccountNo());
        String effectiveBankAccountNo = keepOldBankAccountNo
                ? oldAccount.getBankAccountNo() : updateReqVO.getBankAccountNo();
        validateAccountType(updateReqVO, effectiveBankAccountNo);
        // 若设为默认账户，先清除其它默认账户
        if (Boolean.TRUE.equals(updateReqVO.getDefaultStatus())) {
            clearOtherDefaultAccount(updateReqVO.getId());
        }
        // 更新（遵守 DB-3：可选字段置空必须使用 3 参数 .set(cond, col, null)；bankAccountNo 置空表示保留原值）
        ErpAccountDO updateObj = BeanUtils.toBean(updateReqVO, ErpAccountDO.class);
        updateObj.setAccountType(AccountTypeEnum.normalize(updateReqVO.getAccountType()));
        if (keepOldBankAccountNo) {
            updateObj.setBankAccountNo(null);
        }
        accountMapper.update(updateObj, new LambdaUpdateWrapper<ErpAccountDO>()
                .eq(ErpAccountDO::getId, updateObj.getId())
                .set(updateObj.getNo() == null, ErpAccountDO::getNo, null)
                .set(updateObj.getRemark() == null, ErpAccountDO::getRemark, null)
                .set(updateObj.getHolderName() == null, ErpAccountDO::getHolderName, null)
                .set(updateObj.getAccountHolderName() == null, ErpAccountDO::getAccountHolderName, null)
                .set(updateObj.getBankName() == null, ErpAccountDO::getBankName, null)
                .set(updateObj.getBankBranchName() == null, ErpAccountDO::getBankBranchName, null)
                .set(updateObj.getBankProvince() == null, ErpAccountDO::getBankProvince, null)
                .set(updateObj.getBankCity() == null, ErpAccountDO::getBankCity, null)
                .set(updateObj.getBankUnionNo() == null, ErpAccountDO::getBankUnionNo, null));
    }

    /**
     * 归一化文本字段：去首尾空格，银行账号与联行号额外去除内部空白字符。
     */
    private static void normalizeFields(ErpAccountSaveReqVO reqVO) {
        reqVO.setName(StrUtil.trim(reqVO.getName()));
        reqVO.setNo(StrUtil.trimToNull(reqVO.getNo()));
        reqVO.setRemark(StrUtil.trimToNull(reqVO.getRemark()));
        reqVO.setHolderName(StrUtil.trimToNull(reqVO.getHolderName()));
        reqVO.setAccountHolderName(StrUtil.trimToNull(reqVO.getAccountHolderName()));
        reqVO.setBankAccountNo(cleanWhitespace(reqVO.getBankAccountNo()));
        reqVO.setBankName(StrUtil.trimToNull(reqVO.getBankName()));
        reqVO.setBankBranchName(StrUtil.trimToNull(reqVO.getBankBranchName()));
        reqVO.setBankProvince(StrUtil.trimToNull(reqVO.getBankProvince()));
        reqVO.setBankCity(StrUtil.trimToNull(reqVO.getBankCity()));
        reqVO.setBankUnionNo(cleanWhitespace(reqVO.getBankUnionNo()));
    }

    private static String cleanWhitespace(String value) {
        String cleaned = StrUtil.cleanBlank(value);
        return StrUtil.isBlank(cleaned) ? null : cleaned;
    }

    /**
     * 账户类型校验：PUBLIC/PRIVATE；
     * - PUBLIC 公户必须填写开户户名、银行账号、开户银行；
     * - PRIVATE 私户必须填写持有人姓名，银行字段选填。
     * 余额规则：PRIVATE 私户允许负余额（累计垫付待公户补回），服务层不做余额拦截。
     */
    private static void validateAccountType(ErpAccountSaveReqVO reqVO, String effectiveBankAccountNo) {
        String accountType = AccountTypeEnum.normalize(reqVO.getAccountType());
        if (!AccountTypeEnum.isValid(accountType)) {
            throw exception(ACCOUNT_TYPE_INVALID, reqVO.getAccountType());
        }
        if (AccountTypeEnum.isPrivate(accountType)) {
            if (StrUtil.isBlank(reqVO.getHolderName())) {
                throw exception(ACCOUNT_HOLDER_NAME_REQUIRED);
            }
            return;
        }
        if (StrUtil.isBlank(reqVO.getAccountHolderName())) {
            throw exception(ACCOUNT_PUBLIC_BANK_HOLDER_REQUIRED);
        }
        if (StrUtil.isBlank(effectiveBankAccountNo)) {
            throw exception(ACCOUNT_PUBLIC_BANK_ACCOUNT_NO_REQUIRED);
        }
        if (StrUtil.isBlank(reqVO.getBankName())) {
            throw exception(ACCOUNT_PUBLIC_BANK_NAME_REQUIRED);
        }
    }

    private void clearOtherDefaultAccount(Long excludeId) {
        ErpAccountDO account = accountMapper.selectByDefaultStatus();
        if (account != null && !Objects.equals(account.getId(), excludeId)) {
            accountMapper.updateById(new ErpAccountDO().setId(account.getId()).setDefaultStatus(false));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAccountDefaultStatus(Long id, Boolean defaultStatus) {
        // 1. 校验存在
        validateAccountExists(id);

        // 2.1 如果开启，则需要关闭所有其它的默认
        if (Boolean.TRUE.equals(defaultStatus)) {
            clearOtherDefaultAccount(id);
        }
        // 2.2 更新对应的默认状态
        accountMapper.updateById(new ErpAccountDO().setId(id).setDefaultStatus(defaultStatus));
    }

    @Override
    public void deleteAccount(Long id) {
        // 校验存在
        validateAccountExists(id);
        if (referenceMapper.countAccountReferences(id) > 0) {
            throw exception(ACCOUNT_DELETE_HAS_REFERENCE, id);
        }
        try {
            accountMapper.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw exception(ACCOUNT_DELETE_HAS_REFERENCE, id);
        }
    }

    private ErpAccountDO validateAccountExists(Long id) {
        ErpAccountDO account = accountMapper.selectById(id);
        if (account == null) {
            throw exception(ACCOUNT_NOT_EXISTS);
        }
        return account;
    }

    @Override
    public ErpAccountDO getAccount(Long id) {
        return accountMapper.selectById(id);
    }

    @Override
    public ErpAccountDO validateAccount(Long id) {
        ErpAccountDO account = accountMapper.selectById(id);
        if (account == null) {
            throw exception(ACCOUNT_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(account.getStatus())) {
            throw exception(ACCOUNT_NOT_ENABLE, account.getName());
        }
        return account;
    }

    @Override
    public List<ErpAccountDO> getAccountListByStatus(Integer status) {
        return accountMapper.selectListByStatus(status);
    }

    @Override
    public List<ErpAccountDO> getAccountList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return accountMapper.selectByIds(ids);
    }

    @Override
    public PageResult<ErpAccountDO> getAccountPage(ErpAccountPageReqVO pageReqVO) {
        return accountMapper.selectPage(pageReqVO);
    }

}
