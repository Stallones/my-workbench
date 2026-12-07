package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingBucketVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingDetailRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.RetentionAgingItemRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableAgingBucketEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * erp 应收账龄 Service 实现类
 *
 * 实现为实时查询 + 内存聚合，不建物理账龄表；只读、无行锁。
 */
@Service
@Validated
public class ErpFinReceivableAgingServiceImpl implements ErpFinReceivableAgingService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpFinReceivableMapper receivableMapper;
    @Resource
    private ErpFinRetentionMapper retentionMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;

    @Override
    public AgingSummaryRespVO getAgingSummary(AgingReqVO reqVO) {
        LocalDate asOfDate = resolveAsOfDate(reqVO);
        List<ErpFinReceivableDO> receivables = loadReceivables(reqVO);
        List<ErpFinRetentionDO> retentions = loadRetentions(reqVO);
        Names names = loadNames(receivables, retentions);
        List<AgingDetailRespVO> details = buildDetails(receivables, names, asOfDate);
        // 1. 固定 6 桶（含 0），按未收金额汇总
        Map<String, AgingBucketVO> bucketMap = new LinkedHashMap<>();
        for (ReceivableAgingBucketEnum bucket : ReceivableAgingBucketEnum.values()) {
            AgingBucketVO bucketVO = new AgingBucketVO();
            bucketVO.setBucket(bucket.getBucket());
            bucketVO.setName(bucket.getName());
            bucketVO.setCount(0);
            bucketVO.setAmount(zero());
            bucketMap.put(bucket.getBucket(), bucketVO);
        }
        BigDecimal totalAmount = zero();
        BigDecimal totalReceivedAmount = zero();
        BigDecimal totalUnreceivedAmount = zero();
        for (AgingDetailRespVO detail : details) {
            totalAmount = totalAmount.add(detail.getAmount());
            totalReceivedAmount = totalReceivedAmount.add(detail.getReceivedAmount());
            totalUnreceivedAmount = totalUnreceivedAmount.add(detail.getUnreceivedAmount());
            AgingBucketVO bucketVO = bucketMap.get(detail.getBucket());
            bucketVO.setCount(bucketVO.getCount() + 1);
            bucketVO.setAmount(bucketVO.getAmount().add(detail.getUnreceivedAmount()));
        }
        // 2. 质保金台账余额单列，不进入账龄桶
        BigDecimal retentionBalance = zero();
        List<RetentionAgingItemRespVO> retentionItems = new ArrayList<>();
        for (ErpFinRetentionDO retention : retentions) {
            BigDecimal balance = normalizeAmount(retention.getBalanceAmount());
            retentionBalance = retentionBalance.add(balance);
            RetentionAgingItemRespVO item = new RetentionAgingItemRespVO();
            item.setId(retention.getId());
            item.setNo(retention.getNo());
            item.setProjectId(retention.getProjectId());
            item.setProjectName(names.projectName(retention.getProjectId()));
            item.setContractId(retention.getContractId());
            item.setContractName(names.contractName(retention.getContractId()));
            item.setRetentionType(retention.getRetentionType());
            item.setBalanceAmount(balance);
            item.setStatus(retention.getStatus());
            retentionItems.add(item);
        }
        AgingSummaryRespVO summary = new AgingSummaryRespVO();
        summary.setAsOfDate(asOfDate);
        summary.setTotalAmount(normalizeAmount(totalAmount));
        summary.setTotalReceivedAmount(normalizeAmount(totalReceivedAmount));
        summary.setTotalUnreceivedAmount(normalizeAmount(totalUnreceivedAmount));
        summary.setBuckets(new ArrayList<>(bucketMap.values()));
        summary.setRetentionBalance(normalizeAmount(retentionBalance));
        summary.setRetentionItems(retentionItems);
        return summary;
    }

    @Override
    public List<AgingDetailRespVO> getAgingDetail(AgingReqVO reqVO) {
        LocalDate asOfDate = resolveAsOfDate(reqVO);
        List<ErpFinReceivableDO> receivables = loadReceivables(reqVO);
        return buildDetails(receivables, loadNames(receivables, Collections.emptyList()), asOfDate);
    }

    /**
     * 查询范围内应收：status in (0,10) 且未收 > 0
     */
    private List<ErpFinReceivableDO> loadReceivables(AgingReqVO reqVO) {
        return receivableMapper.selectList(new LambdaQueryWrapperX<ErpFinReceivableDO>()
                .eqIfPresent(ErpFinReceivableDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinReceivableDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpFinReceivableDO::getCustomerId, reqVO.getCustomerId())
                .in(ErpFinReceivableDO::getStatus, ReceivableStatusEnum.PENDING.getStatus(),
                        ReceivableStatusEnum.PARTIAL.getStatus())
                .gt(ErpFinReceivableDO::getUnreceivedAmount, BigDecimal.ZERO)
                .orderByAsc(ErpFinReceivableDO::getDueDate)
                .orderByAsc(ErpFinReceivableDO::getId));
    }

    /**
     * 查询范围内质保金台账：status in (0,10)，不进账龄桶。
     * customerId 非空时，只统计该客户作为 CUSTOMER 的合同对应台账。
     */
    private List<ErpFinRetentionDO> loadRetentions(AgingReqVO reqVO) {
        LambdaQueryWrapperX<ErpFinRetentionDO> wrapper = new LambdaQueryWrapperX<ErpFinRetentionDO>()
                .eqIfPresent(ErpFinRetentionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinRetentionDO::getContractId, reqVO.getContractId());
        wrapper.in(ErpFinRetentionDO::getStatus, RetentionStatusEnum.ACCRUING.getStatus(),
                RetentionStatusEnum.SETTLED.getStatus());
        if (reqVO.getCustomerId() != null) {
            List<ErpContractDO> customerContracts = contractMapper.selectList(
                    new LambdaQueryWrapperX<ErpContractDO>()
                            .eq(ErpContractDO::getPartyType, ContractPartyTypeEnum.CUSTOMER.getPartyType())
                            .eq(ErpContractDO::getPartyId, reqVO.getCustomerId())
                            .eqIfPresent(ErpContractDO::getProjectId, reqVO.getProjectId())
                            .eqIfPresent(ErpContractDO::getId, reqVO.getContractId()));
            Set<Long> customerContractIds = convertSet(customerContracts, ErpContractDO::getId);
            if (CollUtil.isEmpty(customerContractIds)) {
                return Collections.emptyList();
            }
            wrapper.in(ErpFinRetentionDO::getContractId, customerContractIds);
        }
        return retentionMapper.selectList(wrapper
                .orderByAsc(ErpFinRetentionDO::getContractId)
                .orderByAsc(ErpFinRetentionDO::getId));
    }

    private List<AgingDetailRespVO> buildDetails(List<ErpFinReceivableDO> receivables, Names names,
                                                 LocalDate asOfDate) {
        List<AgingDetailRespVO> details = new ArrayList<>();
        for (ErpFinReceivableDO receivable : receivables) {
            // 防御性过滤：SQL 已限定，避免脏数据/桩数据进入汇总
            if (!isAgingStatus(receivable.getStatus())
                    || normalizeAmount(receivable.getUnreceivedAmount()).signum() <= 0) {
                continue;
            }
            LocalDate dueDate = receivable.getDueDate();
            boolean notDue = dueDate != null && dueDate.isAfter(asOfDate);
            int overdueDays = 0;
            ReceivableAgingBucketEnum bucket = ReceivableAgingBucketEnum.NOT_DUE;
            if (dueDate != null && !notDue) {
                overdueDays = (int) ChronoUnit.DAYS.between(dueDate, asOfDate);
                bucket = ReceivableAgingBucketEnum.fromOverdueDays(overdueDays);
            }
            AgingDetailRespVO detail = new AgingDetailRespVO();
            detail.setReceivableId(receivable.getId());
            detail.setNo(receivable.getNo());
            detail.setCustomerId(receivable.getCustomerId());
            detail.setCustomerName(names.customerName(receivable.getCustomerId()));
            detail.setProjectId(receivable.getProjectId());
            detail.setProjectName(names.projectName(receivable.getProjectId()));
            detail.setContractId(receivable.getContractId());
            detail.setContractName(names.contractName(receivable.getContractId()));
            detail.setDueDate(dueDate);
            detail.setAmount(normalizeAmount(receivable.getAmount()));
            detail.setReceivedAmount(normalizeAmount(receivable.getReceivedAmount()));
            detail.setUnreceivedAmount(normalizeAmount(receivable.getUnreceivedAmount()));
            detail.setOverdueDays(overdueDays);
            detail.setBucket(bucket.getBucket());
            detail.setBucketName(bucket.getName());
            details.add(detail);
        }
        // 逾期越久越靠前；同逾期天数按应收编号升序
        details.sort(Comparator.comparing(AgingDetailRespVO::getOverdueDays,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AgingDetailRespVO::getReceivableId,
                        Comparator.nullsLast(Comparator.naturalOrder())));
        return details;
    }

    private Names loadNames(List<ErpFinReceivableDO> receivables, List<ErpFinRetentionDO> retentions) {
        Set<Long> projectIds = new HashSet<>();
        Set<Long> contractIds = new HashSet<>();
        Set<Long> customerIds = new HashSet<>();
        for (ErpFinReceivableDO receivable : receivables) {
            projectIds.add(receivable.getProjectId());
            contractIds.add(receivable.getContractId());
            customerIds.add(receivable.getCustomerId());
        }
        for (ErpFinRetentionDO retention : retentions) {
            projectIds.add(retention.getProjectId());
            contractIds.add(retention.getContractId());
        }
        projectIds.remove(null);
        contractIds.remove(null);
        customerIds.remove(null);
        Map<Long, ErpProjectDO> projectMap = CollUtil.isEmpty(projectIds)
                ? Collections.emptyMap() : convertMap(projectService.getProjectList(projectIds),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = CollUtil.isEmpty(contractIds)
                ? Collections.emptyMap() : convertMap(contractMapper.selectByIds(contractIds),
                ErpContractDO::getId);
        Map<Long, ErpCustomerDO> customerMap = CollUtil.isEmpty(customerIds)
                ? Collections.emptyMap() : erpAdapter.getCustomerMap(customerIds);
        return new Names(projectMap, contractMap, customerMap);
    }

    private static boolean isAgingStatus(Integer status) {
        return ReceivableStatusEnum.PENDING.getStatus().equals(status)
                || ReceivableStatusEnum.PARTIAL.getStatus().equals(status);
    }

    private static LocalDate resolveAsOfDate(AgingReqVO reqVO) {
        return reqVO != null && reqVO.getAsOfDate() != null ? reqVO.getAsOfDate() : LocalDate.now();
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 名称映射快照，避免逐行查询
     */
    private record Names(Map<Long, ErpProjectDO> projectMap,
                         Map<Long, ErpContractDO> contractMap,
                         Map<Long, ErpCustomerDO> customerMap) {

        private String projectName(Long projectId) {
            ErpProjectDO project = projectMap.get(projectId);
            return project != null ? project.getName() : null;
        }

        private String contractName(Long contractId) {
            ErpContractDO contract = contractMap.get(contractId);
            return contract != null ? contract.getName() : null;
        }

        private String customerName(Long customerId) {
            ErpCustomerDO customer = customerMap.get(customerId);
            return customer != null ? customer.getName() : null;
        }

    }

}
