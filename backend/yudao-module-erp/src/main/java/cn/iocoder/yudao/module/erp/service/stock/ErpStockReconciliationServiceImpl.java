package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockReconciliationRespVO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockReconciliationMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Map;

@Service
@Validated
public class ErpStockReconciliationServiceImpl implements ErpStockReconciliationService {

    @Resource
    private ErpStockReconciliationMapper reconciliationMapper;

    @Override
    public ErpStockReconciliationRespVO getReport() {
        List<Map<String, Object>> stockDiff = reconciliationMapper.selectStockDiff();
        List<Map<String, Object>> consumptionDiff = reconciliationMapper.selectConsumptionDiff();
        List<Map<String, Object>> recordDuplicates = reconciliationMapper.selectRecordDuplicates();
        ErpStockReconciliationRespVO respVO = new ErpStockReconciliationRespVO();
        respVO.setStockDiff(stockDiff);
        respVO.setConsumptionDiff(consumptionDiff);
        respVO.setRecordDuplicates(recordDuplicates);
        respVO.setConsistent(stockDiff.isEmpty() && consumptionDiff.isEmpty() && recordDuplicates.isEmpty());
        return respVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int rebuildProjection() {
        return reconciliationMapper.rebuildStockProjection();
    }

}
