package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntrySaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_DIRECTION_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_VOID_FAIL_STATUS;

/**
 * erp 其他收入/支出 Service 实现类
 *
 * 保存即生效（status=10），计入资金总账的本期收支；作废后（status=40）重新计算余额。
 */
@Service
@Validated
public class ErpFundOtherEntryServiceImpl implements ErpFundOtherEntryService {

    private static final int AMOUNT_SCALE = 6;
    private static final String DIRECTION_IN = "IN";
    private static final String DIRECTION_OUT = "OUT";

    @Resource
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    public PageResult<FundOtherEntryRespVO> getFundOtherEntryPage(FundOtherEntryPageReqVO pageReqVO) {
        PageResult<ErpFinOtherEntryDO> pageResult = otherEntryMapper.selectPage(pageReqVO);
        return new PageResult<>(buildOtherEntryRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFundOtherEntry(FundOtherEntrySaveReqVO createReqVO) {
        // 1. 方向必须为 IN/OUT，金额必须大于 0
        if (!DIRECTION_IN.equals(createReqVO.getDirection())
                && !DIRECTION_OUT.equals(createReqVO.getDirection())) {
            throw exception(FIN_OTHER_ENTRY_DIRECTION_INVALID, createReqVO.getDirection());
        }
        // 先按落库精度归一化再校验，避免极小正数落成 0 元生效收支
        BigDecimal amount = normalizeAmount(createReqVO.getAmount());
        if (createReqVO.getAmount() == null || amount.signum() <= 0) {
            throw exception(FIN_OTHER_ENTRY_AMOUNT_INVALID);
        }
        // 2. 账户存在且启用；项目存在（如填写）
        erpAdapter.validateAccount(createReqVO.getAccountId());
        if (createReqVO.getProjectId() != null) {
            projectService.validateProjectExists(createReqVO.getProjectId());
        }
        // 3. 插入其他收支，保存即生效
        ErpFinOtherEntryDO entry = new ErpFinOtherEntryDO();
        entry.setNo(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX));
        entry.setAccountId(createReqVO.getAccountId());
        entry.setEntryDate(createReqVO.getEntryDate());
        entry.setDirection(createReqVO.getDirection());
        entry.setCategory(createReqVO.getCategory());
        entry.setAmount(amount);
        entry.setProjectId(createReqVO.getProjectId());
        entry.setCounterparty(createReqVO.getCounterparty());
        entry.setStatus(ErpFinOtherEntryMapper.STATUS_ACTIVE);
        entry.setRemark(createReqVO.getRemark());
        otherEntryMapper.insert(entry);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OTHER_ENTRY, entry.getId(), "CREATE",
                null, ErpFinOtherEntryMapper.STATUS_ACTIVE, null, null, null);
        return entry.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidFundOtherEntry(Long id) {
        // 1. 行锁其他收支，仅已生效可作废
        ErpFinOtherEntryDO entry = otherEntryMapper.selectByIdForUpdate(id);
        if (entry == null) {
            throw exception(FIN_OTHER_ENTRY_NOT_EXISTS);
        }
        Integer fromStatus = entry.getStatus();
        if (!Objects.equals(fromStatus, ErpFinOtherEntryMapper.STATUS_ACTIVE)) {
            throw exception(FIN_OTHER_ENTRY_VOID_FAIL_STATUS, id);
        }
        // 2. 置作废
        entry.setStatus(ErpFinOtherEntryMapper.STATUS_VOID);
        otherEntryMapper.updateById(entry);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OTHER_ENTRY, id, "VOID",
                fromStatus, ErpFinOtherEntryMapper.STATUS_VOID, null, null, null);
    }

    private List<FundOtherEntryRespVO> buildOtherEntryRespVOList(List<ErpFinOtherEntryDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Set<Long> accountIds = convertSet(list, ErpFinOtherEntryDO::getAccountId);
        Map<Long, ErpAccountDO> accountMap = accountIds.isEmpty()
                ? Collections.emptyMap() : erpAdapter.getAccountMap(accountIds);
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinOtherEntryDO::getProjectId)),
                ErpProjectDO::getId);
        return BeanUtils.toBean(list, FundOtherEntryRespVO.class, vo -> {
            ErpAccountDO account = accountMap.get(vo.getAccountId());
            if (account != null) {
                vo.setAccountName(account.getName());
            }
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
        });
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
