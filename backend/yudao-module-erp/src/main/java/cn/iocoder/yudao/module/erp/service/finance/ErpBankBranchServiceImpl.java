package cn.iocoder.yudao.module.erp.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankBranchRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankRegionRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.SystemBankBranchDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.SystemBankBranchMapper;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 银行支行/CNAPS 联行号查询 Service 实现类
 */
@Service
@Validated
public class ErpBankBranchServiceImpl implements ErpBankBranchService {

    static final int DEFAULT_BRANCH_LIMIT = 20;
    static final int MAX_BRANCH_LIMIT = 50;

    private static final List<String> MAJOR_BANK_ORDER = List.of(
            "中国工商银行",
            "中国农业银行",
            "中国银行",
            "中国建设银行",
            "交通银行",
            "中国邮政储蓄银行",
            "招商银行",
            "兴业银行",
            "上海浦东发展银行",
            "中信银行",
            "中国光大银行",
            "中国民生银行",
            "平安银行",
            "华夏银行",
            "广发银行",
            "农商银行",
            "湖北银行",
            "汉口银行"
    );

    @Resource
    private SystemBankBranchMapper bankBranchMapper;

    @Override
    @Cacheable(cacheNames = "erp:bank_branch:banks", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<String> getBankNameList() {
        List<String> dbBanks = bankBranchMapper.selectDistinctBankNames();
        if (CollUtil.isEmpty(dbBanks)) {
            return Collections.emptyList();
        }
        List<String> ordered = new ArrayList<>(dbBanks.size());
        for (String major : MAJOR_BANK_ORDER) {
            if (dbBanks.contains(major)) {
                ordered.add(major);
            }
        }
        for (String bank : dbBanks) {
            if (!ordered.contains(bank)) {
                ordered.add(bank);
            }
        }
        return ordered;
    }

    @Override
    @Cacheable(
            cacheNames = "erp:bank_branch:regions",
            key = "#bankName == null || #bankName.isBlank() ? 'all' : #bankName.trim()",
            unless = "#result == null || #result.isEmpty()"
    )
    public List<ErpBankRegionRespVO> getRegionList(String bankName) {
        String normalizedBank = StrUtil.trimToNull(bankName);
        List<SystemBankBranchDO> rows = bankBranchMapper.selectDistinctRegions(normalizedBank);
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyList();
        }
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (SystemBankBranchDO row : rows) {
            if (StrUtil.isBlank(row.getProvince()) || StrUtil.isBlank(row.getCity())) {
                continue;
            }
            List<String> cities = grouped.computeIfAbsent(row.getProvince(), k -> new ArrayList<>());
            if (!cities.contains(row.getCity())) {
                cities.add(row.getCity());
            }
        }
        List<ErpBankRegionRespVO> result = new ArrayList<>(grouped.size());
        for (Map.Entry<String, List<String>> entry : grouped.entrySet()) {
            String province = entry.getKey();
            List<String> cities = entry.getValue();
            if ("湖北省".equals(province) && cities.remove("武汉市")) {
                cities.add(0, "武汉市");
            }
            result.add(new ErpBankRegionRespVO(province, cities));
        }
        return result;
    }

    @Override
    public List<ErpBankBranchRespVO> getBranchList(String bankName, String province, String city,
                                                     String keyword, Integer limit) {
        String normBank = StrUtil.trimToNull(bankName);
        String normProvince = StrUtil.trimToNull(province);
        String normCity = StrUtil.trimToNull(city);
        String normKeyword = StrUtil.trimToNull(keyword);
        if (normBank == null && normProvince == null && normCity == null && normKeyword == null) {
            return Collections.emptyList();
        }
        int safeLimit = clampLimit(limit);
        List<SystemBankBranchDO> rows = bankBranchMapper.selectBranchList(
                normBank, normProvince, normCity, normKeyword, safeLimit);
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyList();
        }
        return BeanUtils.toBean(rows, ErpBankBranchRespVO.class);
    }

    static int clampLimit(Integer limit) {
        if (limit == null || limit <= 0) {
            return DEFAULT_BRANCH_LIMIT;
        }
        return Math.min(limit, MAX_BRANCH_LIMIT);
    }

}
